package dev.aura;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.pack.PackScreen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;

import java.util.concurrent.CompletableFuture;

/** Aura resource-pack catalogue with official-source downloads and links. */
public final class AuraPacksScreen extends Screen {
    private final Screen parent;
    private final String minecraftVersion;
    private String status = "Нажми на название, чтобы открыть страницу автора, или «Установить».";
    private int panelX;
    private int panelY;
    private int panelW;
    private int panelH;

    public AuraPacksScreen(Screen parent, String minecraftVersion) {
        super(Text.literal("Ресурс-паки Aura"));
        this.parent = parent;
        this.minecraftVersion = minecraftVersion;
    }

    @Override
    protected void init() {
        panelW = Math.min(this.width - 16, 900);
        panelH = Math.min(this.height - 16, 330);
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

            addDrawableChild(ButtonWidget.builder(Text.literal(pack.name),
                    button -> AuraPacks.openPage(pack))
                    .dimensions(x, y, nameW, 20).build());

            boolean supported = pack.supports(minecraftVersion);
            String installLabel = !supported ? "Нет версии" : pack.pageOnly ? "Страница" : "Установить";
            ButtonWidget install = ButtonWidget.builder(Text.literal(installLabel),
                    button -> {
                        if (!supported) {
                            status = "Пак " + pack.name + " не заявлен для Minecraft " + minecraftVersion + ".";
                        } else if (pack.pageOnly) {
                            AuraPacks.openPage(pack);
                            status = "Открыта официальная страница " + pack.name + ".";
                        } else {
                            beginInstall(pack, button);
                        }
                    }).dimensions(x + nameW + 4, y, installW, 20).build();
            if (!supported) install.active = false;
            addDrawableChild(install);
        }

        int buttonY = panelY + panelH - 34;
        addDrawableChild(ButtonWidget.builder(Text.literal("Папка resourcepacks"),
                button -> AuraPacks.openResourcePackFolder())
                .dimensions(panelX + gap, buttonY, 142, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("Управление паками"),
                button -> openVanillaPackScreen())
                .dimensions(panelX + gap + 148, buttonY, 142, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("Назад"), button -> close())
                .dimensions(panelX + panelW - gap - 92, buttonY, 92, 20).build());
    }

    private void beginInstall(AuraPacks.Pack pack, ButtonWidget button) {
        button.active = false;
        button.setMessage(Text.literal("Загрузка..."));
        MinecraftClient minecraft = MinecraftClient.getInstance();
        CompletableFuture.supplyAsync(() -> AuraPacks.install(pack, minecraftVersion))
                .thenAccept(message -> minecraft.execute(() -> {
                    status = message;
                    button.active = true;
                    button.setMessage(Text.literal("Установить"));
                }));
    }

    private void openVanillaPackScreen() {
        MinecraftClient minecraft = MinecraftClient.getInstance();
        minecraft.setScreen(new PackScreen(minecraft.getResourcePackManager(), manager -> {
            minecraft.options.refreshResourcePacks(manager);
            minecraft.setScreen(this);
        }, minecraft.getResourcePackDir(), Text.translatable("resourcePack.title")));
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        context.fill(0, 0, this.width, this.height, 0xD0080712);
        context.fill(panelX, panelY, panelX + panelW, panelY + panelH, 0xF2101020);
        context.fill(panelX, panelY, panelX + panelW, panelY + 2, 0xFF9B70FF);
        context.drawCenteredTextWithShadow(this.textRenderer, "AURA · РЕСУРС-ПАКИ",
                this.width / 2, panelY + 10, 0xFFE6C7FF);
        context.drawCenteredTextWithShadow(this.textRenderer, "Minecraft " + minecraftVersion
                        + "  •  " + AuraPacks.all().size() + " паков",
                this.width / 2, panelY + 25, 0xFFB9B3D6);
        context.drawCenteredTextWithShadow(this.textRenderer, status,
                this.width / 2, panelY + panelH - 48, 0xFFE5D8FF);
        super.render(context, mouseX, mouseY, delta);
    }

    @Override
    public void close() {
        if (client != null) client.setScreen(parent);
    }

    @Override
    public boolean shouldPause() {
        return false;
    }
}
