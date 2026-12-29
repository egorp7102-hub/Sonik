"""Загрузка процессора и памяти без сторонних библиотек (Windows и Linux)."""
import ctypes
import os


def memory():
    """(занято ГБ, всего ГБ) или None."""
    try:
        if os.name == "nt":
            class Status(ctypes.Structure):
                _fields_ = [("length", ctypes.c_ulong), ("load", ctypes.c_ulong)] + [
                    (n, ctypes.c_ulonglong) for n in ("total", "avail", "pt", "pa", "vt", "va", "ext")]
            status = Status()
            status.length = ctypes.sizeof(Status)
            if not ctypes.windll.kernel32.GlobalMemoryStatusEx(ctypes.byref(status)):
                return None
            total, free = status.total, status.avail
        else:
            with open("/proc/meminfo", encoding="utf-8") as f:
                info = {line.split(":")[0]: int(line.split()[1]) * 1024 for line in f}
            total, free = info["MemTotal"], info["MemAvailable"]
        return (total - free) / 1024 ** 3, total / 1024 ** 3
    except (OSError, KeyError, ValueError, AttributeError):
        return None


def cpu_times():
    """(простой, всего) с момента включения или None."""
    try:
        if os.name == "nt":
            idle, kernel, user = (ctypes.c_ulonglong() for _ in range(3))
            if not ctypes.windll.kernel32.GetSystemTimes(*map(ctypes.byref, (idle, kernel, user))):
                return None
            return idle.value, kernel.value + user.value
        with open("/proc/stat", encoding="utf-8") as f:
            values = [int(x) for x in f.readline().split()[1:9]]
        return values[3] + values[4], sum(values)
    except (OSError, ValueError, IndexError, AttributeError):
        return None


def cpu_percent(before, after):
    if not before or not after or after[1] <= before[1]:
        return None
    return max(0, min(100, round(100 * (1 - (after[0] - before[0]) / (after[1] - before[1])))))
