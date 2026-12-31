package dev.aura;

import com.google.gson.Gson;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Map;
import java.util.stream.Stream;

/** Профили Aura и резервные копии настроек. */
public final class ConfigProfiles {
    private static final Gson GSON = new Gson();
    private static final Path ROOT = FabricLoader.getInstance().getConfigDir();
    private static final Path PROFILES = ROOT.resolve("aura-profiles");
    private static final Path BACKUPS = ROOT.resolve("aura-backups");
    private static final Path NAMES_FILE = PROFILES.resolve("profile-names.json");

    private ConfigProfiles() {}

    public static void saveProfile(int slot) throws IOException {
        Files.createDirectories(PROFILES);
        Files.writeString(profilePath(slot), GSON.toJson(AuraClient.config));
    }

    public static boolean loadProfile(int slot) throws IOException {
        Path file = profilePath(slot);
        if (!Files.isRegularFile(file)) return false;
        Config loaded = GSON.fromJson(Files.readString(file), Config.class);
        if (loaded == null) return false;
        if (loaded.crosshairRows == null || loaded.crosshairRows.length != 15) {
            loaded.crosshairRows = Config.defaultCrosshair();
        }
        AuraClient.config = loaded;
        AuraClient.config.save();
        return true;
    }

    public static String getProfileName(int slot) throws IOException {
        Map<String, String> names = readNames();
        int safeSlot = normalizeSlot(slot);
        return names.getOrDefault(String.valueOf(safeSlot), "Профиль " + safeSlot);
    }

    public static void setProfileName(int slot, String name) throws IOException {
        Files.createDirectories(PROFILES);
        Map<String, String> names = readNames();
        int safeSlot = normalizeSlot(slot);
        String clean = name == null ? "" : name.trim();
        if (clean.isEmpty()) clean = "Профиль " + safeSlot;
        if (clean.length() > 24) clean = clean.substring(0, 24);
        names.put(String.valueOf(safeSlot), clean);
        Files.writeString(NAMES_FILE, GSON.toJson(names));
    }

    private static Map<String, String> readNames() throws IOException {
        if (!Files.isRegularFile(NAMES_FILE)) return new HashMap<>();
        Map<String, String> names = GSON.fromJson(Files.readString(NAMES_FILE), Map.class);
        return names == null ? new HashMap<>() : names;
    }

    private static int normalizeSlot(int slot) {
        return Math.max(1, Math.min(4, slot));
    }

    public static boolean hasProfile(int slot) {
        return Files.isRegularFile(profilePath(slot));
    }

    public static Path createBackup() throws IOException {
        Files.createDirectories(BACKUPS);
        String stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"));
        Path backup = BACKUPS.resolve("aura-" + stamp + ".json");
        Files.writeString(backup, GSON.toJson(AuraClient.config));
        return backup;
    }

    public static boolean restoreLatestBackup() throws IOException {
        if (!Files.isDirectory(BACKUPS)) return false;
        try (Stream<Path> files = Files.list(BACKUPS)) {
            Path latest = files.filter(Files::isRegularFile)
                    .filter(p -> p.getFileName().toString().endsWith(".json"))
                    .max(Comparator.comparingLong(p -> p.toFile().lastModified()))
                    .orElse(null);
            if (latest == null) return false;
            Config restored = GSON.fromJson(Files.readString(latest), Config.class);
            if (restored == null) return false;
            if (restored.crosshairRows == null || restored.crosshairRows.length != 15) {
                restored.crosshairRows = Config.defaultCrosshair();
            }
            AuraClient.config = restored;
            AuraClient.config.save();
            return true;
        }
    }


    /** Папка обмена переносимыми настройками: её содержимое можно скопировать на другой ПК. */
    private static final Path TRANSFER = ROOT.resolve("aura-transfer");

    public static Path transferFolder() throws IOException {
        Files.createDirectories(TRANSFER);
        return TRANSFER;
    }

    public static Path exportCurrentSettings() throws IOException {
        Files.createDirectories(TRANSFER);
        String stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss-SSS"));
        Path file = TRANSFER.resolve("aura-export-" + stamp + ".json");
        Path temporary = file.resolveSibling(file.getFileName() + ".tmp");
        Files.writeString(temporary, GSON.toJson(AuraClient.config), java.nio.charset.StandardCharsets.UTF_8);
        try {
            Files.move(temporary, file, java.nio.file.StandardCopyOption.REPLACE_EXISTING,
                    java.nio.file.StandardCopyOption.ATOMIC_MOVE);
        } catch (java.nio.file.AtomicMoveNotSupportedException ignored) {
            Files.move(temporary, file, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        }
        return file;
    }

    public static Path latestTransfer() throws IOException {
        if (!Files.isDirectory(TRANSFER)) return null;
        try (Stream<Path> files = Files.list(TRANSFER)) {
            return files.filter(Files::isRegularFile)
                    .filter(p -> p.getFileName().toString().startsWith("aura-export-")
                            && p.getFileName().toString().endsWith(".json"))
                    .max(Comparator.comparingLong(p -> {
                        try { return Files.getLastModifiedTime(p).toMillis(); }
                        catch (IOException ignored) { return 0L; }
                    }))
                    .orElse(null);
        }
    }

    /** Импортирует только экспорт Aura из папки обмена и предварительно страхует текущие настройки. */
    public static boolean importTransfer(Path file) throws IOException {
        if (file == null || !Files.isRegularFile(file)
                || !TRANSFER.toAbsolutePath().normalize().equals(
                        file.toAbsolutePath().normalize().getParent())
                || !file.getFileName().toString().startsWith("aura-export-")
                || !file.getFileName().toString().endsWith(".json")) {
            throw new IOException("помести файл экспорта Aura в папку config/aura-transfer");
        }

        com.google.gson.JsonElement element;
        try {
            element = com.google.gson.JsonParser.parseString(
                    Files.readString(file, java.nio.charset.StandardCharsets.UTF_8));
        } catch (RuntimeException e) {
            throw new IOException("файл экспорта повреждён", e);
        }
        if (!element.isJsonObject()) throw new IOException("файл не содержит настройки Aura");
        com.google.gson.JsonObject json = element.getAsJsonObject();
        if (!json.has("fps") && !json.has("marker") && !json.has("crosshairRows")
                && !json.has("menuTheme") && !json.has("minimap")) {
            throw new IOException("это не файл настроек Aura");
        }

        Config imported;
        try {
            imported = GSON.fromJson(json, Config.class);
        } catch (RuntimeException e) {
            throw new IOException("не удалось прочитать настройки Aura", e);
        }
        if (imported == null) throw new IOException("файл настроек пустой");
        if (imported.crosshairRows == null || imported.crosshairRows.length != 15) {
            imported.crosshairRows = Config.defaultCrosshair();
        }

        // Сохраняем текущие настройки в локальный архив до замены.
        createBackup();
        AuraClient.config = imported;
        AuraClient.config.save();
        return true;
    }

    // ---------- обмен настройками с другом: короткий код через буфер обмена ----------

    private static final String CODE_PREFIX = "AURA1:";

    /** Настройки одной строкой. Метки с координатами в код не попадают. */
    public static String shareCode() throws IOException {
        com.google.gson.JsonObject json = GSON.toJsonTree(AuraClient.config).getAsJsonObject();
        json.remove("markList");
        java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream();
        try (java.util.zip.GZIPOutputStream zip = new java.util.zip.GZIPOutputStream(bytes)) {
            zip.write(GSON.toJson(json).getBytes(java.nio.charset.StandardCharsets.UTF_8));
        }
        return CODE_PREFIX + java.util.Base64.getEncoder().encodeToString(bytes.toByteArray());
    }

    /** Применяет код друга. Свои метки остаются, старые настройки уходят в резервную копию. */
    public static void applyShareCode(String code) throws IOException {
        String text = code == null ? "" : code.replaceAll("\\s", "");
        if (!text.startsWith(CODE_PREFIX) || text.length() > 100_000) {
            throw new IOException("в буфере нет кода Aura");
        }
        Config imported;
        try {
            byte[] packed = java.util.Base64.getDecoder().decode(text.substring(CODE_PREFIX.length()));
            byte[] data;
            try (java.util.zip.GZIPInputStream zip = new java.util.zip.GZIPInputStream(new java.io.ByteArrayInputStream(packed))) {
                data = zip.readNBytes(200_000);
            }
            com.google.gson.JsonObject json = com.google.gson.JsonParser
                    .parseString(new String(data, java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
            json.remove("markList");
            imported = GSON.fromJson(json, Config.class);
        } catch (RuntimeException e) {
            throw new IOException("код повреждён или скопирован не целиком", e);
        }
        if (imported == null) throw new IOException("код пустой");
        if (imported.crosshairRows == null || imported.crosshairRows.length != 15) {
            imported.crosshairRows = Config.defaultCrosshair();
        }
        imported.markList = AuraClient.config.markList;
        createBackup();
        AuraClient.config = imported;
        AuraClient.config.save();
    }

    private static Path profilePath(int slot) {
        return PROFILES.resolve("profile-" + Math.max(1, Math.min(4, slot)) + ".json");
    }
}
