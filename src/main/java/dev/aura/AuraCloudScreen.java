package dev.aura;

import com.google.gson.Gson;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ConfirmScreen;
import net.minecraft.client.gui.screen.Screen;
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

/**
 * Aura Cloud preparation screen.
 * Until an authenticated cloud service is configured, snapshots remain local
 * and are stored in the Minecraft config directory.
 */
public final class AuraCloudScreen extends Screen {
    private static final Gson GSON = new Gson();
    private static final DateTimeFormatter DATE =
            DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm").withZone(ZoneId.systemDefault());
    private final Screen parent;
    private final Path cloudFolder = FabricLoader.getInstance().getConfigDir().resolve("aura-cloud");
    private List<Path> snapshots = List.of();
    private String status = "Облачный сервер пока не подключён";

    public AuraCloudScreen(Screen parent) {
        super(Text.literal("Aura Cloud"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        refresh();
        int center = width / 2;
        int y = height / 2 - 34;
        addDrawableChild(ButtonWidget.builder(Text.literal("Создать копию"), b -> createSnapshot())
                .dimensions(center - 154, y, 150, 22).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("Восстановить последнюю"), b -> confirmRestore())
                .dimensions(center + 4, y, 150, 22).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("Открыть папку"), b ->
                Util.getOperatingSystem().open(cloudFolder.toFile()))
                .dimensions(center - 154, y + 30, 150, 22).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("Обновить список"), b -> {
            refresh();
            clearAndInit();
        }).dimensions(center + 4, y + 30, 150, 22).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("Назад"), b -> client.setScreen(parent))
                .dimensions(center - 75, height -  thirty(), 150, 20).build());
    }

    private int thirty() { return 30; }

    private void createSnapshot() {
        try {
            Files.createDirectories(cloudFolder);
            String stamp = java.time.LocalDateTime.now()
                    .format(java.time.format.DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"));
            Path file = cloudFolder.resolve("aura-cloud-" + stamp + ".json");
            Files.writeString(file, GSON.toJson(AuraClient.config));
            status = "Копия сохранена: " + file.getFileName();
            refresh();
        } catch (IOException e) {
            status = "Не удалось создать копию: " + e.getMessage();
        }
    }

    private void confirmRestore() {
        Path latest = latestSnapshot();
        if (latest == null) {
            status = "Сохранённых копий пока нет";
            return;
        }
        client.setScreen(new ConfirmScreen(confirmed -> {
            if (confirmed) restore(latest);
            client.setScreen(this);
        }, Text.literal("Восстановить настройки Aura?"),
                Text.literal("Текущие настройки будут заменены копией " + latest.getFileName()),
                Text.literal("Восстановить"), Text.literal("Отмена")));
    }

    private void restore(Path file) {
        try {
            Config restored = GSON.fromJson(Files.readString(file), Config.class);
            if (restored == null) {
                status = "Файл копии пустой или повреждён";
                return;
            }
            if (restored.crosshairRows == null || restored.crosshairRows.length != 15) {
                restored.crosshairRows = Config.defaultCrosshair();
            }
            AuraClient.config = restored;
            AuraClient.config.save();
            status = "Настройки восстановлены из " + file.getFileName();
        } catch (IOException | RuntimeException e) {
            status = "Ошибка восстановления: " + e.getMessage();
        }
    }

    private void refresh() {
        try {
            Files.createDirectories(cloudFolder);
            try (Stream<Path> files = Files.list(cloudFolder)) {
                snapshots = files.filter(Files::isRegularFile)
                        .filter(p -> p.getFileName().toString().endsWith(".json"))
                        .sorted(Comparator.comparingLong(this::modified).reversed())
                        .toList();
            }
        } catch (IOException e) {
            snapshots = List.of();
            status = "Не удалось прочитать папку Aura Cloud";
        }
    }

    private Path latestSnapshot() {
        return snapshots.isEmpty() ? null : snapshots.get(0);
    }

    private long modified(Path path) {
        try { return Files.getLastModifiedTime(path).toMillis(); }
        catch (IOException ignored) { return 0L; }
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        renderBackground(context, mouseX, mouseY, delta);
        context.fill(24, 20, width - 24, height - 20, 0xE9100D20);
        context.fill(24, 20, width - 24, 22, 0xFF8B6CFF);
        context.drawCenteredTextWithShadow(textRenderer, "AURA CLOUD", width / 2, 34, 0xFFFFFFFF);
        context.drawCenteredTextWithShadow(textRenderer,
                "Резервные копии настроек Aura", width / 2, 49, 0xFFBDB5E8);
        context.drawCenteredTextWithShadow(textRenderer, status, width / 2, height / 2 - 65, 0xFFBDB5E8);

        context.drawCenteredTextWithShadow(textRenderer, "Локальные копии: " + snapshots.size(),
                width / 2, height / 2 + 16, 0xFFFFFFFF);
        int shown = Math.min(3, snapshots.size());
        for (int i = 0; i < shown; i++) {
            Path file = snapshots.get(i);
            String line = file.getFileName() + "  •  " + DATE.format(Instant.ofEpochMilli(modified(file)));
            context.drawCenteredTextWithShadow(textRenderer,
                    textRenderer.trimToWidth(line, width - 70), width / 2, height / 2 + 34 + i * 13,
                    0xFFAAA2D0);
        }
        context.drawCenteredTextWithShadow(textRenderer,
                "Сейчас копии хранятся на этом устройстве; облачная синхронизация требует сервера.",
                width / 2, height - 48, 0xFFFFC978);
        super.render(context, mouseX, mouseY, delta);
    }

    @Override
    public boolean shouldPause() { return false; }
}
