package dev.aura;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.DrawStyle;
import net.minecraft.entity.Entity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.decoration.EndCrystalEntity;
import net.minecraft.entity.mob.AbstractSkeletonEntity;
import net.minecraft.entity.mob.EndermanEntity;
import net.minecraft.entity.mob.ZombieEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.registry.tag.ItemTags;
import net.minecraft.registry.Registries;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Rarity;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.debug.gizmo.GizmoDrawing;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Random;

/**
 * Объёмные эффекты прямо в мире: анимации ударов, тело при смерти, цель, сонар, косметика, снег, лучи.
 * Всё рисуется кубами, кольцами и линиями с проверкой глубины, поэтому сквозь стены ничего не видно.
 */
public final class Fx3D {
    public static final String[] HIT_NAMES = {"нет", "кольцо", "осколки", "разрез", "звезда", "спираль", "сердечки", "молния"};
    private static final int[] HIT_MS = {0, 700, 800, 450, 600, 900, 1200, 400};
    private static final int[] COLORS = {0xFFFFFF, 0x9B4DFF, 0xFF3040, 0xFFC928};
    private static final int DEATH_MS = 1900;
    private static final int STORY_MS = 3000;

    private static long flashAt;
    private static final List<Hit> HITS = new ArrayList<>();
    private static final List<Death> DEATHS = new ArrayList<>();
    private static final List<Wave> WAVES = new ArrayList<>();
    private static final ArrayDeque<double[]> TRAIL = new ArrayDeque<>();

    private static final class Hit {
        final LivingEntity entity;
        final int type;
        final long start = System.currentTimeMillis();
        final long seed = System.nanoTime();
        final double w;
        final double h;
        final double ax;
        final double az;
        double x;
        double y;
        double z;

        Hit(LivingEntity entity, int type, double ax, double az) {
            this.entity = entity;
            this.type = type;
            this.w = Math.max(0.3, entity.getWidth());
            this.h = Math.max(0.5, entity.getHeight());
            this.ax = ax;
            this.az = az;
            this.x = entity.getX();
            this.y = entity.getY();
            this.z = entity.getZ();
        }
    }

    private static final class Part {
        final float x1, y1, z1, x2, y2, z2;
        final int color;
        final float ex, ey, ez;

        Part(float x1, float y1, float z1, float x2, float y2, float z2, int color, float cx, float cy, float cz) {
            this.x1 = x1;
            this.y1 = y1;
            this.z1 = z1;
            this.x2 = x2;
            this.y2 = y2;
            this.z2 = z2;
            this.color = color;
            float dx = (x1 + x2) / 2f - cx;
            float dy = (y1 + y2) / 2f - cy;
            float dz = (z1 + z2) / 2f - cz;
            float len = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
            if (len < 0.001f) {
                len = 1f;
                dy = 1f;
            }
            ex = dx / len;
            ey = dy / len + 0.35f;
            ez = dz / len;
        }
    }

    private static final class Death {
        final double x;
        final double y;
        final double z;
        final float yaw;
        final double w;
        final double h;
        final long start = System.currentTimeMillis();
        final int mode = AuraClient.config.killFx;
        boolean sounded;
        int peeps = -1;
        final List<Part> parts = new ArrayList<>();

        Death(LivingEntity e) {
            x = e.getX();
            y = e.getY();
            z = e.getZ();
            yaw = e.bodyYaw;
            w = Math.max(0.3, e.getWidth());
            h = Math.max(0.5, e.getHeight());
            build(e);
        }

        private void build(LivingEntity e) {
            String name = Registries.ENTITY_TYPE.getId(e.getType()).getPath();
            boolean humanoid = e instanceof PlayerEntity || e instanceof ZombieEntity
                    || e instanceof AbstractSkeletonEntity || e instanceof EndermanEntity
                    || name.contains("villager") || name.contains("pillager") || name.contains("vindicator")
                    || name.contains("evoker") || name.contains("witch") || name.contains("piglin")
                    || name.contains("illusioner") || name.contains("creeper") || name.contains("golem");
            int[] pal = palette(e, name);
            if (humanoid) {
                float f = (float) (h * 16 / 32);
                float fx = Math.min(f, (float) (w * 16 / 10));
                // pal: кожа, волосы/верх, рубашка, штаны, обувь
                part(-4, 24, -4, 4, 32, 4, pal[0], fx, f);
                part(-4, 29.5f, -4, 4, 32, 4, pal[1], fx, f);
                part(-4, 24, 3, 4, 32, 4, pal[1], fx, f);
                part(-4, 12, -2, 4, 24, 2, pal[2], fx, f);
                for (int side = -1; side <= 1; side += 2) {
                    float a = side > 0 ? 4 : -8;
                    float b = side > 0 ? 8 : -4;
                    part(a, 18, -2, b, 24, 2, pal[2], fx, f);
                    part(a, 12, -2, b, 18, 2, pal[0], fx, f);
                    float la = side > 0 ? 0 : -4;
                    float lb = side > 0 ? 4 : 0;
                    part(la, 2.5f, -2, lb, 12, 2, pal[3], fx, f);
                    part(la, 0, -2, lb, 2.5f, 2, pal[4], fx, f);
                }
            } else {
                float k = 16f;
                float cw = (float) w;
                float ch = (float) h;
                part(-0.34f * cw * k, 0.36f * ch * k, -0.6f * cw * k, 0.34f * cw * k, 0.72f * ch * k, 0.55f * cw * k, pal[2], 1, 1);
                part(-0.26f * cw * k, 0.55f * ch * k, 0.5f * cw * k, 0.26f * cw * k, 0.98f * ch * k, 1.0f * cw * k, pal[0], 1, 1);
                part(-0.12f * cw * k, 0.55f * ch * k, 1.0f * cw * k, 0.12f * cw * k, 0.7f * ch * k, 1.15f * cw * k, pal[1], 1, 1);
                part(-0.05f * cw * k, 0.55f * ch * k, -0.85f * cw * k, 0.05f * cw * k, 0.66f * ch * k, -0.6f * cw * k, pal[1], 1, 1);
                for (int sx = -1; sx <= 1; sx += 2) {
                    for (int sz = -1; sz <= 1; sz += 2) {
                        float cx = sx * 0.22f * cw * k;
                        float cz = sz * 0.4f * cw * k;
                        float half = 0.085f * cw * k;
                        part(cx - half, 0, cz - half, cx + half, 0.38f * ch * k, cz + half, pal[3], 1, 1);
                    }
                }
            }
        }

        private void part(float x1, float y1, float z1, float x2, float y2, float z2, int color, float fx, float fy) {
            float cy = (float) (h * 16 / 2);
            parts.add(new Part(x1 * fx, y1 * fy, z1 * fx, x2 * fx, y2 * fy, z2 * fx, color, 0, cy, 0));
        }
    }

    /** Кольцо или сфера, которые расширяются от точки. */
    private static final class Wave {
        final double x, y, z;
        final long start = System.currentTimeMillis();
        final int ms;
        final float r0, r1;
        final int rgb;
        final boolean sphere;

        Wave(double x, double y, double z, float r0, float r1, int ms, int rgb, boolean sphere) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.r0 = r0;
            this.r1 = r1;
            this.ms = ms;
            this.rgb = rgb;
            this.sphere = sphere;
        }
    }

    // ---------- запуск эффектов ----------

    public static void hit(LivingEntity entity) {
        flashAt = System.currentTimeMillis();
        int type = AuraClient.config.hitAnim;
        MinecraftClient client = MinecraftClient.getInstance();
        if (type <= 0 || type >= HIT_MS.length || client.player == null) return;
        HITS.add(new Hit(entity, type, client.player.getX(), client.player.getZ()));
        if (HITS.size() > 10) HITS.remove(0);
    }

    public static void death(LivingEntity entity) {
        DEATHS.add(new Death(entity));
        if (DEATHS.size() > 8) DEATHS.remove(0);
        WAVES.add(new Wave(entity.getX(), entity.getY() + 0.05, entity.getZ(), 0.3f, 2.4f, 1200, 0xAEE8FF, false));
    }

    public static void sonar(double x, double y, double z) {
        WAVES.add(new Wave(x, y, z, 0.5f, 16f, 1500, 0x9BE8FF, true));
        WAVES.add(new Wave(x, y, z, 0.2f, 12f, 1200, 0xFFFFFF, false));
    }

    public static void pulse(double x, double y, double z, float r0, float r1, int ms, int rgb) {
        WAVES.add(new Wave(x, y, z, r0, r1, ms, rgb, false));
    }

    // ---------- цифры урона, след от меча, вход в мир ----------

    private record Number3D(double x, double y, double z, int value, long start) {}

    private static final List<Number3D> NUMBERS = new ArrayList<>();
    private static final int NUMBER_MS = 900;
    /** Цифры 3x5: каждая строка это три бита. */
    private static final int[][] DIGITS = {
            {7, 5, 5, 5, 7}, {2, 6, 2, 2, 7}, {7, 1, 7, 4, 7}, {7, 1, 7, 1, 7}, {5, 5, 7, 1, 1},
            {7, 4, 7, 1, 7}, {7, 4, 7, 5, 7}, {7, 1, 1, 2, 2}, {7, 5, 7, 5, 7}, {7, 5, 7, 1, 7}};
    private static final int[] TRAIL_COLORS = {0x9B4DFF, 0xFFFFFF, 0xFF3040, 0x40D0FF, 0xFFC928};
    private static boolean inWorld;
    private static long joinedAt;

    static void damage(LivingEntity entity, float amount) {
        if (NUMBERS.size() >= 20) NUMBERS.remove(0);
        double side = (Math.random() - 0.5) * entity.getWidth();
        NUMBERS.add(new Number3D(entity.getX() + side, entity.getY() + entity.getHeight() + 0.2, entity.getZ() - side,
                Math.max(1, Math.round(amount)), System.currentTimeMillis()));
    }

    private static void drawNumbers(MinecraftClient client, long now) {
        NUMBERS.removeIf(n -> now - n.start() >= NUMBER_MS);
        for (Number3D n : NUMBERS) {
            float t = (now - n.start()) / (float) NUMBER_MS;
            float face = (float) Math.toDegrees(Math.atan2(-(client.player.getX() - n.x()), client.player.getZ() - n.z()));
            Draw3D d = new Draw3D(n.x(), n.y() + t * 0.8, n.z(), face).alpha(t < 0.6f ? 1f : (1f - t) / 0.4f);
            String text = String.valueOf(n.value());
            int color = n.value() >= 8 ? 0xFFFF4040 : 0xFFFFE860;
            float size = 1.1f;
            float left = -(text.length() * 4 - 1) * size / 2f;
            for (int i = 0; i < text.length(); i++) {
                int[] rows = DIGITS[text.charAt(i) - '0'];
                for (int row = 0; row < 5; row++) {
                    for (int col = 0; col < 3; col++) {
                        if ((rows[row] & (4 >> col)) == 0) continue;
                        float x = left + (i * 4 + col) * size;
                        float y = (4 - row) * size;
                        d.cube(x, y, -0.3f, x + size, y + size, 0.3f, color);
                    }
                }
            }
        }
    }

    private static void drawTrail(MinecraftClient client, Config c, float tp) {
        if (c.swordTrail <= 0) return;
        float swing = client.player.getHandSwingProgress(tp);
        if (swing <= 0f) return;
        if (!client.player.getMainHandStack().isIn(ItemTags.SWORDS) && !client.player.getMainHandStack().isIn(ItemTags.AXES)) return;
        int rgb = c.rainbow ? Fun.rainbow(0f) & 0xFFFFFF : TRAIL_COLORS[Math.floorMod(c.swordTrail - 1, TRAIL_COLORS.length)];
        boolean first = client.options.getPerspective().isFirstPerson();
        Vec3d eye = client.player.getCameraPosVec(tp);
        double yaw = Math.toRadians(client.player.getYaw(tp));
        double pitch = first ? Math.toRadians(client.player.getPitch(tp)) : 0;
        // оси взгляда: вперёд, вправо и вверх
        Vec3d forward = new Vec3d(-Math.sin(yaw) * Math.cos(pitch), -Math.sin(pitch), Math.cos(yaw) * Math.cos(pitch));
        Vec3d right = new Vec3d(-Math.cos(yaw), 0, -Math.sin(yaw));
        Vec3d up = right.crossProduct(forward);
        Draw3D d = new Draw3D(0, 0, 0, 0);
        float head = Math.min(1f, swing * 1.6f);
        int parts = 14;
        for (int i = 0; i < parts; i++) {
            float a = head - 0.55f * (i + 1) / parts;
            float b = head - 0.55f * i / parts;
            if (a < 0f) break;
            float alpha = (1f - i / (float) parts) * (swing > 0.7f ? (1f - swing) / 0.3f : 1f) * 0.75f;
            int color = Draw3D.argb(rgb, alpha);
            d.face(arc(eye, forward, right, up, a, 1.15), arc(eye, forward, right, up, a, 1.55),
                    arc(eye, forward, right, up, b, 1.55), arc(eye, forward, right, up, b, 1.15), color, 1f);
        }
    }

    /** Точка дуги взмаха: справа сверху налево вниз. */
    private static Vec3d arc(Vec3d eye, Vec3d forward, Vec3d right, Vec3d up, float progress, double radius) {
        double angle = Math.toRadians(65 - 125 * progress);
        return eye.add(forward.multiply(Math.cos(angle) * radius))
                .add(right.multiply(Math.sin(angle) * radius))
                .add(up.multiply(-0.15 - 0.55 * progress));
    }

    private static void drawJoin(MinecraftClient client, Config c, long now) {
        if (!inWorld) {
            // ждём, пока закроется экран загрузки
            if (client.currentScreen != null) return;
            inWorld = true;
            joinedAt = now;
        }
        float t = (now - joinedAt) / 2500f;
        if (!c.joinFx || t >= 1f) return;
        double x = client.player.getX();
        double y = client.player.getY();
        double z = client.player.getZ();
        Draw3D ring = new Draw3D(x, y + 0.05, z, 0).alpha(1f - t);
        for (int i = 0; i < 3; i++) {
            float wave = t * 1.6f - i * 0.25f;
            if (wave > 0f && wave < 1f) {
                float r = 0.5f + wave * 3f;
                ring.ring(r, r + 0.18f, 0f, 40, Draw3D.argb(i == 1 ? 0xD8B8FF : 0x9B4DFF, 1f - wave));
            }
        }
        for (int i = 0; i < 24; i++) {
            double a = i * Math.PI / 12 + t * 5.0;
            double up = (t * 2.2 + (i % 6) * 0.3) % 2.4;
            new Draw3D(x + Math.cos(a) * 1.1, y + up, z + Math.sin(a) * 1.1, i * 30f + t * 400f).alpha(1f - t)
                    .cube(-0.7f, -0.7f, -0.7f, 0.7f, 0.7f, 0.7f, i % 2 == 0 ? 0xFF9B4DFF : 0xFFE6D0FF);
        }
    }

    // ---------- каждый кадр ----------

    public static void world(MinecraftClient client, float tp) {
        if (client.world == null || client.player == null) {
            HITS.clear();
            DEATHS.clear();
            WAVES.clear();
            TRAIL.clear();
            Pets.reset();
            Graffiti.reset();
            NUMBERS.clear();
            inWorld = false;
            return;
        }
        Config c = AuraClient.config;
        long now = System.currentTimeMillis();
        int rgb = COLORS[Math.floorMod(c.markerColor, COLORS.length)];
        try {
            Graffiti.draw(client);
        } catch (Throwable ignored) {
            // граффити не должны ломать эффекты убийства
        }
        drawJoin(client, c, now);
        drawTrail(client, c, tp);
        drawNumbers(client, now);
        try {
            Fun.world(client, now);
            Social.world(client, tp, now);
        } catch (Throwable ignored) {
            // украшения не должны ломать остальные эффекты
        }

        Iterator<Hit> hits = HITS.iterator();
        while (hits.hasNext()) {
            Hit hit = hits.next();
            if (now - hit.start >= HIT_MS[hit.type]) hits.remove();
            else drawHit(hit, now, tp, rgb);
        }
        Iterator<Death> deaths = DEATHS.iterator();
        while (deaths.hasNext()) {
            Death death = deaths.next();
            if (now - death.start >= (death.mode >= 6 ? STORY_MS : DEATH_MS)) deaths.remove();
            else drawDeath(death, now);
        }
        Iterator<Wave> waves = WAVES.iterator();
        while (waves.hasNext()) {
            Wave wave = waves.next();
            if (now - wave.start >= wave.ms) waves.remove();
            else drawWave(wave, now);
        }

        LivingEntity target = CombatFx.target();
        if (target != null && c.targetFx != 0 && client.player.canSee(target)) {
            float flash = c.targetFlash ? Math.max(0f, 1f - (now - flashAt) / 280f) : 0f;
            int shown = Draw3D.mix(0xFF000000 | rgb, 0xFFFFFFFF, flash) & 0xFFFFFF;
            double spd = 0.4 + c.targetSpeed * 0.25;
            switch (c.targetFx) {
                case 1 -> targetSpiral(target, tp, now, shown, spd);
                case 2 -> targetSquare(target, tp, now, shown, spd, flash);
                case 3 -> targetDiamonds(target, tp, now, shown, spd, flash);
                case 4 -> targetGhosts(target, tp, now, shown, spd, flash);
                case 6 -> targetSkull(client, target, tp, now, spd, flash);
                case 7 -> targetAtom(target, tp, now, shown, spd);
                case 8 -> targetFlatCubes(target, tp, now, rgb, spd, flash);
                case 9 -> targetFlatSkulls(target, tp, now, rgb, spd, flash);
                default -> targetRing(target, tp, now, shown, spd, flash);
            }
        }
        playerCosmetics(client, c, tp, now);
        scene(client, c, tp, now);
        Pets.draw(client, tp, now);
        Marks.world(client, now);
    }

    private static float clamp(float v) {
        return Math.max(0f, Math.min(1f, v));
    }

    private static void line(double x1, double y1, double z1, double x2, double y2, double z2, int color, float width) {
        if ((color >>> 24) == 0) return;
        GizmoDrawing.line(new Vec3d(x1, y1, z1), new Vec3d(x2, y2, z2), color, width);
    }

    // ---------- анимации удара ----------

    private static void drawHit(Hit h, long now, float tp, int rgb) {
        float t = (now - h.start) / (float) HIT_MS[h.type];
        if (h.entity.isAlive() && !h.entity.isRemoved()) {
            Vec3d p = h.entity.getLerpedPos(tp);
            h.x = p.x;
            h.y = p.y;
            h.z = p.z;
        }
        double dx = h.x - h.ax;
        double dz = h.z - h.az;
        double len = Math.sqrt(dx * dx + dz * dz);
        if (len < 0.001) {
            dx = 0;
            dz = 1;
            len = 1;
        }
        double nx = dx / len;
        double nz = dz / len;
        double rx = nz;
        double rz = -nx;
        double cx = h.x;
        double cy = h.y + h.h * 0.55;
        double cz = h.z;
        switch (h.type) {
            case 1 -> {
                for (int k = 0; k < 2; k++) {
                    float tk = clamp((t - k * 0.18f) / 0.82f);
                    if (tk <= 0f) continue;
                    float r = (float) (h.w * 0.5 + tk * (h.w * 1.6 + 0.5));
                    Draw3D d = new Draw3D(h.x, h.y + h.h * (0.12 + 0.3 * k), h.z, 0);
                    d.ring(r, r + 0.12f + 0.05f * k, 0f, 28, Draw3D.argb(rgb, (1f - tk) * 0.9f));
                }
            }
            case 2 -> {
                for (int i = 0; i < 14; i++) {
                    double ang = i * 2.399963;
                    double speed = 1.4 + (i % 4) * 0.45;
                    double dist = speed * t * 0.9;
                    double sx = cx + Math.cos(ang) * dist;
                    double sz = cz + Math.sin(ang) * dist;
                    double sy = cy + ((i % 3) * 0.6 + 0.5) * t - 1.6 * t * t;
                    float size = 1.4f + (i % 3) * 0.7f;
                    Draw3D d = new Draw3D(sx, sy, sz, (float) (t * 420 + i * 47)).alpha(1f - t * t);
                    d.cube(-size, -size, -size, size, size, size, i % 2 == 0 ? 0xFF000000 | rgb : 0xFFFFFFFF);
                }
            }
            case 3 -> {
                for (int s = 0; s < 2; s++) {
                    float ts = clamp((t - s * 0.2f) / 0.55f);
                    if (ts <= 0f) continue;
                    float side = s == 0 ? 1f : -1f;
                    float fade = 1f - Math.max(0f, (t - 0.45f) / 0.55f);
                    int steps = 10;
                    for (int i = 0; i < steps; i++) {
                        float f0 = i / (float) steps;
                        if (f0 >= ts) break;
                        float f1 = Math.min((i + 1) / (float) steps, ts);
                        double[] a = slash(cx, cy, cz, rx, rz, nx, nz, side, f0);
                        double[] b = slash(cx, cy, cz, rx, rz, nx, nz, side, f1);
                        line(a[0], a[1], a[2], b[0], b[1], b[2], Draw3D.argb(rgb, fade), 11f);
                        line(a[0], a[1], a[2], b[0], b[1], b[2], Draw3D.argb(0xFFFFFF, fade), 5f);
                    }
                }
            }
            case 4 -> {
                float grow = 1f - (1f - t) * (1f - t);
                float a = 1f - t;
                for (int i = 0; i < 8; i++) {
                    double ang = i * Math.PI / 4 + t * 0.8;
                    double ux = Math.cos(ang);
                    double uy = Math.sin(ang);
                    double r0 = 0.25 * grow;
                    double r1 = (0.35 + 0.9 * grow) * (i % 2 == 0 ? 1 : 0.65);
                    line(cx + rx * ux * r0, cy + uy * r0, cz + rz * ux * r0,
                            cx + rx * ux * r1, cy + uy * r1, cz + rz * ux * r1, Draw3D.argb(rgb, a), 8f);
                    line(cx + rx * ux * r0, cy + uy * r0, cz + rz * ux * r0,
                            cx + rx * ux * r1, cy + uy * r1, cz + rz * ux * r1, Draw3D.argb(0xFFFFFF, a), 3f);
                }
                new Draw3D(cx, cy, cz, t * 360f).rotZ(t * 200f).alpha(a)
                        .cube(-2.2f, -2.2f, -2.2f, 2.2f, 2.2f, 2.2f, 0xFFFFFFFF);
            }
            case 5 -> {
                float a = 1f - t * t;
                for (int strand = 0; strand < 2; strand++) {
                    double[] prev = null;
                    for (int i = 0; i <= 40; i++) {
                        float f = i / 40f;
                        double ang = f * Math.PI * 4 + t * 9 + strand * Math.PI;
                        double r = h.w * 0.55 + 0.25 + 0.15 * Math.sin(f * 6);
                        double[] p = {h.x + Math.cos(ang) * r, h.y + f * h.h * 1.05 * Math.min(1.0, t * 2.2 + 0.15),
                                h.z + Math.sin(ang) * r};
                        if (prev != null) {
                            line(prev[0], prev[1], prev[2], p[0], p[1], p[2],
                                    Draw3D.argb(strand == 0 ? rgb : 0xFFFFFF, a * 0.9f), 5f);
                        }
                        prev = p;
                    }
                }
            }
            case 6 -> {
                for (int k = 0; k < 3; k++) {
                    float tk = clamp((t - k * 0.12f) / 0.76f);
                    if (tk <= 0f || tk >= 1f) continue;
                    double ox = (k - 1) * 0.45 + Math.sin(tk * 6 + k) * 0.1;
                    heart(cx + rx * ox, cy + 0.3 + tk * 1.1, cz + rz * ox, rx, rz, 0.075, 1f - tk * tk);
                }
            }
            default -> {
                boolean flick = (now / 55) % 2 == 0;
                float a = flick ? 1f : 0.55f;
                Random random = new Random(h.seed);
                for (int bolt = 0; bolt < 3; bolt++) {
                    double sx = cx + (random.nextDouble() - 0.5) * 0.8;
                    double sz = cz + (random.nextDouble() - 0.5) * 0.8;
                    double sy = h.y + h.h + 3.2;
                    double px = sx;
                    double py = sy;
                    double pz = sz;
                    for (int i = 1; i <= 8; i++) {
                        double f = i / 8.0;
                        double jitter = 0.55 * (1 - f * 0.6);
                        double qx = sx + (cx - sx) * f + (i == 8 ? 0 : (random.nextDouble() - 0.5) * jitter);
                        double qy = sy + (cy - sy) * f;
                        double qz = sz + (cz - sz) * f + (i == 8 ? 0 : (random.nextDouble() - 0.5) * jitter);
                        line(px, py, pz, qx, qy, qz, Draw3D.argb(rgb == 0xFFFFFF ? 0xFFE060 : rgb, a), 10f);
                        line(px, py, pz, qx, qy, qz, Draw3D.argb(0xFFFFFF, a), 4f);
                        px = qx;
                        py = qy;
                        pz = qz;
                    }
                }
                Draw3D ground = new Draw3D(h.x, h.y + 0.05, h.z, 0);
                ground.ring(0.3f, 0.5f + t, 0f, 20, Draw3D.argb(0xFFE060, (1f - t) * 0.8f));
            }
        }
    }

    private static double[] slash(double cx, double cy, double cz, double rx, double rz, double nx, double nz,
                                  float side, float f) {
        double u = (f - 0.5) * 2 * 1.0 * side;
        double v = (0.5 - f) * 2 * 0.95;
        double bulge = Math.sin(Math.PI * f) * 0.18;
        return new double[]{cx + rx * u + nx * bulge, cy + v, cz + rz * u + nz * bulge};
    }

    /** Сердечко из квадратиков, повёрнутое к тому, кто бил. */
    private static void heart(double cx, double cy, double cz, double rx, double rz, double cell, float alpha) {
        String[] pattern = {".X.X.", "XXXXX", "XXXXX", ".XXX.", "..X.."};
        DrawStyle style = DrawStyle.filled(Draw3D.argb(0xFF3050, alpha));
        for (int row = 0; row < pattern.length; row++) {
            for (int col = 0; col < 5; col++) {
                if (pattern[row].charAt(col) != 'X') continue;
                double u0 = (col - 2.5) * cell;
                double u1 = u0 + cell;
                double v1 = (2 - row) * cell + cell * 0.5;
                double v0 = v1 - cell;
                Vec3d a = new Vec3d(cx + rx * u0, cy + v0, cz + rz * u0);
                Vec3d b = new Vec3d(cx + rx * u1, cy + v0, cz + rz * u1);
                Vec3d c = new Vec3d(cx + rx * u1, cy + v1, cz + rz * u1);
                Vec3d d = new Vec3d(cx + rx * u0, cy + v1, cz + rz * u0);
                GizmoDrawing.quad(a, b, c, d, style);
                GizmoDrawing.quad(d, c, b, a, style);
            }
        }
    }

    // ---------- тело при смерти ----------

    private static void drawDeath(Death d, long now) {
        float t = (now - d.start) / (float) (d.mode >= 6 ? STORY_MS : DEATH_MS);
        if (d.mode >= 6) {
            drawStory(d, t);
            return;
        }
        if (d.mode > 0) {
            drawKill(d, t);
            return;
        }
        float spin = t * t * 540f;
        float alpha = t < 0.5f ? 0.9f : 0.9f * (1f - (t - 0.5f) / 0.5f);
        float split = Math.max(0f, (t - 0.3f) / 0.7f);
        float push = split * split * 22f;
        Draw3D body = new Draw3D(d.x, d.y + t * 1.1, d.z, d.yaw + spin).alpha(alpha);
        float tint = 0.3f + 0.45f * t;
        for (Part p : d.parts) {
            int color = Draw3D.mix(p.color | 0xFF000000, 0xFFAEE8FF, tint);
            body.cube(p.x1 + p.ex * push, p.y1 + p.ey * push, p.z1 + p.ez * push,
                    p.x2 + p.ex * push, p.y2 + p.ey * push, p.z2 + p.ez * push, color);
        }
        for (int i = 0; i < 8; i++) {
            double ang = i * Math.PI / 4 + t * 3;
            double up = ((t * 1.2 + i * 0.13) % 1.0) * d.h * 1.3;
            double r = d.w * 0.7;
            new Draw3D(d.x + Math.cos(ang) * r, d.y + up, d.z + Math.sin(ang) * r, 0).alpha(0.7f * (1f - t))
                    .cube(-1.1f, -1.1f, -1.1f, 1.1f, 1.1f, 1.1f, 0xFFFFFFFF);
        }
    }

    /** Режимы убийства: 1 чёрная дыра, 2 шарик, 3 заморозка, 4 вспышка частиц. */
    private static void drawKill(Death d, float t) {
        float fade = t < 0.7f ? 1f : 1f - (t - 0.7f) / 0.3f;
        if (d.mode == 1) {
            float r = 0.4f + 1.6f * Math.min(1f, t * 3f) * (t > 0.8f ? (1f - t) * 5f : 1f);
            Draw3D hole = new Draw3D(d.x, d.y + 0.03, d.z, 0).alpha(0.95f * fade);
            hole.ring(0f, r, 0f, 36, 0xFF07040F);
            hole.ring(r, r + 0.12f, 0.01f, 36, 0xFF8A5CFF);
            hole.ring(r * 0.6f, r * 0.6f + 0.05f, 0.02f, 36, 0xFFC9B2FF);
            float shrink = Math.max(0f, 1f - t * 1.5f);
            Draw3D body = new Draw3D(d.x, d.y, d.z, d.yaw + t * 900f).alpha(0.9f * shrink);
            for (Part p : d.parts) {
                body.cube(p.x1 * shrink, p.y1 * shrink, p.z1 * shrink, p.x2 * shrink, p.y2 * shrink, p.z2 * shrink,
                        Draw3D.mix(p.color | 0xFF000000, 0xFF2A1450, t));
            }
            for (int i = 0; i < 18; i++) {
                double ang = i * 0.35 + t * 9;
                double rr = r * (1.0 - ((t * 1.4 + i * 0.07) % 1.0));
                new Draw3D(d.x + Math.cos(ang) * rr, d.y + 0.1 + (i % 3) * 0.05, d.z + Math.sin(ang) * rr, 0).alpha(0.8f * fade)
                        .cube(-0.8f, -0.8f, -0.8f, 0.8f, 0.8f, 0.8f, 0xFFE0D4FF);
            }
        } else if (d.mode == 2) {
            double rise = t * t * 7.0 + t * 1.2;
            Draw3D b = new Draw3D(d.x, d.y + d.h + 0.4 + rise, d.z, 0).alpha(0.95f * fade);
            int col = 0xFFE8A050;
            b.cube(-5f, -6f, -5f, 5f, 6f, 5f, col);
            b.cube(-6f, -4f, -4f, 6f, 4f, 4f, col);
            b.cube(-4f, -4f, -6f, 4f, 4f, 6f, col);
            b.cube(-1.5f, -8f, -1.5f, 1.5f, -6f, 1.5f, 0xFFC27A30);
            Draw3D string = new Draw3D(d.x, d.y + 0.2, d.z, 0).alpha(0.8f * fade);
            string.cube(-0.2f, 0f, -0.2f, 0.2f, (float) ((d.h + 0.4 + rise) * 16 - 9), 0.2f, 0xFFEEEEEE);
            Draw3D body = new Draw3D(d.x, d.y + rise * 0.5, d.z, d.yaw).alpha(0.8f * fade);
            for (Part p : d.parts) body.cube(p.x1, p.y1, p.z1, p.x2, p.y2, p.z2, p.color | 0xFF000000);
        } else if (d.mode == 3) {
            float shatter = Math.max(0f, (t - 0.55f) / 0.45f);
            float push = shatter * shatter * 26f;
            Draw3D body = new Draw3D(d.x, d.y, d.z, d.yaw).alpha(0.85f * (shatter > 0 ? 1f - shatter : 1f));
            for (Part p : d.parts) {
                int color = Draw3D.mix(p.color | 0xFF000000, 0xFFBFE6FF, 0.7f);
                body.cube(p.x1 + p.ex * push, p.y1 + p.ey * push - shatter * shatter * 14f, p.z1 + p.ez * push,
                        p.x2 + p.ex * push, p.y2 + p.ey * push - shatter * shatter * 14f, p.z2 + p.ez * push, color);
            }
            if (shatter == 0f) {
                Draw3D ice = new Draw3D(d.x, d.y, d.z, d.yaw).alpha(0.45f);
                float hw = (float) (d.w * 8 + 2), hh = (float) (d.h * 16 + 2);
                ice.cube(-hw, -1f, -hw, hw, hh, hw, 0xFFCFEFFF);
            }
        } else if (d.mode == 5) {
            // Шахед: дрон подлетает с неба, врезается в место смерти, потом взрыв. Тело падает и гаснет.
            float fly = Math.min(1f, t / 0.55f);
            float ease = fly * fly;
            double sx = d.x + 7.0 * (1 - ease);
            double sy = d.y + d.h * 0.5 + 14.0 * (1 - ease);
            double sz = d.z + 7.0 * (1 - ease);
            if (t < 0.55f) {
                float yaw = (float) Math.toDegrees(Math.atan2(d.x - sx, d.z - sz));
                Draw3D drone = new Draw3D(sx, sy, sz, yaw).alpha(0.95f);
                drone.cube(-2f, -1f, -4f, 2f, 1f, 4f, 0xFF3A3F2E);
                drone.cube(-6f, 0f, -1f, 6f, 0.5f, 1f, 0xFFB8B8B8);
                drone.cube(-1f, 0.5f, 3.5f, 1f, 1.5f, 5f, 0xFFFF3030);
            } else {
                float b = (t - 0.55f) / 0.45f;
                float r = 0.3f + 2.2f * b;
                double tx = d.x;
                double ty = d.y + d.h * 0.5;
                double tz = d.z;
                Draw3D boom = new Draw3D(tx, ty, tz, 0).alpha(0.9f * (1f - b));
                boom.ring(r * 0.6f, r, 0f, 28, 0xFFFF9A2A);
                for (int i = 0; i < 20; i++) {
                    double ang = i * 0.314;
                    double dist = r * (0.6 + (i % 4) * 0.15);
                    new Draw3D(tx + Math.cos(ang) * dist, ty + (i % 3) * 0.1, tz + Math.sin(ang) * dist, 0)
                            .alpha(0.8f * (1f - b))
                            .cube(-1f, -1f, -1f, 1f, 1f, 1f, i % 2 == 0 ? 0xFFFFD27A : 0xFF555555);
                }
                Draw3D body = new Draw3D(d.x, d.y - b * 0.5, d.z, d.yaw).alpha(0.8f * (1f - b));
                for (Part p : d.parts) body.cube(p.x1, p.y1, p.z1, p.x2, p.y2, p.z2, p.color | 0xFF000000);
            }
        } else {
            for (int i = 0; i < 46; i++) {
                double ang = i * 2.399963;
                double sp = 0.6 + (i % 7) * 0.22;
                double dist = sp * Math.min(1f, t * 1.6f) * 1.6;
                double up = d.h * 0.5 + Math.sin(i * 1.7) * 0.4 + t * 0.8 - t * t * 2.2 * (0.5 + (i % 3) * 0.3);
                float s = 0.6f + (i % 4) * 0.3f;
                new Draw3D(d.x + Math.cos(ang) * dist, d.y + Math.max(0.02, up), d.z + Math.sin(ang) * dist, i * 37f + t * 400f)
                        .alpha(0.9f * fade).cube(-s, -s, -s, s, s, s, i % 2 == 0 ? 0xFFFFFFFF : 0xFFB5D2FF);
            }
        }
    }

    // ---------- сюжетные эффекты: рояль, чайка, пропеллер, монстр, на колени ----------

    private static final Sprite CHEKUSHKA = new Sprite("bottle");
    private static final Sprite CHICK = new Sprite("chick");

    /** Большой цыплёнок появляется, трескается и рассыпается на маленьких, которые прыгают и пищат. */
    private static void drawChick(Death d, float t, float face) {
        float fade = t < 0.88f ? 1f : Math.max(0f, 1f - (t - 0.88f) / 0.12f);
        if (t < 0.45f) {
            float grow = Math.min(1f, t / 0.12f);
            Draw3D big = new Draw3D(d.x, d.y, d.z, face);
            if (t > 0.28f) big.rotZ((float) Math.sin(t * 300f) * 7f);
            CHICK.draw(big, 30f * grow, 0f, 0f);
            return;
        }
        if (!d.sounded) {
            d.sounded = true;
            killSound(SoundEvents.BLOCK_ANVIL_LAND, 0.3f, 2f);
        }
        if (t < 0.62f) {
            float b = (t - 0.45f) / 0.17f;
            CHICK.draw(new Draw3D(d.x, d.y, d.z, face).alpha(1f - b), 30f, 0f, b);
        }
        float time = (t - 0.45f) * STORY_MS / 1000f;
        int peep = (int) (time / 0.18f);
        if (peep > d.peeps && t < 0.9f) {
            d.peeps = peep;
            killSound(SoundEvents.ENTITY_PARROT_AMBIENT, 0.45f, 1.8f + (peep % 3) * 0.1f);
        }
        for (int i = 0; i < 9; i++) {
            double angle = i * Math.PI * 2 / 9 + (i % 2) * 0.3;
            double far = Math.min(1f, time * 1.4f) * (0.5 + (i % 3) * 0.35) + time * 0.15;
            double hop = Math.abs(Math.sin(time * 9.0 + i * 1.3)) * 0.35;
            float turn = (float) Math.toDegrees(Math.atan2(-Math.cos(angle), Math.sin(angle)));
            Draw3D chick = new Draw3D(d.x + Math.cos(angle) * far, d.y + hop, d.z + Math.sin(angle) * far, turn).alpha(fade);
            chick.cube(-2.2f, 1.5f, -2.5f, 2.2f, 5f, 2f, 0xFFFFE04A);
            chick.cube(-1.7f, 4.5f, -0.5f, 1.7f, 7.8f, 2.8f, 0xFFFFEA70);
            chick.cube(-0.7f, 5.4f, 2.8f, 0.7f, 6.2f, 4f, 0xFFF28A1E);
            for (int s = -1; s <= 1; s += 2) {
                chick.cube(s * 1f - 0.35f, 6.3f, 2.8f, s * 1f + 0.35f, 7f, 3f, 0xFF101014);
                chick.cube(s * 2.2f - 0.4f, 2.5f, -1.8f, s * 2.2f + 0.4f, 4.2f, 1f, 0xFFF5C82E);
                chick.cube(s * 1f - 0.25f, 0f, -0.3f, s * 1f + 0.25f, 1.5f, 0.3f, 0xFFF28A1E);
            }
        }
    }

    private static void killSound(SoundEvent sound, float volume, float pitch) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player != null) client.player.playSound(sound, volume, pitch);
    }

    /** Тело убитого: сдвиг вверх в пикселях и сжатие по высоте и ширине. */
    private static void drawBody(Death d, Draw3D body, float lift, float squashY, float wide) {
        for (Part p : d.parts) {
            body.cube(p.x1 * wide, p.y1 * squashY + lift, p.z1 * wide, p.x2 * wide, p.y2 * squashY + lift, p.z2 * wide,
                    p.color | 0xFF000000);
        }
    }

    private static void drawStory(Death d, float t) {
        MinecraftClient client = MinecraftClient.getInstance();
        float face = d.yaw;
        if (client.player != null) {
            face = (float) Math.toDegrees(Math.atan2(-(client.player.getX() - d.x), client.player.getZ() - d.z));
        }
        float fade = t < 0.8f ? 1f : Math.max(0f, 1f - (t - 0.8f) / 0.2f);
        float top = (float) (d.h * 16);
        if (d.mode == 11) {
            drawChick(d, t, face);
        } else if (d.mode == 6) {
            float fall = Math.min(1f, t / 0.4f);
            boolean hit = fall >= 1f;
            if (hit && !d.sounded) {
                d.sounded = true;
                killSound(SoundEvents.BLOCK_ANVIL_LAND, 0.8f, 0.7f);
            }
            float y = hit ? 3f : top + 3f + (1f - fall * fall) * 90f;
            drawBody(d, new Draw3D(d.x, d.y, d.z, d.yaw).alpha(0.9f * fade), 0f, hit ? 0.1f : 1f, hit ? 1.4f : 1f);
            Draw3D piano = new Draw3D(d.x, d.y, d.z, face).alpha(fade);
            piano.cube(-13f, y, -9f, 13f, y + 11f, 7f, 0xFF17141C);
            piano.cube(-12f, y + 11f, -8f, 12f, y + 13f, 2f, 0xFF2A2432);
            piano.cube(-12f, y + 4f, 7f, 12f, y + 5.5f, 11f, 0xFFF4F1E8);
            for (int i = 0; i < 8; i++) {
                piano.cube(-10.5f + i * 2.8f, y + 5.5f, 7f, -9.3f + i * 2.8f, y + 6.3f, 9.5f, 0xFF101014);
            }
            if (hit) {
                float b = (t - 0.4f) / 0.6f;
                for (int i = 0; i < 18; i++) {
                    double a = i * 0.349;
                    double r = 0.6 + b * (1.0 + (i % 3) * 0.4);
                    double up = Math.sin(Math.min(1f, b * 1.5f) * Math.PI) * (0.4 + (i % 4) * 0.2);
                    new Draw3D(d.x + Math.cos(a) * r, d.y + 0.05 + up, d.z + Math.sin(a) * r, i * 40f + b * 500f)
                            .alpha(1f - b).cube(-0.7f, -0.3f, -2f, 0.7f, 0.3f, 2f, i % 3 == 0 ? 0xFF101014 : 0xFFF4F1E8);
                }
            }
        } else if (d.mode == 7) {
            float come = Math.min(1f, t / 0.35f);
            float away = Math.max(0f, (t - 0.45f) / 0.55f);
            if (t >= 0.35f && !d.sounded) {
                d.sounded = true;
                killSound(SoundEvents.ENTITY_PARROT_AMBIENT, 1f, 1.5f);
            }
            double side = (1f - come) * 6.0 - away * away * 9.0;
            double lift = (1f - come) * 4.0 + away * away * 6.0;
            double bx = d.x + side;
            double by = d.y + d.h + 0.35 + lift;
            float flap = (float) Math.sin(t * 60f) * 30f;
            Draw3D bird = new Draw3D(bx, by, d.z, -90f).alpha(fade);
            bird.cube(-4f, 0f, -7f, 4f, 6f, 6f, 0xFFF4F4F4);
            bird.cube(-3f, 4f, 5f, 3f, 10f, 10f, 0xFFF4F4F4);
            bird.cube(-1f, 5f, 10f, 1f, 7f, 14f, 0xFFF2A62A);
            bird.cube(-3.2f, 7.5f, 8f, -3f, 8.7f, 9.2f, 0xFF101014);
            bird.cube(3f, 7.5f, 8f, 3.2f, 8.7f, 9.2f, 0xFF101014);
            for (int s = -1; s <= 1; s += 2) {
                bird.push();
                bird.move(s * 4f, 4f, 0f);
                bird.rotZ(s * flap);
                bird.cube(Math.min(0f, s * 12f), -0.5f, -4f, Math.max(0f, s * 12f), 0.8f, 3f, 0xFFB9C2CC);
                bird.pop();
                bird.cube(s * 2f - 0.5f, -4f, -0.5f, s * 2f + 0.5f, 0f, 0.5f, 0xFFF2A62A);
            }
            Draw3D body = t < 0.4f ? new Draw3D(d.x, d.y, d.z, d.yaw)
                    : new Draw3D(bx, by - d.h - 0.2, d.z, d.yaw);
            drawBody(d, body.alpha(0.9f * fade), 0f, 1f, 1f);
        } else if (d.mode == 8) {
            float grow = Math.min(1f, t / 0.25f);
            float go = Math.max(0f, (t - 0.25f) / 0.75f);
            if (go > 0f && !d.sounded) {
                d.sounded = true;
                killSound(SoundEvents.ENTITY_BAT_TAKEOFF, 1f, 0.7f);
            }
            double x = d.x + Math.sin(go * 14f) * go * 0.7;
            double y = d.y + go * go * 9.0;
            drawBody(d, new Draw3D(x, y, d.z, d.yaw + go * 360f).alpha(0.9f * fade), 0f, 1f, 1f);
            Draw3D cap = new Draw3D(x, y, d.z, d.yaw + go * 360f).alpha(fade);
            cap.cube(-4.5f * grow, top, -4.5f * grow, 4.5f * grow, top + 2.5f * grow, 4.5f * grow, 0xFFE03A3A);
            cap.cube(-0.5f, top + 2.5f * grow, -0.5f, 0.5f, top + 5f * grow, 0.5f, 0xFF777777);
            cap.move(0f, top + 5f * grow, 0f);
            cap.rotY(t * 2600f);
            cap.cube(-8f * grow, 0f, -1f, 0f, 0.6f, 1f, 0xFFFFD028);
            cap.cube(0f, 0f, -1f, 8f * grow, 0.6f, 1f, 0xFF30A8FF);
        } else if (d.mode == 9) {
            float open = t < 0.25f ? t / 0.25f : t > 0.75f ? Math.max(0f, 1f - (t - 0.75f) / 0.1f) : 1f;
            float sink = Math.max(0f, Math.min(1f, (t - 0.25f) / 0.45f));
            if (t >= 0.75f && !d.sounded) {
                d.sounded = true;
                killSound(SoundEvents.ENTITY_PLAYER_BURP, 1f, 0.6f);
            }
            float r = (float) Math.max(0.8, d.w * 1.8) * open;
            Draw3D hole = new Draw3D(d.x, d.y + 0.03, d.z, 0).alpha(0.95f * fade);
            hole.ring(0f, r, 0f, 32, 0xFF12061F);
            hole.ring(r, r + 0.14f, 0.01f, 32, 0xFF9B4DFF);
            // чекушка вылезает из портала позади тела, а в конце прячется обратно
            float up = t < 0.4f ? Math.max(0f, (t - 0.1f) / 0.3f) : t > 0.8f ? Math.max(0f, 1f - (t - 0.8f) / 0.18f) : 1f;
            double rad = Math.toRadians(face);
            Draw3D bottle = new Draw3D(d.x + Math.sin(rad) * 0.45, d.y, d.z - Math.cos(rad) * 0.45, face);
            if (up > 0f) {
                bottle.rotZ((float) Math.sin(t * 40f) * 4f);
                CHEKUSHKA.draw(bottle, 48f, -48f * (1f - up), 0f);
            }
            float left = 1f - sink;
            if (left > 0.02f) {
                drawBody(d, new Draw3D(d.x, d.y, d.z, d.yaw + sink * 720f).alpha(0.9f * fade), 0f, left, 0.3f + 0.7f * left);
            }
        } else {
            float down = Math.min(1f, t / 0.3f);
            float gone = Math.max(0f, (t - 0.6f) / 0.4f);
            if (!d.sounded) {
                d.sounded = true;
                killSound(SoundEvents.BLOCK_BEACON_DEACTIVATE, 0.8f, 1.2f);
            }
            float legs = top * 0.375f;
            float drop = legs * 0.6f * down;
            Draw3D body = new Draw3D(d.x, d.y, d.z, face).alpha(0.9f * (1f - gone));
            for (Part p : d.parts) {
                int color = Draw3D.mix(p.color | 0xFF000000, 0xFFC9B2FF, gone);
                if (p.y2 <= legs + 0.5f) {
                    // ноги: бедро вниз, голень уходит назад и ложится на землю
                    body.cube(p.x1, p.y1 * (1f - 0.6f * down), p.z1 - legs * 0.6f * down, p.x2,
                            p.y2 * (1f - 0.6f * down), p.z2, color);
                } else {
                    float bow = p.y1 >= top * 0.7f ? 3f * down : 0f;
                    body.cube(p.x1, p.y1 - drop - bow * 0.5f, p.z1 + bow, p.x2, p.y2 - drop - bow * 0.5f, p.z2 + bow, color);
                }
            }
            for (int i = 0; i < 14 && gone > 0f; i++) {
                double a = i * 2.4;
                new Draw3D(d.x + Math.cos(a) * d.w * 0.6, d.y + (i % 5) * 0.2 + gone * 1.4, d.z + Math.sin(a) * d.w * 0.6, i * 30f)
                        .alpha(1f - gone).cube(-0.8f, -0.8f, -0.8f, 0.8f, 0.8f, 0.8f, 0xFFD9C8FF);
            }
        }
    }

    /** Цвета: кожа, волосы или нос, верх, ноги, обувь. */
    private static int[] palette(LivingEntity e, String name) {
        if (e instanceof PlayerEntity) return new int[]{0xD7A57F, 0x3B2A1E, 0x00A8A8, 0x3C3C9C, 0x555555};
        if (name.contains("zombie") || name.contains("husk") || name.contains("drowned")) {
            return new int[]{0x5E8C3E, 0x4A7030, 0x00A8A8, 0x3C3C9C, 0x4A4A4A};
        }
        if (name.contains("wither_skeleton")) return new int[]{0x2A2A2A, 0x1A1A1A, 0x2A2A2A, 0x2A2A2A, 0x1A1A1A};
        if (name.contains("skeleton") || name.contains("stray") || name.contains("bogged")) {
            return new int[]{0xD8D8D8, 0xC4C4C4, 0xCFCFCF, 0xC8C8C8, 0xA8A8A8};
        }
        if (name.contains("creeper")) return new int[]{0x58B84A, 0x3F9A36, 0x4FAE42, 0x3F9A36, 0x2F7A2A};
        if (name.contains("enderman")) return new int[]{0x16101C, 0x0E0A14, 0x16101C, 0x16101C, 0x0E0A14};
        if (name.contains("villager") || name.contains("witch")) {
            return new int[]{0xC59A7A, 0x4A3A2A, 0x7A5230, 0x6A4A2A, 0x3A2A1A};
        }
        if (name.contains("piglin")) return new int[]{0xE8A0A0, 0x8A5A3A, 0xB88A3A, 0x6A4A2A, 0x3A2A1A};
        if (name.contains("pillager") || name.contains("vindicator") || name.contains("evoker")) {
            return new int[]{0xA89080, 0x4A4A4A, 0x5A5A5A, 0x4A4A52, 0x2A2A2A};
        }
        if (name.contains("iron_golem")) return new int[]{0xBFC4C9, 0xA8AEB4, 0xBFC4C9, 0xA8AEB4, 0x8A8F94};
        if (name.contains("pig")) return new int[]{0xF0A5A5, 0xE08A8A, 0xF0A5A5, 0xE89595, 0xE89595};
        if (name.contains("cow") || name.contains("mooshroom")) return new int[]{0x4A3322, 0xE8E8E8, 0x4A3322, 0x3A2A1C, 0x3A2A1C};
        if (name.contains("sheep")) return new int[]{0xCFC8BC, 0xB8B0A4, 0xF0F0F0, 0xCFC8BC, 0xCFC8BC};
        if (name.contains("chicken")) return new int[]{0xF2F2F2, 0xE04A3A, 0xF2F2F2, 0xE8B83A, 0xE8B83A};
        if (name.contains("wolf")) return new int[]{0xD0D0D0, 0xB8B8B8, 0xCFCFCF, 0xBEBEBE, 0xBEBEBE};
        if (name.contains("spider")) return new int[]{0x3B3028, 0x7A1A1A, 0x2A221C, 0x3B3028, 0x3B3028};
        if (name.contains("horse") || name.contains("donkey") || name.contains("mule")) {
            return new int[]{0x8B5A2B, 0x3A2412, 0x8B5A2B, 0x7A4C22, 0x7A4C22};
        }
        int hash = name.hashCode();
        int r = 70 + (hash & 0x7F);
        int g = 70 + ((hash >> 7) & 0x7F);
        int b = 70 + ((hash >> 14) & 0x7F);
        int main = (r << 16) | (g << 8) | b;
        int dark = ((r * 3 / 4) << 16) | ((g * 3 / 4) << 8) | (b * 3 / 4);
        int light = (Math.min(255, r + 40) << 16) | (Math.min(255, g + 40) << 8) | Math.min(255, b + 40);
        return new int[]{main, light, main, dark, dark};
    }

    // ---------- волны, сонар ----------

    private static void drawWave(Wave w, long now) {
        float t = (now - w.start) / (float) w.ms;
        float r = w.r0 + (w.r1 - w.r0) * (float) Math.pow(t, 0.8);
        float a = (1f - t) * 0.85f;
        Draw3D d = new Draw3D(w.x, w.y, w.z, 0);
        if (!w.sphere) {
            d.ring(r, r + 0.1f + t * 0.25f, 0f, 40, Draw3D.argb(w.rgb, a));
            d.ring(r * 0.78f, r * 0.78f + 0.06f, 0.02f, 40, Draw3D.argb(w.rgb, a * 0.6f));
            return;
        }
        int color = Draw3D.argb(w.rgb, a);
        for (int lat = -2; lat <= 2; lat++) {
            double y = lat * r * 0.3;
            double rr = Math.sqrt(Math.max(0.0, r * r - y * y));
            circle(d, 0, y, 0, rr, 0, color);
        }
        circle(d, 0, 0, 0, r, 1, color);
        circle(d, 0, 0, 0, r, 2, color);
    }

    /** Окружность линиями: axis 0 горизонтальная, 1 вдоль x, 2 вдоль z. */
    private static void circle(Draw3D d, double cx, double cy, double cz, double r, int axis, int color) {
        int n = 32;
        double px = 0;
        double py = 0;
        double pz = 0;
        for (int i = 0; i <= n; i++) {
            double a = i * Math.PI * 2 / n;
            double x = cx;
            double y = cy;
            double z = cz;
            if (axis == 0) {
                x += Math.cos(a) * r;
                z += Math.sin(a) * r;
            } else if (axis == 1) {
                x += Math.cos(a) * r;
                y += Math.sin(a) * r;
            } else {
                z += Math.cos(a) * r;
                y += Math.sin(a) * r;
            }
            if (i > 0) d.line(px, py, pz, x, y, z, color, 3f);
            px = x;
            py = y;
            pz = z;
        }
    }

    // ---------- цель, на которую смотрит бой ----------

    private static void targetSpiral(LivingEntity e, float tp, long now, int rgb, double spd) {
        Vec3d p = e.getLerpedPos(tp);
        double w = e.getWidth();
        double h = e.getHeight();
        double phase = now * 0.004 * spd;
        for (int strand = 0; strand < 2; strand++) {
            double[] prev = null;
            for (int i = 0; i <= 36; i++) {
                double f = i / 36.0;
                double ang = f * Math.PI * 4 + phase + strand * Math.PI;
                double r = w * 0.7 + 0.25;
                double[] q = {p.x + Math.cos(ang) * r, p.y + f * h, p.z + Math.sin(ang) * r};
                if (prev != null) {
                    line(prev[0], prev[1], prev[2], q[0], q[1], q[2], Draw3D.argb(rgb, 0.9f), 4f);
                }
                prev = q;
            }
        }
    }

    private static void targetSquare(LivingEntity e, float tp, long now, int rgb, double spd, float flash) {
        Vec3d p = e.getLerpedPos(tp);
        double half = (e.getWidth() * 0.8 + 0.3) * (1 + 0.25 * flash);
        double turn = now * 0.0018 * spd;
        double y = p.y + e.getHeight() * 0.5;
        double[][] corners = new double[4][];
        for (int i = 0; i < 4; i++) {
            double a = turn + i * Math.PI / 2 + Math.PI / 4;
            corners[i] = new double[]{p.x + Math.cos(a) * half * 1.4142, p.z + Math.sin(a) * half * 1.4142};
        }
        for (int i = 0; i < 4; i++) {
            double[] a = corners[i];
            double[] b = corners[(i + 1) % 4];
            line(a[0], y, a[1], b[0], y, b[1], Draw3D.argb(rgb, 0.95f), 6f);
            line(a[0], y - 0.35, a[1], a[0], y + 0.35, a[1], Draw3D.argb(rgb, 0.8f), 4f);
            new Draw3D(a[0], y, a[1], 0).cube(-1.4f, -1.4f, -1.4f, 1.4f, 1.4f, 1.4f, 0xFF000000 | rgb);
        }
    }


    private static void targetDiamonds(LivingEntity e, float tp, long now, int rgb, double spd, float flash) {
        Vec3d p = e.getLerpedPos(tp);
        double radius = e.getWidth() * 0.8 + 0.55 + 0.25 * flash;
        double turn = now * 0.0025 * spd;
        for (int i = 0; i < 4; i++) {
            double a = turn + i * Math.PI / 2;
            double y = p.y + e.getHeight() * 0.55 + Math.sin(now * 0.004 + i) * 0.12;
            Draw3D d = new Draw3D(p.x + Math.cos(a) * radius, y, p.z + Math.sin(a) * radius, (float) Math.toDegrees(a) * 2f);
            d.rotX(45f).rotZ(45f);
            float size = 2f + flash * 1.2f;
            d.cube(-size, -size, -size, size, size, size, 0xFF000000 | rgb);
        }
    }

    private static void targetGhosts(LivingEntity e, float tp, long now, int rgb, double spd, float flash) {
        Vec3d p = e.getLerpedPos(tp);
        double radius = e.getWidth() * 0.8 + 0.7;
        double turn = now * 0.002 * spd;
        for (int i = 0; i < 3; i++) {
            double a = turn + i * Math.PI * 2 / 3;
            double y = p.y + e.getHeight() * 0.5 + Math.sin(now * 0.005 + i * 2) * 0.18;
            float yaw = (float) Math.toDegrees(Math.atan2(Math.cos(a), -Math.sin(a)));
            Draw3D d = new Draw3D(p.x + Math.cos(a) * radius, y, p.z + Math.sin(a) * radius, yaw).alpha(0.9f);
            int body = Draw3D.mix(0xFFFFFFFF, 0xFF000000 | rgb, 0.35f + 0.65f * flash);
            d.cube(-2.5f, 0f, -1.6f, 2.5f, 5.5f, 1.6f, body);
            d.cube(-2.5f, -1f, -1.6f, -1.2f, 0f, 1.6f, body);
            d.cube(-0.6f, -1.4f, -1.6f, 0.6f, 0f, 1.6f, body);
            d.cube(1.2f, -1f, -1.6f, 2.5f, 0f, 1.6f, body);
            d.cube(-1.6f, 3f, 1.5f, -0.7f, 4.4f, 1.9f, 0xFF101014);
            d.cube(0.7f, 3f, 1.5f, 1.6f, 4.4f, 1.9f, 0xFF101014);
        }
    }

    /** Точка в животе цели, чуть перед телом со стороны игрока. Поворот лицом к игроку. */
    private static Draw3D bellyFrame(LivingEntity e, float tp, long now) {
        Vec3d p = e.getLerpedPos(tp);
        Vec3d me = MinecraftClient.getInstance().player != null
                ? MinecraftClient.getInstance().player.getLerpedPos(tp) : p.add(0, 0, 1);
        double dx = me.x - p.x, dz = me.z - p.z;
        double len = Math.max(0.001, Math.sqrt(dx * dx + dz * dz));
        double front = e.getWidth() * 0.5 + 0.08;
        double x = p.x + dx / len * front;
        double z = p.z + dz / len * front;
        double y = p.y + e.getHeight() * 0.55 + Math.sin(now * 0.004) * 0.03;
        float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        return new Draw3D(x, y, z, yaw).alpha(0.95f);
    }

    /** Плоская 2D-модель: квадратик кубика в животе цели. */
    private static void targetFlatCubes(LivingEntity e, float tp, long now, int rgb, double spd, float flash) {
        int body = Draw3D.mix(0xFFFFFFFF, 0xFF000000 | rgb, 0.35f + 0.65f * flash);
        Draw3D d = bellyFrame(e, tp, now);
        flatSquare(d, -3f, -3f, 3f, 3f, body);
        flatSquare(d, -3f, 2.2f, 3f, 3f, 0xFFFFFFFF);
        flatSquare(d, -3.4f, -3.4f, -2.6f, 3.4f, 0xFF101014);
        flatSquare(d, 2.6f, -3.4f, 3.4f, 3.4f, 0xFF101014);
        flatSquare(d, -3.4f, -3.4f, 3.4f, -2.6f, 0xFF101014);
        flatSquare(d, -3.4f, 2.6f, 3.4f, 3.4f, 0xFF101014);
    }

    /** Плоский пиксельный череп в животе цели. */
    private static void targetFlatSkulls(LivingEntity e, float tp, long now, int rgb, double spd, float flash) {
        int bone = Draw3D.mix(0xFFF2F2F2, 0xFF000000 | rgb, 0.25f + 0.5f * flash);
        String[] rows = {
                ".#####.",
                "#######",
                "#ee#ee#",
                "#ee#ee#",
                "###.###",
                ".#.#.#.",
                ".#####.",
        };
        Draw3D d = bellyFrame(e, tp, now);
        for (int r = 0; r < rows.length; r++) {
            for (int c = 0; c < rows[r].length(); c++) {
                char ch = rows[r].charAt(c);
                if (ch == '.') continue;
                float x1 = -7f + c * 2f, y1 = 7f - r * 2f;
                int col = ch == 'e' ? 0xFF2A0A18 : bone;
                flatSquare(d, x1, y1 - 2f, x1 + 2f, y1, col);
            }
        }
    }

    /** Квадрат в плоскости локальных x и y (в пикселях модели). */
    private static void flatSquare(Draw3D d, float x1, float y1, float x2, float y2, int color) {
        d.face(d.at(x1, y1, 0), d.at(x2, y1, 0), d.at(x2, y2, 0), d.at(x1, y2, 0), color, 1f);
    }

    /** Череп над головой цели, повёрнутый к игроку. */
    private static void targetSkull(MinecraftClient client, LivingEntity e, float tp, long now, double spd, float flash) {
        Vec3d p = e.getLerpedPos(tp);
        Vec3d me = client.player.getLerpedPos(tp);
        float yaw = (float) Math.toDegrees(Math.atan2(-(me.x - p.x), me.z - p.z));
        double y = p.y + e.getHeight() + 0.55 + Math.sin(now * 0.004 * spd) * 0.05;
        Draw3D d = new Draw3D(p.x, y, p.z, yaw);
        int bone = Draw3D.mix(0xFFF2F2F2, 0xFFFF6A8A, flash);
        d.cube(-4f, 0f, -4f, 4f, 8f, 4f, bone);
        d.cube(-3f, -3f, -3f, 3f, 0f, 3f, 0xFFDCDCDC);
        d.cube(-3f, 3f, 3.9f, -0.8f, 5.6f, 4.2f, 0xFF2A0A18);
        d.cube(0.8f, 3f, 3.9f, 3f, 5.6f, 4.2f, 0xFF2A0A18);
        d.cube(-0.6f, 1.4f, 3.9f, 0.6f, 2.6f, 4.2f, 0xFF2A0A18);
        d.cube(-2f, -2f, 3.1f, 2f, -1.6f, 3.2f, 0xFF2A0A18);
    }

    /** Три вращающихся кольца вокруг цели, как атом. */
    private static void targetAtom(LivingEntity e, float tp, long now, int rgb, double spd) {
        Vec3d p = e.getLerpedPos(tp);
        float radius = (float) (e.getWidth() * 0.9 + 0.35);
        for (int k = 0; k < 3; k++) {
            Draw3D d = new Draw3D(p.x, p.y + e.getHeight() * 0.5, p.z, (float) (now * 0.06 * spd) + k * 60f);
            d.rotX(62f);
            d.ring(radius, radius + 0.04f, 0f, 36, Draw3D.argb(rgb, 0.9f));
            double a = now * 0.003 * spd + k * 2.1;
            new Draw3D(p.x + Math.cos(a) * radius * 0.85, p.y + e.getHeight() * 0.5 + Math.sin(a * 1.3) * 0.5,
                    p.z + Math.sin(a) * radius * 0.85, 0).cube(-1f, -1f, -1f, 1f, 1f, 1f, 0xFFFFFFFF);
        }
    }

    private static void targetRing(LivingEntity e, float tp, long now, int rgb, double spd, float flash) {
        Vec3d p = e.getLerpedPos(tp);
        double radius = e.getWidth() * 0.8 + 0.3 + 0.15 * flash;
        for (int k = 0; k < 2; k++) {
            double phase = now * 0.0016 * spd + k * Math.PI;
            double y = p.y + (0.5 + 0.5 * Math.sin(phase)) * e.getHeight();
            new Draw3D(p.x, y, p.z, 0).ring((float) radius, (float) radius + 0.1f, 0f, 32, Draw3D.argb(rgb, 0.95f - 0.35f * k));
        }
    }

    // ---------- косметика игрока: нимб, аура, след, снег ----------

    private static void playerCosmetics(MinecraftClient client, Config c, float tp, long now) {
        Vec3d p = client.player.getLerpedPos(tp);
        boolean first = client.options.getPerspective().isFirstPerson();
        if (c.cosmetic != 0 && !first) {
            if (c.cosmetic == 1) {
                Draw3D d = new Draw3D(p.x, p.y + 2.3 + Math.sin(now * 0.003) * 0.03, p.z, 0);
                d.rotX((float) Math.sin(now * 0.002) * 8f);
                d.ring(0.22f, 0.33f, 0f, 28, 0xFFFFE070);
                for (int i = 0; i < 4; i++) {
                    double a = now * 0.004 + i * Math.PI / 2;
                    new Draw3D(p.x + Math.cos(a) * 0.3, p.y + 2.35, p.z + Math.sin(a) * 0.3, 0)
                            .cube(-0.9f, -0.9f, -0.9f, 0.9f, 0.9f, 0.9f, 0xFFFFFFFF);
                }
            } else if (c.cosmetic == 2) {
                double phase = now * 0.003;
                for (int strand = 0; strand < 2; strand++) {
                    double[] prev = null;
                    for (int i = 0; i <= 36; i++) {
                        double f = i / 36.0;
                        double ang = f * Math.PI * 3 + phase + strand * Math.PI;
                        double[] q = {p.x + Math.cos(ang) * 0.75, p.y + f * 2.0, p.z + Math.sin(ang) * 0.75};
                        if (prev != null) line(prev[0], prev[1], prev[2], q[0], q[1], q[2], 0xCCB48CFF, 4f);
                        prev = q;
                    }
                }
                new Draw3D(p.x, p.y + 0.03, p.z, 0)
                        .ring(0.7f, 0.82f, 0f, 28, Draw3D.argb(0x9B4DFF, 0.5f + 0.3f * (float) Math.sin(now * 0.004)));
            } else {
                double[] last = TRAIL.peekFirst();
                if (last == null || Math.hypot(last[0] - p.x, last[2] - p.z) > 0.25) {
                    TRAIL.addFirst(new double[]{p.x, p.y, p.z, now});
                }
                while (TRAIL.size() > 26) TRAIL.removeLast();
                Iterator<double[]> it = TRAIL.iterator();
                while (it.hasNext()) {
                    double[] spot = it.next();
                    float age = (now - (long) spot[3]) / 900f;
                    if (age >= 1f) {
                        it.remove();
                        continue;
                    }
                    float size = 3f * (1f - age * 0.6f);
                    new Draw3D(spot[0], spot[1] + 0.1 + age * 0.35, spot[2], age * 200f).alpha(1f - age)
                            .cube(-size, -size, -size, size, size, size, Draw3D.mix(0xFF3FC8FF, 0xFFFFFFFF, age));
                }
            }
        } else if (c.cosmetic != 3 || first) {
            TRAIL.clear();
        }
        if (c.snowCloud) snow(p, now);
    }

    private static void snow(Vec3d p, long now) {
        double cy = p.y + 2.75 + Math.sin(now * 0.0025) * 0.05;
        float[][] puffs = {{0, 0, 0, 6f}, {5.2f, -0.6f, 1.6f, 4.4f}, {-4.8f, -0.4f, -1.3f, 4.8f},
                {0.8f, 1f, -4f, 4.2f}, {-1.6f, 0.8f, 4.4f, 3.8f}};
        Draw3D cloud = new Draw3D(p.x, cy, p.z, 0).alpha(0.95f);
        for (float[] puff : puffs) {
            cloud.cube(puff[0] - puff[3], puff[1] - puff[3] * 0.6f, puff[2] - puff[3],
                    puff[0] + puff[3], puff[1] + puff[3] * 0.6f, puff[2] + puff[3], 0xFFF4F8FF);
        }
        DrawStyle flake = DrawStyle.filled(0xFFFFFFFF);
        for (int i = 0; i < 28; i++) {
            double fall = (now * (0.00035 + (i % 4) * 0.00008) + i * 0.37) % 1.0;
            double a = i * 2.4 + now * 0.0003;
            double r = 0.3 + (i % 5) * 0.2;
            double x = p.x + Math.cos(a) * r;
            double z = p.z + Math.sin(a) * r;
            double y = cy - 0.2 - fall * 2.9;
            GizmoDrawing.box(new Box(x - 0.025, y - 0.025, z - 0.025, x + 0.025, y + 0.025, z + 0.025), flake);
        }
    }

    // ---------- лучи редкости, кристаллы, границы чанка ----------

    private static void scene(MinecraftClient client, Config c, float tp, long now) {
        if (c.rarityBeam || c.crystalEffects) {
            for (Entity entity : client.world.getEntities()) {
                if (entity.squaredDistanceTo(client.player) > 32 * 32) continue;
                if (c.rarityBeam && entity instanceof ItemEntity item) {
                    Rarity rarity = item.getStack().getRarity();
                    if (rarity == Rarity.COMMON) continue;
                    int color = rarity == Rarity.UNCOMMON ? 0xFFFF55 : rarity == Rarity.RARE ? 0x55FFFF : 0xFF55FF;
                    Vec3d p = item.getLerpedPos(tp);
                    GizmoDrawing.box(new Box(p.x - 0.04, p.y + 0.2, p.z - 0.04, p.x + 0.04, p.y + 2.8, p.z + 0.04),
                            DrawStyle.filled(Draw3D.argb(color, 0.55f)));
                    new Draw3D(p.x, p.y + 0.05, p.z, 0).ring(0.25f, 0.33f, 0f, 16, Draw3D.argb(color, 0.8f));
                }
                if (c.crystalEffects && entity instanceof EndCrystalEntity) {
                    Vec3d p = entity.getLerpedPos(tp);
                    for (int i = 0; i < 6; i++) {
                        double a = now * 0.003 + i * Math.PI / 3;
                        new Draw3D(p.x + Math.cos(a) * 1.4, p.y + 1.0 + Math.sin(a * 2) * 0.15, p.z + Math.sin(a) * 1.4,
                                (float) Math.toDegrees(a)).cube(-1.6f, -1.6f, -1.6f, 1.6f, 1.6f, 1.6f,
                                i % 2 == 0 ? 0xFFB48CFF : 0xFFFF7AD0);
                    }
                    new Draw3D(p.x, p.y + 0.1, p.z, 0).ring(1.3f, 1.4f, 0f, 32, Draw3D.argb(0xB48CFF, 0.6f));
                }
            }
        }
        if (c.chunkBorders) {
            int baseX = client.player.getBlockX() & ~15;
            int baseZ = client.player.getBlockZ() & ~15;
            double y0 = client.player.getY() - 12;
            double y1 = client.player.getY() + 12;
            GizmoDrawing.box(new Box(baseX, y0, baseZ, baseX + 16, y1, baseZ + 16), DrawStyle.stroked(0xFF40E0FF));
            for (int dx = 0; dx <= 16; dx += 16) {
                for (int dz = 0; dz <= 16; dz += 16) {
                    line(baseX + dx, y0, baseZ + dz, baseX + dx, y1, baseZ + dz, 0xFFFFC928, 5f);
                }
            }
            for (int y = (int) Math.floor(y0 / 16) * 16; y <= y1; y += 16) {
                GizmoDrawing.box(new Box(baseX, y, baseZ, baseX + 16, y + 0.02, baseZ + 16), DrawStyle.stroked(0xFF40FF60));
            }
        }
    }
}
