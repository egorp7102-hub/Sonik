import io
import json
import os
import tempfile
import unittest
import zipfile

from mod_check import check_mods, version_matches


def jar(target, meta, extra=None):
    with zipfile.ZipFile(target, "w") as z:
        z.writestr("fabric.mod.json", json.dumps(meta))
        for name, data in (extra or {}).items():
            z.writestr(name, data)


class ModCheckTest(unittest.TestCase):
    def test_versions(self):
        self.assertTrue(version_matches("1.21.4", ">=1.21 <1.22"))
        self.assertTrue(version_matches("1.21.4", ["1.16.5", "1.21.x"]))
        self.assertTrue(version_matches("1.21.4", "~1.21.2"))
        self.assertFalse(version_matches("1.21.4", "~1.21.11"))
        self.assertFalse(version_matches("1.16.5", ">=1.21"))

    def test_problems(self):
        with tempfile.TemporaryDirectory() as folder:
            path = lambda name: os.path.join(folder, name)
            jar(path("a.jar"), {"id": "a", "depends": {"minecraft": "1.16.5", "lib": "*"}})
            jar(path("a-copy.jar"), {"id": "a"})
            with open(path("bad.jar"), "wb") as f:
                f.write(b"oops")
            text = "\n".join(check_mods(folder, "1.21.4"))
            for part in ("повреждён", "несколько раз", "не подходит", "не хватает мода lib"):
                self.assertIn(part, text)

    def test_nested_library_counts(self):
        inner = io.BytesIO()
        jar(inner, {"id": "lib"})
        with tempfile.TemporaryDirectory() as folder:
            jar(os.path.join(folder, "a.jar"),
                {"id": "a", "depends": {"lib": "*", "java": ">=21"}, "jars": [{"file": "l.jar"}]},
                {"l.jar": inner.getvalue()})
            self.assertEqual(check_mods(folder, "1.21.4"), [])


if __name__ == "__main__":
    unittest.main()
