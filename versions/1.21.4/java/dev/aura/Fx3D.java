package dev.aura;

import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.LivingEntity;
import net.minecraft.particle.ParticleTypes;

/** Совместимые локальные эффекты боя для 1.21.4 на старом particle API. */
public final class Fx3D {
    public static final String[] HIT_NAMES = {"нет", "кольцо", "осколки", "разрез", "звезда", "спираль", "сердечки", "молния"};
    private Fx3D() {}

    public static void hit(LivingEntity entity) {
        if (entity == null || !entity.isAlive() || AuraClient.config.hitAnim == 0) return;
        MinecraftClient client = MinecraftClient.getInstance();
        int count = 12;
        for (int i = 0; i < count; i++) {
            double a = i * Math.PI * 2.0 / count;
            client.particleManager.addParticle(
                    AuraClient.config.hitAnim == 6 ? ParticleTypes.HEART : ParticleTypes.CRIT,
                    entity.getX() + Math.cos(a) * 0.55, entity.getY() + entity.getHeight() * 0.55,
                    entity.getZ() + Math.sin(a) * 0.55, Math.cos(a) * 0.04, 0.025, Math.sin(a) * 0.04);
        }
    }

    public static void death(LivingEntity entity) {
        if (entity == null) return;
        MinecraftClient client = MinecraftClient.getInstance();
        for (int i = 0; i < 14; i++) {
            double a = i * Math.PI * 2.0 / 14;
            client.particleManager.addParticle(ParticleTypes.SOUL,
                    entity.getX() + Math.cos(a) * 0.35, entity.getY() + 0.4,
                    entity.getZ() + Math.sin(a) * 0.35, 0, 0.035, 0);
        }
    }

    public static void sonar(double x, double y, double z) {
        MinecraftClient client = MinecraftClient.getInstance();
        for (int i = 0; i < 48; i++) {
            double a = i * Math.PI * 2.0 / 48;
            client.particleManager.addParticle(ParticleTypes.END_ROD,
                    x + Math.cos(a) * 2.2, y, z + Math.sin(a) * 2.2,
                    Math.cos(a) * 0.025, 0, Math.sin(a) * 0.025);
        }
    }
}
