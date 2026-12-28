"""Окна «Ачивки» и «Починить игру»."""
import os
import tkinter as tk
from tkinter import messagebox, ttk

import achievements
import repair
from mod_check import check_mods


def _window(app, title):
    window = tk.Toplevel(app.root)
    window.title(title)
    frame = ttk.Frame(window, padding=14)
    frame.pack(fill="both", expand=True)
    return window, frame


def show_achievements(app):
    window, frame = _window(app, "Ачивки")
    entries = app._journal_load()
    for name, goal, done, reward in achievements.evaluate(entries):
        mark = "★" if done else "☆"
        ttk.Label(frame, text=f"{mark} {name}: {goal}. Награда: {reward[0].lower()} цвет").pack(anchor="w", pady=2)
    colors = achievements.unlocked_colors(entries)
    ttk.Label(frame, text="Цвет кнопки запуска").pack(anchor="w", pady=(12, 4))
    box = ttk.Combobox(frame, state="readonly", values=list(colors))
    current = app._load_extra_settings().get("play_color")
    box.set(current if current in colors else achievements.DEFAULT_COLOR[0])
    box.pack(fill="x")

    def choose(_event=None):
        app.accent = colors[box.get()]
        app._save_extra_settings({"play_color": box.get()})

    box.bind("<<ComboboxSelected>>", choose)


def show_repair(app, protected):
    window, frame = _window(app, "Починить игру")
    mods_dir = os.path.join(app.game_dir, "mods")
    status = ttk.Label(frame, wraplength=420, justify="left")
    status.pack(anchor="w", pady=(0, 10))

    def say(text):
        status.config(text=text)

    def busy():
        if getattr(app, "task_busy", False):
            messagebox.showinfo("Aura Client", "Дождись окончания текущей задачи.", parent=window)
            return True
        return False

    def check_files():
        if busy():
            return

        def task():
            app._verify_base_game_files()
            fabric = [v for v in app._installed_versions() if app._is_fabric_for(v)]
            if fabric:
                app._ensure_java_runtime(app._ensure_fabric_profile_files(fabric[-1]))
            return "Файлы игры проверены"

        app._start_task("Проверяю файлы игры...", task)
        say("Проверка идёт, результат появится внизу лаунчера.")

    def diagnose():
        problems = check_mods(mods_dir, app.mc_ver)
        log = app._diagnose_game_exit(1)
        say("\n".join([log, *problems[:8]]))

    def search():
        if busy():
            return
        try:
            count = repair.start(mods_dir, protected)
        except OSError as exc:
            say(f"Не получилось: {exc}. Закрой игру и попробуй снова.")
            return
        if count < 2:
            say("Нужно хотя бы два своих мода. Если мод один, отключи его вручную.")
        else:
            say(f"Подозреваемых: {count}. Половина отключена. Запусти игру, закрой её и нажми нужный ответ.")

    def reply(crashed):
        if busy() or repair.load(mods_dir) is None:
            return
        try:
            guilty = repair.answer(mods_dir, crashed)
        except (OSError, KeyError, TypeError) as exc:
            say(f"Не получилось: {exc}. Закрой игру и попробуй снова.")
            return
        say(f"Вероятный виновник: {guilty}. Все моды снова включены." if guilty
            else "Набор модов изменён. Запусти игру ещё раз и снова ответь.")

    def cancel():
        if busy():
            return
        try:
            repair.stop(mods_dir)
            say("Все моды снова включены.")
        except OSError as exc:
            say(f"Не получилось: {exc}")

    for text, command in (("1. Проверить и восстановить файлы", check_files),
                          ("2. Узнать причину вылета", diagnose),
                          ("3. Начать поиск виновного мода", search),
                          ("Игра вылетела", lambda: reply(True)),
                          ("Игра работает", lambda: reply(False)),
                          ("Остановить поиск и включить все моды", cancel)):
        ttk.Button(frame, text=text, command=command).pack(fill="x", pady=2)
    say("Идёт поиск: запусти игру и ответь." if repair.load(mods_dir) else "Выбери, что сделать.")
