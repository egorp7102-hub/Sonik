import io
import json
import os
import tempfile
import unittest
import zipfile
from unittest import mock

import archive_safety


class ArchiveSafetyTests(unittest.TestCase):
    def test_rejects_traversal_and_absolute_paths(self):
        for value in ("../outside.txt", "mods/../../outside.txt", "/absolute.txt",
                      r"C:\\outside.txt", r"\\\\server\\share\\file.txt"):
            with self.subTest(value=value):
                with self.assertRaises(ValueError):
                    archive_safety.normalize_relative_path(value)

    def test_rejects_paths_outside_allowed_roots(self):
        with self.assertRaises(ValueError):
            archive_safety.normalize_relative_path("saves/world/level.dat", {"mods", "config"})

    def test_validates_zip_entries_and_allowed_roots(self):
        data = io.BytesIO()
        with zipfile.ZipFile(data, "w", zipfile.ZIP_DEFLATED) as archive:
            archive.writestr("mods/example.jar", b"mod")
            archive.writestr("config/aura.json", b"{}")
        data.seek(0)
        with zipfile.ZipFile(data) as archive:
            items = archive_safety.validate_zip_archive(archive, {"mods", "config"})
        self.assertEqual([item[1] for item in items], ["mods/example.jar", "config/aura.json"])

    def test_rejects_duplicate_case_insensitive_zip_paths(self):
        data = io.BytesIO()
        with zipfile.ZipFile(data, "w") as archive:
            archive.writestr("mods/Test.jar", b"a")
            archive.writestr("mods/test.jar", b"b")
        data.seek(0)
        with zipfile.ZipFile(data) as archive:
            with self.assertRaises(ValueError):
                archive_safety.validate_zip_archive(archive, {"mods"})

    def test_import_transaction_can_restore_original_and_remove_new_files(self):
        with tempfile.TemporaryDirectory() as root:
            old_path = os.path.join(root, "mods", "old.jar")
            new_path = os.path.join(root, "mods", "new.jar")
            os.makedirs(os.path.dirname(old_path))
            with open(old_path, "wb") as stream:
                stream.write(b"old-mod")
            stage = os.path.join(root, ".stage")
            os.makedirs(os.path.join(stage, "mods"))
            with open(os.path.join(stage, "mods", "old.jar"), "wb") as stream:
                stream.write(b"replacement")
            with open(os.path.join(stage, "mods", "new.jar"), "wb") as stream:
                stream.write(b"new-mod")
            backup, count = archive_safety.apply_file_transaction(
                root,
                [("mods/old.jar", os.path.join(stage, "mods", "old.jar")),
                 ("mods/new.jar", os.path.join(stage, "mods", "new.jar"))],
                "aura-import-backups", "unit-test",
            )
            self.assertEqual(count, 2)
            self.assertTrue(os.path.isfile(new_path))
            with open(old_path, "rb") as stream:
                self.assertEqual(stream.read(), b"replacement")
            with open(os.path.join(backup, archive_safety.MANIFEST_NAME), encoding="utf-8") as stream:
                manifest = json.load(stream)
            self.assertEqual(manifest["state"], "committed")
            restored, _safety = archive_safety.restore_file_transaction(root, backup)
            self.assertEqual(restored, 2)
            with open(old_path, "rb") as stream:
                self.assertEqual(stream.read(), b"old-mod")
            self.assertFalse(os.path.exists(new_path))

    def test_corrupt_backup_is_rejected_before_restore(self):
        with tempfile.TemporaryDirectory() as root:
            target = os.path.join(root, "config", "settings.json")
            os.makedirs(os.path.dirname(target))
            with open(target, "wb") as stream:
                stream.write(b"new")
            stage = os.path.join(root, ".stage", "settings.json")
            os.makedirs(os.path.dirname(stage))
            with open(stage, "wb") as stream:
                stream.write(b"old")
            backup, _ = archive_safety.apply_file_transaction(
                root, [("config/settings.json", stage)], "aura-import-backups", "unit-test"
            )
            saved = os.path.join(backup, "config", "settings.json")
            with open(saved, "wb") as stream:
                stream.write(b"tampered")
            with self.assertRaises(ValueError):
                archive_safety.restore_file_transaction(root, backup)
            with open(target, "rb") as stream:
                self.assertEqual(stream.read(), b"new")

    def test_failed_replacement_rolls_back_all_targets(self):
        with tempfile.TemporaryDirectory() as root:
            first = os.path.join(root, "mods", "first.jar")
            os.makedirs(os.path.dirname(first))
            with open(first, "wb") as stream:
                stream.write(b"original")
            stage = os.path.join(root, ".stage")
            os.makedirs(os.path.join(stage, "mods"))
            first_stage = os.path.join(stage, "mods", "first.jar")
            second_stage = os.path.join(stage, "mods", "second.jar")
            with open(first_stage, "wb") as stream:
                stream.write(b"changed")
            with open(second_stage, "wb") as stream:
                stream.write(b"new")
            real_replace = archive_safety._atomic_replace
            failed = {"done": False}

            def fail_second_once(source, destination):
                if destination.endswith("second.jar") and not failed["done"]:
                    failed["done"] = True
                    raise OSError("simulated interrupted install")
                return real_replace(source, destination)

            with mock.patch.object(archive_safety, "_atomic_replace", side_effect=fail_second_once):
                with self.assertRaises(OSError):
                    archive_safety.apply_file_transaction(
                        root,
                        [("mods/first.jar", first_stage), ("mods/second.jar", second_stage)],
                        "aura-import-backups", "unit-test",
                    )
            with open(first, "rb") as stream:
                self.assertEqual(stream.read(), b"original")
            self.assertFalse(os.path.exists(os.path.join(root, "mods", "second.jar")))


    def test_startup_recovery_rolls_back_prepared_transaction(self):
        with tempfile.TemporaryDirectory() as root:
            target = os.path.join(root, "config", "settings.json")
            os.makedirs(os.path.dirname(target))
            with open(target, "wb") as stream:
                stream.write(b"original")
            stage = os.path.join(root, ".stage", "settings.json")
            os.makedirs(os.path.dirname(stage))
            with open(stage, "wb") as stream:
                stream.write(b"replacement")
            backup, _ = archive_safety.apply_file_transaction(
                root, [("config/settings.json", stage)], "aura-import-backups", "crash-test"
            )
            manifest_path = os.path.join(backup, archive_safety.MANIFEST_NAME)
            with open(manifest_path, encoding="utf-8") as stream:
                manifest = json.load(stream)
            manifest["state"] = "prepared"
            with open(manifest_path, "w", encoding="utf-8") as stream:
                json.dump(manifest, stream)
            with open(target, "wb") as stream:
                stream.write(b"partial-write")

            result = archive_safety.recover_prepared_transactions(root)
            self.assertEqual(len(result["transactions"]), 1)
            self.assertEqual(result["files"], 1)
            self.assertFalse(result["errors"])
            with open(target, "rb") as stream:
                self.assertEqual(stream.read(), b"original")
            with open(manifest_path, encoding="utf-8") as stream:
                self.assertEqual(json.load(stream)["state"], "restored")

    def test_rejects_symlink_target(self):
        if not hasattr(os, "symlink"):
            self.skipTest("symlink is unavailable")
        with tempfile.TemporaryDirectory() as root:
            outside = os.path.join(root, "outside.txt")
            target_dir = os.path.join(root, "config")
            os.makedirs(target_dir)
            with open(outside, "wb") as stream:
                stream.write(b"safe")
            link = os.path.join(target_dir, "linked.txt")
            try:
                os.symlink(outside, link)
            except OSError:
                self.skipTest("symlink creation is not permitted")
            stage = os.path.join(root, "stage.txt")
            with open(stage, "wb") as stream:
                stream.write(b"unsafe")
            with self.assertRaises(ValueError):
                archive_safety.apply_file_transaction(
                    root, [("config/linked.txt", stage)], "aura-import-backups", "unit-test"
                )


if __name__ == "__main__":
    unittest.main()
