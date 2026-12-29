package dev.aura;

import net.minecraft.client.MinecraftClient;
import net.minecraft.particle.ParticleTypes;

/** Эффекты из частиц: звёзды при ходьбе и молнии. Видны только тому, у кого стоит мод. */
public final class Cosmetics {
    private static int age;
    private static double lastX;
    private static double lastZ;

    public static void tick(MinecraftClient client) {
        Config config = AuraClient.config;
        if (client.player == null || client.world == null || client.isPaused()) return;
        double x = client.player.getX();
        double y = client.player.getY();
        double z = client.player.getZ();
        boolean moving = Math.abs(x - lastX) + Math.abs(z - lastZ) > 0.02;
        lastX = x;
        lastZ = z;
        age++;
        // в первом лице частицы мешали бы обзору
        if (client.options.getPerspective().isFirstPerson() || client.player.isInvisible()) return;
        if (config.starSteps && moving && age % 3 == 0) {
            client.particleManager.addParticle(ParticleTypes.END_ROD,
                    x + (Math.random() - 0.5) * 0.6, y + 0.1, z + (Math.random() - 0.5) * 0.6, 0, 0.02, 0);
        }
        if (config.lightning && age % 4 == 0) {
            double angle = Math.random() * Math.PI * 2;
            double height = Math.random() * 1.8;
            for (int i = 0; i < 5; i++) {
                client.particleManager.addParticle(ParticleTypes.ELECTRIC_SPARK,
                        x + Math.cos(angle) * 0.7, y + height + i * 0.12, z + Math.sin(angle) * 0.7, 0, 0, 0);
                angle += (Math.random() - 0.5) * 0.4;
            }
        }
    }
}
