package dev.aura;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.DrawStyle;
import net.minecraft.entity.Entity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.passive.PassiveEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.debug.gizmo.GizmoDrawing;

/** Цветные хитбоксы игроков и мобов. С проверкой глубины: сквозь стены не видны. */
public final class Hitboxes {
    private static final int[] COLORS = {0xFFFFFFFF, 0xFF9B4DFF, 0xFFFF3040, 0xFF40FF60, 0xFFFFE040, 0xFF40E0FF};

    public static void draw(float tickProgress) {
        MinecraftClient client = MinecraftClient.getInstance();
        Config c = AuraClient.config;
        if (c.hitboxes == 0 || client.world == null || client.player == null) return;
        DrawStyle style = DrawStyle.stroked(COLORS[Math.floorMod(c.hitboxColor, COLORS.length)]);
        for (Entity entity : client.world.getEntities()) {
            // свой хитбокс не рисуется, невидимые тоже
            if (entity == client.player || entity.isInvisible()) continue;
            boolean player = entity instanceof PlayerEntity;
            boolean mob = entity instanceof MobEntity || entity instanceof PassiveEntity;
            if (!(player && c.hitboxes != 2) && !(mob && c.hitboxes != 1)) continue;
            if (entity.squaredDistanceTo(client.player) > 64 * 64) continue;
            Vec3d smooth = entity.getLerpedPos(tickProgress);
            Box box = entity.getBoundingBox().offset(
                    smooth.x - entity.getX(), smooth.y - entity.getY(), smooth.z - entity.getZ());
            GizmoDrawing.box(box, style);
        }
    }
}
