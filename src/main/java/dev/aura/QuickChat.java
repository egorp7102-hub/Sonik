package dev.aura;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/** Готовое сообщение в чат по кнопке. Одно нажатие, одно сообщение, не чаще раза в 5 секунд. */
public final class QuickChat {
    static final String[] NAMES = {"gg", "всем привет", "с Новым годом", "спасибо за игру", "свой текст (файл)"};
    private static final String[] TEXTS = {"gg", "Всем привет!", "С Новым годом!", "Спасибо за игру!"};
    private static long sentAt;

    private QuickChat() {
    }

    private static Path file() {
        return FabricLoader.getInstance().getConfigDir().resolve("aura_message.txt");
    }

    public static void send(MinecraftClient client) {
        if (client.player == null || client.currentScreen != null) return;
        long now = System.currentTimeMillis();
        if (now - sentAt < 5000) return;
        int index = Math.floorMod(AuraClient.config.quickMessage, NAMES.length);
        String text = index < TEXTS.length ? TEXTS[index] : custom();
        if (text.isEmpty() || text.equals("/")) {
            Notifications.show(client, "Напиши текст в config/aura_message.txt");
            return;
        }
        sentAt = now;
        if (text.startsWith("/")) {
            client.player.networkHandler.sendChatCommand(text.substring(1));
        } else {
            client.player.networkHandler.sendChatMessage(text);
        }
    }

    /** Первая строка файла. Если файла нет, создаём пример. */
    private static String custom() {
        try {
            if (!Files.exists(file())) {
                Files.writeString(file(), "Привет!", StandardCharsets.UTF_8);
            }
            for (String line : Files.readAllLines(file(), StandardCharsets.UTF_8)) {
                String text = line.replace("\uFEFF", "").trim();
                if (!text.isEmpty()) return text.length() > 250 ? text.substring(0, 250) : text;
            }
        } catch (Exception e) {
            System.err.println("Aura: не удалось прочитать сообщение: " + e);
        }
        return "";
    }
}
