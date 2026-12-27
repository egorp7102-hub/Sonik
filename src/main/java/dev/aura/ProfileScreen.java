package dev.aura;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.text.Text;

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
        addDrawableChild(ButtonWidget.builder(Text.literal("Назад"), b -> close())
                .dimensions(center - 75, top + 138, 150, 20).build());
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
        context.drawCenteredTextWithShadow(textRenderer, status, width / 2, height / 2 + 91, 0xFFB48CFF);
        super.render(context, mouseX, mouseY, delta);
    }

    @Override
    public void close() {
        if (client != null) client.setScreen(parent);
    }

    @Override
    public boolean shouldPause() { return false; }
}
