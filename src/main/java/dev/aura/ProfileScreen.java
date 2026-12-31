package dev.aura;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.ConfirmScreen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.text.Text;
import net.minecraft.util.Util;

import java.io.IOException;

/** Экран четырёх профилей настроек и резервных копий. */
public class ProfileScreen extends Screen {
    private final Screen parent;
    private String status = "Сохраняй разные наборы настроек в слоты 1–4";
    private float openingAnimation;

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
            TextFieldWidget name = new TextFieldWidget(textRenderer, center - 160, y, 112, 20,
                    Text.literal("Название профиля " + slot));
            name.setMaxLength(24);
            try {
                name.setText(ConfigProfiles.getProfileName(slot));
            } catch (IOException e) {
                name.setText("Профиль " + slot);
            }
            addDrawableChild(name);
            addDrawableChild(ButtonWidget.builder(Text.literal("Сохранить"), b -> run(() -> {
                ConfigProfiles.setProfileName(current, name.getText());
                ConfigProfiles.saveProfile(current);
                status = "Сохранён: " + ConfigProfiles.getProfileName(current);
            })).dimensions(center - 43, y, 94, 20).build());
            addDrawableChild(ButtonWidget.builder(Text.literal(ConfigProfiles.hasProfile(slot) ? "Загрузить" : "Пусто"), b -> run(() -> {
                if (ConfigProfiles.loadProfile(current)) status = "Загружен: " + ConfigProfiles.getProfileName(current);
                else status = "Слот " + current + " ещё не сохранён";
            })).dimensions(center + 56, y, 104, 20).build());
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
        addDrawableChild(ButtonWidget.builder(Text.literal("Копировать код"), b -> run(() -> {
            client.keyboard.setClipboard(ConfigProfiles.shareCode());
            status = "Код скопирован, отправь его другу";
        })).dimensions(center - 155, top + 158, 114, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("Вставить код"), b -> run(() -> {
            ConfigProfiles.applyShareCode(client.keyboard.getClipboard());
            status = "Настройки друга применены";
        })).dimensions(center - 37, top + 158, 114, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("Назад"), b -> close())
                .dimensions(center + 81, top + 158, 74, 20).build());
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

        int center = width / 2;
        int top = height / 2 - 82;
        int panelX = Math.max(8, center - 174);
        int panelY = Math.max(8, height / 2 - 104);
        int panelW = Math.min(348, width - 16);
        int panelH = Math.min(216, height - 16);

        // Фирменная тёмная панель Aura с мягкой фиолетовой окантовкой.
        Island.pill(context, panelX - 3, panelY - 3, panelW + 6, panelH + 6, 0x887A3CFF);
        Island.pill(context, panelX, panelY, panelW, panelH, 0xF2101020);
        Island.pill(context, panelX + 10, panelY + 10, panelW - 20, 30, 0xFF1A1830);
        Island.pill(context, center - 14, panelY + 12, 24, 24, 0xFF7A5CFF);
        context.drawCenteredTextWithShadow(textRenderer, "A", center - 2, panelY + 20, 0xFFFFFFFF);
        context.drawTextWithShadow(textRenderer, "ПРОФИЛИ AURA", center + 16, panelY + 13, 0xFFEDEBFF);
        context.drawTextWithShadow(textRenderer, "Сохраняй и загружай свои наборы настроек", center + 16, panelY + 25, 0xFF9A96BE);

        for (int slot = 0; slot < 4; slot++) {
            int y = top + slot * 25;
            Island.pill(context, center - 164, y - 2, 328, 23,
                    (slot % 2 == 0) ? 0xFF1A1830 : 0xFF171528);
            context.drawTextWithShadow(textRenderer, "0" + (slot + 1),
                    center - 158, y + 5, 0xFFB48CFF);
        }

        Island.pill(context, center - 160, top + 105, 320, 25, 0xFF211B38);
        context.drawCenteredTextWithShadow(textRenderer, "РЕЗЕРВНЫЕ КОПИИ",
                center, top + 112, 0xFFD7C9FF);
        Island.pill(context, center - 160, top + 132, 320, 24, 0xFF211B38);
        context.drawCenteredTextWithShadow(textRenderer, status,
                center, height / 2 + 103, 0xFFB48CFF);
        super.render(context, mouseX, mouseY, delta);
        boolean animate = AuraClient.config != null && AuraClient.config.menuAnimations;
        if (animate) {
            float step = 0.045f + Math.floorMod(AuraClient.config.animationSpeed, 3) * 0.035f;
            openingAnimation = Math.min(1.0f, openingAnimation + step);
            int alpha = Math.round((1.0f - openingAnimation) * 105);
            if (alpha > 0) context.fill(0, 0, width, height, alpha << 24);
        } else {
            openingAnimation = 1.0f;
        }
    }

    @Override
    public void close() {
        if (client != null) client.setScreen(parent);
    }

    @Override
    public boolean shouldPause() { return false; }
}
