package dev.aura;

import com.google.gson.Gson;
import net.fabricmc.loader.api.FabricLoader;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** Настройки совместимого профиля Aura для Minecraft 1.16.5 (Java 8). */
public final class Config {
    private static final Gson GSON = new Gson();
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("aura-1.16.5.json");

    public boolean showName = true;
    public boolean showCoordinates = false;
    public boolean showFps = false;
    public boolean showKeys = false;
    public boolean showTarget = true;
    public boolean fullBright = false;
    public boolean auraParticles = false;
    public boolean hitParticles = true;
    public boolean hitSound = false;
    // The legacy 1.16.5 build intentionally contains only the requested subset.
    public boolean appleSkin = true;
    public boolean dynamicLights = false;
    public boolean smoothChat = true;
    public boolean smoothScrolling = true;
    public boolean smoothHud = true;
    public boolean smoothSwapping = true;
    public boolean minimap = false;

    public static Config load() {
        if (Files.isRegularFile(FILE)) {
            try (BufferedReader reader = Files.newBufferedReader(FILE)) {
                Config value = GSON.fromJson(reader, Config.class);
                if (value != null) return value;
            } catch (IOException | RuntimeException error) {
                System.err.println("Aura 1.16.5: cannot read config: " + error.getMessage());
            }
        }
        return new Config();
    }

    public void save() {
        try {
            Files.createDirectories(FILE.getParent());
            try (BufferedWriter writer = Files.newBufferedWriter(FILE)) {
                GSON.toJson(this, writer);
            }
        } catch (IOException error) {
            System.err.println("Aura 1.16.5: cannot save config: " + error.getMessage());
        }
    }
}
