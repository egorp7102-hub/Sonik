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

    private static Path profilePath(int slot) {
        return PROFILES.resolve("profile-" + Math.max(1, Math.min(4, slot)) + ".json");
    }
}
