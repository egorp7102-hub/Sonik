import base64
import ctypes
import hashlib
import io
import json
import math
import os
import random
import re
import shutil
import subprocess
import sys
import threading
import time
import traceback
sys.dont_write_bytecode = True  # не создавать __pycache__ рядом с лаунчером
import tkinter as tk
from tkinter import filedialog, messagebox, simpledialog, ttk
import tkinter.font as tkfont
import urllib.error
import urllib.parse
import urllib.request
import webbrowser
import uuid
import zipfile
import ssl
from archive_safety import (
    apply_file_transaction, normalize_relative_path, recover_prepared_transactions,
    restore_file_transaction, sha256_file, validate_zip_archive,
)
from cloud_sync import (
    ensure_cloud_root, list_snapshots, publish_settings_snapshot,
    sync_backup_archive, write_game_cloud_link,
)
from cloud_api import AuraCloudApi, AuraCloudError
from version_support import java_major_for_minecraft
from mod_check import check_mods
import profiles as game_profiles
from extras_window import ExtrasWindow
import achievements
import fun_window
import home_page
import festive
import home_extras
import playtime
import downloads
import autoupdate
import data_location
import rounded
import gallery
import info_windows

try:
    from PIL import Image, ImageTk
except ImportError:
    Image = ImageTk = None


def _use_certifi():
    """На части Windows системных сертификатов не хватает (CERTIFICATE_VERIFY_FAILED), берём набор из certifi."""
    try:
        import certifi
        context = ssl.create_default_context(cafile=certifi.where())
        urllib.request.install_opener(urllib.request.build_opener(urllib.request.HTTPSHandler(context=context)))
    except Exception as exc:
        print("certifi недоступен, используются системные сертификаты:", exc)


_use_certifi()


try:
    import minecraft_launcher_lib
except ImportError:
    # без консоли ошибку иначе не увидеть
    hidden = tk.Tk()
    hidden.withdraw()
    messagebox.showerror(
        "Aura Client",
        "Не установлена библиотека.\nВыполни в cmd:\npy -m pip install minecraft-launcher-lib",
    )
    raise SystemExit(1)

BG_COLOR = "#0B0620"
PANEL_COLOR = "#160C38"
ACCENT_BASE = (176, 92, 235)
TEXT_COLOR = "#FFFFFF"
SUBTEXT_COLOR = "#8A8E9E"
SIDEBAR_W = 230
SIDE_BG = "#0D0724"
PAGE_BG = "#0B0620"
CARD_BG = "#160C38"
ACCENT_HEX = "#B05CEB"

# В собранном .exe __file__ указывает во временную папку, поэтому берём папку самого .exe
BASE_DIR = os.path.dirname(
    os.path.abspath(sys.executable if getattr(sys, "frozen", False) else __file__)
)
IS_WIN = os.name == "nt"
IS_MAC = sys.platform == "darwin"

# Windows: данные рядом с .exe. macOS и Linux: в папке пользователя, потому что внутрь .app писать нельзя
if IS_WIN:
    DATA_DIR = data_location.data_dir(BASE_DIR, os.environ.get("APPDATA", ""))
elif not getattr(sys, "frozen", False):
    DATA_DIR = BASE_DIR
elif IS_MAC:
    DATA_DIR = os.path.join(os.path.expanduser("~"), "Library", "Application Support", "AuraLauncher")
else:
    DATA_DIR = os.path.join(os.environ.get("XDG_DATA_HOME") or os.path.join(os.path.expanduser("~"), ".local", "share"),
                            "AuraLauncher")
os.makedirs(DATA_DIR, exist_ok=True)

ACCOUNTS_FILE = os.path.join(DATA_DIR, "accounts.json")
SETTINGS_FILE = os.path.join(DATA_DIR, "settings.json")
JOURNAL_FILE = os.path.join(DATA_DIR, "journal.json")
JOURNAL_KEEP = 200
FRIENDS_FILE = os.path.join(DATA_DIR, "friends.json")
FAVORITES_FILE = os.path.join(DATA_DIR, "favorites.json")
INJECTOR_PATH = os.path.join(DATA_DIR, "authlib-injector.jar")

CLEAN_MC_DIR = os.path.join(DATA_DIR, "clean_minecraft")
if IS_WIN:
    LEGACY_MC_DIR = os.path.join(os.environ.get("APPDATA", ""), ".minecraft")
elif IS_MAC:
    LEGACY_MC_DIR = os.path.join(os.path.expanduser("~"), "Library", "Application Support", "minecraft")
else:
    LEGACY_MC_DIR = os.path.join(os.path.expanduser("~"), ".minecraft")
LOG_FILE = os.path.join(DATA_DIR, "aura_game.log")
ERROR_LOG_FILE = os.path.join(DATA_DIR, "aura_error.log")
MRPACK_MARKER = ".aura-modrinth-pack.json"


def _side_rounded_points(width, height, radius, steps=16):
    """Points for a rectangle with rounded left/right ends and straight top/bottom edges."""
    w = max(2.0, float(width))
    h = max(2.0, float(height))
    r = max(0.0, min(float(radius), h / 2.0, w / 2.0))
    if r <= 0.0:
        return [0, 0, w, 0, w, h, 0, h]

    points = [r, 0, w - r, 0]
    for index in range(1, steps + 1):
        angle = -math.pi / 2.0 + math.pi * index / steps
        points.extend((w - r + r * math.cos(angle),
                       h / 2.0 + r * math.sin(angle)))
    points.extend((r, h))
    for index in range(1, steps + 1):
        angle = math.pi / 2.0 + math.pi * index / steps
        points.extend((r + r * math.cos(angle),
                       h / 2.0 + r * math.sin(angle)))
    return points


class AuraButton(tk.Canvas):
    """Canvas-кнопка Aura с прямоугольными углами."""

    def __init__(self, master=None, **kw):
        self._text = kw.pop("text", "")
        self._command = kw.pop("command", None)
        self._bg = kw.pop("bg", "#262B45")
        self._fg = kw.pop("fg", TEXT_COLOR)
        self._active_bg = kw.pop("activebackground", "#403064")
        self._active_fg = kw.pop("activeforeground", self._fg)
        self._font = kw.pop("font", ("Segoe UI", 9, "bold"))
        self._padx, self._pady = int(kw.pop("padx", 12)), int(kw.pop("pady", 5))
        self._state = kw.pop("state", "normal")
        self._outline = kw.pop("highlightbackground", "#65469A")
        self._hover = self._pressed = False
        cursor = kw.pop("cursor", "hand2")
        for k in ("relief", "bd", "activeborderwidth"):
            kw.pop(k, None)
        try:
            parent_bg = master.cget("bg")
        except (AttributeError, tk.TclError):
            parent_bg = SIDE_BG
        self._font_obj = tkfont.Font(master=master, font=self._font)
        width = kw.pop("width", None) or max(42, self._font_obj.measure(self._text)+self._padx*2+18)
        height = kw.pop("height", None) or max(30, self._font_obj.metrics("linespace")+self._pady*2+10)
        super().__init__(master, bg=parent_bg, width=width, height=height,
                         bd=0, highlightthickness=0, cursor=cursor, takefocus=1, **kw)
        self.bind("<Configure>", self._draw)
        self.bind("<Enter>", lambda _e: self._set_hover(True))
        self.bind("<Leave>", lambda _e: self._set_hover(False))
        self.bind("<ButtonPress-1>", self._press)
        self.bind("<ButtonRelease-1>", self._release)
        self.bind("<Return>", self._keyboard_activate)
        self.bind("<space>", self._keyboard_activate)
        self._draw()

    def _set_hover(self, value):
        self._hover = value
        if not value:
            self._pressed = False
        self._draw()

    def _press(self, _event=None):
        if self._state != "disabled":
            self._pressed = True
            self._draw()

    def _release(self, _event=None):
        pressed = self._pressed
        self._pressed = False
        self._draw()
        if pressed and self._state != "disabled" and self._command:
            self._command()

    def _keyboard_activate(self, _event=None):
        if self._state != "disabled":
            self._pressed = True
            self._release()

    def _draw(self, _event=None):
        self.delete("aura-button")
        w = max(2, self.winfo_width(), int(float(super().cget("width"))))
        h = max(2, self.winfo_height(), int(float(super().cget("height"))))
        fill = self._active_bg if (self._hover or self._pressed) else self._bg
        fg = self._active_fg if self._hover else self._fg
        if self._state == "disabled":
            fill, fg = "#292536", "#777184"
        self.create_rectangle(0, 0, w - 1, h - 1, fill=fill,
                              outline=self._outline, width=1, tags="aura-button")
        self.create_text(w/2, h/2, text=self._text, font=self._font, fill=fg, tags="aura-button")

    def configure(self, cnf=None, **kw):
        if cnf is not None and not isinstance(cnf, dict):
            return super().configure(cnf)
        opts = dict(cnf or {})
        opts.update(kw)
        canvas_opts = {}
        for k, v in opts.items():
            if k == "text": self._text = v
            elif k == "command": self._command = v
            elif k == "bg": self._bg = v
            elif k == "fg": self._fg = v
            elif k == "activebackground": self._active_bg = v
            elif k == "activeforeground": self._active_fg = v
            elif k == "font":
                self._font = v
                self._font_obj = tkfont.Font(master=self, font=v)
            elif k == "padx": self._padx = int(v)
            elif k == "pady": self._pady = int(v)
            elif k == "state": self._state = v
            elif k == "highlightbackground": self._outline = v
            elif k in ("relief", "bd", "activeborderwidth", "highlightcolor", "highlightthickness"): pass
            else: canvas_opts[k] = v
        if canvas_opts: super().configure(**canvas_opts)
        if any(k in opts for k in ("text","font","padx","pady")):
            super().configure(width=max(42,self._font_obj.measure(self._text)+self._padx*2+18),
                              height=max(30,self._font_obj.metrics("linespace")+self._pady*2+10))
        self._draw()

    config = configure

    def cget(self, key):
        props = {"state":self._state,"text":self._text,"command":self._command,"bg":self._bg,"fg":self._fg}
        return props[key] if key in props else super().cget(key)


class AuraEntry(tk.Frame):
    """Поле ввода с закруглённой рамкой."""

    def __init__(self, master=None, **kw):
        self._fill = kw.pop("bg", "#0B0E15")
        try: frame_bg = master.cget("bg")
        except (AttributeError, tk.TclError): frame_bg = SIDE_BG
        for k in ("relief","bd","highlightthickness"): kw.pop(k, None)
        chars = kw.get("width", 20)
        super().__init__(master, bg=frame_bg, bd=0, highlightthickness=0,
                         height=38, width=max(150,int(chars)*9))
        self.pack_propagate(False)
        self.surface = tk.Canvas(self,bg=frame_bg,bd=0,highlightthickness=0)
        self.surface.place(x=0,y=0,relwidth=1,relheight=1)
        self.entry = tk.Entry(self,bg=self._fill,bd=0,relief="flat",highlightthickness=0,**kw)
        self.entry.place(x=10,y=4,relwidth=1,relheight=1,width=-20,height=-8)
        tk.Frame.bind(self,"<Configure>",self._redraw)
        self.entry.bind("<FocusIn>",lambda _e:self._redraw("#B05CEB"))
        self.entry.bind("<FocusOut>",lambda _e:self._redraw("#39285F"))

    def _redraw(self, color="#39285F"):
        w,h=max(2,self.winfo_width()),max(2,self.winfo_height())
        self.surface.delete("field")
        self.surface.create_rectangle(0, 0, w - 1, h - 1, fill=self._fill,
                                      outline=color, width=1, tags="field")

    def get(self): return self.entry.get()
    def insert(self,index,value): return self.entry.insert(index,value)
    def delete(self,first,last=None): return self.entry.delete(first,last) if last is not None else self.entry.delete(first)
    def bind(self,sequence=None,func=None,add=None): return self.entry.bind(sequence,func,add)
    def focus_set(self): return self.entry.focus_set()


class AuraCombo(tk.Frame):
    """Закруглённая оболочка вокруг ttk.Combobox."""

    def __init__(self, master=None, **kw):
        try: frame_bg = master.cget("bg")
        except (AttributeError, tk.TclError): frame_bg = SIDE_BG
        style_name = kw.pop("style","Aura.Inner.TCombobox")
        chars = int(kw.get("width",20))
        super().__init__(master,bg=frame_bg,bd=0,highlightthickness=0,
                         height=38,width=max(130,chars*9+28))
        self.pack_propagate(False)
        self.surface=tk.Canvas(self,bg=frame_bg,bd=0,highlightthickness=0)
        self.surface.place(x=0,y=0,relwidth=1,relheight=1)
        self.combo=ttk.Combobox(self,style=style_name,**kw)
        self.combo.place(x=7,y=3,relwidth=1,relheight=1,width=-14,height=-6)
        tk.Frame.bind(self,"<Configure>",self._redraw)
        self.combo.bind("<FocusIn>",lambda _e:self._redraw("#B05CEB"))
        self.combo.bind("<FocusOut>",lambda _e:self._redraw())

    def _redraw(self,color="#39285F"):
        w,h=max(2,self.winfo_width()),max(2,self.winfo_height())
        self.surface.delete("field")
        self.surface.create_rectangle(0, 0, w - 1, h - 1, fill="#0B0E15",
                                      outline=color, width=1, tags="field")

    def bind(self,sequence=None,func=None,add=None): return self.combo.bind(sequence,func,add)
    def configure(self,cnf=None,**kw): return self.combo.configure(cnf,**kw)
    config=configure
    def cget(self,key): return self.combo.cget(key)
    def get(self): return self.combo.get()
    def set(self,value): return self.combo.set(value)
    def current(self,newindex=None): return self.combo.current(newindex)
    def __getitem__(self,key): return self.combo[key]
    def __setitem__(self,key,value): self.combo[key]=value


Button = AuraButton


class AuraCheckbutton(tk.Frame):
    """Checkbox Aura с округлённым индикатором, связанный с Tk Variable."""

    def __init__(self, master=None, **kw):
        self.variable = kw.pop("variable")
        self.command = kw.pop("command", None)
        self.text = kw.pop("text", "")
        self.state = kw.pop("state", "normal")
        self.fg = kw.pop("fg", TEXT_COLOR)
        self.bg = kw.pop("bg", CARD_BG)
        self.font = kw.pop("font", ("Segoe UI", 10))
        self.select_color = kw.pop("selectcolor", "#B05CEB")
        for key in ("activebackground", "activeforeground", "onvalue", "offvalue",
                    "indicatoron", "relief", "bd", "highlightthickness"):
            kw.pop(key, None)
        super().__init__(master, bg=self.bg, bd=0, highlightthickness=0, cursor="hand2", **kw)
        self.indicator = tk.Canvas(self, width=22, height=22, bg=self.bg,
                                   bd=0, highlightthickness=0, cursor="hand2")
        self.indicator.pack(side="left", padx=(2, 8), pady=2)
        self.label = tk.Label(self, text=self.text, bg=self.bg, fg=self.fg,
                              font=self.font, anchor="w", justify="left",
                              cursor="hand2", wraplength=700)
        self.label.pack(side="left", fill="x", expand=True, pady=2)
        self._hovered = False
        self._trace_id = self.variable.trace_add("write", self._refresh)
        for widget in (self, self.indicator, self.label):
            widget.bind("<Button-1>", self._toggle)
            widget.bind("<space>", self._toggle)
            widget.bind("<Enter>", self._hover)
            widget.bind("<Leave>", self._leave)
        self._refresh()

    def _refresh(self, *_args):
        self.indicator.delete("check")
        selected = bool(self.variable.get())
        fill = self.select_color if selected else "#171326"
        outline = "#B99BFF" if selected else "#55456F"
        self.indicator.create_rectangle(1, 1, 21, 21, fill=fill,
                                         outline=outline, width=1, tags="check")
        if selected:
            self.indicator.create_line(6, 11, 9, 14, 16, 7, fill="#FFFFFF",
                                       width=2, capstyle="butt", joinstyle="miter", tags="check")
        self.label.configure(fg=("#D9C9FF" if self._hovered else self.fg)
                             if self.state != "disabled" else "#777184")

    def _toggle(self, _event=None):
        if self.state == "disabled":
            return
        self.variable.set(not bool(self.variable.get()))
        if self.command:
            self.command()

    def _hover(self, _event=None):
        self._hovered = True
        self._refresh()

    def _leave(self, _event=None):
        self._hovered = False
        self._refresh()

    def configure(self, cnf=None, **kw):
        options = dict(cnf or {}) if cnf is None or isinstance(cnf, dict) else {}
        options.update(kw)
        if "text" in options:
            self.text = options.pop("text")
            self.label.configure(text=self.text)
        if "fg" in options:
            self.fg = options.pop("fg")
        if "bg" in options:
            self.bg = options.pop("bg")
            super().configure(bg=self.bg)
            self.label.configure(bg=self.bg)
            self.indicator.configure(bg=self.bg)
        if "font" in options:
            self.font = options.pop("font")
            self.label.configure(font=self.font)
        if "state" in options:
            self.state = options.pop("state")
        if "command" in options:
            self.command = options.pop("command")
        result = super().configure(**options) if options else None
        self._refresh()
        return result

    config = configure


def open_folder(path):
    """Открывает папку в проводнике, Finder или файловом менеджере."""
    if IS_WIN:
        os.startfile(path)
    elif IS_MAC:
        subprocess.Popen(["open", path])
    else:
        subprocess.Popen(["xdg-open", path])

MC_VERSION = "1.21.11"
MC_VERSIONS = ["1.21.11", "1.21.4", "1.16.5", "26.3"]  # версии с отдельными профилями Aura
ELY_URL = "https://authserver.ely.by/auth/"
INJECTOR_META_URL = "https://authlib-injector.yushi.moe/artifact/latest.json"
USER_AGENT = "AuraLauncher/5.0"


def offline_uuid(nick):
    """UUID офлайн-игрока: так же его считает сервер в offline-mode."""
    digest = bytearray(hashlib.md5(f"OfflinePlayer:{nick}".encode("utf-8")).digest())
    digest[6] = (digest[6] & 0x0F) | 0x30
    digest[8] = (digest[8] & 0x3F) | 0x80
    return str(uuid.UUID(bytes=bytes(digest)))


def ely_request(endpoint, payload):
    req = urllib.request.Request(
        ELY_URL + endpoint,
        data=json.dumps(payload).encode("utf-8"),
        headers={"Content-Type": "application/json", "User-Agent": USER_AGENT},
        method="POST",
    )
    with urllib.request.urlopen(req, timeout=15) as resp:
        body = resp.read().decode("utf-8")
    return json.loads(body) if body else {}


def ely_error_text(err):
    try:
        body = json.loads(err.read().decode("utf-8"))
        return body.get("errorMessage") or body.get("error") or str(err.code)
    except Exception:
        return str(err.code)


APP_VERSION = "6.2"
OLD_PACKS = ("AuraWeapons.zip",)
NEW_JAR_NAME = "aura-client-1.2.0.jar"  # кладётся рядом с лаунчером после сборки на GitHub
WEAPONS_NAME = "AuraPack.zip"
SKIN_URL = "https://skinsystem.ely.by/skins/{}.png"
SKIN_SITE = "https://ely.by/skins"
PERF_PREFIXES = ("sodium-fabric", "lithium-fabric", "ferritecore", "entityculling", "immediatelyfast", "modernfix",
                 "sodium-extra", "dynamic-fps", "dynamic_fps",
                 "badoptimizations")
CLIENT_JAR_NAME = "aura-client-1.0.0.jar"
MIN_LOADER = (0, 18, 1)
MODRINTH_URL = "https://api.modrinth.com/v2/project/{}/version?"
# проект на Modrinth, начало имени файла, обязателен ли
AUTO_MODS = (("fabric-api", "fabric-api", True), ("sodium", "sodium-fabric", False), ("lithium", "lithium-fabric", False),
             ("ferrite-core", "ferritecore", False), ("entityculling", "entityculling", False),
             ("immediatelyfast", "immediatelyfast", False), ("modernfix", "modernfix", False),
             ("sodium-extra", "sodium-extra", False), ("dynamic-fps", "dynamic-fps", False),
             ("badoptimizations", "badoptimizations", False))
MAX_RAM_GB = 3  # запасное значение, пока железо не определено


def detect_hardware():
    """Память, ядра и видеокарта. Работает на Windows, macOS и Linux."""
    info = {"ram": 0.0, "cores": os.cpu_count() or 2, "gpu": "", "integrated": True}
    try:
        if sys.platform.startswith("win"):
            class MemStatus(ctypes.Structure):
                _fields_ = [("length", ctypes.c_ulong), ("load", ctypes.c_ulong), ("total", ctypes.c_ulonglong),
                            ("avail", ctypes.c_ulonglong), ("ptotal", ctypes.c_ulonglong),
                            ("pavail", ctypes.c_ulonglong), ("vtotal", ctypes.c_ulonglong),
                            ("vavail", ctypes.c_ulonglong), ("ext", ctypes.c_ulonglong)]
            status = MemStatus()
            status.length = ctypes.sizeof(MemStatus)
            ctypes.windll.kernel32.GlobalMemoryStatusEx(ctypes.byref(status))
            info["ram"] = status.total / 1024 ** 3
            flags = getattr(subprocess, "CREATE_NO_WINDOW", 0)
            out = subprocess.run(["powershell", "-NoProfile", "-Command",
                                  "(Get-CimInstance Win32_VideoController).Name"],
                                 capture_output=True, text=True, timeout=8, creationflags=flags).stdout
            info["gpu"] = " / ".join(x.strip() for x in out.splitlines() if x.strip())
        elif sys.platform == "darwin":
            info["ram"] = int(subprocess.run(["sysctl", "-n", "hw.memsize"], capture_output=True, text=True,
                                             timeout=5).stdout.strip()) / 1024 ** 3
            out = subprocess.run(["system_profiler", "SPDisplaysDataType"], capture_output=True, text=True,
                                 timeout=10).stdout
            names = [line.split(":", 1)[1].strip() for line in out.splitlines() if "Chipset Model" in line]
            info["gpu"] = " / ".join(names)
        else:
            with open("/proc/meminfo", "r", encoding="utf-8") as f:
                for line in f:
                    if line.startswith("MemTotal"):
                        info["ram"] = int(line.split()[1]) / 1024 ** 2
                        break
            out = subprocess.run(["sh", "-c", "lspci 2>/dev/null | grep -i -E 'vga|3d|display'"],
                                 capture_output=True, text=True, timeout=5).stdout
            info["gpu"] = " / ".join(x.split(": ", 1)[-1].strip() for x in out.splitlines() if x.strip())
    except Exception as exc:
        print("Не удалось определить железо:", exc)
    gpu = info["gpu"].lower()
    discrete = bool(re.search(r"nvidia|geforce|rtx|gtx|radeon rx|radeon pro|arc a\d|rx \d", gpu))
    if "apple" in gpu or re.search(r"\bm[1-9]\b", gpu):
        discrete = info["ram"] >= 16
    info["integrated"] = not discrete
    return info


def hardware_plan(info):
    """Уровень (weak, mid, strong), число ГБ для игры, потолок ползунка."""
    ram = info["ram"] or 4.0
    cores = info["cores"]
    if ram <= 6 or cores <= 4 or (info["integrated"] and ram <= 8):
        tier = "weak"
    elif not info["integrated"] and ram >= 12 and cores >= 6:
        tier = "strong"
    else:
        tier = "mid"
    for limit, value in ((4, 2), (6, 3), (8, 4), (12, 5), (16, 6)):
        if ram <= limit:
            rec = value
            break
    else:
        rec = 8
    cap = int(max(2, min(12, ram - 2)))
    return tier, min(rec, cap), cap


TIER_NAMES = {"weak": "слабый ПК", "mid": "средний ПК", "strong": "мощный ПК"}
# ключи options.txt: дальность прорисовки и симуляции, графика (0 быстро, 1 красиво), частицы (0 все, 1 меньше, 2 минимум)
TIER_OPTIONS = {
    "weak": {"renderDistance": "6", "simulationDistance": "5", "graphicsMode": "0", "particles": "2",
             "entityDistanceScaling": "0.6", "biomeBlendRadius": "1", "ao": "false", "mipmapLevels": "2"},
    "mid": {"renderDistance": "10", "simulationDistance": "8", "graphicsMode": "1", "particles": "1",
            "entityDistanceScaling": "0.9", "biomeBlendRadius": "3", "mipmapLevels": "3"},
    "strong": {"renderDistance": "16", "simulationDistance": "12", "graphicsMode": "1", "particles": "0",
               "entityDistanceScaling": "1.0", "biomeBlendRadius": "5", "mipmapLevels": "4"},
}

LITE_PACK_NAME = "AuraLite.zip"
# То, что убирается в режиме «без дряни»: настройки options.txt, не трогающие управление и интерфейс.
MISC_OPTIONS = {"particles": "2", "entityShadows": "false", "ao": "false", "mipmapLevels": "0",
                "biomeBlendRadius": "0", "enableVsync": "false", "autosaveIndicator": "false", "maxFps": "260",
                "entityDistanceScaling": "0.5"}
# Ключи Sodium Extra, отвечающие за анимированные текстуры.
SODIUM_EXTRA_ANIM = ("water", "lava", "fire", "portal", "sculk_sensor", "block_animations")


def build_lite_pack():
    """Ресурспак, который убирает траву, папоротники и высокую траву (модель без геометрии)."""
    import io
    empty = '{"textures":{"particle":"minecraft:block/dirt"},"elements":[]}'
    buf = io.BytesIO()
    with zipfile.ZipFile(buf, "w", zipfile.ZIP_DEFLATED) as z:
        z.writestr("pack.mcmeta", json.dumps({"pack": {"pack_format": 75, "description": "Aura Lite: без травы",
                   "supported_formats": {"min_inclusive": 34, "max_inclusive": 99}}}))
        z.writestr("assets/aura/models/block/empty.json", empty)
        variant = json.dumps({"variants": {"": {"model": "aura:block/empty"}}})
        for name in ("short_grass", "fern", "grass"):
            z.writestr(f"assets/minecraft/blockstates/{name}.json", variant)
        tall = json.dumps({"variants": {"half=lower": {"model": "aura:block/empty"},
                                        "half=upper": {"model": "aura:block/empty"}}})
        for name in ("tall_grass", "large_fern"):
            z.writestr(f"assets/minecraft/blockstates/{name}.json", tall)
    return buf.getvalue()


ICON_DATA = """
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
"""

LOGO_DATA = """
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
RK5CYII=
"""


def _mix(a, b, t):
    return tuple(int(a[i] + (b[i] - a[i]) * t) for i in range(3))


def _hexc(c):
    return "#%02x%02x%02x" % c


def draw_mountain(canvas, width, height):
    """Фон лаунчера: фиолетовая ночь, полумесяц, снежная гора и тёмные холмы. Рисуется под любой размер."""
    rnd = random.Random(7)
    horizon = height * 0.80
    top, glow = (4, 2, 10), (138, 50, 205)
    steps = 56
    for i in range(steps):
        t = i / (steps - 1)
        color = _hexc(_mix(top, glow, t ** 2.6))
        y1 = int(horizon * i / steps)
        y2 = int(horizon * (i + 1) / steps) + 1
        canvas.create_rectangle(0, y1, width, y2, fill=color, outline="")
    canvas.create_rectangle(0, int(horizon), width, height, fill="#07030f", outline="")
    for _ in range(int(width * height / 9000)):
        x, y = rnd.randint(0, width), rnd.randint(0, int(height * 0.55))
        s = rnd.choice((1, 1, 2))
        canvas.create_rectangle(x, y, x + s, y + s, fill=rnd.choice(("#d9ccff", "#9a86d8", "#ffffff")), outline="")
    # полумесяц
    mx, my, r = width * 0.22, height * 0.26, max(9, height * 0.017)
    canvas.create_oval(mx - r, my - r, mx + r, my + r, fill="#efe6ff", outline="")
    sky = _hexc(_mix(top, glow, ((my / horizon)) ** 2.6))
    canvas.create_oval(mx - r * 0.55, my - r * 1.05, mx + r * 1.45, my + r * 0.95, fill=sky, outline="")

    # гора
    cx, peak, base = width * 0.5, height * 0.50, horizon + height * 0.02
    half = width * 0.46
    pts = []
    n = 70
    for i in range(n + 1):
        u = i / n * 2 - 1
        x = cx + u * half
        f = (1 - abs(u)) ** 1.75
        wobble = math.sin(i * 1.7) * height * 0.004 * (1 - abs(u))
        pts.append((x, base - (base - peak) * f + wobble))
    canvas.create_polygon([(cx - half, base)] + pts + [(cx + half, base)], fill="#2b1052", outline="")
    # тень на правом склоне
    shade = [(cx, peak)] + [p for p in pts if p[0] >= cx] + [(cx + half, base), (cx + half * 0.12, base)]
    canvas.create_polygon(shade, fill="#1d0a3b", outline="")
    # снежная шапка
    cap_y = peak + (base - peak) * 0.27
    cap = []
    for x, y in pts:
        if y <= cap_y:
            cap.append((x, y))
    if cap:
        zig = []
        count = 9
        x0, x1 = cap[0][0], cap[-1][0]
        for k in range(count + 1):
            x = x0 + (x1 - x0) * k / count
            zig.append((x, cap_y + (height * 0.03 if k % 2 else -height * 0.004) * (1 - abs(k / count * 2 - 1) * 0.3)))
        canvas.create_polygon(cap + list(reversed(zig)), fill="#cdb7f4", outline="")
        right_cap = [p for p in cap if p[0] >= cx]
        canvas.create_polygon([(cx, peak)] + right_cap + [(zig[-1][0], zig[-1][1]), (cx + (x1 - cx) * 0.2, cap_y)],
                              fill="#9f86d6", outline="")
    # дальние и ближние холмы
    for color, level, amp, phase in (("#190a30", 0.0, 0.035, 0.0), ("#0d0619", 0.045, 0.05, 2.1)):
        line = [(0, height)]
        for i in range(0, 81):
            x = width * i / 80
            y = horizon + height * (level - 0.025) + math.sin(i * 0.16 + phase) * height * amp * 0.5 \
                + math.sin(i * 0.41 + phase) * height * amp * 0.25
            line.append((x, y))
        line.append((width, height))
        canvas.create_polygon(line, fill=color, outline="")
    # лес справа и слева
    for side in (0, 1):
        for _ in range(26):
            x = (width * 0.62 + rnd.random() * width * 0.38) if side else rnd.random() * width * 0.3
            h = height * (0.05 + rnd.random() * 0.07)
            y = height * 0.97
            w = h * 0.34
            canvas.create_polygon([(x - w, y), (x, y - h), (x + w, y)], fill="#05020a", outline="")
            canvas.create_polygon([(x - w * 0.8, y - h * 0.35), (x, y - h * 1.15), (x + w * 0.8, y - h * 0.35)],
                                  fill="#05020a", outline="")


def draw_background(canvas, width, height):
    """Блочный пейзаж: небо, звёзды, луна, холмы и деревья. Рисуется под любой размер окна."""
    rnd = random.Random(41)
    size = 28
    top, bottom = (9, 10, 28), (74, 44, 128)
    for y in range(0, height, size):
        k = y / max(height, 1)
        color = "#%02x%02x%02x" % tuple(int(a + (b - a) * k) for a, b in zip(top, bottom))
        canvas.create_rectangle(0, y, width, y + size, fill=color, outline="")
    for _ in range(width * height // 12000):
        x, y = rnd.randrange(width), rnd.randrange(max(height * 2 // 3, 1))
        canvas.create_rectangle(x, y, x + 3, y + 3, fill="#CFC8FF", outline="")
    canvas.create_rectangle(width - 150, 55, width - 80, 125, fill="#EDE9FF", outline="")
    canvas.create_rectangle(width - 132, 72, width - 114, 90, fill="#C9C2EA", outline="")

    def block(x, y, color):
        canvas.create_rectangle(x, y, x + size, y + size, fill=color, outline="#101022")

    columns = width // size + 1
    for col in range(columns):
        x = col * size
        far = height - size * int(7 + 2 * math.sin(col / 4))
        for y in range(far, height, size):
            block(x, y, "#2B2555")
    for col in range(columns):
        x = col * size
        ground = height - size * int(4 + 1.5 * math.sin(col / 3 + 2))
        if col % 9 == 4:
            for n in range(1, 4):
                block(x, ground - n * size, "#5A3D2E")
            for dx, dy in ((-1, 3), (0, 3), (1, 3), (-1, 4), (0, 4), (1, 4), (0, 5)):
                block(x + dx * size, ground - dy * size, "#24663F")
        block(x, ground, "#3E9B4F")
        for y in range(ground + size, height, size):
            block(x, y, rnd.choice(("#6B4A35", "#604230", "#55525F")))


# Мод Aura Client (меню по правому Shift), собранный из исходников


# Ресурспак Aura: катаны, топоры, лук, арбалет, стрелы, еда и зелья
WEAPONS_DATA = """
UEsDBBQAAAAIACJ2g13x4RLdawEAAGYBAAA4AAAAYXNzZXRzL21pbmVjcmFmdC90ZXh0dXJlcy9pdGVtL2F1cmEyX25ldGhl
cml0ZV9zd29yZC5wbmcBZgGZ/olQTkcNChoKAAAADUlIRFIAAAAgAAAAIAgGAAAAc3p69AAAAS1JREFUeF5jZKAziNJd9R/Z
SkZ62g+yfM/LEnpaCQEgi0FYTEwOjKdNXA+m0UODJgDZ4kFpOU3SACxokeO7oXoiw5E5v8GhvOxyGE3shcc3LK6R43xA4hsW
56OW4wNMtMh7sARH08QGA9jyOV3iHFbCIad4UAk3ajnNAbXjnKhcgCteqZHa8ZbJMIvl+EMZHn1cDQ5dWPlODctBAKcDQJaD
LEYG827Jg7nUshyvA2DZDN0RcqEbwLUatQoZvGkAZAks6GHg0eoAqiZ0vA4ARcPJ520Mq28YolgKChVqFTg4HQCzHARmi4jB
EyEIgEKFplGAbDkIzGFNwRodNAEgy5VFDMB4n4YbRtlOraDHCpAtBzmAppahA0I+pykYuT6HAVgI0DXOsaUBmsbzYAUAYZwn
1Y6kRdQAAAAASUVORK5CYIJQSwMEFAAAAAgAInaDXVZIvFvMAAAAOAIAADEAAABhc3NldHMvbWluZWNyYWZ0L21vZGVscy9p
dGVtL25ldGhlcml0ZV9zd29yZC5qc29urc/BasMwDAbgVzE6u56TzIzlVUoJolZmg+sEWWUrJe8+bBjroGM79KKDf6TP/xVW
ZMoCo4JTzHRknGWMQqengNkHSh60AqEPOTMVGNUVEl6I7Z0NPDP2UyYJxFFoKu8Le9i0Ah/LmvDS1iVE9itxWfLE8S1IhVrC
i6DEJcOo9lar3avVyrlD9RlzSbehM04ra1pajpiovnemd1p9z0O158hF/u3197zOdINWg3muZ7vhh2nNS/vJ12zmbcdE869k
FXePrfgn94CG2/YJUEsDBBQAAAAIACJ2g12p52tnhwEAAIIBAAA2AAAAYXNzZXRzL21pbmVjcmFmdC90ZXh0dXJlcy9pdGVt
L2F1cmEyX25ldGhlcml0ZV9heGUucG5nAYIBff6JUE5HDQoaCgAAAA1JSERSAAAAIAAAACAIBgAAAHN6evQAAAFJSURBVHhe
xZa/DgFBEIfvhGhFQUkhOolaROUZFErRa1QqDZVHEKWCV1DqFTpRoNMIpSjIXDKyN7vOzt3u3ddczp39fjP2D9cxRLe2esNQ
zX7m54jb+ctZ7juu+EI6qp+Kx5PBzyHbxZn0zJeGA0eMVHJ5p5wd+boQKgDIsdVBFYuAHBFDsH8ClOuKKbQDKU7bufSqZ99X
qBywFgDleFXJ2QF0208rp/cixjugki0OJWdzHX5XjtUAIBOh9xT2MsT1r+L0nHofH+83rxOXx9r3Gt0FAXYAFRAK5QBMOEAl
jNwBikquI0YiTcKocvYyFDEhDx3AlDxUAJNydgDTclYAG3LtALbkWgFsyv8GsC0PDBCHHFCeBaK8Vdh5hwpne+UgbcW0cpty
qQNxVi4dRnFXjnhzIInKvx1IqnLpaG1U6++gv1vWSVSeJB9RFd2FcpGSlQAAAABJRU5ErkJgglBLAwQUAAAACAAidoNdGQUb
WskAAAAwAgAALwAAAGFzc2V0cy9taW5lY3JhZnQvbW9kZWxzL2l0ZW0vbmV0aGVyaXRlX2F4ZS5qc29urc/BasMwDAbgVxE6
u57TNGzLq5QSRKPMBtcJsgotJe8+bCh00LEdetHBP9Ln/4YLCSfFHvAUEh+FJu2D8unNUxo9xxENoPJFz8IZe7hhpCuLe7JB
Z6HtkFg9S1Ae6MK4GsAx5CXStS6rDzIuLHlOg4Qvr4WpicxKGuaEPeydgc2nM9B1h6ILpRwfw539MOBsTfORIpf3xjYG7uNQ
4ClI1n9j22dYY5vWQGt39Wr7A3T2vSvfuM9qPhaMPP1KFnHzwn5/Wi+ot67fUEsDBBQAAAAIACJ2g11JiX4hegEAAHUBAAA2
AAAAYXNzZXRzL21pbmVjcmFmdC90ZXh0dXJlcy9pdGVtL2F1cmEyX2RpYW1vbmRfc3dvcmQucG5nAXUBiv6JUE5HDQoaCgAA
AA1JSERSAAAAIAAAACAIBgAAAHN6evQAAAE8SURBVHheY2SgM+AxDfiPbCUjPe0HWW68cAY9rYQAkMUgbH/tBRi/+P8fTKOH
Bk0AssWD0nKapAFY0CLH90pNcQYVs0BwKH85vYEm9sLjGxbXyHE+IPENi/NRy/EBJlrkPViCo2ligwFs+ZwucQ4r4ZBTPKiE
G7Wc5oDacU5ULsAVr9RI7Sz4ggxmsXBUA0gZuCEBK9+pYTkI4KwUQJZDLYYDBXcJMJtaluN1ACyboTviZIE+uFajViGDNw2A
LHm7DBz8cGA+4SJVEzpeB4Cige3vL4bPi6tQLAWFCrUKHJwOgFkOArn7tjIghwSITdMoQLYcBHpdIXGOHh00ASDLhYy8wLj+
A2bZTq2ghwGUbIju81/MbFQLalwAngbQ45welsPLgYHwOQwwDZTPUdIAzBH0CnasgNqpe8gAAOfkVlJzLBwyAAAAAElFTkSu
QmCCUEsDBBQAAAAIACJ2g13004mYzAAAADYCAAAvAAAAYXNzZXRzL21pbmVjcmFmdC9tb2RlbHMvaXRlbS9kaWFtb25kX3N3
b3JkLmpzb26tz8FqwzAMBuBXETq7npPMjOVVSgmidhaD4wRZZSsl715sKOugYzv0ooN/pM//BVdinwR7wDkkf2QapQ/i55eJ
kpt8dKgAxX/JiX3GHi4Y6ezZPNigE1M7uEDzktyQPxd2uClAF/Ia6VyXZQrsVs95SQOHj0kKUxNehCQsCXvYGwW7d6PA2kPR
mVKO96HVVoHRNc1Hir68N7q1Cr7nodhj4Cz/9tpHXqObTkGnX8vZpvthGv1Wf3Kb1bzvGP34K1nE3XMr/sk9oeG2XQFQSwME
FAAAAAgAInaDXdpKUNR5AQAAdAEAADQAAABhc3NldHMvbWluZWNyYWZ0L3RleHR1cmVzL2l0ZW0vYXVyYTJfZGlhbW9uZF9h
eGUucG5nAXQBi/6JUE5HDQoaCgAAAA1JSERSAAAAIAAAACAIBgAAAHN6evQAAAE7SURBVHheY2CgEuAxDfgPwi/+/8eJQfLo
1rFQaj/M0Dun1oONCr/+kiQjGUlSjQTIsfh3gAfDJX4Fhi+nN8DtJcsBIMtJ9THIchhAdgTJUQCznNSgxmY5CDCRGwXEgAc7
X6AoQw9+mjoAZjmMxmY5yQ4gNvjRfY7ORwZUjwJslim4SzAYL5wBzzk0dQDIMmSAzkcHJGdDbKUZDOh9fABmsm7YAQ6Jt8sa
UOxDzv8wQLIDsAGQo2CWgwAowYEANgspDgF0gM1yYiyGAYoSIaWWk5wNkQE1LCfbAdSynCwHUNNykh1AbctJcgAtLCfaAbSy
nCgH0NJygg6gteV4HUAPy3E6ANnyp5kLcDYmqAEwKiN6+RxrXUBPn8MAPATo7XOUEBgIn8NDYKB8jlG1WqkZYO080g3ga+sN
awAAvqj798YrwzEAAAAASUVORK5CYIJQSwMEFAAAAAgAInaDXRdzWhbJAAAALgIAAC0AAABhc3NldHMvbWluZWNyYWZ0L21v
ZGVscy9pdGVtL2RpYW1vbmRfYXhlLmpzb26tz8FqwzAMBuBXETq7XtI0bMurlBJErSwGxwmyCi0l715sKLTQsR160cE/0uf/
igsJR8UOcPKRj0KDdl55+hgpupGDQwOofNaTcMIOrhjowlK92KCT0LZ3nqY5up7OjKsBdD4tgS5lVUcvbmFJc+zF/4yakZLI
rKR+jtjBvjKw+a4MtO0h20IxhcdwZ78MVLak6UiB83ttawP3ccjw4CXpv7HtK6y2dWOgsbtytXkCK/vZ5m/cZzEfCwYefiWz
uHljvz+tN9Rb1xtQSwMEFAAAAAgAInaDXVIh2xltAQAAaAEAADMAAABhc3NldHMvbWluZWNyYWZ0L3RleHR1cmVzL2l0ZW0v
YXVyYTJfaXJvbl9zd29yZC5wbmcBaAGX/olQTkcNChoKAAAADUlIRFIAAAAgAAAAIAgGAAAAc3p69AAAAS9JREFUeF7tljEK
wkAQRZMggnaewkbBIKSKd7GUXMQrKKh4Dus0KoqFhRfRwkJlRmcZN8lqMbtRyIcQC+HN/Pk7G99zrE4vvnOk75IP8Pli5hL5
FIDhWe9P+IDgrbthRRz8k3ArGSBr+byjsO11wwG6fDykVrhq3jRrPvNS5k0zr+AmBTbOHgXOathIeefcycxpw/HEgyq4dUnP
/KtTUDRXibTXTJYRuB/F8Df8kKD9LgEHFV4KAH+BlZLREH9LwY0F0DHTi1hOx3irSS2Zj9dinhO7TSpWgDGEAL9dL942Xb1F
BVyRWjiFBRAcNGk1sGuSdQc4HJScfbScFyGlTAb0zgnOLx+pAGZOgd55UG+Kha1IKgN65y7gyoEyOicFZXVOwnBREa5sz5XU
Yvk7PQCxR20v+yBgJAAAAABJRU5ErkJgglBLAwQUAAAACAAidoNdDR9Ks8kAAAAzAgAALAAAAGFzc2V0cy9taW5lY3JhZnQv
bW9kZWxzL2l0ZW0vaXJvbl9zd29yZC5qc29urc/BasMwDAbgVzE6u56TzIzlVUoJolYWg2sHWWUrJe8+bBjroGM79KKDf6TP
/xVWZEoCo4JTSHRknGUMQqenBZNfKHrQCoQ+5MxUYFRXiHghtnc28MzYT4Fzmsp7Zg+bVuBDWSNe2qYsgf1KXHKaOLwtUo2W
cBaUkBOMam+12r1arZw7VJoxlXgbOuO0sqal5YiR6ntneqfV9zxUew5c5N9ef8/rTDdoNZjnerYbfpjWvLSffM1m3naMNP9K
VnH32Ip/cg9ouG2fUEsDBBQAAAAIACJ2g13NFVF0dQEAAHABAAAxAAAAYXNzZXRzL21pbmVjcmFmdC90ZXh0dXJlcy9pdGVt
L2F1cmEyX2lyb25fYXhlLnBuZwFwAY/+iVBORw0KGgoAAAANSUhEUgAAACAAAAAgCAYAAABzenr0AAABN0lEQVR4Xt2WPQrC
QBBGV7ES8RZ2Fh7AwtIjpLQUO09iJxYqlrmHqQKioI3XELFVJjDLZtzEnf0L+CCYINn3zSSbXSE8MRyN33DUAf9TXcfVj4Ne
z8diqPx8Zw1pHcBG3H89i/tul6yFKeUJBxiEW/EySaTi0e0JDMHuAMq5rUZUOdDmVM5lvTmUbqHyoAFQjr86OTuAaftp5fRa
xfsj0MkW85nY7bdy5gQNADIVek1hT0Pd1wyBeQ6s0rToxCnPSj51/jt9BygQCuUAvHCATujcARO5iRhxegl1lXPk7Gmo4kNu
HcCX3CqATzk7gG85K0AIuXGAUHKjACHlPwOEltcGiCGvDKDKB5Np5WbCB1+rYazKtWtBzMoR2YHYlZc60ETlsgNNVS47AOs3
7mCqts5RqNvr/TUfdQf8PsVlfiAAAAAASUVORK5CYIJQSwMEFAAAAAgAInaDXX1yp1fHAAAAKwIAACoAAABhc3NldHMvbWlu
ZWNyYWZ0L21vZGVscy9pdGVtL2lyb25fYXhlLmpzb26tz8GKwjAQBuBXGeYcY2otal9FpAx2ug3EtExGUKTvviQguOCye/Ay
h/zMfPkfOJNwVGwBLz7yWWjQ1itf1iPFfuTQowFUvulVOGELDwx0Z3FvNugqtOm8TLGjG+NiAHuf5kD3sqejl35mSVPsxH+N
moWSyKSkforYwtEZWB2cgaY5ZVgopvAabu3egLMlTWcKnN8rWxl4jlOGBy9J/41t3mGVrWoDtd2Wq/UP0Nldk7/xnMV8LRh4
+JXM4uqD/f60PlBvWb4BUEsDBBQAAAAIACJ2g107AMZ8dAEAAG8BAAA1AAAAYXNzZXRzL21pbmVjcmFmdC90ZXh0dXJlcy9p
dGVtL2F1cmEyX2dvbGRlbl9zd29yZC5wbmcBbwGQ/olQTkcNChoKAAAADUlIRFIAAAAgAAAAIAgGAAAAc3p69AAAATZJREFU
eF5jZKAzyDJi+49sJSM97QdZPnWBJT2thACQxSD8/5I9BH87AKbRQ4MmAMXiwWg5TdIALGhR4lulkSHbxg0cytPO/aKJvfD4
hsc1UpwPTHxD43zUcnyAiSZ5D5rgaJrYYABbPqdLnMNKOJQU/+3AqOW0B9SOc6JyAc5ERYXUzoIvzGAWp4tJMjAYPQc3JODl
OxUsBwGclQLIcrDFSECvSwHCo5LleB0Ay2YYjli3EFyrUauQwZsGQJbMfPUcJRQuBcVTNaXjdQAoGh48kmKoPIMaU6BQoVZp
h9MBMMtBYOs+eQbkkACxaRoFyJaDQHbCcazRQRMAstxLRAGMsbVcqRX0MIASueg+V5B7RrWgxgXgaQA9zulhObwcGAifwwDT
QPkcBcASHrUTGElgQC0fSAAAjplWex+DM6kAAAAASUVORK5CYIJQSwMEFAAAAAgAInaDXQkoM9fLAAAANQIAAC4AAABhc3Nl
dHMvbWluZWNyYWZ0L21vZGVscy9pdGVtL2dvbGRlbl9zd29yZC5qc29urc/BasMwDAbgVxE6u56TzIzlVUYJplYag2sHWWUr
Je8+bBjroGM79KKDf6TP/xVXx5QER8BTSHRgN8sYhE5Pi0t+oehRAQp9yJmp4AhXjO5CbO5suDO7fjrm6ClN5T2zx00B+lDW
6C5tV5bAfiUuOU0cjotUpSWcxUnICUd4Mwp2r0aBtfuKs0sl3oZWWwVGt7QcXKT63uneKvie+2rPgYv82+vveZ3uBgWDfq5n
u+GHafRL+8nXbOZtx0jzr2QVd4+t+Cf3gIbb9glQSwMEFAAAAAgAInaDXZfXbjR6AQAAdQEAADMAAABhc3NldHMvbWluZWNy
YWZ0L3RleHR1cmVzL2l0ZW0vYXVyYTJfZ29sZGVuX2F4ZS5wbmcBdQGK/olQTkcNChoKAAAADUlIRFIAAAAgAAAAIAgGAAAA
c3p69AAAATxJREFUeF5jZKASyDJi+w8yauqRXThNzLZxY5h27hcjsgIWSu3HsPhOPUlGoriGFECOxdYhHxkMeK6hhAJZDgBZ
Dg9qIn0MshwGkB1BchTALSfSYnSAHgJMpAQ7qeBS2QMULeiWgwDNHACzHEZjs5xkBxAb/Og+R+cjA6qHADbL9LoUGKYusITn
HJo6AGQZMkDnowOSsyEs/2MDF75ogYWPruEHh8TMV89RlKGXgiBAsgOwAZCjYJaDACjBgQA2CykOAXSAzXJiLIYBihIhpZaT
nA2RATUsJ9sB1LKcLAdQ03KSHUBty0lyAC0sJ9oBtLKcKAfQ0nKCDqC15XgdQA/LcToA2fLpSu9xNiaoATAqI3r5HGtdQE+f
wwA8BOjtc5QQGAifw0NgoHyOUbVaqRn8x9fcojkYUMsHEgAA/X7cp4A2sZYAAAAASUVORK5CYIJQSwMEFAAAAAgAInaDXdRa
UTzJAAAALQIAACwAAABhc3NldHMvbWluZWNyYWZ0L21vZGVscy9pdGVtL2dvbGRlbl9heGUuanNvbq3PwWrDMAwG4FcROrue
0zRsy6uMEkStNAbXCbIKLSXvPmwodNCxHXrRwT/S5/+GCwknxR7wFBIfhEbtg/LpbaLkJ44eDaDyRc/CGXu4YaQri3uyQWeh
7XCco+c00IVxNYA+5CXStW7qFMQvLHlOg4TjpMWoicxKGuaEPXw5A5tPZ6Dr9oUWSjk+hjv7YcDZmuYDRS7vjW0M3Me+wGOQ
rP/Gts+wxjatgdbu6tX2B+jse1e+cZ/VfCwYefyVLOLmhf3+tF5Qb12/AVBLAwQUAAAACAAidoNdwYabyqgBAACjAQAANQAA
AGFzc2V0cy9taW5lY3JhZnQvdGV4dHVyZXMvaXRlbS9hdXJhMl9jb3BwZXJfc3dvcmQucG5nAaMBXP6JUE5HDQoaCgAAAA1J
SERSAAAAIAAAACAIBgAAAHN6evQAAAFqSURBVHheY2SgM4jSkfiPbCUjPe0HWd4W54RiJRM9HACyGNlyeY8wsLVVi/bRPgTQ
fQ2y/OGOVWDLl115wUjTECBkOSgUaJIGYAkNOb5BPo+OygAHPcjnsKinugOwJTSY5cgWwwBVo4BUy0GAag4gx3KqOYBcy6nm
AHSAL87RAcVRgC2rgVI7tgSHDVDkAEotpygKqGE52Q6gluVkOYCalhPtAPQ6HAZISe24AN6iGGbx08I8Bun+SWAzYOU7NSwH
AZwOAFkOshgZLHx7BcylluV4HQAC2BxxwFSLpHxOCOAtB0CFCSzoYcDh9DVCZpIE8DoAFAInWUQYnkxehmIoKGpwJUxSAU4H
wCwHAaPpFfBECAKgUCG2qCUEsDoA2XIQYE0twRodNAEgy5UNdMA49PgScGsW2SJqBT0MoGRDdJ+b/3lDtaDGBeBRgB7n9LAc
Xg4MhM9hgGmgfI4CYAmP2gmMJDCglg8kAAD429gX27yBoAAAAABJRU5ErkJgglBLAwQUAAAACAAidoNdomdGEssAAAA1AgAA
LgAAAGFzc2V0cy9taW5lY3JhZnQvbW9kZWxzL2l0ZW0vY29wcGVyX3N3b3JkLmpzb26tz8FqAyEQBuBXGeZsrLtbKd1XCWGR
dbYrGJXR0Iaw7x4UQlNIaQ+5zMGfmc//gskwhYIj4NEFmtksZXSFji+rCXYlb1EAFvoqJ6aMI1zQmzOxerBhTmz6aY4pEU/5
M7LFTQBal5M357ZbVsc2EecYJnYfa6lKSzgWU1wMOMJeCdi9KwFaHyrOJmR/H2qpBSjZ0jwbT/W9k70W8D0P1V4c5/Jvr3/k
dbIbBAzytZ7thh+mkm/tJ7fZzPuOnpZfySrunlvxT+4JDbftClBLAwQUAAAACAAidoNdzT5RQH8BAAB6AQAAMwAAAGFzc2V0
cy9taW5lY3JhZnQvdGV4dHVyZXMvaXRlbS9hdXJhMl9jb3BwZXJfYXhlLnBuZwF6AYX+iVBORw0KGgoAAAANSUhEUgAAACAA
AAAgCAYAAABzenr0AAABQUlEQVR4Xt2WMQ6CMBSGi1Ev4ELi4mw4hYdwwEQXB2/gDVxNnBxcHGTwBB6EOOvG4gVcMI/kNeXZ
YlvakvgthAT6/e9B4UXMEWkSl7DUJTsqV1ykG5blRSRe0G/rp+Ln7Wq0pHUAG/HjHbM0YaXYhVo7dAE5tlq34vR058tPhgV/
FMYdQLmumCLKgZ5u1TasRkntNir3GgDleJTJjQPotp9WTs9FnD8Cmez8ytluOeM7x2sAkInQc4rxNsT9LwP2OZCtp1UnxvtD
7TL6FQSMA8iAUCgH4IWrgpDProzWAWRyHTHS6iVsKzfehiIu5NYBXMmtAriUGwdwLTcK4EOuHcCXXCuAT/nPAL7ljQFCyJUB
RPlgO1cOEy74+heEqlz6LwhZOcI7ELryWge6qJx3oKvKeQdgeMAJRjU6B6Fp1vtrPn+R2QY9jfJ5AAAAAElFTkSuQmCCUEsD
BBQAAAAIACJ2g11LZnNayQAAAC0CAAAsAAAAYXNzZXRzL21pbmVjcmFmdC9tb2RlbHMvaXRlbS9jb3BwZXJfYXhlLmpzb26t
z8FqwzAMBuBXETq7XtI0bMurlBJEoiwG1zGyCi0l715sKLTQsR160cE/0uf/ipGEg2IHeHSBB6FJO6d8/JgpjDP7EQ2g8llP
wgk7uKKnC0v1YoNOQtt+WGJk6enMuBrA0aXo6VI2dXYyRpa0hF7cz6zZKIksSuqWgB3sKwOb78pA2x4yLRSSfwx39stAZUua
BvKc32tbG7iPQ4YnJ0n/jW1fYbWtGwON3ZWrzRNY2c82f+M+i/lY0PP0K5nFzRv7/Wm9od663gBQSwMEFAAAAAgAInaDXbDg
RqacAQAAlwEAADQAAABhc3NldHMvbWluZWNyYWZ0L3RleHR1cmVzL2l0ZW0vYXVyYTJfc3RvbmVfc3dvcmQucG5nAZcBaP6J
UE5HDQoaCgAAAA1JSERSAAAAIAAAACAIBgAAAHN6evQAAAFeSURBVHhe1Za9bsIwFIUd1KUDrwFLpVSw8PMqLStVpw6wsvAC
TFWRGBl4kVCmSkgsZOhLMDC2OoYb2ZYdSHJtxJGQQAzfueceO4lEYDWaT38qMgrJB3z49q4hayEMAKzC+/2exM6/Pv0nYE4N
eJKsJTzd7yKvCVyCIwUvHaCiqfvG5IPXFxk9JqfVsxuwFY3gKpjEuoKicIjNQBk4m4GycDYDpvJ2bqryCmxHDW23Fc6mSgaq
wiutgANe2gAXvJQBTvjVBsxnOKlI2116cP4jRAaO4xZ+yhcJut854JDzWYCpz+BMnW5HfueC564A53i7/dEC2nxvWOG5CZBs
ScDYtRfNJeVeRIDXH4X4TfUksBpXMYvKaYDg0Hj0IacmeU9AhUOT6czaCS8CvP18+qyWC/k2q4K4oidpx9Cc/HDU3998KOuA
ufMQ8OwY3mJyUu1Wk2sdIBOhYreKu913o3+sxtZWC3RvdgAAAABJRU5ErkJgglBLAwQUAAAACAAidoNdTVe9JcoAAAA0AgAA
LQAAAGFzc2V0cy9taW5lY3JhZnQvbW9kZWxzL2l0ZW0vc3RvbmVfc3dvcmQuanNvbq3PwWrDMAwG4FcxOruek8yM5VVKCaJW
FoNrB1llKyXvPmwY66BjO/Sig3+kz/8VVmRKAqOCU0h0ZJxlDEKnpwWTXyh60AqEPuTMVGBUV4h4IbZ3NvDM2E9FcqKpvGf2
sGkFPpQ14qWtyhLYr8Qlp4nD2yIVaQlnQQk5waj2Vqvdq9XKuUO1GVOJt6EzTitrWlqOGKm+d6Z3Wn3PQ7XnwEX+7fX3vM50
g1aDea5nu+GHac1L+8nXbOZtx0jzr2QVd4+t+Cf3gIbb9glQSwMEFAAAAAgAInaDXR3gmmd5AQAAdAEAADIAAABhc3NldHMv
bWluZWNyYWZ0L3RleHR1cmVzL2l0ZW0vYXVyYTJfc3RvbmVfYXhlLnBuZwF0AYv+iVBORw0KGgoAAAANSUhEUgAAACAAAAAg
CAYAAABzenr0AAABO0lEQVR4Xt2WPwrCMBSHU+kR3NztUsSxnsNVHf13IcFRXT1GtZNQcNEzeASh8govpM+0JmmSgt8iQs33
e782NgGzxDCKC1jqcDzVrriYz9jzcQ/EC8K2fipO04vWksYBTMT9ImQsiguxhUodqoAcq1ad+Lzb8+VfwZvfCu0GUK4qpohy
oKc6tQnZNav8jMqdBkA5fsrk2gFU66eT0+8i1m+BTJZMErZab/nOcRoAZCL0O0V7G+L+l1Huc8bYdLMsm8jzW+Uy+i8IaAeQ
AaFQDsADB8iErRugyOQqYqTVQ9hWrr0NRWzIjQPYkhsFsCnXDmBbrhXAhVw5gCu5UgCX8p8BXMsbA/iQ1wYQ5YPxqPYwYYOv
l5GvyaXvAp+TI7wB35NXGuhict5AV5PzBuDwgCeYuqOzF5rOen/NB+Xa4748o8VrAAAAAElFTkSuQmCCUEsDBBQAAAAIACJ2
g10C0x8uxwAAACwCAAArAAAAYXNzZXRzL21pbmVjcmFmdC9tb2RlbHMvaXRlbS9zdG9uZV9heGUuanNvbq3PwYrCMBAG4FcZ
5hxjai1qX0WkDHa6DcS0TEZQpO++JCC44LJ78DKH/Mx8+R84k3BUbAEvPvJZaNDWK1/WI8V+5NCjAVS+6VU4YQsPDHRncW82
6Cq06ZJOkTu6MS4GsPdpDnQvizp66WeWNMVO/NeomSiJTErqp4gtHJ2B1cEZaJpTloViCq/h1u4NOFvSdKbA+b2ylYHnOGV4
8JL039jmHVbZqjZQ2225Wv8And01+RvPWczXgoGHX8ksrj7Y70/rA/WW5RtQSwMEFAAAAAgAInaDXaJMc8miAQAAnQEAADUA
AABhc3NldHMvbWluZWNyYWZ0L3RleHR1cmVzL2l0ZW0vYXVyYTJfd29vZGVuX3N3b3JkLnBuZwGdAWL+iVBORw0KGgoAAAAN
SUhEUgAAACAAAAAgCAYAAABzenr0AAABZElEQVR4XmNkoDMwVuD/j2wlIz3tB1neluWMYiUTPRwAshjZcl0zC7C1VdP20j4E
0H0NsvzyqRNgy88++MhI0xAgZDkoFGiSBmAJDTm+QT73TWgFBz3I57Cop7oDsCU0mOXIFsMAVaOAVMtBgGoOIMdyqjmAXMup
5gB0gC/O0QHFUYAtq4FSO7YEhw1Q5ABKLacoCqhhOdkOoJblZDmAmpYT7QD0OhwGSEntuAALThkGBrjF1lqSIC64IQEr36lh
OQjgrAtAvoZaDAfeDlpgNrUsxxsFoHx89NpzlADaeuAaVS3HGwIwgC0kQA4jtqAhBPAWRCDLudjYGc7feYdiDihqcCVMUgFO
B8AsB4E5PSlgX8MAzUMA2XIQiMqbijVN0ASALLdVEwPjm5uqwK1ZZIuoFfQwgJIN0X3+7ddPqiU2XACeBtDjnB6Ww7PhQPgc
BpgGyucoaQDmCHoFO1ZA7dQ9ZAAAtpjbMNUuYAgAAAAASUVORK5CYIJQSwMEFAAAAAgAInaDXX7Sq/vLAAAANQIAAC4AAABh
c3NldHMvbWluZWNyYWZ0L21vZGVscy9pdGVtL3dvb2Rlbl9zd29yZC5qc29urc/BasMwDAbgVzE6u56TzIzlVUYJolYWg2sH
WaUrJe8+bBjroGM79KKDf6TP/xVWZEoCo4JjSHRgnGUMQsenBZNfKHrQCoQ+5MRUYFRXiHghtnc28MTYT+ecPaWpnDN72LQC
H8oa8dJ2ZQnsV+KS08ThfZGqtISzoIScYFRvVqvdq9XKuX3FGVOJt6EzTitrWloOGKm+d6Z3Wn3PfbXnwEX+7fX3vM50g1aD
ea5nu+GHac1L+8nXbOZtx0jzr2QVd4+t+Cf3gIbb9glQSwMEFAAAAAgAInaDXWL9f/+AAQAAewEAADMAAABhc3NldHMvbWlu
ZWNyYWZ0L3RleHR1cmVzL2l0ZW0vYXVyYTJfd29vZGVuX2F4ZS5wbmcBewGE/olQTkcNChoKAAAADUlIRFIAAAAgAAAAIAgG
AAAAc3p69AAAAUJJREFUeF5jZKASMFbg/w8yavOCapwm+ia0Mpx98JERWQELpfajW3z51AmSjCTbAeRYzM6myGCscP8/ciig
BAexAGQ5LKiJ9XHjnHtw43/+ug+PCpJDAGY5sRajA2TLQYCJWF+TA7YeuIaiDd1ymjoAZjmMxmY5yQ4gNvjRfY7ORwZUjwJs
lnk7aDG0ZTnDcw5NHQCyDBmg89EBydkQlv+xAVA+B4H6FCVwSBy99hxFGXopCAIkOwAbADkKZjkIgBIcCGCzkOIQQAfYLCfG
YhigKBFSajnJ2RAZUMNysh1ALcvJcgA1LSfZAdS2nCQH0MJyoh1AK8uJcgAtLSfoAFpbjtcB9LAcpwOQLTdR+YGzMUENgFEZ
0cvnWOsCevocBuAhQG+fo4TAQPgcHgID5XN4CIAaD7AWDK6mM10AvrbesAYAZt7qhL9zYMoAAAAASUVORK5CYIJQSwMEFAAA
AAgAInaDXWsUIMLJAAAALQIAACwAAABhc3NldHMvbWluZWNyYWZ0L21vZGVscy9pdGVtL3dvb2Rlbl9heGUuanNvbq3PwWrD
MAwG4FcROrte0jRsy6uMEkStLAbXDrLKWkrefdhQ6KBjO/Sig3+kz/8VFxKOigPg0Uc+CE06eOXjy0zRzRwcGkDls56EMw5w
xUAXlubBBp2EtuNXSo7jSGfG1QA6n5dAl7qpsxe3sOQUR/GfsxajJpKU1KeIA3w0BjbvjYG+3xdaKOZwH+7sm4HG1jQfKHB5
b21r4Db2BZ68ZP03tn2EtbbtDHR2V692P8DGvvblG7dZzfuCgadfySJuntjvT+sJ9db1G1BLAwQUAAAACAAidoNdsihjwr4B
AAC5AQAAJgAAAGFzc2V0cy9taW5lY3JhZnQvdGV4dHVyZXMvaXRlbS9ib3cucG5nAbkBRv6JUE5HDQoaCgAAAA1JSERSAAAA
IAAAACAIBgAAAHN6evQAAAGASURBVHheY2AYYMBIbfvFuQ3+EzLz5dcLcHup4gBkS8OMDmC1f9JUf7i4hOVHuCNYCLkWHWDz
IczSmGx+vMa9VDnAIH7HAUUNUQ7A5UN0C5dM/YjTAfI7MS0HAYJRALKcl5ODwVNzB9xwmMUwC1edQ/UVOrj4+jyDvqghXJjo
NACzHAaWTjkOZqJbjGwgMgDph1mOSw3OEEC3HAZAIQHzMS5DQYAYy3FGASHL8VlMiuVYHYDL8s/ff4A1UNNyEGDClmyRExwI
gCwHWUxty3E6AARgCQ7dMbgAsXGOF4AMybX9AMYnV/wH08QUrSA1L779J0otOsAaBaB8jq9QITWr4QNYHQADoOxGjaxGFIAF
P7FBT0mwIwO8IUDTBAcFJDuAKqkdCZDkAGpbDgfExD+14pyobIgOaOZzXEUxNfM5IYA3DdDS5wRzAT0sxxsFhFoy1AJYo4Be
lqNkw/+X7MGY3FqNXIASAtja7bQGKA5A7zTQA8BbxcgND0JNr1FATQAA28McFZfjsGgAAAAASUVORK5CYIJQSwMEFAAAAAgA
InaDXfYUck0lAgAAIAIAADAAAABhc3NldHMvbWluZWNyYWZ0L3RleHR1cmVzL2l0ZW0vYm93X3B1bGxpbmdfMC5wbmcBIALf
/YlQTkcNChoKAAAADUlIRFIAAAAgAAAAIAgGAAAAc3p69AAAAedJREFUeF7tl71Lw0AYxk9xEDo4SQsOLl2ctG4ZRCfBQQIO
DuIsojiJk3+Di1gQZwvi1k2duomLUWdXoaUgdlDcIk/qe14u95X0qos/CKX5uOd5P+5tytgfM+Jbv1yai21rdt4fuK4XA6Lo
+nxLqX9cD/n5StDjJsbku7GY6FB1XT5Hopu7E8bgO9UWKz8vpe5JGYD49kvETqdq2jSKEcqC5/We1sD0dVYcZDIAYELF62pf
gIRJ8PI+HZWKQxYlqQdihpUGVDSqAWuc3CaXZGFbyR67EZudrCnvyzQhlUEE4sTKzBWP2CQMsJZJHIxqi/ZNaSdgW8v9LyQO
YR/iVgNi5DCBWtuE86LNAImf3fwsuR+OOw0al9QTSgPodmo4pP2o+ckfsJnII54pAR4W97lY8zwm8qDMAPa5PFRQe50JGKfD
1vUyxl0gN53ORDvcYDjyiqdKQOmn6HUdrzJB6IaNCedJKHPA1owLu2IdRMOmUAZQhkqTJQ0HkHpQeEih/nsLb/HdRZx82t5q
cL39EfPOHyRLuTJAxop0uw5nAzThKOWF0y1hNSBHPVCtFRgNDCtqEa0B8UfFd9ROBnw2mhVEGz8tJge2F20x64O+IAMQhgnb
HPBJahTLfxp+A/5WLEbta4//48IXCI813OL6BMkAAAAASUVORK5CYIJQSwMEFAAAAAgAInaDXY+zgnYWAgAAEQIAADAAAABh
c3NldHMvbWluZWNyYWZ0L3RleHR1cmVzL2l0ZW0vYm93X3B1bGxpbmdfMS5wbmcBEQLu/YlQTkcNChoKAAAADUlIRFIAAAAg
AAAAIAgGAAAAc3p69AAAAdhJREFUeF7tl79LAzEUx6M4CB2cpIJrFyetg3Cbk+AgBw4O4iyio/TPcBEPRBzt4uYmTt26Wd1d
hRZB6CC4Wd7Vl76kebmXu6iLH+jQS8j3+35cklPqj5mJrV+vrX0VrTn4eNK6UQxQ0b31jlP/PEv186VkqE3M2bNhMerQNW4/
Q9GDkwVv8INGR9VfNo05hgEQP3rtqcvlJptGGqEteJMNWQMbmXvIKAEa4HjfGQugMArePppRuXh+66nVxWY+RDM8VQKOdiNR
7YtuPmwL+0oG0B6x5041oSsLII5sr9zriIuEURyjd82fZUP+pnacqMOt8R8Uh4Uk4hK8BmjkYAJqHUsYYQ2g+NXDJI7TdF60
0SBQTl/6AacB6HZsOEj72d2nXjTURBGGAXBM33Na81ATkujZDMB7bm8qUPtQExK8TWg3ndSENHojA5h+jJ7reKkJKYX7gAuf
CclxTCllAOBM9NN9BT/Y9yV7RmkDnIlQ8sNIWn+OltoN1dVUykAMxMexjXHEXrfyYTzvsTwSg8EGUBj2eMR10ZAiNmALl4nW
hdcATTNGXCXaIAO4ncZIs4+8UUCs351cqeH6XLapQjFKYAtLdrKqmN8F5KPhN8QB/a76rs7//CQj7YEStxhwP5AAAAAASUVO
RK5CYIJQSwMEFAAAAAgAInaDXYq0EQcTAgAADgIAADAAAABhc3NldHMvbWluZWNyYWZ0L3RleHR1cmVzL2l0ZW0vYm93X3B1
bGxpbmdfMi5wbmcBDgLx/YlQTkcNChoKAAAADUlIRFIAAAAgAAAAIAgGAAAAc3p69AAAAdVJREFUeF7tl79Lw0AUx5/iIHRw
kgiuXZy0DkI2J8FBAg4O4igiOop/hbiIAXG2Szc3cerWzdrdVWgpCB0Et8pL+653l3e/mgQXP1sux32/70eOF4A/ZqFs/ai2
NXadOfh+F7qlGJBFj7bbrP5dmoj1tXgkTCzpu/Ew2SH3Xl8j0ZPLFWvwg3oboo9dZY9iAMXPP7vwsN4wplGOUBd8SkdGAzsp
/yqXAQRNcHwdTARImARbb2pUHK0YoDcEJf0Ia4CjWY+hed/JXunCtpIhmNnesAubq43c3lwTUhlkUJzY33gREbuECZuBRWPR
ptQuYjjbmzyQOAr7iruwGpAjRxNY67KECaMBEn98ncVwlSx7XTQhsAaw26nhMO23zz/izFATtvojigHcLH/ncs2LmLDBZgC/
c/1SwdpXYcLahHrTVWFCGKD0U/Smji/bhPMe4PA14WrAXBOG4GvCxVwZIMowkRnwrX+RcpgolAFXJvrJMUSnN+H3wDxw5fDB
ex7w5RoOfbdmFDbgMwXbCDLAieGkIzMAyCYfZU0aw3WMBnzEEF0MCZkZspEMxfqd2UiNc7seWRliHEoGcG5HcHotGpkv6n/B
9KdB/nOpGjEVyzUPqeE/RfkFvrURD4ac3EYAAAAASUVORK5CYIJQSwMEFAAAAAgAInaDXRkq35QqAgAAJQIAADMAAABhc3Nl
dHMvbWluZWNyYWZ0L3RleHR1cmVzL2l0ZW0vY3Jvc3Nib3dfc3RhbmRieS5wbmcBJQLa/YlQTkcNChoKAAAADUlIRFIAAAAg
AAAAIAgGAAAAc3p69AAAAexJREFUeF69ViFIBEEU/YpFm2c6WJPNswoe2ATbNeWwWK0XDFdMFhHBrYJFk6KmbSabwW413MJZ
3EsKppE/x19mZ2ecvzez++DYZZn77/03//8ZgBrQakWCG3aOu5DACT48uYCz02PIstQZ37lABZJjcB37e73Cp8WVJViPVlkC
FjgOUNZErhM+PCYyzOFRXz5vr+45YSWcDqhZEzERos2E93QksyZw7P9XgClrEzGCyLmkKowOuLJGIlyDxAjufptQEqCT61mr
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
ItsCW+Z1Ix9IlMxzD4to96B7rs1HNgNFmesmEA/rDBRlDkHbTITgfQlh0GWyKj8GfAToMxztLzxEKlyZ6xgjoCrryLw02I7D
/PtXqhXaOlKN8AHh2smkTrKs7QAAAABJRU5ErkJgglBLAwQUAAAACAAidoNd6nqmSYgBAACDAQAAMQAAAGFzc2V0cy9taW5l
Y3JhZnQvdGV4dHVyZXMvaXRlbS9zcGVjdHJhbF9hcnJvdy5wbmcBgwF8/olQTkcNChoKAAAADUlIRFIAAAAgAAAAIAgGAAAA
c3p69AAAAUpJREFUeF7llbENwjAQRQ2iQDAA2YGGijXoaBgD0bACYgwaOtagQkjsAAOAqAB9S4ccc3ZM8hMKnhSlSKR/9/+d
bcw/MuiPntJ3pykDXNHzaWyyoXlerodWbQW4ggCiGi2mA36XIbLh3qB7fKc5APFQlzHaLAfQETr7FmoEQGIIueHaD2gOCJLt
anlMMoNeAByYT7pWPKUIagGuOFjv7tbyRoZQE5c4BD9/2gzExIu2o/IWpHQu2+E7AioVkCoeo/QQMsRLzwBLPFqAf5sJTPHg
DNiLZfMw2ewzITlkZM+1wfqG4BBKERqrbc8eMlXFC7cgVAScYYjnZiCUed3YkKVTvN0H32B3nbxnoCjzxfSWq4MVQ24IY5kL
2A7AKiD5JMTQ2YtFWc0q5ApIEZB/WFugngNaFCzLfdQIpEu23RrBGagr81L86pBqhBd9SsfVlKT1wgAAAABJRU5ErkJgglBL
AwQUAAAACAAidoNda/NqusgBAADDAQAAKAAAAGFzc2V0cy9taW5lY3JhZnQvdGV4dHVyZXMvaXRlbS9hcHBsZS5wbmcBwwE8
/olQTkcNChoKAAAADUlIRFIAAAAgAAAAIAgGAAAAc3p69AAAAYpJREFUeF7tlz1OAzEQhQ1ClAGl3hNEQqJESPRpuEN6OkoO
QElHzx1o0iMhSiSknGDriGxJE/QMs/La4/Gs7ZUo+Ep7M+/Nj51dY/6ZiKvj+V4T+kDzkAQJvXxt+1hYm78vzfZ8HfzUfQ4U
GYDQ2eXMBvp47WxwEo8BU66Jw9IKuIwVB1UNoOzazIlqBnLER81AbKoxA+g/Bw2iP3guySEk4efFRaBxd7qxa/efi2DvevNm
1yRxcMRa/wXiN7PGLJtGeowFhtdta0xn9pKJqIESccIab41ogjXgi588PfRBd6vbUdVImWBnAAao5644MdYEwExwrQiOIWVf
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
AElFTkSuQmCCUEsDBBQAAAAIACJ2g12o7b8vfwEAAHoBAAAxAAAAYXNzZXRzL21pbmVjcmFmdC90ZXh0dXJlcy9pdGVtL2Nv
b2tlZF9jaGlja2VuLnBuZwF6AYX+iVBORw0KGgoAAAANSUhEUgAAACAAAAAgCAYAAABzenr0AAABQUlEQVR4Xu2Wvw4BQRDG
lyg8hkKhUOuUNLTeRiPxNmoNpU6tUCg8hEJ3MicrY+z82zsS4pdcY+9838zO7GwIf36RUaddWONqWV+0EIWXs24Iq1NpYnu+
NqRvxUUrT8KE+eokmqhkQBLGgAkuG1kGOOHBZFgK7de7ZPJSRtwGQLzcY0IUT0EN4W2ppQixOBWTjAGVDEjCEW47Ik1rpQM4
/RZxCy4DmBiZFqFGtgGp2iXouVDJQB2YDXDtVxWzgXfxPQZgqsWjNJfUYDIfxVADm8PxXv2LqcuDNIxMJyEW95KKGvOSAXyb
gbRz4loWpKhZA1Rs3O+FmHYM/M4Bk1KLOgmIF5ez+mj3PW2d4mpDiFy742nr2QYs4jk8MgDOpb19F2wXcMXnTbHGSw3ULaDh
KsKPQtvS215WxFlAT0Xrn3q4Abf7zI8GBdLAAAAAAElFTkSuQmCCUEsDBBQAAAAIACJ2g12UuH1FNQEAADABAAApAAAAYXNz
ZXRzL21pbmVjcmFmdC90ZXh0dXJlcy9pdGVtL3BvdGlvbi5wbmcBMAHP/olQTkcNChoKAAAADUlIRFIAAAAgAAAAIAgGAAAA
c3p69AAAAPdJREFUeF7tlkEKwjAQRRMv4EY3duMRFDyBJ/EKnsQreJKeQKhHcNNudCO4j4wQiCWV/yeBLMyDUmgzf35nkjTG
/DtWU4DVYuNiccPjSuvRAZL8dJhHfR/PT9rETFOBnFQD1ByQ/vdtvP+eZs/Ng+ItoJEqDC/n5B5e/hkrmFQBWfeatR+iNtDf
O/Zjo6gNNMttWQNFCCfg2MCvd1lAEiBjVDDCzFgIjaAmJkqKUErsh1BAgMo1AjGh3gdyUQ1AFbDWUucGBshAMZBZPEVK7Bca
ISYG6q0IXm6d2a2xX7AfixxWIAN+YxJhBDGKJBdgA94EYgBNXhHe6LKsZaq4tqgAAAAASUVORK5CYIJQSwMEFAAAAAgAInaD
XS1v83c5AQAANAEAADAAAABhc3NldHMvbWluZWNyYWZ0L3RleHR1cmVzL2l0ZW0vc3BsYXNoX3BvdGlvbi5wbmcBNAHL/olQ
TkcNChoKAAAADUlIRFIAAAAgAAAAIAgGAAAAc3p69AAAAPtJREFUeF7tlkEKwjAQRRtxK250YzceQcETeBgP5RE8hCcQ6hHc
tBvdiK7cpEwhEEst/08i2eRBKbQzPz+TZhpTkKwWG1sfZoNZ5fFVNI+rYSQnTPA/SG5gqpnV6RPPdzwlJdkAtWW6LXiejxa7
3D+prZh8CWikCs3bWrn7l3vGCgZVQLoe2/n6qA3U94qd7CBqA+Vym9ZAEvwPsG9g7F0UkAGQGBWMMBMLoRHU5AwSIhSS2+EL
CFC5eiAm1H0gFtkAVAFjDHVuYIAMJAP5in8RkvuFRojJgdZWBC+3qtitsV+wi0UOK5AB15hEGEGMIoMLsAFnAjGADp4RWk7H
qhIsMkPyAAAAAElFTkSuQmCCUEsDBBQAAAAIACJ2g12veeHXgAEAAHsBAAAzAAAAYXNzZXRzL21pbmVjcmFmdC90ZXh0dXJl
cy9pdGVtL2xpbmdlcmluZ19wb3Rpb24ucG5nAXsBhP6JUE5HDQoaCgAAAA1JSERSAAAAIAAAACAIBgAAAHN6evQAAAFCSURB
VHhe7ZY9DgFRFIXf2ICGhkgsgcQK1Bo7sACNlWgsQKnTqPUSCUuQyGhoJPqRU9x4Zu5w7hsyBV8iEuOde+b+zTj360QhCWjU
Ool27nTZm/XMBxB8Oqqqvifzq9lEJSQDn+RvwNQDqH+81usvNPu2Pii9BGaQhdMtSfDtf+Q3q2ChDGDuQ2bfJ9hAfN5Zb1Yl
2ECz3i3XwFfI2/GC34BpA6+u+eTGwIXN4tHdIQHeGfRjqBmUP/hGZNTYMcsbU2iKrh88swkhsJw9d3hr4Fyv3aWfdNDYHnbu
uHq+z+E4q0FNgSU4wG7AmWDSpQAhYmkdTUPNAO4A6foUWuqFlyVA7YvyToPqgW9CGYiiyPTeYIEyUBrsetUocjazu9ktyDwz
0lC1lc3GLhdsQXZ5UQaAmGBggwPagJhgDBR9Tfst7oIV4Nrk4tbRAAAAAElFTkSuQmCCUEsDBBQAAAAIACJ2g13RlGO55wAA
AOIAAAAxAAAAYXNzZXRzL21pbmVjcmFmdC90ZXh0dXJlcy9pdGVtL3BvdGlvbl9vdmVybGF5LnBuZwHiAB3/iVBORw0KGgoA
AAANSUhEUgAAACAAAAAgCAYAAABzenr0AAAAqUlEQVR4Xu2TQQ7DIBADQ9XvwJfgafAhDvAgKiIhJWnS9e6lF4+UC1psC2+2
jRBCCCF/xln9W2vjeDeEYNJ6WQJczSd3ZwjqAFcj7/3+WUO8kZQa8RUQrQTqbYxx6hvFOSfqiwPWbhfSS6h34BfHfUAxBbAY
PQEvIULvHRk7IQaotX6J3p3FGPe5UooqhFhBSklc1CeQu7B4zln1KyLmE/EFFqjgRDNLyAexozdhfdjK5wAAAABJRU5ErkJg
glBLAwQUAAAACAAidoNdkTEecokBAACEAQAANgAAAGFzc2V0cy9taW5lY3JhZnQvdGV4dHVyZXMvaXRlbS9hdXJhX3BvdGlv
bl9oZWFsaW5nLnBuZwGEAXv+iVBORw0KGgoAAAANSUhEUgAAACAAAAAgCAYAAABzenr0AAABS0lEQVR4Xu2Wvw4BQRCHj2gk
Eg2R0NApESWNJ/EK3kHvFTyBR9BoBW9AQwiN5PqTn2Rkyf6ZmSMKvmTjsud2vp3Z270o+nUymgRUS63E9tzhshGPJ34AwSfD
otV7NL2KJbKaDLyTv4BoDaD++7m9/kRtIFsHXy+BGGThECcJfs1GfdIBU2UA773m3TdRC+zPa+lkragFauX2WwRyaUY51nv3
mnfiWD2MKANYdMvdOurW29GqUHgExTX6cM91TrhgC7iCE1oJlkAoeBqJoAA3uFbCK+ALXtku7g2Y10BbjifMHQ9gxVPzYf7P
HCP1IvwUwTVg49Toi/p9qATAq4RLKgRLIDRjbXDA2opn8dk9kXLTM8l8KAHuDOCYpe11zBjoFTxD27bvyPaWQCvBDQ5Y34Tm
hsSBM3OCJQBIggNKx/1SYguQBEeAG/wPuAFN9N5QIT9EqwAAAABJRU5ErkJgglBLAwQUAAAACAAidoNduZLkk04AAABkAAAA
NQAAAGFzc2V0cy9taW5lY3JhZnQvbW9kZWxzL2l0ZW0vYXVyYV9wb3Rpb25faGVhbGluZy5qc29ubctBCoAgEAXQq8isg1p7
GRnqZ4KOMo1QiHfvAr39G9RYIUbeUUmCXfk0nwxljRAoGw5aHBke64qbvBuU+YVuP4W7cmjVUpVwgXOSSHN+UEsDBBQAAAAI
ACJ2g122HqebrAEAAKcBAAA3AAAAYXNzZXRzL21pbmVjcmFmdC90ZXh0dXJlcy9pdGVtL2F1cmFfcG90aW9uX3N0cmVuZ3Ro
LnBuZwGnAVj+iVBORw0KGgoAAAANSUhEUgAAACAAAAAgCAYAAABzenr0AAABbklEQVR4XmNgGOmAkZwAkBIx+I9N37M3F0g2
j2QNIMv7E/ixurtwwUeSHcFETghQE4w6gKQ0AIr/p/uwxz8MSDuRlg4GPApIBqBQePbl/38QjYxhYqQaSFEIgPI9OXkfGZDt
gKevz5PqWayAbAdIixpSxQEslJiyQEQOHOdVFBhCUgiAEt2ZB+cZTBQMGdoY3sGtBbFBYiA5XPUELkC0A3BZDgPkOoIoBxCy
nBJHEHQAsZaT6wi8DiDF8vjXD8EYBEiJDpwOQLacUJ6HWYwMiHUEwSjABpAtRGYvFJUnOUOSVQ6ALEL3NTmWgwBZIQACyBaS
aznRDsBmASgEYOLY0gCxgKgoOPHzK4p50z+9YcjkEwGLneATAfPR1YABuxBBd+BtESHnBL+fjwkahgw2scuCi2ZQEY2vysab
BkAaYWU8yEBiAbGWgwBRbULkkCAGEONzGCDKASAAcwQxgFCwIwOiHQBzBDEOoLSZNrIAAK0dxZ1H3YEaAAAAAElFTkSuQmCC
UEsDBBQAAAAIACJ2g12wkoDXTwAAAGUAAAA2AAAAYXNzZXRzL21pbmVjcmFmdC9tb2RlbHMvaXRlbS9hdXJhX3BvdGlvbl9z
dHJlbmd0aC5qc29ubctBCoAwDATAr5ScBT33MyXoWgs2SlxBKf27H3Du0+RUh1FikFoMs+vKWIg6ZhhciUWGIMTD23FJDE12
feHTT9HbNZ0Hy2HposMyN+n9A1BLAwQUAAAACAAidoNdqkR0AKEBAACcAQAAOAAAAGFzc2V0cy9taW5lY3JhZnQvdGV4dHVy
ZXMvaXRlbS9hdXJhX3BvdGlvbl9zd2lmdG5lc3MucG5nAZwBY/6JUE5HDQoaCgAAAA1JSERSAAAAIAAAACAIBgAAAHN6evQA
AAFjSURBVHheY2AY6YCRnACQEjH4j03fszcXSDaPZA0gy/sT+LG6u3DBR5IdwUROCFATjDqApDQAiv+n+7DHPwxIO5GWDgY8
CkgGoFB49uX/fxCNjGFipBpIUQiA8j05eR8ZkO2Ap6/Pk+pZrIBsB0iLGg6sA0DAYseH/yBMFZcQA5ATIMxyGI0sR4xZMEB0
FIAsOPPgPIOJgiGD3JIDGHaAxEByIDW4KitsgCgHELIcBshxBEEHEGs5uY7A6wBclh935wdjXICUkMBZFyBbDsrzljs/otiH
zQHoah7FOIDTBCht4CqwWHB6gwBAt4xcQJYD8AU/qQ4jywGkWoIPEOUAXBaihwQ5DiPKAW/2r0HxxO2OZDhftWIuudEPBnhb
RMg5gSs5hySLvs2dQjAHgADecgCUdWDFK8hAYgGxlhMMARhADgliAKG8jwyIbpTCHEEMwFfwoAOiHQACxNZylDbTRhYAAAWL
z3/Sngp6AAAAAElFTkSuQmCCUEsDBBQAAAAIACJ2g10e7yn7UAAAAGYAAAA3AAAAYXNzZXRzL21pbmVjcmFmdC9tb2RlbHMv
aXRlbS9hdXJhX3BvdGlvbl9zd2lmdG5lc3MuanNvbm3LQQqAIBAF0KvIrINaexkZ6htCjjKOVIh37wK9/RtUWSFG3lFOgl05
mk+GvJ4QKBsOWhwZHuuKRt4NuviFbj+Fu3KoxVKR0O4UTdAazfkBUEsDBBQAAAAIACJ2g11wl4K4ngEAAJkBAAA+AAAAYXNz
ZXRzL21pbmVjcmFmdC90ZXh0dXJlcy9pdGVtL2F1cmFfcG90aW9uX2ZpcmVfcmVzaXN0YW5jZS5wbmcBmQFm/olQTkcNChoK
AAAADUlIRFIAAAAgAAAAIAgGAAAAc3p69AAAAWBJREFUeF5jYBjpgJGcAJASMfiPTd+zNxdINo9kDSDL+xP4sbq7cMFHkh3B
RE4IUBOMOoCkNACK/6f7sMc/DEg7kZYOBjwKSAagUHj25f9/EI2MYWKkGkhRCIDyPTl5HxmQ7YCnr8+T6lmsgGwHSIsaDqwD
QOBDl8B/EKaKS4gByAkQZjmMRpYjxiwYIDoKQBaceXCewUTBkOFa2QMMO0BiIDmQGlyVFTZAlAMIWQ4D5DiCoAOItZxcR+B1
ADGW85e+pyg6cDoA2XJceR6b5aSGBMEoIAbAHILPQbgAWQ7AZhE5loMAWQ4AAZiFH7sFiQkkykIAlyUwcUocwUKM89ec/4Wq
LIqbIXnZV4xgnxvFTYxxKABviwg5JzS53iLJ8LrdauBSEVQ64quy8aYBkEZY8QoykFhArOUgQFSbEDkkiAHE+BwGiHIACMAc
QQwgFOzIgGgHwBxBjAMobaaNLAAAFzfQJUO7/0IAAAAASUVORK5CYIJQSwMEFAAAAAgAInaDXS7EkV5SAAAAbAAAAD0AAABh
c3NldHMvbWluZWNyYWZ0L21vZGVscy9pdGVtL2F1cmFfcG90aW9uX2ZpcmVfcmVzaXN0YW5jZS5qc29ubcvBCYAwDAXQVUrO
gp67TAn1VwI2LWkKiri7C/ju76HOBnWKgaoosnHxKI66HlAYO3ZaAjkun4ZBMTx08g3bfgpP49SbS9NUxJAMQ4azZtD7flBL
AwQUAAAACAAidoNd8vRe95ABAACLAQAAOwAAAGFzc2V0cy9taW5lY3JhZnQvdGV4dHVyZXMvaXRlbS9hdXJhX3BvdGlvbl9u
aWdodF92aXNpb24ucG5nAYsBdP6JUE5HDQoaCgAAAA1JSERSAAAAIAAAACAIBgAAAHN6evQAAAFSSURBVHhe7ZY7igJBEIbH
R2RioiCayKK5gmjuSbyCJ9nU0BN4AIONV1jQ3MREEzUQzUf+oIbeoXvmr5oFg/WDxna0u76ufk0U/XdKlgS0G4PY1+502an7
UzdA8M9Z3es9X97UEmVLBv6St4BqDWD+j1/++Rc6U906ePkUqEEWTo84xqdb5Jm2w0IZwL637H0Xs8DxvNUO1otZoNMcvlYA
9MbfMUoRE1UGsOh+Dtto1B1GtY9FEhd1PMNvoXsiBC0QCi5YJSiBvOBFJHIF2OBWiUwBbXCLRFDADR7a8/vNJClp2DVRtW4h
BO9PNknz9HeW3DXgww2GOoCM1DWYBNxgkgVrBqgpcFMtpEfs+w8DJXC/rr19tXr+50KFMAhOAa5ZOV4rtxXR1W/QRo7trCs7
cw1YJdjggHondM8EBmbkAiUARIIBU8e+KdECIsEIsMHfgCdd1MOGOFuj5wAAAABJRU5ErkJgglBLAwQUAAAACAAidoNdBJ/H
OVIAAABpAAAAOgAAAGFzc2V0cy9taW5lY3JhZnQvbW9kZWxzL2l0ZW0vYXVyYV9wb3Rpb25fbmlnaHRfdmlzaW9uLmpzb25t
y8EJgDAMBdBVSs6CnrtMCfqtAU0lTUUp7u4CvvvrdLJBnWKgQxSz8epRHMeYoTB2LDQEctzeDJVi6LTzA5t+CjfjdBaXokkl
b54uqVKU3vcDUEsDBBQAAAAIACJ2g12yBZ5ilwEAAJIBAAA7AAAAYXNzZXRzL21pbmVjcmFmdC90ZXh0dXJlcy9pdGVtL2F1
cmFfcG90aW9uX2ludmlzaWJpbGl0eS5wbmcBkgFt/olQTkcNChoKAAAADUlIRFIAAAAgAAAAIAgGAAAAc3p69AAAAVlJREFU
eF5jYBjpgJGcAJASMfiPTd+zNxdINo9kDSDL+xP4sbq7cMFHkh3BRE4IUBOMOoCkNACK/6f7sMc/DEg7kZYOBjwKSAagUHj2
5f9/EI2MYWKkGkhRCIDyPTl5HxmQ7YCnr8+T6lmsgGwHSIsaDqwDQKBn8ob/IEyJS0gKAVCiO/PgPIOJgiFDUX0D3F4QGyQG
ksNVT+ACRDsAl+UwQK4jiHIAIcspcQRBBxBrObmOwFsUE7K8OMcfbnHvlI0o0dzX2ABOE6C0ga+swBkCyJZjy/PIloMAOp/Y
NEEwCrABkGXoPgbx0R1BDCDLAdh8TI7lIEC2A6gFiHIAenBTExDlgPNnDqFgEIhJKMZKI6slBhCdDR29nYgxDw72b91HWTYE
AVD+hZXxIAOJBcRaDgJEtQmRywRiADEFEAwQ5QAQgDmCGECo9EMGRDsA5ghiHEBpM21kAQA/vc11Eq0WbQAAAABJRU5ErkJg
glBLAwQUAAAACAAidoNd/ditw1IAAABpAAAAOgAAAGFzc2V0cy9taW5lY3JhZnQvbW9kZWxzL2l0ZW0vYXVyYV9wb3Rpb25f
aW52aXNpYmlsaXR5Lmpzb25ty8EJgDAMBdBVSs6CnrtMifqVgKYlTUWR7u4Cvvt7qbBBnWKgUxSL8eZRHOe4Q2HsWGkI5Li9
GSrF8NLBD2z6KdyMU8kuWZPoJVVmOcQf6v0DUEsDBBQAAAAIACJ2g11hY4YWlQEAAJABAAA7AAAAYXNzZXRzL21pbmVjcmFm
dC90ZXh0dXJlcy9pdGVtL2F1cmFfcG90aW9uX3JlZ2VuZXJhdGlvbi5wbmcBkAFv/olQTkcNChoKAAAADUlIRFIAAAAgAAAA
IAgGAAAAc3p69AAAAVdJREFUeF5jYBjpgJGcAJASMfiPTd+zNxdINo9kDSDL+xP4sbq7cMFHkh3BRE4IUBOMOoCkNACK/6f7
sMc/DEg7kZYOBjwKSAagUHj25f9/EI2MYWKkGkhRCIDyPTl5HxmQ7YCnr8+T6lmsgGwHSIsaDqwDQOCF/5b/IEwVlxADkBMg
zHIYjSxHjFkwQHQUgCw48+A8g4mCIcM56xYMO0BiIDmQGlyVFTZAlAMIWQ4D5DiCoAOItZxcR+AtiglZbnMUERVHrGtQQtjo
aA04OkDRgq+swBkCyJaTk+eJjQ4WrCmDAED2OQzAxNBDghAgmAZoDQbcAURFwcuArSgBAQtmfImQWECUA9Y9OUjQPGLUYANE
Z8MaeVeCjkAGLQ93U5YNQQCUf2HFK8hAYgGxloMAUW1C5DKBGEBMAQQDRDkABGCOIAYQKv2QAdEOgDmCGAdQ2kwbWQAAczfK
c4+A8zkAAAAASUVORK5CYIJQSwMEFAAAAAgAInaDXeXDLPRQAAAAaQAAADoAAABhc3NldHMvbWluZWNyYWZ0L21vZGVscy9p
dGVtL2F1cmFfcG90aW9uX3JlZ2VuZXJhdGlvbi5qc29ubczBCYAwDAXQVUrOgp67TAn6lYBNS0xBKd3di0cHeK9TZYM6xUBZ
FKvx7lEceT6gMHZsNAVy3N4MF8XQ6eQHtvwQbsapFpeiyfAFUpTGeAFQSwMEFAAAAAgAInaDXRycgjiZAQAAlAEAADUAAABh
c3NldHMvbWluZWNyYWZ0L3RleHR1cmVzL2l0ZW0vYXVyYV9wb3Rpb25fcG9pc29uLnBuZwGUAWv+iVBORw0KGgoAAAANSUhE
UgAAACAAAAAgCAYAAABzenr0AAABW0lEQVR4Xu2WOwrCQBCGo9hbqI0vPIKiJ/AAegUbD2DrAWzttfEIegEPIAE9guADQRtB
bCMTGBl0NzszK1joByFhwu7889hJguDXSWkSUMzXI9O642Uj3k+8AJyPe1mj7sHsKhaR1mTgk/wFiHoA6n9YmuuPlNqyPvh6
CcRAFo63KII7vdAm3dArA3DuNWefohZwOK+lwRpRCygVGh8RkPHZpTMpxzUPh/pdRBmApgu366BVawSt0eXpFZ7BBu9s3wkb
bAE254hWBEuAy7mPCKcArnOtiMRRnOR80d+9lbU7rTxt4TAf9wT0RtKssGaAOn898ybnALVze8JZAhsQLUZMn6Wo5wCN1pYR
DqoM0FpTbPYkWAJcDjWOEVYJ9qv7WxDNVS62vd6lWDMARwfH62lele4br/E6hoBWBNc5wPonpDOBAydyhCUAQBEcXNOPwhaA
IjgCfH/TfosHfpjEFb0/SuEAAAAASUVORK5CYIJQSwMEFAAAAAgAInaDXU6tgmFOAAAAYwAAADQAAABhc3NldHMvbWluZWNy
YWZ0L21vZGVscy9pdGVtL2F1cmFfcG90aW9uX3BvaXNvbi5qc29ubcvBCYAwDAXQVUrOgp67TAn6lYJNSpqCUrq7C/jub1Bl
gzjFQCULduPTY3aU9YLA2HHQEsjxeDc0imHQzS9s+yncjVNVzyqpam4qNOcHUEsDBBQAAAAIACJ2g12IDReuowEAAJ4BAAA+
AAAAYXNzZXRzL21pbmVjcmFmdC90ZXh0dXJlcy9pdGVtL2F1cmFfcG90aW9uX3dhdGVyX2JyZWF0aGluZy5wbmcBngFh/olQ
TkcNChoKAAAADUlIRFIAAAAgAAAAIAgGAAAAc3p69AAAAWVJREFUeF5jYBjpgJGcAJASMfiPTd+zNxdINo9kDSDL+xP4sbq7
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
ZWNyYWZ0L3RleHR1cmVzL2l0ZW0vYXVyYV9wb3Rpb25faGFybWluZy5wbmcBowFc/olQTkcNChoKAAAADUlIRFIAAAAgAAAA
IAgGAAAAc3p69AAAAWpJREFUeF7tlkFqAkEQRdsgkqx0YUISN8kNHPAEWcZL5Ao5Sa6QS2SbEwTGG+jGURIXCoIQkAlfKKjR
6umqbsGFeTDI1Nj1f1d194xz504jpgD33X4pjSsWI3M+8wCIv720Rd+v7yuziYuYChyTfwOmNYD+Tz/l/hO9J9s6OHkLzKAK
xbos8csvilkTJlUA+z5m73OiDUx/cutkRaIN9K6zoxhopmR5vrzd9XyUksQCX4AQ5xd/ZsmpbgEEvia5Gzxkrr+eH2gghmf4
j+9lJaEyEBInYkwEDWjFY03UGvCJf2xmYjkpbqmE1wAX39/zw6u7AxMQR9xaiWALfHAT++IWog0AMsFnbiXJAM3ctyY0qAxI
M+Rll9aEFtVRXGw3lXz579JlrU4lhnspHqL2i4jvhJvVOJSrwnf7cXcq4nSse2XXtgAD6XhFQi1acaD6JuSV0KCZOaEyAMiE
hlDZOWoDZEJjIPUz7bz4A0ou2TJ1S3L4AAAAAElFTkSuQmCCUEsDBBQAAAAIACJ2g13J/kuaTwAAAGQAAAA1AAAAYXNzZXRz
L21pbmVjcmFmdC9tb2RlbHMvaXRlbS9hdXJhX3BvdGlvbl9oYXJtaW5nLmpzb25ty8EJgDAMBdBVSs6CnruMBP3WgE1LTEEp
3d0FfPfXqbJBnWKgLIrN+PAojjwnKIwdO02BHI83w00xdLr4hS0/hZvxWotL0fVky6KJxvgAUEsDBBQAAAAIACJ2g13dgk4R
lwEAAJIBAAA3AAAAYXNzZXRzL21pbmVjcmFmdC90ZXh0dXJlcy9pdGVtL2F1cmFfcG90aW9uX3dlYWtuZXNzLnBuZwGSAW3+
iVBORw0KGgoAAAANSUhEUgAAACAAAAAgCAYAAABzenr0AAABWUlEQVR4XmNgGOmAkZwAkBIx+I9N37M3F0g2j2QNIMv7E/ix
urtwwUeSHcFETghQE4w6gKQ0AIr/p/uwxz8MSDuRlg4GPApIBqBQePbl/38QjYxhYqQaSFEIgPI9OXkfGZDtgKevz5PqWayA
bAdIixpSxQEslJgSE5oAjvN9+y+QbQxJIQBKdGcenGcwUTBkcHI0gFsKYoPEQHK46glcgGgH4LIcBsh1BFEOIGQ5JY4g6ABi
LSfXEXiLYkKWL141H25xbFgiSjSDEiYsveArK3CGALLl5OR5YtMEwSigNSCrHEAOehiAiaFHBSFAVgjgsoRUy0GAKAdgMxhd
jBzLQYCoKLj/6B7WkLSxsGc4cuIgmCYXEJ0NFZX5SLLj/t1PlGVDEADlX1gZDzKQWECs5SBAVJsQuUwgBhBTAMEAUQ4AAZgj
iAGgUCO2pUS0A2COIMYBxFo+CkAAAPwstobsKTOrAAAAAElFTkSuQmCCUEsDBBQAAAAIACJ2g13nygJXTwAAAGUAAAA2AAAA
YXNzZXRzL21pbmVjcmFmdC9tb2RlbHMvaXRlbS9hdXJhX3BvdGlvbl93ZWFrbmVzcy5qc29ubctBCoAgEAXQq8isg1p7GRnq
F1KOMo5UiHfvAr3961RYIUbeUYqCVXk3Hw1pPiBQNmw0OTI81hSVvOt08Qtdfgo35VCyxSzhBp+CWmmMD1BLAwQUAAAACAAi
doNdscryUZcBAACSAQAANwAAAGFzc2V0cy9taW5lY3JhZnQvdGV4dHVyZXMvaXRlbS9hdXJhX3BvdGlvbl9zbG93bmVzcy5w
bmcBkgFt/olQTkcNChoKAAAADUlIRFIAAAAgAAAAIAgGAAAAc3p69AAAAVlJREFUeF5jYBjpgJGcAJASMfiPTd+zNxdINo9k
DSDL+xP4sbq7cMFHkh3BRE4IUBOMOoCkNACK/6f7sMc/DEg7kZYOBjwKSAagUHj25f9/EI2MYWKkGkhRCIDyPTl5HxmQ7YCn
r8+T6lmsgGwHSIsaUsUBLJSYElrQA47zo0uWkG0MSSEASnRnHpxnMFEwZLCOiYFbCmKDxEByuOoJXIBoB+CyHAbIdQRRDiBk
OSWOIOgAYi0n1xF4i2J8lq/qL4ZbGlbYixHFoIQJSy/4ygqcIYBsOXqeB1kOshSGkR1DakgQjAJ8AN1ibA4hBChyACgEyLEU
GVBUEIEALP7JdQhRDsCWyMi1EB0Q5YBHN1ArHgtPRClIKcCZBkBZB1a8Pj5zlWR7QHooyoYgQK4jiLUcBIhqEyKXCcQAYnwO
A0Q5AARgjiAGgKKO2JYS0Q6AOYIYBxBr+SgAAQC2TMIzuxhJKQAAAABJRU5ErkJgglBLAwQUAAAACAAidoNdWW0Y+E8AAABl
AAAANgAAAGFzc2V0cy9taW5lY3JhZnQvbW9kZWxzL2l0ZW0vYXVyYV9wb3Rpb25fc2xvd25lc3MuanNvbm3LQQqAIBAF0KvI
rINaexkZ6heCjjKOVIh37wK9/RtUWSFG3lGOgl35NB8Neb0gUDYctDgyPNYVjbwblPiFbj+Fu3KoxWKR0FK5Ba3RnB9QSwME
FAAAAAgAInaDXbEnDgCjAQAAngEAADwAAABhc3NldHMvbWluZWNyYWZ0L3RleHR1cmVzL2l0ZW0vYXVyYV9wb3Rpb25fdHVy
dGxlX21hc3Rlci5wbmcBngFh/olQTkcNChoKAAAADUlIRFIAAAAgAAAAIAgGAAAAc3p69AAAAWVJREFUeF5jYBjpgJGcAJAS
MfiPTd+zNxdINo9kDSDL+xP4sbq7cMFHkh3BRE4IUBOMOoCkNACK/6f7sMc/DEg7kZYOBjwKSAagUHj25f9/EI2MYWKkGkhR
CIDyPTl5HxmQ7YCnr8+T6lmsgGwHSIsaDqwDQCDLa8d/EKbEJSSFACjRnXlwnsFEwZAhwKwDbi+IDRIDyeGqJ3ABoh2Ay3IY
INcRRDmAkOWUOIKgA4i1nFxH4C2KcVk+das7zjjN9t4JlttwqgKcJkBpA19ZgTMEkC3HludBFsEsQ2aTGhIEo4DWgIVcC5Cj
AV+UEAJkhQBy0IMAOp8UQJQDYBYgA5AYzOcgGpsaYgBRUXDr2X6sZrka7mfYfb6DwdWwghi7sAKis6GWDO6shw1ce7KTsmwI
AqD8CyvjQQYSC4i1HASIahMilwnEAGIKIBggygEgAHMEMYBQ6YcMiHYAzBHEOIDSZtrIAgCKSsXVQmvu8gAAAABJRU5ErkJg
glBLAwQUAAAACAAidoNdj78kRVEAAABqAAAAOwAAAGFzc2V0cy9taW5lY3JhZnQvbW9kZWxzL2l0ZW0vYXVyYV9wb3Rpb25f
dHVydGxlX21hc3Rlci5qc29ubcvLCYAwEAXAVsKeBT2nmbDoUwLmw+YFlJDebcC5z5CqhkzxTlLM2E1P+kik9UKGKXHI4oR4
2A1NvBty6wvbfop201ALY8mB3XgjJG2EyZwfUEsDBBQAAAAIACJ2g12MAk5AnAEAAJcBAAA0AAAAYXNzZXRzL21pbmVjcmFm
dC90ZXh0dXJlcy9pdGVtL2F1cmFfcG90aW9uX3dhdGVyLnBuZwGXAWj+iVBORw0KGgoAAAANSUhEUgAAACAAAAAgCAYAAABz
enr0AAABXklEQVR4XmNgGOmAkZwAkBIx+I9N37M3F0g2j2QNIMv7E/ixurtwwUeSHcFETghQE4w6gKQ0AIr/p/uwxz8MSDuR
lg4GPApIBqBQePbl/38QjYxhYqQaSFEIgPI9OXkfGZDtgKevz5PqWayAbAdIixoOrANAQD/rxX8QpsQlJIUAKNGdeXCewUTB
kEE0bAfcXhAbJAaSw1VP4AJEOwCX5TBAriOIcgAhyylxBEEHEGs5uY7A6wBiLL8wVRwjekmJDpwOQLacnDxPrCMIRgE+APM9
tlAgFpDtAHRLyXUEWQ6AWWaQ/RLFo+Q4gigHoFsEAyALcckRC1iIUfj+1joUZfKuDAwPd2eCxZB9Le86nRjjUADeFhFyTmAx
SCPJ8D8XZoGLZlARja/KxhsFII2wMh5kILGAWMtBgKg2IXJIEAOI8TkMEOUAEIA5ghhAKNiRAdEOgDmCGAdQ2kwbWQAAPuC8
p//LOxwAAAAASUVORK5CYIJQSwMEFAAAAAgAInaDXdtW+gpNAAAAYgAAADMAAABhc3NldHMvbWluZWNyYWZ0L21vZGVscy9p
dGVtL2F1cmFfcG90aW9uX3dhdGVyLmpzb25ty8sJgDAQBcBWwjsLek4zYdGnBMyHdYNKSO824Nyno4oyG7xDipmrym4+GtN8
MFPFuGFyMD7WlBe86zjlpS4/RZpKqMViyeEWo2KMD1BLAwQUAAAACAAidoNdZvuWRr4BAAATDQAAIgAAAGFzc2V0cy9taW5l
Y3JhZnQvaXRlbXMvcG90aW9uLmpzb261l11vgjAUhv8K6bXLZtzFxl9ZlqbiARpLS9rjiDH894VvKxs9Wbo7TR9f30cLp9xY
ZU6gWJrcGF5rYGnCKqkhsyLH1IGCDNkuYbU1NVi8+uuZqWqjQffI8sZjaoPSaJ4ZjaDR9aRw4FiafNxYU4IeXg2c/9kShJK6
YO0u+RlwaI0u+Mx97pJNoWHtDrpbkwjVs7hYwcfKc2r/9dtNHVrQBZa/V1Vd0TA2Gi1gVKUlluLUyBw1OBeSCnOT1ULG1Vpy
CV65tMAtOOlQ6AwCdis6avNVOqG/lkWJ/Eu6bmW7vI9Gbe5HE2pL3cFHqSReA7V9NGptP5pQ20IBGqzA8K9NQ8drwYejOvrR
BMfaSBe0C0Gj14RFNZpCCS6NQLD8aEFguTk7eqkVHbX2Kp3QX4Gow72D1PhvzFxUrzmVMkWUaXgu1PYgHwaJh8adEF40oXYp
bEU6ekxc3KPHlErZ8CDOhCm9YHG3+BxL3AuUA0UQm84TMxh9s5Cd8GJRAa+EQ7ABMSI72j3QURUfsqn31f+4P7K2D+0uzqPI
zn/NHTvvEoaye87oRdY5C3aCXFxU97TytD+8vB3276/tZ9u231BLAwQUAAAACAAidoNd7L6FZ5YBAACRAQAAPQAAAGFzc2V0
cy9taW5lY3JhZnQvdGV4dHVyZXMvaXRlbS9hdXJhX3NwbGFzaF9wb3Rpb25faGVhbGluZy5wbmcBkQFu/olQTkcNChoKAAAA
DUlIRFIAAAAgAAAAIAgGAAAAc3p69AAAAVhJREFUeF7tlrFuwjAQhk3VpRJVlyIksoStY4MY6cLD9En6FDxChz5Cl66I9A3a
BQSCBZGpS6o/0iETxfbdJShLPskiMonv89m+pGeEjB6f8/XrfeVT0eJkNofvnmTIG8nN16B1gVvNrN7/mvNubiQlnYDoyBRH
8PPBm+xofhQdxdaXQAyysMnyHL92oz7pgLUygKonrXxl1ALrfSqdbCVqgWiQNCKgqoTENp4Vaz7JMrWMKAPYdMvf1EzjxKz6
/XNQXKMP/+EeiQ1bwBWc0EqwBELB60gEBbjBtRJeAV/w4c9X0YB9DbTLcYFd8QB2PDUf9n32GK6NGVyCa6MS2I1fKr1c/T5U
AqAcTBMcsARCM9YGB6xS/JHt3VkcPHkyfBfcQs4M4DVL5fWNMVAZPENl2/fK9i6BVoIbHLC+Ce2CxIEzc4IlAEiCA5aO+6XE
FiAJjgA3eAf4B7P62/0MzoHXAAAAAElFTkSuQmCCUEsDBBQAAAAIACJ2g12xohajUwAAAGsAAAA8AAAAYXNzZXRzL21pbmVj
cmFmdC9tb2RlbHMvaXRlbS9hdXJhX3NwbGFzaF9wb3Rpb25faGVhbGluZy5qc29ubctBCoAgEAXQq8isg1p7GRnql4KOMo5Q
hHfvAr39e6mxQoy8o5IEu/JpPhnKekGgbDhocWS4bSg6efdS5ge6/RQeyqG3zD2GVi1VCRGck1w05wdQSwMEFAAAAAgAInaD
XRvtAZKzAQAArgEAAD4AAABhc3NldHMvbWluZWNyYWZ0L3RleHR1cmVzL2l0ZW0vYXVyYV9zcGxhc2hfcG90aW9uX3N0cmVu
Z3RoLnBuZwGuAVH+iVBORw0KGgoAAAANSUhEUgAAACAAAAAgCAYAAABzenr0AAABdUlEQVR4XmNkIBFIiRj8f5rGi1WX9KzP
DM/eXGAkxUgmUhTTAgy4A1jI8dWqX9RzN/VMIhOMOoCkLAPOgvv48Qa2tNNHkrLigEcByQAUCs++/P8PopExTIxUAykKAVCp
R2rJhw7IdsDT1+dJ9SxWQLYDpEUNqeIAskpCGFggIgeO8yoKnEJSCIAS3ZkH5xlMFAwZ2hjewa0FsUFiIDmQGlLcQ7QDcFkO
A+Q6gigHELKcEkcQdACxlpPrCLwOIMXy+NcPwRgESIkOnA5AtpxQnodZjAyIdQTBKMAGkC1EZi8UlSclA4ABWeUAyCJ0X5Nj
OQiQFQIggGwhuZYT7QBsFoBCACaOLQ0QC4iKghM/v6KYN/3TG4ZMPhGw2Ak+ETAfXQ0YsAsRdAfeFhFyTvD7+ZigYchgE7ss
uGgGFdH4qmy8aQCkEVbGgwwkFhBrOQgQ1SZEDgliADE+hwGiHAACMEcQAwgFOzIg2gEwRxDjAEqbaSMLAAATMsNKNb1e+AAA
AABJRU5ErkJgglBLAwQUAAAACAAidoNdsuhr2VMAAABsAAAAPQAAAGFzc2V0cy9taW5lY3JhZnQvbW9kZWxzL2l0ZW0vYXVy
YV9zcGxhc2hfcG90aW9uX3N0cmVuZ3RoLmpzb25ty0EKgDAMBMCvlJwFPfczJeiqBU1LugVF/LsfcO7zSFWHUWKQMxtm15Ux
E+e4weBKLDIEIS52R5MYHjn0hk8/RbtravXQtqdamIulRodt3OV9P1BLAwQUAAAACAAidoNdXKyVRaUBAACgAQAAPwAAAGFz
c2V0cy9taW5lY3JhZnQvdGV4dHVyZXMvaXRlbS9hdXJhX3NwbGFzaF9wb3Rpb25fc3dpZnRuZXNzLnBuZwGgAV/+iVBORw0K
GgoAAAANSUhEUgAAACAAAAAgCAYAAABzenr0AAABZ0lEQVR4XmNkIBFIiRj8f5rGi1WX9KzPDM/eXGAkxUgmUhTTAgy4A1jI
8dWqX9RzN/VMIhOMOoCkLAPOgvv48Qa2tNNHkrLigEcByQAUCs++/P8PopExTIxUAykKAVCpR2rJhw7IdsDT1+dJ9SxWQLYD
pEUNB9YBIGCx48N/EKaKS4gByAkQZjmMRpYjxiwYIDoKQBaceXCewUTBkEFuyQEMO0BiIDmQGpBaDAU4AFEOIGQ5DJDjCIIO
INZych2B1wG4LD/uzg/GuAApIYGzLkC2HJTnLXd+RLEPmwPQ1TyKcQCnCVDawFVgkdUgAQF0y8gFZDkAX/CT6jCyHECqJfgA
UQ7AZSF6SJDjMKIc8Gb/GhRP3O5IhvNVK+aSG/1ggLdFhJwTuJJzSLLo29wpBHMACOAtB0BZB1a8ggwkFhBrOcEQgAHkkCAG
EMr7yIDoRinMEcQAfAUPOiDaASBAbC1HaTNtZAEAa5HNLAHoeTsAAAAASUVORK5CYIJQSwMEFAAAAAgAInaDXUhlKRVUAAAA
bQAAAD4AAABhc3NldHMvbWluZWNyYWZ0L21vZGVscy9pdGVtL2F1cmFfc3BsYXNoX3BvdGlvbl9zd2lmdG5lc3MuanNvbm3L
wQmAMAwF0FVKzoKeu0wJ+quFGkuSoiLu7gK++3uosUKcYqC9CGbl7LE49nGFQNmx0BDIcXlXGMXwUOUbOv0U7srJWmXbUju8
HJLsLNkFZvS+H1BLAwQUAAAACAAidoNd1I8jhqABAACbAQAARQAAAGFzc2V0cy9taW5lY3JhZnQvdGV4dHVyZXMvaXRlbS9h
dXJhX3NwbGFzaF9wb3Rpb25fZmlyZV9yZXNpc3RhbmNlLnBuZwGbAWT+iVBORw0KGgoAAAANSUhEUgAAACAAAAAgCAYAAABz
enr0AAABYklEQVR4XmNkIBFIiRj8f5rGi1WX9KzPDM/eXGAkxUgmUhTTAgy4A1jI8dWqX9RzN/VMIhOMOoCkLAPOgvv48Qa2
tNNHkrLigEcByQAUCs++/P8PopExTIxUAykKAVCpR2rJhw7IdsDT1+dJ9SxWQLYDpEUNB9YBIPChS+A/CFPFJcQA5AQIsxxG
I8sRYxYMEB0FIAvOPDjPYKJgyHCt7AGGHSAxkBxIDUgthgIcgCgHELIcBshxBEEHEGs5uY7A6wBiLOcvfU9RdOB0ALLluPI8
NstJDQmCUUAMgDkEn4MoSoToAJtF5FgOAmSHAMzCj92CxAQSZSGAyxKYOCWOIKpRuub8L1QfRHEzJC/7ihHsc6O4SQ4NvC0i
5JzQ5HqLJMPrdquBS0VQ6YivysabBkAaYcUryEBiAbGWgwBRbULkkCAGEONzGCDKASAAcwQxgFCwIwOiHQBzBDEOoLSZNrIA
AH09zdL4EwyyAAAAAElFTkSuQmCCUEsDBBQAAAAIACJ2g11demzcVwAAAHMAAABEAAAAYXNzZXRzL21pbmVjcmFmdC9tb2Rl
bHMvaXRlbS9hdXJhX3NwbGFzaF9wb3Rpb25fZmlyZV9yZXNpc3RhbmNlLmpzb25ty8EJgDAMBdBVSs6CnrtMCfqrAY0lSUER
d3cB3/091NigQTnRIYrZuEaWwDGuUBgHFhoSBa7oBqecHtr5hk0/hbtx8bazb6WdIaeWKoZicPFgnUHv+wFQSwMEFAAAAAgA
InaDXY0vf9mWAQAAkQEAAEIAAABhc3NldHMvbWluZWNyYWZ0L3RleHR1cmVzL2l0ZW0vYXVyYV9zcGxhc2hfcG90aW9uX25p
Z2h0X3Zpc2lvbi5wbmcBkQFu/olQTkcNChoKAAAADUlIRFIAAAAgAAAAIAgGAAAAc3p69AAAAVhJREFUeF7tlruKwkAUhuOl
WhAbF5ZNI6K9gqz9Psw+0+IjbOEDWFgrCNrb2GijFuJW20T+hRPGMEn+c6Kk8YPgJE7mfHPmkqkESt5b/Wj31fC+FY4vwf64
rmiarGoqP4LSBeqWXv383c/7fi0ZeQqolsz/Epw1M5Mdfp5VS7H0IVCDLOx/owi/7iXPtA0WygB2Pe3Ol8QssDustJ31YhYI
XwflCoDuxzzCVcRElQFMuuV2FQzbg+Cl8x3HRRnP8B/qaIRogbTgglWCEsgLXkQiV4ANbpXIFNAGt0ikCrjB09b8ZjGKryTs
nDAdSACC90aLOG7yniV3Dvhwg6EMICNlDSYBN5hkwZoBagjcVAvJHvvqMFACl9PU29Zb1/9cqBEGqUOAz6xsr7XzhGjqFrwj
23bWJztzDlgl2OCAOhO6ewID03OBEgAiwYChY09KtIBIMAJs8CfgCsPawTNZ8VoVAAAAAElFTkSuQmCCUEsDBBQAAAAIACJ2
g10pvZqQVgAAAHAAAABBAAAAYXNzZXRzL21pbmVjcmFmdC9tb2RlbHMvaXRlbS9hdXJhX3NwbGFzaF9wb3Rpb25fbmlnaHRf
dmlzaW9uLmpzb25ty8EJgDAMBdBVSs6CnrtMCfqtAU1Lmooi7u4Cvvt7qLJBnWKgQxSz8epRHMeYoTB2LDQEclzeDY1ieGjn
Gzb9FO7GqdWd25ZqcSmaVPLm6ZQmRel9P1BLAwQUAAAACAAidoNdjcYvoZsBAACWAQAAQgAAAGFzc2V0cy9taW5lY3JhZnQv
dGV4dHVyZXMvaXRlbS9hdXJhX3NwbGFzaF9wb3Rpb25faW52aXNpYmlsaXR5LnBuZwGWAWn+iVBORw0KGgoAAAANSUhEUgAA
ACAAAAAgCAYAAABzenr0AAABXUlEQVR4XmNkIBFIiRj8f5rGi1WX9KzPDM/eXGAkxUgmUhTTAgy4A1jI8dWqX9RzN/VMIhOM
OoCkLAPOgvv48Qa2tNNHkrLigEcByQAUCs++/P8PopExTIxUAykKAVCpR2rJhw7IdsDT1+dJ9SxWQLYDpEUNB9YBINAzecN/
EKbEJSSFACjRnXlwnsFEwZChqL4Bbi+IDRIDyYHUkOIgoh2Ay3IYINcRRDmAkOWUOIKgA4i1nFxH4C2KCVlenOMPt7h3ykaU
qO9rbACnCVDawFdW4AwBZMux5Xlky0EAnU9smiAYBdgAyDJ0H4P46I4gBpDlAGw+JsdyECDbAdQCRDkAPbipCYhywPkzh1Aw
CMQkFGOlkdUSA4jOho7eTsSYBwf7t+6jLBuCACj/wsp4kIHEAmItBwGi2oTIZQIxgJgCCAaIcgAIwBxBDCBU+iEDoh0AcwQx
DqC0mTayAAClw8sipEk3GQAAAABJRU5ErkJgglBLAwQUAAAACAAidoNd0PrwalYAAABwAAAAQQAAAGFzc2V0cy9taW5lY3Jh
ZnQvbW9kZWxzL2l0ZW0vYXVyYV9zcGxhc2hfcG90aW9uX2ludmlzaWJpbGl0eS5qc29ubcvBCYAwDAXQVUrOgp67TIn61UAb
SxpFEXd3Ad/9PVTZoE4xUBHFZLx4FEfpVyiMHTN1gRyXH4ZGMTyU+YYNP4UP49Rq5ralurvsmkRPaTJKFr/pfT9QSwMEFAAA
AAgAInaDXQaNxQ2YAQAAkwEAAEIAAABhc3NldHMvbWluZWNyYWZ0L3RleHR1cmVzL2l0ZW0vYXVyYV9zcGxhc2hfcG90aW9u
X3JlZ2VuZXJhdGlvbi5wbmcBkwFs/olQTkcNChoKAAAADUlIRFIAAAAgAAAAIAgGAAAAc3p69AAAAVpJREFUeF5jZCARSIkY
/H+axotVl/SszwzP3lxgJMVIJlIU0wIMuANYyPHVql/Uczf1TCITjDqApCwDzoL7+PEGtrTTR5Ky4oBHAckAFArPvvz/D6KR
MUyMVAMpCgFQqUdqyYcOyHbA09fnSfUsVkC2A6RFDQfWASDwwn/LfxCmikuIAcgJEGY5jEaWI8YsGCA6CkAWnHlwnsFEwZDh
nHULhh0gMZAcSA1ILYYCHIAoBxCyHAbIcQRBBxBrObmOwFsUE7Lc5igiKo5Y16AEstHRGnB0gKIFX1mBMwSQLScnzxMbHWQ1
SJB9DgMwMfSQIAQIpgFagwF3AFFR8DJgK0pAwIIZXyIkFhDlgHVPDhI0jxg12ADR2bBG3pWgI5BBy8PdlGVDEADlX1jxCjKQ
WECs5SBAVJsQuUwgBhBTAMEAUQ4AAZgjiAGESj9kQLQDYI4gxgGUNtNGFgAA2T3IILfWkpkAAAAASUVORK5CYIJQSwMEFAAA
AAgAInaDXcjhcV1UAAAAcAAAAEEAAABhc3NldHMvbWluZWNyYWZ0L21vZGVscy9pdGVtL2F1cmFfc3BsYXNoX3BvdGlvbl9y
ZWdlbmVyYXRpb24uanNvbm3MQQqAIBAF0KvIrINaexkZ6leCjjKOUEh3b9OyA7w3qLJCjLyjHAWr8m4+GvJ8QKBs2GhyZLis
Kxp5NyjxDV1+CHfl0GridoZaLBYJiu+JReh5XlBLAwQUAAAACAAidoNdKv4tFqEBAACcAQAAPAAAAGFzc2V0cy9taW5lY3Jh
ZnQvdGV4dHVyZXMvaXRlbS9hdXJhX3NwbGFzaF9wb3Rpb25fcG9pc29uLnBuZwGcAWP+iVBORw0KGgoAAAANSUhEUgAAACAA
AAAgCAYAAABzenr0AAABY0lEQVR4XmNkIBFIiRj8f5rGi1WX9KzPDM/eXGAkxUgmUhTTAgy4A1jI8dWqX9RzN/VMIhOMOoCk
LAPOgvv48Qa2tNNHkrLigEcByQAUCs++/P8PopExTIxUAykKAVCpR2rJhw7IdsDT1+dJ9SxWQLYDpEUNqeIAskpCGPCbJQOO
8zNV5LuFpBAAJbozD84zmCgYMpi0vYHbCmKDxEByIDWkOIdoB+CyHAbIdQRRDiBkOSWOIOgAYi0n1xF4i2J8lm9MfYwR1f6z
ZeFiZ6pEwGkClDbwlRU4QwDZcvQ8j81yEEAWJzZNEIwCXADkW5iPkdmkArLLAWTf4goRYgBZIYAc18gAlzg+QJQDCFlIjsUw
QFQUPDn1DcMTxqeEwWLoNKkAZwiAsg6seH2xQY5Uc8F6KMqGIECuI4i1HASIahMilwnEAGJ8DgNEOQAEYI4gBhAq/ZAB0Q6A
OYIYB1DaTBtZAADknsHCzrm5TAAAAABJRU5ErkJgglBLAwQUAAAACAAidoNdoUxNJlIAAABqAAAAOwAAAGFzc2V0cy9taW5l
Y3JhZnQvbW9kZWxzL2l0ZW0vYXVyYV9zcGxhc2hfcG90aW9uX3BvaXNvbi5qc29ubctBCoAgEAXQq8isg1p7GRnqV4KOMo5Q
iHfvAr39G1RZIUbeUY6CXfk0Hw15vSBQNhy0ODI81hWNvBuU+IVuP4W7cmg1cbtDLRaLhFpiK0JzflBLAwQUAAAACAAidoNd
ySIMVKgBAACjAQAARQAAAGFzc2V0cy9taW5lY3JhZnQvdGV4dHVyZXMvaXRlbS9hdXJhX3NwbGFzaF9wb3Rpb25fd2F0ZXJf
YnJlYXRoaW5nLnBuZwGjAVz+iVBORw0KGgoAAAANSUhEUgAAACAAAAAgCAYAAABzenr0AAABaklEQVR4XmNkIBFIiRj8f5rG
i1WX9KzPDM/eXGAkxUgmUhTTAgy4A1jI8dWqX9RzN/VMIhOMOoCkLAPOgvv48Qa2tNNHkrLigEcByQAUCs++/P8PopExTIxU
AykKAVCpR2rJhw7IdsDT1+dJ9SxWQLYDpEUNqeIAskpCGJDpmQOO838dU8h2DEkhAEp0Zx6cZzBRMGRgqsiBWwpig8RAciA1
pLiGaAfgshwGyHUEUQ4gZDkljiDoAGItJ9cReB1ArOWPi5PBmBxH4HQAsuX48jzIYtneuWBMjiMoyoYggGwxiE0qINsBMN/C
fE8uIJgIsQFcwU4OIMoBxAQtcvyTAoiKgm/nT6KYKRxzkuHtkllgMeGYNCiNqgYEOIhwCd4WEXJO+OFuSoRxCMCx8zS4aAYV
0fiqbLxRANIIK+NBBhILiLUcBIhqEyKHBDGAGJ/DAFEOAAGYI4gBhIIdGRDtAJgjiHEApc20kQUA5tvAp4YnJosAAAAASUVO
RK5CYIJQSwMEFAAAAAgAInaDXbFQyNFaAAAAcwAAAEQAAABhc3NldHMvbWluZWNyYWZ0L21vZGVscy9pdGVtL2F1cmFfc3Bs
YXNoX3BvdGlvbl93YXRlcl9icmVhdGhpbmcuanNvbm3LQQqDMBAF0KuEWRfadS4TftuvBnQMky8q4t17gb79u6wh6LKcbKnO
T2BQruLyHOkMiF97JBMPbcFuOV0242S8/hRsgdLbjD6VtqquXnaIUd5BaKo+2n3/AFBLAwQUAAAACAAidoNdd5pDnpkBAACU
AQAAPQAAAGFzc2V0cy9taW5lY3JhZnQvdGV4dHVyZXMvaXRlbS9hdXJhX3NwbGFzaF9wb3Rpb25fbGVhcGluZy5wbmcBlAFr
/olQTkcNChoKAAAADUlIRFIAAAAgAAAAIAgGAAAAc3p69AAAAVtJREFUeF5jZCARSIkY/H+axotVl/SszwzP3lxgJMVIJlIU
0wIMuANYyPHVql/Uczf1TCITjDqApCwDzoL7+PEGtrTTR5Ky4oBHAckAFArPvvz/D6KRMUyMVAMpCgFQqUdqyYcOyHbA09fn
SfUsVkC2A6RFDaniALJKQhiwuRIFjvN7DtfIdgxJIQBKdGcenGcwUTBkUDqgBbcUxAaJgeRAakhxDdEOwGU5DJDrCKIcQMhy
ShxB0AHEWk6uI/A6gBjLD2svxYhyUqIDpwOQLceV52GWU+IIglGAC6Bbis0RxACyHIDLMnIcQVZBZHs1Guw5ZAthYqQCokKA
XMOJAUSFwOutD7CbpY0QxqmGAMDbIkLOCbylXITMQgGfu7+Bi2ZQEY2vysYbBSCNsDIeZCCxgFjLQYCoNiFySBADiPE5DBDl
ABCAOYIYQCjYkQHRDoA5ghgHUNpMG1kAACI+txsnHmfuAAAAAElFTkSuQmCCUEsDBBQAAAAIACJ2g11x9IMKUwAAAGsAAAA8
AAAAYXNzZXRzL21pbmVjcmFmdC9tb2RlbHMvaXRlbS9hdXJhX3NwbGFzaF9wb3Rpb25fbGVhcGluZy5qc29ubctBCoAgEAXQ
q8isg1p7GRnqZ4KOMo5QSHfvAr39m9RYIUbeUUmCXfk0nwxljRAoGw5aHBluG4pO3k3K/EC3n8JDOfSWuV+hVUtVQga3JJHe
9wNQSwMEFAAAAAgAInaDXdlTnYGkAQAAnwEAAEIAAABhc3NldHMvbWluZWNyYWZ0L3RleHR1cmVzL2l0ZW0vYXVyYV9zcGxh
c2hfcG90aW9uX3Nsb3dfZmFsbGluZy5wbmcBnwFg/olQTkcNChoKAAAADUlIRFIAAAAgAAAAIAgGAAAAc3p69AAAAWZJREFU
eF7tlr9OAkEQxhdjS2yk8RoeARILa1p4DkNFjA9iQUWstLWGgoYaCAmU2tlAo43RyubMd8kk4x3sfbN35Ar9JZtL9s/MN7M7
e1tzRi7OW/H2ur53VXT/6Xbvm5rF5Ill8jGoXMBpSFRP3+XpLs9SIP8CTCWTlODszJvsqPNhKsXKt8AMsrD7imN8dZM+q8FC
GcCtZ7350gQL2L6trcHuJVhA1GhXKwA8Lx5itFKUMOgDKM7lq8cYWwK9BXCwel27y2bbzSY3GR/owxjmYG5mwgEoAXnOhRAR
uQJY56EivAIsznvdUdKAJRMHBWjnvprXjjWsiNwt8CERC+NJnz179ipIU4ZzUCgDRSIXqDfhy/IxkwEQkvI0lIDxdP5r3Wi4
cf1BK9MfgvdFpCvhdnBlsn83nCe3Im5H3y/bewawUK5XGGRhnQPqTagzwcBELlACgIhgyEu7hhYgIhgBRZ9pf4sfXdrRBR97
0Z8AAAAASUVORK5CYIJQSwMEFAAAAAgAInaDXUeVPuhXAAAAcAAAAEEAAABhc3NldHMvbWluZWNyYWZ0L21vZGVscy9pdGVt
L2F1cmFfc3BsYXNoX3BvdGlvbl9zbG93X2ZhbGxpbmcuanNvbm3LwQmAMAwF0FVKzoKeu0wJ+tVCmpY0oiLu7gK++3uosUGd
YqCSFbPx6jE7yrhBYexYaAjkuPwwdIrhIeEbNv0UPoxTb8J9T616rpq61DOtLJJ1o/f9AFBLAwQUAAAACAAidoNd3i+mvq0B
AACoAQAAPQAAAGFzc2V0cy9taW5lY3JhZnQvdGV4dHVyZXMvaXRlbS9hdXJhX3NwbGFzaF9wb3Rpb25faGFybWluZy5wbmcB
qAFX/olQTkcNChoKAAAADUlIRFIAAAAgAAAAIAgGAAAAc3p69AAAAW9JREFUeF7tls9Kw0AQh7dSih6kHqyouegbNOATeLTv
0YfyEbx79QmE9A300ijVg8VCoVAiE5gySfbPbzaRHvSDULrdzHw7m52mZ5Rcno6L+fTYeldy/23yz1lPE/JAM/k32LtAP2ZV
D5vuvLuLFMm/gOrIlEfwaegtdnK7VB3FvW+BGqpCvioK+pQXj2kDtqoAdT1t56sTLTD/yLSLtRItkIzSTgSiOiFzd3he7vms
ExUA+QBScnnJ34BQO+AtoATPr5m5uUrNePXeyEFj9BvNobmNCQ4ggVByJkYiKIAmj5XwCriSP67frAXlcU0lnAIyef3MT44u
GhKUnMa1lQhugQspUU+uIVqAYAm5ci2tBHjlrmcCARKwrVCW3fZMoECtON+uK/GyzZdJByeVMfpuGw/hfSOSJ+Fs+RKKVWEx
vC67InVH31+2dwvoRm6vFBAFTU5A74SyEgjIyhlIgGAJhFDZJbAASyACbV/T/hY/sDTW35qtvawAAAAASUVORK5CYIJQSwME
FAAAAAgAInaDXcHOuapTAAAAawAAADwAAABhc3NldHMvbWluZWNyYWZ0L21vZGVscy9pdGVtL2F1cmFfc3BsYXNoX3BvdGlv
bl9oYXJtaW5nLmpzb25ty0EKgCAQBdCryKyDWnsZGeqXgo4yjlCEd+8Cvf17qbFCjLyjkgS78mk+Gcp6QaBsOGhxZLhtKDp5
91LmB7r9FB7KobfMPYZWLVUJkbUkuWjOD1BLAwQUAAAACAAidoNdGI2h+5wBAACXAQAAPgAAAGFzc2V0cy9taW5lY3JhZnQv
dGV4dHVyZXMvaXRlbS9hdXJhX3NwbGFzaF9wb3Rpb25fd2Vha25lc3MucG5nAZcBaP6JUE5HDQoaCgAAAA1JSERSAAAAIAAA
ACAIBgAAAHN6evQAAAFeSURBVHheY2QgEUiJGPx/msaLVZf0rM8Mz95cYCTFSCZSFNMCDLgDWMjx1apf1HM39UwiE4w6gKQs
A86C+/jxBra000eSsuKARwHJABQKz778/w+ikTFMjFQDKQoBUKlHasmHDsh2wNPX50n1LFZAtgOkRQ2p4gCySkIYiAlNAMf5
vv0XyHYMSSEASnRnHpxnMFEwZHByNIBbCmKDxEByIDWkuIZoB+CyHAbIdQRRDiBkOSWOIOgAYi0n1xF4i2JCli9eNR9ucWxY
IkrUgxImLL3gKytwhgCy5eTkeWLTBMEooDUgqxxADnoYgImhRwUhQFYI4LKEVMtBgCgHYDMYXYwcy0GAqCi4/+ge1pC0sbBn
OHLiIJgmFxCdDRWV+Uiy4/7dT5RlQxAA5V9YGQ8ykFhArOUgQFSbELlMIAYQUwDBAFEOAAGYI4gBoFAjtqVEtANgjiDGAcRa
PgpAAABiQbQz9SM3twAAAABJRU5ErkJgglBLAwQUAAAACAAidoNd5bDpWVQAAABsAAAAPQAAAGFzc2V0cy9taW5lY3JhZnQv
bW9kZWxzL2l0ZW0vYXVyYV9zcGxhc2hfcG90aW9uX3dlYWtuZXNzLmpzb25ty8EJgDAMBdBVSs6CnrtMCfrVoqYlSVERd3cB
3/09VFkhTjHQkQWj8uwxO45+gUDZMVEXyHF5UxjF8NDON3T4KdyUk9WdbU21eC6STvAmMKP3/QBQSwMEFAAAAAgAInaDXazh
FXyaAQAAlQEAAD4AAABhc3NldHMvbWluZWNyYWZ0L3RleHR1cmVzL2l0ZW0vYXVyYV9zcGxhc2hfcG90aW9uX3Nsb3duZXNz
LnBuZwGVAWr+iVBORw0KGgoAAAANSUhEUgAAACAAAAAgCAYAAABzenr0AAABXElEQVR4Xu2Wv44BURTGx0Yr26zGNB6BRLGJ
TucBqNRq4jV2o1erPIROJ6GRKIXQ0AiVZuSTHHvNztw559wRjS+ZjMyf+/3u+WcynlCFr1Kwbeci3/IHJ293mGckS35IHn6G
Xg6Q1exqdEmPO72VlHoDiFrm1oLjT2uw/dpR1IovT4FYiMLuHAQ4mwddky7oFAFMPenkC0sNsN3PpJuNlBrAz5dTAVBNQlKj
83PL+WQ4VMOIIoCim65mXqVY9qqt1t0Uv3EN9/CMhIYNEGdO0kKwAJLMXSASAbjmWgjrKLaZj/q9u2mz+/sv7ShMqhfbrIiN
gGke7nmYw5QOE0YaicQU2BQ2jgJJkhMAIqAxNeU0iCDKvxaEBRBVZFrDsFgA6+XjH893/W8Kuiq2BtA6NF4304XYB+84tSGk
heCaQ6xvQnMmcMTZOYkFABEER0gd90uJDUAQHACu+VvQFRxhv+D9lJhaAAAAAElFTkSuQmCCUEsDBBQAAAAIACJ2g11bF/P2
VAAAAGwAAAA9AAAAYXNzZXRzL21pbmVjcmFmdC9tb2RlbHMvaXRlbS9hdXJhX3NwbGFzaF9wb3Rpb25fc2xvd25lc3MuanNv
bm3LwQmAMAwF0FVKzoKeu0wJ+tVCm5YkoiLu7gK++3uos0KcYqCaBbPy6jE76rhBoOxYaAjkuPxQGMXwUOEbOv0UPpST9cK2
p948N0lW2ikwo/f9AFBLAwQUAAAACAAidoNd8Gb6I6gBAACjAQAAQwAAAGFzc2V0cy9taW5lY3JhZnQvdGV4dHVyZXMvaXRl
bS9hdXJhX3NwbGFzaF9wb3Rpb25fdHVydGxlX21hc3Rlci5wbmcBowFc/olQTkcNChoKAAAADUlIRFIAAAAgAAAAIAgGAAAA
c3p69AAAAWpJREFUeF5jZCARSIkY/H+axotVl/SszwzP3lxgJMVIJlIU0wIMuANYyPHVql/Uczf1TCITjDqApCwDzoL7+PEG
trTTR5Ky4oBHAckAFArPvvz/D6KRMUyMVAMpCgFQqUdqyYcOyHbA09fnSfUsVkC2A6RFDQfWASCQ5bXjPwhT4hKSQgCU6M48
OM9gomDIEGDWAbcXxAaJgeRAakhxENEOwGU5DJDrCKIcQMhyShxB0AHEWk6uI/AWxbgsn7rVHWc0Z3vvBMttOFUBThOgtIGv
rMAZAsiWY8vzIItgliGzSQ0JglFAa0BWiwgEkKMBX5QQAmSFAHLQgwA6nxRAlANgFiADkBjM5yAamxpiAFFRcOvZfqxmuRru
Z9h9voPB1bCCGLuwAqKzoZYM7qyHDVx7spOybAgCoPwLK+NBBhILiLUcBIhqEyKXCcQAYgogGCDKASAAcwQxgFDphwyIdgDM
EcQ4gNJm2sgCAPBQw4JAk+1hAAAAAElFTkSuQmCCUEsDBBQAAAAIACJ2g13YvlIAVQAAAHEAAABCAAAAYXNzZXRzL21pbmVj
cmFmdC9tb2RlbHMvaXRlbS9hdXJhX3NwbGFzaF9wb3Rpb25fdHVydGxlX21hc3Rlci5qc29ubcvLCYAwEAXAVsKeBT2nmbDo
UwP5sXkBRezdBpz7PNLUUCjeSY4Fq+lOH4k8HygwJTaZnBAXh6GLd48kvWHLT9FhGnpL2s/QKmMtgcOYELJ2wuR9P1BLAwQU
AAAACAAidoNdmM0/JZ8BAACaAQAAOwAAAGFzc2V0cy9taW5lY3JhZnQvdGV4dHVyZXMvaXRlbS9hdXJhX3NwbGFzaF9wb3Rp
b25fd2F0ZXIucG5nAZoBZf6JUE5HDQoaCgAAAA1JSERSAAAAIAAAACAIBgAAAHN6evQAAAFhSURBVHhe7ZZBasJQEIaf4la6
UQSzsDdoBE9Q8Ao9gmA9Tyl4hC66FgRPIJi1K7tQLAoidSWFlAmMPNPk5Z+JkoX+EJSXZP5v5jnjKxmhmjU/XPaqiW95wx+z
2gYlSciy5OFrqHCAiiarj+PluC8XSak7gKhlohacPDiL7T3vRa1Y+BaIRVVYHcKQPu2L16QBc1WApp508sWlBlhuZtJkE6UG
8OrtYgFIT6/rkK48JKIK0I9uupiZzmPb1F9GJ1/6Tmt0j56RAMEAaeYsLQQEkGWeByITADXXQjgBEPPgrfFvyyXbkQpgm2t6
HoXI3AKXOPukKqBSA8RNtRAqADbzB99niWogIIC4EYsM0+6hgg6lu/nnWbxW15ivcT9as7Nudd9R35OcJyK7Eyp+TxT8NxhG
o5lGtOsv27kF9CLPeAqICjUnQWdCuxKIkMxZEACJIRBlld0WDMAQCEDeY9pt6Q+k5rpUky+t1wAAAABJRU5ErkJgglBLAwQU
AAAACAAidoNdNcbUd1IAAABpAAAAOgAAAGFzc2V0cy9taW5lY3JhZnQvbW9kZWxzL2l0ZW0vYXVyYV9zcGxhc2hfcG90aW9u
X3dhdGVyLmpzb25ty0EKgCAQBdCryKyDWnsZGepXgo4yjlRId+8Cvf0bVFkhRt5RjoJVeTcfDXk+IFA2bDQ5MtzWFY28G5T4
gS4/hbtyaDVxO0MtFouEiw1K7/sBUEsDBBQAAAAIACJ2g13x7AdrxAEAAIoNAAApAAAAYXNzZXRzL21pbmVjcmFmdC9pdGVt
cy9zcGxhc2hfcG90aW9uLmpzb261l01ugzAQRq+CvE7VRumizVWqyJqQAawaG9mTRlHE3SsIP3Fp8aiSd4n8mPke2NjcRG1P
qMU+uwm6Nij2maiVwdxBQXuPGnMSm0w0zjbo6BqO57ZurEHTI/OfgGksKWtkbg2hId+T4NGLffZxE5cKzf3XnQuvrRC0MqVo
N9nvgCdnTSkn7rDJVoXuYw/Qw5girJ/h7ED6RoOv5JB8Kt6nWA/syaEpqfo7se7yxrFBbAZTmM3VOWoXVZBB72NucW6Um8kk
dnN5hl6hHEqHXnkCk2NEckGnEFg0YWgYVVYkv5TvRtYdQjSFQNiBkV6ZDj4qregaSR+iKdKHHRjpHZZo0AHF7z0PHdZJCKdQ
DTswVBurfFQyBg16I5ZCbKzNULoAoZNHh0DV6p7Tuy3oFOkXTRgaGqGJx49Sw7OZuBR6U3HO7qPtRRag148D9w0oQJPsLEEH
RvoKXM06x4xcknPMWJyzGBA+GXv9jCWZ/lN15gThnE6i2Hg4mcBUM4itRmdHGmUNntBF/JjsIPmDTmH6owX3RZzwhSravna3
fo+Qf/63fFC5A0l1nze91rLcjJ2wgLPuPpKetruXt932/bU9tG37DVBLAwQUAAAACAAidoNdOM5SbNMBAADOAQAAQAAAAGFz
c2V0cy9taW5lY3JhZnQvdGV4dHVyZXMvaXRlbS9hdXJhX2xpbmdlcmluZ19wb3Rpb25faGVhbGluZy5wbmcBzgEx/olQTkcN
ChoKAAAADUlIRFIAAAAgAAAAIAgGAAAAc3p69AAAAZVJREFUeF7tlr9KA0EQxlexEQI2CYJBiJ2lEUttrG18Ax/Axnewt/EB
fAJtrNPYivENFCRBiY1w/ckX+WRub3Zvdi9gYX5w5Ni7nfnmz87Fuf/OSk4Ctrp7pbZv+vmcbC95A5xfnW2oui9uvpJFrOZk
YJEsBST1AOo/Gen1J/3jtD748xIkgyxMi7LEr7y4lmqwVQZw7nPOviRbwGQ2Tg1WJVtAvzdciIC1NlbeB4fzmu8XRbaZSgZC
M57g+ePr2B0Mhu6p0/ldxz3W8MxiQ+0BbLy7/jGgGQk5J00iaJc+uK8yiCgCnJ5Xa6xFroFy8F0JHNOuPDm1SShFkO0TV0t7
DIp4u6++haD8Y2s6BX7NwebLw/zy7wHLYaEmAApl+nHvn3k6pnMi1yHCt6MNLTUDvoi2aKkn0RKg9hofO0fm9ZANk4AYvoiQ
qCZMTdgUca5zYBrFt8UsHEhvNxLkelMCwhlAI3K8XhoM+WAPB5LW/aYeyBVhdQ5M/wnld8CCJXJiEgAowgJKF0u7xCyAIiwC
rM6XgG+L19Gs5CujYgAAAABJRU5ErkJgglBLAwQUAAAACAAidoNdCvNpO1QAAABuAAAAPwAAAGFzc2V0cy9taW5lY3JhZnQv
bW9kZWxzL2l0ZW0vYXVyYV9saW5nZXJpbmdfcG90aW9uX2hlYWxpbmcuanNvbm3LMQqAMAwF0KuUzILOvUwJ+q0BTUtMQSne
XdxdH7xOlQ3qFAMdopiNV4/iOMYMhbFjoSGQ4/JmOCmGTjvfsOmncDNOu2iGieZUi0vRtIE/o+d5AVBLAwQUAAAACAAidoNd
wqChP/MBAADuAQAAQQAAAGFzc2V0cy9taW5lY3JhZnQvdGV4dHVyZXMvaXRlbS9hdXJhX2xpbmdlcmluZ19wb3Rpb25fc3Ry
ZW5ndGgucG5nAe4BEf6JUE5HDQoaCgAAAA1JSERSAAAAIAAAACAIBgAAAHN6evQAAAG1SURBVHhe7ZaxSgNBEIZXEdJFCJfG
EPURDPgE1iL4BNoKNrZ5AFubgG18AkGsrVMI8RGUkDQJgqJFqpP/ZI7Zvbm92b2AhfngyGVzO/PvP7uTM+a/sxFjwE5ykErz
ZouX4HjBE5D85nxb1H01/AgWsRnjwCpZCwjaA6j/9EmuP9E5CtsHf16CYODC7CtN8ckvGgsNWMsBnPuYs8+JFjCdj0MXKxIt
oNPurUTAVp0ow2Q3q3m/RhDLgbIeT+D359exOdzvmWvzno/jHmP4TRND3AOYeD/4DSAFKUtOVImguJSD5lmNiESA00u7xtLK
JfqmlT/LQWKKy09OoRNyEUT32BRs90EiJo/2U1iUe2xVp8CtucTZ/C27AJVDQ0EAFHL7cV915ikxByLcOFLTEh1wRbjwhPz+
rr0nLlqynvCWALWXQCJuOShLXhZDJcAHT1iWXINqE0oJ4ACNS3tAi6oVj5bfVrzbz4W5aCbZ2KiZZN/dZzIarUod3jci3v1O
lpPKYJyHRjdvSNLuV+0BTKQej4BatMmB6p2QO6GB2rZv5YRKACARGuCaJrnaAaLqr5bQJl8DfgAK7+AUpQy+4QAAAABJRU5E
rkJgglBLAwQUAAAACAAidoNd5/1AhVQAAABvAAAAQAAAAGFzc2V0cy9taW5lY3JhZnQvbW9kZWxzL2l0ZW0vYXVyYV9saW5n
ZXJpbmdfcG90aW9uX3N0cmVuZ3RoLmpzb25ty0EKgDAMBMCvlJwFPfczJehaAzVKXEER/+4HnPs8smvAKTnJao4xdGY2Yu0r
HKHEJF0S4uIZOCSnR5reiOGn6BlamnlFmNeyb7TNy8GAVy7yvh9QSwMEFAAAAAgAInaDXbJwX5vtAQAA6AEAAEIAAABhc3Nl
dHMvbWluZWNyYWZ0L3RleHR1cmVzL2l0ZW0vYXVyYV9saW5nZXJpbmdfcG90aW9uX3N3aWZ0bmVzcy5wbmcB6AEX/olQTkcN
ChoKAAAADUlIRFIAAAAgAAAAIAgGAAAAc3p69AAAAa9JREFUeF7tlqFPw0AUxo8FhZkZhgWCwdMEAY5gMJh5BMlsDY4/ATcz
uwSBJMEgwAAOQ1I8hkA2wwRLCLbka/Ka1+u767vSZIL9kqZZr/fed9+7e50x/52lOgasdbZTad5k+hIcL3gCkg9O2qLu04tZ
sIhWHQeaZCEgaA+g/uN7uf5E9yBsH8y9BMHAhcl3muLOL3oWGvBPDuDc1zn7nNoCxp9J6GJFagvorkbzFQB2b79SXI0oAa4e
T/ANSMnpzsd8guwceQkwcD1MsrskBM+e3xKzsxmZjcvHUg48wxjecc3nOShAoRHRC6AXF2vsS855P97P3+VgcRSXn5xSJ+Qi
iPUj41y5BIn4uCmOYlH2sVWdAtv2p8N2drmgcmgQvwV2KXDm9+5mhXiSAPsdOOGynliWVMKmXhxlm9KFncyHZL1XAK+9icuh
ffbbwrB/pBgqAU2svgqxBDYuu20nQsoS5MD04aqg6fW8n//eOhtVLdKL9x8R734rfWEzePgZDfOG5Ptke/sAJlJ7RUAt2uRA
9Z+QO6GB2rZv5YRKACARGuCaJrnaAaLqc01oky8AvzZE7ToXjwmIAAAAAElFTkSuQmCCUEsDBBQAAAAIACJ2g10m63QOVQAA
AHAAAABBAAAAYXNzZXRzL21pbmVjcmFmdC9tb2RlbHMvaXRlbS9hdXJhX2xpbmdlcmluZ19wb3Rpb25fc3dpZnRuZXNzLmpz
b25ty8EJgDAMBdBVSs6CnrtMCfotgTaVNKIi3d0FfPf30sEGdYqBqihW492jOOqcoTB2bDQFctx+GjrF8FLhB7b8FD6NUxHN
MNGcjubSNPVLdlf0TmN8UEsDBBQAAAAIACJ2g1206Xql6gEAAOUBAABIAAAAYXNzZXRzL21pbmVjcmFmdC90ZXh0dXJlcy9p
dGVtL2F1cmFfbGluZ2VyaW5nX3BvdGlvbl9maXJlX3Jlc2lzdGFuY2UucG5nAeUBGv6JUE5HDQoaCgAAAA1JSERSAAAAIAAA
ACAIBgAAAHN6evQAAAGsSURBVHhe7ZY/SwNBEMVXsUsRBW0MQioLKwN+AsHOxjaVYGtjoaVFyljY2ApWVoKNneAnEM7Kwiog
SaOgAW1sTp7wwtzd7N7sJZDC/OC4sH9m3s7MTs65/85clQCsLm+m2r7B+1O0vegNcH6+X1d1H10No0XMV4nAJJkJiKoB5L//
oOefNLbj6mDqKYgGURh8pSne8uFYrMGxIoB7X+XuSyoL6L8lsYdVqSygsdKargDw2V1M8UxECfD1eCILkM75lnMhQXkfoxRg
4vYi+XtrQjD22EvcVrPlnk96BR8YwxzW+PZLHzSQaURcAPYOszkOOZdsdJujtRIcjnblzSl0QimCrO0678k1KOL1LjuLQ+Wv
rekW+MIO6scf3nRYKAiAQhl+/Pbdec05QU3k7WhNS41AXkQZFOITpIWeBFOA3GtojnzOfTZMAkLQ4fBsKbiuDFMR+pxwfBwR
C2UKwU3yk13WrrmD6+9C2C/bNYu5DMEvItn9OjsvUcZP79dHDUmrflMNYCPbKwxasToHpm9CGQkLbNuhkxOTAEARFhA1i3Nz
BEjZ3zWxOp8BfgFuTeeT+GJcYQAAAABJRU5ErkJgglBLAwQUAAAACAAidoNdaoFQyVgAAAB2AAAARwAAAGFzc2V0cy9taW5l
Y3JhZnQvbW9kZWxzL2l0ZW0vYXVyYV9saW5nZXJpbmdfcG90aW9uX2ZpcmVfcmVzaXN0YW5jZS5qc29ubctBCoAwDATAr5Sc
BT33MyXoWgI2yjaCIv7dDzj3eeRQwkNykmaOmbpGtkAbKxzUwCJDksAVJ9Elp0c2vcHpp+hJLZt5Bc1rOfaw3ctqRCG69VCf
Ie/7AVBLAwQUAAAACAAidoNdZK7cTdoBAADVAQAARQAAAGFzc2V0cy9taW5lY3JhZnQvdGV4dHVyZXMvaXRlbS9hdXJhX2xp
bmdlcmluZ19wb3Rpb25fbmlnaHRfdmlzaW9uLnBuZwHVASr+iVBORw0KGgoAAAANSUhEUgAAACAAAAAgCAYAAABzenr0AAAB
nElEQVR4Xu2Wv0oDQRDGV2NlYxNBDIJI7A2I6a1tfANLCxufxMYipU+gTSoLawNC7AURJGnUIii2Jx/yHbt7s5eZjZDC/GDJ
Zu925tv5s4lz/52lnABsNvcKad/4/dFsz7wBzi9O1kTd51cTs4jlnAj8JQsBphpA/kd3cv5J69BWB3NPgRlEYfxVFPj0B9es
BmeKAPo+p/d9sgWM3obWw4pkC2itd+YrALQP7guMWZQEEUjd8QTPH16Gbn+741Z3euU65ljDM40NsQaw8eby14BkJOWcTBNB
u/TBfcFFRBHg+CzMsXRyie/n0/JdHzimXb9zKjehL4JsHblK2OugiNd++BYOFbetqgvinE+D6dBQEQCFfvgxT/X806BbjhiI
iO1Il5YYgViEBJzvdgflwPcUUuhJbQqQ+zrngI4hRhKRsqESkMJ3hjmFcG5hRfOyZDg+cY5zoBLw+XEr6txoy+ukoThdsgZQ
iLxeG5NrhakQ7OHlJVW/qgZyRWidA9V/Qv93QIPm5EQlAFCEBqSuLuw+agEUoRGgdb4A/AB4Z+G3tdWwHAAAAABJRU5ErkJg
glBLAwQUAAAACAAidoNdlMMJYlcAAABzAAAARAAAAGFzc2V0cy9taW5lY3JhZnQvbW9kZWxzL2l0ZW0vYXVyYV9saW5nZXJp
bmdfcG90aW9uX25pZ2h0X3Zpc2lvbi5qc29ubcvBCYAwDAXQVUrOgp67TAn6rYGaSpqKIu7uAr77e+hggzrFQLsoZuPVozj2
MUNh7FhoCOS4vBsaxfBQ4Rs2/RTuxqmIZphoTkd1qZpU8ubplCZV6X0/UEsDBBQAAAAIACJ2g12GrHBp3QEAANgBAABFAAAA
YXNzZXRzL21pbmVjcmFmdC90ZXh0dXJlcy9pdGVtL2F1cmFfbGluZ2VyaW5nX3BvdGlvbl9pbnZpc2liaWxpdHkucG5nAdgB
J/6JUE5HDQoaCgAAAA1JSERSAAAAIAAAACAIBgAAAHN6evQAAAGfSURBVHhe7Za/SgNBEMZPsbfRxiD4CAZ8gaRVEHuLPEAa
zQMYe6OFeQDfQAVtI1gHzkcQJGm0EexPPvRb5vbm9mYvwRTmB0fu3858+83u5JLkv7NSx4Ctjd1MGzf9eImOFz0Aya8666ru
k5vPaBGrdRyYJ0sBUWsA9Z+M9PqTRjtuHSy8BNHAhelXluFXHrwXG3AmB7Dv6+x9SW0Bk/c0drIqtQU0NpuLFQAuru8yHLMo
yTlQ1uMJno9f02Rvp5mcnvXdfZzjHp5ZYqhrAANvhz8BtCBlyUmVCMZlDo7LNSKKAEfdfI21mWtcnvfduxIkZly5cwqdUIog
2wdJwfYQFPH2kH8Lk/K37Vow0i9+zUmve+jOB8P7Qjk46xCFbQiF0n6ca3teJgf+NdaEH0drWmof8EX4IJmcMcC1L4Jo1pNg
I0Lty6hyQK6fqBL8NUEHiG/3PDEJSMfPuQMcd3rqr3zXQvCLSHa/1n7bEs/x9DhyDUlb/aZFiIHs8QhoxZocmL4JpRMW2LZD
MycmAYAiLMA1S3KzA6Tqr5ZYky8B3zKo6IDgrDwtAAAAAElFTkSuQmCCUEsDBBQAAAAIACJ2g11thGOYWQAAAHMAAABEAAAA
YXNzZXRzL21pbmVjcmFmdC9tb2RlbHMvaXRlbS9hdXJhX2xpbmdlcmluZ19wb3Rpb25faW52aXNpYmlsaXR5Lmpzb25ty0EK
gzAQBdCrhFkLdZ3LhLH+hg9xlMmkVMS79wK+/bvkUIeF5CQbDW/XT2QGtleFwTWwypQk8Ivh6JLTJU1P+PxQdLiWRqtwWi3H
Htyt0L7sXNgYp9z3H1BLAwQUAAAACAAidoNd/KUwb+EBAADcAQAARQAAAGFzc2V0cy9taW5lY3JhZnQvdGV4dHVyZXMvaXRl
bS9hdXJhX2xpbmdlcmluZ19wb3Rpb25fcmVnZW5lcmF0aW9uLnBuZwHcASP+iVBORw0KGgoAAAANSUhEUgAAACAAAAAgCAYA
AABzenr0AAABo0lEQVR4Xu2Wv0oDQRDGT7G30cYg5hG8YBcrwU5Q38AHsLFPmd7GB/AJtImVIAimE89HUDRB0UawP/mC3zl3
N7c3uzlIYX5wXNg/M9/OzE4uiv47CyEBWFvZTLV9489Hb3veG+D89GhZ1X1y/uUtYjEkAk0yF+BVA8j/6EbPP2nt+NXBzFPg
DaIw/k5TvOXDMV+DU0UA9z7k7kuCBYw+Et/DqgQLaK3GsxUA3vYHKZ5GlICqHk9kAdI533LOJajoI0sBJi7PkslbE4Kx+6ck
2mrH0UO3X/KBMcxhTdV+6YMGco2IC8DhcT7HLueSzrCXrZXgcLQrb06pE0oRZH0vqjy5BkW8DPKzOFTx2i5ZCqgq7NvDv1Tc
dXuZKaSj046zU7soXUMolOHH75A7DxFFO1rTUiPwK2JSlBry5IRjMhJECz1xNiLkflrqbAR3wqYwFeH7wVXOH8NcVYQ+mARc
vN7W2rSs0XB+Ecnu19vYrRUh6T9fZw1Jq35TEWIj2ysMWrE6B6ZvQhkJC2zbrpMTkwBAERYQNYtzcwRI3d81sTqfA34Auozo
Va1+I3EAAAAASUVORK5CYIJQSwMEFAAAAAgAInaDXXWf4q9VAAAAcwAAAEQAAABhc3NldHMvbWluZWNyYWZ0L21vZGVscy9p
dGVtL2F1cmFfbGluZ2VyaW5nX3BvdGlvbl9yZWdlbmVyYXRpb24uanNvbm3MwQmAMAwF0FVKzoKeu0wJ+i0Bm5aYglLc3YtH
B3hvUGODOsVARRSr8e5RHGXOUBg7NpoCOS7vhpNiGHTwDVt+CHfjdIhmmGhOrbpUTYavkqr0PC9QSwMEFAAAAAgAInaDXSiM
xHTjAQAA3gEAAD8AAABhc3NldHMvbWluZWNyYWZ0L3RleHR1cmVzL2l0ZW0vYXVyYV9saW5nZXJpbmdfcG90aW9uX3BvaXNv
bi5wbmcB3gEh/olQTkcNChoKAAAADUlIRFIAAAAgAAAAIAgGAAAAc3p69AAAAaVJREFUeF7tlr9KA0EQxlextzA2xoiPYDBP
YC2Kb2Bjl8Y2D2BrY6WNb6CCtQ8QDuIjCDFBMI0gtpHv5At7e7PrzCZgYX4Q7ti7nfnmz87Fuf/OSk4Cthp7U2nfePJstmfe
AOeXp+ui7vPbD7OI1ZwMLJKlAFMPoP6jJ7n+pHlg64M/L4EZZGH8OZ3i6v+4ZjU4VwZw7nPOvk+2gNH7wBqsSLaA5mZ7IQLW
5rFydL1d1rzo5VupZCA24wmeFy8D19ltu87FZLaOe6zhmcaG2APYeHf1Y0AyEnNOfhNBu/TBfZVBRBHgpFutsRS5RNFrzN71
gWPa9U9ObRL6Ikjr0NXSnoIiho/VtxBUeGxVTRjWHDycDWsajm9a5RrLwahT1I4hFPrpx3145iXnoSiICO1IQ0ucA6EICUTL
iP17CSn1JFkC1N515QT6WYhlBKRsgKxJyMhDYuumHoilO7We41hVAvLa/6r53+9vlGvh1Uq0BGhEjte3+x2r3XIPh5fU/STZ
A7kitM6B6j+h/x3QoImcqAQAitCA0qXS7qMWQBEaAVrnS8A3ejzfjnrn6xcAAAAASUVORK5CYIJQSwMEFAAAAAgAInaDXeNL
PItUAAAAbQAAAD4AAABhc3NldHMvbWluZWNyYWZ0L21vZGVscy9pdGVtL2F1cmFfbGluZ2VyaW5nX3BvdGlvbl9wb2lzb24u
anNvbm3LwQmAMAwF0FVKzoKeu0wJ+i2BNi1pBEW6uwv47u+lzgZ1ioGqKHbj06M46pqhMHYctARy3H4ZBsXwUuEHtv0UvoxT
Ec0w0Zx6c2maepPRlOb8AFBLAwQUAAAACAAidoNd/Cf4E/oBAAD1AQAASAAAAGFzc2V0cy9taW5lY3JhZnQvdGV4dHVyZXMv
aXRlbS9hdXJhX2xpbmdlcmluZ19wb3Rpb25fd2F0ZXJfYnJlYXRoaW5nLnBuZwH1AQr+iVBORw0KGgoAAAANSUhEUgAAACAA
AAAgCAYAAABzenr0AAABvElEQVR4Xu2WsUoDQRCG12CRziLaGAM+ggF9ARsbG/sUgmCVRmx8BAvFJpUoWNjb2NjYB4XzEYSQ
NGohiFh58p+ZZHZvbm92E7AwHxy37N3O/DuzM3fG/HfmYgKwvLiWSusGr0/B9oIXwPnZ7oKo++DqPVhEJSYC02QmIOgMIP/9
ezn/RH0z7Bz8eQqCQRQGH2mKO79oLtTgRBFA3cfUPidaQP8lCd2sSLSA+lJzKgLmJ7GycnKR5fz7uBNtxopAUY8n8PzxOTHr
q01TOWqP5jHGHJ5pbIhnAAtvOr8GJCNFzokyEWSXfNA6qxGRCLDTtnMs7VwC6aB3OXBMdnnl5DohF0E0tk0u7D5IRO/Wfgub
cstWVQVuzl16h3vZ5aZDQ04AFPLwY+yreThunF5mlyvCtSM1LbEMhyKyA1MGd4yxhBR6wtsHkHszrjYL2i3tvgifDaA6A1LO
pbDHoBJQFFoOz38Iqlb8mXQtm7VW17xdn2dztdb+8G6/A6oKJd4/It79vrY2FObGVO8eRg1JOv2ENwVYSD0eBrVonQPVPyGP
hAZqxb6dEyoBgERoQNQ0ztURIMo+tYTW+QzwA6jW42kMykNgAAAAAElFTkSuQmCCUEsDBBQAAAAIACJ2g12Gq/TEWwAAAHYA
AABHAAAAYXNzZXRzL21pbmVjcmFmdC9tb2RlbHMvaXRlbS9hdXJhX2xpbmdlcmluZ19wb3Rpb25fd2F0ZXJfYnJlYXRoaW5n
Lmpzb25ty0EOgkAQBMCvbOZsIuf9zGbUdp0EBtI2QUL4Ox+w7nXY4kTKarEpEk/6WzWE6d6RoAsvuxUTflqJr9Vy2Og7OPwp
vtLbGNnByN6WWTFn21xgexCuT2S387wAUEsDBBQAAAAIACJ2g12EmkEX3wEAANoBAABAAAAAYXNzZXRzL21pbmVjcmFmdC90
ZXh0dXJlcy9pdGVtL2F1cmFfbGluZ2VyaW5nX3BvdGlvbl9sZWFwaW5nLnBuZwHaASX+iVBORw0KGgoAAAANSUhEUgAAACAA
AAAgCAYAAABzenr0AAABoUlEQVR4Xu2WMUsDQRCFV7ESxCY2BkEsTZOApYJY29hq4w+wsfBXpLDxB9hY22grgq0QC7WUgCRN
bESxPXmRF2fvZu9mNwEL80HIsXf75u3M7tw599+ZSUnAcq2ZafP6bw/RetETEPz0cFH1fXz+Hm1iNiUDk2RqIGoPoP69G73+
pL4Ttw/+vATRIAv9zyzDv/xxLFZwrAzg3KecfUmygd6gE7tYlWQD9aXWRAzMjaOy+bg/rPnL9nOyjJeBUI8nuH/f7biN1ZZb
u10fjeMaY7hn0VD3ACZenv0IaCKh4KTKBHUZg/O8RkQTYO/Ir7G2cg2Ug89KEJi68uQUOqE0QVZ2XSHtZdDE65X/FBaVP7am
U5CvueSucVHwwnJYKBiAQ5l+XIfOPIOHTOR1tKalZiBvQiMfVDNBtNST0hKg9pbgRDMR0iBJjWjr6WA4XwbkWCymTZgqbsGU
gcF1V9dq/A4Hn6mg9ItIdr+Fk/kqLY+P9teoIWm737QJMZE9HoJWrMGB6ZtQZsICW3HZyonJAKAJC8iaJbg5A6TqVUuswaeA
b8n11Vw8uXZqAAAAAElFTkSuQmCCUEsDBBQAAAAIACJ2g13KpfySVAAAAG4AAAA/AAAAYXNzZXRzL21pbmVjcmFmdC9tb2Rl
bHMvaXRlbS9hdXJhX2xpbmdlcmluZ19wb3Rpb25fbGVhcGluZy5qc29ubcvBCYAwDAXQVUrOgp67TAn6LYE2LTEFpbi7C/ju
b1JngzrFQFUUu/HpURx1zVAYOw5aAjluH4aLYphU+IFtP4WHcSqiGSaaU28uTVMBd9FM7/sBUEsDBBQAAAAIACJ2g13+NO4g
3gEAANkBAABFAAAAYXNzZXRzL21pbmVjcmFmdC90ZXh0dXJlcy9pdGVtL2F1cmFfbGluZ2VyaW5nX3BvdGlvbl9zbG93X2Zh
bGxpbmcucG5nAdkBJv6JUE5HDQoaCgAAAA1JSERSAAAAIAAAACAIBgAAAHN6evQAAAGgSURBVHhe7Za/TgJBEMZXQ0+jDcSE
R4DEwpoWGt7AksIQ9UHUEAtKeAKao7ChRmNylNqZGGi0MbE/85HMZe5udpndI6GQX3I5sn9mvpnZHc6Y/85RSAJqJ81E2rf+
Xnrb894A5/eXVVH3zfjHW8RxSAZ2yUGA1xlA/Vdzuf5Eve13DvZeAm+QhfVvkuDNHxrzNVgqA7j3IXefEyxg9RX7BisSLKB+
2tqvAPD2PE7w7EQJsPV4gh9Ack5vPucSlPeRlgAT08d485aEYOz1IzbnjZaZz64LPjCGOayx7ec+yECmEdEC0LvK1tjlnNPu
PKRrOQiO7PKbU+iEXARx1jXWyCVIxGeUnUVQ+WurugW2tHO6ndHmAVQODQUBUMjTj9+uO88dcyAib0dqWmIG8iJsUMRENOuL
S6XUE84SoPZlnbtsANUZ2IYtcg0VzaL3l4m4rIxjQiUgelpkBIyGS9MfNAvjITi/iHj3ux1ceNm/Gy7ShiSdftUhxEZqrzCo
RescqL4JeSY0UNt2RU6oBAASoQFZ0zhXZ4DY9ndNaJ0fAH/ZKOvqmdJo7gAAAABJRU5ErkJgglBLAwQUAAAACAAidoNd+uut
GlcAAABzAAAARAAAAGFzc2V0cy9taW5lY3JhZnQvbW9kZWxzL2l0ZW0vYXVyYV9saW5nZXJpbmdfcG90aW9uX3Nsb3dfZmFs
bGluZy5qc29ubcsxCoAwDAXQq5TMgs69TAn6LYGaSpqiIt5d3J0f76adDeoUA22imI1Xj+LYxgyFsWOhIZDj9G5oFMNNhS/Y
9FO4G6cimmGiOe3VpWpqpR5p5fIBPc8LUEsDBBQAAAAIACJ2g13eDHZg7gEAAOkBAABAAAAAYXNzZXRzL21pbmVjcmFmdC90
ZXh0dXJlcy9pdGVtL2F1cmFfbGluZ2VyaW5nX3BvdGlvbl9oYXJtaW5nLnBuZwHpARb+iVBORw0KGgoAAAANSUhEUgAAACAA
AAAgCAYAAABzenr0AAABsElEQVR4Xu2WT0rDQBTGRxFRKNSFSrUIeoMGPIFLdeMNPIAbT9KNB/AGburWEwjJDRSkUdSFhUJB
kMhXeOHN5GXyZlJwYX8Q2k4y733vz7zGmP/OSkwC9rcHhbQv/8yC7QVvgPPhZVfUfX07CRaxGpOBRbIUENQDqP/4Qa4/0T8J
64M/L0EwyEI+LQp88ovWQg22ygDOfczZ50QLGH+kocGKRAvo7yQLEbDWxsrpRm9e86yNEU7djCd4A8I5v/g9nx7XR1kC3Li7
SeefkhCsPT6n5vgwMYPpW8UH1nAPz9Tt5z7IgDWI6AFwcWXX2Oeck3V65bMcBEd2+cmpTEIugjg4N7WRS5CIl5F9F0G5x1Z1
Cty0389eRce0TuXQUBEAhTz9+O6e+bPNvYoIOMc6ARGuHWloiRlwRUhwEa5zFyn1hLcEqL0PEsEjd2myoeqBOijyup7QoBIg
RcjTLvWEFtUozn9mlr30+8sk61vWGn5L601434j49NudPDXZsnjvHpUDSep+VRNiI41XGNSidQ5U74Q8ExpobPsiJ1QCAInQ
gKxpnKszQDT9XRNa50vAL2L48SDtZ0UyAAAAAElFTkSuQmCCUEsDBBQAAAAIACJ2g116n8YyVAAAAG4AAAA/AAAAYXNzZXRz
L21pbmVjcmFmdC9tb2RlbHMvaXRlbS9hdXJhX2xpbmdlcmluZ19wb3Rpb25faGFybWluZy5qc29ubcvBCYAwDAXQVUrOgp67
TAn6jYE2lRhBEXd3Ad/9PbSzw4JyoqaG2XmNrIE2CgzOgYWGRIErTsdBOT1U+YZPP4VP51LVBK4mZe+h3crG3tSE3vcDUEsD
BBQAAAAIACJ2g11QqTds5QEAAOABAABBAAAAYXNzZXRzL21pbmVjcmFmdC90ZXh0dXJlcy9pdGVtL2F1cmFfbGluZ2VyaW5n
X3BvdGlvbl93ZWFrbmVzcy5wbmcB4AEf/olQTkcNChoKAAAADUlIRFIAAAAgAAAAIAgGAAAAc3p69AAAAadJREFUeF7tlr1K
A0EUhUex1kYbg6D4AglYWAhiahsLrRRin8YnsbFXsLOxsY4IFhZC8gIaUZJGG8V+5UTOMjtzd3JnNmBhPgi7zO7ce+b+ZY35
78ykBGB5sZ5J+4YfvWh70Rvg/LS1IOo+ufiMFjGbEoFJMhUQVQPI/6Aj55/UmnF18OcpiAZRGH5nGa72j2uxBitFAH2f0vs2
yQIG793Yw4okC6gtNSYiYK6KlcP91ijnndtesplCBMpmPMHzx5eu2VhtmOZOPV/HPdbwTGNDrAFsvD77NSAZKXNOxomgXfrg
vsIgogiw1y7mWDq5BNLBd23gmHbtzvEmoS2CrOwaL+whKOLtpvgWDuW2raoI3ZyTy6vz/P7o4NhLB08dwmtDKLTDj/uUnkdN
uHakoSXOAVdEVaTQk2AKkHvT9t3boXfTYacClNkgSZPQdULK1qNqQEIy7K6lOAeqLui/PovCtja3zf3D3eiaSvCLyJ5+a+vz
UT76T1/5QJKqX1UD2MgZD4NatM6B6pvQjoQGjuLQyYlKAKAIDYiaxrk6AmTcXy3ROp8CfgCqKtPl9av67AAAAABJRU5ErkJg
glBLAwQUAAAACAAidoNdsKXCBVUAAABvAAAAQAAAAGFzc2V0cy9taW5lY3JhZnQvbW9kZWxzL2l0ZW0vYXVyYV9saW5nZXJp
bmdfcG90aW9uX3dlYWtuZXNzLmpzb25ty8EJgDAMBdBVSs6CnrtMCfotwRpLmqIi7u4Cvvt7qLJBnWKgXRSz8epRHPuYoTB2
LDQEclzeDY1ieKjwDZt+CnfjVEQzTDSnergcmk7wpmiN3vcDUEsDBBQAAAAIACJ2g129RuQg4AEAANsBAABBAAAAYXNzZXRz
L21pbmVjcmFmdC90ZXh0dXJlcy9pdGVtL2F1cmFfbGluZ2VyaW5nX3BvdGlvbl9zbG93bmVzcy5wbmcB2wEk/olQTkcNChoK
AAAADUlIRFIAAAAgAAAAIAgGAAAAc3p69AAAAaJJREFUeF7tlr9KA0EQxlext9EmQfARDFgIdnaCjYVWKXwAC4OvoaTJA1ik
skljbWcXiI1gKYak0UawP/mUL87uzV5m9wIW5gdHjrvbmW/n38a5/85KTgAaGzuFtm76/phsL3kBnHfP1lXdnZuPZBGrORFY
JEsBSTWA/E/u9fyT5kFaHfx5CpJBFKafRYFfefFZqsFaEUDf5/S+JFvA5G2UulmVbAHNzdZCBKzVsXJycfWd84d+P9uMF4HY
jCd4P3wZud3tlttvt2fPcY9neGexodYAFg56PwY0IzHnZJ4I2qUPrvMGEUWA43M/x9rONZAOfiuBY9qVnVOahFIE2TpypbBX
QRHjO/8rbCpsW1MRhjkHt93LmfXTzrXniengrqsotSEUyvDjPux5OIdTXlKMrInQjja01DkQiogROtaEaHlXu0ADua8CEYg5
lfVThakG5okIayIFk4CwyOo4DDEJeH32D569w98pWJfoYYRC5HgdD5+S/WANB5JW/SQqAOSKsDoHpv+E8hywYNk5MQkAFGEB
qasKu8QsgCIsAqzOl4AvzcHeOsUnVs8AAAAASUVORK5CYIJQSwMEFAAAAAgAInaDXQ4C2KpVAAAAbwAAAEAAAABhc3NldHMv
bWluZWNyYWZ0L21vZGVscy9pdGVtL2F1cmFfbGluZ2VyaW5nX3BvdGlvbl9zbG93bmVzcy5qc29ubcvBCYAwDAXQVUrOgp67
TAn6LYE2LWlERdzdBXz391BngzrFQFUUq/HuURx1zlAYOzaaAjkuPwyDYnio8A1bfgofxqmIZphoTr25NE2jtFMxBr3vB1BL
AwQUAAAACAAidoNdDEoDm+wBAADnAQAARgAAAGFzc2V0cy9taW5lY3JhZnQvdGV4dHVyZXMvaXRlbS9hdXJhX2xpbmdlcmlu
Z19wb3Rpb25fdHVydGxlX21hc3Rlci5wbmcB5wEY/olQTkcNChoKAAAADUlIRFIAAAAgAAAAIAgGAAAAc3p69AAAAa5JREFU
eF7tlrFKxEAQhlext9HGU7C2MiA+gHAIaqFvYK3X2N0jXGejvW+ghYKH4PUixMrCStBLo41gH/nx/jBJJnuziXCF90HIssnO
/DuzM4lz/52ZOgFYWlhPtXXJ51OwveAFcH56OK/qPrn4ChYxWycCf8lUQNAZQP6H93r+SWsr7BxMPAXBIArJd5riLi/OhRps
FAHUfZ3al9QWMPyIQzerUltAazGarABwtHOb4mqiJBeBqh5P8PzxNXYbq5Hb3+xl8xhjDs8sNtQzgIWXZ78GNCNVzsk4EbRL
H1yXa0QUAQ46+RxrO9e4euhm70rgmHZl5ZQ6oRRBVvZcKew+KOLtOv8WNlUs2zmvpRHFnJ/fbFcuO97tZ+ngrn2UyhAKZfgx
1moejnABOZZnomhHa1pqHyiKaIoWeuJNAXLvOrp7mQZfSnw2QK1OKEPPFMh7CCYBdCjBHHeOu/aOBVMVvCQD1VY7Gri7uOfa
UdfiS8X7RyS739pydelpPL/3s4aknX7iTQEWssfDoBWrc2D6J5SRsMC27ds5MQkAFGEBUbM4N0eAjPvUEqvzKeAHV3Tifohf
3BUAAAAASUVORK5CYIJQSwMEFAAAAAgAInaDXZficLVYAAAAdAAAAEUAAABhc3NldHMvbWluZWNyYWZ0L21vZGVscy9pdGVt
L2F1cmFfbGluZ2VyaW5nX3BvdGlvbl90dXJ0bGVfbWFzdGVyLmpzb25ty0EKAjEQBMCvhDkLes5nwqBtGEhml94OKMv+3Q9Y
9zptdyJltdiMxJP+Vg1h3jsSdOFlt2LCR4s4rJbThn/Bx5/ii95GZAcje9s3xZZNixpo0w+Bdl0/UEsDBBQAAAAIACJ2g13/
KE0R5gEAAOEBAAA+AAAAYXNzZXRzL21pbmVjcmFmdC90ZXh0dXJlcy9pdGVtL2F1cmFfbGluZ2VyaW5nX3BvdGlvbl93YXRl
ci5wbmcB4QEe/olQTkcNChoKAAAADUlIRFIAAAAgAAAAIAgGAAAAc3p69AAAAahJREFUeF7tlr9KA0EQxldJb2MQDBLfwAv4
BELAwsbG2krwT+OT2CiClbWFNhaC4BMISW2lSIISQQRL4eRTvmNub+5udiOkMD84cuyfmW9nZifn3H9nJiYAi/NJqu0bvvWD
7QVvgPOj7TlV9+H5R7CI2ZgI/CVTAUE1gPwP7vT8k9ZaWB1MPAXBIArDzzTFr3w4FmpwrAjg3sfcfUm0gMGoF3pYlWgBrWZn
sgLAyt5LimccJbkIlPV4gvn7x55bXe645tZNNo53jGHOYkOtAWy8Ov41oBkpc07qRNAufXBfrhFRBNg8yOdYO7nG6GI9WyuB
Y9qVN6fQCaUIsrThCmGvgiKer/OrcCj/2ppugZ9zSf9koaCF6bBQEACFMvx4j7nzEOHb0ZqWGgFfRBk8vRYFiRZ6UpkC5L7O
OSkTUWUDmGrAh86S/dfaeqjDJMB3JE9dNmelYVn4/nCZW9buOvd0u/szJkPf7p5azOWo/CKS3a+R7AQZ/+qfZQ1Jq35TEWIj
ezwMWrE6B6ZvQhkJC2zbVScnJgGAIiwgahbn5giQur9aYnU+BXwDndHYORodoZIAAAAASUVORK5CYIJQSwMEFAAAAAgAInaD
XV/CW2FTAAAAbAAAAD0AAABhc3NldHMvbWluZWNyYWZ0L21vZGVscy9pdGVtL2F1cmFfbGluZ2VyaW5nX3BvdGlvbl93YXRl
ci5qc29ubcvBCYAwDAXQVUrOgp67TAn6LQGblpiiUtzdBXz3N6ixQZ1ioCKK1Xj3KI4yZyiMHRtNgRy3d8NJMQw6+IEtP4W7
cTpEM0w0p1ZdqqaLHUbv+wFQSwMEFAAAAAgAInaDXRD5Cl/CAQAAvQ0AACwAAABhc3NldHMvbWluZWNyYWZ0L2l0ZW1zL2xp
bmdlcmluZ19wb3Rpb24uanNvbrWX32qDMBSHX0Vy3bGV7mLzVUYJqT1qaEwkOZ2U4rsP/zd1M4dB7lryeX7nQ2OOd1aZMyiW
JneGtxpYmrBKasisyDF1oCBDtktYbU0NFm/+emaq2mjQPbL88ZjaoDSaZ0YjaHQ9KRw4liZfd9aUoIdfA+dfW4JQUhes3SW/
Aw6t0QWfueMu2RQa1h6ghzWJUL2KqxW8qwVW6oKPzc/1+0a2e3ZoQRdY/t206loOY6PbAkaSWwIodo3MUYNzIb0wN/ktZCzB
JYFgmEsL3IKTDoXOIOC5oiM5rHIIJloWJfJv6bqVbQ0fjeTghxAEpO7gk1QSbwEBH40k4IcQBCwUoMEKDN8BGjruGR+OZOuH
EGxrI13QMwSNhhMWyW0qT7BqBILlJwsCy82zqNdb0ZEEVjkEEwWiDhsEqfEOzVwkw7k+5VRSpuG5UNvDwnAweWisE8cLIQiU
wlakQWfiYg06U33KxgBxIUwCCxZrK8wBxCeFMr4EsWl6mcGIjxLZDq8WFfBKOAQbUCSyo+cTHUn2KYX6do77lmVtX77bzieR
Xf6b8Fy8Y1F2X0S93Lrigp0hF1fVfVe97A9vH4f953t7bNv2B1BLAwQUAAAACAAidoNd7bY3T2EAAAB/AAAACwAAAHBhY2su
bWNtZXRhXcxBCsMgFEXRrTz++E9DwFl30B2EF6MgEr+opYGQvZd2FDo9XO4plT6Lwylb6L6lOpIVcZDHqxFP+uyQOVio4BG6
YrW3Ipptimrfuovit1mitZ1DHOZJIXsq/8LjLtf1AVBLAwQUAAAACAAidoNdqJG3s1kCAABUAgAACAAAAHBhY2sucG5nAVQC
q/2JUE5HDQoaCgAAAA1JSERSAAAAQAAAAEAIBgAAAKppcd4AAAIbSURBVHhe7Zo9TsNAEIUDQjRcIQ0NkagjIaWmcnoOQklB
QUHJQdLHlWtLSNSRoKHxFWhoQHE8ljxkNW///MPOJ1EgOctq3ts34w2zmaIoyoS4Os9+9j+htnwaaqGpcjL0xrmaH9/50T3R
c+9vX/WWF8sLaOum9Qh1AFTGCJCit6tdZ/WivK5/J+W48raQU0xOSN4BZ7YV7YvYymsGNIzWAZT2tkhnnqMZYFvh2PSlvGZA
rAxwndOp/y+WmMf4RChNfCaSzwDvSZAr/nK3hSTMq8vOc9n8E/rc/Wbdec5Vec0A3wxoZ/n5Y71UtrqBFPSFHJaXr4elqll9
N+DqhOQzwHoOGEp5Tuu48uBAVyeoA9AzKSm/fji+0vYZ/Qtu+DoheQfAcwA5gPd5k/Kc2E4gaE5Au0LyDhAzgJ/9sUNzCdoV
1AGoon1Ner7QPosNtpI6wFSnqZ19DpoF6gDspJih/j7UJOiLOsC3gkRfk15okneAFiC0paZG8ALsuwH6hjgGghdgasBdgG5h
pXeCobtBe1sMkrwDtACgU/4t4p2g6a1QyoK+4We/qJ7qLUh3g8k7AO4CHLQrxMY29TnJO0DMAEK6Ieo7E0zKo2efSN4Bzhng
mwlcQdRBvmdeM4ABZwCaBUNhe/Y1AxqsHTA2J7gqrw7wdQB3AtF+I2OAFDNh+3lp1pfQOUCqkMQfBZr/2zMhKub7eUuSd4CS
Or9sns5sw0UolwAAAABJRU5ErkJgglBLAQIUAxQAAAAIACJ2g13x4RLdawEAAGYBAAA4AAAAAAAAAAAAAACAAQAAAABhc3Nl
dHMvbWluZWNyYWZ0L3RleHR1cmVzL2l0ZW0vYXVyYTJfbmV0aGVyaXRlX3N3b3JkLnBuZ1BLAQIUAxQAAAAIACJ2g11WSLxb
zAAAADgCAAAxAAAAAAAAAAAAAACAAcEBAABhc3NldHMvbWluZWNyYWZ0L21vZGVscy9pdGVtL25ldGhlcml0ZV9zd29yZC5q
c29uUEsBAhQDFAAAAAgAInaDXanna2eHAQAAggEAADYAAAAAAAAAAAAAAIAB3AIAAGFzc2V0cy9taW5lY3JhZnQvdGV4dHVy
ZXMvaXRlbS9hdXJhMl9uZXRoZXJpdGVfYXhlLnBuZ1BLAQIUAxQAAAAIACJ2g10ZBRtayQAAADACAAAvAAAAAAAAAAAAAACA
AbcEAABhc3NldHMvbWluZWNyYWZ0L21vZGVscy9pdGVtL25ldGhlcml0ZV9heGUuanNvblBLAQIUAxQAAAAIACJ2g11JiX4h
egEAAHUBAAA2AAAAAAAAAAAAAACAAc0FAABhc3NldHMvbWluZWNyYWZ0L3RleHR1cmVzL2l0ZW0vYXVyYTJfZGlhbW9uZF9z
d29yZC5wbmdQSwECFAMUAAAACAAidoNd9NOJmMwAAAA2AgAALwAAAAAAAAAAAAAAgAGbBwAAYXNzZXRzL21pbmVjcmFmdC9t
b2RlbHMvaXRlbS9kaWFtb25kX3N3b3JkLmpzb25QSwECFAMUAAAACAAidoNd2kpQ1HkBAAB0AQAANAAAAAAAAAAAAAAAgAG0
CAAAYXNzZXRzL21pbmVjcmFmdC90ZXh0dXJlcy9pdGVtL2F1cmEyX2RpYW1vbmRfYXhlLnBuZ1BLAQIUAxQAAAAIACJ2g10X
c1oWyQAAAC4CAAAtAAAAAAAAAAAAAACAAX8KAABhc3NldHMvbWluZWNyYWZ0L21vZGVscy9pdGVtL2RpYW1vbmRfYXhlLmpz
b25QSwECFAMUAAAACAAidoNdUiHbGW0BAABoAQAAMwAAAAAAAAAAAAAAgAGTCwAAYXNzZXRzL21pbmVjcmFmdC90ZXh0dXJl
cy9pdGVtL2F1cmEyX2lyb25fc3dvcmQucG5nUEsBAhQDFAAAAAgAInaDXQ0fSrPJAAAAMwIAACwAAAAAAAAAAAAAAIABUQ0A
AGFzc2V0cy9taW5lY3JhZnQvbW9kZWxzL2l0ZW0vaXJvbl9zd29yZC5qc29uUEsBAhQDFAAAAAgAInaDXc0VUXR1AQAAcAEA
ADEAAAAAAAAAAAAAAIABZA4AAGFzc2V0cy9taW5lY3JhZnQvdGV4dHVyZXMvaXRlbS9hdXJhMl9pcm9uX2F4ZS5wbmdQSwEC
FAMUAAAACAAidoNdfXKnV8cAAAArAgAAKgAAAAAAAAAAAAAAgAEoEAAAYXNzZXRzL21pbmVjcmFmdC9tb2RlbHMvaXRlbS9p
cm9uX2F4ZS5qc29uUEsBAhQDFAAAAAgAInaDXTsAxnx0AQAAbwEAADUAAAAAAAAAAAAAAIABNxEAAGFzc2V0cy9taW5lY3Jh
ZnQvdGV4dHVyZXMvaXRlbS9hdXJhMl9nb2xkZW5fc3dvcmQucG5nUEsBAhQDFAAAAAgAInaDXQkoM9fLAAAANQIAAC4AAAAA
AAAAAAAAAIAB/hIAAGFzc2V0cy9taW5lY3JhZnQvbW9kZWxzL2l0ZW0vZ29sZGVuX3N3b3JkLmpzb25QSwECFAMUAAAACAAi
doNdl9duNHoBAAB1AQAAMwAAAAAAAAAAAAAAgAEVFAAAYXNzZXRzL21pbmVjcmFmdC90ZXh0dXJlcy9pdGVtL2F1cmEyX2dv
bGRlbl9heGUucG5nUEsBAhQDFAAAAAgAInaDXdRaUTzJAAAALQIAACwAAAAAAAAAAAAAAIAB4BUAAGFzc2V0cy9taW5lY3Jh
ZnQvbW9kZWxzL2l0ZW0vZ29sZGVuX2F4ZS5qc29uUEsBAhQDFAAAAAgAInaDXcGGm8qoAQAAowEAADUAAAAAAAAAAAAAAIAB
8xYAAGFzc2V0cy9taW5lY3JhZnQvdGV4dHVyZXMvaXRlbS9hdXJhMl9jb3BwZXJfc3dvcmQucG5nUEsBAhQDFAAAAAgAInaD
XaJnRhLLAAAANQIAAC4AAAAAAAAAAAAAAIAB7hgAAGFzc2V0cy9taW5lY3JhZnQvbW9kZWxzL2l0ZW0vY29wcGVyX3N3b3Jk
Lmpzb25QSwECFAMUAAAACAAidoNdzT5RQH8BAAB6AQAAMwAAAAAAAAAAAAAAgAEFGgAAYXNzZXRzL21pbmVjcmFmdC90ZXh0
dXJlcy9pdGVtL2F1cmEyX2NvcHBlcl9heGUucG5nUEsBAhQDFAAAAAgAInaDXUtmc1rJAAAALQIAACwAAAAAAAAAAAAAAIAB
1RsAAGFzc2V0cy9taW5lY3JhZnQvbW9kZWxzL2l0ZW0vY29wcGVyX2F4ZS5qc29uUEsBAhQDFAAAAAgAInaDXbDgRqacAQAA
lwEAADQAAAAAAAAAAAAAAIAB6BwAAGFzc2V0cy9taW5lY3JhZnQvdGV4dHVyZXMvaXRlbS9hdXJhMl9zdG9uZV9zd29yZC5w
bmdQSwECFAMUAAAACAAidoNdTVe9JcoAAAA0AgAALQAAAAAAAAAAAAAAgAHWHgAAYXNzZXRzL21pbmVjcmFmdC9tb2RlbHMv
aXRlbS9zdG9uZV9zd29yZC5qc29uUEsBAhQDFAAAAAgAInaDXR3gmmd5AQAAdAEAADIAAAAAAAAAAAAAAIAB6x8AAGFzc2V0
cy9taW5lY3JhZnQvdGV4dHVyZXMvaXRlbS9hdXJhMl9zdG9uZV9heGUucG5nUEsBAhQDFAAAAAgAInaDXQLTHy7HAAAALAIA
ACsAAAAAAAAAAAAAAIABtCEAAGFzc2V0cy9taW5lY3JhZnQvbW9kZWxzL2l0ZW0vc3RvbmVfYXhlLmpzb25QSwECFAMUAAAA
CAAidoNdokxzyaIBAACdAQAANQAAAAAAAAAAAAAAgAHEIgAAYXNzZXRzL21pbmVjcmFmdC90ZXh0dXJlcy9pdGVtL2F1cmEy
X3dvb2Rlbl9zd29yZC5wbmdQSwECFAMUAAAACAAidoNdftKr+8sAAAA1AgAALgAAAAAAAAAAAAAAgAG5JAAAYXNzZXRzL21p
bmVjcmFmdC9tb2RlbHMvaXRlbS93b29kZW5fc3dvcmQuanNvblBLAQIUAxQAAAAIACJ2g11i/X//gAEAAHsBAAAzAAAAAAAA
AAAAAACAAdAlAABhc3NldHMvbWluZWNyYWZ0L3RleHR1cmVzL2l0ZW0vYXVyYTJfd29vZGVuX2F4ZS5wbmdQSwECFAMUAAAA
CAAidoNdaxQgwskAAAAtAgAALAAAAAAAAAAAAAAAgAGhJwAAYXNzZXRzL21pbmVjcmFmdC9tb2RlbHMvaXRlbS93b29kZW5f
YXhlLmpzb25QSwECFAMUAAAACAAidoNdsihjwr4BAAC5AQAAJgAAAAAAAAAAAAAAgAG0KAAAYXNzZXRzL21pbmVjcmFmdC90
ZXh0dXJlcy9pdGVtL2Jvdy5wbmdQSwECFAMUAAAACAAidoNd9hRyTSUCAAAgAgAAMAAAAAAAAAAAAAAAgAG2KgAAYXNzZXRz
L21pbmVjcmFmdC90ZXh0dXJlcy9pdGVtL2Jvd19wdWxsaW5nXzAucG5nUEsBAhQDFAAAAAgAInaDXY+zgnYWAgAAEQIAADAA
AAAAAAAAAAAAAIABKS0AAGFzc2V0cy9taW5lY3JhZnQvdGV4dHVyZXMvaXRlbS9ib3dfcHVsbGluZ18xLnBuZ1BLAQIUAxQA
AAAIACJ2g12KtBEHEwIAAA4CAAAwAAAAAAAAAAAAAACAAY0vAABhc3NldHMvbWluZWNyYWZ0L3RleHR1cmVzL2l0ZW0vYm93
X3B1bGxpbmdfMi5wbmdQSwECFAMUAAAACAAidoNdGSrflCoCAAAlAgAAMwAAAAAAAAAAAAAAgAHuMQAAYXNzZXRzL21pbmVj
cmFmdC90ZXh0dXJlcy9pdGVtL2Nyb3NzYm93X3N0YW5kYnkucG5nUEsBAhQDFAAAAAgAInaDXYv/otIiAgAAHQIAADUAAAAA
AAAAAAAAAIABaTQAAGFzc2V0cy9taW5lY3JhZnQvdGV4dHVyZXMvaXRlbS9jcm9zc2Jvd19wdWxsaW5nXzAucG5nUEsBAhQD
FAAAAAgAInaDXenL6DL2AQAA8QEAADUAAAAAAAAAAAAAAIAB3jYAAGFzc2V0cy9taW5lY3JhZnQvdGV4dHVyZXMvaXRlbS9j
cm9zc2Jvd19wdWxsaW5nXzEucG5nUEsBAhQDFAAAAAgAInaDXSeBrk/1AQAA8AEAADUAAAAAAAAAAAAAAIABJzkAAGFzc2V0
cy9taW5lY3JhZnQvdGV4dHVyZXMvaXRlbS9jcm9zc2Jvd19wdWxsaW5nXzIucG5nUEsBAhQDFAAAAAgAInaDXS1Nw/0tAgAA
KAIAADEAAAAAAAAAAAAAAIABbzsAAGFzc2V0cy9taW5lY3JhZnQvdGV4dHVyZXMvaXRlbS9jcm9zc2Jvd19hcnJvdy5wbmdQ
SwECFAMUAAAACAAidoNd/CESTioCAAAlAgAANAAAAAAAAAAAAAAAgAHrPQAAYXNzZXRzL21pbmVjcmFmdC90ZXh0dXJlcy9p
dGVtL2Nyb3NzYm93X2ZpcmV3b3JrLnBuZ1BLAQIUAxQAAAAIACJ2g10TrZi9igEAAIUBAAAoAAAAAAAAAAAAAACAAWdAAABh
c3NldHMvbWluZWNyYWZ0L3RleHR1cmVzL2l0ZW0vYXJyb3cucG5nUEsBAhQDFAAAAAgAInaDXep6pkmIAQAAgwEAADEAAAAA
AAAAAAAAAIABN0IAAGFzc2V0cy9taW5lY3JhZnQvdGV4dHVyZXMvaXRlbS9zcGVjdHJhbF9hcnJvdy5wbmdQSwECFAMUAAAA
CAAidoNda/NqusgBAADDAQAAKAAAAAAAAAAAAAAAgAEORAAAYXNzZXRzL21pbmVjcmFmdC90ZXh0dXJlcy9pdGVtL2FwcGxl
LnBuZ1BLAQIUAxQAAAAIACJ2g10t4UNIAgIAAP0BAAAvAAAAAAAAAAAAAACAARxGAABhc3NldHMvbWluZWNyYWZ0L3RleHR1
cmVzL2l0ZW0vZ29sZGVuX2FwcGxlLnBuZ1BLAQIUAxQAAAAIACJ2g112VpgnHgIAABkCAAA4AAAAAAAAAAAAAACAAWtIAABh
c3NldHMvbWluZWNyYWZ0L3RleHR1cmVzL2l0ZW0vYXVyYTJfZW5jaGFudGVkX2FwcGxlLnBuZ1BLAQIUAxQAAAAIACJ2g13t
ZVvhUAAAAGYAAAA4AAAAAAAAAAAAAACAAd9KAABhc3NldHMvbWluZWNyYWZ0L21vZGVscy9pdGVtL2VuY2hhbnRlZF9nb2xk
ZW5fYXBwbGUuanNvblBLAQIUAxQAAAAIACJ2g10JTWu+uwEAALYBAAApAAAAAAAAAAAAAACAAYVLAABhc3NldHMvbWluZWNy
YWZ0L3RleHR1cmVzL2l0ZW0vY2Fycm90LnBuZ1BLAQIUAxQAAAAIACJ2g118oBlW4AEAANsBAAAwAAAAAAAAAAAAAACAAYdN
AABhc3NldHMvbWluZWNyYWZ0L3RleHR1cmVzL2l0ZW0vZ29sZGVuX2NhcnJvdC5wbmdQSwECFAMUAAAACAAidoNd8rp0uOsB
AADmAQAAJwAAAAAAAAAAAAAAgAG1TwAAYXNzZXRzL21pbmVjcmFmdC90ZXh0dXJlcy9pdGVtL2JlZWYucG5nUEsBAhQDFAAA
AAgAInaDXXLrqqPuAQAA6QEAAC4AAAAAAAAAAAAAAIAB5VEAAGFzc2V0cy9taW5lY3JhZnQvdGV4dHVyZXMvaXRlbS9jb29r
ZWRfYmVlZi5wbmdQSwECFAMUAAAACAAidoNd1sMgruMBAADeAQAAKwAAAAAAAAAAAAAAgAEfVAAAYXNzZXRzL21pbmVjcmFm
dC90ZXh0dXJlcy9pdGVtL3BvcmtjaG9wLnBuZ1BLAQIUAxQAAAAIACJ2g12GQuzkBAIAAP8BAAAyAAAAAAAAAAAAAACAAUtW
AABhc3NldHMvbWluZWNyYWZ0L3RleHR1cmVzL2l0ZW0vY29va2VkX3BvcmtjaG9wLnBuZ1BLAQIUAxQAAAAIACJ2g13ivKC3
CwIAAAYCAAApAAAAAAAAAAAAAACAAZ9YAABhc3NldHMvbWluZWNyYWZ0L3RleHR1cmVzL2l0ZW0vbXV0dG9uLnBuZ1BLAQIU
AxQAAAAIACJ2g114bcFvEAIAAAsCAAAwAAAAAAAAAAAAAACAAfFaAABhc3NldHMvbWluZWNyYWZ0L3RleHR1cmVzL2l0ZW0v
Y29va2VkX211dHRvbi5wbmdQSwECFAMUAAAACAAidoNdbNtdJ4IBAAB9AQAAKgAAAAAAAAAAAAAAgAFPXQAAYXNzZXRzL21p
bmVjcmFmdC90ZXh0dXJlcy9pdGVtL2NoaWNrZW4ucG5nUEsBAhQDFAAAAAgAInaDXajtvy9/AQAAegEAADEAAAAAAAAAAAAA
AIABGV8AAGFzc2V0cy9taW5lY3JhZnQvdGV4dHVyZXMvaXRlbS9jb29rZWRfY2hpY2tlbi5wbmdQSwECFAMUAAAACAAidoNd
lLh9RTUBAAAwAQAAKQAAAAAAAAAAAAAAgAHnYAAAYXNzZXRzL21pbmVjcmFmdC90ZXh0dXJlcy9pdGVtL3BvdGlvbi5wbmdQ
SwECFAMUAAAACAAidoNdLW/zdzkBAAA0AQAAMAAAAAAAAAAAAAAAgAFjYgAAYXNzZXRzL21pbmVjcmFmdC90ZXh0dXJlcy9p
dGVtL3NwbGFzaF9wb3Rpb24ucG5nUEsBAhQDFAAAAAgAInaDXa954deAAQAAewEAADMAAAAAAAAAAAAAAIAB6mMAAGFzc2V0
cy9taW5lY3JhZnQvdGV4dHVyZXMvaXRlbS9saW5nZXJpbmdfcG90aW9uLnBuZ1BLAQIUAxQAAAAIACJ2g13RlGO55wAAAOIA
AAAxAAAAAAAAAAAAAACAAbtlAABhc3NldHMvbWluZWNyYWZ0L3RleHR1cmVzL2l0ZW0vcG90aW9uX292ZXJsYXkucG5nUEsB
AhQDFAAAAAgAInaDXZExHnKJAQAAhAEAADYAAAAAAAAAAAAAAIAB8WYAAGFzc2V0cy9taW5lY3JhZnQvdGV4dHVyZXMvaXRl
bS9hdXJhX3BvdGlvbl9oZWFsaW5nLnBuZ1BLAQIUAxQAAAAIACJ2g125kuSTTgAAAGQAAAA1AAAAAAAAAAAAAACAAc5oAABh
c3NldHMvbWluZWNyYWZ0L21vZGVscy9pdGVtL2F1cmFfcG90aW9uX2hlYWxpbmcuanNvblBLAQIUAxQAAAAIACJ2g122Hqeb
rAEAAKcBAAA3AAAAAAAAAAAAAACAAW9pAABhc3NldHMvbWluZWNyYWZ0L3RleHR1cmVzL2l0ZW0vYXVyYV9wb3Rpb25fc3Ry
ZW5ndGgucG5nUEsBAhQDFAAAAAgAInaDXbCSgNdPAAAAZQAAADYAAAAAAAAAAAAAAIABcGsAAGFzc2V0cy9taW5lY3JhZnQv
bW9kZWxzL2l0ZW0vYXVyYV9wb3Rpb25fc3RyZW5ndGguanNvblBLAQIUAxQAAAAIACJ2g12qRHQAoQEAAJwBAAA4AAAAAAAA
AAAAAACAARNsAABhc3NldHMvbWluZWNyYWZ0L3RleHR1cmVzL2l0ZW0vYXVyYV9wb3Rpb25fc3dpZnRuZXNzLnBuZ1BLAQIU
AxQAAAAIACJ2g10e7yn7UAAAAGYAAAA3AAAAAAAAAAAAAACAAQpuAABhc3NldHMvbWluZWNyYWZ0L21vZGVscy9pdGVtL2F1
cmFfcG90aW9uX3N3aWZ0bmVzcy5qc29uUEsBAhQDFAAAAAgAInaDXXCXgrieAQAAmQEAAD4AAAAAAAAAAAAAAIABr24AAGFz
c2V0cy9taW5lY3JhZnQvdGV4dHVyZXMvaXRlbS9hdXJhX3BvdGlvbl9maXJlX3Jlc2lzdGFuY2UucG5nUEsBAhQDFAAAAAgA
InaDXS7EkV5SAAAAbAAAAD0AAAAAAAAAAAAAAIABqXAAAGFzc2V0cy9taW5lY3JhZnQvbW9kZWxzL2l0ZW0vYXVyYV9wb3Rp
b25fZmlyZV9yZXNpc3RhbmNlLmpzb25QSwECFAMUAAAACAAidoNd8vRe95ABAACLAQAAOwAAAAAAAAAAAAAAgAFWcQAAYXNz
ZXRzL21pbmVjcmFmdC90ZXh0dXJlcy9pdGVtL2F1cmFfcG90aW9uX25pZ2h0X3Zpc2lvbi5wbmdQSwECFAMUAAAACAAidoNd
BJ/HOVIAAABpAAAAOgAAAAAAAAAAAAAAgAE/cwAAYXNzZXRzL21pbmVjcmFmdC9tb2RlbHMvaXRlbS9hdXJhX3BvdGlvbl9u
aWdodF92aXNpb24uanNvblBLAQIUAxQAAAAIACJ2g12yBZ5ilwEAAJIBAAA7AAAAAAAAAAAAAACAAelzAABhc3NldHMvbWlu
ZWNyYWZ0L3RleHR1cmVzL2l0ZW0vYXVyYV9wb3Rpb25faW52aXNpYmlsaXR5LnBuZ1BLAQIUAxQAAAAIACJ2g1392K3DUgAA
AGkAAAA6AAAAAAAAAAAAAACAAdl1AABhc3NldHMvbWluZWNyYWZ0L21vZGVscy9pdGVtL2F1cmFfcG90aW9uX2ludmlzaWJp
bGl0eS5qc29uUEsBAhQDFAAAAAgAInaDXWFjhhaVAQAAkAEAADsAAAAAAAAAAAAAAIABg3YAAGFzc2V0cy9taW5lY3JhZnQv
dGV4dHVyZXMvaXRlbS9hdXJhX3BvdGlvbl9yZWdlbmVyYXRpb24ucG5nUEsBAhQDFAAAAAgAInaDXeXDLPRQAAAAaQAAADoA
AAAAAAAAAAAAAIABcXgAAGFzc2V0cy9taW5lY3JhZnQvbW9kZWxzL2l0ZW0vYXVyYV9wb3Rpb25fcmVnZW5lcmF0aW9uLmpz
b25QSwECFAMUAAAACAAidoNdHJyCOJkBAACUAQAANQAAAAAAAAAAAAAAgAEZeQAAYXNzZXRzL21pbmVjcmFmdC90ZXh0dXJl
cy9pdGVtL2F1cmFfcG90aW9uX3BvaXNvbi5wbmdQSwECFAMUAAAACAAidoNdTq2CYU4AAABjAAAANAAAAAAAAAAAAAAAgAEF
ewAAYXNzZXRzL21pbmVjcmFmdC9tb2RlbHMvaXRlbS9hdXJhX3BvdGlvbl9wb2lzb24uanNvblBLAQIUAxQAAAAIACJ2g12I
DReuowEAAJ4BAAA+AAAAAAAAAAAAAACAAaV7AABhc3NldHMvbWluZWNyYWZ0L3RleHR1cmVzL2l0ZW0vYXVyYV9wb3Rpb25f
d2F0ZXJfYnJlYXRoaW5nLnBuZ1BLAQIUAxQAAAAIACJ2g13C7jVTUwAAAGwAAAA9AAAAAAAAAAAAAACAAaR9AABhc3NldHMv
bWluZWNyYWZ0L21vZGVscy9pdGVtL2F1cmFfcG90aW9uX3dhdGVyX2JyZWF0aGluZy5qc29uUEsBAhQDFAAAAAgAInaDXdxu
dXKUAQAAjwEAADYAAAAAAAAAAAAAAIABUn4AAGFzc2V0cy9taW5lY3JhZnQvdGV4dHVyZXMvaXRlbS9hdXJhX3BvdGlvbl9s
ZWFwaW5nLnBuZ1BLAQIUAxQAAAAIACJ2g115xHE6TgAAAGQAAAA1AAAAAAAAAAAAAACAATqAAABhc3NldHMvbWluZWNyYWZ0
L21vZGVscy9pdGVtL2F1cmFfcG90aW9uX2xlYXBpbmcuanNvblBLAQIUAxQAAAAIACJ2g13kuinXmgEAAJUBAAA7AAAAAAAA
AAAAAACAAduAAABhc3NldHMvbWluZWNyYWZ0L3RleHR1cmVzL2l0ZW0vYXVyYV9wb3Rpb25fc2xvd19mYWxsaW5nLnBuZ1BL
AQIUAxQAAAAIACJ2g11qt2NBUgAAAGkAAAA6AAAAAAAAAAAAAACAAc6CAABhc3NldHMvbWluZWNyYWZ0L21vZGVscy9pdGVt
L2F1cmFfcG90aW9uX3Nsb3dfZmFsbGluZy5qc29uUEsBAhQDFAAAAAgAInaDXf7dOjOoAQAAowEAADYAAAAAAAAAAAAAAIAB
eIMAAGFzc2V0cy9taW5lY3JhZnQvdGV4dHVyZXMvaXRlbS9hdXJhX3BvdGlvbl9oYXJtaW5nLnBuZ1BLAQIUAxQAAAAIACJ2
g13J/kuaTwAAAGQAAAA1AAAAAAAAAAAAAACAAXSFAABhc3NldHMvbWluZWNyYWZ0L21vZGVscy9pdGVtL2F1cmFfcG90aW9u
X2hhcm1pbmcuanNvblBLAQIUAxQAAAAIACJ2g13dgk4RlwEAAJIBAAA3AAAAAAAAAAAAAACAARaGAABhc3NldHMvbWluZWNy
YWZ0L3RleHR1cmVzL2l0ZW0vYXVyYV9wb3Rpb25fd2Vha25lc3MucG5nUEsBAhQDFAAAAAgAInaDXefKAldPAAAAZQAAADYA
AAAAAAAAAAAAAIABAogAAGFzc2V0cy9taW5lY3JhZnQvbW9kZWxzL2l0ZW0vYXVyYV9wb3Rpb25fd2Vha25lc3MuanNvblBL
AQIUAxQAAAAIACJ2g12xyvJRlwEAAJIBAAA3AAAAAAAAAAAAAACAAaWIAABhc3NldHMvbWluZWNyYWZ0L3RleHR1cmVzL2l0
ZW0vYXVyYV9wb3Rpb25fc2xvd25lc3MucG5nUEsBAhQDFAAAAAgAInaDXVltGPhPAAAAZQAAADYAAAAAAAAAAAAAAIABkYoA
AGFzc2V0cy9taW5lY3JhZnQvbW9kZWxzL2l0ZW0vYXVyYV9wb3Rpb25fc2xvd25lc3MuanNvblBLAQIUAxQAAAAIACJ2g12x
Jw4AowEAAJ4BAAA8AAAAAAAAAAAAAACAATSLAABhc3NldHMvbWluZWNyYWZ0L3RleHR1cmVzL2l0ZW0vYXVyYV9wb3Rpb25f
dHVydGxlX21hc3Rlci5wbmdQSwECFAMUAAAACAAidoNdj78kRVEAAABqAAAAOwAAAAAAAAAAAAAAgAExjQAAYXNzZXRzL21p
bmVjcmFmdC9tb2RlbHMvaXRlbS9hdXJhX3BvdGlvbl90dXJ0bGVfbWFzdGVyLmpzb25QSwECFAMUAAAACAAidoNdjAJOQJwB
AACXAQAANAAAAAAAAAAAAAAAgAHbjQAAYXNzZXRzL21pbmVjcmFmdC90ZXh0dXJlcy9pdGVtL2F1cmFfcG90aW9uX3dhdGVy
LnBuZ1BLAQIUAxQAAAAIACJ2g13bVvoKTQAAAGIAAAAzAAAAAAAAAAAAAACAAcmPAABhc3NldHMvbWluZWNyYWZ0L21vZGVs
cy9pdGVtL2F1cmFfcG90aW9uX3dhdGVyLmpzb25QSwECFAMUAAAACAAidoNdZvuWRr4BAAATDQAAIgAAAAAAAAAAAAAAgAFn
kAAAYXNzZXRzL21pbmVjcmFmdC9pdGVtcy9wb3Rpb24uanNvblBLAQIUAxQAAAAIACJ2g13svoVnlgEAAJEBAAA9AAAAAAAA
AAAAAACAAWWSAABhc3NldHMvbWluZWNyYWZ0L3RleHR1cmVzL2l0ZW0vYXVyYV9zcGxhc2hfcG90aW9uX2hlYWxpbmcucG5n
UEsBAhQDFAAAAAgAInaDXbGiFqNTAAAAawAAADwAAAAAAAAAAAAAAIABVpQAAGFzc2V0cy9taW5lY3JhZnQvbW9kZWxzL2l0
ZW0vYXVyYV9zcGxhc2hfcG90aW9uX2hlYWxpbmcuanNvblBLAQIUAxQAAAAIACJ2g10b7QGSswEAAK4BAAA+AAAAAAAAAAAA
AACAAQOVAABhc3NldHMvbWluZWNyYWZ0L3RleHR1cmVzL2l0ZW0vYXVyYV9zcGxhc2hfcG90aW9uX3N0cmVuZ3RoLnBuZ1BL
AQIUAxQAAAAIACJ2g12y6GvZUwAAAGwAAAA9AAAAAAAAAAAAAACAARKXAABhc3NldHMvbWluZWNyYWZ0L21vZGVscy9pdGVt
L2F1cmFfc3BsYXNoX3BvdGlvbl9zdHJlbmd0aC5qc29uUEsBAhQDFAAAAAgAInaDXVyslUWlAQAAoAEAAD8AAAAAAAAAAAAA
AIABwJcAAGFzc2V0cy9taW5lY3JhZnQvdGV4dHVyZXMvaXRlbS9hdXJhX3NwbGFzaF9wb3Rpb25fc3dpZnRuZXNzLnBuZ1BL
AQIUAxQAAAAIACJ2g11IZSkVVAAAAG0AAAA+AAAAAAAAAAAAAACAAcKZAABhc3NldHMvbWluZWNyYWZ0L21vZGVscy9pdGVt
L2F1cmFfc3BsYXNoX3BvdGlvbl9zd2lmdG5lc3MuanNvblBLAQIUAxQAAAAIACJ2g13UjyOGoAEAAJsBAABFAAAAAAAAAAAA
AACAAXKaAABhc3NldHMvbWluZWNyYWZ0L3RleHR1cmVzL2l0ZW0vYXVyYV9zcGxhc2hfcG90aW9uX2ZpcmVfcmVzaXN0YW5j
ZS5wbmdQSwECFAMUAAAACAAidoNdXXps3FcAAABzAAAARAAAAAAAAAAAAAAAgAF1nAAAYXNzZXRzL21pbmVjcmFmdC9tb2Rl
bHMvaXRlbS9hdXJhX3NwbGFzaF9wb3Rpb25fZmlyZV9yZXNpc3RhbmNlLmpzb25QSwECFAMUAAAACAAidoNdjS9/2ZYBAACR
AQAAQgAAAAAAAAAAAAAAgAEunQAAYXNzZXRzL21pbmVjcmFmdC90ZXh0dXJlcy9pdGVtL2F1cmFfc3BsYXNoX3BvdGlvbl9u
aWdodF92aXNpb24ucG5nUEsBAhQDFAAAAAgAInaDXSm9mpBWAAAAcAAAAEEAAAAAAAAAAAAAAIABJJ8AAGFzc2V0cy9taW5l
Y3JhZnQvbW9kZWxzL2l0ZW0vYXVyYV9zcGxhc2hfcG90aW9uX25pZ2h0X3Zpc2lvbi5qc29uUEsBAhQDFAAAAAgAInaDXY3G
L6GbAQAAlgEAAEIAAAAAAAAAAAAAAIAB2Z8AAGFzc2V0cy9taW5lY3JhZnQvdGV4dHVyZXMvaXRlbS9hdXJhX3NwbGFzaF9w
b3Rpb25faW52aXNpYmlsaXR5LnBuZ1BLAQIUAxQAAAAIACJ2g13Q+vBqVgAAAHAAAABBAAAAAAAAAAAAAACAAdShAABhc3Nl
dHMvbWluZWNyYWZ0L21vZGVscy9pdGVtL2F1cmFfc3BsYXNoX3BvdGlvbl9pbnZpc2liaWxpdHkuanNvblBLAQIUAxQAAAAI
ACJ2g10GjcUNmAEAAJMBAABCAAAAAAAAAAAAAACAAYmiAABhc3NldHMvbWluZWNyYWZ0L3RleHR1cmVzL2l0ZW0vYXVyYV9z
cGxhc2hfcG90aW9uX3JlZ2VuZXJhdGlvbi5wbmdQSwECFAMUAAAACAAidoNdyOFxXVQAAABwAAAAQQAAAAAAAAAAAAAAgAGB
pAAAYXNzZXRzL21pbmVjcmFmdC9tb2RlbHMvaXRlbS9hdXJhX3NwbGFzaF9wb3Rpb25fcmVnZW5lcmF0aW9uLmpzb25QSwEC
FAMUAAAACAAidoNdKv4tFqEBAACcAQAAPAAAAAAAAAAAAAAAgAE0pQAAYXNzZXRzL21pbmVjcmFmdC90ZXh0dXJlcy9pdGVt
L2F1cmFfc3BsYXNoX3BvdGlvbl9wb2lzb24ucG5nUEsBAhQDFAAAAAgAInaDXaFMTSZSAAAAagAAADsAAAAAAAAAAAAAAIAB
L6cAAGFzc2V0cy9taW5lY3JhZnQvbW9kZWxzL2l0ZW0vYXVyYV9zcGxhc2hfcG90aW9uX3BvaXNvbi5qc29uUEsBAhQDFAAA
AAgAInaDXckiDFSoAQAAowEAAEUAAAAAAAAAAAAAAIAB2qcAAGFzc2V0cy9taW5lY3JhZnQvdGV4dHVyZXMvaXRlbS9hdXJh
X3NwbGFzaF9wb3Rpb25fd2F0ZXJfYnJlYXRoaW5nLnBuZ1BLAQIUAxQAAAAIACJ2g12xUMjRWgAAAHMAAABEAAAAAAAAAAAA
AACAAeWpAABhc3NldHMvbWluZWNyYWZ0L21vZGVscy9pdGVtL2F1cmFfc3BsYXNoX3BvdGlvbl93YXRlcl9icmVhdGhpbmcu
anNvblBLAQIUAxQAAAAIACJ2g113mkOemQEAAJQBAAA9AAAAAAAAAAAAAACAAaGqAABhc3NldHMvbWluZWNyYWZ0L3RleHR1
cmVzL2l0ZW0vYXVyYV9zcGxhc2hfcG90aW9uX2xlYXBpbmcucG5nUEsBAhQDFAAAAAgAInaDXXH0gwpTAAAAawAAADwAAAAA
AAAAAAAAAIABlawAAGFzc2V0cy9taW5lY3JhZnQvbW9kZWxzL2l0ZW0vYXVyYV9zcGxhc2hfcG90aW9uX2xlYXBpbmcuanNv
blBLAQIUAxQAAAAIACJ2g13ZU52BpAEAAJ8BAABCAAAAAAAAAAAAAACAAUKtAABhc3NldHMvbWluZWNyYWZ0L3RleHR1cmVz
L2l0ZW0vYXVyYV9zcGxhc2hfcG90aW9uX3Nsb3dfZmFsbGluZy5wbmdQSwECFAMUAAAACAAidoNdR5U+6FcAAABwAAAAQQAA
AAAAAAAAAAAAgAFGrwAAYXNzZXRzL21pbmVjcmFmdC9tb2RlbHMvaXRlbS9hdXJhX3NwbGFzaF9wb3Rpb25fc2xvd19mYWxs
aW5nLmpzb25QSwECFAMUAAAACAAidoNd3i+mvq0BAACoAQAAPQAAAAAAAAAAAAAAgAH8rwAAYXNzZXRzL21pbmVjcmFmdC90
ZXh0dXJlcy9pdGVtL2F1cmFfc3BsYXNoX3BvdGlvbl9oYXJtaW5nLnBuZ1BLAQIUAxQAAAAIACJ2g13BzrmqUwAAAGsAAAA8
AAAAAAAAAAAAAACAAQSyAABhc3NldHMvbWluZWNyYWZ0L21vZGVscy9pdGVtL2F1cmFfc3BsYXNoX3BvdGlvbl9oYXJtaW5n
Lmpzb25QSwECFAMUAAAACAAidoNdGI2h+5wBAACXAQAAPgAAAAAAAAAAAAAAgAGxsgAAYXNzZXRzL21pbmVjcmFmdC90ZXh0
dXJlcy9pdGVtL2F1cmFfc3BsYXNoX3BvdGlvbl93ZWFrbmVzcy5wbmdQSwECFAMUAAAACAAidoNd5bDpWVQAAABsAAAAPQAA
AAAAAAAAAAAAgAGptAAAYXNzZXRzL21pbmVjcmFmdC9tb2RlbHMvaXRlbS9hdXJhX3NwbGFzaF9wb3Rpb25fd2Vha25lc3Mu
anNvblBLAQIUAxQAAAAIACJ2g12s4RV8mgEAAJUBAAA+AAAAAAAAAAAAAACAAVi1AABhc3NldHMvbWluZWNyYWZ0L3RleHR1
cmVzL2l0ZW0vYXVyYV9zcGxhc2hfcG90aW9uX3Nsb3duZXNzLnBuZ1BLAQIUAxQAAAAIACJ2g11bF/P2VAAAAGwAAAA9AAAA
AAAAAAAAAACAAU63AABhc3NldHMvbWluZWNyYWZ0L21vZGVscy9pdGVtL2F1cmFfc3BsYXNoX3BvdGlvbl9zbG93bmVzcy5q
c29uUEsBAhQDFAAAAAgAInaDXfBm+iOoAQAAowEAAEMAAAAAAAAAAAAAAIAB/bcAAGFzc2V0cy9taW5lY3JhZnQvdGV4dHVy
ZXMvaXRlbS9hdXJhX3NwbGFzaF9wb3Rpb25fdHVydGxlX21hc3Rlci5wbmdQSwECFAMUAAAACAAidoNd2L5SAFUAAABxAAAA
QgAAAAAAAAAAAAAAgAEGugAAYXNzZXRzL21pbmVjcmFmdC9tb2RlbHMvaXRlbS9hdXJhX3NwbGFzaF9wb3Rpb25fdHVydGxl
X21hc3Rlci5qc29uUEsBAhQDFAAAAAgAInaDXZjNPyWfAQAAmgEAADsAAAAAAAAAAAAAAIABu7oAAGFzc2V0cy9taW5lY3Jh
ZnQvdGV4dHVyZXMvaXRlbS9hdXJhX3NwbGFzaF9wb3Rpb25fd2F0ZXIucG5nUEsBAhQDFAAAAAgAInaDXTXG1HdSAAAAaQAA
ADoAAAAAAAAAAAAAAIABs7wAAGFzc2V0cy9taW5lY3JhZnQvbW9kZWxzL2l0ZW0vYXVyYV9zcGxhc2hfcG90aW9uX3dhdGVy
Lmpzb25QSwECFAMUAAAACAAidoNd8ewHa8QBAACKDQAAKQAAAAAAAAAAAAAAgAFdvQAAYXNzZXRzL21pbmVjcmFmdC9pdGVt
cy9zcGxhc2hfcG90aW9uLmpzb25QSwECFAMUAAAACAAidoNdOM5SbNMBAADOAQAAQAAAAAAAAAAAAAAAgAFovwAAYXNzZXRz
L21pbmVjcmFmdC90ZXh0dXJlcy9pdGVtL2F1cmFfbGluZ2VyaW5nX3BvdGlvbl9oZWFsaW5nLnBuZ1BLAQIUAxQAAAAIACJ2
g10K82k7VAAAAG4AAAA/AAAAAAAAAAAAAACAAZnBAABhc3NldHMvbWluZWNyYWZ0L21vZGVscy9pdGVtL2F1cmFfbGluZ2Vy
aW5nX3BvdGlvbl9oZWFsaW5nLmpzb25QSwECFAMUAAAACAAidoNdwqChP/MBAADuAQAAQQAAAAAAAAAAAAAAgAFKwgAAYXNz
ZXRzL21pbmVjcmFmdC90ZXh0dXJlcy9pdGVtL2F1cmFfbGluZ2VyaW5nX3BvdGlvbl9zdHJlbmd0aC5wbmdQSwECFAMUAAAA
CAAidoNd5/1AhVQAAABvAAAAQAAAAAAAAAAAAAAAgAGcxAAAYXNzZXRzL21pbmVjcmFmdC9tb2RlbHMvaXRlbS9hdXJhX2xp
bmdlcmluZ19wb3Rpb25fc3RyZW5ndGguanNvblBLAQIUAxQAAAAIACJ2g12ycF+b7QEAAOgBAABCAAAAAAAAAAAAAACAAU7F
AABhc3NldHMvbWluZWNyYWZ0L3RleHR1cmVzL2l0ZW0vYXVyYV9saW5nZXJpbmdfcG90aW9uX3N3aWZ0bmVzcy5wbmdQSwEC
FAMUAAAACAAidoNdJut0DlUAAABwAAAAQQAAAAAAAAAAAAAAgAGbxwAAYXNzZXRzL21pbmVjcmFmdC9tb2RlbHMvaXRlbS9h
dXJhX2xpbmdlcmluZ19wb3Rpb25fc3dpZnRuZXNzLmpzb25QSwECFAMUAAAACAAidoNdtOl6peoBAADlAQAASAAAAAAAAAAA
AAAAgAFPyAAAYXNzZXRzL21pbmVjcmFmdC90ZXh0dXJlcy9pdGVtL2F1cmFfbGluZ2VyaW5nX3BvdGlvbl9maXJlX3Jlc2lz
dGFuY2UucG5nUEsBAhQDFAAAAAgAInaDXWqBUMlYAAAAdgAAAEcAAAAAAAAAAAAAAIABn8oAAGFzc2V0cy9taW5lY3JhZnQv
bW9kZWxzL2l0ZW0vYXVyYV9saW5nZXJpbmdfcG90aW9uX2ZpcmVfcmVzaXN0YW5jZS5qc29uUEsBAhQDFAAAAAgAInaDXWSu
3E3aAQAA1QEAAEUAAAAAAAAAAAAAAIABXMsAAGFzc2V0cy9taW5lY3JhZnQvdGV4dHVyZXMvaXRlbS9hdXJhX2xpbmdlcmlu
Z19wb3Rpb25fbmlnaHRfdmlzaW9uLnBuZ1BLAQIUAxQAAAAIACJ2g12UwwliVwAAAHMAAABEAAAAAAAAAAAAAACAAZnNAABh
c3NldHMvbWluZWNyYWZ0L21vZGVscy9pdGVtL2F1cmFfbGluZ2VyaW5nX3BvdGlvbl9uaWdodF92aXNpb24uanNvblBLAQIU
AxQAAAAIACJ2g12GrHBp3QEAANgBAABFAAAAAAAAAAAAAACAAVLOAABhc3NldHMvbWluZWNyYWZ0L3RleHR1cmVzL2l0ZW0v
YXVyYV9saW5nZXJpbmdfcG90aW9uX2ludmlzaWJpbGl0eS5wbmdQSwECFAMUAAAACAAidoNdbYRjmFkAAABzAAAARAAAAAAA
AAAAAAAAgAGS0AAAYXNzZXRzL21pbmVjcmFmdC9tb2RlbHMvaXRlbS9hdXJhX2xpbmdlcmluZ19wb3Rpb25faW52aXNpYmls
aXR5Lmpzb25QSwECFAMUAAAACAAidoNd/KUwb+EBAADcAQAARQAAAAAAAAAAAAAAgAFN0QAAYXNzZXRzL21pbmVjcmFmdC90
ZXh0dXJlcy9pdGVtL2F1cmFfbGluZ2VyaW5nX3BvdGlvbl9yZWdlbmVyYXRpb24ucG5nUEsBAhQDFAAAAAgAInaDXXWf4q9V
AAAAcwAAAEQAAAAAAAAAAAAAAIABkdMAAGFzc2V0cy9taW5lY3JhZnQvbW9kZWxzL2l0ZW0vYXVyYV9saW5nZXJpbmdfcG90
aW9uX3JlZ2VuZXJhdGlvbi5qc29uUEsBAhQDFAAAAAgAInaDXSiMxHTjAQAA3gEAAD8AAAAAAAAAAAAAAIABSNQAAGFzc2V0
cy9taW5lY3JhZnQvdGV4dHVyZXMvaXRlbS9hdXJhX2xpbmdlcmluZ19wb3Rpb25fcG9pc29uLnBuZ1BLAQIUAxQAAAAIACJ2
g13jSzyLVAAAAG0AAAA+AAAAAAAAAAAAAACAAYjWAABhc3NldHMvbWluZWNyYWZ0L21vZGVscy9pdGVtL2F1cmFfbGluZ2Vy
aW5nX3BvdGlvbl9wb2lzb24uanNvblBLAQIUAxQAAAAIACJ2g138J/gT+gEAAPUBAABIAAAAAAAAAAAAAACAATjXAABhc3Nl
dHMvbWluZWNyYWZ0L3RleHR1cmVzL2l0ZW0vYXVyYV9saW5nZXJpbmdfcG90aW9uX3dhdGVyX2JyZWF0aGluZy5wbmdQSwEC
FAMUAAAACAAidoNdhqv0xFsAAAB2AAAARwAAAAAAAAAAAAAAgAGY2QAAYXNzZXRzL21pbmVjcmFmdC9tb2RlbHMvaXRlbS9h
dXJhX2xpbmdlcmluZ19wb3Rpb25fd2F0ZXJfYnJlYXRoaW5nLmpzb25QSwECFAMUAAAACAAidoNdhJpBF98BAADaAQAAQAAA
AAAAAAAAAAAAgAFY2gAAYXNzZXRzL21pbmVjcmFmdC90ZXh0dXJlcy9pdGVtL2F1cmFfbGluZ2VyaW5nX3BvdGlvbl9sZWFw
aW5nLnBuZ1BLAQIUAxQAAAAIACJ2g13KpfySVAAAAG4AAAA/AAAAAAAAAAAAAACAAZXcAABhc3NldHMvbWluZWNyYWZ0L21v
ZGVscy9pdGVtL2F1cmFfbGluZ2VyaW5nX3BvdGlvbl9sZWFwaW5nLmpzb25QSwECFAMUAAAACAAidoNd/jTuIN4BAADZAQAA
RQAAAAAAAAAAAAAAgAFG3QAAYXNzZXRzL21pbmVjcmFmdC90ZXh0dXJlcy9pdGVtL2F1cmFfbGluZ2VyaW5nX3BvdGlvbl9z
bG93X2ZhbGxpbmcucG5nUEsBAhQDFAAAAAgAInaDXfrrrRpXAAAAcwAAAEQAAAAAAAAAAAAAAIABh98AAGFzc2V0cy9taW5l
Y3JhZnQvbW9kZWxzL2l0ZW0vYXVyYV9saW5nZXJpbmdfcG90aW9uX3Nsb3dfZmFsbGluZy5qc29uUEsBAhQDFAAAAAgAInaD
Xd4MdmDuAQAA6QEAAEAAAAAAAAAAAAAAAIABQOAAAGFzc2V0cy9taW5lY3JhZnQvdGV4dHVyZXMvaXRlbS9hdXJhX2xpbmdl
cmluZ19wb3Rpb25faGFybWluZy5wbmdQSwECFAMUAAAACAAidoNdep/GMlQAAABuAAAAPwAAAAAAAAAAAAAAgAGM4gAAYXNz
ZXRzL21pbmVjcmFmdC9tb2RlbHMvaXRlbS9hdXJhX2xpbmdlcmluZ19wb3Rpb25faGFybWluZy5qc29uUEsBAhQDFAAAAAgA
InaDXVCpN2zlAQAA4AEAAEEAAAAAAAAAAAAAAIABPeMAAGFzc2V0cy9taW5lY3JhZnQvdGV4dHVyZXMvaXRlbS9hdXJhX2xp
bmdlcmluZ19wb3Rpb25fd2Vha25lc3MucG5nUEsBAhQDFAAAAAgAInaDXbClwgVVAAAAbwAAAEAAAAAAAAAAAAAAAIABgeUA
AGFzc2V0cy9taW5lY3JhZnQvbW9kZWxzL2l0ZW0vYXVyYV9saW5nZXJpbmdfcG90aW9uX3dlYWtuZXNzLmpzb25QSwECFAMU
AAAACAAidoNdvUbkIOABAADbAQAAQQAAAAAAAAAAAAAAgAE05gAAYXNzZXRzL21pbmVjcmFmdC90ZXh0dXJlcy9pdGVtL2F1
cmFfbGluZ2VyaW5nX3BvdGlvbl9zbG93bmVzcy5wbmdQSwECFAMUAAAACAAidoNdDgLYqlUAAABvAAAAQAAAAAAAAAAAAAAA
gAFz6AAAYXNzZXRzL21pbmVjcmFmdC9tb2RlbHMvaXRlbS9hdXJhX2xpbmdlcmluZ19wb3Rpb25fc2xvd25lc3MuanNvblBL
AQIUAxQAAAAIACJ2g10MSgOb7AEAAOcBAABGAAAAAAAAAAAAAACAASbpAABhc3NldHMvbWluZWNyYWZ0L3RleHR1cmVzL2l0
ZW0vYXVyYV9saW5nZXJpbmdfcG90aW9uX3R1cnRsZV9tYXN0ZXIucG5nUEsBAhQDFAAAAAgAInaDXZficLVYAAAAdAAAAEUA
AAAAAAAAAAAAAIABdusAAGFzc2V0cy9taW5lY3JhZnQvbW9kZWxzL2l0ZW0vYXVyYV9saW5nZXJpbmdfcG90aW9uX3R1cnRs
ZV9tYXN0ZXIuanNvblBLAQIUAxQAAAAIACJ2g13/KE0R5gEAAOEBAAA+AAAAAAAAAAAAAACAATHsAABhc3NldHMvbWluZWNy
YWZ0L3RleHR1cmVzL2l0ZW0vYXVyYV9saW5nZXJpbmdfcG90aW9uX3dhdGVyLnBuZ1BLAQIUAxQAAAAIACJ2g11fwlthUwAA
AGwAAAA9AAAAAAAAAAAAAACAAXPuAABhc3NldHMvbWluZWNyYWZ0L21vZGVscy9pdGVtL2F1cmFfbGluZ2VyaW5nX3BvdGlv
bl93YXRlci5qc29uUEsBAhQDFAAAAAgAInaDXRD5Cl/CAQAAvQ0AACwAAAAAAAAAAAAAAIABIe8AAGFzc2V0cy9taW5lY3Jh
ZnQvaXRlbXMvbGluZ2VyaW5nX3BvdGlvbi5qc29uUEsBAhQDFAAAAAgAInaDXe22N09hAAAAfwAAAAsAAAAAAAAAAAAAAIAB
LfEAAHBhY2subWNtZXRhUEsBAhQDFAAAAAgAInaDXaiRt7NZAgAAVAIAAAgAAAAAAAAAAAAAAIABt/EAAHBhY2sucG5nUEsF
BgAAAACfAJ8ALz8AADb0AAAAAA==
"""

PVP_PACKS = {
    "PvP Gold": """
UEsDBBQAAAAIAFS0g13j6UW3ogEAAJ0BAAA4AAAAYXNzZXRzL21pbmVjcmFmdC90ZXh0dXJlcy9pdGVtL2F1cmEyX25ldGhl
cml0ZV9zd29yZC5wbmcBnQFi/olQTkcNChoKAAAADUlIRFIAAAAgAAAAIAgGAAAAc3p69AAAAWRJREFUeF7tlrFuwjAQhl2E
OlSAMjBEqDBUqtQ+Rh+Bhedh7NyRl2jfgJk3qFSJhSVDhwgQQxdXv9FFh2M7IbHNAJ8UlCHouzufzxbiRmR6D/eSK7sx/Fya
JKkQIpP7w98d3OonBFy6Wz4Viv7bWpAcBKkA5Fw6nh6sOXqvAMlN0jzPTrIHHZ/lN8k3861T4S0Am3w8H6gATNl7A3K5epGP
o0nxyEWi3uX2S+pbzys3edSy01pGLTtk9KDRfMudg0ifaAQfMtjn2Gqb7w/RT2elQVOFcw5gZmN222grr30YmSpBVWiaOVH7
LDAux+t7o7JzagUAeZoM1f9+Po+jlaMfsedQeRZwOXD1RBOcAejyLP8tNWab7EEpAD5sqOyA5Hiv2h3ncNID1GjIyibn4Ht+
vWpCEYDe5c/T40WCZx4CFYBt4rVd3zqoHrCtKS6WQS8TvAlNQcSoQAk67UJn7uSi8qvjH6XEHSPpqYJ3AAAAAElFTkSuQmCC
UEsDBBQAAAAIAFS0g12XrKjUyAAAADgCAAAxAAAAYXNzZXRzL21pbmVjcmFmdC9tb2RlbHMvaXRlbS9uZXRoZXJpdGVfc3dv
cmQuanNvbq3P0YoCMQwF0F8Jea7dcXRYnF8RGYLNbAu1M6SRXZH5d2lBEHHZffAlhFzC4V5xJuGk2AOeQuKj0Kh9UD59eErO
c3RoAJV/9CycsYcrRrqwNC8+6CzUDonVswTlIX9P4nAxgC7kOdKlvqsP4maWPKVBwpfXAtVEJiUNU8Ie9o2B1a4x0HWH4gul
HB/DrW0NNLam+UiR693uunK9z0OxxyBZ/+21r7y1XW8MbOzWQFmfzM+q3Wc1HztGHn8li7h6b8U/uTc0XJYbUEsDBBQAAAAI
AFS0g12shF+UqQEAAKQBAAA2AAAAYXNzZXRzL21pbmVjcmFmdC90ZXh0dXJlcy9pdGVtL2F1cmEyX2RpYW1vbmRfc3dvcmQu
cG5nAaQBW/6JUE5HDQoaCgAAAA1JSERSAAAAIAAAACAIBgAAAHN6evQAAAFrSURBVHheY2AYBXQGPFxs/+lsJQPYUhi2v/YC
zIY5goVWrkG2RLj1FNyasyZyDF++/WKkqQNAliNbquAuAXfA22pUL8NdQi0AsxzZUhhA9z0IMFHLYhDAZvmBIxp4raCaA3BZ
7mBzA+wAbL4HAapEAT7LD8icYOCVCENJeMiA4hCgxHKK0wClllPkAGpYTrIDYIULtSwnygHIxSiocKGm5QRzAXqJBgPIhQwo
n4OyGqHUjgvgzQWgMvtttRlOzZRaTjAEYABbSMBCgVyfwwDRBRE2RzxIfoC3kCEGEOUAkOUSAiJg836XbsMwFxRNyFUsKYBg
SYhsOQjgSxPkALwOQLf8xYc3GAmTEt9jLQeQCxtYsIMAzHIQm1DuIBuALJfvvwBus6lIScExroYkLnFSADwRoqdy1m4vDJ/T
AoAdgKvEozR+iQHgRIgrTmFlPzEGkQvguQCbI+gRAhgAOSGS6yuKATVS9yggFgAAOMbuBldIX0wAAAAASUVORK5CYIJQSwME
FAAAAAgAVLSDXTU3nRfIAAAANgIAAC8AAABhc3NldHMvbWluZWNyYWZ0L21vZGVscy9pdGVtL2RpYW1vbmRfc3dvcmQuanNv
bq3P0WrDMAwF0F8Rena9NG0Yza+UEkStLAbHDrLKVkr+fdhQKKNje+iLELqIw73hQsJRsQecfeSz0Ki9V57fJopu4uDQACp/
6UU4Yw83DHRlaZ580EWoHZynOUU35M8kDlcD6HxeAl3rs05e3MKSUxzEf0xamJpIUlKfIvZwbAxsDo2BrjsVXSjm8BjubWug
sTXNZwpc7/bQlet9noo9esn6b6995m3tdmdgZ/cGyvrDfK/afVbzsWPg8VeyiJvXVvyTe0HDdf0GUEsDBBQAAAAIAFS0g11+
vMOMnwEAAJoBAAAzAAAAYXNzZXRzL21pbmVjcmFmdC90ZXh0dXJlcy9pdGVtL2F1cmEyX2lyb25fc3dvcmQucG5nAZoBZf6J
UE5HDQoaCgAAAA1JSERSAAAAIAAAACAIBgAAAHN6evQAAAFhSURBVHheY2AYBXQGPFxs/+lsJQPYUhg+ee4GmA1zBAutXINs
SXBMEdwaZxs9hi/ffjHCBOAMagKQ5ciWZmUk0M8BMMuRLYUBdN+DABMtfI5sudkZC7xWUM0B2HwOsvyUyQmwA7D5nmoAZHl8
WgU4hcPw/1kCYPb/TxtQUj3VwajldA12WOFC12BHLkZBCY3aluMtCdFLNBhAz+egrGamcoOBVyIMpZglBuAtB0Bl9tolfTjN
geVzci0HAaLqAmwhAQsFSiwn2gEggM0RC3osyAp2ZEB0CEgIiID1WfvEYUQJKJqQq1hSAMG6AORzmOUggC9NkAPwOgDd8hcf
3mAkTEp8j7U6Ri5skH0OsxykiVDuIBvAChkQrSIlBce4GpK4xEkB8ESInsqPblkENgfZ57QA4DSALYuBUjutLYenAVxxCmpY
UiOY8QF4LsDmCEpTOFkAOSGSZQA1AK2DfRQgAwAo70OG1kALLgAAAABJRU5ErkJgglBLAwQUAAAACABUtINdzPtePMYAAAAz
AgAALAAAAGFzc2V0cy9taW5lY3JhZnQvbW9kZWxzL2l0ZW0vaXJvbl9zd29yZC5qc29urc/RigIxDAXQXwl5rt1xdFicXxEZ
gs3sFGo7pJFdkfl3aUEQcdl98CWEXMLhXnEm4ajYA5585KPQqL1XPn1MFN3EwaEBVP7Rs3DGHq4Y6MLSvPigs1A7eElxyN9J
HC4G0Pk8B7rUT528uJklpziI/5q0GDWRpKQ+Rexh3xhY7RoDXXcotFDM4THc2tZAY2uajxS43u2uK9f7PBR79JL13177ylvb
9cbAxm4NlPXJ/KzafVbzsWPg8VeyiKv3VvyTe0PDZbkBUEsDBBQAAAAIAFS0g11t34WLnwEAAJoBAAA1AAAAYXNzZXRzL21p
bmVjcmFmdC90ZXh0dXJlcy9pdGVtL2F1cmEyX2dvbGRlbl9zd29yZC5wbmcBmgFl/olQTkcNChoKAAAADUlIRFIAAAAgAAAA
IAgGAAAAc3p69AAAAWFJREFUeF5jYBgFdAY8XGz/6WwlA9hSGP5/yR7MhjmChVauQbbkqJ0k3Bpei+MMX779YqSpA0CWI1uq
16WA8KfFcxQ/w11CLQCzHMVSKED3PQgwUctiEMBq+YmLeK2gmgNwWm6hD3YANt9TDYAsv+ghD07hcDxLAML+tAEl1VMdjFpO
12CHFS50DXbkYhSU0KhtOd6CCL1EgwGUQgaUz0FZTaGQgVciDKWYJQbgLQdAZbb1IdSiEwVQaDkIEFUUYwsJeCiQ6XMYIMoB
yMUsMtBbNZGsYEcGRDkAFAISAiJgfWv1WDGiFhRNyFUsKYBgXYBsOQjgTRNkALwOQLf8xYc3GAmTEt+DAIYDkAsbWLCDAMxy
EJtg7iABoKQBWGoH+QqX5cgApJ7cuMfIBehZLfjSbwyf0wKAQwBXiUdp/BIDwGkAV5yCGpa0bsfDEyE2R9AjBDAArLajtc/x
ggG1fMQBAE1KM62mye4LAAAAAElFTkSuQmCCUEsDBBQAAAAIAFS0g13IzCdYxwAAADUCAAAuAAAAYXNzZXRzL21pbmVjcmFm
dC9tb2RlbHMvaXRlbS9nb2xkZW5fc3dvcmQuanNvbq3P0YoCMQwF0F8Jea7dcXRYnF9ZZAg24xRqO6SRXZH596UFQUTZffAl
hFzC4V5xJuGo2AOefOSD0Ki9Vz59TBTdxMGhAVT+0bNwxh6uGOjC0jz5oLNQOxxTcByH/J3E4WIAnc9zoEv91cmLm1lyioP4
46RFqYkkJfUpYg9fjYHVrjHQdfuCC8Uc7sOtbQ00tqb5QIHr3e66cr3NfbFHL1n/7bXPvLVdbwxs7NZAWR/Mz6rdZjXvOwYe
X5JFXL234p/cGxouyy9QSwMEFAAAAAgAVLSDXT8Vl9CqAQAApQEAADUAAABhc3NldHMvbWluZWNyYWZ0L3RleHR1cmVzL2l0
ZW0vYXVyYTJfY29wcGVyX3N3b3JkLnBuZwGlAVr+iVBORw0KGgoAAAANSUhEUgAAACAAAAAgCAYAAABzenr0AAABbElEQVR4
XmNgGAV0BjxcbP/pbCUD2FIYftAVBWbDHMFCK9cgW2I8uQFujU5uA8OXb78YaeoAkOXIli58ewXhADQfw11CLQCzHNlSGNBp
WIPiexBgopbFIIDNcnmBbXitoJoDcFn+8IMX2AHYfA8CVIkCfJbLZ4Qx8EqEYQQ9DFAcApRYTnEaoNRyihxADctJdgCscKGW
5UQ5ALkYBRUu1LScYC5AL9FgALmQAeVzUFYjlNpxAby5AFRmn81FlOPogFLLCYYADGALCVgokOtzGCC6IMLmiAOhWngLGWIA
UQ4AWS4hIAI2T7o5B8NcUDQhV7GkAIIlIbLlIIAvTZAD8DoA3fIXH95gJExKfI+1HEAubGDBDgIwy0FsQrmDbACy3H5uG7jN
piIlBce4GpK4xEkB8ESInsqf1k7B8DktANgBuEo8SuOXGABOhLjiFFb2E2MQuQCeC7A5gh4hgAGQEyK5vqIYUCN1jwJiAQDq
y/nf1Yz3/AAAAABJRU5ErkJgglBLAwQUAAAACABUtINdY4NSnccAAAA1AgAALgAAAGFzc2V0cy9taW5lY3JhZnQvbW9kZWxz
L2l0ZW0vY29wcGVyX3N3b3JkLmpzb26tz9FqwzAMBdBfEXp2vTRtGM2vlBJErCwG1w6yylZK/n3YUCijY3voixC6iMO94ULC
UbEHPPvIo9CkvVc+v80U3czBoQFU/tKLcMYebhjoytI8+aCLUDuMaVlYhvyZxOFqAJ3PS6Br/dXZi1tYcoqD+I9Zi1ITSUrq
U8Qejo2BzaEx0HWnggvFHB7DvW0NNLameaTA9W4PXbne56nYk5es//baZ97WbncGdnZvoKw/zPeq3Wc1HzsGnn4li7h5bcU/
uRc0XNdvUEsDBBQAAAAIAFS0g11BDnnVpQEAAKABAAA0AAAAYXNzZXRzL21pbmVjcmFmdC90ZXh0dXJlcy9pdGVtL2F1cmEy
X3N0b25lX3N3b3JkLnBuZwGgAV/+iVBORw0KGgoAAAANSUhEUgAAACAAAAAgCAYAAABzenr0AAABZ0lEQVR4XmNgGAV0Bjxc
bP/pbCUD2FIY7u2fBmbDHMFIK9cgW+LpEwG3ZvuWFQxfvv2C28tCCweALEe21MLSAsUByIDqIQCzHNlSGKivLkDxPQgwUTME
sFlexF2F1wqqOQCX5X1f28AOwOZ7EKBKFOCzvChZioFXIgwj6GGA4hCgxHKK0wClllPkAGpYTrIDYIULtSwnygHIxSiocKGm
5QRzAXqJBgPIhQwon4OyGqHUjgvgzQWgMhtUduMClFpOMARgAFtIwEKBXJ/DANEFETZHrJoThLeQIQYQ5QCQ5RICImDzDG1c
MMxFr2JJAQRLQmTLQQBfmiAH4HUAuuUvPrzBSJiU+B5rOYBc2MCCHQRgloPYhHIH2QBkeWhYHLjNpiIlBce4GpK4xEkB8ESI
nsrPH9mD4XNaAHAawJbFQKkdOdhpBcAOwBWnsLKfVpajJEJsjqA0hZMFkBMiWQZQA1AjdY8CYgEA5ZznGesbAXIAAAAASUVO
RK5CYIJQSwMEFAAAAAgAVLSDXYyzqarGAAAANAIAAC0AAABhc3NldHMvbWluZWNyYWZ0L21vZGVscy9pdGVtL3N0b25lX3N3
b3JkLmpzb26tz9GKAjEMBdBfCXmu3XF0WJxfERmCzewUajukkV2R+XdpQRBx2X3wJYRcwuFecSbhqNgDnnzko9CovVc+fUwU
3cTBoQFU/tGzcMYerhjowtK8+KCzUDtkTZGH/J3E4WIAnc9zoEt91cmLm1lyioP4r0kLUhNJSupTxB72jYHVrjHQdYdiC8Uc
HsOtbQ00tqb5SIHr3e66cr3PQ7FHL1n/7bWvvLVdbwxs7NZAWZ/Mz6rdZzUfOwYefyWLuHpvxT+5NzRclhtQSwMEFAAAAAgA
VLSDXVlKrJilAQAAoAEAADUAAABhc3NldHMvbWluZWNyYWZ0L3RleHR1cmVzL2l0ZW0vYXVyYTJfd29vZGVuX3N3b3JkLnBu
ZwGgAV/+iVBORw0KGgoAAAANSUhEUgAAACAAAAAgCAYAAABzenr0AAABZ0lEQVR4XmNgGAV0BjxcbP/pbCUD2FIY3tkVBGbD
HMFIK9cgW5LkoAS3Zt6Bewxfvv2C28tCCweALEe21NtBC8UByIDqIQCzHNlSGAhu2ILiexBgomYIYLPcTWAfXiuo5gBclu/6
4AR2ADbfgwBVogCf5W4ZcQy8EmEYQQ8DFIcAJZZTnAYotZwiB1DDcpIdACtcqGU5UQ5ALkZBhQs1LSeYC9BLNBhALmRA+RyU
1QildlwAby4AldmgshsXoNRygiEAA9hCAhYK5PocBoguiLA5YuKKDryFDDGAKAeALJcQEAGb52XAh2EuehVLCiBYEiJbDgL4
0gQ5AK8D0C1/8eENRsKkxPdYywHkwgYW7CAAsxzEJpQ7yAYgy/O8NMBtNhUpKTjG1ZDEJU4KgCdC9FS+7cInDJ/TAoDTALYs
BkrtyMFOKwB2AK44hZX9tLIcJRFicwSlKZwsgJwQyTKAGoAaqXsUEAsAiPXndw68T+EAAAAASUVORK5CYIJQSwMEFAAAAAgA
VLSDXb82v3THAAAANQIAAC4AAABhc3NldHMvbWluZWNyYWZ0L21vZGVscy9pdGVtL3dvb2Rlbl9zd29yZC5qc29urc/RigIx
DAXQXwl5rt1xdFicX1lkCDazU6jtkEZckfl3aUEQcdl98CWEXMLhXnEm4ajYAx595IPQqL1XPn5MFN3EwaEBVP7Rk3DGHq4Y
6MLSvPigk1A7nFNyHId8TuJwMYDO5znQpf7q5MXNLDnFQfz3pEWpiSQl9SliD1+NgdWuMdB1+4ILxRwew61tDTS2pvlAgevd
7rpyvc99sUcvWf/tta+8tV1vDGzs1kBZn8zPqt1nNR87Bh5/JYu4em/FP7k3NFyWG1BLAwQUAAAACABUtINdlLLERI8BAACK
AQAAKAAAAGFzc2V0cy9taW5lY3JhZnQvdGV4dHVyZXMvaXRlbS9hcnJvdy5wbmcBigF1/olQTkcNChoKAAAADUlIRFIAAAAg
AAAAIAgGAAAAc3p69AAAAVFJREFUeF7llTEKwjAUhlNxEFy62dHR0SOIF/AsIp6iiLh6Cy8gHsHR0VEPILhV/pRX0pikSftS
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
ZuTFvQKcPFaEW0CfGBGqEUldwL9jLWF+OHW6yIhCtC4wO+G3ryURozohf6XEp3carhqQEnmSEy4BId7kUQI4aUxywlyECJYi
hAUQ3JqS1xNpUXZ39ERs3gIkMDKmzyBFGMMswFSEjHZasu7/T/ACwDxkwvMq0XQAAAAASUVORK5CYIJQSwMEFAAAAAgAVLSD
XfR/XGZfAQAAWgEAADIAAABhc3NldHMvbWluZWNyYWZ0L3RleHR1cmVzL2l0ZW0vbmV0aGVyaXRlX2luZ290LnBuZwFaAaX+
iVBORw0KGgoAAAANSUhEUgAAACAAAAAgCAYAAABzenr0AAABIUlEQVR4Xu2WvwrCMBCHo4hDUeno4ns5+gg+Qh/B2cnR93Jx
LCoOLpUTIunl/iUtCJJvKYW2v+8uSRPnCoXCP7Co5t3P6oDw7lh3cM0RmeSa+7D7oep9Yrl/fu4fz5fp26aHMBCOgzFeRJNJ
FiDDtyfnzju2mVJXkgTYcI8gAVAiJgFyvKFqY3DIplm5tr1+58hMm4RDq8bhGFEgCh9QNQcpMHbLJSKBsaoGYLw1puEDEF7X
6/47fmYrMxxjCQd6qwALXJqbVkBycLgCVAGPVUSqGoIB/IsWO0DByWjh3N6QLIC7oo01bjkmW0CDa7koAPh/QLQaEtCqDmH3
glyRlPBoFVCEpxytK6nhJoEQrivW8aYwbceYUCSn6tHIOYQWMG/oHp6rV941fgAAAABJRU5ErkJgglBLAwQUAAAACABUtINd
HSWijJ0BAACYAQAANAAAAGFzc2V0cy9taW5lY3JhZnQvdGV4dHVyZXMvaXRlbS9leHBlcmllbmNlX2JvdHRsZS5wbmcBmAFn
/olQTkcNChoKAAAADUlIRFIAAAAgAAAAIAgGAAAAc3p69AAAAV9JREFUeF5jZCARSIkY/H+axotVl/SszwzP3lxgJMVIJlIU
0wIMuANYyPHVql/Uczf1TCITjDqApCwDzoL7+PEGtrTTR5Ky4oBHAckAFArPvvz/D6KRMUyMVAMpCgFQqUdqyYcOyHbA09fn
SfUsVkC2A6RFDQfWASDw/6TGfxCmikuIAcgJEGY5jEaWI8YsGCA6CkAWnHlwnsFEwZDh6dYfGHaAxEByIDUgtRgKcACiHEDI
chggxxEEHUCs5eQ6Aq8DiLFc1VuAoujA6QAUy3HkeZjllDiCYBTgAuiWYnMEMYAsB+CyjBxHkNUku731A9hzyBbCxEgFxIXA
KU1SzSUaEBUCy3Z+wmEgIgdgV8NB0CF4W0TIOaE77xVBw5BB6SQxcKkIKh3xVdl4owCkEVa8ggwkFhBrOQgQ1SZEDgliADE+
hwGiHAACMEcQAwgFOzIg2gEwRxDjAEqbaSMLAAAmBMpRq5cUVAAAAABJRU5ErkJgglBLAwQUAAAACABUtINdvCgstJMBAACO
AQAAKgAAAGFzc2V0cy9taW5lY3JhZnQvdGV4dHVyZXMvYmxvY2svZmlyZV8wLnBuZwGOAXH+iVBORw0KGgoAAAANSUhEUgAA
ABAAAACACAYAAAAClekiAAABVUlEQVR4Xu2ZzQ3CMAyFU8QAHBETcGMrhmIjjiyBOLJBkUPdOi92QuGG3nchzY9LK70Xx02J
kL9gwKcYL7u77RvOz4NcS7+0dVzbG52MCz9l01vYGx/mCad9SrdHyr8W6RNwfJo7jNdj8cyEEB8Vm1WltPW6kHNPuh7ZUHoL
8e7WhN5yRs1brA/YecLtQT8gxCNSnQWVW23vnrRbprLt+UEroFD7waTz2QcaucESgBBS7PVWtj0VzvlB7x3aZAKRsSrAWlda
0n09K9gzg9eGHIHnBUImoq07ekGo1ry9txIIDxukCoD/LG/hpnKBLPmBVx/wgPoC/YCQhox7NQMr59XlQAxe+EFUR4j6s1fM
9QP1AyGoHVawfkDI+i3d27WFph+0ZKxjoR/ol40WEqQ8LyDWIxSoLzI/IORLsMZQfV9AD/CKEu55IVoo4Jglrid6+nf42Q9e
SmZMakVi/ToAAAAASUVORK5CYIJQSwMEFAAAAAgAVLSDXWt8dlwfAAAAHQAAADEAAABhc3NldHMvbWluZWNyYWZ0L3RleHR1
cmVzL2Jsb2NrL2ZpcmVfMC5wbmcubWNtZXRhq1ZKzMvMTSzJzM9TsqpWSitKzE0tycxNVbIyqq0FAFBLAwQUAAAACABUtINd
KX4ZOIsBAACGAQAAKgAAAGFzc2V0cy9taW5lY3JhZnQvdGV4dHVyZXMvYmxvY2svZmlyZV8xLnBuZwGGAXn+iVBORw0KGgoA
AAANSUhEUgAAABAAAACACAYAAAAClekiAAABTUlEQVR4Xu2ZTQ6CQAyFB+MBXBpP4M5beShv5NJLGJfeANOBauf5Kviz830J
AaQMSNLXN51ShPgv+sPqbJv9a98bi/gZYkAMymKeBsDR2RORrnnSbl3K6VLq3rBjx3+LnC6l64/b+ipCiIE5qcyoejAnbZ2Y
vXbcoQZkdPvrhonMoAdJrlNcM4zdWnogRCTWfkxb5gti+i9xoKlPi9rRlvcPGN6A6YGBXoHEyR8IMTLlC7Cc432NP2CDevln
HqL6A1bz32H5lOOuAVELkHBNeiDED7BMpnqAupCdG7QBEUEhQTfzmC/EXoET5wYGOZceCPFr2KQjI8Y2eoBmYorWYLAeYkaI
lR4IQZjr3NP1hVf5z1K9GoysezH3bfj6AoLrDsY4Z5AeCDHC+gNZJrJew728T93EuE84IqzRwK47QzqzvqHPH2A9AfsKX+vB
DUACLlSejwObAAAAAElFTkSuQmCCUEsDBBQAAAAIAFS0g11rfHZcHwAAAB0AAAAxAAAAYXNzZXRzL21pbmVjcmFmdC90ZXh0
dXJlcy9ibG9jay9maXJlXzEucG5nLm1jbWV0YatWSszLzE0syczPU7KqVkorSsxNLcnMTVWyMqqtBQBQSwECFAMUAAAACABU
tINd4+lFt6IBAACdAQAAOAAAAAAAAAAAAAAAgAEAAAAAYXNzZXRzL21pbmVjcmFmdC90ZXh0dXJlcy9pdGVtL2F1cmEyX25l
dGhlcml0ZV9zd29yZC5wbmdQSwECFAMUAAAACABUtINdl6yo1MgAAAA4AgAAMQAAAAAAAAAAAAAAgAH4AQAAYXNzZXRzL21p
bmVjcmFmdC9tb2RlbHMvaXRlbS9uZXRoZXJpdGVfc3dvcmQuanNvblBLAQIUAxQAAAAIAFS0g12shF+UqQEAAKQBAAA2AAAA
AAAAAAAAAACAAQ8DAABhc3NldHMvbWluZWNyYWZ0L3RleHR1cmVzL2l0ZW0vYXVyYTJfZGlhbW9uZF9zd29yZC5wbmdQSwEC
FAMUAAAACABUtINdNTedF8gAAAA2AgAALwAAAAAAAAAAAAAAgAEMBQAAYXNzZXRzL21pbmVjcmFmdC9tb2RlbHMvaXRlbS9k
aWFtb25kX3N3b3JkLmpzb25QSwECFAMUAAAACABUtINdfrzDjJ8BAACaAQAAMwAAAAAAAAAAAAAAgAEhBgAAYXNzZXRzL21p
bmVjcmFmdC90ZXh0dXJlcy9pdGVtL2F1cmEyX2lyb25fc3dvcmQucG5nUEsBAhQDFAAAAAgAVLSDXcz7XjzGAAAAMwIAACwA
AAAAAAAAAAAAAIABEQgAAGFzc2V0cy9taW5lY3JhZnQvbW9kZWxzL2l0ZW0vaXJvbl9zd29yZC5qc29uUEsBAhQDFAAAAAgA
VLSDXW3fhYufAQAAmgEAADUAAAAAAAAAAAAAAIABIQkAAGFzc2V0cy9taW5lY3JhZnQvdGV4dHVyZXMvaXRlbS9hdXJhMl9n
b2xkZW5fc3dvcmQucG5nUEsBAhQDFAAAAAgAVLSDXcjMJ1jHAAAANQIAAC4AAAAAAAAAAAAAAIABEwsAAGFzc2V0cy9taW5l
Y3JhZnQvbW9kZWxzL2l0ZW0vZ29sZGVuX3N3b3JkLmpzb25QSwECFAMUAAAACABUtINdPxWX0KoBAAClAQAANQAAAAAAAAAA
AAAAgAEmDAAAYXNzZXRzL21pbmVjcmFmdC90ZXh0dXJlcy9pdGVtL2F1cmEyX2NvcHBlcl9zd29yZC5wbmdQSwECFAMUAAAA
CABUtINdY4NSnccAAAA1AgAALgAAAAAAAAAAAAAAgAEjDgAAYXNzZXRzL21pbmVjcmFmdC9tb2RlbHMvaXRlbS9jb3BwZXJf
c3dvcmQuanNvblBLAQIUAxQAAAAIAFS0g11BDnnVpQEAAKABAAA0AAAAAAAAAAAAAACAATYPAABhc3NldHMvbWluZWNyYWZ0
L3RleHR1cmVzL2l0ZW0vYXVyYTJfc3RvbmVfc3dvcmQucG5nUEsBAhQDFAAAAAgAVLSDXYyzqarGAAAANAIAAC0AAAAAAAAA
AAAAAIABLREAAGFzc2V0cy9taW5lY3JhZnQvbW9kZWxzL2l0ZW0vc3RvbmVfc3dvcmQuanNvblBLAQIUAxQAAAAIAFS0g11Z
SqyYpQEAAKABAAA1AAAAAAAAAAAAAACAAT4SAABhc3NldHMvbWluZWNyYWZ0L3RleHR1cmVzL2l0ZW0vYXVyYTJfd29vZGVu
X3N3b3JkLnBuZ1BLAQIUAxQAAAAIAFS0g12/Nr90xwAAADUCAAAuAAAAAAAAAAAAAACAATYUAABhc3NldHMvbWluZWNyYWZ0
L21vZGVscy9pdGVtL3dvb2Rlbl9zd29yZC5qc29uUEsBAhQDFAAAAAgAVLSDXZSyxESPAQAAigEAACgAAAAAAAAAAAAAAIAB
SRUAAGFzc2V0cy9taW5lY3JhZnQvdGV4dHVyZXMvaXRlbS9hcnJvdy5wbmdQSwECFAMUAAAACABUtINdReVCSs0BAADIAQAA
KAAAAAAAAAAAAAAAgAEeFwAAYXNzZXRzL21pbmVjcmFmdC90ZXh0dXJlcy9pdGVtL2FwcGxlLnBuZ1BLAQIUAxQAAAAIAFS0
g12SChVGwwEAAL4BAAAvAAAAAAAAAAAAAACAATEZAABhc3NldHMvbWluZWNyYWZ0L3RleHR1cmVzL2l0ZW0vZ29sZGVuX2Fw
cGxlLnBuZ1BLAQIUAxQAAAAIAFS0g13qziBK+AEAAPMBAAA4AAAAAAAAAAAAAACAAUEbAABhc3NldHMvbWluZWNyYWZ0L3Rl
eHR1cmVzL2l0ZW0vYXVyYTJfZW5jaGFudGVkX2FwcGxlLnBuZ1BLAQIUAxQAAAAIAFS0g113poNdyQEAAMQBAAAwAAAAAAAA
AAAAAACAAY8dAABhc3NldHMvbWluZWNyYWZ0L3RleHR1cmVzL2l0ZW0vZ29sZGVuX2NhcnJvdC5wbmdQSwECFAMUAAAACABU
tINdWRMyUUgAAABhAAAACwAAAAAAAAAAAAAAgAGmHwAAcGFjay5tY21ldGFQSwECFAMUAAAACABUtINdu6+Ni2gBAABjAQAA
LgAAAAAAAAAAAAAAgAEXIAAAYXNzZXRzL21pbmVjcmFmdC90ZXh0dXJlcy9pdGVtL2VuZGVyX3BlYXJsLnBuZ1BLAQIUAxQA
AAAIAFS0g10pSMHsZwEAAGIBAAAsAAAAAAAAAAAAAACAAcshAABhc3NldHMvbWluZWNyYWZ0L3RleHR1cmVzL2l0ZW0vZW5k
ZXJfZXllLnBuZ1BLAQIUAxQAAAAIAFS0g10W3tLQRgEAAEEBAAAzAAAAAAAAAAAAAACAAXwjAABhc3NldHMvbWluZWNyYWZ0
L3RleHR1cmVzL2l0ZW0vdG90ZW1fb2ZfdW5keWluZy5wbmdQSwECFAMUAAAACABUtINd9H9cZl8BAABaAQAAMgAAAAAAAAAA
AAAAgAETJQAAYXNzZXRzL21pbmVjcmFmdC90ZXh0dXJlcy9pdGVtL25ldGhlcml0ZV9pbmdvdC5wbmdQSwECFAMUAAAACABU
tINdHSWijJ0BAACYAQAANAAAAAAAAAAAAAAAgAHCJgAAYXNzZXRzL21pbmVjcmFmdC90ZXh0dXJlcy9pdGVtL2V4cGVyaWVu
Y2VfYm90dGxlLnBuZ1BLAQIUAxQAAAAIAFS0g128KCy0kwEAAI4BAAAqAAAAAAAAAAAAAACAAbEoAABhc3NldHMvbWluZWNy
YWZ0L3RleHR1cmVzL2Jsb2NrL2ZpcmVfMC5wbmdQSwECFAMUAAAACABUtINda3x2XB8AAAAdAAAAMQAAAAAAAAAAAAAAgAGM
KgAAYXNzZXRzL21pbmVjcmFmdC90ZXh0dXJlcy9ibG9jay9maXJlXzAucG5nLm1jbWV0YVBLAQIUAxQAAAAIAFS0g10pfhk4
iwEAAIYBAAAqAAAAAAAAAAAAAACAAfoqAABhc3NldHMvbWluZWNyYWZ0L3RleHR1cmVzL2Jsb2NrL2ZpcmVfMS5wbmdQSwEC
FAMUAAAACABUtINda3x2XB8AAAAdAAAAMQAAAAAAAAAAAAAAgAHNLAAAYXNzZXRzL21pbmVjcmFmdC90ZXh0dXJlcy9ibG9j
ay9maXJlXzEucG5nLm1jbWV0YVBLBQYAAAAAHQAdAIgKAAA7LQAAAAA=
""",
    "PvP Void": """
UEsDBBQAAAAIAFS0g10x4w5NogEAAJ0BAAA4AAAAYXNzZXRzL21pbmVjcmFmdC90ZXh0dXJlcy9pdGVtL2F1cmEyX25ldGhl
cml0ZV9zd29yZC5wbmcBnQFi/olQTkcNChoKAAAADUlIRFIAAAAgAAAAIAgGAAAAc3p69AAAAWRJREFUeF5jYBgFdAZ8bBL/
ka1koYf9yJbKCGgwPPnA8P/TrxeMILvBBC0AsqW97s/hVhTvlGSAWQ4CNAkBkOXIlvafdMTpR6qHAMxybJY++XADxfcgwETN
4MdmuQFnAV4rqOYAXJZf+D4B7ABsvqcaAFk+2/f/fy0xBziOkt8AZj868v8/etajKhi1nK7BDotLugY7yDIYBiU0aluOtyBC
L9FgALmQAeVzUFbbsW4/g44TajFLDMBbDoDKbFDZjQtQajnRlRG2kICFArk+hwGi6wJsjnAvZyAr2JEBUQ4AWS4mAomtcuOn
GDGCXsWSAgjWBciWgwC+NEEOwOsAdMtfvfmHkTAp8T3W6hi5sIEFOwjALAexCeUOsgGskAHRKlJScIyrNqNGLQdPhOipvPOs
NIbPaQHADsBV4lEav8QAcCLEFaeghiU1ghkfgOcCbI6gRwhgAOSESEwQ0gTQOthHATIAALx5HOBAZ2nHAAAAAElFTkSuQmCC
UEsDBBQAAAAIAFS0g12XrKjUyAAAADgCAAAxAAAAYXNzZXRzL21pbmVjcmFmdC9tb2RlbHMvaXRlbS9uZXRoZXJpdGVfc3dv
cmQuanNvbq3P0YoCMQwF0F8Jea7dcXRYnF8RGYLNbAu1M6SRXZH5d2lBEHHZffAlhFzC4V5xJuGk2AOeQuKj0Kh9UD59eErO
c3RoAJV/9CycsYcrRrqwNC8+6CzUDonVswTlIX9P4nAxgC7kOdKlvqsP4maWPKVBwpfXAtVEJiUNU8Ie9o2B1a4x0HWH4gul
HB/DrW0NNLam+UiR693uunK9z0OxxyBZ/+21r7y1XW8MbOzWQFmfzM+q3Wc1HztGHn8li7h6b8U/uTc0XJYbUEsDBBQAAAAI
AFS0g13gJ/2GqAEAAKMBAAA2AAAAYXNzZXRzL21pbmVjcmFmdC90ZXh0dXJlcy9pdGVtL2F1cmEyX2RpYW1vbmRfc3dvcmQu
cG5nAaMBXP6JUE5HDQoaCgAAAA1JSERSAAAAIAAAACAIBgAAAHN6evQAAAFqSURBVHheY2AYBXQGfGwS/+lsJQPYUhi2v/YC
zIY5goVWrkG2RLBzB9ya8wYGDJ9+vWCkqQNAliNbquAuAXfA+3JUL8NdQi0AsxzZUhhA9z0IMFHLYhDAZrm05wm8VlDNAbgs
f7rdAuwAbL4HAapEAT7LF78TZ9BxkkRJeMiA4hCgxHKK0wClllPkAGpYTrIDYIULtSwnygHIxSiocKGm5QRzAXqJBgPIhQwo
n4OyGqHUjgvgzQWgMvt9uQdOzZRaTjAEYABbSMBCgVyfwwDRBRE2Rxw21cdbyBADiHIAyHIxEUhs/S7dhmEuKJqQq1hSAMGS
ENlyEMCXJsgBeB2AbvmrN/8wEiYlvsdaDiAXNrBgBwGY5SA2odxBNgBZLt9/AdxmU5GSgmNcDUlc4qQAeCJET+Ws3V4YPqcF
ADsAV4lHafwSA8CJEFecwsp+YgwiF8BzATZH0CMEMAByQiTXVxQDaqTuUUAsAADN9u2kPisnwwAAAABJRU5ErkJgglBLAwQU
AAAACABUtINdNTedF8gAAAA2AgAALwAAAGFzc2V0cy9taW5lY3JhZnQvbW9kZWxzL2l0ZW0vZGlhbW9uZF9zd29yZC5qc29u
rc/RasMwDAXQXxF6dr00bRjNr5QSRK0sBscOsspWSv592FAoo2N76IsQuojDveFCwlGxB5x95LPQqL1Xnt8mim7i4NAAKn/p
RThjDzcMdGVpnnzQRagdnKc5RTfkzyQOVwPofF4CXeuzTl7cwpJTHMR/TFqYmkhSUp8i9nBsDGwOjYGuOxVdKObwGO5ta6Cx
Nc1nClzv9tCV632eij16yfpvr33mbe12Z2Bn9wbK+sN8r9p9VvOxY+DxV7KIm9dW/JN7QcN1/QZQSwMEFAAAAAgAVLSDXeni
deKdAQAAmAEAADMAAABhc3NldHMvbWluZWNyYWZ0L3RleHR1cmVzL2l0ZW0vYXVyYTJfaXJvbl9zd29yZC5wbmcBmAFn/olQ
TkcNChoKAAAADUlIRFIAAAAgAAAAIAgGAAAAc3p69AAAAV9JREFUeF5jYBgFdAZ8bBL/6WwlA9hSGD557gaYDXMEC61cg2xJ
YEIC3BpXCweGT79eMMIE4AxqApDlyJZmZdDRATDLkS2FAXTfgwATLXyObPnEwBt4raCaA7D5HGR5/noNsAOw+Z5qAGR5fFoF
OIXDcJT8BjD70ZH/KKme6mDUcroGO6xwoWuwIxejoIRGbcvxloToJRoMoOdzUFaT/KbOoOMkiVLMEgPwlgOgMnv9ggU4zYHl
c3ItBwGi6gJsIQELBUosJ9oBIIDNEc1x7WQFOzIgOgTERCCxZe0ThxEloGhCrmJJAQTrApDPYZaDAL40QQ7A6wB0y1+9+YeR
MCnxPdbqGLmwQfY5zHKQJkK5g2wAK2RAtIqUFBzjakjiEicFwBMheio/umUR2Bxkn9MCgNMAtiwGSu20thyeBnDFKahhSY1g
xgfguQCbIyhN4WQB5IRIlgHUALQO9lGADADaB0MOGHoaOwAAAABJRU5ErkJgglBLAwQUAAAACABUtINdzPtePMYAAAAzAgAA
LAAAAGFzc2V0cy9taW5lY3JhZnQvbW9kZWxzL2l0ZW0vaXJvbl9zd29yZC5qc29urc/RigIxDAXQXwl5rt1xdFicXxEZgs3s
FGo7pJFdkfl3aUEQcdl98CWEXMLhXnEm4ajYA5585KPQqL1XPn1MFN3EwaEBVP7Rs3DGHq4Y6MLSvPigs1A7eElxyN9JHC4G
0Pk8B7rUT528uJklpziI/5q0GDWRpKQ+Rexh3xhY7RoDXXcotFDM4THc2tZAY2uajxS43u2uK9f7PBR79JL13177ylvb9cbA
xm4NlPXJ/KzafVbzsWPg8VeyiKv3VvyTe0PDZbkBUEsDBBQAAAAIAFS0g10pE0BynwEAAJoBAAA1AAAAYXNzZXRzL21pbmVj
cmFmdC90ZXh0dXJlcy9pdGVtL2F1cmEyX2dvbGRlbl9zd29yZC5wbmcBmgFl/olQTkcNChoKAAAADUlIRFIAAAAgAAAAIAgG
AAAAc3p69AAAAWFJREFUeF5jYBgFdAZ8bBL/ka1koYf9yJZ+PKPOwG/C8P/TrxeMILtp5gBkSw87scP9yW9ykwFmOc0cALIc
2VK9LgVEQJvcRAl0cDBQE8AsR7EUCtB9DwJMtLY82reQmlbgBiCfX/SQ////kj0cR8lvgLPRUz9VAT7LHx35P2o5bcCABDss
IdHVcpBlMAxK5dS2HG9BhF6iwQByIQPK50s39zM8/nSAQcdJEqWYJQbgLYhAZbbtvp84zaHUchAgqijGFhKwUCDX5zBAlANA
AJsjBGsekBXsyIAoB4AsFxOBxNZaPVaMKAFFE3IVSwogWBkhWw4C+NIEOQCvA9Atf/XmH0bCpMT3WKtj5MIGFuwgALMcxCaU
O0gBKGkAltBAvsJlOTIAqSc37jFyAXoqD770G8PntADgEMBV4lEav8QAcCLEFaeghiVNWzLIbUJsjqBHCGAAWG1Ha5/jBQNq
+YgDACIwRlDTdFtIAAAAAElFTkSuQmCCUEsDBBQAAAAIAFS0g13IzCdYxwAAADUCAAAuAAAAYXNzZXRzL21pbmVjcmFmdC9t
b2RlbHMvaXRlbS9nb2xkZW5fc3dvcmQuanNvbq3P0YoCMQwF0F8Jea7dcXRYnF9ZZAg24xRqO6SRXZH596UFQUTZffAlhFzC
4V5xJuGo2AOefOSD0Ki9Vz59TBTdxMGhAVT+0bNwxh6uGOjC0jz5oLNQOxxTcByH/J3E4WIAnc9zoEv91cmLm1lyioP446RF
qYkkJfUpYg9fjYHVrjHQdfuCC8Uc7sOtbQ00tqb5QIHr3e66cr3NfbFHL1n/7bXPvLVdbwxs7NZAWR/Mz6rdZjXvOwYeX5JF
XL234p/cGxouyy9QSwMEFAAAAAgAVLSDXTfPeS6sAQAApwEAADUAAABhc3NldHMvbWluZWNyYWZ0L3RleHR1cmVzL2l0ZW0v
YXVyYTJfY29wcGVyX3N3b3JkLnBuZwGnAVj+iVBORw0KGgoAAAANSUhEUgAAACAAAAAgCAYAAABzenr0AAABbklEQVR4XmNg
GAV0BnxsEv+RrWSih/0gS2H4UosTiiNYaOUAZJ8aTs+DW6OXOYnh068XjDABmjgAZDmypQvfXkE4AM3HcJdQC8AsR7YUBvRq
9qH4HgSomgawWV41NQyv36jmAFyWt2WvAjsAm+9BgCpRgM9yJqulDDpOkhhBDwMUhwAlllOcBii1nCIHUMNykh0AK1yoZTlR
DkAuRkGFCzUtJ5gL0Es0GEAuZED5HJTVCKV2XABvLgCV2eczJ+HUTKnlBEMABrCFBCwUyPU5DBBdEGFzxGL1SryFDDGAKAeA
LBcTgcSWdHMOhrmgaEKuYkkBBEtCZMtBAF+aIAfgdQC65a/e/MNImJT4Hms5gFzYwIIdBGCWg9iEcgfZAGS5/dw2cPtNRUoK
jtEbksi5g2zLoACeCNFT+dPaKRg+pwUAOwBXiUdp/BIDwIkQV5zCyn5iDCIXwHMBNkfQIwQwAHJCJNdXFANcqX4U0AIAAGrk
+lhhA6GxAAAAAElFTkSuQmCCUEsDBBQAAAAIAFS0g11jg1KdxwAAADUCAAAuAAAAYXNzZXRzL21pbmVjcmFmdC9tb2RlbHMv
aXRlbS9jb3BwZXJfc3dvcmQuanNvbq3P0WrDMAwF0F8Rena9NG0Yza+UEkSsLAbXDrLKVkr+fdhQKKNje+iLELqIw73hQsJR
sQc8+8ij0KS9Vz6/zRTdzMGhAVT+0otwxh5uGOjK0jz5oItQO4xpWViG/JnE4WoAnc9LoGv91dmLW1hyioP4j1mLUhNJSupT
xB6OjYHNoTHQdaeCC8UcHsO9bQ00tqZ5pMD1bg9dud7nqdiTl6z/9tpn3tZudwZ2dm+grD/M96rdZzUfOwaefiWLuHltxT+5
FzRc129QSwMEFAAAAAgAVLSDXY9zs3+lAQAAoAEAADQAAABhc3NldHMvbWluZWNyYWZ0L3RleHR1cmVzL2l0ZW0vYXVyYTJf
c3RvbmVfc3dvcmQucG5nAaABX/6JUE5HDQoaCgAAAA1JSERSAAAAIAAAACAIBgAAAHN6evQAAAFnSURBVHheY2AYBXQGfGwS
/+lsJQPYUhju7Z8GZsMcwUgr1yBb4h7gBrdm54ZdDJ9+vYDby0ILB4AsR7bUwtICxQHIgOohALMc2VIYaCxvQvE9CDBRMwSw
WX52ghReK6jmAFyWGxc8AzsAm+9BgCpRgM/yUNNMBh0nSYyghwGKQ4ASyylOA5RaTpEDqGE5yQ6AFS7UspwoByAXo6DChZqW
E8wF6CUaDCAXMqB8DspqhFI7LoA3F4DKbFDZjQtQajnBEIABbCEBCwVyfQ4DRBdE2BzRm7cQbyFDDCDKASDLxUQgsWVo44Jh
LnoVSwogWBIiWw4C+NIEOQCvA9Atf/XmH0bCpMT3WMsB5MIGFuwgALMcxCaUO0gBKGkAltBAvsJlOTIAqUduXpED4A5AT+Xn
j+zB8DktADgNYMtioNSOHOy0AmAH4IpTWNlPK8tREiE2R1CawskCoOgIDYtD6TzQHQxI92nEAgB9FuwR2FmrzgAAAABJRU5E
rkJgglBLAwQUAAAACABUtINdjLOpqsYAAAA0AgAALQAAAGFzc2V0cy9taW5lY3JhZnQvbW9kZWxzL2l0ZW0vc3RvbmVfc3dv
cmQuanNvbq3P0YoCMQwF0F8Jea7dcXRYnF8RGYLN7BRqO6SRXZH5d2lBEHHZffAlhFzC4V5xJuGo2AOefOSj0Ki9Vz59TBTd
xMGhAVT+0bNwxh6uGOjC0rz4oLNQO2RNkYf8ncThYgCdz3OgS33VyYubWXKKg/ivSQtSE0lK6lPEHvaNgdWuMdB1h2ILxRwe
w61tDTS2pvlIgevd7rpyvc9DsUcvWf/tta+8tV1vDGzs1kBZn8zPqt1nNR87Bh5/JYu4em/FP7k3NFyWG1BLAwQUAAAACABU
tINdIIBodKkBAACkAQAANQAAAGFzc2V0cy9taW5lY3JhZnQvdGV4dHVyZXMvaXRlbS9hdXJhMl93b29kZW5fc3dvcmQucG5n
AaQBW/6JUE5HDQoaCgAAAA1JSERSAAAAIAAAACAIBgAAAHN6evQAAAFrSURBVHheY2AYBXQGfGwS/5GtZKKH/SBLYXh1ixWK
Ixhp5QBknya4CMCtWbDnA8OnXy/g9rLQwgEgy5Et9XbQQnLAMRQrqR4CMMuRLYWB0JpjKL4HAaqmAWyWL5wahzeQqeYAXJbH
Zy8COwCb70GAKlGAz3JNq7UMOk6SGEEPAxSHACWWU5wGKLWcIgdQw3KSHQArXKhlOVEOQC5GQYULNS0nmAvQSzQYQC5kQPkc
lNUIpXZcAG8uAJXZoLIbF6DUcoIhAAPYQgIWCuT6HAaILoiwOaKk6jreQoYYQJQDQJaLiUBiy8uAD8Nc9CqWFECwJES2HATw
pQlyAF4HoFv+6s0/jIRJie+xlgPIhQ0s2EEAZjmITSh3kAJQ0gAsoYF8hctyZABSj9y8IgfAHYCeyrdd+IThc1oAcBrAlsVA
qR052GkFwA7AFaewsp9WlqMkQmyOoDSFkwVA0ZHnpQHuSJBlADXAgFo+4gAAP/brRRNPrBgAAAAASUVORK5CYIJQSwMEFAAA
AAgAVLSDXb82v3THAAAANQIAAC4AAABhc3NldHMvbWluZWNyYWZ0L21vZGVscy9pdGVtL3dvb2Rlbl9zd29yZC5qc29urc/R
igIxDAXQXwl5rt1xdFicX1lkCDazU6jtkEZckfl3aUEQcdl98CWEXMLhXnEm4ajYAx595IPQqL1XPn5MFN3EwaEBVP7Rk3DG
Hq4Y6MLSvPigk1A7nFNyHId8TuJwMYDO5znQpf7q5MXNLDnFQfz3pEWpiSQl9SliD1+NgdWuMdB1+4ILxRwew61tDTS2pvlA
gevd7rpyvc99sUcvWf/tta+8tV1vDGzs1kBZn8zPqt1nNR87Bh5/JYu4em/FP7k3NFyWG1BLAwQUAAAACABUtINdq81UapMB
AACOAQAAKAAAAGFzc2V0cy9taW5lY3JhZnQvdGV4dHVyZXMvaXRlbS9hcnJvdy5wbmcBjgFx/olQTkcNChoKAAAADUlIRFIA
AAAgAAAAIAgGAAAAc3p69AAAAVVJREFUeF7llr8OwVAUxi8xSMQmMXoFRrExi91rWAyGDgaLJ/ASPACbWV9DIjFJbOS7cZr2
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
mwsKASmOga164OyBGCJ8MSoCzFVouxJmcu49UWsX2KrAuOtZHcTbEMQ8lm3VO3uAWxGKKzmwrgBBlwe+bExotxC2575vQq8A
LoTggfkt50v8Z/gGydLkA1II2S4AAAAASUVORK5CYIJQSwMEFAAAAAgAVLSDXTOgSv/NAQAAyAEAADAAAABhc3NldHMvbWlu
ZWNyYWZ0L3RleHR1cmVzL2l0ZW0vZ29sZGVuX2NhcnJvdC5wbmcByAE3/olQTkcNChoKAAAADUlIRFIAAAAgAAAAIAgGAAAA
c3p69AAAAY9JREFUeF7dlz1OAzEQhbMIUVKTOyDuAE0aENegp+AMFPRInAKJJhUNJ+AINKGmpDF6oAeTYTx+m3iFxCetstk4
fvPzbCez2R8z9NTf3zsonO/t/VWaWxqkAPHT+e330IfVxVoQ+DwKakeZfFsYnK0QmTwAWxlUyAcxaQC+LcAHMWkA1hPEe6Ob
CUGUscWLg0kr0BLvFgAyx3WzWKULhuOsEdMWlFLKMAzhGDuJFX58vk+D8F7YlUY7lGxVQg8gc4BJ7D2NZjNeXK1LHR+dq9qf
jG6Bzd6KL69j3cvlPPyA2/KoFtTED0++RGomzA6mNICaAS3InMI2WzzD+0wcyBWoZW+pVSBD2ojG9h0o2QMpAELToec1042l
2YJozbO/kfHog1bvSTMAnz2xxrP3kXC2o6b7ALNvrfdW1hsFoIgrwt4TfmlLLYDp/BJTXE6xrAIhyP7urJSXp5+Lz3ikxt+M
4bkS8csDWelbJe8CM2UF8Br9kOjFmgf8mucho67pTaiaUDFZV7YxWTeiv07/ng+8NQ1ybqJnFAAAAABJRU5ErkJgglBLAwQU
AAAACABUtINd1203CkgAAABhAAAACwAAAHBhY2subWNtZXRhq1YqSEzOVrJSqFZKSS1OLsosKMnMz1OyUlByLC1KVAgoC1AI
y89MUdJRACuMT8svyk0sUbJSMDfVUVDKzcxDF0msQBaprQUAUEsDBBQAAAAIAFS0g10l22K4dwEAAHIBAAAuAAAAYXNzZXRz
L21pbmVjcmFmdC90ZXh0dXJlcy9pdGVtL2VuZGVyX3BlYXJsLnBuZwFyAY3+iVBORw0KGgoAAAANSUhEUgAAACAAAAAgCAYA
AABzenr0AAABOUlEQVR4Xu2WvwnCYBDFo4hgI3ZaWFgKNq7gBA6QJSwdwdIlHMAJXMFGyAAW2gUbwUa5hMjluC/3Liha5AeB
CCbv3d8vUdTQ8GNadfT73dFTe+72uLjf1/EYKITHg6n62DmNMmMeI7BjEg8JS85pAptoIxnwiBNkNFQmiWmAi5+uh+xCQE1U
lkCKc+LJvvT7eN8G+qK6HMEMeNM+762yS2JlwixBwWy4eN/L6DmaiSrUMQxFL4U3u2X27nVcLoeWBRpRbTzhDMjICnGC3xOe
LMAGOFJQM4FSy8AnqWVAq7nVByFgA3LOuaAUD+0EDXUKqFupa63dj0ZddTbAGSCQyJD/cOBVLJGjVncVm8exdyVzkGPZLEHe
D4l78hBxwjRAeE2g4oRZAo79SZZn6iufZJoRiUe4oeFveAGimZJLLSiq/QAAAABJRU5ErkJgglBLAwQUAAAACABUtINd74xp
8mIBAABdAQAALAAAAGFzc2V0cy9taW5lY3JhZnQvdGV4dHVyZXMvaXRlbS9lbmRlcl9leWUucG5nAV0Bov6JUE5HDQoaCgAA
AA1JSERSAAAAIAAAACAIBgAAAHN6evQAAAEkSURBVHhe7ZYhDsJAEEULAokGxwmw6HpCD8AFsJwEi8ByABJ8NZYT4EAjMZDZ
pGEYZnf+bEiK6EtqGsp/M9PublF0dLRMLyd/OBg9tefuj5v7/1wPNMHz8Vb1Pl5X4b5HBBag8FiwhERQiT4yAk84QaKxMUlM
AR6+v1ThQkAlkiOQ4Zzd4lOjPh+i70VqHNEOeNteTqtwSaxOmCNoWE7eFcrqOZpEClUgVj0F8/DNqQyXRaoLcAdkZTxYSni6
AAtwtKqRTmhkCfySLIH1rP5y0O4hwALyO+eBMjy2JmhEFyLtS0BfLimQ2hvgDhBIZchvOPBSLJHdyF2Kze3YuyRzkG3ZHAFt
JM1BwwMSTpgChFcCDSfMEXBaPZJpIhL0GNbR8Ve8AO3JjEYjF5SXAAAAAElFTkSuQmCCUEsDBBQAAAAIAFS0g127EMx0SQEA
AEQBAAAzAAAAYXNzZXRzL21pbmVjcmFmdC90ZXh0dXJlcy9pdGVtL3RvdGVtX29mX3VuZHlpbmcucG5nAUQBu/6JUE5HDQoa
CgAAAA1JSERSAAAAIAAAACAIBgAAAHN6evQAAAELSURBVHheY2AY6YCRlADgY5P4T4z6T79eEG0uCzEGggDIchkBDaKUP/nA
8J9YRzARZSINwdB0wI51+8EYBtD5pIChGQLUBERnF9JywQ2is+JoFOAsiIgt9XABdP24CiasDgBp7nV/jmF2/0lHotIfNr3F
OyWxlo5DOw0gF0bkArJDAGY5pY4g2wHIgBJH4CyIsOUCWHWMy0KPIEgiffLhBkaM4MoFJJeEhHwLcgTIATRrD8B8iQ3gk8MF
yEoD2Cwix3IQIMsB6IBcyylyAMxSSiynyAEgQKnlIEB0LgABWNbEVtaDQPFOSTBNbA4gOQSIMZgYNciAKomQEjDqAJISIQzg
ai2RGv+DAgAAwJdfinuTxxEAAAAASUVORK5CYIJQSwMEFAAAAAgAVLSDXUiEb9BrAQAAZgEAADIAAABhc3NldHMvbWluZWNy
YWZ0L3RleHR1cmVzL2l0ZW0vbmV0aGVyaXRlX2luZ290LnBuZwFmAZn+iVBORw0KGgoAAAANSUhEUgAAACAAAAAgCAYAAABz
enr0AAABLUlEQVR4Xu2WsQrCMBCGq4jgIo4KgqujDyK46ws4OvoIjo6+gLuCD+LoAwg6iovgUjkhkv7N5S6xIEi+pRTa/t9d
kiZZlkgk/oF2s5v/rA4Knw52OV1jRGqx5iZs3NsUPnG4zN/39+dV9W3VQwiFYzBiRCSZYAFX+Go7yZazPdtMX1eCBLhwg0+C
cImoBFzjTVVrg22Oj3V2vp0+c6QhTcJvq8ZwxCuA4d9UzeEUqLrlPkoCVVVN0HhL1O0HKLzfGRbeMTNbmuGIJpworAIUGLUW
UgHBwfYKEAUMWhFf1RRM4C/a2wEXnIwUzu0NwQLYFWmsseVItIAE13KvAGH+AbgaQpCqtmH3gliRkPDSKnBhn3KkroSGqwRs
uK5ox9uFajtGbJGYqisj5hCaQF7+Ya37ebyRBAAAAABJRU5ErkJgglBLAwQUAAAACABUtINd4jVhOJkBAACUAQAANAAAAGFz
c2V0cy9taW5lY3JhZnQvdGV4dHVyZXMvaXRlbS9leHBlcmllbmNlX2JvdHRsZS5wbmcBlAFr/olQTkcNChoKAAAADUlIRFIA
AAAgAAAAIAgGAAAAc3p69AAAAVtJREFUeF5jZCARSIkY/H+axotVl/SszwzP3lxgJMVIJlIU0wIMuANYyPHVql/Uczf1TCIT
jDqApCwDzoL7+PEGtrTTR5Ky4oBHAckAFArPvvz/D6KRMUyMVAMpCgFQqUdqyYcOyHbA09fnSfUsVkC2A6RFDQfWASAw2/f/
fxCmikuIAcgJEGY5jEaWI8YsGCA6CkAWnHlwnsFEwZCh0RIz/kFiIDmQGpBaYh1BlAMIWQ4D5DiCoAOItZxcR+B1ADGWdx63
xAhtUkICpwOQLceV52GWU+IIglGAC6Bbis0RxACyHIDLMnIcQVaTrNzyONhzyBbCxEgFRIXAHD9SjSUeEBUCJ58uI2giMWqw
AbwtIuSc4CVXStARyGDbo25wqQgqHfFV2XijAKQRVryCDCQWEGs5CBDVJkQOCWIAMT6HAaIcAAIwRxADCAU7MiDaATBHEOMA
SptpIwsAAE14yPF5P0veAAAAAElFTkSuQmCCUEsDBBQAAAAIAFS0g11tGlZzsgEAAK0BAAAqAAAAYXNzZXRzL21pbmVjcmFm
dC90ZXh0dXJlcy9ibG9jay9maXJlXzAucG5nAa0BUv6JUE5HDQoaCgAAAA1JSERSAAAAEAAAAIAIBgAAAAKV6SIAAAF0SURB
VHhe7ZnNcQIxDIUNQxVc0kF6SAFMONMa95w3FaSHdMAlbSQje7V+lmUZhlvmfRe8/ttd4D3LckqE/At29i0uL8sP1n3czke5
lnopa7uW99rZDryX/WzgrP2gj/f2+p5SWtbPytf3Z56kby91u+vpt3lnQoiPqhFVKWW9buQ8k65HNpTZQHt3NKEsZ9G8IPrW
sqJ12Fa8IeW+9ANCHEaqQ6xyu+Xdk3ZkKtvyPvpJogmFg6fzGieUcMfGBuID6gn0A0JWcK1H2c5UuMUHs28Sb2CRtm6CR10p
+0GhxP+odSz7HpHoB4SgH0j5HhV6/fLyHgUQHnizbgL7ZAJmLizbfsHzAo/qHwXGB4QEMp7lDFDOD6cD7eSNH4zyCKN6YY0P
amwgRPuDlqUkIPiHIKQQqS3yDSH0g2hibRv6gZ5sRMgkzX4BO+OZAtajVzCfSMgT2BxDd75gPcBLSrj7hdHAmWNt8UGNC4R6
bGr3EZan44M/pzgz7knY+sgAAAAASUVORK5CYIJQSwMEFAAAAAgAVLSDXWt8dlwfAAAAHQAAADEAAABhc3NldHMvbWluZWNy
YWZ0L3RleHR1cmVzL2Jsb2NrL2ZpcmVfMC5wbmcubWNtZXRhq1ZKzMvMTSzJzM9TsqpWSitKzE0tycxNVbIyqq0FAFBLAwQU
AAAACABUtINdRIWpD5oBAACVAQAAKgAAAGFzc2V0cy9taW5lY3JhZnQvdGV4dHVyZXMvYmxvY2svZmlyZV8xLnBuZwGVAWr+
iVBORw0KGgoAAAANSUhEUgAAABAAAACACAYAAAAClekiAAABXElEQVR4Xu2ZwVHDMBRE5Uyq4EIH6YECmHCmtdw5kwrSAx1w
oQ0yX+ab9WY/NiE39s14LMWypHhmV19frRnzv3i+f/2IK/513oMNfgZsgI2qNhcdcO9qRGbAkR52+3Z6O/Z7EOUkf0Pi+XB4
/OxTMcaMrJGyovvBGtkmqN4oD+wBFS/vT3fKZLofVFpXpGcEUbYfGAPg2s+yVXEByn/LHS19WfaO2fJ+DX0Gyg8CjhVUO/uB
MV8sxQW8nPN7s/hAdZrLv4ohenyg1vzfsGWNpwegFzD4zH5gzA0IJUs/YF+o6oFMQCBsJBzNTPsFzBUkuDcIVN1+YMytUZuO
Cmw78wMOJpaYBRgqh1iBbe0HxgjWRu7l+cJP+ldS7wFGlb1YO5spg/GdVxyPQXLEjAta47zjWLcfGEOCQfFUSlS5hml5X3pJ
MW04EJVoUM+TLmeVN8z9A58ncF7hz35wBuQBG2StgR9gAAAAAElFTkSuQmCCUEsDBBQAAAAIAFS0g11rfHZcHwAAAB0AAAAx
AAAAYXNzZXRzL21pbmVjcmFmdC90ZXh0dXJlcy9ibG9jay9maXJlXzEucG5nLm1jbWV0YatWSszLzE0syczPU7KqVkorSsxN
LcnMTVWyMqqtBQBQSwECFAMUAAAACABUtINdMeMOTaIBAACdAQAAOAAAAAAAAAAAAAAAgAEAAAAAYXNzZXRzL21pbmVjcmFm
dC90ZXh0dXJlcy9pdGVtL2F1cmEyX25ldGhlcml0ZV9zd29yZC5wbmdQSwECFAMUAAAACABUtINdl6yo1MgAAAA4AgAAMQAA
AAAAAAAAAAAAgAH4AQAAYXNzZXRzL21pbmVjcmFmdC9tb2RlbHMvaXRlbS9uZXRoZXJpdGVfc3dvcmQuanNvblBLAQIUAxQA
AAAIAFS0g13gJ/2GqAEAAKMBAAA2AAAAAAAAAAAAAACAAQ8DAABhc3NldHMvbWluZWNyYWZ0L3RleHR1cmVzL2l0ZW0vYXVy
YTJfZGlhbW9uZF9zd29yZC5wbmdQSwECFAMUAAAACABUtINdNTedF8gAAAA2AgAALwAAAAAAAAAAAAAAgAELBQAAYXNzZXRz
L21pbmVjcmFmdC9tb2RlbHMvaXRlbS9kaWFtb25kX3N3b3JkLmpzb25QSwECFAMUAAAACABUtINd6eJ14p0BAACYAQAAMwAA
AAAAAAAAAAAAgAEgBgAAYXNzZXRzL21pbmVjcmFmdC90ZXh0dXJlcy9pdGVtL2F1cmEyX2lyb25fc3dvcmQucG5nUEsBAhQD
FAAAAAgAVLSDXcz7XjzGAAAAMwIAACwAAAAAAAAAAAAAAIABDggAAGFzc2V0cy9taW5lY3JhZnQvbW9kZWxzL2l0ZW0vaXJv
bl9zd29yZC5qc29uUEsBAhQDFAAAAAgAVLSDXSkTQHKfAQAAmgEAADUAAAAAAAAAAAAAAIABHgkAAGFzc2V0cy9taW5lY3Jh
ZnQvdGV4dHVyZXMvaXRlbS9hdXJhMl9nb2xkZW5fc3dvcmQucG5nUEsBAhQDFAAAAAgAVLSDXcjMJ1jHAAAANQIAAC4AAAAA
AAAAAAAAAIABEAsAAGFzc2V0cy9taW5lY3JhZnQvbW9kZWxzL2l0ZW0vZ29sZGVuX3N3b3JkLmpzb25QSwECFAMUAAAACABU
tINdN895LqwBAACnAQAANQAAAAAAAAAAAAAAgAEjDAAAYXNzZXRzL21pbmVjcmFmdC90ZXh0dXJlcy9pdGVtL2F1cmEyX2Nv
cHBlcl9zd29yZC5wbmdQSwECFAMUAAAACABUtINdY4NSnccAAAA1AgAALgAAAAAAAAAAAAAAgAEiDgAAYXNzZXRzL21pbmVj
cmFmdC9tb2RlbHMvaXRlbS9jb3BwZXJfc3dvcmQuanNvblBLAQIUAxQAAAAIAFS0g12Pc7N/pQEAAKABAAA0AAAAAAAAAAAA
AACAATUPAABhc3NldHMvbWluZWNyYWZ0L3RleHR1cmVzL2l0ZW0vYXVyYTJfc3RvbmVfc3dvcmQucG5nUEsBAhQDFAAAAAgA
VLSDXYyzqarGAAAANAIAAC0AAAAAAAAAAAAAAIABLBEAAGFzc2V0cy9taW5lY3JhZnQvbW9kZWxzL2l0ZW0vc3RvbmVfc3dv
cmQuanNvblBLAQIUAxQAAAAIAFS0g10ggGh0qQEAAKQBAAA1AAAAAAAAAAAAAACAAT0SAABhc3NldHMvbWluZWNyYWZ0L3Rl
eHR1cmVzL2l0ZW0vYXVyYTJfd29vZGVuX3N3b3JkLnBuZ1BLAQIUAxQAAAAIAFS0g12/Nr90xwAAADUCAAAuAAAAAAAAAAAA
AACAATkUAABhc3NldHMvbWluZWNyYWZ0L21vZGVscy9pdGVtL3dvb2Rlbl9zd29yZC5qc29uUEsBAhQDFAAAAAgAVLSDXavN
VGqTAQAAjgEAACgAAAAAAAAAAAAAAIABTBUAAGFzc2V0cy9taW5lY3JhZnQvdGV4dHVyZXMvaXRlbS9hcnJvdy5wbmdQSwEC
FAMUAAAACABUtINdcEo7mNIBAADNAQAAKAAAAAAAAAAAAAAAgAElFwAAYXNzZXRzL21pbmVjcmFmdC90ZXh0dXJlcy9pdGVt
L2FwcGxlLnBuZ1BLAQIUAxQAAAAIAFS0g12E7MExzAEAAMcBAAAvAAAAAAAAAAAAAACAAT0ZAABhc3NldHMvbWluZWNyYWZ0
L3RleHR1cmVzL2l0ZW0vZ29sZGVuX2FwcGxlLnBuZ1BLAQIUAxQAAAAIAFS0g110nkWc/AEAAPcBAAA4AAAAAAAAAAAAAACA
AVYbAABhc3NldHMvbWluZWNyYWZ0L3RleHR1cmVzL2l0ZW0vYXVyYTJfZW5jaGFudGVkX2FwcGxlLnBuZ1BLAQIUAxQAAAAI
AFS0g10zoEr/zQEAAMgBAAAwAAAAAAAAAAAAAACAAagdAABhc3NldHMvbWluZWNyYWZ0L3RleHR1cmVzL2l0ZW0vZ29sZGVu
X2NhcnJvdC5wbmdQSwECFAMUAAAACABUtINd1203CkgAAABhAAAACwAAAAAAAAAAAAAAgAHDHwAAcGFjay5tY21ldGFQSwEC
FAMUAAAACABUtINdJdtiuHcBAAByAQAALgAAAAAAAAAAAAAAgAE0IAAAYXNzZXRzL21pbmVjcmFmdC90ZXh0dXJlcy9pdGVt
L2VuZGVyX3BlYXJsLnBuZ1BLAQIUAxQAAAAIAFS0g13vjGnyYgEAAF0BAAAsAAAAAAAAAAAAAACAAfchAABhc3NldHMvbWlu
ZWNyYWZ0L3RleHR1cmVzL2l0ZW0vZW5kZXJfZXllLnBuZ1BLAQIUAxQAAAAIAFS0g127EMx0SQEAAEQBAAAzAAAAAAAAAAAA
AACAAaMjAABhc3NldHMvbWluZWNyYWZ0L3RleHR1cmVzL2l0ZW0vdG90ZW1fb2ZfdW5keWluZy5wbmdQSwECFAMUAAAACABU
tINdSIRv0GsBAABmAQAAMgAAAAAAAAAAAAAAgAE9JQAAYXNzZXRzL21pbmVjcmFmdC90ZXh0dXJlcy9pdGVtL25ldGhlcml0
ZV9pbmdvdC5wbmdQSwECFAMUAAAACABUtINd4jVhOJkBAACUAQAANAAAAAAAAAAAAAAAgAH4JgAAYXNzZXRzL21pbmVjcmFm
dC90ZXh0dXJlcy9pdGVtL2V4cGVyaWVuY2VfYm90dGxlLnBuZ1BLAQIUAxQAAAAIAFS0g11tGlZzsgEAAK0BAAAqAAAAAAAA
AAAAAACAAeMoAABhc3NldHMvbWluZWNyYWZ0L3RleHR1cmVzL2Jsb2NrL2ZpcmVfMC5wbmdQSwECFAMUAAAACABUtINda3x2
XB8AAAAdAAAAMQAAAAAAAAAAAAAAgAHdKgAAYXNzZXRzL21pbmVjcmFmdC90ZXh0dXJlcy9ibG9jay9maXJlXzAucG5nLm1j
bWV0YVBLAQIUAxQAAAAIAFS0g11EhakPmgEAAJUBAAAqAAAAAAAAAAAAAACAAUsrAABhc3NldHMvbWluZWNyYWZ0L3RleHR1
cmVzL2Jsb2NrL2ZpcmVfMS5wbmdQSwECFAMUAAAACABUtINda3x2XB8AAAAdAAAAMQAAAAAAAAAAAAAAgAEtLQAAYXNzZXRz
L21pbmVjcmFmdC90ZXh0dXJlcy9ibG9jay9maXJlXzEucG5nLm1jbWV0YVBLBQYAAAAAHQAdAIgKAACbLQAAAAA=
""",
    "PvP Blood": """
UEsDBBQAAAAIAFS0g11XQ1ebqQEAAKQBAAA4AAAAYXNzZXRzL21pbmVjcmFmdC90ZXh0dXJlcy9pdGVtL2F1cmEyX25ldGhl
cml0ZV9zd29yZC5wbmcBpAFb/olQTkcNChoKAAAADUlIRFIAAAAgAAAAIAgGAAAAc3p69AAAAWtJREFUeF5jYBgFdAYqrFz/
ka1koYf9yJaGcfEwrPrG8P/O72+MILvBBC0AsqVHFijBrbBJuMcAsxwEaBICIMuRLZ2U9QqnH6keAjDLsVm66tsXFN+DABM1
gx+b5X6CYnitoJoDcFm+6T0k+LH5nmohgM/y1lNdOC2nCgBZ/mKpzv8qfjE4PqEA4f+/ueA/er6nKhh5lsOCk64+B1kGw6C4
prbleAsi9BINBpALGVA+B2U1UGpX1cnCKGgIAbzlAKjMBpXduACllhNdGWELCVgokOtzGCC6LsDmCHGTErKCHRkQ5QBw6hcV
AOs70i2EESPoVSwpgGBdgGw5COBLE+QAvA5At5zh9QeMhEmJ77FWRsiFDSzYwQBqOYhJKHeQDWCFDLjgkZJCYLSGJAzgEicF
wBMheiq3KX2H4XNaALADcJV4lMYvMQCcCHHFKahhSY1gxgfguQCbI+gRAhgAOSESE4Q0AbQO9lGADAAARBkpNJ7jsQAAAABJ
RU5ErkJgglBLAwQUAAAACABUtINdl6yo1MgAAAA4AgAAMQAAAGFzc2V0cy9taW5lY3JhZnQvbW9kZWxzL2l0ZW0vbmV0aGVy
aXRlX3N3b3JkLmpzb26tz9GKAjEMBdBfCXmu3XF0WJxfERmCzWwLtTOkkV2R+XdpQRBx2X3wJYRcwuFecSbhpNgDnkLio9Co
fVA+fXhKznN0aACVf/QsnLGHK0a6sDQvPugs1A6J1bME5SF/T+JwMYAu5DnSpb6rD+JmljylQcKX1wLVRCYlDVPCHvaNgdWu
MdB1h+ILpRwfw61tDTS2pvlIkevd7rpyvc9DsccgWf/tta+8tV1vDGzs1kBZn8zPqt1nNR87Rh5/JYu4em/FP7k3NFyWG1BL
AwQUAAAACABUtINd2PG59agBAACjAQAANgAAAGFzc2V0cy9taW5lY3JhZnQvdGV4dHVyZXMvaXRlbS9hdXJhMl9kaWFtb25k
X3N3b3JkLnBuZwGjAVz+iVBORw0KGgoAAAANSUhEUgAAACAAAAAgCAYAAABzenr0AAABaklEQVR4XmNgGAV0BiqsXP+RrWSh
h/3IlkpfvMfAoK/0/87vb4wgu2nmAGRLf3cdg/vzqb4SA8xymjkAZDmypQruEggHlKGGOTgYqAlgliNbCgPovgcBJlpb3unl
gtcKqjkAm89Blpdv2wN2ADbfUw2ALJfvv/Df/toLOD6hoANm/7+54D961qMqGLWcrsEOi0u6BjvIMhgGJTRqW463IEIv0WAA
uZCBZbUDzDsYVHWyUIpZYgDecgBUZrOWWeE0h1LLQYCoohhbSMBCgVyfwwBRDgABbI544HWBrGBHBkQ5AJz6RQXA+n6XbsOI
ElA0IVexpACCdQGy5SCAL02QA/A6AN1yhtcfMBImJb7HWh0jFzawYAcDqOUgJqHcQQpASQOwhAYOZmico1uODEDqyY17jFyA
nspZu73wWk4tAA4BXCUepfFLDAAnQlxxCmpY0rQxgdwmxOYIeoQABoDVdrT2OV4woJaPOAAAZqMzawS3cpcAAAAASUVORK5C
YIJQSwMEFAAAAAgAVLSDXTU3nRfIAAAANgIAAC8AAABhc3NldHMvbWluZWNyYWZ0L21vZGVscy9pdGVtL2RpYW1vbmRfc3dv
cmQuanNvbq3P0WrDMAwF0F8Rena9NG0Yza+UEkStLAbHDrLKVkr+fdhQKKNje+iLELqIw73hQsJRsQecfeSz0Ki9V57fJopu
4uDQACp/6UU4Yw83DHRlaZ580EWoHZynOUU35M8kDlcD6HxeAl3rs05e3MKSUxzEf0xamJpIUlKfIvZwbAxsDo2BrjsVXSjm
8BjubWugsTXNZwpc7/bQlet9noo9esn6b6995m3tdmdgZ/cGyvrDfK/afVbzsWPg8VeyiJvXVvyTe0HDdf0GUEsDBBQAAAAI
AFS0g11nahY2pwEAAKIBAAAzAAAAYXNzZXRzL21pbmVjcmFmdC90ZXh0dXJlcy9pdGVtL2F1cmEyX2lyb25fc3dvcmQucG5n
AaIBXf6JUE5HDQoaCgAAAA1JSERSAAAAIAAAACAIBgAAAHN6evQAAAFpSURBVHheY2AYBXQGKqxc/+lsJQPYUhg+ee4GmA1z
BAutXINsiXViHtyaaHMjhju/vzHCBOAMagKQ5ciWZmUk0M8BMMuRLYUBdN+DABMtfI5s+f+gELxWUM0B2HwOspxx3RqwA7D5
nmoAZHl8WgU4hcPwCQUdMPv/zQUoqZ7qYNRyugY7rHChZrATzAXIxSiocMGX2s24TzCo6mShlHSEAN6SEL1EgwH0fA7KauRY
TrAgApXZR+dPwukJWD4n13IQIKouwBYSsFCgxHKiHQAC2ByxoFiD5DhHB0SHAIOoAFivtU8chiGgaEKuYkkBROUCmOUggC9N
kAPwOgCc76E+B4PXHzASJiW+x5oLkAsbbJaDNBHKHWQDWAkHLnykpBAYR0MSlzgpAJ4I0VP50S2LUIKdFENJAeA0gC2LgVM7
NM5JMZBUAHYArjiFlf2kGkoKgOcCbI6gNIWTBZATIlkGUANQI3WPAmIBAOwYMDTlWdkdAAAAAElFTkSuQmCCUEsDBBQAAAAI
AFS0g13M+148xgAAADMCAAAsAAAAYXNzZXRzL21pbmVjcmFmdC9tb2RlbHMvaXRlbS9pcm9uX3N3b3JkLmpzb26tz9GKAjEM
BdBfCXmu3XF0WJxfERmCzewUajukkV2R+XdpQRBx2X3wJYRcwuFecSbhqNgDnnzko9CovVc+fUwU3cTBoQFU/tGzcMYerhjo
wtK8+KCzUDt4SXHI30kcLgbQ+TwHutRPnby4mSWnOIj/mrQYNZGkpD5F7GHfGFjtGgNddyi0UMzhMdza1kBja5qPFLje7a4r
1/s8FHv0kvXfXvvKW9v1xsDGbg2U9cn8rNp9VvOxY+DxV7KIq/dW/JN7Q8NluQFQSwMEFAAAAAgAVLSDXcdfIKGmAQAAoQEA
ADUAAABhc3NldHMvbWluZWNyYWZ0L3RleHR1cmVzL2l0ZW0vYXVyYTJfZ29sZGVuX3N3b3JkLnBuZwGhAV7+iVBORw0KGgoA
AAANSUhEUgAAACAAAAAgCAYAAABzenr0AAABaElEQVR4XmNgGAV0BiqsXP/pbCUD2FIY/n/JHsyGOYKFVq5BtmStsyjcGlXj
0wx3fn9jpKkDQJYjW6rXpYDwp/FrFD/DXUItALMcxVIoQPc9CDBRy2IQwGb5Sb+3eK2gmgNwWW6+SRjsAGy+pxoAWX7RQx6c
wmH4hIIOhH1zAUqqpzoYtZyuwQ4rXOga7MjFKCihUdtyvAUReokGA8iFDCifg7MaeyKDqk4WSjFLDMBbDoDK7OC9qEUnMqDU
chAgqijGFhLwUCDT5zBAlAOQi1lkoDexkaxgRwZEOQCc+kUFwPrW6rFiRC0ompCrWFIAwboA2XIQwJcmyAF4HYBuOcPrDxgJ
kxLfgwCGA5ALG1iwgwHUchCTUO4gBaCkAVhqBwczNM7RLUcGIPXkxj1GLkDPasGXfuO1nFoAHAXY8jk4tSMFO60A2AG44hTU
sKR1Ox6eCLE5gtIUThaA1Xa09jleMKCWjzgAABtAMdFpfj1AAAAAAElFTkSuQmCCUEsDBBQAAAAIAFS0g13IzCdYxwAAADUC
AAAuAAAAYXNzZXRzL21pbmVjcmFmdC9tb2RlbHMvaXRlbS9nb2xkZW5fc3dvcmQuanNvbq3P0YoCMQwF0F8Jea7dcXRYnF9Z
ZAg24xRqO6SRXZH596UFQUTZffAlhFzC4V5xJuGo2AOefOSD0Ki9Vz59TBTdxMGhAVT+0bNwxh6uGOjC0jz5oLNQOxxTcByH
/J3E4WIAnc9zoEv91cmLm1lyioP446RFqYkkJfUpYg9fjYHVrjHQdfuCC8Uc7sOtbQ00tqb5QIHr3e66cr3NfbFHL1n/7bXP
vLVdbwxs7NZAWR/Mz6rdZjXvOwYeX5JFXL234p/cGxouyy9QSwMEFAAAAAgAVLSDXbd8aOykAQAAnwEAADUAAABhc3NldHMv
bWluZWNyYWZ0L3RleHR1cmVzL2l0ZW0vYXVyYTJfY29wcGVyX3N3b3JkLnBuZwGfAWD+iVBORw0KGgoAAAANSUhEUgAAACAA
AAAgCAYAAABzenr0AAABZklEQVR4XmNgGAV0BiqsXP/pbCUD2FIYftAVBWbDHMFIK9cgWyI9owZuzdOMFoY7v7/B7WWhhQNA
liNbuvDtFbg1LmgWUj0EYJYjWwoDLtUbUHwPAkzUDAFslr+YdgmvFVRzAC7LJbL0wA7A5nsQoEoU4LNc3t+NQVUnCyPoYYDi
EKDEcorTAKWWU+QAalhOsgNghQu1LCfKAcjFKKhwoablBHMBeokGA8iFDCifg7IaodSOC+DNBaAyG1R24wKUWk4wBGAAW0jA
QoFcn8MA0QURNkccsJHCW8gQA4hyADj1iwqAzZNuzsEwF72KJQUQLAmRLQcBfGmCHIDXAeiWM7z+gJEwKfE91nIAubCBBTsY
QC0HMQnlDrIByHL7uW2Q9puUFALjaEjiEicFwBMheip/WjsFw+e0AGAH4CrxKI1fYgA4EeKKU1jZT4xB5AJ4LsDmCHqEAAZA
Tojk+opiQI3UPQqIBQBedfqe7n5D6QAAAABJRU5ErkJgglBLAwQUAAAACABUtINdY4NSnccAAAA1AgAALgAAAGFzc2V0cy9t
aW5lY3JhZnQvbW9kZWxzL2l0ZW0vY29wcGVyX3N3b3JkLmpzb26tz9FqwzAMBdBfEXp2vTRtGM2vlBJErCwG1w6yylZK/n3Y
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
Vh39STe9a98dboV7vI7HQCW8THvqZ1mRlMY8RmDHJB4SlmTFFTbRRhLwiBNkNFQmiWmAi28ux/JCQE1ESyDFOfl4+va8O58C
6yJejmAC3tgXg2F5SawkzBJUrPuj172cPUczEUPdhqHZS+HZflWOnc+3URFKgbaotj3hBOTMKnGC3xOeFGADHCmomUCpZeCT
1DKg1dxaByFgA3Kfc0EpHuoJGsFGpO0EdHFJA7GzAU6AQGaGvMOBW7FEplG3FZvHsbclc5Bj2SwBdS8ayAsiTpgGCK8JVJww
S8Cxf8meSX3ll0wzIvEINzT8DQ8yNI7oIEo0lQAAAABJRU5ErkJgglBLAwQUAAAACABUtINdFDHRuWMBAABeAQAALAAAAGFz
c2V0cy9taW5lY3JhZnQvdGV4dHVyZXMvaXRlbS9lbmRlcl9leWUucG5nAV4Bof6JUE5HDQoaCgAAAA1JSERSAAAAIAAAACAI
BgAAAHN6evQAAAElSURBVHhe7ZaxDcJADEUDEg0D0NAAoqVmGSagYAFqFqBgAsQu1LQIaChgABoKkE86YSw7/o6QQpEnpUiU
3P/nf/FdUTQ01Eyriv64031p3x2fj/B4oQ+y8LY/Un3Prqf0PGIENkDilrCEjKAm2kgEEXGCjFoxSVwDXHx6PqQLATVRGoEU
59x2k6/7y1K35cVhViBa9sGqSJfEq4QbQWY//MxYzp6jmShDjcCavRx8Pb+nsRebnhuHFQVcAUucyEYykSrABjhSUDOBUsnA
L6lkQGaurQMU2ID8z7kJZBFamI1I+xPQxSXNljUjuAKE1e04yDscuBVLZDWqtmJ3O462ZI63DxBuBLSv54NGBEQcMkBETaDi
hBsBp9YjmWZEgh7DGhr+ijfi6omTX6snEQAAAABJRU5ErkJgglBLAwQUAAAACABUtINdZTQrjkkBAABEAQAAMwAAAGFzc2V0
cy9taW5lY3JhZnQvdGV4dHVyZXMvaXRlbS90b3RlbV9vZl91bmR5aW5nLnBuZwFEAbv+iVBORw0KGgoAAAANSUhEUgAAACAA
AAAgCAYAAABzenr0AAABC0lEQVR4XmNgGOmAkZQAUGHl+k+M+ju/vxFtLgsxBoIAyPIwLh6ilK/6xvCfWEcwEWUiDcHQdEDr
qS4whgF0PilgaIYANQHR2YW0XPCF6Kw4GgU4CyJiSz1cAF0/roIJqwNAmo8sUMIwe1LWK6LSHza9Ngn3sJaOQzsNIBdG5AKy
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
2TwswKurOzID3mk8t3Y7tX4MYpzkf0jMD9+f9/cyxtzZ4sqKrgdb3DZB743xwBpQ8XG7HpTIdD2ofF2RmhHE2HpgDICxn91W
5QXo/nteaO3LsnYswvsz9CdQehBwrqDsrAfGTKzlBRzO+bpFfqAWzfCvcoieH6iY/xf27OOpAagFDM5ZD4x5A+HJUg9YF6rz
QDYgEBYSzmbmegF7BQnWBoE6tx4Y825U0VGBtgs94GRijUWCoXqIFWhrPTBGsDVzL/cXfvN/5eo9wai6F1ufRu4vMLzvEGTN
YD0wZkL1BypPVL2GObyvXaSYCw5ENRrUfNLdWfUNs37g/QTuK7ysBz9Sbvr0GD76iAAAAABJRU5ErkJgglBLAwQUAAAACABU
tINda3x2XB8AAAAdAAAAMQAAAGFzc2V0cy9taW5lY3JhZnQvdGV4dHVyZXMvYmxvY2svZmlyZV8xLnBuZy5tY21ldGGrVkrM
y8xNLMnMz1OyqlZKK0rMTS3JzE1VsjKqrQUAUEsBAhQDFAAAAAgAVLSDXVdDV5upAQAApAEAADgAAAAAAAAAAAAAAIABAAAA
AGFzc2V0cy9taW5lY3JhZnQvdGV4dHVyZXMvaXRlbS9hdXJhMl9uZXRoZXJpdGVfc3dvcmQucG5nUEsBAhQDFAAAAAgAVLSD
XZesqNTIAAAAOAIAADEAAAAAAAAAAAAAAIAB/wEAAGFzc2V0cy9taW5lY3JhZnQvbW9kZWxzL2l0ZW0vbmV0aGVyaXRlX3N3
b3JkLmpzb25QSwECFAMUAAAACABUtINd2PG59agBAACjAQAANgAAAAAAAAAAAAAAgAEWAwAAYXNzZXRzL21pbmVjcmFmdC90
ZXh0dXJlcy9pdGVtL2F1cmEyX2RpYW1vbmRfc3dvcmQucG5nUEsBAhQDFAAAAAgAVLSDXTU3nRfIAAAANgIAAC8AAAAAAAAA
AAAAAIABEgUAAGFzc2V0cy9taW5lY3JhZnQvbW9kZWxzL2l0ZW0vZGlhbW9uZF9zd29yZC5qc29uUEsBAhQDFAAAAAgAVLSD
XWdqFjanAQAAogEAADMAAAAAAAAAAAAAAIABJwYAAGFzc2V0cy9taW5lY3JhZnQvdGV4dHVyZXMvaXRlbS9hdXJhMl9pcm9u
X3N3b3JkLnBuZ1BLAQIUAxQAAAAIAFS0g13M+148xgAAADMCAAAsAAAAAAAAAAAAAACAAR8IAABhc3NldHMvbWluZWNyYWZ0
L21vZGVscy9pdGVtL2lyb25fc3dvcmQuanNvblBLAQIUAxQAAAAIAFS0g13HXyChpgEAAKEBAAA1AAAAAAAAAAAAAACAAS8J
AABhc3NldHMvbWluZWNyYWZ0L3RleHR1cmVzL2l0ZW0vYXVyYTJfZ29sZGVuX3N3b3JkLnBuZ1BLAQIUAxQAAAAIAFS0g13I
zCdYxwAAADUCAAAuAAAAAAAAAAAAAACAASgLAABhc3NldHMvbWluZWNyYWZ0L21vZGVscy9pdGVtL2dvbGRlbl9zd29yZC5q
c29uUEsBAhQDFAAAAAgAVLSDXbd8aOykAQAAnwEAADUAAAAAAAAAAAAAAIABOwwAAGFzc2V0cy9taW5lY3JhZnQvdGV4dHVy
ZXMvaXRlbS9hdXJhMl9jb3BwZXJfc3dvcmQucG5nUEsBAhQDFAAAAAgAVLSDXWODUp3HAAAANQIAAC4AAAAAAAAAAAAAAIAB
Mg4AAGFzc2V0cy9taW5lY3JhZnQvbW9kZWxzL2l0ZW0vY29wcGVyX3N3b3JkLmpzb25QSwECFAMUAAAACABUtINdOIcC9qgB
AACjAQAANAAAAAAAAAAAAAAAgAFFDwAAYXNzZXRzL21pbmVjcmFmdC90ZXh0dXJlcy9pdGVtL2F1cmEyX3N0b25lX3N3b3Jk
LnBuZ1BLAQIUAxQAAAAIAFS0g12Ms6mqxgAAADQCAAAtAAAAAAAAAAAAAACAAT8RAABhc3NldHMvbWluZWNyYWZ0L21vZGVs
cy9pdGVtL3N0b25lX3N3b3JkLmpzb25QSwECFAMUAAAACABUtINdNh7iYagBAACjAQAANQAAAAAAAAAAAAAAgAFQEgAAYXNz
ZXRzL21pbmVjcmFmdC90ZXh0dXJlcy9pdGVtL2F1cmEyX3dvb2Rlbl9zd29yZC5wbmdQSwECFAMUAAAACABUtINdvza/dMcA
AAA1AgAALgAAAAAAAAAAAAAAgAFLFAAAYXNzZXRzL21pbmVjcmFmdC9tb2RlbHMvaXRlbS93b29kZW5fc3dvcmQuanNvblBL
AQIUAxQAAAAIAFS0g10eFx4aiAEAAIMBAAAoAAAAAAAAAAAAAACAAV4VAABhc3NldHMvbWluZWNyYWZ0L3RleHR1cmVzL2l0
ZW0vYXJyb3cucG5nUEsBAhQDFAAAAAgAVLSDXWtq95bHAQAAwgEAACgAAAAAAAAAAAAAAIABLBcAAGFzc2V0cy9taW5lY3Jh
ZnQvdGV4dHVyZXMvaXRlbS9hcHBsZS5wbmdQSwECFAMUAAAACABUtINdXI1XGsABAAC7AQAALwAAAAAAAAAAAAAAgAE5GQAA
YXNzZXRzL21pbmVjcmFmdC90ZXh0dXJlcy9pdGVtL2dvbGRlbl9hcHBsZS5wbmdQSwECFAMUAAAACABUtINduHp2XPwBAAD3
AQAAOAAAAAAAAAAAAAAAgAFGGwAAYXNzZXRzL21pbmVjcmFmdC90ZXh0dXJlcy9pdGVtL2F1cmEyX2VuY2hhbnRlZF9hcHBs
ZS5wbmdQSwECFAMUAAAACABUtINd47JmKNMBAADOAQAAMAAAAAAAAAAAAAAAgAGYHQAAYXNzZXRzL21pbmVjcmFmdC90ZXh0
dXJlcy9pdGVtL2dvbGRlbl9jYXJyb3QucG5nUEsBAhQDFAAAAAgAVLSDXQ20qcFJAAAAYgAAAAsAAAAAAAAAAAAAAIABuR8A
AHBhY2subWNtZXRhUEsBAhQDFAAAAAgAVLSDXTOaPxFxAQAAbAEAAC4AAAAAAAAAAAAAAIABKyAAAGFzc2V0cy9taW5lY3Jh
ZnQvdGV4dHVyZXMvaXRlbS9lbmRlcl9wZWFybC5wbmdQSwECFAMUAAAACABUtINdFDHRuWMBAABeAQAALAAAAAAAAAAAAAAA
gAHoIQAAYXNzZXRzL21pbmVjcmFmdC90ZXh0dXJlcy9pdGVtL2VuZGVyX2V5ZS5wbmdQSwECFAMUAAAACABUtINdZTQrjkkB
AABEAQAAMwAAAAAAAAAAAAAAgAGVIwAAYXNzZXRzL21pbmVjcmFmdC90ZXh0dXJlcy9pdGVtL3RvdGVtX29mX3VuZHlpbmcu
cG5nUEsBAhQDFAAAAAgAVLSDXR60KG13AQAAcgEAADIAAAAAAAAAAAAAAIABLyUAAGFzc2V0cy9taW5lY3JhZnQvdGV4dHVy
ZXMvaXRlbS9uZXRoZXJpdGVfaW5nb3QucG5nUEsBAhQDFAAAAAgAVLSDXXQHS5CWAQAAkQEAADQAAAAAAAAAAAAAAIAB9iYA
AGFzc2V0cy9taW5lY3JhZnQvdGV4dHVyZXMvaXRlbS9leHBlcmllbmNlX2JvdHRsZS5wbmdQSwECFAMUAAAACABUtINdoNJK
GI8BAACKAQAAKgAAAAAAAAAAAAAAgAHeKAAAYXNzZXRzL21pbmVjcmFmdC90ZXh0dXJlcy9ibG9jay9maXJlXzAucG5nUEsB
AhQDFAAAAAgAVLSDXWt8dlwfAAAAHQAAADEAAAAAAAAAAAAAAIABtSoAAGFzc2V0cy9taW5lY3JhZnQvdGV4dHVyZXMvYmxv
Y2svZmlyZV8wLnBuZy5tY21ldGFQSwECFAMUAAAACABUtINda2lSrooBAACFAQAAKgAAAAAAAAAAAAAAgAEjKwAAYXNzZXRz
L21pbmVjcmFmdC90ZXh0dXJlcy9ibG9jay9maXJlXzEucG5nUEsBAhQDFAAAAAgAVLSDXWt8dlwfAAAAHQAAADEAAAAAAAAA
AAAAAIAB9SwAAGFzc2V0cy9taW5lY3JhZnQvdGV4dHVyZXMvYmxvY2svZmlyZV8xLnBuZy5tY21ldGFQSwUGAAAAAB0AHQCI
CgAAYy0AAAAA
""",
}
NEW_PACKS = {
    "Aura Dark 3D": "Aura-Dark-3D.zip",
    "Aura Noir White 3D": "Aura-Noir-White-3D.zip",
    "Aura New Year 3D": "Aura-New-Year-3D.zip",
    "Haron 1": "Aura-Haron-1.zip",
    "Haron 2": "Aura-Haron-2.zip",
    "TTxofmeno RR1": "Aura-TTxofmeno-RR1.zip",
    "Aura Swords 3D": "Aura-Swords-3D.zip",
}
PACK_CHOICES = ("Aura", *PVP_PACKS, *NEW_PACKS, "Выключен")


def build_pack(name):
    """PvP-пак это основной пак Aura, поверх которого заменена часть текстур."""
    base = base64.b64decode(WEAPONS_DATA)
    if name not in PVP_PACKS:
        return base
    files = {}
    for blob in (base, base64.b64decode(PVP_PACKS[name])):
        with zipfile.ZipFile(io.BytesIO(blob)) as archive:
            files.update({n: archive.read(n) for n in archive.namelist()})
    result = io.BytesIO()
    with zipfile.ZipFile(result, "w", zipfile.ZIP_DEFLATED) as archive:
        for n, content in files.items():
            archive.writestr(n, content)
    return result.getvalue()


SKIN_PARTS = (
    ((4, 0), (8, 8), 8, 8), ((4, 8), (20, 20), 8, 12), ((0, 8), (44, 20), 4, 12),
    ((12, 8), (36, 52), 4, 12), ((4, 20), (4, 20), 4, 12), ((8, 20), (20, 52), 4, 12),
    ((4, 0), (40, 8), 8, 8),  # слой шляпы
)


def draw_skin(canvas, image, scale):
    """Рисует персонажа спереди из развёртки скина 64x64 (или старой 64x32)."""
    canvas.delete("all")
    factor = max(image.width() // 64, 1)
    old_format = image.height() * 2 == image.width()
    for (dx, dy), (sx, sy), w, h in SKIN_PARTS:
        if old_format and sy >= 32:
            sx, sy = (44, 20) if dx == 12 else (4, 20)
        for y in range(h):
            for x in range(w):
                px, py = (sx + x) * factor, (sy + y) * factor
                try:
                    if image.transparency_get(px, py):
                        continue
                except (AttributeError, tk.TclError):
                    pass
                color = image.get(px, py)
                if isinstance(color, str):
                    color = tuple(map(int, color.split()))
                left, top = 10 + (dx + x) * scale, 10 + (dy + y) * scale
                canvas.create_rectangle(
                    left, top, left + scale, top + scale, fill="#%02x%02x%02x" % tuple(color[:3]), outline=""
                )


class AuraLauncher:
    def __init__(self, root):
        self.root = root
        self.root.title(f"Aura Client {APP_VERSION}")
        self.root.geometry("1000x720")
        self.root.minsize(900, 680)
        self.root.configure(bg=BG_COLOR)
        self.root.resizable(True, True)
        self.fullscreen = False
        self.root.bind("<F11>", self._toggle_fullscreen)
        self.root.bind("<Escape>", self._exit_fullscreen)
        icon_path = os.path.join(DATA_DIR, "aura.ico")
        try:
            # чтобы на панели задач была иконка лаунчера, а не Python
            ctypes.windll.shell32.SetCurrentProcessExplicitAppUserModelID("AuraLauncher")
        except (AttributeError, OSError):
            pass
        try:
            icon = base64.b64decode(ICON_DATA)
            old = b""
            if os.path.isfile(icon_path):
                with open(icon_path, "rb") as f:
                    old = f.read()
            if old != icon:
                with open(icon_path, "wb") as f:
                    f.write(icon)
            if IS_WIN:
                self.root.iconbitmap(default=icon_path)
        except (OSError, tk.TclError):
            pass

        self.pulse_phase = 0.0
        self.is_low_pc_mode = tk.BooleanVar(value=False)
        self.account_type_var = tk.StringVar(value="Офлайн")
        settings = self._load_settings()
        self.ram_var = tk.IntVar(value=max(1, min(12, settings["ram"])))
        self.auto_ram_var = tk.BooleanVar(value=settings["auto_ram"])
        self.perf_mods_var = tk.BooleanVar(value=settings["perf_mods"])
        self.hw_tune_var = tk.BooleanVar(value=settings["hw_tune_v2"])
        self.perf_preset = settings["perf_preset"] if settings["perf_preset"] in ("auto", "weak", "mid", "strong") else "auto"
        self.performance_mode = settings["performance_mode"] if settings["performance_mode"] in ("maximum", "balanced", "battery", "custom") else "balanced"
        self.gfx_on_var = tk.BooleanVar(value=settings["gfx_on"])
        self.gfx_auto_var = tk.BooleanVar(value=settings["gfx_auto"])
        self.gfx_render_var = tk.IntVar(value=max(2, min(32, settings["gfx_render"])))
        self.gfx_sim_var = tk.IntVar(value=max(5, min(32, settings["gfx_sim"])))
        self.gfx_nograss_var = tk.BooleanVar(value=settings["gfx_nograss"])
        self.gfx_noanim_var = tk.BooleanVar(value=settings["gfx_noanim"])
        self.gfx_misc_var = tk.BooleanVar(value=settings["gfx_misc"])
        self.hw = None
        self.hw_plan = ("mid", MAX_RAM_GB, MAX_RAM_GB)
        self.hw_label = None
        self.auto_ram_chk = None
        self.hw_tune = True
        self.gfx = self._gfx_settings()
        self.weapons_var = tk.BooleanVar(value=settings["weapons"])
        self.profile_window = None
        self.pack_var = tk.StringVar(value=settings["pack"] if settings["pack"] in PACK_CHOICES else "Aura")
        self.ram_scale = None
        os.makedirs(CLEAN_MC_DIR, exist_ok=True)
        self.mc_dir = CLEAN_MC_DIR
        self.mc_ver_var = tk.StringVar(value=settings["mc_version"] if settings["mc_version"] in MC_VERSIONS else MC_VERSION)
        self.mc_ver = self.mc_ver_var.get()
        self.profile = game_profiles.clean_name(settings["profile"]) or ""
        self.profiles_path = os.path.join(DATA_DIR, "profiles.json")
        self.accounts = self._load_accounts()
        unlocked = achievements.unlocked_colors(self._journal_load())
        self.accent = unlocked.get(self._load_extra_settings().get("play_color"), ACCENT_BASE)

        home_page.set_theme(self._load_extra_settings().get("theme"))
        rounded.install(self.root)
        self.build_ui()
        self._restore_modrinth_version_selection()
        self._apply_auto_ram()
        threading.Thread(target=self._detect_hw_bg, daemon=True).start()
        self._maximize()
        self._refresh_account_dropdown()
        self.animate_pulse()
        self._start_task("Проверка файлов игры...", self._import_legacy_files)

    def _maximize(self):
        """Открывает окно развёрнутым на весь экран."""
        try:
            self.root.state("zoomed")
        except tk.TclError:
            try:
                self.root.attributes("-zoomed", True)  # Linux
            except tk.TclError:
                pass

    def _toggle_fullscreen(self, _event=None):
        self.fullscreen = not self.fullscreen
        self.root.attributes("-fullscreen", self.fullscreen)

    def _exit_fullscreen(self, _event=None):
        self.fullscreen = False
        self.root.attributes("-fullscreen", False)

    def _detect_hw_bg(self):
        info = detect_hardware()
        self.hw = info
        self.hw_plan = hardware_plan(info)
        try:
            self.root.after(0, self._show_hw)
        except Exception:
            pass

    def _show_hw(self):
        if not self.hw:
            return
        tier, rec, cap = self.hw_plan
        tier = self._tier()
        gpu = self.hw["gpu"] or "видеокарта не определена"
        if self.hw_label is not None and self.hw_label.winfo_exists():
            self.hw_label.config(text=f"{gpu}\nПамять {self.hw['ram']:.0f} ГБ, ядер {self.hw['cores']}: "
                                      f"{TIER_NAMES[tier]}, игре дадим {rec} ГБ")
        if self.ram_scale is not None and self.ram_scale.winfo_exists():
            self.ram_scale.config(to=cap)
        if self.ram_var.get() > cap:
            self.ram_var.set(cap)
        if self.auto_ram_chk is not None and self.auto_ram_chk.winfo_exists():
            self.auto_ram_chk.config(text=f"Автоматически ({rec} ГБ)")
        if getattr(self, "home_hw_label", None) is not None and self.home_hw_label.winfo_exists():
            self.home_hw_label.config(
                text=f"{TIER_NAMES[tier]}  •  {self.hw['ram']:.0f} ГБ RAM  •  {self.hw['cores']} ядер\n"
                     f"{gpu}"
            )
        if tier == "weak":
            self.is_low_pc_mode.set(True)
        self._apply_auto_ram()

    def _set_performance_mode(self, _event=None):
        """Переключает общий режим лаунчера, не удаляя пользовательские настройки."""
        labels = {"Максимальная производительность": "maximum", "Максимальная": "maximum",
                  "Сбалансированный": "balanced", "Стабильная": "balanced",
                  "Экономия ресурсов": "battery", "Пользовательский": "custom",
                  "Производительная": "strong"}
        self.performance_mode = labels.get(self.performance_mode_var.get(), "balanced")
        if self.performance_mode == "maximum":
            self.perf_preset = "strong"
            self.preset_var.set("Мощный ПК")
            self.is_low_pc_mode.set(False)
        elif self.performance_mode == "balanced":
            self.perf_preset = "auto"
            self.preset_var.set("Авто")
            self.is_low_pc_mode.set(False)
        elif self.performance_mode == "battery":
            self.perf_preset = "weak"
            self.preset_var.set("Слабый ПК")
            self.is_low_pc_mode.set(True)
        elif self.performance_mode == "strong":
            self.perf_preset = "mid"
            self.preset_var.set("Средний ПК")
            self.is_low_pc_mode.set(False)
        self._save_settings()
        self._show_hw()
        self._refresh_home_perf_buttons()
        if self.performance_mode == "custom":
            self._set_status("Пользовательский режим: игровые настройки не менялись.", "#B79CFF")
            return
        try:
            # Сразу применяем выбранный профиль к options.txt, меняя только параметры графики.
            # Настройки управления, звука и интерфейса игрока остаются нетронутыми.
            self._tune_options()
            self._set_status(
                f"Режим применён: {TIER_NAMES[self._tier()]}. Перезапусти игру, если она уже открыта.",
                "#4ADE80",
            )
        except OSError as exc:
            self._set_status(f"Не удалось применить режим к игре: {exc}", "#F87171")

    def _restore_settings_backup(self):
        """Восстанавливает предыдущую копию настроек; перезапуск применит её полностью."""
        backup_path = SETTINGS_FILE + ".bak"
        if not os.path.isfile(backup_path):
            messagebox.showinfo("Aura Client", "Резервной копии настроек пока нет.")
            return
        if messagebox.askyesno("Aura Client", "Восстановить предыдущую копию настроек? Перезапусти лаунчер после этого."):
            try:
                shutil.copy2(backup_path, SETTINGS_FILE)
                messagebox.showinfo("Aura Client", "Настройки восстановлены. Перезапусти лаунчер.")
            except OSError as exc:
                messagebox.showerror("Aura Client", f"Не удалось восстановить настройки: {exc}")

    def _tier(self):
        """Уровень настроек: выбранный вручную или определённый по железу."""
        return self.perf_preset if self.perf_preset in TIER_OPTIONS else self.hw_plan[0]

    def _set_preset(self, _event=None):
        names = {"Авто": "auto", "Слабый ПК": "weak", "Средний ПК": "mid", "Мощный ПК": "strong"}
        self.perf_preset = names.get(self.preset_var.get(), "auto")
        self.performance_mode = "custom"
        if hasattr(self, "performance_mode_var"):
            self.performance_mode_var.set("Пользовательский")
        if hasattr(self, "gfx_auto_label"):
            self._gfx_changed(save=False)
        self._save_settings()
        self._show_hw()
        self._refresh_home_perf_buttons()

    def _effective_ram(self, manual, auto):
        return self.hw_plan[1] if auto and self.hw else (MAX_RAM_GB if auto else manual)

    def _jvm_args(self, ram):
        """Только лимит памяти: лишние флаги сборщика мусора FPS не добавляли, а на некоторых ПК снижали."""
        return [f"-Xmx{ram}G"]

    def _tune_options(self):
        """Правит options.txt под железо, остальные настройки игрока не трогает."""
        self._write_options(TIER_OPTIONS[self._tier()])

    def _write_options(self, values):
        """Атомарно меняет в options.txt только переданные ключи."""
        path = os.path.join(self.game_dir, "options.txt")
        os.makedirs(self.game_dir, exist_ok=True)
        lines = []
        original_mode = None
        if os.path.isfile(path):
            original_mode = os.stat(path).st_mode
            with open(path, "r", encoding="utf-8") as f:
                lines = f.read().splitlines()
        done = set()
        for i, line in enumerate(lines):
            key = line.split(":", 1)[0]
            if key in values:
                lines[i] = f"{key}:{values[key]}"
                done.add(key)
        lines += [f"{k}:{v}" for k, v in values.items() if k not in done]
        temporary = path + ".aura-tmp"
        try:
            with open(temporary, "w", encoding="utf-8", newline="\n") as f:
                f.write("\n".join(lines) + "\n")
                f.flush()
                os.fsync(f.fileno())
            if original_mode is not None:
                os.chmod(temporary, original_mode)
            os.replace(temporary, path)
        finally:
            if os.path.exists(temporary):
                os.remove(temporary)

    def _gfx_settings(self):
        return {"gfx_on": self.gfx_on_var.get(), "gfx_auto": self.gfx_auto_var.get(),
                "gfx_render": self.gfx_render_var.get(), "gfx_sim": self.gfx_sim_var.get(),
                "gfx_nograss": self.gfx_nograss_var.get(), "gfx_noanim": self.gfx_noanim_var.get(),
                "gfx_misc": self.gfx_misc_var.get()}

    def _gfx_values(self, gfx):
        """Итоговые значения options.txt: в авто-режиме дальность выбирает лаунчер по железу."""
        values = dict(TIER_OPTIONS[self._tier()])
        if not gfx["gfx_auto"]:
            values["renderDistance"] = str(gfx["gfx_render"])
            values["simulationDistance"] = str(max(5, min(gfx["gfx_sim"], gfx["gfx_render"] + 4)))
        if gfx["gfx_misc"]:
            values.update(MISC_OPTIONS)
        return values

    def _apply_graphics(self, gfx):
        """Применяет страницу «Графика»: options.txt, пак без травы, анимации Sodium Extra."""
        self._write_options(self._gfx_values(gfx))
        packs_dir = os.path.join(self.game_dir, "resourcepacks")
        os.makedirs(packs_dir, exist_ok=True)
        lite = os.path.join(packs_dir, LITE_PACK_NAME)
        if gfx["gfx_nograss"]:
            with open(lite, "wb") as f:
                f.write(build_lite_pack())
        elif os.path.isfile(lite):
            os.remove(lite)
        options = os.path.join(self.game_dir, "options.txt")
        with open(options, "r", encoding="utf-8") as f:
            lines = f.read().splitlines()
        entry = "file/" + LITE_PACK_NAME
        for i, line in enumerate(lines):
            if line.startswith("resourcePacks:"):
                try:
                    packs = json.loads(line.split(":", 1)[1])
                except ValueError:
                    break
                packs = [p for p in packs if p != entry] + ([entry] if gfx["gfx_nograss"] else [])
                lines[i] = "resourcePacks:" + json.dumps(packs, ensure_ascii=False, separators=(",", ":"))
        with open(options, "w", encoding="utf-8") as f:
            f.write("\n".join(lines) + "\n")
        self._apply_sodium_extra(gfx["gfx_noanim"])

    def _apply_sodium_extra(self, off):
        """Выключает анимацию воды, лавы, огня и портала в конфиге Sodium Extra (если он стоит)."""
        cfg_dir = os.path.join(self.game_dir, "config")
        path = os.path.join(cfg_dir, "sodium-extra-options.json")
        data = {}
        if os.path.isfile(path):
            try:
                with open(path, "r", encoding="utf-8") as f:
                    data = json.load(f)
            except (OSError, ValueError):
                return
        elif not off:
            return
        section = data.setdefault("animation_settings", {})
        if not isinstance(section, dict):
            return
        for key in SODIUM_EXTRA_ANIM:
            section[key] = not off
        os.makedirs(cfg_dir, exist_ok=True)
        with open(path, "w", encoding="utf-8") as f:
            json.dump(data, f, indent=2)

    def _tune_now(self):
        def work():
            if not self.hw:
                self.hw = detect_hardware()
                self.hw_plan = hardware_plan(self.hw)
            tier, rec, _cap = self.hw_plan
            tier = self._tier()
            error = None
            try:
                self._tune_options()
            except OSError as exc:
                error = exc

            def done():
                self._show_hw()
                self.auto_ram_var.set(True)
                self._apply_auto_ram()
                self._save_settings()
                if error:
                    self._set_status(f"Не удалось записать настройки игры: {error}", "#F87171")
                else:
                    self._set_status(f"Подобрано под железо: {TIER_NAMES[tier]}, {rec} ГБ", "#4ADE80")
            self.root.after(0, done)
        self._set_status("Определяю железо...", "#38BDF8")
        threading.Thread(target=work, daemon=True).start()

    def _apply_auto_ram(self):
        auto = self.auto_ram_var.get()
        if auto:
            self.ram_var.set(self.hw_plan[1])
        if self.ram_scale is not None and self.ram_scale.winfo_exists():
            self.ram_scale.config(state="disabled" if auto else "normal")

    @property
    def game_dir(self):
        """Папка игры: у каждой версии Minecraft свои моды, настройки и ресурспаки."""
        if self.profile:
            path = os.path.join(self.mc_dir, "instances", "profiles", self.profile, self.mc_ver)
            os.makedirs(path, exist_ok=True)
            return path
        if self.mc_ver == MC_VERSION:
            return self.mc_dir
        path = os.path.join(self.mc_dir, "instances", self.mc_ver)
        os.makedirs(path, exist_ok=True)
        return path

    def _modrinth_profile_info(self, profile=None, mc_version=None):
        """Metadata for a locally imported Modrinth profile, if the active instance has one."""
        profile = self.profile if profile is None else profile
        mc_version = self.mc_ver if mc_version is None else mc_version
        if not profile or not mc_version:
            return None
        game_root = os.path.join(self.mc_dir, "instances", "profiles", profile, mc_version)
        marker = os.path.join(game_root, MRPACK_MARKER)
        if os.path.islink(marker) or not os.path.isfile(marker):
            return None
        try:
            if os.path.getsize(marker) > 1024 * 1024:
                return None
            with open(marker, "r", encoding="utf-8") as stream:
                data = json.load(stream)
            if (not isinstance(data, dict) or data.get("format") != 1
                    or data.get("minecraft_version") != mc_version
                    or not isinstance(data.get("profile_id"), str)
                    or not data["profile_id"].startswith("fabric-loader-")):
                return None
            return data
        except (OSError, ValueError, TypeError):
            return None

    def _restore_modrinth_version_selection(self):
        """Selects the exact Fabric Loader version recorded by an imported Modrinth profile."""
        if not hasattr(self, "version_var"):
            return
        info = self._modrinth_profile_info()
        if info:
            self.version_var.set(info["profile_id"])

    def _is_fabric_for(self, name, mc=None):
        return "fabric" in name.lower() and name.endswith("-" + (mc or self.mc_ver))

    def _load_settings(self):
        settings = {"ram": MAX_RAM_GB, "auto_ram": True, "perf_mods": True, "hw_tune_v2": False, "perf_preset": "auto", "performance_mode": "balanced", "gfx_on": True, "gfx_auto": True, "gfx_render": 8, "gfx_sim": 6, "gfx_nograss": False, "gfx_noanim": True, "gfx_misc": True, "weapons": True, "pack": "Aura", "mc_version": MC_VERSION, "profile": ""}
        try:
            with open(SETTINGS_FILE, "r", encoding="utf-8") as f:
                saved = json.load(f)
            for key, default in list(settings.items()):
                if type(saved.get(key)) is type(default):
                    settings[key] = saved[key]
        except (OSError, ValueError, AttributeError):
            pass
        return settings

    def _save_settings(self):
        data = {
            "ram": self.ram_var.get(),
            "auto_ram": self.auto_ram_var.get(),
            "perf_mods": self.perf_mods_var.get(),
            "hw_tune_v2": self.hw_tune_var.get(),
            "perf_preset": self.perf_preset,
            "performance_mode": self.performance_mode,
            **self._gfx_settings(),
            "weapons": self.weapons_var.get(),
            "pack": self.pack_var.get(),
            "mc_version": self.mc_ver,
            "profile": self.profile,
        }
        if self.profile:
            path = os.path.join(DATA_DIR, "profiles.json")
            saved = game_profiles.load(path)
            if self.profile in saved:
                saved[self.profile] = {key: data[key] for key in game_profiles.KEYS}
                try:
                    game_profiles.save(path, saved)
                except OSError as exc:
                    print("Не удалось сохранить профиль:", exc)
        tmp_path = SETTINGS_FILE + ".tmp"
        backup_path = SETTINGS_FILE + ".bak"
        try:
            if os.path.isfile(SETTINGS_FILE):
                try:
                    shutil.copy2(SETTINGS_FILE, backup_path)
                except OSError as backup_error:
                    print("Не удалось обновить резервную копию настроек:", backup_error)
            with open(tmp_path, "w", encoding="utf-8") as f:
                json.dump(data, f, ensure_ascii=False, indent=2)
            os.replace(tmp_path, SETTINGS_FILE)
        except OSError as exc:
            try:
                if os.path.isfile(tmp_path):
                    os.remove(tmp_path)
            except OSError:
                pass
            self._set_status(f"Не удалось сохранить настройки: {exc}", "#F87171")

    def _apply_perf_mods(self, enabled):
        """Выключенный мод переименовывается в .disabled, и Fabric его не загружает."""
        if self._modrinth_profile_info():
            return  # Файлы внешней Modrinth-сборки не меняем настройкой буста Aura.
        mods_dir = os.path.join(self.game_dir, "mods")
        if not os.path.isdir(mods_dir):
            return
        for name in os.listdir(mods_dir):
            # More Culling требует Cloth Config и дублирует Entity Culling, поэтому при бусте его отключаем
            if enabled and name.lower().startswith("moreculling") and name.endswith(".jar"):
                path = os.path.join(mods_dir, name)
                os.replace(path, path + ".disabled")
                continue
            if not name.lower().startswith(PERF_PREFIXES):
                continue
            path = os.path.join(mods_dir, name)
            if not enabled and name.endswith(".jar"):
                os.replace(path, path + ".disabled")
            elif enabled and name.endswith(".jar.disabled"):
                os.replace(path, path[: -len(".disabled")])

    def _toggle_perf_mods(self):
        self._save_settings()
        try:
            self._apply_perf_mods(self.perf_mods_var.get())
            state = "включены" if self.perf_mods_var.get() else "выключены"
            self._set_status(f"Буст FPS (моды) {state}", "#4ADE80")
        except OSError as exc:
            self._set_status(f"Закрой игру и попробуй снова: {exc}", "#F87171")

    def _apply_weapons(self, enabled):
        """Кладёт ресурспак в игру и включает его в options.txt (или убирает)."""
        if self._modrinth_profile_info():
            return  # Не подмешиваем Aura-пак в настройки импортированной сборки.
        packs_dir = os.path.join(self.game_dir, "resourcepacks")
        os.makedirs(packs_dir, exist_ok=True)
        path = os.path.join(packs_dir, WEAPONS_NAME)
        chosen = self.pack_var.get() if threading.current_thread() is threading.main_thread() else self.pack_name
        new_zip = NEW_PACKS.get(chosen) if enabled else None
        entry = "file/" + (new_zip or WEAPONS_NAME)
        if new_zip:
            # паки вроде Aura Dark 3D лежат внутри мода: достаём нужный в папку игры
            if os.path.isfile(path):
                os.remove(path)
            self._extract_new_pack(new_zip, packs_dir)
        elif enabled:
            with open(path, "wb") as f:
                f.write(build_pack(chosen))
        elif os.path.isfile(path):
            os.remove(path)
        for old in OLD_PACKS:
            if os.path.isfile(os.path.join(packs_dir, old)):
                os.remove(os.path.join(packs_dir, old))
        options = os.path.join(self.game_dir, "options.txt")
        if not os.path.isfile(options):
            return  # появится после первого запуска игры
        with open(options, "r", encoding="utf-8") as f:
            lines = f.read().splitlines()
        for i, line in enumerate(lines):
            if line.startswith("resourcePacks:"):
                try:
                    packs = json.loads(line.split(":", 1)[1])
                except ValueError:
                    return
                stale = {"file/" + WEAPONS_NAME, *("file/" + n for n in NEW_PACKS.values()),
                         *("file/" + old for old in OLD_PACKS)}
                # последний в списке имеет приоритет, поэтому перекрывает и старые текстуры мода
                packs = [p for p in packs if p not in stale] + ([entry] if enabled else [])
                lines[i] = "resourcePacks:" + json.dumps(packs, ensure_ascii=False, separators=(",", ":"))
        with open(options, "w", encoding="utf-8") as f:
            f.write("\n".join(lines) + "\n")

    def _extract_new_pack(self, zip_name, packs_dir):
        """Достаёт ресурспак из встроенного в мод набора (aura_packs) в папку resourcepacks."""
        mods_dir = os.path.join(self.game_dir, "mods")
        jars = []
        if os.path.isdir(mods_dir):
            for name in os.listdir(mods_dir):
                match = re.fullmatch(r"aura-client-(\d+)\.(\d+)\.(\d+)\.jar", name)
                if match:
                    jars.append((tuple(map(int, match.groups())), os.path.join(mods_dir, name)))
        if not jars:
            return
        with zipfile.ZipFile(max(jars)[1]) as archive:
            try:
                data = archive.read("aura_packs/" + zip_name)
            except KeyError:
                return
        target = os.path.join(packs_dir, zip_name)
        if not (os.path.isfile(target) and os.path.getsize(target) == len(data)):
            with open(target, "wb") as f:
                f.write(data)

    def _toggle_weapons(self):
        self._save_settings()
        try:
            self._apply_weapons(self.pack_var.get() != "Выключен")
            self._set_status("Ресурспак применится при запуске игры", "#4ADE80")
        except OSError as exc:
            self._set_status(f"Закрой игру и попробуй снова: {exc}", "#F87171")

    def _load_friends(self):
        try:
            with open(FRIENDS_FILE, "r", encoding="utf-8") as f:
                return [n for n in json.load(f) if isinstance(n, str)]
        except (OSError, ValueError, TypeError):
            return []

    def _save_friends(self, friends):
        try:
            with open(FRIENDS_FILE, "w", encoding="utf-8") as f:
                json.dump(friends, f, ensure_ascii=False)
        except OSError as exc:
            self._set_status(f"Не удалось сохранить друзей: {exc}", "#F87171")

    def _show_skin(self, nick, canvas, caption):
        """Скачивает скин с Ely.by в фоне и рисует его."""
        self.wanted_skin = nick
        caption.config(text=f"{nick}: загружаю скин...")

        def finish(data, error):
            if not canvas.winfo_exists() or self.wanted_skin != nick:
                return
            canvas.delete("all")
            if data is None:
                caption.config(text=f"{nick}: {error}")
                return
            try:
                draw_skin(canvas, tk.PhotoImage(data=base64.b64encode(data)), 6)
                caption.config(text=nick)
            except (tk.TclError, ValueError):
                caption.config(text=f"{nick}: не удалось прочитать скин")

        def worker():
            data, error = None, ""
            try:
                req = urllib.request.Request(
                    SKIN_URL.format(urllib.parse.quote(nick)), headers={"User-Agent": USER_AGENT}
                )
                with urllib.request.urlopen(req, timeout=15) as resp:
                    data = resp.read()
            except Exception:
                error = "скин не найден или нет сети"
            self.root.after(0, lambda: finish(data, error))

        threading.Thread(target=worker, daemon=True).start()

    def open_profile(self):
        self.show_page("profile")

    def _build_profile(self):
        page = tk.Frame(self.root, bg=PAGE_BG, highlightthickness=0)
        card = self._card(page)
        card.pack(fill="x", padx=22, pady=22)
        self._caption(card, "ПРОФИЛЬ  /  АККАУНТЫ").pack(anchor="w", padx=18, pady=(16, 8))
        tk.Label(card, text="Выбери аккаунт, с которого будешь заходить в Minecraft.",
                 font=("Segoe UI", 9), fg="#A99BC8", bg=CARD_BG).pack(anchor="w", padx=18, pady=(0, 14))

        # Скрытое внутреннее поле хранит выбранный ник для команды запуска Minecraft.
        self.nick_entry = tk.Entry(self.root)
        self.nick_entry.insert(0, "Player")
        account_select_row = tk.Frame(card, bg=CARD_BG)
        account_select_row.pack(fill="x", padx=18, pady=(0, 10))
        self.account_avatar_label = tk.Label(
            account_select_row, text="A", width=3, height=2,
            font=("Segoe UI", 12, "bold"), fg="#D8C8FF", bg="#22243A")
        self.account_avatar_label.pack(side="left", padx=(0, 10))
        self.account_combo = AuraCombo(
            account_select_row, state="readonly", font=("Segoe UI", 10), width=36)
        self.account_combo.pack(side="left", fill="x", expand=True, ipady=3)
        self.account_combo.bind("<<ComboboxSelected>>", self._on_account_selected)
        self._account_avatar_request = 0
        self._account_avatar_image = None

        actions = tk.Frame(card, bg=CARD_BG)
        actions.pack(fill="x", padx=18, pady=(0, 8))
        self.account_type_menu = AuraCombo(
            actions, textvariable=self.account_type_var,
            values=("Офлайн", "Ely.by"), state="readonly",
            width=12, font=("Segoe UI", 9, "bold"))
        self.account_type_menu.pack(side="left")
        self._small_button(actions, "＋  Добавить аккаунт",
                           self.add_or_login_account, bg="#6B32E8").pack(side="left", padx=8)
        self._small_button(actions, "Удалить",
                           self.delete_selected_account, bg="#2A1B24",
                           fg="#FCA5A5").pack(side="right")
        self.profile_account_note = tk.Label(
            card, text="Аккаунты сохраняются на этом компьютере.",
            font=("Segoe UI", 8), fg="#8F86B8", bg=CARD_BG)
        self.profile_account_note.pack(anchor="w", padx=18, pady=(2, 4))
        self.account_count_label = tk.Label(
            card, text="Сохранено аккаунтов: 0",
            font=("Segoe UI", 8), fg="#8F86B8", bg=CARD_BG)
        self.account_count_label.pack(anchor="w", padx=18, pady=(0, 10))
        shortcuts = tk.Frame(card, bg=CARD_BG)
        shortcuts.pack(fill="x", padx=18, pady=(0, 16))
        self._small_button(shortcuts, "Открыть скины",
                           lambda: self.show_page("skins"), bg="#22243A").pack(side="left")
        self._small_button(shortcuts, "Открыть друзей",
                           lambda: self.show_page("friends"), bg="#22243A").pack(side="left", padx=8)
        return page

    def _build_skins(self):
        page = tk.Frame(self.root, bg=PAGE_BG, highlightthickness=0)
        card = self._card(page)
        card.pack(fill="x", padx=22, pady=22)
        self._caption(card, "СКИНЫ").pack(anchor="w", padx=18, pady=(16, 8))
        body = tk.Frame(card, bg=CARD_BG)
        body.pack(fill="x", padx=18, pady=(0, 16))
        preview = tk.Frame(body, bg=CARD_BG)
        preview.pack(side="left", padx=(0, 24))
        self.skin_caption = tk.Label(preview, text="Твой скин",
                                     font=("Segoe UI", 9, "bold"), fg=TEXT_COLOR, bg=CARD_BG)
        self.skin_caption.pack(pady=(0, 6))
        self.skin_canvas = tk.Canvas(preview, width=150, height=250,
                                     bg="#0A0B14", highlightthickness=0)
        self.skin_canvas.pack()
        controls = tk.Frame(body, bg=CARD_BG)
        controls.pack(side="left", fill="x", expand=True, pady=12)
        preset_row = tk.Frame(card, bg=CARD_BG)
        preset_row.pack(fill="x", padx=18, pady=(0, 14))
        tk.Label(preset_row, text="Готовые скины для просмотра:", font=("Segoe UI", 9, "bold"),
                 fg="#C7B7EA", bg=CARD_BG).pack(anchor="w", pady=(0, 6))
        preset_buttons = tk.Frame(preset_row, bg=CARD_BG)
        preset_buttons.pack(anchor="w")
        for preset_name in ("Steve", "Alex", "Notch", "jeb_"):
            self._small_button(
                preset_buttons, preset_name,
                lambda name=preset_name: self._show_skin(name, self.skin_canvas, self.skin_caption),
                bg="#22243A").pack(side="left", padx=(0, 7))
        self._small_button(
            controls, "Показать скин аккаунта",
            lambda: self._show_skin(self.nick_entry.get().strip() or "Player",
                                    self.skin_canvas, self.skin_caption),
            bg="#22243A").pack(anchor="w", pady=4)
        self._small_button(
            controls, "Загрузить PNG-скин",
            lambda: self._choose_skin(self.skin_canvas, self.skin_caption),
            bg="#6B32E8").pack(anchor="w", pady=4)
        self._small_button(
            controls, "Убрать свой скин",
            lambda: self._remove_skin(self.skin_canvas, self.skin_caption),
            bg="#2A1B24", fg="#FCA5A5").pack(anchor="w", pady=4)
        self._small_button(
            controls, "Открыть Ely.by",
            lambda: webbrowser.open(SKIN_SITE)).pack(anchor="w", pady=4)
        tk.Label(controls, text="Поддерживается PNG 64×64. Локальный скин Aura применяется в игре.",
                 font=("Segoe UI", 8), fg="#8F86B8", bg=CARD_BG,
                 wraplength=360, justify="left").pack(anchor="w", pady=(12, 0))
        return page

    def _refresh_skin_page(self):
        if not hasattr(self, "skin_canvas") or not self.skin_canvas.winfo_exists():
            return
        if not self._show_own_skin(self.skin_canvas, self.skin_caption):
            self._show_skin(self.nick_entry.get().strip() or "Player",
                            self.skin_canvas, self.skin_caption)

    def _build_friends(self):
        page = tk.Frame(self.root, bg=PAGE_BG, highlightthickness=0)
        card = self._card(page)
        card.pack(fill="both", expand=True, padx=22, pady=22)
        self._caption(card, "ДРУЗЬЯ").pack(anchor="w", padx=18, pady=(16, 4))
        tk.Label(
            card,
            text="Добавляй игроков по никнейму. Сейчас список хранится локально; "
                 "онлайн, время в игре и сервер станут доступны только после подключения общего сервиса друзей.",
            font=("Segoe UI", 8), fg="#A99BC8", bg=CARD_BG,
            wraplength=680, justify="left"
        ).pack(anchor="w", padx=18, pady=(0, 12))
        add_row = tk.Frame(card, bg=CARD_BG)
        add_row.pack(fill="x", padx=18, pady=(0, 10))
        self.friend_entry = AuraEntry(add_row, bg="#0B0E15", fg=TEXT_COLOR,
                                      insertbackground=TEXT_COLOR, font=("Segoe UI", 10), width=30)
        self.friend_entry.pack(side="left", fill="x", expand=True, ipady=2)
        self.friend_entry.bind("<Return>", lambda _e: self._add_friend_from_entry())
        self._small_button(add_row, "＋  Добавить друга",
                           self._add_friend_from_entry, bg="#6B32E8").pack(side="left", padx=(8, 0))
        columns = ("status", "played", "server")
        tree = ttk.Treeview(card, columns=columns, show="tree headings",
                            style="Aura.Treeview", height=12, selectmode="browse")
        tree.heading("#0", text="Игрок", anchor="w")
        tree.column("#0", width=220, minwidth=140, stretch=True, anchor="w")
        for key, title, width in (
            ("status", "Статус", 150), ("played", "Время в игре", 125), ("server", "Сервер", 170)
        ):
            tree.heading(key, text=title, anchor="w")
            tree.column(key, width=width, minwidth=85, stretch=True, anchor="w")
        tree.pack(fill="both", expand=True, padx=18, pady=(0, 8))
        self.friends_tree = tree
        footer = tk.Frame(card, bg=CARD_BG)
        footer.pack(fill="x", padx=18, pady=(0, 14))
        self.friends_count_label = tk.Label(footer, text="0 друзей",
                                            font=("Segoe UI", 8), fg="#8F86B8", bg=CARD_BG)
        self.friends_count_label.pack(side="left")
        self._small_button(footer, "Удалить выбранного",
                           self._remove_selected_friend, bg="#2A1B24",
                           fg="#FCA5A5").pack(side="right")
        self._refresh_friends_page()
        return page

    def _refresh_friends_page(self):
        if not hasattr(self, "friends_tree") or not self.friends_tree.winfo_exists():
            return
        self.friends_tree.delete(*self.friends_tree.get_children())
        friends = self._load_friends()
        for index, name in enumerate(friends):
            self.friends_tree.insert(
                "", "end", iid=f"friend-{index}",
                text=name, values=("Не подключено", "—", "—")
            )
        if hasattr(self, "friends_count_label") and self.friends_count_label.winfo_exists():
            self.friends_count_label.config(text=f"{len(friends)} друзей")

    def _add_friend_from_entry(self):
        name = self.friend_entry.get().strip()
        if not re.fullmatch(r"[A-Za-z0-9_]{3,16}", name):
            if name:
                messagebox.showwarning("Друзья", "Ник: 3–16 символов, латиница, цифры и _", parent=self.root)
            return
        friends = self._load_friends()
        if name.lower() in (friend.lower() for friend in friends):
            self._set_status(f"{name} уже есть в списке друзей", SUBTEXT_COLOR)
            return
        friends.append(name)
        self._save_friends(friends)
        self.friend_entry.delete(0, tk.END)
        self._refresh_friends_page()
        self._set_status(f"Добавлен друг: {name}", "#4ADE80")

    def _remove_selected_friend(self):
        selection = self.friends_tree.selection()
        if not selection:
            return
        item = self.friends_tree.item(selection[0])
        name = item.get("text", "")
        friends = [friend for friend in self._load_friends() if friend != name]
        self._save_friends(friends)
        self._refresh_friends_page()

    def _import_legacy_files(self):
        """Переносит игровые файлы из .minecraft в папку Aura без перезаписи файлов профиля."""
        marker = os.path.join(self.mc_dir, ".imported")
        if not os.path.exists(marker) and os.path.isdir(LEGACY_MC_DIR):
            for name in ("versions", "libraries", "assets", "runtime"):
                src = os.path.join(LEGACY_MC_DIR, name)
                if os.path.isdir(src):
                    shutil.copytree(src, os.path.join(self.mc_dir, name), dirs_exist_ok=True,
                                    ignore=shutil.ignore_patterns(".git", "__pycache__"))
            open(marker, "w").close()

        # Отдельный маркер для контента: старый маркер .imported мог быть создан
        # до того, как Aura начала переносить моды и визуальные пакеты.
        content_marker = os.path.join(self.mc_dir, ".aura_content_imported_v1")
        if not os.path.exists(content_marker) and os.path.isdir(LEGACY_MC_DIR) and self.mc_ver == MC_VERSION:
            legacy_versions = os.path.join(LEGACY_MC_DIR, "versions")
            has_matching_fabric = False
            if os.path.isdir(legacy_versions):
                try:
                    has_matching_fabric = any(
                        self._is_fabric_for(name, self.mc_ver) for name in os.listdir(legacy_versions)
                    )
                except OSError:
                    has_matching_fabric = False

            folders = ["resourcepacks", "shaderpacks"]
            # Моды переносятся только при наличии Fabric-профиля той же версии,
            # чтобы не подмешивать несовместимые моды в другой игровой профиль.
            if has_matching_fabric:
                folders.insert(0, "mods")

            imported = 0
            for name in folders:
                src = os.path.join(LEGACY_MC_DIR, name)
                if not os.path.isdir(src):
                    continue
                destination = os.path.join(self.game_dir, name)
                os.makedirs(destination, exist_ok=True)
                try:
                    destination_has_files = next(os.scandir(destination), None) is not None
                except OSError:
                    destination_has_files = True
                # Если в профиле Aura уже есть файлы, оставляем его без изменений.
                if destination_has_files:
                    continue
                shutil.copytree(src, destination, dirs_exist_ok=True,
                                ignore=shutil.ignore_patterns(".git", "__pycache__"))
                for _root, _dirs, files in os.walk(destination):
                    imported += len(files)

            with open(content_marker, "w", encoding="utf-8") as marker_file:
                marker_file.write("done\\n")
            self.root.after(0, self._refresh_modpack_lists)

        self.root.after(0, self._refresh_versions)

        # Если приложение или ПК выключились во время импорта/восстановления,
        # возвращаем файлы к состоянию из последней полной резервной копии.
        recovery = recover_prepared_transactions(self.game_dir)
        for error in recovery["errors"]:
            message = "Не удалось автоматически восстановить транзакцию Aura: " + str(error)
            print(message)
            try:
                with open(os.path.join(DATA_DIR, "aura_recovery.log"), "a", encoding="utf-8") as recovery_log:
                    recovery_log.write(time.strftime("%Y-%m-%d %H:%M:%S") + " " + message + "\\n")
            except OSError:
                pass
        recovery_note = "Готов к запуску"
        if recovery["transactions"]:
            recovery_note = (
                f"После прерывания автоматически восстановлено операций: "
                f"{len(recovery['transactions'])}, файлов: {recovery['files']}."
            )
        elif recovery["errors"]:
            recovery_note = (
                "Не все аварийные копии удалось проверить; подробности в aura_recovery.log."
            )

        # На первом запуске автоматически загружаем выбранную версию Minecraft
        # и подготавливаем Fabric. Для уже установленной игры повторной загрузки нет.
        game_note = self._ensure_selected_game_ready()
        return f"{recovery_note} {game_note}"

    def _ensure_selected_game_ready(self):
        """Автоматически устанавливает Minecraft и Fabric для выбранной версии."""
        version = str(self.mc_ver or MC_VERSION).strip()
        safe_version = re.sub(r"[^A-Za-z0-9._-]", "_", version)
        marker = os.path.join(self.mc_dir, f".aura_setup_{safe_version}.done")
        version_dir = os.path.join(self.mc_dir, "versions", version)
        metadata_path = os.path.join(version_dir, f"{version}.json")
        jar_path = os.path.join(version_dir, f"{version}.jar")

        # Первый запуск этой версии: полная штатная установка проверит также
        # библиотеки и ассеты, а не только основной client.jar.
        if not os.path.isfile(marker) or not (
            os.path.isfile(metadata_path) and os.path.isfile(jar_path)
        ):
            self.root.after(0, lambda: self._set_status(
                f"Первая установка Minecraft {version}...", "#38BDF8"
            ))
            callback = self._progress_callback()
            callback["setStatus"](f"Скачивание Minecraft {version}")
            minecraft_launcher_lib.install.install_minecraft_version(
                version, self.mc_dir, callback=callback
            )

        # Проверяем SHA-1 основного файла и восстанавливаем его, если он повреждён.
        self._verify_base_game_files()

        fabric_versions = [
            item for item in self._installed_versions()
            if self._is_fabric_for(item, version) and not self._loader_too_old(item)
        ]
        selected_fabric = None
        for candidate in reversed(fabric_versions):
            valid, _reason = self._verify_fabric_profile_files(candidate)
            if valid:
                selected_fabric = candidate
                break

        if selected_fabric is None:
            self.root.after(0, lambda: self._set_status(
                f"Установка Fabric для Minecraft {version}...", "#38BDF8"
            ))
            selected_fabric = self._install_fabric_files()
            valid, reason = self._verify_fabric_profile_files(selected_fabric)
            if not valid:
                raise RuntimeError(f"Fabric не прошёл проверку после установки: {reason}")

        # Маркер записывается только после успешной проверки игры и Fabric.
        os.makedirs(self.mc_dir, exist_ok=True)
        with open(marker, "w", encoding="utf-8") as marker_file:
            marker_file.write(f"Minecraft {version}\\nFabric {selected_fabric}\\n")

        self.root.after(0, lambda selected=selected_fabric: (
            self._refresh_versions(), self.version_var.set(selected)
        ))
        return f"Minecraft {version} и Fabric готовы к запуску ({selected_fabric})."

    def _start_task(self, text, func, on_complete=None, on_error=None):
        """Выполняет долгую задачу в фоне и блокирует кнопки на это время."""
        self.perf_mods = self.perf_mods_var.get()
        self.hw_tune = self.hw_tune_var.get()
        self.gfx = self._gfx_settings()
        self.auto_ram = self.auto_ram_var.get()
        self.pack_name = self.pack_var.get()
        self.task_busy = True
        self._set_busy(True)
        self._set_status(text, "#38BDF8")

        def worker():
            try:
                result = func()
                def success():
                    self._finish_task(result, "#4ADE80")
                    if on_complete:
                        on_complete(result)
                self.root.after(0, success)
            except Exception as exc:
                message = f"Ошибка: {exc}"
                error_details = traceback.format_exc()

                def failure(error=exc, details=error_details, status_message=message):
                    # Полный отчёт сохраняется отдельно: в собранном лаунчере
                    # консоль обычно скрыта, поэтому traceback иначе не виден.
                    try:
                        os.makedirs(DATA_DIR, exist_ok=True)
                        with open(ERROR_LOG_FILE, "a", encoding="utf-8") as error_log:
                            error_log.write(
                                "\n" + "=" * 72 + "\n"
                                + time.strftime("%Y-%m-%d %H:%M:%S") + "\n"
                                + f"Задача: {text}\n"
                                + details
                            )
                    except OSError:
                        pass

                    self._finish_task(status_message, "#F87171")
                    messagebox.showerror(
                        "Aura — произошла ошибка",
                        f"{error}\n\n"
                        "Подробный отчёт сохранён в файл:\n"
                        f"{ERROR_LOG_FILE}",
                    )
                    if on_error:
                        on_error(error)

                self.root.after(0, failure)

        threading.Thread(target=worker, daemon=True).start()

    def _set_mod_card_status(self, slug, text, color="#C4A5FF"):
        widgets = getattr(self, "mod_card_widgets", {}).get(slug, {})
        status = widgets.get("status")
        install = widgets.get("install")
        if status is not None and status.winfo_exists():
            status.config(text=text, fg=color)
        if install is not None and install.winfo_exists():
            install.config(state="disabled" if text in ("Скачивание…", "Проверка…") else "normal")

    def _download_project_file(self, url, label, timeout=120):
        """Скачивает HTTPS-файл, контролируя размер и полноту ответа."""
        if not isinstance(url, str) or not url.startswith("https://"):
            raise RuntimeError("Разрешена загрузка файлов только по HTTPS")
        request = urllib.request.Request(url, headers={"User-Agent": USER_AGENT})
        max_size = 512 * 1024 * 1024
        with urllib.request.urlopen(request, timeout=timeout) as response:
            final_url = response.geturl()
            if not final_url.startswith("https://"):
                raise RuntimeError("Сервер перенаправил загрузку на небезопасный адрес")
            raw_length = response.headers.get("Content-Length")
            try:
                total = int(raw_length) if raw_length else 0
            except (TypeError, ValueError):
                total = 0
            if total < 0 or total > max_size:
                raise RuntimeError("Размер загружаемого файла превышает безопасный лимит 512 МБ")
            chunks = []
            received = 0
            started = time.time()
            while True:
                chunk = response.read(256 * 1024)
                if not chunk:
                    break
                received += len(chunk)
                if received > max_size:
                    raise RuntimeError("Загружаемый файл превышает безопасный лимит 512 МБ")
                chunks.append(chunk)
                if total:
                    percent = min(100, int(received * 100 / total))
                    self.root.after(0, lambda p=percent: self._set_progress(p))
                text = downloads.file_status(label, received, total, time.time() - started)
                self.root.after(0, lambda message=text: self._set_status(message, "#38BDF8"))
            if not received:
                raise RuntimeError("Сервер вернул пустой файл")
            if total and received != total:
                raise RuntimeError(
                    f"Загрузка прервалась: получено {received} из {total} байт"
                )
        return b"".join(chunks)

    def _finish_task(self, text, color):
        self.task_busy = False
        self._set_busy(False)
        self._set_progress(0)
        self._set_status(text, color)

    def _set_busy(self, busy):
        state = "disabled" if busy else "normal"
        for button in (getattr(self, "play_btn", None), getattr(self, "home_download_btn", None), getattr(self, "install_btn", None), getattr(self, "login_btn", None)):
            if button is not None:
                button.config(state=state)
        # Пока идёт установка, блокируем все карточки, чтобы не запустить
        # параллельные загрузки в одну и ту же папку игры.
        for widgets in getattr(self, "mod_card_widgets", {}).values():
            install = widgets.get("install")
            if install is not None and install.winfo_exists():
                install.config(state="disabled" if busy else "normal")

    def _installed_versions(self):
        root_dir = os.path.join(self.mc_dir, "versions")
        if not os.path.isdir(root_dir):
            return []
        return sorted(
            name for name in os.listdir(root_dir)
            if os.path.isfile(os.path.join(root_dir, name, f"{name}.json"))
        )

    def _refresh_versions(self):
        home_page.refresh(self)
        versions = self._installed_versions()
        self.version_combo["values"] = versions
        if self.version_var.get() not in versions:
            fabric = [v for v in versions if self._is_fabric_for(v)]
            self.version_var.set((fabric or versions or [""])[-1])

    def _progress_callback(self):
        state = {"max": 0, "text": "", "last": -1, "start": time.time()}

        def show(value):
            percent = int(value * 100 / state["max"]) if state["max"] else 0
            if percent != state["last"]:
                state["last"] = percent
                left = downloads.remaining(value, state["max"], time.time() - state["start"])
                message = f"{state['text']} {min(percent, 100)}%" + (f", {left}" if left else "")
                self.root.after(0, lambda: (self._set_status(message, "#38BDF8"),
                                            self._set_progress(percent)))

        return {
            "setStatus": lambda text: state.update(text=text),
            "setMax": lambda value: state.update(max=value, last=-1, start=time.time()),
            "setProgress": show,
        }

    def _find_java(self, version):
        """Java, подходящая версии; None, если пусть решает библиотека."""
        try:
            info = minecraft_launcher_lib.runtime.get_version_runtime_information(version, self.mc_dir)
            if info:
                return minecraft_launcher_lib.runtime.get_executable_path(info["name"], self.mc_dir)
        except Exception:
            pass
        return None


    def _ensure_java_runtime(self, version):
        """Находит, проверяет и при необходимости переустанавливает подходящую Java."""
        mc_version = str(getattr(self, "mc_ver", "1.21.11"))
        required_major = java_major_for_minecraft(mc_version)

        errors = []
        runtime_name = None
        bundled = None

        def check_java(executable):
            try:
                if not executable or not os.path.isfile(executable):
                    return False, "исполняемый файл отсутствует"
                result = subprocess.run(
                    [executable, "-version"], stdout=subprocess.PIPE,
                    stderr=subprocess.STDOUT, text=True, timeout=10,
                    creationflags=getattr(subprocess, "CREATE_NO_WINDOW", 0),
                )
                output = result.stdout or ""
                match = re.search(r'version\s+"(?:1\.)?(\d+)', output)
                if result.returncode == 0 and match and int(match.group(1)) >= required_major:
                    return True, output.splitlines()[0] if output.splitlines() else "OK"
                actual = int(match.group(1)) if match else "неизвестна"
                return False, f"обнаружена Java {actual}, требуется Java {required_major}+"
            except (OSError, subprocess.SubprocessError) as exc:
                return False, str(exc)

        try:
            info = minecraft_launcher_lib.runtime.get_version_runtime_information(version, self.mc_dir)
            if info and info.get("name"):
                runtime_name = info["name"]
                try:
                    bundled = minecraft_launcher_lib.runtime.get_executable_path(runtime_name, self.mc_dir)
                except Exception as exc:
                    errors.append(f"встроенная Java: {exc}")
                if bundled:
                    valid, details = check_java(bundled)
                    if valid:
                        return bundled
                    errors.append(f"встроенная Java: {details}")

                # Если встроенная Java повреждена или слишком старая, запускаем штатное восстановление.
                try:
                    self.root.after(0, lambda: self._set_status(
                        "Восстановление встроенной Java...", "#38BDF8"
                    ))
                    minecraft_launcher_lib.runtime.install_jvm_runtime(
                        runtime_name, self.mc_dir, callback=self._progress_callback()
                    )
                    repaired = minecraft_launcher_lib.runtime.get_executable_path(runtime_name, self.mc_dir)
                    valid, details = check_java(repaired)
                    if valid:
                        return repaired
                    errors.append(f"после восстановления: {details}")
                except Exception as exc:
                    errors.append(f"не удалось переустановить встроенную Java: {exc}")
        except Exception as exc:
            errors.append(f"не удалось определить Java для игры: {exc}")

        system_java = shutil.which("java")
        if system_java:
            valid, details = check_java(system_java)
            if valid:
                return system_java
            errors.append(f"системная Java: {details}")

        details = "; ".join(errors) if errors else "Java не найдена"
        raise RuntimeError(
            f"Для Minecraft {mc_version} требуется Java {required_major} или новее. "
            f"Лаунчер не смог подготовить подходящую Java ({details})."
        )
    def _verify_base_game_files(self):
        """Проверяет основной client.jar Minecraft по SHA-1 из официального version JSON.

        Восстанавливает только файлы базовой версии игры. Миры, настройки,
        ресурспаки и прочее содержимое gameDirectory не удаляются.
        """
        version_dir = os.path.join(self.mc_dir, "versions", self.mc_ver)
        metadata_path = os.path.join(version_dir, f"{self.mc_ver}.json")
        jar_path = os.path.join(version_dir, f"{self.mc_ver}.jar")
        expected_sha1 = None
        metadata_ok = False

        try:
            with open(metadata_path, "r", encoding="utf-8") as f:
                metadata = json.load(f)
            client = metadata.get("downloads", {}).get("client", {})
            expected_sha1 = client.get("sha1")
            metadata_ok = (
                isinstance(expected_sha1, str)
                and re.fullmatch(r"[0-9a-fA-F]{40}", expected_sha1) is not None
                and isinstance(client.get("url"), str)
                and client["url"].startswith("https://")
            )
        except (OSError, ValueError, AttributeError, TypeError):
            metadata_ok = False

        jar_ok = False
        if metadata_ok and os.path.isfile(jar_path):
            digest = hashlib.sha1()
            try:
                with open(jar_path, "rb") as f:
                    for chunk in iter(lambda: f.read(1024 * 1024), b""):
                        digest.update(chunk)
                jar_ok = digest.hexdigest().lower() == expected_sha1.lower()
            except OSError:
                jar_ok = False

        if metadata_ok and jar_ok:
            return False

        self.root.after(0, lambda: self._set_status(
            f"Проверка Minecraft {self.mc_ver}: восстановление файлов...", "#38BDF8"
        ))

        # Повреждённый JAR не удаляем безвозвратно: сохраняем диагностическую копию.
        if os.path.isfile(jar_path) and not jar_ok:
            stamp = time.strftime("%Y%m%d-%H%M%S")
            damaged_path = jar_path + f".corrupt-{stamp}"
            try:
                os.replace(jar_path, damaged_path)
            except OSError:
                # Установщик ниже попробует исправить файл штатным способом.
                pass

        # Если метаданные отсутствуют или повреждены, сохраняем их перед переустановкой.
        if not metadata_ok and os.path.isfile(metadata_path):
            stamp = time.strftime("%Y%m%d-%H%M%S")
            try:
                os.replace(metadata_path, metadata_path + f".broken-{stamp}")
            except OSError:
                pass

        callback = self._progress_callback()
        minecraft_launcher_lib.install.install_minecraft_version(
            self.mc_ver, self.mc_dir, callback=callback
        )

        # Повторная проверка после установки: не продолжаем запуск с неверным JAR.
        try:
            with open(metadata_path, "r", encoding="utf-8") as f:
                repaired = json.load(f)
            repaired_sha1 = repaired["downloads"]["client"]["sha1"]
            if not isinstance(repaired_sha1, str) or re.fullmatch(r"[0-9a-fA-F]{40}", repaired_sha1) is None:
                raise RuntimeError("Официальные метаданные Minecraft не содержат корректную SHA-1")
            if not os.path.isfile(jar_path):
                raise RuntimeError("Minecraft не восстановил client.jar")
            digest = hashlib.sha1()
            with open(jar_path, "rb") as f:
                for chunk in iter(lambda: f.read(1024 * 1024), b""):
                    digest.update(chunk)
            if digest.hexdigest().lower() != str(repaired_sha1).lower():
                raise RuntimeError("Проверка SHA-1 не пройдена после восстановления Minecraft")
        except (OSError, ValueError, KeyError, TypeError) as exc:
            raise RuntimeError(f"Не удалось проверить файлы Minecraft {self.mc_ver}: {exc}") from exc
        return True

    def _install_fabric_files(self):
        callback = self._progress_callback()
        callback["setStatus"](f"Установка Fabric {self.mc_ver}")
        minecraft_launcher_lib.install.install_minecraft_version(self.mc_ver, self.mc_dir, callback=callback)
        minecraft_launcher_lib.fabric.install_fabric(
            self.mc_ver, self.mc_dir, callback=callback, java=self._find_java(self.mc_ver)
        )
        found = [
            v for v in self._installed_versions()
            if self._is_fabric_for(v) and not self._loader_too_old(v)
        ]
        if not found:
            raise RuntimeError("Fabric не установился")
        self.root.after(0, self._refresh_versions)
        return found[-1]

    def _verify_fabric_profile_files(self, version):
        """Проверяет JSON-профиля Fabric и его библиотечные JAR по метаданным."""
        profile_path = os.path.join(self.mc_dir, "versions", version, f"{version}.json")
        try:
            with open(profile_path, "r", encoding="utf-8") as f:
                profile = json.load(f)
            if not isinstance(profile, dict) or profile.get("inheritsFrom") != self.mc_ver:
                return False, "неверная или повреждённая привязка к версии Minecraft"
            libraries = profile.get("libraries")
            if not isinstance(libraries, list):
                return False, "в профиле отсутствует список библиотек"

            for library in libraries:
                if not isinstance(library, dict):
                    return False, "неверная запись библиотеки"
                artifact = library.get("downloads", {}).get("artifact")
                if not isinstance(artifact, dict):
                    continue
                relative = artifact.get("path")
                if not isinstance(relative, str) or not relative or os.path.isabs(relative):
                    return False, "неверный путь библиотеки"
                normalized = os.path.normpath(relative)
                if normalized == os.pardir or normalized.startswith(os.pardir + os.sep):
                    return False, "небезопасный путь библиотеки"
                path = os.path.join(self.mc_dir, "libraries", normalized)
                if not os.path.isfile(path):
                    return False, f"отсутствует библиотека {os.path.basename(path)}"
                expected = artifact.get("sha1")
                if expected is not None and (
                    not isinstance(expected, str) or re.fullmatch(r"[0-9a-fA-F]{40}", expected) is None
                ):
                    return False, f"некорректная контрольная сумма {os.path.basename(path)}"
                if isinstance(expected, str):
                    digest = hashlib.sha1()
                    try:
                        with open(path, "rb") as jar:
                            for chunk in iter(lambda: jar.read(1024 * 1024), b""):
                                digest.update(chunk)
                    except OSError:
                        return False, f"не удалось прочитать {os.path.basename(path)}"
                    if digest.hexdigest().lower() != expected.lower():
                        return False, f"повреждена библиотека {os.path.basename(path)}"
            return True, ""
        except (OSError, ValueError, TypeError):
            return False, "не удалось прочитать JSON-профиль Fabric"

    def _ensure_fabric_profile_files(self, version):
        """Проверяет профиль Fabric; при повреждении переустанавливает его один раз."""
        valid, reason = self._verify_fabric_profile_files(version)
        if valid:
            return version
        self.root.after(0, lambda: self._set_status(
            f"Восстановление Fabric: {reason}...", "#38BDF8"
        ))
        repaired = self._install_fabric_files()
        valid, reason = self._verify_fabric_profile_files(repaired)
        if not valid:
            raise RuntimeError(f"Не удалось восстановить Fabric: {reason}")
        return repaired

    def _loader_too_old(self, version):
        """True, если в профиле стоит Fabric Loader старее, чем нужен Aura Client."""
        try:
            with open(os.path.join(self.mc_dir, "versions", version, f"{version}.json"), encoding="utf-8") as f:
                libraries = json.load(f).get("libraries", [])
            for library in libraries:
                if library.get("name", "").startswith("net.fabricmc:fabric-loader:"):
                    numbers = re.findall(r"\d+", library["name"].split(":")[2])[:3]
                    return tuple(map(int, numbers)) < MIN_LOADER
        except (OSError, ValueError):
            pass
        return False

    def _install_client(self, mods_dir):
        """Ставит самый новый aura-client: рядом с лаунчером, в mods или встроенный."""
        # кнопка «Мод Aura: выкл»: прячем мод под .disabled, Fabric его не загрузит
        enabled = self._load_extra_settings().get("aura_mod", True)
        for name in os.listdir(mods_dir):
            if not name.startswith("aura-client"):
                continue
            path = os.path.join(mods_dir, name)
            if not enabled and name.endswith(".jar"):
                os.replace(path, path + ".disabled")
            elif enabled and name.endswith(".jar.disabled"):
                os.replace(path, path[:-len(".disabled")])
        if not enabled:
            return True
        found = {}
        # третья папка: файлы, вшитые внутрь .exe
        # имя aura-client-1.2.0.jar это 1.21.11, а aura-client-1.2.0+1.21.4.jar это 1.21.4
        for folder in (mods_dir, BASE_DIR, getattr(sys, "_MEIPASS", BASE_DIR)):
            for name in os.listdir(folder):
                match = re.fullmatch(r"aura-client-(\d+)\.(\d+)\.(\d+)(?:\+(\d+\.\d+(?:\.\d+)?))?\.jar", name)
                if match and (match.group(4) or MC_VERSION) == self.mc_ver:
                    found[tuple(map(int, match.groups()[:3]))] = os.path.join(folder, name)
        if not found and self.mc_ver != MC_VERSION:
            for name in os.listdir(mods_dir):
                if name.startswith("aura-client") and name.endswith(".jar"):
                    os.remove(os.path.join(mods_dir, name))
            return False
        if not found:
            return False
        source = found[max(found)]
        target = os.path.join(mods_dir, os.path.basename(source))
        if os.path.abspath(source) != os.path.abspath(target):
            shutil.copy2(source, target)
        for name in os.listdir(mods_dir):
            if name.startswith("aura-client") and name.endswith(".jar") and name != os.path.basename(target):
                os.remove(os.path.join(mods_dir, name))
        return True

    def _export_for_mod(self):
        """Передаёт моду список друзей."""
        config_dir = os.path.join(self.game_dir, "config")
        os.makedirs(config_dir, exist_ok=True)
        with open(os.path.join(config_dir, "aura_friends.json"), "w", encoding="utf-8") as f:
            json.dump(self._load_friends(), f, ensure_ascii=False)

    def _choose_skin(self, canvas, caption):
        path = filedialog.askopenfilename(
            parent=self.root, title="Выбери скин", filetypes=[("Скин PNG", "*.png")]
        )
        if not path:
            return
        try:
            with open(path, "rb") as f:
                header = f.read(24)
            size = (int.from_bytes(header[16:20], "big"), int.from_bytes(header[20:24], "big"))
            if header[:8] != b"\x89PNG\r\n\x1a\n" or size != (64, 64):
                raise ValueError("нужна картинка PNG размером 64x64")
            config_dir = os.path.join(self.game_dir, "config")
            os.makedirs(config_dir, exist_ok=True)
            shutil.copy2(path, os.path.join(config_dir, "aura_skin.png"))
            self._show_own_skin(canvas, caption)
            self._set_status("Скин сохранён, перезапусти игру", "#4ADE80")
        except (OSError, ValueError, tk.TclError) as exc:
            messagebox.showwarning("Скин", f"Не удалось: {exc}", parent=self.root)

    def _show_own_skin(self, canvas, caption):
        path = os.path.join(self.game_dir, "config", "aura_skin.png")
        if not os.path.isfile(path):
            return False
        self.wanted_skin = None
        draw_skin(canvas, tk.PhotoImage(file=path), 6)
        caption.config(text="Твой скин из файла")
        return True

    def _remove_skin(self, canvas, caption):
        path = os.path.join(self.game_dir, "config", "aura_skin.png")
        if os.path.isfile(path):
            os.remove(path)
        canvas.delete("all")
        caption.config(text="Свой скин убран")

    def _install_mods(self):
        """Кладёт в mods Aura Client и скачивает недостающие моды. Возвращает предупреждения."""
        mods_dir = os.path.join(self.game_dir, "mods")
        os.makedirs(mods_dir, exist_ok=True)

        warnings = []
        if self._modrinth_profile_info():
            # Оставляем моды сборки и её версии нетронутыми; добавляем только сам Aura Client.
            if not self._install_client(mods_dir):
                warnings.append(f"мод Aura для {self.mc_ver} пока не готов")
            return warnings
        if not self._install_client(mods_dir):
            warnings.append(f"мод Aura для {self.mc_ver} пока не готов, ставится только Fabric")
        perf_mods = self.perf_mods
        self._apply_perf_mods(perf_mods)
        for project, prefix, required in AUTO_MODS:
            if not required and not perf_mods:
                continue
            # Не пропускаем существующий JAR только по имени: _download_mod
            # сверит SHA-512 с актуальными метаданными Modrinth и восстановит повреждённый файл.
            self.root.after(0, lambda p=project: self._set_status(f"Проверяю {p}...", "#38BDF8"))
            try:
                self._download_mod(project, mods_dir)
            except Exception as exc:
                if required:
                    raise RuntimeError(f"не удалось скачать {project}: {exc}")
                warnings.append(f"не скачан {project}")
        return warnings

    def _download_mod(self, project, mods_dir, _seen=None):
        """Скачивает мод с Modrinth вместе с обязательными зависимостями. Возвращает имя файла."""
        seen = _seen if _seen is not None else set()
        if project in seen:
            return None
        seen.add(project)
        headers = {"User-Agent": USER_AGENT}
        query = urllib.parse.urlencode(
            {"game_versions": json.dumps([self.mc_ver]), "loaders": json.dumps(["fabric"])}
        )
        url = MODRINTH_URL.format(project) + query
        with urllib.request.urlopen(urllib.request.Request(url, headers=headers), timeout=20) as resp:
            versions = json.loads(resp.read().decode("utf-8"))
        if not versions:
            raise RuntimeError(f"нет версии для {self.mc_ver}")
        stable = [v for v in versions if v.get("version_type") == "release"]
        chosen = (stable or versions)[0]
        for dep in chosen.get("dependencies", []):
            dep_id = dep.get("project_id")
            if dep.get("dependency_type") != "required" or not dep_id or dep_id in seen:
                continue
            if dep_id == "P7dR8mSH" and any(n.lower().startswith("fabric-api") for n in os.listdir(mods_dir)):
                continue
            try:
                self._download_mod(dep_id, mods_dir, seen)
            except Exception as exc:
                print("Не удалось скачать зависимость", dep_id, exc)
        files = chosen["files"]
        info = next((f for f in files if f.get("primary")), files[0])
        target = os.path.join(mods_dir, os.path.basename(info["filename"]))
        expected_sha512 = info.get("hashes", {}).get("sha512")
        if not isinstance(expected_sha512, str) or not re.fullmatch(r"[0-9a-fA-F]{128}", expected_sha512):
            raise RuntimeError(f"у Modrinth нет корректной SHA-512 для {os.path.basename(target)}")

        if os.path.isfile(target):
            digest = hashlib.sha512()
            try:
                with open(target, "rb") as existing:
                    for chunk in iter(lambda: existing.read(1024 * 1024), b""):
                        digest.update(chunk)
                if digest.hexdigest().lower() == expected_sha512.lower():
                    return os.path.basename(target)
            except OSError:
                pass

            # Не удаляем повреждённый мод: оставляем его рядом для диагностики.
            stamp = time.strftime("%Y%m%d-%H%M%S")
            damaged = target + f".corrupt-{stamp}"
            try:
                os.replace(target, damaged)
            except OSError as exc:
                raise RuntimeError(f"не удалось заменить повреждённый файл {os.path.basename(target)}: {exc}") from exc

        data = self._download_project_file(info["url"], f"Скачивание {os.path.basename(info['filename'])}")
        if hashlib.sha512(data).hexdigest().lower() != expected_sha512.lower():
            raise RuntimeError("файл скачался повреждённым (SHA-512 не совпала)")
        part_path = target + ".part"
        try:
            with open(part_path, "wb") as f:
                f.write(data)
                f.flush()
                os.fsync(f.fileno())
            os.replace(part_path, target)
        finally:
            try:
                if os.path.isfile(part_path):
                    os.remove(part_path)
            except OSError:
                pass
        return os.path.basename(target)

    def _ask_boost(self):
        """Перед скачиванием версии спрашиваем про Буст FPS."""
        answer = messagebox.askyesno(
            "Буст FPS",
            f"Скачать Буст FPS для Minecraft {self.mc_ver}?\n\n"
            "Sodium, Lithium, FerriteCore, Entity Culling, ImmediatelyFast и ModernFix. "
            "Игра работает быстрее и занимает меньше памяти, особенно на слабом ПК.",
            parent=self.root,
        )
        self.perf_mods_var.set(bool(answer))
        self._save_settings()
        return answer

    def download_minecraft_version(self):
        """Скачивает чистые файлы выбранной версии Minecraft в папку Aura."""
        selected_version = str(self.mc_ver_var.get() or self.mc_ver).strip()
        if not selected_version:
            messagebox.showwarning("Скачать версию", "Сначала выбери версию Minecraft.")
            return

        def task():
            callback = self._progress_callback()
            minecraft_launcher_lib.install.install_minecraft_version(
                selected_version, self.mc_dir, callback=callback
            )
            self.root.after(0, self._refresh_versions)
            return f"Minecraft {selected_version} скачан"

        self._start_task(f"Скачивание Minecraft {selected_version}...", task)

    def install_fabric(self):
        self._ask_boost()

        def task():
            self._install_fabric_files()
            warnings = self._install_mods()
            note = f". Внимание: {', '.join(warnings)}" if warnings else ""
            return f"Fabric {self.mc_ver} установлен{note}"

        self._start_task(f"Установка Fabric {self.mc_ver}...", task)

    def _change_mc_version(self, _event=None):
        new = self.mc_ver_var.get()
        if new == self.mc_ver:
            return
        self.mc_ver = new
        self._save_settings()
        fabric = [v for v in self._installed_versions() if self._is_fabric_for(v)]
        self.version_var.set(fabric[-1] if fabric else "")
        self.install_btn.config(text=f"Установить Fabric {new}")
        if getattr(self, "side_info", None) is not None:
            self.side_info.config(text=f"Aura Client {APP_VERSION}  /  Minecraft {new}")
        canvas = self.background
        event = type("Size", (), {"width": canvas.winfo_width(), "height": canvas.winfo_height()})()
        self.bg_size = None
        self._redraw_background(event)
        self._set_status(f"Выбрана версия {new}", "#38BDF8")
        home_page.refresh(self)

    def _load_accounts(self):
        """Читает аккаунты; если основной файл повреждён, восстанавливает из копии."""
        damaged = False
        for path in (ACCOUNTS_FILE, ACCOUNTS_FILE + ".bak"):
            if not os.path.isfile(path):
                continue
            try:
                with open(path, "r", encoding="utf-8-sig") as f:
                    data = json.load(f)
                if not isinstance(data.get("profiles"), list):
                    raise ValueError("нет списка profiles")
            except Exception as exc:
                damaged = True
                try:
                    shutil.copy2(path, path + ".broken")
                except OSError:
                    pass
                print(f"Не удалось прочитать {path}: {exc}")
                continue
            if path != ACCOUNTS_FILE:
                messagebox.showwarning("Аккаунты", "Список аккаунтов восстановлен из резервной копии.")
            return data
        if damaged:
            messagebox.showwarning("Аккаунты", "Файл аккаунтов повреждён. Его копия сохранена с окончанием .broken")
        return {"profiles": []}

    def _save_accounts(self):
        """Пишет во временный файл и подменяет им основной, чтобы сбой не обнулил список."""
        tmp = ACCOUNTS_FILE + ".tmp"
        try:
            with open(tmp, "w", encoding="utf-8") as f:
                json.dump(self.accounts, f, ensure_ascii=False, indent=2)
                f.flush()
                os.fsync(f.fileno())
            os.replace(tmp, ACCOUNTS_FILE)
            # копия повторяет текущий список, поэтому удалённые аккаунты не возвращаются
            shutil.copy2(ACCOUNTS_FILE, ACCOUNTS_FILE + ".bak")
        except OSError as exc:
            message = f"Не удалось сохранить аккаунты: {exc}"
            self.root.after(0, lambda: messagebox.showerror("Аккаунты", message))

    def _refresh_home_account_card(self):
        """Обновляет компактную карточку выбранного аккаунта на главной."""
        if not hasattr(self, "home_account_name") or not self.home_account_name.winfo_exists():
            return
        nickname = self.accounts.get("selectedNickname", "")
        acc_type = self.accounts.get("selectedType", "")
        if not nickname:
            self.home_account_name.config(text="Аккаунт не выбран")
            self.home_account_type.config(text="Добавь аккаунт в разделе «Профиль»")
            self.home_account_avatar.config(text="A")
            return
        self.home_account_name.config(text=nickname)
        self._show_home_skin(nickname)
        self.home_account_type.config(text=acc_type or "Офлайн")
        self.home_account_avatar.config(text=(nickname[:1] or "A").upper())

    def _refresh_account_dropdown(self):
        profiles = self.accounts.get("profiles", [])
        if hasattr(self, "account_count_label") and self.account_count_label.winfo_exists():
            count = len(profiles)
            self.account_count_label.config(
                text=f"Сохранено аккаунтов: {count}")
        labels = [
            f"{p.get('nickname', 'Player')}  ·  {p.get('type', 'Офлайн')}"
            for p in profiles
        ]
        self.account_combo["values"] = labels
        if not labels:
            self.account_combo.set("")
            self._refresh_home_account_card()
            return
        selected_name = self.accounts.get("selectedNickname", "")
        selected_type = self.accounts.get("selectedType", "")
        selected_index = next(
            (i for i, p in enumerate(profiles)
             if p.get("nickname") == selected_name and p.get("type", "Офлайн") == selected_type),
            -1,
        )
        if selected_index < 0:
            selected_index = self.account_combo.current()
        if selected_index < 0 or selected_index >= len(profiles):
            selected_index = 0
        self.account_combo.current(selected_index)
        self._on_account_selected()

    def _on_account_selected(self, _event=None):
        idx = self.account_combo.current()
        profiles = self.accounts.get("profiles", [])
        if 0 <= idx < len(profiles):
            profile = profiles[idx]
            acc_type = profile.get("type", "Офлайн")
            nickname = profile.get("nickname", "Player")
            self.account_type_var.set(acc_type)
            self.nick_entry.delete(0, tk.END)
            self.nick_entry.insert(0, nickname)
            self._refresh_account_avatar(nickname)
            if hasattr(self, "profile_account_note") and self.profile_account_note.winfo_exists():
                self.profile_account_note.config(text=f"Выбран аккаунт: {nickname}  ·  {acc_type}")
            if (self.accounts.get("selectedNickname") != nickname
                    or self.accounts.get("selectedType") != acc_type):
                self.accounts["selectedNickname"] = nickname
                self.accounts["selectedType"] = acc_type
                self._save_accounts()
        self._refresh_home_account_card()

    def _refresh_account_avatar(self, nickname):
        """Асинхронно загружает голову игрока; интерфейс Tk обновляется только в главном потоке."""
        if not hasattr(self, "account_avatar_label") or not self.account_avatar_label.winfo_exists():
            return
        self._account_avatar_request += 1
        request_id = self._account_avatar_request
        self._account_avatar_image = None
        self.account_avatar_label.config(image="", text=(nickname[:1] or "A").upper())
        cache_dir = os.path.join(DATA_DIR, "avatar_cache")
        os.makedirs(cache_dir, exist_ok=True)
        cache_path = os.path.join(cache_dir, hashlib.sha256(nickname.lower().encode("utf-8")).hexdigest() + ".png")

        def worker():
            try:
                if not os.path.isfile(cache_path):
                    url = "https://mc-heads.net/avatar/" + urllib.parse.quote(nickname) + "/48"
                    request = urllib.request.Request(url, headers={"User-Agent": USER_AGENT})
                    with urllib.request.urlopen(request, timeout=12) as response:
                        raw = response.read(256 * 1024)
                    if raw[:8] != bytes((137, 80, 78, 71, 13, 10, 26, 10)):
                        raise ValueError("Сервис вернул не PNG")
                    temp_path = cache_path + ".tmp"
                    with open(temp_path, "wb") as image_file:
                        image_file.write(raw)
                    os.replace(temp_path, cache_path)

                def apply_image():
                    if request_id != self._account_avatar_request:
                        return
                    if not self.account_avatar_label.winfo_exists():
                        return
                    try:
                        avatar = tk.PhotoImage(file=cache_path)
                        self._account_avatar_image = avatar
                        self.account_avatar_label.config(image=avatar, text="")
                    except Exception:
                        self.account_avatar_label.config(image="")
                self.root.after(0, apply_image)
            except Exception:
                # При недоступности сети остаётся аккуратная буквенная заглушка.
                pass

        threading.Thread(target=worker, daemon=True).start()

    def add_or_login_account(self):
        if self.account_type_var.get() == "Офлайн":
            nick = simpledialog.askstring("Новый офлайн-аккаунт", "Введи никнейм:", parent=self.root)
            if not nick:
                return
            nick = nick.strip()
            if not re.fullmatch(r"[A-Za-z0-9_]{3,16}", nick):
                messagebox.showwarning("Ошибка", "Ник: 3-16 символов, латиница, цифры и _")
                return
            self._upsert_profile(
                {"type": "Офлайн", "nickname": nick, "uuid": offline_uuid(nick), "token": ""}
            )
            self._on_account_selected()
            self._set_status(f"Добавлен офлайн-аккаунт: {nick}", "#4ADE80")
            return

        login = simpledialog.askstring("Вход через Ely.by", "Логин или email:", parent=self.root)
        if not login or not login.strip():
            return
        password = simpledialog.askstring("Вход через Ely.by", "Пароль:", show="*", parent=self.root)
        if not password:
            return
        self._ely_login(login.strip(), password)

    def _ely_login(self, login, password, totp=None):
        client_token = uuid.uuid4().hex
        self._set_busy(True)
        self._set_status("Авторизация в Ely.by...", "#38BDF8")

        def worker():
            try:
                data = ely_request("authenticate", {
                    "username": login,
                    "password": f"{password}:{totp}" if totp else password,
                    "clientToken": client_token,
                    "requestUser": False,
                })
                selected = data["selectedProfile"]
                profile = {
                    "type": "Ely.by",
                    "login": login,
                    "nickname": selected["name"],
                    "uuid": self._format_uuid(selected["id"]),
                    "token": data["accessToken"],
                    "clientToken": client_token,
                }
                self.root.after(0, lambda: self._ely_success(profile))
            except urllib.error.HTTPError as err:
                detail = ely_error_text(err)
                if "two factor" in detail.lower() and not totp:
                    self.root.after(0, lambda: self._ask_totp(login, password))
                else:
                    self.root.after(0, lambda: self._finish_task(f"Ely.by: {detail}", "#F87171"))
            except Exception as exc:
                message = f"Ошибка Ely.by: {exc}"
                self.root.after(0, lambda: self._finish_task(message, "#F87171"))

        threading.Thread(target=worker, daemon=True).start()

    def _ask_totp(self, login, password):
        self._finish_task("Нужен код двухфакторной защиты", SUBTEXT_COLOR)
        code = simpledialog.askstring("Ely.by", "Код из приложения (2FA):", parent=self.root)
        if code and code.strip():
            self._ely_login(login, password, code.strip())

    def _ely_success(self, profile):
        self._upsert_profile(profile)
        self._on_account_selected()
        self._finish_task(f"Вошли в Ely.by как {profile['nickname']}", "#4ADE80")

    def _ensure_ely_token(self, profile):
        """Проверяет токен и при необходимости обновляет его."""
        try:
            ely_request("validate", {"accessToken": profile.get("token", "")})
            return
        except urllib.error.HTTPError:
            pass
        try:
            data = ely_request("refresh", {
                "accessToken": profile.get("token", ""),
                "clientToken": profile.get("clientToken", ""),
                "requestUser": False,
            })
        except urllib.error.HTTPError:
            raise RuntimeError("сессия Ely.by истекла, войди в аккаунт заново")
        profile["token"] = data["accessToken"]
        self._save_accounts()

    @staticmethod
    def _format_uuid(raw_uuid):
        clean = raw_uuid.replace("-", "").strip()
        if len(clean) == 32:
            return f"{clean[0:8]}-{clean[8:12]}-{clean[12:16]}-{clean[16:20]}-{clean[20:32]}"
        return raw_uuid or "00000000-0000-0000-0000-000000000000"

    def _upsert_profile(self, new_profile):
        profiles = self.accounts.get("profiles", [])
        updated = [
            p
            for p in profiles
            if not (
                p.get("type") == new_profile.get("type")
                and p.get("nickname") == new_profile.get("nickname")
            )
        ]
        updated.insert(0, new_profile)
        self.accounts["profiles"] = updated
        self._save_accounts()
        self._refresh_account_dropdown()
        if self.accounts.get("profiles"):
            self.account_combo.current(0)
            self._on_account_selected()

    def delete_selected_account(self):
        idx = self.account_combo.current()
        profiles = self.accounts.get("profiles", [])
        if not (0 <= idx < len(profiles)):
            messagebox.showinfo("Аккаунты", "Сначала выбери аккаунт, который нужно удалить.",
                                parent=self.root)
            return
        selected = profiles[idx]
        nickname = selected.get("nickname", "Player")
        if not messagebox.askyesno(
                "Удалить аккаунт",
                f"Удалить аккаунт «{nickname}» из списка Aura?",
                parent=self.root):
            return
        profiles.pop(idx)
        self.accounts["profiles"] = profiles
        if (self.accounts.get("selectedNickname") == nickname
                and self.accounts.get("selectedType") == selected.get("type", "Офлайн")):
            self.accounts["selectedNickname"] = ""
            self.accounts["selectedType"] = ""
        self._save_accounts()
        self.account_combo.set("")
        self._refresh_account_dropdown()
        self._set_status(f"Удалён аккаунт: {nickname}", SUBTEXT_COLOR)

    def _set_progress(self, percent):
        bar = getattr(self, "home_progress", None)
        if bar is not None and bar.winfo_exists():
            bar["value"] = max(0, min(100, percent))

    def open_gallery(self):
        gallery.show(self, open_folder, Image, ImageTk)

    def _show_home_skin(self, nick):
        """Скин на главной. Отдельно от страницы скинов, чтобы они не мешали друг другу."""
        canvas = getattr(self, "home_skin", None)
        if canvas is None or nick == getattr(self, "home_skin_nick", None):
            return
        self.home_skin_nick = nick
        canvas.delete("all")

        def finish(data):
            if not canvas.winfo_exists() or self.home_skin_nick != nick:
                return
            try:
                draw_skin(canvas, tk.PhotoImage(data=base64.b64encode(data)), 3)
                canvas.move("all", -8, -8)
            except (tk.TclError, ValueError):
                pass

        def worker():
            try:
                request = urllib.request.Request(SKIN_URL.format(urllib.parse.quote(nick)),
                                                 headers={"User-Agent": USER_AGENT})
                with urllib.request.urlopen(request, timeout=15) as response:
                    data = response.read()
            except Exception:
                return
            self.root.after(0, lambda: finish(data))

        threading.Thread(target=worker, daemon=True).start()

    def open_servers(self):
        info_windows.show_servers(self, DATA_DIR)

    def open_monitor(self):
        info_windows.show_monitor(self)

    def open_achievements(self):
        fun_window.show_achievements(self)

    def open_repair(self):
        # эти моды лаунчер сам возвращает при запуске, поэтому поиск их не трогает
        fun_window.show_repair(self, PERF_PREFIXES + ("fabric-api", "aura-client"))

    def open_extras(self):
        ExtrasWindow(self, APP_VERSION, BASE_DIR, DATA_DIR)

    def profile_snapshot(self):
        return {"mc_version": self.mc_ver, "ram": self.ram_var.get(), "auto_ram": self.auto_ram_var.get(),
                "perf_mods": self.perf_mods_var.get(), "pack": self.pack_var.get(),
                "perf_preset": self.perf_preset}

    def apply_profile(self, name, values):
        """Переключает профиль. Пустое имя: обычные папки без профиля."""
        self.profile = name
        if type(values.get("ram")) is int:
            self.ram_var.set(max(1, min(12, values["ram"])))
        for key, var in (("auto_ram", self.auto_ram_var), ("perf_mods", self.perf_mods_var)):
            if type(values.get(key)) is bool:
                var.set(values[key])
        if values.get("pack") in PACK_CHOICES:
            self.pack_var.set(values["pack"])
        if values.get("perf_preset") in ("auto", "weak", "mid", "strong"):
            self.perf_preset = values["perf_preset"]
            self.preset_var.set({"auto": "Авто", "weak": "Слабый ПК", "mid": "Средний ПК",
                                 "strong": "Мощный ПК"}[self.perf_preset])
        if values.get("mc_version") in MC_VERSIONS and values["mc_version"] != self.mc_ver:
            self.mc_ver_var.set(values["mc_version"])
            self._change_mc_version()
        info = self._modrinth_profile_info()
        if info:
            self.version_var.set(info["profile_id"])
        else:
            fabric = [v for v in self._installed_versions() if self._is_fabric_for(v)]
            self.version_var.set(fabric[-1] if fabric else "")
        self._apply_auto_ram()
        self._save_settings()
        self._set_status(f"Профиль: {name}" if name else "Профиль отключён", "#38BDF8")
        home_page.refresh(self)

    def open_error_log(self):
        """Открывает журнал ошибок лаунчера, а если его нет, то лог игры."""
        for path in (ERROR_LOG_FILE, LOG_FILE):
            if os.path.isfile(path):
                try:
                    open_folder(path)
                except Exception as exc:
                    self._set_status(f"Не удалось открыть журнал: {exc}", "#F87171")
                return
        messagebox.showinfo("Aura Client", "Журнал пока пуст: ошибок не было.", parent=self.root)

    def open_mods_folder(self):
        mods_dir = os.path.join(self.game_dir, "mods")
        os.makedirs(mods_dir, exist_ok=True)
        try:
            open_folder(mods_dir)
            self._set_status(f"Открыта папка модов: {mods_dir}", "#38BDF8")
        except Exception as exc:
            self._set_status(f"Не удалось открыть mods: {exc}", "#F87171")

    def _ensure_authlib_injector(self):
        if os.path.isfile(INJECTOR_PATH) and os.path.getsize(INJECTOR_PATH) > 10000:
            return
        headers = {"User-Agent": USER_AGENT}
        with urllib.request.urlopen(urllib.request.Request(INJECTOR_META_URL, headers=headers), timeout=15) as resp:
            meta = json.loads(resp.read().decode("utf-8"))
        with urllib.request.urlopen(urllib.request.Request(meta["download_url"], headers=headers), timeout=60) as resp:
            jar = resp.read()
        expected = meta.get("checksums", {}).get("sha256")
        if not expected or hashlib.sha256(jar).hexdigest() != expected:
            raise RuntimeError("authlib-injector скачался повреждённым")
        with open(INJECTOR_PATH, "wb") as f:
            f.write(jar)

    def _find_profile(self, acc_type, nick):
        for p in self.accounts.get("profiles", []):
            if p.get("type") == acc_type and p.get("nickname") == nick:
                return p
        return None

    # ---------------- новое меню: боковая панель, страницы, карточки ----------------
    def _setup_styles(self):
        style = ttk.Style(self.root)
        try:
            style.theme_use("clam")
        except tk.TclError:
            pass
        style.configure("TCombobox", fieldbackground="#0B0E15", background="#1E2133", foreground="#FFFFFF",
                        arrowcolor="#A5B4FC", bordercolor="#2A2147", lightcolor="#0B0E15", darkcolor="#0B0E15",
                        selectbackground="#0B0E15", selectforeground="#FFFFFF", padding=6)
        style.configure("Aura.Inner.TCombobox", fieldbackground="#0B0E15", background="#0B0E15",
                        foreground="#FFFFFF", arrowcolor="#C4A5FF", borderwidth=0, relief="flat",
                        padding=5, arrowsize=13)
        style.map("Aura.Inner.TCombobox",
                  fieldbackground=[("readonly", "#0B0E15"), ("disabled", "#151229")],
                  foreground=[("readonly", "#FFFFFF"), ("disabled", "#777184")],
                  selectbackground=[("readonly", "#0B0E15")],
                  selectforeground=[("readonly", "#FFFFFF")])
        style.configure("Aura.Treeview", background="#0B0E15", fieldbackground="#0B0E15", foreground="#FFFFFF",
                        rowheight=48, borderwidth=0, font=("Segoe UI", 10))
        style.configure("Aura.Treeview.Heading", background="#1E2133", foreground="#A5B4FC", relief="flat",
                        font=("Segoe UI", 9, "bold"))
        style.map("Aura.Treeview", background=[("selected", "#6B32E8")], foreground=[("selected", "#FFFFFF")])
        style.map("TCombobox", fieldbackground=[("readonly", "#0B0E15")], foreground=[("readonly", "#FFFFFF")],
                  selectbackground=[("readonly", "#0B0E15")], selectforeground=[("readonly", "#FFFFFF")])
        self.root.option_add("*TCombobox*Listbox.background", "#0B0E15")
        self.root.option_add("*TCombobox*Listbox.foreground", "#FFFFFF")
        self.root.option_add("*TCombobox*Listbox.selectBackground", "#6B32E8")
        self.root.option_add("*TCombobox*Listbox.selectForeground", "#FFFFFF")

    def _rounded_surface(self,parent,fill=CARD_BG,outline="#262941",base=None,radius=18):
        """Контейнер с округлённым фоном."""
        if base is None:
            try: base=parent.cget("bg")
            except (AttributeError,tk.TclError): base=PAGE_BG
        surface=tk.Frame(parent,bg=base,bd=0,highlightthickness=0)
        def redraw(_event=None):
            w,h=max(2,surface.winfo_width()),max(2,surface.winfo_height())
            canvas.delete("rounded-surface")
            canvas.create_rectangle(0, 0, w - 1, h - 1, fill=fill,
                                    outline=outline, width=1, tags="rounded-surface")
        canvas=tk.Canvas(surface,bg=base,bd=0,highlightthickness=0)
        canvas.place(x=0,y=0,relwidth=1,relheight=1)
        surface.bind("<Configure>",redraw)
        def set_fill(color):
            nonlocal fill
            fill=color
            redraw()
        surface._aura_background=canvas
        surface._aura_set_fill=set_fill
        return surface

    def _card(self,parent):
        return self._rounded_surface(parent,fill=CARD_BG,outline="#262941",base=PAGE_BG,radius=18)

    @staticmethod
    def _rounded_nav_surface(row,color):
        canvas=getattr(row,"_aura_bg_canvas",None)
        if canvas is None: return
        row._aura_bg_fill=color
        w,h=max(2,row.winfo_width()),max(2,row.winfo_height())
        canvas.delete("nav-surface")
        canvas.create_rectangle(0, 0, w - 1, h - 1, fill=color,
                                outline="#493477" if color!=SIDE_BG else "", width=1,
                                tags="nav-surface")

    @staticmethod
    def _small_button(parent, text, command, bg="#262B45", fg=TEXT_COLOR, **extra):
        # Preserve caller overrides while avoiding duplicate keyword arguments.
        pady = extra.pop("pady", 4)
        font = extra.pop("font", ("Segoe UI", 9, "bold"))
        return Button(parent, text=text, font=font, bg=bg, fg=fg, activebackground="#363D61",
                         activeforeground=TEXT_COLOR, relief="flat", padx=12, pady=pady, cursor="hand2",
                         command=command, **extra)

    @staticmethod
    def _caption(parent, text):
        return tk.Label(parent, text=text, font=("Segoe UI", 8, "bold"), fg="#8F86B8", bg=CARD_BG)

    def build_ui(self):
        self.bg_size = None
        self._setup_styles()
        self.logo = tk.PhotoImage(data="".join(LOGO_DATA.split()))
        self.background = tk.Canvas(self.root, bg=BG_COLOR, highlightthickness=0)
        self.background.place(x=0, y=0, relwidth=1, relheight=1)
        self.background.bind("<Configure>", self._redraw_background)
        festive.start(self.background)

        self.version_title = tk.StringVar(value="не установлена")
        self.version_var = tk.StringVar()
        self.version_var.trace_add("write", lambda *_: self.version_title.set(self.version_var.get() or "не установлена"))

        self._build_sidebar()
        # Создаём строку состояния до построения страниц: некоторые страницы
        # обновляют статус уже во время своей инициализации.
        # Статус сохраняется как переменная интерфейса, но нижняя панель больше не показывается.
        self.footer_status = tk.Frame(self.root, bg="#141626")
        self.status_label = tk.Label(self.footer_status, text="Статус: Ожидание запуска",
                                     font=("Segoe UI", 9, "bold"),
                                     fg=SUBTEXT_COLOR, bg="#141626")
        self.footer_version_value = tk.Label(self.footer_status,
                                             textvariable=self.version_title,
                                             font=("Segoe UI", 8, "bold"),
                                             fg="#D9C8FF", bg="#141626")
        self.pages = {
            "home": self._build_home(),
            "more": home_page.build_more(self),
            "profile": self._build_profile(),
            "skins": self._build_skins(),
            "friends": self._build_friends(),
            "favorites": self._build_favorites_page(),
            "modpacks": self._build_modpacks(),
            "versions": self._build_versions(),
            "mods": self._build_mods(),
            "gfx": self._build_gfx(),
            "journal": self._build_journal(),
            "tools": self._build_tools(),
            "settings": self._build_settings(),
            "about": self._build_about(),
        }
        self.current_page = None
        self.root.bind("<Control-Return>", self._hotkey_launch)
        self._journal_refresh()
        self.show_page("home")
        self._start_holiday_theme()

    def _build_sidebar(self):
        side = tk.Frame(self.root, bg=SIDE_BG)
        side.place(x=0, y=0, width=SIDEBAR_W, relheight=1)
        tk.Frame(side, bg="#1D1733", width=1).pack(side="right", fill="y")
        head = tk.Frame(side, bg=SIDE_BG)
        head.pack(fill="x", padx=18, pady=(14, 10))
        tk.Label(head, image=self.logo, bg=SIDE_BG).pack(side="left")
        tk.Label(head, text="AURA CLIENT", font=("Segoe UI", 12, "bold"),
                 fg="#C4A5FF", bg=SIDE_BG).pack(side="left", padx=(9, 0))
        self.nav_items = {}
        entries = (
            ("home", "⌂", "Главная"),
            ("versions", "⇩", "Версии"),
            ("mods", "✣", "Моды"),
            ("resourcepacks", "▧", "Ресурспаки"),
            ("settings", "⚙", "Настройки"),
            ("more", "⋯", "Ещё"),
            ("about", "ⓘ", "О программе"),
        )
        for key, glyph, title in entries:
            row = tk.Frame(side, bg=SIDE_BG, cursor="hand2")
            row.pack(fill="x", padx=11, pady=1)
            row_bg = tk.Canvas(row, bg=SIDE_BG, bd=0, highlightthickness=0)
            row_bg.place(x=0, y=0, relwidth=1, relheight=1)
            row._aura_bg_canvas = row_bg
            row._aura_bg_fill = SIDE_BG
            row.bind("<Configure>", lambda _e, r=row: self._rounded_nav_surface(r, r._aura_bg_fill))
            bar = tk.Frame(row, bg=SIDE_BG, width=3)
            bar.pack(side="left", fill="y", padx=(5, 8), pady=6)
            icon = tk.Label(row, text=glyph, font=("Segoe UI Symbol", 16, "bold"),
                            fg="#B995FF", bg=SIDE_BG, width=2, cursor="hand2")
            icon.pack(side="left", pady=1)
            label = tk.Label(row, text=title, font=("Segoe UI", 9, "bold"),
                             fg=SUBTEXT_COLOR, bg=SIDE_BG, anchor="w", cursor="hand2")
            label.pack(side="left", fill="x", expand=True, pady=4)
            for widget in (row, bar, icon, label):
                widget.bind("<Button-1>", lambda _e, k=key: self._nav(k))
                widget.bind("<Enter>", lambda _e, k=key: self._nav_hover(k, True))
                widget.bind("<Leave>", lambda _e, k=key: self._nav_hover(k, False))
            self.nav_items[key] = (row, bar, icon, label)
        self.side_info = tk.Label(side, text=f"Aura Client  {APP_VERSION}",
                                  font=("Segoe UI", 8), fg="#756895", bg=SIDE_BG)
        self.side_info.pack(side="bottom", pady=16)

    def _nav_hover(self, key, inside):
        if key == getattr(self, "current_page", None):
            return
        row, bar, icon, label = self.nav_items[key]
        color = "#1A1C30" if inside else SIDE_BG
        self._rounded_nav_surface(row,color)
        for widget in (bar,icon,label): widget.config(bg=color)

    def _nav(self, key):
        if key == "favorites":
            self.show_page(key)
            self._refresh_favorites_page()
            return
        if key in ("mods", "resourcepacks", "shaders"): 
            category = {"mods": "mod", "resourcepacks": "resourcepack", "shaders": "shader"}[key]
            self.mod_category = category
            self.mod_offset = 0
            self.mod_loaded = False
            if hasattr(self, "mod_loader_box"):
                self.mod_loader_box.config(state="readonly" if category == "mod" else "disabled")
            titles = {"mod": "МОДЫ", "resourcepack": "РЕСУРСПАКИ", "shader": "ШЕЙДЕРЫ"}
            self.mod_title_label.config(text=titles[category])
            self.mod_tree.delete(*self.mod_tree.get_children())
            self.mod_info = {}
            self.show_page(key)
            self._search_mods(reset=True)
            return
        self.show_page(key)

    def show_page(self, key):
        page_key = {"resourcepacks": "mods", "shaders": "mods"}.get(key, key)
        for page in self.pages.values():
            page.place_forget()
        self.current_page = key
        if page_key == "journal":
            self._journal_refresh()
        if page_key == "friends":
            self._refresh_friends_page()
        if page_key == "skins":
            self._refresh_skin_page()
        for name, (row, bar, icon, label) in self.nav_items.items():
            active = name == key
            bg = "#3B1A7A" if active else SIDE_BG
            self._rounded_nav_surface(row, bg)
            bar.config(bg=bg)
            icon.config(bg=bg, fg="#FFFFFF" if active else "#8A8E9E")
            label.config(bg=bg, fg=TEXT_COLOR if active else SUBTEXT_COLOR)
        self._place_page(self.pages[page_key])

    def _place_page(self, page):
        # Страницы занимают всё рабочее пространство справа от новой боковой панели.
        width = max(380, self.root.winfo_width() - SIDEBAR_W - 48)
        height = max(420, self.root.winfo_height() - 44)
        page.place(x=SIDEBAR_W + 18, y=22, width=width, height=height)

    def open_settings(self):
        self.show_page("settings")

    def check_updates(self):
        """Проверяет последний опубликованный релиз Aura на GitHub без блокировки окна."""
        self._set_status("Проверяю обновления Aura...")

        def worker():
            message = ""
            try:
                request = urllib.request.Request(
                    "https://api.github.com/repos/egorp7102-hub/Sonik/releases/latest",
                    headers={"Accept": "application/vnd.github+json", "User-Agent": USER_AGENT},
                )
                with urllib.request.urlopen(request, timeout=12) as response:
                    release = json.loads(response.read().decode("utf-8"))
                tag = str(release.get("tag_name") or "без номера")
                url = str(release.get("html_url") or "https://github.com/egorp7102-hub/Sonik/releases")
                if tag.lower().startswith("launcher-v"):
                    latest = tuple(int(x) for x in re.findall(r"\d+", tag)[:3])
                    current = tuple(int(x) for x in re.findall(r"\d+", APP_VERSION)[:3])
                    if latest > current:
                        message = f"Доступна новая версия лаунчера: {tag}\n\nОткрыть страницу релиза?"
                    else:
                        message = f"У тебя актуальная версия лаунчера {APP_VERSION}. Последний релиз: {tag}."
                else:
                    message = f"Последний опубликованный релиз проекта: {tag}.\nПроверь описание релиза, чтобы узнать, есть ли обновление лаунчера."
                self.root.after(0, lambda: self._show_update_result(message, url))
            except urllib.error.HTTPError as exc:
                if exc.code == 404:
                    message = "Пока нет опубликованного релиза. Готовые сборки можно найти во вкладке Actions на GitHub."
                else:
                    message = f"GitHub вернул ошибку HTTP {exc.code}."
                self.root.after(0, lambda: messagebox.showinfo("Обновления Aura", message, parent=self.root))
            except Exception as exc:
                message = f"Не удалось проверить обновления: {exc}"
                self.root.after(0, lambda: messagebox.showinfo("Обновления Aura", message, parent=self.root))

        threading.Thread(target=worker, daemon=True).start()

    def _show_update_result(self, message, url):
        if message.startswith("Доступна новая версия"):
            if messagebox.askyesno("Обновления Aura", message, parent=self.root):
                webbrowser.open(url)
        else:
            messagebox.showinfo("Обновления Aura", message, parent=self.root)
            if "Последний опубликованный релиз" in message:
                if messagebox.askyesno("Обновления Aura", "Открыть страницу релиза?", parent=self.root):
                    webbrowser.open(url)

    def _choose_home_performance(self, label):
        """Выбирает режим производительности с главного экрана."""
        if not hasattr(self, "performance_mode_var"):
            return
        self.performance_mode_var.set(label)
        self._set_performance_mode()
        self._refresh_home_perf_buttons()

    def _refresh_home_perf_buttons(self):
        controls = getattr(self, "home_perf_controls", [])
        current = getattr(self, "performance_mode", "balanced")
        selected = {
            "maximum": "Максимальная производительность",
            "balanced": "Сбалансированный",
            "battery": "Экономия ресурсов",
            "custom": "Пользовательский",
            "strong": "Производительная",
        }.get(current, "Сбалансированный")
        for button, mode in controls:
            button.configure(
                bg="#2E3150" if mode == selected else "#181A2C",
                highlightbackground="#C76DF5" if mode == selected else "#262941"
            )

    def _build_home(self):
        return home_page.build(self, APP_VERSION, MC_VERSIONS, os.path.join(BASE_DIR, "banner.png"), AuraCombo)

    # ---------------- дополнительные инструменты Aura ----------------
    def _build_tools(self):
        page = tk.Frame(self.root, bg=PAGE_BG, highlightthickness=0)
        card = self._card(page)
        card.pack(fill="both", expand=True, padx=22, pady=22)
        self._caption(card, "ИНСТРУМЕНТЫ AURA").pack(anchor="w", padx=18, pady=(16, 6))
        tk.Label(card, text="Резервные копии, сборки, скриншоты и синхронизация.",
                 font=("Segoe UI", 9), fg="#A99BC8", bg=CARD_BG).pack(anchor="w", padx=18, pady=(0, 12))

        rows = [
            ("Галерея скриншотов", "Открыть папку screenshots и просмотреть изображения Minecraft.",
             self.open_screenshots_folder),
            ("Создать резервную копию", "Сохранить моды, ресурспаки, шейдеры, конфиги и настройки игры в ZIP.",
             self.create_game_backup),
            ("Восстановить резервную копию", "Вернуть файлы из ранее созданного архива Aura.",
             self.restore_game_backup),
            ("Откатить импорт модпака", "Вернуть файлы, заменённые последним импортом Modrinth.",
             self.restore_modpack_import_backup),
            ("Экспортировать сборку", "Упаковать моды, ресурспаки, шейдеры и конфиги в переносимый ZIP.",
             self.export_modpack),
            ("Импортировать сборку", "Установить содержимое совместимой сборки из ZIP.",
             self.import_modpack),
            ("Аккаунт Aura Cloud", "Создать аккаунт или войти на собственный сервер Aura Cloud.",
             self.cloud_account),
            ("Синхронизировать резервную копию", "Отправить настройки и ZIP-архив в облако Aura Cloud.",
             self.sync_backup_to_cloud),
            ("Скачать копию с сервера", "Выбрать резервную копию своего аккаунта и восстановить игру.",
             self.restore_cloud_backup),
            ("Папка OneDrive / Google Drive", "Дополнительная синхронизация через папку облачного диска.",
             self.choose_cloud_folder),
        ]
        for title, description, command in rows:
            row = tk.Frame(card, bg=CARD_BG)
            row.pack(fill="x", padx=18, pady=5)
            body = tk.Frame(row, bg=CARD_BG)
            body.pack(side="left", fill="x", expand=True)
            tk.Label(body, text=title, font=("Segoe UI", 9, "bold"),
                     fg="#F0E5FF", bg=CARD_BG).pack(anchor="w")
            tk.Label(body, text=description, font=("Segoe UI", 8),
                     fg="#8F86B8", bg=CARD_BG, wraplength=430,
                     justify="left").pack(anchor="w", pady=(2, 0))
            self._small_button(row, "Открыть", command, bg="#493477").pack(side="right", padx=(8, 0))
        self._caption(card, "ТЕМА ЛАУНЧЕРА").pack(anchor="w", padx=18, pady=(16, 5))
        theme_row = tk.Frame(card, bg=CARD_BG)
        theme_row.pack(fill="x", padx=18, pady=(0, 16))
        self.launcher_theme_var = tk.StringVar(value=self._load_extra_settings().get("theme", "Фиолетовая"))
        theme_box = AuraCombo(theme_row, textvariable=self.launcher_theme_var,
                              values=("Фиолетовая", "Синяя", "Бирюзовая", "Розовая"),
                              state="readonly", width=18)
        theme_box.pack(side="left")
        theme_box.bind("<<ComboboxSelected>>", self._save_launcher_theme)
        tk.Label(theme_row, text="Цвет акцента сохраняется в настройках Aura.",
                 font=("Segoe UI", 8), fg="#8F86B8", bg=CARD_BG).pack(side="left", padx=10)
        return page

    @staticmethod
    def _load_extra_settings():
        path = os.path.join(DATA_DIR, "aura_extras.json")
        try:
            with open(path, "r", encoding="utf-8") as f:
                data = json.load(f)
            return data if isinstance(data, dict) else {}
        except (OSError, ValueError):
            return {}

    def _save_extra_settings(self, values):
        path = os.path.join(DATA_DIR, "aura_extras.json")
        data = {**self._load_extra_settings(), **values}
        temp = path + ".tmp"
        try:
            with open(temp, "w", encoding="utf-8") as f:
                json.dump(data, f, ensure_ascii=False, indent=2)
            os.replace(temp, path)
        except OSError as exc:
            self._set_status(f"Не удалось сохранить дополнительные настройки: {exc}", "#F87171")

    def _save_launcher_theme(self, _event=None):
        theme = self.launcher_theme_var.get()
        colors = {"Фиолетовая": "#B05CEB", "Синяя": "#3978F6",
                  "Бирюзовая": "#16A6A1", "Розовая": "#D14D9B"}
        self._save_extra_settings({"theme": theme, "theme_accent": colors.get(theme, "#B05CEB")})
        self._set_status(f"Тема «{theme}» сохранена. Главная страница изменится после перезапуска.", "#4ADE80")

    def open_screenshots_folder(self):
        folder = os.path.join(self.game_dir, "screenshots")
        os.makedirs(folder, exist_ok=True)
        try:
            open_folder(folder)
            self._set_status(f"Папка скриншотов: {folder}", "#4ADE80")
        except Exception as exc:
            messagebox.showerror("Галерея Aura", f"Не удалось открыть папку: {exc}", parent=self.root)

    def _modpack_files(self, folder):
        """Возвращает файлы выбранной категории из текущего профиля Minecraft."""
        base = os.path.join(self.game_dir, folder)
        os.makedirs(base, exist_ok=True)
        result = []
        for root, dirs, files in os.walk(base):
            dirs[:] = [d for d in dirs if d not in (".git", "__pycache__")]
            for filename in sorted(files):
                full = os.path.join(root, filename)
                if os.path.isfile(full) and not os.path.islink(full):
                    result.append(os.path.relpath(full, self.game_dir).replace(os.sep, "/"))
        return result

    def _build_modpacks(self):
        page = tk.Frame(self.root, bg=PAGE_BG, highlightthickness=0)
        header = self._card(page)
        header.pack(fill="x", padx=22, pady=(22, 12))
        tk.Label(header, text="AURA MODPACK BUILDER", font=("Segoe UI", 17, "bold"),
                 fg="#D9C5FF", bg=CARD_BG).pack(anchor="w", padx=18, pady=(14, 4))
        tk.Label(header, text="Собирай свои наборы модов, ресурспаков и шейдеров в один ZIP-архив.",
                 font=("Segoe UI", 9), fg=SUBTEXT_COLOR, bg=CARD_BG).pack(anchor="w", padx=18, pady=(0, 12))
        controls = self._card(page)
        controls.pack(fill="x", padx=22, pady=(0, 12))
        tk.Label(controls, text="Название сборки", font=("Segoe UI", 9, "bold"),
                 fg=TEXT_COLOR, bg=CARD_BG).pack(anchor="w", padx=14, pady=(10, 3))
        self.modpack_name_var = tk.StringVar(value="Моя сборка Aura")
        tk.Entry(controls, textvariable=self.modpack_name_var, bg="#0D0B18", fg=TEXT_COLOR,
                 insertbackground=TEXT_COLOR, relief="flat").pack(fill="x", padx=14, ipady=7)
        columns = tk.Frame(page, bg=PAGE_BG)
        columns.pack(fill="both", expand=True, padx=22, pady=(0, 10))
        self.modpack_lists = {}
        for key, title, folder in (("mods", "Моды", "mods"),
                                   ("resourcepacks", "Ресурспаки", "resourcepacks"),
                                   ("shaderpacks", "Шейдеры", "shaderpacks")):
            card = self._card(columns)
            card.pack(side="left", fill="both", expand=True, padx=(0, 8))
            tk.Label(card, text=title, font=("Segoe UI", 10, "bold"),
                     fg="#C7AEFF", bg=CARD_BG).pack(anchor="w", padx=10, pady=(9, 5))
            listing = tk.Listbox(card, selectmode="extended", bg="#0D0B18", fg=TEXT_COLOR,
                                 selectbackground="#6540A8", relief="flat", highlightthickness=0,
                                 font=("Segoe UI", 8), exportselection=False)
            listing.pack(fill="both", expand=True, padx=8, pady=(0, 9))
            self.modpack_lists[key] = listing
        actions = self._card(page)
        actions.pack(fill="x", padx=22, pady=(0, 22))
        self._small_button(actions, "Обновить список", self._refresh_modpack_lists).pack(side="left", padx=8, pady=10)
        self._small_button(actions, "Создать ZIP-сборку", self._export_modpack, bg="#6336B5").pack(side="left", padx=8, pady=10)
        self._small_button(actions, "Импортировать сборку", self._import_modpack).pack(side="left", padx=8, pady=10)
        self._small_button(actions, "Выбрать всё", self._select_all_modpack_files).pack(side="left", padx=8, pady=10)
        self._refresh_modpack_lists()
        return page

    def _refresh_modpack_lists(self):
        if not hasattr(self, "modpack_lists"):
            return
        for category, listing in self.modpack_lists.items():
            listing.delete(0, "end")
            folder = {"mods": "mods", "resourcepacks": "resourcepacks", "shaderpacks": "shaderpacks"}[category]
            files = self._modpack_files(folder)
            for relative in files:
                listing.insert("end", relative)
            if not files:
                listing.insert("end", "— папка пуста —")
        self._set_status("Список файлов сборки обновлён")

    def _select_all_modpack_files(self):
        for listing in self.modpack_lists.values():
            if listing.size() and listing.get(0) != "— папка пуста —":
                listing.selection_set(0, "end")

    def _selected_modpack_files(self):
        selected = []
        for listing in self.modpack_lists.values():
            for index in listing.curselection():
                value = listing.get(index)
                if value and not value.startswith("—"):
                    selected.append(value)
        return selected

    def _export_modpack(self):
        name = self.modpack_name_var.get().strip() or "Aura Modpack"
        selected = self._selected_modpack_files()
        if not selected:
            messagebox.showwarning("Aura Modpack Builder", "Выбери хотя бы один файл в списке.", parent=self.root)
            return
        safe_name = re.sub(r"[^A-Za-zА-Яа-яЁё0-9._ -]+", "", name).strip() or "Aura-Modpack"
        target = filedialog.asksaveasfilename(parent=self.root, defaultextension=".zip",
            initialfile=safe_name.replace(" ", "-") + ".zip", filetypes=[("Aura Modpack ZIP", "*.zip")])
        if not target:
            return
        manifest = {"format": "aura-modpack", "format_version": 1, "name": name,
                    "minecraft_version": self.mc_ver, "loader": "Fabric",
                    "files": selected, "created": time.strftime("%Y-%m-%d %H:%M:%S")}
        try:
            with zipfile.ZipFile(target, "w", zipfile.ZIP_DEFLATED) as archive:
                archive.writestr("aura-modpack.json", json.dumps(manifest, ensure_ascii=False, indent=2))
                for relative in selected:
                    source = os.path.join(self.game_dir, *relative.split("/"))
                    if os.path.isfile(source) and not os.path.islink(source):
                        archive.write(source, relative)
            self._set_status("Aura-сборка успешно создана", "#4ADE80")
            messagebox.showinfo("Aura Modpack Builder", f"Сборка «{name}» сохранена. Файлов: {len(selected)}", parent=self.root)
        except (OSError, zipfile.BadZipFile) as exc:
            messagebox.showerror("Aura Modpack Builder", f"Не удалось создать сборку: {exc}", parent=self.root)

    @staticmethod
    def _safe_modpack_path(name):
        normalized = os.path.normpath(name.replace("\\\\", "/").replace("\\", "/"))
        if normalized in ("", ".", "..") or normalized.startswith(".." + os.sep) or os.path.isabs(normalized):
            return False
        parts = normalized.replace("\\\\", "/").split("/")
        if len(parts) < 2 or parts[0].lower() not in {"mods", "resourcepacks", "shaderpacks", "config"}:
            return False
        return all(part not in ("", ".", "..") for part in parts)

    def _import_modpack(self):
        source = filedialog.askopenfilename(parent=self.root, filetypes=[("Сборки Modrinth", "*.mrpack"), ("Aura Modpack ZIP", "*.zip"), ("Все файлы", "*.*")])
        if not source:
            return
        if source.lower().endswith(".mrpack"):
            self._import_local_modrinth_pack(source)
            return
        try:
            with zipfile.ZipFile(source, "r") as archive:
                try:
                    manifest = json.loads(archive.read("aura-modpack.json").decode("utf-8"))
                except (KeyError, ValueError, UnicodeDecodeError):
                    raise ValueError("В архиве нет корректного aura-modpack.json")
                if not isinstance(manifest, dict) or manifest.get("format") != "aura-modpack" or manifest.get("format_version") != 1:
                    raise ValueError("Неизвестный формат Aura-сборки")
                files = manifest.get("files")
                if (not isinstance(files, list) or len(files) > 10000
                        or any(not isinstance(item, str) or not self._safe_modpack_path(item) for item in files)
                        or len(set(files)) != len(files)):
                    raise ValueError("Некорректный список файлов")
                total_size = 0
                allowed = set(files)
                for info in archive.infolist():
                    if info.filename == "aura-modpack.json" or info.is_dir():
                        continue
                    if info.filename not in allowed or not self._safe_modpack_path(info.filename):
                        raise ValueError("В архиве обнаружен файл вне списка сборки")
                    mode = (info.external_attr >> 16) & 0o170000
                    if mode == 0o120000:
                        raise ValueError("Сборка содержит символическую ссылку")
                    total_size += info.file_size
                    if total_size > 1024 * 1024 * 1024:
                        raise ValueError("Размер сборки превышает 1 ГБ")
                if len([x for x in archive.infolist() if not x.is_dir() and x.filename != "aura-modpack.json"]) != len(files):
                    raise ValueError("Список файлов в архиве не совпадает с манифестом")
                pack_name = str(manifest.get("name") or "Aura Modpack")
                if not messagebox.askyesno("Импорт Aura-сборки",
                    f"Установить «{pack_name}» в профиль Minecraft {self.mc_ver}?\nСуществующие файлы с такими именами будут заменены.",
                    parent=self.root):
                    return
                os.makedirs(self.game_dir, exist_ok=True)
                extracted = 0
                for info in archive.infolist():
                    if info.is_dir() or info.filename == "aura-modpack.json":
                        continue
                    destination = os.path.realpath(os.path.join(self.game_dir, *info.filename.split("/")))
                    base = os.path.realpath(self.game_dir)
                    if os.path.commonpath((base, destination)) != base:
                        raise ValueError("Небезопасный путь в архиве")
                    os.makedirs(os.path.dirname(destination), exist_ok=True)
                    with archive.open(info, "r") as src, open(destination, "wb") as dst:
                        shutil.copyfileobj(src, dst)
                    extracted += 1
            self._refresh_modpack_lists()
            self._set_status(f"Aura-сборка импортирована: {extracted} файлов", "#4ADE80")
            messagebox.showinfo("Aura Modpack Builder", f"Импорт завершён. Файлов: {extracted}", parent=self.root)
        except (OSError, zipfile.BadZipFile, ValueError) as exc:
            messagebox.showerror("Aura Modpack Builder", f"Не удалось импортировать сборку: {exc}", parent=self.root)

    def _archive_game_paths(self):
        allowed = ("mods", "resourcepacks", "shaderpacks", "config", "saves")
        paths = [name for name in allowed if os.path.isdir(os.path.join(self.game_dir, name))]
        for name in ("options.txt", "servers.dat"):
            if os.path.isfile(os.path.join(self.game_dir, name)):
                paths.append(name)
        return paths


    def create_game_backup(self):
        target = filedialog.asksaveasfilename(
            parent=self.root, defaultextension=".zip",
            initialfile=f"aura-backup-{time.strftime('%Y%m%d-%H%M%S')}.zip",
            filetypes=[("ZIP архив", "*.zip")])
        if not target:
            return
        temporary = target + ".aura-part-" + uuid.uuid4().hex
        roots = {"mods", "resourcepacks", "shaderpacks", "config", "saves", "options.txt", "servers.dat"}
        manifest_files = []
        try:
            os.makedirs(self.game_dir, exist_ok=True)
            with zipfile.ZipFile(temporary, "w", zipfile.ZIP_DEFLATED) as archive:
                for name in self._archive_game_paths():
                    source = os.path.join(self.game_dir, name)
                    candidates = []
                    if os.path.isfile(source) and not os.path.islink(source):
                        candidates.append(source)
                    elif os.path.isdir(source) and not os.path.islink(source):
                        for root, dirs, files in os.walk(source, followlinks=False):
                            dirs[:] = [d for d in dirs if d not in (".git", "__pycache__")
                                       and not os.path.islink(os.path.join(root, d))]
                            for filename in files:
                                full = os.path.join(root, filename)
                                if not os.path.islink(full) and os.path.isfile(full):
                                    candidates.append(full)
                    for full in candidates:
                        relative = normalize_relative_path(
                            os.path.relpath(full, self.game_dir).replace(os.sep, "/"), roots
                        )
                        size = os.path.getsize(full)
                        digest = sha256_file(full)
                        archive.write(full, relative)
                        manifest_files.append({"path": relative, "size": size, "sha256": digest})
                archive.writestr("aura-backup.json", json.dumps(
                    {"format": 1, "files": manifest_files}, ensure_ascii=False, indent=2
                ))
            os.replace(temporary, target)
            self._save_extra_settings({"last_backup": target})
            self._set_status("Резервная копия игры создана", "#4ADE80")
            messagebox.showinfo(
                "Aura Backup",
                f"Резервная копия создана: {len(manifest_files)} файлов. Архив содержит контрольные суммы; аккаунты и токены авторизации не включаются.",
                parent=self.root,
            )
        except (OSError, zipfile.BadZipFile, ValueError) as exc:
            try:
                if os.path.exists(temporary):
                    os.remove(temporary)
            except OSError:
                pass
            messagebox.showerror("Aura Backup", f"Не удалось создать архив: {exc}", parent=self.root)
    @staticmethod
    def _safe_archive_name(name):
        try:
            normalize_relative_path(
                name,
                {"mods", "resourcepacks", "shaderpacks", "config", "saves", "options.txt", "servers.dat"},
            )
            return True
        except ValueError:
            return False

    def _extract_safe_game_archive(self, archive, replace_existing=False, allowed_roots=None):
        """Проверяет ZIP, готовит файлы отдельно и применяет их одной транзакцией."""
        roots = allowed_roots or {
            "mods", "resourcepacks", "shaderpacks", "config", "saves",
            "options.txt", "servers.dat", "aura-backup.json", "aura-modpack.json",
        }
        members = validate_zip_archive(
            archive, allowed_roots=roots, max_file_size=512 * 1024 * 1024,
            max_total_size=1024 * 1024 * 1024,
        )
        file_members = [(member, relative) for member, relative in members if not member.is_dir()]
        metadata = None
        metadata_name = None
        names = {relative for _member, relative in file_members}
        metadata_names = names.intersection({"aura-backup.json", "aura-modpack.json"})
        if len(metadata_names) > 1:
            raise ValueError("В архиве найдено несколько служебных манифестов")
        if metadata_names:
            metadata_name = next(iter(metadata_names))
            try:
                if len(archive.read(metadata_name)) > 4 * 1024 * 1024:
                    raise ValueError("Служебный манифест архива слишком большой")
                metadata = json.loads(archive.read(metadata_name).decode("utf-8"))
            except (ValueError, UnicodeDecodeError) as exc:
                raise ValueError(f"Манифест {metadata_name} повреждён") from exc
            if not isinstance(metadata, dict):
                raise ValueError(f"Манифест {metadata_name} имеет неверный формат")
            if "files" in metadata and not isinstance(metadata["files"], list):
                raise ValueError("Список файлов в манифесте архива имеет неверный формат")
            if "format" in metadata and metadata["format"] != 1:
                raise ValueError("Формат манифеста архива не поддерживается")

        if metadata is not None and isinstance(metadata.get("files"), list):
            expected = {}
            for entry in metadata["files"]:
                if not isinstance(entry, dict):
                    raise ValueError("В манифесте архива найдена неверная запись")
                relative = normalize_relative_path(entry.get("path"), roots)
                if relative.casefold() in {key.casefold() for key in expected}:
                    raise ValueError("В манифесте архива повторяется путь")
                digest = entry.get("sha256")
                size = entry.get("size")
                if not isinstance(digest, str) or not re.fullmatch(r"[0-9a-fA-F]{64}", digest):
                    raise ValueError(f"Для {relative} отсутствует корректная SHA-256")
                if not isinstance(size, int) or size < 0:
                    raise ValueError(f"Для {relative} указан некорректный размер")
                expected[relative] = (digest.lower(), size)
            actual = {relative for _member, relative in file_members if relative != metadata_name}
            if "files" in metadata and actual != set(expected):
                raise ValueError("Список файлов не совпадает с манифестом архива")
            for member, relative in file_members:
                if relative == metadata_name:
                    continue
                data = archive.read(member)
                digest, size = expected[relative]
                if len(data) != size or hashlib.sha256(data).hexdigest() != digest:
                    raise ValueError(f"Контрольная сумма не совпала: {relative}")

        stage_root = os.path.join(self.game_dir, ".aura-archive-stage-" + uuid.uuid4().hex)
        staged = []
        os.makedirs(stage_root, exist_ok=False)
        try:
            for member, relative in file_members:
                if relative == metadata_name:
                    continue
                data = archive.read(member)
                staged_path = os.path.join(stage_root, *relative.split("/"))
                os.makedirs(os.path.dirname(staged_path), exist_ok=True)
                with open(staged_path, "wb") as stream:
                    stream.write(data)
                    stream.flush()
                    os.fsync(stream.fileno())
                staged.append((relative, staged_path))
            if not staged:
                raise ValueError("В архиве нет файлов для установки")
            backup_root, restored = apply_file_transaction(
                self.game_dir, staged, "aura-restore-safety", "archive-restore"
            )
            self._last_archive_restore_safety = backup_root
            return restored
        finally:
            shutil.rmtree(stage_root, ignore_errors=True)


    def _restore_backup_file(self, source):
        if not source or not os.path.isfile(source):
            return
        if not messagebox.askyesno(
            "Aura Backup",
            "Проверить архив и восстановить файлы? Перед заменой текущих файлов будет создана отдельная страховочная копия.",
            parent=self.root,
        ):
            return
        try:
            with zipfile.ZipFile(source, "r") as archive:
                restored = self._extract_safe_game_archive(archive)
            self._set_status(f"Восстановлено файлов: {restored}", "#4ADE80")
            messagebox.showinfo(
                "Aura Backup",
                f"Готово. Восстановлено файлов: {restored}. Текущие файлы сохранены в aura-restore-safety. Перезапусти Minecraft.",
                parent=self.root,
            )
        except (OSError, zipfile.BadZipFile, ValueError, RuntimeError) as exc:
            messagebox.showerror("Aura Backup", f"Архив не удалось восстановить: {exc}", parent=self.root)

    def restore_game_backup(self):
        cloud_backups = os.path.join(self._load_extra_settings().get("cloud_folder", ""), "backups")
        source = filedialog.askopenfilename(
            parent=self.root,
            initialdir=cloud_backups if os.path.isdir(cloud_backups) else self.game_dir,
            filetypes=[("ZIP архив", "*.zip")],
        )
        self._restore_backup_file(source)

    def restore_cloud_backup(self):
        try:
            api = self._cloud_api(required=True)
            backups = api.list_backups()
            if not backups:
                messagebox.showinfo("Aura Cloud", "На сервере пока нет резервных копий.", parent=self.root)
                return
            choices = backups[:20]
            lines = [
                f"{index + 1}. {item.get('name', 'aura-backup.zip')} — "
                f"{item.get('deviceName', 'устройство')} — "
                f"{time.strftime('%d.%m.%Y %H:%M', time.localtime(item.get('createdAt', 0) / 1000))}"
                for index, item in enumerate(choices)
            ]
            selection = simpledialog.askinteger(
                "Aura Cloud",
                "Выбери номер резервной копии:\n\n" + "\n".join(lines),
                minvalue=1, maxvalue=len(choices), parent=self.root,
            )
            if selection is None:
                return
            item = choices[selection - 1]
            safe_name = os.path.basename(str(item.get("name", "aura-backup.zip")))
            destination = os.path.join(DATA_DIR, "aura_cloud_downloads", item["id"] + "-" + safe_name)
            api.download_backup(item["id"], destination)
            self._restore_backup_file(destination)
        except (OSError, AuraCloudError, KeyError) as exc:
            messagebox.showerror("Aura Cloud", f"Не удалось скачать резервную копию: {exc}", parent=self.root)
    def restore_modpack_import_backup(self):
        """Восстанавливает исходное состояние до импорта, включая удаление новых файлов сборки."""
        backup_root = os.path.join(self.game_dir, "aura-import-backups")
        if not os.path.isdir(backup_root):
            messagebox.showinfo("Aura Backup", "Резервных копий импорта пока нет.", parent=self.root)
            return
        source = filedialog.askdirectory(
            parent=self.root, title="Выбери папку резервной копии импорта",
            initialdir=backup_root,
        )
        if not source:
            return
        if not messagebox.askyesno(
            "Aura Backup",
            "Вернуть Minecraft в состояние до выбранного импорта? Файлы, созданные импортом, будут удалены; исходные файлы будут восстановлены.",
            parent=self.root,
        ):
            return
        try:
            restored, safety_path = restore_file_transaction(self.game_dir, source)
            self._set_status(f"Откат импорта завершён: {restored} файлов", "#4ADE80")
            messagebox.showinfo(
                "Aura Backup",
                f"Откат завершён. Обработано файлов: {restored}. Текущее состояние перед откатом сохранено в {os.path.relpath(safety_path, self.game_dir)}. Перезапусти Minecraft.",
                parent=self.root,
            )
        except (OSError, ValueError, RuntimeError) as exc:
            messagebox.showerror("Aura Backup", f"Не удалось восстановить копию: {exc}", parent=self.root)

    def export_modpack(self):
        target = filedialog.asksaveasfilename(
            parent=self.root, defaultextension=".zip",
            initialfile="aura-modpack.zip",
            filetypes=[("Сборка Minecraft", "*.zip")],
        )
        if not target:
            return
        temporary = target + ".aura-part-" + uuid.uuid4().hex
        roots = {"mods", "resourcepacks", "shaderpacks", "config"}
        manifest = {
            "name": os.path.splitext(os.path.basename(target))[0],
            "minecraft": self.mc_ver, "loader": "Fabric", "format": 1, "files": [],
        }
        try:
            with zipfile.ZipFile(temporary, "w", zipfile.ZIP_DEFLATED) as archive:
                for name in ("mods", "resourcepacks", "shaderpacks", "config"):
                    folder = os.path.join(self.game_dir, name)
                    if not os.path.isdir(folder) or os.path.islink(folder):
                        continue
                    for root, dirs, files in os.walk(folder, followlinks=False):
                        dirs[:] = [d for d in dirs if d not in (".git", "__pycache__")
                                   and not os.path.islink(os.path.join(root, d))]
                        for filename in files:
                            full = os.path.join(root, filename)
                            if os.path.islink(full) or not os.path.isfile(full):
                                continue
                            relative = normalize_relative_path(
                                os.path.relpath(full, self.game_dir).replace(os.sep, "/"), roots
                            )
                            archive.write(full, relative)
                            manifest["files"].append({
                                "path": relative, "size": os.path.getsize(full), "sha256": sha256_file(full)
                            })
                archive.writestr("aura-modpack.json", json.dumps(manifest, ensure_ascii=False, indent=2))
            os.replace(temporary, target)
            self._set_status("Сборка Aura экспортирована", "#4ADE80")
            messagebox.showinfo(
                "Aura Modpacks",
                f"Сборка экспортирована: {len(manifest['files'])} файлов. Добавлены контрольные суммы; проверь лицензии включённых модов и ресурспаков.",
                parent=self.root,
            )
        except (OSError, zipfile.BadZipFile, ValueError) as exc:
            try:
                if os.path.exists(temporary):
                    os.remove(temporary)
            except OSError:
                pass
            messagebox.showerror("Aura Modpacks", f"Не удалось экспортировать сборку: {exc}", parent=self.root)

    def import_modpack(self):
        source = filedialog.askopenfilename(parent=self.root, filetypes=[("Сборки Modrinth", "*.mrpack"), ("Сборка Aura ZIP", "*.zip")])
        if not source:
            return
        if source.lower().endswith(".mrpack"):
            self._import_local_modrinth_pack(source)
            return
        if not messagebox.askyesno(
            "Aura Modpacks",
            "Установить моды, ресурспаки, шейдеры и конфиги из этой сборки? Перед заменой будет создана резервная копия.",
            parent=self.root,
        ):
            return
        try:
            with zipfile.ZipFile(source, "r") as archive:
                if "aura-modpack.json" not in archive.namelist():
                    raise ValueError("Это не сборка Aura: не найден aura-modpack.json")
                installed = self._extract_safe_game_archive(
                    archive, allowed_roots={"mods", "resourcepacks", "shaderpacks", "config", "aura-modpack.json"}
                )
            self._set_status(f"Импортировано файлов: {installed}", "#4ADE80")
            messagebox.showinfo(
                "Aura Modpacks",
                f"Сборка Aura установлена: {installed} файлов. Перед заменой сохранены оригиналы; перезапусти Minecraft.",
                parent=self.root,
            )
        except (OSError, zipfile.BadZipFile, ValueError, RuntimeError) as exc:
            messagebox.showerror("Aura Modpacks", f"Не удалось импортировать сборку: {exc}", parent=self.root)

    def _cloud_session_paths(self):
        session_file = os.path.join(DATA_DIR, "aura_cloud_session.json")
        device_file = os.path.join(DATA_DIR, "aura_cloud_device_id")
        return session_file, device_file

    def _cloud_api(self, required=True):
        session_file, device_file = self._cloud_session_paths()
        if not os.path.isfile(session_file):
            if required:
                raise AuraCloudError("Сначала войди в аккаунт Aura Cloud.")
            return None
        try:
            api = AuraCloudApi.from_session_file(session_file)
            api.device_file = __import__("pathlib").Path(device_file)
            return api
        except AuraCloudError:
            if required:
                raise
            return None

    def cloud_account(self):
        session_file, device_file = self._cloud_session_paths()
        api = self._cloud_api(required=False)
        if api is not None:
            try:
                account = api.account()
                if messagebox.askyesno(
                    "Аккаунт Aura Cloud",
                    f"Вход выполнен: {account.get('username', 'аккаунт')}. Выйти из аккаунта?",
                    parent=self.root,
                ):
                    api.logout(self.game_dir)
                    self._set_status("Выполнен выход из Aura Cloud", "#4ADE80")
                    messagebox.showinfo("Aura Cloud", "Локальная сессия завершена.", parent=self.root)
                return
            except AuraCloudError:
                pass

        settings = self._load_extra_settings()
        server_url = simpledialog.askstring(
            "Aura Cloud",
            "Введи HTTPS-адрес своего сервера Aura Cloud:",
            initialvalue=settings.get("cloud_api_url", "https://"),
            parent=self.root,
        )
        if not server_url:
            return
        username = simpledialog.askstring(
            "Aura Cloud", "Логин (3–24 символа):", parent=self.root
        )
        if not username:
            return
        password = simpledialog.askstring(
            "Aura Cloud", "Пароль (минимум 12 символов):", show="*", parent=self.root
        )
        if not password:
            return
        create_account = messagebox.askyesnocancel(
            "Aura Cloud",
            "Создать новый аккаунт?\n\nДа — регистрация.\nНет — войти в существующий аккаунт.",
            parent=self.root,
        )
        if create_account is None:
            return
        try:
            api = AuraCloudApi(server_url, session_file, device_file)
            account = api.register(username, password) if create_account else api.login(username, password)
            self._save_extra_settings({"cloud_api_url": api.base_url})
            link = api.link_game_instance(self.game_dir)
            self._set_status(f"Aura Cloud: вход выполнен ({account['username']})", "#4ADE80")
            messagebox.showinfo(
                "Aura Cloud",
                f"Готово! Аккаунт: {account['username']}\n\n"
                "Сессия защищена токеном. Пароль не сохраняется.\n"
                f"Игровой клиент подключён через:\n{link}\n\n"
                "Теперь можно синхронизировать настройки и резервные копии между компьютерами.",
                parent=self.root,
            )
        except (OSError, AuraCloudError) as exc:
            messagebox.showerror("Aura Cloud", f"Не удалось войти: {exc}", parent=self.root)

    def _write_cloud_link_for_game(self, quiet=False):
        """Связывает Fabric-клиент с серверным аккаунтом и, при желании, папкой облака."""
        settings = self._load_extra_settings()
        links = []
        folder = settings.get("cloud_folder")
        if folder and os.path.isdir(folder):
            try:
                root = ensure_cloud_root(folder)
                links.append(write_game_cloud_link(self.game_dir, root))
            except (OSError, ValueError) as exc:
                if not quiet:
                    self._set_status(f"Aura Cloud: {exc}", "#F87171")
        api = self._cloud_api(required=False)
        if api is not None:
            try:
                links.append(api.link_game_instance(self.game_dir))
            except (OSError, AuraCloudError) as exc:
                if not quiet:
                    self._set_status(f"Aura Cloud: {exc}", "#F87171")
        return links[-1] if links else None

    def choose_cloud_folder(self):
        folder = filedialog.askdirectory(
            parent=self.root,
            title="Выбери папку OneDrive, Google Drive или другого синхронизируемого диска",
        )
        if not folder:
            return
        try:
            cloud_root = ensure_cloud_root(folder)
            self._save_extra_settings({"cloud_folder": cloud_root})
            link = write_game_cloud_link(self.game_dir, cloud_root)
            api = self._cloud_api(required=False)
            if api is not None:
                link = api.link_game_instance(self.game_dir)
            self._set_status("Папка Aura Cloud подключена", "#4ADE80")
            messagebox.showinfo(
                "Aura Cloud",
                "Дополнительная папка для синхронизации готова.\n\n"
                f"Общая папка:\n{cloud_root}\n\n"
                f"Подключение игры записано в:\n{link}",
                parent=self.root,
            )
        except (OSError, ValueError, AuraCloudError) as exc:
            messagebox.showerror("Aura Cloud", f"Не удалось подключить папку: {exc}", parent=self.root)

    def sync_backup_to_cloud(self):
        settings = self._load_extra_settings()
        source = settings.get("last_backup")
        if not source or not os.path.isfile(source):
            source = filedialog.askopenfilename(
                parent=self.root,
                filetypes=[("ZIP архив", "*.zip")],
            )
        if source and not os.path.isfile(source):
            source = None

        completed = []
        failures = []
        api = self._cloud_api(required=False)
        if api is not None:
            try:
                self._write_cloud_link_for_game(quiet=True)
                config_path = os.path.join(self.game_dir, "config", "aura.json")
                saved = api.save_settings(config_path, self.mc_ver)
                completed.append("настройки сохранены на сервере")
                if source:
                    backup = api.upload_backup(source)
                    completed.append("ZIP-копия загружена на сервер")
                devices = api.list_devices()
                self._save_extra_settings({"cloud_api_url": api.base_url})
                completed.append(f"устройств в аккаунте: {len(devices)}")
            except (OSError, AuraCloudError) as exc:
                failures.append("сервер Aura Cloud: " + str(exc))

        folder = settings.get("cloud_folder")
        if folder and os.path.isdir(folder):
            try:
                cloud_root = ensure_cloud_root(folder)
                write_game_cloud_link(self.game_dir, cloud_root)
                self._save_extra_settings({"cloud_folder": cloud_root})
                config_path = os.path.join(self.game_dir, "config", "aura.json")
                device_id_path = os.path.join(self.game_dir, "config", "aura-cloud", "device-id")
                publish_settings_snapshot(cloud_root, config_path, self.mc_ver, device_id_path)
                if source:
                    sync_backup_archive(cloud_root, source)
                completed.append("дополнительная копия отправлена в папку облака")
                api = self._cloud_api(required=False)
                if api is not None:
                    api.link_game_instance(self.game_dir)
            except (OSError, ValueError, AuraCloudError) as exc:
                failures.append("папка облака: " + str(exc))

        if not completed:
            detail = "; ".join(failures) if failures else "Сначала войди в аккаунт Aura Cloud или выбери папку OneDrive/Google Drive."
            messagebox.showinfo("Aura Cloud", detail, parent=self.root)
            return

        self._write_cloud_link_for_game(quiet=True)
        self._set_status("Aura Cloud синхронизирован", "#4ADE80")
        message = "Готово!\n\n" + "\n".join("• " + item for item in completed)
        if source is None:
            message += "\n\nZIP-архив не выбран; синхронизированы только настройки."
        if failures:
            message += "\n\nНе удалось выполнить часть действий:\n" + "\n".join(failures)
        messagebox.showinfo("Aura Cloud", message, parent=self.root)
    def _build_about(self):
        page = tk.Frame(self.root, bg=PAGE_BG, highlightthickness=0)
        card = self._card(page)
        card.pack(fill="x", padx=22, pady=(22, 10))
        self._caption(card, "AURA CLIENT").pack(anchor="w", padx=18, pady=(16, 8))
        tk.Label(card, text=f"Версия {APP_VERSION}", font=("Segoe UI", 14, "bold"),
                 fg="#F0E5FF", bg=CARD_BG).pack(anchor="w", padx=18, pady=4)
        tk.Label(card, text="Играй. Настраивай. Твой мир — твои правила.",
                 font=("Segoe UI", 10), fg="#B99BFF", bg=CARD_BG).pack(anchor="w", padx=18)
        self._small_button(card, "Проверить обновления", self.check_updates,
                           bg="#6B32E8").pack(anchor="w", padx=18, pady=(12, 16))

        status_card = self._card(page)
        status_card.pack(fill="x", padx=22, pady=(0, 10))
        self._caption(status_card, "СОСТОЯНИЕ ЛАУНЧЕРА").pack(anchor="w", padx=18, pady=(12, 5))
        self.about_status_label = tk.Label(
            status_card, text=self.status_label.cget("text"),
            font=("Segoe UI", 9, "bold"), fg=self.status_label.cget("fg"), bg=CARD_BG)
        self.about_status_label.pack(anchor="w", padx=18, pady=(0, 5))
        version_row = tk.Frame(status_card, bg=CARD_BG)
        version_row.pack(fill="x", padx=18, pady=(0, 12))
        tk.Label(version_row, text="Minecraft:",
                 font=("Segoe UI", 8), fg="#8F86B8", bg=CARD_BG).pack(side="left")
        tk.Label(version_row, textvariable=self.version_title,
                 font=("Segoe UI", 8, "bold"), fg="#D9C8FF", bg=CARD_BG).pack(side="left", padx=(6, 0))

        news = self._card(page)
        news.pack(fill="x", padx=22, pady=(0, 18))
        self._caption(news, "НОВОСТИ AURA").pack(anchor="w", padx=18, pady=(14, 6))
        for title, description in (
            ("Aura Client", "Обновлённый интерфейс клиента и управление профилями."),
            ("Каталог Modrinth", "Отдельные разделы для модов, ресурспаков и шейдеров."),
            ("Друзья", "Локальный список игроков с возможностью добавить никнейм."),
        ):
            row = tk.Frame(news, bg=CARD_BG)
            row.pack(fill="x", padx=18, pady=4)
            tk.Label(row, text="✦", font=("Segoe UI", 12, "bold"),
                     fg="#B995FF", bg=CARD_BG).pack(side="left", padx=(0, 9))
            text_area = tk.Frame(row, bg=CARD_BG)
            text_area.pack(side="left", fill="x", expand=True)
            tk.Label(text_area, text=title, font=("Segoe UI", 9, "bold"),
                     fg="#F0E5FF", bg=CARD_BG).pack(anchor="w")
            tk.Label(text_area, text=description, font=("Segoe UI", 8),
                     fg="#A99BC8", bg=CARD_BG, wraplength=620, justify="left").pack(anchor="w")
        return page

    def _build_versions(self):
        page = tk.Frame(self.root, bg=PAGE_BG, highlightthickness=0)
        card = self._card(page)
        card.pack(fill="x", padx=22, pady=22)
        self._caption(card, "ВЕРСИЯ MINECRAFT").pack(anchor="w", padx=18, pady=(16, 6))
        mc_box = AuraCombo(card, textvariable=self.mc_ver_var, values=MC_VERSIONS, state="readonly",
                              font=("Segoe UI", 10))
        mc_box.pack(fill="x", padx=18)
        mc_box.bind("<<ComboboxSelected>>", self._change_mc_version)
        self._caption(card, "УСТАНОВЛЕННАЯ ВЕРСИЯ").pack(anchor="w", padx=18, pady=(14, 6))
        self.version_combo = AuraCombo(card, textvariable=self.version_var, state="readonly",
                                          font=("Segoe UI", 10))
        self.version_combo.pack(fill="x", padx=18)
        buttons = tk.Frame(card, bg=CARD_BG)
        buttons.pack(fill="x", padx=18, pady=(14, 8))
        self.install_btn = self._small_button(buttons, f"Установить Fabric {self.mc_ver}", self.install_fabric,
                                              bg="#6B32E8")
        self.install_btn.pack(side="left")
        self._small_button(buttons, "Скачать версию", self.download_minecraft_version,
                           bg="#3B3566").pack(side="left", padx=(8, 0))
        self._small_button(buttons, "Папка модов", self.open_mods_folder).pack(side="left", padx=(8, 0))
        tk.Label(card, text="Fabric ставится вместе с Fabric API, а клиент Aura кладётся в папку модов автоматически. У каждой версии свои моды и настройки.",
                 font=("Segoe UI", 9), fg="#8F86B8", bg=CARD_BG, wraplength=560, justify="left").pack(
            anchor="w", padx=18, pady=(0, 16))
        return page

    def _build_mods(self):
        self.mod_loaded = False
        self.mod_info = {}
        self.mod_offset = 0
        self.mod_limit = 30
        self.mod_total = 0
        self.mod_has_next = False
        self.mod_category = "mod"
        self.mod_page_busy = False
        self.mod_request_id = 0
        page = tk.Frame(self.root, bg=PAGE_BG, highlightthickness=0)
        card = self._card(page)
        card.pack(fill="both", expand=True, padx=22, pady=22)
        self.mod_title_label = self._caption(card, "МОДЫ")
        self.mod_title_label.pack(anchor="w", padx=18, pady=(16, 6))

        bar = tk.Frame(card, bg=CARD_BG)
        bar.pack(fill="x", padx=18)
        self.mod_query = tk.StringVar()
        self.mod_sort_var = tk.StringVar(value="Популярные")
        self.mod_sort_values = {"По релевантности": "relevance", "Популярные": "downloads",
                                "Новые": "newest", "По подпискам": "follows"}
        entry = AuraEntry(bar, textvariable=self.mod_query, bg="#0B0E15", fg=TEXT_COLOR, insertbackground=TEXT_COLOR,
                         relief="flat", font=("Segoe UI", 10))
        entry.pack(side="left", fill="x", expand=True, ipady=6)
        entry.bind("<Return>", lambda _e: self._search_mods(reset=True))
        self._small_button(bar, "Найти", lambda: self._search_mods(reset=True), bg="#6B32E8").pack(side="left", padx=(8, 0))
        sort_box = AuraCombo(bar, textvariable=self.mod_sort_var, values=list(self.mod_sort_values),
                                state="readonly", width=17, font=("Segoe UI", 9))
        sort_box.pack(side="left", padx=(8, 0))
        sort_box.bind("<<ComboboxSelected>>", lambda _e: self._search_mods(reset=True))

        # Фильтры каталога: версия игры, загрузчик и порядок выдачи.
        filters = tk.Frame(card, bg=CARD_BG)
        filters.pack(fill="x", padx=18, pady=(8, 0))
        tk.Label(filters, text="Minecraft:", font=("Segoe UI", 8, "bold"),
                 fg="#A99BCB", bg=CARD_BG).pack(side="left", padx=(0, 5))
        self.mod_version_var = tk.StringVar(value=self.mc_ver)
        version_values = list(dict.fromkeys([
            self.mc_ver, "Все версии", "1.21.11", "1.21.10", "1.21.9", "1.21.8",
            "1.21.7", "1.21.6", "1.21.5", "1.21.4", "1.20.6", "1.20.4",
            "1.20.1", "1.19.4", "1.18.2", "1.16.5", "26.3"
        ]))
        self.mod_version_box = AuraCombo(filters, textvariable=self.mod_version_var,
                                         values=version_values, state="readonly",
                                         width=12, font=("Segoe UI", 8))
        self.mod_version_box.pack(side="left")
        self.mod_version_box.bind("<<ComboboxSelected>>",
                                  lambda _e: self._search_mods(reset=True))
        tk.Label(filters, text="Загрузчик:", font=("Segoe UI", 8, "bold"),
                 fg="#A99BCB", bg=CARD_BG).pack(side="left", padx=(12, 5))
        self.mod_loader_var = tk.StringVar(value="Fabric")
        self.mod_loader_box = AuraCombo(filters, textvariable=self.mod_loader_var,
                                        values=("Любой", "Fabric", "Forge", "NeoForge"),
                                        state="readonly", width=11, font=("Segoe UI", 8))
        self.mod_loader_box.pack(side="left")
        self.mod_loader_box.bind("<<ComboboxSelected>>",
                                 lambda _e: self._search_mods(reset=True))
        self._small_button(filters, "Сбросить фильтры",
                           self._reset_mod_filters).pack(side="left", padx=(10, 0))

        self.mod_icon_cache = {}
        self.mod_icon_pending = set()
        self.mod_icon_refs = {}
        self.mod_icon_placeholders = {}
        self.mod_icons_dir = os.path.join(DATA_DIR, "modrinth_icons")
        os.makedirs(self.mod_icons_dir, exist_ok=True)

        tree = ttk.Treeview(card, columns=("name", "author", "downloads"), show="tree headings", height=10,
                            style="Aura.Treeview", selectmode="browse")
        tree.heading("#0", text="", anchor="center")
        tree.column("#0",width=52,minwidth=52,stretch=False,anchor="center")
        for key,title,width in (("name","Проект",330),("author","Автор",150),("downloads","Скачиваний",115)):
            tree.heading(key,text=title)
            tree.column(key,width=width,minwidth=90 if key=="name" else 70,
                        stretch=(key=="name"),anchor="w")
        # Treeview сохраняется как источник выбора для старых функций установки,
        # но пользователю показываем адаптивную сетку карточек.
        self.mod_tree = tree
        tree.bind("<<TreeviewSelect>>", self._show_mod_desc)
        self.mod_autoload_after = None
        cards_shell = tk.Frame(card, bg=CARD_BG)
        cards_shell.pack(fill="both", expand=True, padx=18, pady=(10, 0))
        self.mod_cards_canvas = tk.Canvas(cards_shell, bg=CARD_BG, highlightthickness=0, bd=0)
        self.mod_cards_scroll = ttk.Scrollbar(cards_shell, orient="vertical",
                                              command=self.mod_cards_canvas.yview)
        self.mod_cards_canvas.configure(yscrollcommand=self._on_mod_cards_scroll)
        self.mod_cards_canvas.pack(side="left", fill="both", expand=True)
        self.mod_cards_scroll.pack(side="right", fill="y")
        self.mod_cards_inner = tk.Frame(self.mod_cards_canvas, bg=CARD_BG)
        self.mod_cards_window = self.mod_cards_canvas.create_window(
            (0, 0), window=self.mod_cards_inner, anchor="nw")
        self.mod_cards_inner.bind("<Configure>", self._on_mod_cards_inner_configure)
        self.mod_cards_canvas.bind("<Configure>", self._on_mod_cards_canvas_configure)
        self.mod_card_widgets = {}
        # Карточка выбранного проекта: подробности и отдельное действие установки.
        self.mod_detail = tk.Frame(card, bg="#171329", highlightthickness=1, highlightbackground="#38285D")
        self.mod_detail.pack(fill="x", padx=18, pady=(10, 0))
        detail_top = tk.Frame(self.mod_detail, bg="#171329")
        detail_top.pack(fill="x", padx=12, pady=(10, 4))
        self.mod_detail_icon = tk.Label(detail_top, text="A", font=("Segoe UI", 18, "bold"),
                                        fg="#D8C7FF", bg="#30204D", width=3, height=2)
        self.mod_detail_icon.pack(side="left", padx=(0, 10))
        detail_head = tk.Frame(detail_top, bg="#171329")
        detail_head.pack(side="left", fill="x", expand=True)
        self.mod_detail_title = tk.Label(detail_head, text="Выбери проект в списке",
                                         font=("Segoe UI", 11, "bold"), fg=TEXT_COLOR,
                                         bg="#171329", anchor="w")
        self.mod_detail_title.pack(fill="x")
        self.mod_detail_meta = tk.Label(detail_head, text="Информация о проекте появится здесь",
                                        font=("Segoe UI", 8), fg="#A99BCB",
                                        bg="#171329", anchor="w")
        self.mod_detail_meta.pack(fill="x", pady=(3, 0))
        self.mod_detail_compat = tk.Label(self.mod_detail, text="Совместимость: выбери проект",
                                          font=("Segoe UI", 8, "bold"), fg="#BFA7FF",
                                          bg="#171329", anchor="w")
        self.mod_detail_compat.pack(fill="x", padx=12, pady=(2, 4))
        self.mod_desc = tk.Label(self.mod_detail, text="Выбери категорию и нажми «Найти».",
                                 font=("Segoe UI", 9), fg="#C2B8D8", bg="#171329",
                                 wraplength=540, justify="left", anchor="w")
        self.mod_desc.pack(fill="x", padx=12, pady=(0, 10))
        detail_actions = tk.Frame(self.mod_detail, bg="#171329")
        detail_actions.pack(fill="x", padx=12, pady=(0, 10))
        self.mod_detail_install = self._small_button(
            detail_actions, "Установить выбранный", self._install_selected_mod, bg="#6B32E8")
        self.mod_detail_install.pack(side="left")
        self.mod_detail_install.config(state="disabled")

        footer = tk.Frame(card, bg=CARD_BG)
        footer.pack(fill="x", padx=18, pady=(10, 16))
        self.mod_page_label = tk.Label(footer, text="Страница 1", font=("Segoe UI", 9), fg="#8F86B8", bg=CARD_BG)
        self.mod_page_label.pack(side="left")
        self.mod_prev_btn = self._small_button(footer, "← Назад", lambda: self._change_mod_page(-1))
        self.mod_prev_btn.pack(side="left", padx=(10, 4))
        self.mod_next_btn = self._small_button(footer, "Дальше →", lambda: self._change_mod_page(1))
        self.mod_next_btn.pack(side="left", padx=(0, 8))
        self.mod_prev_btn.config(state="disabled")
        self.mod_next_btn.config(state="disabled")
        self._small_button(footer, "Установить выбранный", self._install_selected_mod, bg="#6B32E8").pack(side="left")
        self._small_button(footer, "Папка", self.open_mods_folder).pack(side="left", padx=(8, 0))
        return page

    def _on_mod_cards_inner_configure(self, _event=None):
        if hasattr(self, "mod_cards_canvas"):
            self.mod_cards_canvas.configure(scrollregion=self.mod_cards_canvas.bbox("all"))

    def _on_mod_cards_canvas_configure(self, event):
        if hasattr(self, "mod_cards_canvas"):
            self.mod_cards_canvas.itemconfigure(self.mod_cards_window, width=event.width)

    def _on_mod_cards_scroll(self, first, last):
        self.mod_cards_scroll.set(first, last)
        try:
            near_bottom = float(last) >= 0.88
        except (TypeError, ValueError):
            near_bottom = False
        if (near_bottom and getattr(self, "mod_loaded", False)
                and self.mod_has_next and not self.mod_page_busy
                and getattr(self, "mod_autoload_after", None) is None):
            self.mod_page_label.config(text="Следующая страница загрузится через 2,5 сек…")
            self.mod_autoload_after = self.root.after(2500, self._load_next_mod_page)

    def _select_mod_card(self, slug):
        if not self.mod_tree.exists(slug):
            return
        self.mod_tree.selection_set(slug)
        self.mod_tree.focus(slug)
        self._show_mod_desc()
        for key, widgets in getattr(self, "mod_card_widgets", {}).items():
            frame = widgets.get("frame")
            if frame is not None:
                frame.config(highlightbackground="#B05CEB" if key == slug else "#38285D",
                             highlightthickness=2 if key == slug else 1)

    def _install_mod_card(self, slug):
        if getattr(self, "task_busy", False):
            return
        self._select_mod_card(slug)
        self._install_selected_mod()


    def _load_favorites(self):
        try:
            with open(FAVORITES_FILE, "r", encoding="utf-8") as f:
                data = json.load(f)
            return data if isinstance(data, list) else []
        except (OSError, ValueError):
            return []

    def _save_favorites(self):
        try:
            os.makedirs(DATA_DIR, exist_ok=True)
            temp = FAVORITES_FILE + ".tmp"
            with open(temp, "w", encoding="utf-8") as f:
                json.dump(self.favorites, f, ensure_ascii=False, indent=2)
            os.replace(temp, FAVORITES_FILE)
            return True
        except OSError as exc:
            messagebox.showerror("Избранное", f"Не удалось сохранить избранное: {exc}")
            return False

    def _favorite_key(self, slug, category):
        return f"{category}:{slug}"

    def _is_favorite(self, slug, category):
        key = self._favorite_key(slug, category)
        return any(item.get("key") == key for item in getattr(self, "favorites", []))

    def _toggle_favorite(self, slug, category):
        if not hasattr(self, "favorites"):
            self.favorites = self._load_favorites()
        key = self._favorite_key(slug, category)
        if any(item.get("key") == key for item in self.favorites):
            self.favorites = [item for item in self.favorites if item.get("key") != key]
        else:
            hit = getattr(self, "mod_info", {}).get(slug, {})
            self.favorites.append({
                "key": key, "slug": slug, "category": category,
                "title": str(hit.get("title") or slug),
                "author": str(hit.get("author") or "Автор неизвестен"),
                "project_id": hit.get("project_id") or slug,
                "downloads": int(hit.get("downloads") or 0),
                "icon_url": hit.get("icon_url") or "",
            })
        if self._save_favorites():
            if hasattr(self, "mod_card_widgets") and slug in self.mod_card_widgets:
                button = self.mod_card_widgets[slug].get("favorite")
                if button is not None and button.winfo_exists():
                    button.config(text="★" if self._is_favorite(slug, category) else "☆")
            if getattr(self, "current_page", None) == "favorites":
                self._refresh_favorites_page()

    def _build_favorites_page(self):
        page = tk.Frame(self.root, bg=PAGE_BG, highlightthickness=0)
        card = self._card(page)
        card.pack(fill="both", expand=True, padx=22, pady=22)
        self._caption(card, "СОХРАНЁННЫЕ ПРОЕКТЫ").pack(anchor="w", padx=18, pady=(16, 4))
        tk.Label(card, text="Моды, ресурспаки и шейдеры, отмеченные звёздочкой.",
                 font=("Segoe UI", 9), fg="#B9ADCF", bg=CARD_BG).pack(anchor="w", padx=18, pady=(0, 10))
        self.favorites_list = tk.Frame(card, bg=CARD_BG)
        self.favorites_list.pack(fill="both", expand=True, padx=18, pady=(0, 16))
        self.favorites = self._load_favorites()
        return page

    def _refresh_favorites_page(self):
        if not hasattr(self, "favorites_list"):
            return
        for child in self.favorites_list.winfo_children():
            child.destroy()
        self.favorites = self._load_favorites()
        if not self.favorites:
            tk.Label(self.favorites_list, text="Пока пусто. Нажми ☆ на карточке проекта в каталоге.",
                     font=("Segoe UI", 10), fg="#A99BCB", bg=CARD_BG).pack(anchor="w", pady=12)
            return
        labels = {"mod": "Мод", "resourcepack": "Ресурспак", "shader": "Шейдер"}
        for item in self.favorites:
            row = tk.Frame(self.favorites_list, bg="#171329", highlightthickness=1,
                           highlightbackground="#38285D")
            row.pack(fill="x", pady=4)
            info = tk.Frame(row, bg="#171329")
            info.pack(side="left", fill="x", expand=True, padx=12, pady=9)
            title_label = tk.Label(info, text=item.get("title") or item.get("slug", "Проект"),
                                    font=("Segoe UI", 10, "bold"), fg=TEXT_COLOR, bg="#171329",
                                    anchor="w", cursor="hand2")
            title_label.pack(fill="x")
            title_label.bind("<Button-1>", lambda _e, saved=dict(item): self._open_favorite(saved))
            meta = f"{labels.get(item.get('category'), 'Проект')} · {item.get('author', 'Автор неизвестен')}"
            tk.Label(info, text=meta, font=("Segoe UI", 8), fg="#A99BCB",
                     bg="#171329", anchor="w").pack(fill="x", pady=(3, 0))
            actions = tk.Frame(row, bg="#171329")
            actions.pack(side="right", padx=10, pady=8)
            self._small_button(actions, "Открыть",
                               lambda saved=dict(item): self._open_favorite(saved),
                               bg="#262941").pack(side="left", padx=(0, 6))
            self._small_button(actions, "Установить",
                               lambda saved=dict(item): self._open_favorite(saved, install=True),
                               bg="#6B32E8").pack(side="left", padx=(0, 6))
            self._small_button(actions, "Убрать",
                               lambda key=item.get("key"): self._remove_favorite(key),
                               bg="#30204D").pack(side="left")

    def _open_favorite(self, item, install=False):
        """Открывает сохранённый проект в соответствующем каталоге."""
        category = str(item.get("category") or "mod")
        page_key = {"mod": "mods", "resourcepack": "resourcepacks",
                    "shader": "shaders"}.get(category)
        if not page_key:
            messagebox.showinfo("Избранное", "Неизвестный тип проекта.", parent=self.root)
            return
        slug = str(item.get("slug") or item.get("project_id") or "")
        if not slug:
            self._set_status("У избранного проекта нет идентификатора", "#F87171")
            return
        self._favorite_open_target = {
            "slug": slug,
            "project_id": str(item.get("project_id") or slug),
            "install": bool(install),
        }
        if hasattr(self, "mod_query"):
            self.mod_query.set(str(item.get("title") or slug))
        self._nav(page_key)

    def _remove_favorite(self, key):
        self.favorites = [item for item in self._load_favorites() if item.get("key") != key]
        if self._save_favorites():
            self._refresh_favorites_page()

    def _render_mod_cards(self):
        if not hasattr(self, "mod_cards_inner"):
            return
        for child in self.mod_cards_inner.winfo_children():
            child.destroy()
        self.mod_card_widgets = {}
        items = [slug for slug in self.mod_info if self.mod_tree.exists(slug)]
        if not items:
            return
        try:
            width = max(320, self.mod_cards_canvas.winfo_width())
        except Exception:
            width = 640
        columns = 2 if width < 900 else 3
        for index, slug in enumerate(items):
            hit = self.mod_info.get(slug, {})
            title = str(hit.get("title") or slug)
            author = str(hit.get("author") or "Автор неизвестен")
            description = str(hit.get("description") or "Описание отсутствует.")
            downloads = f"{int(hit.get('downloads', 0)):,}".replace(",", " ")
            icon = self.mod_icon_refs.get(slug) or self.mod_icon_placeholders.get(slug)
            card = tk.Frame(self.mod_cards_inner, bg="#171329", highlightthickness=1,
                            highlightbackground="#B05CEB" if self.mod_tree.selection() and self.mod_tree.selection()[0] == slug else "#38285D")
            card.grid(row=index // columns, column=index % columns, sticky="nsew",
                      padx=6, pady=6)
            self.mod_cards_inner.grid_columnconfigure(index % columns, weight=1, uniform="modcards")
            top = tk.Frame(card, bg="#171329")
            top.pack(fill="x", padx=10, pady=(10, 5))
            icon_label = tk.Label(top, image=icon, text="" if icon else "A",
                                  font=("Segoe UI", 15, "bold"), fg="#D8C7FF",
                                  bg="#30204D", width=3, height=2)
            icon_label.pack(side="left", padx=(0, 8))
            heading = tk.Frame(top, bg="#171329")
            heading.pack(side="left", fill="x", expand=True)
            tk.Label(heading, text=title, font=("Segoe UI", 10, "bold"), fg=TEXT_COLOR,
                     bg="#171329", anchor="w", justify="left", wraplength=220).pack(fill="x")
            tk.Label(heading, text=author, font=("Segoe UI", 8), fg="#A99BCB",
                     bg="#171329", anchor="w").pack(fill="x", pady=(3, 0))
            tk.Label(card, text=description, font=("Segoe UI", 8), fg="#C2B8D8",
                     bg="#171329", anchor="nw", justify="left", wraplength=300,
                     height=3).pack(fill="x", padx=10, pady=(2, 5))
            category_names = {"mod": "Мод", "resourcepack": "Ресурспак", "shader": "Шейдер"}
            compat = f"{category_names.get(self.mod_category, 'Проект')} · Minecraft {self.mc_ver}"
            if self.mod_category == "mod":
                compat += " · Fabric"
            tk.Label(card, text=compat, font=("Segoe UI", 8, "bold"), fg="#BFA7FF",
                     bg="#171329", anchor="w").pack(fill="x", padx=10)
            bottom = tk.Frame(card, bg="#171329")
            bottom.pack(fill="x", padx=10, pady=(8, 10))
            tk.Label(bottom, text=f"↓ {downloads}", font=("Segoe UI", 8), fg="#8F86B8",
                     bg="#171329").pack(side="left")
            status = tk.Label(bottom, text="", font=("Segoe UI", 8), fg="#C4A5FF",
                              bg="#171329")
            status.pack(side="left", padx=(8, 0))
            install = self._small_button(bottom, "Установить",
                                         lambda project=slug: self._install_mod_card(project),
                                         bg="#6B32E8")
            install.pack(side="right")
            fav = self._small_button(bottom, "★" if self._is_favorite(slug, self.mod_category) else "☆",
                                     lambda project=slug, category=self.mod_category: self._toggle_favorite(project, category),
                                     bg="#30204D", fg="#E8D8FF")
            fav.pack(side="right", padx=(0, 6))
            self.mod_card_widgets[slug] = {"frame": card, "icon": icon_label,
                                           "status": status, "install": install, "favorite": fav}
            for widget in (card, top, icon_label, heading):
                widget.bind("<Button-1>", lambda _event, project=slug: self._select_mod_card(project))
        self.mod_cards_inner.update_idletasks()
        self.mod_cards_canvas.configure(scrollregion=self.mod_cards_canvas.bbox("all"))

    def _on_mod_tree_scroll(self, first, last):
        self.mod_tree_scrollbar.set(first, last)
        try:
            near_bottom = float(last) >= 0.88
        except (TypeError, ValueError):
            near_bottom = False
        if (near_bottom and getattr(self, "mod_loaded", False)
                and self.mod_has_next and not self.mod_page_busy
                and getattr(self, "mod_autoload_after", None) is None):
            self.mod_page_label.config(text="Следующая страница загрузится через 2,5 сек…")
            self.mod_autoload_after = self.root.after(2500, self._load_next_mod_page)

    def _load_next_mod_page(self):
        self.mod_autoload_after = None
        if self.current_page not in ("mods", "resourcepacks", "shaders") or self.mod_page_busy or not self.mod_has_next:
            return
        self._search_mods(reset=False, direction=1, append=True)

    def _set_mod_category(self, category):
        if category == self.mod_category:
            return
        self.mod_category = category
        self.mod_offset = 0
        self._search_mods(reset=True)

    def _change_mod_page(self, direction):
        """Переключение страниц каталога с проверкой границ и состояния загрузки."""
        if self.mod_page_busy or direction not in (-1, 1):
            return
        target_offset = self.mod_offset + direction * self.mod_limit
        if target_offset < 0:
            return
        if direction > 0 and not self.mod_has_next:
            return
        self._search_mods(reset=False, direction=direction)

    def _reset_mod_filters(self):
        """Возвращает каталог к текущей версии, Fabric и сортировке по популярности."""
        self.mod_version_var.set(self.mc_ver)
        self.mod_loader_var.set("Fabric")
        self.mod_sort_var.set("Популярные")
        self._search_mods(reset=True)

    def _search_mods(self, reset=True, direction=0, append=False):
        # Сначала вычисляем новую страницу, затем запускаем запрос.
        # При переключении нельзя менять offset, пока предыдущая страница загружается.
        if not reset and self.mod_page_busy:
            return
        if reset:
            next_offset = 0
        else:
            next_offset = self.mod_offset + direction * self.mod_limit
            if next_offset < 0 or (direction > 0 and not self.mod_has_next):
                return
        self.mod_offset = next_offset

        # Новая навигация/поиск всегда получает свой номер: медленный старый ответ
        # не должен затирать результаты уже выбранной категории.
        self.mod_request_id += 1
        request_id = self.mod_request_id
        query = self.mod_query.get().strip()
        selected_version = self.mod_version_var.get() if hasattr(self, "mod_version_var") else self.mc_ver
        mc = self.mc_ver if selected_version == "Все версии" else selected_version
        category = self.mod_category
        selected_loader = self.mod_loader_var.get() if hasattr(self, "mod_loader_var") else "Fabric"
        offset = self.mod_offset
        # Tkinter variables читаем только в главном GUI-потоке.
        # Фоновый поток получает готовые значения фильтров.
        sort_index = self.mod_sort_values.get(self.mod_sort_var.get(), "downloads")
        mod_limit = self.mod_limit
        self.mod_page_busy = True
        self.mod_loaded = False
        if hasattr(self, "mod_prev_btn"):
            self.mod_prev_btn.config(state="disabled")
            self.mod_next_btn.config(state="disabled")
        self.mod_append_request = bool(append and not reset)
        self.mod_desc.config(text=f"Загружаю { {'mod':'моды','resourcepack':'ресурспаки','shader':'шейдеры'}.get(category, 'проекты') } с Modrinth...")
        if not self.mod_append_request:
            self.mod_tree.delete(*self.mod_tree.get_children())
            self.mod_tree.insert("", "end", iid="__loading__", values=("Загрузка списка…", "Modrinth", ""))
            self.mod_info = {}
        else:
            self.mod_page_label.config(text="Загружаю продолжение каталога…")

        def work():
            base_facets = [[f"project_type:{category}"]]
            loader_facets = []
            if category == "mod" and selected_loader != "Любой":
                loader_tag = {"Fabric": "fabric", "Forge": "forge",
                              "NeoForge": "neoforge"}.get(selected_loader)
                if loader_tag:
                    loader_facets.append([f"categories:{loader_tag}"])
            base_facets.extend(loader_facets)
            # Не снимаем выбранный фильтр автоматически: пустая выдача
            # должна означать, что подходящих проектов действительно не найдено.
            facet_options = ([[[f"versions:{mc}"], *base_facets]]
                             if selected_version != "Все версии" else [base_facets])
            hits, total, error = [], 0, None
            last_error = None
            response_succeeded = False
            for facets in facet_options:
                params = {
                    "query": query,
                    "facets": json.dumps(facets),
                    "limit": str(mod_limit),
                    "offset": str(offset),
                    "index": sort_index,
                }
                url = "https://api.modrinth.com/v2/search?" + urllib.parse.urlencode(params)
                try:
                    request = urllib.request.Request(url, headers={"User-Agent": USER_AGENT})
                    with urllib.request.urlopen(request, timeout=25) as resp:
                        payload = json.loads(resp.read().decode("utf-8"))
                    hits = payload.get("hits", [])
                    total = int(payload.get("total", 0))
                    response_succeeded = True
                    if hits or facets is facet_options[-1]:
                        break
                except Exception as exc:
                    last_error = exc
            if not response_succeeded and last_error:
                error = last_error
            try:
                self.root.after(0, lambda rid=request_id, add=self.mod_append_request: self._fill_mods(
                    hits, error, mc, category, offset, total, rid, add))
            except Exception:
                pass

        threading.Thread(target=work, daemon=True).start()

    def _fill_mods(self, hits, error, mc, category, offset, total, request_id=None, append=False):
        if request_id is not None and request_id != self.mod_request_id:
            return
        self.mod_page_busy = False
        self.mod_loaded = not bool(error)
        if not append:
            self.mod_tree.delete(*self.mod_tree.get_children())
            self.mod_info = {}
        else:
            for marker in ("__loading__", "__error__", "__empty__"):
                if self.mod_tree.exists(marker):
                    self.mod_tree.delete(marker)
        if error:
            message = f"Не удалось загрузить каталог: {error}"
            self.mod_tree.insert("", "end", iid="__error__",values=("Ошибка загрузки",str(error),""))
            self.mod_page_label.config(text="Ошибка загрузки продолжения" if append else "Каталог недоступен")
            if hasattr(self, "mod_prev_btn"):
                self.mod_prev_btn.config(state="normal" if self.mod_offset > 0 else "disabled")
                self.mod_next_btn.config(state="normal" if self.mod_has_next else "disabled")
            self.mod_desc.config(text=message+" Проверь подключение к интернету и прокрути вниз, чтобы повторить.")
            return
        self.mod_total = max(0, int(total or 0))
        self.mod_has_next = offset + self.mod_limit < self.mod_total
        for hit in hits:
            project_id = hit.get("project_id")
            slug = hit.get("slug") or project_id
            if not slug:
                continue
            self.mod_info[slug] = hit
            downloads=f"{int(hit.get('downloads',0)):,}".replace(","," ")
            icon=self.mod_icon_refs.get(slug)
            if icon is None:
                icon=self.mod_icon_placeholders.get(slug)
                if icon is None:
                    icon=self._make_mod_placeholder()
                    self.mod_icon_placeholders[slug]=icon
            title=str(hit.get("title") or slug)
            author=str(hit.get("author") or "Автор неизвестен")
            self.mod_tree.insert("", "end", iid=slug,image=icon,values=(title,author,downloads))
            icon_url=hit.get("icon_url")
            if icon_url:
                self._queue_mod_icon(slug, icon_url)
        loaded_count = len([item for item in self.mod_tree.get_children() if not item.startswith("__")])
        page_number = offset // self.mod_limit + 1
        self.mod_page_label.config(
            text=f"Стр. {page_number} · показано {loaded_count:,} из {total:,}".replace(",", " "))
        if hasattr(self, "mod_prev_btn"):
            self.mod_prev_btn.config(state="normal" if offset > 0 else "disabled")
            self.mod_next_btn.config(state="normal" if self.mod_has_next else "disabled")
        if not hits:
            message = f"В этой категории пока нет результатов для Minecraft {mc}. Попробуй изменить запрос."
            self.mod_tree.insert("", "end", iid="__empty__", values=("Ничего не найдено", "", ""))
            if hasattr(self, "mod_next_btn"):
                self.mod_next_btn.config(state="disabled")
            self.mod_desc.config(text=message)
            self._render_mod_cards()
            return
        names = {"mod": "модов", "resourcepack": "ресурс-паков", "shader": "шейдеров",
                 "datapack": "датапаков", "plugin": "плагинов", "modpack": "сборок"}
        self.mod_desc.config(text=f"Найдено {names.get(category, 'проектов')} для Minecraft {mc}: "
                                  f"{len(hits)} на этой странице. Выбери проект для описания.")
        self._render_mod_cards()
        pending = getattr(self, "_favorite_open_target", None)
        if pending:
            match = next((slug for slug, hit in self.mod_info.items()
                          if slug == pending.get("slug")
                          or str(hit.get("project_id") or "") == pending.get("project_id")), None)
            self._favorite_open_target = None
            if match:
                self._select_mod_card(match)
                if pending.get("install"):
                    self.root.after(150, self._install_selected_mod)
            else:
                self._set_status("Проект не найден в текущей выдаче. Попробуй открыть его по названию.", "#FBBF24")

    @staticmethod
    def _make_mod_placeholder():
        """Фирменная заглушка для проекта, пока не загрузилась его обложка."""
        photo=tk.PhotoImage(width=36,height=36)
        photo.put("#24183B",to=(0,0,36,36))
        photo.put("#62439A",to=(2,2,34,4))
        photo.put("#262941",to=(2,32,34,34))
        photo.put("#B05CEB",to=(5,9,31,27))
        photo.put("#C4A5FF",to=(9,13,27,23))
        return photo

    def _queue_mod_icon(self, slug, icon_url):
        """Загружает миниатюру Modrinth в фоне; Tk/Pillow-объект создаётся только в GUI-потоке."""
        if slug in self.mod_icon_refs or slug in self.mod_icon_pending:
            return
        self.mod_icon_pending.add(slug)
        cache_path = os.path.join(self.mod_icons_dir, re.sub(r"[^a-zA-Z0-9_-]", "_", slug) + ".png")

        def worker():
            try:
                if os.path.isfile(cache_path):
                    with open(cache_path, "rb") as image_file:
                        raw = image_file.read()
                else:
                    request = urllib.request.Request(icon_url, headers={"User-Agent": USER_AGENT})
                    with urllib.request.urlopen(request, timeout=12) as response:
                        raw = response.read(2 * 1024 * 1024 + 1)
                    if len(raw) > 2 * 1024 * 1024:
                        raise ValueError("Слишком большая иконка")
                self.root.after(0, lambda data=raw: self._apply_mod_icon(slug, cache_path, data))
            except Exception:
                self.root.after(0, lambda: self.mod_icon_pending.discard(slug))

        threading.Thread(target=worker, daemon=True).start()

    def _apply_mod_icon(self,slug,cache_path,raw):
        self.mod_icon_pending.discard(slug)
        try:
            if Image is not None and ImageTk is not None:
                image=Image.open(io.BytesIO(raw)).convert("RGBA")
                image.thumbnail((36,36),Image.Resampling.LANCZOS)
                photo=ImageTk.PhotoImage(image)
                if not os.path.isfile(cache_path): image.save(cache_path,format="PNG")
            else:
                photo=tk.PhotoImage(data=base64.b64encode(raw))
                while photo.width()>36 or photo.height()>36: photo=photo.subsample(2,2)
                if not os.path.isfile(cache_path):
                    with open(cache_path,"wb") as icon_file: icon_file.write(raw)
            self.mod_icon_refs[slug]=photo
            if self.mod_tree.exists(slug):
                self.mod_tree.item(slug,image=photo)
                if self.mod_tree.selection() and self.mod_tree.selection()[0] == slug:
                    self.mod_detail_icon.config(image=photo, text="")
                    self.mod_detail_icon.image = photo
                card_widgets = getattr(self, "mod_card_widgets", {}).get(slug, {})
                icon_label = card_widgets.get("icon")
                if icon_label is not None and icon_label.winfo_exists():
                    icon_label.config(image=photo, text="")
                    icon_label.image = photo
        except Exception:
            # Заглушка остаётся на месте, если конкретная миниатюра не прочиталась.
            return

    def _show_mod_desc(self,_event=None):
        selected = self.mod_tree.selection()
        if not selected:
            return
        hit = self.mod_info.get(selected[0], {})
        if not hit:
            return
        title = str(hit.get("title") or hit.get("slug") or "Проект")
        author = str(hit.get("author") or "Автор неизвестен")
        description = str(hit.get("description") or "У проекта нет описания.")
        downloads = f"{int(hit.get('downloads', 0)):,}".replace(",", " ")
        categories = hit.get("categories") or []
        versions = hit.get("versions") or []
        category_names = {
            "mod": "Мод", "resourcepack": "Ресурспак", "shader": "Шейдер",
            "datapack": "Датапак", "modpack": "Сборка", "plugin": "Плагин",
        }
        category_label = category_names.get(self.mod_category, "Проект")
        self.mod_detail_title.config(text=title)
        self.mod_detail_meta.config(text=f"{category_label} · {author} · {downloads} скачиваний")
        if versions:
            compatible = self.mc_ver in versions
            compatibility = f"Совместимость: {'подтверждена' if compatible else 'версия не указана'} · Minecraft {self.mc_ver}"
        else:
            compatibility = f"Версия Minecraft: {self.mc_ver} · проверь совместимость на странице проекта"
        if self.mod_category == "mod":
            compatibility += " · Fabric"
        if categories:
            compatibility += " · " + ", ".join(str(item) for item in categories[:4])
        self.mod_detail_compat.config(text=compatibility)
        self.mod_desc.config(text=description)
        icon = self.mod_icon_refs.get(selected[0]) or self.mod_icon_placeholders.get(selected[0])
        if icon is not None:
            self.mod_detail_icon.config(image=icon, text="")
            self.mod_detail_icon.image = icon
        else:
            self.mod_detail_icon.config(image="", text="A")
            self.mod_detail_icon.image = None
        self.mod_detail_install.config(state="normal")

    def _choose_datapack_world(self):
        """Выбирает существующий мир, не позволяя установить датапак в случайную папку."""
        saves_dir = os.path.join(self.game_dir, "saves")
        try:
            worlds = sorted(
                name for name in os.listdir(saves_dir)
                if os.path.isfile(os.path.join(saves_dir, name, "level.dat"))
            )
        except OSError:
            worlds = []
        if not worlds:
            messagebox.showinfo("Datapacks", "Сначала создай или открой хотя бы один мир Minecraft.",
                                parent=self.root)
            return None
        prompt = "Доступные миры:\n" + "\n".join(worlds[:20])
        if len(worlds) > 20:
            prompt += f"\n…и ещё {len(worlds) - 20}"
        prompt += "\n\nВведи точное имя папки мира:"
        name = simpledialog.askstring("Выбор мира", prompt, parent=self.root)
        if not name:
            return None
        name = name.strip()
        if name not in worlds:
            messagebox.showwarning("Datapacks", "Такого мира нет в списке. Ничего не установлено.",
                                   parent=self.root)
            return None
        return os.path.join(saves_dir, name)


    def _import_local_modrinth_pack(self, source=None):
        """Импортирует локальный .mrpack в отдельный профиль Aura."""
        if getattr(self, "task_busy", False):
            messagebox.showinfo("Aura Client", "Дождись окончания текущей задачи.", parent=self.root)
            return
        if not source:
            source = filedialog.askopenfilename(
                parent=self.root,
                filetypes=[("Сборка Modrinth (*.mrpack)", "*.mrpack"), ("Все файлы", "*.*")],
            )
        if not source:
            return

        try:
            max_archive_size = 512 * 1024 * 1024
            size = os.path.getsize(source)
            if size <= 0 or size > max_archive_size:
                raise ValueError("Файл .mrpack пустой или превышает лимит 512 МБ.")
            with open(source, "rb") as stream:
                archive_data = stream.read(max_archive_size + 1)
            if len(archive_data) > max_archive_size:
                raise ValueError("Файл .mrpack превышает лимит 512 МБ.")

            with zipfile.ZipFile(io.BytesIO(archive_data), "r") as archive:
                validate_zip_archive(
                    archive,
                    allowed_roots={
                        "modrinth.index.json", "icon.png", "overrides",
                        "client-overrides", "server-overrides",
                    },
                    max_entries=20000,
                    max_file_size=200 * 1024 * 1024,
                    max_total_size=1024 * 1024 * 1024,
                    max_ratio=200,
                )
                try:
                    manifest = json.loads(archive.read("modrinth.index.json").decode("utf-8"))
                except (KeyError, ValueError, UnicodeDecodeError) as exc:
                    raise ValueError("В .mrpack отсутствует корректный modrinth.index.json.") from exc

            if not isinstance(manifest, dict) or manifest.get("formatVersion") != 1 or manifest.get("game") != "minecraft":
                raise ValueError("Этот файл не является поддерживаемой сборкой Modrinth для Minecraft.")
            dependencies = manifest.get("dependencies")
            entries = manifest.get("files")
            if not isinstance(dependencies, dict) or not isinstance(entries, list):
                raise ValueError("Манифест .mrpack содержит некорректные разделы.")
            mc_version = dependencies.get("minecraft")
            loader_version = dependencies.get("fabric-loader")
            if not isinstance(mc_version, str) or mc_version not in MC_VERSIONS:
                raise ValueError(
                    f"Версия Minecraft {mc_version!r} пока не поддерживается этой версией Aura. "
                    f"Доступны: {', '.join(MC_VERSIONS)}."
                )
            if not isinstance(loader_version, str) or not re.fullmatch(r"[0-9A-Za-z.+-]{1,40}", loader_version):
                raise ValueError("Сейчас Aura поддерживает локальные .mrpack со сборщиком Fabric.")
            if len(entries) > 20000:
                raise ValueError("В манифесте слишком много файлов (лимит 20 000).")

            pack_name = str(manifest.get("name") or "Modrinth Pack").strip()[:100]
            manifest_version = str(manifest.get("versionId") or "").strip()
            profile_base = game_profiles.clean_name(pack_name[:24]) or "Modrinth Pack"
            saved_profiles = game_profiles.load(self.profiles_path)
            used_names = {name.casefold() for name in saved_profiles}
            profiles_root = os.path.join(self.mc_dir, "instances", "profiles")
            if os.path.isdir(profiles_root) and not os.path.islink(profiles_root):
                with os.scandir(profiles_root) as existing_profiles:
                    used_names.update(
                        item.name.casefold()
                        for item in existing_profiles
                        if item.is_dir(follow_symlinks=False) and not item.is_symlink()
                    )
            profile_name = profile_base
            if profile_name.casefold() in used_names:
                for number in range(2, 1000):
                    suffix = f" {number}"
                    candidate = profile_base[:24 - len(suffix)].rstrip() + suffix
                    if candidate.casefold() not in used_names:
                        profile_name = candidate
                        break
                else:
                    raise ValueError("Не удалось подобрать свободное имя игрового профиля.")

            profile_id = f"fabric-loader-{loader_version}-{mc_version}"
            client_files = sum(
                1 for entry in entries
                if isinstance(entry, dict)
                and isinstance(entry.get("env") or {}, dict)
                and (entry.get("env") or {}).get("client") != "unsupported"
            )
            version_text = f" ({manifest_version})" if manifest_version else ""
            prompt = (
                f"Найден модпак: {pack_name}{version_text}\n"
                f"Minecraft: {mc_version}\nFabric Loader: {loader_version}\n"
                f"Файлов сборки: {client_files}\n\n"
                f"Aura создаст отдельный профиль «{profile_name}», установит моды и настройки "
                "сборки и сохранит остальные профили без изменений. Продолжить?"
            )
            if not messagebox.askyesno("Импорт Modrinth Modpack", prompt, parent=self.root):
                return
        except (OSError, zipfile.BadZipFile, ValueError, TypeError) as exc:
            messagebox.showerror("Импорт Modrinth Modpack", f"Не удалось прочитать сборку: {exc}",
                                 parent=self.root)
            return

        # Сохраняем настройки активного профиля перед переключением на новую сборку.
        self._save_settings()
        previous_profile = self.profile
        previous_mc_version = self.mc_ver
        previous_mc_var = self.mc_ver_var.get()
        previous_version = self.version_var.get()
        self.profile = profile_name
        self.mc_ver = mc_version
        self.mc_ver_var.set(mc_version)
        if getattr(self, "side_info", None) is not None:
            self.side_info.config(text=f"Aura Client {APP_VERSION}  /  Minecraft {mc_version}")
        home_page.refresh(self)

        profile_info = {
            "format": 1,
            "name": pack_name,
            "pack_version": manifest_version,
            "minecraft_version": mc_version,
            "loader": "fabric",
            "loader_version": loader_version,
            "profile_id": profile_id,
        }

        def completed(_result):
            saved = game_profiles.load(self.profiles_path)
            saved[profile_name] = self.profile_snapshot()
            game_profiles.save(self.profiles_path, saved)
            self._save_settings()
            self._refresh_versions()
            self.version_var.set(profile_id)
            if getattr(self, "side_info", None) is not None:
                self.side_info.config(text=f"Aura Client {APP_VERSION}  /  Minecraft {mc_version}")
            home_page.refresh(self)
            messagebox.showinfo(
                "Импорт Modrinth Modpack",
                f"Сборка «{pack_name}» установлена в отдельный профиль «{profile_name}».\n\n"
                f"Minecraft {mc_version}, Fabric {loader_version}.\n"
                "Профиль уже выбран — можно запускать игру.",
                parent=self.root,
            )

        def failed(_error):
            self.profile = previous_profile
            self.mc_ver = previous_mc_version
            self.mc_ver_var.set(previous_mc_var)
            self.version_var.set(previous_version)
            if getattr(self, "side_info", None) is not None:
                self.side_info.config(text=f"Aura Client {APP_VERSION}  /  Minecraft {previous_mc_version}")
            home_page.refresh(self)

        self._import_selected_modpack(
            pack_name,
            {},
            local_archive_data=archive_data,
            local_profile_info=profile_info,
            on_complete=completed,
            on_error=failed,
        )

    def _import_selected_modpack(
        self, slug, hit, local_archive_data=None, local_profile_info=None,
        on_complete=None, on_error=None,
    ):
        """Скачивает или читает локальный Modrinth-пак и атомарно применяет его клиентские файлы."""
        if local_profile_info is None and not messagebox.askyesno(
            "Импорт сборки Modrinth",
            "Сборка будет добавлена в текущий профиль Minecraft. Моды и клиентские настройки "
            "будут сначала проверены и подготовлены отдельно. Перед заменой файлов создаётся резервная копия. Продолжить?",
            parent=self.root,
        ):
            return

        def task():
            if local_archive_data is None:
                headers = {"User-Agent": USER_AGENT}
                project_id = hit.get("project_id") or slug
                params = urllib.parse.urlencode({"game_versions": json.dumps([self.mc_ver])})
                versions_url = MODRINTH_URL.format(project_id) + params
                with urllib.request.urlopen(
                    urllib.request.Request(versions_url, headers=headers), timeout=25
                ) as response:
                    if not response.geturl().startswith("https://"):
                        raise RuntimeError("Сервер Modrinth перенаправил запрос на небезопасный адрес")
                    versions = json.loads(response.read(10 * 1024 * 1024 + 1).decode("utf-8"))
                if not isinstance(versions, list) or not versions:
                    raise RuntimeError(f"Нет сборки для Minecraft {self.mc_ver}")
                releases = [item for item in versions if item.get("version_type") == "release"]
                chosen = (releases or versions)[0]
                files = chosen.get("files", [])
                info = next((item for item in files if item.get("primary")), files[0] if files else None)
                if not isinstance(info, dict) or not isinstance(info.get("url"), str):
                    raise RuntimeError("У сборки нет файла для скачивания")
                archive_data = self._download_project_file(info["url"], "Скачивание архива Modrinth", timeout=120)
                archive_hashes = info.get("hashes") or {}
                if archive_hashes.get("sha512") and hashlib.sha512(archive_data).hexdigest().lower() != str(archive_hashes["sha512"]).lower():
                    raise RuntimeError("Архив сборки повреждён (SHA-512 не совпал)")
                if archive_hashes.get("sha1") and hashlib.sha1(archive_data).hexdigest().lower() != str(archive_hashes["sha1"]).lower():
                    raise RuntimeError("Архив сборки повреждён (SHA-1 не совпал)")
                if not archive_hashes.get("sha512") and not archive_hashes.get("sha1"):
                    raise RuntimeError("У Modrinth отсутствует контрольная сумма архива")
            else:
                archive_data = local_archive_data

            game_root = os.path.realpath(os.path.abspath(self.game_dir))
            stage_root = os.path.join(game_root, ".aura-modpack-stage-" + uuid.uuid4().hex)
            os.makedirs(stage_root, exist_ok=False)
            staged_files = []
            seen_targets = set()
            warnings = []
            installed = 0
            downloaded_total = 0
            profile_dir = None
            profile_backup = os.path.join(stage_root, ".fabric-profile-before")
            profile_existed = False
            profile_changed = False
            allowed_targets = {
                "mods", "config", "resourcepacks", "shaderpacks", "datapacks",
                "defaultconfigs", "kubejs", "scripts", "global_packs",
                "options.txt",
            }

            def stage_bytes(relative, data):
                normalized = normalize_relative_path(relative, allowed_targets)
                parts = normalized.split("/")
                if (len(parts) == 2 and parts[0].casefold() == "mods"
                        and parts[1].casefold().startswith("aura-client-")
                        and parts[1].casefold().endswith(".jar")):
                    raise RuntimeError("Сборка не может заменять встроенный Aura Client")
                key = normalized.casefold()
                if key in seen_targets:
                    raise RuntimeError(f"В сборке повторяется путь назначения: {normalized}")
                seen_targets.add(key)
                destination = os.path.join(stage_root, "payload", *normalized.split("/"))
                os.makedirs(os.path.dirname(destination), exist_ok=True)
                with open(destination, "wb") as stream:
                    stream.write(data)
                    stream.flush()
                    os.fsync(stream.fileno())
                staged_files.append((normalized, destination))

            try:
                with zipfile.ZipFile(io.BytesIO(archive_data)) as pack:
                    members = validate_zip_archive(
                        pack,
                        allowed_roots={
                            "modrinth.index.json", "icon.png", "overrides",
                            "client-overrides", "server-overrides",
                        },
                        max_entries=20000, max_file_size=200 * 1024 * 1024,
                        max_total_size=1024 * 1024 * 1024, max_ratio=200,
                    )
                    try:
                        manifest = json.loads(pack.read("modrinth.index.json").decode("utf-8"))
                    except (KeyError, ValueError, UnicodeDecodeError) as exc:
                        raise RuntimeError("В архиве нет корректного modrinth.index.json") from exc
                    if not isinstance(manifest, dict) or manifest.get("game") != "minecraft":
                        raise RuntimeError("Манифест сборки имеет неверный формат или это не Minecraft")
                    deps = manifest.get("dependencies")
                    entries = manifest.get("files")
                    if not isinstance(deps, dict) or not isinstance(entries, list):
                        raise RuntimeError("Манифест сборки содержит некорректные разделы")
                    if len(entries) > 20000:
                        raise RuntimeError("В манифесте слишком много файлов (лимит 20 000)")
                    if deps.get("minecraft") != self.mc_ver:
                        raise RuntimeError(
                            f"Сборка рассчитана на Minecraft {deps.get('minecraft')}, выбран {self.mc_ver}"
                        )
                    loader_version = deps.get("fabric-loader")
                    if not isinstance(loader_version, str) or not re.fullmatch(r"[0-9A-Za-z.+-]{1,40}", loader_version):
                        raise RuntimeError("Поддерживаются только корректные сборки Fabric")

                    # Сначала валидируем и скачиваем все моды в staging. Папка игры пока не меняется.
                    for entry in entries:
                        if not isinstance(entry, dict):
                            raise RuntimeError("В списке файлов сборки найдена неверная запись")
                        env = entry.get("env") or {}
                        if not isinstance(env, dict):
                            raise RuntimeError("В манифесте неверно заполнено поле env")
                        if env.get("client") == "unsupported":
                            continue
                        relative = normalize_relative_path(entry.get("path"), allowed_targets)
                        urls = entry.get("downloads") or []
                        required = entry.get("required", True)
                        if not isinstance(required, bool):
                            raise RuntimeError(f"Неверный флаг required для {relative}")
                        if not urls:
                            if required:
                                raise RuntimeError(f"Нет ссылки для обязательного файла: {relative}")
                            warnings.append(f"необязательный файл пропущен: {relative}")
                            continue
                        url = urls[0]
                        parsed_url = urllib.parse.urlparse(url) if isinstance(url, str) else None
                        if not parsed_url or parsed_url.scheme != "https" or not parsed_url.netloc:
                            raise RuntimeError(f"Небезопасная ссылка для файла сборки: {relative}")
                        expected = entry.get("hashes") or {}
                        if not isinstance(expected, dict):
                            raise RuntimeError(f"Некорректные контрольные суммы: {relative}")
                        checks = {}
                        for algorithm, length in (("sha512", 128), ("sha1", 40)):
                            if algorithm in expected:
                                value = expected[algorithm]
                                if not isinstance(value, str) or not re.fullmatch(rf"[0-9a-fA-F]{{{length}}}", value):
                                    raise RuntimeError(f"Некорректная {algorithm.upper()} для {relative}")
                                checks[algorithm] = value.lower()
                        if required and not checks:
                            raise RuntimeError(f"Нет контрольной суммы для обязательного файла: {relative}")
                        try:
                            data = self._download_project_file(url, f"Скачивание {os.path.basename(relative)}", timeout=120)
                            if len(data) > 200 * 1024 * 1024:
                                raise RuntimeError("файл больше 200 МБ")
                            next_total = downloaded_total + len(data)
                            if next_total > 1024 * 1024 * 1024:
                                raise RuntimeError("Общий размер загруженных файлов превышает лимит 1 ГБ")
                            if "sha512" in checks and hashlib.sha512(data).hexdigest() != checks["sha512"]:
                                raise RuntimeError("SHA-512 не совпал")
                            if "sha1" in checks and hashlib.sha1(data).hexdigest() != checks["sha1"]:
                                raise RuntimeError("SHA-1 не совпал")
                            stage_bytes(relative, data)
                            downloaded_total = next_total
                            installed += 1
                        except Exception as exc:
                            if required:
                                raise RuntimeError(f"Не удалось подготовить {relative}: {exc}") from exc
                            warnings.append(f"{relative}: {exc}")

                    # Извлекаем только overrides и client-overrides; серверную часть игнорируем.
                    extracted_total = 0
                    for member, archive_path in members:
                        if member.is_dir():
                            continue
                        if archive_path.startswith("overrides/"):
                            relative = archive_path[len("overrides/"):]
                        elif archive_path.startswith("client-overrides/"):
                            relative = archive_path[len("client-overrides/"):]
                        else:
                            continue
                        if not relative:
                            continue
                        relative = normalize_relative_path(relative, allowed_targets)
                        if member.file_size > 100 * 1024 * 1024:
                            raise RuntimeError(f"Файл настроек слишком большой: {relative}")
                        extracted_total += member.file_size
                        if extracted_total > 500 * 1024 * 1024:
                            raise RuntimeError("Папка клиентских настроек превышает лимит 500 МБ")
                        stage_bytes(relative, pack.read(member))

                    if downloaded_total + extracted_total > 1024 * 1024 * 1024:
                        raise RuntimeError("Общий размер сборки превышает лимит установки 1 ГБ")

                if not staged_files:
                    raise RuntimeError("В сборке нет клиентских файлов для установки")

                if local_profile_info is not None:
                    marker_path = os.path.join(stage_root, "payload", MRPACK_MARKER)
                    with open(marker_path, "w", encoding="utf-8") as marker_file:
                        json.dump(local_profile_info, marker_file, ensure_ascii=False, indent=2)
                        marker_file.flush()
                        os.fsync(marker_file.fileno())
                    staged_files.append((MRPACK_MARKER, marker_path))

                profile_id = f"fabric-loader-{loader_version}-{self.mc_ver}"
                profile_dir = os.path.join(self.mc_dir, "versions", profile_id)
                if os.path.islink(profile_dir):
                    raise RuntimeError("Папка профиля Fabric является символической ссылкой")
                if os.path.exists(profile_dir) and not os.path.isdir(profile_dir):
                    raise RuntimeError("На месте профиля Fabric находится файл вместо папки")
                profile_existed = os.path.isdir(profile_dir)
                if profile_existed:
                    for profile_root, profile_dirs, profile_files in os.walk(profile_dir, followlinks=False):
                        if any(os.path.islink(os.path.join(profile_root, name))
                               for name in profile_dirs + profile_files):
                            raise RuntimeError("В существующем профиле Fabric найдена символическая ссылка")
                    shutil.copytree(profile_dir, profile_backup)

                try:
                    minecraft_launcher_lib.fabric.install_fabric(
                        self.mc_ver, self.mc_dir, loader_version=loader_version,
                        callback=self._progress_callback(), java=self._find_java(self.mc_ver),
                    )
                    profile_changed = True
                    valid, reason = self._verify_fabric_profile_files(profile_id)
                    if not valid:
                        raise RuntimeError(f"Fabric установился неполностью: {reason}")

                    backup_path, applied = apply_file_transaction(
                        game_root, staged_files, "aura-import-backups", "modpack-import"
                    )
                except Exception:
                    # Не оставляем частичный профиль Fabric, созданный неудачным импортом.
                    if profile_changed or os.path.exists(profile_dir):
                        if os.path.isdir(profile_dir) and not os.path.islink(profile_dir):
                            shutil.rmtree(profile_dir, ignore_errors=True)
                        elif os.path.exists(profile_dir):
                            os.remove(profile_dir)
                        if profile_existed and os.path.isdir(profile_backup):
                            shutil.copytree(profile_backup, profile_dir, symlinks=True)
                    raise

                self.root.after(0, lambda v=profile_id: (self.version_var.set(v), self._refresh_versions()))
                note = f"; резервная копия: {os.path.relpath(backup_path, game_root)}"
                if warnings:
                    note += "; пропущено необязательных файлов: " + str(len(warnings))
                return (
                    f"Сборка «{manifest.get('name') or slug}» импортирована: {applied} файлов"
                    f"{note}. Перезапусти Minecraft."
                )
            finally:
                shutil.rmtree(stage_root, ignore_errors=True)

        self._start_task(
            f"Импортирую сборку {slug}...", task,
            on_complete=on_complete, on_error=on_error,
        )

    def _install_selected_mod(self):
        selected = self.mod_tree.selection()
        if not selected:
            self._set_status("Выбери проект в списке", "#F87171")
            return
        slug = selected[0]
        hit = self.mod_info.get(slug, {})
        category = self.mod_category
        if getattr(self, "task_busy", False):
            self._set_mod_card_status(slug, "Другая задача…", "#FBBF24")
            return
        self._set_mod_card_status(slug, "Скачивание…", "#38BDF8")
        if category == "plugin":
            self._set_mod_card_status(slug, "Недоступно", "#FBBF24")
            messagebox.showinfo("Плагины Modrinth",
                                "Плагины устанавливаются в папку plugins на сервере Minecraft. "
                                "Этот лаунчер управляет клиентской игрой, поэтому здесь их установка недоступна.",
                                parent=self.root)
            return
        if category == "modpack":
            self._set_mod_card_status(slug, "Импорт сборки…", "#38BDF8")
            self._import_selected_modpack(slug, hit)
            return
        if category == "datapack":
            world_dir = self._choose_datapack_world()
            if not world_dir:
                return

            def install_datapack():
                target_dir = os.path.join(world_dir, "datapacks")
                os.makedirs(target_dir, exist_ok=True)
                params = urllib.parse.urlencode({"game_versions": json.dumps([self.mc_ver])})
                url = MODRINTH_URL.format(hit.get("project_id") or slug) + params
                headers = {"User-Agent": USER_AGENT}
                with urllib.request.urlopen(urllib.request.Request(url, headers=headers), timeout=25) as resp:
                    versions = json.loads(resp.read().decode("utf-8"))
                if not versions:
                    raise RuntimeError(f"Нет версии для Minecraft {self.mc_ver}")
                releases = [v for v in versions if v.get("version_type") == "release"]
                chosen = (releases or versions)[0]
                files = chosen.get("files", [])
                if not files:
                    raise RuntimeError("У датапака нет файла для скачивания")
                info = next((f for f in files if f.get("primary")), files[0])
                with urllib.request.urlopen(urllib.request.Request(info["url"], headers=headers), timeout=120) as resp:
                    data = resp.read()
                hashes = info.get("hashes", {})
                if hashes.get("sha512") and hashlib.sha512(data).hexdigest() != hashes["sha512"]:
                    raise RuntimeError("Датапак скачался повреждённым")
                if hashes.get("sha1") and hashlib.sha1(data).hexdigest() != hashes["sha1"]:
                    raise RuntimeError("Датапак скачался повреждённым")
                filename = os.path.basename(info.get("filename") or slug + ".zip")
                if not filename.lower().endswith(".zip"):
                    raise RuntimeError("Файл датапака должен быть ZIP-архивом")
                import io
                try:
                    with zipfile.ZipFile(io.BytesIO(data)) as archive:
                        if archive.testzip() is not None or "pack.mcmeta" not in archive.namelist():
                            raise RuntimeError("ZIP не похож на корректный датапак Minecraft")
                except zipfile.BadZipFile as exc:
                    raise RuntimeError("Скачанный файл не является корректным ZIP-архивом") from exc
                target = os.path.join(target_dir, filename)
                with open(target + ".part", "wb") as f:
                    f.write(data)
                os.replace(target + ".part", target)
                return f"Датапак установлен в мир «{os.path.basename(world_dir)}»: {filename}"

            self._start_task(
                f"Скачиваю датапак {slug}...", install_datapack,
                on_complete=lambda _result, project=slug: self._set_mod_card_status(project, "Установлено", "#4ADE80"),
                on_error=lambda _error, project=slug: self._set_mod_card_status(project, "Ошибка установки", "#F87171"))
            return

        def task():
            if category == "mod":
                target_dir = os.path.join(self.game_dir, "mods")
                os.makedirs(target_dir, exist_ok=True)
                name = self._download_mod(slug, target_dir)
                if not name:
                    return "Мод уже был обработан или установлен"
                return f"Мод установлен: {name}"
            folder = "resourcepacks" if category == "resourcepack" else "shaderpacks"
            target_dir = os.path.join(self.game_dir, folder)
            os.makedirs(target_dir, exist_ok=True)
            params = urllib.parse.urlencode({"game_versions": json.dumps([self.mc_ver])})
            url = MODRINTH_URL.format(hit.get("project_id") or slug) + params
            headers = {"User-Agent": USER_AGENT}
            with urllib.request.urlopen(urllib.request.Request(url, headers=headers), timeout=25) as resp:
                versions = json.loads(resp.read().decode("utf-8"))
            if not versions:
                raise RuntimeError(f"Нет совместимой версии для Minecraft {self.mc_ver}")
            releases = [v for v in versions if v.get("version_type") == "release"]
            chosen = (releases or versions)[0]
            files = chosen.get("files", [])
            if not files:
                raise RuntimeError("У проекта нет файла для скачивания")
            info = next((f for f in files if f.get("primary")), files[0])
            target_name = os.path.basename(info.get("filename") or slug + ".zip")
            target = os.path.join(target_dir, target_name)
            if os.path.isfile(target):
                return f"Уже установлено: {target_name}"
            data = self._download_project_file(info["url"], f"Скачивание {slug}")
            if info.get("hashes", {}).get("sha512") and hashlib.sha512(data).hexdigest() != info["hashes"]["sha512"]:
                raise RuntimeError("Файл скачался повреждённым")
            target = os.path.join(target_dir, target_name)
            with open(target + ".part", "wb") as f:
                f.write(data)
            os.replace(target + ".part", target)
            label = "Ресурс-пак" if category == "resourcepack" else "Шейдер"
            return f"{label} установлен: {os.path.basename(target)}"

        self._start_task(
            f"Скачиваю {slug}...", task,
            on_complete=lambda _result, project=slug: self._set_mod_card_status(project, "Установлено", "#4ADE80"),
            on_error=lambda _error, project=slug: self._set_mod_card_status(project, "Ошибка установки", "#F87171"))

    def _build_gfx(self):
        page = tk.Frame(self.root, bg=PAGE_BG, highlightthickness=0)
        card = self._card(page)
        card.pack(fill="x", padx=22, pady=22)
        self._caption(card, "ГРАФИКА И FPS").pack(anchor="w", padx=18, pady=(16, 0))
        style = dict(bg=CARD_BG, fg=TEXT_COLOR, selectcolor="#0B0E15", activebackground=CARD_BG,
                     activeforeground=TEXT_COLOR, font=("Segoe UI", 10))
        scale = dict(orient="horizontal", font=("Segoe UI", 9, "bold"), bg=CARD_BG, fg=SUBTEXT_COLOR,
                     troughcolor="#0B0E15", highlightthickness=0, activebackground="#6B32E8",
                     command=lambda _v: self._gfx_changed())
        AuraCheckbutton(card, text="Применять при каждом запуске игры", variable=self.gfx_on_var,
                       command=self._gfx_changed, **style).pack(anchor="w", padx=14, pady=(6, 0))
        AuraCheckbutton(card, text="Авто: лаунчер сам выберет дальность по моему железу", variable=self.gfx_auto_var,
                       command=self._gfx_changed, **style).pack(anchor="w", padx=14)
        self.gfx_auto_label = tk.Label(card, text="", font=("Segoe UI", 9), fg="#8F86B8", bg=CARD_BG, anchor="w")
        self.gfx_auto_label.pack(anchor="w", padx=18)
        self.gfx_render_scale = tk.Scale(card, from_=2, to=32, variable=self.gfx_render_var,
                                         label="ДАЛЬНОСТЬ ПРОРИСОВКИ (чанков)", **scale)
        self.gfx_render_scale.pack(fill="x", padx=18, pady=(4, 0))
        self.gfx_sim_scale = tk.Scale(card, from_=5, to=32, variable=self.gfx_sim_var,
                                      label="ДАЛЬНОСТЬ СИМУЛЯЦИИ (чанков)", **scale)
        self.gfx_sim_scale.pack(fill="x", padx=18)
        self._caption(card, "УБРАТЬ ЛИШНЕЕ").pack(anchor="w", padx=18, pady=(10, 2))
        AuraCheckbutton(card, text="Без травы (трава, папоротники, высокая трава)", variable=self.gfx_nograss_var,
                       command=self._gfx_changed, **style).pack(anchor="w", padx=14)
        AuraCheckbutton(card, text="Без анимации воды, лавы, огня и портала (нужен Sodium Extra)",
                       variable=self.gfx_noanim_var, command=self._gfx_changed, **style).pack(anchor="w", padx=14)
        AuraCheckbutton(card, text="Без дряни: частицы минимум, тени мобов, сглаживание, VSync, мягкое освещение",
                       variable=self.gfx_misc_var, command=self._gfx_changed, **style).pack(anchor="w", padx=14,
                                                                                            pady=(0, 16))
        self._gfx_changed(save=False)
        return page

    def _gfx_changed(self, save=True):
        auto = self.gfx_auto_var.get()
        state = "disabled" if auto else "normal"
        self.gfx_render_scale.config(state=state)
        self.gfx_sim_scale.config(state=state)
        if auto:
            values = TIER_OPTIONS[self._tier()]
            self.gfx_auto_label.config(text=f"Сейчас: прорисовка {values['renderDistance']}, "
                                            f"симуляция {values['simulationDistance']} ({TIER_NAMES[self._tier()]})")
        else:
            self.gfx_auto_label.config(text="Дальность задана вручную ползунками ниже")
        if save:
            self._save_settings()

    def _build_settings(self):
        page = tk.Frame(self.root, bg=PAGE_BG, highlightthickness=0)
        shell = tk.Frame(page, bg=PAGE_BG)
        shell.pack(fill="both", expand=True, padx=10, pady=10)
        canvas = tk.Canvas(shell, bg=PAGE_BG, highlightthickness=0, height=560)
        scrollbar = ttk.Scrollbar(shell, orient="vertical", command=canvas.yview)
        canvas.configure(yscrollcommand=scrollbar.set)
        scrollbar.pack(side="right", fill="y")
        canvas.pack(side="left", fill="both", expand=True)
        content = tk.Frame(canvas, bg=PAGE_BG)
        window_id = canvas.create_window((0, 0), window=content, anchor="nw")

        def update_scroll_region(_event=None):
            canvas.configure(scrollregion=canvas.bbox("all"))

        def resize_content(event):
            canvas.itemconfigure(window_id, width=event.width)

        content.bind("<Configure>", update_scroll_region)
        canvas.bind("<Configure>", resize_content)

        def on_mousewheel(event):
            # Поддержка колеса мыши на Windows/macOS и Linux.
            if getattr(event, "num", None) == 4:
                canvas.yview_scroll(-3, "units")
            elif getattr(event, "num", None) == 5:
                canvas.yview_scroll(3, "units")
            elif getattr(event, "delta", 0):
                step = -1 if event.delta > 0 else 1
                canvas.yview_scroll(step * max(1, abs(int(event.delta)) // 120), "units")

        def enable_mousewheel(_event=None):
            canvas.bind_all("<MouseWheel>", on_mousewheel)
            canvas.bind_all("<Button-4>", on_mousewheel)
            canvas.bind_all("<Button-5>", on_mousewheel)

        def disable_mousewheel(_event=None):
            canvas.unbind_all("<MouseWheel>")
            canvas.unbind_all("<Button-4>")
            canvas.unbind_all("<Button-5>")

        canvas.bind("<Enter>", enable_mousewheel)
        canvas.bind("<Leave>", disable_mousewheel)

        card = self._card(content)
        card.pack(fill="x", padx=12, pady=12)
        self._caption(card, "НАСТРОЙКИ").pack(anchor="w", padx=18, pady=(16, 0))
        self.ram_scale = tk.Scale(card, from_=1, to=MAX_RAM_GB, orient="horizontal", variable=self.ram_var,
                                  label="ПАМЯТЬ (ГБ)", font=("Segoe UI", 9, "bold"), bg=CARD_BG, fg=SUBTEXT_COLOR,
                                  troughcolor="#0B0E15", highlightthickness=0, activebackground="#6B32E8",
                                  command=lambda _value: self._save_settings())
        self.ram_scale.pack(fill="x", padx=18, pady=(4, 0))
        style = dict(bg=CARD_BG, fg=TEXT_COLOR, selectcolor="#0B0E15", activebackground=CARD_BG,
                     activeforeground=TEXT_COLOR, font=("Segoe UI", 10))

        def toggle_auto():
            self._apply_auto_ram()
            self._save_settings()

        self.auto_ram_chk = AuraCheckbutton(card, text=f"Автоматически ({self.hw_plan[1]} ГБ)",
                                           variable=self.auto_ram_var, command=toggle_auto, **style)
        self.auto_ram_chk.pack(anchor="w", padx=14)
        AuraCheckbutton(card, text="Буст FPS: Sodium, Lithium, FerriteCore, Entity Culling, ImmediatelyFast, ModernFix",
                       variable=self.perf_mods_var, command=self._toggle_perf_mods, **style).pack(
            anchor="w", padx=14, pady=(8, 0))
        AuraCheckbutton(card, text="Подбирать настройки игры под моё железо при запуске", variable=self.hw_tune_var,
                       command=self._save_settings, **style).pack(anchor="w", padx=14, pady=(4, 0))
        self.hw_label = tk.Label(card, text="Определяю железо...", font=("Segoe UI", 9), fg="#8F86B8", bg=CARD_BG,
                                 justify="left", anchor="w", wraplength=560)
        self.hw_label.pack(anchor="w", padx=18, pady=(8, 0))
        self._caption(card, "РЕЖИМ ПРОИЗВОДИТЕЛЬНОСТИ").pack(anchor="w", padx=18, pady=(10, 4))
        mode_labels = {"maximum": "Максимальная", "balanced": "Стабильная",
                       "battery": "Экономия ресурсов", "strong": "Производительная",
                       "custom": "Пользовательский"}
        self.performance_mode_var = tk.StringVar(value=mode_labels[self.performance_mode])
        mode_box = AuraCombo(card, textvariable=self.performance_mode_var, values=list(mode_labels.values()),
                                state="readonly", font=("Segoe UI", 10))
        mode_box.pack(anchor="w", padx=18, pady=(0, 6))
        mode_box.bind("<<ComboboxSelected>>", self._set_performance_mode)
        self._small_button(card, "Восстановить резервную копию настроек", self._restore_settings_backup,
                           bg="#493477").pack(anchor="w", padx=18, pady=(4, 0))
        self._caption(card, "УРОВЕНЬ НАСТРОЕК ИГРЫ").pack(anchor="w", padx=18, pady=(10, 4))
        labels = {"auto": "Авто", "weak": "Слабый ПК", "mid": "Средний ПК", "strong": "Мощный ПК"}
        self.preset_var = tk.StringVar(value=labels[self.perf_preset])
        preset_box = AuraCombo(card, textvariable=self.preset_var, values=list(labels.values()), state="readonly",
                                  font=("Segoe UI", 10))
        preset_box.pack(anchor="w", padx=18)
        preset_box.bind("<<ComboboxSelected>>", self._set_preset)
        self._small_button(card, "Подобрать под моё железо", self._tune_now, bg="#6B32E8").pack(
            anchor="w", padx=18, pady=(8, 0))
        AuraCheckbutton(card, text="Слабый ПК (без анимации кнопки)", variable=self.is_low_pc_mode,
                       command=self._save_settings, **style).pack(anchor="w", padx=14, pady=(4, 0))
        self._caption(card, "РЕСУРСПАК").pack(anchor="w", padx=18, pady=(14, 4))
        pack_box = AuraCombo(card, textvariable=self.pack_var, values=PACK_CHOICES, state="readonly")
        pack_box.pack(fill="x", padx=18, pady=(0, 12))
        pack_box.bind("<<ComboboxSelected>>", lambda _event: self._toggle_weapons())

        self._caption(card, "РЕЗЕРВНЫЕ КОПИИ И ПАПКИ").pack(anchor="w", padx=18, pady=(4, 4))
        actions = tk.Frame(card, bg=CARD_BG)
        actions.pack(fill="x", padx=18, pady=(0, 10))
        self._small_button(actions, "Экспорт настроек", self._export_settings).pack(side="left", padx=(0, 6))
        self._small_button(actions, "Импорт настроек", self._import_settings).pack(side="left")
        self._small_button(actions, "Журнал ошибок", self.open_error_log).pack(
            side="left", padx=(0, 8))
        self._small_button(card, "Профили и обновления", self.open_extras, bg="#6B32E8").pack(
            anchor="w", padx=18, pady=(0, 10), before=actions)
        for title, command in (("Починить игру", self.open_repair), ("Ачивки", self.open_achievements)):
            self._small_button(card, title, command, bg="#6B32E8").pack(
                anchor="w", padx=18, pady=(0, 10), before=actions)
        self._small_button(actions, "Папка Aura", lambda: open_folder(DATA_DIR)).pack(
            anchor="w", padx=18, pady=(0, 6))
        self._small_button(actions, "Папка Minecraft", lambda: open_folder(self.game_dir)).pack(
            anchor="w", padx=18, pady=(0, 16))
        return page

    def _redraw_background(self, event):
        size = (event.width, event.height)
        if size == self.bg_size:
            return
        self.bg_size = size
        canvas = self.background
        canvas.delete("all")
        width, height = size
        self.custom_background = home_extras.load_background(DATA_DIR, width, height)
        if self.custom_background is not None:
            canvas.create_image(width // 2, height // 2, image=self.custom_background)
        else:
            draw_mountain(canvas, width, height)
        # Фирменная энергетическая сфера Aura и орбитальные кольца.
        orb_x = SIDEBAR_W + int((width - SIDEBAR_W) * 0.82)
        orb_y = int(height * 0.17)
        for radius, color in ((74, "#30205C"), (58, "#3B2675"), (42, "#5635A0"), (26, "#7850D0")):
            canvas.create_oval(orb_x - radius, orb_y - radius, orb_x + radius, orb_y + radius,
                               fill=color, outline="", stipple="gray50")
        canvas.create_oval(orb_x - 20, orb_y - 20, orb_x + 20, orb_y + 20,
                           fill="#C76DF5", outline="#D8CCFF", width=2)
        canvas.create_oval(orb_x - 92, orb_y - 30, orb_x + 92, orb_y + 30,
                           outline="#B05CEB", width=2)
        canvas.create_oval(orb_x - 102, orb_y - 42, orb_x + 102, orb_y + 42,
                           outline="#493477", width=1)
        cx = SIDEBAR_W + (width - SIDEBAR_W) // 2
        canvas.create_text(cx, int(height * 0.135), text="Aura Client", fill="#FFFFFF",
                           font=("Segoe UI", max(24, min(44, int(height * 0.06))), "bold"))
        canvas.create_text(cx, int(height * 0.135) + max(30, int(height * 0.05)),
                           text=" ".join(f"CLIENT AURA | MINECRAFT {self.mc_ver}"), fill="#B79CFF",
                           font=("Segoe UI", 8))
        if getattr(self, "current_page", None):
            page_key = {"resourcepacks": "mods", "shaders": "mods"}.get(self.current_page, self.current_page)
            if page_key in self.pages:
                self._place_page(self.pages[page_key])

    def _start_holiday_theme(self):
        """Лёгкая новогодняя анимация на фоне всех страниц лаунчера."""
        self._holiday_particles = [
            [random.random(), random.random(), random.uniform(0.0015, 0.0045),
             random.uniform(1.2, 3.0), random.uniform(0, math.tau)]
            for _ in range(42)
        ]
        self._holiday_tick = 0
        self._animate_holiday_theme()

    def _animate_holiday_theme(self):
        if not self.root.winfo_exists():
            return
        canvas = self.background
        width = max(1, canvas.winfo_width())
        height = max(1, canvas.winfo_height())
        self._holiday_tick += 1
        canvas.delete("holiday")
        # Гирлянда: тонкий провод и мягко меняющие яркость лампочки.
        points = []
        for x in range(0, width + 30, 30):
            y = 13 + 7 * math.sin(x / max(80, width) * math.pi * 2)
            points.extend((x, y))
        if len(points) >= 4:
            canvas.create_line(*points, smooth=True, fill="#6B4A79",
                               width=2, tags="holiday")
        bulbs = ("#FF6B8A", "#FFD166", "#78E6B0", "#82B8FF", "#C6A0FF")
        for n, x in enumerate(range(16, width, 34)):
            y = 13 + 7 * math.sin(x / max(80, width) * math.pi * 2)
            glow = 1.0 + 0.35 * math.sin(self._holiday_tick * 0.16 + n)
            color = bulbs[n % len(bulbs)]
            r = 2.8 * glow
            canvas.create_oval(x-r-2, y-r-2, x+r+2, y+r+2,
                               fill="#30213D", outline="", tags="holiday")
            canvas.create_oval(x-r, y-r, x+r, y+r,
                               fill=color, outline="#F5DDFB", width=1,
                               tags="holiday")
        # Снежинки движутся независимо и мягко дрейфуют в стороны.
        for p in self._holiday_particles:
            # Диагональный снег: из правого верхнего угла в левый нижний.
            p[1] += p[2]
            p[0] -= p[2] * 0.72
            p[0] += math.sin(self._holiday_tick * 0.035 + p[4]) * 0.00025
            if p[1] > 1.02 or p[0] < -0.03:
                p[1] = random.uniform(-0.16, -0.02)
                p[0] = random.uniform(0.78, 1.04)
            x, y = p[0] * width, p[1] * height
            r = p[3] * (0.85 + 0.15 * math.sin(self._holiday_tick * 0.08 + p[4]))
            canvas.create_oval(x-r, y-r, x+r, y+r, fill="#E9E4FF",
                               outline="", stipple="gray50", tags="holiday")
        # Обновление не чаще ~16 кадров/с, чтобы не нагружать слабые ПК.
        self.root.after(60, self._animate_holiday_theme)

    def animate_pulse(self):
        if self.is_low_pc_mode.get() or self.performance_mode == "battery":
            self.btn_glow._aura_set_fill("#B05CEB")
            self.root.after(1000, self.animate_pulse)
            return

        factor = 0.7 + 0.3 * math.sin(self.pulse_phase)
        r = int(self.accent[0] * factor)
        g = int(self.accent[1] * factor)
        b = int(self.accent[2] * factor)
        glow_hex = f"#{r:02x}{g:02x}{b:02x}"

        self.btn_glow._aura_set_fill(glow_hex)
        self.pulse_phase += 0.15
        # Редкая анимация уменьшает нагрузку самого лаунчера; она не влияет на FPS игры.
        interval = 250 if self.performance_mode == "maximum" else 180
        self.root.after(interval, self.animate_pulse)

    def _set_status(self, text, color=SUBTEXT_COLOR):
        self.status_label.config(text=text, fg=color)
        home_label = getattr(self, "home_status", None)
        if home_label is not None:
            home_label.config(text=f"● {text}", fg=color if color != SUBTEXT_COLOR else "#4ADE80")
        about_label = getattr(self, "about_status_label", None)
        if about_label is not None:
            about_label.config(text=text, fg=color)


    def launch_game(self):
        if getattr(self, "task_busy", False):
            return
        acc_type = self.account_type_var.get()
        nick = self.nick_entry.get().strip() or "Player"
        modrinth_info = self._modrinth_profile_info()
        version = modrinth_info.get("profile_id") if modrinth_info else self.version_var.get()
        if version and "fabric" in version.lower() and not self._is_fabric_for(version):
            version = ""
        if not version:
            fabric = [v for v in self._installed_versions() if self._is_fabric_for(v)]
            if fabric:
                version = fabric[-1]
            else:
                self._ask_boost()
        ram = self.ram_var.get()
        profile = self._find_profile(acc_type, nick)

        if not re.fullmatch(r"[A-Za-z0-9_]{3,16}", nick):
            self._set_status("Ник: 3-16 символов, латиница, цифры и _", "#F87171")
            return
        if acc_type == "Ely.by" and not profile:
            self._set_status("Сначала войди в Ely.by", "#F87171")
            return

        def task():
            nonlocal version
            # Подключаем текущий профиль игры к общей папке Aura Cloud.
            # При недоступности синхронизируемого диска запуск Minecraft не блокируется.
            self._write_cloud_link_for_game(quiet=True)
            if not version:
                version = self._install_fabric_files()
            base_repaired = self._verify_base_game_files()
            warnings = []
            if "fabric" in version.lower():
                if self._loader_too_old(version):
                    version = self._install_fabric_files()
                version = self._ensure_fabric_profile_files(version)
                valid, reason = self._verify_fabric_profile_files(version)
                if not valid:
                    raise RuntimeError(f"Проверка Fabric перед запуском не пройдена: {reason}")
                warnings = self._install_mods()
                self._apply_weapons(self.pack_name != "Выключен")
                self._export_for_mod()
                problems = check_mods(os.path.join(self.game_dir, "mods"), self.mc_ver)
                if problems:
                    text = "\n".join(problems[:10])
                    if len(problems) > 10:
                        text += f"\nИ ещё: {len(problems) - 10}"
                    warnings.append(f"проблем с модами: {len(problems)}")
                    self.root.after(0, lambda: messagebox.showwarning(
                        "Проверка модов", text, parent=self.root))
            if not self.hw:
                self.hw = detect_hardware()
                self.hw_plan = hardware_plan(self.hw)
            ram_now = self._effective_ram(ram, self.auto_ram)
            if not modrinth_info and self.gfx["gfx_on"]:
                try:
                    self._apply_graphics(self.gfx)
                except OSError:
                    pass
            elif not modrinth_info and self.hw_tune:
                try:
                    self._tune_options()
                except OSError:
                    pass
            jvm_args = self._jvm_args(ram_now)
            if acc_type == "Ely.by":
                self._ensure_ely_token(profile)
                self._ensure_authlib_injector()
                jvm_args.insert(0, f"-javaagent:{INJECTOR_PATH}=ely.by")

            options = {
                "username": nick,
                "uuid": profile["uuid"] if acc_type == "Ely.by" else offline_uuid(nick),
                "token": profile["token"] if acc_type == "Ely.by" else "0",
                "jvmArguments": jvm_args,
                "gameDirectory": self.game_dir,
                "launcherName": "AuraClient",
            }
            java = self._ensure_java_runtime(version)
            options["executablePath"] = java

            # Последняя проверка всех компонентов перед созданием процесса Minecraft.
            if not os.path.isfile(java):
                raise RuntimeError(f"Java не найдена после проверки: {java}")
            command = minecraft_launcher_lib.command.get_minecraft_command(version, self.mc_dir, options)
            if not isinstance(command, (list, tuple)) or not command:
                raise RuntimeError("Не удалось сформировать команду запуска Minecraft")
            if not os.path.isfile(str(command[0])):
                raise RuntimeError(f"Исполняемый файл Java для запуска не найден: {command[0]}")

            with open(LOG_FILE, "w", encoding="utf-8") as log:
                log.write(
                    f"Aura startup check: Minecraft={self.mc_ver}; profile={version}; "
                    f"Java={java}; baseJarRepaired={base_repaired}\n"
                )
                log.flush()
                try:
                    process = subprocess.Popen(
                        command, cwd=self.game_dir, stdout=log, stderr=subprocess.STDOUT,
                        creationflags=getattr(subprocess, "CREATE_NO_WINDOW", 0)
                        | (0x00008000 if os.name == "nt" else 0),
                    )
                except OSError as exc:
                    raise RuntimeError(f"Не удалось запустить Java/Minecraft: {exc}") from exc

            # Если Java завершилась сразу, не прячем лаунчер и сразу показываем диагностику.
            try:
                early_code = process.wait(timeout=2.0)
            except subprocess.TimeoutExpired:
                early_code = None
            if early_code is not None:
                diagnosis = self._diagnose_game_exit(early_code)
                if not diagnosis:
                    diagnosis = "Процесс Minecraft завершился сразу после запуска."
                raise RuntimeError(f"Игра не прошла начальную проверку (код {early_code}). {diagnosis}")

            self._run_info = {
                "start": time.time(), "version": version, "nick": nick, "account": acc_type,
            }
            self.root.after(0, self.root.iconify)
            threading.Thread(target=self._watch_game, args=(process,), daemon=True).start()
            notes = list(warnings)
            if base_repaired:
                notes.append("повреждённый client.jar был восстановлен")
            note = ". Внимание: " + ", ".join(notes) if notes else ""
            return f"Игра запущена ({nick} / {acc_type}){note}"

        self._start_task(f"Подготовка к запуску для {nick}...", task)
    def _journal_load(self):
        try:
            with open(JOURNAL_FILE, "r", encoding="utf-8") as f:
                data = json.load(f)
            return data if isinstance(data, list) else []
        except (OSError, ValueError):
            return []

    def _journal_add(self, code):
        info = getattr(self, "_run_info", None)
        if not info:
            return
        self._run_info = None
        minutes = max(0, round((time.time() - info["start"]) / 60, 1))
        entries = self._journal_load()
        entries.append({"date": time.strftime("%d.%m.%Y %H:%M", time.localtime(info["start"])),
                        "version": info.get("version") or "?", "nick": info.get("nick", ""),
                        "account": info.get("account", ""), "minutes": minutes, "code": code})
        try:
            os.makedirs(DATA_DIR, exist_ok=True)
            with open(JOURNAL_FILE, "w", encoding="utf-8") as f:
                json.dump(entries[-JOURNAL_KEEP:], f, ensure_ascii=False, indent=1)
        except OSError:
            pass
        if hasattr(self, "journal_label"):
            self._journal_refresh()

    def _journal_refresh(self):
        entries = self._journal_load()
        if not entries:
            text = "Пока пусто. Запусти игру, и здесь появится запись."
        else:
            total = sum(e.get("minutes", 0) for e in entries)
            lines = [f"Всего в игре: {total / 60:.1f} ч, запусков: {len(entries)}", ""]
            for e in reversed(entries[-15:]):
                state = "ок" if e.get("code") == 0 else f"ошибка {e.get('code')}"
                lines.append(f"{e.get('date')}  |  {e.get('version')}  |  {e.get('nick')}  |  "
                             f"{e.get('minutes')} мин  |  {state}")
            text = "\n".join(lines)
        self.journal_label.config(text=text)

    def _build_journal(self):
        page = tk.Frame(self.root, bg=PAGE_BG, highlightthickness=0)
        card = self._card(page)
        card.pack(fill="x", padx=22, pady=22)
        self._caption(card, "ЖУРНАЛ ЗАПУСКОВ").pack(anchor="w", padx=18, pady=(16, 6))
        self.journal_label = tk.Label(card, text="", font=("Consolas", 9), fg=TEXT_COLOR, bg=CARD_BG,
                                      justify="left", anchor="w")
        self.journal_label.pack(fill="x", padx=18)
        row = tk.Frame(card, bg=CARD_BG)
        row.pack(fill="x", padx=18, pady=(12, 16), anchor="w")
        btn = dict(font=("Segoe UI", 10, "bold"), bg=ACCENT_HEX, fg="#FFFFFF", relief="flat", padx=12, pady=6,
                   cursor="hand2", activebackground="#6B32E8", activeforeground="#FFFFFF")
        Button(row, text="Экспорт настроек", command=self._export_settings, **btn).pack(side="left")
        Button(row, text="Импорт настроек", command=self._import_settings, **btn).pack(side="left", padx=(10, 0))
        Button(row, text="Очистить журнал", command=self._journal_clear, **btn).pack(side="left", padx=(10, 0))
        return page

    def _journal_clear(self):
        if messagebox.askyesno("Журнал", "Очистить журнал запусков?"):
            try:
                os.remove(JOURNAL_FILE)
            except OSError:
                pass
            self._journal_refresh()

    def _export_settings(self):
        """Сохраняет настройки лаунчера и options.txt игры одним файлом (без аккаунтов и токенов)."""
        path = filedialog.asksaveasfilename(defaultextension=".json", initialfile="aura-settings.json",
                                            filetypes=[("JSON", "*.json")])
        if not path:
            return
        try:
            options = ""
            opt_path = os.path.join(self.game_dir, "options.txt")
            if os.path.isfile(opt_path):
                with open(opt_path, "r", encoding="utf-8") as f:
                    options = f.read()
            data = {"launcher": self._gfx_and_settings_snapshot(), "options_txt": options}
            with open(path, "w", encoding="utf-8") as f:
                json.dump(data, f, ensure_ascii=False, indent=2)
            self._set_status("Настройки сохранены в файл", "#4ADE80")
        except (OSError, ValueError) as exc:
            messagebox.showerror("Экспорт", f"Не удалось сохранить настройки: {exc}")

    def _import_settings(self):
        path = filedialog.askopenfilename(filetypes=[("JSON", "*.json")])
        if not path:
            return
        try:
            if os.path.getsize(path) > 2 * 1024 * 1024:
                raise ValueError("file too large")
            with open(path, "r", encoding="utf-8") as f:
                data = json.load(f)
            if not isinstance(data, dict):
                raise ValueError("root")
            launcher = data.get("launcher", {})
            options_txt = data.get("options_txt", "")
            if not isinstance(launcher, dict) or not isinstance(options_txt, str):
                raise ValueError("invalid fields")
            if len(options_txt) > 1024 * 1024:
                raise ValueError("options too large")

            os.makedirs(DATA_DIR, exist_ok=True)
            os.makedirs(self.game_dir, exist_ok=True)
            merged = {**self._load_settings_file(), **launcher}
            settings_tmp = SETTINGS_FILE + ".import.tmp"
            options_path = os.path.join(self.game_dir, "options.txt")
            options_tmp = options_path + ".import.tmp"

            # Сохраняем текущие файлы перед заменой и используем временные файлы,
            # чтобы прерванный импорт не оставил пустые или частично записанные настройки.
            if os.path.isfile(SETTINGS_FILE):
                shutil.copy2(SETTINGS_FILE, SETTINGS_FILE + ".bak")
            if options_txt and os.path.isfile(options_path):
                shutil.copy2(options_path, options_path + ".bak")
            with open(settings_tmp, "w", encoding="utf-8") as f:
                json.dump(merged, f, ensure_ascii=False, indent=2)
            os.replace(settings_tmp, SETTINGS_FILE)
            if options_txt:
                with open(options_tmp, "w", encoding="utf-8") as f:
                    f.write(options_txt)
                os.replace(options_tmp, options_path)
        except (OSError, ValueError, TypeError) as exc:
            for temp_path in (locals().get("settings_tmp"), locals().get("options_tmp")):
                if temp_path and os.path.isfile(temp_path):
                    try:
                        os.remove(temp_path)
                    except OSError:
                        pass
            messagebox.showerror("Импорт", f"Файл не удалось импортировать: {exc}")
            return
        messagebox.showinfo("Импорт", "Настройки загружены. Перезапусти лаунчер, чтобы всё применилось.")

    def _load_settings_file(self):
        try:
            with open(SETTINGS_FILE, "r", encoding="utf-8") as f:
                data = json.load(f)
            return data if isinstance(data, dict) else {}
        except (OSError, ValueError):
            return {}

    def _gfx_and_settings_snapshot(self):
        snap = self._load_settings_file()
        snap.update(self._gfx_settings())
        snap.update({"ram": self.ram_var.get(), "perf_preset": self.perf_preset})
        return snap

    def _hotkey_launch(self, _event=None):
        if self.current_page != "home":
            self.show_page("home")
        self.launch_game()

    def _watch_game(self, process):
        code = process.wait()
        self.root.after(0, lambda: self._return_from_game(code))

    def _diagnose_game_exit(self, code):
        """Определяет вероятную причину аварийного завершения по игровому логу."""
        if code == 0:
            return ""
        try:
            with open(LOG_FILE, "r", encoding="utf-8", errors="replace") as f:
                tail = f.read()[-180000:]
        except OSError:
            return "Лог игры не найден. Проверь aura_game.log."
        lower = tail.lower()
        checks = (
            (("outofmemoryerror", "could not reserve enough space", "java heap space"),
             "Похоже, игре не хватило памяти. Попробуй уменьшить выделенную ОЗУ и закрыть лишние программы."),
            (("unsupportedclassversionerror", "class file version", "a java exception has occurred"),
             "Похоже, не подошла версия Java. Для Minecraft 1.21.x нужна Java 21 или новее."),
            (("mod resolution encountered", "incompatible mod set", "depends on", "requires version"),
             "Похоже, есть несовместимый мод или зависимость. Проверь недавно добавленные моды."),
            (("glfw error", "opengl", "graphics driver", "failed to create window"),
             "Похоже, возникла проблема с OpenGL или видеодрайвером. Проверь обновление драйвера видеокарты."),
            (("authentication servers", "invalid session", "authentication failed"),
             "Похоже, не прошла проверка игрового аккаунта. Проверь выбранный профиль и авторизацию."),
            (("mixin apply failed", "mixinapplyerror", "critical injection failure"),
             "Похоже, конфликтуют моды или их версии. Проверь совместимость модов с выбранным Fabric."),
        )
        for needles, diagnosis in checks:
            if any(needle in lower for needle in needles):
                return diagnosis
        if not tail.strip():
            return "Лог игры пуст. Проверь установку Java, Fabric и выбранную версию Minecraft."
        return "Причину пока не удалось определить автоматически. Подробности сохранены в aura_game.log."

    def _return_from_game(self, code):
        """Снова показывает лаунчер, когда игра закрылась."""
        started = (getattr(self, "_run_info", None) or {}).get("start")  # журнал потом очищает
        self._journal_add(code)
        if started:
            try:
                playtime.add(os.path.join(DATA_DIR, "playtime.json"), time.time() - started)
            except OSError:
                pass
        home_page.refresh(self)
        self.root.deiconify()
        self._maximize()
        self.root.lift()
        self.root.attributes("-topmost", True)
        self.root.after(300, lambda: self.root.attributes("-topmost", False))
        self.root.focus_force()
        if code != 0:
            diagnosis = self._diagnose_game_exit(code)
            self._set_status(f"Игра закрылась (код {code}). {diagnosis}", "#F87171")
        else:
            self._set_status("С возвращением! Игра закрыта", "#4ADE80")


def restart_without_console():
    """Если файл открыт через python.exe, перезапускает его без чёрного окна."""
    if os.name != "nt" or getattr(sys, "frozen", False):
        return
    folder, name = os.path.split(sys.executable)
    windowless = os.path.join(folder, "pythonw.exe")
    if name.lower() == "python.exe" and os.path.isfile(windowless):
        subprocess.Popen([windowless, os.path.abspath(__file__)], cwd=BASE_DIR)
        raise SystemExit(0)


if __name__ == "__main__":
    if len(sys.argv) >= 2 and sys.argv[1] == "--aura-update-helper":
        raise SystemExit(autoupdate.run_update_helper(sys.argv[2:]))
    restart_without_console()
    root = tk.Tk()
    app = AuraLauncher(root)
    autoupdate.start(root, APP_VERSION, BASE_DIR, DATA_DIR)
    root.mainloop()
