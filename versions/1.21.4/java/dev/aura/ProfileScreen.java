package dev.aura;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.ConfirmScreen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;
import net.minecraft.util.Util;

import java.io.IOException;

/** Экран четырёх профилей настроек и резервных копий. */
public class ProfileScreen extends Screen {
    private final Screen parent;
    private String status = "Сохраняй разные наборы настроек в слоты 1–4";

    public ProfileScreen(Screen parent) {
        super(Text.literal("Профили Aura"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        int center = width / 2;
        int top = height / 2 - 82;
        for (int slot = 1; slot <= 4; slot++) {
            final int current = slot;
            int y = top + (slot - 1) * 25;
            addDrawableChild(ButtonWidget.builder(Text.literal("Сохранить профиль " + slot), b -> run(() -> {
                ConfigProfiles.saveProfile(current);
                status = "Профиль " + current + " сохранён";
            })).dimensions(center - 155, y, 150, 20).build());
            addDrawableChild(ButtonWidget.builder(Text.literal("Загрузить " + slot), b -> run(() -> {
                if (ConfigProfiles.loadProfile(current)) status = "Профиль " + current + " загружен";
                else status = "Профиль " + current + " ещё не сохранён";
            })).dimensions(center + 5, y, 150, 20).build());
        }
        addDrawableChild(ButtonWidget.builder(Text.literal("Создать резервную копию"), b -> run(() -> {
            ConfigProfiles.createBackup();
            status = "Резервная копия создана";
        })).dimensions(center - 155, top + 108, 150, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("Восстановить копию"), b -> run(() -> {
            status = ConfigProfiles.restoreLatestBackup()
                    ? "Последняя резервная копия восстановлена"
                    : "Резервных копий пока нет";
        })).dimensions(center + 5, top + 108, 150, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("Экспорт"), b -> run(() -> {
            java.nio.file.Path file = ConfigProfiles.exportCurrentSettings();
            status = "Экспорт готов: " + file.getFileName();
        })).dimensions(center - 155, top + 135, 98, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("Импорт"), b -> confirmTransferImport())
                .dimensions(center - 51, top + 135, 98, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("Папка"), b -> run(() ->
                Util.getOperatingSystem().open(ConfigProfiles.transferFolder().toFile())))
                .dimensions(center + 53, top + 135, 102, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("Назад"), b -> close())
                .dimensions(center - 75, top + 158, 150, 20).build());
    }

    private void confirmTransferImport() {
        final java.nio.file.Path file;
        try {
            file = ConfigProfiles.latestTransfer();
        } catch (IOException e) {
            status = "Не удалось прочитать папку обмена: " + e.getMessage();
            return;
        }
        if (file == null) {
            status = "Нет экспорта. Скопируй aura-export-*.json в config/aura-transfer";
            return;
        }
        client.setScreen(new ConfirmScreen(confirmed -> {
            if (client == null) return;
            client.setScreen(this);
            if (confirmed) run(() -> {
                ConfigProfiles.importTransfer(file);
                status = "Настройки импортированы из " + file.getFileName();
            });
        }, Text.literal("Импортировать настройки Aura?"),
                Text.literal("Текущие настройки будут сохранены в резервную копию. Импортировать "
                        + file.getFileName() + "?"),
                Text.literal("Импортировать"), Text.literal("Отмена")));
    }

    private void run(IoAction action) {
        try {
            action.run();
            if (client != null && client.inGameHud != null && AuraClient.config.notifications) {
                client.inGameHud.setOverlayMessage(Text.literal("Aura: " + status), false);
            }
        } catch (IOException | RuntimeException e) {
            status = "Ошибка: " + e.getMessage();
        }
    }

    @FunctionalInterface
    private interface IoAction { void run() throws IOException; }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        renderBackground(context, mouseX, mouseY, delta);
        context.drawCenteredTextWithShadow(textRenderer, "Профили настроек Aura", width / 2, height / 2 - 108, 0xFFFFFFFF);
        context.drawCenteredTextWithShadow(textRenderer, status, width / 2, height / 2 + 111, 0xFFB48CFF);
        super.render(context, mouseX, mouseY, delta);
    }

    @Override
    public void close() {
        if (client != null) client.setScreen(parent);
    }

    @Override
    public boolean shouldPause() { return false; }
}
