package dev.aura;

import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.particle.ParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.random.Random;

/** Эффекты мира для 1.21.4: светлячки, пыль, листья, брызги и яркость. Всё видно только у себя. */
public final class Extras {
    private static final Random RANDOM = Random.create();
    private static boolean ownNightVision;

    public static void tick(MinecraftClient client) {
        if (client.world == null || client.player == null) {
            ownNightVision = false;
            return;
        }
        if (client.isPaused()) return;
        Config c = AuraClient.config;
        brightness(client, c.fullBright);
        if (AutoFps.lite()) return; // при низком FPS частицы мира не рисуем
        ambient(client, c);
    }

    /** Яркость через ночное зрение только на клиенте. Настоящий эффект от зелья не трогаем. */
    private static void brightness(MinecraftClient client, boolean on) {
        if (on) {
            if (ownNightVision || !client.player.hasStatusEffect(StatusEffects.NIGHT_VISION)) {
                client.player.addStatusEffect(new StatusEffectInstance(
                        StatusEffects.NIGHT_VISION, StatusEffectInstance.INFINITE, 0, false, false, false));
                ownNightVision = true;
            }
        } else if (ownNightVision) {
            client.player.removeStatusEffect(StatusEffects.NIGHT_VISION);
            ownNightVision = false;
        }
    }

    private static void ambient(MinecraftClient client, Config c) {
        for (int i = 0; i < 12; i++) {
            double x = client.player.getX() + (RANDOM.nextDouble() - 0.5) * 20;
            double y = client.player.getY() + RANDOM.nextDouble() * 8 - 2;
            double z = client.player.getZ() + (RANDOM.nextDouble() - 0.5) * 20;
            BlockPos pos = BlockPos.ofFloored(x, y, z);
            if (!client.world.getBlockState(pos).isAir()) continue;
            boolean sky = client.world.isSkyVisible(pos);
            long time = client.world.getTimeOfDay() % 24000;
            if (c.fireflies && i < 2 && sky && time > 13000 && time < 23000) {
                particle(client, ParticleTypes.GLOW, x, y, z, 0);
            }
            if (c.caveDust && i < 4 && !sky && y < 55) {
                particle(client, ParticleTypes.WHITE_ASH, x, y, z, -0.005);
            }
            // листья падают только из-под настоящей листвы
            if (c.fallingLeaves && client.world.getBlockState(pos.up()).isIn(BlockTags.LEAVES)) {
                particle(client, ParticleTypes.WHITE_ASH, x, y, z, 0);
            }
        }
        if (c.waterSplashes && client.player.isTouchingWater()
                && client.player.getVelocity().horizontalLengthSquared() > 0.002) {
            for (int i = 0; i < 4; i++) {
                particle(client, ParticleTypes.SPLASH,
                        client.player.getX() + RANDOM.nextDouble() - 0.5, client.player.getY() + 0.5,
                        client.player.getZ() + RANDOM.nextDouble() - 0.5, 0.1);
            }
        }
    }

    private static void particle(MinecraftClient client, ParticleEffect type, double x, double y, double z, double speedY) {
        client.particleManager.addParticle(type, x, y, z, 0, speedY, 0);
    }
}
