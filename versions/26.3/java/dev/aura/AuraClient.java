package dev.aura;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.KeyMapping;
import net.minecraft.resources.Identifier;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Functional base port for Minecraft 26.3 using the new SDL and GUI APIs. */
public final class AuraClient implements ClientModInitializer {
    private static final Logger LOGGER = LoggerFactory.getLogger("Aura Client 26.3");
    public static Config config;
    private static KeyMapping menuKey;
    private static KeyMapping hudKey;
    private static int particleTick;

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
            SmoothBoot.tick();
            while (menuKey.consumeClick()) {
                client.gui.setScreen(client.gui.screen() instanceof AuraScreen ? null : new AuraScreen());
            }
            while (hudKey.consumeClick()) {
                config.showName = !config.showName;
                config.save();
                LOGGER.info("Aura HUD name toggle: {}", config.showName);
            }
        });
        ClientTickEvents.END_CLIENT_TICK.register(AuraClient::tickParticles);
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
        if (config.dynamicCrosshair) {
            double vx = client.player.getDeltaMovement().x;
            double vz = client.player.getDeltaMovement().z;
            float spread = (float) Math.min(7.0, Math.sqrt(vx * vx + vz * vz) * 10.0);
            if (client.player.isSprinting()) spread += 1.5F;
            int cx = client.getWindow().getGuiScaledWidth() / 2;
            int cy = client.getWindow().getGuiScaledHeight() / 2;
            int gap = 5 + Math.round(spread);
            graphics.fill(cx - 1, cy - gap - 5, cx + 1, cy - gap, 0xFFE4C7FF);
            graphics.fill(cx - 1, cy + gap, cx + 1, cy + gap + 5, 0xFFE4C7FF);
            graphics.fill(cx - gap - 5, cy - 1, cx - gap, cy + 1, 0xFFE4C7FF);
            graphics.fill(cx + gap, cy - 1, cx + gap + 5, cy + 1, 0xFFE4C7FF);
        }
        if (config.minimap && client.level != null) {
            int right = client.getWindow().getGuiScaledWidth() - 12;
            int top = 12;
            int size = 78;
            int left = right - size;
            graphics.fill(left, top, right, top + size, 0xA0181028);
            graphics.fill(left + 1, top + 1, right - 1, top + size - 1, 0x70221B35);
            int cx = left + size / 2;
            int cy = top + size / 2;
            graphics.fill(cx - 2, cy - 2, cx + 3, cy + 3, 0xFFBFA0FF);
            double yaw = Math.toRadians(client.player.getYRot());
            double sin = Math.sin(yaw);
            double cos = Math.cos(yaw);
            double range = 80.0;
            for (net.minecraft.client.player.AbstractClientPlayer other : client.level.players()) {
                if (other == client.player) continue;
                double dx = other.getX() - client.player.getX();
                double dz = other.getZ() - client.player.getZ();
                double side = dx * cos + dz * sin;
                double forward = -dx * sin + dz * cos;
                int px = cx + (int) Math.round(side / range * 32.0);
                int py = cy - (int) Math.round(forward / range * 32.0);
                if (px < left + 3 || px > right - 4 || py < top + 3 || py > top + size - 4) continue;
                graphics.fill(px - 2, py - 2, px + 3, py + 3, 0xFFFF7070);
            }
        }
        // Key-state visualization is omitted until the Fabric SDL input API is verified.
    }
    private static void tickParticles(Minecraft client) {
        if (client.player == null || client.level == null || client.gui.screen() != null
                || !config.auraParticles || ++particleTick % 4 != 0) return;
        ParticleOptions particle;
        switch (Math.floorMod(config.particleStyle, 3)) {
            case 1 -> particle = ParticleTypes.HEART;
            case 2 -> particle = ParticleTypes.CRIT;
            default -> particle = ParticleTypes.END_ROD;
        }
        double angle = particleTick * 0.16;
        for (int i = 0; i < 2; i++) {
            double a = angle + i * Math.PI;
            client.level.addParticle(particle,
                    client.player.getX() + Math.cos(a) * 0.65,
                    client.player.getY() + 1.0 + Math.sin(angle * 0.5) * 0.25,
                    client.player.getZ() + Math.sin(a) * 0.65,
                    0, 0.015, 0);
        }
    }

}
