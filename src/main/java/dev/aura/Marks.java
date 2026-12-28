package dev.aura;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Vec3d;

/** Метки: ставишь точку в мире, видишь в небе ромб, а на экране имя и расстояние. */
public final class Marks {
    private static final int MAX = 24;
    private static final int[] COLORS = {0xFFFFD45C, 0xFF55DFFF, 0xFFFF6B8A, 0xFF8FE36A, 0xFFB78CFF, 0xFFFFA64D};

    public static int color(Config.Mark mark) {
        int index = mark == null ? 0 : Math.floorMod(mark.colorIndex, COLORS.length);
        return COLORS[index];
    }

    public static String colorName(Config.Mark mark) {
        String[] names = {"Золотой", "Голубой", "Розовый", "Зелёный", "Фиолетовый", "Оранжевый"};
        int index = mark == null ? 0 : Math.floorMod(mark.colorIndex, names.length);
        return names[index];
    }

    public static void nextColor(Config.Mark mark) {
        if (mark != null) mark.colorIndex = Math.floorMod(mark.colorIndex + 1, COLORS.length);
    }

    public static String iconName(Config.Mark mark) {
        String[] names = {"Обычная", "Дом", "Шахта", "Деревня", "Портал"};
        int index = mark == null ? 0 : Math.floorMod(mark.iconIndex, names.length);
        return names[index];
    }

    public static String iconSymbol(Config.Mark mark) {
        String[] symbols = {"•", "Д", "Ш", "В", "П"};
        int index = mark == null ? 0 : Math.floorMod(mark.iconIndex, symbols.length);
        return symbols[index];
    }

    public static void nextIcon(Config.Mark mark) {
        if (mark != null) mark.iconIndex = Math.floorMod(mark.iconIndex + 1, 5);
    }

    public static void add(MinecraftClient client) {
        if (client.player == null) return;
        Config c = AuraClient.config;
        Config.Mark mark = new Config.Mark();
        mark.name = "Метка " + (c.markList.size() + 1);
        if (client.crosshairTarget instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK) {
            mark.x = hit.getPos().x;
            mark.y = hit.getPos().y + 0.1;
            mark.z = hit.getPos().z;
        } else {
            mark.x = client.player.getX();
            mark.y = client.player.getY();
            mark.z = client.player.getZ();
        }
        c.markList.add(mark);
        while (c.markList.size() > MAX) c.markList.remove(0);
        c.save();
    }

    public static void removeLast() {
        Config c = AuraClient.config;
        if (c.markList.isEmpty()) return;
        c.markList.remove(c.markList.size() - 1);
        c.save();
    }

    public static void clear() {
        AuraClient.config.markList.clear();
        AuraClient.config.save();
    }

    /** Ромб, луч и кольцо в самом мире. */
    public static void world(MinecraftClient client, long now) {
        Config c = AuraClient.config;
        if (!c.marks || client.player == null) return;
        for (Config.Mark mark : c.markList) {
            double dist = Math.sqrt(client.player.squaredDistanceTo(mark.x, mark.y, mark.z));
            if (dist > 300) continue;
            float bob = (float) Math.sin(now * 0.003 + mark.x) * 0.12f;
            int markColor = color(mark);
            Draw3D diamond = new Draw3D(mark.x, mark.y + 1.5 + bob, mark.z, now * 0.08f);
            diamond.rotX(45f).rotZ(45f);
            diamond.cube(-2.4f, -2.4f, -2.4f, 2.4f, 2.4f, 2.4f, markColor);
            Draw3D base = new Draw3D(mark.x, mark.y + 0.03, mark.z, 0);
            base.ring(0.35f, 0.5f, 0f, 20, markColor);
            base.line(0, 0, 0, 0, 1.2, 0, (markColor & 0x00FFFFFF) | 0xAA000000, 4f);
        }
    }

    /** Имя и расстояние на экране. Положение считаем сами по взгляду и FOV. */
    public static void hud(DrawContext context, MinecraftClient client) {
        Config c = AuraClient.config;
        if (!c.marks || client.player == null || c.markList.isEmpty() || client.currentScreen != null) return;
        int w = context.getScaledWindowWidth();
        int h = context.getScaledWindowHeight();
        Vec3d eye = client.player.getEyePos();
        double yaw = Math.toRadians(client.player.getYaw());
        double pitch = Math.toRadians(client.player.getPitch());
        double fx = -Math.sin(yaw) * Math.cos(pitch);
        double fy = -Math.sin(pitch);
        double fz = Math.cos(yaw) * Math.cos(pitch);
        double rx = -Math.cos(yaw);
        double rz = -Math.sin(yaw);
        // вверх = вправо x вперёд (у вектора вправо y = 0)
        double ux = -rz * fy;
        double uy = rz * fx - rx * fz;
        double uz = rx * fy - 0 * fx;
        double fov = Math.toRadians(client.options.getFov().getValue());
        double focal = (h / 2.0) / Math.tan(fov / 2.0);
        for (Config.Mark mark : c.markList) {
            double dx = mark.x - eye.x;
            double dy = mark.y + 1.5 - eye.y;
            double dz = mark.z - eye.z;
            double depth = dx * fx + dy * fy + dz * fz;
            if (depth < 0.5) continue;
            double sx = w / 2.0 + (dx * rx + dz * rz) / depth * focal;
            double sy = h / 2.0 - (dx * ux + dy * uy + dz * uz) / depth * focal;
            if (sx < 10 || sx > w - 10 || sy < 10 || sy > h - 20) continue;
            String text = mark.name + "  " + Math.round(Math.sqrt(dx * dx + dy * dy + dz * dz)) + "m";
            int tw = client.textRenderer.getWidth(text);
            int x = (int) sx - tw / 2 - 5;
            int y = (int) sy - 18;
            Island.pill(context, x, y, tw + 10, 14, 0xD0121022);
            context.drawTextWithShadow(client.textRenderer, text, x + 5, y + 3, 0xFFEDEBFF);
        }
    }

    /** Здоровье над головой игроков рядом: сердечко и число. */
    public static void healthTags(DrawContext context, MinecraftClient client) {
        if (AutoFps.lite()) return;
        if (!AuraClient.config.nameHealth || client.player == null || client.world == null || client.currentScreen != null) return;
        int w = context.getScaledWindowWidth();
        int h = context.getScaledWindowHeight();
        Vec3d eye = client.player.getEyePos();
        double yaw = Math.toRadians(client.player.getYaw());
        double pitch = Math.toRadians(client.player.getPitch());
        double fx = -Math.sin(yaw) * Math.cos(pitch);
        double fy = -Math.sin(pitch);
        double fz = Math.cos(yaw) * Math.cos(pitch);
        double rx = -Math.cos(yaw);
        double rz = -Math.sin(yaw);
        double ux = -rz * fy;
        double uy = rz * fx - rx * fz;
        double uz = rx * fy;
        double fov = Math.toRadians(client.options.getFov().getValue());
        double focal = (h / 2.0) / Math.tan(fov / 2.0);
        for (net.minecraft.entity.player.PlayerEntity other : client.world.getPlayers()) {
            if (other == client.player || other.isInvisible()) continue;
            double dx = other.getX() - eye.x;
            double dy = other.getY() + other.getHeight() + 0.85 - eye.y;
            double dz = other.getZ() - eye.z;
            double dist = Math.sqrt(dx * dx + dy * dy + dz * dz);
            if (dist > 40) continue;
            double depth = dx * fx + dy * fy + dz * fz;
            if (depth < 0.5) continue;
            double sx = w / 2.0 + (dx * rx + dz * rz) / depth * focal;
            double sy = h / 2.0 - (dx * ux + dy * uy + dz * uz) / depth * focal;
            if (sx < 10 || sx > w - 10 || sy < 10 || sy > h - 20) continue;
            String text = "\u2764 " + Math.round(other.getHealth() / 2f * 10f) / 10f;
            int tw = client.textRenderer.getWidth(text);
            int x = (int) sx - tw / 2 - 4;
            int y = (int) sy - 5;
            Island.pill(context, x, y, tw + 8, 12, 0xB0121022);
            context.drawTextWithShadow(client.textRenderer, text, x + 4, y + 2, 0xFFFF6A7A);
        }
    }
}
