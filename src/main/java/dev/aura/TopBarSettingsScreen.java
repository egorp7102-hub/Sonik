package dev.aura;

import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;

/** Быстрые настройки верхней плашки Aura, открываются правым кликом по ней. */
public final class TopBarSettingsScreen extends Screen {
    public TopBarSettingsScreen() {
        super(Text.literal("Настройки верхней плашки Aura"));
    }

    @Override
    protected void init() {
        int x = (width - 220) / 2;
        int y = height / 2 - 62;
        addDrawableChild(ButtonWidget.builder(label("Название Aura", AuraClient.config.topBarName), b -> {
            AuraClient.config.topBarName = !AuraClient.config.topBarName;
            b.setMessage(label("Название Aura", AuraClient.config.topBarName));
            AuraClient.config.save();
        }).dimensions(x, y, 220, 20).build());
        addDrawableChild(ButtonWidget.builder(label("Пинг", AuraClient.config.topBarPing), b -> {
            AuraClient.config.topBarPing = !AuraClient.config.topBarPing;
            b.setMessage(label("Пинг", AuraClient.config.topBarPing));
            AuraClient.config.save();
        }).dimensions(x, y + 24, 220, 20).build());
        addDrawableChild(ButtonWidget.builder(label("FPS", AuraClient.config.topBarFps), b -> {
            AuraClient.config.topBarFps = !AuraClient.config.topBarFps;
            b.setMessage(label("FPS", AuraClient.config.topBarFps));
            AuraClient.config.save();
        }).dimensions(x, y + 48, 220, 20).build());
        addDrawableChild(ButtonWidget.builder(label("Время", AuraClient.config.topBarTime), b -> {
            AuraClient.config.topBarTime = !AuraClient.config.topBarTime;
            b.setMessage(label("Время", AuraClient.config.topBarTime));
            AuraClient.config.save();
        }).dimensions(x, y + 72, 220, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("Готово"), b -> close())
                .dimensions(x, y + 104, 220, 20).build());
    }

    private static Text label(String name, boolean enabled) {
        return Text.literal(name + ": " + (enabled ? "ВКЛ" : "ВЫКЛ"));
    }

    @Override
    public void render(net.minecraft.client.gui.DrawContext context, int mouseX, int mouseY, float delta) {
        renderBackground(context, mouseX, mouseY, delta);
        context.drawCenteredTextWithShadow(textRenderer, title, width / 2, height / 2 - 88, 0xFFFFFFFF);
        super.render(context, mouseX, mouseY, delta);
    }
}
