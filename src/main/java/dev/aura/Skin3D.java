package dev.aura;

import net.minecraft.client.gui.DrawContext;

import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;

/** Объёмная фигурка игрока для меню: коробки с текстурой скина, поворачиваются вокруг вертикальной оси. Только 2D-заливка, без API рендера игры. */
public final class Skin3D {
    private Skin3D() {
    }

    private static final class Box {
        final double px, pz, y0, w, h, d, g;
        final int u, v;
        final boolean overlay;
        final int solid; // 0 = текстура, иначе цвет
        double depth;

        Box(double px, double pz, double y0, double w, double h, double d, double g, int u, int v, boolean overlay, int solid) {
            this.px = px;
            this.pz = pz;
            this.y0 = y0;
            this.w = w;
            this.h = h;
            this.d = d;
            this.g = g;
            this.u = u;
            this.v = v;
            this.overlay = overlay;
            this.solid = solid;
        }
    }

    /** cx это середина, top верх головы, u пикселей на единицу модели, yaw в градусах. */
    public static void draw(DrawContext c, int cx, int top, int u, float yaw) {
        Config cfg = AuraClient.config;
        BufferedImage img = TitleSkin.skin();
        boolean modern = img != null && img.getHeight() >= 64;
        double rad = Math.toRadians(yaw);
        double cos = Math.cos(rad);
        double sin = Math.sin(rad);

        // тень под ногами
        c.fill(cx - 7 * u, top + 32 * u + 1, cx + 7 * u, top + 32 * u + 1 + Math.max(2, u), 0x55000000);
        // свечение ауры
        if (cfg.cosmetic == 2) {
            c.fill(cx - 9 * u, top - 3 * u, cx + 9 * u, top + 33 * u, 0x228A5CFF);
            c.fill(cx - 7 * u, top - 2 * u, cx + 7 * u, top + 32 * u, 0x308A5CFF);
        }

        List<Box> boxes = new ArrayList<>();
        if (cfg.wings > 0) {
            int col = TitleSkin.WING_COL[cfg.wings % TitleSkin.WING_COL.length];
            boxes.add(new Box(-6.5, -3.2, 7, 8, 11, 0.8, 0, 0, 0, false, col));
            boxes.add(new Box(6.5, -3.2, 7, 8, 11, 0.8, 0, 0, 0, false, col));
        }
        if (cfg.cape > 0) {
            boxes.add(new Box(0, -2.6, 8, 8, 14, 0.8, 0, 0, 0, false, TitleSkin.CAPE_COL[cfg.cape % TitleSkin.CAPE_COL.length]));
        }
        if (img != null) {
            addPart(boxes, 0, 0, 0, 8, 8, 8, 0, 0, 32, 0, true);
            addPart(boxes, 0, 0, 8, 8, 12, 4, 16, 16, 16, 32, true);
            addPart(boxes, -6, 0, 8, 4, 12, 4, 40, 16, 40, 32, true);
            addPart(boxes, 6, 0, 8, 4, 12, 4, modern ? 32 : 40, modern ? 48 : 16, 48, 48, modern);
            addPart(boxes, -2, 0, 20, 4, 12, 4, 0, 16, 0, 32, true);
            addPart(boxes, 2, 0, 20, 4, 12, 4, modern ? 16 : 0, modern ? 48 : 16, 0, 48, modern);
        } else {
            boxes.add(new Box(0, 0, 0, 8, 32, 4, 0, 0, 0, false, 0xFF8A5CFF));
        }
        if (cfg.hat > 0) {
            int col = TitleSkin.HAT_COL[cfg.hat % TitleSkin.HAT_COL.length];
            boxes.add(new Box(0, 0, -1, 10, 1, 10, 0, 0, 0, false, col));
            boxes.add(new Box(0, 0, -3, 8, 2, 8, 0, 0, 0, false, col));
        }
        if (cfg.cosmetic == 1) {
            double y = cfg.hat > 0 ? -5 : -3;
            int gold = 0xFFFFE27A;
            boxes.add(new Box(0, 3.5, y, 7, 0.7, 0.8, 0, 0, 0, false, gold));
            boxes.add(new Box(0, -3.5, y, 7, 0.7, 0.8, 0, 0, 0, false, gold));
            boxes.add(new Box(3.5, 0, y, 0.8, 0.7, 7, 0, 0, 0, false, gold));
            boxes.add(new Box(-3.5, 0, y, 0.8, 0.7, 7, 0, 0, 0, false, gold));
        }
        if (cfg.petType > 0) {
            int col = TitleSkin.PET_COL[cfg.petType % TitleSkin.PET_COL.length];
            boxes.add(new Box(12, 3, 27, 5, 5, 7, 0, 0, 0, false, col));
            boxes.add(new Box(12, 7, 24.5, 4, 4, 4, 0, 0, 0, false, col));
        }

        for (Box b : boxes) b.depth = -b.px * sin + b.pz * cos;
        boxes.sort((a, b) -> Double.compare(a.depth, b.depth));
        for (Box b : boxes) drawBox(c, img, b, cx, top, u, cos, sin);
    }

    private static void addPart(List<Box> boxes, double px, double pz, double y0, double w, double h, double d,
                                int u, int v, int ou, int ov, boolean overlay) {
        boxes.add(new Box(px, pz, y0, w, h, d, 0, u, v, false, 0));
        if (overlay) boxes.add(new Box(px, pz, y0, w, h, d, 0.5, ou, ov, true, 0));
    }

    private static void drawBox(DrawContext c, BufferedImage img, Box b, int cx, int top, int u, double cos, double sin) {
        double hw = b.w / 2 + b.g, hd = b.d / 2 + b.g;
        double y0 = b.y0 - b.g, h = b.h + 2 * b.g;
        double xl = b.px - hw, xr = b.px + hw, zf = b.pz + hd, zb = b.pz - hd;
        // нормаль +z (перед)
        if (cos > 0.001) face(c, img, b, cx, top, u, cos, sin, xl, zf, xr, zf, y0, h, b.u + (int) b.d, b.v + (int) b.d, (int) b.w, 1.0);
        // нормаль -z (спина)
        if (cos < -0.001) face(c, img, b, cx, top, u, cos, sin, xr, zb, xl, zb, y0, h, b.u + 2 * (int) b.d + (int) b.w, b.v + (int) b.d, (int) b.w, 0.8);
        // нормаль +x (левая сторона персонажа): z от переда к спине
        if (-sin > 0.001) face(c, img, b, cx, top, u, cos, sin, xr, zf, xr, zb, y0, h, b.u + (int) b.d + (int) b.w, b.v + (int) b.d, (int) b.d, 0.7);
        // нормаль -x (правая сторона): z от спины к переду
        if (sin > 0.001) face(c, img, b, cx, top, u, cos, sin, xl, zb, xl, zf, y0, h, b.u, b.v + (int) b.d, (int) b.d, 0.7);
    }

    /** Грань от точки A к точке B (локальные x, z), texel i идёт от A к B. */
    private static void face(DrawContext c, BufferedImage img, Box b, int cx, int top, int u, double cos, double sin,
                             double ax, double az, double bx, double bz, double y0, double h,
                             int sx, int sy, int fw, double shade) {
        if (b.solid != 0) {
            int x0 = cx + (int) Math.round((ax * cos + az * sin) * u);
            int x1 = cx + (int) Math.round((bx * cos + bz * sin) * u);
            int ya = top + (int) Math.round(y0 * u);
            int yb = top + (int) Math.round((y0 + h) * u);
            if (x0 == x1) x1 = x0 + 1;
            c.fill(Math.min(x0, x1), ya, Math.max(x0, x1), Math.max(yb, ya + 1), shadeColor(b.solid, shade));
            return;
        }
        if (img == null) return;
        int fh = (int) Math.round(b.h);
        if (sx < 0 || sy < 0 || sx + fw > img.getWidth() || sy + fh > img.getHeight()) return;
        for (int i = 0; i < fw; i++) {
            double t0 = i / (double) fw, t1 = (i + 1) / (double) fw;
            double lx0 = ax + (bx - ax) * t0, lz0 = az + (bz - az) * t0;
            double lx1 = ax + (bx - ax) * t1, lz1 = az + (bz - az) * t1;
            int x0 = cx + (int) Math.round((lx0 * cos + lz0 * sin) * u);
            int x1 = cx + (int) Math.round((lx1 * cos + lz1 * sin) * u);
            if (x0 == x1) continue;
            int xa = Math.min(x0, x1), xb = Math.max(x0, x1);
            for (int j = 0; j < fh; j++) {
                int argb = img.getRGB(sx + i, sy + j);
                if (b.overlay && (argb >>> 24) < 40) continue;
                int ya = top + (int) Math.round((y0 + h * j / fh) * u);
                int yb = top + (int) Math.round((y0 + h * (j + 1) / fh) * u);
                if (yb <= ya) continue;
                c.fill(xa, ya, xb, yb, shadeColor(0xFF000000 | (argb & 0xFFFFFF), shade));
            }
        }
    }

    private static int shadeColor(int argb, double s) {
        int r = (int) (((argb >> 16) & 0xFF) * s);
        int g = (int) (((argb >> 8) & 0xFF) * s);
        int bl = (int) ((argb & 0xFF) * s);
        return 0xFF000000 | (r << 16) | (g << 8) | bl;
    }

    /** Поворот от положения мыши с лёгким покачиванием. */
    public static float yawFor(int mouseX, int cx, int screenW) {
        double k = Math.max(-1.0, Math.min(1.0, (mouseX - cx) / (screenW / 2.0)));
        return (float) (k * 55.0 + Math.sin(System.currentTimeMillis() / 900.0) * 10.0);
    }
}
