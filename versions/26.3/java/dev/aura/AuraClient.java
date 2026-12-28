package dev.aura;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.network.chat.Component;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Initial compatibility port for Minecraft 26.3.
 * Minecraft 26.x is unobfuscated and uses Mojang class names directly.
 */
public final class AuraClient implements ClientModInitializer {
    private static final Logger LOGGER = LoggerFactory.getLogger("Aura Client 26.3");
    private static KeyMapping menuKey;

    @Override
    public void onInitializeClient() {
        menuKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.aura.menu",
                InputConstants.Type.KEYBOARD,
                InputConstants.KEY_P,
                KeyMapping.Category.MISC
        ));

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (menuKey.consumeClick()) {
                if (client.gui != null) {
                    client.gui.getChat().addMessage(
                            Component.literal("Aura Client 26.3: compatibility profile loaded.")
                    );
                }
            }
        });
        LOGGER.info("Aura Client compatibility layer loaded for Minecraft 26.3 (Java 25).");
    }
}
