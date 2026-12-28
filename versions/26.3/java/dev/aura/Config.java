package dev.aura;

import com.google.gson.Gson;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** Persistent settings for the Mojang-mapped Minecraft 26.3 build. */
public final class Config {
    private static final Gson GSON = new Gson();
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("aura-26.3.json");

    public boolean showName = true;
    public boolean showCoordinates = false;
    public boolean showFps = false;
    public boolean showKeys = false;
    public boolean auraParticles = false;
    public int particleStyle = 0;
    // Full feature set is kept in the 26.3 port.
    public boolean smoothBoot = false;
    public boolean dynamicCrosshair = false;
    public boolean minimap = false;
    public boolean appleSkin = true;
    public boolean dynamicLights = false;
    public boolean shulkerTooltip = true;
    public boolean inventoryProfiles = false;
    public boolean smoothChat = true;
    public boolean smoothScrolling = true;
    public boolean smoothHud = true;
    public boolean smoothSwapping = true;
    public boolean itemPhysics = true;
    public boolean entityTextures = false;
    public boolean entityModels = false;
    public boolean punchyHands = false;

    public static Config load() {
        if (Files.isRegularFile(FILE)) {
            try {
                Config value = GSON.fromJson(Files.readString(FILE), Config.class);
                if (value != null) return value;
            } catch (IOException | RuntimeException error) {
                System.err.println("Aura 26.3: cannot read config: " + error.getMessage());
            }
        }
        return new Config();
    }

    public void save() {
        try {
            Files.createDirectories(FILE.getParent());
            Files.writeString(FILE, GSON.toJson(this));
        } catch (IOException error) {
            System.err.println("Aura 26.3: cannot save config: " + error.getMessage());
        }
    }
}
