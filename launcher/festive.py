"""Новогодний снег и салюты на холстах лаунчера. Работают в декабре и январе."""
import datetime
import math
import time

COLORS = ("#ff5060", "#ffd040", "#60e0ff", "#c080ff", "#70ff90")


def season(today=None):
    return (today or datetime.date.today()).month in (12, 1)


def start(canvas, flakes=45):
    if not season():
        return

    def step():
        try:
            if not canvas.winfo_exists():
                return
            canvas.delete("festive")
            width, height = canvas.winfo_width(), canvas.winfo_height()
            # свёрнутое или скрытое окно не рисуем
            if canvas.winfo_viewable() and width > 50 and height > 50:
                _draw(canvas, width, height, time.time(), flakes)
            canvas.after(80, step)
        except Exception:
            pass  # украшение не должно мешать лаунчеру

    canvas.after(300, step)


def _draw(canvas, width, height, now, flakes):
    for i in range(flakes):
        x = (i * 103 + math.sin(now + i) * 12) % width
        y = (i * 61 + now * (22 + i % 4 * 12)) % height
        size = 3 if i % 5 == 0 else 2
        canvas.create_oval(x, y, x + size, y + size, fill="#ffffff", outline="", tags="festive")
    for k in range(2):
        moment = now + k * 1.4
        shot = int(moment // 2.8)
        t = (moment % 2.8) / 1.5
        if t >= 1:
            continue
        cx = width * (0.15 + (shot * 37 + k * 29) % 70 / 100)
        cy = height * (0.15 + (shot * 53 + k * 11) % 30 / 100)
        radius = math.sqrt(t) * min(width, height) * 0.22
        size = max(1, round(4 * (1 - t)))
        color = COLORS[(shot + k) % len(COLORS)]
        for i in range(22):
            angle = i * math.pi / 11
            r = radius * (1 if i % 2 == 0 else 0.65)
            x = cx + math.cos(angle) * r
            y = cy + math.sin(angle) * r + t * t * 30
            canvas.create_oval(x, y, x + size, y + size, fill=color, outline="", tags="festive")
