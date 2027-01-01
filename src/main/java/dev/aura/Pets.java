package dev.aura;

import net.minecraft.client.MinecraftClient;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;

/** Объёмный питомец, который бегает за игроком. Виден только тому, у кого стоит мод. */
public final class Pets {
    public static final String[] NAMES = {"нет", "снеговик", "олень", "пингвин", "котик", "лисёнок", "дракончик", "эльф",
            "зайчик", "панда", "пчёлка", "лягушонок", "призрак", "слизень", "сова", "цыплёнок"};

    private static double x;
    private static double y;
    private static double z;
    private static float yaw;
    private static double speed;
    private static long last;
    private static boolean placed;
    private static double walk;

    /** Где сейчас стоит питомец, или null, если его нет. */
    static Vec3d position() {
        return placed ? new Vec3d(x, y, z) : null;
    }

    public static void reset() {
        placed = false;
    }

    public static void draw(MinecraftClient client, float tp, long now) {
        int type = AuraClient.config.petType;
        if (type <= 0 || type >= NAMES.length || client.player == null || client.world == null) {
            placed = false;
            return;
        }
        Vec3d p = client.player.getLerpedPos(tp);
        float dt = placed ? Math.min(0.1f, (now - last) / 1000f) : 0f;
        last = now;
        if (!placed || Math.hypot(x - p.x, z - p.z) > 24) {
            x = p.x + 1.2;
            y = p.y;
            z = p.z + 1.2;
            placed = true;
        }
        double dx = p.x - x;
        double dz = p.z - z;
        double dist = Math.hypot(dx, dz);
        double want = dist > 2.2 ? Math.min(6.5, 2.0 + (dist - 2.2) * 2.5) : 0;
        speed += (want - speed) * Math.min(1.0, dt * 8);
        if (dist > 0.01 && speed > 0.02) {
            x += dx / dist * speed * dt;
            z += dz / dist * speed * dt;
            float target = (float) Math.toDegrees(Math.atan2(-dx, dz));
            float diff = ((target - yaw + 540f) % 360f) - 180f;
            yaw += diff * Math.min(1f, dt * 10f);
        } else if (dist < 3.5) {
            float target = client.player.getYaw();
            float diff = ((target - yaw + 540f) % 360f) - 180f;
            yaw += diff * Math.min(1f, dt * 3f);
        }
        walk += speed * dt * 2.2;
        // стоит на земле: берём высоту ближайшей твёрдой опоры под ним, не дальше трёх блоков от игрока
        double ground = groundY(client, x, p.y, z);
        y += (ground - y) * Math.min(1.0, dt * 14);
        double bob = speed > 0.5 ? Math.abs(Math.sin(walk * 2.2)) * 0.07 : Math.sin(now * 0.004) * 0.015;

        float turn = yaw;
        if (Fun.petHappy()) {          // радуется: прыгает и крутится
            bob += Math.abs(Math.sin(now / 130.0)) * 0.25;
            turn += (now % 900) * 0.4f;
        }
        Draw3D d = new Draw3D(x, y + bob, z, turn);
        float size = Math.max(40, Math.min(200, AuraClient.config.petSize)) / 100f;
        d.scale(size, size, size);
        float swing = speed > 0.5 ? (float) Math.sin(walk * 2.2) * 32f : 0f;
        float tick = now / 1000f;
        switch (type) {
            case 1 -> snowman(d, tick);
            case 2 -> reindeer(d, swing, tick);
            case 3 -> penguin(d, swing, tick);
            case 4 -> cat(d, swing, tick);
            case 5 -> fox(d, swing, tick);
            case 6 -> dragon(d, swing, tick);
            case 7 -> elf(d, swing, tick);
            case 8 -> bunny(d, swing, tick);
            case 9 -> panda(d, swing, tick);
            case 10 -> bee(d, tick);
            case 11 -> frog(d, swing, tick);
            case 12 -> ghost(d, tick);
            case 13 -> slime(d, swing, tick);
            case 14 -> owl(d, tick);
            default -> chick(d, swing, tick);
        }
    }

    private static double groundY(MinecraftClient client, double px, double py, double pz) {
        BlockPos pos = BlockPos.ofFloored(px, py + 1.2, pz);
        for (int i = 0; i < 6; i++) {
            BlockPos below = pos.down(i);
            if (!client.world.getBlockState(below).getCollisionShape(client.world, below).isEmpty()) {
                return below.getY() + client.world.getBlockState(below).getCollisionShape(client.world, below).getMax(net.minecraft.util.math.Direction.Axis.Y);
            }
        }
        return py;
    }

    private static void leg(Draw3D d, float x, float z, float height, float width, float angle, int color) {
        d.push();
        d.move(x, height, z).rotX(angle);
        d.cube(-width / 2, -height, -width / 2, width / 2, 0, width / 2, color);
        d.pop();
    }

    private static void eyes(Draw3D d, float y, float z, float gap, float size) {
        d.cube(-gap - size, y, z, -gap + size, y + size * 2, z + 0.3f, 0xFF101014);
        d.cube(gap - size, y, z, gap + size, y + size * 2, z + 0.3f, 0xFF101014);
    }

    private static void bunny(Draw3D d, float swing, float t) {
        int fur = 0xFFF2F0EA;
        d.move(0, Math.abs(swing) / 10f, 0);
        d.cube(-2.5f, 2f, -3f, 2.5f, 7f, 3.5f, fur);
        d.cube(-1.2f, 4f, 3.5f, 1.2f, 6.2f, 5f, 0xFFFFFFFF);
        leg(d, -1.4f, -2f, 2f, 1.6f, swing, fur);
        leg(d, 1.4f, -2f, 2f, 1.6f, -swing, fur);
        leg(d, -1.6f, 2.5f, 2f, 2f, -swing, fur);
        leg(d, 1.6f, 2.5f, 2f, 2f, swing, fur);
        d.push();
        d.move(0, 6.5f, -3f);
        d.cube(-2.6f, 0, -2.6f, 2.6f, 4.6f, 1.6f, fur);
        eyes(d, 2.3f, -2.7f, 1.3f, 0.5f);
        d.cube(-0.5f, 1.3f, -2.9f, 0.5f, 2f, -2.6f, 0xFFFF8FB8);
        for (int side = -1; side <= 1; side += 2) {
            d.push();
            d.move(side * 1.3f, 4.6f, 0).rotZ(side * (-8f + (float) Math.sin(t * 2 + side) * 6f));
            d.cube(-0.8f, 0, -0.6f, 0.8f, 5.5f, 0.6f, fur);
            d.cube(-0.4f, 0.8f, -0.8f, 0.4f, 4.6f, -0.6f, 0xFFFFB8C8);
            d.pop();
        }
        d.pop();
    }

    private static void panda(Draw3D d, float swing, float t) {
        int white = 0xFFF2F2F2;
        int black = 0xFF18181E;
        d.cube(-3.5f, 4f, -4f, 3.5f, 10f, 4f, white);
        d.cube(-3.6f, 4f, -3f, 3.6f, 10.1f, -0.5f, black);
        leg(d, -2f, -3f, 4f, 2.4f, swing, black);
        leg(d, 2f, -3f, 4f, 2.4f, -swing, black);
        leg(d, -2f, 3f, 4f, 2.4f, -swing, black);
        leg(d, 2f, 3f, 4f, 2.4f, swing, black);
        d.push();
        d.move(0, 9f, -4f).rotZ((float) Math.sin(t * 2) * 5f);
        d.cube(-3.6f, 0, -3.4f, 3.6f, 6f, 1.6f, white);
        for (int side = -1; side <= 1; side += 2) {
            d.cube(side * 2.8f - 1.1f, 5.4f, -2f, side * 2.8f + 1.1f, 7.4f, -0.4f, black);
            d.cube(side * 1.7f - 1.1f, 2f, -3.6f, side * 1.7f + 1.1f, 4f, -3.4f, black);
            d.cube(side * 1.6f - 0.35f, 2.8f, -3.75f, side * 1.6f + 0.35f, 3.5f, -3.6f, white);
        }
        d.cube(-0.7f, 1.2f, -3.8f, 0.7f, 2f, -3.4f, black);
        d.pop();
    }

    private static void bee(Draw3D d, float t) {
        d.move(0, 16f + (float) Math.sin(t * 3) * 1.5f, 0);
        d.cube(-2.8f, -2.5f, -3.5f, 2.8f, 2.5f, 3.5f, 0xFFFFC820);
        d.cube(-2.9f, -2.6f, -0.8f, 2.9f, 2.6f, 0.6f, 0xFF18181E);
        d.cube(-2.9f, -2.6f, 2f, 2.9f, 2.6f, 3f, 0xFF18181E);
        d.cube(-0.4f, -0.4f, 3.5f, 0.4f, 0.4f, 5f, 0xFF18181E);
        eyes(d, -0.4f, -3.7f, 1.4f, 0.6f);
        for (int side = -1; side <= 1; side += 2) {
            d.cube(side * 1.2f - 0.25f, 2.5f, -3f, side * 1.2f + 0.25f, 4.6f, -2.5f, 0xFF18181E);
            d.push();
            d.move(side * 1.5f, 2.6f, 0).rotZ(side * (20f + (float) Math.sin(t * 40) * 30f));
            d.cube(side > 0 ? 0 : -4.5f, 0, -1.5f, side > 0 ? 4.5f : 0, 0.3f, 1.8f, 0xD0E8F8FF);
            d.pop();
        }
    }

    private static void frog(Draw3D d, float swing, float t) {
        int green = 0xFF58B848;
        d.move(0, Math.abs(swing) / 8f, 0);
        d.cube(-3.5f, 1f, -3f, 3.5f, 6f, 3.5f, green);
        d.cube(-2.8f, 1f, -3.2f, 2.8f, 3.2f, -3f, 0xFFE8E0A0);
        float puff = Math.max(0f, (float) Math.sin(t * 2.5f)) * 1.4f;
        d.cube(-1.4f - puff * 0.4f, 1.2f, -3.3f - puff, 1.4f + puff * 0.4f, 2.8f + puff * 0.3f, -3.2f, 0xFFF4EEC0);
        for (int side = -1; side <= 1; side += 2) {
            d.cube(side * 2.2f - 1.2f, 6f, -2.8f, side * 2.2f + 1.2f, 8.2f, -0.6f, green);
            d.cube(side * 2.2f - 0.6f, 6.6f, -3f, side * 2.2f + 0.6f, 7.8f, -2.8f, 0xFF101014);
            d.cube(side * 3.8f - 1f, 0, -1f, side * 3.8f + 1f, 2.5f, 3f, 0xFF449838);
            d.cube(side * 2.2f - 0.9f, 0, -4f, side * 2.2f + 0.9f, 1f, -2.6f, 0xFF449838);
        }
        d.cube(-2f, 3.8f, -3.15f, 2f, 4.2f, -3f, 0xFF2A5A20);
    }

    private static void ghost(Draw3D d, float t) {
        d.move(0, 10f + (float) Math.sin(t * 2) * 2f, 0);
        int white = 0xC8F0F4FF;
        d.cube(-3.5f, 0, -3f, 3.5f, 8f, 3f, white);
        d.cube(-2.8f, 8f, -2.4f, 2.8f, 9.6f, 2.4f, white);
        for (int i = 0; i < 4; i++) {
            float x = -3.5f + i * 1.9f;
            float drop = 1.5f + (float) Math.sin(t * 5 + i * 1.7f);
            d.cube(x, -drop, -3f, x + 1.3f, 0, 3f, white);
        }
        eyes(d, 4.5f, -3.3f, 1.4f, 0.65f);
        d.cube(-0.7f, 2.4f, -3.2f, 0.7f, 3.6f, -3f, 0xFF101014);
    }

    private static void slime(Draw3D d, float swing, float t) {
        float squash = (float) Math.sin(t * 4) * 0.8f + Math.abs(swing) / 30f;
        d.move(0, Math.abs(swing) / 9f, 0);
        d.cube(-2f, 2f - squash * 0.3f, -2f, 2f, 5f + squash * 0.5f, 2f, 0xFF3E9A36);
        eyes(d, 3.8f + squash * 0.5f, -4.2f + squash * 0.3f, 1.6f, 0.7f);
        d.cube(-0.4f, 2f, -4.2f + squash * 0.3f, 1.2f, 2.8f, -4f + squash * 0.3f, 0xFF20401C);
        d.cube(-4f + squash * 0.3f, 0, -4f + squash * 0.3f, 4f - squash * 0.3f, 7f + squash, 4f - squash * 0.3f, 0x8878E060);
    }

    private static void owl(Draw3D d, float t) {
        d.move(0, 15f + (float) Math.sin(t * 2.2f) * 1.5f, 0);
        int brown = 0xFF8A6038;
        d.cube(-3f, -4f, -2.5f, 3f, 4.5f, 2.5f, brown);
        d.cube(-2.2f, -3.5f, -2.7f, 2.2f, 0.5f, -2.5f, 0xFFE8D0A8);
        for (int side = -1; side <= 1; side += 2) {
            d.cube(side * 1.5f - 1.4f, 1f, -2.8f, side * 1.5f + 1.4f, 3.8f, -2.5f, 0xFFF4F0E0);
            d.cube(side * 1.5f - 0.6f, 1.8f, -3f, side * 1.5f + 0.6f, 3f, -2.8f, 0xFF101014);
            d.cube(side * 2.3f - 0.7f, 4.5f, -1f, side * 2.3f + 0.7f, 6.2f, 0.5f, brown);
            d.cube(side * 1f - 0.4f, -5f, -1f, side * 1f + 0.4f, -4f, 0, 0xFFFFA020);
            d.push();
            d.move(side * 3f, 2f, 0).rotZ(side * (-30f - (float) Math.sin(t * 8) * 30f));
            d.cube(side > 0 ? 0 : -5f, -1.5f, -1.5f, side > 0 ? 5f : 0, 0, 1.5f, 0xFF6A4828);
            d.pop();
        }
        d.cube(-0.5f, 0.6f, -3.4f, 0.5f, 1.8f, -2.8f, 0xFFFFA020);
    }

    private static void chick(Draw3D d, float swing, float t) {
        int yellow = 0xFFFFE048;
        d.move(0, Math.abs(swing) / 14f, 0);
        d.cube(-2.5f, 2f, -2.5f, 2.5f, 6.5f, 3f, yellow);
        leg(d, -1f, 0f, 2f, 0.7f, swing, 0xFFFF9A20);
        leg(d, 1f, 0f, 2f, 0.7f, -swing, 0xFFFF9A20);
        d.push();
        d.move(0, 6f, -1.5f).rotX((float) Math.max(0, Math.sin(t * 3)) * -14f);
        d.cube(-2f, 0, -2.4f, 2f, 4f, 1.6f, yellow);
        eyes(d, 2.2f, -2.5f, 1.1f, 0.45f);
        d.cube(-0.7f, 1f, -3.8f, 0.7f, 1.9f, -2.4f, 0xFFFF9A20);
        d.pop();
        for (int side = -1; side <= 1; side += 2) {
            d.push();
            d.move(side * 2.5f, 5.5f, 0).rotZ(side * (10f + Math.abs(swing) * 0.6f));
            d.cube(-0.4f, -3f, -1.5f, 0.4f, 0, 1.8f, 0xFFF0C828);
            d.pop();
        }
    }

    private static void snowman(Draw3D d, float t) {
        int snow = 0xFFF4F8FF;
        d.cube(-4.5f, 0, -4.5f, 4.5f, 8, 4.5f, snow);
        d.cube(-3.5f, 8, -3.5f, 3.5f, 14.5f, 3.5f, snow);
        d.cube(-3f, 14.5f, -3f, 3f, 20.5f, 3f, snow);
        eyes(d, 17.4f, 3f, 1.3f, 0.5f);
        d.cube(-0.5f, 15.7f, 3f, 0.5f, 16.7f, 7f, 0xFFFF8A1E);
        d.cube(-3.6f, 20.5f, -3.6f, 3.6f, 21.4f, 3.6f, 0xFF17171F);
        d.cube(-2.4f, 21.4f, -2.4f, 2.4f, 25.5f, 2.4f, 0xFF17171F);
        d.cube(-2.5f, 21.4f, -2.5f, 2.5f, 22.3f, 2.5f, 0xFFC4182C);
        d.cube(-3.4f, 13.4f, -3.4f, 3.4f, 14.8f, 3.4f, 0xFFC4182C);
        d.cube(2f, 12f, 2.4f, 3.4f, 14f, 3.8f, 0xFFC4182C);
        for (int i = 0; i < 3; i++) d.cube(-0.4f, 9.2f + i * 1.8f, 4.4f - i * 0.1f, 0.4f, 10f + i * 1.8f, 4.9f - i * 0.1f, 0xFF2A2A30);
        for (int side = -1; side <= 1; side += 2) {
            d.push();
            d.move(side * 3.8f, 11f, 0f).rotZ(side * (50f + (float) Math.sin(t * 3) * 6f));
            d.cube(-0.4f, 0, -0.4f, 0.4f, 7f, 0.4f, 0xFF5A3A1E);
            d.pop();
        }
    }

    private static void reindeer(Draw3D d, float swing, float t) {
        int brown = 0xFF8A5A2E;
        int dark = 0xFF6A4220;
        d.cube(-3f, 9f, -5.5f, 3f, 15f, 5.5f, brown);
        d.cube(-2.5f, 9f, -5f, 2.5f, 11f, 5f, 0xFFE8D4B0);
        d.cube(-0.1f, 11f, 5.4f, 0.1f, 12f, 8f, 0xFFF4F0E4);
        leg(d, -1.8f, -4f, 9f, 1.8f, swing, dark);
        leg(d, 1.8f, -4f, 9f, 1.8f, -swing, dark);
        leg(d, -1.8f, 4f, 9f, 1.8f, -swing, dark);
        leg(d, 1.8f, 4f, 9f, 1.8f, swing, dark);
        d.push();
        d.move(0, 14f, -4.5f).rotX(-28f);
        d.cube(-1.5f, 0, -1.5f, 1.5f, 6f, 1.5f, brown);
        d.push();
        d.move(0, 6f, 0).rotX(28f);
        d.cube(-2.4f, 0, -3f, 2.4f, 4.4f, 2.2f, brown);
        d.cube(-1.5f, 0.4f, -5.6f, 1.5f, 2.6f, -3f, 0xFFD8B890);
        d.cube(-0.9f, 1.4f, -6f, 0.9f, 2.6f, -5.5f, 0xFFE0243A);
        eyes(d, 2.6f, -3.1f, 1.5f, 0.4f);
        for (int side = -1; side <= 1; side += 2) {
            d.cube(side * 2.6f - 0.6f, 3.4f, -0.4f, side * 2.6f + 0.6f, 5.2f, 0.8f, brown);
            d.push();
            d.move(side * 2.6f, 5f, 0f).rotZ(side * 18f);
            d.cube(-0.5f, 0, -0.5f, 0.5f, 5.5f, 0.5f, 0xFFD8C8A0);
            d.cube(-0.4f, 2f, -0.4f, side * 2.6f, 2.9f, 0.4f, 0xFFD8C8A0);
            d.cube(-0.4f, 4f, -0.4f, side * 2f, 4.9f, 0.4f, 0xFFD8C8A0);
            d.pop();
        }
        d.pop();
        d.pop();
    }

    private static void penguin(Draw3D d, float swing, float t) {
        d.cube(-3.5f, 3f, -2.6f, 3.5f, 13f, 2.6f, 0xFF1C1C26);
        d.cube(-2.6f, 3.4f, 2.5f, 2.6f, 12f, 3f, 0xFFF4F4FF);
        d.cube(-3f, 13f, -3f, 3f, 18.5f, 3f, 0xFF1C1C26);
        d.cube(-2.2f, 13.6f, 2.9f, 2.2f, 16.8f, 3.2f, 0xFFF4F4FF);
        eyes(d, 15.6f, 3.2f, 1.2f, 0.45f);
        d.cube(-1f, 14.2f, 3f, 1f, 15.2f, 5f, 0xFFFF9A1E);
        d.cube(-3.1f, 17.4f, -3.1f, 3.1f, 18.7f, 3.1f, 0xFFC4182C);
        for (int side = -1; side <= 1; side += 2) {
            d.push();
            d.move(side * 3.6f, 11.5f, 0).rotZ(side * (14f + (float) Math.sin(t * 6) * 8f * (Math.abs(swing) > 1 ? 1 : 0.2f)));
            d.cube(-0.5f, -5f, -1.2f, 0.5f, 0, 1.2f, 0xFF14141C);
            d.pop();
            d.push();
            d.move(side * 1.8f, 3f, 0.8f).rotX(side * swing);
            d.cube(-1.4f, -0.3f, -2f, 1.4f, 0.3f, 2f, 0xFFFF9A1E);
            d.pop();
        }
    }

    private static void cat(Draw3D d, float swing, float t) {
        int fur = 0xFFE8761E;
        d.cube(-2.2f, 5f, -4.5f, 2.2f, 9f, 3.5f, fur);
        d.cube(-2.3f, 5f, -1.5f, 2.3f, 9.1f, 0.5f, 0xFFF4E4D0);
        leg(d, -1.2f, -3.8f, 5f, 1.6f, swing, fur);
        leg(d, 1.2f, -3.8f, 5f, 1.6f, -swing, fur);
        leg(d, -1.2f, 2.6f, 5f, 1.6f, -swing, fur);
        leg(d, 1.2f, 2.6f, 5f, 1.6f, swing, fur);
        d.push();
        d.move(0, 7.5f, 3.4f).rotX(-35f + (float) Math.sin(t * 3) * 10f);
        d.cube(-0.6f, 0, 0, 0.6f, 0.8f, 6f, fur);
        d.cube(-0.6f, 0, 4f, 0.6f, 0.8f, 6f, 0xFFF4E4D0);
        d.pop();
        d.push();
        d.move(0, 9f, -4.2f);
        d.cube(-3f, 0, -3f, 3f, 5.4f, 1.8f, fur);
        d.cube(-1.4f, 0.6f, -3.4f, 1.4f, 2.2f, -3f, 0xFFF4E4D0);
        d.cube(-0.5f, 1.8f, -3.6f, 0.5f, 2.4f, -3.2f, 0xFFFF8FB8);
        eyes(d, 3f, -3.1f, 1.4f, 0.55f);
        for (int side = -1; side <= 1; side += 2) {
            d.cube(side * 2f - 0.8f, 5.4f, -2f, side * 2f + 0.8f, 7.2f, -0.6f, fur);
        }
        d.cube(-3.1f, 5.1f, -3.1f, 3.1f, 6.1f, 1.9f, 0xFFC4182C);
        d.pop();
    }

    private static void fox(Draw3D d, float swing, float t) {
        int fur = 0xFFE5681C;
        int dark = 0xFF2A1A12;
        d.cube(-2.4f, 6f, -5f, 2.4f, 10.5f, 3.5f, fur);
        d.cube(-2.5f, 6f, -4.5f, 2.5f, 7.5f, 3f, 0xFFF4F0E4);
        leg(d, -1.3f, -4f, 6f, 1.7f, swing, dark);
        leg(d, 1.3f, -4f, 6f, 1.7f, -swing, dark);
        leg(d, -1.3f, 2.5f, 6f, 1.7f, -swing, dark);
        leg(d, 1.3f, 2.5f, 6f, 1.7f, swing, dark);
        d.push();
        d.move(0, 8f, 3.4f).rotX(-20f).rotY((float) Math.sin(t * 4) * 12f);
        d.cube(-1.6f, -1.6f, 0, 1.6f, 1.6f, 6.5f, fur);
        d.cube(-1.7f, -1.7f, 5f, 1.7f, 1.7f, 7.5f, 0xFFF8F4EC);
        d.pop();
        d.push();
        d.move(0, 10f, -4.6f);
        d.cube(-3f, 0, -3f, 3f, 5.4f, 1.8f, fur);
        d.cube(-1.5f, 0.2f, -6f, 1.5f, 2.4f, -3f, 0xFFF8F4EC);
        d.cube(-0.6f, 1.6f, -6.4f, 0.6f, 2.4f, -5.8f, dark);
        eyes(d, 3f, -3.1f, 1.5f, 0.5f);
        for (int side = -1; side <= 1; side += 2) {
            d.cube(side * 2f - 0.9f, 5.4f, -2.2f, side * 2f + 0.9f, 8f, -0.8f, fur);
            d.cube(side * 2f - 0.5f, 5.4f, -2.3f, side * 2f + 0.5f, 7f, -2.1f, dark);
        }
        d.cube(-3.1f, -0.3f, -2.9f, 3.1f, 0.9f, 1.9f, 0xFF2C7A3A);
        d.pop();
    }

    private static void dragon(Draw3D d, float swing, float t) {
        int body = 0xFF3FA64A;
        int belly = 0xFFE8D890;
        d.cube(-2.8f, 5f, -4.5f, 2.8f, 10.5f, 4f, body);
        d.cube(-2.4f, 5f, -4f, 2.4f, 6.4f, 3.6f, belly);
        leg(d, -1.8f, -3.4f, 5f, 2f, swing, 0xFF2E8038);
        leg(d, 1.8f, -3.4f, 5f, 2f, -swing, 0xFF2E8038);
        leg(d, -1.8f, 2.8f, 5f, 2f, -swing, 0xFF2E8038);
        leg(d, 1.8f, 2.8f, 5f, 2f, swing, 0xFF2E8038);
        d.push();
        d.move(0, 8.2f, 3.8f).rotX(-15f);
        for (int i = 0; i < 5; i++) {
            float sway = (float) Math.sin(t * 3 - i * 0.7f) * 9f;
            d.rotY(sway);
            float w = 1.6f - i * 0.28f;
            d.cube(-w, -w, 0, w, w, 2.4f, body);
            d.cube(-0.4f, w, 0.4f, 0.4f, w + 0.9f, 1.8f, 0xFFE0453A);
            d.move(0, 0, 2.4f);
        }
        d.pop();
        d.push();
        d.move(0, 10f, -4.4f);
        d.cube(-2.6f, 0, -2.6f, 2.6f, 4.8f, 1.8f, body);
        d.cube(-1.6f, 0.2f, -5.2f, 1.6f, 2.4f, -2.6f, 0xFF4CBA56);
        d.cube(-1.5f, 0.3f, -5.3f, -0.9f, 0.9f, -5.1f, 0xFF101014);
        d.cube(0.9f, 0.3f, -5.3f, 1.5f, 0.9f, -5.1f, 0xFF101014);
        eyes(d, 2.8f, -2.7f, 1.4f, 0.55f);
        for (int side = -1; side <= 1; side += 2) {
            d.cube(side * 1.5f - 0.5f, 4.8f, -1.6f, side * 1.5f + 0.5f, 7f, -0.6f, 0xFFE8D890);
        }
        d.pop();
        for (int side = -1; side <= 1; side += 2) {
            d.push();
            d.move(side * 2.6f, 10f, 0.4f).rotZ(side * (-22f - (float) Math.sin(t * 7) * 24f));
            for (int i = 0; i < 4; i++) {
                d.cube(side * i * 1.6f - (side > 0 ? 0 : 1.6f), -i * 0.4f, 0, side * i * 1.6f + (side > 0 ? 1.6f : 0),
                        3.8f - i * 0.5f - i * 0.4f, 0.5f, i % 2 == 0 ? 0xFFE0453A : 0xFFC03030);
            }
            d.pop();
        }
    }

    private static void elf(Draw3D d, float swing, float t) {
        int green = 0xFF2E9A4A;
        int red = 0xFFC4182C;
        d.cube(-3f, 7f, -2f, 3f, 14f, 2f, green);
        d.cube(-3.1f, 10f, -2.1f, 3.1f, 11f, 2.1f, 0xFFF2C14E);
        for (int side = -1; side <= 1; side += 2) {
            leg(d, side * 1.4f, 0f, 7f, 2.4f, side * swing, red);
            d.cube(side * 1.4f - 1.4f, 0f, -1.8f, side * 1.4f + 1.4f, 1.2f, 2.4f, 0xFF5A3A1E);
            d.push();
            d.move(side * 4f, 13f, 0).rotX(-side * swing * 0.8f);
            d.cube(-1f, -5f, -1f, 1f, 0, 1f, green);
            d.cube(-1f, -6.5f, -1f, 1f, -5f, 1f, 0xFFE8B898);
            d.pop();
        }
        d.push();
        d.move(0, 14f, 0);
        d.cube(-3.4f, 0, -3.4f, 3.4f, 6.4f, 3.4f, 0xFFE8B898);
        eyes(d, 3f, 3.4f, 1.4f, 0.5f);
        d.cube(-0.5f, 1.8f, 3.4f, 0.5f, 2.6f, 3.9f, 0xFFD89878);
        d.cube(-1.2f, 0.7f, 3.4f, 1.2f, 1.2f, 3.7f, 0xFFB04040);
        for (int side = -1; side <= 1; side += 2) {
            d.push();
            d.move(side * 3.4f, 4f, 0).rotZ(side * -35f);
            d.cube(-0.3f, 0, -0.8f, 0.3f, 3.5f, 0.8f, 0xFFE8B898);
            d.pop();
        }
        d.cube(-3.6f, 5.6f, -3.6f, 3.6f, 7f, 3.6f, 0xFFF4F4FF);
        for (int i = 0; i < 4; i++) {
            float half = 3f - i * 0.7f;
            d.cube(-half, 7f + i * 1.8f, -half, half, 8.8f + i * 1.8f, half, i % 2 == 0 ? green : red);
        }
        d.cube(-0.7f, 14.2f, -0.7f, 0.7f, 15.6f, 0.7f, 0xFFF2C14E);
        d.pop();
    }
}
