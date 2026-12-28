package dev.aura.mixin;

import dev.aura.AuraClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.hud.ChatHud;
import net.minecraft.client.gui.hud.MessageIndicator;
import net.minecraft.network.message.MessageSignatureData;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Smooth chat slide-in animation for Minecraft 1.21.4. */
@Mixin(ChatHud.class)
public abstract class ChatHudMixin {
    @Unique private static long aura$lastMessageNanos;
    @Unique private boolean aura$chatPushed;

    @Inject(method = "addMessage(Lnet/minecraft/text/Text;)V", at = @At("TAIL"))
    private void aura$noteSimpleMessage(Text message, CallbackInfo info) {
        aura$lastMessageNanos = System.nanoTime();
    }

    @Inject(method = "addMessage(Lnet/minecraft/text/Text;Lnet/minecraft/network/message/MessageSignatureData;Lnet/minecraft/client/gui/hud/MessageIndicator;)V",
            at = @At("TAIL"))
    private void aura$noteSignedMessage(Text message, MessageSignatureData signature,
                                        MessageIndicator indicator, CallbackInfo info) {
        aura$lastMessageNanos = System.nanoTime();
    }

    @Inject(method = "render(Lnet/minecraft/client/gui/DrawContext;IIIZ)V", at = @At("HEAD"))
    private void aura$animateChat(DrawContext context, int currentTick, int mouseX, int mouseY,
                                  boolean focused, CallbackInfo info) {
        aura$chatPushed = false;
        if (AuraClient.config == null || AuraClient.config.chatAnim == 0 || aura$lastMessageNanos == 0L) return;
        float progress = Math.max(0.0f, Math.min(1.0f,
                (System.nanoTime() - aura$lastMessageNanos) / 190_000_000.0f));
        if (progress >= 1.0f) return;
        float remaining = 1.0f - progress;
        context.getMatrices().push();
        context.getMatrices().translate(0.0f, remaining * remaining * 7.0f, 0.0f);
        aura$chatPushed = true;
    }

    @Inject(method = "render(Lnet/minecraft/client/gui/DrawContext;IIIZ)V", at = @At("RETURN"))
    private void aura$restoreChat(DrawContext context, int currentTick, int mouseX, int mouseY,
                                  boolean focused, CallbackInfo info) {
        if (aura$chatPushed) {
            context.getMatrices().pop();
            aura$chatPushed = false;
        }
    }
}
