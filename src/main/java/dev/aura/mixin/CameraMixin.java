package dev.aura.mixin;

import dev.aura.AuraClient;
import dev.aura.Photo;
import net.minecraft.client.render.Camera;
import net.minecraft.util.math.Vec3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.ModifyArgs;
import org.spongepowered.asm.mixin.injection.invoke.arg.Args;

@Mixin(Camera.class)
public abstract class CameraMixin {
    @Shadow
    protected abstract void setPos(double x, double y, double z);

    /** Фоторежим: ставим камеру туда, куда её увели. */
    @Inject(method = "update", at = @At("TAIL"))
    private void aura$photo(CallbackInfo info) {
        if (Photo.active) {
            Vec3d p = Photo.update();
            setPos(p.x, p.y, p.z);
        }
    }

    @ModifyArgs(method = "update", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/render/Camera;setRotation(FF)V"))
    private void aura$freelook(Args args) {
        if (AuraClient.freelook) {
            args.set(0, AuraClient.lookYaw);
            args.set(1, AuraClient.lookPitch);
        }
    }
}
