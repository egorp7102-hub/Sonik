import hashlib
import json
import os
import tempfile
import unittest
import zipfile

import cloud_sync


class AuraCloudSyncTests(unittest.TestCase):
    def _config(self, folder):
        path = os.path.join(folder, "aura.json")
        with open(path, "w", encoding="utf-8") as stream:
            json.dump({"fps": True, "marker": True, "crosshairRows": ["."] * 15}, stream)
        return path

    def test_cloud_root_marker_and_game_link(self):
        with tempfile.TemporaryDirectory() as folder:
            root = cloud_sync.ensure_cloud_root(folder)
            self.assertTrue(os.path.isfile(os.path.join(root, cloud_sync.CLOUD_MARKER)))
            link = cloud_sync.write_game_cloud_link(folder, root)
            with open(link, encoding="utf-8") as stream:
                data = json.load(stream)
            self.assertEqual(data["schema"], cloud_sync.CLOUD_SCHEMA)
            self.assertEqual(data["root"], root)

    def test_publish_and_read_checksums(self):
        with tempfile.TemporaryDirectory() as folder:
            root = cloud_sync.ensure_cloud_root(folder)
            config = self._config(folder)
            device_id = os.path.join(folder, "device.txt")
            result = cloud_sync.publish_settings_snapshot(root, config, "1.21.11", device_id)
            snapshot = cloud_sync.read_snapshot(result)
            self.assertEqual(snapshot["minecraftVersion"], "1.21.11")
            with open(device_id, encoding="ascii") as stream:
                self.assertEqual(snapshot["deviceId"], stream.read().strip())
            self.assertEqual(snapshot["sha256"], hashlib.sha256(snapshot["payload"].encode("utf-8")).hexdigest())
            self.assertEqual(len(cloud_sync.list_snapshots(root)), 1)

    def test_tampered_snapshot_is_not_offered(self):
        with tempfile.TemporaryDirectory() as folder:
            root = cloud_sync.ensure_cloud_root(folder)
            config = self._config(folder)
            result = cloud_sync.publish_settings_snapshot(
                root, config, "1.21.11", os.path.join(folder, "device.txt")
            )
            with open(result, encoding="utf-8") as stream:
                snapshot = json.load(stream)
            snapshot["payload"] = snapshot["payload"].replace("true", "false", 1)
            with open(result, "w", encoding="utf-8") as stream:
                json.dump(snapshot, stream)
            self.assertEqual(cloud_sync.list_snapshots(root), [])

    def test_upload_backup_and_sidecar_checksum(self):
        with tempfile.TemporaryDirectory() as folder:
            root = cloud_sync.ensure_cloud_root(folder)
            backup = os.path.join(folder, "backup.zip")
            with zipfile.ZipFile(backup, "w", zipfile.ZIP_DEFLATED) as archive:
                archive.writestr("config/aura.json", '{"fps":true}')
            uploaded = cloud_sync.sync_backup_archive(root, backup)
            with open(uploaded + ".json", encoding="utf-8") as stream:
                meta = json.load(stream)
            self.assertEqual(meta["sha256"], cloud_sync.sha256_file(uploaded))
            self.assertEqual(meta["size"], os.path.getsize(uploaded))

    def test_rejects_unmarked_cloud_root(self):
        with tempfile.TemporaryDirectory() as folder:
            with self.assertRaises(ValueError):
                cloud_sync.write_game_cloud_link(folder, folder)

    def test_rejects_invalid_settings_payload(self):
        with tempfile.TemporaryDirectory() as folder:
            root = cloud_sync.ensure_cloud_root(folder)
            invalid = os.path.join(folder, "invalid.json")
            with open(invalid, "w", encoding="utf-8") as stream:
                stream.write('{"hello":"world"}')
            with self.assertRaises(ValueError):
                cloud_sync.publish_settings_snapshot(
                    root, invalid, "1.21.11", os.path.join(folder, "device.txt")
                )


if __name__ == "__main__":
    unittest.main()
