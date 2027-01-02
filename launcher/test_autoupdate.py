import hashlib
import io
import json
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

    def geturl(self):
        return "https://example.com/download/AuraClient.exe"

    def __enter__(self):
        return self

    def __exit__(self, *_args):
        self.close()


class AutoUpdateTests(unittest.TestCase):
    def _release(self, version, digest, size, name="AuraClient.exe", **extra):
        return {
            "tag_name": "launcher-v" + version,
            "assets": [{
                "name": name,
                "browser_download_url": "https://example.com/AuraClient.exe",
                "digest": "sha256:" + digest,
                "size": size,
            }],
            **extra,
        }

    def test_versions(self):
        self.assertTrue(autoupdate.newer("6.10", "6.9"))
        self.assertTrue(autoupdate.newer("launcher-v6.3.1", "6.3"))
        self.assertFalse(autoupdate.newer("6.3.0", "6.3"))
        self.assertFalse(autoupdate.newer("", "6.3"))

    def test_release_requires_launcher_tag_digest_size_and_canonical_asset(self):
        payload = fake_pe()
        digest = hashlib.sha256(payload).hexdigest()
        release = self._release("6.3", digest, len(payload))
        self.assertEqual(
            autoupdate.exe_from_release(release, "6.2"),
            ("6.3", "https://example.com/AuraClient.exe", digest, len(payload)),
        )
        self.assertIsNone(autoupdate.exe_from_release(release, "6.3"))
        self.assertIsNone(autoupdate.exe_from_release(
            self._release("6.3", digest, len(payload), name="AuraClient.1.exe"), "6.2"
        ))
        self.assertIsNone(autoupdate.exe_from_release(
            {"tag_name": "v9.9", "assets": release["assets"]}, "6.2"
        ))
        self.assertIsNone(autoupdate.exe_from_release(
            self._release("6.4", digest, len(payload), draft=True), "6.2"
        ))
        self.assertIsNone(autoupdate.exe_from_release(
            self._release("6.4", digest, len(payload), prerelease=True), "6.2"
        ))

    def test_latest_launcher_release_ignores_generic_v_releases_and_picks_highest(self):
        payload = fake_pe()
        digest = hashlib.sha256(payload).hexdigest()
        releases = [
            {"tag_name": "v99.0", "assets": [{
                "name": "AuraClient.exe", "browser_download_url": "https://example.com/old.exe",
                "digest": "sha256:" + digest, "size": len(payload),
            }]},
            self._release("6.3", digest, len(payload)),
            self._release("6.12", digest, len(payload)),
            self._release("6.8", digest, len(payload), name="AuraClient.1.exe"),
        ]
        self.assertEqual(
            autoupdate.latest_launcher_release(releases, "6.2"),
            ("6.12", "https://example.com/AuraClient.exe", digest, len(payload)),
        )

    def test_current_repo_release_naming_does_not_match_auto_update_contract(self):
        # The existing repository release v2.5 / AuraClient.1.exe must not be mistaken
        # for a launcher build just because it is the newest generic GitHub release.
        release = {
            "tag_name": "v2.5",
            "assets": [{
                "name": "AuraClient.1.exe",
                "browser_download_url": "https://example.com/AuraClient.1.exe",
                "digest": "sha256:" + hashlib.sha256(fake_pe()).hexdigest(),
                "size": len(fake_pe()),
            }],
        }
        self.assertIsNone(autoupdate.exe_from_release(release, "6.2"))

    def test_release_without_digest_is_rejected(self):
        release = {
            "tag_name": "launcher-v6.3",
            "assets": [{
                "name": "AuraClient.exe",
                "browser_download_url": "https://example.com/a.exe",
                "size": 12,
            }],
        }
        self.assertIsNone(autoupdate.exe_from_release(release, "6.2"))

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

    def test_pending_update_is_saved_and_reverified(self):
        data = fake_pe()
        digest = hashlib.sha256(data).hexdigest()
        with tempfile.TemporaryDirectory() as folder:
            exe = os.path.join(folder, "AuraClient.exe")
            new_file = exe[:-4] + ".new.exe"
            with open(new_file, "wb") as stream:
                stream.write(data)
            autoupdate.save_pending_update(exe, "6.3", digest, len(data))
            pending = autoupdate.load_pending_update(exe, "6.2")
            self.assertEqual(pending, ("6.3", new_file, digest, len(data)))
            self.assertIsNone(autoupdate.load_pending_update(exe, "6.3"))

            with open(new_file, "wb") as stream:
                stream.write(b"modified")
            self.assertIsNone(autoupdate.load_pending_update(exe, "6.2"))

    def test_update_helper_is_not_run_on_non_windows(self):
        if os.name != "nt":
            self.assertEqual(autoupdate.run_update_helper(["0" * 64, "a.exe", "a.new.exe"]), 2)


if __name__ == "__main__":
    unittest.main()
