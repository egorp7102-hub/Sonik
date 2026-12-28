package dev.aura;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.text.Text;

import java.io.IOException;
import java.lang.reflect.Type;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** Редактор тем Aura: пресеты и сохранение пользовательских цветовых наборов. */
public final class ThemeEditorScreen extends Screen {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final String[] PRESETS = {"Аура", "Ember", "Rose", "Midnight", "Emerald"};
    private static final int[] ACCENTS = {0x7A5CFF, 0xFF8A3C, 0xFF5C9A, 0x4C8CFF, 0x2EE08A};
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("aura-themes.json");
    private final Screen parent;
    private TextFieldWidget nameField;
    private TextFieldWidget accentField;
    private TextFieldWidget hudField;
    private String status = "Выбери тему или настрой свои цвета";
    private List<SavedTheme> saved = new ArrayList<>();

    private static final class SavedTheme {
        String name;
        int preset;
        int accent;
        int hud;
        SavedTheme(String name, int preset, int accent, int hud) {
            this.name = name; this.preset = preset; this.accent = accent; this.hud = hud;
        }
    }

    public ThemeEditorScreen(Screen parent) {
        super(Text.literal("Редактор тем Aura"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        loadSaved();
        int cx = width / 2;
        int top = Math.max(42, height / 2 - 112);
        for (int i = 0; i < PRESETS.length; i++) {
            final int preset = i;
            int x = cx - 155 + (i % 2) * 158;
            int y = top + (i / 2) * 25;
            addDrawableChild(ButtonWidget.builder(Text.literal(PRESETS[i]), b -> applyPreset(preset))
                    .dimensions(x, y, 150, 20).build());
        }

        int fieldsY = top + 86;
        nameField = new TextFieldWidget(textRenderer, cx - 150, fieldsY, 300, 20, Text.literal("Название темы"));
        nameField.setMaxLength(24);
        nameField.setPlaceholder(Text.literal("Название моей темы"));
        addDrawableChild(nameField);
        accentField = new TextFieldWidget(textRenderer, cx - 150, fieldsY + 37, 142, 20, Text.literal("Акцент"));
        accentField.setMaxLength(7);
        hudField = new TextFieldWidget(textRenderer, cx + 8, fieldsY + 37, 142, 20, Text.literal("HUD"));
        hudField.setMaxLength(7);
        syncFields();
        addDrawableChild(accentField);
        addDrawableChild(hudField);

        addDrawableChild(ButtonWidget.builder(Text.literal("Применить цвета"), b -> applyCustom())
                .dimensions(cx - 150, fieldsY + 64, 142, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("Сохранить тему"), b -> saveTheme())
                .dimensions(cx + 8, fieldsY + 64, 142, 20).build());

        for (int i = 0; i < Math.min(3, saved.size()); i++) {
            final int index = i;
            SavedTheme theme = saved.get(i);
            addDrawableChild(ButtonWidget.builder(Text.literal("Загрузить: " + theme.name), b -> applySaved(index))
                    .dimensions(cx - 150, fieldsY + 94 + i * 23, 300, 20).build());
        }
        addDrawableChild(ButtonWidget.builder(Text.literal("Назад"), b -> close())
                .dimensions(cx - 75, height - 32, 150, 20).build());
    }

    private void applyPreset(int preset) {
        AuraClient.config.menuTheme = preset;
        AuraClient.config.menuAccent = preset == 0 ? 0 : preset == 1 ? 4 : preset == 2 ? 2 : preset == 3 ? 1 : 3;
        AuraClient.config.customMenuColor = -1;
        AuraClient.config.customHudColor = -1;
        AuraClient.config.save();
        AuraScreen.applyTheme();
        syncFields();
        status = "Применена тема: " + PRESETS[preset];
    }

    private void syncFields() {
        if (accentField != null) accentField.setText(hex(AuraClient.config.customMenuColor >= 0
                ? AuraClient.config.customMenuColor : ACCENTS[Math.floorMod(AuraClient.config.menuTheme, ACCENTS.length)]));
        if (hudField != null) hudField.setText(hex(AuraClient.config.customHudColor >= 0
                ? AuraClient.config.customHudColor : ACCENTS[Math.floorMod(AuraClient.config.menuTheme, ACCENTS.length)]));
    }

    private void applyCustom() {
        try {
            AuraClient.config.customMenuColor = parse(accentField.getText());
            AuraClient.config.customHudColor = parse(hudField.getText());
            AuraClient.config.save();
            AuraScreen.applyTheme();
            status = "Цвета применены и сохранены";
        } catch (IllegalArgumentException e) {
            status = "Ошибка HEX: используй формат #RRGGBB";
        }
    }

    private void saveTheme() {
        String name = nameField.getText().trim();
        if (name.isEmpty()) {
            status = "Сначала введи название темы";
            return;
        }
        try {
            int accent = parse(accentField.getText());
            int hud = parse(hudField.getText());
            saved.removeIf(t -> t.name.equalsIgnoreCase(name));
            saved.add(0, new SavedTheme(name, AuraClient.config.menuTheme, accent, hud));
            if (saved.size() > 20) saved = new ArrayList<>(saved.subList(0, 20));
            Files.createDirectories(FILE.getParent());
            Files.writeString(FILE, GSON.toJson(saved));
            status = "Тема «" + name + "» сохранена";
            clearAndInit();
        } catch (IllegalArgumentException e) {
            status = "Проверь HEX-цвета: нужен формат #RRGGBB";
        } catch (IOException e) {
            status = "Не удалось сохранить тему";
        }
    }

    private void applySaved(int index) {
        if (index < 0 || index >= saved.size()) return;
        SavedTheme t = saved.get(index);
        AuraClient.config.menuTheme = Math.floorMod(t.preset, PRESETS.length);
        AuraClient.config.customMenuColor = t.accent;
        AuraClient.config.customHudColor = t.hud;
        AuraClient.config.save();
        AuraScreen.applyTheme();
        syncFields();
        status = "Загружена тема: " + t.name;
    }

    private void loadSaved() {
        try {
            if (Files.isRegularFile(FILE)) {
                Type type = new TypeToken<List<SavedTheme>>() {}.getType();
                List<SavedTheme> data = GSON.fromJson(Files.readString(FILE), type);
                if (data != null) saved = new ArrayList<>(data);
            }
        } catch (Exception ignored) { saved = new ArrayList<>(); }
    }

    private static int parse(String value) {
        String clean = value.trim();
        if (clean.startsWith("#")) clean = clean.substring(1);
        if (!clean.matches("[0-9a-fA-F]{6}")) throw new IllegalArgumentException();
        return Integer.parseInt(clean, 16);
    }

    private static String hex(int value) { return String.format("#%06X", value & 0xFFFFFF); }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        renderBackground(context, mouseX, mouseY, delta);
        context.fill(18, 18, width - 18, height - 18, 0xE9100D20);
        context.fill(18, 18, width - 18, 21, 0xFF8B6CFF);
        int cx = width / 2;
        int top = Math.max(42, height / 2 - 112);
        context.drawCenteredTextWithShadow(textRenderer, "РЕДАКТОР ТЕМ AURA", cx, top - 25, 0xFFFFFFFF);
        context.drawCenteredTextWithShadow(textRenderer, "Готовые палитры", cx, top - 8, 0xFFBDB5E8);
        int fieldsY = top + 86;
        context.drawTextWithShadow(textRenderer, "Название для сохранения", cx - 150, fieldsY - 11, 0xFFBDB5E8);
        context.drawTextWithShadow(textRenderer, "Акцент #RRGGBB", cx - 150, fieldsY + 25, 0xFFBDB5E8);
        context.drawTextWithShadow(textRenderer, "Цвет HUD #RRGGBB", cx + 8, fieldsY + 25, 0xFFBDB5E8);
        context.fill(cx - 150, fieldsY + 91, cx + 150, fieldsY + 93, 0xFF514477);
        context.drawCenteredTextWithShadow(textRenderer, status, cx, Math.min(height - 55, fieldsY + 170), 0xFFFFFFFF);
        super.render(context, mouseX, mouseY, delta);
    }

    @Override
    public void close() {
        if (client != null) client.setScreen(parent);
    }

    @Override
    public boolean shouldPause() { return false; }
}
