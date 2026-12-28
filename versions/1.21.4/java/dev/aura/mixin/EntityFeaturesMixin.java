package dev.aura.mixin;

import dev.aura.AuraEntityTypeState;
import dev.aura.EntityFeatures;
import net.minecraft.client.render.entity.LivingEntityRenderer;
import net.minecraft.client.render.entity.state.LivingEntityRenderState;
import net.minecraft.entity.LivingEntity;
import net.minecraft.registry.Registries;
import net.minecraft.util.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LivingEntityRenderer.class)
public abstract class EntityFeaturesMixin {
    @Redirect(method = "getRenderLayer",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/render/entity/LivingEntityRenderer;getTexture(Lnet/minecraft/client/render/entity/state/LivingEntityRenderState;)Lnet/minecraft/util/Identifier;"))
    private Identifier aura$textureVariant(@SuppressWarnings("rawtypes") LivingEntityRenderer renderer,
                                             LivingEntityRenderState state) {
        return EntityFeatures.textureVariant(renderer.getTexture(state), state);
    }

    @Inject(method = "updateRenderState(Lnet/minecraft/entity/LivingEntity;Lnet/minecraft/client/render/entity/state/LivingEntityRenderState;F)V",
            at = @At("TAIL"))
    private void aura$entityResources(LivingEntity entity, LivingEntityRenderState state,
                                      float tickProgress, CallbackInfo info) {
        String id = Registries.ENTITY_TYPE.getId(entity.getType()).toString();
        ((AuraEntityTypeState) state).aura$setEntityTypeId(id);
        EntityFeatures.applyModelScale(id, state);
    }
}
