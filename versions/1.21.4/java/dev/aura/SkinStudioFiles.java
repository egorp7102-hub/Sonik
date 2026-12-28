package dev.aura;

import net.fabricmc.loader.api.FabricLoader;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

/** Safe local skin gallery storage shared by Aura's in-game skin editor. */
public final class SkinStudioFiles {
    public static final int SIZE = 64;
    private static final Path CONFIG = FabricLoader.getInstance().getConfigDir();
    private static final Path ACTIVE = CONFIG.resolve("aura_skin.png");
    private static final Path GALLERY = CONFIG.resolve("aura_skins");

    private SkinStudioFiles() {}

    public static BufferedImage blank() {
        return new BufferedImage(SIZE, SIZE, BufferedImage.TYPE_INT_ARGB);
    }

    public static BufferedImage loadActive() {
        try {
            if (Files.isRegularFile(ACTIVE)) return readSkin(ACTIVE);
        } catch (IOException error) {
            System.err.println("Aura: не удалось открыть активный скин: " + error.getMessage());
        }
        return blank();
    }

    public static BufferedImage readSkin(Path file) throws IOException {
        if (!Files.isRegularFile(file) || Files.size(file) > 2L * 1024L * 1024L) {
            throw new IOException("Файл отсутствует или слишком большой (лимит 2 МБ)");
        }
        BufferedImage source = ImageIO.read(file.toFile());
        if (source == null || source.getWidth() != SIZE || source.getHeight() != SIZE) {
            throw new IOException("Нужен PNG-скин размером ровно 64×64 пикселя");
        }
        BufferedImage copy = new BufferedImage(SIZE, SIZE, BufferedImage.TYPE_INT_ARGB);
        java.awt.Graphics2D graphics = copy.createGraphics();
        try { graphics.drawImage(source, 0, 0, null); } finally { graphics.dispose(); }
        return copy;
    }

    public static Path saveToGallery(BufferedImage image) throws IOException {
        Files.createDirectories(GALLERY);
        String stamp = java.time.LocalDateTime.now().toString()
                .replace(':', '-').replace('.', '-');
        Path file = GALLERY.resolve("skin-" + stamp + ".png");
        ImageIO.write(image, "PNG", file.toFile());
        return file;
    }

    public static void saveActive(BufferedImage image) throws IOException {
        Files.createDirectories(CONFIG);
        Path temporary = ACTIVE.resolveSibling("aura_skin.png.tmp");
        if (!ImageIO.write(image, "PNG", temporary.toFile())) {
            throw new IOException("Не удалось создать PNG");
        }
        try {
            Files.move(temporary, ACTIVE, java.nio.file.StandardCopyOption.REPLACE_EXISTING,
                    java.nio.file.StandardCopyOption.ATOMIC_MOVE);
        } catch (java.nio.file.AtomicMoveNotSupportedException ignored) {
            Files.move(temporary, ACTIVE, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        }
    }

    public static List<Path> gallery() {
        try {
            Files.createDirectories(GALLERY);
            try (Stream<Path> files = Files.list(GALLERY)) {
                return files.filter(Files::isRegularFile)
                        .filter(path -> path.getFileName().toString().toLowerCase(java.util.Locale.ROOT).endsWith(".png"))
                        .sorted(Comparator.comparingLong(SkinStudioFiles::modified).reversed())
                        .limit(8).toList();
            }
        } catch (IOException error) {
            System.err.println("Aura: не удалось прочитать галерею скинов: " + error.getMessage());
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
