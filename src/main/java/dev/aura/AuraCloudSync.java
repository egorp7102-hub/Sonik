package dev.aura;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Aura Cloud settings sync. Supports both a provider-synced folder and the
 * authenticated Aura Cloud API configured by Aura Launcher.
 */
public final class AuraCloudSync {
    private static final Gson GSON = new Gson();
    private static final int SCHEMA = 1;
    private static final long MAX_SNAPSHOT_BYTES = 10L * 1024L * 1024L;
    private static final String MARKER = ".aura-cloud-root";
    private static final String MARKER_TEXT = "Aura Cloud folder schema 1\n";
    private static final Path CONFIG_DIR = FabricLoader.getInstance().getConfigDir();
    private static final Path LINK_FILE = CONFIG_DIR.resolve("aura-cloud.json");
    private static final Path LOCAL_SNAPSHOTS = CONFIG_DIR.resolve("aura-cloud").resolve("snapshots");
    private static final Path DEVICE_ID_FILE = CONFIG_DIR.resolve("aura-cloud").resolve("device-id");
    private static final HttpClient HTTP = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(8))
            .followRedirects(HttpClient.Redirect.NEVER)
            .build();

    private AuraCloudSync() {}

    private record ApiConnection(String baseUrl, String accessToken, String accountName) {}

    public static final class Snapshot {
        public final Path path;
        public final long createdAt;
        public final String id;
        public final String deviceId;
        public final String deviceName;
        public final String minecraftVersion;
        public final String payload;
        public final boolean cloud;
        public final boolean remoteServer;

        private Snapshot(Path path, long createdAt, String id, String deviceId, String deviceName,
                         String minecraftVersion, String payload, boolean cloud, boolean remoteServer) {
            this.path = path;
            this.createdAt = createdAt;
            this.id = id;
            this.deviceId = deviceId;
            this.deviceName = deviceName;
            this.minecraftVersion = minecraftVersion;
            this.payload = payload;
            this.cloud = cloud;
            this.remoteServer = remoteServer;
        }
    }

    private static JsonObject readLink() throws IOException {
        if (!Files.isRegularFile(LINK_FILE, LinkOption.NOFOLLOW_LINKS) || Files.isSymbolicLink(LINK_FILE)) {
            return new JsonObject();
        }
        if (Files.size(LINK_FILE) > 64 * 1024) {
            throw new IOException("Файл подключения Aura Cloud слишком большой");
        }
        try {
            JsonObject link = JsonParser.parseString(Files.readString(LINK_FILE, StandardCharsets.UTF_8))
                    .getAsJsonObject();
            return link;
        } catch (RuntimeException e) {
            throw new IOException("Файл подключения Aura Cloud повреждён", e);
        }
    }

    public static Path cloudRoot() throws IOException {
        JsonObject link = readLink();
        if (!link.has("root") || !link.has("marker")) return null;
        if (!MARKER.equals(link.get("marker").getAsString())) {
            throw new IOException("Файл подключения папки Aura Cloud имеет неверный формат");
        }
        Path root;
        try {
            root = Path.of(link.get("root").getAsString()).toAbsolutePath().normalize();
        } catch (RuntimeException e) {
            throw new IOException("Путь облачной папки некорректен", e);
        }
        if (Files.isSymbolicLink(root) || !Files.isDirectory(root, LinkOption.NOFOLLOW_LINKS)) {
            throw new IOException("Папка облачного диска не найдена или недоступна");
        }
        Path marker = root.resolve(MARKER);
        if (Files.isSymbolicLink(marker) || !Files.isRegularFile(marker, LinkOption.NOFOLLOW_LINKS)
                || !MARKER_TEXT.equals(Files.readString(marker, StandardCharsets.UTF_8))) {
            throw new IOException("Папка не распознана как Aura Cloud");
        }
        return root.toRealPath();
    }

    private static ApiConnection apiConnection() throws IOException {
        JsonObject link = readLink();
        if (!link.has("apiBaseUrl") || !link.has("accessToken")) return null;
        String baseUrl = link.get("apiBaseUrl").getAsString().trim();
        String token = link.get("accessToken").getAsString().trim();
        long expiresAt = link.has("expiresAt") ? link.get("expiresAt").getAsLong() : 0L;
        URI serverUri;
        try {
            serverUri = URI.create(baseUrl);
        } catch (IllegalArgumentException e) {
            throw new IOException("Адрес сервера Aura Cloud некорректен", e);
        }
        if (!"https".equalsIgnoreCase(serverUri.getScheme()) || serverUri.getHost() == null
                || serverUri.getUserInfo() != null || serverUri.getQuery() != null
                || serverUri.getFragment() != null
                || (serverUri.getPath() != null && !serverUri.getPath().isEmpty()
                    && !"/".equals(serverUri.getPath()))) {
            throw new IOException("Сервер Aura Cloud должен иметь корректный HTTPS-адрес без логина и пути");
        }
        if (!token.matches("[A-Za-z0-9_-]{32,128}")) {
            throw new IOException("Токен Aura Cloud отсутствует или повреждён");
        }
        if (expiresAt > 0 && expiresAt <= System.currentTimeMillis() / 1000L) {
            return null;
        }
        String account = link.has("accountName") ? link.get("accountName").getAsString() : "аккаунт";
        return new ApiConnection(baseUrl.replaceAll("/+$", ""), token, account);
    }

    private static JsonObject apiRequest(ApiConnection api, String method, String route,
                                         JsonObject payload) throws IOException {
        try {
            URI uri = URI.create(api.baseUrl() + route);
            HttpRequest.Builder builder = HttpRequest.newBuilder(uri)
                    .timeout(Duration.ofSeconds(12))
                    .header("Accept", "application/json")
                    .header("Authorization", "Bearer " + api.accessToken());
            if (payload != null) {
                builder.header("Content-Type", "application/json")
                        .method(method, HttpRequest.BodyPublishers.ofString(
                                GSON.toJson(payload), StandardCharsets.UTF_8));
            } else {
                builder.method(method, HttpRequest.BodyPublishers.noBody());
            }
            HttpResponse<String> response = HTTP.send(
                    builder.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            JsonObject body;
            try {
                body = JsonParser.parseString(response.body()).getAsJsonObject();
            } catch (RuntimeException e) {
                throw new IOException("Сервер Aura Cloud вернул неверный ответ");
            }
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                String message = body.has("error") ? body.get("error").getAsString()
                        : "HTTP " + response.statusCode();
                throw new IOException("Aura Cloud: " + message);
            }
            return body;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("Запрос Aura Cloud был прерван", e);
        } catch (IllegalArgumentException e) {
            throw new IOException("Адрес сервера Aura Cloud некорректен", e);
        }
    }

    public static boolean isConnected() {
        try { return cloudRoot() != null || apiConnection() != null; }
        catch (IOException | RuntimeException ignored) { return false; }
    }

    public static Path openFolder() throws IOException {
        Path root = cloudRoot();
        if (root != null) return root;
        Files.createDirectories(LOCAL_SNAPSHOTS);
        return CONFIG_DIR.resolve("aura-cloud");
    }

    public static Snapshot createSnapshot(Config config, String minecraftVersion) throws IOException {
        if (config == null) throw new IOException("Настройки Aura ещё не загружены");
        Files.createDirectories(LOCAL_SNAPSHOTS);
        String payload = GSON.toJson(config);
        byte[] payloadBytes = payload.getBytes(StandardCharsets.UTF_8);
        if (payloadBytes.length == 0 || payloadBytes.length > MAX_SNAPSHOT_BYTES) {
            throw new IOException("Размер настроек превышает лимит Aura Cloud");
        }

        String id = UUID.randomUUID().toString().replace("-", "");
        String deviceId = deviceId();
        long createdAt = System.currentTimeMillis();
        JsonObject envelope = new JsonObject();
        envelope.addProperty("schema", SCHEMA);
        envelope.addProperty("id", id);
        envelope.addProperty("createdAt", createdAt);
        envelope.addProperty("deviceId", deviceId);
        envelope.addProperty("minecraftVersion", minecraftVersion == null ? "unknown" : minecraftVersion);
        envelope.addProperty("payload", payload);
        envelope.addProperty("sha256", sha256(payloadBytes));
        byte[] encoded = GSON.toJson(envelope).getBytes(StandardCharsets.UTF_8);

        String deviceName = System.getProperty("os.name", "PC") + " / Aura";
        envelope.addProperty("deviceName", deviceName);
        String filename = "settings-" + createdAt + "-" + deviceId.substring(0, 8) + "-" + id + ".json";
        Path local = LOCAL_SNAPSHOTS.resolve(filename);
        writeAtomic(local, encoded);
        Snapshot localSnapshot = readSnapshot(local, false);

        Path published = null;
        try {
            Path cloud = cloudRoot();
            if (cloud != null) {
                Path cloudFolder = cloud.resolve("snapshots");
                if (Files.isSymbolicLink(cloudFolder)) throw new IOException("Папка snapshots является символической ссылкой");
                Files.createDirectories(cloudFolder);
                published = cloudFolder.resolve(filename);
                writeAtomic(published, encoded);
            }
        } catch (IOException | RuntimeException ignored) {
            // Keep a local restore point when the sync provider is temporarily offline.
        }

        try {
            ApiConnection api = apiConnection();
            if (api != null) {
                JsonObject request = new JsonObject();
                request.addProperty("deviceId", deviceId);
                request.addProperty("deviceName", deviceName);
                request.addProperty("minecraftVersion", minecraftVersion == null ? "unknown" : minecraftVersion);
                request.addProperty("payload", payload);
                JsonObject response = apiRequest(api, "POST", "/api/v1/settings", request);
                JsonObject saved = response.getAsJsonObject("snapshot");
                String serverId = saved.get("id").getAsString();
                long serverCreatedAt = saved.get("createdAt").getAsLong();
                // Reuse the server's ID locally so one save does not appear twice in the list.
                envelope.addProperty("id", serverId);
                envelope.addProperty("createdAt", serverCreatedAt);
                byte[] serverEnvelope = GSON.toJson(envelope).getBytes(StandardCharsets.UTF_8);
                writeAtomic(local, serverEnvelope);
                if (published != null) writeAtomic(published, serverEnvelope);
                return new Snapshot(local, serverCreatedAt, serverId, deviceId, deviceName,
                        minecraftVersion == null ? "unknown" : minecraftVersion,
                        payload, true, true);
            }
        } catch (IOException | RuntimeException ignored) {
            // The local and provider-folder snapshot remain usable while the server is offline.
        }
        if (published != null) return readSnapshot(published, true);
        return localSnapshot;
    }

    public static List<Snapshot> snapshots() throws IOException {
        Map<String, Snapshot> byId = new LinkedHashMap<>();
        scanSnapshots(LOCAL_SNAPSHOTS, false, byId);
        try {
            Path cloud = cloudRoot();
            if (cloud != null) {
                Path folder = cloud.resolve("snapshots");
                if (Files.isSymbolicLink(folder)) throw new IOException("Папка snapshots является символической ссылкой");
                Files.createDirectories(folder);
                scanSnapshots(folder, true, byId);
            }
        } catch (IOException | RuntimeException ignored) {
            // Local restore points remain available if the provider drive is offline.
        }

        try {
            ApiConnection api = apiConnection();
            if (api != null) {
                JsonArray remote = apiRequest(api, "GET", "/api/v1/settings?limit=50", null)
                        .getAsJsonArray("snapshots");
                for (int i = 0; i < remote.size(); i++) {
                    JsonObject item = remote.get(i).getAsJsonObject();
                    String id = item.get("id").getAsString();
                    Snapshot snapshot = new Snapshot(null, item.get("createdAt").getAsLong(), id,
                            item.has("deviceId") ? item.get("deviceId").getAsString() : "unknown",
                            item.has("deviceName") ? item.get("deviceName").getAsString() : "Aura Device",
                            item.has("minecraftVersion") ? item.get("minecraftVersion").getAsString() : "unknown",
                            null, true, true);
                    byId.put(id, snapshot);
                }
            }
        } catch (IOException | RuntimeException ignored) {
            // An unavailable server must not hide local snapshots.
        }

        List<Snapshot> result = new ArrayList<>(byId.values());
        result.sort(Comparator.comparingLong((Snapshot item) -> item.createdAt)
                .thenComparing(item -> item.id).reversed());
        return result;
    }

    public static Snapshot latestSnapshot() throws IOException {
        List<Snapshot> all = snapshots();
        return all.isEmpty() ? null : all.get(0);
    }

    public static Config configFromSnapshot(Snapshot snapshot) throws IOException {
        if (snapshot == null) throw new IOException("Облачных копий Aura пока нет");
        String payload = snapshot.payload;
        if (payload == null && snapshot.remoteServer) {
            ApiConnection api = apiConnection();
            if (api == null) throw new IOException("Нет активной сессии сервера Aura Cloud");
            JsonObject remote = apiRequest(api, "GET", "/api/v1/settings/" + snapshot.id, null)
                    .getAsJsonObject("snapshot");
            payload = remote.get("payload").getAsString();
            String expected = remote.get("sha256").getAsString();
            if (!sha256(payload.getBytes(StandardCharsets.UTF_8)).equalsIgnoreCase(expected)) {
                throw new IOException("Контрольная сумма серверной копии не совпала");
            }
        }
        if (payload == null) throw new IOException("В копии отсутствуют настройки Aura");
        Config restored;
        try {
            restored = GSON.fromJson(payload, Config.class);
        } catch (RuntimeException e) {
            throw new IOException("Не удалось прочитать настройки из облачной копии", e);
        }
        if (restored == null) throw new IOException("Облачная копия пуста");
        if (restored.crosshairRows == null || restored.crosshairRows.length != 15) {
            restored.crosshairRows = Config.defaultCrosshair();
        }
        return restored;
    }

    public static int localSnapshotCount() {
        return count(LOCAL_SNAPSHOTS);
    }

    public static int cloudSnapshotCount() {
        int count = 0;
        try {
            Path root = cloudRoot();
            if (root != null) count += count(root.resolve("snapshots"));
        } catch (IOException | RuntimeException ignored) {}
        try {
            ApiConnection api = apiConnection();
            if (api != null) {
                count = Math.max(count, apiRequest(api, "GET", "/api/v1/settings?limit=100", null)
                        .getAsJsonArray("snapshots").size());
            }
        } catch (IOException | RuntimeException ignored) {}
        return count;
    }

    public static String connectionDescription() {
        try {
            ApiConnection api = apiConnection();
            if (api != null) {
                return "Сервер Aura Cloud: " + api.accountName();
            }
            Path root = cloudRoot();
            return root == null ? "Облако не подключено — войди через Aura Launcher"
                    : "Папка облака: " + root.getFileName();
        } catch (IOException | RuntimeException e) {
            return "Ошибка подключения: " + e.getMessage();
        }
    }

    private static void scanSnapshots(Path folder, boolean cloud, Map<String, Snapshot> byId) throws IOException {
        if (!Files.isDirectory(folder, LinkOption.NOFOLLOW_LINKS) || Files.isSymbolicLink(folder)) return;
        try (DirectoryStream<Path> files = Files.newDirectoryStream(folder, "settings-*.json")) {
            for (Path file : files) {
                if (Files.isSymbolicLink(file) || !Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) continue;
                try {
                    Snapshot snapshot = readSnapshot(file, cloud);
                    Snapshot existing = byId.get(snapshot.id);
                    if (existing == null || (cloud && !existing.cloud)) byId.put(snapshot.id, snapshot);
                } catch (IOException | RuntimeException ignored) {
                    // A partially synchronized or damaged snapshot is not offered for restore.
                }
            }
        }
    }

    private static Snapshot readSnapshot(Path file, boolean cloud) throws IOException {
        if (Files.isSymbolicLink(file) || !Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)
                || Files.size(file) > MAX_SNAPSHOT_BYTES + 256 * 1024) {
            throw new IOException("Файл облачной копии отсутствует или слишком большой");
        }
        JsonObject json = JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8)).getAsJsonObject();
        if (!json.has("schema") || json.get("schema").getAsInt() != SCHEMA
                || !json.has("id") || !json.has("createdAt") || !json.has("payload") || !json.has("sha256")) {
            throw new IOException("Неизвестный формат облачной копии");
        }
        String id = json.get("id").getAsString();
        String payload = json.get("payload").getAsString();
        byte[] payloadBytes = payload.getBytes(StandardCharsets.UTF_8);
        if (payloadBytes.length == 0 || payloadBytes.length > MAX_SNAPSHOT_BYTES
                || !sha256(payloadBytes).equalsIgnoreCase(json.get("sha256").getAsString())) {
            throw new IOException("Контрольная сумма облачной копии не совпала");
        }
        if (!id.matches("[0-9a-f]{32}")) throw new IOException("Некорректный идентификатор облачной копии");
        JsonParser.parseString(payload).getAsJsonObject();
        long createdAt = json.get("createdAt").getAsLong();
        return new Snapshot(file, createdAt, id,
                json.has("deviceId") ? json.get("deviceId").getAsString() : "unknown",
                json.has("deviceName") ? json.get("deviceName").getAsString() : "Этот компьютер",
                json.has("minecraftVersion") ? json.get("minecraftVersion").getAsString() : "unknown",
                payload, cloud, false);
    }

    private static int count(Path folder) {
        if (!Files.isDirectory(folder, LinkOption.NOFOLLOW_LINKS) || Files.isSymbolicLink(folder)) return 0;
        try (DirectoryStream<Path> files = Files.newDirectoryStream(folder, "settings-*.json")) {
            int count = 0;
            for (Path file : files) {
                try { readSnapshot(file, false); count++; }
                catch (IOException | RuntimeException ignored) {}
            }
            return count;
        } catch (IOException ignored) {
            return 0;
        }
    }

    private static String deviceId() throws IOException {
        JsonObject link = readLink();
        if (link.has("deviceId")) {
            String shared = link.get("deviceId").getAsString();
            if (shared.matches("[0-9a-f]{32}")) return shared;
        }
        Files.createDirectories(DEVICE_ID_FILE.getParent());
        if (Files.isRegularFile(DEVICE_ID_FILE, LinkOption.NOFOLLOW_LINKS) && !Files.isSymbolicLink(DEVICE_ID_FILE)) {
            String value = Files.readString(DEVICE_ID_FILE, StandardCharsets.US_ASCII).trim();
            if (value.matches("[0-9a-f]{32}")) return value;
        }
        String value = UUID.randomUUID().toString().replace("-", "");
        writeAtomic(DEVICE_ID_FILE, (value + "\n").getBytes(StandardCharsets.US_ASCII));
        return value;
    }

    private static void writeAtomic(Path target, byte[] bytes) throws IOException {
        Files.createDirectories(target.getParent());
        if (Files.isSymbolicLink(target)) throw new IOException("Нельзя перезаписать символическую ссылку");
        Path temp = target.resolveSibling(target.getFileName() + ".part-" + UUID.randomUUID());
        try {
            Files.write(temp, bytes);
            try {
                Files.move(temp, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temp);
        }
    }

    private static String sha256(byte[] bytes) throws IOException {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(bytes);
            StringBuilder result = new StringBuilder(64);
            for (byte value : hash) result.append(String.format("%02x", value & 0xff));
            return result.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IOException("SHA-256 недоступен", e);
        }
    }
}
