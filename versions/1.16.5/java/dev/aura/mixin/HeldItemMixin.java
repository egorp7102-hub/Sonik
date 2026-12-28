package dev.aura.mixin;

import dev.aura.AuraClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.item.HeldItemRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Hand;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Softens the held-item equip progress when the hotbar slot changes. */
@Mixin(HeldItemRenderer.class)
public abstract class HeldItemMixin {
    @ModifyVariable(method = "renderFirstPersonItem", at = @At("HEAD"), argsOnly = true, ordinal = 3)
    private float aura$smoothEquip(float progress) {
        if (AuraClient.config == null || !AuraClient.config.smoothSwapping) return progress;
        float value = Math.max(0.0F, Math.min(1.0F, progress));
        return value * value * (3.0F - 2.0F * value);
    }
}
