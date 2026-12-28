package dev.aura;

import net.minecraft.client.MinecraftClient;
import net.minecraft.particle.ParticleTypes;

/** Косметика из частиц. Видна только тому, у кого стоит мод. */
public final class Cosmetics {
    private static int age;

    public static void tick(MinecraftClient client) {
        int style = AuraClient.config.cosmetic;
        if (style == 0 || client.player == null || client.isPaused()) return;
        // в первом лице частицы мешали бы обзору
        if (client.options.getPerspective().isFirstPerson()) return;
        age++;
        double x = client.player.getX();
        double y = client.player.getY();
        double z = client.player.getZ();
        double angle = age * 0.35;
        if (style == 1) {
            client.particleManager.addParticle(ParticleTypes.END_ROD,
                    x + Math.cos(angle) * 0.4, y + 2.25, z + Math.sin(angle) * 0.4, 0, 0, 0);
        } else if (style == 2) {
            for (int side = 0; side < 2; side++) {
                double a = angle + side * Math.PI;
                client.particleManager.addParticle(ParticleTypes.WITCH,
                        x + Math.cos(a) * 0.8, y + 0.2 + (age % 20) * 0.08, z + Math.sin(a) * 0.8, 0, 0, 0);
            }
        } else if (age % 2 == 0) {
            client.particleManager.addParticle(ParticleTypes.SOUL_FIRE_FLAME, x, y + 0.1, z, 0, 0.01, 0);
        }
    }
}
