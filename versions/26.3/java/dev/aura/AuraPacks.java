package dev.aura;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.loader.api.FabricLoader;

import java.awt.Desktop;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Aura resource-pack catalogue. Downloads are fetched from Modrinth's official
 * API/CDN and are stored locally in the active Minecraft instance's resourcepacks
 * folder. Packs with restrictive "link to original page" terms are page-only.
 */
public final class AuraPacks {
    public static final class Pack {
        public final String name;
        public final String slug;
        public final String page;
        public final boolean pageOnly;
        public final String note;
        private final List<String> gameVersions;

        private Pack(String name, String slug, String page, boolean pageOnly,
                     String note, String... gameVersions) {
            this.name = name;
            this.slug = slug;
            this.page = page;
            this.pageOnly = pageOnly;
            this.note = note;
            this.gameVersions = Collections.unmodifiableList(Arrays.asList(gameVersions));
        }

        public boolean supports(String minecraftVersion) {
            return gameVersions.contains(minecraftVersion);
        }
    }

    private static final List<Pack> PACKS = Collections.unmodifiableList(Arrays.asList(
            new Pack("Nautilus 3D", "nautilus3d",
                    "https://modrinth.com/resourcepack/nautilus3d", false,
                    "Для отдельных моделей могут понадобиться EMF/ETF, Continuity и Respackopts.",
                    "1.21.4", "1.21.11", "26.3"),
            new Pack("Dark Smooth GUI", "dark-smooth-gui",
                    "https://modrinth.com/resourcepack/dark-smooth-gui", false,
                    "Тёмное оформление игровых окон и интерфейса.",
                    "1.21.4", "1.21.11", "26.3"),
            new Pack("Mickey Joe's Barely Default", "mickey-joes-relatively-improved-default",
                    "https://modrinth.com/resourcepack/mickey-joes-relatively-improved-default", false,
                    "Для полного набора моделей могут потребоваться дополнительные возможности EMF/ETF.",
                    "1.21.4", "1.21.11", "26.3"),
            new Pack("GUI PurpleOLED", "gui-purpleoled",
                    "https://modrinth.com/resourcepack/gui-purpleoled", false,
                    "Фиолетовый тёмный OLED-интерфейс.",
                    "1.21.4", "1.21.11", "26.3"),
            new Pack("Purple Sky Inventory", "purple-sky-inventory",
                    "https://modrinth.com/resourcepack/purple-sky-inventory", false,
                    "Фиолетовый фон инвентаря.",
                    "1.21.4", "1.21.11", "26.3"),
            new Pack("Night UI", "night-ui",
                    "https://modrinth.com/resourcepack/night-ui", false,
                    "Тёмная минималистичная тема интерфейса.",
                    "1.21.4", "1.21.11", "26.3"),
            new Pack("Sky Inventory Background", "skyinventorybackground",
                    "https://modrinth.com/resourcepack/skyinventorybackground", true,
                    "Только официальная страница автора: скачай архив оттуда и помести его в resourcepacks.",
                    "1.21.4", "1.21.11"),
            new Pack("Fresh Animations", "fresh-animations",
                    "https://modrinth.com/resourcepack/fresh-animations", false,
                    "Для анимаций существ нужны OptiFine или полноценные EMF + ETF.",
                    "1.16.5", "1.21.4", "1.21.11", "26.3"),
            new Pack("Enchantment Outlines", "glowing-glints",
                    "https://modrinth.com/resourcepack/glowing-glints", false,
                    "Для старых версий могут потребоваться дополнительные моды, указанные автором.",
                    "1.21.4", "1.21.11", "26.3"),
            new Pack("Fresh Animations: Player Extension", "fa-player-extension",
                    "https://modrinth.com/resourcepack/fa-player-extension", false,
                    "Требует Fresh Animations и полноценные EMF + ETF; облегчённые Aura-аналоги их не заменяют.",
                    "1.21.4", "1.21.11", "26.3"),
            new Pack("CozyUI+", "cozyui-plus",
                    "https://modrinth.com/resourcepack/cozyui-plus", false,
                    "HD-интерфейс; автор указывает поддержку Minecraft 1.20+.",
                    "1.21.4", "1.21.11", "26.3"),
            new Pack("Visual Effects+", "visual-effects-plus",
                    "https://modrinth.com/resourcepack/visual-effects-plus", false,
                    "Для атмосферных эффектов требуется Polytone.",
                    "1.21.11", "26.3"),
            new Pack("Clayful 512x", "clayful-512x",
                    "https://modrinth.com/resourcepack/clayful-512x", true,
                    "Только официальная страница автора; это демо/альфа 512x, не полный готовый пак.",
                    "1.16.5", "1.21.4", "1.21.11", "26.3")
    ));

    private AuraPacks() {}

    public static List<Pack> all() {
        return PACKS;
    }

    public static Path resourcePackDirectory() {
        return FabricLoader.getInstance().getGameDir().resolve("resourcepacks");
    }

    public static void openPage(Pack pack) {
        if (pack == null) return;
        openExternal(pack.page);
    }

    public static void openResourcePackFolder() {
        try {
            Path folder = resourcePackDirectory();
            Files.createDirectories(folder);
            if (Desktop.isDesktopSupported()) {
                Desktop.getDesktop().open(folder.toFile());
            }
        } catch (Exception ignored) {
        }
    }

    private static void openExternal(String address) {
        try {
            if (Desktop.isDesktopSupported()) {
                Desktop.getDesktop().browse(URI.create(address));
            }
        } catch (Exception ignored) {
        }
    }

    public static String install(Pack pack, String minecraftVersion) {
        if (pack == null) return "Ресурспак не выбран.";
        if (!pack.supports(minecraftVersion)) {
            return pack.name + " не заявлен для Minecraft " + minecraftVersion + ".";
        }
        if (pack.pageOnly) {
            return "Для " + pack.name + " открой официальную страницу автора.";
        }

        HttpURLConnection api = null;
        HttpURLConnection download = null;
        Path temporary = null;
        try {
            String versions = URLEncoder.encode("[\"" + minecraftVersion + "\"]", "UTF-8");
            URL apiUrl = new URL("https://api.modrinth.com/v2/project/" + pack.slug
                    + "/version?game_versions=" + versions);
            api = (HttpURLConnection) apiUrl.openConnection();
            api.setRequestMethod("GET");
            api.setConnectTimeout(12000);
            api.setReadTimeout(20000);
            api.setRequestProperty("User-Agent", "AuraClient/1.0 (Minecraft resource pack installer)");
            int response = api.getResponseCode();
            if (response != 200) return "Modrinth вернул HTTP " + response + " для " + pack.name + ".";

            String body = readText(api.getInputStream());
            JsonElement parsed = JsonParser.parseString(body);
            if (!parsed.isJsonArray()) return "Не удалось прочитать список версий " + pack.name + ".";
            JsonArray versionsArray = parsed.getAsJsonArray();
            JsonObject selectedVersion = null;
            for (JsonElement element : versionsArray) {
                if (!element.isJsonObject()) continue;
                JsonObject version = element.getAsJsonObject();
                if ("release".equals(string(version, "version_type"))) {
                    selectedVersion = version;
                    break;
                }
                if (selectedVersion == null) selectedVersion = version;
            }
            if (selectedVersion == null || !selectedVersion.has("files")
                    || !selectedVersion.get("files").isJsonArray()
                    || selectedVersion.getAsJsonArray("files").size() == 0) {
                return "На официальной странице пока нет файла для Minecraft " + minecraftVersion + ".";
            }

            JsonArray files = selectedVersion.getAsJsonArray("files");
            JsonObject selectedFile = files.get(0).getAsJsonObject();
            for (JsonElement item : files) {
                if (item.isJsonObject() && item.getAsJsonObject().has("primary")
                        && item.getAsJsonObject().get("primary").getAsBoolean()) {
                    selectedFile = item.getAsJsonObject();
                    break;
                }
            }
            String fileUrl = string(selectedFile, "url");
            String fileName = safeFileName(string(selectedFile, "filename"), pack.slug + ".zip");
            if (!fileUrl.startsWith("https://cdn.modrinth.com/")) {
                return "Modrinth вернул неожиданный адрес файла; загрузка отменена.";
            }

            Path directory = resourcePackDirectory();
            Files.createDirectories(directory);
            Path target = directory.resolve(fileName);
            if (Files.exists(target)) return fileName + " уже лежит в resourcepacks.";

            download = (HttpURLConnection) new URL(fileUrl).openConnection();
            download.setRequestMethod("GET");
            download.setConnectTimeout(15000);
            download.setReadTimeout(45000);
            download.setRequestProperty("User-Agent", "AuraClient/1.0 (Minecraft resource pack installer)");
            if (download.getResponseCode() != 200) {
                return "Не удалось загрузить " + pack.name + " с официального CDN.";
            }
            int size = download.getContentLength();
            if (size > 300 * 1024 * 1024) return "Файл слишком большой; загрузка отменена.";

            temporary = Files.createTempFile(directory, ".aura-pack-", ".zip");
            try (InputStream input = download.getInputStream()) {
                Files.copy(input, temporary, StandardCopyOption.REPLACE_EXISTING);
            }
            if (!isResourcePackZip(temporary)) {
                return "Архив " + pack.name + " не похож на корректный ресурс-пак.";
            }
            Files.move(temporary, target);
            temporary = null;
            return pack.name + " установлен. Открой меню «Ресурспаки», чтобы включить его.";
        } catch (Exception error) {
            String message = error.getMessage();
            return "Не получилось установить " + pack.name
                    + (message == null ? "." : ": " + message);
        } finally {
            if (api != null) api.disconnect();
            if (download != null) download.disconnect();
            if (temporary != null) {
                try { Files.deleteIfExists(temporary); } catch (IOException ignored) {}
            }
        }
    }

    private static boolean isResourcePackZip(Path path) {
        try (ZipFile zip = new ZipFile(path.toFile())) {
            ZipEntry meta = zip.getEntry("pack.mcmeta");
            return meta != null && !meta.isDirectory();
        } catch (IOException ignored) {
            return false;
        }
    }

    private static String readText(InputStream input) throws IOException {
        try (InputStream stream = input; ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[8192];
            int read;
            while ((read = stream.read(buffer)) != -1) output.write(buffer, 0, read);
            return new String(output.toByteArray(), StandardCharsets.UTF_8);
        }
    }

    private static String string(JsonObject object, String field) {
        if (object == null || !object.has(field) || object.get(field).isJsonNull()) return "";
        return object.get(field).getAsString();
    }

    private static String safeFileName(String fileName, String fallback) {
        String value = fileName == null ? "" : fileName.replaceAll("[^A-Za-z0-9._ -]", "_").trim();
        if (value.isEmpty() || value.equals(".") || value.equals("..")) value = fallback;
        if (!value.toLowerCase(java.util.Locale.ROOT).endsWith(".zip")) value += ".zip";
        return value;
    }
}
