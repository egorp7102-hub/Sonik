package dev.aura;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.text.Text;

/** Калькулятор ресурсов: стаки, сундуки, доски и палки. */
public class CalcScreen extends Screen {
    private TextFieldWidget field;

    public CalcScreen() {
        super(Text.literal("Калькулятор"));
    }

    @Override
    protected void init() {
        String old = field == null ? "64" : field.getText();
        field = new TextFieldWidget(textRenderer, width / 2 - 60, height / 2 - 70, 120, 20, Text.literal("Сколько"));
        field.setMaxLength(7);
        field.setText(old);
        addDrawableChild(field);
        addDrawableChild(ButtonWidget.builder(Text.literal("Готово"), button -> close())
                .dimensions(width / 2 - 60, height / 2 + 70, 120, 20).build());
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        super.render(context, mouseX, mouseY, delta);
        context.drawCenteredTextWithShadow(textRenderer, "Сколько предметов нужно?", width / 2, height / 2 - 88, 0xFFE6D0FF);
        long n;
        try {
            n = Long.parseLong(field.getText().trim());
        } catch (NumberFormatException e) {
            n = -1;
        }
        if (n < 0) {
            line(context, "Напиши число", 0);
            return;
        }
        line(context, "Стаки: " + n / 64 + " и ещё " + n % 64, 0);
        line(context, "Сундуки (27 стаков): " + String.format("%.1f", n / 1728.0), 1);
        line(context, "Если это доски: нужно брёвен " + (n + 3) / 4, 2);
        line(context, "Если это палки: нужно досок " + (n + 3) / 4 * 2, 3);
        line(context, "Если это факелы: угля " + (n + 3) / 4 + ", палок " + (n + 3) / 4, 4);
    }

    private void line(DrawContext context, String text, int row) {
        context.drawCenteredTextWithShadow(textRenderer, text, width / 2, height / 2 - 36 + row * 16, 0xFFFFFFFF);
    }
}
