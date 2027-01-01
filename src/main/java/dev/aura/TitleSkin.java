package dev.aura;

import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;

/** Скин справа на главном экране и кнопка «Косметика» под ним. Скин рисуется пикселями, без трёхмерной модели. */
public final class TitleSkin {
    private static BufferedImage image;
    private static boolean tried;

    static final int[] HAT_COL = {0, 0xFF222233, 0xFFF5C842, 0xFF6A3FD0, 0xFFE0A070, 0xFFB03030, 0xFFC8182B,
            0xFF444455, 0xFF88CCEE, 0xFFF5E27A, 0xFF1A1A1A, 0xFFC04040, 0xFF8A5CFF, 0xFF3FA84A, 0xFFD6B25A, 0xFF1F8A3F,
            0xFF8B5A2B, 0xFF1F8A3F,
            0xFFF4F4F8, 0xFFE0283C, 0xFF16161C, 0xFFFFD020, 0xFFB8C0D0, 0xFF3060E0, 0xFF8A5A2E, 0xFF60D050};
    static final int[] WING_COL = {0, 0xFFFFFFFF, 0xFFB01830, 0xFF8A5CFF, 0xFFFF8AD0, 0xFF9AE8FF, 0xFF2E9A4A,
            0xFFEAF6FF, 0xFFC9CDE0, 0xFFFFFFFF};
    static final int[] CAPE_COL = {0, 0xFF6A3FD0, 0xFF16161C, 0xFFC8182B, 0xFFF5C842, 0xFFC8182B, 0xFF1F8A3F};
    static final int[] PET_COL = {0, 0xFFFFFFFF, 0xFF8B5A2B, 0xFF222233, 0xFFE0A070, 0xFFE07A2B, 0xFF3FA84A, 0xFF1F8A3F,
            0xFFF2F0EA, 0xFFF2F2F2, 0xFFFFC820, 0xFF58B848, 0xFFE0E8FF, 0xFF78E060, 0xFF8A6038, 0xFFFFE048};

    public static void register() {
        ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
            if (!(screen instanceof TitleScreen)) return;
            if (AuraClient.config.customTitle) {
                client.execute(() -> {
                    if (client.currentScreen == screen) client.setScreen(new AuraTitleScreen());
                });
                return;
            }
            int bw = 104;
            int bx = width - bw - 14;
            int by = height - 44;
            Screens.getButtons(screen).add(ButtonWidget.builder(Text.literal("Косметика"),
                    button -> client.setScreen(new CosmeticsScreen(screen))).dimensions(bx, by, bw, 20).build());
            ScreenEvents.afterRender(screen).register((s, context, mouseX, mouseY, tickDelta) -> {
                int unit = Math.max(2, Math.min(4, (by - 30) / 36));
                int top = by - 10 - 32 * unit;
                figure(context, width - 14 - bw / 2, top, unit);
            });
        });
    }

    static BufferedImage skin() {
        if (!tried) {
            tried = true;
            try {
                Path file = FabricLoader.getInstance().getConfigDir().resolve("aura_skin.png");
                if (Files.exists(file)) {
                    try (InputStream in = Files.newInputStream(file)) {
                        image = ImageIO.read(in);
                    }
                }
                if (image == null) {
                    try (InputStream in = TitleSkin.class.getResourceAsStream("/assets/aura/default_skin.png")) {
                        if (in != null) image = ImageIO.read(in);
                    }
                }
            } catch (Exception e) {
                System.err.println("Aura: не удалось прочитать скин для меню: " + e);
            }
        }
        return image;
    }

    /** Сбрасывает кэш, например после смены скина в лаунчере. */
    public static void reload() {
        tried = false;
        image = null;
    }

    private static void piece(DrawContext c, BufferedImage img, int sx, int sy, int sw, int sh, int dx, int dy, int unit,
                              boolean flip, boolean overlay) {
        if (sx + sw > img.getWidth() || sy + sh > img.getHeight()) return;
        for (int j = 0; j < sh; j++) {
            for (int i = 0; i < sw; i++) {
                int argb = img.getRGB(sx + (flip ? sw - 1 - i : i), sy + j);
                int alpha = argb >>> 24;
                if (overlay && alpha < 40) continue;
                int color = 0xFF000000 | (argb & 0xFFFFFF);
                int x = dx + i * unit;
                int y = dy + j * unit;
                c.fill(x, y, x + unit, y + unit, color);
            }
        }
    }

    /** Фигурка игрока спереди с превью выбранной косметики. cx это середина, top верх головы. */
    public static void figure(DrawContext c, int cx, int top, int u) {
        Config cfg = AuraClient.config;
        BufferedImage img = skin();
        int body = top + 8 * u;
        // свечение ауры
        if (cfg.cosmetic == 2) {
            c.fill(cx - 7 * u, top - 2 * u, cx + 7 * u, top + 33 * u, 0x308A5CFF);
            c.fill(cx - 6 * u, top - u, cx + 6 * u, top + 32 * u, 0x308A5CFF);
        }
        // плащ выглядывает по краям
        if (cfg.cape > 0) {
            int col = CAPE_COL[cfg.cape % CAPE_COL.length];
            c.fill(cx - 5 * u, body, cx + 5 * u, body + 14 * u, col);
        }
        // крылья за спиной
        if (cfg.wings > 0) {
            int col = WING_COL[cfg.wings % WING_COL.length];
            for (int row = 0; row < 12; row++) {
                int w = 9 - row * 3 / 4;
                int y = body - 2 * u + row * u;
                c.fill(cx - 4 * u - w * u, y, cx - 4 * u, y + u, col);
                c.fill(cx + 4 * u, y, cx + 4 * u + w * u, y + u, col);
            }
        }
        if (img != null) {
            boolean modern = img.getHeight() >= 64;
            piece(c, img, 8, 8, 8, 8, cx - 4 * u, top, u, false, false);
            piece(c, img, 20, 20, 8, 12, cx - 4 * u, body, u, false, false);
            piece(c, img, 44, 20, 4, 12, cx - 8 * u, body, u, false, false);
            piece(c, img, 4, 20, 4, 12, cx - 4 * u, top + 20 * u, u, false, false);
            if (modern) {
                piece(c, img, 36, 52, 4, 12, cx + 4 * u, body, u, false, false);
                piece(c, img, 20, 52, 4, 12, cx, top + 20 * u, u, false, false);
            } else {
                piece(c, img, 44, 20, 4, 12, cx + 4 * u, body, u, true, false);
                piece(c, img, 4, 20, 4, 12, cx, top + 20 * u, u, true, false);
            }
            if (modern) {
                piece(c, img, 40, 8, 8, 8, cx - 4 * u, top, u, false, true);
                piece(c, img, 20, 36, 8, 12, cx - 4 * u, body, u, false, true);
                piece(c, img, 44, 36, 4, 12, cx - 8 * u, body, u, false, true);
                piece(c, img, 52, 52, 4, 12, cx + 4 * u, body, u, false, true);
                piece(c, img, 4, 36, 4, 12, cx - 4 * u, top + 20 * u, u, false, true);
                piece(c, img, 4, 52, 4, 12, cx, top + 20 * u, u, false, true);
            }
        } else {
            c.fill(cx - 4 * u, top, cx + 4 * u, top + 32 * u, 0xFF8A5CFF);
        }
        // шляпа
        if (cfg.hat > 0) {
            int col = HAT_COL[cfg.hat % HAT_COL.length];
            c.fill(cx - 5 * u, top - u, cx + 5 * u, top, col);
            c.fill(cx - 4 * u, top - 3 * u, cx + 4 * u, top - u, col);
        }
        // нимб
        if (cfg.cosmetic == 1) {
            int y = top - (cfg.hat > 0 ? 5 : 3) * u;
            c.fill(cx - 3 * u, y, cx + 3 * u, y + u, 0xFFFFE27A);
            c.fill(cx - 4 * u, y + u, cx - 3 * u, y + 2 * u, 0xFFFFE27A);
            c.fill(cx + 3 * u, y + u, cx + 4 * u, y + 2 * u, 0xFFFFE27A);
        }
        // питомец рядом
        if (cfg.petType > 0) {
            int col = PET_COL[cfg.petType % PET_COL.length];
            int px = cx + 9 * u;
            c.fill(px, top + 26 * u, px + 4 * u, top + 32 * u, col);
            c.fill(px + u, top + 24 * u, px + 3 * u, top + 26 * u, col);
        }
    }

    public static MinecraftClient client() {
        return MinecraftClient.getInstance();
    }
}
