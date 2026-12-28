package dev.aura;

/** Internal bridge storing an entity type id on a render-state instance. */
public interface AuraEntityTypeState {
    String aura$getEntityTypeId();
    void aura$setEntityTypeId(String id);
}
