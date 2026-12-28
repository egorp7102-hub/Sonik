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

        // Base Aura controls.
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

        // Additional mods and built-in Aura equivalents for 26.3.
        int featureY = y + 128;
        String[] leftNames = {
                "AppleSkin", "Dynamic Lights", "Shulker Box Tooltip", "Inventory Profiles Next",
                "Smooth Chat", "Smooth Scrolling", "Smooth HUD", "Smooth Swapping"
        };
        java.util.function.BooleanSupplier[] leftGetters = {
                () -> AuraClient.config.appleSkin, () -> AuraClient.config.dynamicLights,
                () -> AuraClient.config.shulkerTooltip, () -> AuraClient.config.inventoryProfiles,
                () -> AuraClient.config.smoothChat, () -> AuraClient.config.smoothScrolling,
                () -> AuraClient.config.smoothHud, () -> AuraClient.config.smoothSwapping
        };
        java.util.function.Consumer<Boolean>[] leftSetters = new java.util.function.Consumer[] {
                value -> AuraClient.config.appleSkin = value,
                value -> AuraClient.config.dynamicLights = value,
                value -> AuraClient.config.shulkerTooltip = value,
                value -> AuraClient.config.inventoryProfiles = value,
                value -> AuraClient.config.smoothChat = value,
                value -> AuraClient.config.smoothScrolling = value,
                value -> AuraClient.config.smoothHud = value,
                value -> AuraClient.config.smoothSwapping = value
        };
        for (int i = 0; i < leftNames.length; i++) {
            this.addRenderableWidget(toggle(leftNames[i], leftGetters[i], leftSetters[i], left, featureY + i * 23));
        }

        String[] rightNames = {
                "Smooth Boot (Reloaded)", "Dynamic Crosshair", "Aura Minimap", "Physics Mod",
                "ETF: Entity Textures", "EMF: Entity Models", "Punchy! Hand Animations"
        };
        java.util.function.BooleanSupplier[] rightGetters = {
                () -> AuraClient.config.smoothBoot, () -> AuraClient.config.dynamicCrosshair,
                () -> AuraClient.config.minimap, () -> AuraClient.config.itemPhysics,
                () -> AuraClient.config.entityTextures, () -> AuraClient.config.entityModels,
                () -> AuraClient.config.punchyHands
        };
        java.util.function.Consumer<Boolean>[] rightSetters = new java.util.function.Consumer[] {
                value -> AuraClient.config.smoothBoot = value,
                value -> AuraClient.config.dynamicCrosshair = value,
                value -> AuraClient.config.minimap = value,
                value -> AuraClient.config.itemPhysics = value,
                value -> AuraClient.config.entityTextures = value,
                value -> AuraClient.config.entityModels = value,
                value -> AuraClient.config.punchyHands = value
        };
        for (int i = 0; i < rightNames.length; i++) {
            this.addRenderableWidget(toggle(rightNames[i], rightGetters[i], rightSetters[i], right, featureY + i * 23));
        }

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
