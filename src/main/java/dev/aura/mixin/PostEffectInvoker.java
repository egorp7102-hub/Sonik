package dev.aura.mixin;

import net.minecraft.client.render.GameRenderer;
import net.minecraft.util.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(GameRenderer.class)
public interface PostEffectInvoker {
    @Invoker("setPostProcessor")
    void aura$setPostProcessor(Identifier id);
}
