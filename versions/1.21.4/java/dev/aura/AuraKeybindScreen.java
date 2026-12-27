package dev.aura;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.option.ControlsOptionsScreen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;

/** Aura-branded entry point for the actual Minecraft key-binding editor. */
public final class AuraKeybindScreen extends Screen {
    private final Screen parent;

    public AuraKeybindScreen(Screen parent) {
        super(Text.literal("Клавиши Aura"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        int x = (width - 220) / 2;
        int y = height / 2 + 18;
        addDrawableChild(ButtonWidget.builder(Text.literal("Изменить клавиши"), b ->
                client.setScreen(new ControlsOptionsScreen(this, client.options)))
                .dimensions(x, y, 220, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("Назад"), b -> close())
                .dimensions(x, y + 26, 220, 20).build());
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        renderBackground(context, mouseX, mouseY, delta);
        int y = height / 2 - 76;
        context.drawCenteredTextWithShadow(textRenderer, "Клавиши Aura", width / 2, y, 0xFFFFFFFF);
        context.drawCenteredTextWithShadow(textRenderer, "Стандартные клавиши при первом запуске:", width / 2, y + 22, 0xFFB48CFF);
        String[] rows = {
                "Меню Aura — Right Shift",
                "Зум — C",
                "Свободная камера — Left Alt"
        };
        for (int i = 0; i < rows.length; i++) {
            context.drawCenteredTextWithShadow(textRenderer, rows[i], width / 2, y + 40 + i * 13, 0xFFEDEBFF);
        }
        context.drawCenteredTextWithShadow(textRenderer, "Другие действия пока не зарегистрированы в этой версии.", width / 2,
                y + 40 + rows.length * 13, 0xFF9A96BE);
        context.drawCenteredTextWithShadow(textRenderer, "Переназначение: Управление Minecraft.", width / 2,
                y + 54 + rows.length * 13, 0xFF9A96BE);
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
