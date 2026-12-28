package dev.aura;

import net.fabricmc.loader.api.FabricLoader;

import javax.imageio.ImageIO;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

/** Local, clean-room PNG texture workspace for Aura. */
public final class TextureStudioFiles {
    public static final int MAX_DIMENSION = 512;
    public static final long MAX_BYTES = 2L * 1024L * 1024L;
    private static final Path GALLERY = FabricLoader.getInstance().getConfigDir().resolve("aura_textures");

    private TextureStudioFiles() {}

    public static BufferedImage blank() {
        return new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB);
    }

    public static BufferedImage copy(BufferedImage source) {
        BufferedImage result = new BufferedImage(source.getWidth(), source.getHeight(), BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = result.createGraphics();
        try {
            graphics.drawImage(source, 0, 0, null);
        } finally {
            graphics.dispose();
        }
        return result;
    }

    public static BufferedImage read(Path file) throws IOException {
        if (!Files.isRegularFile(file) || Files.size(file) > MAX_BYTES) {
            throw new IOException("Файл отсутствует или превышает лимит 2 МБ");
        }
        BufferedImage source = ImageIO.read(file.toFile());
        if (source == null || source.getWidth() < 1 || source.getHeight() < 1
                || source.getWidth() > MAX_DIMENSION || source.getHeight() > MAX_DIMENSION) {
            throw new IOException("Поддерживаются PNG от 1×1 до 512×512");
        }
        return copy(source);
    }

    public static Path saveToGallery(BufferedImage image) throws IOException {
        Files.createDirectories(GALLERY);
        String stamp = java.time.LocalDateTime.now().toString().replace(':', '-').replace('.', '-');
        Path target = GALLERY.resolve("texture-" + stamp + ".png");
        if (!ImageIO.write(image, "PNG", target.toFile())) {
            throw new IOException("Не удалось сохранить PNG");
        }
        return target;
    }

    public static List<Path> gallery() {
        try {
            Files.createDirectories(GALLERY);
            try (Stream<Path> files = Files.list(GALLERY)) {
                return files.filter(Files::isRegularFile)
                        .filter(path -> path.getFileName().toString().toLowerCase(java.util.Locale.ROOT).endsWith(".png"))
                        .sorted(Comparator.comparingLong(TextureStudioFiles::modified).reversed())
                        .limit(10).toList();
            }
        } catch (IOException error) {
            System.err.println("Aura: не удалось прочитать галерею текстур: " + error.getMessage());
            return List.of();
        }
    }

    private static long modified(Path path) {
        try {
            return Files.getLastModifiedTime(path).toMillis();
        } catch (IOException ignored) {
            return 0L;
        }
    }
}
