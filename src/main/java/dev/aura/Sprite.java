package dev.aura;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.InputStream;

/** Картинка, нарисованная в мире цветными квадратами (для эффектов убийства). */
final class Sprite {
    private final String path;
    private BufferedImage image;
    private boolean tried;

    Sprite(String name) {
        this.path = "/assets/aura/textures/fx/" + name + ".png";
    }

    private BufferedImage image() {
        if (!tried) {
            tried = true;
            try (InputStream in = Sprite.class.getResourceAsStream(path)) {
                if (in != null) image = ImageIO.read(in);
            } catch (Exception ignored) {
                image = null;
            }
        }
        return image;
    }

    /**
     * height - высота в пикселях модели (16 = блок), bottom - где низ картинки.
     * Всё ниже уровня земли (y < 0) не рисуется. split разбрасывает куски: 0 - картинка целая.
     */
    void draw(Draw3D draw, float height, float bottom, float split) {
        BufferedImage img = image();
        if (img == null) return;
        int w = img.getWidth();
        int h = img.getHeight();
        float px = height / h;
        int piece = Math.max(1, h / 7);
        for (int row = 0; row < h; row++) {
            int col = 0;
            while (col < w) {
                int color = img.getRGB(col, row);
                int end = col + 1;
                while (end < w && img.getRGB(end, row) == color && (split <= 0f || end / piece == col / piece)) end++;
                if ((color >>> 24) > 127) {
                    float dx = 0f;
                    float dy = 0f;
                    if (split > 0f) {
                        float cx = (col / piece + 0.5f) * piece - w / 2f;
                        float cy = h / 2f - (row / piece + 0.5f) * piece;
                        dx = cx * px * split * 2.2f;
                        dy = cy * px * split * 1.6f - split * split * height * 0.9f;
                    }
                    float x1 = (col - w / 2f) * px + dx;
                    float x2 = (end - w / 2f) * px + dx;
                    float y1 = bottom + (h - row - 1) * px + dy;
                    float y2 = y1 + px;
                    if (y1 >= 0f) {
                        draw.face(draw.at(x1, y1, 0f), draw.at(x2, y1, 0f), draw.at(x2, y2, 0f), draw.at(x1, y2, 0f), color, 1f);
                    }
                }
                col = end;
            }
        }
    }
}
