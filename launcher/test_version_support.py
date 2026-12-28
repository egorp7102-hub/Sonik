import unittest

from version_support import java_major_for_minecraft


class MinecraftJavaRequirementTests(unittest.TestCase):
    def test_legacy_minecraft_uses_java_8(self):
        self.assertEqual(java_major_for_minecraft("1.16.5"), 8)

    def test_java_16_boundary(self):
        self.assertEqual(java_major_for_minecraft("1.17.1"), 16)

    def test_java_17_boundary(self):
        self.assertEqual(java_major_for_minecraft("1.18.2"), 17)
        self.assertEqual(java_major_for_minecraft("1.20.4"), 17)

    def test_java_21_boundary(self):
        self.assertEqual(java_major_for_minecraft("1.20.5"), 21)
        self.assertEqual(java_major_for_minecraft("1.21.11"), 21)

    def test_minecraft_26_requires_java_25(self):
        self.assertEqual(java_major_for_minecraft("26.3"), 25)
        self.assertEqual(java_major_for_minecraft("26.4.1"), 25)

    def test_unknown_version_falls_back_safely(self):
        self.assertEqual(java_major_for_minecraft("unknown"), 8)


if __name__ == "__main__":
    unittest.main()
