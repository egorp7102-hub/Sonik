package dev.aura;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import org.lwjgl.glfw.GLFW;
import net.minecraft.sound.SoundEvents;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Map;

/** Клавиатура и мышь на экране: нажатая кнопка загорается. */
public final class KeyViz {
    private static final int GLOW = 0x8A5CFF;
    private static final int EDGE = 0xFFE8E4FF;
    private static final Map<Integer, Float> LEVEL = new HashMap<>();
    private static final ArrayDeque<Long> CLICKS = new ArrayDeque<>();
    private static boolean leftWas;
    private static long last;
    private static final boolean[] KEY_WAS_DOWN = new boolean[GLFW.GLFW_KEY_LAST + 1];
    private static final boolean[] MOUSE_WAS_DOWN = new boolean[GLFW.GLFW_MOUSE_BUTTON_LAST + 1];

    /**
     * Проверяет клавиатуру и мышь независимо от видимости HUD.
     * Один звук на один тик даже при одновременном нажатии нескольких клавиш.
     */
    public static void tick(MinecraftClient client) {
        if (client == null) return;
        boolean inGame = client.player != null && client.currentScreen == null;
        if (!inGame) {
            java.util.Arrays.fill(KEY_WAS_DOWN, false);
            java.util.Arrays.fill(MOUSE_WAS_DOWN, false);
            return;
        }

        long window = client.getWindow().getHandle();
        boolean newlyPressed = false;
        for (int key = 0; key <= GLFW.GLFW_KEY_LAST; key++) {
            boolean down = GLFW.glfwGetKey(window, key) == GLFW.GLFW_PRESS;
            if (down && !KEY_WAS_DOWN[key]) newlyPressed = true;
            KEY_WAS_DOWN[key] = down;
        }
        for (int button = 0; button <= GLFW.GLFW_MOUSE_BUTTON_LAST; button++) {
            boolean down = GLFW.glfwGetMouseButton(window, button) == GLFW.GLFW_PRESS;
            if (down && !MOUSE_WAS_DOWN[button]) newlyPressed = true;
            MOUSE_WAS_DOWN[button] = down;
        }

        Config config = AuraClient.config;
        if (newlyPressed && config != null && config.keySounds) {
            int step = Math.max(1, Math.min(5, config.keySoundVolume));
            float volume = step * 0.1f;
            client.player.playSound(SoundEvents.UI_BUTTON_CLICK.value(), volume, 1.35f);
        }
    }

    private static final int[][] ROWS = {
            {GLFW.GLFW_KEY_ESCAPE, GLFW.GLFW_KEY_1, GLFW.GLFW_KEY_2, GLFW.GLFW_KEY_3, GLFW.GLFW_KEY_4, GLFW.GLFW_KEY_5},
            {GLFW.GLFW_KEY_TAB, GLFW.GLFW_KEY_Q, GLFW.GLFW_KEY_W, GLFW.GLFW_KEY_E, GLFW.GLFW_KEY_R, GLFW.GLFW_KEY_T},
            {GLFW.GLFW_KEY_CAPS_LOCK, GLFW.GLFW_KEY_A, GLFW.GLFW_KEY_S, GLFW.GLFW_KEY_D, GLFW.GLFW_KEY_F, GLFW.GLFW_KEY_G},
            {GLFW.GLFW_KEY_LEFT_SHIFT, GLFW.GLFW_KEY_Z, GLFW.GLFW_KEY_X, GLFW.GLFW_KEY_C, GLFW.GLFW_KEY_V, GLFW.GLFW_KEY_B},
    };
    private static final String[] FIRST = {"Esc", "Tab", "Caps", "Shift"};
    private static final int[] FIRST_W = {26, 30, 34, 40};
    private static final int KEY = 20;
    private static final int GAP = 2;

    public static final int WIDTH = 40 + 5 * (KEY + GAP) + 14 + 56;
    public static final int HEIGHT = 5 * (KEY + GAP);

    public static int[] draw(DrawContext context, MinecraftClient client) {
        long now = System.currentTimeMillis();
        float dt = Math.min(0.1f, (now - last) / 1000f);
        last = now;
        long window = client.getWindow().getHandle();
        boolean live = client.currentScreen == null;

        // Общая подложка объединяет клавиши и мышь в одну аккуратную HUD-панель.
        Island.pill(context, -4, -4, WIDTH + 8, HEIGHT + 8, 0xA00A0714);
        context.fill(1, -3, WIDTH - 1, -2, 0x70C8A8FF);
        context.fill(-3, 1, -2, HEIGHT - 1, 0x409B78FF);

        for (int row = 0; row < ROWS.length; row++) {
            int x = 0;
            int y = row * (KEY + GAP);
            for (int i = 0; i < ROWS[row].length; i++) {
                int code = ROWS[row][i];
                int w = i == 0 ? FIRST_W[row] : KEY;
                String label = i == 0 ? FIRST[row] : GLFW.glfwGetKeyName(code, 0) == null ? "?" : GLFW.glfwGetKeyName(code, 0).toUpperCase();
                cell(context, client, x, y, w, label, down(window, code, live), code, dt);
                x += w + GAP;
            }
        }
        int y = 4 * (KEY + GAP);
        cell(context, client, 0, y, 26, "Ctrl", down(window, GLFW.GLFW_KEY_LEFT_CONTROL, live), 1001, dt);
        cell(context, client, 28, y, 26, "Alt", down(window, GLFW.GLFW_KEY_LEFT_ALT, live), 1002, dt);
        cell(context, client, 56, y, 88, "", down(window, GLFW.GLFW_KEY_SPACE, live), 1003, dt);

        mouse(context, client, window, live, 40 + 5 * (KEY + GAP) + 14, dt, now);
        return new int[]{WIDTH, HEIGHT};
    }

    private static boolean down(long window, int code, boolean live) {
        return live && GLFW.glfwGetKey(window, code) == GLFW.GLFW_PRESS;
    }

    private static float level(int id, boolean pressed, float dt) {
        float v = LEVEL.getOrDefault(id, 0f);
        v = pressed ? Math.min(1f, v + dt * 14f) : Math.max(0f, v - dt * 5f);
        LEVEL.put(id, v);
        return v;
    }

    private static void cell(DrawContext c, MinecraftClient client, int x, int y, int w, String label,
                             boolean pressed, int id, float dt) {
        float v = level(id, pressed, dt);
        box(c, x, y, w, KEY, v);
        if (!label.isEmpty()) {
            int color = v > 0.5f ? 0xFF14101F : 0xFFFFFFFF;
            c.drawCenteredTextWithShadow(client.textRenderer, label, x + w / 2, y + 6, color);
        }
    }

    /** Рамка с мягким свечением, при нажатии заливается светлым. */
    private static void box(DrawContext c, int x, int y, int w, int h, float v) {
        if (v > 0.02f) {
            int ga = (int) (v * 70);
            c.fill(x - 2, y - 1, x + w + 2, y + h + 1, (ga << 24) | GLOW);
            c.fill(x - 1, y - 2, x + w + 1, y + h + 2, (ga << 24) | GLOW);
        }
        int fillA = 0x50 + (int) (v * (0xE6 - 0x50));
        int fillRgb = mixRgb(0x0C0A18, 0xF4EEFF, v);
        Island.pill(c, x, y, w, h, (fillA << 24) | fillRgb);
        int edge = (0xFF << 24) | mixRgb(0xB9B3D6, 0xFFFFFF, v);
        c.fill(x + 2, y, x + w - 2, y + 1, edge);
        c.fill(x + 2, y + h - 1, x + w - 2, y + h, edge);
        c.fill(x, y + 2, x + 1, y + h - 2, edge);
        c.fill(x + w - 1, y + 2, x + w, y + h - 2, edge);
        c.fill(x + 1, y + 1, x + 2, y + 2, edge);
        c.fill(x + w - 2, y + 1, x + w - 1, y + 2, edge);
        c.fill(x + 1, y + h - 2, x + 2, y + h - 1, edge);
        c.fill(x + w - 2, y + h - 2, x + w - 1, y + h - 1, edge);
    }

    private static int mixRgb(int a, int b, float t) {
        int r = (int) (((a >> 16) & 255) * (1 - t) + ((b >> 16) & 255) * t);
        int g = (int) (((a >> 8) & 255) * (1 - t) + ((b >> 8) & 255) * t);
        int bl = (int) ((a & 255) * (1 - t) + (b & 255) * t);
        return (r << 16) | (g << 8) | bl;
    }

    private static void mouse(DrawContext c, MinecraftClient client, long window, boolean live, int x, float dt, long now) {
        boolean left = live && GLFW.glfwGetMouseButton(window, GLFW.GLFW_MOUSE_BUTTON_LEFT) == GLFW.GLFW_PRESS;
        boolean right = live && GLFW.glfwGetMouseButton(window, GLFW.GLFW_MOUSE_BUTTON_RIGHT) == GLFW.GLFW_PRESS;
        boolean mid = live && GLFW.glfwGetMouseButton(window, GLFW.GLFW_MOUSE_BUTTON_MIDDLE) == GLFW.GLFW_PRESS;
        if (left && !leftWas) CLICKS.add(now);
        leftWas = left;
        while (!CLICKS.isEmpty() && now - CLICKS.peekFirst() > 1000) CLICKS.pollFirst();

        float l = level(2001, left, dt);
        float r = level(2002, right, dt);
        float m = level(2003, mid, dt);
        int w = 56;
        int h = 78;
        int half = w / 2;
        box(c, x, 0, half - 1, 34, l);
        box(c, x + half + 1, 0, half - 1, 34, r);
        box(c, x, 36, w, h - 36, 0f);
        box(c, x + half - 4, 8, 8, 18, m);
        c.drawCenteredTextWithShadow(client.textRenderer, CLICKS.size() + " CPS", x + half, h + 4, 0xFFB9B3D6);
    }
}
