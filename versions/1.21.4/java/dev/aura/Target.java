package dev.aura;

import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.util.ActionResult;

/** Последний игрок, которого ударили. Помнится 4 секунды. */
public final class Target {
    private static PlayerEntity player;
    private static int ticks;

    public static void register() {
        AttackEntityCallback.EVENT.register((attacker, world, hand, entity, hit) -> {
            MinecraftClient client = MinecraftClient.getInstance();
            if (attacker == client.player && entity instanceof LivingEntity living) {
                CombatFx.hit(living);
                if (AuraClient.config.hitstop) Effects.punchTicks = 3;
            }
            if (attacker == client.player && entity instanceof PlayerEntity other) {
                player = other;
                ticks = 80;
                particles(client, other);
            }
            return ActionResult.PASS;
        });
    }

    private static void particles(MinecraftClient client, PlayerEntity other) {
        int style = AuraClient.config.hitParticles;
        if (style == 0) return;
        for (int i = 0; i < 8; i++) {
            double a = i * Math.PI / 4;
            client.particleManager.addParticle(
                    style == 1 ? ParticleTypes.HEART : style == 2 ? ParticleTypes.END_ROD : ParticleTypes.CRIT,
                    other.getX() + Math.cos(a) * 0.5, other.getY() + 1.2, other.getZ() + Math.sin(a) * 0.5,
                    Math.cos(a) * 0.05, 0.05, Math.sin(a) * 0.05);
        }
    }

    public static void tick(MinecraftClient client) {
        if (ticks > 0) ticks--;
        if (client.player == null || player == null || ticks == 0 || !player.isAlive() || player.isRemoved()) {
            player = null;
        }
    }

    /** Цель только пока её реально видно: сквозь стены ничего не показывается. */
    public static PlayerEntity visible() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (player == null || client.player == null || player.isInvisible() || !client.player.canSee(player)) {
            return null;
        }
        return player;
    }
}
