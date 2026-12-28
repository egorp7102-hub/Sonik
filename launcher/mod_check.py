"""Проверка модов Fabric перед запуском: дубликаты, версия Minecraft, зависимости."""
import io
import json
import os
import re
import zipfile

# это даёт сама игра и загрузчик, отдельным модом не ставится
BUILTIN = {"minecraft", "java", "fabricloader", "fabric-loader"}
MAX_NESTED_SIZE = 64 * 1024 * 1024


def _numbers(text):
    """'1.21.4' -> (1, 21, 4, 0); None, если это не обычный номер версии."""
    core = re.split(r"[-+]", text, maxsplit=1)[0]
    if not re.fullmatch(r"\d+(\.\d+){0,3}", core):
        return None
    parts = [int(x) for x in core.split(".")]
    return tuple(parts + [0] * (4 - len(parts)))


def _match_one(version, rule):
    """Одно условие. Непонятный формат считаем подходящим, чтобы не пугать зря."""
    op, target = re.match(r"(>=|<=|>|<|=|~|\^)?(.*)", rule).groups()
    if target in ("*", ""):
        return True
    have = _numbers(version)
    wildcard = re.fullmatch(r"(\d+(?:\.\d+)*)\.[xX*]", target)
    if wildcard and have and not op:
        prefix = tuple(int(x) for x in wildcard.group(1).split("."))
        return have[:len(prefix)] == prefix
    want = _numbers(target)
    if have is None or want is None:
        return True
    if op == ">=":
        return have >= want
    if op == "<=":
        return have <= want
    if op == ">":
        return have > want
    if op == "<":
        return have < want
    if op == "~":
        return have >= want and have[:2] == want[:2]
    if op == "^":
        return have >= want and have[0] == want[0]
    return have == want


def version_matches(version, predicate):
    """Строка: все условия через пробел. Список: достаточно любой строки."""
    options = predicate if isinstance(predicate, list) else [predicate]
    if not options:
        return True
    return any(
        all(_match_one(version, rule) for rule in str(option).split()) for option in options
    )


def _read_mod(archive, provided, depth=0):
    """Возвращает fabric.mod.json и добавляет в provided id мода и вложенных библиотек."""
    meta = json.loads(archive.read("fabric.mod.json").decode("utf-8-sig"), strict=False)
    provided.add(meta["id"])
    provided.update(meta.get("provides", []))
    for nested in meta.get("jars", []) if depth < 3 else []:
        try:
            info = archive.getinfo(nested["file"])
            if info.file_size <= MAX_NESTED_SIZE:
                with zipfile.ZipFile(io.BytesIO(archive.read(info))) as inner:
                    _read_mod(inner, provided, depth + 1)
        except (KeyError, ValueError, TypeError, OSError, zipfile.BadZipFile):
            pass
    return meta


def check_mods(mods_dir, mc_version):
    """Список найденных проблем простыми словами. Пустой список: всё в порядке."""
    problems, mods, files_by_id, provided = [], [], {}, set()
    if not os.path.isdir(mods_dir):
        return problems
    for name in sorted(os.listdir(mods_dir)):
        path = os.path.join(mods_dir, name)
        if not name.lower().endswith(".jar") or not os.path.isfile(path):
            continue
        try:
            with zipfile.ZipFile(path) as archive:
                if "fabric.mod.json" not in archive.namelist():
                    problems.append(f"{name}: это не мод Fabric")
                    continue
                meta = _read_mod(archive, provided)
            mods.append((name, meta))
            files_by_id.setdefault(meta["id"], []).append(name)
        except (OSError, ValueError, KeyError, TypeError, AttributeError, zipfile.BadZipFile):
            problems.append(f"{name}: файл повреждён, скачай его заново")

    for mod_id, files in files_by_id.items():
        if len(files) > 1:
            problems.append(f"Мод {mod_id} установлен несколько раз: {', '.join(files)}")

    for name, meta in mods:
        depends = meta.get("depends", {})
        if not isinstance(depends, dict):
            continue
        for dep, predicate in depends.items():
            if dep == "minecraft" and not version_matches(mc_version, predicate):
                problems.append(f"{name}: не подходит для Minecraft {mc_version} (нужна {predicate})")
            elif dep not in BUILTIN and dep not in provided:
                problems.append(f"{name}: не хватает мода {dep}")
    return problems
