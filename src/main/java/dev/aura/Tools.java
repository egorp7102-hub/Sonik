package dev.aura;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.sound.SoundEvents;

/** Секундомер, таймер и счётчик убийств и смертей. */
public final class Tools {
    static final int[] TIMER_MINUTES = {0, 1, 3, 5, 10, 30};

    private static long startedAt;
    private static long collected;
    private static boolean running;
    private static boolean rang;
    private static int kills;
    private static int deaths;
    private static boolean wasDead;

    private Tools() {
    }

    private static long elapsed() {
        return collected + (running ? System.currentTimeMillis() - startedAt : 0);
    }

    private static long timerMs() {
        return TIMER_MINUTES[Math.floorMod(AuraClient.config.timerChoice, TIMER_MINUTES.length)] * 60_000L;
    }

    public static void startStop() {
        if (running) {
            collected = elapsed();
            running = false;
        } else {
            startedAt = System.currentTimeMillis();
            running = true;
        }
    }

    public static void reset() {
        running = false;
        collected = 0;
        rang = false;
    }

    public static void kill() {
        kills++;
        Fun.kill();
    }

    static int kills() {
        return kills;
    }

    static int deaths() {
        return deaths;
    }

    public static void tick(MinecraftClient client) {
        if (client.world == null || client.player == null) {
            kills = 0;
            deaths = 0;
            wasDead = false;
            return;
        }
        boolean dead = client.player.isDead();
        if (dead && !wasDead) {
            deaths++;
            Fun.died(client);
        }
        wasDead = dead;
        long limit = timerMs();
        if (limit > 0 && running && !rang && elapsed() >= limit) {
            rang = true;
            collected = limit;
            running = false;
            client.player.playSound(SoundEvents.ENTITY_PLAYER_LEVELUP, 1f, 1f);
            Notifications.show(client, "Время вышло");
        }
    }

    public static void hud(DrawContext context) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null || client.options.hudHidden) return;
        Config c = AuraClient.config;
        int y = context.getScaledWindowHeight() / 2 - 20;
        if (running || collected > 0) {
            long limit = timerMs();
            long ms = limit > 0 ? Math.max(0, limit - elapsed()) : elapsed();
            String time = String.format("%02d:%02d.%d", ms / 60_000, ms / 1000 % 60, ms / 100 % 10);
            line(context, client, (limit > 0 ? "Таймер " : "Секундомер ") + time, y);
            y += 16;
        }
        if (c.killCounter) line(context, client, "Убийства: " + kills + "  Смерти: " + deaths, y);
    }

    private static void line(DrawContext context, MinecraftClient client, String text, int y) {
        int w = client.textRenderer.getWidth(text);
        int x = context.getScaledWindowWidth() - w - 10;
        context.fill(x - 5, y - 3, x + w + 5, y + 11, 0xB0180D2B);
        context.drawTextWithShadow(client.textRenderer, text, x, y, 0xFFE6D0FF);
    }
}
