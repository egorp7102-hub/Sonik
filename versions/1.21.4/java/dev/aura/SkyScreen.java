package dev.aura;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;

/** Только атмосферные эффекты, реально реализованные для Minecraft 1.21.4. */
public final class SkyScreen extends Screen {
    public SkyScreen() {
        super(Text.literal("Атмосфера"));
    }

    @Override
    protected void init() {
        int x = width / 2 - 110;
        int y = height / 2 - 12;
        addDrawableChild(ButtonWidget.builder(label(AuraClient.config.skyEffect), button -> {
            AuraClient.config.skyEffect = (AuraClient.config.skyEffect + 1) % Skies.NAMES.length;
            AuraClient.config.save();
            button.setMessage(label(AuraClient.config.skyEffect));
        }).dimensions(x, y, 220, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("Готово"), b -> close())
                .dimensions(x, y + 32, 220, 20).build());
    }

    private static Text label(int value) {
        return Text.literal("Атмосфера: " + Skies.NAMES[Math.floorMod(value, Skies.NAMES.length)]);
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        super.render(context, mouseX, mouseY, delta);
        context.drawCenteredTextWithShadow(textRenderer, "Локальные частицы атмосферы", width / 2, height / 2 - 42, 0xFFB48CFF);
    }

    @Override
    public boolean shouldPause() {
        return false;
    }
}
