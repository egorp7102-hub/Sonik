package dev.aura.mixin;

import dev.aura.AuraClient;
import dev.aura.Skin;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.entity.PlayerEntityRenderer;
import net.minecraft.client.render.entity.state.PlayerEntityRenderState;
import net.minecraft.util.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Applies the local PNG selected in Aura Skin Studio to the local player only. */
@Mixin(PlayerEntityRenderer.class)
public class SkinMixin {
    @Inject(
            method = "getTexture(Lnet/minecraft/client/render/entity/state/PlayerEntityRenderState;)Lnet/minecraft/util/Identifier;",
            at = @At("HEAD"),
            cancellable = true
    )
    private void aura$customSkin(PlayerEntityRenderState state, CallbackInfoReturnable<Identifier> info) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (AuraClient.config != null && AuraClient.config.skin
                && client.player != null && state.id == client.player.getId()) {
            Identifier skin = Skin.get();
            if (skin != null) info.setReturnValue(skin);
        }
    }
}
