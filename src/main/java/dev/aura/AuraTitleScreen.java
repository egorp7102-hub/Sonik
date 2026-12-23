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
        context.fillGradient(0, 0, width, height, 0xFF111C38, 0xFF060914);
        context.fill(0, 0, width, 1, 0x00000000);
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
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
        context.drawCenteredTextWithShadow(textRenderer, "Aura", width / 2, logoY, 0xFFEDEBFF);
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
        context.drawTextWithShadow(textRenderer, "Aura Client 1.3.0  /  Minecraft 1.21.11", 8, height - 14, 0xFF6C7899);
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return false;
    }
}
