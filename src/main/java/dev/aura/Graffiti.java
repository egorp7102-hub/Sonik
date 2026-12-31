package dev.aura;

import net.minecraft.client.MinecraftClient;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

/**
 * Граффити: картинка на поверхности, на которую смотрите. Видна только вам, хранится до выхода из мира.
 * Клавиша N открывает меню выбора.
 */
public final class Graffiti {
    static final String[] NAMES = {"Aura Client", "Aura", "Эндермен и лого", "Кристалл", "Эндермен", "Корона", "Блок травы", "Буква A", "Лучший", "Сердце", "<3", "FunTime"};
    static final int[] WIDTHS = {80, 80, 80, 69, 55, 80, 80, 80, 80, 80, 80, 80};
    static final int[] HEIGHTS = {43, 45, 39, 80, 80, 77, 80, 72, 55, 65, 51, 67};
    private static final int MAX = 24;
    private static final double SIZE = 2.0;   // длинная сторона рисунка в блоках

    /** Горизонтальный отрезок одного цвета. */
    private record Run(int x, int y, int length, int color) {}

    private record Spot(int art, Vec3d center, Vec3d right, Vec3d up) {}

    private static final List<Spot> SPOTS = new ArrayList<>();
    @SuppressWarnings("unchecked")
    private static final List<Run>[] ART = new List[NAMES.length];

    private Graffiti() {}

    public static void open(MinecraftClient client) {
        if (client.player == null || client.world == null || client.currentScreen != null) return;
        if (!(client.crosshairTarget instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK) {
            Notifications.show(client, "Посмотрите на блок вблизи и нажмите N");
            return;
        }
        client.setScreen(new GraffitiScreen(hit));
    }

    static void add(MinecraftClient client, BlockHitResult hit, int art) {
        if (client.player == null) return;
        Direction side = hit.getSide();
        Vec3d normal = vector(side);
        Vec3d right;
        Vec3d up;
        if (side == Direction.UP || side == Direction.DOWN) {
            Direction facing = client.player.getHorizontalFacing();
            right = vector(facing.rotateYClockwise());
            up = side == Direction.UP ? vector(facing) : vector(facing.getOpposite());
        } else {
            right = vector(side.rotateYCounterclockwise());
            up = new Vec3d(0, 1, 0);
        }
        if (SPOTS.size() >= MAX) SPOTS.remove(0);
        // чем новее рисунок, тем чуть дальше от стены, чтобы они не мерцали друг в друге
        SPOTS.add(new Spot(art, hit.getPos().add(normal.multiply(0.012 + SPOTS.size() * 0.0006)), right, up));
    }

    private static Vec3d vector(Direction d) {
        return new Vec3d(d.getOffsetX(), d.getOffsetY(), d.getOffsetZ());
    }

    public static void reset() {
        SPOTS.clear();
    }

    private static List<Run> art(int index) {
        if (ART[index] != null) return ART[index];
        List<Run> runs = new ArrayList<>();
        try (InputStream in = Graffiti.class.getResourceAsStream("/assets/aura/textures/graffiti/g" + index + ".png")) {
            if (in != null) {
                BufferedImage img = ImageIO.read(in);
                for (int y = 0; y < img.getHeight(); y++) {
                    int x = 0;
                    while (x < img.getWidth()) {
                        int color = img.getRGB(x, y);
                        int end = x + 1;
                        while (end < img.getWidth() && img.getRGB(end, y) == color) end++;
                        if ((color >>> 24) > 127) runs.add(new Run(x, y, end - x, color));
                        x = end;
                    }
                }
            }
        } catch (Exception ignored) {
            // без картинки граффити просто не нарисуется
        }
        ART[index] = runs;
        return runs;
    }

    public static void draw(MinecraftClient client) {
        if (SPOTS.isEmpty() || client.world == null || client.player == null || AutoFps.lite()) return;
        Draw3D d = new Draw3D(0, 0, 0, 0);
        for (Spot s : SPOTS) {
            double dx = s.center().x - client.player.getX();
            double dz = s.center().z - client.player.getZ();
            if (dx * dx + dz * dz > 40 * 40) continue;
            int w = WIDTHS[s.art()];
            int h = HEIGHTS[s.art()];
            double px = SIZE / Math.max(w, h);
            for (Run run : art(s.art())) {
                double x1 = (run.x() - w / 2.0) * px;
                double x2 = x1 + run.length() * px;
                double y1 = (h / 2.0 - run.y() - 1) * px;
                double y2 = y1 + px;
                d.face(point(s, x1, y1), point(s, x2, y1), point(s, x2, y2), point(s, x1, y2), run.color(), 1f);
            }
        }
    }

    private static Vec3d point(Spot s, double x, double y) {
        return s.center().add(s.right().multiply(x)).add(s.up().multiply(y));
    }
}
