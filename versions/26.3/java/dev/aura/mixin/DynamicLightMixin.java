package dev.aura.mixin;

import dev.aura.DynamicLights;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.core.BlockPos;
import net.minecraft.util.LightCoordsUtil;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(targets = "net.minecraft.client.renderer.LevelRenderer")
public abstract class DynamicLightMixin {
    @Inject(method = "getLightColor(Lnet/minecraft/client/renderer/block/BlockAndTintGetter;Lnet/minecraft/core/BlockPos;)I",
            at = @At("RETURN"), cancellable = true)
    private static void aura$heldItemLight(BlockAndTintGetter level, BlockPos pos,
                                           CallbackInfoReturnable<Integer> cir) {
        int extra = DynamicLights.levelAt(pos);
        if (extra <= 0) return;
        int current = cir.getReturnValue();
        int block = LightCoordsUtil.block(current);
        int sky = LightCoordsUtil.sky(current);
        if (extra > block) cir.setReturnValue(LightCoordsUtil.pack(extra, sky));
    }
}
