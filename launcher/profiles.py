"""Игровые профили: свой набор настроек и своя папка игры (моды, миры, ресурспаки)."""
import json
import os
import re

KEYS = ("mc_version", "ram", "auto_ram", "perf_mods", "pack", "perf_preset")
NAME_RE = re.compile(r"[A-Za-zА-Яа-яЁё0-9 _-]{1,24}")


def clean_name(name):
    """Имя годится и для папки. None, если нет."""
    name = (name or "").strip()
    return name if NAME_RE.fullmatch(name) else None


def load(path):
    try:
        with open(path, "r", encoding="utf-8") as f:
            data = json.load(f)
        return {k: v for k, v in data.items() if clean_name(k) and isinstance(v, dict)}
    except (OSError, ValueError, AttributeError):
        return {}


def save(path, profiles):
    with open(path + ".tmp", "w", encoding="utf-8") as f:
        json.dump(profiles, f, ensure_ascii=False, indent=2)
    os.replace(path + ".tmp", path)
