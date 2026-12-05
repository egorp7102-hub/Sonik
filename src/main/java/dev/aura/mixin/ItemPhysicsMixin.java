package dev.aura.mixin;

import dev.aura.AuraClient;
import dev.aura.FlatItem;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.entity.ItemEntityRenderer;
import net.minecraft.client.render.entity.state.ItemEntityRenderState;
import net.minecraft.client.render.state.CameraRenderState;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.ItemEntity;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.random.Random;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Выброшенные предметы лежат на полу, а в полёте кувыркаются. */
@Mixin(ItemEntityRenderer.class)
public class ItemPhysicsMixin {
    @Unique
    private final Random aura$random = Random.create();

    @Inject(method = "updateRenderState(Lnet/minecraft/entity/ItemEntity;Lnet/minecraft/client/render/entity/state/ItemEntityRenderState;F)V",
            at = @At("TAIL"))
    private void aura$ground(ItemEntity entity, ItemEntityRenderState state, float tickProgress, CallbackInfo info) {
        ((FlatItem) state).aura$setOnGround(entity.isOnGround());
    }

    @Inject(method = "render(Lnet/minecraft/client/render/entity/state/ItemEntityRenderState;Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/command/OrderedRenderCommandQueue;Lnet/minecraft/client/render/state/CameraRenderState;)V",
            at = @At("HEAD"), cancellable = true)
    private void aura$physics(ItemEntityRenderState state, MatrixStack matrices, OrderedRenderCommandQueue queue,
                              CameraRenderState camera, CallbackInfo info) {
        if (!AuraClient.config.itemPhysics || state.itemRenderState.isEmpty()) return;
        Box box = state.itemRenderState.getModelBoundingBox();
        Vec3d center = box.getCenter();
        float tilt = ((FlatItem) state).aura$isOnGround() ? 90f : state.age * 18f;
        matrices.push();
        matrices.translate(0.0, box.getLengthZ() / 2 + 0.02, 0.0);
        matrices.multiply(RotationAxis.POSITIVE_Y.rotation(state.uniqueOffset));
        matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(tilt));
        matrices.translate(-center.x, -center.y, -center.z);
        ItemEntityRenderer.render(matrices, queue, state.light, state, aura$random, box);
        matrices.pop();
        info.cancel();
    }
}
