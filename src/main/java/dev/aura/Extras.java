package dev.aura;

import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.decoration.EndCrystalEntity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.particle.ParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.util.Rarity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.random.Random;

/** Эффекты мира, яркость и сонар. Всё видно только у себя. */
public final class Extras {
    private static final Random RANDOM = Random.create();
    private static boolean ownNightVision;
    private static int age;
    private static int sonarStep = -1;
    private static int jumpRingStep = -1;
    private static boolean wasOnGround;
    private static double sonarX;
    private static double sonarY;
    private static double sonarZ;

    public static void sonar(MinecraftClient client) {
        if (client.player == null) return;
        Fx3D.sonar(client.player.getX(), client.player.getY() + 0.2, client.player.getZ());
        sonarStep = -1;
        sonarX = client.player.getX();
        sonarY = client.player.getY() + 0.2;
        sonarZ = client.player.getZ();
    }

    public static void tick(MinecraftClient client) {
        if (client.world == null || client.player == null) {
            ownNightVision = false;
            sonarStep = -1;
            jumpRingStep = -1;
            wasOnGround = false;
            return;
        }
        if (client.isPaused()) return;
        Config c = AuraClient.config;
        age++;
        brightness(client, c.fullBright);
        sonarWave(client);
        jumpRing(client, c);
        ambient(client, c);
    }


    /** Кольцо частиц появляется при отрыве игрока от земли и плавно расширяется. */
    private static void jumpRing(MinecraftClient client, Config config) {
        boolean onGround = client.player.isOnGround();
        if (!config.jumpRing) {
            jumpRingStep = -1;
            wasOnGround = onGround;
            return;
        }
        if (wasOnGround && !onGround) jumpRingStep = 0;
        wasOnGround = onGround;
        if (jumpRingStep < 0) return;

        ParticleEffect particle = switch (Math.floorMod(config.jumpRingColor, 3)) {
            case 1 -> ParticleTypes.END_ROD;
            case 2 -> ParticleTypes.ELECTRIC_SPARK;
            default -> ParticleTypes.WITCH;
        };
        double radius = 0.55 + jumpRingStep * 0.16;
        double y = client.player.getY() + 0.08 + jumpRingStep * 0.015;
        for (int i = 0; i < 24; i++) {
            double angle = (Math.PI * 2.0 * i) / 24.0;
            particle(client, particle,
                    client.player.getX() + Math.cos(angle) * radius,
                    y,
                    client.player.getZ() + Math.sin(angle) * radius,
                    0.015);
        }
        if (++jumpRingStep > 9) jumpRingStep = -1;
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

    private static void sonarWave(MinecraftClient client) {
        if (sonarStep < 0) return;
        double radius = 1 + sonarStep * 0.8;
        for (int i = 0; i < 48; i++) {
            double a = i * Math.PI / 24;
            particle(client, ParticleTypes.END_ROD,
                    sonarX + Math.cos(a) * radius, sonarY, sonarZ + Math.sin(a) * radius, 0);
        }
        if (++sonarStep > 15) sonarStep = -1;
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
                particle(client, ParticleTypes.FIREFLY, x, y, z, 0);
            }
            if (c.caveDust && i < 4 && !sky && y < 55) {
                particle(client, ParticleTypes.WHITE_ASH, x, y, z, -0.005);
            }
            // листья падают только из-под настоящей листвы
            if (c.fallingLeaves && client.world.getBlockState(pos.up()).isIn(BlockTags.LEAVES)) {
                particle(client, ParticleTypes.PALE_OAK_LEAVES, x, y, z, 0);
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

    /** Луч редкости над предметами и свечение вокруг кристаллов Энда. */
    private static void entities(MinecraftClient client, Config c) {
        if (!c.rarityBeam && !c.crystalEffects) return;
        for (Entity entity : client.world.getEntities()) {
            if (entity.squaredDistanceTo(client.player) > 32 * 32) continue;
            if (c.rarityBeam && entity instanceof ItemEntity item && item.getStack().getRarity() != Rarity.COMMON) {
                for (int i = 1; i <= 8; i++) {
                    particle(client, ParticleTypes.END_ROD, item.getX(), item.getY() + i * 0.35, item.getZ(), 0);
                }
            }
            if (c.crystalEffects && entity instanceof EndCrystalEntity) {
                for (int i = 0; i < 6; i++) {
                    double a = age * 0.1 + i * Math.PI / 3;
                    particle(client, ParticleTypes.WITCH, entity.getX() + Math.cos(a) * 1.4,
                            entity.getY() + 1, entity.getZ() + Math.sin(a) * 1.4, 0);
                }
            }
        }
    }

    /** Вертикальные линии в углах текущего чанка. */
    private static void borders(MinecraftClient client) {
        int baseX = client.player.getBlockX() & ~15;
        int baseZ = client.player.getBlockZ() & ~15;
        for (int dx = 0; dx <= 16; dx += 4) {
            for (int dz = 0; dz <= 16; dz += 4) {
                if (dx != 0 && dx != 16 && dz != 0 && dz != 16) continue;
                for (int dy = -4; dy <= 8; dy++) {
                    particle(client, ParticleTypes.ELECTRIC_SPARK,
                            baseX + dx, client.player.getY() + dy, baseZ + dz, 0);
                }
            }
        }
    }

    private static void particle(MinecraftClient client, ParticleEffect type,
                                 double x, double y, double z, double speedY) {
        client.particleManager.addParticle(type, x, y, z, 0, speedY, 0);
    }
}
