package dev.aura.mixin;

import dev.aura.AuraClient;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.ItemEntityRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.ItemEntity;
import net.minecraft.util.math.RotationAxis;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Физика предметов для 1.21.4: лежащие на земле предметы ложатся плашмя,
 * летящие кувыркаются. Поворачиваем матрицу до стандартной отрисовки.
 * Если сигнатура метода в этой версии другая, инъекция тихо не применится (defaultRequire = 0).
 */
@Mixin(ItemEntityRenderer.class)
public class ItemPhysicsMixin {
    @Inject(method = "render(Lnet/minecraft/entity/ItemEntity;FFLnet/minecraft/client/util/math/MatrixStack;"
            + "Lnet/minecraft/client/render/VertexConsumerProvider;I)V", at = @At("HEAD"))
    private void aura$physics(ItemEntity entity, float yaw, float tickDelta, MatrixStack matrices,
                              VertexConsumerProvider vertexConsumers, int light, CallbackInfo info) {
        if (!AuraClient.config.itemPhysics) return;
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.world == null) return;
        float time = client.world.getTime() + tickDelta;
        if (entity.isOnGround()) {
            matrices.translate(0.0, 0.05, 0.0);
            matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(90f));
        } else {
            float spin = (time * 18f + entity.getId() * 37f) % 360f;
            matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(spin));
        }
    }
}
