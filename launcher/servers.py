"""Любимые серверы: список и проверка, открыт ли порт."""
import json
import os
import re
import socket
import time


def parse(address):
    """'host' или 'host:порт' -> (host, порт). None, если адрес неверный."""
    match = re.fullmatch(r"([A-Za-z0-9._-]{1,253})(?::(\d{1,5}))?", (address or "").strip())
    if not match:
        return None
    port = int(match.group(2) or 25565)
    return (match.group(1), port) if 0 < port < 65536 else None


def load(path):
    try:
        with open(path, "r", encoding="utf-8") as f:
            return [a for a in json.load(f) if isinstance(a, str) and parse(a)]
    except (OSError, ValueError, TypeError):
        return []


def save(path, addresses):
    with open(path + ".tmp", "w", encoding="utf-8") as f:
        json.dump(addresses, f, indent=2)
    os.replace(path + ".tmp", path)


def check(address, timeout=4):
    host, port = parse(address)
    started = time.time()
    try:
        with socket.create_connection((host, port), timeout=timeout):
            return f"доступен, {int((time.time() - started) * 1000)} мс"
    except (OSError, UnicodeError):
        return "не отвечает"
