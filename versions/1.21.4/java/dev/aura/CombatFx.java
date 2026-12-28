package dev.aura;

import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.LivingEntity;

/** Локальная цель удара и эффекты боя, адаптированные под Minecraft 1.21.4. */
public final class CombatFx {
    private static LivingEntity target;
    private static int targetTicks;

    private CombatFx() {}

    public static void hit(LivingEntity entity) {
        if (entity == null || !entity.isAlive()) return;
        target = entity;
        targetTicks = 60;
        Fx3D.hit(entity);
    }

    public static LivingEntity target() {
        return target != null && target.isAlive() && !target.isRemoved() ? target : null;
    }

    public static void tick(MinecraftClient client) {
        if (client.world == null || client.player == null || target == null) {
            target = null;
            targetTicks = 0;
            return;
        }
        if (client.isPaused()) return;
        if (--targetTicks <= 0 || !target.isAlive() || target.isRemoved()) target = null;
    }
}
