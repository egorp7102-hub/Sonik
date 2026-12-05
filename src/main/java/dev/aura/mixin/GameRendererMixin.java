package dev.aura.mixin;

import dev.aura.AuraClient;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(GameRenderer.class)
public class GameRendererMixin {
    @Inject(method = "getFov", at = @At("RETURN"), cancellable = true)
    private void aura$zoom(Camera camera, float tickProgress, boolean changingFov, CallbackInfoReturnable<Float> info) {
        if (changingFov && dev.aura.Effects.punchTicks > 0) {
            info.setReturnValue(info.getReturnValueF() * 0.94f);
        }
        if (changingFov && AuraClient.zoomKey != null && AuraClient.zoomKey.isPressed()) {
            info.setReturnValue(info.getReturnValueF() / 4.0f);
        }
    }
}
