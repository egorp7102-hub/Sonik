package dev.aura;

import net.minecraft.client.MinecraftClient;
import net.minecraft.text.Text;

/** Если FPS долго ниже порога, клиент сам отключает тяжёлые эффекты. Меню, HUD и косметика остаются. */
public final class AutoFps {
    private AutoFps() {
    }

    public static final int[] LIMITS = {30, 45, 60, 90};
    private static int ticks;
    private static int low;
    private static int high;
    private static boolean lite;

    /** true, пока включён облегчённый режим. */
    public static boolean lite() {
        return lite && AuraClient.config.autoFps;
    }

    public static void tick(MinecraftClient client) {
        Config c = AuraClient.config;
        if (!c.autoFps || client.world == null || client.player == null) {
            lite = false;
            ticks = low = high = 0;
            return;
        }
        if (++ticks < 20) return;
        ticks = 0;
        int limit = LIMITS[Math.max(0, Math.min(LIMITS.length - 1, c.autoFpsLimit))];
        int fps = client.getCurrentFps();
        if (!lite) {
            low = fps < limit ? low + 1 : 0;
            if (low >= 3) {
                lite = true;
                low = high = 0;
                note(client, "Aura: FPS низкий, тяжёлые эффекты отключены");
            }
        } else {
            // возвращаем эффекты только если FPS с запасом выше порога, иначе они будут мигать
            high = fps > limit + 15 ? high + 1 : 0;
            if (high >= 10) {
                lite = false;
                low = high = 0;
                note(client, "Aura: FPS в норме, эффекты включены");
            }
        }
    }

    private static void note(MinecraftClient client, String text) {
        if (!AuraClient.config.notifications) return;
        try {
            client.inGameHud.setOverlayMessage(Text.literal(text), false);
        } catch (Throwable ignored) {
        }
    }
}
