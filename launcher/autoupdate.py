"""Безопасная проверка и установка обновлений Aura Client.

Установочные EXE публикуются отдельными GitHub Releases с тегами launcher-vX.Y.
Перед установкой файл проверяется по SHA-256 из GitHub и по структуре Windows PE.
"""
import hashlib
import json
import os
import re
import shutil
import subprocess
import sys
import threading
import time
import urllib.request
from tkinter import messagebox

import updater

RELEASES_API = "https://api.github.com/repos/egorp7102-hub/Sonik/releases?per_page=100"
EXE_ASSET = "AuraClient.exe"
SHA256_RE = re.compile(r"^[0-9a-f]{64}$", re.IGNORECASE)
GITHUB_DIGEST_RE = re.compile(r"^sha256:([0-9a-f]{64})$", re.IGNORECASE)
LAUNCHER_TAG_RE = re.compile(r"^launcher-v(\d+(?:\.\d+){0,2})$", re.IGNORECASE)
HELPER_PREFIX = "AuraClient_UpdateHelper-"
MAX_UPDATE_BYTES = 512 * 1024 * 1024


def numbers(text):
    """Extract one to three numeric version components."""
    match = re.search(r"\d+(?:\.\d+){0,2}", str(text or ""))
    return tuple(int(part) for part in match.group(0).split(".")) if match else ()


def _version_key(text):
    parts = numbers(text)
    return parts + (0,) * (3 - len(parts))


def newer(latest, current):
    """True, если latest новее current: 6.10 новее 6.9."""
    a, b = numbers(latest), numbers(current)
    return bool(a) and _version_key(latest) > _version_key(current)


def exe_from_release(release, current):
    """(версия, ссылка, SHA-256, размер) только для опубликованного launcher release."""
    if not isinstance(release, dict) or release.get("draft") or release.get("prerelease"):
        return None
    tag = str(release.get("tag_name") or "")
    match = LAUNCHER_TAG_RE.fullmatch(tag)
    if not match:
        return None
    version = match.group(1)
    if not newer(version, current):
        return None

    for asset in release.get("assets") or []:
        if not isinstance(asset, dict) or asset.get("name") != EXE_ASSET:
            continue
        url = str(asset.get("browser_download_url") or "")
        digest_match = GITHUB_DIGEST_RE.fullmatch(str(asset.get("digest") or ""))
        try:
            size = int(asset.get("size") or 0)
        except (TypeError, ValueError):
            continue
        if (url.startswith("https://") and digest_match and 0 < size <= MAX_UPDATE_BYTES):
            return version, url, digest_match.group(1).lower(), size
    return None


def latest_launcher_release(releases, current):
    """Find the highest valid launcher-v release, ignoring unrelated client/mod releases."""
    if not isinstance(releases, list):
        raise RuntimeError("GitHub вернул некорректный список релизов")
    candidates = []
    for release in releases:
        found = exe_from_release(release, current)
        if found:
            candidates.append(found)
    return max(candidates, key=lambda item: _version_key(item[0]), default=None)


def _find(current, frozen):
    """Возвращает новую версию только после проверки метаданных GitHub."""
    if frozen:
        payload = json.loads(updater._get(RELEASES_API).decode("utf-8"))
        return latest_launcher_release(payload, current)
    files = updater.download()
    version = ".".join(map(str, updater.version_of(files[updater.MAIN_FILE].decode("utf-8-sig"))))
    return (version, files) if newer(version, current) else None


def _sha256_file(path):
    digest = hashlib.sha256()
    with open(path, "rb") as stream:
        for chunk in iter(lambda: stream.read(1024 * 1024), b""):
            digest.update(chunk)
    return digest.hexdigest()


def _is_pe_file(path):
    """Проверяет базовую структуру Windows PE, не запуская файл."""
    try:
        size = os.path.getsize(path)
        if size < 0x44:
            return False
        with open(path, "rb") as stream:
            if stream.read(2) != b"MZ":
                return False
            stream.seek(0x3C)
            raw_offset = stream.read(4)
            if len(raw_offset) != 4:
                return False
            pe_offset = int.from_bytes(raw_offset, "little")
            if pe_offset < 0x40 or pe_offset > size - 4:
                return False
            stream.seek(pe_offset)
            return stream.read(4) == b"PE\x00\x00"
    except OSError:
        return False


def _pending_paths(exe_path):
    exe_path = os.path.abspath(exe_path)
    if not exe_path.lower().endswith(".exe"):
        raise ValueError("Путь лаунчера должен оканчиваться на .exe")
    return exe_path[:-4] + ".new.exe", exe_path[:-4] + ".update.json"


def save_pending_update(exe_path, version, digest, size):
    """Запоминает версию проверенного скачанного EXE для установки сейчас или при следующем запуске."""
    if not isinstance(version, str) or not LAUNCHER_TAG_RE.fullmatch("launcher-v" + version):
        raise ValueError("Некорректная версия ожидаемого обновления")
    if not isinstance(digest, str) or not SHA256_RE.fullmatch(digest):
        raise ValueError("Некорректный SHA-256 ожидаемого обновления")
    if type(size) is not int or not 0 < size <= MAX_UPDATE_BYTES:
        raise ValueError("Некорректный размер ожидаемого обновления")

    new_file, metadata_path = _pending_paths(exe_path)
    if not os.path.isfile(new_file) or os.path.getsize(new_file) != size:
        raise RuntimeError("Скачанный файл отсутствует или имеет неверный размер")
    if not _is_pe_file(new_file) or _sha256_file(new_file).lower() != digest.lower():
        raise RuntimeError("Скачанный файл не прошёл повторную проверку")

    temporary = metadata_path + ".tmp"
    try:
        with open(temporary, "w", encoding="utf-8") as stream:
            json.dump(
                {"version": version, "sha256": digest.lower(), "size": size},
                stream,
                ensure_ascii=False,
            )
            stream.flush()
            os.fsync(stream.fileno())
        os.replace(temporary, metadata_path)
    finally:
        if os.path.exists(temporary):
            try:
                os.remove(temporary)
            except OSError:
                pass
    return new_file, metadata_path


def load_pending_update(exe_path, current):
    """Возвращает ранее скачанное обновление только если файл и его метаданные всё ещё совпадают."""
    new_file, metadata_path = _pending_paths(exe_path)
    try:
        if os.path.islink(new_file) or os.path.islink(metadata_path):
            return None
        if not os.path.isfile(metadata_path) or os.path.getsize(metadata_path) > 16 * 1024:
            return None
        with open(metadata_path, "r", encoding="utf-8") as stream:
            data = json.load(stream)
        version = data.get("version")
        digest = data.get("sha256")
        size = data.get("size")
        if (not isinstance(version, str)
                or not LAUNCHER_TAG_RE.fullmatch("launcher-v" + version)
                or not newer(version, current)
                or not isinstance(digest, str) or not SHA256_RE.fullmatch(digest)
                or type(size) is not int or not 0 < size <= MAX_UPDATE_BYTES):
            return None
        if (not os.path.isfile(new_file) or os.path.getsize(new_file) != size
                or not _is_pe_file(new_file)
                or _sha256_file(new_file).lower() != digest.lower()):
            return None
        return version, new_file, digest.lower(), size
    except (OSError, ValueError, TypeError, AttributeError):
        return None


def _download_exe(url, target, expected_sha256, expected_size=None):
    """Скачивает во временный файл и публикует его только после проверки SHA-256 и PE."""
    if not isinstance(url, str) or not url.startswith("https://"):
        raise RuntimeError("Разрешена загрузка обновления только по HTTPS")
    if not isinstance(expected_sha256, str) or not SHA256_RE.fullmatch(expected_sha256):
        raise RuntimeError("У обновления отсутствует корректный SHA-256 digest")
    if expected_size is not None and (
            type(expected_size) is not int or not 0 < expected_size <= MAX_UPDATE_BYTES):
        raise RuntimeError("GitHub указал некорректный размер обновления")

    target = os.path.abspath(target)
    if os.path.islink(target):
        raise RuntimeError("Нельзя сохранять обновление по символической ссылке")
    temporary = target + ".download"
    request = urllib.request.Request(url, headers={"User-Agent": "AuraLauncher"})
    try:
        with urllib.request.urlopen(request, timeout=60) as response:
            final_url = response.geturl()
            if not str(final_url).startswith("https://"):
                raise RuntimeError("Сервер перенаправил загрузку на небезопасный адрес")
            try:
                content_length = int(response.headers.get("Content-Length") or 0)
            except (TypeError, ValueError):
                content_length = 0
            if content_length < 0 or content_length > MAX_UPDATE_BYTES:
                raise RuntimeError("Размер обновления превышает безопасный лимит 512 МБ")
            with open(temporary, "wb") as output:
                received = 0
                while True:
                    chunk = response.read(256 * 1024)
                    if not chunk:
                        break
                    received += len(chunk)
                    if received > MAX_UPDATE_BYTES:
                        raise RuntimeError("Скачиваемый файл превышает безопасный лимит 512 МБ")
                    output.write(chunk)

        actual_size = os.path.getsize(temporary)
        required_size = int(expected_size or content_length or 0)
        if required_size and actual_size != required_size:
            raise RuntimeError("Размер обновления не совпадает с данными GitHub")
        if not _is_pe_file(temporary):
            raise RuntimeError("Загруженный файл не является корректным Windows EXE")
        actual_sha256 = _sha256_file(temporary)
        if actual_sha256.lower() != expected_sha256.lower():
            raise RuntimeError("SHA-256 обновления не совпадает с digest GitHub")
        os.replace(temporary, target)
        return actual_sha256
    finally:
        if os.path.exists(temporary):
            try:
                os.remove(temporary)
            except OSError:
                pass


def _write_update_log(path, message):
    try:
        with open(path + ".update.log", "a", encoding="utf-8") as stream:
            stream.write(time.strftime("%Y-%m-%d %H:%M:%S") + " " + str(message) + "\n")
    except OSError:
        pass


def cleanup_update_helpers(folder):
    """Удаляет оставшиеся копии помощника после завершения предыдущего обновления."""
    try:
        for name in os.listdir(folder):
            if name.startswith(HELPER_PREFIX) and name.lower().endswith(".exe"):
                try:
                    os.remove(os.path.join(folder, name))
                except OSError:
                    pass  # работающий helper удалится при следующем обычном запуске
    except OSError:
        pass


def run_update_helper(args):
    """Применяет обновление из отдельной копии EXE; не запускает cmd, BAT или PowerShell."""
    target = ""
    try:
        if os.name != "nt" or len(args) != 3:
            return 2
        expected_sha256, target_arg, new_file_arg = args
        if not SHA256_RE.fullmatch(str(expected_sha256)):
            raise RuntimeError("Некорректный SHA-256 для установки обновления")

        helper = os.path.abspath(sys.executable)
        target = os.path.abspath(target_arg)
        new_file = os.path.abspath(new_file_arg)
        helper_dir = os.path.normcase(os.path.dirname(helper))
        target_dir = os.path.normcase(os.path.dirname(target))
        new_dir = os.path.normcase(os.path.dirname(new_file))
        if not os.path.basename(helper).startswith(HELPER_PREFIX):
            raise RuntimeError("Запуск помощника обновления не подтверждён")
        if helper_dir != target_dir or target_dir != new_dir or os.path.normcase(helper) == os.path.normcase(target):
            raise RuntimeError("Файлы обновления должны находиться рядом с лаунчером")
        if not target.lower().endswith(".exe") or new_file.lower() != target[:-4].lower() + ".new.exe":
            raise RuntimeError("Недопустимые пути файлов обновления")
        if os.path.islink(target) or os.path.islink(new_file):
            raise RuntimeError("Символические ссылки для обновления запрещены")
        if not os.path.isfile(target) or not os.path.isfile(new_file):
            raise RuntimeError("Не найден текущий лаунчер или загруженное обновление")
        if not _is_pe_file(new_file) or _sha256_file(new_file).lower() != expected_sha256.lower():
            raise RuntimeError("Файл обновления не прошёл повторную проверку SHA-256")

        backup = target[:-4] + ".old.exe"
        deadline = time.monotonic() + 90
        while True:
            try:
                if os.path.lexists(backup):
                    if os.path.islink(backup) or not os.path.isfile(backup):
                        raise RuntimeError("Путь резервной копии занят небезопасным объектом")
                    os.remove(backup)
                # На Windows эта операция повторяется, пока старый процесс не освободит EXE.
                os.replace(target, backup)
                break
            except PermissionError:
                if time.monotonic() >= deadline:
                    raise RuntimeError("Не удалось дождаться закрытия Aura Client")
                time.sleep(0.5)
            except OSError as exc:
                if getattr(exc, "winerror", None) in (5, 32, 33) and time.monotonic() < deadline:
                    time.sleep(0.5)
                    continue
                raise

        try:
            os.replace(new_file, target)
            if not _is_pe_file(target) or _sha256_file(target).lower() != expected_sha256.lower():
                raise RuntimeError("Проверка установленного EXE не пройдена")
            subprocess.Popen(
                [target],
                cwd=os.path.dirname(target),
                close_fds=True,
                creationflags=getattr(subprocess, "CREATE_NO_WINDOW", 0),
            )
            metadata_path = target[:-4] + ".update.json"
            try:
                if os.path.isfile(metadata_path) and not os.path.islink(metadata_path):
                    os.remove(metadata_path)
            except OSError:
                pass
        except Exception:
            if os.path.exists(target):
                try:
                    os.replace(target, new_file)
                except OSError:
                    pass
            os.replace(backup, target)
            raise

        _write_update_log(target, "Update installed; previous executable saved as " + backup)
        return 0
    except Exception as exc:
        if target:
            _write_update_log(target, "Update failed: " + str(exc))
        return 1


def _swap_exe(root, new_file, expected_sha256):
    """Запускает временную копию лаунчера как помощник замены без BAT-файла."""
    exe = os.path.abspath(sys.executable)
    expected_new_file = exe[:-4] + ".new.exe"
    if os.path.normcase(os.path.abspath(new_file)) != os.path.normcase(expected_new_file):
        raise RuntimeError("Путь скачанного обновления не совпадает с ожидаемым")
    if not SHA256_RE.fullmatch(str(expected_sha256)) or _sha256_file(new_file).lower() != expected_sha256.lower():
        raise RuntimeError("Обновление не прошло проверку SHA-256 перед установкой")

    helper = os.path.join(os.path.dirname(exe), HELPER_PREFIX + str(os.getpid()) + ".exe")
    shutil.copy2(exe, helper)
    env = dict(os.environ, PYINSTALLER_RESET_ENVIRONMENT="1")
    try:
        subprocess.Popen(
            [helper, "--aura-update-helper", expected_sha256, exe, os.path.abspath(new_file)],
            cwd=os.path.dirname(exe),
            env=env,
            close_fds=True,
            creationflags=getattr(subprocess, "CREATE_NO_WINDOW", 0),
        )
    except Exception:
        try:
            os.remove(helper)
        except OSError:
            pass
        raise
    root.destroy()


def start(root, current, base_dir, data_dir, delay=2500):
    """Проверяет GitHub при запуске, скачивает обновление в фоне и предлагает перезапуск."""
    frozen = getattr(sys, "frozen", False)
    if frozen and os.name != "nt":
        return
    exe_path = os.path.abspath(sys.executable) if frozen else ""
    if frozen:
        cleanup_update_helpers(os.path.dirname(exe_path))

    def later(action):
        try:
            root.after(0, action)
        except Exception:
            pass

    def offer_install(version, new_file, digest, _size):
        prompt = (
            f"Обновление Aura {version} уже скачано и проверено.\n"
            f"Сейчас установлена версия {current}.\n\n"
            "Перезапустить Aura и установить обновление сейчас?\n"
            "Если выбрать «Нет», обновление останется сохранённым до следующего запуска."
        )
        if not messagebox.askyesno("Обновление Aura готово", prompt, parent=root):
            return
        try:
            _swap_exe(root, new_file, digest)
        except Exception as exc:
            messagebox.showerror("Обновление Aura", f"Не удалось установить обновление: {exc}", parent=root)

    def update_source(payload, version):
        if not messagebox.askyesno(
                "Обновление Aura",
                f"Вышла новая версия {version} (у тебя {current}).\nОбновить исходники лаунчера?",
                parent=root):
            return
        try:
            updater.install(payload, base_dir, os.path.join(data_dir, "launcher_backup"))
        except OSError as exc:
            messagebox.showerror("Обновление", f"Не удалось обновить: {exc}", parent=root)
            return
        subprocess.Popen([sys.executable, os.path.join(base_dir, updater.MAIN_FILE)], cwd=base_dir)
        root.destroy()

    def check():
        if frozen:
            pending = load_pending_update(exe_path, current)
            if pending:
                later(lambda p=pending: offer_install(*p))
                return

        try:
            found = _find(current, frozen)
        except Exception as exc:
            if frozen:
                _write_update_log(exe_path, "Release check failed: " + str(exc))
            return
        if not found:
            return

        if not frozen:
            version, payload = found
            later(lambda: update_source(payload, version))
            return

        version, url, digest, size = found
        new_file, _metadata_path = _pending_paths(exe_path)

        def fetch():
            try:
                _download_exe(url, new_file, digest, size)
                save_pending_update(exe_path, version, digest, size)
                _write_update_log(exe_path, f"Downloaded and verified launcher-v{version}")
            except Exception as exc:
                _write_update_log(exe_path, f"Download failed for launcher-v{version}: {exc}")
                error_text = f"Не удалось скачать или проверить Aura {version}: {exc}"
                later(lambda: messagebox.showerror("Обновление Aura", error_text, parent=root))
                return
            pending = (version, new_file, digest, size)
            later(lambda p=pending: offer_install(*p))

        threading.Thread(target=fetch, daemon=True).start()

    root.after(delay, lambda: threading.Thread(target=check, daemon=True).start())
