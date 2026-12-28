package dev.aura.mixin;

import dev.aura.AuraEntityTypeState;
import net.minecraft.client.render.entity.state.EntityRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(EntityRenderState.class)
public abstract class EntityRenderStateMixin implements AuraEntityTypeState {
    @Unique private String aura$entityTypeId = "";

    @Override
    public String aura$getEntityTypeId() {
        return aura$entityTypeId;
    }

    @Override
    public void aura$setEntityTypeId(String id) {
        aura$entityTypeId = id == null ? "" : id;
    }
}
