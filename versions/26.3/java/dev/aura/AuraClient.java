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

/** Functional base port for Minecraft 26.3 using the new SDL and GUI APIs. */
public final class AuraClient implements ClientModInitializer {
    private static final Logger LOGGER = LoggerFactory.getLogger("Aura Client 26.3");
    public static Config config;
    private static KeyMapping menuKey;
    private static KeyMapping hudKey;

    @Override
    public void onInitializeClient() {
        config = Config.load();
        // 26.3 uses SDL scancode constants rather than GLFW key codes.
        menuKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.aura.menu", InputConstants.Type.KEYBOARD, InputConstants.KEY_P, KeyMapping.Category.MISC));
        hudKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.aura.hud", InputConstants.Type.KEYBOARD, InputConstants.KEY_O, KeyMapping.Category.MISC));

        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("aura", "hud"),
                (graphics, deltaTracker) -> renderHud(graphics));

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (menuKey.consumeClick()) {
                client.gui.setScreen(client.gui.screen() instanceof AuraScreen ? null : new AuraScreen());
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

    private void renderHud(net.minecraft.client.gui.GuiGraphicsExtractor graphics) {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null || client.gui.screen() != null) return;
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
        }
        // Key-state visualization is omitted until the Fabric SDL input API is verified.
    }
}
