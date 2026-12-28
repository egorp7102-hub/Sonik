package dev.aura;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.text.Text;

/** Редактор пользовательских цветов меню и HUD. Цвет вводится в формате #RRGGBB. */
public final class ColorEditorScreen extends Screen {
    private final Screen parent;
    private TextFieldWidget menuColor;
    private TextFieldWidget hudColor;
    private String status = "Введи HEX-цвет, например #8A5CFF";

    public ColorEditorScreen(Screen parent) {
        super(Text.literal("Цвета Aura"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        int center = width / 2;
        int y = height / 2 - 48;
        menuColor = new TextFieldWidget(textRenderer, center - 90, y, 180, 20, Text.literal("Цвет меню"));
        menuColor.setMaxLength(7);
        menuColor.setText(hex(AuraClient.config.customMenuColor, 0xFF7A5CFF));
        addDrawableChild(menuColor);
        hudColor = new TextFieldWidget(textRenderer, center - 90, y + 48, 180, 20, Text.literal("Цвет HUD"));
        hudColor.setMaxLength(7);
        hudColor.setText(hex(AuraClient.config.customHudColor, 0xFF7A5CFF));
        addDrawableChild(hudColor);

        addDrawableChild(ButtonWidget.builder(Text.literal("Применить"), b -> apply())
                .dimensions(center - 90, y + 82, 180, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("Сбросить к теме"), b -> {
            AuraClient.config.customMenuColor = -1;
            AuraClient.config.customHudColor = -1;
            AuraClient.config.save();
            AuraScreen.applyTheme();
            status = "Используются цвета выбранной темы";
            menuColor.setText("#7A5CFF");
            hudColor.setText("#7A5CFF");
        }).dimensions(center - 90, y + 106, 180, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("Назад"), b -> close())
                .dimensions(center - 90, y + 130, 180, 20).build());
    }

    private static String hex(int value, int fallback) {
        return String.format("#%06X", (value < 0 ? fallback : value) & 0xFFFFFF);
    }

    private static int parse(String value) {
        String clean = value.trim();
        if (clean.startsWith("#")) clean = clean.substring(1);
        if (!clean.matches("[0-9a-fA-F]{6}")) throw new IllegalArgumentException("Нужны ровно 6 HEX-символов");
        return Integer.parseInt(clean, 16);
    }

    private void apply() {
        try {
            AuraClient.config.customMenuColor = parse(menuColor.getText());
            AuraClient.config.customHudColor = parse(hudColor.getText());
            AuraClient.config.save();
            AuraScreen.applyTheme();
            status = "Цвета применены и сохранены";
        } catch (IllegalArgumentException e) {
            status = "Ошибка: " + e.getMessage();
        }
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        renderBackground(context, mouseX, mouseY, delta);
        context.drawCenteredTextWithShadow(textRenderer, "Пользовательские цвета Aura", width / 2, height / 2 - 76, 0xFFFFFFFF);
        context.drawCenteredTextWithShadow(textRenderer, "Цвет меню (#RRGGBB)", width / 2, height / 2 - 54, 0xFFB48CFF);
        context.drawCenteredTextWithShadow(textRenderer, "Цвет панелей HUD (#RRGGBB)", width / 2, height / 2 - 6, 0xFFB48CFF);
        context.drawCenteredTextWithShadow(textRenderer, status, width / 2, height / 2 + 98, 0xFFFFFFFF);
        super.render(context, mouseX, mouseY, delta);
    }

    @Override
    public void close() {
        if (client != null) client.setScreen(parent);
    }

    @Override
    public boolean shouldPause() {
        return false;
    }
}
