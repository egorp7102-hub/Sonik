package dev.aura;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** Редактор прицела Aura: форма, размер, цвет, прозрачность и четыре слота пресетов. */
public class CrosshairScreen extends Screen {
    private static final int GRID_SIZE = 15;
    private static final int CELL = 8;
    private static final String[] STYLES = {"Обычный", "Точка", "Крест", "Квадрат", "Пиксельный", "Круг"};
    private static final String[] COLORS = {"Фиолетовый", "Белый", "Красный", "Зелёный", "Жёлтый", "Голубой", "Оранжевый", "Розовый"};
    private static final Path PRESETS = FabricLoader.getInstance().getConfigDir().resolve("aura-crosshair-presets.json");
    private static final Gson GSON = new Gson();
    private int selectedSlot = 1;
    private String status = "ЛКМ — рисовать, ПКМ — стирать пиксели";

    public CrosshairScreen() {
        super(Text.literal("Aura Crosshair Editor"));
    }

    @Override
    protected void init() {
        Config c = AuraClient.config;
        int x = width / 2 + 18;
        int y = height / 2 - 96;
        addDrawableChild(ButtonWidget.builder(Text.literal("Форма: " + STYLES[Math.floorMod(c.crosshair, STYLES.length)]), b -> {
            c.crosshair = (c.crosshair + 1) % STYLES.length; changed();
        }).dimensions(x, y, 174, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("Размер: " + c.crosshairSize), b -> {
            c.crosshairSize = c.crosshairSize >= 12 ? 3 : c.crosshairSize + 1; changed();
        }).dimensions(x, y + 24, 174, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("Толщина: " + c.crosshairThickness), b -> {
            c.crosshairThickness = c.crosshairThickness >= 5 ? 1 : c.crosshairThickness + 1; changed();
        }).dimensions(x, y + 48, 174, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("Зазор: " + c.crosshairGap), b -> {
            c.crosshairGap = c.crosshairGap >= 8 ? 0 : c.crosshairGap + 1; changed();
        }).dimensions(x, y + 72, 174, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("Прозрачность: " + c.crosshairOpacity + "%"), b -> {
            c.crosshairOpacity = c.crosshairOpacity >= 100 ? 20 : c.crosshairOpacity + 10; changed();
        }).dimensions(x, y + 96, 174, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("Цвет: " + COLORS[Math.floorMod(c.crosshairColor, COLORS.length)]), b -> {
            c.crosshairColor = (c.crosshairColor + 1) % COLORS.length; changed();
        }).dimensions(x, y + 120, 174, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("Обводка: " + (c.crosshairOutline ? "Вкл." : "Выкл.")), b -> {
            c.crosshairOutline = !c.crosshairOutline; changed();
        }).dimensions(x, y + 144, 174, 20).build());

        int slotY = y + 174;
        addDrawableChild(ButtonWidget.builder(Text.literal("Слот: " + selectedSlot), b -> {
            selectedSlot = selectedSlot % 4 + 1; clearAndInit();
        }).dimensions(x, slotY, 54, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("Сохранить"), b -> savePreset())
                .dimensions(x + 58, slotY, 86, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("Загрузить"), b -> loadPreset())
                .dimensions(x, slotY + 24, 86, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("Сбросить"), b -> {
            c.crosshair = 2;
            c.crosshairSize = 6;
            c.crosshairThickness = 2;
            c.crosshairGap = 3;
            c.crosshairOpacity = 100;
            c.crosshairColor = 0;
            c.crosshairOutline = false;
            c.crosshairRows = Config.defaultCrosshair();
            changed();
        }).dimensions(x + 90, slotY + 24, 84, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("Готово"), b -> close())
                .dimensions(x, slotY + 52, 174, 20).build());
    }

    private void changed() {
        AuraClient.config.save();
        clearAndInit();
    }

    private void savePreset() {
        try {
            JsonObject root = readPresets();
            root.add("slot" + selectedSlot, GSON.toJsonTree(new Preset(AuraClient.config)));
            Files.createDirectories(PRESETS.getParent());
            Files.writeString(PRESETS, GSON.toJson(root));
            status = "Прицел сохранён в слот " + selectedSlot;
        } catch (IOException | RuntimeException e) {
            status = "Не удалось сохранить пресет: " + e.getMessage();
        }
        clearAndInit();
    }

    private void loadPreset() {
        try {
            JsonObject root = readPresets();
            if (!root.has("slot" + selectedSlot)) {
                status = "Слот " + selectedSlot + " пуст";
            } else {
                Preset preset = GSON.fromJson(root.get("slot" + selectedSlot), Preset.class);
                if (preset == null) throw new IOException("Пустой пресет");
                preset.apply(AuraClient.config);
                AuraClient.config.save();
                status = "Загружен пресет из слота " + selectedSlot;
            }
        } catch (IOException | RuntimeException e) {
            status = "Не удалось загрузить пресет: " + e.getMessage();
        }
        clearAndInit();
    }

    private static JsonObject readPresets() throws IOException {
        if (!Files.exists(PRESETS)) return new JsonObject();
        try {
            JsonObject root = GSON.fromJson(Files.readString(PRESETS), JsonObject.class);
            return root == null ? new JsonObject() : root;
        } catch (RuntimeException e) {
            throw new IOException("Файл пресетов повреждён", e);
        }
    }

    private static final class Preset {
        int style, size, thickness, gap, opacity, color;
        boolean outline;
        int[] rows;

        Preset() { }

        Preset(Config c) {
            style = c.crosshair;
            size = c.crosshairSize;
            thickness = c.crosshairThickness;
            gap = c.crosshairGap;
            opacity = c.crosshairOpacity;
            color = c.crosshairColor;
            outline = c.crosshairOutline;
            rows = c.crosshairRows.clone();
        }

        void apply(Config c) {
            c.crosshair = Math.max(0, Math.min(5, style));
            c.crosshairSize = Math.max(3, Math.min(12, size));
            c.crosshairThickness = Math.max(1, Math.min(5, thickness));
            c.crosshairGap = Math.max(0, Math.min(8, gap));
            c.crosshairOpacity = Math.max(20, Math.min(100, opacity));
            c.crosshairColor = Math.floorMod(color, COLORS.length);
            c.crosshairOutline = outline;
            c.crosshairRows = rows == null || rows.length != GRID_SIZE ? Config.defaultCrosshair() : rows.clone();
        }
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        Config c = AuraClient.config;
        int gridLeft = width / 2 - 185;
        int gridTop = height / 2 - 60;
        paint(c, mouseX - gridLeft, mouseY - gridTop);
        context.fill(0, 0, width, height, 0xE00B0816);
        super.render(context, mouseX, mouseY, delta);

        context.drawCenteredTextWithShadow(textRenderer, "AURA CROSSHAIR EDITOR", width / 2, 18, 0xFFD8C2FF);
        context.drawCenteredTextWithShadow(textRenderer, "Предпросмотр", width / 2 + 105, height / 2 - 125, 0xFFFFFFFF);
        Hud.drawCrosshairAt(context, width / 2 + 105, height / 2 - 105, c.crosshair);

        context.drawTextWithShadow(textRenderer, "Пиксельный рисунок", gridLeft, gridTop - 16, 0xFFFFFFFF);
        for (int row = 0; row < GRID_SIZE; row++) {
            for (int col = 0; col < GRID_SIZE; col++) {
                boolean on = (c.crosshairRows[row] & (1 << col)) != 0;
                boolean center = row == GRID_SIZE / 2 || col == GRID_SIZE / 2;
                int cellColor = on ? Hud.crosshairColor()
                        : center ? 0xFF514765 : 0xFF242033;
                int x = gridLeft + col * CELL;
                int y = gridTop + row * CELL;
                context.fill(x, y, x + CELL - 1, y + CELL - 1, cellColor);
            }
        }
        context.drawCenteredTextWithShadow(textRenderer, status, width / 2, height - 18, 0xFFBDA5F5);
    }

    private void paint(Config c, int x, int y) {
        if (client == null) return;
        long window = client.getWindow().getHandle();
        boolean draw = GLFW.glfwGetMouseButton(window, GLFW.GLFW_MOUSE_BUTTON_LEFT) == GLFW.GLFW_PRESS;
        boolean erase = GLFW.glfwGetMouseButton(window, GLFW.GLFW_MOUSE_BUTTON_RIGHT) == GLFW.GLFW_PRESS;
        if ((!draw && !erase) || x < 0 || y < 0 || x >= GRID_SIZE * CELL || y >= GRID_SIZE * CELL) return;
        int row = y / CELL;
        int col = x / CELL;
        if (draw) c.crosshairRows[row] |= 1 << col;
        else c.crosshairRows[row] &= ~(1 << col);
    }

    @Override
    public void renderBackground(DrawContext context, int mouseX, int mouseY, float delta) { }

    @Override
    public void removed() {
        AuraClient.config.save();
    }

    @Override
    public boolean shouldPause() { return false; }
}
