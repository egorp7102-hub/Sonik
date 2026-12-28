"""Ачивки по журналу запусков. Награда за каждую: новый цвет кнопки «Запустить игру»."""
import time

DEFAULT_COLOR = ("Фиолетовый", (176, 92, 235))


def _hour(entry):
    try:
        return time.strptime(entry["date"], "%d.%m.%Y %H:%M").tm_hour
    except (KeyError, ValueError, TypeError):
        return None


def evaluate(entries):
    """Список (название, условие, получено, цвет_награды)."""
    minutes = sum(e.get("minutes", 0) for e in entries)
    crashes = sum(1 for e in entries if e.get("code", 0) != 0)
    return [
        ("Первый шаг", "Запусти игру", len(entries) >= 1, ("Синий", (57, 120, 246))),
        ("10 часов в игре", "Наиграй 10 часов", minutes >= 600, ("Бирюзовый", (22, 166, 161))),
        ("Ночной игрок", "Запусти игру с 00:00 до 05:00",
         any(_hour(e) is not None and _hour(e) < 5 for e in entries), ("Розовый", (209, 77, 155))),
        ("Не сдаюсь", "Переживи 5 вылетов", crashes >= 5, ("Красный", (220, 68, 68))),
        ("Ветеран", "Запусти игру 50 раз", len(entries) >= 50, ("Золотой", (214, 158, 30))),
    ]


def unlocked_colors(entries):
    colors = dict([DEFAULT_COLOR])
    colors.update(dict(reward for _n, _c, done, reward in evaluate(entries) if done))
    return colors
