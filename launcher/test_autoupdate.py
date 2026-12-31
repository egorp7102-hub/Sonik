import unittest

import autoupdate


class AutoUpdateTests(unittest.TestCase):
    def test_versions(self):
        self.assertTrue(autoupdate.newer("5.10", "5.9"))
        self.assertTrue(autoupdate.newer("launcher-v5.8.1", "5.8"))
        self.assertFalse(autoupdate.newer("5.8.0", "5.8"))
        self.assertFalse(autoupdate.newer("", "5.8"))

    def test_release(self):
        asset = {"name": "AuraClient.exe", "browser_download_url": "https://example.com/a.exe"}
        release = {"tag_name": "launcher-v5.9", "assets": [asset]}
        self.assertEqual(autoupdate.exe_from_release(release, "5.8"), ("5.9", "https://example.com/a.exe"))
        self.assertIsNone(autoupdate.exe_from_release(release, "5.9"))
        self.assertIsNone(autoupdate.exe_from_release({"tag_name": "launcher-v5.9", "assets": []}, "5.8"))
        self.assertIsNone(autoupdate.exe_from_release({"tag_name": "v9.9", "assets": [asset]}, "5.8"))


if __name__ == "__main__":
    unittest.main()
