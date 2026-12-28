package dev.aura;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

/** Рисование своего прицела на сетке 15x15. Левая кнопка рисует, правая стирает. */
public class CrosshairScreen extends Screen {
    private static final int SIZE = 15;
    private static final int CELL = 9;
    private static final String[] COLOR_NAMES = {"фиолетовый", "белый", "красный", "зелёный", "жёлтый", "голубой"};

    public CrosshairScreen() {
        super(Text.literal("Свой прицел"));
    }

    @Override
    protected void init() {
        Config c = AuraClient.config;
        int x = width / 2 + 78;
        addDrawableChild(ButtonWidget.builder(Text.literal("Цвет: " + COLOR_NAMES[Math.floorMod(c.crosshairColor, COLOR_NAMES.length)]), pressed -> {
            c.crosshairColor = (c.crosshairColor + 1) % COLOR_NAMES.length;
            clearAndInit();
        }).dimensions(x, 40, 100, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("Очистить"), pressed -> c.crosshairRows = new int[SIZE])
                .dimensions(x, 64, 100, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("Сбросить"), pressed -> c.crosshairRows = Config.defaultCrosshair())
                .dimensions(x, 88, 100, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("Готово"), pressed -> close())
                .dimensions(x, 112, 100, 20).build());
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        Config c = AuraClient.config;
        int left = width / 2 - SIZE * CELL / 2 - 10;
        int top = 30;
        paint(c, mouseX - left, mouseY - top);
        context.fill(0, 0, width, height, 0xA0000000);
        super.render(context, mouseX, mouseY, delta);
        context.drawCenteredTextWithShadow(textRenderer, "Левая кнопка рисует, правая стирает", width / 2, 12, 0xFFFFFFFF);
        int color = Hud.crosshairColor();
        for (int row = 0; row < SIZE; row++) {
            for (int col = 0; col < SIZE; col++) {
                boolean on = (c.crosshairRows[row] & (1 << col)) != 0;
                boolean center = row == SIZE / 2 || col == SIZE / 2;
                context.fill(left + col * CELL, top + row * CELL, left + col * CELL + CELL - 1, top + row * CELL + CELL - 1,
                        on ? color : center ? 0xFF4A4460 : 0xFF2A2638);
            }
        }
    }

    private void paint(Config c, int x, int y) {
        long window = client.getWindow().getHandle();
        boolean draw = GLFW.glfwGetMouseButton(window, GLFW.GLFW_MOUSE_BUTTON_LEFT) == GLFW.GLFW_PRESS;
        boolean erase = GLFW.glfwGetMouseButton(window, GLFW.GLFW_MOUSE_BUTTON_RIGHT) == GLFW.GLFW_PRESS;
        if ((!draw && !erase) || x < 0 || y < 0 || x >= SIZE * CELL || y >= SIZE * CELL) return;
        if (draw) c.crosshairRows[y / CELL] |= 1 << (x / CELL);
        else c.crosshairRows[y / CELL] &= ~(1 << (x / CELL));
    }

    @Override
    public void renderBackground(DrawContext context, int mouseX, int mouseY, float delta) {
    }

    @Override
    public void removed() {
        AuraClient.config.crosshair = 4;
        AuraClient.config.save();
    }

    @Override
    public boolean shouldPause() {
        return false;
    }
}
