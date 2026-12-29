"""Последний мир: название из level.dat и дата последней игры."""
import gzip
import os


def world_name(level_path):
    try:
        with gzip.open(level_path, "rb") as f:
            data = f.read(4 * 1024 * 1024)
    except (OSError, EOFError, ValueError):
        return ""
    tag = b"\x08\x00\x09LevelName"  # строковый тег NBT с именем LevelName
    start = data.find(tag)
    if start < 0:
        return ""
    start += len(tag)
    size = int.from_bytes(data[start:start + 2], "big")
    return data[start + 2:start + 2 + size].decode("utf-8", "replace")


def last_world(game_dir):
    """(название, время изменения) или None."""
    saves = os.path.join(game_dir, "saves")
    if not os.path.isdir(saves):
        return None
    found = []
    for folder in os.listdir(saves):
        level = os.path.join(saves, folder, "level.dat")
        if os.path.isfile(level):
            found.append((os.path.getmtime(level), folder, level))
    if not found:
        return None
    changed, folder, level = max(found)
    return world_name(level) or folder, changed
