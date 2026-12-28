package dev.aura;

import net.minecraft.client.gui.DrawableHelper;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.LiteralText;

/** Legacy settings screen: only controls backed by working 1.16.5 code are shown. */
public final class LegacyAuraScreen extends Screen {
    public LegacyAuraScreen() {
        super(new LiteralText("Aura Client"));
    }

    @Override
    protected void init() {
        int x = this.width / 2 - 104;
        int y = this.height / 2 - 98;
        this.addButton(toggle("Имя в HUD", () -> AuraClient.config.showName,
                value -> AuraClient.config.showName = value, x, y));
        this.addButton(toggle("Координаты", () -> AuraClient.config.showCoordinates,
                value -> AuraClient.config.showCoordinates = value, x, y + 23));
        this.addButton(toggle("FPS", () -> AuraClient.config.showFps,
                value -> AuraClient.config.showFps = value, x, y + 46));
        this.addButton(toggle("Клавиши", () -> AuraClient.config.showKeys,
                value -> AuraClient.config.showKeys = value, x, y + 69));
        this.addButton(toggle("Карточка цели", () -> AuraClient.config.showTarget,
                value -> AuraClient.config.showTarget = value, x, y + 92));
        this.addButton(toggle("Полная яркость (G)", () -> AuraClient.config.fullBright,
                value -> AuraClient.config.fullBright = value, x, y + 115));
        this.addButton(toggle("Частицы вокруг игрока", () -> AuraClient.config.auraParticles,
                value -> AuraClient.config.auraParticles = value, x, y + 138));
        this.addButton(toggle("Частицы при попадании", () -> AuraClient.config.hitParticles,
                value -> AuraClient.config.hitParticles = value, x, y + 161));
        this.addButton(toggle("Звук при попадании", () -> AuraClient.config.hitSound,
                value -> AuraClient.config.hitSound = value, x, y + 184));
        this.addButton(toggle("Smooth Boot", () -> AuraClient.config.smoothBoot,
                value -> AuraClient.config.smoothBoot = value, x, y + 207));
        this.addButton(toggle("Dynamic Crosshair", () -> AuraClient.config.dynamicCrosshair,
                value -> AuraClient.config.dynamicCrosshair = value, x, y + 230));
        this.addButton(toggle("Aura Mini-map", () -> AuraClient.config.minimap,
                value -> AuraClient.config.minimap = value, x, y + 253));
    }

    private ButtonWidget toggle(String name, java.util.function.BooleanSupplier getter,
                                java.util.function.Consumer<Boolean> setter, int x, int y) {
        return new ButtonWidget(x, y, 208, 20, label(name, getter.getAsBoolean()), button -> {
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
        DrawableHelper.drawCenteredText(matrices, this.textRenderer, "AURA CLIENT · 1.16.5",
                this.width / 2, this.height / 2 - 122, 0xFFE6C7FF);
        super.render(matrices, mouseX, mouseY, delta);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
