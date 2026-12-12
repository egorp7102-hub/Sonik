package dev.aura;

import net.fabricmc.loader.api.FabricLoader;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;

/** Кладёт встроенные ресурспаки Aura в папку resourcepacks. Включаются в меню «Ресурспаки». */
public final class Packs {
    private static final String[] NAMES = {"Aura-Dark-3D.zip", "Aura-Noir-White-3D.zip", "Aura-New-Year-3D.zip",
            "Aura-Haron-1.zip", "Aura-Haron-2.zip", "Aura-TTxofmeno-RR1.zip", "Aura-Swords-3D.zip"};

    public static void install() {
        try {
            Path dir = FabricLoader.getInstance().getGameDir().resolve("resourcepacks");
            Files.createDirectories(dir);
            for (String name : NAMES) {
                try (InputStream in = Packs.class.getResourceAsStream("/aura_packs/" + name)) {
                    if (in == null) continue;
                    byte[] data = in.readAllBytes();
                    Path target = dir.resolve(name);
                    if (Files.exists(target) && Files.size(target) == data.length) continue;
                    Files.write(target, data);
                }
            }
        } catch (Exception ignored) {
            // паки не критичны: игра запустится и без них
        }
    }
}
