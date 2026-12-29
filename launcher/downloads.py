"""Тексты для центра загрузок: размер, скорость, оставшееся время."""


def size_text(count):
    if count >= 1024 ** 2:
        return f"{count / 1024 ** 2:.1f} МБ"
    return f"{count / 1024:.0f} КБ"


def time_text(seconds):
    seconds = int(seconds)
    return f"{seconds // 60} мин {seconds % 60} с" if seconds >= 60 else f"{seconds} с"


def remaining(done, total, elapsed):
    """Оценка остатка по средней скорости. Пусто, пока считать рано."""
    if elapsed < 2 or done <= 0 or total <= done:
        return ""
    return f"осталось ~{time_text(elapsed * (total - done) / done)}"


def file_status(label, received, total, elapsed):
    parts = [size_text(received) + (f" из {size_text(total)}" if total else "")]
    if elapsed >= 0.5:
        parts.append(size_text(received / elapsed) + "/с")
    if total:
        parts.append(remaining(received, total, elapsed))
    return f"{label}: " + ", ".join(p for p in parts if p)
