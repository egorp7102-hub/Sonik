package dev.aura;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.RenderLayers;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.entity.feature.FeatureRenderer;
import net.minecraft.client.render.entity.feature.FeatureRendererContext;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.render.entity.state.PlayerEntityRenderState;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.RotationAxis;

/** Шляпы и крылья. Координаты в пикселях модели: y направлена вниз, спина в сторону +z. */
public class CosmeticsFeature extends FeatureRenderer<PlayerEntityRenderState, PlayerEntityModel> {
    private static final Identifier WHITE = Identifier.of("aura", "textures/white.png");

    private static final int[] MARKER_COLORS = {0xFFFFFFFF, 0xFF9B4DFF, 0xFFFF3040, 0xFFFFC928};

    @SuppressWarnings("unchecked")
    public CosmeticsFeature(FeatureRendererContext<?, ?> context) {
        super((FeatureRendererContext<PlayerEntityRenderState, PlayerEntityModel>) context);
    }

    @Override
    public void render(MatrixStack matrices, OrderedRenderCommandQueue queue, int light,
                       PlayerEntityRenderState state, float limbAngle, float limbDistance) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null || state.invisible) return;
        Config config = AuraClient.config;
        RenderLayer layer = RenderLayers.entityCutoutNoCull(WHITE);
        if (state.id != client.player.getId()) {
            PlayerEntity target = Target.visible();
            if (config.marker && target != null && target.getId() == state.id) {
                marker(matrices, queue, layer, state.age, config.markerColor);
            }
            return;
        }
        PlayerEntityModel model = getContextModel();

        if (config.hat != 0) {
            matrices.push();
            follow(matrices, model.head);
            hat(matrices, queue, layer, light, config.hat);
            matrices.pop();
        }
        if (config.cape != 0) {
            matrices.push();
            follow(matrices, model.body);
            matrices.translate(0f, 0f, 2.2f / 16f);
            float swing = 6f + Math.min(1f, limbDistance) * 40f + (float) Math.sin(state.age * 0.1f) * 2f;
            matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(swing));
            int[] capes = {0xFF783CFF, 0xFF18181F, 0xFFB01830, 0xFFE8B030};
            int color = capes[Math.floorMod(config.cape - 1, capes.length)];
            box(matrices, queue, layer, light, -4.5f, 0, 0, 4.5f, 15, 0.7f, color);
            box(matrices, queue, layer, light, -4.5f, 12.5f, -0.1f, 4.5f, 13.5f, 0.8f, 0xFFF4F0FF);
            matrices.pop();
        }
        if (config.wings != 0) {
            matrices.push();
            follow(matrices, model.body);
            float flap = 28f + (float) Math.sin(state.age * 0.15f) * 16f;
            for (int side = -1; side <= 1; side += 2) {
                matrices.push();
                matrices.translate(side * 1.5f / 16f, 3f / 16f, 2.6f / 16f);
                matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-side * flap));
                wing(matrices, queue, layer, light, side, config.wings);
                matrices.pop();
            }
            matrices.pop();
        }
    }

    /** Вращающаяся рамка из уголков вокруг цели. Рисуется с проверкой глубины. */
    private static void marker(MatrixStack matrices, OrderedRenderCommandQueue queue, RenderLayer layer,
                               float age, int style) {
        int color = MARKER_COLORS[Math.floorMod(style, MARKER_COLORS.length)];
        int light = 0xF000F0;
        matrices.push();
        matrices.translate(0f, 8f / 16f, 0f);
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(age * 6f));
        for (int turn = 0; turn < 4; turn++) {
            matrices.push();
            matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(turn * 90f));
            for (int x = -1; x <= 1; x += 2) {
                for (int y = -1; y <= 1; y += 2) {
                    float cx = x * 9f, cy = y * 9f;
                    box(matrices, queue, layer, light, Math.min(cx, cx - x * 5f), cy - 0.6f, -10.6f,
                            Math.max(cx, cx - x * 5f), cy + 0.6f, -9.4f, color);
                    box(matrices, queue, layer, light, cx - 0.6f, Math.min(cy, cy - y * 5f), -10.6f,
                            cx + 0.6f, Math.max(cy, cy - y * 5f), -9.4f, color);
                }
            }
            matrices.pop();
        }
        matrices.pop();
    }

    private static void follow(MatrixStack matrices, ModelPart part) {
        matrices.translate(part.originX / 16f, part.originY / 16f, part.originZ / 16f);
        if (part.roll != 0) matrices.multiply(RotationAxis.POSITIVE_Z.rotation(part.roll));
        if (part.yaw != 0) matrices.multiply(RotationAxis.POSITIVE_Y.rotation(part.yaw));
        if (part.pitch != 0) matrices.multiply(RotationAxis.POSITIVE_X.rotation(part.pitch));
    }

    private static void hat(MatrixStack m, OrderedRenderCommandQueue q, RenderLayer l, int light, int type) {
        if (type == 1) {            // цилиндр
            box(m, q, l, light, -6, -9.6f, -6, 6, -8.6f, 6, 0xFF17171F);
            box(m, q, l, light, -4, -16, -4, 4, -9.6f, 4, 0xFF17171F);
            box(m, q, l, light, -4.2f, -11.4f, -4.2f, 4.2f, -9.8f, 4.2f, 0xFF783CFF);
        } else if (type == 2) {     // корона
            int gold = 0xFFF2C14E;
            box(m, q, l, light, -4.4f, -10.5f, -4.4f, 4.4f, -8.6f, -3.6f, gold);
            box(m, q, l, light, -4.4f, -10.5f, 3.6f, 4.4f, -8.6f, 4.4f, gold);
            box(m, q, l, light, -4.4f, -10.5f, -3.6f, -3.6f, -8.6f, 3.6f, gold);
            box(m, q, l, light, 3.6f, -10.5f, -3.6f, 4.4f, -8.6f, 3.6f, gold);
            for (int x = -1; x <= 1; x++) {
                box(m, q, l, light, x * 3.6f - 0.8f, -13, -4.4f, x * 3.6f + 0.8f, -10.5f, -3.6f, gold);
                box(m, q, l, light, x * 3.6f - 0.8f, -13, 3.6f, x * 3.6f + 0.8f, -10.5f, 4.4f, gold);
            }
            box(m, q, l, light, -0.7f, -10.2f, -4.7f, 0.7f, -8.9f, -4.4f, 0xFFE0345A);
        } else if (type == 3) {     // колпак мага
            box(m, q, l, light, -6.5f, -9.4f, -6.5f, 6.5f, -8.6f, 6.5f, 0xFF35207A);
            for (int i = 0; i < 6; i++) {
                float half = 4.2f - i * 0.7f;
                box(m, q, l, light, -half, -11.4f - i * 2, -half + i * 0.3f, half, -9.4f - i * 2, half + i * 0.3f,
                        i == 1 ? 0xFFF2C14E : 0xFF4A2CA8);
            }
        } else if (type == 4) {     // кошачьи уши
            for (int side = -1; side <= 1; side += 2) {
                float c = side * 2.8f;
                box(m, q, l, light, c - 1.6f, -10.2f, -1, c + 1.6f, -8.5f, 0.6f, 0xFF22202C);
                box(m, q, l, light, c - 0.8f, -11.8f, -1, c + 0.8f, -10.2f, 0.6f, 0xFF22202C);
                box(m, q, l, light, c - 0.7f, -10.3f, -1.2f, c + 0.7f, -8.9f, -1, 0xFFFF8FB8);
            }
        } else if (type == 6) {     // шапка Санты
            box(m, q, l, light, -4.6f, -9.8f, -4.6f, 4.6f, -8.4f, 4.6f, 0xFFF4F4FF);
            for (int i = 0; i < 4; i++) {
                float half = 3.8f - i * 0.8f;
                box(m, q, l, light, -half + i * 0.9f, -11.4f - i * 1.5f, -half, half + i * 0.9f, -9.8f - i * 1.5f, half, 0xFFC4182C);
            }
            box(m, q, l, light, 3f, -16.6f, -1.2f, 5.4f, -14.2f, 1.2f, 0xFFF4F4FF);
        } else if (type == 7) {     // наушники
            box(m, q, l, light, -5, -9.4f, -0.8f, 5, -8.5f, 0.8f, 0xFF17171F);
            for (int side = -1; side <= 1; side += 2) {
                box(m, q, l, light, side * 4.8f - 0.5f, -9, -0.8f, side * 4.8f + 0.5f, -5.5f, 0.8f, 0xFF17171F);
                box(m, q, l, light, side * 5f - 0.8f, -6, -2, side * 5f + 0.8f, -2, 2, 0xFF783CFF);
            }
        } else if (type == 8) {     // очки
            box(m, q, l, light, -4.4f, -4.6f, -4.9f, 4.4f, -4, -4.4f, 0xFF101016);
            box(m, q, l, light, -3.8f, -4.4f, -5, -0.6f, -2.6f, -4.5f, 0xFF101016);
            box(m, q, l, light, 0.6f, -4.4f, -5, 3.8f, -2.6f, -4.5f, 0xFF101016);
        } else if (type == 9) {     // нимб
            int gold = 0xFFFFE070;
            box(m, q, l, light, -4, -12.4f, -4, 4, -11.6f, -3, gold);
            box(m, q, l, light, -4, -12.4f, 3, 4, -11.6f, 4, gold);
            box(m, q, l, light, -4, -12.4f, -3, -3, -11.6f, 3, gold);
            box(m, q, l, light, 3, -12.4f, -3, 4, -11.6f, 3, gold);
        } else {                    // рога
            for (int side = -1; side <= 1; side += 2) {
                float c = side * 3.2f;
                box(m, q, l, light, c - 1, -10.5f, -3, c + 1, -8.4f, -1, 0xFF8E1226);
                box(m, q, l, light, c + side * 0.4f - 0.7f, -12.3f, -3, c + side * 0.4f + 0.7f, -10.5f, -1.6f, 0xFFC01F36);
                box(m, q, l, light, c + side * 0.9f - 0.4f, -13.8f, -3, c + side * 0.9f + 0.4f, -12.3f, -2.2f, 0xFFFF5A5A);
            }
        }
    }

    private static void wing(MatrixStack m, OrderedRenderCommandQueue q, RenderLayer l, int light, int side, int type) {
        int[] mains = {0xFFF4F4FF, 0xFF4A0D18, 0xFF783CFF, 0xFFFF8A1E, 0xFF8FE8FF};
        int[] tips = {0xFFC9CCE8, 0xFF1C0509, 0xFFC9A8FF, 0xFF241008, 0xFFE8FCFF};
        int index = Math.floorMod(type - 1, mains.length);
        int main = mains[index];
        int tip = tips[index];
        float[] top = type == 4 ? new float[]{-2, -6, -8, -8, -7, -5, -2} : new float[]{0, -3, -5, -6, -5, -3, -1};
        float[] bottom = type == 4 ? new float[]{9, 11, 8, 3, 9, 11, 7} : new float[]{5, 6, 8, 11, 9, 12, 8};
        for (int i = 0; i < top.length; i++) {
            float a = side * i * 2.4f;
            float b = side * (i + 1) * 2.4f;
            float x1 = Math.min(a, b);
            float x2 = Math.max(a, b);
            box(m, q, l, light, x1, top[i], 0, x2, top[i] + 2, 0.8f, main);
            box(m, q, l, light, x1, top[i] + 2, 0.1f, x2, bottom[i], 0.6f, i % 2 == 0 ? main : tip);
        }
    }

    private static void box(MatrixStack matrices, OrderedRenderCommandQueue queue, RenderLayer layer, int light,
                            float x1, float y1, float z1, float x2, float y2, float z2, int color) {
        float a = x1 / 16f, b = y1 / 16f, c = z1 / 16f, d = x2 / 16f, e = y2 / 16f, f = z2 / 16f;
        float[][][] faces = {
                {{a, b, c}, {d, b, c}, {d, e, c}, {a, e, c}},
                {{d, b, f}, {a, b, f}, {a, e, f}, {d, e, f}},
                {{a, b, f}, {a, b, c}, {a, e, c}, {a, e, f}},
                {{d, b, c}, {d, b, f}, {d, e, f}, {d, e, c}},
                {{a, b, f}, {d, b, f}, {d, b, c}, {a, b, c}},
                {{a, e, c}, {d, e, c}, {d, e, f}, {a, e, f}}};
        float[][] normals = {{0, 0, -1}, {0, 0, 1}, {-1, 0, 0}, {1, 0, 0}, {0, -1, 0}, {0, 1, 0}};
        queue.submitCustom(matrices, layer, (entry, consumer) -> {
            for (int i = 0; i < faces.length; i++) {
                for (float[] v : faces[i]) {
                    consumer.vertex(entry, v[0], v[1], v[2]).color(color).texture(0.5f, 0.5f)
                            .overlay(OverlayTexture.DEFAULT_UV).light(light)
                            .normal(entry, normals[i][0], normals[i][1], normals[i][2]);
                }
            }
        });
    }
}
