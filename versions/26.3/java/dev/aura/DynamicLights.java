package dev.aura;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.List;

/** Local dynamic light emitters from held and nearby dropped items. */
public final class DynamicLights {
    private static final List<Source> SOURCES = new ArrayList<>();
    private static long lastTick = Long.MIN_VALUE;
    private DynamicLights() {}

    private record Source(double x, double y, double z, int level) {}

    public static void tick(Minecraft client) {
        if (client == null || client.player == null || client.level == null
                || AuraClient.config == null || !AuraClient.config.dynamicLights) {
            SOURCES.clear();
            return;
        }
        if (lastTick == client.level.getGameTime()) return;
        lastTick = client.level.getGameTime();
        SOURCES.clear();

        ItemStack main = client.player.getMainHandItem();
        ItemStack off = client.player.getOffhandItem();
        add(client.player.getX(), client.player.getY() + 0.8, client.player.getZ(),
                Math.max(light(main), light(off)));

        AABB area = client.player.getBoundingBox().inflate(10.0);
        for (ItemEntity item : client.level.getEntitiesOfClass(ItemEntity.class, area,
                entity -> !entity.getItem().isEmpty())) {
            add(item.getX(), item.getY() + 0.2, item.getZ(), light(item.getItem()));
        }
    }

    private static void add(double x, double y, double z, int level) {
        if (level > 0) SOURCES.add(new Source(x, y, z, level));
    }

    private static int light(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return 0;
        if (stack.is(Items.LAVA_BUCKET) || stack.is(Items.GLOWSTONE) || stack.is(Items.SEA_LANTERN)
                || stack.is(Items.SHROOMLIGHT) || stack.is(Items.JACK_O_LANTERN)) return 15;
        if (stack.is(Items.TORCH) || stack.is(Items.LANTERN) || stack.is(Items.END_ROD)) return 14;
        if (stack.is(Items.SOUL_TORCH) || stack.is(Items.SOUL_LANTERN) || stack.is(Items.GLOW_BERRIES)) return 10;
        if (stack.is(Items.FIRE_CHARGE)) return 8;
        String path = BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
        if (path.endsWith("_froglight")) return 15;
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
