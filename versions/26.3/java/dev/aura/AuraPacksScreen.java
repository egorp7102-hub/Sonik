package dev.aura;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;

import java.util.concurrent.CompletableFuture;

/** Resource pack browser/installer for Minecraft 26.3. */
public final class AuraPacksScreen extends Screen {
    private final Screen parent;
    private final String minecraftVersion = "26.3";
    private String status = "Нажми на название для страницы автора или установи совместимый пак.";
    private int panelX, panelY, panelW, panelH;

    public AuraPacksScreen(Screen parent) {
        super(Component.literal("Ресурс-паки Aura"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        panelW = Math.min(this.width - 16, 900);
        panelH = Math.min(this.height - 16, 350);
        panelX = (this.width - panelW) / 2;
        panelY = (this.height - panelH) / 2;

        int gap = 12;
        int columnW = (panelW - 3 * gap) / 2;
        int rowTop = panelY + 48;
        int rowH = 23;
        for (int i = 0; i < AuraPacks.all().size(); i++) {
            final AuraPacks.Pack pack = AuraPacks.all().get(i);
            int column = i / 7;
            int row = i % 7;
            int x = panelX + gap + column * (columnW + gap);
            int y = rowTop + row * rowH;
            int installW = 82;
            int nameW = columnW - installW - 4;

            this.addRenderableWidget(Button.builder(Component.literal(pack.name),
                    button -> AuraPacks.openPage(pack))
                    .bounds(x, y, nameW, 20).build());

            boolean supported = pack.supports(minecraftVersion);
            String installLabel = !supported ? "Нет версии" : pack.pageOnly ? "Страница" : "Установить";
            Button install = Button.builder(Component.literal(installLabel), button -> {
                if (!supported) {
                    status = pack.name + " не заявлен для Minecraft " + minecraftVersion + ".";
                } else if (pack.pageOnly) {
                    AuraPacks.openPage(pack);
                    status = "Открыта официальная страница " + pack.name + ".";
                } else {
                    beginInstall(pack, button);
                }
            }).bounds(x + nameW + 4, y, installW, 20).build();
            if (!supported) install.active = false;
            this.addRenderableWidget(install);
        }

        int buttonY = panelY + panelH - 34;
        this.addRenderableWidget(Button.builder(Component.literal("Папка resourcepacks"),
                button -> AuraPacks.openResourcePackFolder())
                .bounds(panelX + gap, buttonY, 142, 20).build());
        this.addRenderableWidget(Button.builder(Component.literal("Назад"),
                button -> Minecraft.getInstance().gui.setScreen(parent))
                .bounds(panelX + panelW - gap - 92, buttonY, 92, 20).build());
    }

    private void beginInstall(AuraPacks.Pack pack, Button button) {
        button.active = false;
        button.setMessage(Component.literal("Загрузка..."));
        Minecraft minecraft = Minecraft.getInstance();
        CompletableFuture.supplyAsync(() -> AuraPacks.install(pack, minecraftVersion))
                .thenAccept(message -> minecraft.execute(() -> {
                    status = message;
                    button.active = true;
                    button.setMessage(Component.literal("Установить"));
                }));
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        graphics.fill(0, 0, this.width, this.height, 0xD0080712);
        graphics.fill(panelX, panelY, panelX + panelW, panelY + panelH, 0xF2101020);
        graphics.fill(panelX, panelY, panelX + panelW, panelY + 2, 0xFF9B70FF);
        graphics.centeredText(this.font, "AURA · РЕСУРС-ПАКИ", this.width / 2, panelY + 10, 0xFFE6C7FF);
        graphics.centeredText(this.font, "Minecraft " + minecraftVersion + "  •  "
                + AuraPacks.all().size() + " паков", this.width / 2, panelY + 25, 0xFFB9B3D6);
        graphics.centeredText(this.font, status, this.width / 2, panelY + panelH - 48, 0xFFE5D8FF);
        super.extractRenderState(graphics, mouseX, mouseY, delta);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
