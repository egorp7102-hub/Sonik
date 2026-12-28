package dev.aura;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.text.LiteralText;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.lwjgl.glfw.GLFW;

/**
 * Initial compatibility port for Minecraft 1.16.5.
 * The old game APIs are isolated here so newer-version code is not mixed in.
 */
public final class AuraClient implements ClientModInitializer {
    private static final Logger LOGGER = LogManager.getLogger("Aura Client 1.16.5");
    private static boolean menuKeyWasDown;

    @Override
    public void onInitializeClient() {
        ClientTickEvents.END_CLIENT_TICK.register(this::onTick);
        HudRenderCallback.EVENT.register((matrices, tickDelta) -> {
            MinecraftClient client = MinecraftClient.getInstance();
            if (client.player != null && client.textRenderer != null) {
                client.textRenderer.draw(matrices, "AURA CLIENT 1.16.5", 8.0F, 8.0F, 0xFFE6C7FF);
            }
        });
        LOGGER.info("Aura Client compatibility layer loaded for Minecraft 1.16.5");
    }

    private void onTick(MinecraftClient client) {
        boolean menuKeyDown = client.getWindow() != null
                && GLFW.glfwGetKey(client.getWindow().getHandle(), GLFW.GLFW_KEY_RIGHT_SHIFT) == GLFW.GLFW_PRESS;
        if (menuKeyDown && !menuKeyWasDown && client.player != null && client.inGameHud != null) {
            client.inGameHud.getChatHud().addMessage(
                    new LiteralText("Aura Client 1.16.5: legacy profile loaded.")
            );
        }
        menuKeyWasDown = menuKeyDown;
    }
}
