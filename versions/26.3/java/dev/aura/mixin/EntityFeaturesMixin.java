package dev.aura.mixin;

import dev.aura.EntityFeatures;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Lightweight Aura texture variants and model scaling for entity render states. */
@Mixin(LivingEntityRenderer.class)
public abstract class EntityFeaturesMixin {
    @Redirect(method = "getRenderLayer",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/entity/LivingEntityRenderer;getTextureLocation(Lnet/minecraft/client/render/entity/state/LivingEntityRenderState;)Lnet/minecraft/resources/Identifier;"),
            require = 0)
    @SuppressWarnings({"rawtypes", "unchecked"})
    private Identifier aura$textureVariant(LivingEntityRenderer renderer, LivingEntityRenderState state) {
        return EntityFeatures.textureVariant(renderer.getTextureLocation(state), state);
    }

    @Inject(method = "extractRenderState", at = @At("TAIL"), require = 0)
    private void aura$modelScale(LivingEntity entity, LivingEntityRenderState state,
                                 float partialTick, CallbackInfo info) {
        EntityFeatures.applyModelScale(entity, state);
    }
}
