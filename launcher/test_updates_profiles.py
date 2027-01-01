import hashlib
import json
import os
import tempfile
import unittest

import profiles
import updater


def git_blob_sha(data):
    return hashlib.sha1(b"blob " + str(len(data)).encode("ascii") + b"\0" + data).hexdigest()


class Tests(unittest.TestCase):
    def test_names(self):
        self.assertEqual(profiles.clean_name(" PvP 1 "), "PvP 1")
        for bad in ("", "..", "a/b", "a\\b", None):
            self.assertIsNone(profiles.clean_name(bad))

    def test_download_skips_tests_and_verifies_git_blob_hash(self):
        source = b"x = 1\n"
        listing = [{
            "type": "file",
            "name": name,
            "download_url": name,
            "sha": git_blob_sha(source),
        } for name in ("AuraLauncher.pyw", "test_x.py", "a.jar")]

        def get(url):
            return json.dumps(listing).encode() if url == updater.API_URL else source

        self.assertEqual(list(updater.download(get)), ["AuraLauncher.pyw"])

    def test_download_rejects_content_that_does_not_match_github_sha(self):
        source = b"x = 1\n"
        listing = [{
            "type": "file",
            "name": "AuraLauncher.pyw",
            "download_url": "AuraLauncher.pyw",
            "sha": "0" * 40,
        }]

        def get(url):
            return json.dumps(listing).encode() if url == updater.API_URL else source

        with self.assertRaisesRegex(RuntimeError, "SHA"):
            updater.download(get)

    def test_install_and_rollback(self):
        with tempfile.TemporaryDirectory() as root:
            backup = os.path.join(root, "backup")
            main = os.path.join(root, updater.MAIN_FILE)
            with open(main, "wb") as f:
                f.write(b"old")
            updater.install({updater.MAIN_FILE: b"new", "extra.py": b"1"}, root, backup)
            with open(main, "rb") as f:
                self.assertEqual(f.read(), b"new")
            updater.rollback(root, backup)
            with open(main, "rb") as f:
                self.assertEqual(f.read(), b"old")
            self.assertFalse(os.path.exists(os.path.join(root, "extra.py")))


if __name__ == "__main__":
    unittest.main()
