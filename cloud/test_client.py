import json
import os
import tempfile
import threading
import unittest
import zipfile
from pathlib import Path
import sys

sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "launcher"))
from cloud_api import AuraCloudApi, AuraCloudError
from server import create_server


class AuraCloudClientTests(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.root = Path(self.temp.name)
        self.server = create_server("127.0.0.1", 0, self.root / "server")
        self.thread = threading.Thread(target=self.server.serve_forever, daemon=True)
        self.thread.start()
        self.session = self.root / "aura_cloud_session.json"
        self.device = self.root / "device-id"
        self.api = AuraCloudApi(
            f"http://127.0.0.1:{self.server.server_port}", self.session, self.device
        )
        self.api.register("client_user", "client-test-password-123")

    def tearDown(self):
        self.server.shutdown()
        self.server.server_close()
        self.thread.join(timeout=2)
        self.temp.cleanup()

    def test_account_settings_sync_and_game_link(self):
        config = self.root / "config" / "aura.json"
        config.parent.mkdir()
        config.write_text(json.dumps({
            "fps": True, "marker": True, "crosshairRows": ["."] * 15
        }), encoding="utf-8")
        saved = self.api.save_settings(config, "1.21.11")
        items = self.api.list_settings()
        self.assertEqual(items[0]["id"], saved["id"])
        restored = self.api.get_settings(saved["id"])
        self.assertIn('"fps": true', restored["payload"])

        game_dir = self.root / "game"
        linked = self.api.link_game_instance(game_dir)
        link = json.loads(linked.read_text(encoding="utf-8"))
        self.assertEqual(link["apiBaseUrl"], self.api.base_url)
        self.assertEqual(link["accessToken"], json.loads(self.session.read_text())["accessToken"])
        self.assertEqual(link["deviceId"], self.device.read_text().strip())

    def test_backup_stream_upload_and_download(self):
        original = self.root / "game-backup.zip"
        with zipfile.ZipFile(original, "w", zipfile.ZIP_DEFLATED) as archive:
            archive.writestr("config/aura.json", '{"fps":true}')
        uploaded = self.api.upload_backup(original)
        remote = self.api.list_backups()
        self.assertEqual(remote[0]["id"], uploaded["id"])
        downloaded = self.root / "downloaded.zip"
        self.api.download_backup(uploaded["id"], downloaded)
        self.assertEqual(downloaded.read_bytes(), original.read_bytes())

    def test_logout_removes_session_and_game_token(self):
        game_dir = self.root / "game"
        link = self.api.link_game_instance(game_dir)
        self.assertIn("accessToken", json.loads(link.read_text(encoding="utf-8")))
        self.api.logout(game_dir)
        self.assertFalse(self.session.exists())
        self.assertNotIn("accessToken", json.loads(link.read_text(encoding="utf-8")))

    def test_rejects_insecure_non_local_server(self):
        with self.assertRaises(AuraCloudError):
            AuraCloudApi("http://cloud.example.com", self.session)


if __name__ == "__main__":
    unittest.main()
