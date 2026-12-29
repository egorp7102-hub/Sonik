"""Окна «Любимые серверы» и «Мониторинг»."""
import os
import threading
import tkinter as tk
from tkinter import messagebox, ttk

import monitor
import servers


def show_servers(app, data_dir):
    path = os.path.join(data_dir, "servers_favorite.json")
    window = tk.Toplevel(app.root)
    window.title("Любимые серверы")
    frame = ttk.Frame(window, padding=14)
    frame.pack(fill="both", expand=True)
    table = ttk.Treeview(frame, columns=("state",), height=8)
    table.heading("#0", text="Адрес")
    table.heading("state", text="Состояние")
    table.pack(fill="both", expand=True)
    entry = ttk.Entry(frame)
    entry.pack(fill="x", pady=8)

    def fill():
        table.delete(*table.get_children())
        for address in servers.load(path):
            table.insert("", "end", iid=address, text=address)

    def add():
        address = entry.get().strip()
        saved = servers.load(path)
        if not servers.parse(address):
            messagebox.showinfo("Серверы", "Адрес вида play.example.com или 1.2.3.4:25565", parent=window)
        elif address not in saved:
            servers.save(path, saved + [address])
            fill()
            entry.delete(0, "end")

    def remove():
        servers.save(path, [a for a in servers.load(path) if a not in table.selection()])
        fill()

    def copy():
        if table.selection():
            window.clipboard_clear()
            window.clipboard_append(table.selection()[0])

    def check():
        for address in table.get_children():
            table.set(address, "state", "проверяю...")

            def worker(a=address):
                result = servers.check(a)
                app.root.after(0, lambda: table.winfo_exists() and table.exists(a)
                               and table.set(a, "state", result))

            threading.Thread(target=worker, daemon=True).start()

    row = ttk.Frame(frame)
    row.pack(fill="x")
    for text, command in (("Добавить", add), ("Удалить", remove), ("Копировать", copy), ("Проверить", check)):
        ttk.Button(row, text=text, command=command).pack(side="left", padx=2)
    fill()


def show_monitor(app):
    window = tk.Toplevel(app.root)
    window.title("Мониторинг")
    label = ttk.Label(window, padding=18, justify="left")
    label.pack()
    state = {"cpu": monitor.cpu_times()}

    def tick():
        if not window.winfo_exists():
            return
        now = monitor.cpu_times()
        load = monitor.cpu_percent(state["cpu"], now)
        state["cpu"] = now
        ram = monitor.memory()
        gpu = (app.hw or {}).get("gpu") or "определяется или неизвестна"
        label.config(text=f"Процессор: {'...' if load is None else f'{load}%'}\n"
                          f"Память: {'нет данных' if ram is None else f'{ram[0]:.1f} из {ram[1]:.1f} ГБ'}\n"
                          f"Видеокарта: {gpu}\n\nFPS смотри в самой игре: клавиша F3.")
        window.after(1500, tick)

    tick()
