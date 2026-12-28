#!/usr/bin/env python3
"""Self-hosted Aura Cloud API. Deploy behind Caddy or another HTTPS reverse proxy."""
from __future__ import annotations

import hashlib
import hmac
import json
import os
import re
import secrets
import shutil
import sqlite3
import tempfile
import threading
import time
import uuid
import zipfile
from contextlib import contextmanager
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path
from urllib.parse import parse_qs, unquote, urlparse

MAX_JSON_BYTES = 12 * 1024 * 1024
MAX_BACKUP_BYTES = 1024 * 1024 * 1024
MAX_BACKUP_ENTRIES = 50000
MAX_BACKUP_UNPACKED = 2 * 1024 * 1024 * 1024
MAX_BACKUP_FILE = 512 * 1024 * 1024
MAX_BACKUPS_PER_ACCOUNT = 100
MAX_BACKUP_STORAGE_PER_ACCOUNT = 10 * 1024 * 1024 * 1024
MAX_SETTINGS_PER_ACCOUNT = 500
SESSION_SECONDS = 30 * 24 * 60 * 60
PASSWORD_MIN = 12
USERNAME_RE = re.compile(r"^[A-Za-z0-9_.-]{3,24}$")
DEVICE_RE = re.compile(r"^[A-Za-z0-9_.:-]{1,80}$")


class ApiError(Exception):
    def __init__(self, status: int, message: str):
        super().__init__(message)
        self.status = status
        self.message = message


def _json_bytes(value: object) -> bytes:
    return json.dumps(value, ensure_ascii=False, separators=(",", ":")).encode("utf-8")


def _safe_zip_name(name: str) -> bool:
    if not name or "\x00" in name:
        return False
    name = name.replace("\\", "/")
    if name.startswith("/") or name.startswith("//") or re.match(r"^[A-Za-z]:", name):
        return False
    parts = name.rstrip("/").split("/")
    return bool(parts) and all(part not in ("", ".", "..") for part in parts)


def _hash_file(path: Path) -> str:
    digest = hashlib.sha256()
    with path.open("rb") as stream:
        for chunk in iter(lambda: stream.read(1024 * 1024), b""):
            digest.update(chunk)
    return digest.hexdigest()


def validate_backup_zip(path: str | Path) -> tuple[int, int]:
    """Check ZIP paths, file types, limits and CRC before storing the archive."""
    try:
        with zipfile.ZipFile(path, "r") as archive:
            members = archive.infolist()
            if not members or len(members) > MAX_BACKUP_ENTRIES:
                raise ApiError(400, "В ZIP-архиве неверное количество файлов")
            seen: set[str] = set()
            total = 0
            for item in members:
                normalized = item.filename.replace("\\", "/").casefold()
                if not _safe_zip_name(item.filename) or normalized in seen:
                    raise ApiError(400, "В ZIP-архиве найден небезопасный или повторный путь")
                seen.add(normalized)
                if item.flag_bits & 0x1:
                    raise ApiError(400, "Зашифрованные ZIP-файлы не поддерживаются")
                mode = (item.external_attr >> 16) & 0o170000
                if mode == 0o120000 or mode not in (0, 0o040000, 0o100000):
                    raise ApiError(400, "Символические ссылки и специальные файлы запрещены")
                if item.file_size < 0 or item.file_size > MAX_BACKUP_FILE:
                    raise ApiError(400, "Файл в ZIP-архиве превышает лимит 512 МБ")
                total += item.file_size
                if total > MAX_BACKUP_UNPACKED:
                    raise ApiError(400, "Распакованный архив превышает лимит 2 ГБ")
                if item.file_size and item.compress_size == 0:
                    raise ApiError(400, "В архиве найден подозрительный сжатый файл")
                if item.compress_size and item.file_size / item.compress_size > 200:
                    raise ApiError(400, "В архиве обнаружена подозрительная степень сжатия")
            bad_member = archive.testzip()
            if bad_member is not None:
                raise ApiError(400, f"Повреждён файл в ZIP-архиве: {bad_member}")
            return len(members), total
    except zipfile.BadZipFile as exc:
        raise ApiError(400, "Файл не является корректным ZIP-архивом") from exc


class RateLimiter:
    def __init__(self):
        self.lock = threading.Lock()
        self.hits: dict[str, list[float]] = {}

    def check(self, key: str, limit: int = 10, window: int = 600):
        now = time.time()
        with self.lock:
            recent = [stamp for stamp in self.hits.get(key, []) if now - stamp < window]
            if len(recent) >= limit:
                raise ApiError(429, "Слишком много попыток. Попробуй позже.")
            recent.append(now)
            self.hits[key] = recent


class CloudStore:
    def __init__(self, data_dir: str | Path):
        self.data_dir = Path(data_dir).resolve()
        self.backup_dir = self.data_dir / "backups"
        self.backup_dir.mkdir(parents=True, exist_ok=True)
        if self.backup_dir.is_symlink():
            raise RuntimeError("Cloud backup folder cannot be a symlink")
        self.db_path = self.data_dir / "aura-cloud.sqlite3"
        self._init_db()

    @contextmanager
    def connect(self):
        db = sqlite3.connect(self.db_path, timeout=20)
        db.row_factory = sqlite3.Row
        db.execute("PRAGMA foreign_keys = ON")
        db.execute("PRAGMA busy_timeout = 20000")
        try:
            yield db
            db.commit()
        except Exception:
            db.rollback()
            raise
        finally:
            db.close()

    def _init_db(self):
        with self.connect() as db:
            db.executescript("""
                PRAGMA journal_mode = WAL;
                CREATE TABLE IF NOT EXISTS accounts (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    username TEXT NOT NULL UNIQUE COLLATE NOCASE,
                    password_salt BLOB NOT NULL,
                    password_hash BLOB NOT NULL,
                    created_at INTEGER NOT NULL
                );
                CREATE TABLE IF NOT EXISTS sessions (
                    token_hash TEXT PRIMARY KEY,
                    account_id INTEGER NOT NULL REFERENCES accounts(id) ON DELETE CASCADE,
                    created_at INTEGER NOT NULL,
                    expires_at INTEGER NOT NULL
                );
                CREATE INDEX IF NOT EXISTS idx_sessions_account ON sessions(account_id);
                CREATE TABLE IF NOT EXISTS devices (
                    account_id INTEGER NOT NULL REFERENCES accounts(id) ON DELETE CASCADE,
                    device_id TEXT NOT NULL,
                    device_name TEXT NOT NULL,
                    last_seen INTEGER NOT NULL,
                    PRIMARY KEY(account_id, device_id)
                );
                CREATE TABLE IF NOT EXISTS settings_snapshots (
                    id TEXT PRIMARY KEY,
                    account_id INTEGER NOT NULL REFERENCES accounts(id) ON DELETE CASCADE,
                    device_id TEXT NOT NULL,
                    device_name TEXT NOT NULL,
                    minecraft_version TEXT NOT NULL,
                    payload TEXT NOT NULL,
                    sha256 TEXT NOT NULL,
                    created_at INTEGER NOT NULL
                );
                CREATE INDEX IF NOT EXISTS idx_settings_latest
                    ON settings_snapshots(account_id, created_at DESC);
                CREATE TABLE IF NOT EXISTS backups (
                    id TEXT PRIMARY KEY,
                    account_id INTEGER NOT NULL REFERENCES accounts(id) ON DELETE CASCADE,
                    device_id TEXT NOT NULL,
                    device_name TEXT NOT NULL,
                    name TEXT NOT NULL,
                    size INTEGER NOT NULL,
                    sha256 TEXT NOT NULL,
                    created_at INTEGER NOT NULL
                );
                CREATE INDEX IF NOT EXISTS idx_backups_latest
                    ON backups(account_id, created_at DESC);
            """)

    @staticmethod
    def _password_hash(password: str, salt: bytes) -> bytes:
        return hashlib.scrypt(password.encode("utf-8"), salt=salt, n=2**14, r=8, p=1, dklen=32, maxmem=64 * 1024 * 1024)

    def register(self, username: str, password: str) -> tuple[dict, str]:
        username = username.strip()
        if not USERNAME_RE.fullmatch(username):
            raise ApiError(400, "Логин должен содержать 3–24 символа: латиница, цифры, точка, дефис или _")
        if not isinstance(password, str) or len(password) < PASSWORD_MIN or len(password) > 128:
            raise ApiError(400, "Пароль должен содержать от 12 до 128 символов")
        salt = secrets.token_bytes(16)
        password_hash = self._password_hash(password, salt)
        now = int(time.time())
        try:
            with self.connect() as db:
                cursor = db.execute(
                    "INSERT INTO accounts(username,password_salt,password_hash,created_at) VALUES(?,?,?,?)",
                    (username, salt, password_hash, now),
                )
                account_id = cursor.lastrowid
        except sqlite3.IntegrityError as exc:
            raise ApiError(409, "Аккаунт с таким логином уже существует") from exc
        return self._new_session(account_id, username)

    def login(self, username: str, password: str) -> tuple[dict, str]:
        with self.connect() as db:
            account = db.execute(
                "SELECT id,username,password_salt,password_hash FROM accounts WHERE username=? COLLATE NOCASE",
                (username.strip(),),
            ).fetchone()
        # Perform a dummy scrypt for unknown users to reduce username timing leakage.
        salt = account["password_salt"] if account else bytes(16)
        expected = account["password_hash"] if account else bytes(32)
        actual = self._password_hash(password, salt) if isinstance(password, str) and len(password) <= 128 else bytes(32)
        if account is None or not hmac.compare_digest(actual, expected):
            raise ApiError(401, "Неверный логин или пароль")
        return self._new_session(account["id"], account["username"])

    def _new_session(self, account_id: int, username: str) -> tuple[dict, str]:
        token = secrets.token_urlsafe(40)
        now = int(time.time())
        expires = now + SESSION_SECONDS
        digest = hashlib.sha256(token.encode("ascii")).hexdigest()
        with self.connect() as db:
            db.execute(
                "INSERT INTO sessions(token_hash,account_id,created_at,expires_at) VALUES(?,?,?,?)",
                (digest, account_id, now, expires),
            )
        return {"username": username, "expiresAt": expires}, token

    def authenticate(self, token: str) -> sqlite3.Row:
        if not token or len(token) > 256:
            raise ApiError(401, "Нужен вход в Aura Cloud")
        digest = hashlib.sha256(token.encode("utf-8")).hexdigest()
        now = int(time.time())
        with self.connect() as db:
            row = db.execute("""
                SELECT a.id AS account_id, a.username
                FROM sessions s JOIN accounts a ON a.id=s.account_id
                WHERE s.token_hash=? AND s.expires_at>?
            """, (digest, now)).fetchone()
            if row is None:
                db.execute("DELETE FROM sessions WHERE expires_at<=?", (now,))
        if row is None:
            raise ApiError(401, "Сессия истекла. Войди в Aura Cloud ещё раз.")
        return row

    def logout(self, token: str):
        digest = hashlib.sha256(token.encode("utf-8")).hexdigest()
        with self.connect() as db:
            db.execute("DELETE FROM sessions WHERE token_hash=?", (digest,))

    def me(self, account_id: int) -> dict:
        with self.connect() as db:
            row = db.execute(
                "SELECT username,created_at FROM accounts WHERE id=?", (account_id,)
            ).fetchone()
        if row is None:
            raise ApiError(404, "Аккаунт не найден")
        return {"username": row["username"], "createdAt": row["created_at"]}

    def touch_device(self, account_id: int, device_id: str, device_name: str):
        if not isinstance(device_id, str) or not DEVICE_RE.fullmatch(device_id):
            raise ApiError(400, "Некорректный идентификатор устройства")
        clean_name = str(device_name or "Aura Device").strip()[:80] or "Aura Device"
        with self.connect() as db:
            db.execute("""
                INSERT INTO devices(account_id,device_id,device_name,last_seen)
                VALUES(?,?,?,?)
                ON CONFLICT(account_id,device_id) DO UPDATE SET
                    device_name=excluded.device_name,last_seen=excluded.last_seen
            """, (account_id, device_id, clean_name, int(time.time())))

    def save_settings(self, account_id: int, body: dict) -> dict:
        device_id = body.get("deviceId")
        device_name = body.get("deviceName") or "Aura Device"
        mc_version = str(body.get("minecraftVersion") or "unknown")[:40]
        payload = body.get("payload")
        if not isinstance(device_id, str) or not DEVICE_RE.fullmatch(device_id):
            raise ApiError(400, "Некорректный идентификатор устройства")
        if not isinstance(payload, str) or not payload or len(payload.encode("utf-8")) > 10 * 1024 * 1024:
            raise ApiError(413, "Настройки пусты или превышают 10 МБ")
        try:
            parsed = json.loads(payload)
        except (ValueError, TypeError) as exc:
            raise ApiError(400, "Настройки содержат неверный JSON") from exc
        if not isinstance(parsed, dict) or not any(
            key in parsed for key in ("fps", "marker", "crosshairRows", "minimap")
        ):
            raise ApiError(400, "Это не настройки Aura Client")
        digest = hashlib.sha256(payload.encode("utf-8")).hexdigest()
        snapshot_id = uuid.uuid4().hex
        created = int(time.time() * 1000)
        self.touch_device(account_id, device_id, device_name)
        with self.connect() as db:
            db.execute("""
                INSERT INTO settings_snapshots
                (id,account_id,device_id,device_name,minecraft_version,payload,sha256,created_at)
                VALUES(?,?,?,?,?,?,?,?)
            """, (snapshot_id, account_id, device_id, str(device_name)[:80], mc_version,
                  payload, digest, created))
            db.execute("""
                DELETE FROM settings_snapshots
                WHERE account_id=? AND id NOT IN (
                    SELECT id FROM settings_snapshots WHERE account_id=?
                    ORDER BY created_at DESC,id DESC LIMIT ?
                )
            """, (account_id, account_id, MAX_SETTINGS_PER_ACCOUNT))
        return {"id": snapshot_id, "createdAt": created, "sha256": digest}

    def list_settings(self, account_id: int, limit: int = 50) -> list[dict]:
        limit = max(1, min(int(limit), 100))
        with self.connect() as db:
            rows = db.execute("""
                SELECT id,device_id,device_name,minecraft_version,sha256,created_at
                FROM settings_snapshots WHERE account_id=?
                ORDER BY created_at DESC,id DESC LIMIT ?
            """, (account_id, limit)).fetchall()
        return [{
            "id": row["id"], "deviceId": row["device_id"], "deviceName": row["device_name"],
            "minecraftVersion": row["minecraft_version"], "sha256": row["sha256"],
            "createdAt": row["created_at"],
        } for row in rows]

    def get_settings(self, account_id: int, snapshot_id: str) -> dict:
        with self.connect() as db:
            row = db.execute("""
                SELECT id,device_id,device_name,minecraft_version,payload,sha256,created_at
                FROM settings_snapshots WHERE account_id=? AND id=?
            """, (account_id, snapshot_id)).fetchone()
        if row is None:
            raise ApiError(404, "Облачная копия не найдена")
        if not hmac.compare_digest(
            hashlib.sha256(row["payload"].encode("utf-8")).hexdigest(), row["sha256"]
        ):
            raise ApiError(500, "Контрольная сумма облачной копии повреждена")
        return {
            "id": row["id"], "deviceId": row["device_id"], "deviceName": row["device_name"],
            "minecraftVersion": row["minecraft_version"], "payload": row["payload"],
            "sha256": row["sha256"], "createdAt": row["created_at"],
        }

    def list_devices(self, account_id: int) -> list[dict]:
        with self.connect() as db:
            rows = db.execute("""
                SELECT device_id,device_name,last_seen FROM devices
                WHERE account_id=? ORDER BY last_seen DESC
            """, (account_id,)).fetchall()
        return [{"deviceId": r["device_id"], "deviceName": r["device_name"], "lastSeen": r["last_seen"]}
                for r in rows]

    def add_backup(self, account_id: int, device_id: str, device_name: str,
                   name: str, temp_path: Path, size: int, digest: str) -> dict:
        if not isinstance(device_id, str) or not DEVICE_RE.fullmatch(device_id):
            raise ApiError(400, "Некорректный идентификатор устройства")
        with self.connect() as db:
            current = db.execute(
                "SELECT COUNT(*) AS count, COALESCE(SUM(size),0) AS total FROM backups WHERE account_id=?",
                (account_id,),
            ).fetchone()
        if current["count"] >= MAX_BACKUPS_PER_ACCOUNT:
            raise ApiError(413, f"Можно хранить не более {MAX_BACKUPS_PER_ACCOUNT} ZIP-копий на аккаунт")
        if current["total"] + size > MAX_BACKUP_STORAGE_PER_ACCOUNT:
            raise ApiError(413, "Хранилище резервных копий аккаунта заполнено (лимит 10 ГБ)")

        backup_id = uuid.uuid4().hex
        folder = self.backup_dir / str(account_id)
        folder.mkdir(parents=True, exist_ok=True)
        if folder.is_symlink():
            raise ApiError(500, "Хранилище резервных копий недоступно")
        destination = folder / f"{backup_id}.zip"
        try:
            os.replace(temp_path, destination)
            now = int(time.time() * 1000)
            self.touch_device(account_id, device_id, device_name)
            with self.connect() as db:
                db.execute("""
                    INSERT INTO backups(id,account_id,device_id,device_name,name,size,sha256,created_at)
                    VALUES(?,?,?,?,?,?,?,?)
                """, (backup_id, account_id, device_id, str(device_name)[:80], name, size, digest, now))
        except Exception:
            try:
                destination.unlink(missing_ok=True)
            except OSError:
                pass
            raise
        return {"id": backup_id, "name": name, "size": size, "sha256": digest, "createdAt": now}

    def list_backups(self, account_id: int) -> list[dict]:
        with self.connect() as db:
            rows = db.execute("""
                SELECT id,device_id,device_name,name,size,sha256,created_at
                FROM backups WHERE account_id=? ORDER BY created_at DESC LIMIT 100
            """, (account_id,)).fetchall()
        return [{"id": r["id"], "deviceId": r["device_id"], "deviceName": r["device_name"],
                 "name": r["name"], "size": r["size"], "sha256": r["sha256"], "createdAt": r["created_at"]}
                for r in rows]

    def get_backup(self, account_id: int, backup_id: str) -> tuple[Path, dict]:
        with self.connect() as db:
            row = db.execute("SELECT * FROM backups WHERE account_id=? AND id=?",
                             (account_id, backup_id)).fetchone()
        if row is None:
            raise ApiError(404, "Резервная копия не найдена")
        path = self.backup_dir / str(account_id) / f"{backup_id}.zip"
        if path.is_symlink() or not path.is_file() or path.stat().st_size != row["size"]:
            raise ApiError(500, "Файл резервной копии отсутствует или повреждён")
        if not hmac.compare_digest(_hash_file(path), row["sha256"]):
            raise ApiError(500, "Контрольная сумма резервной копии не совпадает")
        meta = {"id": row["id"], "name": row["name"], "size": row["size"],
                "sha256": row["sha256"], "createdAt": row["created_at"]}
        return path, meta


class ApiHandler(BaseHTTPRequestHandler):
    server_version = "AuraCloud"
    sys_version = ""

    def log_message(self, fmt, *args):
        # Avoid writing request bodies, auth tokens, or query strings to the default log.
        print(f"[AuraCloud] {self.client_address[0]} {self.command} {self.path.split('?')[0]}")

    @property
    def store(self) -> CloudStore:
        return self.server.store  # type: ignore[attr-defined]

    @property
    def limiter(self) -> RateLimiter:
        return self.server.limiter  # type: ignore[attr-defined]

    def _send(self, status: int, value: object, headers: dict | None = None):
        data = _json_bytes(value)
        self.send_response(status)
        self.send_header("Content-Type", "application/json; charset=utf-8")
        self.send_header("Content-Length", str(len(data)))
        self.send_header("Cache-Control", "no-store")
        self.send_header("X-Content-Type-Options", "nosniff")
        self.send_header("Referrer-Policy", "no-referrer")
        self.send_header("Content-Security-Policy", "default-src 'none'; frame-ancestors 'none'")
        for key, val in (headers or {}).items():
            self.send_header(key, val)
        self.end_headers()
        self.wfile.write(data)

    def _error(self, error: ApiError):
        self._send(error.status, {"error": error.message})

    def _read_body(self, maximum: int) -> bytes:
        raw_length = self.headers.get("Content-Length")
        if raw_length is None:
            raise ApiError(411, "Нужен Content-Length")
        try:
            length = int(raw_length)
        except ValueError as exc:
            raise ApiError(400, "Некорректный Content-Length") from exc
        if length < 0:
            raise ApiError(400, "Некорректный размер запроса")
        if length > maximum:
            raise ApiError(413, "Запрос превышает допустимый размер")
        data = self.rfile.read(length)
        if len(data) != length:
            raise ApiError(400, "Запрос передан не полностью")
        return data

    def _read_json(self) -> dict:
        content_type = self.headers.get("Content-Type", "").split(";", 1)[0].strip().lower()
        if content_type != "application/json":
            raise ApiError(415, "Ожидается Content-Type: application/json")
        try:
            value = json.loads(self._read_body(MAX_JSON_BYTES).decode("utf-8"))
        except (UnicodeDecodeError, ValueError) as exc:
            raise ApiError(400, "Некорректный JSON") from exc
        if not isinstance(value, dict):
            raise ApiError(400, "Ожидается JSON-объект")
        return value

    def _token(self) -> str:
        value = self.headers.get("Authorization", "")
        scheme, _, token = value.partition(" ")
        if scheme.lower() != "bearer" or not token:
            raise ApiError(401, "Нужен вход в Aura Cloud")
        return token.strip()

    def _account(self):
        return self.store.authenticate(self._token())

    def _client_ip(self) -> str:
        if os.environ.get("AURA_CLOUD_TRUST_PROXY", "false").lower() == "true":
            forwarded = self.headers.get("X-Forwarded-For", "").split(",", 1)[0].strip()
            if forwarded and len(forwarded) <= 64:
                return forwarded
        return self.client_address[0]

    def _handle(self, function):
        try:
            function()
        except ApiError as exc:
            self._error(exc)
        except (BrokenPipeError, ConnectionResetError):
            return
        except Exception as exc:
            print(f"[AuraCloud] internal error: {type(exc).__name__}: {exc}")
            try:
                self._send(500, {"error": "Внутренняя ошибка Aura Cloud"})
            except (BrokenPipeError, ConnectionResetError):
                pass

    def do_GET(self):
        def run():
            parsed = urlparse(self.path)
            path = parsed.path
            if path == "/healthz":
                self._send(200, {"status": "ok", "service": "Aura Cloud"})
                return
            account = self._account()
            if path == "/api/v1/auth/me":
                self._send(200, {"account": self.store.me(account["account_id"])})
            elif path == "/api/v1/settings":
                query = parse_qs(parsed.query)
                try:
                    limit = int(query.get("limit", ["50"])[0])
                except ValueError:
                    limit = 50
                self._send(200, {"snapshots": self.store.list_settings(account["account_id"], limit)})
            elif path.startswith("/api/v1/settings/"):
                snapshot_id = path.rsplit("/", 1)[-1]
                if not re.fullmatch(r"[0-9a-f]{32}", snapshot_id):
                    raise ApiError(400, "Некорректный идентификатор копии")
                self._send(200, {"snapshot": self.store.get_settings(account["account_id"], snapshot_id)})
            elif path == "/api/v1/devices":
                self._send(200, {"devices": self.store.list_devices(account["account_id"])})
            elif path == "/api/v1/backups":
                self._send(200, {"backups": self.store.list_backups(account["account_id"])})
            elif path.startswith("/api/v1/backups/") and path.endswith("/download"):
                backup_id = path.split("/")[-2]
                if not re.fullmatch(r"[0-9a-f]{32}", backup_id):
                    raise ApiError(400, "Некорректный идентификатор резервной копии")
                file_path, meta = self.store.get_backup(account["account_id"], backup_id)
                self.send_response(200)
                self.send_header("Content-Type", "application/zip")
                self.send_header("Content-Length", str(meta["size"]))
                self.send_header("Content-Disposition", 'attachment; filename="aura-backup.zip"')
                self.send_header("X-Checksum-SHA256", meta["sha256"])
                self.send_header("Cache-Control", "no-store")
                self.send_header("X-Content-Type-Options", "nosniff")
                self.end_headers()
                with file_path.open("rb") as stream:
                    shutil.copyfileobj(stream, self.wfile, length=1024 * 1024)
            else:
                raise ApiError(404, "Маршрут не найден")
        self._handle(run)

    def do_POST(self):
        def run():
            path = urlparse(self.path).path
            if path in ("/api/v1/auth/register", "/api/v1/auth/login"):
                self.limiter.check(self._client_ip())
                body = self._read_json()
                username = body.get("username")
                password = body.get("password")
                if not isinstance(username, str) or not isinstance(password, str):
                    raise ApiError(400, "Укажи логин и пароль")
                if path.endswith("/register"):
                    account_data, token = self.store.register(username, password)
                else:
                    account_data, token = self.store.login(username, password)
                self._send(201 if path.endswith("/register") else 200, {
                    "account": account_data, "accessToken": token,
                    "tokenType": "Bearer", "expiresIn": SESSION_SECONDS,
                })
                return
            if path == "/api/v1/auth/logout":
                self.store.logout(self._token())
                self._send(200, {"ok": True})
                return
            account = self._account()
            if path == "/api/v1/settings":
                body = self._read_json()
                saved = self.store.save_settings(account["account_id"], body)
                self._send(201, {"snapshot": saved})
                return
            if path == "/api/v1/backups":
                device_id = self.headers.get("X-Aura-Device-Id", "")
                device_name = unquote(self.headers.get("X-Aura-Device-Name", "Aura Device"))[:80]
                raw_name = unquote(self.headers.get("X-Aura-File-Name", "aura-backup.zip"))
                if (not raw_name or len(raw_name) > 160 or "/" in raw_name or "\\" in raw_name
                        or raw_name in (".", "..") or any(ord(ch) < 32 for ch in raw_name)):
                    raise ApiError(400, "Некорректное имя ZIP-файла")
                if not DEVICE_RE.fullmatch(device_id):
                    raise ApiError(400, "Некорректный идентификатор устройства")
                content_type = self.headers.get("Content-Type", "").split(";", 1)[0].strip().lower()
                if content_type != "application/zip":
                    raise ApiError(415, "Ожидается ZIP-архив")
                raw_length = self.headers.get("Content-Length")
                if raw_length is None:
                    raise ApiError(411, "Нужен Content-Length")
                try:
                    length = int(raw_length)
                except ValueError as exc:
                    raise ApiError(400, "Некорректный Content-Length") from exc
                if length <= 0 or length > MAX_BACKUP_BYTES:
                    raise ApiError(413, "Архив пуст или превышает 1 ГБ")
                folder = self.store.backup_dir / str(account["account_id"])
                folder.mkdir(parents=True, exist_ok=True)
                if folder.is_symlink():
                    raise ApiError(500, "Хранилище резервных копий недоступно")
                fd, temp_name = tempfile.mkstemp(prefix=".upload-", suffix=".part", dir=folder)
                temp_path = Path(temp_name)
                digest = hashlib.sha256()
                received = 0
                try:
                    with os.fdopen(fd, "wb") as output:
                        remaining = length
                        while remaining:
                            chunk = self.rfile.read(min(1024 * 1024, remaining))
                            if not chunk:
                                raise ApiError(400, "ZIP-архив передан не полностью")
                            output.write(chunk)
                            digest.update(chunk)
                            received += len(chunk)
                            remaining -= len(chunk)
                        output.flush()
                        os.fsync(output.fileno())
                    if received != length:
                        raise ApiError(400, "Размер загруженного архива не совпал")
                    validate_backup_zip(temp_path)
                    meta = self.store.add_backup(
                        account["account_id"], device_id, device_name, raw_name,
                        temp_path, received, digest.hexdigest(),
                    )
                    self._send(201, {"backup": meta})
                finally:
                    temp_path.unlink(missing_ok=True)
                return
            raise ApiError(404, "Маршрут не найден")
        self._handle(run)

    def do_DELETE(self):
        def run():
            path = urlparse(self.path).path
            account = self._account()
            if path.startswith("/api/v1/backups/"):
                backup_id = path.rsplit("/", 1)[-1]
                if not re.fullmatch(r"[0-9a-f]{32}", backup_id):
                    raise ApiError(400, "Некорректный идентификатор резервной копии")
                with self.store.connect() as db:
                    row = db.execute("SELECT 1 FROM backups WHERE account_id=? AND id=?",
                                     (account["account_id"], backup_id)).fetchone()
                    if row is None:
                        raise ApiError(404, "Резервная копия не найдена")
                    db.execute("DELETE FROM backups WHERE account_id=? AND id=?",
                               (account["account_id"], backup_id))
                target = self.store.backup_dir / str(account["account_id"]) / f"{backup_id}.zip"
                if target.is_file() and not target.is_symlink():
                    target.unlink(missing_ok=True)
                self._send(200, {"ok": True})
                return
            raise ApiError(404, "Маршрут не найден")
        self._handle(run)


def create_server(host: str = "127.0.0.1", port: int = 8080,
                  data_dir: str | Path | None = None) -> ThreadingHTTPServer:
    data_dir = data_dir or os.environ.get("AURA_CLOUD_DATA", "./data")
    store = CloudStore(data_dir)
    server = ThreadingHTTPServer((host, port), ApiHandler)
    server.store = store  # type: ignore[attr-defined]
    server.limiter = RateLimiter()  # type: ignore[attr-defined]
    return server


if __name__ == "__main__":
    host = os.environ.get("AURA_CLOUD_HOST", "127.0.0.1")
    port = int(os.environ.get("AURA_CLOUD_PORT", "8080"))
    if host not in ("127.0.0.1", "::1", "localhost") and (
        os.environ.get("AURA_CLOUD_TRUST_PROXY", "false").lower() != "true"
    ):
        raise SystemExit(
            "Refusing a public bind without a trusted HTTPS reverse proxy. "
            "Set AURA_CLOUD_TRUST_PROXY=true only behind Caddy or another trusted proxy."
        )
    server = create_server(host, port)
    print(f"Aura Cloud API listening on {host}:{port}")
    try:
        server.serve_forever()
    except KeyboardInterrupt:
        pass
    finally:
        server.server_close()
