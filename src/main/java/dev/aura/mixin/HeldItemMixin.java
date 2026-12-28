package dev.aura.mixin;

import dev.aura.AuraClient;
import dev.aura.Config;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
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

/** Двигает и масштабирует предмет в каждой руке при виде от первого лица. */
@Mixin(HeldItemRenderer.class)
public class HeldItemMixin {
    @Inject(method = "renderFirstPersonItem", at = @At("HEAD"))
    private void aura$moveHand(AbstractClientPlayerEntity player, float tickProgress, float pitch, Hand hand,
                               float swingProgress, ItemStack item, float equipProgress, MatrixStack matrices,
                               OrderedRenderCommandQueue queue, int light, CallbackInfo info) {
        matrices.push();
        Arm arm = hand == Hand.MAIN_HAND ? player.getMainArm() : player.getMainArm().getOpposite();
        Config.HandPos pos = arm == Arm.RIGHT ? AuraClient.config.rightHand : AuraClient.config.leftHand;
        float side = arm == Arm.RIGHT ? 0.56f : -0.56f;
        float scale = Math.max(10, Math.min(200, pos.scale)) / 100f;
        matrices.translate(pos.x / 100f, pos.y / 100f, -pos.z / 100f);
        if (AuraClient.config.lowShield && item.isOf(net.minecraft.item.Items.SHIELD)) matrices.translate(0f, -0.25f, 0f);
        // масштаб вокруг самой руки, иначе на экране размер не меняется
        matrices.translate(side, -0.52f, -0.72f);
        matrices.scale(scale, scale, scale);
        matrices.translate(-side, 0.52f, 0.72f);
        aura$swing(matrices, swingProgress, side);
    }

    /** Плавная кривая смены предмета вместо резкого линейного перехода. */
    @ModifyVariable(method = "renderFirstPersonItem", at = @At("HEAD"), argsOnly = true, ordinal = 3)
    private float aura$smoothSwap(float progress) {
        if (!AuraClient.config.smoothSwapping) return progress;
        float value = Math.max(0.0f, Math.min(1.0f, progress));
        return value * value * (3.0f - 2.0f * value);
    }

    /** Свои анимации удара: добавляются к обычному замаху и меняют его вид. */
    private static void aura$swing(MatrixStack matrices, float progress, float side) {
        int style = AuraClient.config.swingAnim;
        if (style <= 0 || progress <= 0f) return;
        float[] power = {0.6f, 1f, 1.5f};
        float k = power[Math.max(0, Math.min(2, AuraClient.config.swingPower))];
        float s = (float) Math.sin(progress * Math.PI);
        float dir = side > 0 ? 1f : -1f;
        matrices.translate(side, -0.52f, -0.72f);
        switch (style) {
            case 1 -> { // слэш по диагонали
                matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(-55f * s * k * dir));
                matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-20f * s * k));
            }
            case 2 -> { // рубящий сверху вниз
                matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-85f * s * k));
                matrices.translate(0f, 0.12f * s * k, 0f);
            }
            case 3 -> { // тычок вперёд
                matrices.translate(0f, 0f, -0.65f * s * k);
                matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(12f * s * k));
            }
            case 4 -> // вращение вокруг оси предмета
                matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(360f * progress * k * dir));
            case 5 -> { // как в старых версиях: предмет опускается и бьёт по дуге
                matrices.translate(-0.1f * dir * s * k, -0.18f * s * k, 0f);
                matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-45f * s * k));
                matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(30f * s * k * dir));
            }
            default -> {
            }
        }
        matrices.translate(-side, 0.52f, 0.72f);
    }

    @Inject(method = "renderFirstPersonItem", at = @At("RETURN"))
    private void aura$restoreHand(AbstractClientPlayerEntity player, float tickProgress, float pitch, Hand hand,
                                  float swingProgress, ItemStack item, float equipProgress, MatrixStack matrices,
                                  OrderedRenderCommandQueue queue, int light, CallbackInfo info) {
        matrices.pop();
    }
}
