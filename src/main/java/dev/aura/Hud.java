package dev.aura;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.item.ItemStack;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.FoodComponent;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.Items;
import net.minecraft.world.LightType;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class Hud {
    private static final int WHITE = 0xFFFFFFFF;
    private static int panelColor() {
        int[] colors = {0xFF7A5CFF, 0xFF4C8CFF, 0xFFFF5C9A, 0xFF2EE08A, 0xFFFFC04C};
        int color = AuraClient.config.customHudColor >= 0
                ? AuraClient.config.customHudColor
                : colors[Math.floorMod(AuraClient.config.hudColor, colors.length)];
        return 0x90000000 | (color & 0x00FFFFFF);
    }
    private static final int PRESSED = 0xD0783CFF;

    /** Элементы, которые можно двигать, и их место по умолчанию. */
    /** Плашка с мягко закруглёнными углами. */
    public static void pill(DrawContext c, int x, int y, int w, int h, int color) {
        if (w <= 0 || h <= 0) return;
        int radius = Math.min(4, Math.min(w / 2, h / 2));
        for (int row = 0; row < h; row++) {
            int inset = row < radius ? radius - row : (row >= h - radius ? row - (h - radius) + 1 : 0);
            c.fill(x + inset, y + row, x + w - inset, y + row + 1, color);
        }
    }

    public static final String[] ELEMENTS = {"info", "keys", "armor", "items", "effects"};
    private static final float[][] DEFAULTS = {{0.01f, 0.02f}, {0.01f, 0.32f}, {0.01f, 0.62f}, {0.90f, 0.62f}, {0.74f, 0.30f}};
    /** Где элементы нарисованы сейчас: x, y, ширина, высота. Нужно редактору. */
    public static final Map<String, int[]> BOUNDS = new HashMap<>();
    public static boolean editing;

    public static Config.Pos position(String id) {
        return AuraClient.config.hud.computeIfAbsent(id, key -> {
            for (int i = 0; i < ELEMENTS.length; i++) {
                if (ELEMENTS[i].equals(key)) return new Config.Pos(DEFAULTS[i][0], DEFAULTS[i][1]);
            }
            return new Config.Pos(0.4f, 0.4f);
        });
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
        for (String id : ELEMENTS) {
            Config.Pos pos = position(id);
            float scale = Math.max(10, Math.min(100, pos.scale)) / 100f;
            int x = (int) (pos.x * context.getScaledWindowWidth());
            int y = (int) (pos.y * context.getScaledWindowHeight());
            context.getMatrices().pushMatrix();
            context.getMatrices().translate((float) x, (float) y);
            context.getMatrices().scale(scale, scale);
            int[] size = switch (id) {
                case "info" -> info(context, client, config);
                case "keys" -> keys(context, client, config);
                case "armor" -> armor(context, client, config);
                case "items" -> items(context, client, config);
                default -> effects(context, client, config);
            };
            if (editing && size[1] == 0) {
                size = new int[]{70, 16};
                context.fill(0, 0, 70, 16, panelColor());
                context.drawTextWithShadow(client.textRenderer, id, 4, 4, WHITE);
            }
            context.getMatrices().popMatrix();
            BOUNDS.put(id, new int[]{x, y, Math.max(8, (int) (size[0] * scale)), Math.max(size[1] > 0 ? 4 : 0, (int) (size[1] * scale))});
        }
        center(context, client, config);
    }

    private static int[] info(DrawContext context, MinecraftClient client, Config config) {
        List<String> lines = new ArrayList<>();
        if (config.fps) lines.add("FPS: " + client.getCurrentFps());
        if (config.coords) {
            lines.add(String.format("XYZ: %.0f %.0f %.0f",
                    client.player.getX(), client.player.getY(), client.player.getZ()));
        }
        if (config.directionHud) {
            String[] directions = {"Юг", "Запад", "Север", "Восток"};
            int index = Math.floorMod((int) Math.floor(client.player.getYaw() / 90.0f + 0.5f), 4);
            lines.add("Направление: " + directions[index]);
        }
        if (config.biomeHud && client.world != null) {
            String biome = client.world.getBiome(client.player.getBlockPos()).getKey()
                    .map(key -> key.getValue().getPath())
                    .orElse("неизвестно");
            lines.add("Биом: " + biome.replace('_', ' '));
        }
        if (config.vitalsHud) {
            float health = client.player.getHealth();
            float maxHealth = client.player.getMaxHealth();
            int hunger = client.player.getHungerManager().getFoodLevel();
            lines.add(String.format("Здоровье: %.1f/%.0f", health, maxHealth));
            lines.add("Голод: " + hunger + "/20");
        }
        if (config.ping && client.getNetworkHandler() != null) {
            PlayerListEntry entry = client.getNetworkHandler().getPlayerListEntry(client.player.getUuid());
            if (entry != null) lines.add("Пинг: " + entry.getLatency() + " мс");
        }
        if (config.lightLevel && client.world != null) {
            lines.add("Свет блоков: " + client.world.getLightLevel(LightType.BLOCK, client.player.getBlockPos()));
            lines.add("Свет неба: " + client.world.getLightLevel(LightType.SKY, client.player.getBlockPos()));
        }
        if (config.friends) {
            String online = Friends.online(client);
            if (online != null) lines.add("Друзья здесь: " + online);
        }
        int y = 2;
        int width = 0;
        for (String text : lines) {
            int w = client.textRenderer.getWidth(text) + 6;
            pill(context, 0, y - 2, w, 12, panelColor());
            context.drawTextWithShadow(client.textRenderer, text, 3, y, WHITE);
            width = Math.max(width, w);
            y += 14;
        }
        return new int[]{width, lines.isEmpty() ? 0 : y - 4};
    }

    private static int[] keys(DrawContext context, MinecraftClient client, Config config) {
        if (!config.keys) return new int[]{0, 0};
        return KeyViz.draw(context, client);
    }

    private static int[] armor(DrawContext context, MinecraftClient client, Config config) {
        int y = 0;
        if (config.armor) {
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
        return new int[]{y == 0 ? 0 : 44, y};
    }

    private static int[] items(DrawContext context, MinecraftClient client, Config config) {
        int y = 0;
        if (config.items) {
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
        return new int[]{y == 0 ? 0 : 40, y};
    }

    private static int[] effects(DrawContext context, MinecraftClient client, Config config) {
        int y = 2;
        int width = 0;
        if (config.effects) {
            for (StatusEffectInstance effect : client.player.getStatusEffects()) {
                String name = effect.getEffectType().value().getName().getString();
                String time = effect.isInfinite() ? "∞"
                        : String.format("%d:%02d", effect.getDuration() / 1200, effect.getDuration() / 20 % 60);
                String text = name + " " + (effect.getAmplifier() + 1) + "  " + time;
                int w = client.textRenderer.getWidth(text) + 6;
                pill(context, 0, y - 2, w, 12, panelColor());
                context.drawTextWithShadow(client.textRenderer, text, 3, y, WHITE);
                width = Math.max(width, w);
                y += 14;
            }
        }
        return new int[]{width, width == 0 ? 0 : y - 4};
    }

    /** То, что привязано к центру экрана и хотбару. */
    private static void center(DrawContext context, MinecraftClient client, Config config) {
        int width = context.getScaledWindowWidth();
        int height = context.getScaledWindowHeight();
        Island.top(context, client);
        Island.target(context, client);
        Addons.render(context, client);
        Island.nearby(context, client);
        int panelY = 28;
        panelY += Island.potions(context, client, 6, panelY);
        Island.hotkeys(context, client, 6, panelY);
        Marks.hud(context, client);
        Marks.healthTags(context, client);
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

    private static void key(DrawContext context, MinecraftClient client, KeyBinding binding,
                            String label, int x, int y, int width) {
        pill(context, x, y, width, 20, binding.isPressed() ? PRESSED : panelColor());
        context.drawCenteredTextWithShadow(client.textRenderer, label, x + width / 2, y + 6, WHITE);
    }

    public static int crosshairColor() {
        int[] colors = {0xFFB48CFF, 0xFFFFFFFF, 0xFFFF3040, 0xFF40FF60, 0xFFFFE040, 0xFF40E0FF};
        return colors[Math.floorMod(AuraClient.config.crosshairColor, colors.length)];
    }

    public static void crosshair(DrawContext context, int style) {
        int x = context.getScaledWindowWidth() / 2;
        int y = context.getScaledWindowHeight() / 2;
        int color = 0xFFB48CFF;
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
            context.fill(x - 6, y, x - 2, y + 1, color);
            context.fill(x + 3, y, x + 7, y + 1, color);
            context.fill(x, y - 6, x + 1, y - 2, color);
            context.fill(x, y + 3, x + 1, y + 7, color);
        } else {
            context.fill(x - 4, y - 4, x + 5, y - 3, color);
            context.fill(x - 4, y + 4, x + 5, y + 5, color);
            context.fill(x - 4, y - 3, x - 3, y + 4, color);
            context.fill(x + 4, y - 3, x + 5, y + 4, color);
        }
    }
}
