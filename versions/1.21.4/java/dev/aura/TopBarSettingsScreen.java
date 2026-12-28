package dev.aura;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;

/** Быстрые настройки верхней плашки Aura для Minecraft 1.21.4. */
public final class TopBarSettingsScreen extends Screen {
    public TopBarSettingsScreen() {
        super(Text.literal("Настройки верхней плашки Aura"));
    }

    @Override
    protected void init() {
        int x = (width - 220) / 2;
        int y = height / 2 - 62;
        addToggle(x, y, "Название Aura", 0);
        addToggle(x, y + 24, "Пинг", 1);
        addToggle(x, y + 48, "FPS", 2);
        addToggle(x, y + 72, "Время", 3);
        addDrawableChild(ButtonWidget.builder(Text.literal("Готово"), b -> close())
                .dimensions(x, y + 104, 220, 20).build());
    }

    private void addToggle(int x, int y, String name, int option) {
        boolean enabled = value(option);
        addDrawableChild(ButtonWidget.builder(label(name, enabled), b -> {
            setValue(option, !value(option));
            b.setMessage(label(name, value(option)));
            AuraClient.config.save();
        }).dimensions(x, y, 220, 20).build());
    }

    private boolean value(int option) {
        return switch (option) {
            case 0 -> AuraClient.config.topBarName;
            case 1 -> AuraClient.config.topBarPing;
            case 2 -> AuraClient.config.topBarFps;
            default -> AuraClient.config.topBarTime;
        };
    }

    private void setValue(int option, boolean enabled) {
        switch (option) {
            case 0 -> AuraClient.config.topBarName = enabled;
            case 1 -> AuraClient.config.topBarPing = enabled;
            case 2 -> AuraClient.config.topBarFps = enabled;
            default -> AuraClient.config.topBarTime = enabled;
        }
    }

    private static Text label(String name, boolean enabled) {
        return Text.literal(name + ": " + (enabled ? "ВКЛ" : "ВЫКЛ"));
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        renderBackground(context, mouseX, mouseY, delta);
        context.drawCenteredTextWithShadow(textRenderer, title, width / 2, height / 2 - 88, 0xFFFFFFFF);
        super.render(context, mouseX, mouseY, delta);
    }

    @Override
    public boolean shouldPause() {
        return false;
    }
}
