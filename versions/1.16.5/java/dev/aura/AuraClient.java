package dev.aura;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.world.World;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.lwjgl.glfw.GLFW;

/**
 * Совместимое ядро Aura для Minecraft 1.16.5 и Java 8.
 * В этой версии включены только функции, реализованные через старый API Minecraft.
 */
public final class AuraClient implements ClientModInitializer {
    private static final Logger LOGGER = LogManager.getLogger("Aura Client 1.16.5");
    public static Config config;
    private static KeyBinding menuKey;
    private static KeyBinding hudKey;
    private static KeyBinding brightKey;

    private static LivingEntity lastTarget;
    private static int targetTicks;
    private static int ticks;
    private static boolean ownNightVision;

    @Override
    public void onInitializeClient() {
        config = Config.load();
        menuKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.aura.menu", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_RIGHT_SHIFT, "key.categories.misc"));
        hudKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.aura.hud", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_F8, "key.categories.misc"));
        brightKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.aura.brightness", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_G, "key.categories.misc"));

        ClientTickEvents.END_CLIENT_TICK.register(this::onTick);
        HudRenderCallback.EVENT.register((matrices, tickDelta) ->
                renderHud(MinecraftClient.getInstance(), matrices));
        AttackEntityCallback.EVENT.register(this::onAttack);
        LOGGER.info("Aura Client legacy features loaded for Minecraft 1.16.5");
    }

    private ActionResult onAttack(PlayerEntity attacker, World world, Hand hand,
                                  net.minecraft.entity.Entity entity, EntityHitResult hit) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (attacker != client.player || !(entity instanceof LivingEntity)) return ActionResult.PASS;

        LivingEntity target = (LivingEntity) entity;
        lastTarget = target;
        targetTicks = 80;

        if (config.hitParticles) {
            for (int i = 0; i < 8; i++) {
                double angle = i * Math.PI / 4.0;
                client.particleManager.addParticle(ParticleTypes.CRIT,
                        target.getX() + Math.cos(angle) * 0.5,
                        target.getY() + target.getHeight() * 0.65,
                        target.getZ() + Math.sin(angle) * 0.5,
                        Math.cos(angle) * 0.04, 0.04, Math.sin(angle) * 0.04);
            }
        }
        if (config.hitSound) {
            attacker.playSound(SoundEvents.ENTITY_PLAYER_ATTACK_STRONG, 0.65F, 1.0F);
        }
        return ActionResult.PASS;
    }

    private void onTick(MinecraftClient client) {
        ticks++;
        SmoothBoot.tick();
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
        }
        while (brightKey.wasPressed()) {
            config.fullBright = !config.fullBright;
            config.save();
        }

        if (client.player == null || client.world == null) {
            lastTarget = null;
            targetTicks = 0;
            ownNightVision = false;
            return;
        }

        updateBrightness(client);
        if (targetTicks > 0) targetTicks--;
        if (lastTarget != null && (!lastTarget.isAlive())) {
            lastTarget = null;
            targetTicks = 0;
        }
        if (targetTicks <= 0) lastTarget = null;

        if (config.auraParticles && client.currentScreen == null && ticks % 4 == 0) {
            double angle = ticks * 0.16;
            for (int i = 0; i < 2; i++) {
                double a = angle + i * Math.PI;
                client.particleManager.addParticle(ParticleTypes.END_ROD,
                        client.player.getX() + Math.cos(a) * 0.65,
                        client.player.getY() + 1.0 + Math.sin(angle * 0.5) * 0.25,
                        client.player.getZ() + Math.sin(a) * 0.65,
                        0, 0.015, 0);
            }
        }
    }

    private void updateBrightness(MinecraftClient client) {
        if (config.fullBright) {
            if (!client.player.hasStatusEffect(StatusEffects.NIGHT_VISION)) {
                client.player.addStatusEffect(new StatusEffectInstance(
                        StatusEffects.NIGHT_VISION, 240, 0, true, false));
                ownNightVision = true;
            }
        } else if (ownNightVision) {
            client.player.removeStatusEffect(StatusEffects.NIGHT_VISION);
            ownNightVision = false;
        }
    }

    private void renderHud(MinecraftClient client, MatrixStack matrices) {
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
            y += 11;
        }
        if (config.showKeys) {
            long window = client.getWindow().getHandle();
            String keys = "W " + key(window, GLFW.GLFW_KEY_W) + "  A " + key(window, GLFW.GLFW_KEY_A)
                    + "  S " + key(window, GLFW.GLFW_KEY_S) + "  D " + key(window, GLFW.GLFW_KEY_D);
            client.textRenderer.draw(matrices, keys, 8.0F, y, 0xFFE6C7FF);
            y += 11;
        }
        if (config.showTarget && lastTarget != null && targetTicks > 0) {
            String target = lastTarget.getDisplayName().asString() + " · " +
                    Math.round(lastTarget.getHealth() * 10.0F) / 10.0F + " HP";
            client.textRenderer.draw(matrices, target, 8.0F, y, 0xFFFF8797);
        }
        if (config.dynamicCrosshair) renderDynamicCrosshair(client, matrices);
        if (config.minimap) renderMiniMap(client, matrices);
    }

    private void renderDynamicCrosshair(MinecraftClient client, MatrixStack matrices) {
        double vx = client.player.getVelocity().x;
        double vz = client.player.getVelocity().z;
        float spread = (float) Math.min(7.0, Math.sqrt(vx * vx + vz * vz) * 10.0);
        if (client.player.isSprinting()) spread += 1.5F;
        if (!client.player.isOnGround()) spread += 1.0F;
        if (client.crosshairTarget instanceof EntityHitResult) spread += 2.0F;
        int cx = client.getWindow().getScaledWidth() / 2;
        int cy = client.getWindow().getScaledHeight() / 2;
        int gap = 5 + Math.round(spread);
        int color = 0xFFE4C7FF;
        net.minecraft.client.gui.DrawableHelper.fill(matrices, cx - 1, cy - gap - 5, cx + 1, cy - gap, color);
        net.minecraft.client.gui.DrawableHelper.fill(matrices, cx - 1, cy + gap, cx + 1, cy + gap + 5, color);
        net.minecraft.client.gui.DrawableHelper.fill(matrices, cx - gap - 5, cy - 1, cx - gap, cy + 1, color);
        net.minecraft.client.gui.DrawableHelper.fill(matrices, cx + gap, cy - 1, cx + gap + 5, cy + 1, color);
    }

    private void renderMiniMap(MinecraftClient client, MatrixStack matrices) {
        int right = client.getWindow().getScaledWidth() - 12;
        int top = 12;
        int size = 78;
        int left = right - size;
        net.minecraft.client.gui.DrawableHelper.fill(matrices, left, top, right, top + size, 0xA0181028);
        net.minecraft.client.gui.DrawableHelper.fill(matrices, left + 1, top + 1, right - 1, top + size - 1, 0x70221B35);
        int cx = left + size / 2;
        int cy = top + size / 2;
        net.minecraft.client.gui.DrawableHelper.fill(matrices, cx - 2, cy - 2, cx + 3, cy + 3, 0xFFBFA0FF);
        double yaw = Math.toRadians(client.player.getYaw());
        double sin = Math.sin(yaw);
        double cos = Math.cos(yaw);
        double range = 80.0;
        for (net.minecraft.client.network.AbstractClientPlayerEntity other : client.world.getPlayers()) {
            if (other == client.player) continue;
            double dx = other.getX() - client.player.getX();
            double dz = other.getZ() - client.player.getZ();
            double side = dx * cos - dz * sin;
            double forward = -dx * sin - dz * cos;
            int px = cx + (int) Math.round(side / range * 32.0);
            int py = cy + (int) Math.round(forward / range * 32.0);
            if (px < left + 3 || px > right - 4 || py < top + 3 || py > top + size - 4) continue;
            net.minecraft.client.gui.DrawableHelper.fill(matrices, px - 2, py - 2, px + 3, py + 3, 0xFFFF7070);
        }
    }

    private String key(long window, int code) {
        return GLFW.glfwGetKey(window, code) == GLFW.GLFW_PRESS ? "■" : "□";
    }
}
