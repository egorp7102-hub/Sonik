"""Aura Cloud folder sync shared by the launcher and in-game client.

Cloud authentication is delegated to the official OneDrive/Google Drive sync
application. Aura never asks for or stores the provider account password.
"""
import hashlib
import json
import os
import re
import shutil
import time
import uuid
import zipfile

CLOUD_FOLDER_NAME = "AuraCloud"
CLOUD_MARKER = ".aura-cloud-root"
CLOUD_SCHEMA = 1
MAX_SETTINGS_BYTES = 10 * 1024 * 1024
MAX_BACKUP_BYTES = 2 * 1024 * 1024 * 1024


def _atomic_write(path, data):
    folder = os.path.dirname(path)
    os.makedirs(folder, exist_ok=True)
    temp = path + ".part-" + uuid.uuid4().hex
    try:
        with open(temp, "wb") as stream:
            stream.write(data)
            stream.flush()
            os.fsync(stream.fileno())
        os.replace(temp, path)
    finally:
        try:
            if os.path.exists(temp):
                os.remove(temp)
        except OSError:
            pass


def _assert_real_directory(path):
    absolute = os.path.abspath(os.path.expanduser(path))
    if os.path.islink(absolute):
        raise ValueError("Папка Aura Cloud не может быть символической ссылкой")
    if not os.path.isdir(absolute):
        raise ValueError("Папка облачного диска не найдена или ещё не подключена")
    return os.path.realpath(absolute)


def ensure_cloud_root(selected_folder):
    """Create/validate the shared AuraCloud folder inside a provider-synced directory."""
    selected = _assert_real_directory(selected_folder)
    if os.path.basename(selected).casefold() == CLOUD_FOLDER_NAME.casefold():
        root = selected
    else:
        root = os.path.join(selected, CLOUD_FOLDER_NAME)
        if os.path.lexists(root) and os.path.islink(root):
            raise ValueError("Папка AuraCloud является символической ссылкой")
        os.makedirs(root, exist_ok=True)
    marker = os.path.join(root, CLOUD_MARKER)
    expected = f"Aura Cloud folder schema {CLOUD_SCHEMA}\n".encode("utf-8")
    if os.path.exists(marker):
        if os.path.islink(marker) or not os.path.isfile(marker):
            raise ValueError("Файл-маркер Aura Cloud повреждён")
        with open(marker, "rb") as stream:
            actual = stream.read(256)
        if actual != expected:
            raise ValueError("Выбрана папка с несовместимым маркером Aura Cloud")
    else:
        _atomic_write(marker, expected)
    for name in ("snapshots", "backups"):
        path = os.path.join(root, name)
        if os.path.lexists(path) and os.path.islink(path):
            raise ValueError(f"Папка Aura Cloud/{name} является символической ссылкой")
        os.makedirs(path, exist_ok=True)
    return root


def write_game_cloud_link(game_dir, cloud_root):
    """Tell the Fabric mod where the provider-synced AuraCloud folder is mounted."""
    root = _assert_real_directory(cloud_root)
    marker = os.path.join(root, CLOUD_MARKER)
    if not os.path.isfile(marker) or os.path.islink(marker):
        raise ValueError("Папка Aura Cloud не прошла проверку")
    config_dir = os.path.join(os.path.abspath(game_dir), "config")
    if os.path.islink(config_dir):
        raise ValueError("Папка config Minecraft является символической ссылкой")
    os.makedirs(config_dir, exist_ok=True)
    payload = {
        "schema": CLOUD_SCHEMA,
        "root": root,
        "providerAuth": "managed-by-provider-app",
        "marker": CLOUD_MARKER,
    }
    path = os.path.join(config_dir, "aura-cloud.json")
    _atomic_write(path, json.dumps(payload, ensure_ascii=False, indent=2).encode("utf-8"))
    try:
        if os.name != "nt":
            os.chmod(path, 0o600)
    except OSError:
        pass
    return path


def _load_device_id(device_id_file):
    folder = os.path.dirname(os.path.abspath(device_id_file))
    os.makedirs(folder, exist_ok=True)
    try:
        with open(device_id_file, "r", encoding="ascii") as stream:
            value = stream.read(80).strip()
        if re.fullmatch(r"[0-9a-f]{32}", value):
            return value
    except OSError:
        pass
    value = uuid.uuid4().hex
    _atomic_write(device_id_file, (value + "\n").encode("ascii"))
    try:
        if os.name != "nt":
            os.chmod(device_id_file, 0o600)
    except OSError:
        pass
    return value


def _validate_settings_payload(payload):
    if not isinstance(payload, str):
        raise ValueError("В облачной копии отсутствует содержимое настроек")
    encoded = payload.encode("utf-8")
    if not encoded or len(encoded) > MAX_SETTINGS_BYTES:
        raise ValueError("Размер облачной копии настроек некорректен")
    try:
        value = json.loads(payload)
    except (ValueError, TypeError) as exc:
        raise ValueError("Облачная копия содержит повреждённый JSON") from exc
    if not isinstance(value, dict) or not any(
        key in value for key in ("fps", "marker", "crosshairRows", "minimap")
    ):
        raise ValueError("Это не файл настроек Aura Client")
    return encoded


def read_snapshot(path):
    if os.path.islink(path) or not os.path.isfile(path):
        raise ValueError("Файл облачной копии отсутствует или небезопасен")
    if os.path.getsize(path) > MAX_SETTINGS_BYTES + 1024 * 1024:
        raise ValueError("Файл облачной копии слишком большой")
    with open(path, "r", encoding="utf-8") as stream:
        data = json.load(stream)
    if not isinstance(data, dict) or data.get("schema") != CLOUD_SCHEMA:
        raise ValueError("Неизвестный формат облачной копии")
    payload = data.get("payload")
    encoded = _validate_settings_payload(payload)
    expected = hashlib.sha256(encoded).hexdigest()
    if not isinstance(data.get("sha256"), str) or data["sha256"].lower() != expected:
        raise ValueError("Контрольная сумма облачной копии не совпала")
    if not isinstance(data.get("createdAt"), int) or data["createdAt"] <= 0:
        raise ValueError("В облачной копии некорректная дата")
    if not re.fullmatch(r"[0-9a-f]{32}", str(data.get("id", ""))):
        raise ValueError("В облачной копии некорректный идентификатор")
    return data


def list_snapshots(cloud_root):
    root = _assert_real_directory(cloud_root)
    marker = os.path.join(root, CLOUD_MARKER)
    if not os.path.isfile(marker) or os.path.islink(marker):
        raise ValueError("Папка не распознана как Aura Cloud")
    folder = os.path.join(root, "snapshots")
    if os.path.islink(folder):
        raise ValueError("Папка облачных копий является символической ссылкой")
    os.makedirs(folder, exist_ok=True)
    snapshots = []
    with os.scandir(folder) as entries:
        for entry in entries:
            if entry.is_symlink() or not entry.is_file(follow_symlinks=False):
                continue
            if not entry.name.startswith("settings-") or not entry.name.endswith(".json"):
                continue
            try:
                snapshot = read_snapshot(entry.path)
                snapshot["_path"] = entry.path
                snapshots.append(snapshot)
            except (OSError, ValueError, TypeError):
                continue
    snapshots.sort(key=lambda item: (item["createdAt"], item["id"]), reverse=True)
    return snapshots


def publish_settings_snapshot(cloud_root, config_file, minecraft_version, device_id_file):
    """Publish an immutable, checksummed Aura config snapshot to the shared cloud folder."""
    root = _assert_real_directory(cloud_root)
    marker = os.path.join(root, CLOUD_MARKER)
    if not os.path.isfile(marker) or os.path.islink(marker):
        raise ValueError("Папка не распознана как Aura Cloud")
    if os.path.islink(config_file) or not os.path.isfile(config_file):
        raise ValueError("Локальный aura.json не найден")
    size = os.path.getsize(config_file)
    if size <= 0 or size > MAX_SETTINGS_BYTES:
        raise ValueError("Размер aura.json некорректен или превышает 10 МБ")
    with open(config_file, "r", encoding="utf-8") as stream:
        payload = stream.read(MAX_SETTINGS_BYTES + 1)
    payload_bytes = _validate_settings_payload(payload)
    device_id = _load_device_id(device_id_file)
    created = int(time.time() * 1000)
    snapshot_id = uuid.uuid4().hex
    envelope = {
        "schema": CLOUD_SCHEMA,
        "id": snapshot_id,
        "createdAt": created,
        "deviceId": device_id,
        "minecraftVersion": str(minecraft_version),
        "payload": payload,
        "sha256": hashlib.sha256(payload_bytes).hexdigest(),
    }
    name = f"settings-{created}-{device_id[:8]}-{snapshot_id}.json"
    destination = os.path.join(root, "snapshots", name)
    _atomic_write(destination, json.dumps(envelope, ensure_ascii=False, separators=(",", ":")).encode("utf-8"))
    # Read-after-write validation avoids reporting a successful sync for a truncated file.
    verified = read_snapshot(destination)
    if verified["id"] != snapshot_id:
        raise OSError("Не удалось проверить сохранённую облачную копию")
    return destination


def latest_snapshot(cloud_root):
    snapshots = list_snapshots(cloud_root)
    return snapshots[0] if snapshots else None


def sync_backup_archive(cloud_root, source):
    """Copy a ZIP backup into AuraCloud/backups with a SHA-256 sidecar."""
    root = _assert_real_directory(cloud_root)
    if os.path.islink(source) or not os.path.isfile(source):
        raise ValueError("Архив резервной копии не найден")
    size = os.path.getsize(source)
    if size <= 0 or size > MAX_BACKUP_BYTES:
        raise ValueError("Размер ZIP-архива некорректен или превышает 2 ГБ")
    # Do not publish arbitrary files under the backup name.
    with zipfile.ZipFile(source, "r") as archive:
        if archive.testzip() is not None:
            raise ValueError("ZIP-архив резервной копии повреждён")
        if len(archive.infolist()) > 50000:
            raise ValueError("В резервной копии слишком много файлов")
    digest = hashlib.sha256()
    name = os.path.basename(source)
    stamp = time.strftime("%Y%m%d-%H%M%S")
    destination_name = f"{stamp}-{uuid.uuid4().hex[:8]}-{name}"
    backups = os.path.join(root, "backups")
    if os.path.islink(backups):
        raise ValueError("Папка облачных резервных копий является символической ссылкой")
    os.makedirs(backups, exist_ok=True)
    destination = os.path.join(backups, destination_name)
    temporary = destination + ".part-" + uuid.uuid4().hex
    try:
        with open(source, "rb") as src, open(temporary, "wb") as dst:
            for chunk in iter(lambda: src.read(1024 * 1024), b""):
                digest.update(chunk)
                dst.write(chunk)
            dst.flush()
            os.fsync(dst.fileno())
        if os.path.getsize(temporary) != size:
            raise OSError("Архив скопирован не полностью")
        shutil.copy2(source, destination) if False else os.replace(temporary, destination)
        sidecar = {
            "schema": CLOUD_SCHEMA,
            "file": destination_name,
            "size": size,
            "sha256": digest.hexdigest(),
            "createdAt": int(time.time() * 1000),
        }
        _atomic_write(
            destination + ".json",
            json.dumps(sidecar, ensure_ascii=False, indent=2).encode("utf-8"),
        )
        if sha256_file(destination) != sidecar["sha256"]:
            raise OSError("Контрольная сумма облачного ZIP не совпала после копирования")
    finally:
        try:
            if os.path.exists(temporary):
                os.remove(temporary)
        except OSError:
            pass
    return destination


def sha256_file(path):
    digest = hashlib.sha256()
    with open(path, "rb") as stream:
        for chunk in iter(lambda: stream.read(1024 * 1024), b""):
            digest.update(chunk)
    return digest.hexdigest()
