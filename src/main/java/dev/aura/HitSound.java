package dev.aura;

import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.ActionResult;

/** Свой звук при ударе. Слышно только у себя. */
public final class HitSound {
    private HitSound() {
    }

    public static void register() {
        AttackEntityCallback.EVENT.register((player, world, hand, entity, hitResult) -> {
            MinecraftClient client = MinecraftClient.getInstance();
            if (client.player == null || player != client.player) return ActionResult.PASS;
            RegistryEntry<SoundEvent> sound = switch (AuraClient.config.hitSound) {
                case 1 -> SoundEvents.ENTITY_PLAYER_ATTACK_STRONG;
                case 2 -> SoundEvents.ENTITY_PLAYER_ATTACK_CRIT;
                case 3 -> SoundEvents.ENTITY_PLAYER_ATTACK_WEAK;
                default -> null;
            };
            if (sound != null) {
                client.getSoundManager().play(PositionedSoundInstance.master(sound, 1f));
            }
            return ActionResult.PASS;
        });
    }
}
