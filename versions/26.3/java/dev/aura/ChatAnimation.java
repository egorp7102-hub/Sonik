package dev.aura;

import net.minecraft.network.chat.Component;

/** Holds the most recent chat line so Aura can animate its arrival. */
public final class ChatAnimation {
    private static String message = "";
    private static long startedAt;
    private ChatAnimation() {}

    public static void onMessage(Component component) {
        if (AuraClient.config == null || !AuraClient.config.smoothChat || component == null) return;
        message = component.getString();
        startedAt = System.nanoTime();
    }

    public static String message() {
        return message;
    }

    public static float progress() {
        if (message.isEmpty() || startedAt == 0L) return 0.0F;
        float t = (System.nanoTime() - startedAt) / 1_000_000_000.0F;
        return Math.max(0.0F, Math.min(1.0F, t / 0.45F));
    }

    public static float alpha() {
        float t = progress();
        if (t >= 1.0F) return 0.0F;
        return t < 0.18F ? t / 0.18F : (1.0F - t) * 1.22F;
    }

    public static int offset() {
        return Math.round((1.0F - progress()) * 12.0F);
    }
}
