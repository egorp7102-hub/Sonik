"""Главная страница в фиолетовом стиле и раздел «Ещё»."""
import os
import random
import time
import tkinter as tk
from tkinter import ttk

import festive
import home_extras
import news as news_feed
import profiles
import worlds
from extras_window import CHANGELOG, NO_PROFILE

PAGE = "#0B0620"
CARD = "#160C38"
FIELD = "#0F082A"
LINE = "#35207A"
ACCENT = "#7A18F0"
TEXT = "#FFFFFF"
MUTED = "#B9A8E8"


THEMES = {  # название: (фон, карточка, рамка, кнопки)
    "Фиолетовая": ("#0B0620", "#160C38", "#35207A", "#7A18F0"),
    "Синяя": ("#060D20", "#0C1A38", "#1F3E7A", "#2563EB"),
    "Бирюзовая": ("#041616", "#0A2A2A", "#155A58", "#0F8F8A"),
    "Розовая": ("#1A0614", "#300C26", "#6E1F58", "#C2357F"),
}


def set_theme(name):
    global PAGE, CARD, LINE, ACCENT
    PAGE, CARD, LINE, ACCENT = THEMES.get(name, THEMES["Фиолетовая"])


def _label(parent, text="", size=9, color=TEXT, bold=False, **extra):
    return tk.Label(parent, text=text, fg=color, bg=parent.cget("bg"),
                    font=("Segoe UI", size, "bold" if bold else "normal"), **extra)


def _button(parent, text, command, color=None, size=10):
    return tk.Button(parent, text=text, command=command, bg=color or ACCENT, fg=TEXT, relief="flat", bd=0,
                     activebackground="#9B45FF", activeforeground=TEXT, cursor="hand2",
                     font=("Segoe UI", size, "bold"), pady=6)


def _card(parent, title, row, column):
    card = tk.Frame(parent, bg=CARD, highlightthickness=1, highlightbackground=LINE)
    card.grid(row=row, column=column, sticky="nsew", padx=6, pady=6)
    if title:
        _label(card, title, 11, bold=True).pack(anchor="w", padx=14, pady=(10, 6))
    return card


def _draw_hero(canvas, banner):
    """Пиксельный ночной пейзаж. Своя картинка banner.png заменяет его."""
    canvas.delete("all")
    width, height = max(canvas.winfo_width(), 560), max(canvas.winfo_height(), 180)
    if banner is not None:
        canvas.create_image(width // 2, height // 2, image=banner)
    else:
        rnd = random.Random(11)
        for _ in range(70):
            x, y = rnd.randrange(width), rnd.randrange(height // 2)
            canvas.create_rectangle(x, y, x + 2, y + 2, fill="#8F6BE0", outline="")
        canvas.create_rectangle(width - 190, 30, width - 140, 80, fill="#D9B8FF", outline="#B47CFF", width=4)
        for base, color in ((0.62, "#2A1266"), (0.76, "#1B0B47"), (0.9, "#10062D")):
            top = int(height * base)
            for x in range(0, width, 18):
                top = max(int(height * base) - 36, min(int(height * base) + 18, top + rnd.choice((-18, 0, 18))))
                canvas.create_rectangle(x, top, x + 18, height, fill=color, outline="")
    canvas.create_text(30, 66, anchor="w", text="Aura Client", fill=TEXT,
                       font=("Segoe UI", 34, "bold italic"))
    canvas.create_text(32, 118, anchor="w", text="Твой лучший Minecraft-лаунчер!", fill="#D6BFFF",
                       font=("Segoe UI", 13, "italic"))
    canvas.create_line(30, 140, 340, 140, fill="#9B45FF", width=2)


def build(app, version, mc_versions, banner_path, combo_class):
    page = tk.Frame(app.root, bg=PAGE)

    top = tk.Frame(page, bg=PAGE)
    top.pack(fill="x", padx=12)
    app.home_status = _label(top, "● Готов к запуску", 10, "#4ADE80", True, anchor="w")
    app.home_status.pack(fill="x")
    app.home_progress = ttk.Progressbar(top, maximum=100)
    app.home_progress.pack(fill="x", pady=(2, 6))
    data_dir = os.path.dirname(app.profiles_path)
    home_extras.toolbar(app, top, data_dir, _button)

    banner = None
    if os.path.isfile(banner_path):
        try:
            banner = tk.PhotoImage(file=banner_path)
        except tk.TclError:
            banner = None
    hero = tk.Canvas(page, height=180, bg="#170A40", highlightthickness=0)
    hero.bind("<Configure>", lambda _e: _draw_hero(hero, banner))
    festive.start(hero)

    grid = tk.Frame(page, bg=PAGE)
    grid.pack(side="bottom", fill="x", padx=12, pady=(6, 8))
    hero.pack(fill="both", expand=True, padx=18)
    for column in range(3):
        grid.grid_columnconfigure(column, weight=1, uniform="home")

    news = _card(grid, "Последние новости", 0, 0)
    news.grid_configure(columnspan=2)
    lines = CHANGELOG.split("\n\n")[0].splitlines()
    news_title = _label(news, f"Обновление Aura Client {lines[0]}", 11, bold=True)
    news_title.pack(anchor="w", padx=14)
    news_body = _label(news, "\n".join(lines[1:5]), 9, MUTED, justify="left", anchor="w")
    news_body.pack(anchor="w", padx=14, pady=(4, 8))
    news_feed.load(app.root, news_title, news_body)
    _label(news, "Совет дня: " + home_extras.tip(), 9, "#D6BFFF").pack(anchor="w", padx=14, pady=(0, 8))

    pick = _card(grid, "Выбор версии Minecraft", 0, 2)
    app.home_version_combo = combo_class(pick, textvariable=app.mc_ver_var, values=mc_versions,
                                         state="readonly", width=12, font=("Segoe UI", 11))
    app.home_version_combo.pack(fill="x", padx=14)
    app.home_version_combo.bind("<<ComboboxSelected>>", app._change_mc_version)
    app.home_download_btn = _button(pick, "⇩  Скачать версию", app.download_minecraft_version)
    app.home_download_btn.pack(fill="x", padx=14, pady=8)
    app.home_fabric = _label(pick, "", 9, MUTED)
    app.home_fabric.pack(anchor="w", padx=14, pady=(0, 10))

    profile = _card(grid, "Профиль", 1, 0)
    row = tk.Frame(profile, bg=CARD)
    row.pack(fill="x", padx=14)
    app.home_profile_combo = ttk.Combobox(row, state="readonly", width=12, style="Aura.Inner.TCombobox")
    app.home_profile_combo.pack(side="left", fill="x", expand=True)
    _button(row, " + ", app.open_extras).pack(side="left", padx=(8, 0))

    def pick_profile(_event=None):
        if getattr(app, "task_busy", False):
            refresh(app)
            return
        name = app.home_profile_combo.get()
        saved = profiles.load(app.profiles_path)
        app.apply_profile(name if name in saved else "", saved.get(name, {}))

    app.home_profile_combo.bind("<<ComboboxSelected>>", pick_profile)

    account = tk.Frame(profile, bg=CARD)
    account.pack(fill="x", padx=14, pady=8)
    app.home_account_avatar = tk.Label(account, text="A", width=3, fg=TEXT, bg=LINE,
                                       font=("Segoe UI", 11, "bold"))
    app.home_skin = tk.Canvas(account, width=52, height=100, bg=CARD, highlightthickness=0)
    app.home_skin.pack(side="left", padx=(0, 8))
    info = tk.Frame(account, bg=CARD)
    info.pack(side="left", fill="x", expand=True)
    app.home_account_name = _label(info, "Загрузка...", 9, bold=True)
    app.home_account_name.pack(anchor="w")
    app.home_account_type = _label(info, "", 8, MUTED)
    app.home_account_type.pack(anchor="w")
    _button(profile, "⚙  Аккаунты", lambda: app.show_page("profile"), "#24135C", 9).pack(
        fill="x", padx=14, pady=(0, 10))

    state = _card(grid, "Статус лаунчера", 1, 1)
    app.home_info = _label(state, "", 9, MUTED, justify="left", anchor="w")
    app.home_info.pack(anchor="w", padx=14)
    server_label = _label(state, "Серверы: проверяю...", 9, MUTED, justify="left", anchor="w")
    server_label.pack(anchor="w", padx=14, pady=(4, 0))
    home_extras.watch_servers(app, data_dir, server_label)
    _button(state, "Проверить обновления", app.check_updates, "#24135C", 9).pack(
        fill="x", padx=14, pady=10, side="bottom")

    play = tk.Frame(grid, bg=PAGE)
    play.grid(row=1, column=2, sticky="nsew", padx=6, pady=6)
    app.btn_glow = app._rounded_surface(play, fill=ACCENT, outline="#D9A6FF", base=PAGE, radius=14)
    app.btn_glow.pack(fill="both", expand=True)
    app.play_btn = _button(app.btn_glow, "▶  Запустить", app.launch_game, size=18)
    app.play_btn.pack(fill="both", expand=True, padx=8, pady=8)

    refresh(app, version)
    return page


def refresh(app, version=None):
    """Обновляет всё, что на главной зависит от профиля и версии."""
    if not hasattr(app, "home_info"):
        return
    app.home_version_label = version or app.home_version_label
    app.home_profile_combo["values"] = [NO_PROFILE, *profiles.load(app.profiles_path)]
    app.home_profile_combo.set(app.profile or NO_PROFILE)
    installed = any(app._is_fabric_for(name) for name in app._installed_versions())
    app.home_fabric.config(text="✔ Fabric: установлен" if installed else "Fabric: установится при запуске",
                           fg="#4ADE80" if installed else MUTED)
    world = worlds.last_world(app.game_dir)
    last = (f"{world[0][:24]}, {time.strftime('%d.%m %H:%M', time.localtime(world[1]))}"
            if world else "пока нет")
    app.home_info.config(text=f"Версия лаунчера: {app.home_version_label}\nВерсия Minecraft: {app.mc_ver}\n"
                              f"Последний мир: {last}")


def build_more(app):
    page = tk.Frame(app.root, bg=PAGE)
    _label(page, "Ещё", 18, bold=True).pack(anchor="w", padx=24, pady=(20, 10))
    grid = tk.Frame(page, bg=PAGE)
    grid.pack(fill="x", padx=18)
    items = (("Аккаунты", "profile"), ("Скины", "skins"), ("Друзья", "friends"), ("Избранное", "favorites"),
             ("Сборки", "modpacks"), ("Шейдеры", "shaders"), ("Графика", "gfx"), ("Журнал", "journal"),
             ("Инструменты", "tools"))
    for index, (title, key) in enumerate(items):
        grid.grid_columnconfigure(index % 3, weight=1, uniform="more")
        _button(grid, title, lambda k=key: app._nav(k), "#24135C", 12).grid(
            row=index // 3, column=index % 3, sticky="ew", padx=6, pady=6, ipady=14)
    for title, command in (("Скриншоты", app.open_gallery), ("Любимые серверы", app.open_servers),
                           ("Мониторинг компьютера", app.open_monitor), ("Починить игру", app.open_repair), ("Ачивки", app.open_achievements),
                           ("Профили и обновления", app.open_extras)):
        _button(page, title, command).pack(fill="x", padx=24, pady=4)
    return page
