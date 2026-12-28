package dev.aura;

import net.minecraft.client.gui.DrawContext;

/** Лёгкий предпросмотр косметики для версии 1.21.4 без новых render-state API. */
public final class Skin3D {
    private Skin3D() {}

    public static float yawFor(int mouseX, int centerX, int screenWidth) {
        return Math.max(-1.0f, Math.min(1.0f, (mouseX - centerX) / (float) Math.max(1, screenWidth / 2)));
    }

    public static void draw(DrawContext context, int centerX, int top, int unit, float yaw) {
        int shift = Math.round(yaw * unit * 2);
        int skin = 0xFFD6A77A;
        int cloth = 0xFF6B55B8;
        int dark = 0xFF28243D;
        // Голова
        context.fill(centerX - 4 * unit + shift, top, centerX + 4 * unit + shift,
                top + 8 * unit, skin);
        context.fill(centerX - 4 * unit + shift, top + 5 * unit,
                centerX + 4 * unit + shift, top + 6 * unit, dark);
        // Туловище и руки
        context.fill(centerX - 4 * unit, top + 9 * unit, centerX + 4 * unit,
                top + 21 * unit, cloth);
        context.fill(centerX - 7 * unit, top + 9 * unit, centerX - 4 * unit,
                top + 20 * unit, skin);
        context.fill(centerX + 4 * unit, top + 9 * unit, centerX + 7 * unit,
                top + 20 * unit, skin);
        // Ноги и обувь
        context.fill(centerX - 4 * unit, top + 21 * unit, centerX - unit / 2,
                top + 31 * unit, dark);
        context.fill(centerX + unit / 2, top + 21 * unit, centerX + 4 * unit,
                top + 31 * unit, dark);
        context.fill(centerX - 4 * unit, top + 29 * unit, centerX - unit / 2,
                top + 32 * unit, 0xFF171521);
        context.fill(centerX + unit / 2, top + 29 * unit, centerX + 4 * unit,
                top + 32 * unit, 0xFF171521);
    }
}
