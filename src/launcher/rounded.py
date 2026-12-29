"""Закруглённые углы у кнопок и панелей (Windows): обрезает углы самих виджетов."""
import ctypes
import os

BUTTON_RADIUS = 18
PANEL_RADIUS = 26


def diameter(width, height, radius):
    """Размер скругления, чтобы маленькие виджеты не превращались в овалы."""
    return max(0, min(radius, height * 2 // 3, width * 2 // 3))


def install(root):
    """Подключает скругление ко всем кнопкам и панелям с рамкой, включая будущие окна."""
    if os.name != "nt":
        return
    from ctypes import wintypes

    create = ctypes.windll.gdi32.CreateRoundRectRgn
    create.restype = wintypes.HRGN
    create.argtypes = [ctypes.c_int] * 6
    apply = ctypes.windll.user32.SetWindowRgn
    apply.argtypes = [wintypes.HWND, wintypes.HRGN, wintypes.BOOL]

    def clip(widget, width, height, radius):
        size = diameter(width, height, radius)
        if size and width > 1 and height > 1:
            apply(widget.winfo_id(), create(0, 0, width + 1, height + 1, size, size), True)

    def on_button(event):
        clip(event.widget, event.width, event.height, BUTTON_RADIUS)

    def on_panel(event):
        try:
            framed = int(str(event.widget.cget("highlightthickness"))) > 0
        except Exception:
            return
        if framed:
            clip(event.widget, event.width, event.height, PANEL_RADIUS)

    root.bind_class("Button", "<Configure>", on_button, add="+")
    root.bind_class("Frame", "<Configure>", on_panel, add="+")
