package dev.aura;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.entity.LivingEntity;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;

/** Верхняя плашка (название, пинг, FPS, время) и карточка того, кого бьёшь: имя, сердца, полоска. */
public final class Island {
    private static final int PANEL = 0xE0121022;
    private static final int EDGE = 0xFF2C2748;
    private static final int ACCENT = 0xFF8A5CFF;
    private static LivingEntity shown;
    private static float shownHealth;
    private static float appear;
    private static long last;

    /** Плашка с закруглёнными углами. */
    /** Плашка с мягко закруглёнными углами. */
    public static void pill(DrawContext c, int x, int y, int w, int h, int color) {
        if (w <= 0 || h <= 0) return;
        int radius = Math.min(8, Math.min(w / 2, h / 2));
        // Скругляем только левый и правый торцы; верхняя и нижняя линии остаются прямыми.
        for (int column = 0; column < w; column++) {
            int inset = column < radius ? radius - column
                    : (column >= w - radius ? column - (w - radius) + 1 : 0);
            c.fill(x + column, y + inset, x + column + 1, y + h - inset, color);
        }
    }

    /** Точные границы верхней плашки — используются при отрисовке и обработке клика. */
    public static int[] topBarBounds(MinecraftClient client, int screenWidth) {
        if (!AuraClient.config.topBar || client.player == null) return new int[]{0, 0, 0, 0};
        int ping = 0;
        if (AuraClient.config.topBarPing && client.getNetworkHandler() != null) {
            PlayerListEntry entry = client.getNetworkHandler().getPlayerListEntry(client.player.getUuid());
            if (entry != null) ping = entry.getLatency();
        }
        Config cfg = AuraClient.config;
        java.util.List<String> parts = new java.util.ArrayList<>();
        if (cfg.topBarName) parts.add("Aura Client");
        if (cfg.topBarPing && client.getNetworkHandler() != null) parts.add(ping + " ms");
        if (cfg.topBarFps) parts.add(client.getCurrentFps() + " FPS");
        if (cfg.topBarTime) parts.add(LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm")));
        int w = client.textRenderer.getWidth(String.join("  /  ", parts)) + 34;
        return new int[]{(screenWidth - w) / 2, 4, w, 20};
    }

    public static boolean isTopBarHit(MinecraftClient client, int screenWidth, double mouseX, double mouseY) {
        int[] b = topBarBounds(client, screenWidth);
        return b[2] > 0 && mouseX >= b[0] && mouseX <= b[0] + b[2]
                && mouseY >= b[1] && mouseY <= b[1] + b[3];
    }

    public static void top(DrawContext context, MinecraftClient client) {
        if (!AuraClient.config.topBar || client.player == null) return;
        int[] bounds = topBarBounds(client, context.getScaledWindowWidth());
        int x = bounds[0];
        int y = bounds[1];
        int w = bounds[2];
        Config cfg = AuraClient.config;
        int ping = 0;
        if (cfg.topBarPing && client.getNetworkHandler() != null) {
            PlayerListEntry entry = client.getNetworkHandler().getPlayerListEntry(client.player.getUuid());
            if (entry != null) ping = entry.getLatency();
        }
        java.util.List<String> parts = new java.util.ArrayList<>();
        if (cfg.topBarName) parts.add("Aura Client");
        if (cfg.topBarPing && client.getNetworkHandler() != null) parts.add(ping + " ms");
        if (cfg.topBarFps) parts.add(client.getCurrentFps() + " FPS");
        if (cfg.topBarTime) parts.add(LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm")));
        String text = String.join("  /  ", parts);
        pill(context, x, y, w, 20, PANEL);
        pill(context, x + 4, y + 3, 14, 14, ACCENT);
        context.drawTextWithShadow(client.textRenderer, "A", x + 9, y + 6, 0xFFFFFFFF);
        context.drawTextWithShadow(client.textRenderer, text, x + 24, y + 6, 0xFFE8E4FF);
    }

    /** Карточка цели. Работает для игроков и любых существ: свинья, зомби, игрок. */
    public static void target(DrawContext context, MinecraftClient client) {
        Config config = AuraClient.config;
        LivingEntity entity = config.targetCard ? CombatFx.target() : null;
        long now = System.currentTimeMillis();
        float dt = Math.min(0.1f, (now - last) / 1000f);
        last = now;
        if (entity != null) {
            if (entity != shown) {
                shown = entity;
                shownHealth = entity.getHealth();
            }
            appear = Math.min(1f, appear + dt * 6f);
        } else {
            appear = Math.max(0f, appear - dt * 5f);
            if (appear <= 0f) {
                shown = null;
                return;
            }
        }
        LivingEntity e = shown;
        if (e == null) return;
        float max = Math.max(1f, e.getMaxHealth());
        float health = Math.max(0f, e.getHealth());
        shownHealth += (health - shownHealth) * Math.min(1f, dt * 8f);
        String name = e.getName().getString();
        String hp = String.format("%.1f / %.1f HP", health, max);
        String hearts = String.format("%.1f ♥", health / 2f);
        int w = Math.max(118, Math.max(client.textRenderer.getWidth(name), client.textRenderer.getWidth(hp)
                + client.textRenderer.getWidth(hearts) + 10) + 46);
        int h = 36;
        int x = context.getScaledWindowWidth() / 2 + 26;
        int y = context.getScaledWindowHeight() / 2 + 18 + (int) ((1f - appear) * 8);
        int fade = (int) (appear * 255) << 24;
        if ((fade >>> 24) < 8) return;
        pill(context, x, y, w, h, (PANEL & 0x00FFFFFF) | Math.min(0xE0, (int) (appear * 0xE0)) << 24);
        pill(context, x + 5, y + 6, 22, 22, ACCENT);
        String initial = name.isEmpty() ? "?" : name.substring(0, 1).toUpperCase();
        context.drawCenteredTextWithShadow(client.textRenderer, initial, x + 16, y + 13, 0xFFFFFFFF);
        context.drawTextWithShadow(client.textRenderer, name, x + 33, y + 6, 0xFFFFFFFF);
        context.drawTextWithShadow(client.textRenderer, hp, x + 33, y + 17, 0xFFB9B3D6);
        context.drawTextWithShadow(client.textRenderer, hearts, x + w - client.textRenderer.getWidth(hearts) - 6, y + 17, 0xFFFF6A7A);
        int barX = x + 33;
        int barW = w - 40;
        pill(context, barX, y + 28, barW, 3, 0xFF2A2640);
        float share = Math.max(0f, Math.min(1f, shownHealth / max));
        int color = share > 0.5f ? 0xFF9B6BFF : share > 0.25f ? 0xFFFFC928 : 0xFFFF4050;
        pill(context, barX, y + 28, (int) (barW * share), 3, color);
    }

    /** Кто рядом: игроки в заданной дистанции, ближайшие сверху. */
    public static void nearby(DrawContext context, MinecraftClient client) {
        Config config = AuraClient.config;
        if (!config.nearby || client.player == null || client.world == null || client.currentScreen != null) return;
        java.util.List<net.minecraft.entity.player.PlayerEntity> near = new java.util.ArrayList<>();
        for (net.minecraft.entity.player.PlayerEntity other : client.world.getPlayers()) {
            if (other == client.player) continue;
            if (other.distanceTo(client.player) <= config.nearbyRange) near.add(other);
        }
        if (near.isEmpty()) return;
        near.sort(java.util.Comparator.comparingDouble(other -> other.distanceTo(client.player)));
        int shown = Math.min(6, near.size());
        int width = 110;
        for (int i = 0; i < shown; i++) {
            String line = near.get(i).getName().getString() + "  " + Math.round(near.get(i).distanceTo(client.player)) + "m";
            width = Math.max(width, client.textRenderer.getWidth(line) + 14);
        }
        int x = context.getScaledWindowWidth() - width - 6;
        int y = 28;
        pill(context, x, y, width, 14 + shown * 11, PANEL);
        context.drawTextWithShadow(client.textRenderer, "Рядом: " + near.size(), x + 6, y + 4, ACCENT);
        for (int i = 0; i < shown; i++) {
            net.minecraft.entity.player.PlayerEntity other = near.get(i);
            String line = other.getName().getString() + "  " + Math.round(other.distanceTo(client.player)) + "m";
            context.drawTextWithShadow(client.textRenderer, line, x + 6, y + 16 + i * 11, 0xFFE8E4FF);
        }
    }

    private static final String[] ROMAN = {"I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X"};

    /** Список эффектов: название, уровень, время. Возвращает высоту панели, чтобы ниже поставить другую. */
    public static int potions(DrawContext context, MinecraftClient client, int x, int y) {
        if (!AuraClient.config.potionsHud || client.player == null || client.currentScreen != null) return 0;
        java.util.Collection<net.minecraft.entity.effect.StatusEffectInstance> effects = client.player.getStatusEffects();
        if (effects.isEmpty()) return 0;
        java.util.List<String[]> rows = new java.util.ArrayList<>();
        int width = 96;
        for (net.minecraft.entity.effect.StatusEffectInstance effect : effects) {
            String name = effect.getEffectType().value().getName().getString();
            int level = effect.getAmplifier();
            String lv = level < ROMAN.length ? ROMAN[level] : String.valueOf(level + 1);
            String time;
            if (effect.isInfinite()) {
                time = "inf";
            } else {
                int sec = effect.getDuration() / 20;
                time = (sec / 60) + ":" + String.format("%02d", sec % 60);
            }
            String left = name + " " + lv;
            rows.add(new String[]{left, time});
            width = Math.max(width, client.textRenderer.getWidth(left) + client.textRenderer.getWidth(time) + 26);
        }
        int height = 16 + rows.size() * 11;
        pill(context, x, y, width, height, PANEL);
        context.drawTextWithShadow(client.textRenderer, "Potions", x + 6, y + 4, 0xFFFFFFFF);
        context.fill(x + 4, y + 14, x + width - 4, y + 15, EDGE);
        for (int i = 0; i < rows.size(); i++) {
            int ry = y + 19 + i * 11;
            context.drawTextWithShadow(client.textRenderer, rows.get(i)[0], x + 7, ry, 0xFFE8E4FF);
            context.drawTextWithShadow(client.textRenderer, rows.get(i)[1],
                    x + width - client.textRenderer.getWidth(rows.get(i)[1]) - 7, ry, 0xFFFFD95A);
        }
        return height + 6;
    }

    /** Список горячих клавиш Aura. Включённые функции подсвечены. */
    public static int hotkeys(DrawContext context, MinecraftClient client, int x, int y) {
        if (!AuraClient.config.hotkeysHud || client.player == null || client.currentScreen != null) return 0;
        String[][] rows = {{"Меню", "R-Shift"}, {"Зум", "C"}, {"Фрилук", "Alt"}, {"Яркость", "G"},
                {"Сонар", "V"}, {"Хитбоксы", "H"}, {"Метка", "M"}};
        boolean[] on = {false, AuraClient.zoomKey != null && AuraClient.zoomKey.isPressed(), AuraClient.freelook,
                AuraClient.config.fullBright, false, AuraClient.config.hitboxes != 0, false};
        int width = 104;
        int height = 16 + rows.length * 11;
        pill(context, x, y, width, height, PANEL);
        context.drawTextWithShadow(client.textRenderer, "Hotkeys", x + 6, y + 4, 0xFFFFFFFF);
        context.fill(x + 4, y + 14, x + width - 4, y + 15, EDGE);
        for (int i = 0; i < rows.length; i++) {
            int ry = y + 19 + i * 11;
            context.drawTextWithShadow(client.textRenderer, rows[i][0], x + 7, ry, on[i] ? 0xFF9CFF8A : 0xFFE8E4FF);
            context.drawTextWithShadow(client.textRenderer, rows[i][1],
                    x + width - client.textRenderer.getWidth(rows[i][1]) - 7, ry, ACCENT);
        }
        return height + 6;
    }
}
