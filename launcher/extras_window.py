"""Окно «Профили и обновления»."""
import os
import sys
import threading
import tkinter as tk
import webbrowser
from tkinter import messagebox, simpledialog, ttk

import profiles
import updater

CHANGELOG = """6.0
• Статистика часов и копия мира
• Свой фон, звуки, совет дня и серверы на главной

5.9
• Новости на главной
• Новогодние снег и салюты

5.6
• Центр загрузок: полоса, скорость и оставшееся время
• Скин персонажа на главной
• Галерея скриншотов
• Последний мир, любимые серверы, мониторинг и темы главной

5.5
• Игровые профили с отдельными модами, мирами и настройками
• Обновление лаунчера из программы и откат
• Проверка модов перед запуском
• «Починить игру» и ачивки с новыми цветами кнопки запуска
• Кнопка «Журнал ошибок»
• Исправлены: сброс памяти, повторный запуск по Ctrl+Enter, перенос строки на главной

5.4
• Предыдущая версия"""

NO_PROFILE = "Без профиля"
RELEASES = "https://github.com/egorp7102-hub/Sonik/releases"


class ExtrasWindow:
    def __init__(self, app, app_version, folder, data_dir):
        self.app, self.folder = app, folder
        self.version = app_version
        self.path = os.path.join(data_dir, "profiles.json")
        self.backup = os.path.join(data_dir, "launcher_backup")
        self.window = tk.Toplevel(app.root)
        self.window.title("Профили и обновления")
        self.window.geometry("440x470")
        frame = ttk.Frame(self.window, padding=14)
        frame.pack(fill="both", expand=True)

        ttk.Label(frame, text="Игровой профиль").pack(anchor="w")
        self.choice = ttk.Combobox(frame, state="readonly")
        self.choice.pack(fill="x", pady=4)
        self.choice.bind("<<ComboboxSelected>>", lambda _e: self.select())
        row = ttk.Frame(frame)
        row.pack(fill="x")
        ttk.Button(row, text="Создать из текущих настроек", command=self.create).pack(side="left")
        ttk.Button(row, text="Удалить", command=self.delete).pack(side="left", padx=6)

        ttk.Label(frame, text=f"Лаунчер {app_version}").pack(anchor="w", pady=(14, 4))
        row = ttk.Frame(frame)
        row.pack(fill="x")
        ttk.Button(row, text="Обновить", command=self.update).pack(side="left")
        ttk.Button(row, text="Вернуть прошлую версию", command=self.rollback).pack(side="left", padx=6)

        ttk.Label(frame, text="Что нового").pack(anchor="w", pady=(14, 4))
        text = tk.Text(frame, height=10, wrap="word")
        text.insert("1.0", CHANGELOG)
        text.config(state="disabled")
        text.pack(fill="both", expand=True)
        self.refresh()

    def refresh(self):
        self.choice["values"] = [NO_PROFILE, *profiles.load(self.path)]
        self.choice.set(self.app.profile or NO_PROFILE)

    def busy(self):
        if getattr(self.app, "task_busy", False):
            messagebox.showinfo("Aura Client", "Дождись окончания текущей задачи.", parent=self.window)
            self.refresh()
            return True
        return False

    def create(self):
        if self.busy():
            return
        name = profiles.clean_name(simpledialog.askstring(
            "Новый профиль", "Название (до 24 букв и цифр):", parent=self.window))
        saved = profiles.load(self.path)
        if not name or name.lower() in (n.lower() for n in saved) or name == NO_PROFILE:
            messagebox.showinfo("Профили", "Нужно новое название: буквы, цифры, пробел, _ или -.",
                                parent=self.window)
            return
        saved[name] = self.app.profile_snapshot()
        profiles.save(self.path, saved)
        self.app.apply_profile(name, saved[name])
        self.refresh()

    def select(self):
        if self.busy():
            return
        name = self.choice.get()
        saved = profiles.load(self.path)
        self.app.apply_profile(name if name in saved else "", saved.get(name, {}))

    def delete(self):
        name = self.app.profile
        if self.busy() or not name:
            return
        if not messagebox.askyesno("Профили", f"Убрать профиль «{name}»? Его папка с мирами и модами "
                                              "останется на диске.", parent=self.window):
            return
        saved = profiles.load(self.path)
        saved.pop(name, None)
        profiles.save(self.path, saved)
        self.app.apply_profile("", {})
        self.refresh()

    def update(self):
        if getattr(sys, "frozen", False):
            webbrowser.open(RELEASES)
            return

        def worker():
            try:
                files = updater.download()
                self.app.root.after(0, lambda: self.confirm(files))
            except Exception as exc:
                message = f"Не удалось проверить обновление: {exc}"
                self.app.root.after(0, lambda: messagebox.showerror("Обновление", message))

        threading.Thread(target=worker, daemon=True).start()

    def confirm(self, files):
        new = updater.version_of(files[updater.MAIN_FILE].decode("utf-8-sig"))
        current = tuple(int(x) for x in self.version.split("."))
        if new <= current:
            messagebox.showinfo("Обновление", f"У тебя последняя версия: {self.version}.")
            return
        label = ".".join(map(str, new))
        if messagebox.askyesno("Обновление", f"Установить версию {label}?"):
            try:
                updater.install(files, self.folder, self.backup)
                messagebox.showinfo("Обновление", "Готово. Перезапусти лаунчер.")
            except OSError as exc:
                messagebox.showerror("Обновление", f"Не удалось обновить: {exc}")

    def rollback(self):
        if getattr(sys, "frozen", False) or not updater.has_backup(self.backup):
            messagebox.showinfo("Откат", "Сохранённой прошлой версии пока нет.", parent=self.window)
            return
        if messagebox.askyesno("Откат", "Вернуть версию до последнего обновления?", parent=self.window):
            try:
                updater.rollback(self.folder, self.backup)
                messagebox.showinfo("Откат", "Готово. Перезапусти лаунчер.", parent=self.window)
            except (OSError, ValueError) as exc:
                messagebox.showerror("Откат", f"Не удалось: {exc}", parent=self.window)
