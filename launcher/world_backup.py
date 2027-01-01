"""Копия последнего мира в ZIP перед игрой."""
import os
import re
import time
import zipfile

KEEP = 5


def last_folder(game_dir):
    saves = os.path.join(game_dir, "saves")
    if not os.path.isdir(saves):
        return None
    found = []
    for name in os.listdir(saves):
        level = os.path.join(saves, name, "level.dat")
        if os.path.isfile(level):
            found.append((os.path.getmtime(level), name))
    return os.path.join(saves, max(found)[1]) if found else None


def backup(game_dir, target_dir):
    """Возвращает путь к архиву. Хранит только пять последних копий каждого мира."""
    world = last_folder(game_dir)
    if not world:
        raise RuntimeError("Миров пока нет")
    name = re.sub(r"[^\w -]", "_", os.path.basename(world))
    os.makedirs(target_dir, exist_ok=True)
    target = os.path.join(target_dir, f"{name}__{time.strftime('%Y%m%d-%H%M%S')}.zip")
    temporary = target + ".tmp"
    try:
        with zipfile.ZipFile(temporary, "w", zipfile.ZIP_DEFLATED) as archive:
            for folder, _dirs, files in os.walk(world):
                for file in files:
                    if file == "session.lock":
                        continue
                    path = os.path.join(folder, file)
                    archive.write(path, os.path.relpath(path, os.path.dirname(world)))
        os.replace(temporary, target)
    finally:
        if os.path.exists(temporary):
            os.remove(temporary)
    old = sorted(f for f in os.listdir(target_dir) if f.startswith(name + "__") and f.endswith(".zip"))
    for file in old[:-KEEP]:
        os.remove(os.path.join(target_dir, file))
    return target
