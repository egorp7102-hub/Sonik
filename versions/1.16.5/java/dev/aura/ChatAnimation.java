package dev.aura;

/** Small easing state for the local chat-entry animation. */
public final class ChatAnimation {
    private static float offset;
    private static long lastNanos = System.nanoTime();
    private ChatAnimation() {}

    public static void onMessage() {
        if (AuraClient.config != null && AuraClient.config.smoothChat) offset = 7.0F;
    }

    public static float updateOffset() {
        long now = System.nanoTime();
        float elapsed = Math.min(0.1F, (now - lastNanos) / 1000000000.0F);
        lastNanos = now;
        float easing = 1.0F - (float) Math.exp(-elapsed * 15.0F);
        offset += (0.0F - offset) * easing;
        if (Math.abs(offset) < 0.05F) offset = 0.0F;
        return offset;
    }
}
