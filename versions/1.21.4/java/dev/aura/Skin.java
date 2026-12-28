package dev.aura;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.util.Identifier;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;

/** Local player skin selected in Aura Skin Studio. */
public final class Skin {
    private static final Identifier ID = Identifier.of("aura", "custom_skin");
    private static boolean tried;
    private static boolean loaded;

    private Skin() {}

    public static Identifier get() {
        if (!tried) {
            tried = true;
            Path file = FabricLoader.getInstance().getConfigDir().resolve("aura_skin.png");
            if (Files.isRegularFile(file)) {
                try (InputStream input = Files.newInputStream(file)) {
                    NativeImage image = NativeImage.read(input);
                    if (image.getWidth() != 64 || image.getHeight() != 64) {
                        image.close();
                        throw new IllegalArgumentException("Ожидается скин 64×64");
                    }
                    MinecraftClient.getInstance().getTextureManager()
                            .registerTexture(ID, new NativeImageBackedTexture(image));
                    loaded = true;
                } catch (Exception error) {
                    System.err.println("Aura: не удалось загрузить пользовательский скин: " + error);
                }
            }
        }
        return loaded ? ID : null;
    }

    public static void reload() {
        tried = false;
        loaded = false;
        get();
    }
}
