"""Authenticated Aura Cloud client shared by the launcher and packaged builds."""
from __future__ import annotations

import hashlib
import http.client
import json
import os
import platform
import re
import shutil
import ssl
import time
import urllib.error
import urllib.parse
import urllib.request
import uuid
from pathlib import Path


class AuraCloudError(RuntimeError):
    pass


def normalize_server_url(value: str) -> str:
    parsed = urllib.parse.urlsplit((value or "").strip().rstrip("/"))
    if parsed.scheme not in ("https", "http") or not parsed.hostname:
        raise AuraCloudError("Укажи адрес сервера Aura Cloud, начиная с https://")
    if parsed.username or parsed.password or parsed.query or parsed.fragment:
        raise AuraCloudError("В адресе сервера нельзя указывать логин, пароль или параметры")
    local = parsed.hostname in ("localhost", "127.0.0.1", "::1")
    if parsed.scheme != "https" and not local:
        raise AuraCloudError("Подключение к серверу Aura Cloud разрешено только через HTTPS")
    if parsed.path not in ("", "/"):
        raise AuraCloudError("Укажи только домен сервера, без пути API")
    return urllib.parse.urlunsplit((parsed.scheme, parsed.netloc, "", "", ""))


def _atomic_json(path: Path, value: dict):
    path.parent.mkdir(parents=True, exist_ok=True)
    temporary = path.with_name(path.name + ".part-" + uuid.uuid4().hex)
    try:
        with temporary.open("w", encoding="utf-8") as stream:
            json.dump(value, stream, ensure_ascii=False, indent=2)
            stream.flush()
            os.fsync(stream.fileno())
        os.replace(temporary, path)
        try:
            if os.name != "nt":
                os.chmod(path, 0o600)
        except OSError:
            pass
    finally:
        temporary.unlink(missing_ok=True)


def _device_id(path: Path) -> str:
    try:
        value = path.read_text(encoding="ascii").strip()
        if re.fullmatch(r"[0-9a-f]{32}", value):
            return value
    except OSError:
        pass
    value = uuid.uuid4().hex
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(value + "\n", encoding="ascii")
    try:
        if os.name != "nt":
            os.chmod(path, 0o600)
    except OSError:
        pass
    return value


class AuraCloudApi:
    def __init__(self, base_url: str, session_file: str | Path,
                 device_file: str | Path | None = None, timeout: int = 45):
        self.base_url = normalize_server_url(base_url)
        self.session_file = Path(session_file)
        self.device_file = Path(device_file) if device_file else self.session_file.with_name("aura-cloud-device-id")
        self.timeout = timeout

    @classmethod
    def from_session_file(cls, session_file: str | Path):
        path = Path(session_file)
        try:
            data = json.loads(path.read_text(encoding="utf-8"))
        except (OSError, ValueError, TypeError) as exc:
            raise AuraCloudError("Сначала войди в аккаунт Aura Cloud") from exc
        if not isinstance(data, dict) or not isinstance(data.get("baseUrl"), str):
            raise AuraCloudError("Файл подключения Aura Cloud повреждён")
        return cls(data["baseUrl"], path)

    def _session(self) -> dict:
        try:
            data = json.loads(self.session_file.read_text(encoding="utf-8"))
        except (OSError, ValueError, TypeError) as exc:
            raise AuraCloudError("Сначала войди в аккаунт Aura Cloud") from exc
        if not isinstance(data, dict) or not isinstance(data.get("accessToken"), str):
            raise AuraCloudError("Сначала войди в аккаунт Aura Cloud")
        if int(data.get("expiresAt", 0)) <= int(time.time()):
            raise AuraCloudError("Сессия Aura Cloud истекла. Войди ещё раз.")
        return data

    def save_session(self, username: str, access_token: str, expires_at: int):
        if not isinstance(access_token, str) or len(access_token) < 32 or len(access_token) > 256:
            raise AuraCloudError("Сервер вернул некорректный токен")
        data = {
            "schema": 1, "baseUrl": self.base_url, "username": username,
            "accessToken": access_token, "expiresAt": int(expires_at),
        }
        _atomic_json(self.session_file, data)
        self._write_game_link()

    def clear_session(self, game_dir: str | Path | None = None):
        try:
            self.session_file.unlink(missing_ok=True)
        except OSError as exc:
            raise AuraCloudError(f"Не удалось удалить локальную сессию: {exc}") from exc
        if game_dir is not None:
            self._write_game_link(game_dir=game_dir, clear=True)

    def _write_game_link(self, game_dir: str | Path | None = None, clear: bool = False):
        """Sync the authenticated session to the selected Minecraft instance config."""
        if game_dir is None:
            return None
        config_dir = Path(game_dir) / "config"
        config_dir.mkdir(parents=True, exist_ok=True)
        path = config_dir / "aura-cloud.json"
        current = {}
        try:
            if path.is_file() and not path.is_symlink():
                current = json.loads(path.read_text(encoding="utf-8"))
                if not isinstance(current, dict):
                    current = {}
        except (OSError, ValueError):
            current = {}
        for key in ("apiBaseUrl", "accessToken", "accountName", "expiresAt", "authMode"):
            current.pop(key, None)
        if not clear:
            session = self._session()
            current["apiBaseUrl"] = self.base_url
            current["accessToken"] = session["accessToken"]
            current["accountName"] = session.get("username", "")
            current["expiresAt"] = session.get("expiresAt", 0)
            current["deviceId"] = _device_id(self.device_file)
            current["authMode"] = "bearer"
        _atomic_json(path, current)
        return path

    def link_game_instance(self, game_dir: str | Path):
        return self._write_game_link(game_dir)

    def _request_json(self, method: str, route: str, payload: dict | None = None,
                      authenticated: bool = True) -> dict:
        url = self.base_url + route
        headers = {"Accept": "application/json", "User-Agent": "AuraClient/1.0"}
        if payload is not None:
            body = json.dumps(payload, ensure_ascii=False).encode("utf-8")
            headers["Content-Type"] = "application/json"
        else:
            body = None
        if authenticated:
            headers["Authorization"] = "Bearer " + self._session()["accessToken"]
        request = urllib.request.Request(url, data=body, headers=headers, method=method)
        try:
            with urllib.request.urlopen(request, timeout=self.timeout) as response:
                raw = response.read(13 * 1024 * 1024)
        except urllib.error.HTTPError as exc:
            try:
                error = json.loads(exc.read(1024 * 1024).decode("utf-8"))
            except (ValueError, UnicodeDecodeError):
                error = {}
            raise AuraCloudError(error.get("error") or f"Сервер Aura Cloud вернул HTTP {exc.code}") from exc
        except (urllib.error.URLError, TimeoutError, OSError) as exc:
            raise AuraCloudError(f"Не удалось подключиться к Aura Cloud: {exc}") from exc
        try:
            data = json.loads(raw.decode("utf-8"))
        except (ValueError, UnicodeDecodeError) as exc:
            raise AuraCloudError("Сервер Aura Cloud вернул некорректный ответ") from exc
        if not isinstance(data, dict):
            raise AuraCloudError("Ответ сервера имеет неверный формат")
        return data

    def register(self, username: str, password: str) -> dict:
        data = self._request_json("POST", "/api/v1/auth/register",
                                  {"username": username, "password": password}, authenticated=False)
        self.save_session(data["account"]["username"], data["accessToken"],
                          int(time.time()) + int(data.get("expiresIn", 0)))
        return data["account"]

    def login(self, username: str, password: str) -> dict:
        data = self._request_json("POST", "/api/v1/auth/login",
                                  {"username": username, "password": password}, authenticated=False)
        self.save_session(data["account"]["username"], data["accessToken"],
                          int(time.time()) + int(data.get("expiresIn", 0)))
        return data["account"]

    def logout(self, game_dir: str | Path | None = None):
        try:
            self._request_json("POST", "/api/v1/auth/logout", {})
        finally:
            self.clear_session(game_dir=game_dir)

    def account(self) -> dict:
        return self._request_json("GET", "/api/v1/auth/me")["account"]

    def save_settings(self, config_file: str | Path, minecraft_version: str) -> dict:
        path = Path(config_file)
        if path.is_symlink() or not path.is_file():
            raise AuraCloudError("Файл config/aura.json не найден")
        if path.stat().st_size <= 0 or path.stat().st_size > 10 * 1024 * 1024:
            raise AuraCloudError("Размер aura.json некорректен")
        payload = path.read_text(encoding="utf-8")
        try:
            parsed = json.loads(payload)
        except ValueError as exc:
            raise AuraCloudError("Локальный aura.json повреждён") from exc
        if not isinstance(parsed, dict) or not any(
            key in parsed for key in ("fps", "marker", "crosshairRows", "minimap")
        ):
            raise AuraCloudError("Файл не похож на настройки Aura Client")
        device_id = _device_id(self.device_file)
        body = {
            "deviceId": device_id, "deviceName": platform.node() or "Aura Device",
            "minecraftVersion": str(minecraft_version), "payload": payload,
        }
        return self._request_json("POST", "/api/v1/settings", body)["snapshot"]

    def list_settings(self, limit: int = 50) -> list[dict]:
        result = self._request_json("GET", f"/api/v1/settings?limit={max(1, min(100, int(limit)))}")
        return result.get("snapshots", [])

    def get_settings(self, snapshot_id: str) -> dict:
        if not re.fullmatch(r"[0-9a-f]{32}", snapshot_id):
            raise AuraCloudError("Некорректный ID облачной копии")
        return self._request_json("GET", "/api/v1/settings/" + snapshot_id)["snapshot"]

    def list_devices(self) -> list[dict]:
        return self._request_json("GET", "/api/v1/devices").get("devices", [])

    def list_backups(self) -> list[dict]:
        return self._request_json("GET", "/api/v1/backups").get("backups", [])

    def upload_backup(self, source: str | Path) -> dict:
        path = Path(source)
        if path.is_symlink() or not path.is_file():
            raise AuraCloudError("ZIP-архив не найден")
        size = path.stat().st_size
        if size <= 0 or size > 1024 * 1024 * 1024:
            raise AuraCloudError("Архив пуст или превышает 1 ГБ")
        parsed = urllib.parse.urlsplit(self.base_url)
        secure = parsed.scheme == "https"
        connection_class = http.client.HTTPSConnection if secure else http.client.HTTPConnection
        kwargs = {"timeout": self.timeout}
        if secure:
            kwargs["context"] = ssl.create_default_context()
        connection = connection_class(parsed.hostname, parsed.port, **kwargs)
        route = "/api/v1/backups"
        token = self._session()["accessToken"]
        device_id = _device_id(self.device_file)
        headers = {
            "Authorization": "Bearer " + token,
            "Content-Type": "application/zip",
            "Content-Length": str(size),
            "X-Aura-Device-Id": device_id,
            "X-Aura-Device-Name": urllib.parse.quote(platform.node() or "Aura Device", safe=""),
            "X-Aura-File-Name": urllib.parse.quote(path.name, safe=""),
            "Connection": "close",
        }
        try:
            connection.putrequest("POST", route)
            for key, value in headers.items():
                connection.putheader(key, value)
            connection.endheaders()
            with path.open("rb") as stream:
                for chunk in iter(lambda: stream.read(1024 * 1024), b""):
                    connection.send(chunk)
            response = connection.getresponse()
            raw = response.read(1024 * 1024)
            if response.status not in (200, 201):
                try:
                    error = json.loads(raw.decode("utf-8")).get("error")
                except (ValueError, UnicodeDecodeError, AttributeError):
                    error = None
                raise AuraCloudError(error or f"Не удалось загрузить архив (HTTP {response.status})")
            return json.loads(raw.decode("utf-8"))["backup"]
        except (OSError, http.client.HTTPException, ValueError) as exc:
            if isinstance(exc, AuraCloudError):
                raise
            raise AuraCloudError(f"Ошибка загрузки резервной копии: {exc}") from exc
        finally:
            connection.close()

    def download_backup(self, backup_id: str, destination: str | Path) -> Path:
        if not re.fullmatch(r"[0-9a-f]{32}", backup_id):
            raise AuraCloudError("Некорректный ID резервной копии")
        session = self._session()
        target = Path(destination)
        target.parent.mkdir(parents=True, exist_ok=True)
        temporary = target.with_name(target.name + ".part-" + uuid.uuid4().hex)
        request = urllib.request.Request(
            self.base_url + f"/api/v1/backups/{backup_id}/download",
            headers={"Authorization": "Bearer " + session["accessToken"]},
        )
        digest = hashlib.sha256()
        received = 0
        try:
            with urllib.request.urlopen(request, timeout=self.timeout) as response, temporary.open("wb") as output:
                expected_size = int(response.headers.get("Content-Length", "0"))
                expected_hash = response.headers.get("X-Checksum-SHA256", "")
                if expected_size <= 0 or expected_size > 1024 * 1024 * 1024:
                    raise AuraCloudError("Сервер указал неправильный размер ZIP-файла")
                while True:
                    chunk = response.read(1024 * 1024)
                    if not chunk:
                        break
                    received += len(chunk)
                    if received > expected_size or received > 1024 * 1024 * 1024:
                        raise AuraCloudError("Сервер передал слишком большой архив")
                    digest.update(chunk)
                    output.write(chunk)
                output.flush()
                os.fsync(output.fileno())
            if received != expected_size or not re.fullmatch(r"[0-9a-f]{64}", expected_hash):
                raise AuraCloudError("Архив скачан не полностью")
            if not hmac_compare(digest.hexdigest(), expected_hash):
                raise AuraCloudError("Контрольная сумма загруженного архива не совпала")
            os.replace(temporary, target)
            return target
        except (urllib.error.URLError, OSError, ValueError) as exc:
            if isinstance(exc, AuraCloudError):
                raise
            raise AuraCloudError(f"Не удалось скачать резервную копию: {exc}") from exc
        finally:
            temporary.unlink(missing_ok=True)


def hmac_compare(first: str, second: str) -> bool:
    import hmac
    return hmac.compare_digest(first.lower(), second.lower())
