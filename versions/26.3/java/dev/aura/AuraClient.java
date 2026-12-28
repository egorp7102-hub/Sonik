package dev.aura;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.KeyMapping;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.lwjgl.glfw.GLFW;

/**
 * Functional base port for Minecraft 26.3.
 * This target uses Mojang class names and Java 25; the old Yarn sources are not reused.
 */
public final class AuraClient implements ClientModInitializer {
    private static final Logger LOGGER = LoggerFactory.getLogger("Aura Client 26.3");
    public static Config config;
    private static KeyMapping menuKey;
    private static KeyMapping hudKey;

    @Override
    public void onInitializeClient() {
        config = Config.load();
        menuKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.aura.menu", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_RIGHT_SHIFT, KeyMapping.Category.MISC));
        hudKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.aura.hud", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_F8, KeyMapping.Category.MISC));

        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("aura", "hud"),
                (graphics, deltaTracker) -> renderHud(graphics));

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (menuKey.consumeClick()) {
                client.setScreen(client.screen instanceof AuraScreen ? null : new AuraScreen());
            }
            while (hudKey.consumeClick()) {
                config.showName = !config.showName;
                config.save();
                if (client.player != null) {
                    client.gui.setOverlayMessage(net.minecraft.network.chat.Component.literal(
                            "Aura HUD: " + (config.showName ? "включён" : "выключен")), false);
                }
            }
        });
        LOGGER.info("Aura Client functional base loaded for Minecraft 26.3 (Java 25).");
    }

    private void renderHud(net.minecraft.client.gui.GuiGraphics graphics) {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null || client.screen != null) return;
        int y = 8;
        if (config.showName) {
            graphics.text(client.font, "Aura · " + client.player.getName().getString(), 8, y, 0xFFE6C7FF);
            y += 12;
        }
        if (config.showCoordinates) {
            String coords = String.format("XYZ: %.1f / %.1f / %.1f",
                    client.player.getX(), client.player.getY(), client.player.getZ());
            graphics.text(client.font, coords, 8, y, 0xFFFFFFFF);
            y += 12;
        }
        if (config.showFps) {
            graphics.text(client.font, "FPS: " + client.getFps(), 8, y, 0xFFB9B3D6);
            y += 12;
        }
        if (config.showKeys) {
            long window = client.getWindow().handle();
            String keys = "W " + key(window, GLFW.GLFW_KEY_W) + "  A " + key(window, GLFW.GLFW_KEY_A)
                    + "  S " + key(window, GLFW.GLFW_KEY_S) + "  D " + key(window, GLFW.GLFW_KEY_D);
            graphics.text(client.font, keys, 8, y, 0xFFE6C7FF);
        }
    }

    private String key(long window, int code) {
        return GLFW.glfwGetKey(window, code) == GLFW.GLFW_PRESS ? "■" : "□";
    }
}
