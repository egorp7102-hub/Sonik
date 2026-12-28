package dev.aura;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;

/** Settings screen implemented against the Mojang-mapped 26.3 GUI API. */
public final class AuraScreen extends Screen {
    public AuraScreen() {
        super(Component.literal("Aura Client"));
    }

    @Override
    protected void init() {
        int x = this.width / 2 - 105;
        int y = this.height / 2 - 54;
        this.addRenderableWidget(toggle("Имя", () -> AuraClient.config.showName,
                value -> AuraClient.config.showName = value, x, y));
        this.addRenderableWidget(toggle("Координаты", () -> AuraClient.config.showCoordinates,
                value -> AuraClient.config.showCoordinates = value, x, y + 26));
        this.addRenderableWidget(toggle("FPS", () -> AuraClient.config.showFps,
                value -> AuraClient.config.showFps = value, x, y + 52));
        this.addRenderableWidget(toggle("Клавиши", () -> AuraClient.config.showKeys,
                value -> AuraClient.config.showKeys = value, x, y + 78));
    }

    private Button toggle(String name, java.util.function.BooleanSupplier getter,
                          java.util.function.Consumer<Boolean> setter, int x, int y) {
        return Button.builder(label(name, getter.getAsBoolean()), button -> {
            boolean next = !getter.getAsBoolean();
            setter.accept(next);
            AuraClient.config.save();
            button.setMessage(label(name, next));
        }).bounds(x, y, 210, 20).build();
    }

    private Component label(String name, boolean enabled) {
        return Component.literal(name + ": " + (enabled ? "ВКЛ" : "ВЫКЛ"));
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        graphics.fill(0, 0, this.width, this.height, 0xC0080712);
        graphics.fill(this.width / 2 - 120, this.height / 2 - 82,
                this.width / 2 + 120, this.height / 2 + 118, 0xF2101020);
        graphics.drawCenteredString(this.font, "AURA CLIENT · 26.3",
                this.width / 2, this.height / 2 - 72, 0xFFE6C7FF);
        super.render(graphics, mouseX, mouseY, delta);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
