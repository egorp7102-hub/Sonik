"""Тихие звуки кнопок и мелодия при запуске. Только Windows."""
import io
import math
import os
import struct
import wave

try:
    import winsound
except ImportError:
    winsound = None


def make_wav(notes, rate=22050, volume=0.22):
    """notes: список (частота, секунды)."""
    frames = bytearray()
    for frequency, seconds in notes:
        count = int(rate * seconds)
        for i in range(count):
            fade = min(1.0, i / 200, (count - i) / (count * 0.6))
            value = math.sin(2 * math.pi * frequency * i / rate) * volume * fade
            frames += struct.pack("<h", int(value * 32767))
    buffer = io.BytesIO()
    with wave.open(buffer, "wb") as out:
        out.setnchannels(1)
        out.setsampwidth(2)
        out.setframerate(rate)
        out.writeframes(bytes(frames))
    return buffer.getvalue()


SOUNDS = {
    "click": [(880, 0.05)],
    "start": [(523, 0.12), (659, 0.12), (784, 0.12), (1047, 0.3)],
}


def play(folder, name):
    if winsound is None:
        return
    try:
        path = os.path.join(folder, f"sound_{name}.wav")
        if not os.path.isfile(path):
            with open(path, "wb") as f:
                f.write(make_wav(SOUNDS[name]))
        winsound.PlaySound(path, winsound.SND_FILENAME | winsound.SND_ASYNC | winsound.SND_NODEFAULT)
    except (OSError, RuntimeError):
        pass  # без звука тоже можно
