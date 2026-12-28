package dev.aura;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.ConfirmScreen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;
import net.minecraft.util.Util;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

/** Простая галерея снимков Minecraft с открытием, обновлением и безопасным удалением. */
public final class ScreenshotGalleryScreen extends Screen {
    private static final int ACCENT = 0xFF8B6CFF;
    private static final DateTimeFormatter DATE =
            DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm").withZone(ZoneId.systemDefault());

    private final Screen parent;
    private List<Path> screenshots = List.of();
    private String status = "Загрузка списка...";
    private int page;

    public ScreenshotGalleryScreen(Screen parent) {
        super(Text.literal("Aura — Галерея скриншотов"));
        this.parent = parent;
    }

    private Path directory() {
        return client.runDirectory.toPath().resolve("screenshots");
    }

    @Override
    protected void init() {
        refresh();
        int center = width / 2;
        addDrawableChild(ButtonWidget.builder(Text.literal("Открыть папку"), b ->
                Util.getOperatingSystem().open(directory().toFile()))
                .dimensions(center - 154, height - 34, 100, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("Обновить"), b -> {
            page = 0;
            clearAndInit();
        }).dimensions(center - 48, height - 34, 92, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("Назад"), b -> client.setScreen(parent))
                .dimensions(center + 50, height - 34, 100, 20).build());

        int perPage = Math.max(1, Math.min(8, (height - 130) / 38));
        int start = page * perPage;
        for (int i = start; i < Math.min(screenshots.size(), start + perPage); i++) {
            Path file = screenshots.get(i);
            int row = i - start;
            int y = 76 + row * 38;
            String name = file.getFileName().toString();
            addDrawableChild(ButtonWidget.builder(Text.literal("Открыть"), b ->
                    Util.getOperatingSystem().open(file.toFile()))
                    .dimensions(width - 154, y, 68, 20).build());
            addDrawableChild(ButtonWidget.builder(Text.literal("Удалить"), b ->
                    client.setScreen(new ConfirmScreen(confirmed -> {
                        if (confirmed) {
                            try {
                                Files.deleteIfExists(file);
                                status = "Скриншот удалён";
                            } catch (IOException e) {
                                status = "Не удалось удалить файл";
                            }
                        }
                        client.setScreen(this);
                    }, Text.literal("Удалить скриншот?"),
                            Text.literal(name + " будет удалён без возможности восстановления."),
                            Text.literal("Удалить"), Text.literal("Отмена"))))
                    .dimensions(width - 80, y, 68, 20).build());
        }

        int pages = Math.max(1, (screenshots.size() + perPage - 1) / perPage);
        addDrawableChild(ButtonWidget.builder(Text.literal("←"), b -> {
            page = Math.max(0, page - 1);
            clearAndInit();
        }).dimensions(center - 48, height - 62, 28, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("→"), b -> {
            page = Math.min(pages - 1, page + 1);
            clearAndInit();
        }).dimensions(center + 20, height - 62, 28, 20).build());
    }

    private void refresh() {
        try {
            Files.createDirectories(directory());
            try (Stream<Path> files = Files.list(directory())) {
                screenshots = files.filter(Files::isRegularFile)
                        .filter(p -> p.getFileName().toString().toLowerCase().endsWith(".png"))
                        .sorted(Comparator.comparingLong(this::modified).reversed())
                        .toList();
            }
            status = "Найдено скриншотов: " + screenshots.size();
        } catch (IOException e) {
            screenshots = List.of();
            status = "Не удалось прочитать папку screenshots";
        }
    }

    private long modified(Path path) {
        try { return Files.getLastModifiedTime(path).toMillis(); }
        catch (IOException ignored) { return 0L; }
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        renderBackground(context, mouseX, mouseY, delta);
        context.fill(18, 18, width - 18, height - 18, 0xE9100D20);
        context.fill(18, 18, width - 18, 20, ACCENT);
        context.drawCenteredTextWithShadow(textRenderer, "AURA  •  ГАЛЕРЕЯ СКРИНШОТОВ",
                width / 2, 30, 0xFFFFFFFF);
        context.drawCenteredTextWithShadow(textRenderer, status, width / 2, 49, 0xFFBDB5E8);

        int perPage = Math.max(1, Math.min(8, (height - 130) / 38));
        int start = page * perPage;
        if (screenshots.isEmpty()) {
            context.drawCenteredTextWithShadow(textRenderer,
                    "Пока нет скриншотов. Сделай снимок клавишей F2.",
                    width / 2, height / 2 - 5, 0xFFBDB5E8);
        } else {
            for (int i = start; i < Math.min(screenshots.size(), start + perPage); i++) {
                Path file = screenshots.get(i);
                int y = 78 + (i - start) * 38;
                context.fill(30, y - 5, width - 30, y + 27, 0xFF211B38);
                String name = textRenderer.trimToWidth(file.getFileName().toString(), width - 260);
                context.drawTextWithShadow(textRenderer, name, 42, y + 1, 0xFFFFFFFF);
                context.drawTextWithShadow(textRenderer, DATE.format(Instant.ofEpochMilli(modified(file))),
                        42, y + 14, 0xFFAAA2D0);
            }
        }
        int pages = Math.max(1, (screenshots.size() + perPage - 1) / perPage);
        context.drawCenteredTextWithShadow(textRenderer,
                "Страница " + (page + 1) + " / " + pages, width / 2, height - 57, 0xFFBDB5E8);
        super.render(context, mouseX, mouseY, delta);
    }

    @Override
    public boolean shouldPause() { return false; }
}
