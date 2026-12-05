package dev.aura.mixin;

import dev.aura.Effects;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameRenderer.class)
public class TotemMixin {
    @Inject(method = "showFloatingItem", at = @At("HEAD"), cancellable = true)
    private void aura$totem(ItemStack stack, CallbackInfo info) {
        if (Effects.totem(stack)) info.cancel();
    }
}
