package dev.aura;

import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.ItemEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.registry.Registry;

import java.util.ArrayList;
import java.util.List;

/** Client-side, local-only light sources from held and dropped light items. */
public final class DynamicLights {
    private static final List<Source> SOURCES = new ArrayList<Source>();
    private static long lastTick = Long.MIN_VALUE;
    private DynamicLights() {}

    private static final class Source {
        final double x, y, z;
        final int level;
        Source(double x, double y, double z, int level) {
            this.x = x; this.y = y; this.z = z; this.level = level;
        }
    }

    public static void tick(MinecraftClient client) {
        if (client == null || client.player == null || client.world == null
                || AuraClient.config == null || !AuraClient.config.dynamicLights) {
            SOURCES.clear();
            return;
        }
        if (lastTick == client.world.getTime()) return;
        lastTick = client.world.getTime();
        SOURCES.clear();

        int held = Math.max(light(client.player.getMainHandStack()), light(client.player.getOffHandStack()));
        add(client.player.getX(), client.player.getY() + 0.8, client.player.getZ(), held);
        Box area = client.player.getBoundingBox().expand(10.0);
        for (ItemEntity item : client.world.getEntitiesByClass(ItemEntity.class, area,
                entity -> !entity.getStack().isEmpty())) {
            add(item.getX(), item.getY() + 0.2, item.getZ(), light(item.getStack()));
        }
    }

    private static void add(double x, double y, double z, int level) {
        if (level > 0) SOURCES.add(new Source(x, y, z, level));
    }

    private static int light(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return 0;
        String id = Registry.ITEM.getId(stack.getItem()).getPath();
        if ("lava_bucket".equals(id) || "glowstone".equals(id) || "sea_lantern".equals(id)
                || "shroomlight".equals(id) || "jack_o_lantern".equals(id)
                || id.endsWith("_froglight")) return 15;
        if ("torch".equals(id) || "lantern".equals(id) || "end_rod".equals(id)) return 14;
        if ("soul_torch".equals(id) || "soul_lantern".equals(id) || "glowstone_dust".equals(id)) return 10;
        if ("fire_charge".equals(id)) return 8;
        return 0;
    }

    public static int levelAt(BlockPos pos) {
        if (pos == null || SOURCES.isEmpty()) return 0;
        double px = pos.getX() + 0.5, py = pos.getY() + 0.5, pz = pos.getZ() + 0.5;
        int best = 0;
        for (Source source : SOURCES) {
            double dx = source.x - px, dy = source.y - py, dz = source.z - pz;
            double distance = Math.sqrt(dx * dx + dy * dy + dz * dz);
            if (distance > 8.0) continue;
            best = Math.max(best, source.level - (int) Math.ceil(distance * 1.6));
        }
        return Math.max(0, Math.min(15, best));
    }
}
