package dev.aura;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.SliderWidget;
import net.minecraft.text.Text;

import java.util.function.IntConsumer;

/** Ползунки для рук. Фон не размывается, чтобы сразу видеть результат. */
public class HandScreen extends Screen {
    private static boolean left;

    public HandScreen() {
        super(Text.literal("Настройка рук"));
    }

    @Override
    protected void init() {
        Config.HandPos pos = left ? AuraClient.config.leftHand : AuraClient.config.rightHand;
        int x = width / 2 - 100;
        addDrawableChild(ButtonWidget.builder(Text.literal("Рука: " + (left ? "левая" : "правая")), pressed -> {
            left = !left;
            clearAndInit();
        }).dimensions(x, 22, 200, 20).build());
        slider(x, 46, "Вперёд-назад", -100, 100, pos.z, value -> pos.z = value);
        slider(x, 68, "Вверх-вниз", -100, 100, pos.y, value -> pos.y = value);
        slider(x, 90, "Влево-вправо", -100, 100, pos.x, value -> pos.x = value);
        slider(x, 112, "Размер, %", 10, 200, pos.scale, value -> pos.scale = value);
        addDrawableChild(ButtonWidget.builder(Text.literal("Сбросить"), pressed -> {
            if (left) AuraClient.config.leftHand = new Config.HandPos();
            else AuraClient.config.rightHand = new Config.HandPos();
            clearAndInit();
        }).dimensions(x, 136, 98, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("Готово"), pressed -> close())
                .dimensions(x + 102, 136, 98, 20).build());
    }

    private void slider(int x, int y, String name, int min, int max, int start, IntConsumer setter) {
        addDrawableChild(new SliderWidget(x, y, 200, 20, Text.literal(name + ": " + start),
                (start - min) / (double) (max - min)) {
            private int current() {
                return min + (int) Math.round(value * (max - min));
            }

            @Override
            protected void updateMessage() {
                setMessage(Text.literal(name + ": " + current()));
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
        context.drawCenteredTextWithShadow(textRenderer, "Настройка рук", width / 2, 8, 0xFFB48CFF);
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
