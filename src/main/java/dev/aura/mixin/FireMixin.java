package dev.aura.mixin;

import dev.aura.AuraClient;
import net.minecraft.client.gui.hud.InGameOverlayRenderer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.texture.Sprite;
import net.minecraft.client.util.math.MatrixStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(InGameOverlayRenderer.class)
public class FireMixin {
    @Inject(method = "renderFireOverlay", at = @At("HEAD"))
    private static void aura$lower(MatrixStack matrices, VertexConsumerProvider consumers, Sprite sprite, CallbackInfo info) {
        matrices.push();
        if (AuraClient.config.noFireOverlay) matrices.translate(0f, -8f, 0f);
        else if (AuraClient.config.lowFire) matrices.translate(0f, -0.3f, 0f);
    }

    @Inject(method = "renderFireOverlay", at = @At("RETURN"))
    private static void aura$restore(MatrixStack matrices, VertexConsumerProvider consumers, Sprite sprite, CallbackInfo info) {
        matrices.pop();
    }
}
