package dev.aura.mixin;

import dev.aura.FlatItem;
import net.minecraft.client.render.entity.state.ItemEntityRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(ItemEntityRenderState.class)
public class ItemStateMixin implements FlatItem {
    @Unique
    private boolean aura$onGround;

    @Override
    public void aura$setOnGround(boolean value) {
        aura$onGround = value;
    }

    @Override
    public boolean aura$isOnGround() {
        return aura$onGround;
    }
}
