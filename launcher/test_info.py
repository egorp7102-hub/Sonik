import gzip
import os
import tempfile
import unittest

import monitor
import servers
import worlds


class Tests(unittest.TestCase):
    def test_world(self):
        with tempfile.TemporaryDirectory() as game:
            self.assertIsNone(worlds.last_world(game))
            os.makedirs(os.path.join(game, "saves", "w1"))
            name = "Мой мир".encode()
            with gzip.open(os.path.join(game, "saves", "w1", "level.dat"), "wb") as f:
                f.write(b"\x0a\x00\x00\x08\x00\x09LevelName" + len(name).to_bytes(2, "big") + name)
            self.assertEqual(worlds.last_world(game)[0], "Мой мир")

    def test_servers(self):
        self.assertEqual(servers.parse("play.test.net"), ("play.test.net", 25565))
        self.assertEqual(servers.parse("1.2.3.4:70"), ("1.2.3.4", 70))
        for bad in ("", "a b", "host:99999", "http://x"):
            self.assertIsNone(servers.parse(bad))

    def test_cpu(self):
        self.assertEqual(monitor.cpu_percent((10, 100), (30, 200)), 80)
        self.assertIsNone(monitor.cpu_percent(None, (1, 2)))


if __name__ == "__main__":
    unittest.main()
