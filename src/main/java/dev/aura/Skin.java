package dev.aura;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.util.Identifier;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;

/** Свой скин из файла config/aura_skin.png, который кладёт лаунчер. */
public final class Skin {
    private static final Identifier ID = Identifier.of("aura", "custom_skin");
    private static boolean tried;
    private static boolean loaded;

    public static Identifier get() {
        if (!tried) {
            tried = true;
            Path file = FabricLoader.getInstance().getConfigDir().resolve("aura_skin.png");
            if (Files.exists(file)) {
                try (InputStream in = Files.newInputStream(file)) {
                    NativeImage image = NativeImage.read(in);
                    MinecraftClient.getInstance().getTextureManager()
                            .registerTexture(ID, new NativeImageBackedTexture(() -> "aura skin", image));
                    loaded = true;
                } catch (Exception e) {
                    System.err.println("Aura: не удалось загрузить скин: " + e);
                }
            }
        }
        return loaded ? ID : null;
    }

    /** Re-read the selected local skin after the editor saves it. */
    public static void reload() {
        tried = false;
        loaded = false;
        get();
    }
}
