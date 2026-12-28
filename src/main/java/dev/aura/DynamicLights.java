package dev.aura;

import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.world.BlockRenderView;

import java.util.ArrayList;
import java.util.List;

/**
 * Local-only dynamic light sources for carried and nearby glowing items.
 * This affects rendered block brightness only; it does not place light in the
 * server world and does not change block light data or gameplay.
 */
public final class DynamicLights {
    private static final List<Source> SOURCES = new ArrayList<>();
    private static net.minecraft.world.World cachedWorld;
    private static long lastTick = Long.MIN_VALUE;

    private DynamicLights() {}

    private record Source(double x, double y, double z, int level) {}

    public static void tick(MinecraftClient client) {
        if (client == null || client.world == null || client.player == null
                || AuraClient.config == null || !AuraClient.config.dynamicLights) {
            SOURCES.clear();
            cachedWorld = null;
            return;
        }
        if (cachedWorld == client.world && lastTick == client.world.getTime()) return;
        cachedWorld = client.world;
        lastTick = client.world.getTime();
        SOURCES.clear();

        add(client.player.getX(), client.player.getY() + 0.8, client.player.getZ(),
                Math.max(light(client.player.getMainHandStack()), light(client.player.getOffHandStack())));

        Box area = client.player.getBoundingBox().expand(10.0);
        for (ItemEntity item : client.world.getEntitiesByClass(ItemEntity.class, area,
                entity -> !entity.getStack().isEmpty())) {
            ItemStack stack = item.getStack();
            add(item.getX(), item.getY() + 0.25, item.getZ(), light(stack));
        }
        for (LivingEntity entity : client.world.getEntitiesByClass(LivingEntity.class, area,
                entity -> entity.isAlive() && entity != client.player)) {
            add(entity.getX(), entity.getY() + 0.8, entity.getZ(),
                    Math.max(light(entity.getMainHandStack()), light(entity.getOffHandStack())));
        }
    }

    private static void add(double x, double y, double z, int level) {
        if (level > 0) SOURCES.add(new Source(x, y, z, level));
    }

    private static int light(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return 0;
        String id = Registries.ITEM.getId(stack.getItem()).getPath();
        if (id.equals("lava_bucket") || id.equals("glowstone") || id.equals("sea_lantern")
                || id.equals("shroomlight") || id.equals("jack_o_lantern")
                || id.equals("lantern") || id.equals("campfire") || id.equals("soul_campfire")) return 15;
        if (id.equals("torch") || id.equals("end_rod") || id.equals("redstone_torch")) return 14;
        if (id.equals("soul_torch") || id.equals("soul_lantern") || id.equals("glow_berries")) return 10;
        if (id.equals("ochre_froglight") || id.equals("verdant_froglight")
                || id.equals("pearlescent_froglight")) return 15;
        if (id.equals("fire_charge")) return 8;
        return 0;
    }

    public static int blockLight(BlockRenderView view, BlockPos pos) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (view == null || pos == null || client.world == null || view != client.world
                || AuraClient.config == null || !AuraClient.config.dynamicLights || SOURCES.isEmpty()) return 0;

        double px = pos.getX() + 0.5;
        double py = pos.getY() + 0.5;
        double pz = pos.getZ() + 0.5;
        int best = 0;
        for (Source source : SOURCES) {
            double dx = source.x - px;
            double dy = source.y - py;
            double dz = source.z - pz;
            double distance = Math.sqrt(dx * dx + dy * dy + dz * dz);
            if (distance > 8.0) continue;
            int level = source.level - (int) Math.ceil(distance * 1.6);
            if (level > best) best = level;
            if (best >= 14) break;
        }
        return Math.max(0, Math.min(15, best));
    }
}
