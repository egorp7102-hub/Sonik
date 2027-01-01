"""Безопасная проверка и установка обновлений Aura Client.

Для EXE используется SHA-256 digest, опубликованный GitHub для release asset.
Замена работающего EXE выполняется отдельной копией лаунчера, без BAT/cmd-скрипта.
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

RELEASE_API = "https://api.github.com/repos/egorp7102-hub/Sonik/releases/latest"
EXE_ASSET = "AuraClient.exe"
SHA256_RE = re.compile(r"^[0-9a-f]{64}$", re.IGNORECASE)
GITHUB_DIGEST_RE = re.compile(r"^sha256:([0-9a-f]{64})$", re.IGNORECASE)
HELPER_PREFIX = "AuraClient_UpdateHelper-"


def numbers(text):
    return tuple(int(x) for x in re.findall(r"\d+", text)[:3])


def newer(latest, current):
    """True, если latest новее current: 5.10 новее 5.9, а 5.8.0 равна 5.8."""
    a, b = numbers(latest), numbers(current)
    return bool(a) and a + (0,) * (3 - len(a)) > b + (0,) * (3 - len(b))


def exe_from_release(release, current):
    """(версия, ссылка, SHA-256, размер) только для проверенного release asset."""
    tag = str(release.get("tag_name") or "")
    if not tag.lower().startswith("launcher-v") or not newer(tag, current):
        return None
    for asset in release.get("assets") or []:
        if asset.get("name") != EXE_ASSET:
            continue
        url = str(asset.get("browser_download_url") or "")
        digest_match = GITHUB_DIGEST_RE.fullmatch(str(asset.get("digest") or ""))
        try:
            size = int(asset.get("size") or 0)
        except (TypeError, ValueError):
            continue
        if url.startswith("https://") and digest_match and size > 0:
            return tag[len("launcher-v"):], url, digest_match.group(1).lower(), size
    return None


def _find(current, frozen):
    """Возвращает новую версию только после проверки её метаданных."""
    if frozen:
        release = json.loads(updater._get(RELEASE_API).decode("utf-8"))
        return exe_from_release(release, current)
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


def _download_exe(url, target, expected_sha256, expected_size=None):
    """Скачивает во временный файл и публикует его только после проверки SHA-256 и PE."""
    if not isinstance(url, str) or not url.startswith("https://"):
        raise RuntimeError("Разрешена загрузка обновления только по HTTPS")
    if not isinstance(expected_sha256, str) or not SHA256_RE.fullmatch(expected_sha256):
        raise RuntimeError("У обновления отсутствует корректный SHA-256 digest")

    target = os.path.abspath(target)
    temporary = target + ".download"
    request = urllib.request.Request(url, headers={"User-Agent": "AuraLauncher"})
    try:
        with urllib.request.urlopen(request, timeout=60) as response:
            content_length = int(response.headers.get("Content-Length") or 0)
            with open(temporary, "wb") as output:
                while True:
                    chunk = response.read(256 * 1024)
                    if not chunk:
                        break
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
    """Проверяет обновление. Без интернета молча ничего не делает."""
    frozen = getattr(sys, "frozen", False)
    if frozen and os.name != "nt":
        return
    if frozen:
        cleanup_update_helpers(os.path.dirname(os.path.abspath(sys.executable)))

    def later(action):
        try:
            root.after(0, action)
        except Exception:
            pass

    def check():
        try:
            found = _find(current, frozen)
        except Exception:
            return
        if found:
            later(lambda: ask(*found))

    def ask(version, payload, expected_sha256=None, expected_size=None):
        if not messagebox.askyesno(
                "Обновление Aura",
                f"Вышла новая версия {version} (у тебя {current}).\nОбновить лаунчер?\n\n"
                "Настройки, аккаунты и миры останутся.", parent=root):
            return
        if not frozen:
            try:
                updater.install(payload, base_dir, os.path.join(data_dir, "launcher_backup"))
            except OSError as exc:
                messagebox.showerror("Обновление", f"Не удалось обновить: {exc}", parent=root)
                return
            subprocess.Popen([sys.executable, os.path.join(base_dir, updater.MAIN_FILE)], cwd=base_dir)
            root.destroy()
            return

        if not expected_sha256 or not expected_size:
            messagebox.showerror(
                "Обновление",
                "GitHub не предоставил SHA-256 и размер файла. Обновление отменено.",
                parent=root,
            )
            return
        new_file = os.path.abspath(sys.executable)[:-4] + ".new.exe"
        messagebox.showinfo(
            "Обновление",
            "Aura скачает обновление, проверит SHA-256 и перезапустится.",
            parent=root,
        )

        def fetch():
            try:
                _download_exe(payload, new_file, expected_sha256, expected_size)
            except Exception as exc:
                error_text = f"Не удалось проверить или скачать обновление: {exc}"
                later(lambda: messagebox.showerror("Обновление", error_text, parent=root))
                return
            later(lambda: _swap_exe(root, new_file, expected_sha256))

        threading.Thread(target=fetch, daemon=True).start()

    root.after(delay, lambda: threading.Thread(target=check, daemon=True).start())
