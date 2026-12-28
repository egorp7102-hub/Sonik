package dev.aura.mixin;

import dev.aura.AuraClient;
import dev.aura.ChatAnimation;
import net.minecraft.client.gui.hud.ChatHud;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Smoothly moves newly added chat lines into their normal position. */
@Mixin(ChatHud.class)
public abstract class ChatHudMixin {
    @Inject(method = "addMessage(Lnet/minecraft/text/Text;)V", at = @At("TAIL"))
    private void aura$newMessage(Text message, CallbackInfo info) {
        ChatAnimation.onMessage();
    }

    @Inject(method = "render", at = @At("HEAD"))
    private void aura$animateChat(MatrixStack matrices, int tick, int mouseX, int mouseY,
                                  boolean focused, CallbackInfo info) {
        if (AuraClient.config != null && AuraClient.config.smoothChat) {
            matrices.push();
            matrices.translate(0.0D, ChatAnimation.updateOffset(), 0.0D);
        }
    }

    @Inject(method = "render", at = @At("RETURN"))
    private void aura$restoreChat(MatrixStack matrices, int tick, int mouseX, int mouseY,
                                  boolean focused, CallbackInfo info) {
        if (AuraClient.config != null && AuraClient.config.smoothChat) matrices.pop();
    }
}
