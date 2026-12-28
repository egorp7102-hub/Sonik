package dev.aura;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.text.Text;

/** Переименование сохранённых меток мира. */
public final class WaypointScreen extends Screen {
    private final Screen parent;
    private TextFieldWidget nameField;
    private int selected = -1;
    private String status = "Выбери метку и введи новое название";

    public WaypointScreen(Screen parent) {
        super(Text.literal("Метки Aura"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        int center = width / 2;
        int top = 42;
        int count = Math.min(AuraClient.config.markList.size(), 8);
        if (count == 0) status = "Сначала поставь метку клавишей M";
        for (int i = 0; i < count; i++) {
            final int index = i;
            Config.Mark mark = AuraClient.config.markList.get(i);
            String label = (selected == i ? "▶ " : "") + (mark.name == null ? "Метка" : mark.name);
            addDrawableChild(ButtonWidget.builder(Text.literal(label), b -> {
                selected = index;
                status = "Выбрана метка №" + (index + 1);
                refreshWidgets();
            }).dimensions(center - 120, top + i * 22, 240, 20).build());
        }

        int fieldY = top + 8 * 22 + 8;
        nameField = new TextFieldWidget(textRenderer, center - 120, fieldY, 240, 20, Text.literal("Название метки"));
        nameField.setMaxLength(24);
        nameField.setPlaceholder(Text.literal("Например: Дом или Шахта"));
        if (selected >= 0 && selected < AuraClient.config.markList.size()) {
            String currentName = AuraClient.config.markList.get(selected).name;
            nameField.setText(currentName == null ? "" : currentName);
        }
        addDrawableChild(nameField);
        Config.Mark chosen = selected >= 0 && selected < AuraClient.config.markList.size()
                ? AuraClient.config.markList.get(selected) : null;
        addDrawableChild(ButtonWidget.builder(Text.literal("Цвет: " + Marks.colorName(chosen) + "  →"), b -> changeColor())
                .dimensions(center - 120, fieldY + 24, 240, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("Тип: " + Marks.iconName(chosen) + "  →"), b -> changeIcon())
                .dimensions(center - 120, fieldY + 48, 240, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("Сохранить название"), b -> rename())
                .dimensions(center - 120, fieldY + 72, 240, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("Назад"), b -> close())
                .dimensions(center - 120, fieldY + 96, 240, 20).build());
    }

    private void refreshWidgets() {
        clearChildren();
        init();
    }

    private void changeColor() {
        if (selected < 0 || selected >= AuraClient.config.markList.size()) {
            status = "Сначала выбери метку";
            refreshWidgets();
            return;
        }
        Marks.nextColor(AuraClient.config.markList.get(selected));
        AuraClient.config.save();
        status = "Цвет метки изменён";
        refreshWidgets();
    }

    private void changeIcon() {
        if (selected < 0 || selected >= AuraClient.config.markList.size()) {
            status = "Сначала выбери метку";
            refreshWidgets();
            return;
        }
        Marks.nextIcon(AuraClient.config.markList.get(selected));
        AuraClient.config.save();
        status = "Тип метки изменён";
        refreshWidgets();
    }

    private void rename() {
        if (selected < 0 || selected >= AuraClient.config.markList.size()) {
            status = "Сначала выбери метку";
            return;
        }
        String name = nameField.getText().trim();
        if (name.isEmpty()) {
            status = "Название не должно быть пустым";
            return;
        }
        AuraClient.config.markList.get(selected).name = name;
        AuraClient.config.save();
        status = "Название сохранено";
        refreshWidgets();
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        context.fill(0, 0, width, height, 0xC9100C1D);
        int panelW = Math.min(width - 16, 300);
        int panelH = Math.min(height - 16, 350);
        int left = (width - panelW) / 2;
        int top = (height - panelH) / 2;
        context.fill(left, top, left + panelW, top + panelH, 0xF0181428);
        context.fill(left, top, left + panelW, top + 2, 0xFF9B70FF);
        context.drawCenteredTextWithShadow(textRenderer, "AURA / МЕТКИ", width / 2, top + 10, 0xFFFFFFFF);
        context.drawCenteredTextWithShadow(textRenderer, status, width / 2, top + panelH - 18, 0xFFE5D8FF);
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
