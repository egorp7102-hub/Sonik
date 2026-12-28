package dev.aura;

import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.ContainerComponent;
import net.minecraft.component.type.FoodComponent;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.item.ItemStack;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

import java.util.LinkedHashMap;
import java.util.Map;

/** Мелкие моды: прочность у прицела и содержимое шалкера в подсказке. */
public final class Addons {
    private static final EquipmentSlot[] ARMOR = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};

    public static void register() {
        ItemTooltipCallback.EVENT.register((stack, context, type, lines) -> {
            FoodComponent food = stack.get(DataComponentTypes.FOOD);
            if (AuraClient.config.foodTooltip && food != null) {
                int nutrition = food.nutrition();
                float saturation = nutrition * food.saturation() * 2.0f;
                lines.add(Text.literal("Еда: +" + nutrition + " голода").formatted(Formatting.GREEN));
                lines.add(Text.literal(String.format(java.util.Locale.ROOT, "Насыщение: +%.1f", saturation)).formatted(Formatting.GOLD));
            }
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
}
