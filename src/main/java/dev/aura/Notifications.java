package dev.aura;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.text.Text;

/** Локальные уведомления Aura с настраиваемой длительностью. */
public final class Notifications {
    private static String message = "";
    private static int ticksLeft;
    private static int totalTicks;

    private Notifications() {
    }

    public static void show(MinecraftClient client, String text) {
        if (client == null || AuraClient.config == null || !AuraClient.config.notifications) return;
        message = text == null ? "" : text;
        totalTicks = switch (Math.max(0, Math.min(2, AuraClient.config.notificationDuration))) {
            case 0 -> 40;
            case 2 -> 100;
            default -> 60;
        };
        ticksLeft = totalTicks;
    }

    public static void tick(MinecraftClient client) {
        if (ticksLeft > 0 && client != null && !client.isPaused()) {
            ticksLeft--;
        }
    }

    public static void render(DrawContext context) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client == null || client.player == null || ticksLeft <= 0 || message.isEmpty()) return;

        int width = Math.min(260, client.textRenderer.getWidth(message) + 34);
        int x = client.getWindow().getScaledWidth() - width - 10;
        int y = 10;
        context.fill(x, y, x + width, y + 30, 0xE6151228);
        context.fill(x, y, x + 3, y + 30, 0xFF8A68FF);
        context.drawText(client.textRenderer, Text.literal("AURA"), x + 10, y + 5, 0xFFB9A8FF, false);
        context.drawText(client.textRenderer, Text.literal(message), x + 10, y + 16, 0xFFFFFFFF, false);
    }
}
