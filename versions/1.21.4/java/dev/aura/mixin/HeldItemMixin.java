package dev.aura.mixin;

import dev.aura.AuraClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.item.HeldItemRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Arm;
import net.minecraft.util.Hand;
import net.minecraft.util.math.RotationAxis;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Smooth first-person item equip and Aura Punchy swing effects for 1.21.4. */
@Mixin(HeldItemRenderer.class)
public class HeldItemMixin {
    @ModifyVariable(method = "renderFirstPersonItem", at = @At("HEAD"), argsOnly = true, ordinal = 3)
    private float aura$smoothSwap(float progress) {
        if (!AuraClient.config.smoothSwapping) return progress;
        float value = Math.max(0.0f, Math.min(1.0f, progress));
        return value * value * (3.0f - 2.0f * value);
    }

    @Inject(method = "renderFirstPersonItem", at = @At("HEAD"))
    private void aura$preparePunchy(AbstractClientPlayerEntity player, float tickProgress, float pitch, Hand hand,
                                    float swingProgress, ItemStack item, float equipProgress,
                                    MatrixStack matrices, VertexConsumerProvider consumers, int light,
                                    CallbackInfo info) {
        matrices.push();
        Arm arm = hand == Hand.MAIN_HAND ? player.getMainArm() : player.getMainArm().getOpposite();
        float side = arm == Arm.RIGHT ? 0.56f : -0.56f;
        aura$swing(matrices, swingProgress, side);
    }

    private static void aura$swing(MatrixStack matrices, float progress, float side) {
        int style = AuraClient.config.swingAnim;
        if (style <= 0 || progress <= 0.0f) return;
        float[] powers = {0.6f, 1.0f, 1.5f};
        float power = powers[Math.max(0, Math.min(2, AuraClient.config.swingPower))];
        float swing = (float) Math.sin(progress * Math.PI);
        float direction = side > 0 ? 1.0f : -1.0f;
        matrices.translate(side, -0.52f, -0.72f);
        switch (style) {
            case 1:
                matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(-55.0f * swing * power * direction));
                matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-20.0f * swing * power));
                break;
            case 2:
                matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-85.0f * swing * power));
                matrices.translate(0.0f, 0.12f * swing * power, 0.0f);
                break;
            case 3:
                matrices.translate(0.0f, 0.0f, -0.65f * swing * power);
                matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(12.0f * swing * power));
                break;
            case 4:
                matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(360.0f * progress * power * direction));
                break;
            case 5:
                matrices.translate(-0.1f * direction * swing * power, -0.18f * swing * power, 0.0f);
                matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-45.0f * swing * power));
                matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(30.0f * swing * power * direction));
                break;
            default:
                break;
        }
        matrices.translate(-side, 0.52f, 0.72f);
    }

    @Inject(method = "renderFirstPersonItem", at = @At("RETURN"))
    private void aura$restorePunchy(AbstractClientPlayerEntity player, float tickProgress, float pitch, Hand hand,
                                    float swingProgress, ItemStack item, float equipProgress,
                                    MatrixStack matrices, VertexConsumerProvider consumers, int light,
                                    CallbackInfo info) {
        matrices.pop();
    }
}
