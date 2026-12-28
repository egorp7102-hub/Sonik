import os
import tempfile
import unittest

import achievements
import repair


class Tests(unittest.TestCase):
    def test_finds_guilty_mod_and_restores(self):
        names = [f"m{i}.jar" for i in range(7)]
        for guilty in names:
            with tempfile.TemporaryDirectory() as folder:
                for name in names + ["fabric-api.jar"]:
                    open(os.path.join(folder, name), "wb").close()
                self.assertEqual(repair.start(folder, ("fabric-api",)), 7)
                found = None
                while found is None:
                    found = repair.answer(folder, os.path.exists(os.path.join(folder, guilty)))
                self.assertEqual(found, guilty)
                self.assertEqual(sorted(os.listdir(folder)), sorted(names + ["fabric-api.jar"]))

    def test_achievements(self):
        self.assertEqual(list(achievements.unlocked_colors([])), ["Фиолетовый"])
        entry = {"date": "29.12.2026 00:40", "minutes": 700, "code": 0}
        self.assertEqual(len(achievements.unlocked_colors([entry])), 4)


if __name__ == "__main__":
    unittest.main()
