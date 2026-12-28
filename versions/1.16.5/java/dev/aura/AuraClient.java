package dev.aura;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.text.LiteralText;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.lwjgl.glfw.GLFW;

/**
 * Рабочий legacy-профиль Aura для Minecraft 1.16.5.
 * Использует API старой игры и байткод Java 8; неподдерживаемые новые эффекты не имитируются.
 */
public final class AuraClient implements ClientModInitializer {
    private static final Logger LOGGER = LogManager.getLogger("Aura Client 1.16.5");
    public static Config config;
    private static KeyBinding menuKey;
    private static KeyBinding hudKey;

    @Override
    public void onInitializeClient() {
        config = Config.load();
        menuKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.aura.menu", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_RIGHT_SHIFT, "key.categories.misc"));
        hudKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.aura.hud", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_F8, "key.categories.misc"));

        ClientTickEvents.END_CLIENT_TICK.register(this::onTick);
        HudRenderCallback.EVENT.register((matrices, tickDelta) -> renderHud(MinecraftClient.getInstance(), matrices));
        LOGGER.info("Aura Client legacy features loaded for Minecraft 1.16.5");
    }

    private void onTick(MinecraftClient client) {
        while (menuKey.wasPressed()) {
            if (client.currentScreen instanceof LegacyAuraScreen) {
                client.openScreen(null);
            } else if (client.currentScreen == null) {
                client.openScreen(new LegacyAuraScreen());
            }
        }
        while (hudKey.wasPressed()) {
            config.showName = !config.showName;
            config.save();
            if (client.player != null) {
                client.inGameHud.getChatHud().addMessage(new LiteralText(
                        "Aura HUD: " + (config.showName ? "включён" : "выключен")));
            }
        }
    }

    private void renderHud(MinecraftClient client, net.minecraft.client.util.math.MatrixStack matrices) {
        if (client.player == null || client.currentScreen != null) return;
        int y = 8;
        if (config.showName) {
            client.textRenderer.draw(matrices, "Aura · " + client.player.getName().asString(), 8.0F, y, 0xFFE6C7FF);
            y += 11;
        }
        if (config.showCoordinates) {
            String coords = String.format("XYZ: %.1f / %.1f / %.1f",
                    client.player.getX(), client.player.getY(), client.player.getZ());
            client.textRenderer.draw(matrices, coords, 8.0F, y, 0xFFFFFFFF);
            y += 11;
        }
        if (config.showFps) {
            client.textRenderer.draw(matrices, client.fpsDebugString, 8.0F, y, 0xFFB9B3D6);
        }
        if (config.showKeys) {
            String keys = "W " + key(client, GLFW.GLFW_KEY_W) + "  A " + key(client, GLFW.GLFW_KEY_A)
                    + "  S " + key(client, GLFW.GLFW_KEY_S) + "  D " + key(client, GLFW.GLFW_KEY_D);
            client.textRenderer.draw(matrices, keys, 8.0F, y + 12, 0xFFE6C7FF);
        }
    }

    private String key(MinecraftClient client, int code) {
        return GLFW.glfwGetKey(client.getWindow().getHandle(), code) == GLFW.GLFW_PRESS ? "■" : "□";
    }
}
