import unittest

import downloads


class Tests(unittest.TestCase):
    def test_texts(self):
        self.assertEqual(downloads.remaining(0, 10, 5), "")
        self.assertEqual(downloads.remaining(50, 100, 90), "осталось ~1 мин 30 с")
        text = downloads.file_status("Мод", 1024 ** 2, 2 * 1024 ** 2, 2)
        self.assertEqual(text, "Мод: 1.0 МБ из 2.0 МБ, 512 КБ/с, осталось ~2 с")


if __name__ == "__main__":
    unittest.main()
