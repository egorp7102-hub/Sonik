package dev.aura;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

/** Круг танцев: держите B, наведите на танец и отпустите. */
public final class EmoteWheelScreen extends Screen {
    private static final int INNER = 34;
    private static final int OUTER = 100;
    private int selected = -1;

    public EmoteWheelScreen() {
        super(Text.literal("Танцы"));
    }

    private int pick(int mouseX, int mouseY) {
        double dx = mouseX - width / 2.0;
        double dy = mouseY - height / 2.0;
        if (dx * dx + dy * dy < INNER * INNER) return -1;
        int n = Emotes.NAMES.length;
        double angle = Math.atan2(dx, -dy);   // 0 сверху, по часовой стрелке
        return Math.floorMod((int) Math.round(angle / (Math.PI * 2 / n)), n);
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        selected = pick(mouseX, mouseY);
        int cx = width / 2;
        int cy = height / 2;
        int n = Emotes.NAMES.length;
        // кольцо рисуется горизонтальными полосками по 2 пикселя
        for (int y = -OUTER; y < OUTER; y += 2) {
            int from = 0;
            int sector = -2;
            for (int x = -OUTER; x <= OUTER; x += 2) {
                int d = (x + 1) * (x + 1) + (y + 1) * (y + 1);
                int now = x < OUTER && d <= OUTER * OUTER && d >= INNER * INNER ? pick(cx + x + 1, cy + y + 1) : -2;
                if (now != sector) {
                    if (sector >= 0) {
                        int color = sector == selected ? 0xE08B4DFF : (sector % 2 == 0 ? 0xB0201838 : 0xB02A2048);
                        context.fill(cx + from, cy + y, cx + x, cy + y + 2, color);
                    }
                    from = x;
                    sector = now;
                }
            }
        }
        for (int i = 0; i < n; i++) {
            double a = i * Math.PI * 2 / n;
            int x = cx + (int) Math.round(Math.sin(a) * (INNER + OUTER) / 2.0);
            int y = cy - (int) Math.round(Math.cos(a) * (INNER + OUTER) / 2.0) - 4;
            context.drawCenteredTextWithShadow(textRenderer, Text.literal(Emotes.NAMES[i]), x, y, 0xFFFFFFFF);
        }
        context.drawCenteredTextWithShadow(textRenderer, title, cx, cy - 4, 0xFFC9A0FF);
        // клавишу отпустили: запускаем выбранный танец и закрываемся
        if (GLFW.glfwGetKey(client.getWindow().getHandle(), Emotes.keyCode()) != GLFW.GLFW_PRESS) {
            int choice = selected;
            client.setScreen(null);
            if (choice >= 0) Emotes.play(client, choice);
            else Emotes.stop(client);
        }
    }

    @Override
    public boolean shouldPause() {
        return false;
    }
}
