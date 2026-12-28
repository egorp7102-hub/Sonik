package dev.aura;

import net.minecraft.client.MinecraftClient;
import net.minecraft.particle.ParticleTypes;

/** Компаньон Aura для 1.21.4: сопровождающие локальные частицы вместо несовместимого нового рендера моделей. */
public final class Pets {
    public static final String[] NAMES = {"нет", "снеговик", "олень", "пингвин", "котик", "лисёнок", "дракончик", "эльф"};
    private static int age;
    private Pets() {}
    public static void reset() { age = 0; }
    public static void tick(MinecraftClient client) {
        if (client.player == null || client.world == null || client.isPaused()) return;
        int type = AuraClient.config.petType;
        if (type <= 0) return;
        age++;
        if (age % 2 != 0) return;
        double a = age * 0.12;
        double radius = 0.8;
        double x = client.player.getX() + Math.cos(a) * radius;
        double y = client.player.getY() + 0.35 + Math.sin(a * 2) * 0.08;
        double z = client.player.getZ() + Math.sin(a) * radius;
        switch (type) {
            case 1 -> client.particleManager.addParticle(ParticleTypes.SNOWFLAKE, x, y, z, 0, 0.02, 0);
            case 2 -> client.particleManager.addParticle(ParticleTypes.CRIT, x, y, z, 0, 0.02, 0);
            case 3 -> client.particleManager.addParticle(ParticleTypes.SNOWFLAKE, x, y, z, 0, 0, 0);
            case 4 -> client.particleManager.addParticle(ParticleTypes.HEART, x, y, z, 0, 0.01, 0);
            case 5 -> client.particleManager.addParticle(ParticleTypes.HAPPY_VILLAGER, x, y, z, 0, 0.01, 0);
            case 6 -> client.particleManager.addParticle(ParticleTypes.DRAGON_BREATH, x, y, z, 0, 0.01, 0);
            default -> client.particleManager.addParticle(ParticleTypes.WITCH, x, y, z, 0, 0.01, 0);
        }
    }
}
