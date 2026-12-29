"""Окно нового интерфейса. Запускается из AuraWeb.pyw отдельным процессом.

Обмен с лаунчером идёт строками JSON через stdin и stdout.
"""
import json
import os
import sys
import threading

import webview

PAGE = os.path.join(os.path.dirname(os.path.abspath(__file__)), "web", "index.html")


class Api:
    def __init__(self):
        self._window = None
        self._maximized = False

    def send(self, action, value=None):
        if action == "minimize":
            self._window.minimize()
        elif action == "maximize":
            self._window.restore() if self._maximized else self._window.maximize()
            self._maximized = not self._maximized
        elif action == "close":
            self._window.destroy()
        else:
            print(json.dumps({"action": action, "value": value}), flush=True)


def listen(window):
    window.events.loaded.wait()
    print(json.dumps({"action": "ready"}), flush=True)
    for line in sys.stdin:
        message = json.loads(line)
        if "state" in message:
            window.evaluate_js(f"render({json.dumps(message['state'])})")
        elif message.get("show"):
            window.restore()
        else:
            window.minimize()


def main():
    api = Api()
    api._window = webview.create_window("Aura Client", PAGE, js_api=api, width=1280, height=720,
                                        min_size=(960, 540), frameless=True, easy_drag=False,
                                        background_color="#0C0424")
    webview.start(lambda: threading.Thread(target=listen, args=(api._window,), daemon=True).start())


if __name__ == "__main__":
    main()
