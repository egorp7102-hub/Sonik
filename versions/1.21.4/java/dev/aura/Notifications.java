package dev.aura;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.text.Text;

/** Локальные уведомления Aura для Minecraft 1.21.4. */
public final class Notifications {
    private static String message = "";
    private static int ticksLeft;
    private static int totalTicks = 60;

    private Notifications() {
    }

    public static void show(MinecraftClient client, String text) {
        if (client == null || AuraClient.config == null || !AuraClient.config.notifications) {
            clear();
            return;
        }
        message = text == null ? "" : text;
        if (message.isEmpty()) {
            clear();
            return;
        }
        totalTicks = 60;
        ticksLeft = totalTicks;
    }

    public static void tick(MinecraftClient client) {
        if (AuraClient.config == null || !AuraClient.config.notifications) {
            clear();
            return;
        }
        if (ticksLeft > 0 && client != null && !client.isPaused()) {
            ticksLeft--;
            if (ticksLeft == 0) message = "";
        }
    }

    public static void render(DrawContext context) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client == null || client.player == null || AuraClient.config == null
                || !AuraClient.config.notifications || ticksLeft <= 0 || message.isEmpty()) {
            return;
        }

        int age = totalTicks - ticksLeft;
        float fadeIn = Math.min(1.0f, age / 6.0f);
        float fadeOut = Math.min(1.0f, ticksLeft / 8.0f);
        int alpha = Math.max(0, Math.min(255,
                Math.round(255.0f * Math.min(fadeIn, fadeOut))));
        if (alpha <= 0) return;

        int width = Math.min(260, client.textRenderer.getWidth(message) + 34);
        int slide = Math.round((1.0f - alpha / 255.0f) * 14.0f);
        int x = client.getWindow().getScaledWidth() - width - 10 + slide;
        int y = 10;
        context.fill(x, y, x + width, y + 30, withAlpha(0xE6151228, alpha));
        context.fill(x, y, x + 3, y + 30, withAlpha(0xFF8A68FF, alpha));
        context.drawText(client.textRenderer, Text.literal("AURA"), x + 10, y + 5,
                withAlpha(0xFFB9A8FF, alpha), false);
        context.drawText(client.textRenderer, Text.literal(message), x + 10, y + 16,
                withAlpha(0xFFFFFFFF, alpha), false);
    }

    private static void clear() {
        message = "";
        ticksLeft = 0;
        totalTicks = 0;
    }

    private static int withAlpha(int color, int alpha) {
        int originalAlpha = (color >>> 24) & 0xFF;
        int combinedAlpha = originalAlpha * alpha / 255;
        return (color & 0x00FFFFFF) | (combinedAlpha << 24);
    }
}
