"""Aura Client с новым интерфейсом. Старый интерфейс: AuraLauncher.pyw."""
import importlib.util
import json
import os
import queue
import subprocess
import sys
import threading
import tkinter as tk
from importlib.machinery import SourceFileLoader
from tkinter import messagebox

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)


def load_launcher():
    loader = SourceFileLoader("aura_launcher", os.path.join(HERE, "AuraLauncher.pyw"))
    module = importlib.util.module_from_spec(importlib.util.spec_from_loader(loader.name, loader))
    loader.exec_module(module)
    return module


def main():
    root = tk.Tk()
    root.withdraw()
    if importlib.util.find_spec("webview") is None:
        messagebox.showerror("Aura Client", "Для нового интерфейса выполни в cmd:\npy -m pip install pywebview")
        return

    aura = load_launcher()
    import achievements
    import profiles
    from extras_window import CHANGELOG, NO_PROFILE

    child = subprocess.Popen([sys.executable, os.path.join(HERE, "web_window.py")], cwd=HERE,
                             stdin=subprocess.PIPE, stdout=subprocess.PIPE, text=True, encoding="utf-8")
    state = {"classic": False}

    def tell(message):
        try:
            child.stdin.write(json.dumps(message) + "\n")
            child.stdin.flush()
        except (OSError, ValueError):
            pass

    class WebLauncher(aura.AuraLauncher):
        def _maximize(self):
            if state["classic"]:
                super()._maximize()

        def _return_from_game(self, code):
            self._journal_add(code)
            self._set_status("С возвращением! Игра закрыта" if code == 0
                             else f"Игра закрылась (код {code}). {self._diagnose_game_exit(code)}",
                             "#4ADE80" if code == 0 else "#F87171")
            tell({"show": True})

    # при запуске игры старое окно не должно появляться, сворачиваем новое
    real_iconify = root.iconify

    def iconify():
        if state["classic"]:
            real_iconify()
        else:
            tell({"show": False})

    root.iconify = iconify
    app = WebLauncher(root)
    root.withdraw()

    def hide_classic():
        state["classic"] = False
        root.withdraw()

    root.protocol("WM_DELETE_WINDOW", hide_classic)

    def classic(page):
        state["classic"] = True
        root.deiconify()
        app._nav(page)
        root.lift()

    def snapshot():
        done = achievements.evaluate(app._journal_load())
        color = app.status_label.cget("fg")
        bar = getattr(app, "home_progress", None)
        return {
            "versions": list(aura.MC_VERSIONS), "mc": app.mc_ver,
            "profiles": [NO_PROFILE, *profiles.load(app.profiles_path)], "profile": app.profile or NO_PROFILE,
            "status": app.status_label.cget("text"), "error": color.upper() == "#F87171",
            "color": "#f87171" if color.upper() == "#F87171" else "#4ade80",
            "progress": float(bar["value"]) if bar is not None else 0,
            "busy": bool(getattr(app, "task_busy", False)),
            "fabric": any(app._is_fabric_for(v) for v in app._installed_versions()),
            "app": aura.APP_VERSION, "news": "\n".join(CHANGELOG.split("\n\n")[0].splitlines()[1:4]),
            "achievements": f"{sum(1 for a in done if a[2])} из {len(done)}",
        }

    def handle(action, value):
        busy = getattr(app, "task_busy", False)
        if action == "play" and not busy:
            app.launch_game()
        elif action == "download" and not busy:
            app.download_minecraft_version()
        elif action == "version" and not busy and value in aura.MC_VERSIONS:
            app.mc_ver_var.set(value)
            app._change_mc_version()
        elif action == "profile" and not busy:
            saved = profiles.load(app.profiles_path)
            app.apply_profile(value if value in saved else "", saved.get(value, {}))
        elif action in ("versions", "mods", "resourcepacks", "settings", "about", "more"):
            classic(action)
        elif action == "home":
            hide_classic()
        elif action in ("extras", "news"):
            app.open_extras()
        elif action == "achievements":
            app.open_achievements()

    messages = queue.Queue()

    def read():
        for line in child.stdout:
            try:
                messages.put(json.loads(line))
            except ValueError:
                pass

    threading.Thread(target=read, daemon=True).start()
    last = {"state": None, "ready": False}

    def pump():
        if child.poll() is not None:
            root.destroy()
            return
        while not messages.empty():
            message = messages.get()
            if message.get("action") == "ready":
                last.update(ready=True, state=None)
            else:
                try:
                    handle(message.get("action"), message.get("value"))
                except Exception as exc:
                    app._set_status(f"Ошибка: {exc}", "#F87171")
        if last["ready"]:
            current = snapshot()
            if current != last["state"]:
                last["state"] = current
                tell({"state": current})
        root.after(200, pump)

    pump()
    root.mainloop()
    if child.poll() is None:
        child.terminate()


if __name__ == "__main__":
    main()
