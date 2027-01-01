"""Сколько часов наиграно по дням."""
import datetime
import json
import os


def load(path):
    try:
        with open(path, "r", encoding="utf-8") as f:
            data = json.load(f)
        return {str(k): float(v) for k, v in data.items()}
    except (OSError, ValueError, TypeError, AttributeError):
        return {}


def add(path, seconds, today=None):
    if seconds <= 0:
        return
    data = load(path)
    key = (today or datetime.date.today()).isoformat()
    data[key] = data.get(key, 0) + seconds
    with open(path + ".tmp", "w", encoding="utf-8") as f:
        json.dump(data, f, indent=2)
    os.replace(path + ".tmp", path)


def last_days(data, days=14, today=None):
    """[(дата, часы)] от старых к новым."""
    today = today or datetime.date.today()
    result = []
    for back in range(days - 1, -1, -1):
        day = today - datetime.timedelta(days=back)
        result.append((day, data.get(day.isoformat(), 0) / 3600))
    return result
