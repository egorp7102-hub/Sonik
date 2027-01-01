"""Обновление лаунчера из GitHub с сохранением прошлой версии для отката."""
import hashlib
import json
import os
import re
import shutil
import urllib.request

API_URL = "https://api.github.com/repos/egorp7102-hub/Sonik/contents/launcher?ref=main"
MAIN_FILE = "AuraLauncher.pyw"
ADDED_LIST = "added.json"
GIT_SHA_RE = re.compile(r"^[0-9a-f]{40}$", re.IGNORECASE)


def version_of(source):
    match = re.search(r'^APP_VERSION\s*=\s*"([\d.]+)"', source, re.MULTILINE)
    return tuple(int(x) for x in match.group(1).split(".")) if match else ()


def _get(url):
    if not isinstance(url, str) or not url.startswith("https://"):
        raise RuntimeError("Разрешена загрузка только по HTTPS")
    request = urllib.request.Request(url, headers={"User-Agent": "AuraLauncher"})
    with urllib.request.urlopen(request, timeout=30) as response:
        return response.read()


def _git_blob_sha(data):
    """Хеш содержимого в том же формате Git blob, который публикует GitHub Contents API."""
    header = b"blob " + str(len(data)).encode("ascii") + b"\0"
    return hashlib.sha1(header + data).hexdigest()


def download(get=_get):
    """Скачивает файлы лаунчера, сверяет Git blob SHA и проверяет синтаксис Python."""
    files = {}
    listing = json.loads(get(API_URL).decode("utf-8"))
    if not isinstance(listing, list):
        raise RuntimeError("GitHub вернул некорректный список файлов")
    for item in listing:
        name = item.get("name", "")
        if (item.get("type") != "file" or not re.fullmatch(r"\w+\.pyw?", name)
                or name.startswith("test_")):
            continue
        expected_sha = str(item.get("sha") or "")
        if not GIT_SHA_RE.fullmatch(expected_sha):
            raise RuntimeError(f"Для файла {name} отсутствует корректный Git SHA")
        url = item.get("download_url")
        data = get(url)
        if _git_blob_sha(data).lower() != expected_sha.lower():
            raise RuntimeError(f"SHA файла {name} не совпадает с данными GitHub")
        compile(data.decode("utf-8-sig"), name, "exec")
        files[name] = data
    if MAIN_FILE not in files:
        raise RuntimeError("В репозитории нет файла лаунчера")
    return files


def install(files, folder, backup):
    """Сохраняет текущие файлы в backup и ставит новые."""
    shutil.rmtree(backup, ignore_errors=True)
    os.makedirs(backup)
    added = []
    for name in files:
        current = os.path.join(folder, name)
        if os.path.isfile(current):
            shutil.copy2(current, os.path.join(backup, name))
        else:
            added.append(name)
    with open(os.path.join(backup, ADDED_LIST), "w", encoding="utf-8") as f:
        json.dump(added, f)
    try:
        for name, data in files.items():
            target = os.path.join(folder, name)
            with open(target + ".new", "wb") as f:
                f.write(data)
            os.replace(target + ".new", target)
    except OSError:
        rollback(folder, backup)
        raise


def has_backup(backup):
    return os.path.isfile(os.path.join(backup, MAIN_FILE))


def rollback(folder, backup):
    """Возвращает файлы, которые были до последнего обновления."""
    with open(os.path.join(backup, ADDED_LIST), encoding="utf-8") as f:
        added = json.load(f)
    for name in os.listdir(backup):
        if name != ADDED_LIST:
            shutil.copy2(os.path.join(backup, name), os.path.join(folder, name))
    for name in added:
        path = os.path.join(folder, os.path.basename(name))
        if os.path.isfile(path):
            os.remove(path)
