package dev.aura;

import net.minecraft.client.MinecraftClient;
import net.minecraft.particle.ParticleTypes;

/** Локальные атмосферные эффекты 1.21.4; не меняют погоду или мир сервера. */
public final class Skies {
    public static final String[] NAMES = {"нет", "искры", "звёздная пыль", "аврора", "туманность"};
    private static int age;
    private Skies() {}
    public static void tick(MinecraftClient client) {
        if (client.player == null || client.world == null || client.isPaused() || AutoFps.lite()) return;
        int mode = AuraClient.config.skyEffect;
        if (mode <= 0) return;
        age++;
        if (age % 3 != 0) return;
        double a = age * 0.13;
        double radius = 2.0 + mode * 0.35;
        double x = client.player.getX() + Math.cos(a) * radius;
        double y = client.player.getY() + 1.0 + Math.sin(a * 0.7) * 0.65;
        double z = client.player.getZ() + Math.sin(a) * radius;
        client.particleManager.addParticle(mode >= 3 ? ParticleTypes.END_ROD : ParticleTypes.WITCH, x, y, z, 0, 0.008, 0);
    }
}
