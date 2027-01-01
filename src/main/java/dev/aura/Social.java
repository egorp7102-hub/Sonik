package dev.aura;

import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.player.PlayerEntity;

import java.util.Locale;

/** Всё для игры с другом: код метки и сердечко над друзьями. */
public final class Social {
    private static final String PREFIX = "AURAM:";

    private Social() {
    }

    /** Копирует последнюю метку текстом, который друг может вставить у себя. */
    static void copyMark(MinecraftClient client) {
        Config c = AuraClient.config;
        if (c.markList.isEmpty()) {
            Notifications.show(client, "Сначала поставь метку кнопкой M");
            return;
        }
        Config.Mark m = c.markList.get(c.markList.size() - 1);
        String name = String.valueOf(m.name).replace(';', ' ');
        client.keyboard.setClipboard(PREFIX + name + ";" + Math.round(m.x) + ";" + Math.round(m.y) + ";" + Math.round(m.z));
        Notifications.show(client, "Код метки скопирован, отправь другу");
    }

    static void pasteMark(MinecraftClient client) {
        String text = client.keyboard.getClipboard();
        try {
            int start = text.indexOf(PREFIX);
            String[] parts = text.substring(start + PREFIX.length()).trim().split(";");
            if (start < 0 || parts.length < 4) throw new IllegalArgumentException();
            Config.Mark mark = new Config.Mark();
            mark.name = parts[0].length() > 24 ? parts[0].substring(0, 24) : parts[0];
            mark.x = Double.parseDouble(parts[1]);
            mark.y = Double.parseDouble(parts[2]);
            mark.z = Double.parseDouble(parts[3].split("\\s")[0]);
            mark.colorIndex = 1;
            Config c = AuraClient.config;
            c.markList.add(mark);
            while (c.markList.size() > 24) c.markList.remove(0);
            c.save();
            Notifications.show(client, String.format(Locale.ROOT, "Метка добавлена: %s", mark.name));
        } catch (Exception e) {
            Notifications.show(client, "В буфере нет кода метки");
        }
    }

    /** Сердечко над головой друзей из списка лаунчера. Видно только тебе. */
    public static void world(MinecraftClient client, float tp, long now) {
        if (!AuraClient.config.friendBadge) return;
        String[] heart = {".#.#.", "#####", "#####", ".###.", "..#.."};
        for (PlayerEntity player : client.world.getPlayers()) {
            if (player == client.player || player.isInvisible() || player.isSneaking()) continue;
            if (!Friends.isFriend(player.getGameProfile().name())) continue;
            var pos = player.getLerpedPos(tp);
            Draw3D d = new Draw3D(pos.x, pos.y + player.getHeight() + 0.75 + Math.sin(now / 350.0) * 0.05, pos.z,
                    client.player.getYaw(tp) + 180f);
            for (int row = 0; row < 5; row++) {
                for (int col = 0; col < 5; col++) {
                    if (heart[row].charAt(col) != '#') continue;
                    float x = col - 2.5f;
                    float y = 4 - row;
                    d.cube(x, y, -0.4f, x + 1, y + 1, 0.4f, 0xFFB44DFF);
                }
            }
        }
    }
}
