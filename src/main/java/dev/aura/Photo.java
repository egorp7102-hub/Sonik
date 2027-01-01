package dev.aura;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.option.Perspective;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import org.lwjgl.glfw.GLFW;

/** Фоторежим: камера летает рядом с игроком, интерфейс спрятан. Сквозь блоки камера не проходит. */
public final class Photo {
    private static final double RANGE = 8.0;

    public static boolean active;
    private static Vec3d position = Vec3d.ZERO;
    private static Perspective previous;
    private static boolean hudWasHidden;
    private static long lastFrame;

    private Photo() {
    }

    public static void toggle(MinecraftClient client) {
        if (active) {
            stop(client);
            return;
        }
        if (client.player == null || client.currentScreen != null || AuraClient.freelook) return;
        previous = client.options.getPerspective();
        hudWasHidden = client.options.hudHidden;
        position = client.player.getCameraPosVec(1f);
        AuraClient.lookYaw = client.player.getYaw();
        AuraClient.lookPitch = client.player.getPitch();
        AuraClient.freelook = true;
        client.options.setPerspective(Perspective.THIRD_PERSON_BACK);
        client.options.hudHidden = true;
        lastFrame = System.nanoTime();
        active = true;
    }

    private static void stop(MinecraftClient client) {
        active = false;
        AuraClient.freelook = false;
        client.options.setPerspective(previous);
        client.options.hudHidden = hudWasHidden;
    }

    /** Перед тиком игрока: пока камера летает, персонаж стоит и никого не бьёт. */
    public static void block(MinecraftClient client) {
        if (!active) return;
        if (client.world == null || client.player == null || client.currentScreen != null
                || client.player.hurtTime > 0 || !client.player.isAlive()) {
            stop(client);
            return;
        }
        KeyBinding[] keys = {client.options.forwardKey, client.options.backKey, client.options.leftKey,
                client.options.rightKey, client.options.jumpKey, client.options.sneakKey, client.options.sprintKey,
                client.options.attackKey, client.options.useKey};
        for (KeyBinding key : keys) {
            key.setPressed(false);
            while (key.wasPressed()) {
                // выбрасываем нажатия, чтобы не ударить после выхода
            }
        }
    }

    private static boolean down(MinecraftClient client, int key) {
        return GLFW.glfwGetKey(client.getWindow().getHandle(), key) == GLFW.GLFW_PRESS;
    }

    /** Двигает камеру каждый кадр и возвращает её место. */
    public static Vec3d update() {
        MinecraftClient client = MinecraftClient.getInstance();
        long now = System.nanoTime();
        double dt = Math.min(0.05, (now - lastFrame) / 1_000_000_000.0);
        lastFrame = now;
        if (client.world == null || client.player == null) return position;
        double yaw = Math.toRadians(AuraClient.lookYaw);
        double ahead = (down(client, GLFW.GLFW_KEY_W) ? 1 : 0) - (down(client, GLFW.GLFW_KEY_S) ? 1 : 0);
        double side = (down(client, GLFW.GLFW_KEY_D) ? 1 : 0) - (down(client, GLFW.GLFW_KEY_A) ? 1 : 0);
        double lift = (down(client, GLFW.GLFW_KEY_SPACE) ? 1 : 0) - (down(client, GLFW.GLFW_KEY_LEFT_SHIFT) ? 1 : 0);
        double step = 4.0 * dt;
        double dx = (-Math.sin(yaw) * ahead - Math.cos(yaw) * side) * step;
        double dz = (Math.cos(yaw) * ahead - Math.sin(yaw) * side) * step;
        move(client, dx, 0, 0);
        move(client, 0, lift * step, 0);
        move(client, 0, 0, dz);
        return position;
    }

    private static void move(MinecraftClient client, double x, double y, double z) {
        Vec3d next = position.add(x, y, z);
        Vec3d eye = client.player.getCameraPosVec(1f);
        if (next.distanceTo(eye) > RANGE && next.distanceTo(eye) > position.distanceTo(eye)) return;
        if (client.world.getBlockState(BlockPos.ofFloored(next.x, next.y, next.z)).isOpaque()) return;
        position = next;
    }
}
