"""Поиск виновного мода: отключаем половину подозреваемых и смотрим, пропал ли вылет."""
import json
import os
import zipfile

SUFFIX = ".aurafix"
STATE = ".aura_repair.json"


def _meta(path):
    try:
        with zipfile.ZipFile(path) as archive:
            data = json.loads(archive.read("fabric.mod.json").decode("utf-8-sig"), strict=False)
        return data.get("id"), set(data.get("depends", {}))
    except (OSError, ValueError, KeyError, TypeError, AttributeError, zipfile.BadZipFile):
        return None, set()


def candidates(mods_dir, protected):
    """Моды, которые можно отключать. protected: начала имён, которые лаунчер ставит сам."""
    if not os.path.isdir(mods_dir):
        return []
    return sorted(n for n in os.listdir(mods_dir)
                  if n.lower().endswith(".jar") and not n.lower().startswith(tuple(protected)))


def restore(mods_dir):
    """Включает всё, что отключил поиск. Ничего не удаляется."""
    if not os.path.isdir(mods_dir):
        return
    for name in os.listdir(mods_dir):
        if name.endswith(SUFFIX):
            os.replace(os.path.join(mods_dir, name), os.path.join(mods_dir, name[:-len(SUFFIX)]))


def _apply(mods_dir, suspects, enabled_half):
    """Отключает остальных подозреваемых и тех, кто от них зависит."""
    restore(mods_dir)
    metas = {n: _meta(os.path.join(mods_dir, n)) for n in os.listdir(mods_dir) if n.endswith(".jar")}
    off = set(suspects) - set(enabled_half)
    while True:
        ids = {metas[n][0] for n in off if n in metas} - {None}
        more = {n for n, (_i, deps) in metas.items() if deps & ids} - off
        if not more:
            break
        off |= more
    for name in off:
        path = os.path.join(mods_dir, name)
        if os.path.isfile(path):
            os.replace(path, path + SUFFIX)


def _save(mods_dir, suspects, testing):
    with open(os.path.join(mods_dir, STATE), "w", encoding="utf-8") as f:
        json.dump({"suspects": suspects, "testing": testing}, f)


def load(mods_dir):
    try:
        with open(os.path.join(mods_dir, STATE), encoding="utf-8") as f:
            return json.load(f)
    except (OSError, ValueError):
        return None


def start(mods_dir, protected):
    """Начинает поиск. Возвращает число подозреваемых."""
    restore(mods_dir)
    suspects = candidates(mods_dir, protected)
    if len(suspects) > 1:
        testing = suspects[:len(suspects) // 2]
        _apply(mods_dir, suspects, testing)
        _save(mods_dir, suspects, testing)
    return len(suspects)


def answer(mods_dir, crashed):
    """Ответ после запуска. Возвращает имя виновного мода или None, если нужен ещё запуск."""
    state = load(mods_dir)
    suspects, testing = state["suspects"], state["testing"]
    suspects = testing if crashed else [n for n in suspects if n not in testing]
    if len(suspects) == 1:
        stop(mods_dir)
        return suspects[0]
    testing = suspects[:len(suspects) // 2]
    _apply(mods_dir, suspects, testing)
    _save(mods_dir, suspects, testing)
    return None


def stop(mods_dir):
    restore(mods_dir)
    try:
        os.remove(os.path.join(mods_dir, STATE))
    except OSError:
        pass
