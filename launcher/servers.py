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


def _varint(value):
    out = bytearray()
    while True:
        byte = value & 0x7F
        value >>= 7
        out.append(byte | (0x80 if value else 0))
        if not value:
            return bytes(out)


def _read_exact(stream, size):
    data = stream.read(size)
    if len(data) != size:
        raise OSError("обрыв связи")
    return data


def _read_varint(stream):
    value = 0
    for shift in range(0, 35, 7):
        byte = _read_exact(stream, 1)[0]
        value |= (byte & 0x7F) << shift
        if not byte & 0x80:
            return value
    raise ValueError("слишком длинное число")


def status(address, timeout=4):
    """Пинг и число игроков по обычному запросу статуса Minecraft."""
    parsed = parse(address)
    if not parsed:
        return "неверный адрес"
    host, port = parsed
    started = time.time()
    try:
        with socket.create_connection((host, port), timeout=timeout) as connection:
            ping = int((time.time() - started) * 1000)
            name = host.encode("idna")
            hello = (b"\x00" + _varint(767) + _varint(len(name)) + name
                     + port.to_bytes(2, "big") + b"\x01")
            connection.sendall(_varint(len(hello)) + hello + b"\x01\x00")
            try:
                with connection.makefile("rb") as stream:
                    _read_varint(stream)  # длина пакета
                    _read_varint(stream)  # номер пакета
                    size = _read_varint(stream)
                    if not 0 < size <= 1_000_000:
                        raise ValueError("странный ответ")
                    players = json.loads(_read_exact(stream, size).decode("utf-8"))["players"]
                return f"онлайн {int(players['online'])}/{int(players['max'])}, {ping} мс"
            except (OSError, ValueError, KeyError, TypeError):
                return f"доступен, {ping} мс"
    except (OSError, UnicodeError):
        return "не отвечает"
