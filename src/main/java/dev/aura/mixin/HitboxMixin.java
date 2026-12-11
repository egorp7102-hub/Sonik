package dev.aura.mixin;

import dev.aura.Hitboxes;
import net.minecraft.client.render.Frustum;
import net.minecraft.client.render.debug.DebugRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(DebugRenderer.class)
public class HitboxMixin {
    @Inject(method = "render", at = @At("TAIL"))
    private void aura$hitboxes(Frustum frustum, double cameraX, double cameraY, double cameraZ,
                               float tickProgress, CallbackInfo info) {
        Hitboxes.draw(tickProgress);
        if (dev.aura.AutoFps.lite()) return;
        dev.aura.Effects.world(tickProgress);
        dev.aura.Fx3D.world(net.minecraft.client.MinecraftClient.getInstance(), tickProgress);
    }
}
