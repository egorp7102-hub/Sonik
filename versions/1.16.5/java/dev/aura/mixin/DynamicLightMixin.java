package dev.aura.mixin;

import dev.aura.DynamicLights;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.WorldRenderer;
import net.minecraft.util.math.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Adds local item light to the block-light component of the vanilla lightmap. */
@Mixin(WorldRenderer.class)
public abstract class DynamicLightMixin {
    @Inject(method = "getLightmapCoordinates", at = @At("RETURN"), cancellable = true)
    private void aura$heldItemLight(BlockPos pos, CallbackInfoReturnable<Integer> cir) {
        int extra = DynamicLights.levelAt(pos);
        if (extra <= 0) return;
        int packed = cir.getReturnValue();
        int block = (packed >>> 4) & 15;
        int sky = (packed >>> 20) & 15;
        if (extra > block) cir.setReturnValue(LightmapTextureManager.pack(extra, sky));
    }
}
