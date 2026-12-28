package dev.aura.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.aura.AuraClient;
import dev.aura.AuraItemGroundState;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.ItemEntityRenderer;
import net.minecraft.client.renderer.entity.state.ItemEntityRenderState;
import net.minecraft.client.renderer.state.CameraRenderState;
import net.minecraft.world.entity.item.ItemEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Lightweight dropped-item presentation: flat on the ground and gently rotating in the air. */
@Mixin(ItemEntityRenderer.class)
public abstract class ItemPhysicsMixin {
    @Inject(method = "extractRenderState(Lnet/minecraft/world/entity/item/ItemEntity;Lnet/minecraft/client/renderer/entity/state/ItemEntityRenderState;F)V",
            at = @At("TAIL"), require = 0)
    private void aura$rememberGround(ItemEntity entity, ItemEntityRenderState state,
                                     float partialTick, CallbackInfo info) {
        ((AuraItemGroundState) state).aura$setGrounded(entity.onGround());
    }

    @Inject(method = "submit(Lnet/minecraft/client/renderer/entity/state/ItemEntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/CameraRenderState;)V",
            at = @At("HEAD"), require = 0)
    private void aura$beginPhysics(ItemEntityRenderState state, PoseStack matrices,
                                   SubmitNodeCollector collector, CameraRenderState camera,
                                   CallbackInfo info) {
        if (AuraClient.config == null || !AuraClient.config.itemPhysics) return;
        matrices.pushPose();
        if (((AuraItemGroundState) state).aura$isGrounded()) {
            matrices.translate(0.0D, 0.025D, 0.0D);
            matrices.mulPose(Axis.XP.rotationDegrees(90.0F));
        } else {
            matrices.mulPose(Axis.YP.rotationDegrees(state.ageInTicks * 18.0F));
        }
    }

    @Inject(method = "submit(Lnet/minecraft/client/renderer/entity/state/ItemEntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/CameraRenderState;)V",
            at = @At("RETURN"), require = 0)
    private void aura$endPhysics(ItemEntityRenderState state, PoseStack matrices,
                                 SubmitNodeCollector collector, CameraRenderState camera,
                                 CallbackInfo info) {
        if (AuraClient.config != null && AuraClient.config.itemPhysics) matrices.popPose();
    }
}
