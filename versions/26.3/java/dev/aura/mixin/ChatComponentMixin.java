package dev.aura.mixin;

import dev.aura.ChatAnimation;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Sends each new vanilla chat line to Aura's smooth arrival animation. */
@Mixin(targets = "net.minecraft.client.gui.components.ChatComponent")
public abstract class ChatComponentMixin {
    @Inject(method = "addMessage", at = @At("TAIL"), require = 0)
    private void aura$chatMessage(Component message, CallbackInfo info) {
        ChatAnimation.onMessage(message);
    }
}
