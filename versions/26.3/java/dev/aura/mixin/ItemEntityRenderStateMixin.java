package dev.aura.mixin;

import dev.aura.AuraItemGroundState;
import net.minecraft.client.renderer.entity.state.ItemEntityRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(ItemEntityRenderState.class)
public abstract class ItemEntityRenderStateMixin implements AuraItemGroundState {
    @Unique private boolean aura$grounded;

    @Override
    public boolean aura$isGrounded() {
        return aura$grounded;
    }

    @Override
    public void aura$setGrounded(boolean grounded) {
        aura$grounded = grounded;
    }
}
