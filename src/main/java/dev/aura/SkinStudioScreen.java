package dev.aura;

import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;

import java.awt.FileDialog;
import java.awt.Frame;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** Local 64x64 skin editor and gallery. It never downloads or installs third-party content. */
public final class SkinStudioScreen extends Screen {
    private static final int[] COLORS = {
            0xFFFFFFFF, 0xFF171521, 0xFF9B6BFF, 0xFFFF72B6,
            0xFF55A9FF, 0xFF5AD69A, 0xFFFFD166, 0xFFFF6464
    };
    private final Screen parent;
    private final List<ButtonWidget> galleryButtons = new ArrayList<>();
    private BufferedImage image;
    private String status = "Нажми на пиксель, чтобы рисовать; правая кнопка — взять цвет";
    private int selectedColor = COLORS[2];
    private int canvasX, canvasY, scale, galleryX, paletteX;

    public SkinStudioScreen(Screen parent) {
        super(Text.literal("Aura Skin Studio"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        image = SkinStudioFiles.loadActive();
        scale = Math.max(2, Math.min(5, (height - 150) / 64));
        int canvasSize = 64 * scale;
        canvasX = Math.max(18, width / 2 - 300);
        canvasY = Math.max(52, (height - canvasSize) / 2 - 12);
        galleryX = canvasX + canvasSize + 22;

        int paletteWidth = 8 * 34 + 7 * 4;
        paletteX = (width - paletteWidth) / 2;
        for (int i = 0; i < COLORS.length; i++) {
            final int color = COLORS[i];
            addDrawableChild(ButtonWidget.builder(Text.literal("■"), button -> selectedColor = color)
                    .dimensions(paletteX + i * 38, height - 62, 34, 20).build());
        }

        int actionWidth = 96;
        int gap = 5;
        int start = (width - (5 * actionWidth + 4 * gap)) / 2;
        addDrawableChild(ButtonWidget.builder(Text.literal("Открыть PNG"), button -> importSkin())
                .dimensions(start, height - 32, actionWidth, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("В галерею"), button -> saveGallery())
                .dimensions(start + (actionWidth + gap), height - 32, actionWidth, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("Применить"), button -> applySkin())
                .dimensions(start + 2 * (actionWidth + gap), height - 32, actionWidth, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("Экспорт"), button -> exportSkin())
                .dimensions(start + 3 * (actionWidth + gap), height - 32, actionWidth, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("Назад"), button -> close())
                .dimensions(start + 4 * (actionWidth + gap), height - 32, actionWidth, 20).build());
        refreshGallery();
    }

    private Path choosePng(boolean save) {
        Frame owner = new Frame();
        try {
            FileDialog dialog = new FileDialog(owner, save ? "Экспорт скина PNG" : "Открыть скин PNG",
                    save ? FileDialog.SAVE : FileDialog.LOAD);
            dialog.setFilenameFilter((directory, name) -> name.toLowerCase(java.util.Locale.ROOT).endsWith(".png"));
            if (save) dialog.setFile("aura-skin.png");
            dialog.setVisible(true);
            if (dialog.getFile() == null || dialog.getDirectory() == null) return null;
            String name = dialog.getFile();
            if (save && !name.toLowerCase(java.util.Locale.ROOT).endsWith(".png")) name += ".png";
            return Path.of(dialog.getDirectory(), name);
        } finally {
            owner.dispose();
        }
    }

    private void importSkin() {
        try {
            Path file = choosePng(false);
            if (file == null) return;
            image = SkinStudioFiles.readSkin(file);
            SkinStudioFiles.saveToGallery(image);
            status = "Скин импортирован и добавлен в галерею";
            refreshGallery();
        } catch (Exception error) {
            status = "Не удалось открыть PNG: " + error.getMessage();
        }
    }

    private void saveGallery() {
        try {
            SkinStudioFiles.saveToGallery(image);
            status = "Копия сохранена в config/aura_skins";
            refreshGallery();
        } catch (IOException error) {
            status = "Ошибка сохранения: " + error.getMessage();
        }
    }

    private void applySkin() {
        try {
            SkinStudioFiles.saveActive(image);
            AuraClient.config.skin = true;
            AuraClient.config.save();
            Skin.reload();
            status = "Скин применён к твоему персонажу";
        } catch (Exception error) {
            status = "Не удалось применить скин: " + error.getMessage();
        }
    }

    private void exportSkin() {
        try {
            Path file = choosePng(true);
            if (file == null) return;
            javax.imageio.ImageIO.write(image, "PNG", file.toFile());
            status = "PNG экспортирован";
        } catch (Exception error) {
            status = "Ошибка экспорта: " + error.getMessage();
        }
    }

    private void refreshGallery() {
        for (ButtonWidget button : galleryButtons) remove(button);
        galleryButtons.clear();
        List<Path> files = SkinStudioFiles.gallery();
        int buttonWidth = Math.max(100, Math.min(220, width - galleryX - 18));
        for (int i = 0; i < files.size(); i++) {
            Path file = files.get(i);
            String name = file.getFileName().toString();
            if (name.length() > 25) name = name.substring(0, 22) + "...";
            ButtonWidget button = ButtonWidget.builder(Text.literal(name), pressed -> {
                try {
                    image = SkinStudioFiles.readSkin(file);
                    status = "Загружен скин: " + file.getFileName();
                } catch (IOException error) {
                    status = "Не удалось загрузить скин: " + error.getMessage();
                }
            }).dimensions(galleryX, canvasY + 28 + i * 24, buttonWidth, 20).build();
            galleryButtons.add(button);
            addDrawableChild(button);
        }
    }

    private void paintAt(double mouseX, double mouseY, int button) {
        int x = (int) ((mouseX - canvasX) / scale);
        int y = (int) ((mouseY - canvasY) / scale);
        if (x < 0 || y < 0 || x >= 64 || y >= 64) return;
        if (button == 1) {
            selectedColor = image.getRGB(x, y);
            status = "Цвет выбран пипеткой";
        } else if (button == 0) {
            image.setRGB(x, y, selectedColor);
            status = "Изменения пока не сохранены";
        }
    }

    @Override
    public boolean mouseClicked(Click click, boolean doubled) {
        double mx = click.x();
        double my = click.y();
        if (mx >= canvasX && mx < canvasX + 64 * scale
                && my >= canvasY && my < canvasY + 64 * scale) {
            paintAt(mx, my, click.button());
            return true;
        }
        return super.mouseClicked(click, doubled);
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        context.fill(0, 0, width, height, 0xE6090712);
        context.drawCenteredTextWithShadow(textRenderer, "AURA SKIN STUDIO · 64×64",
                width / 2, 18, 0xFFE6C7FF);
        context.drawTextWithShadow(textRenderer, "ЛКМ — рисовать · ПКМ — пипетка",
                canvasX, canvasY - 18, 0xFFB9B3D6);
        for (int y = 0; y < 64; y++) {
            for (int x = 0; x < 64; x++) {
                int px = canvasX + x * scale;
                int py = canvasY + y * scale;
                int checker = ((x / 4 + y / 4) & 1) == 0 ? 0xFF77717F : 0xFF514B5A;
                context.fill(px, py, px + scale, py + scale, checker);
                context.fill(px, py, px + scale, py + scale, image.getRGB(x, y));
            }
        }
        for (int i = 0; i <= 64; i += 4) {
            int p = 0x55302A42;
            context.fill(canvasX + i * scale, canvasY, canvasX + i * scale + 1, canvasY + 64 * scale, p);
            context.fill(canvasX, canvasY + i * scale, canvasX + 64 * scale, canvasY + i * scale + 1, p);
        }
        context.drawTextWithShadow(textRenderer, "ГАЛЕРЕЯ СКИНОВ", galleryX, canvasY, 0xFFE6C7FF);
        if (SkinStudioFiles.gallery().isEmpty()) {
            context.drawTextWithShadow(textRenderer, "Пока пусто — импортируй PNG",
                    galleryX, canvasY + 30, 0xFF9A96BE);
        }
        context.drawCenteredTextWithShadow(textRenderer, status, width / 2, height - 78, 0xFFFFFFFF);
        super.render(context, mouseX, mouseY, delta);
        for (int i = 0; i < COLORS.length; i++) {
            context.fill(paletteX + i * 38 + 12, height - 57, paletteX + i * 38 + 22, height - 47, COLORS[i]);
        }
    }

    @Override
    public void close() {
        client.setScreen(parent);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
