package dev.aura;

import net.minecraft.client.MinecraftClient;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;

import java.util.ArrayList;
import java.util.List;

/** Рисование локальных светящихся точек на выбранной поверхности блока. */
public final class Graffiti {
    private static final List<double[]> SPOTS = new ArrayList<>();
    private Graffiti() {}

    public static void add(MinecraftClient client) {
        if (client.world == null || !(client.crosshairTarget instanceof BlockHitResult hit)
                || hit.getType() != HitResult.Type.BLOCK) return;
        if (SPOTS.size() >= 120) SPOTS.remove(0);
        SPOTS.add(new double[]{hit.getPos().x, hit.getPos().y, hit.getPos().z});
    }

    public static void reset() {
        SPOTS.clear();
    }

    public static void draw(MinecraftClient client) {
        if (client.world == null || client.player == null || AutoFps.lite()) return;
        for (double[] p : SPOTS) {
            if (client.player.squaredDistanceTo(p[0], p[1], p[2]) > 48 * 48) continue;
            client.particleManager.addParticle(ParticleTypes.END_ROD, p[0], p[1], p[2], 0, 0, 0);
        }
    }
}
