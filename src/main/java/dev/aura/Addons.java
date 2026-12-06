package dev.aura;

import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.ContainerComponent;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.item.ItemStack;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import org.lwjgl.glfw.GLFW;

import java.util.LinkedHashMap;
import java.util.Map;

/** Мелкие моды: прочность у прицела, звуки клавиш, содержимое шалкера в подсказке. */
public final class Addons {
    private static final boolean[] KEYS = new boolean[GLFW.GLFW_KEY_LAST + 1];
    private static final boolean[] BUTTONS = new boolean[8];
    private static final EquipmentSlot[] ARMOR = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};

    public static void register() {
        ItemTooltipCallback.EVENT.register((stack, context, type, lines) -> {
            if (!AuraClient.config.shulkerTip) return;
            ContainerComponent container = stack.get(DataComponentTypes.CONTAINER);
            if (container == null || !stack.getItem().toString().contains("shulker_box")) return;
            Map<String, Integer> counts = new LinkedHashMap<>();
            for (ItemStack inside : container.iterateNonEmpty()) {
                counts.merge(inside.getName().getString(), inside.getCount(), Integer::sum);
            }
            if (counts.isEmpty()) return;
            lines.add(Text.literal("Внутри:").formatted(Formatting.LIGHT_PURPLE));
            int shown = 0;
            for (Map.Entry<String, Integer> entry : counts.entrySet()) {
                if (shown++ >= 8) {
                    lines.add(Text.literal("... и ещё " + (counts.size() - 8)).formatted(Formatting.GRAY));
                    break;
                }
                lines.add(Text.literal(" " + entry.getKey() + " x" + entry.getValue()).formatted(Formatting.GRAY));
            }
        });
    }

    /** Прочность предмета слева от прицела, брони справа. */
    public static void render(DrawContext context, MinecraftClient client) {
        if (!AuraClient.config.durability || client.player == null || client.currentScreen != null) return;
        int cx = context.getScaledWindowWidth() / 2;
        int cy = context.getScaledWindowHeight() / 2;
        ItemStack hand = client.player.getMainHandStack();
        if (hand.isDamageable()) {
            drawPercent(context, client, hand, cx - 14, cy - 4, true);
        }
        int row = 0;
        for (EquipmentSlot slot : ARMOR) {
            ItemStack piece = client.player.getEquippedStack(slot);
            if (piece.isDamageable()) {
                drawPercent(context, client, piece, cx + 14, cy - 18 + row * 10, false);
                row++;
            }
        }
    }

    private static void drawPercent(DrawContext context, MinecraftClient client, ItemStack stack, int x, int y, boolean right) {
        int percent = Math.round(100f * (stack.getMaxDamage() - stack.getDamage()) / stack.getMaxDamage());
        String text = percent + "%";
        int color = percent > 50 ? 0xFF9CFF8A : percent > 20 ? 0xFFFFD95A : 0xFFFF5A6A;
        int px = right ? x - client.textRenderer.getWidth(text) : x;
        context.drawTextWithShadow(client.textRenderer, text, px, y, color);
    }

    /** Щелчки клавиатуры и мыши. Опрашиваем клавиши раз в тик, звук один на нажатие. */
    public static void tick(MinecraftClient client) {
        Config c = AuraClient.config;
        if (!c.keySounds || client.player == null || client.isPaused()) return;
        long window = client.getWindow().getHandle();
        boolean typing = client.currentScreen != null;
        for (int key = GLFW.GLFW_KEY_SPACE; key <= GLFW.GLFW_KEY_LAST; key++) {
            if (key == 0 || (key > GLFW.GLFW_KEY_GRAVE_ACCENT && key < GLFW.GLFW_KEY_ESCAPE)) continue;
            boolean down = GLFW.glfwGetKey(window, key) == GLFW.GLFW_PRESS;
            if (down && !KEYS[key] && !typing) click(client, key == GLFW.GLFW_KEY_SPACE ? 0.7f : 1.1f, c);
            KEYS[key] = down;
        }
        for (int button = 0; button < BUTTONS.length; button++) {
            boolean down = GLFW.glfwGetMouseButton(window, button) == GLFW.GLFW_PRESS;
            if (down && !BUTTONS[button] && !typing) click(client, 0.55f, c);
            BUTTONS[button] = down;
        }
    }

    private static void click(MinecraftClient client, float pitch, Config c) {
        float volume = Math.max(1, Math.min(5, c.keySoundVolume)) / 5f * 0.5f;
        client.getSoundManager().play(PositionedSoundInstance.master(SoundEvents.UI_BUTTON_CLICK, pitch, volume));
    }
}
