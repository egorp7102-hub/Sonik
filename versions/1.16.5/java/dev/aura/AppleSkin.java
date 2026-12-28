package dev.aura;

import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.minecraft.item.FoodComponent;
import net.minecraft.item.ItemStack;
import net.minecraft.text.LiteralText;

/** AppleSkin-style hunger and saturation information for food items (1.16.5). */
public final class AppleSkin {
    private AppleSkin() {}

    public static void register() {
        ItemTooltipCallback.EVENT.register((stack, context, lines) -> {
            if (AuraClient.config == null || !AuraClient.config.appleSkin || stack == null) return;
            FoodComponent food = stack.getItem().getFoodComponent();
            if (food == null) return;
            int hunger = food.getHunger();
            float saturation = hunger * food.getSaturationModifier() * 2.0F;
            lines.add(new LiteralText("Голод: +" + hunger));
            lines.add(new LiteralText(String.format(java.util.Locale.ROOT,
                    "Насыщение: +%.1f", saturation)));
        });
    }

    public static String heldFood(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return null;
        FoodComponent food = stack.getItem().getFoodComponent();
        if (food == null) return null;
        int hunger = food.getHunger();
        float saturation = hunger * food.getSaturationModifier() * 2.0F;
        return "Еда: +" + hunger + "  •  насыщение: +" +
                String.format(java.util.Locale.ROOT, "%.1f", saturation);
    }
}
