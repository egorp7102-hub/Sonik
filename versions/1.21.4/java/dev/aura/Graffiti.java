package dev.aura;

import net.minecraft.client.MinecraftClient;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.List;

/**
 * Граффити: мозаика 4x4 на грани блока, на которую смотрите. Видна только вам, хранится до выхода из мира.
 * Клавиша N ставит граффити на блок в прицеле.
 */
public final class Graffiti {
    private static final int MAX = 200;
    private static final int[] PALETTE = {0xFFFF4FD8, 0xFF4FD8FF, 0xFFFFD84F, 0xFF7CFF4F, 0xFF9B4DFF, 0xFFFF6A1A, 0xFFFFFFFF, 0xFF111111};

    private record Spot(BlockPos pos, Direction side, int seed) {}

    private static final List<Spot> SPOTS = new ArrayList<>();

    private Graffiti() {}

    public static void add(MinecraftClient client) {
        if (client.player == null || client.world == null) return;
        if (!(client.crosshairTarget instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK) return;
        if (SPOTS.size() >= MAX) SPOTS.remove(0);
        BlockPos pos = hit.getBlockPos();
        Direction side = hit.getSide();
        SPOTS.add(new Spot(pos, side, pos.hashCode() * 31 + side.ordinal() * 7 + SPOTS.size() * 131));
    }

    public static void reset() {
        SPOTS.clear();
    }

    /** Пиксельные буквы 3x5: 1 это пиксель. Надпись «EZ». */
    private static final int[][] LETTER_E = {{1,1,1},{1,0,0},{1,1,1},{1,0,0},{1,1,1}};
    private static final int[][] LETTER_Z = {{1,1,1},{0,0,1},{0,1,0},{1,0,0},{1,1,1}};

    public static void draw(MinecraftClient client) {
        if (SPOTS.isEmpty() || client.world == null || AutoFps.lite()) return;
        for (Spot s : SPOTS) {
            try {
                Draw3D d = new Draw3D(s.pos().getX(), s.pos().getY(), s.pos().getZ(), 0);
                int bg = PALETTE[Math.floorMod(s.seed(), PALETTE.length)];
                int fg = 0xFFFFFFFF;
                // фон плитки
                d.face(point(s.side(), 0.5f, 0.5f, d), point(s.side(), 15.5f, 0.5f, d),
                        point(s.side(), 15.5f, 15.5f, d), point(s.side(), 0.5f, 15.5f, d), bg, 1f);
                // буквы E и Z: 7 пикселей в ширину, 5 в высоту
                for (int letter = 0; letter < 2; letter++) {
                    int[][] bits = letter == 0 ? LETTER_E : LETTER_Z;
                    int offsetU = letter == 0 ? 2 : 9;
                    for (int row = 0; row < 5; row++) {
                        for (int col = 0; col < 3; col++) {
                            if (bits[row][col] == 0) continue;
                            float u0 = offsetU + col * 2.0f, u1 = u0 + 1.8f;
                            float v0 = 3.5f + row * 1.9f, v1 = v0 + 1.6f;
                            d.face(point(s.side(), u0, v0, d), point(s.side(), u1, v0, d),
                                    point(s.side(), u1, v1, d), point(s.side(), u0, v1, d), fg, 1f);
                        }
                    }
                }
            } catch (Throwable ignored) {
                // одна надпись не должна ломать остальные
            }
        }
    }

    /** Точка на грани блока в пикселях модели (0..16), чуть выдвинутая наружу. */
    private static Vec3d point(Direction side, float u, float v, Draw3D d) {
        float eps = 0.05f * 16f / 16f;
        return switch (side) {
            case UP -> d.at(u, 16f + eps, v);
            case DOWN -> d.at(u, -eps, v);
            case NORTH -> d.at(u, v, -eps);
            case SOUTH -> d.at(u, v, 16f + eps);
            case WEST -> d.at(-eps, v, u);
            default -> d.at(16f + eps, v, u);
        };
    }
}
