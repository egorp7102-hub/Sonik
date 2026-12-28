package dev.aura;

import com.google.gson.Gson;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.PlayerListEntry;

import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

/** Список друзей из лаунчера: показывает, кто из них сейчас на том же сервере. */
public final class Friends {
    private static String[] names = new String[0];

    public static void load() {
        try {
            String json = Files.readString(FabricLoader.getInstance().getConfigDir().resolve("aura_friends.json"));
            String[] read = new Gson().fromJson(json, String[].class);
            if (read != null) names = read;
        } catch (Exception ignored) {
            // списка ещё нет
        }
    }

    /** Проверяет имя игрока по локальному списку друзей. */
    public static boolean isFriend(String playerName) {
        if (playerName == null || playerName.isBlank()) return false;
        for (String name : names) {
            if (name != null && name.equalsIgnoreCase(playerName)) return true;
        }
        return false;
    }

    public static String online(MinecraftClient client) {
        if (names.length == 0 || client.getNetworkHandler() == null) return null;
        List<String> found = new ArrayList<>();
        for (PlayerListEntry entry : client.getNetworkHandler().getPlayerList()) {
            String player = entry.getProfile().name();
            for (String name : names) {
                if (name != null && name.equalsIgnoreCase(player)) found.add(player);
            }
        }
        return found.isEmpty() ? null : String.join(", ", found);
    }
}
