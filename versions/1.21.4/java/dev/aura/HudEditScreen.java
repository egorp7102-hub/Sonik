package dev.aura;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

/** Редактор HUD: элементы перетаскиваются мышью, размер меняется кнопками от 10% до 100%. */
public class HudEditScreen extends Screen {
    private String selected = "info";
    private String dragged;
    private boolean wasDown;
    private int offsetX;
    private int offsetY;

    public HudEditScreen() {
        super(Text.literal("Редактор HUD"));
    }

    @Override
    protected void init() {
        Hud.editing = true;
        int y = height / 2 + 20;
        button("Размер -10%", width / 2 - 155, y, () -> resize(-10));
        button("Размер +10%", width / 2 + 5, y, () -> resize(10));
        button("Сбросить всё", width / 2 - 155, y + 24, () -> { AuraClient.config.hud.clear(); AuraClient.config.save(); });
        button("Готово", width / 2 + 5, y + 24, () -> close());
    }

    private void button(String label, int x, int y, Runnable action) {
        addDrawableChild(ButtonWidget.builder(Text.literal(label), pressed -> action.run())
                .dimensions(x, y, 150, 20).build());
    }

    private void resize(int step) {
        Config.Pos pos = Hud.position(selected);
        pos.scale = Math.max(10, Math.min(100, pos.scale + step));
        AuraClient.config.save();
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        drag(mouseX, mouseY);
        super.render(context, mouseX, mouseY, delta);
        for (String id : Hud.ELEMENTS) {
            int[] b = Hud.BOUNDS.get(id);
            if (b == null || b[3] == 0) continue;
            int color = id.equals(selected) ? 0xFFB48CFF : 0x80FFFFFF;
            context.fill(b[0] - 1, b[1] - 1, b[0] + b[2] + 1, b[1], color);
            context.fill(b[0] - 1, b[1] + b[3], b[0] + b[2] + 1, b[1] + b[3] + 1, color);
            context.fill(b[0] - 1, b[1], b[0], b[1] + b[3], color);
            context.fill(b[0] + b[2], b[1], b[0] + b[2] + 1, b[1] + b[3], color);
        }
        context.drawCenteredTextWithShadow(textRenderer, "Перетаскивай элементы мышью", width / 2, height / 2 - 8, 0xFFFFFFFF);
        context.drawCenteredTextWithShadow(textRenderer, "Выбрано: " + selected + ", размер " + Hud.position(selected).scale + "%",
                width / 2, height / 2 + 6, 0xFFB48CFF);
    }

    /** Без размытия, иначе элементы HUD плохо видно. */
    @Override
    public void renderBackground(DrawContext context, int mouseX, int mouseY, float delta) {
    }

    private void drag(int mouseX, int mouseY) {
        boolean down = GLFW.glfwGetMouseButton(client.getWindow().getHandle(), GLFW.GLFW_MOUSE_BUTTON_LEFT) == GLFW.GLFW_PRESS;
        if (down && !wasDown) {
            for (String id : Hud.ELEMENTS) {
                int[] b = Hud.BOUNDS.get(id);
                if (b != null && mouseX >= b[0] && mouseX <= b[0] + b[2] && mouseY >= b[1] && mouseY <= b[1] + b[3]) {
                    selected = id;
                    dragged = id;
                    offsetX = mouseX - b[0];
                    offsetY = mouseY - b[1];
                }
            }
        }
        if (down && dragged != null) {
            Config.Pos pos = Hud.position(dragged);
            pos.x = Math.max(0f, Math.min(0.98f, (mouseX - offsetX) / (float) width));
            pos.y = Math.max(0f, Math.min(0.98f, (mouseY - offsetY) / (float) height));
            AuraClient.config.save();
        }
        if (!down) dragged = null;
        wasDown = down;
    }

    @Override
    public void removed() {
        Hud.editing = false;
        AuraClient.config.save();
    }

    @Override
    public boolean shouldPause() {
        return false;
    }
}
