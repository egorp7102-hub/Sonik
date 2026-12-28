package dev.aura;

import net.minecraft.client.MinecraftClient;
import net.minecraft.particle.ParticleTypes;

/** Погода и кольцо при прыжке. Всё видно только у себя. */
public final class World {
    private static boolean wasOnGround;

    public static void tick(MinecraftClient client) {
        if (client.world == null || client.player == null || client.isPaused()) return;
        Config c = AuraClient.config;
        if (AutoFps.lite()) return;
        if (c.weather != 0) {
            client.world.setRainGradient(c.weather == 1 ? 0f : 1f);
            client.world.setThunderGradient(c.weather == 3 ? 1f : 0f);
        }
        // Локальное время суток применяется только к клиентскому миру.
        if (c.timeOfDay >= 0) {
            client.world.setTime(client.world.getTime(), c.timeOfDay, false);
        }
        boolean onGround = client.player.isOnGround();
        if (c.jumpRing && wasOnGround && !onGround && client.player.getVelocity().y > 0) {
            for (int i = 0; i < 24; i++) {
                double a = i * Math.PI / 12;
                client.particleManager.addParticle(ParticleTypes.END_ROD,
                        client.player.getX() + Math.cos(a) * 0.6, client.player.getY() - 0.3,
                        client.player.getZ() + Math.sin(a) * 0.6, Math.cos(a) * 0.06, 0, Math.sin(a) * 0.06);
            }
        }
        wasOnGround = onGround;
    }
}
