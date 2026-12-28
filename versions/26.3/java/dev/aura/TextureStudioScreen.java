package dev.aura;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;

import java.awt.FileDialog;
import java.awt.Frame;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

/** Pixel editor and local gallery for general cosmetic PNG textures. */
public final class TextureStudioScreen extends Screen {
    private static final int[] COLORS = {
            0xFFFFFFFF, 0xFF171521, 0xFF9B6BFF, 0xFFFF72B6,
            0xFF55A9FF, 0xFF5AD69A, 0xFFFFD166, 0xFFFF6464
    };
    private final Screen parent;
    private final List<Button> galleryButtons = new ArrayList<>();
    private final Deque<BufferedImage> undo = new ArrayDeque<>();
    private final Deque<BufferedImage> redo = new ArrayDeque<>();
    private BufferedImage image;
    private String status = "PNG до 512×512 · ЛКМ — рисовать · ПКМ — взять цвет";
    private int selectedColor = COLORS[2];
    private int canvasX, canvasY, canvasW, canvasH, galleryX, paletteX;

    public TextureStudioScreen(Screen parent) {
        super(Component.literal("Aura Texture Studio"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        image = image == null ? TextureStudioFiles.blank() : image;
        int maxCanvas = Math.max(150, Math.min(330, Math.min(width / 2 - 42, height - 148)));
        double aspect = image.getWidth() / (double) image.getHeight();
        if (aspect >= 1.0) {
            canvasW = maxCanvas;
            canvasH = Math.max(1, (int) Math.round(maxCanvas / aspect));
        } else {
            canvasH = maxCanvas;
            canvasW = Math.max(1, (int) Math.round(maxCanvas * aspect));
        }
        canvasX = 24;
        canvasY = 58 + (maxCanvas - canvasH) / 2;
        galleryX = canvasX + maxCanvas + 28;

        int paletteWidth = COLORS.length * 34 + (COLORS.length - 1) * 4;
        paletteX = (width - paletteWidth) / 2;
        for (int i = 0; i < COLORS.length; i++) {
            final int color = COLORS[i];
            addRenderableWidget(Button.builder(Component.literal("■"), button -> selectedColor = color)
                    .bounds(paletteX + i * 38, height - 60, 34, 20).build());
        }

        int actionWidth = Math.max(64, Math.min(88, (width - 28 - 5 * 4) / 6));
        int gap = 4;
        int start = (width - (6 * actionWidth + 5 * gap)) / 2;
        addDrawableChild(ButtonWidget.builder(Text.literal("Открыть PNG"), button -> importTexture())
                .dimensions(start, height - 29, actionWidth, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("Отмена"), button -> undo())
                .dimensions(start + actionWidth + gap, height - 29, actionWidth, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("Повтор"), button -> redo())
                .dimensions(start + 2 * (actionWidth + gap), height - 29, actionWidth, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("В галерею"), button -> saveGallery())
                .dimensions(start + 3 * (actionWidth + gap), height - 29, actionWidth, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("Экспорт"), button -> exportTexture())
                .dimensions(start + 4 * (actionWidth + gap), height - 29, actionWidth, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("Назад"), button -> close())
                .dimensions(start + 5 * (actionWidth + gap), height - 29, actionWidth, 20).build());
        refreshGallery();
    }

    private Path choosePng(boolean save) {
        Frame owner = new Frame();
        try {
            FileDialog dialog = new FileDialog(owner, save ? "Экспорт текстуры PNG" : "Открыть текстуру PNG",
                    save ? FileDialog.SAVE : FileDialog.LOAD);
            dialog.setFilenameFilter((directory, name) -> name.toLowerCase(java.util.Locale.ROOT).endsWith(".png"));
            if (save) dialog.setFile("aura-texture.png");
            dialog.setVisible(true);
            if (dialog.getFile() == null || dialog.getDirectory() == null) return null;
            String name = dialog.getFile();
            if (save && !name.toLowerCase(java.util.Locale.ROOT).endsWith(".png")) name += ".png";
            return Path.of(dialog.getDirectory(), name);
        } finally {
            owner.dispose();
        }
    }

    private void rememberUndo() {
        undo.push(TextureStudioFiles.copy(image));
        while (undo.size() > 20) undo.removeLast();
        redo.clear();
    }

    private void undo() {
        if (undo.isEmpty()) {
            status = "Нет изменений для отмены";
            return;
        }
        redo.push(TextureStudioFiles.copy(image));
        image = undo.pop();
        status = "Последнее действие отменено";
        recalcCanvas();
    }

    private void redo() {
        if (redo.isEmpty()) {
            status = "Нет действий для повтора";
            return;
        }
        undo.push(TextureStudioFiles.copy(image));
        image = redo.pop();
        status = "Изменение восстановлено";
        recalcCanvas();
    }

    private void recalcCanvas() {
        int maxCanvas = Math.max(150, Math.min(330, Math.min(width / 2 - 42, height - 148)));
        double aspect = image.getWidth() / (double) image.getHeight();
        if (aspect >= 1.0) {
            canvasW = maxCanvas;
            canvasH = Math.max(1, (int) Math.round(maxCanvas / aspect));
        } else {
            canvasH = maxCanvas;
            canvasW = Math.max(1, (int) Math.round(maxCanvas * aspect));
        }
        canvasY = 58 + (maxCanvas - canvasH) / 2;
    }

    private void importTexture() {
        try {
            Path file = choosePng(false);
            if (file == null) return;
            BufferedImage imported = TextureStudioFiles.read(file);
            image = imported;
            undo.clear();
            redo.clear();
            TextureStudioFiles.saveToGallery(image);
            status = "Импортировано: " + image.getWidth() + "×" + image.getHeight();
            recalcCanvas();
            refreshGallery();
        } catch (Exception error) {
            status = "Не удалось открыть PNG: " + error.getMessage();
        }
    }

    private void saveGallery() {
        try {
            Path saved = TextureStudioFiles.saveToGallery(image);
            status = "Сохранено в config/aura_textures: " + saved.getFileName();
            refreshGallery();
        } catch (IOException error) {
            status = "Ошибка сохранения: " + error.getMessage();
        }
    }

    private void exportTexture() {
        try {
            Path file = choosePng(true);
            if (file == null) return;
            if (!javax.imageio.ImageIO.write(image, "PNG", file.toFile())) {
                throw new IOException("Не удалось создать PNG");
            }
            status = "PNG экспортирован";
        } catch (Exception error) {
            status = "Ошибка экспорта: " + error.getMessage();
        }
    }

    private void refreshGallery() {
        for (Button button : galleryButtons) remove(button);
        galleryButtons.clear();
        List<Path> files = TextureStudioFiles.gallery();
        int buttonWidth = Math.max(90, Math.min(210, width - galleryX - 14));
        for (int i = 0; i < files.size(); i++) {
            Path file = files.get(i);
            String name = file.getFileName().toString();
            if (name.length() > 24) name = name.substring(0, 21) + "...";
            ButtonWidget button = ButtonWidget.builder(Text.literal(name), pressed -> {
                try {
                    image = TextureStudioFiles.read(file);
                    undo.clear();
                    redo.clear();
                    status = "Открыта текстура " + image.getWidth() + "×" + image.getHeight();
                    recalcCanvas();
                } catch (IOException error) {
                    status = "Не удалось открыть текстуру: " + error.getMessage();
                }
            }).dimensions(galleryX, 84 + i * 23, buttonWidth, 20).build();
            galleryButtons.add(button);
            addDrawableChild(button);
        }
    }

    private void paintAt(double mouseX, double mouseY, int button) {
        if (canvasW <= 0 || canvasH <= 0) return;
        int x = (int) ((mouseX - canvasX) * image.getWidth() / canvasW);
        int y = (int) ((mouseY - canvasY) * image.getHeight() / canvasH);
        if (x < 0 || y < 0 || x >= image.getWidth() || y >= image.getHeight()) return;
        if (button == 1) {
            selectedColor = image.getRGB(x, y);
            status = "Цвет выбран пипеткой";
        } else if (button == 0) {
            rememberUndo();
            image.setRGB(x, y, selectedColor);
            status = "Изменения ещё не сохранены";
        }
    }

    @Override
    public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent click, boolean doubled) {
        double mx = click.x();
        double my = click.y();
        if (mx >= canvasX && mx < canvasX + canvasW && my >= canvasY && my < canvasY + canvasH) {
            paintAt(mx, my, click.button());
            return true;
        }
        return super.mouseClicked(click, doubled);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor context, int mouseX, int mouseY, float delta) {
        context.fill(0, 0, width, height, 0xE6090712);
        context.centeredText(font, "AURA TEXTURE STUDIO · PNG 512×512",
                width / 2, 18, 0xFFE6C7FF);
        context.drawTextWithShadow(textRenderer, "ЛКМ — рисовать · ПКМ — пипетка", canvasX, canvasY - 18, 0xFFB9B3D6);
        int cellsX = Math.max(1, Math.min(128, image.getWidth()));
        int cellsY = Math.max(1, Math.min(128, image.getHeight()));
        for (int y = 0; y < cellsY; y++) {
            for (int x = 0; x < cellsX; x++) {
                int sx = Math.min(image.getWidth() - 1, x * image.getWidth() / cellsX);
                int sy = Math.min(image.getHeight() - 1, y * image.getHeight() / cellsY);
                int left = canvasX + (int) Math.floor(x * canvasW / (double) cellsX);
                int top = canvasY + (int) Math.floor(y * canvasH / (double) cellsY);
                int right = canvasX + (int) Math.ceil((x + 1) * canvasW / (double) cellsX);
                int bottom = canvasY + (int) Math.ceil((y + 1) * canvasH / (double) cellsY);
                int checker = ((x / 4 + y / 4) & 1) == 0 ? 0xFF77717F : 0xFF514B5A;
                context.fill(left, top, right, bottom, checker);
                context.fill(left, top, right, bottom, image.getRGB(sx, sy));
            }
        }
        context.drawTextWithShadow(textRenderer, "ГАЛЕРЕЯ ТЕКСТУР", galleryX, 58, 0xFFE6C7FF);
        context.drawTextWithShadow(textRenderer, image.getWidth() + "×" + image.getHeight(),
                canvasX, canvasY + canvasH + 5, 0xFFB9B3D6);
        context.drawCenteredTextWithShadow(textRenderer, status, width / 2, height - 79, 0xFFFFFFFF);
        super.render(context, mouseX, mouseY, delta);
        for (int i = 0; i < COLORS.length; i++) {
            context.fill(paletteX + i * 38 + 12, height - 55, paletteX + i * 38 + 22, height - 45, COLORS[i]);
        }
    }

    @Override
    public void onClose() {
        net.minecraft.client.Minecraft.getInstance().gui.setScreen(parent);
    }
}
