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
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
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
    }

    @Inject(method = "renderFirstPersonItem", at = @At("RETURN"))
    private void aura$restoreHand(AbstractClientPlayerEntity player, float tickProgress, float pitch, Hand hand,
                                  float swingProgress, ItemStack item, float equipProgress, MatrixStack matrices,
                                  OrderedRenderCommandQueue queue, int light, CallbackInfo info) {
        matrices.pop();
    }
}
