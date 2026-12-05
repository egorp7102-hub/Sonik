package dev.aura;

import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.LivingEntity;
import net.minecraft.particle.DustParticleEffect;
import net.minecraft.particle.ParticleEffect;
import net.minecraft.particle.ParticleTypes;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/** Спираль или квадратик на том, кого ударили, и душа при убийстве. Игроки и мобы. */
public final class CombatFx {
    private static final int[] COLORS = {0xFFFFFF, 0x9B4DFF, 0xFF3040, 0xFFC928};
    private static final Map<LivingEntity, Integer> RECENT = new HashMap<>();
    private static final List<Soul> SOULS = new ArrayList<>();
    private static LivingEntity target;
    private static int targetTicks;
    private static int age;

    private static final class Soul {
        final double x, y, z, height;
        int ticks;

        Soul(LivingEntity entity) {
            x = entity.getX();
            y = entity.getY();
            z = entity.getZ();
            height = Math.max(0.6, entity.getHeight());
        }
    }

    public static void hit(LivingEntity entity) {
        if (!entity.isAlive()) return;
        target = entity;
        targetTicks = 60;
        RECENT.put(entity, 100);
    }

    public static void tick(MinecraftClient client) {
        if (client.world == null || client.player == null) {
            RECENT.clear();
            SOULS.clear();
            target = null;
            return;
        }
        if (client.isPaused()) return;
        age++;
        Config c = AuraClient.config;

        Iterator<Map.Entry<LivingEntity, Integer>> recent = RECENT.entrySet().iterator();
        while (recent.hasNext()) {
            Map.Entry<LivingEntity, Integer> entry = recent.next();
            LivingEntity entity = entry.getKey();
            if (entity.isDead()) {
                if (c.killSoul) SOULS.add(new Soul(entity));
                recent.remove();
            } else if (entity.isRemoved() || entry.getValue() <= 1) {
                recent.remove();
            } else {
                entry.setValue(entry.getValue() - 1);
            }
        }

        if (target != null && (--targetTicks <= 0 || !target.isAlive() || target.isRemoved())) target = null;
        if (target != null && c.targetFx != 0 && client.player.canSee(target)) {
            ParticleEffect dust = new DustParticleEffect(COLORS[Math.floorMod(c.markerColor, COLORS.length)], 0.7f);
            if (c.targetFx == 1) spiral(client, target, dust);
            else if (age % 3 == 0) square(client, target, dust);
        }

        Iterator<Soul> souls = SOULS.iterator();
        while (souls.hasNext()) {
            Soul soul = souls.next();
            if (soul.ticks % 2 == 0) draw(client, soul);
            if (++soul.ticks > 44) souls.remove();
        }
    }

    private static void spiral(MinecraftClient client, LivingEntity entity, ParticleEffect dust) {
        double radius = entity.getWidth() * 0.8 + 0.25;
        double height = entity.getHeight();
        for (int strand = 0; strand < 2; strand++) {
            for (int i = 0; i < 3; i++) {
                double step = age + i / 3.0;
                double a = step * 0.55 + strand * Math.PI;
                double up = (step % 24) / 24.0 * height;
                add(client, dust, entity.getX() + Math.cos(a) * radius, entity.getY() + up,
                        entity.getZ() + Math.sin(a) * radius);
            }
        }
    }

    /** Вращающийся квадрат вокруг пояса цели. */
    private static void square(MinecraftClient client, LivingEntity entity, ParticleEffect dust) {
        double half = entity.getWidth() * 0.8 + 0.25;
        double turn = age * 0.12;
        double y = entity.getY() + entity.getHeight() * 0.5;
        for (int side = 0; side < 4; side++) {
            double a = turn + side * Math.PI / 2;
            for (int i = 0; i < 6; i++) {
                double t = -1 + i / 3.0;
                double x = Math.cos(a) * half - Math.sin(a) * half * t;
                double z = Math.sin(a) * half + Math.cos(a) * half * t;
                add(client, dust, entity.getX() + x, y, entity.getZ() + z);
            }
        }
    }

    /** Силуэт: голова, тело и руки, который поднимается вверх. */
    private static void draw(MinecraftClient client, Soul soul) {
        double lift = soul.ticks * 0.07;
        double base = soul.y + lift;
        double h = soul.height;
        double sway = Math.sin(soul.ticks * 0.3) * 0.15;
        double x = soul.x + sway;
        for (int i = 0; i < 8; i++) {
            double a = i * Math.PI / 4 + soul.ticks * 0.1;
            add(client, ParticleTypes.SOUL_FIRE_FLAME, x + Math.cos(a) * 0.18, base + h * 0.88, soul.z + Math.sin(a) * 0.18);
        }
        for (int i = 1; i <= 5; i++) {
            add(client, ParticleTypes.SOUL_FIRE_FLAME, x, base + h * 0.13 * i, soul.z);
        }
        for (int i = 1; i <= 3; i++) {
            add(client, ParticleTypes.SOUL_FIRE_FLAME, x + i * 0.14, base + h * 0.6 + i * 0.05, soul.z);
            add(client, ParticleTypes.SOUL_FIRE_FLAME, x - i * 0.14, base + h * 0.6 + i * 0.05, soul.z);
        }
        add(client, ParticleTypes.SOUL, soul.x, base, soul.z);
    }

    private static void add(MinecraftClient client, ParticleEffect type, double x, double y, double z) {
        client.particleManager.addParticle(type, x, y, z, 0, 0, 0);
    }
}
