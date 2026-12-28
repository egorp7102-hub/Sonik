package dev.aura;

import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;

/** AppleSkin-style food stats and Shulker Box Tooltip additions for 26.3. */
public final class AppleSkin {
    private AppleSkin() {}

    public static void register() {
        ItemTooltipCallback.EVENT.register((stack, context, type, lines) -> {
            if (AuraClient.config == null || stack == null) return;
            if (AuraClient.config.appleSkin) {
                FoodProperties food = stack.get(DataComponents.FOOD);
                if (food != null) {
                    int nutrition = food.nutrition();
                    float saturation = nutrition * food.saturation() * 2.0F;
                    lines.add(Component.literal("Голод: +" + nutrition));
                    lines.add(Component.literal(String.format(java.util.Locale.ROOT,
                            "Насыщение: +%.1f", saturation)));
                }
            }
            if (AuraClient.config.shulkerTooltip) {
                ItemContainerContents contents = stack.get(DataComponents.CONTAINER);
                if (contents != null) {
                    // Reuses Minecraft's built-in container-tooltip renderer for shulker contents.
                    contents.addToTooltip(context, lines::add, type, stack.getComponents());
                }
            }
        });
    }

    public static String status(MinecraftClientAccess access) {
        return null;
    }
}
