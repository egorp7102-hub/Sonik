"""При запуске проверяет новую версию, спрашивает и обновляет лаунчер на месте.

.pyw берёт новые файлы из репозитория, .exe берёт AuraClient.exe из последнего релиза GitHub.
Настройки, аккаунты и миры не трогаются.
"""
import json
import os
import re
import subprocess
import sys
import threading
import urllib.request
from tkinter import messagebox

import updater

RELEASE_API = "https://api.github.com/repos/egorp7102-hub/Sonik/releases/latest"
EXE_ASSET = "AuraClient.exe"

# Пути передаются через переменные окружения, поэтому русские буквы в них не ломаются.
SWAP_SCRIPT = """@echo off
set n=0
:wait
ping -n 2 127.0.0.1 >nul
move /y "%AURA_EXE%" "%AURA_OLD%" >nul 2>&1
if not errorlevel 1 goto swap
set /a n+=1
if %n% lss 60 goto wait
exit /b 1
:swap
move /y "%AURA_NEW%" "%AURA_EXE%" >nul
if errorlevel 1 move /y "%AURA_OLD%" "%AURA_EXE%" >nul
start "" "%AURA_EXE%"
del "%~f0"
"""


def numbers(text):
    return tuple(int(x) for x in re.findall(r"\d+", text)[:3])


def newer(latest, current):
    """True, если latest новее current: 5.10 новее 5.9, а 5.8.0 равна 5.8."""
    a, b = numbers(latest), numbers(current)
    return bool(a) and a + (0,) * (3 - len(a)) > b + (0,) * (3 - len(b))


def exe_from_release(release, current):
    """(версия, ссылка на exe), если в релизе лаунчер новее, иначе None."""
    tag = str(release.get("tag_name") or "")
    if not tag.lower().startswith("launcher-v") or not newer(tag, current):
        return None
    for asset in release.get("assets") or []:
        url = str(asset.get("browser_download_url") or "")
        if asset.get("name") == EXE_ASSET and url.startswith("https://"):
            return tag[len("launcher-v"):], url
    return None


def _find(current, frozen):
    """Возвращает (версия, данные) или None, если обновлять нечего."""
    if frozen:
        found = exe_from_release(json.loads(updater._get(RELEASE_API).decode("utf-8")), current)
        return found
    files = updater.download()
    version = ".".join(map(str, updater.version_of(files[updater.MAIN_FILE].decode("utf-8-sig"))))
    return (version, files) if newer(version, current) else None


def _download_exe(url, target):
    request = urllib.request.Request(url, headers={"User-Agent": "AuraLauncher"})
    with urllib.request.urlopen(request, timeout=60) as response, open(target, "wb") as f:
        expected = int(response.headers.get("Content-Length") or 0)
        while True:
            chunk = response.read(256 * 1024)
            if not chunk:
                break
            f.write(chunk)
    size = os.path.getsize(target)
    with open(target, "rb") as f:
        header = f.read(2)
    if header != b"MZ" or (expected and size != expected):
        os.remove(target)
        raise RuntimeError("Файл скачался не полностью")


def _swap_exe(root, new_file, data_dir):
    exe = os.path.abspath(sys.executable)
    script = os.path.join(data_dir, "aura_update.bat")
    with open(script, "w", encoding="ascii", newline="\r\n") as f:
        f.write(SWAP_SCRIPT)
    env = dict(os.environ, AURA_EXE=exe, AURA_NEW=new_file, AURA_OLD=exe[:-4] + ".old.exe",
               PYINSTALLER_RESET_ENVIRONMENT="1")
    subprocess.Popen(["cmd", "/c", script], env=env,
                     creationflags=getattr(subprocess, "CREATE_NO_WINDOW", 0))
    root.destroy()


def start(root, current, base_dir, data_dir, delay=2500):
    """Вызывается один раз после создания окна. Без интернета молча ничего не делает."""
    frozen = getattr(sys, "frozen", False)
    if frozen and os.name != "nt":
        return

    def later(action):
        try:
            root.after(0, action)
        except Exception:
            pass  # окно уже закрыли

    def check():
        try:
            found = _find(current, frozen)
        except Exception:
            return
        if found:
            later(lambda: ask(*found))

    def ask(version, payload):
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
        new_file = os.path.abspath(sys.executable)[:-4] + ".new.exe"
        messagebox.showinfo("Обновление", "Нажми ОК. Лаунчер скачает обновление и перезапустится сам.",
                            parent=root)

        def fetch():
            try:
                _download_exe(payload, new_file)
            except Exception as exc:
                text = f"Не удалось скачать обновление: {exc}"
                later(lambda: messagebox.showerror("Обновление", text, parent=root))
                return
            later(lambda: _swap_exe(root, new_file, data_dir))

        threading.Thread(target=fetch, daemon=True).start()

    root.after(delay, lambda: threading.Thread(target=check, daemon=True).start())
