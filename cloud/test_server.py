import io
import json
import tempfile
import threading
import unittest
import urllib.error
import urllib.request
import zipfile

from server import create_server


class AuraCloudApiTests(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.server = create_server("127.0.0.1", 0, self.temp.name)
        self.thread = threading.Thread(target=self.server.serve_forever, daemon=True)
        self.thread.start()
        self.base = f"http://127.0.0.1:{self.server.server_port}"
        self.token = self.request("POST", "/api/v1/auth/register", {
            "username": "test_user", "password": "a-very-strong-test-password"
        })["accessToken"]

    def tearDown(self):
        self.server.shutdown()
        self.server.server_close()
        self.thread.join(timeout=2)
        self.temp.cleanup()

    def request(self, method, path, value=None, token=None, data=None, headers=None, expected_error=None):
        request_headers = dict(headers or {})
        if token:
            request_headers["Authorization"] = "Bearer " + token
        if value is not None:
            request_headers["Content-Type"] = "application/json"
            data = json.dumps(value).encode("utf-8")
        request = urllib.request.Request(self.base + path, data=data, headers=request_headers, method=method)
        try:
            with urllib.request.urlopen(request, timeout=5) as response:
                body = response.read()
                return json.loads(body) if body and response.headers.get("Content-Type", "").startswith("application/json") else body
        except urllib.error.HTTPError as exc:
            body = exc.read()
            result = json.loads(body) if body else {}
            if expected_error is None:
                self.fail(f"Unexpected HTTP {exc.code}: {result}")
            self.assertEqual(exc.code, expected_error)
            return result

    def test_register_login_and_session(self):
        me = self.request("GET", "/api/v1/auth/me", token=self.token)
        self.assertEqual(me["account"]["username"], "test_user")
        logged_in = self.request("POST", "/api/v1/auth/login", {
            "username": "TEST_USER", "password": "a-very-strong-test-password"
        })
        self.assertTrue(logged_in["accessToken"])
        self.request("GET", "/api/v1/auth/me", expected_error=401)

    def test_rejects_short_password(self):
        self.request("POST", "/api/v1/auth/register", {
            "username": "short_pw", "password": "123"
        }, expected_error=400)

    def test_settings_sync_between_two_devices(self):
        payload = json.dumps({"fps": True, "marker": True, "crosshairRows": ["."] * 15})
        first = self.request("POST", "/api/v1/settings", {
            "deviceId": "device-A", "deviceName": "First PC",
            "minecraftVersion": "1.21.11", "payload": payload
        }, token=self.token)
        second = self.request("POST", "/api/v1/settings", {
            "deviceId": "device-B", "deviceName": "Second PC",
            "minecraftVersion": "1.21.4", "payload": payload
        }, token=self.token)
        listing = self.request("GET", "/api/v1/settings?limit=20", token=self.token)
        self.assertEqual(len(listing["snapshots"]), 2)
        self.assertEqual({s["deviceId"] for s in listing["snapshots"]}, {"device-A", "device-B"})
        restored = self.request("GET", "/api/v1/settings/" + first["snapshot"]["id"], token=self.token)
        self.assertEqual(restored["snapshot"]["payload"], payload)
        devices = self.request("GET", "/api/v1/devices", token=self.token)
        self.assertEqual({d["deviceId"] for d in devices["devices"]}, {"device-A", "device-B"})

    def _zip(self, name="config/aura.json"):
        buffer = io.BytesIO()
        with zipfile.ZipFile(buffer, "w", zipfile.ZIP_DEFLATED) as archive:
            archive.writestr(name, b'{"fps":true}')
        return buffer.getvalue()

    def test_backup_upload_list_and_download(self):
        archive = self._zip()
        meta = self.request(
            "POST", "/api/v1/backups", token=self.token, data=archive,
            headers={
                "Content-Type": "application/zip",
                "Content-Length": str(len(archive)),
                "X-Aura-Device-Id": "device-A",
                "X-Aura-Device-Name": "Gaming PC",
                "X-Aura-File-Name": "my-backup.zip",
            },
        )["backup"]
        items = self.request("GET", "/api/v1/backups", token=self.token)["backups"]
        self.assertEqual(items[0]["id"], meta["id"])
        download = self.request("GET", f"/api/v1/backups/{meta['id']}/download", token=self.token)
        self.assertEqual(download, archive)

    def test_rejects_zip_path_traversal(self):
        archive = self._zip("../outside.txt")
        self.request(
            "POST", "/api/v1/backups", token=self.token, data=archive,
            headers={
                "Content-Type": "application/zip",
                "Content-Length": str(len(archive)),
                "X-Aura-Device-Id": "device-A",
                "X-Aura-File-Name": "bad.zip",
            },
            expected_error=400,
        )

    def test_accounts_cannot_read_another_accounts_settings(self):
        first = self.request("POST", "/api/v1/settings", {
            "deviceId": "device-A", "deviceName": "First PC",
            "minecraftVersion": "1.21.11",
            "payload": json.dumps({"fps": True, "marker": True}),
        }, token=self.token)["snapshot"]["id"]
        other = self.request("POST", "/api/v1/auth/register", {
            "username": "other_user", "password": "another-strong-test-password"
        })["accessToken"]
        self.request("GET", "/api/v1/settings/" + first, token=other, expected_error=404)

    def test_logout_revokes_token(self):
        self.request("POST", "/api/v1/auth/logout", token=self.token)
        self.request("GET", "/api/v1/auth/me", token=self.token, expected_error=401)


if __name__ == "__main__":
    unittest.main()
