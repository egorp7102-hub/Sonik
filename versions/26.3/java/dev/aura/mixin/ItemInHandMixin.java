package dev.aura.mixin;

import dev.aura.AuraClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Eases first-person equip and swing progress where the 26.3 renderer exposes it. */
@Mixin(targets = "net.minecraft.client.renderer.ItemInHandRenderer")
public abstract class ItemInHandMixin {
    @ModifyVariable(method = "renderArmWithItem", at = @At("HEAD"), argsOnly = true, ordinal = 2, require = 0)
    private float aura$punchySwing(float progress) {
        if (AuraClient.config == null || !AuraClient.config.punchyHands) return progress;
        float value = Math.max(0.0F, Math.min(1.0F, progress));
        float eased = value * value * (3.0F - 2.0F * value);
        return Math.min(1.0F, eased * 1.08F);
    }

    @ModifyVariable(method = "renderArmWithItem", at = @At("HEAD"), argsOnly = true, ordinal = 3, require = 0)
    private float aura$smoothSwap(float progress) {
        if (AuraClient.config == null || !AuraClient.config.smoothSwapping) return progress;
        float value = Math.max(0.0F, Math.min(1.0F, progress));
        return value * value * (3.0F - 2.0F * value);
    }
}
