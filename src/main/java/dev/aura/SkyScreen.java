package dev.aura;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.SliderWidget;
import net.minecraft.text.Text;

import java.util.function.IntConsumer;
import java.util.function.IntFunction;

/** Цвет картинки, туман и небо: ползунки и сброс. */
public class SkyScreen extends Screen {
    private static final String[] FOG = {"выкл", "сплошной", "переливающийся"};
    private static final String[] SKY = Skies.NAMES;
    private static final String[] SATURATION = {"0%", "50%", "75%", "100%", "130%", "160%", "200%"};
    private static final String[] CONTRAST = {"80%", "100%", "120%", "140%"};
    private static final String[] BRIGHTNESS = {"темнее", "обычная", "светлее", "очень светло"};

    public SkyScreen() {
        super(Text.literal("Небо и цвет"));
    }

    @Override
    protected void init() {
        Config c = AuraClient.config;
        int left = width / 2 - 155;
        int right = width / 2 + 5;
        slider(left, 30, 0, 6, c.imgSaturation, v -> "Насыщенность: " + SATURATION[v], v -> c.imgSaturation = v);
        slider(left, 54, 0, 3, c.imgContrast, v -> "Контраст: " + CONTRAST[v], v -> c.imgContrast = v);
        slider(left, 78, 0, 3, c.imgBrightness, v -> "Яркость: " + BRIGHTNESS[v], v -> c.imgBrightness = v);
        button(left, 102, "Туман: " + FOG[Math.floorMod(c.fogMode, 3)], () -> c.fogMode = (c.fogMode + 1) % 3);
        button(left, 126, "В небе: " + SKY[Math.floorMod(c.skyEffect, SKY.length)], () -> c.skyEffect = (c.skyEffect + 1) % SKY.length);
        button(right, 126, "Время: " + timeName(c.timeOfDay), () -> {
            int[] times = {-1, 0, 6000, 12000, 18000, 23000};
            int current = 0;
            for (int i = 0; i < times.length; i++) if (times[i] == c.timeOfDay) current = i;
            c.timeOfDay = times[(current + 1) % times.length];
        });
        slider(right, 30, 0, 255, c.fogRed, v -> "Туман, красный: " + v, v -> c.fogRed = v);
        slider(right, 54, 0, 255, c.fogGreen, v -> "Туман, зелёный: " + v, v -> c.fogGreen = v);
        slider(right, 78, 0, 255, c.fogBlue, v -> "Туман, синий: " + v, v -> c.fogBlue = v);
        slider(right, 102, 0, 100, c.fogStrength, v -> "Сила тумана: " + v + "%", v -> c.fogStrength = v);
        button(left, 158, "Сбросить", () -> {
            Config fresh = new Config();
            c.imgSaturation = fresh.imgSaturation;
            c.imgContrast = fresh.imgContrast;
            c.imgBrightness = fresh.imgBrightness;
            c.fogMode = fresh.fogMode;
            c.skyEffect = fresh.skyEffect;
            c.fogRed = fresh.fogRed;
            c.fogGreen = fresh.fogGreen;
            c.fogBlue = fresh.fogBlue;
            c.fogStrength = fresh.fogStrength;
        });
        addDrawableChild(ButtonWidget.builder(Text.literal("Готово"), pressed -> close()).dimensions(right, 158, 150, 20).build());
    }

    private static String timeName(int time) {
        return switch (time) {
            case 0 -> "утро";
            case 6000 -> "день";
            case 12000 -> "вечер";
            case 18000 -> "ночь";
            case 23000 -> "полночь";
            default -> "как на сервере";
        };
    }

    private void button(int x, int y, String label, Runnable action) {
        addDrawableChild(ButtonWidget.builder(Text.literal(label), pressed -> {
            action.run();
            clearAndInit();
        }).dimensions(x, y, 150, 20).build());
    }

    private void slider(int x, int y, int min, int max, int start, IntFunction<String> label, IntConsumer setter) {
        int safe = Math.max(min, Math.min(max, start));
        addDrawableChild(new SliderWidget(x, y, 150, 20, Text.literal(label.apply(safe)), (safe - min) / (double) (max - min)) {
            private int current() {
                return min + (int) Math.round(value * (max - min));
            }

            @Override
            protected void updateMessage() {
                setMessage(Text.literal(label.apply(current())));
            }

            @Override
            protected void applyValue() {
                setter.accept(current());
            }
        });
    }

    @Override
    public void renderBackground(DrawContext context, int mouseX, int mouseY, float delta) {
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        super.render(context, mouseX, mouseY, delta);
        Config c = AuraClient.config;
        context.drawCenteredTextWithShadow(textRenderer, "Небо и цвет", width / 2, 12, 0xFFB48CFF);
        context.fill(width / 2 + 5, 128, width / 2 + 155, 144, 0xFF000000 | (c.fogRed << 16) | (c.fogGreen << 8) | c.fogBlue);
    }

    @Override
    public void removed() {
        AuraClient.config.save();
    }

    @Override
    public boolean shouldPause() {
        return false;
    }
}
