package dev.aura;

import net.minecraft.client.Minecraft;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;

import java.awt.FileDialog;
import java.awt.Frame;
import java.awt.image.BufferedImage;
import java.nio.file.Path;
import java.util.List;

/** Local 64x64 skin editor and gallery for Aura Client 26.3. */
public final class SkinStudioScreen extends Screen {
    private static final int[] COLORS = {
            0xFFFFFFFF, 0xFF171521, 0xFF9B6BFF, 0xFFFF72B6,
            0xFF55A9FF, 0xFF5AD69A, 0xFFFFD166, 0xFFFF6464
    };
    private final Screen parent;
    private BufferedImage image;
    private String status = "ЛКМ — рисовать · ПКМ — выбрать цвет";
    private int selectedColor = COLORS[2];
    private int canvasX, canvasY, scale, galleryX, paletteX;

    public SkinStudioScreen(Screen parent) {
        super(Component.literal("Aura Skin Studio"));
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
            addRenderableWidget(Button.builder(Component.literal("■"), button -> selectedColor = color)
                    .bounds(paletteX + i * 38, height - 62, 34, 20).build());
        }

        int actionWidth = 96;
        int gap = 5;
        int start = (width - (5 * actionWidth + 4 * gap)) / 2;
        addRenderableWidget(Button.builder(Component.literal("Открыть PNG"), button -> importSkin())
                .bounds(start, height - 32, actionWidth, 20).build());
        addRenderableWidget(Button.builder(Component.literal("В галерею"), button -> saveGallery())
                .bounds(start + (actionWidth + gap), height - 32, actionWidth, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Сохранить"), button -> saveActive())
                .bounds(start + 2 * (actionWidth + gap), height - 32, actionWidth, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Экспорт"), button -> exportSkin())
                .bounds(start + 3 * (actionWidth + gap), height - 32, actionWidth, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Назад"), button -> onClose())
                .bounds(start + 4 * (actionWidth + gap), height - 32, actionWidth, 20).build());

        List<Path> files = SkinStudioFiles.gallery();
        int buttonWidth = Math.max(100, Math.min(220, width - galleryX - 18));
        for (int i = 0; i < files.size(); i++) {
            Path file = files.get(i);
            String name = file.getFileName().toString();
            if (name.length() > 25) name = name.substring(0, 22) + "...";
            addRenderableWidget(Button.builder(Component.literal(name), pressed -> {
                try {
                    image = SkinStudioFiles.readSkin(file);
                    status = "Загружен скин: " + file.getFileName();
                } catch (Exception error) {
                    status = "Ошибка загрузки: " + error.getMessage();
                }
            }).bounds(galleryX, canvasY + 28 + i * 24, buttonWidth, 20).build());
        }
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
        } catch (Exception error) {
            status = "Не удалось открыть PNG: " + error.getMessage();
        }
    }

    private void saveGallery() {
        try {
            SkinStudioFiles.saveToGallery(image);
            status = "Копия сохранена в config/aura_skins; открой экран снова для обновления списка";
        } catch (Exception error) {
            status = "Ошибка сохранения: " + error.getMessage();
        }
    }

    private void saveActive() {
        try {
            SkinStudioFiles.saveActive(image);
            status = "PNG сохранён как config/aura_skin.png";
        } catch (Exception error) {
            status = "Не удалось сохранить: " + error.getMessage();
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
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double mouseX = event.x();
        double mouseY = event.y();
        if (mouseX >= canvasX && mouseX < canvasX + 64 * scale
                && mouseY >= canvasY && mouseY < canvasY + 64 * scale) {
            paintAt(mouseX, mouseY, event.button());
            return true;
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        graphics.fill(0, 0, width, height, 0xE6090712);
        graphics.centeredText(font, "AURA SKIN STUDIO · 64×64", width / 2, 18, 0xFFE6C7FF);
        graphics.text(font, "ЛКМ — рисовать · ПКМ — пипетка", canvasX, canvasY - 18, 0xFFB9B3D6);
        for (int y = 0; y < 64; y++) {
            for (int x = 0; x < 64; x++) {
                int px = canvasX + x * scale;
                int py = canvasY + y * scale;
                int checker = ((x / 4 + y / 4) & 1) == 0 ? 0xFF77717F : 0xFF514B5A;
                graphics.fill(px, py, px + scale, py + scale, checker);
                graphics.fill(px, py, px + scale, py + scale, image.getRGB(x, y));
            }
        }
        for (int i = 0; i <= 64; i += 4) {
            int p = 0x55302A42;
            graphics.fill(canvasX + i * scale, canvasY, canvasX + i * scale + 1, canvasY + 64 * scale, p);
            graphics.fill(canvasX, canvasY + i * scale, canvasX + 64 * scale, canvasY + i * scale + 1, p);
        }
        graphics.text(font, "ГАЛЕРЕЯ СКИНОВ", galleryX, canvasY, 0xFFE6C7FF);
        graphics.centeredText(font, status, width / 2, height - 78, 0xFFFFFFFF);
        super.extractRenderState(graphics, mouseX, mouseY, delta);
        for (int i = 0; i < COLORS.length; i++) {
            graphics.fill(paletteX + i * 38 + 12, height - 57, paletteX + i * 38 + 22, height - 47, COLORS[i]);
        }
    }

    @Override
    public void onClose() {
        Minecraft.getInstance().gui.setScreen(parent);
    }

}
