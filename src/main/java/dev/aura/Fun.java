package dev.aura;

import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.DeathScreen;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.item.ItemStack;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Random;

/** Веселые мелочи: следы, прыжки, салют за уровень, серии убийств, напоминания, ачивки, игра с питомцем. */
public final class Fun {
    /** Частица из кубика: летит, падает и тает. shape 0 кубик, 1 сердечко, 2 цветок, 3 плоская снежинка. */
    private static final class Bit {
        double x, y, z, vx, vy, vz, gravity;
        long start, life;
        int color, shape;
        float size;
    }

    private static final List<Bit> BITS = new ArrayList<>();
    private static final int MAX_BITS = 320;
    private static final Random RANDOM = new Random();
    private static final Map<Integer, double[]> SNOWBALLS = new HashMap<>();
    private static final int[] FIREWORK = {0xFF5060, 0xFFD040, 0x60E0FF, 0xC080FF, 0x70FF90};

    private static final String[] AWARDS = {"Первая победа", "10 убийств", "100 убийств", "1000 убийств",
            "Прошёл 1 км", "Прошёл 10 км", "Тройное убийство", "Пять подряд"};

    private static boolean inWorld;
    private static boolean wasGround = true;
    private static double lastX;
    private static double lastZ;
    private static double stepped;
    private static double fall;
    private static int level = -1;
    private static int ticks;
    private static boolean hungerWarned;
    private static long toolWarnedAt;
    private static long joinedAt;
    private static int hoursShown;
    private static int streak;
    private static long lastKill;
    private static long petAt;
    private static boolean changed;
    private static long diedAt;

    private Fun() {
    }

    static int rainbow(float offset) {
        float hue = (System.currentTimeMillis() % 3000) / 3000f + offset;
        return 0xFF000000 | (java.awt.Color.HSBtoRGB(hue, 0.75f, 1f) & 0xFFFFFF);
    }

    static boolean petHappy() {
        return System.currentTimeMillis() - petAt < 2500 || Emotes.active();
    }

    private static Bit bit(double x, double y, double z, int color, float size, long life) {
        if (BITS.size() >= MAX_BITS) BITS.remove(0);
        Bit bit = new Bit();
        bit.x = x;
        bit.y = y;
        bit.z = z;
        bit.color = color;
        bit.size = size;
        bit.life = life;
        bit.start = System.currentTimeMillis();
        BITS.add(bit);
        return bit;
    }

    private static void burst(double x, double y, double z, int rgb, int count, double speed, double gravity, long life) {
        for (int i = 0; i < count; i++) {
            double a = RANDOM.nextDouble() * Math.PI * 2;
            double up = RANDOM.nextDouble() * 2 - 1;
            double side = Math.sqrt(1 - up * up);
            Bit bit = bit(x, y, z, 0xFF000000 | rgb, 1.1f, life);
            bit.vx = Math.cos(a) * side * speed;
            bit.vy = up * speed;
            bit.vz = Math.sin(a) * side * speed;
            bit.gravity = gravity;
        }
    }

    public static void register() {
        ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
            if (!(screen instanceof DeathScreen)) return;
            ScreenEvents.afterRender(screen).register((s, context, mouseX, mouseY, tickDelta) ->
                    deathScreen(context, width, height));
        });
    }

    private static void deathScreen(DrawContext context, int width, int height) {
        if (!AuraClient.config.deathScreen) return;
        MinecraftClient client = MinecraftClient.getInstance();
        long now = System.currentTimeMillis();
        for (int i = 0; i < 60; i++) {
            int x = Math.floorMod(i * 97, Math.max(1, width));
            int y = Math.floorMod((int) (i * 53 - now / 25 - i * (now / 400 % 7)), Math.max(1, height));
            context.fill(x, y, x + 2, y + 2, i % 2 == 0 ? 0x909B4DFF : 0x90FF4060);
        }
        int minutes = (int) ((now - joinedAt) / 60000);
        String stats = "Убийств: " + Tools.kills() + "   Смертей: " + Tools.deaths() + "   В игре: " + minutes + " мин";
        int w = client.textRenderer.getWidth(stats);
        context.fill(width / 2 - w / 2 - 8, height - 52, width / 2 + w / 2 + 8, height - 34, 0xC0180D2B);
        context.drawCenteredTextWithShadow(client.textRenderer, stats, width / 2, height - 47, 0xFFE6D0FF);
    }

    static void died(MinecraftClient client) {
        streak = 0;
        diedAt = System.currentTimeMillis();
        Config c = AuraClient.config;
        if (!c.deathMark || client.player == null) return;
        c.markList.removeIf(m -> "Смерть".equals(m.name));
        Config.Mark mark = new Config.Mark();
        mark.name = "Смерть";
        mark.colorIndex = 2;
        mark.x = client.player.getX();
        mark.y = client.player.getY();
        mark.z = client.player.getZ();
        c.markList.add(mark);
        c.save();
    }

    static void kill() {
        long now = System.currentTimeMillis();
        streak = now - lastKill < 10000 ? streak + 1 : 1;
        lastKill = now;
        AuraClient.config.statKills++;
        changed = true;
    }

    public static void pet(MinecraftClient client) {
        if (client.player == null || client.currentScreen != null) return;
        Vec3d pet = Pets.position();
        if (pet == null) {
            Notifications.show(client, "Сначала выбери питомца");
            return;
        }
        double dx = pet.x - client.player.getX();
        double dz = pet.z - client.player.getZ();
        if (dx * dx + dz * dz > 16) {
            Notifications.show(client, "Подойди к питомцу поближе");
            return;
        }
        if (System.currentTimeMillis() - petAt < 1000) return;
        petAt = System.currentTimeMillis();
        for (int i = 0; i < 6; i++) {
            Bit heart = bit(pet.x + RANDOM.nextDouble() - 0.5, pet.y + 0.9 + RANDOM.nextDouble() * 0.4,
                    pet.z + RANDOM.nextDouble() - 0.5, i % 2 == 0 ? 0xFFFF3868 : 0xFFFF90B8, 0.8f, 1600);
            heart.shape = 1;
            heart.vy = 0.5 + RANDOM.nextDouble() * 0.3;
        }
        client.player.playSound(SoundEvents.ENTITY_EXPERIENCE_ORB_PICKUP, 0.6f, 1.6f);
    }

    private static void unlock(MinecraftClient client, int index, boolean ready) {
        Config c = AuraClient.config;
        if (!ready || (c.awards & (1 << index)) != 0) return;
        c.awards |= 1 << index;
        c.save();
        if (c.achievementsOn) {
            Notifications.show(client, "Ачивка: " + AWARDS[index]);
            client.player.playSound(SoundEvents.ENTITY_PLAYER_LEVELUP, 0.7f, 1.4f);
        }
    }

    static void showAwards(MinecraftClient client) {
        Config c = AuraClient.config;
        int done = Integer.bitCount(c.awards);
        String next = "все получены";
        for (int i = 0; i < AWARDS.length; i++) {
            if ((c.awards & (1 << i)) == 0) {
                next = AWARDS[i];
                break;
            }
        }
        Notifications.show(client, "Ачивки " + done + "/" + AWARDS.length + ", убийств " + c.statKills
                + ", пройдено " + (int) c.statWalked + " м. Дальше: " + next);
    }

    public static void tick(MinecraftClient client) {
        if (client.world == null || client.player == null) {
            if (inWorld) {
                inWorld = false;
                BITS.clear();
                SNOWBALLS.clear();
                if (changed) AuraClient.config.save();
                changed = false;
            }
            return;
        }
        if (client.isPaused()) return;
        Config c = AuraClient.config;
        var player = client.player;
        long now = System.currentTimeMillis();
        double x = player.getX();
        double y = player.getY();
        double z = player.getZ();
        if (!inWorld) {
            inWorld = true;
            joinedAt = now;
            hoursShown = 0;
            streak = 0;
            lastX = x;
            lastZ = z;
            level = player.experienceLevel;
            wasGround = player.isOnGround();
        }
        ticks++;

        // расстояние, следы под ногами
        double moved = Math.hypot(x - lastX, z - lastZ);
        lastX = x;
        lastZ = z;
        if (moved < 2) {
            c.statWalked += moved;
            stepped += moved;
            if (moved > 0.01) changed = true;
        }
        if (c.footsteps > 0 && player.isOnGround() && stepped > 0.8) {
            stepped = 0;
            footprint(c.footsteps, x, y, z);
        }

        // прыжок и приземление
        boolean ground = player.isOnGround();
        if (!ground) fall = Math.min(fall, player.getVelocity().y);
        if (c.jumpFx && wasGround && !ground && player.getVelocity().y > 0.2) ring(x, y, z, 10, 1.6, 0xC8A0FF);
        if (c.jumpFx && !wasGround && ground && fall < -0.3) ring(x, y, z, fall < -0.8 ? 28 : 16, fall < -0.8 ? 3.5 : 2.2, 0xFFFFFF);
        if (ground) fall = 0;
        wasGround = ground;

        // салют за новый уровень
        if (c.levelFx && player.experienceLevel > level) {
            for (int i = 0; i < 3; i++) {
                burst(x + i - 1, y + 2.8 + i % 2 * 0.6, z + (i - 1) * 0.5, FIREWORK[RANDOM.nextInt(FIREWORK.length)],
                        26, 2.6, 2.5, 1300);
            }
        }
        level = player.experienceLevel;

        snowballs(client, c);

        if (c.reminders && ticks % 20 == 0) remind(client, now);

        if (ticks % 20 == 0) {
            unlock(client, 0, c.statKills >= 1);
            unlock(client, 1, c.statKills >= 10);
            unlock(client, 2, c.statKills >= 100);
            unlock(client, 3, c.statKills >= 1000);
            unlock(client, 4, c.statWalked >= 1000);
            unlock(client, 5, c.statWalked >= 10000);
            unlock(client, 6, streak >= 3);
            unlock(client, 7, streak >= 5);
        }
        if (changed && ticks % 1200 == 0) {
            c.save();
            changed = false;
        }
    }

    private static void footprint(int kind, double x, double y, double z) {
        double px = x + (RANDOM.nextDouble() - 0.5) * 0.5;
        double pz = z + (RANDOM.nextDouble() - 0.5) * 0.5;
        if (kind == 1) {
            int[] petals = {0xFFFF78C8, 0xFFFFE040, 0xFF9B4DFF, 0xFFFFFFFF};
            bit(px, y + 0.02, pz, petals[RANDOM.nextInt(petals.length)], 1f, 3500).shape = 2;
        } else if (kind == 2) {
            for (int i = 0; i < 4; i++) {
                Bit flame = bit(px + (RANDOM.nextDouble() - 0.5) * 0.3, y + 0.05, pz + (RANDOM.nextDouble() - 0.5) * 0.3,
                        i % 2 == 0 ? 0xFFFF7A1A : 0xFFFFD040, 1.2f, 900);
                flame.vy = 0.5 + RANDOM.nextDouble() * 0.5;
            }
        } else {
            bit(px, y + 0.02, pz, 0xFFE8F8FF, 1f, 3500).shape = 3;
        }
    }

    private static void ring(double x, double y, double z, int count, double speed, int rgb) {
        for (int i = 0; i < count; i++) {
            double a = i * Math.PI * 2 / count;
            Bit bit = bit(x + Math.cos(a) * 0.3, y + 0.08, z + Math.sin(a) * 0.3, 0xFF000000 | rgb, 1f, 500);
            bit.vx = Math.cos(a) * speed;
            bit.vz = Math.sin(a) * speed;
        }
    }

    private static void snowballs(MinecraftClient client, Config c) {
        if (!c.snowballFx) {
            SNOWBALLS.clear();
            return;
        }
        Map<Integer, double[]> seen = new HashMap<>();
        for (Entity entity : client.world.getEntities()) {
            if (entity.getType() == EntityType.SNOWBALL) {
                seen.put(entity.getId(), new double[]{entity.getX(), entity.getY(), entity.getZ()});
            }
        }
        for (Map.Entry<Integer, double[]> old : SNOWBALLS.entrySet()) {
            if (!seen.containsKey(old.getKey())) {
                double[] p = old.getValue();
                burst(p[0], p[1], p[2], 0xFFFFFF, 18, 2.2, 5, 700);
                burst(p[0], p[1], p[2], 0x9AD8FF, 10, 1.4, 3, 900);
            }
        }
        SNOWBALLS.clear();
        SNOWBALLS.putAll(seen);
    }

    private static void remind(MinecraftClient client, long now) {
        var player = client.player;
        ItemStack stack = player.getMainHandStack();
        if (stack.isDamageable() && stack.getMaxDamage() - stack.getDamage() <= stack.getMaxDamage() / 10
                && now - toolWarnedAt > 60000) {
            toolWarnedAt = now;
            Notifications.show(client, "Инструмент в руке скоро сломается");
        }
        int food = player.getHungerManager().getFoodLevel();
        if (food <= 6 && !hungerWarned) Notifications.show(client, "Ты голоден, поешь");
        hungerWarned = food <= 6;
        int hours = (int) ((now - joinedAt) / 3_600_000L);
        if (hours > hoursShown) {
            hoursShown = hours;
            Notifications.show(client, "Играешь уже " + hours + " ч. Отдохни немного");
        }
    }

    public static void world(MinecraftClient client, long now) {
        Iterator<Bit> bits = BITS.iterator();
        while (bits.hasNext()) {
            Bit bit = bits.next();
            long age = now - bit.start;
            if (age >= bit.life) {
                bits.remove();
                continue;
            }
            float t = age / (float) bit.life;
            double s = age / 1000.0;
            Draw3D d = new Draw3D(bit.x + bit.vx * s, bit.y + bit.vy * s - bit.gravity * s * s / 2,
                    bit.z + bit.vz * s, bit.shape == 1 ? client.player.getYaw() : (bit.start % 360))
                    .alpha(t < 0.6f ? 1f : (1f - t) / 0.4f);
            float u = bit.size;
            if (bit.shape == 1) {
                String[] heart = {".#.#.", "#####", "#####", ".###.", "..#.."};
                for (int row = 0; row < 5; row++) {
                    for (int col = 0; col < 5; col++) {
                        if (heart[row].charAt(col) != '#') continue;
                        float hx = (col - 2.5f) * u;
                        float hy = (4 - row) * u;
                        d.cube(hx, hy, -0.3f, hx + u, hy + u, 0.3f, bit.color);
                    }
                }
            } else if (bit.shape == 2) {
                for (int side = -1; side <= 1; side += 2) {
                    d.cube(side * 2f - 1f, 0, -1f, side * 2f + 1f, 0.5f, 1f, bit.color);
                    d.cube(-1f, 0, side * 2f - 1f, 1f, 0.5f, side * 2f + 1f, bit.color);
                }
                d.cube(-1f, 0, -1f, 1f, 0.8f, 1f, 0xFFFFC020);
            } else if (bit.shape == 3) {
                d.cube(-3f, 0, -0.5f, 3f, 0.3f, 0.5f, bit.color);
                d.cube(-0.5f, 0, -3f, 0.5f, 0.3f, 3f, bit.color);
                d.rotY(45f);
                d.cube(-2.5f, 0, -0.4f, 2.5f, 0.3f, 0.4f, bit.color);
                d.cube(-0.4f, 0, -2.5f, 0.4f, 0.3f, 2.5f, bit.color);
            } else {
                d.cube(-u / 2, -u / 2, -u / 2, u / 2, u / 2, u / 2, bit.color);
            }
        }
    }

    public static void hud(DrawContext context) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null || client.options.hudHidden) return;
        Config c = AuraClient.config;
        int w = context.getScaledWindowWidth();
        int h = context.getScaledWindowHeight();
        long now = System.currentTimeMillis();
        float health = client.player.getHealth();
        if (c.lowPulse && health > 0 && health <= 6 && !client.player.isCreative()) {
            double beat = 0.5 + 0.5 * Math.sin(now / 180.0);
            for (int i = 0; i < 10; i++) {
                int color = ((int) ((70 - i * 7) * (0.4 + 0.6 * beat)) << 24) | 0xE01030;
                int a = i * 3;
                context.fill(a, a, w - a, a + 3, color);
                context.fill(a, h - a - 3, w - a, h - a, color);
                context.fill(a, a + 3, a + 3, h - a - 3, color);
                context.fill(w - a - 3, a + 3, w - a, h - a - 3, color);
            }
        }
        long since = now - lastKill;
        if (c.killStreak && streak >= 2 && since < 2000 && now - diedAt > 2000) {
            String[] names = {"ДВОЙНОЕ!", "ТРОЙНОЕ!", "ЧЕТВЕРНОЕ!", "БЕЗУМИЕ!"};
            String text = names[Math.min(streak - 2, names.length - 1)];
            float scale = since < 200 ? 3.5f - since / 200f : 2.5f;
            context.getMatrices().pushMatrix();
            context.getMatrices().translate(w / 2f, h / 4f);
            context.getMatrices().scale(scale, scale);
            context.drawCenteredTextWithShadow(client.textRenderer, text, 0, 0, rainbow(0f));
            context.getMatrices().popMatrix();
        }
    }
}
