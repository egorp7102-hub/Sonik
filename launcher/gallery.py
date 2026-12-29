"""Галерея скриншотов."""
import os
import tkinter as tk

PER_PAGE = 12


def screenshots(folder):
    """Пути к скриншотам, новые первыми."""
    if not os.path.isdir(folder):
        return []
    paths = [os.path.join(folder, n) for n in os.listdir(folder) if n.lower().endswith(".png")]
    return sorted(paths, key=os.path.getmtime, reverse=True)


def _thumbnail(path, image_module, imagetk_module):
    if image_module is not None:
        with image_module.open(path) as picture:
            picture.thumbnail((200, 113))
            return imagetk_module.PhotoImage(picture)
    photo = tk.PhotoImage(file=path)
    return photo.subsample(max(1, -(-photo.width() // 200)))


def show(app, open_path, image_module, imagetk_module):
    window = tk.Toplevel(app.root)
    window.title("Скриншоты")
    window.configure(bg="#0B0620")
    grid = tk.Frame(window, bg="#0B0620")
    grid.pack(padx=10, pady=10)
    bar = tk.Frame(window, bg="#0B0620")
    bar.pack(pady=(0, 10))
    files = screenshots(os.path.join(app.game_dir, "screenshots"))
    state = {"page": 0}

    def draw():
        for child in grid.winfo_children():
            child.destroy()
        start = state["page"] * PER_PAGE
        if not files:
            tk.Label(grid, text="Скриншотов пока нет. В игре нажми F2.", fg="#FFFFFF",
                     bg="#0B0620", padx=60, pady=40).pack()
        for index, path in enumerate(files[start:start + PER_PAGE]):
            try:
                photo = _thumbnail(path, image_module, imagetk_module)
            except (OSError, ValueError, tk.TclError):
                continue
            item = tk.Button(grid, image=photo, bg="#160C38", relief="flat", cursor="hand2",
                             command=lambda p=path: open_path(p))
            item.image = photo
            item.grid(row=index // 4, column=index % 4, padx=4, pady=4)

    def turn(step):
        page = state["page"] + step
        if 0 <= page * PER_PAGE < len(files):
            state["page"] = page
            draw()

    for text, step in (("← Новее", -1), ("Старее →", 1)):
        tk.Button(bar, text=text, command=lambda s=step: turn(s), bg="#7A18F0", fg="#FFFFFF",
                  relief="flat", padx=12).pack(side="left", padx=5)
    draw()
