package dev.aura;

import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;

/** Колесо быстрых фраз: одна кнопка, одно сообщение. */
public class PhraseScreen extends Screen {
    private static final String[] PHRASES = {"Ко мне!", "Помоги!", "Иду", "Стой", "Спасибо!", "Осторожно!", "Мои координаты", "gg"};
    private static long sentAt;

    public PhraseScreen() {
        super(Text.literal("Быстрые фразы"));
    }

    @Override
    protected void init() {
        int radius = Math.min(100, height / 3);
        for (int i = 0; i < PHRASES.length; i++) {
            double a = i * Math.PI * 2 / PHRASES.length - Math.PI / 2;
            int x = width / 2 + (int) (Math.cos(a) * radius * 1.6) - 50;
            int y = height / 2 + (int) (Math.sin(a) * radius) - 10;
            String phrase = PHRASES[i];
            addDrawableChild(ButtonWidget.builder(Text.literal(phrase), button -> send(phrase))
                    .dimensions(x, y, 100, 20).build());
        }
    }

    private void send(String phrase) {
        long now = System.currentTimeMillis();
        if (client.player != null && now - sentAt >= 3000) {
            sentAt = now;
            String text = phrase.equals("Мои координаты")
                    ? "Я тут: " + client.player.getBlockX() + " " + client.player.getBlockY() + " " + client.player.getBlockZ()
                    : phrase;
            client.player.networkHandler.sendChatMessage(text);
        }
        client.setScreen(null);
    }

    @Override
    public boolean shouldPause() {
        return false;
    }
}
