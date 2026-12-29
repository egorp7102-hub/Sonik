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
    private static final int[] HAT_TINTS = {0, 0xFFE03030, 0xFF3060E0, 0xFF30B050, 0xFFF2C14E, 0xFF1A1A22, 0xFFF4F4F4, 0xFFFF78C8};
    /** Цвет, которым перекрашивается китайская шляпа. 0 значит оставить как есть. */
    private static int hatTint = 0;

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

        if (config.glowEyes) {
            matrices.push();
            follow(matrices, model.head);
            for (int side = -1; side <= 1; side += 2) {
                box(matrices, queue, layer, 0xF000F0, side * 2f - 1, -4, -4.7f, side * 2f + 1, -3, -4.5f, 0xFFB44DFF);
            }
            matrices.pop();
        }
        if (config.hat != 0) {
            matrices.push();
            follow(matrices, model.head);
            hatTint = HAT_TINTS[Math.floorMod(config.hatColor, HAT_TINTS.length)];
            hat(matrices, queue, layer, light, config.hat);
            hatTint = 0;
            matrices.pop();
        }
        if (config.cape != 0) {
            matrices.push();
            follow(matrices, model.body);
            matrices.translate(0f, 0f, 2.2f / 16f);
            float swing = 6f + Math.min(1f, limbDistance) * 40f + (float) Math.sin(state.age * 0.1f) * 2f;
            matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(swing));
            int[] capes = {0xFF783CFF, 0xFF18181F, 0xFFB01830, 0xFFE8B030, 0xFFC4182C, 0xFF2E9A4A};
            int color = capes[Math.floorMod(config.cape - 1, capes.length)];
            box(matrices, queue, layer, light, -4.5f, 0, 0, 4.5f, 15, 0.7f, color);
            box(matrices, queue, layer, light, -4.5f, 12.5f, -0.1f, 4.5f, 13.5f, 0.8f, 0xFFF4F0FF);
            matrices.pop();
        }
        if (config.back != 0) {
            matrices.push();
            follow(matrices, model.body);
            backItem(matrices, queue, layer, light, config.back, state.age);
            matrices.pop();
        }
        if (config.tail != 0) {
            matrices.push();
            follow(matrices, model.body);
            tail(matrices, queue, layer, light, config.tail, state.age);
            matrices.pop();
        }
        if (config.pet && config.petType == 0) {
            matrices.push();
            pet(matrices, queue, layer, state.age);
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
                if (config.wings == 6) dragonWing(matrices, queue, layer, light, side, state.age, 0xFF2A1420, 0xFF7A1830, 0xFF651226);
                else if (config.wings == 7) dragonWing(matrices, queue, layer, 0xF000F0, side, state.age, 0xFFB8D8F0, 0xFFE8F4FF, 0xFFC8E4FA);
                else if (config.wings == 8) dragonWing(matrices, queue, layer, 0xF000F0, side, state.age, 0xFF6A4DFF, 0xFFB48CFF, 0xFF8A6AF0);
                else if (config.wings == 9) snowflakeWing(matrices, queue, layer, side, state.age);
                else if (config.wings >= 10) wingExtra(matrices, queue, layer, side, config.wings);
                else wing(matrices, queue, layer, light, side, config.wings);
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
        } else if (type == 10) {    // пиратская треуголка
            box(m, q, l, light, -6.5f, -9.6f, -5, 6.5f, -8.4f, 5, 0xFF17131A);
            box(m, q, l, light, -4.4f, -13, -4, 4.4f, -9.6f, 4, 0xFF221C26);
            box(m, q, l, light, -6.5f, -11.6f, -5.4f, 6.5f, -9.4f, -4.4f, 0xFF17131A);
            box(m, q, l, light, -6.5f, -10, -5.7f, 6.5f, -9.4f, -5.3f, 0xFFF2C14E);
            box(m, q, l, light, -1.2f, -12.6f, -4.4f, 1.2f, -10.6f, -4.1f, 0xFFF4F4F4);
        } else if (type == 11) {    // гриб
            box(m, q, l, light, -6, -11, -6, 6, -8.4f, 6, 0xFFC4202C);
            box(m, q, l, light, -4.5f, -13, -4.5f, 4.5f, -11, 4.5f, 0xFFD42C36);
            box(m, q, l, light, -2.5f, -14.2f, -2.5f, 2.5f, -13, 2.5f, 0xFFE03A42);
            box(m, q, l, light, -3.5f, -13.3f, -3.5f, -1.5f, -13, -1.5f, 0xFFF8F4EC);
            box(m, q, l, light, 1.5f, -13.3f, 1, 3.5f, -13, 3, 0xFFF8F4EC);
            box(m, q, l, light, -1.5f, -14.5f, -0.5f, 0.5f, -14.2f, 1.5f, 0xFFF8F4EC);
            box(m, q, l, light, -4, -10.4f, -6.3f, -2, -9, -6, 0xFFF8F4EC);
            box(m, q, l, light, 2.5f, -10.6f, -6.3f, 4.5f, -9.2f, -6, 0xFFF8F4EC);
        } else if (type == 12) {    // кристальная корона, парит над головой
            for (int i = 0; i < 8; i++) {
                m.push();
                m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(i * 45f));
                float tall = i % 2 == 0 ? 4.5f : 2.8f;
                box(m, q, l, light, -0.8f, -10.5f - tall, -5.4f, 0.8f, -10.5f, -4.2f, i % 2 == 0 ? 0xFF8FE8FF : 0xFFB48CFF);
                box(m, q, l, light, -0.4f, -11.3f - tall, -5.1f, 0.4f, -10.5f - tall, -4.5f, 0xFFE8FCFF);
                m.pop();
            }
        } else if (type == 13) {    // лягушачья шапка
            box(m, q, l, light, -4.6f, -10, -4.6f, 4.6f, -8.2f, 4.6f, 0xFF5CBF4A);
            for (int side = -1; side <= 1; side += 2) {
                float c = side * 2.8f;
                box(m, q, l, light, c - 1.6f, -13, -3.6f, c + 1.6f, -10, -0.6f, 0xFF6FD45C);
                box(m, q, l, light, c - 1.1f, -12.5f, -3.9f, c + 1.1f, -10.5f, -3.6f, 0xFFF8F8F8);
                box(m, q, l, light, c - 0.5f, -12, -4.1f, c + 0.5f, -11, -3.9f, 0xFF101014);
            }
        } else if (type == 14) {    // китайская шляпа-конус (доули)
            for (int i = 0; i < 7; i++) {
                float half = 8.6f - i * 1.15f;
                float y = -8.6f - i * 1.05f;
                box(m, q, l, light, -half, y - 1.05f, -half, half, y, half, tint(i % 2 == 0 ? 0xFFD9B26A : 0xFFC79A4E));
            }
            box(m, q, l, light, -1f, -16.6f, -1f, 1f, -15.4f, 1f, 0xFF8A5A2E);
            box(m, q, l, light, -8.7f, -8.9f, -8.7f, 8.7f, -8.5f, -8.3f, tint(0xFFB02030));
            box(m, q, l, light, -8.7f, -8.9f, 8.3f, 8.7f, -8.5f, 8.7f, tint(0xFFB02030));
            box(m, q, l, light, -4.3f, -8.5f, -4.4f, 4.3f, -8.1f, -4.0f, tint(0xFFB02030));
        } else if (type == 15) {    // ёлочка на голове
            for (int i = 0; i < 4; i++) {
                float half = 5f - i * 1.1f;
                box(m, q, l, light, -half, -12.4f - i * 2.4f, -half, half, -9.4f - i * 2.4f, half, i % 2 == 0 ? 0xFF1F7A3A : 0xFF2E9A4A);
            }
            box(m, q, l, light, -1f, -9.4f, -1f, 1f, -8.4f, 1f, 0xFF5A3A1E);
            box(m, q, l, light, -0.9f, -22.4f, -0.9f, 0.9f, -20.8f, 0.9f, 0xFFFFE070);
            box(m, q, l, light, 2.6f, -13.2f, 1.6f, 3.6f, -12.2f, 2.6f, 0xFFE0243A);
            box(m, q, l, light, -3.4f, -15.8f, -1.8f, -2.4f, -14.8f, -0.8f, 0xFF40A8FF);
            box(m, q, l, light, 0.6f, -18.2f, 1f, 1.6f, -17.2f, 2f, 0xFFFFC928);
        } else if (type == 16) {    // рога оленя с гирляндой
            for (int side = -1; side <= 1; side += 2) {
                float c = side * 3.4f;
                box(m, q, l, light, c - 0.6f, -13f, -0.6f, c + 0.6f, -8.4f, 0.6f, 0xFFD8C8A0);
                box(m, q, l, light, c + side * 0.2f - 0.5f, -12f, -0.5f, c + side * 2.8f, -11f, 0.5f, 0xFFD8C8A0);
                box(m, q, l, light, c + side * 0.4f - 0.5f, -14.4f, -0.5f, c + side * 2.2f, -13.4f, 0.5f, 0xFFD8C8A0);
                box(m, q, l, light, c - 0.5f, -15.4f, -0.5f, c + 0.5f, -13f, 0.5f, 0xFFD8C8A0);
                box(m, q, l, 0xF000F0, c + side * 2.6f - 0.5f, -11.8f, -0.5f, c + side * 2.6f + 0.5f, -10.8f, 0.5f, 0xFFFFE070);
            }
            box(m, q, l, light, -4.4f, -8.8f, -4.4f, 4.4f, -8.2f, 4.4f, 0xFF8A5A2E);
            box(m, q, l, 0xF000F0, -0.8f, -9.4f, -4.7f, 0.8f, -8.4f, -4.4f, 0xFFE0243A);
        } else if (type == 17) {    // колпак эльфа с бубенчиком
            box(m, q, l, light, -4.6f, -9.8f, -4.6f, 4.6f, -8.4f, 4.6f, 0xFFF4F4FF);
            for (int i = 0; i < 5; i++) {
                float half = 4f - i * 0.7f;
                box(m, q, l, light, -half + i * 0.2f, -11.6f - i * 1.8f, -half, half + i * 0.2f, -9.8f - i * 1.8f, half,
                        i % 2 == 0 ? 0xFF2E9A4A : 0xFFC4182C);
            }
            box(m, q, l, 0xF000F0, 0.2f, -22f, -0.9f, 2f, -20.2f, 0.9f, 0xFFFFE070);
        } else if (type == 18) {    // ведьмина шляпа
            int black = 0xFF1A1424;
            box(m, q, l, light, -7, -8f, -7, 7, -7.8f, 7, black);
            box(m, q, l, light, -4, -12.4f, -4, 4, -8f, 4, black);
            box(m, q, l, light, -2.6f, -16f, -2.6f, 2.6f, -12.4f, 2.6f, black);
            box(m, q, l, light, -1.2f, -18.6f, -1.2f, 1.2f, -16f, 1.2f, black);
            box(m, q, l, 0xF000F0, -4.2f, -10.2f, -4.2f, 4.2f, -8f, 4.2f, 0xFFE0A030);
        } else if (type == 19) {    // звёздная корона
            int gold = 0xFFFFD700;
            box(m, q, l, light, -4.4f, -10.5f, -4.4f, 4.4f, -7.8f, 4.4f, gold);
            for (int x = -1; x <= 1; x++) {
                float h = x == 0 ? -14.6f : -13f;
                box(m, q, l, light, x * 3.6f - 0.9f, h, -0.9f, x * 3.6f + 0.9f, -10.5f, 0.9f, gold);
            }
            box(m, q, l, 0xF000F0, -0.8f, -10.2f, -4.6f, 0.8f, -8.9f, -4.4f, 0xFF59E0FF);
        } else if (type == 20) {    // пламенный венец из кубиков огня
            for (int i = 0; i < 8; i++) {
                double a = i * Math.PI / 4.0;
                float cx = (float) (Math.cos(a) * 5.0), cz = (float) (Math.sin(a) * 5.0);
                float top = i % 2 == 0 ? -12.5f : -11f;
                box(m, q, l, 0xF000F0, cx - 1f, top, cz - 1f, cx + 1f, -8f, cz + 1f, i % 2 == 0 ? 0xFFFF7A1A : 0xFFFFD040);
            }
        } else if (type == 21) {    // ковбойская шляпа
            int brown = 0xFF8A5A2E;
            box(m, q, l, light, -8, -8f, -8, 8, -7.8f, 8, brown);
            box(m, q, l, light, -4.4f, -13f, -4.4f, 4.4f, -8f, 4.4f, brown);
            box(m, q, l, 0xF000F0, -4.5f, -10f, -4.5f, 4.5f, -8f, 4.5f, 0xFF3A2414);
        } else if (type == 22) {    // ушанка
            int fur = 0xFFE8DCC8;
            box(m, q, l, light, -5.2f, -10.4f, -5.2f, 5.2f, -7.8f, 5.2f, fur);
            box(m, q, l, light, -6f, -10.4f, -6f, -5.2f, -6f, 6f, fur);
            box(m, q, l, light, 5.2f, -10.4f, -6f, 6f, -6f, 6f, fur);
            box(m, q, l, light, -4.4f, -13.4f, -4.4f, 4.4f, -10.4f, 4.4f, 0xFFB8552C);
        } else if (type == 23) {    // венок из цветов
            for (int i = 0; i < 10; i++) {
                double a = i * Math.PI / 5.0;
                float cx = (float) (Math.cos(a) * 4.6), cz = (float) (Math.sin(a) * 4.6);
                box(m, q, l, light, cx - 1f, -10.6f, cz - 1f, cx + 1f, -7.8f, cz + 1f, i % 2 == 0 ? 0xFFFF6FA8 : 0xFFFFE066);
            }
        } else if (type == 24) {    // викингский шлем
            int steel = 0xFF9AA3B0;
            box(m, q, l, light, -4.8f, -10.4f, -4.8f, 4.8f, -7.8f, 4.8f, steel);
            box(m, q, l, light, -4f, -12.8f, -4f, 4f, -10.4f, 4f, steel);
            box(m, q, l, light, -6.8f, -12f, -0.8f, -4.8f, -9.6f, 0.8f, 0xFFE8E2D0);
            box(m, q, l, light, 4.8f, -12f, -0.8f, 6.8f, -9.6f, 0.8f, 0xFFE8E2D0);
        } else if (type == 25) {    // кепка
            box(m, q, l, light, -4.8f, -9.8f, -4.8f, 4.8f, -7.8f, 4.8f, 0xFF2A4DB0);
            box(m, q, l, light, -4.2f, -10.4f, -4.2f, 4.2f, -9.6f, 4.2f, 0xFF2A4DB0);
            box(m, q, l, light, -3.2f, -9.6f, 4.8f, 3.2f, -9f, 7.4f, 0xFF1C3380);
        } else if (type == 26) {    // бандана
            box(m, q, l, light, -4.8f, -10.2f, -4.8f, 4.8f, -7.8f, 4.8f, 0xFFD62A2A);
            box(m, q, l, light, 3.8f, -10f, 4.6f, 5.4f, -7.8f, 8.6f, 0xFFD62A2A);
        } else if (type == 27) {    // тыквенная голова
            box(m, q, l, light, -6.4f, -15.4f, -6.4f, 6.4f, -7.8f, 6.4f, 0xFFF08A1E);
            box(m, q, l, 0xF000F0, -1.2f, -15.8f, -1.2f, 1.2f, -14.6f, 1.2f, 0xFF6B3A10);
            box(m, q, l, 0xF000F0, -4f, -13f, -6.6f, -2.2f, -11.4f, -6.2f, 0xFFFFE066);
            box(m, q, l, 0xF000F0, 2.2f, -13f, -6.6f, 4f, -11.4f, -6.2f, 0xFFFFE066);
        } else if (type == 28) {    // сомбреро
            box(m, q, l, light, -9f, -8f, -9f, 9f, -7.8f, 9f, 0xFFE0B040);
            box(m, q, l, light, -4f, -12f, -4f, 4f, -8f, 4f, 0xFFC8362A);
        } else if (type == 29) {    // кроличьи уши
            for (int side = -1; side <= 1; side += 2) {
                float c = side * 2.6f;
                box(m, q, l, light, c - 1.2f, -20f, -1.2f, c + 1.2f, -10f, 1.2f, 0xFFF2F2F2);
                box(m, q, l, light, c - 0.6f, -19f, -0.6f, c + 0.6f, -11f, 0.8f, 0xFFFFB8C8);
            }
        } else {                    // рога
            for (int side = -1; side <= 1; side += 2) {
                float c = side * 3.2f;
                box(m, q, l, light, c - 1, -10.5f, -3, c + 1, -8.4f, -1, 0xFF8E1226);
                box(m, q, l, light, c + side * 0.4f - 0.7f, -12.3f, -3, c + side * 0.4f + 0.7f, -10.5f, -1.6f, 0xFFC01F36);
                box(m, q, l, light, c + side * 0.9f - 0.4f, -13.8f, -3, c + side * 0.9f + 0.4f, -12.3f, -2.2f, 0xFFFF5A5A);
            }
        }
    }

    /** Если выбран цвет шляпы, смешивает им исходный цвет. */
    private static int tint(int color) {
        return hatTint == 0 ? color : Draw3D.mix(color, hatTint, 0.6f);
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

    /** Крыло дракона: два сустава кости и перепонка из полос, внешняя часть отгибается. */
    private static void dragonWing(MatrixStack m, OrderedRenderCommandQueue q, RenderLayer l, int light, int side, float age,
                                   int bone, int skin, int skin2) {
        for (int part = 0; part < 2; part++) {
            if (part == 1) {
                m.translate(side * 10f / 16f, -5f / 16f, 0f);
                m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-side * (18f + (float) Math.sin(age * 0.15f - 1f) * 14f)));
            }
            for (int i = 0; i < 10; i++) {
                float x1 = Math.min(side * i, side * (i + 1));
                float x2 = x1 + 1;
                float top = part == 0 ? -i * 0.5f : i * 0.45f;
                float length = part == 0 ? 9f + (i % 5) : 13f - i + (i % 4) * 1.3f;
                box(m, q, l, light, x1, top - 0.8f, -0.4f, x2, top + 0.8f, 1.2f, bone);
                box(m, q, l, light, x1, top + 0.8f, 0.2f, x2, top + Math.max(1.5f, length), 0.6f, i % 2 == 0 ? skin : skin2);
                if (i % 4 == 0) box(m, q, l, light, x1, top + 0.8f, -0.1f, x1 + 0.6f, top + length + 1f, 0.9f, bone);
            }
        }
        box(m, q, l, light, side * 10 - 0.6f, 1.5f, -0.4f, side * 10 + 0.6f, 4.5f, 0.8f, 0xFFE8DCC8);
    }

    /** Крыло из ледяных кристаллов: ствол и ветви-снежинки. */
    private static void snowflakeWing(MatrixStack m, OrderedRenderCommandQueue q, RenderLayer l, int side, float age) {
        int light = 0xF000F0;
        for (int i = 0; i < 6; i++) {
            float x1 = Math.min(side * i * 2.6f, side * (i + 1) * 2.6f);
            float x2 = x1 + 2.6f;
            float lift = -i * 1.4f + (i > 3 ? (i - 3) * 2.4f : 0f);
            box(m, q, l, light, x1, lift - 0.5f, 0f, x2, lift + 0.5f, 0.8f, 0xFFE8F6FF);
            for (int branch = -1; branch <= 1; branch += 2) {
                float len = 3.6f - Math.abs(i - 2.5f) * 0.7f;
                float by = lift + branch * len;
                box(m, q, l, light, x1 + 0.6f, Math.min(lift, by), 0.1f, x1 + 1.4f, Math.max(lift, by), 0.7f,
                        i % 2 == 0 ? 0xFF9BD8FF : 0xFFD8F0FF);
            }
        }
        float twinkle = 0.8f + (float) Math.sin(age * 0.2f) * 0.4f;
        box(m, q, l, light, side * 15.6f - twinkle, -4f - twinkle, 0f, side * 15.6f + twinkle, -4f + twinkle, 0.8f, 0xFFFFFFFF);
    }

    private static void backItem(MatrixStack m, OrderedRenderCommandQueue q, RenderLayer l, int light, int type, float age) {
        if (type >= 6) { backExtra(m, q, l, light, type, age); return; }
        if (type == 1) {            // рюкзак
            box(m, q, l, light, -3.5f, 1, 2.2f, 3.5f, 10, 5.6f, 0xFF8A5A2E);
            box(m, q, l, light, -3.7f, 0.8f, 2.2f, 3.7f, 3.6f, 5.9f, 0xFF6E4422);
            box(m, q, l, light, -2.4f, 5.5f, 5.6f, 2.4f, 9, 6.6f, 0xFFA06C3A);
            box(m, q, l, light, -0.6f, 3, 5.9f, 0.6f, 4.4f, 6.3f, 0xFFF2C14E);
        } else if (type == 2) {     // меч за спиной
            m.translate(0f, 5f / 16f, 3.2f / 16f);
            m.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(40f));
            box(m, q, l, light, -1.2f, -6, -0.4f, 1.2f, 11, 0.4f, 0xFF1A1A22);
            box(m, q, l, light, -0.3f, -6, -0.6f, 0.3f, 10, 0.6f, 0xFF783CFF);
            box(m, q, l, light, -0.6f, 11, -0.3f, 0.6f, 12.5f, 0.3f, 0xFF1A1A22);
            box(m, q, l, light, -3, -7.2f, -0.8f, 3, -6, 0.8f, 0xFFF2C14E);
            box(m, q, l, light, -0.7f, -11, -0.7f, 0.7f, -7.2f, 0.7f, 0xFF4A2CA8);
            box(m, q, l, light, -1.1f, -12.4f, -1.1f, 1.1f, -11, 1.1f, 0xFFF2C14E);
        } else if (type == 4) {     // мешок с подарками
            box(m, q, l, light, -4f, 1.5f, 2.2f, 4f, 11f, 6.8f, 0xFFB0202E);
            box(m, q, l, light, -3f, 0f, 2.6f, 3f, 1.5f, 6.2f, 0xFF8A1822);
            box(m, q, l, light, -4.1f, 9.2f, 2.1f, 4.1f, 10.2f, 6.9f, 0xFFF2C14E);
            box(m, q, l, 0xF000F0, 1.2f, 5f, 6.8f, 3.4f, 7.4f, 7.2f, 0xFFFFE070);
            box(m, q, l, light, -3.4f, 2.4f, 6.8f, -1.4f, 4.4f, 7.6f, 0xFF2E9A4A);
            box(m, q, l, light, -3.4f, 3.2f, 7.4f, -1.4f, 3.7f, 7.8f, 0xFFFFE070);
        } else if (type == 5) {     // гирлянда на спине
            for (int i = 0; i < 9; i++) {
                float x = -4f + i;
                float y = 2f + (float) Math.sin(i * 0.9f) * 1.2f;
                int[] colors = {0xFFE0243A, 0xFFFFE070, 0xFF40A8FF, 0xFF40E060};
                box(m, q, l, 0xF000F0, x - 0.4f, y, 2.2f, x + 0.4f, y + 0.9f, 3f, colors[i % 4]);
            }
            box(m, q, l, light, -4.4f, 1.6f, 2.1f, 4.4f, 2.1f, 2.4f, 0xFF1F5A2E);
        } else {                    // ракетный ранец
            for (int side = -1; side <= 1; side += 2) {
                float c = side * 2.2f;
                box(m, q, l, light, c - 1.6f, 1.5f, 2.2f, c + 1.6f, 10, 5.4f, 0xFFC8CCD8);
                box(m, q, l, light, c - 1.1f, 0, 2.7f, c + 1.1f, 1.5f, 4.9f, 0xFFD43040);
                box(m, q, l, light, c - 1, 10, 2.8f, c + 1, 11.4f, 4.8f, 0xFF30323C);
                float flame = 2.5f + (float) Math.abs(Math.sin(age * 0.9f + side)) * 2.5f;
                box(m, q, l, 0xF000F0, c - 0.7f, 11.4f, 3.1f, c + 0.7f, 11.4f + flame, 4.5f, 0xFFFF8A1E);
                box(m, q, l, 0xF000F0, c - 0.35f, 11.4f, 3.4f, c + 0.35f, 11.4f + flame + 1.5f, 4.2f, 0xFFFFE060);
            }
        }
    }

    private static void tail(MatrixStack m, OrderedRenderCommandQueue q, RenderLayer l, int light, int type, float age) {
        m.translate(0f, 10.5f / 16f, 2f / 16f);
        if (type >= 3) { tailExtra(m, q, l, light, type, age); return; }
        int segments = type == 1 ? 8 : 6;
        for (int i = 0; i < segments; i++) {
            m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees((float) Math.sin(age * 0.12f - i * 0.6f) * 9f));
            m.multiply(RotationAxis.POSITIVE_X.rotationDegrees(type == 1 ? (i < 4 ? -12f : 14f) : 8f));
            if (type == 1) {
                box(m, q, l, light, -0.6f, -0.6f, 0, 0.6f, 0.6f, 2.2f, 0xFF8E1226);
            } else {
                float half = 1f + (float) Math.sin((i + 0.7f) / segments * Math.PI) * 1.5f;
                box(m, q, l, light, -half, -half, 0, half, half, 2.4f, i >= segments - 2 ? 0xFFF8F4EC : 0xFFE8761E);
            }
            m.translate(0f, 0f, 2f / 16f);
        }
        if (type == 1) {
            box(m, q, l, light, -1.8f, -0.4f, 0, 1.8f, 0.4f, 1.2f, 0xFFC01F36);
            box(m, q, l, light, -1, -0.4f, 1.2f, 1, 0.4f, 2.4f, 0xFFC01F36);
            box(m, q, l, light, -0.4f, -0.4f, 2.4f, 0.4f, 0.4f, 3.4f, 0xFFC01F36);
        }
    }

    /** Маленький кубик-дух, который летает вокруг игрока. */
    private static void pet(MatrixStack m, OrderedRenderCommandQueue q, RenderLayer l, float age) {
        float a = age * 0.06f;
        m.translate((float) Math.cos(a) * 0.85f, -0.25f + (float) Math.sin(age * 0.15f) * 0.08f, (float) Math.sin(a) * 0.85f);
        m.multiply(RotationAxis.POSITIVE_Y.rotation((float) (Math.PI / 2) - a));
        int light = 0xF000F0;
        box(m, q, l, light, -2.2f, -2.2f, -2.2f, 2.2f, 2.2f, 2.2f, 0xFFB48CFF);
        box(m, q, l, light, -1.4f, -0.8f, -2.5f, -0.5f, 0.5f, -2.2f, 0xFF101016);
        box(m, q, l, light, 0.5f, -0.8f, -2.5f, 1.4f, 0.5f, -2.2f, 0xFF101016);
        box(m, q, l, light, -1.2f, 2.2f, -1.2f, 1.2f, 3.4f, 1.2f, 0xFF8A5CE0);
        box(m, q, l, light, -0.5f, 3.4f, -0.5f, 0.5f, 4.6f, 0.5f, 0xFF6A40C0);
    }

    // ===== Новые крылья (типы 10..17) =====
    private static final int[][] WING_PAL = {
            {0xFFFF6A1A, 0xFFFFC23A}, {0xFFD2561A, 0xFFF0A020}, {0xFF2B1B2E, 0xFF4A2A4A}, {0xFFFFD700, 0xFFFFF4C0},
            {0xFF00E5FF, 0xFFFF00E6}, {0xFF9FE8FF, 0xFFE0FFFF}, {0xFFFF5A5A, 0xFFFFE066, 0xFF5AFF8A, 0xFF5AB8FF}, {0xFFF2EBD9, 0xFFD9CFB0}};
    private static final float[][] WING_TOP = {
            {-2, -4, -6, -7, -6, -4, -2}, {-3, -5, -6, -5, -3, -1, 0}, {-4, -5, -4, -3, -2, -1, 0}, {-1, -4, -6, -7, -6, -4, -1},
            {-2, -3, -4, -4, -3, -2, -1}, {-3, -6, -8, -7, -5, -3, -1}, {-2, -4, -5, -6, -5, -4, -2}, {-3, -4, -5, -4, -3, -2, -1}};
    private static final float[][] WING_BOT = {
            {6, 8, 10, 11, 9, 7, 4}, {5, 7, 6, 4, 3, 2, 1}, {4, 6, 8, 9, 8, 6, 4}, {4, 8, 10, 11, 10, 8, 4},
            {10, 11, 11, 10, 9, 8, 6}, {5, 8, 9, 7, 6, 4, 2}, {6, 9, 11, 10, 9, 7, 5}, {2, 4, 6, 5, 4, 3, 2}};

    private static void wingExtra(MatrixStack m, OrderedRenderCommandQueue q, RenderLayer l, int side, int type) {
        int idx = type - 10;
        int[] pal = WING_PAL[idx];
        float[] top = WING_TOP[idx];
        float[] bottom = WING_BOT[idx];
        int light = type == 14 ? 0xF000F0 : 0xF000F0;
        float spanTop = top[0], spanBottom = bottom[0];
        for (int i = 0; i < top.length; i++) {
            float a = side * i * 2.4f;
            float b = side * (i + 1) * 2.4f;
            float x1 = Math.min(a, b);
            float x2 = Math.max(a, b);
            float mid = (x1 + x2) / 2f;
            // каждое перо: объёмный стержень, тело перья в два слоя по глубине и светящийся кончик
            box(m, q, l, light, x1 + 0.3f, top[i] - 0.4f, -0.6f, x2 - 0.3f, top[i] + 1.2f, 0.2f, pal[0]);
            box(m, q, l, light, x1, top[i] + 1.2f, -0.2f, x2, bottom[i] - 1.5f, 1.2f, pal[0]);
            box(m, q, l, light, x1 + 0.4f, top[i] + 1.6f, 1.2f, x2 - 0.4f, bottom[i] - 2.5f, 2.0f, pal[i % pal.length]);
            box(m, q, l, 0xF000F0, x1, bottom[i] - 1.5f, -0.2f, x2, bottom[i], 1.2f, pal[(i + 1) % pal.length]);
            if (i == 0) spanTop = top[i];
            if (i == top.length - 1) spanBottom = bottom[i];
        }
        // перемычка между перьями, чтобы крыло выглядело цельным
        box(m, q, l, light, side * 0f - 0.5f, spanTop - 0.4f, -0.6f, 0.5f, spanBottom * 0.5f, 0.2f, pal[0]);
    }

    // ===== Новые хвосты (типы 3..8) =====
    private static void tailExtra(MatrixStack m, OrderedRenderCommandQueue q, RenderLayer l, int light, int type, float age) {
        int segments;
        float size;
        int c1, c2;
        switch (type) {
            case 3 -> { segments = 6; size = 2.0f; c1 = 0xFF1FA89A; c2 = 0xFFF2C14E; }     // павлиний
            case 4 -> { segments = 10; size = 0.8f; c1 = 0xFF3E8E3E; c2 = 0xFFE8E040; }    // змеиный
            case 5 -> { segments = 5; size = 1.4f; c1 = 0xFF555555; c2 = 0xFFF2F2F2; }      // полосатый
            case 6 -> { segments = 5; size = 1.3f; c1 = 0xFF8CE0FF; c2 = 0xFFFFFFFF; }      // пиксельный
            case 7 -> { segments = 7; size = 1.2f; c1 = 0xFF2A7A4A; c2 = 0xFFE8D090; }      // драконий
            default -> { segments = 6; size = 1.6f; c1 = 0xFFFF6A1A; c2 = 0xFFFFC23A; }     // огненный
        }
        for (int i = 0; i < segments; i++) {
            m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees((float) Math.sin(age * 0.12f - i * 0.6f) * 10f));
            m.multiply(RotationAxis.POSITIVE_X.rotationDegrees(type == 7 ? 10f : 8f));
            float half = size + (float) Math.sin((i + 0.7f) / segments * Math.PI) * 0.8f;
            int col = (i % 2 == 0) ? c1 : c2;
            box(m, q, l, type == 6 ? 0xF000F0 : light, -half, -half, 0, half, half, 2.4f, col);
            if (type == 7) box(m, q, l, light, -0.4f, -half - 1.2f, 0.4f, 0.4f, -half, 1.4f, c2);
            m.translate(0f, 0f, 2f / 16f);
        }
    }

    // ===== Новые вещи за спиной (типы 6..11) =====
    private static void backExtra(MatrixStack m, OrderedRenderCommandQueue q, RenderLayer l, int light, int type, float age) {
        switch (type) {
            case 6 -> {     // кристаллы
                int[] cols = {0xFFB48CFF, 0xFF9FE8FF, 0xFF783CFF};
                for (int i = 0; i < 3; i++) {
                    float x = -3f + i * 3f;
                    box(m, q, l, 0xF000F0, x - 1, 4, 5.4f, x + 1, 10 + (i == 1 ? 2 : 0), 6.4f, cols[i]);
                }
            }
            case 7 -> {     // сундук с сокровищами
                box(m, q, l, light, -4, 2, 3, 4, 7, 6, 0xFF8A5A2E);
                box(m, q, l, light, -4.4f, 6.4f, 2.6f, 4.4f, 8.2f, 6.4f, 0xFF6E4422);
                box(m, q, l, light, -0.8f, 4.4f, 6.2f, 0.8f, 5.6f, 6.8f, 0xFFF2C14E);
            }
            case 8 -> {     // котомка путника
                box(m, q, l, light, -3, 2, 3, 3, 9, 5.6f, 0xFF7A5230);
                box(m, q, l, light, -1, 8.6f, 5.4f, 1, 10, 6.2f, 0xFFD9B070);
            }
            case 9 -> {     // факелы
                for (int i = 0; i < 2; i++) {
                    float x = i == 0 ? -4f : 3f;
                    box(m, q, l, light, x, 2, 4, x + 1, 9, 5, 0xFF5A3A1A);
                    box(m, q, l, 0xF000F0, x - 0.4f, 9, 3.6f, x + 1.4f, 11.2f, 5.4f, i == 0 ? 0xFFFF7A1A : 0xFFFFD040);
                }
            }
            case 10 -> {    // ледяные шипы
                for (int i = 0; i < 4; i++) {
                    float x = -4.5f + i * 3f;
                    box(m, q, l, 0xF000F0, x - 0.8f, 3, 4.5f, x + 0.8f, 11 + (i % 2), 5.6f, 0xFFBFEFFF);
                }
            }
            default -> {    // сфера с орбитами
                box(m, q, l, 0xF000F0, -2.4f, 4.6f, 4.4f, 2.4f, 9.4f, 6.8f, 0xFF783CFF);
                box(m, q, l, 0xF000F0, -4.8f, 6.2f, 5.2f, 4.8f, 7.8f, 6f, 0xFF8FE8FF);
                box(m, q, l, 0xF000F0, -0.6f, 9.6f, 5f, 0.6f, 11f, 5.6f, 0xFFE8FCFF);
            }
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
