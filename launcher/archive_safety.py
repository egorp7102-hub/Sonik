"""Safe archive validation and crash-safe file transactions for Aura Launcher.

This module intentionally uses only the Python standard library so the same
checks run in the Windows and Linux launcher build pipelines.
"""
import hashlib
import json
import os
import re
import shutil
import time
import uuid

MANIFEST_NAME = ".aura-backup-manifest.json"
MAX_ARCHIVE_ENTRIES = 20000
MAX_FILE_SIZE = 200 * 1024 * 1024
MAX_TOTAL_SIZE = 1024 * 1024 * 1024
MAX_COMPRESSION_RATIO = 200


def normalize_relative_path(value, allowed_roots=None):
    """Normalize and validate a path coming from an untrusted archive/manifest."""
    if not isinstance(value, str) or not value or "\x00" in value:
        raise ValueError("Пустой или некорректный путь в архиве")
    raw = value.replace("\\", "/")
    if raw.startswith("/") or raw.startswith("//") or re.match(r"^[A-Za-z]:", raw):
        raise ValueError("Абсолютные пути в архиве запрещены")
    parts = raw.rstrip("/").split("/")
    if not parts or any(part in ("", ".", "..") for part in parts):
        raise ValueError("В архиве найден небезопасный путь")
    for part in parts:
        if any(char in part for char in '<>:"|?*') or part.endswith((".", " ")):
            raise ValueError("В архиве найдено недопустимое имя файла")
        if re.fullmatch(r"(CON|PRN|AUX|NUL|COM[1-9]|LPT[1-9])", part, re.IGNORECASE):
            raise ValueError("В архиве найдено зарезервированное имя файла")
    normalized = "/".join(parts)
    if allowed_roots is not None:
        allowed = {str(item).casefold() for item in allowed_roots}
        if parts[0].casefold() not in allowed:
            raise ValueError(f"Путь за пределами разрешённых папок: {parts[0]}")
    return normalized


def _real_game_path(game_root, relative_path):
    root = os.path.realpath(os.path.abspath(game_root))
    relative = normalize_relative_path(relative_path)
    target = os.path.abspath(os.path.join(root, *relative.split("/")))
    try:
        if os.path.commonpath((root, target)) != root:
            raise ValueError("Путь выходит за пределы папки Minecraft")
    except ValueError as exc:
        raise ValueError("Путь выходит за пределы папки Minecraft") from exc
    current = root
    parts = relative.split("/")
    for part in parts[:-1]:
        current = os.path.join(current, part)
        if os.path.islink(current):
            raise ValueError("Символические ссылки внутри папки Minecraft запрещены")
        if os.path.exists(current) and not os.path.isdir(current):
            raise ValueError("На пути установки уже находится файл вместо папки")
    if os.path.islink(target):
        raise ValueError("Нельзя заменять символическую ссылку")
    if os.path.lexists(target) and not os.path.isfile(target):
        raise ValueError("Нельзя безопасно заменить папку или специальный файл")
    return root, target, relative


def sha256_file(path):
    digest = hashlib.sha256()
    with open(path, "rb") as stream:
        for chunk in iter(lambda: stream.read(1024 * 1024), b""):
            digest.update(chunk)
    return digest.hexdigest()


def validate_zip_archive(archive, allowed_roots=None, max_entries=MAX_ARCHIVE_ENTRIES,
                         max_file_size=MAX_FILE_SIZE, max_total_size=MAX_TOTAL_SIZE,
                         max_ratio=MAX_COMPRESSION_RATIO):
    """Validate every central-directory member and its CRC before extraction."""
    members = archive.infolist()
    if len(members) > max_entries:
        raise ValueError(f"В архиве слишком много элементов (лимит {max_entries})")
    bad_member = archive.testzip()
    if bad_member is not None:
        raise ValueError(f"Повреждён файл в ZIP-архиве: {bad_member}")
    total = 0
    seen = set()
    validated = []
    for member in members:
        relative = normalize_relative_path(member.filename, allowed_roots)
        key = relative.casefold()
        if key in seen:
            raise ValueError(f"В архиве повторяется путь: {relative}")
        seen.add(key)
        if member.flag_bits & 0x1:
            raise ValueError("Зашифрованные ZIP-файлы не поддерживаются")
        mode = (member.external_attr >> 16) & 0o170000
        if mode == 0o120000:
            raise ValueError("Символические ссылки в ZIP-архиве запрещены")
        if mode not in (0, 0o040000, 0o100000):
            raise ValueError("Специальные файлы в ZIP-архиве запрещены")
        if member.file_size < 0 or member.compress_size < 0:
            raise ValueError("В архиве указаны некорректные размеры")
        if not member.is_dir() and member.file_size > max_file_size:
            raise ValueError(f"Файл {relative} превышает лимит размера")
        total += member.file_size
        if total > max_total_size:
            raise ValueError("Общий размер распаковки превышает безопасный лимит")
        if member.file_size and member.compress_size == 0:
            raise ValueError("В архиве найден подозрительный сжатый файл")
        if member.compress_size and member.file_size / member.compress_size > max_ratio:
            raise ValueError("В архиве обнаружена подозрительная степень сжатия")
        validated.append((member, relative))
    return validated


def _atomic_replace(source, destination):
    os.replace(source, destination)


def _write_manifest(path, data):
    temporary = path + ".tmp-" + uuid.uuid4().hex
    try:
        with open(temporary, "w", encoding="utf-8") as stream:
            json.dump(data, stream, ensure_ascii=False, indent=2)
            stream.flush()
            os.fsync(stream.fileno())
        _atomic_replace(temporary, path)
    finally:
        if os.path.exists(temporary):
            os.remove(temporary)


def apply_file_transaction(game_root, staged_files, backup_parent, backup_label):
    """Apply staged replacements/deletions, preserving every original before the first write.

    staged_files contains (relative_path, staged_source_or_None). None means delete.
    The backup manifest records files that did not exist before the transaction too.
    """
    root = os.path.realpath(os.path.abspath(game_root))
    backup_parent_abs = os.path.abspath(os.path.join(root, backup_parent))
    try:
        if os.path.commonpath((root, backup_parent_abs)) != root:
            raise ValueError("Папка резервных копий должна находиться внутри Minecraft")
    except ValueError as exc:
        raise ValueError("Папка резервных копий должна находиться внутри Minecraft") from exc
    if os.path.islink(backup_parent_abs):
        raise ValueError("Папка резервных копий не может быть символической ссылкой")

    normalized_files = []
    seen = set()
    total_staged = 0
    for relative, staged_source in staged_files:
        _, target, normalized = _real_game_path(root, relative)
        key = normalized.casefold()
        if key in seen:
            raise ValueError(f"Повторяющийся путь назначения: {normalized}")
        seen.add(key)
        if staged_source is not None:
            if os.path.islink(staged_source) or not os.path.isfile(staged_source):
                raise ValueError(f"Подготовленный файл отсутствует или небезопасен: {normalized}")
            staged_size = os.path.getsize(staged_source)
            total_staged += staged_size
            if total_staged > MAX_TOTAL_SIZE:
                raise ValueError("Общий размер подготовленных файлов превышает лимит 1 ГБ")
        normalized_files.append((normalized, target, staged_source))

    os.makedirs(backup_parent_abs, exist_ok=True)
    stamp = time.strftime("%Y%m%d-%H%M%S")
    backup_root = os.path.join(backup_parent_abs, f"{backup_label}-{stamp}-{uuid.uuid4().hex[:8]}")
    os.makedirs(backup_root, exist_ok=False)
    entries = []
    # The full recovery point is completed before any Minecraft file is changed.
    try:
        for relative, target, _ in normalized_files:
            existed = os.path.isfile(target)
            entry = {"path": relative, "existed": existed}
            if existed:
                saved = os.path.join(backup_root, *relative.split("/"))
                os.makedirs(os.path.dirname(saved), exist_ok=True)
                shutil.copy2(target, saved)
                entry["size"] = os.path.getsize(saved)
                entry["sha256"] = sha256_file(saved)
            entries.append(entry)
        manifest = {
            "format": 1, "kind": "aura-file-transaction", "state": "prepared",
            "created": int(time.time()), "created_ns": time.time_ns(), "files": entries,
        }
        _write_manifest(os.path.join(backup_root, MANIFEST_NAME), manifest)
    except Exception:
        shutil.rmtree(backup_root, ignore_errors=True)
        raise

    try:
        # The prepared manifest and original copies are durable before the first replacement.
        for relative, target, staged_source in normalized_files:
            os.makedirs(os.path.dirname(target), exist_ok=True)
            _real_game_path(root, relative)
            if staged_source is None:
                if os.path.exists(target):
                    os.remove(target)
                continue
            temporary = target + ".aura-part-" + uuid.uuid4().hex
            try:
                shutil.copy2(staged_source, temporary)
                if os.path.getsize(temporary) != os.path.getsize(staged_source):
                    raise OSError(f"Неполная подготовка файла: {relative}")
                _atomic_replace(temporary, target)
            finally:
                if os.path.exists(temporary):
                    os.remove(temporary)
        manifest["state"] = "committed"
        _write_manifest(os.path.join(backup_root, MANIFEST_NAME), manifest)
        return backup_root, len(normalized_files)
    except Exception as original_error:
        rollback_errors = []
        for entry in reversed(entries):
            try:
                _, target, relative = _real_game_path(root, entry["path"])
                if entry["existed"]:
                    saved = os.path.join(backup_root, *relative.split("/"))
                    if (not os.path.isfile(saved) or os.path.getsize(saved) != entry.get("size")
                            or sha256_file(saved) != entry.get("sha256")):
                        raise OSError(f"Не удалось проверить оригинал: {relative}")
                    os.makedirs(os.path.dirname(target), exist_ok=True)
                    temporary = target + ".aura-rollback-" + uuid.uuid4().hex
                    try:
                        shutil.copy2(saved, temporary)
                        _atomic_replace(temporary, target)
                    finally:
                        if os.path.exists(temporary):
                            os.remove(temporary)
                elif os.path.exists(target):
                    os.remove(target)
            except Exception as rollback_error:
                rollback_errors.append(str(rollback_error))
        manifest["state"] = "rolled_back" if not rollback_errors else "rollback_incomplete"
        manifest["rollback_errors"] = rollback_errors[:20]
        try:
            _write_manifest(os.path.join(backup_root, MANIFEST_NAME), manifest)
        except Exception:
            pass
        if rollback_errors:
            raise RuntimeError(
                f"{original_error}; автоматический откат завершился не полностью: "
                + "; ".join(rollback_errors[:3])
            ) from original_error
        raise


def restore_file_transaction(game_root, backup_dir, safety_parent="aura-restore-safety",
                             backup_parent="aura-import-backups"):
    """Restore a saved import snapshot, verifying every original before changing files."""
    root = os.path.realpath(os.path.abspath(game_root))
    raw_selected = os.path.abspath(backup_dir)
    if os.path.islink(raw_selected):
        raise ValueError("Папка резервной копии не может быть символической ссылкой")
    selected = os.path.realpath(raw_selected)
    if backup_parent not in ("aura-import-backups", "aura-restore-safety", "aura-recovery-points"):
        raise ValueError("Недопустимая папка источника резервной копии")
    backup_base = os.path.join(root, backup_parent)
    if os.path.islink(backup_base):
        raise ValueError("Папка aura-import-backups не может быть символической ссылкой")
    expected_parent = os.path.realpath(backup_base)
    try:
        if os.path.dirname(selected) != expected_parent or selected == expected_parent:
            raise ValueError("Выбери одну папку резервной копии внутри aura-import-backups")
    except ValueError as exc:
        raise ValueError("Выбери одну папку резервной копии внутри aura-import-backups") from exc
    if os.path.islink(selected) or not os.path.isdir(selected):
        raise ValueError("Папка резервной копии отсутствует или является символической ссылкой")

    manifest_path = os.path.join(selected, MANIFEST_NAME)
    if os.path.islink(manifest_path):
        raise ValueError("Манифест резервной копии не может быть символической ссылкой")
    stage_root = os.path.join(root, ".aura-restore-stage-" + uuid.uuid4().hex)
    staged = []
    original_manifest = None
    try:
        if os.path.isfile(manifest_path):
            if os.path.getsize(manifest_path) > 16 * 1024 * 1024:
                raise ValueError("Манифест резервной копии слишком большой")
            with open(manifest_path, "r", encoding="utf-8") as stream:
                original_manifest = json.load(stream)
            if (not isinstance(original_manifest, dict)
                    or original_manifest.get("format") != 1
                    or not isinstance(original_manifest.get("files"), list)
                    or original_manifest.get("state") not in ("prepared", "committed", "rollback_incomplete")):
                raise ValueError("Манифест резервной копии повреждён или имеет неизвестный формат")
            seen = set()
            for entry in original_manifest["files"]:
                if not isinstance(entry, dict) or not isinstance(entry.get("existed"), bool):
                    raise ValueError("Некорректная запись в резервной копии")
                relative = normalize_relative_path(entry.get("path"))
                _real_game_path(root, relative)
                if relative.casefold() in seen:
                    raise ValueError("В резервной копии повторяется путь")
                seen.add(relative.casefold())
                saved = os.path.join(selected, *relative.split("/"))
                cursor = selected
                for component in relative.split("/"):
                    cursor = os.path.join(cursor, component)
                    if os.path.islink(cursor):
                        raise ValueError(f"В резервной копии обнаружена символическая ссылка: {relative}")
                try:
                    if os.path.commonpath((selected, os.path.realpath(saved))) != selected:
                        raise ValueError(f"Путь резервной копии выходит за пределы папки: {relative}")
                except ValueError as exc:
                    raise ValueError(f"Небезопасный путь резервной копии: {relative}") from exc
                if entry["existed"]:
                    if (not os.path.isfile(saved)
                            or os.path.getsize(saved) != entry.get("size")
                            or sha256_file(saved) != entry.get("sha256")):
                        raise ValueError(f"Резервная копия повреждена: {relative}")
                    destination = os.path.join(stage_root, *relative.split("/"))
                    os.makedirs(os.path.dirname(destination), exist_ok=True)
                    shutil.copy2(saved, destination)
                    staged.append((relative, destination))
                else:
                    staged.append((relative, None))
            if not staged:
                raise ValueError("В резервной копии нет файлов для восстановления")
        else:
            # Compatibility with older Aura imports that predate integrity manifests.
            for current, dirs, files in os.walk(selected, followlinks=False):
                if any(os.path.islink(os.path.join(current, name)) for name in dirs):
                    raise ValueError("В старой резервной копии найдена символическая ссылка на папку")
                dirs[:] = list(dirs)
                for name in files:
                    source = os.path.join(current, name)
                    if os.path.islink(source) or not os.path.isfile(source):
                        raise ValueError("В старой резервной копии найден небезопасный файл")
                    relative = os.path.relpath(source, selected).replace(os.sep, "/")
                    relative = normalize_relative_path(relative)
                    _real_game_path(root, relative)
                    if os.path.getsize(source) > MAX_TOTAL_SIZE:
                        raise ValueError(f"Старый файл резервной копии слишком большой: {relative}")
                    destination = os.path.join(stage_root, *relative.split("/"))
                    os.makedirs(os.path.dirname(destination), exist_ok=True)
                    shutil.copy2(source, destination)
                    staged.append((relative, destination))
                    if len(staged) > MAX_ARCHIVE_ENTRIES:
                        raise ValueError("В старой резервной копии слишком много файлов")
            if not staged:
                raise ValueError("В выбранной копии нет файлов для восстановления")

        safety_path, count = apply_file_transaction(root, staged, safety_parent, "before-restore")
        if original_manifest is not None:
            original_manifest["state"] = "restored"
            original_manifest["restored_at"] = int(time.time())
            original_manifest["restore_safety"] = os.path.relpath(safety_path, root).replace(os.sep, "/")
            _write_manifest(manifest_path, original_manifest)
        return count, safety_path
    finally:
        shutil.rmtree(stage_root, ignore_errors=True)

def recover_prepared_transactions(game_root):
    """Recover transactions left in prepared state after a crash or forced shutdown."""
    root = os.path.realpath(os.path.abspath(game_root))
    pending = []
    errors = []
    for parent_name in ("aura-import-backups", "aura-restore-safety", "aura-recovery-points"):
        parent = os.path.join(root, parent_name)
        if os.path.islink(parent):
            errors.append(f"{parent_name}: папка является символической ссылкой")
            continue
        if not os.path.isdir(parent):
            continue
        try:
            with os.scandir(parent) as entries:
                for entry in entries:
                    if not entry.is_dir(follow_symlinks=False) or entry.is_symlink():
                        continue
                    manifest_path = os.path.join(entry.path, MANIFEST_NAME)
                    if os.path.islink(manifest_path) or not os.path.isfile(manifest_path):
                        continue
                    try:
                        if os.path.getsize(manifest_path) > 16 * 1024 * 1024:
                            raise ValueError("манифест слишком большой")
                        with open(manifest_path, "r", encoding="utf-8") as stream:
                            manifest = json.load(stream)
                        if not isinstance(manifest, dict):
                            raise ValueError("неверный манифест")
                        if manifest.get("state") in ("prepared", "rollback_incomplete"):
                            precise_created = manifest.get("created_ns")
                            if not isinstance(precise_created, int) or precise_created < 0:
                                precise_created = os.stat(manifest_path).st_mtime_ns
                            pending.append((
                                precise_created,
                                parent_name,
                                entry.path,
                            ))
                    except (OSError, ValueError, TypeError) as exc:
                        errors.append(f"{entry.name}: {exc}")
        except OSError as exc:
            errors.append(f"{parent_name}: {exc}")

    recovered = []
    recovered_files = 0
    # Newer unfinished transactions are undone first, preserving the state before all of them.
    for _created, parent_name, folder in sorted(pending, reverse=True):
        try:
            count, safety_path = restore_file_transaction(
                root, folder, safety_parent="aura-recovery-points", backup_parent=parent_name
            )
            recovered.append(folder)
            recovered_files += count
        except (OSError, ValueError, RuntimeError) as exc:
            errors.append(f"{os.path.basename(folder)}: {exc}")
    return {"transactions": recovered, "files": recovered_files, "errors": errors}
