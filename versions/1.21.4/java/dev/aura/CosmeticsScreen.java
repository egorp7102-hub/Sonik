package dev.aura;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;

/** Косметические эффекты, реально поддерживаемые портом 1.21.4. */
public final class CosmeticsScreen extends Screen {
    private final Screen parent;

    public CosmeticsScreen(Screen parent) {
        super(Text.literal("Косметика"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        Config c = AuraClient.config;
        int x = width / 2 - 110;
        int y = height / 2 - 34;
        addDrawableChild(ButtonWidget.builder(particleLabel(c.cosmetic), button -> {
            c.cosmetic = (c.cosmetic + 1) % AuraScreen.PARTICLES.length;
            AuraClient.config.save();
            button.setMessage(particleLabel(c.cosmetic));
        }).dimensions(x, y, 220, 20).build());
        addDrawableChild(ButtonWidget.builder(petLabel(c.petType), button -> {
            c.petType = (c.petType + 1) % Pets.NAMES.length;
            AuraClient.config.save();
            button.setMessage(petLabel(c.petType));
        }).dimensions(x, y + 26, 220, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("Редактор скина"),
                button -> client.setScreen(new SkinStudioScreen(this)))
                .dimensions(x, y + 58, 220, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("Редактор текстур"),
                button -> client.setScreen(new TextureStudioScreen(this)))
                .dimensions(x, y + 84, 220, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("Готово"), button -> close())
                .dimensions(x, y + 110, 220, 20).build());
    }

    private static Text particleLabel(int value) {
        return Text.literal("Эффект вокруг игрока: " +
                AuraScreen.PARTICLES[Math.floorMod(value, AuraScreen.PARTICLES.length)]);
    }

    private static Text petLabel(int value) {
        return Text.literal("Компаньон-частицы: " +
                Pets.NAMES[Math.floorMod(value, Pets.NAMES.length)]);
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        super.render(context, mouseX, mouseY, delta);
        context.drawCenteredTextWithShadow(textRenderer, "Косметические эффекты", width / 2, height / 2 - 66, 0xFFB48CFF);
        context.drawCenteredTextWithShadow(textRenderer, "Только локальные визуальные частицы", width / 2, height / 2 + 74, 0xFFB9B3D6);
    }

    @Override
    public void close() {
        client.setScreen(parent);
    }
}
