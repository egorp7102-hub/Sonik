package dev.aura.mixin;

import dev.aura.AuraClient;
import net.minecraft.client.render.Camera;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArgs;
import org.spongepowered.asm.mixin.injection.invoke.arg.Args;

@Mixin(Camera.class)
public class CameraMixin {
    @ModifyArgs(method = "update", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/render/Camera;setRotation(FF)V"))
    private void aura$freelook(Args args) {
        if (AuraClient.freelook) {
            args.set(0, AuraClient.lookYaw);
            args.set(1, AuraClient.lookPitch);
        }
    }
}
