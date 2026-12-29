import os
import tempfile
import unittest

from data_location import data_dir


class Tests(unittest.TestCase):
    def test_moves_from_desktop_only(self):
        with tempfile.TemporaryDirectory() as root:
            desktop, appdata = os.path.join(root, "Desktop"), os.path.join(root, "appdata")
            os.makedirs(os.path.join(desktop, "clean_minecraft", "saves"))
            os.makedirs(os.path.join(desktop, "my_photos"))
            open(os.path.join(desktop, "settings.json"), "w").close()
            self.assertEqual(data_dir(root, appdata), root)
            target = data_dir(desktop, appdata)
            self.assertTrue(os.path.isdir(os.path.join(target, "clean_minecraft", "saves")))
            self.assertTrue(os.path.isfile(os.path.join(target, "settings.json")))
            self.assertEqual(os.listdir(desktop), ["my_photos"])
            self.assertEqual(data_dir(desktop, appdata), target)


if __name__ == "__main__":
    unittest.main()
