package dev.aura;

import net.minecraft.util.math.Vec3d;

import java.util.Random;

/** Новые виды неба: галактика, туманность, кровавое, луна, закат. Рисуются вокруг игрока на большом расстоянии. */
public final class Skies {
    public static final String[] NAMES = {"нет", "аврора", "чёрная дыра", "галактика", "туманность", "кровавое", "луна", "закат"};
    private static final double R = 96;

    private static Vec3d dir(Vec3d c, double az, double el, double r) {
        return new Vec3d(c.x + Math.cos(el) * Math.cos(az) * r, c.y + Math.sin(el) * r, c.z + Math.cos(el) * Math.sin(az) * r);
    }

    /** Квадрат, повёрнутый к центру. */
    private static void spot(Draw3D d, Vec3d c, double az, double el, double r, double size, int color) {
        Vec3d p = dir(c, az, el, r);
        double tx = -Math.sin(az);
        double tz = Math.cos(az);
        double ux = -Math.sin(el) * Math.cos(az);
        double uy = Math.cos(el);
        double uz = -Math.sin(el) * Math.sin(az);
        Vec3d a = p.add(-tx * size - ux * size, -uy * size, -tz * size - uz * size);
        Vec3d b = p.add(tx * size - ux * size, -uy * size, tz * size - uz * size);
        Vec3d cc = p.add(tx * size + ux * size, uy * size, tz * size + uz * size);
        Vec3d dd = p.add(-tx * size + ux * size, uy * size, -tz * size + uz * size);
        d.face(a, b, cc, dd, color, 1f);
    }

    private static void band(Draw3D d, Vec3d c, double el0, double el1, int color) {
        int n = 36;
        for (int i = 0; i < n; i++) {
            double a0 = i * Math.PI * 2 / n;
            double a1 = (i + 1) * Math.PI * 2 / n;
            d.face(dir(c, a0, el0, R), dir(c, a1, el0, R), dir(c, a1, el1, R), dir(c, a0, el1, R), color, 1f);
        }
    }

    private static void stars(Draw3D d, Vec3d c, int count, long now, int seed, int color) {
        Random random = new Random(seed);
        for (int i = 0; i < count; i++) {
            double az = random.nextDouble() * Math.PI * 2;
            double el = 0.05 + random.nextDouble() * 1.45;
            double size = 0.22 + random.nextDouble() * 0.35;
            double twinkle = 0.75 + 0.25 * Math.sin(now * 0.003 + i * 1.7);
            spot(d, c, az, el, R, size * twinkle, color);
        }
    }

    public static void draw(int type, Vec3d eye, long now) {
        Vec3d c = eye.add(0, 1.6, 0);
        Draw3D d = new Draw3D(0, 0, 0, 0);
        switch (type) {
            case 3 -> galaxy(d, c, now);
            case 4 -> nebula(d, c, now);
            case 5 -> blood(d, c, now);
            case 6 -> moon(d, c, now);
            case 7 -> sunset(d, c, now);
            default -> { }
        }
    }

    private static void galaxy(Draw3D d, Vec3d c, long now) {
        stars(d, c, 200, now, 11, 0xFFFFFFFF);
        Random random = new Random(5);
        double tilt = 0.9;
        for (int i = 0; i < 260; i++) {
            double t = random.nextDouble() * Math.PI * 2;
            double spread = (random.nextDouble() - 0.5) * 0.35;
            double x = Math.cos(t);
            double y = Math.sin(t) * Math.sin(tilt) + spread * Math.cos(tilt);
            double z = Math.sin(t) * Math.cos(tilt) - spread * Math.sin(tilt);
            if (y < 0.03) continue;
            double az = Math.atan2(z, x);
            double el = Math.asin(Math.min(1.0, y / Math.sqrt(x * x + y * y + z * z)));
            int color = i % 3 == 0 ? 0xFFB8C8FF : i % 3 == 1 ? 0xFFE0B8FF : 0xFFFFFFFF;
            spot(d, c, az, el, R - 0.2, 0.2 + random.nextDouble() * 0.3, color);
            if (i % 9 == 0) spot(d, c, az, el, R - 0.4, 4.5 + random.nextDouble() * 3, 0x228A6AFF);
        }
    }

    private static void nebula(Draw3D d, Vec3d c, long now) {
        stars(d, c, 90, now, 21, 0xFFFFFFFF);
        Random random = new Random(9);
        int[] colors = {0x30B070FF, 0x30FF70C0, 0x3070C0FF, 0x2860FFD0};
        for (int cluster = 0; cluster < 14; cluster++) {
            double az = random.nextDouble() * Math.PI * 2 + now * 0.00002;
            double el = 0.25 + random.nextDouble() * 0.9;
            int color = colors[cluster % colors.length];
            for (int puff = 0; puff < 6; puff++) {
                spot(d, c, az + (random.nextDouble() - 0.5) * 0.35, el + (random.nextDouble() - 0.5) * 0.3, R - puff * 0.05,
                        7 + random.nextDouble() * 9, color);
            }
        }
    }

    private static void blood(Draw3D d, Vec3d c, long now) {
        band(d, c, 0.0, 0.25, 0x80E01010);
        band(d, c, 0.25, 0.6, 0x55B00808);
        band(d, c, 0.6, 1.1, 0x38800606);
        band(d, c, 1.1, 1.5, 0x28500404);
        spot(d, c, 1.0, 0.7, R - 0.3, 9, 0xFFB01010);
        spot(d, c, 1.0, 0.7, R - 0.1, 14, 0x30FF3030);
        stars(d, c, 50, now, 31, 0xFFFF8080);
    }

    private static void moon(Draw3D d, Vec3d c, long now) {
        stars(d, c, 140, now, 41, 0xFFFFFFFF);
        double az = 2.2;
        double el = 0.75;
        spot(d, c, az, el, R + 0.2, 17, 0x22FFFFFF);
        spot(d, c, az, el, R, 10, 0xFFE8ECF4);
        double[][] craters = {{-0.012, 0.01, 1.8}, {0.015, -0.008, 1.4}, {0.004, 0.02, 1.0}, {-0.02, -0.015, 1.2}, {0.02, 0.016, 0.8}};
        for (double[] crater : craters) {
            spot(d, c, az + crater[0], el + crater[1], R - 0.3, crater[2], 0xFFC4C9D8);
        }
    }

    private static void sunset(Draw3D d, Vec3d c, long now) {
        band(d, c, 0.0, 0.12, 0x90FF8A30);
        band(d, c, 0.12, 0.28, 0x70FF5A8A);
        band(d, c, 0.28, 0.5, 0x50803CC8);
        band(d, c, 0.5, 0.85, 0x30202080);
        spot(d, c, 0.5, 0.06, R - 0.3, 8, 0xFFFFD27A);
        spot(d, c, 0.5, 0.06, R - 0.1, 14, 0x40FFB040);
    }
}
