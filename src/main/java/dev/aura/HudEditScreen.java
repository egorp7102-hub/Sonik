package dev.aura;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

/** Редактор HUD: выбор элемента, перетаскивание, изменение размера и сброс позиции. */
public class HudEditScreen extends Screen {
    private static final String[] LABELS = {"Инфо", "Клавиши", "Броня", "Предметы", "Эффекты"};
    private String selected = "info";
    private String dragged;
    private boolean wasDown;
    private boolean changed;
    private int offsetX;
    private int offsetY;

    public HudEditScreen() {
        super(Text.literal("Aura HUD Editor"));
    }

    @Override
    protected void init() {
        Hud.editing = true;
        int selectorWidth = Math.min(78, Math.max(54, (width - 24) / Hud.ELEMENTS.length));
        int total = selectorWidth * Hud.ELEMENTS.length;
        int startX = (width - total) / 2;
        for (int i = 0; i < Hud.ELEMENTS.length; i++) {
            String id = Hud.ELEMENTS[i];
            String label = LABELS[i];
            button(label, startX + i * selectorWidth, 20, selectorWidth - 3, 20, () -> selected = id);
        }

        int y = height / 2 + 42;
        button("Размер -10%", width / 2 - 155, y, 150, 20, () -> resize(-10));
        button("Размер +10%", width / 2 + 5, y, 150, 20, () -> resize(10));
        button("Сбросить элемент", width / 2 - 155, y + 24, 150, 20, this::resetSelected);
        button("Сбросить всё", width / 2 + 5, y + 24, 150, 20, this::resetAll);
        button("Готово", width / 2 - 75, y + 50, 150, 20, this::close);
    }

    private void button(String label, int x, int y, int w, int h, Runnable action) {
        addDrawableChild(ButtonWidget.builder(Text.literal(label), pressed -> action.run())
                .dimensions(x, y, w, h).build());
    }

    private void resize(int step) {
        Config.Pos pos = Hud.position(selected);
        pos.scale = Math.max(10, Math.min(100, pos.scale + step));
        AuraClient.config.save();
    }

    private void resetSelected() {
        AuraClient.config.hud.remove(selected);
        AuraClient.config.save();
    }

    private void resetAll() {
        AuraClient.config.hud.clear();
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
        context.drawCenteredTextWithShadow(textRenderer, "Выбери элемент сверху или перетащи его мышью",
                width / 2, height / 2 - 15, 0xFFFFFFFF);
        context.drawCenteredTextWithShadow(textRenderer,
                "Выбрано: " + labelFor(selected) + "  •  Размер: " + Hud.position(selected).scale + "%",
                width / 2, height / 2 + 2, 0xFFB48CFF);
    }

    private String labelFor(String id) {
        for (int i = 0; i < Hud.ELEMENTS.length; i++) {
            if (Hud.ELEMENTS[i].equals(id)) return LABELS[i];
        }
        return id;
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
                if (b != null && mouseX >= b[0] && mouseX <= b[0] + b[2]
                        && mouseY >= b[1] && mouseY <= b[1] + b[3]) {
                    selected = id;
                    dragged = id;
                    offsetX = mouseX - b[0];
                    offsetY = mouseY - b[1];
                    break;
                }
            }
        }
        if (down && dragged != null) {
            Config.Pos pos = Hud.position(dragged);
            int[] bounds = Hud.BOUNDS.get(dragged);
            int elementWidth = bounds == null ? 1 : Math.max(1, bounds[2]);
            int elementHeight = bounds == null ? 1 : Math.max(1, bounds[3]);
            float maxX = Math.max(0f, (width - elementWidth) / (float) width);
            float maxY = Math.max(0f, (height - elementHeight) / (float) height);
            pos.x = Math.max(0f, Math.min(maxX, (mouseX - offsetX) / (float) width));
            pos.y = Math.max(0f, Math.min(maxY, (mouseY - offsetY) / (float) height));
            changed = true;
        }
        if (!down && wasDown) {
            dragged = null;
            if (changed) {
                AuraClient.config.save();
                changed = false;
            }
        }
        wasDown = down;
    }

    @Override
    public void removed() {
        Hud.editing = false;
        if (changed) AuraClient.config.save();
        AuraClient.config.save();
    }

    @Override
    public boolean shouldPause() {
        return false;
    }
}
