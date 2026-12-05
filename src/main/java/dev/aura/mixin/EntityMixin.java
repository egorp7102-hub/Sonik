package dev.aura.mixin;

import dev.aura.AuraClient;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Entity.class)
public class EntityMixin {
    /** Во время фрилука мышь крутит только камеру, а не самого игрока. */
    @Inject(method = "changeLookDirection", at = @At("HEAD"), cancellable = true)
    private void aura$freelook(double deltaX, double deltaY, CallbackInfo info) {
        if (AuraClient.freelook && (Object) this == MinecraftClient.getInstance().player) {
            AuraClient.lookYaw += (float) deltaX * 0.15f;
            AuraClient.lookPitch = Math.max(-90f, Math.min(90f, AuraClient.lookPitch + (float) deltaY * 0.15f));
            info.cancel();
        }
    }
}
