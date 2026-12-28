package dev.aura.mixin;

import dev.aura.DynamicLights;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.WorldRenderer;
import net.minecraft.block.BlockState;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.BlockRenderView;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(WorldRenderer.class)
public abstract class DynamicLightMixin {
    @Inject(method = "getLightmapCoordinates(Lnet/minecraft/world/BlockRenderView;Lnet/minecraft/util/math/BlockPos;)I",
            at = @At("RETURN"), cancellable = true)
    private static void aura$addHeldLight(BlockRenderView world, BlockPos pos,
                                          CallbackInfoReturnable<Integer> cir) {
        aura$apply(world, pos, cir);
    }

    @Inject(method = "getLightmapCoordinates(Lnet/minecraft/world/BlockRenderView;Lnet/minecraft/block/BlockState;Lnet/minecraft/util/math/BlockPos;)I",
            at = @At("RETURN"), cancellable = true)
    private static void aura$addHeldLightWithState(BlockRenderView world, BlockState state, BlockPos pos,
                                                   CallbackInfoReturnable<Integer> cir) {
        aura$apply(world, pos, cir);
    }

    private static void aura$apply(BlockRenderView world, BlockPos pos, CallbackInfoReturnable<Integer> cir) {
        int extra = DynamicLights.blockLight(world, pos);
        if (extra <= 0) return;
        int current = cir.getReturnValue();
        int block = (current >>> 4) & 15;
        int sky = (current >>> 20) & 15;
        if (extra > block) cir.setReturnValue(LightmapTextureManager.pack(extra, sky));
    }
}
