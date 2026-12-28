package dev.aura;

import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.ContainerComponent;
import net.minecraft.component.type.FoodComponent;
import net.minecraft.item.ItemStack;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

import java.util.LinkedHashMap;
import java.util.Map;

/** Built-in Shulker Box Tooltip equivalent for Aura Client 1.21.4. */
public final class Addons {
    private Addons() {}

    public static void register() {
        ItemTooltipCallback.EVENT.register((stack, context, type, lines) -> {
            FoodComponent food = stack.get(DataComponentTypes.FOOD);
            if (AuraClient.config.foodTooltip && food != null) {
                int nutrition = food.nutrition();
                float saturation = nutrition * food.saturation() * 2.0f;
                lines.add(Text.literal("Еда: +" + nutrition + " голода").formatted(Formatting.GREEN));
                lines.add(Text.literal(String.format(java.util.Locale.ROOT, "Насыщение: +%.1f", saturation)).formatted(Formatting.GOLD));
            }
            if (!AuraClient.config.shulkerTip || !stack.getItem().toString().contains("shulker_box")) return;
            ContainerComponent container = stack.get(DataComponentTypes.CONTAINER);
            if (container == null) return;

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
}
