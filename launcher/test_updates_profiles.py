import json
import os
import tempfile
import unittest

import profiles
import updater


class Tests(unittest.TestCase):
    def test_names(self):
        self.assertEqual(profiles.clean_name(" PvP 1 "), "PvP 1")
        for bad in ("", "..", "a/b", "a\\b", None):
            self.assertIsNone(profiles.clean_name(bad))

    def test_download_skips_tests(self):
        listing = [{"type": "file", "name": n, "download_url": n}
                   for n in ("AuraLauncher.pyw", "test_x.py", "a.jar")]
        get = lambda url: json.dumps(listing).encode() if url == updater.API_URL else b"x = 1\n"
        self.assertEqual(list(updater.download(get)), ["AuraLauncher.pyw"])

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
