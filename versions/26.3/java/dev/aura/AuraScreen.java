package dev.aura;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;

/** Small settings screen using the Minecraft 26.3 render-state extraction API. */
public final class AuraScreen extends Screen {
    public AuraScreen() {
        super(Component.literal("Aura Client"));
    }

    @Override
    protected void init() {
        int x = this.width / 2 - 105;
        int y = this.height / 2 - 44;
        this.addRenderableWidget(toggle("Имя", () -> AuraClient.config.showName,
                value -> AuraClient.config.showName = value, x, y));
        this.addRenderableWidget(toggle("Координаты", () -> AuraClient.config.showCoordinates,
                value -> AuraClient.config.showCoordinates = value, x, y + 26));
        this.addRenderableWidget(toggle("FPS", () -> AuraClient.config.showFps,
                value -> AuraClient.config.showFps = value, x, y + 52));
        this.addRenderableWidget(toggle("Аура-частицы", () -> AuraClient.config.auraParticles,
                value -> AuraClient.config.auraParticles = value, x, y + 78));
        this.addRenderableWidget(Button.builder(Component.literal("Вариант частиц: " + styleName(AuraClient.config.particleStyle)), button -> {
            AuraClient.config.particleStyle = (AuraClient.config.particleStyle + 1) % 3;
            AuraClient.config.save();
            button.setMessage(Component.literal("Вариант частиц: " + styleName(AuraClient.config.particleStyle)));
        }).bounds(x, y + 104, 210, 20).build());
        this.addRenderableWidget(toggle("Smooth Boot", () -> AuraClient.config.smoothBoot,
                value -> AuraClient.config.smoothBoot = value, x, y + 130));
        this.addRenderableWidget(toggle("Dynamic Crosshair", () -> AuraClient.config.dynamicCrosshair,
                value -> AuraClient.config.dynamicCrosshair = value, x, y + 156));
        this.addRenderableWidget(toggle("Aura Mini-map", () -> AuraClient.config.minimap,
                value -> AuraClient.config.minimap = value, x, y + 182));
        this.addRenderableWidget(Button.builder(Component.literal("Закрыть"),
                button -> Minecraft.getInstance().gui.setScreen(null))
                .bounds(x, y + 208, 210, 20).build());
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


    private static String styleName(int style) {
        switch (Math.floorMod(style, 3)) {
            case 1: return "сердца";
            case 2: return "криты";
            default: return "искры";
        }
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        graphics.fill(0, 0, this.width, this.height, 0xC0080712);
        graphics.fill(this.width / 2 - 120, this.height / 2 - 70,
                this.width / 2 + 120, this.height / 2 + 190, 0xF2101020);
        graphics.centeredText(this.font, "AURA CLIENT · 26.3",
                this.width / 2, this.height / 2 - 60, 0xFFE6C7FF);
        super.extractRenderState(graphics, mouseX, mouseY, delta);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
