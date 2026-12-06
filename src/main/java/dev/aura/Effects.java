package dev.aura;

import dev.aura.mixin.PostEffectInvoker;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.DrawStyle;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.util.Identifier;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.world.debug.gizmo.GizmoDrawing;
import org.joml.Vector4f;

/** Цвет картинки, туман, небо, боевые эффекты, обводка блока и траектория. */
public final class Effects {
    public static int punchTicks;
    private static int totemFlash;
    private static int pickupFlash;
    private static int lastItems = -1;
    private static int age;

    public static void tick(MinecraftClient client) {
        age++;
        color(client);
        if (punchTicks > 0) punchTicks--;
        if (totemFlash > 0) totemFlash--;
        if (pickupFlash > 0) pickupFlash--;
        if (client.player == null) {
            lastItems = -1;
            return;
        }
        int items = 0;
        for (int i = 0; i < client.player.getInventory().size(); i++) {
            items += client.player.getInventory().getStack(i).getCount();
        }
        if (AuraClient.config.pickupFlash && lastItems >= 0 && items > lastItems && client.currentScreen == null) {
            pickupFlash = 6;
        }
        lastItems = items;
    }

    /** Насыщенность, контраст и яркость через шейдер. Варианты лежат готовыми файлами. */
    private static void color(MinecraftClient client) {
        Config c = AuraClient.config;
        Identifier now = client.gameRenderer.getPostProcessorId();
        boolean ours = now != null && now.getNamespace().equals("aura");
        boolean wanted = client.world != null && (c.imgSaturation != 3 || c.imgContrast != 1 || c.imgBrightness != 1);
        if (!wanted) {
            if (ours) client.gameRenderer.clearPostProcessor();
            return;
        }
        Identifier id = Identifier.of("aura", "c" + c.imgSaturation + c.imgContrast + c.imgBrightness);
        if (!id.equals(now)) ((PostEffectInvoker) client.gameRenderer).aura$setPostProcessor(id);
    }

    public static Vector4f fog(Vector4f original) {
        Config c = AuraClient.config;
        if (c.fogMode == 0) return original;
        float s = c.fogStrength / 100f;
        float r = c.fogRed / 255f;
        float g = c.fogGreen / 255f;
        float b = c.fogBlue / 255f;
        if (c.fogMode == 2) {       // переливающийся
            float wave = (float) Math.sin(System.currentTimeMillis() / 1500.0) * 0.5f + 0.5f;
            float old = r;
            r = r + (b - r) * wave;
            b = b + (g - b) * wave;
            g = g + (old - g) * wave;
        }
        return new Vector4f(original.x + (r - original.x) * s, original.y + (g - original.y) * s,
                original.z + (b - original.z) * s, original.w);
    }

    /** true, если обычную анимацию тотема показывать не нужно. */
    public static boolean totem(ItemStack stack) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (!stack.isOf(Items.TOTEM_OF_UNDYING) || client.player == null) return false;
        int mode = AuraClient.config.totemMode;
        if (mode == 2) {
            totemFlash = 20;
            for (int i = 0; i < 60; i++) {
                double a = i * 0.42;
                client.particleManager.addParticle(ParticleTypes.END_ROD,
                        client.player.getX() + Math.cos(a) * 1.2, client.player.getY() + i * 0.04,
                        client.player.getZ() + Math.sin(a) * 1.2, 0, 0.02, 0);
            }
        }
        return mode == 1;
    }

    public static void overlay(DrawContext context) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null) return;
        int w = context.getScaledWindowWidth();
        int h = context.getScaledWindowHeight();
        if (AuraClient.config.hurtEdge && client.player.hurtTime > 0) edges(context, w, h, 0xE01828, client.player.hurtTime * 12);
        if (totemFlash > 0) edges(context, w, h, 0xFFD040, totemFlash * 7);
        if (pickupFlash > 0) edges(context, w, h, 0xFFFFFF, pickupFlash * 9);
    }

    private static void edges(DrawContext context, int w, int h, int rgb, int strength) {
        for (int i = 0; i < 8; i++) {
            int color = (Math.max(0, Math.min(255, strength) * (8 - i) / 8) << 24) | rgb;
            int a = i * 4;
            context.fill(a, a, w - a, a + 4, color);
            context.fill(a, h - a - 4, w - a, h - a, color);
            context.fill(a, a + 4, a + 4, h - a - 4, color);
            context.fill(w - a - 4, a + 4, w - a, h - a - 4, color);
        }
    }

    /** Рисуется в мире вместе с хитбоксами. */
    public static void world(float tickProgress) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.world == null || client.player == null) return;
        Config c = AuraClient.config;
        if (c.outline && client.crosshairTarget instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK) {
            BlockPos pos = hit.getBlockPos();
            VoxelShape shape = client.world.getBlockState(pos).getOutlineShape(client.world, pos);
            if (!shape.isEmpty()) {
                Box box = shape.getBoundingBox().offset(pos.getX(), pos.getY(), pos.getZ()).expand(0.004);
                GizmoDrawing.box(box, DrawStyle.stroked(0xFFB78CFF, 3f));
            }
        }
        if (c.trajectory) trajectory(client, tickProgress);
        Vec3d eye = client.player.getLerpedPos(tickProgress);
        if (c.skyEffect == 1) aurora(eye);
        else if (c.skyEffect == 2) blackHole(eye);
        else if (c.skyEffect >= 3) Skies.draw(c.skyEffect, eye, System.currentTimeMillis());
    }

    private static void trajectory(MinecraftClient client, float tickProgress) {
        ItemStack stack = client.player.getMainHandStack();
        double speed;
        double gravity;
        if (stack.isOf(Items.BOW) && client.player.isUsingItem()) {
            float t = Math.min(client.player.getItemUseTime() / 20f, 1f);
            speed = Math.min((t * t + t * 2) / 3f, 1f) * 3;
            gravity = 0.05;
        } else if (stack.isOf(Items.ENDER_PEARL) || stack.isOf(Items.SNOWBALL) || stack.isOf(Items.EGG)) {
            speed = 1.5;
            gravity = 0.03;
        } else {
            return;
        }
        Vec3d pos = client.player.getCameraPosVec(tickProgress).add(0, -0.1, 0);
        Vec3d velocity = client.player.getRotationVec(tickProgress).multiply(speed);
        for (int i = 0; i < 80; i++) {
            Vec3d next = pos.add(velocity);
            if (i > 0) GizmoDrawing.line(pos, next, 0xFFB78CFF);
            if (!client.world.getBlockState(BlockPos.ofFloored(next)).getCollisionShape(client.world, BlockPos.ofFloored(next)).isEmpty()) break;
            pos = next;
            velocity = velocity.multiply(0.99).add(0, -gravity, 0);
        }
    }

    private static void aurora(Vec3d center) {
        double time = System.currentTimeMillis() / 2000.0;
        int[] colors = {0x5040FF90, 0x4040E0FF, 0x409B4DFF};
        for (int band = 0; band < 3; band++) {
            for (int i = -20; i < 20; i++) {
                Vec3d a = ribbon(center, band, i, time);
                Vec3d b = ribbon(center, band, i + 1, time);
                GizmoDrawing.quad(a, b, b.add(0, 9, 0), a.add(0, 9, 0), DrawStyle.filled(colors[band]));
            }
        }
    }

    private static Vec3d ribbon(Vec3d center, int band, int i, double time) {
        return center.add(i * 3.5, 38 + band * 5 + Math.sin(i * 0.35 + time + band) * 3,
                -45 + band * 14 + Math.sin(i * 0.22 + time * 0.7) * 8);
    }

    private static void blackHole(Vec3d center) {
        Vec3d hole = center.add(0, 55, -45);
        double spin = System.currentTimeMillis() / 900.0;
        for (int i = 0; i < 32; i++) {
            double a = i * Math.PI / 16;
            double b = (i + 1) * Math.PI / 16;
            Vec3d p = hole.add(Math.cos(a) * 8, Math.sin(a) * 6, Math.sin(a) * 5);
            Vec3d q = hole.add(Math.cos(b) * 8, Math.sin(b) * 6, Math.sin(b) * 5);
            GizmoDrawing.quad(hole, p, q, hole, DrawStyle.filled(0xFF000000));
            for (int ring = 0; ring < 3; ring++) {
                double size = 11 + ring * 3;
                Vec3d from = hole.add(Math.cos(a + spin) * size, Math.sin(a + spin) * size * 0.25, Math.sin(a + spin) * size * 0.5);
                Vec3d to = hole.add(Math.cos(b + spin) * size, Math.sin(b + spin) * size * 0.25, Math.sin(b + spin) * size * 0.5);
                if ((i + ring) % 5 != 0) GizmoDrawing.line(from, to, ring == 0 ? 0xFFFFE0A0 : ring == 1 ? 0xFFFF8A1E : 0xFF9B4DFF, 4f);
            }
        }
    }
}
