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
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;

/** Aura Cloud: shared, versioned settings snapshots on the Aura server or provider drive. */
public final class AuraCloudScreen extends Screen {
    private static final DateTimeFormatter DATE =
            DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm").withZone(ZoneId.systemDefault());
    private final Screen parent;
    private List<AuraCloudSync.Snapshot> snapshots = List.of();
    private String status = "Настройки Aura Cloud";
    private String connection = "Проверка подключения...";
    private int localCount;
    private int cloudCount;
    private boolean busy;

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
        addDrawableChild(ButtonWidget.builder(Text.literal("Обновить список"), b -> refresh())
                .dimensions(center + 4, y + 30, 150, 22).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("Назад"), b -> client.setScreen(parent))
                .dimensions(center - 75, height - 30, 150, 20).build());
    }

    private void createSnapshot() {
        if (busy) return;
        busy = true;
        status = "Создаю копию настроек...";
        String version = FabricLoader.getInstance().getModContainer("minecraft")
                .map(container -> container.getMetadata().getVersion().getFriendlyString())
                .orElse("unknown");
        Config current = AuraClient.config;
        CompletableFuture.supplyAsync(() -> {
            try {
                return AuraCloudSync.createSnapshot(current, version);
            } catch (IOException e) {
                throw new CompletionException(e);
            }
        }).whenComplete((snapshot, error) -> client.execute(() -> {
            busy = false;
            if (error != null) {
                status = "Не удалось создать копию: " + errorMessage(error);
                return;
            }
            if (snapshot.remoteServer) {
                status = "Копия сохранена на сервере Aura Cloud";
            } else if (snapshot.cloud) {
                status = "Копия сохранена в папке облачного диска";
            } else {
                status = "Копия сохранена локально. Войди в облако через Aura Launcher";
            }
            loadSnapshots(null);
        }));
    }

    private void confirmRestore() {
        if (busy) return;
        busy = true;
        status = "Ищу последнюю облачную копию...";
        CompletableFuture.supplyAsync(() -> {
            try {
                return AuraCloudSync.latestSnapshot();
            } catch (IOException e) {
                throw new CompletionException(e);
            }
        }).whenComplete((latest, error) -> client.execute(() -> {
            busy = false;
            if (error != null) {
                status = "Не удалось проверить копии: " + errorMessage(error);
                return;
            }
            if (latest == null) {
                status = "Сохранённых копий пока нет";
                return;
            }
            String source = latest.remoteServer ? "с сервера Aura Cloud"
                    : latest.cloud ? "из папки облачного диска" : "с этого компьютера";
            String device = latest.deviceName == null ? "Aura Device" : latest.deviceName;
            String details = source + " • " + device + " • " + latest.minecraftVersion
                    + " • " + DATE.format(Instant.ofEpochMilli(latest.createdAt));
            client.setScreen(new ConfirmScreen(confirmed -> {
                if (client == null) return;
                client.setScreen(this);
                if (confirmed) restore(latest);
            }, Text.literal("Восстановить настройки Aura?"),
                    Text.literal("Последняя копия: " + details
                            + ". Текущие настройки сначала будут сохранены."),
                    Text.literal("Восстановить"), Text.literal("Отмена")));
        }));
    }

    private void restore(AuraCloudSync.Snapshot snapshot) {
        if (busy) return;
        busy = true;
        status = "Загружаю настройки из облака...";
        CompletableFuture.supplyAsync(() -> {
            try {
                ConfigProfiles.createBackup();
                return AuraCloudSync.configFromSnapshot(snapshot);
            } catch (IOException e) {
                throw new CompletionException(e);
            }
        }).whenComplete((restored, error) -> client.execute(() -> {
            busy = false;
            if (error != null) {
                status = "Ошибка восстановления: " + errorMessage(error);
                return;
            }
            AuraClient.config = restored;
            AuraClient.config.save();
            status = snapshot.remoteServer
                    ? "Настройки восстановлены с сервера Aura Cloud"
                    : snapshot.cloud
                        ? "Настройки восстановлены из папки облака"
                        : "Настройки восстановлены из локальной копии";
            loadSnapshots(null);
        }));
    }

    private void refresh() {
        if (busy) return;
        status = "Обновляю список облачных копий...";
        loadSnapshots("Список облачных копий обновлён");
    }

    private void loadSnapshots(String successStatus) {
        if (busy) return;
        busy = true;
        connection = AuraCloudSync.connectionDescription();
        localCount = AuraCloudSync.localSnapshotCount();
        CompletableFuture.supplyAsync(() -> {
            try {
                return AuraCloudSync.snapshots();
            } catch (IOException e) {
                throw new CompletionException(e);
            }
        }).whenComplete((loaded, error) -> client.execute(() -> {
            busy = false;
            if (error != null) {
                status = "Не удалось обновить копии: " + errorMessage(error);
                return;
            }
            snapshots = loaded;
            cloudCount = (int) loaded.stream().filter(item -> item.cloud).count();
            if (successStatus != null) status = successStatus;
        }));
    }

    private static String errorMessage(Throwable error) {
        Throwable current = error;
        while (current instanceof CompletionException && current.getCause() != null) {
            current = current.getCause();
        }
        return current.getMessage() == null ? current.getClass().getSimpleName() : current.getMessage();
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
                "Вход выполняется в Aura Launcher; игровой клиент использует защищённую сессию.",
                width / 2, height - 48, 0xFFFFC978);
        super.render(context, mouseX, mouseY, delta);
    }

    @Override
    public boolean shouldPause() { return false; }
}
