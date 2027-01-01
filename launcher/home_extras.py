"""Кнопки на главной: статистика, копия мира, свой фон, звуки, совет дня и серверы."""
import datetime
import os
import shutil
import threading
import tkinter as tk
from tkinter import filedialog, messagebox

import playtime
import servers
import sounds
import world_backup

TIPS = (
    "Копай лестницей, а не прямо вниз.",
    "Ведро воды спасает от падения с высоты и от лавы.",
    "Кнопка M ставит метку, чтобы не потерять дом.",
    "Кнопка Y гладит питомца.",
    "Перед опасным походом сделай копию мира.",
    "Кровать в Нижнем мире взрывается.",
    "Факел под падающим гравием сломает весь столб.",
    "Кнопка O включает фоторежим.",
    "Щит в левой руке спасает от стрел.",
    "Делай перерывы: мир никуда не денется.",
)


def tip(today=None):
    return TIPS[(today or datetime.date.today()).toordinal() % len(TIPS)]


def background_path(data_dir):
    return os.path.join(data_dir, "background.png")


def load_background(data_dir, width, height):
    """Своя картинка под размер окна или None."""
    path = background_path(data_dir)
    if not os.path.isfile(path):
        return None
    try:
        from PIL import Image, ImageOps, ImageTk
        with Image.open(path) as image:
            return ImageTk.PhotoImage(ImageOps.fit(image.convert("RGB"), (max(1, width), max(1, height))))
    except ImportError:
        pass
    except Exception:
        return None
    try:
        return tk.PhotoImage(file=path)  # без Pillow: только PNG, как есть
    except tk.TclError:
        return None


def _choose_background(app, data_dir):
    path = background_path(data_dir)
    if os.path.isfile(path) and messagebox.askyesno("Свой фон", "Вернуть обычный фон?", parent=app.root):
        os.remove(path)
    else:
        chosen = filedialog.askopenfilename(parent=app.root, title="Выбери картинку",
                                            filetypes=[("Картинки", "*.png *.jpg *.jpeg *.gif")])
        if not chosen:
            return
        try:
            try:
                from PIL import Image
                with Image.open(chosen) as image:
                    image.convert("RGB").save(path, "PNG")
            except ImportError:
                if not chosen.lower().endswith((".png", ".gif")):
                    raise RuntimeError("Без библиотеки Pillow подходит только PNG")
                shutil.copyfile(chosen, path)
        except Exception as error:
            messagebox.showerror("Свой фон", f"Не получилось: {error}", parent=app.root)
            return
    app.bg_size = None
    event = type("Size", (), {"width": app.background.winfo_width(), "height": app.background.winfo_height()})
    app._redraw_background(event)


def _show_stats(app, data_dir):
    window = tk.Toplevel(app.root)
    window.title("Сколько наиграно")
    window.configure(bg="#160C38")
    data = playtime.load(os.path.join(data_dir, "playtime.json"))
    days = playtime.last_days(data)
    total = sum(data.values()) / 3600
    tk.Label(window, text=f"Всего: {total:.1f} ч. За 14 дней: {sum(h for _d, h in days):.1f} ч.",
             fg="#FFFFFF", bg="#160C38", font=("Segoe UI", 11, "bold")).pack(padx=16, pady=(12, 4))
    canvas = tk.Canvas(window, width=560, height=240, bg="#0F082A", highlightthickness=0)
    canvas.pack(padx=16, pady=(4, 16))
    top = max(1.0, max(hours for _day, hours in days))
    for index, (day, hours) in enumerate(days):
        x = 12 + index * 39
        y = 205 - hours / top * 170
        if hours > 0:
            canvas.create_rectangle(x, y, x + 28, 205, fill="#7A18F0", outline="#D9A6FF")
            canvas.create_text(x + 14, y - 10, text=f"{hours:.1f}", fill="#FFFFFF", font=("Segoe UI", 8))
        canvas.create_text(x + 14, 220, text=day.strftime("%d.%m"), fill="#B9A8E8", font=("Segoe UI", 7))


def _backup_world(app, data_dir):
    if getattr(app, "task_busy", False):
        return
    game_dir = app.game_dir
    target = os.path.join(data_dir, "world_backups")
    app._start_task("Копирую последний мир...",
                    lambda: "Копия сохранена: " + os.path.basename(world_backup.backup(game_dir, target)))


def _sounds_text(app):
    return "🔊 Звуки: вкл" if app.launcher_sounds else "🔇 Звуки: выкл"


def _mod_text(app):
    return "🧩 Мод Aura: вкл" if app._load_extra_settings().get("aura_mod", True) else "🧩 Мод Aura: выкл"


def toolbar(app, parent, data_dir, make_button):
    """Ряд кнопок над баннером."""
    app.launcher_sounds = bool(app._load_extra_settings().get("sounds"))
    row = tk.Frame(parent, bg=parent.cget("bg"))
    row.pack(fill="x", pady=(0, 6))

    def toggle_sounds():
        app.launcher_sounds = not app.launcher_sounds
        app._save_extra_settings({"sounds": app.launcher_sounds})
        button.config(text=_sounds_text(app))

    for title, command in (("📊 Статистика", lambda: _show_stats(app, data_dir)),
                           ("💾 Копия мира", lambda: _backup_world(app, data_dir)),
                           ("🖼 Свой фон", lambda: _choose_background(app, data_dir))):
        make_button(row, title, command, "#24135C", 9).pack(side="left", padx=(0, 6))
    button = make_button(row, _sounds_text(app), toggle_sounds, "#24135C", 9)
    button.pack(side="left")

    def toggle_mod():
        enabled = app._load_extra_settings().get("aura_mod", True)
        app._save_extra_settings({"aura_mod": not enabled})
        mod_button.config(text=_mod_text(app))
        app._set_status("Мод Aura " + ("выключен" if enabled else "включён") + " со следующего запуска игры",
                        "#4ADE80")

    mod_button = make_button(row, _mod_text(app), toggle_mod, "#24135C", 9)
    mod_button.pack(side="left", padx=(6, 0))

    def click(event):
        try:
            if app.launcher_sounds and str(event.widget.cget("cursor")) == "hand2":
                sounds.play(data_dir, "click")
        except (AttributeError, tk.TclError):
            pass

    app.root.bind_all("<ButtonRelease-1>", click, add="+")
    if app.launcher_sounds:
        app.root.after(600, lambda: sounds.play(data_dir, "start"))


def watch_servers(app, data_dir, label):
    """Раз в минуту проверяет до трёх любимых серверов."""
    path = os.path.join(data_dir, "servers_favorite.json")
    result = []

    def check():
        addresses = servers.load(path)[:3]

        def worker():
            lines = [f"{address[:22]}: {servers.status(address)}" for address in addresses]
            result.append("\n".join(lines) or "Серверы: добавь в «Любимые серверы»")

        threading.Thread(target=worker, daemon=True).start()
        app.root.after(300, show)

    def show():
        if not result:
            app.root.after(300, show)
            return
        label.config(text=result.pop())
        app.root.after(60000, check)

    app.root.after(800, check)
