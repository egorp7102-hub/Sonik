"""Убирает данные лаунчера с рабочего стола в AppData. Только переносит, ничего не удаляет."""
import os

DESKTOP_NAMES = {"desktop", "рабочий стол", "робочий стіл"}
# только то, что создаёт сам лаунчер
ITEMS = ("clean_minecraft", "launcher_backup", "accounts.json", "accounts.json.bak", "settings.json",
         "settings.json.bak", "journal.json", "friends.json", "favorites.json", "profiles.json",
         "servers_favorite.json", "aura_extras.json", "authlib-injector.jar", "aura_game.log", "aura_error.log")


def data_dir(base, appdata):
    """Папка для данных. Если перенести не удалось, остаётся прежняя."""
    if not appdata or os.path.basename(os.path.normpath(base)).lower() not in DESKTOP_NAMES:
        return base
    target = os.path.join(appdata, "AuraClient")
    moved = []
    try:
        if os.path.isdir(os.path.join(target, "clean_minecraft")):
            return target
        os.makedirs(target, exist_ok=True)
        if not os.path.isdir(os.path.join(base, "clean_minecraft")):
            return target  # новая установка, переносить нечего
        for name in ITEMS:
            source, destination = os.path.join(base, name), os.path.join(target, name)
            if os.path.exists(source) and not os.path.exists(destination):
                os.rename(source, destination)
                moved.append((source, destination))
        return target
    except OSError:
        for source, destination in reversed(moved):
            os.rename(destination, source)
        return base
