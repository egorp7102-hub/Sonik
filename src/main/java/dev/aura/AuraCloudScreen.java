package dev.aura;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ConfirmScreen;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;
import net.minecraft.util.Util;

import java.io.IOException;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;

/** Aura Cloud: shared, versioned settings snapshots on the user's cloud drive. */
public final class AuraCloudScreen extends Screen {
    private static final DateTimeFormatter DATE =
            DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm").withZone(ZoneId.systemDefault());
    private final Screen parent;
    private List<AuraCloudSync.Snapshot> snapshots = List.of();
    private String status = "Настройки хранятся локально и в подключённом облаке";
    private String connection = "Проверка подключения...";
    private int localCount;
    private int cloudCount;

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
        addDrawableChild(ButtonWidget.builder(Text.literal("Открыть папку"), b -> {
            try {
                Util.getOperatingSystem().open(AuraCloudSync.openFolder().toFile());
            } catch (IOException | RuntimeException e) {
                status = "Не удалось открыть папку: " + e.getMessage();
            }
        }).dimensions(center - 154, y + 30, 150, 22).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("Обновить список"), b -> {
            refresh();
            clearAndInit();
        }).dimensions(center + 4, y + 30, 150, 22).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("Назад"), b -> client.setScreen(parent))
                .dimensions(center - 75, height - 30, 150, 20).build());
    }

    private void createSnapshot() {
        try {
            String version = FabricLoader.getInstance().getModContainer("minecraft")
                    .map(container -> container.getMetadata().getVersion().getFriendlyString())
                    .orElse("unknown");
            AuraCloudSync.Snapshot snapshot = AuraCloudSync.createSnapshot(AuraClient.config, version);
            status = snapshot.remoteServer
                    ? "Копия сохранена на сервере Aura Cloud"
                    : snapshot.cloud
                        ? "Копия сохранена локально и в облачную папку"
                        : "Копия сохранена локально. Войди в Aura Cloud через лаунчер";
            refresh();
        } catch (IOException | RuntimeException e) {
            status = "Не удалось создать копию: " + e.getMessage();
        }
    }

    private void confirmRestore() {
        final AuraCloudSync.Snapshot latest;
        try {
            latest = AuraCloudSync.latestSnapshot();
        } catch (IOException | RuntimeException e) {
            status = "Не удалось проверить облачные копии: " + e.getMessage();
            return;
        }
        if (latest == null) {
            status = "Сохранённых копий пока нет";
            return;
        }
        String source = latest.remoteServer ? "с сервера Aura Cloud"
                : latest.cloud ? "из папки облачного диска" : "с этого компьютера";
        String snapshotLabel = latest.remoteServer
                ? "устройство " + latest.deviceName
                : latest.path == null ? "облачная копия" : latest.path.getFileName().toString();
        client.setScreen(new ConfirmScreen(confirmed -> {
            if (client == null) return;
            client.setScreen(this);
            if (confirmed) restore(latest);
        }, Text.literal("Восстановить настройки Aura?"),
                Text.literal("Последняя копия " + source + " (" + snapshotLabel
                        + "). Текущие настройки сначала будут сохранены."),
                Text.literal("Восстановить"), Text.literal("Отмена")));
    }

    private void restore(AuraCloudSync.Snapshot snapshot) {
        try {
            ConfigProfiles.createBackup();
            AuraClient.config = AuraCloudSync.configFromSnapshot(snapshot);
            AuraClient.config.save();
            status = snapshot.remoteServer
                    ? "Настройки восстановлены с сервера Aura Cloud"
                    : snapshot.cloud
                        ? "Настройки восстановлены из папки облака"
                        : "Настройки восстановлены из локальной копии";
            refresh();
        } catch (IOException | RuntimeException e) {
            status = "Ошибка восстановления: " + e.getMessage();
        }
    }

    private void refresh() {
        try {
            snapshots = AuraCloudSync.snapshots();
            localCount = AuraCloudSync.localSnapshotCount();
            cloudCount = AuraCloudSync.cloudSnapshotCount();
            connection = AuraCloudSync.connectionDescription();
        } catch (IOException | RuntimeException e) {
            snapshots = List.of();
            connection = "Ошибка облачного подключения";
            status = "Не удалось прочитать список копий: " + e.getMessage();
        }
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        renderBackground(context, mouseX, mouseY, delta);
        context.fill(24, 20, width - 24, height - 20, 0xE9100D20);
        context.fill(24, 20, width - 24, 22, 0xFF8B6CFF);
        context.drawCenteredTextWithShadow(textRenderer, "AURA CLOUD", width / 2, 34, 0xFFFFFFFF);
        context.drawCenteredTextWithShadow(textRenderer,
                "Резервные копии настроек Aura", width / 2, 49, 0xFFBDB5E8);
        context.drawCenteredTextWithShadow(textRenderer,
                textRenderer.trimToWidth(connection, width - 64),
                width / 2, height / 2 - 78, AuraCloudSync.isConnected() ? 0xFF80E0A0 : 0xFFFFC978);
        context.drawCenteredTextWithShadow(textRenderer,
                textRenderer.trimToWidth(status, width - 64),
                width / 2, height / 2 - 62, 0xFFBDB5E8);
        context.drawCenteredTextWithShadow(textRenderer,
                "Локально: " + localCount + "   •   В облаке: " + cloudCount,
                width / 2, height / 2 + 16, 0xFFFFFFFF);
        int shown = Math.min(3, snapshots.size());
        for (int i = 0; i < shown; i++) {
            AuraCloudSync.Snapshot snapshot = snapshots.get(i);
            String source = snapshot.remoteServer ? "сервер" : snapshot.cloud ? "облако" : "локально";
            String device = snapshot.deviceName == null ? "Aura Device" : snapshot.deviceName;
            String line = source + " • " + device + " • " + snapshot.minecraftVersion
                    + " • " + DATE.format(Instant.ofEpochMilli(snapshot.createdAt));
            context.drawCenteredTextWithShadow(textRenderer,
                    textRenderer.trimToWidth(line, width - 70), width / 2, height / 2 + 34 + i * 13,
                    0xFFAAA2D0);
        }
        context.drawCenteredTextWithShadow(textRenderer,
                "Вход выполняет OneDrive или Google Drive; Aura не хранит пароль.",
                width / 2, height - 48, 0xFFFFC978);
        super.render(context, mouseX, mouseY, delta);
    }

    @Override
    public boolean shouldPause() { return false; }
}
