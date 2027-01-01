package dev.aura;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.multiplayer.MultiplayerScreen;
import net.minecraft.client.gui.screen.option.OptionsScreen;
import net.minecraft.client.gui.screen.world.SelectWorldScreen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Главное меню Aura: тёмный фон, часы, кнопки по центру, справа скин и «Косметика». */
public class AuraTitleScreen extends Screen {
    private static final String[] DIGITS = {
            "111101101101111", "010110010010111", "111001111100111", "111001111001111", "101101111001001",
            "111100111001111", "111100111101111", "111001001001001", "111101111101111", "111101111001111"};

    private final List<ButtonWidget> buttons = new ArrayList<>();
    private final List<String> labels = new ArrayList<>();
    private int logoY;

    public AuraTitleScreen() {
        super(Text.literal("Aura"));
    }

    @Override
    protected void init() {
        buttons.clear();
        labels.clear();
        int w = 210;
        int h = 22;
        int x = width / 2 - w / 2;
        int y = height / 2 - 10;
        logoY = y - 28;
        add("Одиночная игра", x, y, w, h, () -> client.setScreen(new SelectWorldScreen(this)));
        add("Сетевая игра", x, y + 28, w, h, () -> client.setScreen(new MultiplayerScreen(this)));
        add("Aura меню", x, y + 56, w, h, () -> client.setScreen(new AuraScreen()));
        add("Настройки", x, y + 84, w / 2 - 3, h, () -> client.setScreen(new OptionsScreen(this, client.options)));
        add("Выход", x + w / 2 + 3, y + 84, w / 2 - 3, h, () -> client.scheduleStop());
        int bw = 104;
        add("Косметика", width - bw - 14, height - 44, bw, 20, () -> client.setScreen(new CosmeticsScreen(this)));
    }

    private void add(String label, int x, int y, int w, int h, Runnable action) {
        ButtonWidget button = ButtonWidget.builder(Text.literal(label), b -> action.run()).dimensions(x, y, w, h).build();
        button.setAlpha(0f);
        addDrawableChild(button);
        buttons.add(button);
        labels.add(label);
    }

    @Override
    public void renderBackground(DrawContext context, int mouseX, int mouseY, float delta) {
        if (MenuFx.background(context, width, height)) return;
        context.fillGradient(0, 0, width, height, 0xFF211344, 0xFF070914);
        context.fillGradient(0, height / 3, width, height, 0x00120B28, 0xD8050814);
        int cx = width / 2;
        int cy = Math.max(58, height / 2 - 112);
        float pulse = 0.5f + 0.5f * (float) Math.sin(System.currentTimeMillis() / 850.0);
        for (int i = 9; i >= 0; i--) {
            int radius = 24 + i * 13 + (int) (pulse * 5);
            int alpha = Math.max(5, 30 - i * 2);
            int color = (alpha << 24) | 0x007A42FF;
            context.fill(cx - radius, cy - radius, cx + radius, cy + radius, color);
        }
        for (int i = 0; i < 18; i++) {
            double phase = System.currentTimeMillis() / 1700.0 + i * 1.7;
            int px = Math.floorMod((int) (i * 137 + Math.sin(phase) * 24), Math.max(1, width));
            int py = Math.floorMod((int) (i * 83 + Math.cos(phase) * 18), Math.max(1, height));
            context.fill(px, py, px + 2, py + 2, 0x887F65D9);
        }
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        MenuFx.festive(context, width, height);
        super.render(context, mouseX, mouseY, delta);
        // часы
        String time = LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm"));
        int unit = 5;
        int digitW = 3 * unit;
        int total = 4 * digitW + 3 * unit + 3 * unit;
        int cx = width / 2 - total / 2;
        int cy = Math.max(14, height / 2 - 100);
        int px = cx;
        for (int i = 0; i < time.length(); i++) {
            char ch = time.charAt(i);
            if (ch == ':') {
                context.fill(px + unit, cy + 2 * unit - 1, px + 2 * unit, cy + 3 * unit - 1, 0xFFEAF0FF);
                context.fill(px + unit, cy + 4 * unit - 1, px + 2 * unit, cy + 5 * unit - 1, 0xFFEAF0FF);
                px += 3 * unit;
            } else {
                String bits = DIGITS[ch - '0'];
                for (int r = 0; r < 5; r++) {
                    for (int k = 0; k < 3; k++) {
                        if (bits.charAt(r * 3 + k) == '1') {
                            context.fill(px + k * unit, cy + r * unit, px + (k + 1) * unit, cy + (r + 1) * unit, 0xFFEAF0FF);
                        }
                    }
                }
                px += digitW + unit;
            }
        }
        String date = LocalDate.now().format(DateTimeFormatter.ofPattern("EEEE, d MMMM", new Locale("ru")));
        context.drawCenteredTextWithShadow(textRenderer, date, width / 2, cy + 5 * unit + 8, 0xFF9AA6C8);

        // логотип
        context.drawCenteredTextWithShadow(textRenderer, "A U R A", width / 2, logoY - 13, 0xFFFFFFFF);
        context.drawCenteredTextWithShadow(textRenderer, "CLIENT  •  YOUR WORLD, YOUR STYLE", width / 2, logoY + 2, 0xFFB9A5FF);
        // кнопки
        for (int i = 0; i < buttons.size(); i++) {
            ButtonWidget b = buttons.get(i);
            boolean hover = b.isHovered();
            boolean primary = labels.get(i).equals("Aura меню");
            int fill = primary ? (hover ? 0xFF8C70FF : 0xFF7A5CFF) : (hover ? 0xFF1B2744 : 0xFF121A2E);
            int edge = primary ? 0xFFB8A6FF : (hover ? 0xFF8FA2FF : 0xFF2A3656);
            Island.pill(context, b.getX(), b.getY(), b.getWidth(), b.getHeight(), edge);
            Island.pill(context, b.getX() + 1, b.getY() + 1, b.getWidth() - 2, b.getHeight() - 2, fill);
            context.drawCenteredTextWithShadow(textRenderer, labels.get(i), b.getX() + b.getWidth() / 2,
                    b.getY() + (b.getHeight() - 8) / 2, hover ? 0xFFFFFFFF : 0xFFC9D2F0);
        }
        // скин справа
        ButtonWidget cosmetics = buttons.get(buttons.size() - 1);
        int u = Math.max(2, Math.min(4, (cosmetics.getY() - 30) / 36));
        int figX = cosmetics.getX() + cosmetics.getWidth() / 2;
        Skin3D.draw(context, figX, cosmetics.getY() - 10 - 32 * u, u, Skin3D.yawFor(mouseX, figX, width));
        context.drawTextWithShadow(textRenderer, "AURA CLIENT 1.3.0  •  MINECRAFT 1.21.11", 12, height - 16, 0xFF8E83B8);
        context.drawTextWithShadow(textRenderer, "RIGHT SHIFT  •  CLIENT MENU", width - 174, height - 16, 0xFF8E83B8);
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return false;
    }
}
