package dev.aura.mixin;

import dev.aura.AuraClient;
import net.minecraft.client.render.entity.equipment.EquipmentModel;
import net.minecraft.client.render.entity.equipment.EquipmentRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Applies Aura's selected tint to dyeable equipment layers (for example,
 * leather armor) while leaving the vanilla armor texture and shading intact.
 */
@Mixin(EquipmentRenderer.class)
public abstract class ArmorColorMixin {
    @Inject(method = "getDyeColor", at = @At("HEAD"), cancellable = true)
    private static void aura$customArmorColor(EquipmentModel.Layer layer, int vanillaColor,
                                               CallbackInfoReturnable<Integer> cir) {
        if (AuraClient.config == null || !AuraClient.config.armorModelColorOn) return;

        int[] colors = {
                0x8D70FF, // purple
                0xFF5555, // red
                0x4C9DFF, // blue
                0x35D18A, // green
                0xFFC04C, // gold
                0xB45CFF  // pink-violet
        };
        int index = Math.floorMod(AuraClient.config.armorColor, colors.length);
        cir.setReturnValue(colors[index]);
    }
}
