package dev.aura;

import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.LiteralText;

/** Отдельный экран для старого API Minecraft 1.16.5. */
public final class LegacyAuraScreen extends Screen {
    public LegacyAuraScreen() {
        super(new LiteralText("Aura Client"));
    }

    @Override
    protected void init() {
        int center = this.width / 2;
        int y = this.height / 2 - 44;
        this.addButton(toggle("Ник", () -> AuraClient.config.showName,
                value -> AuraClient.config.showName = value, center - 100, y));
        this.addButton(toggle("Координаты", () -> AuraClient.config.showCoordinates,
                value -> AuraClient.config.showCoordinates = value, center - 100, y + 24));
        this.addButton(toggle("FPS", () -> AuraClient.config.showFps,
                value -> AuraClient.config.showFps = value, center - 100, y + 48));
        this.addButton(toggle("Клавиши", () -> AuraClient.config.showKeys,
                value -> AuraClient.config.showKeys = value, center - 100, y + 72));
    }

    private ButtonWidget toggle(String name, java.util.function.BooleanSupplier getter,
                                java.util.function.Consumer<Boolean> setter, int x, int y) {
        return new ButtonWidget(x, y, 200, 20, label(name, getter.getAsBoolean()), button -> {
            boolean next = !getter.getAsBoolean();
            setter.accept(next);
            AuraClient.config.save();
            button.setMessage(label(name, next));
        });
    }

    private LiteralText label(String name, boolean enabled) {
        return new LiteralText(name + ": " + (enabled ? "ВКЛ" : "ВЫКЛ"));
    }

    @Override
    public void render(net.minecraft.client.util.math.MatrixStack matrices, int mouseX, int mouseY, float delta) {
        this.renderBackground(matrices);
        this.drawCenteredString(matrices, this.textRenderer, "Aura Client · 1.16.5", this.width / 2,
                this.height / 2 - 72, 0xFFE6C7FF);
        super.render(matrices, mouseX, mouseY, delta);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
