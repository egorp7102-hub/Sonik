"""Новости на главной: берутся из launcher/news.txt в репозитории."""
import threading
import urllib.request

URL = "https://raw.githubusercontent.com/egorp7102-hub/Sonik/main/launcher/news.txt"


def parse(text):
    """(заголовок, текст) или None, если новостей нет. Первая строка это заголовок."""
    lines = [line.strip() for line in text.replace("\ufeff", "").splitlines() if line.strip()]
    if not lines:
        return None
    return lines[0][:60], "\n".join(line[:80] for line in lines[1:5])


def _fetch():
    request = urllib.request.Request(URL, headers={"User-Agent": "AuraLauncher"})
    with urllib.request.urlopen(request, timeout=10) as response:
        return parse(response.read(4000).decode("utf-8", "replace"))


def load(root, title_label, body_label):
    """Скачивает в фоне. Без интернета на экране остаётся прежний текст."""
    result = []

    def worker():
        try:
            result.append(_fetch())
        except Exception:
            result.append(None)

    def show():
        if not result:
            root.after(300, show)
        elif result[0]:
            title_label.config(text=result[0][0])
            body_label.config(text=result[0][1])

    threading.Thread(target=worker, daemon=True).start()
    root.after(300, show)
