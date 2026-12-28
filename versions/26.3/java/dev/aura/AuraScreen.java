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
        int left = this.width / 2 - 220;
        int right = this.width / 2 + 10;
        int y = this.height / 2 - 158;
        this.addRenderableWidget(toggle("Имя", () -> AuraClient.config.showName,
                value -> AuraClient.config.showName = value, left, y));
        this.addRenderableWidget(toggle("Координаты", () -> AuraClient.config.showCoordinates,
                value -> AuraClient.config.showCoordinates = value, left, y + 24));
        this.addRenderableWidget(toggle("FPS", () -> AuraClient.config.showFps,
                value -> AuraClient.config.showFps = value, left, y + 48));
        this.addRenderableWidget(toggle("Аура-частицы", () -> AuraClient.config.auraParticles,
                value -> AuraClient.config.auraParticles = value, left, y + 72));
        this.addRenderableWidget(Button.builder(Component.literal("Вариант частиц: " + styleName(AuraClient.config.particleStyle)), button -> {
            AuraClient.config.particleStyle = (AuraClient.config.particleStyle + 1) % 3;
            AuraClient.config.save();
            button.setMessage(Component.literal("Вариант частиц: " + styleName(AuraClient.config.particleStyle)));
        }).bounds(left, y + 96, 210, 20).build());

        int featureY = y + 128;
        this.addRenderableWidget(toggle("AppleSkin", () -> AuraClient.config.appleSkin,
                value -> AuraClient.config.appleSkin = value, left, featureY));
        this.addRenderableWidget(toggle("Dynamic Lights", () -> AuraClient.config.dynamicLights,
                value -> AuraClient.config.dynamicLights = value, left, featureY + 23));
        this.addRenderableWidget(toggle("Shulker Box Tooltip", () -> AuraClient.config.shulkerTooltip,
                value -> AuraClient.config.shulkerTooltip = value, left, featureY + 46));
        this.addRenderableWidget(toggle("Inventory Profiles Next", () -> AuraClient.config.inventoryProfiles,
                value -> AuraClient.config.inventoryProfiles = value, left, featureY + 69));
        this.addRenderableWidget(toggle("Smooth Chat", () -> AuraClient.config.smoothChat,
                value -> AuraClient.config.smoothChat = value, left, featureY + 92));
        this.addRenderableWidget(toggle("Smooth Scrolling", () -> AuraClient.config.smoothScrolling,
                value -> AuraClient.config.smoothScrolling = value, left, featureY + 115));
        this.addRenderableWidget(toggle("Smooth HUD", () -> AuraClient.config.smoothHud,
                value -> AuraClient.config.smoothHud = value, left, featureY + 138));
        this.addRenderableWidget(toggle("Smooth Swapping", () -> AuraClient.config.smoothSwapping,
                value -> AuraClient.config.smoothSwapping = value, left, featureY + 161));

        this.addRenderableWidget(toggle("Smooth Boot (Reloaded)", () -> AuraClient.config.smoothBoot,
                value -> AuraClient.config.smoothBoot = value, right, featureY));
        this.addRenderableWidget(toggle("Dynamic Crosshair", () -> AuraClient.config.dynamicCrosshair,
                value -> AuraClient.config.dynamicCrosshair = value, right, featureY + 23));
        this.addRenderableWidget(toggle("Aura Minimap", () -> AuraClient.config.minimap,
                value -> AuraClient.config.minimap = value, right, featureY + 46));
        this.addRenderableWidget(toggle("Physics Mod", () -> AuraClient.config.itemPhysics,
                value -> AuraClient.config.itemPhysics = value, right, featureY + 69));
        this.addRenderableWidget(toggle("ETF: Entity Textures", () -> AuraClient.config.entityTextures,
                value -> AuraClient.config.entityTextures = value, right, featureY + 92));
        this.addRenderableWidget(toggle("EMF: Entity Models", () -> AuraClient.config.entityModels,
                value -> AuraClient.config.entityModels = value, right, featureY + 115));
        this.addRenderableWidget(toggle("Punchy! Hand Animations", () -> AuraClient.config.punchyHands,
                value -> AuraClient.config.punchyHands = value, right, featureY + 138));

        this.addRenderableWidget(Button.builder(Component.literal("Закрыть"),
                button -> Minecraft.getInstance().gui.setScreen(null))
                .bounds(this.width / 2 - 105, featureY + 8 * 23 + 4, 210, 20).build());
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
        graphics.fill(this.width / 2 - 232, this.height / 2 - 170,
                this.width / 2 + 232, this.height / 2 + 175, 0xF2101020);
        graphics.centeredText(this.font, "AURA CLIENT · 26.3",
                this.width / 2, this.height / 2 - 158, 0xFFE6C7FF);
        super.extractRenderState(graphics, mouseX, mouseY, delta);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
