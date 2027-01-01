package dev.aura;

import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.gui.DrawContext;

import java.util.ArrayDeque;

/** Свои фоны главного меню и свой курсор в меню. */
public final class MenuFx {
    private static final String[] ARROW = {
            "#        ", "##       ", "#o#      ", "#oo#     ", "#ooo#    ", "#oooo#   ", "#ooooo#  ",
            "#oooooo# ", "#oooo####", "#oo#o#   ", "#o# #o#  ", "##  #o#  ", "     ##  "};
    private static final int[] CURSOR_COLORS = {0x9B4DFF, 0xFFFFFF, 0xFFC928};
    private static final ArrayDeque<int[]> TRAIL = new ArrayDeque<>();

    private MenuFx() {
    }

    public static void register() {
        ScreenEvents.AFTER_INIT.register((client, screen, width, height) ->
                ScreenEvents.afterRender(screen).register((s, context, mouseX, mouseY, tickDelta) ->
                        cursor(context, mouseX, mouseY)));
    }

    private static void cursor(DrawContext context, int x, int y) {
        int kind = AuraClient.config.cursorFx;
        if (kind <= 0) return;
        int rgb = CURSOR_COLORS[Math.floorMod(kind - 1, CURSOR_COLORS.length)];
        TRAIL.addFirst(new int[]{x, y});
        while (TRAIL.size() > 14) TRAIL.removeLast();
        int i = 0;
        for (int[] p : TRAIL) {
            int alpha = 150 - i * 10;
            int size = i < 5 ? 2 : 1;
            if (i > 1 && alpha > 0) context.fill(p[0], p[1], p[0] + size, p[1] + size, (alpha << 24) | rgb);
            i++;
        }
        for (int row = 0; row < ARROW.length; row++) {
            for (int col = 0; col < ARROW[row].length(); col++) {
                char ch = ARROW[row].charAt(col);
                if (ch == ' ') continue;
                int color = 0xFF000000 | (ch == '#' ? 0x14081F : rgb);
                context.fill(x + col, y + row, x + col + 1, y + row + 1, color);
            }
        }
    }

    /** Новогодний снег и салюты поверх фона. */
    public static void festive(DrawContext context, int width, int height) {
        if (!AuraClient.config.festiveMenu) return;
        long now = System.currentTimeMillis();
        int w = Math.max(1, width);
        int h = Math.max(1, height);
        for (int i = 0; i < 70; i++) {
            int y = Math.floorMod((int) (i * 61 + now / 1000.0 * (16 + i % 4 * 8)), h);
            int x = Math.floorMod((int) (i * 103 + Math.sin(now / 800.0 + i) * 10), w);
            int size = i % 5 == 0 ? 2 : 1;
            context.fill(x, y, x + size, y + size, 0xB0FFFFFF);
        }
        int[] colors = {0xFF5060, 0xFFD040, 0x60E0FF, 0xC080FF, 0x70FF90};
        for (int k = 0; k < 3; k++) {
            long time = now + k * 870L;
            long shot = time / 2600;
            float t = (time % 2600) / 1600f;
            if (t >= 1f) continue;
            int cx = (int) (w * (0.08 + Math.floorMod(shot * 37 + k * 29, 85L) / 100.0));
            int cy = (int) (h * (0.08 + Math.floorMod(shot * 53 + k * 11, 30L) / 100.0));
            int rgb = colors[(int) Math.floorMod(shot + k, (long) colors.length)];
            int alpha = (int) (255 * (1f - t));
            if (alpha < 8) continue;
            double radius = Math.sqrt(t) * Math.min(w, h) * 0.16;
            for (int i = 0; i < 28; i++) {
                double a = i * Math.PI / 14;
                double r = radius * (i % 2 == 0 ? 1.0 : 0.65);
                int x = cx + (int) (Math.cos(a) * r);
                int y = cy + (int) (Math.sin(a) * r + t * t * 22);
                context.fill(x, y, x + 2, y + 2, (alpha << 24) | rgb);
            }
        }
    }

    /** Рисует выбранный фон. false значит оставить обычный. */
    public static boolean background(DrawContext context, int width, int height) {
        int kind = AuraClient.config.menuBackground;
        if (kind <= 0) return false;
        long now = System.currentTimeMillis();
        int w = Math.max(1, width);
        int h = Math.max(1, height);
        if (kind == 1) {
            context.fillGradient(0, 0, width, height, 0xFF14264A, 0xFF050A18);
            for (int i = 0; i < 120; i++) {
                int speed = 18 + i % 5 * 9;
                int y = Math.floorMod((int) (i * 53 + now / 1000.0 * speed), h);
                int x = Math.floorMod((int) (i * 97 + Math.sin(now / 900.0 + i) * 12), w);
                int size = i % 7 == 0 ? 3 : (i % 3 == 0 ? 2 : 1);
                context.fill(x, y, x + size, y + size, 0xCCFFFFFF);
            }
            context.fill(0, height - 6, width, height, 0xFFDDE8FF);
        } else if (kind == 2) {
            context.fillGradient(0, 0, width, height, 0xFF05030F, 0xFF120828);
            for (int i = 0; i < 160; i++) {
                int x = Math.floorMod(i * 131 + i * i * 7, w);
                int y = Math.floorMod(i * 89 + i * i * 3, h);
                int alpha = 90 + (int) (150 * (0.5 + 0.5 * Math.sin(now / 500.0 + i * 2.3)));
                context.fill(x, y, x + 1, y + 1, (alpha << 24) | 0xE6D0FF);
            }
            long t = now % 5000;
            if (t < 900) {
                int sx = (int) (width * 0.15 + t * 0.35);
                int sy = (int) (height * 0.1 + t * 0.14);
                for (int i = 0; i < 24; i++) {
                    context.fill(sx - i * 3, sy - i, sx - i * 3 + 3, sy - i + 1, ((240 - i * 10) << 24) | 0xFFFFFF);
                }
            }
        } else {
            context.fillGradient(0, 0, width, height / 2, 0xFF24104A, 0xFFB0406A);
            context.fillGradient(0, height / 2, width, height, 0xFFE0704A, 0xFF1A0A1E);
            int cx = width * 3 / 4;
            int cy = height / 2;
            int r = Math.max(20, height / 9);
            for (int dy = -r; dy <= 0; dy++) {
                int half = (int) Math.sqrt(r * r - dy * dy);
                context.fill(cx - half, cy + dy, cx + half, cy + dy + 1, 0xFFFFD27A);
            }
        }
        return true;
    }
}
