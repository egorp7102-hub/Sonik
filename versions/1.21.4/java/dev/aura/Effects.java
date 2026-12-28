package dev.aura;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.item.ItemStack;

/** Локальные экранные эффекты, реализованные через поддерживаемый HUD API 1.21.4. */
public final class Effects {
    public static int punchTicks;
    private static int pickupFlash;
    private static int previousItems = -1;
    private Effects() {}

    public static void tick(MinecraftClient client) {
        if (pickupFlash > 0) pickupFlash--;
        if (client.player == null) {
            previousItems = -1;
            return;
        }
        int count = 0;
        for (int i = 0; i < client.player.getInventory().size(); i++) {
            ItemStack stack = client.player.getInventory().getStack(i);
            count += stack.getCount();
        }
        if (AuraClient.config.pickupFlash && previousItems >= 0 && count > previousItems
                && client.currentScreen == null) pickupFlash = 6;
        previousItems = count;
        if (punchTicks > 0) punchTicks--;
    }

    public static void overlay(DrawContext context) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null) return;
        int w = context.getScaledWindowWidth();
        int h = context.getScaledWindowHeight();
        int hurt = AuraClient.config.hurtEdge ? client.player.hurtTime * 12 : 0;
        drawEdges(context, w, h, 0xE01828, Math.max(hurt, pickupFlash * 8));
    }

    private static void drawEdges(DrawContext context, int w, int h, int rgb, int strength) {
        strength = Math.max(0, Math.min(220, strength));
        for (int i = 0; i < 6; i++) {
            int alpha = strength * (6 - i) / 6;
            int color = (alpha << 24) | rgb;
            int inset = i * 4;
            context.fill(inset, inset, w - inset, inset + 4, color);
            context.fill(inset, h - inset - 4, w - inset, h - inset, color);
            context.fill(inset, inset + 4, inset + 4, h - inset - 4, color);
            context.fill(w - inset - 4, inset + 4, w - inset, h - inset - 4, color);
        }
    }
}
