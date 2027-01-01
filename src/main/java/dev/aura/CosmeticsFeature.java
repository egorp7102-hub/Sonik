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
    private static final Identifier WHITE = Identifier.of("aura", "textures/noise.png");

    private static final int[] MARKER_COLORS = {0xFFFFFFFF, 0xFF9B4DFF, 0xFFFF3040, 0xFFFFC928};
    private static final int[] HAT_TINTS = {0, 0xFFE03030, 0xFF3060E0, 0xFF30B050, 0xFFF2C14E, 0xFF1A1A22, 0xFFF4F4F4, 0xFFFF78C8};
    /** Цвет, которым перекрашивается китайская шляпа. 0 значит оставить как есть. */
    private static int hatTint = 0;
    /** Время для анимированных шляп (в тиках). */
    private static float hatAge = 0;
    /** Радуга: цвет, в который перекрашиваются крылья. 0 значит не красить. */
    private static int boxTint = 0;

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
            hatAge = state.age;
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
            float move = Math.min(1f, limbDistance);
            float flap = 28f + (float) Math.sin(state.age * 0.15f) * (12f + move * 14f);
            for (int side = -1; side <= 1; side += 2) {
                boxTint = config.rainbow ? Fun.rainbow(side * 0.08f) : 0;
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
            boxTint = 0;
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
        } else if (type == 12) {    // кристальная корона, парит над головой и вращается
            m.push();
            m.translate(0f, (float) Math.sin(hatAge * 0.1f) * 0.6f / 16f, 0f);
            m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(hatAge * 3f));
            for (int i = 0; i < 8; i++) {
                m.push();
                m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(i * 45f));
                float tall = i % 2 == 0 ? 4.5f : 2.8f;
                box(m, q, l, light, -0.8f, -10.5f - tall, -5.4f, 0.8f, -10.5f, -4.2f, i % 2 == 0 ? 0xFF8FE8FF : 0xFFB48CFF);
                box(m, q, l, light, -0.4f, -11.3f - tall, -5.1f, 0.4f, -10.5f - tall, -4.5f, 0xFFE8FCFF);
                m.pop();
            }
            m.pop();
        } else if (type == 13) {    // лягушачья шапка: надувает горловой мешок
            int green = 0xFF5CBF4A;
            box(m, q, l, light, -4.8f, -11.6f, -4.8f, 4.8f, -8.2f, 4.8f, green);
            box(m, q, l, light, -3.8f, -12.4f, -3.8f, 3.8f, -11.6f, 3.8f, green);
            for (int side = -1; side <= 1; side += 2) {
                float c = side * 2.8f;
                box(m, q, l, light, c - 1.7f, -14.6f, -4.2f, c + 1.7f, -11.4f, -1f, 0xFF6FD45C);
                box(m, q, l, light, c - 1.2f, -14.1f, -4.5f, c + 1.2f, -11.9f, -4.2f, 0xFFF8F8F8);
                box(m, q, l, light, c - 0.5f, -13.6f, -4.7f, c + 0.5f, -12.4f, -4.5f, 0xFF101014);
                box(m, q, l, light, side * 3.6f - 0.6f, -10.6f, -5f, side * 3.6f + 0.6f, -9.8f, -4.8f, 0xFFFF9BB0);
            }
            box(m, q, l, light, -3f, -9.8f, -5f, 3f, -9.3f, -4.8f, 0xFF1E4A18);
            float puff = Math.max(0f, (float) Math.sin(hatAge * 0.14f));
            box(m, q, l, light, -1.6f - puff * 1.8f, -9.3f, -5.1f - puff * 2.6f,
                    1.6f + puff * 1.8f, -8f + puff * 1.4f, -4.8f, mix(0xFF9BE07A, 0xFFF4F7B0, puff));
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
        } else if (type == 15) {    // ёлочка на голове с мигающей гирляндой
            for (int i = 0; i < 4; i++) {
                float half = 5f - i * 1.1f;
                box(m, q, l, light, -half, -12.4f - i * 2.4f, -half, half, -9.4f - i * 2.4f, half, i % 2 == 0 ? 0xFF1F7A3A : 0xFF2E9A4A);
            }
            box(m, q, l, light, -1f, -9.4f, -1f, 1f, -8.4f, 1f, 0xFF5A3A1E);
            int blink = (int) (hatAge / 8f);
            int[] bulbs = {0xFFFF2840, 0xFF30A8FF, 0xFFFFD028, 0xFFD040FF};
            for (int i = 0; i < 16; i++) {
                int level = i / 4;
                float half = 5.3f - level * 1.1f;
                float y = -10.9f - level * 2.4f;
                float along = (i % 2 == 0 ? -0.45f : 0.45f) * half;
                float x = i % 4 < 2 ? along : (i % 4 == 2 ? half : -half);
                float z = i % 4 < 2 ? (i % 4 == 0 ? -half : half) : along;
                int on = (blink + i) % 2;
                int color = bulbs[(i + i / 4) % bulbs.length];
                box(m, q, l, on == 0 ? 0xF000F0 : light, x - 0.6f, y - 0.6f, z - 0.6f, x + 0.6f, y + 0.6f, z + 0.6f,
                        on == 0 ? color : mix(color, 0xFF101010, 0.45f));
            }
            box(m, q, l, 0xF000F0, -1f, -21.6f, -1f, 1f, -19.6f, 1f, blink % 2 == 0 ? 0xFFFFF4A0 : 0xFFFFB020);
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
        } else if (type == 18) {    // ведьмина шляпа: широкие поля, лента с пряжкой, загнутый кончик
            int cloth = 0xFF7A2A7E;
            int dark = 0xFF5A1C62;
            box(m, q, l, light, -7.5f, -8.8f, -6, 7.5f, -7.9f, 6, cloth);
            box(m, q, l, light, -6, -8.8f, -7.5f, 6, -7.9f, 7.5f, cloth);
            box(m, q, l, light, -4.7f, -10.4f, -4.7f, 4.7f, -8.8f, 4.7f, 0xFF15101C);
            box(m, q, l, light, -1.5f, -10.6f, -5, 1.5f, -8.6f, -4.7f, 0xFFE8A930);
            box(m, q, l, light, -0.7f, -10, -5.1f, 0.7f, -9.2f, -5, 0xFF15101C);
            box(m, q, l, light, -4.5f, -12.8f, -4.5f, 4.5f, -10.4f, 4.5f, dark);
            box(m, q, l, light, -3.2f, -15.6f, -2.6f, 3.2f, -12.8f, 3.6f, cloth);
            box(m, q, l, light, -1.8f, -17.8f, -0.6f, 1.8f, -15.6f, 3.8f, dark);
            box(m, q, l, light, -1, -18.6f, 2.4f, 1, -16.8f, 6, cloth);
        } else if (type == 19) {    // звёздная корона
            int gold = 0xFFFFD700;
            box(m, q, l, light, -4.4f, -10.5f, -4.4f, 4.4f, -7.8f, 4.4f, gold);
            for (int x = -1; x <= 1; x++) {
                float h = x == 0 ? -14.6f : -13f;
                box(m, q, l, light, x * 3.6f - 0.9f, h, -0.9f, x * 3.6f + 0.9f, -10.5f, 0.9f, gold);
            }
            box(m, q, l, 0xF000F0, -0.8f, -10.2f, -4.6f, 0.8f, -8.9f, -4.4f, 0xFF59E0FF);
        } else if (type == 20) {    // пламенный венец: крутится, языки огня дрожат
            m.push();
            m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(hatAge * 5f));
            for (int i = 0; i < 8; i++) {
                double a = i * Math.PI / 4.0;
                float cx = (float) (Math.cos(a) * 5.0), cz = (float) (Math.sin(a) * 5.0);
                float flicker = (float) Math.sin(hatAge * 0.45f + i * 1.7f) * 1.2f;
                float top = (i % 2 == 0 ? -12.5f : -11f) - flicker;
                box(m, q, l, 0xF000F0, cx - 1f, top + 1.5f, cz - 1f, cx + 1f, -8f, cz + 1f, i % 2 == 0 ? 0xFFFF5A14 : 0xFFFF8A1A);
                box(m, q, l, 0xF000F0, cx - 0.6f, top, cz - 0.6f, cx + 0.6f, top + 1.5f, cz + 0.6f, 0xFFFFE050);
            }
            m.pop();
        } else if (type == 21) {    // ковбойская шляпа
            int brown = 0xFF8A5A2E;
            box(m, q, l, light, -8, -8f, -8, 8, -7.8f, 8, brown);
            box(m, q, l, light, -4.4f, -13f, -4.4f, 4.4f, -8f, 4.4f, brown);
            box(m, q, l, 0xF000F0, -4.5f, -10f, -4.5f, 4.5f, -8f, 4.5f, 0xFF3A2414);
        } else if (type == 22) {    // ушанка: мех на лбу, тканевый верх, опущенные уши с завязками
            int fur = 0xFF7A5638;
            int cloth = 0xFF4A4E3C;
            box(m, q, l, light, -4.7f, -10.6f, -4.7f, 4.7f, -7.6f, 4.7f, cloth);
            box(m, q, l, light, -3.8f, -11.6f, -3.8f, 3.8f, -10.6f, 3.8f, cloth);
            box(m, q, l, light, -0.3f, -11.8f, -3.8f, 0.3f, -11.6f, 3.8f, 0xFF34372A);
            box(m, q, l, light, -5f, -10.4f, -5.6f, 5f, -7f, -4.5f, fur);          // отворот на лбу
            box(m, q, l, light, -0.9f, -9.4f, -5.85f, 0.9f, -7.8f, -5.6f, 0xFFD02828); // кокарда
            box(m, q, l, light, -0.35f, -8.95f, -5.95f, 0.35f, -8.25f, -5.85f, 0xFFFFD028);
            box(m, q, l, light, -5f, -9.2f, 4.5f, 5f, -3.5f, 5.4f, fur);           // затылок
            for (int side = -1; side <= 1; side += 2) {
                box(m, q, l, light, Math.min(side * 4.3f, side * 5.6f), -8.8f, -3.2f,
                        Math.max(side * 4.3f, side * 5.6f), -2f, 3.4f, fur);
                box(m, q, l, light, Math.min(side * 4.3f, side * 5.5f), -2f, -2.2f,
                        Math.max(side * 4.3f, side * 5.5f), -0.6f, 2.4f, fur);
                box(m, q, l, light, side * 5f - 0.25f, -0.6f, -0.25f, side * 5f + 0.25f, 2.4f, 0.25f, 0xFF2A2018);
                for (int tuft = 0; tuft < 4; tuft++) {
                    float x = side * (0.6f + tuft * 1.25f);
                    box(m, q, l, light, x - 0.5f, -10.9f, -5.5f, x + 0.5f, -10.4f, -4.6f, 0xFF95704C);
                }
            }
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
        } else if (type == 27) {    // тыква, надетая на голову
            int orange = 0xFFF08A1E;
            int glow = 0xFFFFE066;
            box(m, q, l, light, -5.2f, -9.4f, -5.2f, 5.2f, 0.8f, 5.2f, orange);
            box(m, q, l, light, -4f, -10.2f, -4f, 4f, -9.4f, 4f, orange);
            for (int x = -1; x <= 1; x += 2) {                       // дольки
                box(m, q, l, light, x * 2.6f - 0.3f, -9.5f, -5.35f, x * 2.6f + 0.3f, 0.8f, 5.35f, 0xFFD06A10);
                box(m, q, l, light, -5.35f, -9.5f, x * 2.6f - 0.3f, 5.35f, 0.8f, x * 2.6f + 0.3f, 0xFFD06A10);
            }
            box(m, q, l, light, -1f, -12.2f, -1f, 1f, -10.2f, 1f, 0xFF4A6A20);
            for (int side = -1; side <= 1; side += 2) {              // треугольные глаза
                for (int row = 0; row < 3; row++) {
                    float half = 0.5f + row * 0.5f;
                    box(m, q, l, 0xF000F0, side * 2.3f - half, -7f + row * 0.8f, -5.6f,
                            side * 2.3f + half, -6.2f + row * 0.8f, -5.3f, glow);
                }
            }
            box(m, q, l, 0xF000F0, -0.5f, -4.4f, -5.6f, 0.5f, -3.4f, -5.3f, glow);
            box(m, q, l, 0xF000F0, -3.4f, -2.6f, -5.6f, 3.4f, -1.2f, -5.3f, glow);   // улыбка
            for (int tooth = -1; tooth <= 1; tooth++) {
                box(m, q, l, 0xF000F0, tooth * 2f - 0.4f, -3.2f, -5.6f, tooth * 2f + 0.4f, -2.6f, -5.3f, glow);
                box(m, q, l, light, tooth * 2f + 0.6f, -2.6f, -5.7f, tooth * 2f + 1.4f, -1.9f, -5.55f, orange);
            }
        } else if (type == 28) {    // сомбреро
            box(m, q, l, light, -9f, -8f, -9f, 9f, -7.8f, 9f, 0xFFE0B040);
            box(m, q, l, light, -4f, -12f, -4f, 4f, -8f, 4f, 0xFFC8362A);
        } else if (type == 29) {    // кроличьи уши
            for (int side = -1; side <= 1; side += 2) {
                float c = side * 2.6f;
                box(m, q, l, light, c - 1.2f, -20f, -1.2f, c + 1.2f, -10f, 1.2f, 0xFFF2F2F2);
                box(m, q, l, light, c - 0.6f, -19f, -0.6f, c + 0.6f, -11f, 0.8f, 0xFFFFB8C8);
            }
        } else if (type == 30) {    // колпак повара
            box(m, q, l, light, -4.4f, -11f, -4.4f, 4.4f, -8.4f, 4.4f, 0xFFF4F4F8);
            box(m, q, l, light, -5.4f, -15f, -5.4f, 5.4f, -11f, 5.4f, 0xFFFFFFFF);
            box(m, q, l, light, -3.6f, -16.4f, -3.6f, 3.6f, -15f, 3.6f, 0xFFF4F4F8);
        } else if (type == 31) {    // клубничка
            int red = 0xFFE0283C;
            box(m, q, l, light, -4.8f, -11f, -4.8f, 4.8f, -8.2f, 4.8f, red);
            box(m, q, l, light, -3.4f, -12.6f, -3.4f, 3.4f, -11f, 3.4f, red);
            box(m, q, l, light, -3f, -13.2f, -3f, 3f, -12.6f, 3f, 0xFF3FA84A);
            box(m, q, l, light, -0.6f, -15f, -0.6f, 0.6f, -13.2f, 0.6f, 0xFF2E7A38);
            for (int i = -1; i <= 1; i++) {
                box(m, q, l, light, i * 3f - 0.4f, -10.2f, -5f, i * 3f + 0.4f, -9.4f, -4.8f, 0xFFFFE070);
                box(m, q, l, light, i * 3f - 0.4f, -10.2f, 4.8f, i * 3f + 0.4f, -9.4f, 5f, 0xFFFFE070);
            }
        } else if (type == 32 || type == 36) {    // уши панды и мишки
            int ear = type == 32 ? 0xFF16161C : 0xFF8A5A2E;
            for (int side = -1; side <= 1; side += 2) {
                float c = side * 3.4f;
                box(m, q, l, light, c - 1.8f, -11.2f, -1.2f, c + 1.8f, -8.4f, 1f, ear);
                box(m, q, l, light, c - 0.9f, -10.5f, -1.4f, c + 0.9f, -9.1f, -1.2f, type == 32 ? 0xFF3A3A44 : 0xFFE8C090);
            }
        } else if (type == 33) {    // пчелиные усики
            box(m, q, l, light, -4.6f, -8.9f, -1f, 4.6f, -8.2f, 1f, 0xFF16161C);
            for (int side = -1; side <= 1; side += 2) {
                float sway = (float) Math.sin(hatAge * 0.25f + side) * 0.8f;
                box(m, q, l, light, side * 2.4f - 0.3f, -13f, -0.3f, side * 2.4f + 0.3f, -8.9f, 0.3f, 0xFF16161C);
                box(m, q, l, 0xF000F0, side * 2.4f + sway - 1.1f, -15.2f, -1.1f, side * 2.4f + sway + 1.1f, -13f, 1.1f, 0xFFFFD020);
            }
        } else if (type == 34) {    // летающая тарелка
            float up = -14f + (float) Math.sin(hatAge * 0.12f) * 0.8f;
            box(m, q, l, light, -5f, up, -5f, 5f, up + 1.2f, 5f, 0xFFB8C0D0);
            box(m, q, l, 0xF000F0, -2.4f, up - 2.2f, -2.4f, 2.4f, up, 2.4f, 0xFF60F0FF);
            for (int i = 0; i < 6; i++) {
                double a = hatAge * 0.15 + i * Math.PI / 3;
                float x = (float) Math.cos(a) * 5.2f;
                float z = (float) Math.sin(a) * 5.2f;
                box(m, q, l, 0xF000F0, x - 0.5f, up + 0.2f, z - 0.5f, x + 0.5f, up + 1.4f, z + 0.5f,
                        i % 2 == 0 ? 0xFFFFE040 : 0xFFFF40A0);
            }
        } else if (type == 35) {    // кепка с пропеллером
            box(m, q, l, light, -4.5f, -10.4f, -4.5f, 4.5f, -8.2f, 4.5f, 0xFF3060E0);
            box(m, q, l, light, -3.5f, -8.9f, -7.5f, 3.5f, -8.2f, -4.5f, 0xFFE03030);
            box(m, q, l, light, -0.4f, -12.4f, -0.4f, 0.4f, -10.4f, 0.4f, 0xFF888888);
            m.push();
            m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(hatAge * 40f));
            box(m, q, l, light, -5f, -12.8f, -0.8f, 0f, -12.4f, 0.8f, 0xFFFFD020);
            box(m, q, l, light, 0f, -12.8f, -0.8f, 5f, -12.4f, 0.8f, 0xFFE03030);
            m.pop();
        } else if (type == 37) {    // росток
            float lean = (float) Math.sin(hatAge * 0.1f) * 0.7f;
            box(m, q, l, light, -0.4f, -12.5f, -0.4f, 0.4f, -8f, 0.4f, 0xFF3E8E3E);
            box(m, q, l, light, -3.8f + lean, -13.6f, -1.2f, -0.2f + lean, -12.4f, 1.2f, 0xFF60D050);
            box(m, q, l, light, 0.2f + lean, -14.4f, -1.2f, 3.8f + lean, -13.2f, 1.2f, 0xFF78E060);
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
        if (type == 4) {
            butterfly(m, q, l, light, side);
            return;
        }
        int[] mains = {0xFFF4F4FF, 0xFF4A0D18, 0xFF783CFF, 0xFFFF8A1E, 0xFF8FE8FF};
        int[] tips = {0xFFC9CCE8, 0xFF1C0509, 0xFFC9A8FF, 0xFF241008, 0xFFE8FCFF};
        int index = Math.floorMod(type - 1, mains.length);
        int main = mains[index];
        int tip = tips[index];
        float[] top = type == 4 ? new float[]{-2, -6, -8, -8, -7, -5, -2} : new float[]{0, -3, -5, -6, -5, -3, -1};
        float[] bottom = type == 4 ? new float[]{9, 11, 8, 3, 9, 11, 7} : new float[]{5, 6, 8, 11, 9, 12, 8};
        feathers(m, q, l, light, side, top, bottom, main, mix(main, tip, 0.5f), tip);
    }

    /** Крыло из перьев с переходом цвета от основания к кончику. */
    private static void feathers(MatrixStack m, OrderedRenderCommandQueue q, RenderLayer l, int light, int side,
                                 float[] top, float[] bottom, int main, int middle, int tip) {
        int count = top.length * 2;
        for (int i = 0; i < count; i++) {
            float t = i / (float) (count - 1);
            float at = t * (top.length - 1);
            int k = Math.min(top.length - 2, (int) at);
            float y1 = top[k] + (top[k + 1] - top[k]) * (at - k);
            float y2 = bottom[k] + (bottom[k + 1] - bottom[k]) * (at - k) + (i % 2) * 0.9f;
            float x = side * t * 15.6f;
            float depth = (i % 2) * 0.25f;
            float half = (y2 - y1) * 0.45f;
            box(m, q, l, light, x - 0.75f, y1 - 0.3f, -0.3f, x + 0.75f, y1 + 1.4f, 1.1f, main);
            box(m, q, l, light, x - 0.7f, y1 + 1.4f, 0.1f + depth, x + 0.7f, y1 + half + 1f, 0.6f + depth, mix(main, middle, 0.6f));
            box(m, q, l, light, x - 0.6f, y1 + half, 0.2f + depth, x + 0.6f, y2 - 0.8f, 0.55f + depth, middle);
            box(m, q, l, light, x - 0.35f, y2 - 0.8f, 0.25f + depth, x + 0.35f, y2, 0.5f + depth, tip);
        }
    }

    /** Крыло бабочки: большая верхняя и малая нижняя лопасти с каймой и пятнами. */
    private static void butterfly(MatrixStack m, OrderedRenderCommandQueue q, RenderLayer l, int light, int side) {
        for (int i = 0; i < 28; i++) {
            float t = (i + 0.5f) / 28f;
            float x1 = Math.min(side * i * 0.55f, side * (i + 1) * 0.55f);
            float x2 = x1 + 0.55f;
            float up = -2f - (float) Math.sin(t * Math.PI * 0.62f) * 9f;
            float mid = 3f - (float) Math.sin(t * Math.PI) * 1.5f + (t > 0.85f ? -(t - 0.85f) * 30f : 0f);
            box(m, q, l, light, x1, up, 0.1f, x2, mid, 0.7f, mix(0xFFFFC23C, 0xFFF0601A, t));
            box(m, q, l, light, x1, up - 0.9f, 0f, x2, up, 0.8f, 0xFF241008);
            if (t < 0.72f) {
                float low = 3f + (float) Math.sin(t / 0.72f * Math.PI) * 7f;
                box(m, q, l, light, x1, 3f, 0.2f, x2, low, 0.6f, mix(0xFFF0601A, 0xFFB03018, t));
                box(m, q, l, light, x1, low, 0f, x2, low + 0.9f, 0.8f, 0xFF241008);
            }
        }
        for (int i = 0; i < 3; i++) {
            float x = side * (8f + i * 2.2f);
            float y = -6f + i * 2.2f;
            box(m, q, l, light, x - 0.6f, y - 0.6f, -0.1f, x + 0.6f, y + 0.6f, 0.9f, 0xFFFFF4E0);
        }
    }

    /** Смешивает два цвета: t = 0 даёт первый, t = 1 второй. */
    private static int mix(int from, int to, float t) {
        int result = 0xFF000000;
        for (int shift = 0; shift <= 16; shift += 8) {
            int x = (from >> shift) & 0xFF, y = (to >> shift) & 0xFF;
            result |= Math.round(x + (y - x) * t) << shift;
        }
        return result;
    }

    /** Крыло дракона: два сустава кости и перепонка из полос, внешняя часть отгибается. */
    private static void dragonWing(MatrixStack m, OrderedRenderCommandQueue q, RenderLayer l, int light, int side, float age,
                                   int bone, int skin, int skin2) {
        for (int part = 0; part < 2; part++) {
            if (part == 1) {
                m.translate(side * 10f / 16f, -5f / 16f, 0f);
                m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-side * (18f + (float) Math.sin(age * 0.15f - 1f) * 14f)));
            }
            for (int i = 0; i < 20; i++) {
                float x = i * 0.5f;
                float x1 = Math.min(side * x, side * (x + 0.5f));
                float x2 = x1 + 0.5f;
                float top = part == 0 ? -x * 0.5f : x * 0.45f;
                // край перепонки волной: три дуги между «пальцами»
                float scallop = (float) Math.abs(Math.sin(x / 10f * Math.PI * 3)) * 2.8f;
                float length = (part == 0 ? 12.5f : 13f - x * 0.95f) - scallop;
                float bottom = top + Math.max(1.5f, length);
                box(m, q, l, light, x1, top - 0.8f, -0.4f, x2, top + 0.8f, 1.2f, bone);
                float middle = top + 0.8f + (bottom - top - 0.8f) * 0.55f;
                box(m, q, l, light, x1, top + 0.8f, 0.2f, x2, middle, 0.6f, skin);
                box(m, q, l, light, x1, middle, 0.25f, x2, bottom, 0.55f, mix(skin, skin2, 0.75f));
            }
            for (int finger = 1; finger <= 3; finger++) {
                float x = finger * 3.2f;
                float top = part == 0 ? -x * 0.5f : x * 0.45f;
                float length = part == 0 ? 12f : 13f - x * 0.95f;
                box(m, q, l, light, side * x - 0.35f, top, -0.1f, side * x + 0.35f, top + Math.max(2f, length), 0.9f, bone);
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
        int light = 0xF000F0;
        float[] top = {0, -3, -5, -7, -6, -4, -1};
        float[] bottom = {5, 7, 10, 13, 11, 13, 8};
        if (type == 10) {            // огненные
            feathers(m, q, l, light, side, new float[]{0, -4, -6, -9, -8, -9, -5}, bottom, 0xFFC4182C, 0xFFFF7A1A, 0xFFFFE070);
        } else if (type == 11) {     // кленовые
            dragonWing(m, q, l, light, side, age(), 0xFF5A2A10, 0xFFE8701C, 0xFFC4301C);
        } else if (type == 12) {     // летучей мыши
            dragonWing(m, q, l, light, side, age(), 0xFF17121F, 0xFF4A2A5E, 0xFF2E1A3C);
        } else if (type == 13) {     // золотые ангельские
            feathers(m, q, l, light, side, top, bottom, 0xFFE8A91E, 0xFFFFD84A, 0xFFFFF4C8);
        } else if (type == 14) {     // неоновые
            dragonWing(m, q, l, light, side, age(), 0xFF00E5FF, 0xFF1A0E38, 0xFFFF20D0);
        } else if (type == 15) {     // кристальные: веер из осколков
            for (int i = 0; i < 7; i++) {
                m.push();
                m.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(side * (-55f + i * 18f)));
                float length = 15f - Math.abs(i - 2) * 1.6f;
                for (int step = 0; step < 6; step++) {
                    float half = 0.35f + (float) Math.sin((step + 0.7f) / 6.4f * Math.PI) * 1.3f;
                    float y = step * length / 6f;
                    float x = side * (2f + y);
                    box(m, q, l, light, x - length / 12f, -half, 0.1f, x + length / 12f, half, 0.8f,
                            mix(0xFF6A5CFF, 0xFFD8FCFF, step / 5f));
                }
                m.pop();
            }
        } else if (type == 16) {     // радужные: цветные полосы вдоль крыла
            int[] bands = {0xFFFF4A4A, 0xFFFFA030, 0xFFFFE040, 0xFF40D860, 0xFF30A8FF, 0xFF9B4DFF};
            for (int i = 0; i < 24; i++) {
                float t = i / 23f;
                float x = side * t * 16f;
                float y = -(float) Math.sin(t * Math.PI * 0.6f) * 7f;
                float height = 11f - t * 5f + (i % 3) * 0.8f;
                for (int band = 0; band < bands.length; band++) {
                    box(m, q, l, light, x - 0.45f, y + band * height / 6f, 0.1f, x + 0.45f,
                            y + (band + 1) * height / 6f, 0.7f, bands[band]);
                }
            }
        } else if (type == 18) {     // сердечные
            String[] heart = {".##.##.", "#######", "#######", ".#####.", "..###..", "...#..."};
            for (int row = 0; row < heart.length; row++) {
                for (int col = 0; col < 7; col++) {
                    if (heart[row].charAt(col) != '#') continue;
                    float x = side * (2f + col * 2f);
                    float y = -6f + row * 2f - col * 0.6f;
                    box(m, q, l, light, x - 1f, y, 0.1f, x + 1f, y + 2f, 0.9f, row < 2 ? 0xFFFF90B8 : 0xFFFF3868);
                }
            }
        } else if (type == 19) {     // пчелиные: прозрачные на вид и быстро машут
            m.push();
            m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(side * (float) Math.sin(age() * 1.8f) * 18f));
            for (int i = 0; i < 9; i++) {
                float x = side * (1f + i);
                float half = (float) Math.sin((i + 0.6f) / 9.6f * Math.PI) * 4f;
                box(m, q, l, light, x - 0.5f, -3f - i * 0.5f - half, 0.1f, x + 0.5f, -3f - i * 0.5f + half, 0.5f,
                        i % 3 == 0 ? 0xFF9AC8E8 : 0xFFE8F8FF);
            }
            m.pop();
        } else if (type == 20) {     // лепестки сакуры
            for (int i = 0; i < 26; i++) {
                float t = i / 25f;
                float x = side * (2f + t * 14f);
                float y = -(float) Math.sin(t * Math.PI * 0.7f) * 7f + (i % 4) * 2.4f
                        + (float) Math.sin(age() * 0.12f + i) * 0.5f;
                box(m, q, l, light, x - 1.2f, y, 0.1f + (i % 3) * 0.15f, x + 1.2f, y + 1.8f, 0.8f + (i % 3) * 0.15f,
                        i % 3 == 0 ? 0xFFFFE0EC : (i % 3 == 1 ? 0xFFFFA8C8 : 0xFFFF78A8));
            }
        } else {                     // костяные
            int bone = 0xFFE8DCC0;
            for (int i = 0; i < 16; i++) {
                float x = side * i;
                box(m, q, l, light, x - 0.6f, -i * 0.45f - 0.8f, -0.2f, x + 0.6f, -i * 0.45f + 0.8f, 1f, bone);
            }
            for (int finger = 1; finger <= 5; finger++) {
                float x = side * finger * 3f;
                float start = -finger * 1.35f;
                for (int step = 0; step < 6; step++) {
                    float bend = side * step * step * 0.09f;
                    box(m, q, l, light, x + bend - 0.4f, start + step * 2f, 0f, x + bend + 0.4f,
                            start + step * 2f + (step == 5 ? 1f : 2.1f), 0.8f, mix(bone, 0xFFA89878, step / 5f));
                }
            }
        }
    }

    /** Время для взмаха внешней части крыла. */
    private static float age() {
        MinecraftClient client = MinecraftClient.getInstance();
        return client.player == null ? 0f : client.player.age;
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
        // свет сверху, тень снизу и по бокам; y модели направлена вниз
        float[] shade = {0.9f, 1f, 0.8f, 0.8f, 1f, 0.66f};
        float w = Math.abs(x2 - x1), h = Math.abs(y2 - y1), depth = Math.abs(z2 - z1);
        float[][] sizes = {{w, h}, {w, h}, {depth, h}, {depth, h}, {w, depth}, {w, depth}};
        float shift = Math.abs(x1 * 3 + y1 * 5 + z1 * 7) % 16 / 32f;
        int base = boxTint == 0 ? color : mix(color, boxTint, 0.7f);
        queue.submitCustom(matrices, layer, (entry, consumer) -> {
            for (int i = 0; i < faces.length; i++) {
                int shaded = mix(0xFF000000, base, shade[i]);
                float u = shift + Math.min(0.5f, Math.max(1f, sizes[i][0]) / 32f);
                float t = shift + Math.min(0.5f, Math.max(1f, sizes[i][1]) / 32f);
                float[][] uv = {{shift, shift}, {u, shift}, {u, t}, {shift, t}};
                for (int n = 0; n < 4; n++) {
                    float[] v = faces[i][n];
                    consumer.vertex(entry, v[0], v[1], v[2]).color(shaded).texture(uv[n][0], uv[n][1])
                            .overlay(OverlayTexture.DEFAULT_UV).light(light)
                            .normal(entry, normals[i][0], normals[i][1], normals[i][2]);
                }
            }
        });
    }
}
