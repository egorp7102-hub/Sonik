package dev.aura;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.FoodComponent;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.Heightmap;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.world.LightType;

import java.util.ArrayList;
import java.util.List;
import java.util.HashMap;
import java.util.Map;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;

/** HUD для 1.21.4. Те же элементы и настройки, что и в версии для 1.21.11. */
public final class Hud {
    private static final int WHITE = 0xFFFFFFFF;
    private static int panelColor() {
        int[] colors = {0xFF7A5CFF, 0xFF4C8CFF, 0xFFFF5C9A, 0xFF2EE08A, 0xFFFFC04C};
        int color = AuraClient.config.customHudColor >= 0
                ? AuraClient.config.customHudColor
                : colors[Math.floorMod(AuraClient.config.hudColor, colors.length)];
        return 0x90000000 | (color & 0x00FFFFFF);
    }

    public static final String[] ELEMENTS = {"info", "keys", "armor", "items", "effects"};
    public static final Map<String, int[]> BOUNDS = new HashMap<>();
    public static boolean editing;

    private static final Map<String, float[]> SMOOTH_POSITIONS = new HashMap<>();

    /** Smoothly follows saved HUD coordinates without changing their stored values. */
    private static int[] animatedPosition(String id, int targetX, int targetY, boolean enabled) {
        float[] position = SMOOTH_POSITIONS.get(id);
        if (position == null) {
            position = new float[]{targetX, targetY};
            SMOOTH_POSITIONS.put(id, position);
        } else {
            float factor = enabled ? 0.24f : 1.0f;
            position[0] += (targetX - position[0]) * factor;
            position[1] += (targetY - position[1]) * factor;
            if (Math.abs(position[0] - targetX) < 0.35f) position[0] = targetX;
            if (Math.abs(position[1] - targetY) < 0.35f) position[1] = targetY;
        }
        return new int[]{Math.round(position[0]), Math.round(position[1])};
    }

    private static final float[][] DEFAULTS = {{0.01f, 0.02f}, {0.01f, 0.32f}, {0.01f, 0.62f}, {0.90f, 0.62f}, {0.74f, 0.30f}};

    public static Config.Pos position(String id) {
        return AuraClient.config.hud.computeIfAbsent(id, key -> {
            for (int i = 0; i < ELEMENTS.length; i++) {
                if (ELEMENTS[i].equals(key)) return new Config.Pos(DEFAULTS[i][0], DEFAULTS[i][1]);
            }
            return new Config.Pos(0.4f, 0.4f);
        });
    }

    /** Закруглённая плашка из прямоугольников. */
    /** Плашка с мягко закруглёнными углами. */
    public static void pill(DrawContext c, int x, int y, int w, int h, int color) {
        if (w <= 0 || h <= 0) return;
        int radius = Math.min(4, Math.min(w / 2, h / 2));
        for (int row = 0; row < h; row++) {
            int inset = row < radius ? radius - row : (row >= h - radius ? row - (h - radius) + 1 : 0);
            c.fill(x + inset, y + row, x + w - inset, y + row + 1, color);
        }
    }

    /** Цветовой фильтр экрана и затемнение по краям. */
    public static void tone(DrawContext context) {
        Config c = AuraClient.config;
        int w = context.getScaledWindowWidth();
        int h = context.getScaledWindowHeight();
        if (c.screenTone != 0) {
            int[] colors = {0, 0xFF8A1E, 0x1E78FF, 0x8A3CFF, 0xFF3C5A, 0x222228, 0xE299FF, 0xD8C28A};
            int alpha = 14 + Math.floorMod(c.toneStrength, 3) * 14;
            context.fill(0, 0, w, h, (alpha << 24) | colors[Math.floorMod(c.screenTone, colors.length)]);
        }
        if (c.vignette) {
            for (int i = 0; i < 12; i++) {
                int color = (60 - i * 5) << 24;
                int a = i * 4;
                context.fill(a, a, w - a, a + 4, color);
                context.fill(a, h - a - 4, w - a, h - a, color);
                context.fill(a, a + 4, a + 4, h - a - 4, color);
                context.fill(w - a - 4, a + 4, w - a, h - a - 4, color);
            }
        }
    }

    public static void render(DrawContext context) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null || client.options.hudHidden) return;
        Config config = AuraClient.config;
        topBar(context, client);
        for (String id : ELEMENTS) {
            Config.Pos pos = position(id);
            float scale = Math.max(10, Math.min(100, pos.scale)) / 100f;
            int targetX = (int) (pos.x * context.getScaledWindowWidth());
            int targetY = (int) (pos.y * context.getScaledWindowHeight());
            int[] animated = animatedPosition(id, targetX, targetY, AuraClient.config.smoothHud);
            int x = animated[0];
            int y = animated[1];
            MatrixStack matrices = context.getMatrices();
            matrices.push();
            matrices.translate((float) x, (float) y, 0f);
            matrices.scale(scale, scale, 1f);
            switch (id) {
                case "info" -> info(context, client, config);
                case "keys" -> {
                    if (config.keys) KeyViz.draw(context, client);
                }
                case "armor" -> armor(context, client, config);
                case "items" -> items(context, client, config);
                default -> effects(context, client, config);
            }
            int[] size = elementSize(id, client, config);
            if (editing && size[1] == 0) {
                size = new int[]{70, 16};
                pill(context, 0, 0, 70, 16, panelColor());
                context.drawTextWithShadow(client.textRenderer, id, 4, 4, WHITE);
            }
            matrices.pop();
            BOUNDS.put(id, new int[]{x, y, Math.max(8, (int) (size[0] * scale)),
                    Math.max(size[1] > 0 ? 4 : 0, (int) (size[1] * scale))});
        }
        center(context, client, config);
        minimap(context, client, config);
    }


    /** Lightweight built-in Aura Map for 1.21.4. */
    private static void minimap(DrawContext context, MinecraftClient client, Config config) {
        if (!config.minimap || client.world == null || client.player == null || client.currentScreen != null) return;

        int size = switch (Math.floorMod(config.minimapSize, 3)) {
            case 0 -> 82;
            case 2 -> 114;
            default -> 98;
        };
        int cell = Math.max(3, (size - 18) / 17);
        int mapSize = cell * 17;
        int x = context.getScaledWindowWidth() - mapSize - 18;
        int y = 10;
        int mapX = x + 7;
        int mapY = y + 18;
        int step = switch (Math.floorMod(config.minimapZoom, 4)) {
            case 0 -> 1;
            case 1 -> 2;
            case 2 -> 3;
            default -> 4;
        };
        int playerX = client.player.getBlockX();
        int playerZ = client.player.getBlockZ();

        pill(context, x, y, mapSize + 14, mapSize + 39, 0xE5100D1F);
        pill(context, x + 3, y + 3, mapSize + 8, mapSize + 33, 0xFF27203D);
        context.drawTextWithShadow(client.textRenderer, "AURA MAP", x + 7, y + 6, 0xFFE7DDFF);
        context.drawTextWithShadow(client.textRenderer, "N", x + mapSize / 2 + 4, y + 6, 0xFFFFD98A);

        for (int gridZ = 0; gridZ < 17; gridZ++) {
            for (int gridX = 0; gridX < 17; gridX++) {
                int bx = playerX + (gridX - 8) * step;
                int bz = playerZ + (gridZ - 8) * step;
                int topY = client.world.getTopY(Heightmap.Type.WORLD_SURFACE, bx, bz);
                BlockPos pos = new BlockPos(bx, Math.max(client.world.getBottomY(), topY - 1), bz);
                int color = client.world.getBlockState(pos).getMapColor(client.world, pos).color;
                if (color == 0) color = 0xFF302A42;
                else color |= 0xFF000000;
                if (topY > client.player.getBlockY() + 4) color = shade(color, 1.10f);
                else if (topY < client.player.getBlockY() - 4) color = shade(color, 0.78f);
                int px = mapX + gridX * cell;
                int py = mapY + gridZ * cell;
                context.fill(px, py, px + cell, py + cell, color);
            }
        }

        int centerX = mapX + 8 * cell;
        int centerY = mapY + 8 * cell;
        context.fill(centerX - 1, centerY - 5, centerX + 2, centerY + 6, 0xFFFFFFFF);
        context.fill(centerX - 5, centerY - 1, centerX + 6, centerY + 2, 0xFFFFFFFF);
        context.fill(centerX, centerY, centerX + 1, centerY + 1, 0xFFFFD85C);

        String coords = playerX + " / " + playerZ;
        context.drawCenteredTextWithShadow(client.textRenderer, coords,
                x + (mapSize + 14) / 2, mapY + mapSize + 5, 0xFFE5D8FF);
    }

    private static int shade(int color, float factor) {
        int a = (color >>> 24) & 255;
        int r = Math.min(255, Math.max(0, Math.round(((color >>> 16) & 255) * factor)));
        int g = Math.min(255, Math.max(0, Math.round(((color >>> 8) & 255) * factor)));
        int b = Math.min(255, Math.max(0, Math.round((color & 255) * factor)));
        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    private static int[] elementSize(String id, MinecraftClient client, Config config) {
        return switch (id) {
            case "info" -> {
                int lines = (config.fps ? 1 : 0) + (config.coords ? 1 : 0) + (config.ping ? 1 : 0)
                        + (config.lightLevel ? 2 : 0);
                yield new int[]{Math.max(70, client.textRenderer.getWidth("XYZ: -000 -000 -000") + 8), lines * 14};
            }
            case "keys" -> config.keys ? new int[]{74, 58} : new int[]{0, 0};
            case "armor" -> config.armor ? new int[]{44, 72} : new int[]{0, 0};
            case "items" -> config.items ? new int[]{44, 90} : new int[]{0, 0};
            default -> config.effects ? new int[]{140, Math.max(14, client.player.getStatusEffects().size() * 14)} : new int[]{0, 0};
        };
    }

    public static int[] topBarBounds(MinecraftClient client, int screenWidth) {
        if (!AuraClient.config.topBar || client.player == null) return new int[]{0, 0, 0, 0};
        int ping = 0;
        if (AuraClient.config.topBarPing && client.getNetworkHandler() != null) {
            PlayerListEntry entry = client.getNetworkHandler().getPlayerListEntry(client.player.getUuid());
            if (entry != null) ping = entry.getLatency();
        }
        Config cfg = AuraClient.config;
        List<String> parts = new ArrayList<>();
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

    private static void topBar(DrawContext context, MinecraftClient client) {
        if (!AuraClient.config.topBar || client.player == null) return;
        int[] b = topBarBounds(client, context.getScaledWindowWidth());
        Config cfg = AuraClient.config;
        int ping = 0;
        if (cfg.topBarPing && client.getNetworkHandler() != null) {
            PlayerListEntry entry = client.getNetworkHandler().getPlayerListEntry(client.player.getUuid());
            if (entry != null) ping = entry.getLatency();
        }
        List<String> parts = new ArrayList<>();
        if (cfg.topBarName) parts.add("Aura Client");
        if (cfg.topBarPing && client.getNetworkHandler() != null) parts.add(ping + " ms");
        if (cfg.topBarFps) parts.add(client.getCurrentFps() + " FPS");
        if (cfg.topBarTime) parts.add(LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm")));
        pill(context, b[0], b[1], b[2], b[3], 0xE0121022);
        pill(context, b[0] + 4, b[1] + 3, 14, 14, 0xFF8A5CFF);
        context.drawTextWithShadow(client.textRenderer, "A", b[0] + 9, b[1] + 6, WHITE);
        context.drawTextWithShadow(client.textRenderer, String.join("  /  ", parts), b[0] + 24, b[1] + 6, 0xFFE8E4FF);
    }

    private static void info(DrawContext context, MinecraftClient client, Config config) {
        List<String> lines = new ArrayList<>();
        if (config.fps) lines.add("FPS: " + client.getCurrentFps());
        if (config.coords) {
            lines.add(String.format("XYZ: %.0f %.0f %.0f",
                    client.player.getX(), client.player.getY(), client.player.getZ()));
        }
        if (config.ping && client.getNetworkHandler() != null) {
            PlayerListEntry entry = client.getNetworkHandler().getPlayerListEntry(client.player.getUuid());
            if (entry != null) lines.add("Пинг: " + entry.getLatency() + " мс");
        }
        if (config.lightLevel && client.world != null) {
            lines.add("Свет блоков: " + client.world.getLightLevel(LightType.BLOCK, client.player.getBlockPos()));
            lines.add("Свет неба: " + client.world.getLightLevel(LightType.SKY, client.player.getBlockPos()));
        }
        int y = 2;
        for (String text : lines) {
            int w = client.textRenderer.getWidth(text) + 6;
            pill(context, 0, y - 2, w, 12, panelColor());
            context.drawTextWithShadow(client.textRenderer, text, 3, y, WHITE);
            y += 14;
        }
    }

    private static void armor(DrawContext context, MinecraftClient client, Config config) {
        if (!config.armor) return;
        int y = 0;
        for (EquipmentSlot slot : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST,
                EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
            ItemStack stack = client.player.getEquippedStack(slot);
            if (stack.isEmpty()) continue;
            context.drawItem(stack, 0, y);
            if (stack.getMaxDamage() > 0) {
                String left = String.valueOf(stack.getMaxDamage() - stack.getDamage());
                context.drawTextWithShadow(client.textRenderer, left, 20, y + 5, WHITE);
            }
            y += 18;
        }
    }

    private static void items(DrawContext context, MinecraftClient client, Config config) {
        if (!config.items) return;
        int y = 0;
        Item[] watched = {Items.TOTEM_OF_UNDYING, Items.GOLDEN_APPLE, Items.ENCHANTED_GOLDEN_APPLE,
                Items.ENDER_PEARL, Items.ARROW};
        for (Item item : watched) {
            int count = client.player.getInventory().count(item);
            if (count == 0) continue;
            context.drawItem(new ItemStack(item), 0, y);
            context.drawTextWithShadow(client.textRenderer, String.valueOf(count), 20, y + 5, WHITE);
            y += 18;
        }
    }

    private static void effects(DrawContext context, MinecraftClient client, Config config) {
        if (!config.effects) return;
        int y = 2;
        for (StatusEffectInstance effect : client.player.getStatusEffects()) {
            String name = effect.getEffectType().value().getName().getString();
            String time = effect.isInfinite() ? "∞"
                    : String.format("%d:%02d", effect.getDuration() / 1200, effect.getDuration() / 20 % 60);
            String text = name + " " + (effect.getAmplifier() + 1) + "  " + time;
            int w = client.textRenderer.getWidth(text) + 6;
            pill(context, 0, y - 2, w, 12, panelColor());
            context.drawTextWithShadow(client.textRenderer, text, 3, y, WHITE);
            y += 14;
        }
    }

    /** Насыщение и подсказка по еде у хотбара. */
    private static void center(DrawContext context, MinecraftClient client, Config config) {
        int width = context.getScaledWindowWidth();
        int height = context.getScaledWindowHeight();
        int panelY = 28;
        panelY += Island.potions(context, client, 6, panelY);
        Island.hotkeys(context, client, 6, panelY);
        int x = width / 2 + 10;
        int y = height - 52;
        float saturation = client.player.getHungerManager().getSaturationLevel();
        if (config.saturation) {
            pill(context, x, y, 81, 3, panelColor());
            pill(context, x, y, (int) (81 * Math.min(saturation, 20f) / 20f), 3, 0xFFFFC928);
            context.drawTextWithShadow(client.textRenderer, String.format("%.1f", saturation), x + 85, y - 3, 0xFFFFD95A);
        }
        FoodComponent food = client.player.getMainHandStack().get(DataComponentTypes.FOOD);
        if (config.foodPreview && food != null) {
            String text = String.format("+%d голод, +%.1f насыщ.", food.nutrition(), food.saturation());
            context.drawCenteredTextWithShadow(client.textRenderer, text, width / 2, height - 66, 0xFF9CFF8A);
        }
    }

    public static int crosshairColor() {
        int[] colors = {0xFFB48CFF, 0xFFFFFFFF, 0xFFFF3040, 0xFF40FF60, 0xFFFFE040, 0xFF40E0FF};
        return colors[Math.floorMod(AuraClient.config.crosshairColor, colors.length)];
    }

    private static float dynamicCrosshairSpread;
    private static long crosshairUpdateNanos;

    public static void crosshair(DrawContext context, int style) {
        MinecraftClient client = MinecraftClient.getInstance();
        float targetSpread = 0.0f;
        boolean entityTarget = false;
        if (AuraClient.config.dynamicCrosshair && client.player != null) {
            targetSpread += (float) Math.min(3.5, client.player.getVelocity().horizontalLength() * 8.0);
            if (client.player.isSprinting()) targetSpread += 1.0f;
            if (!client.player.isOnGround()) targetSpread += 0.75f;
            if (client.crosshairTarget instanceof net.minecraft.util.hit.EntityHitResult) {
                targetSpread += 1.5f;
                entityTarget = true;
            } else if (client.crosshairTarget instanceof net.minecraft.util.hit.BlockHitResult) {
                targetSpread += 0.4f;
            }
            if (client.options.attackKey.isPressed()) targetSpread += 0.8f;
        }

        long now = System.nanoTime();
        if (crosshairUpdateNanos == 0L) crosshairUpdateNanos = now;
        float elapsed = Math.max(0.0f, Math.min(0.1f, (now - crosshairUpdateNanos) / 1_000_000_000.0f));
        crosshairUpdateNanos = now;
        float easing = 1.0f - (float) Math.exp(-elapsed * 14.0f);
        dynamicCrosshairSpread += (targetSpread - dynamicCrosshairSpread) * easing;

        int x = context.getScaledWindowWidth() / 2;
        int y = context.getScaledWindowHeight() / 2;
        int color = entityTarget ? 0xFFFF7777 : 0xFFB48CFF;
        if (style == 0) {
            if (dynamicCrosshairSpread < 0.05f) {
                context.fill(x - 5, y, x + 6, y + 1, 0xFFFFFFFF);
                context.fill(x, y - 5, x + 1, y + 6, 0xFFFFFFFF);
            } else {
                int gap = 2 + Math.round(dynamicCrosshairSpread);
                int arm = 4 + Math.round(dynamicCrosshairSpread * 0.5f);
                context.fill(x - gap - arm, y, x - gap, y + 1, color);
                context.fill(x + gap + 1, y, x + gap + arm + 1, y + 1, color);
                context.fill(x, y - gap - arm, x + 1, y - gap, color);
                context.fill(x, y + gap + 1, x + 1, y + gap + arm + 1, color);
            }
            return;
        }
        if (style == 4) {
            int[] rows = AuraClient.config.crosshairRows;
            for (int row = 0; row < rows.length; row++) {
                for (int col = 0; col < 15; col++) {
                    if ((rows[row] & (1 << col)) != 0) {
                        context.fill(x - 7 + col, y - 7 + row, x - 6 + col, y - 6 + row, crosshairColor());
                    }
                }
            }
        } else if (style == 1) {
            context.fill(x - 1, y - 1, x + 1, y + 1, color);
        } else if (style == 2) {
            int spread = Math.round(dynamicCrosshairSpread);
            context.fill(x - 6 - spread, y, x - 2 - spread, y + 1, color);
            context.fill(x + 3 + spread, y, x + 7 + spread, y + 1, color);
            context.fill(x, y - 6 - spread, x + 1, y - 2 - spread, color);
            context.fill(x, y + 3 + spread, x + 1, y + 7 + spread, color);
        } else {
            context.fill(x - 4, y - 4, x + 5, y - 3, color);
            context.fill(x - 4, y + 4, x + 5, y + 5, color);
            context.fill(x - 4, y - 3, x - 3, y + 4, color);
            context.fill(x + 4, y - 3, x + 5, y + 4, color);
        }
    }
}
