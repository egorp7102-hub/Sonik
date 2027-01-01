import hashlib
import io
import os
import tempfile
import unittest
from unittest import mock

import autoupdate


def fake_pe():
    data = bytearray(0x44)
    data[:2] = b"MZ"
    data[0x3C:0x40] = (0x40).to_bytes(4, "little")
    data[0x40:0x44] = b"PE\x00\x00"
    return bytes(data)


class FakeResponse(io.BytesIO):
    def __init__(self, data):
        super().__init__(data)
        self.headers = {"Content-Length": str(len(data))}

    def __enter__(self):
        return self

    def __exit__(self, *_args):
        self.close()


class AutoUpdateTests(unittest.TestCase):
    def test_versions(self):
        self.assertTrue(autoupdate.newer("5.10", "5.9"))
        self.assertTrue(autoupdate.newer("launcher-v5.8.1", "5.8"))
        self.assertFalse(autoupdate.newer("5.8.0", "5.8"))
        self.assertFalse(autoupdate.newer("", "5.8"))

    def test_release_requires_github_digest_and_size(self):
        payload = fake_pe()
        digest = hashlib.sha256(payload).hexdigest()
        asset = {
            "name": "AuraClient.exe",
            "browser_download_url": "https://example.com/a.exe",
            "digest": "sha256:" + digest,
            "size": len(payload),
        }
        release = {"tag_name": "launcher-v5.9", "assets": [asset]}
        self.assertEqual(
            autoupdate.exe_from_release(release, "5.8"),
            ("5.9", "https://example.com/a.exe", digest, len(payload)),
        )
        self.assertIsNone(autoupdate.exe_from_release(release, "5.9"))
        self.assertIsNone(autoupdate.exe_from_release({"tag_name": "launcher-v5.9", "assets": []}, "5.8"))
        self.assertIsNone(autoupdate.exe_from_release({"tag_name": "v9.9", "assets": [asset]}, "5.8"))

    def test_release_without_digest_is_rejected(self):
        release = {
            "tag_name": "launcher-v5.9",
            "assets": [{
                "name": "AuraClient.exe",
                "browser_download_url": "https://example.com/a.exe",
                "size": 12,
            }],
        }
        self.assertIsNone(autoupdate.exe_from_release(release, "5.8"))

    def test_pe_validation(self):
        with tempfile.TemporaryDirectory() as folder:
            path = os.path.join(folder, "sample.exe")
            with open(path, "wb") as stream:
                stream.write(fake_pe())
            self.assertTrue(autoupdate._is_pe_file(path))
            with open(path, "wb") as stream:
                stream.write(b"not an executable")
            self.assertFalse(autoupdate._is_pe_file(path))

    def test_download_checks_sha256_before_publishing(self):
        data = fake_pe()
        digest = hashlib.sha256(data).hexdigest()
        with tempfile.TemporaryDirectory() as folder:
            target = os.path.join(folder, "AuraClient.new.exe")
            with mock.patch("autoupdate.urllib.request.urlopen", return_value=FakeResponse(data)):
                self.assertEqual(
                    autoupdate._download_exe("https://example.com/a.exe", target, digest, len(data)),
                    digest,
                )
            with open(target, "rb") as stream:
                self.assertEqual(stream.read(), data)

    def test_download_rejects_wrong_digest(self):
        data = fake_pe()
        with tempfile.TemporaryDirectory() as folder:
            target = os.path.join(folder, "AuraClient.new.exe")
            with mock.patch("autoupdate.urllib.request.urlopen", return_value=FakeResponse(data)):
                with self.assertRaisesRegex(RuntimeError, "SHA-256"):
                    autoupdate._download_exe("https://example.com/a.exe", target, "0" * 64, len(data))
            self.assertFalse(os.path.exists(target))
            self.assertFalse(os.path.exists(target + ".download"))

    def test_update_helper_is_not_run_on_non_windows(self):
        if os.name != "nt":
            self.assertEqual(autoupdate.run_update_helper(["0" * 64, "a.exe", "a.new.exe"]), 2)


if __name__ == "__main__":
    unittest.main()
