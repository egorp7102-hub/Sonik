package dev.aura;

/** Internal render-state bridge for the grounded state of dropped items. */
public interface AuraItemGroundState {
    boolean aura$isGrounded();
    void aura$setGrounded(boolean grounded);
}
