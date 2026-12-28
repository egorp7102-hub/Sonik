package dev.aura;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawableHelper;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.text.LiteralText;

import java.util.concurrent.CompletableFuture;

/** Resource pack browser for the legacy Minecraft 1.16.5 client. */
public final class AuraPacksScreen extends Screen {
    private final Screen parent;
    private final String minecraftVersion = "1.16.5";
    private String status = "Для 1.16.5 из списка подходят Fresh Animations и Clayful 512x.";
    private int panelX, panelY, panelW, panelH;

    public AuraPacksScreen(Screen parent) {
        super(new LiteralText("Ресурс-паки Aura"));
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

            this.addButton(new ButtonWidget(x, y, nameW, 20, new LiteralText(pack.name),
                    button -> AuraPacks.openPage(pack)));

            final boolean supported = pack.supports(minecraftVersion);
            final String installLabel = !supported ? "Нет версии" : pack.pageOnly ? "Страница" : "Установить";
            ButtonWidget install = new ButtonWidget(x + nameW + 4, y, installW, 20,
                    new LiteralText(installLabel), button -> {
                if (!supported) {
                    status = pack.name + " не заявлен для Minecraft " + minecraftVersion + ".";
                } else if (pack.pageOnly) {
                    AuraPacks.openPage(pack);
                    status = "Открыта официальная страница " + pack.name + ".";
                } else {
                    beginInstall(pack, button);
                }
            });
            if (!supported) install.active = false;
            this.addButton(install);
        }

        int buttonY = panelY + panelH - 34;
        this.addButton(new ButtonWidget(panelX + gap, buttonY, 142, 20,
                new LiteralText("Папка resourcepacks"), button -> AuraPacks.openResourcePackFolder()));
        this.addButton(new ButtonWidget(panelX + panelW - gap - 92, buttonY, 92, 20,
                new LiteralText("Назад"), button -> onClose()));
    }

    private void beginInstall(AuraPacks.Pack pack, ButtonWidget button) {
        button.active = false;
        button.setMessage(new LiteralText("Загрузка..."));
        MinecraftClient minecraft = MinecraftClient.getInstance();
        CompletableFuture.supplyAsync(() -> AuraPacks.install(pack, minecraftVersion))
                .thenAccept(message -> minecraft.execute(() -> {
                    status = message;
                    button.active = true;
                    button.setMessage(new LiteralText("Установить"));
                }));
    }

    @Override
    public void render(MatrixStack matrices, int mouseX, int mouseY, float delta) {
        this.renderBackground(matrices);
        DrawableHelper.fill(matrices, panelX, panelY, panelX + panelW, panelY + panelH, 0xF2101020);
        DrawableHelper.fill(matrices, panelX, panelY, panelX + panelW, panelY + 2, 0xFF9B70FF);
        DrawableHelper.drawCenteredText(matrices, this.textRenderer, "AURA · РЕСУРС-ПАКИ",
                this.width / 2, panelY + 10, 0xFFE6C7FF);
        DrawableHelper.drawCenteredText(matrices, this.textRenderer, "Minecraft " + minecraftVersion
                + "  •  " + AuraPacks.all().size() + " паков", this.width / 2, panelY + 25, 0xFFB9B3D6);
        DrawableHelper.drawCenteredText(matrices, this.textRenderer, status,
                this.width / 2, panelY + panelH - 48, 0xFFE5D8FF);
        super.render(matrices, mouseX, mouseY, delta);
    }

    @Override
    public void onClose() {
        if (client != null) client.openScreen(parent);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
