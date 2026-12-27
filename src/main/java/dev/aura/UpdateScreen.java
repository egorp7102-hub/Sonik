package dev.aura;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.OrderedText;
import net.minecraft.text.Text;
import net.minecraft.util.Util;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/** Проверка публичных релизов Aura Client на GitHub. */
public final class UpdateScreen extends Screen {
    private static final String CURRENT_VERSION = "1.2.0";
    private static final String RELEASE_API =
            "https://api.github.com/repos/egorp7102-hub/Sonik/releases/latest";

    private final Screen parent;
    private String latestVersion = "—";
    private String releaseNotes = "Нажми «Проверить», чтобы получить информацию о релизе.";
    private String status = "Проверка обновлений...";
    private String releaseUrl = "https://github.com/egorp7102-hub/Sonik/releases";
    private String downloadUrl = releaseUrl;
    private boolean checking;

    public UpdateScreen(Screen parent) {
        super(Text.literal("Обновления Aura"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        int center = width / 2;
        int y = height / 2 + 62;
        addDrawableChild(ButtonWidget.builder(Text.literal("Проверить"), b -> checkUpdates())
                .dimensions(center - 156, y, 100, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("Открыть релиз"), b -> openRelease())
                .dimensions(center - 50, y, 100, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("Скачать .jar"), b -> openDownload())
                .dimensions(center + 56, y, 100, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("Назад"), b -> close())
                .dimensions(center - 60, y + 27, 120, 20).build());
        checkUpdates();
    }

    private void checkUpdates() {
        if (checking || client == null) return;
        checking = true;
        status = "Подключаюсь к GitHub...";
        Thread worker = new Thread(() -> {
            String nextVersion;
            String notes;
            String page;
            String jar;
            try {
                HttpURLConnection connection = (HttpURLConnection) URI.create(RELEASE_API).toURL().openConnection();
                connection.setRequestMethod("GET");
                connection.setConnectTimeout(7000);
                connection.setReadTimeout(7000);
                connection.setRequestProperty("Accept", "application/vnd.github+json");
                connection.setRequestProperty("User-Agent", "Aura-Client-Update-Checker");
                int code = connection.getResponseCode();
                if (code != 200) throw new IllegalStateException("GitHub ответил: HTTP " + code);
                StringBuilder json = new StringBuilder();
                try (BufferedReader reader = new BufferedReader(
                        new InputStreamReader(connection.getInputStream(), StandardCharsets.UTF_8))) {
                    String line;
                    while ((line = reader.readLine()) != null) json.append(line);
                } finally {
                    connection.disconnect();
                }
                JsonObject release = JsonParser.parseString(json.toString()).getAsJsonObject();
                nextVersion = getString(release, "tag_name", "неизвестно");
                notes = getString(release, "body", "").trim();
                page = getString(release, "html_url", "https://github.com/egorp7102-hub/Sonik/releases");
                jar = findJar(release.getAsJsonArray("assets"), page);
                String result = compareVersions(CURRENT_VERSION, nextVersion) < 0
                        ? "Доступна новая версия!"
                        : compareVersions(CURRENT_VERSION, nextVersion) == 0
                        ? "Установлена последняя версия."
                        : "В репозитории опубликована более старая версия.";
                final String finalNotes = notes.isEmpty() ? "Для этого релиза описание не добавлено." : notes;
                final String finalPage = page;
                final String finalJar = jar;
                final String finalVersion = nextVersion;
                final String finalStatus = result;
                client.execute(() -> {
                    latestVersion = finalVersion;
                    releaseNotes = finalNotes;
                    releaseUrl = finalPage;
                    downloadUrl = finalJar;
                    status = finalStatus;
                    checking = false;
                });
            } catch (Exception error) {
                String message = error.getMessage() == null ? error.getClass().getSimpleName() : error.getMessage();
                client.execute(() -> {
                    status = "Не удалось проверить: " + message;
                    releaseNotes = "Проверь подключение к интернету или открой страницу релизов вручную.";
                    checking = false;
                });
            }
        }, "Aura-Update-Check");
        worker.setDaemon(true);
        worker.start();
    }

    private static String getString(JsonObject object, String key, String fallback) {
        JsonElement value = object.get(key);
        return value == null || value.isJsonNull() ? fallback : value.getAsString();
    }

    private static String findJar(JsonArray assets, String fallback) {
        if (assets != null) {
            for (JsonElement item : assets) {
                if (item.isJsonObject()) {
                    String name = getString(item.getAsJsonObject(), "name", "");
                    if (name.toLowerCase().endsWith(".jar")) {
                        return getString(item.getAsJsonObject(), "browser_download_url", fallback);
                    }
                }
            }
        }
        return fallback;
    }

    private static int compareVersions(String current, String latest) {
        String[] a = current.replaceFirst("^[vV]", "").split("[.+-]");
        String[] b = latest.replaceFirst("^[vV]", "").split("[.+-]");
        for (int i = 0; i < Math.max(a.length, b.length); i++) {
            int av = i < a.length ? number(a[i]) : 0;
            int bv = i < b.length ? number(b[i]) : 0;
            if (av != bv) return Integer.compare(av, bv);
        }
        return 0;
    }

    private static int number(String value) {
        try { return Integer.parseInt(value.replaceAll("[^0-9].*$", "")); }
        catch (NumberFormatException ignored) { return 0; }
    }

    private void openRelease() {
        Util.getOperatingSystem().open(releaseUrl);
    }

    private void openDownload() {
        Util.getOperatingSystem().open(downloadUrl);
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        renderBackground(context, mouseX, mouseY, delta);
        int center = width / 2;
        int top = height / 2 - 94;
        Island.pill(context, center - 190, top - 12, 380, 194, 0xF2101020);
        Island.pill(context, center - 174, top + 8, 34, 34, 0xFF7A5CFF);
        context.drawCenteredTextWithShadow(textRenderer, "A", center - 157, top + 19, 0xFFFFFFFF);
        context.drawTextWithShadow(textRenderer, "Центр обновлений Aura", center - 130, top + 10, 0xFFFFFFFF);
        context.drawTextWithShadow(textRenderer, "Текущая версия: " + CURRENT_VERSION, center - 170, top + 55, 0xFFD7C9FF);
        context.drawTextWithShadow(textRenderer, "Последняя версия: " + latestVersion, center - 170, top + 70, 0xFFD7C9FF);
        context.drawTextWithShadow(textRenderer, status, center - 170, top + 91, 0xFFB48CFF);
        context.drawTextWithShadow(textRenderer, "Что нового:", center - 170, top + 112, 0xFFFFFFFF);
        List<OrderedText> lines = textRenderer.wrapLines(Text.literal(releaseNotes), 336);
        int lineY = top + 126;
        for (int i = 0; i < Math.min(lines.size(), 3); i++) {
            context.drawTextWithShadow(textRenderer, lines.get(i), center - 170, lineY + i * 11, 0xFFB8B4D0);
        }
        super.render(context, mouseX, mouseY, delta);
    }

    @Override
    public void close() {
        if (client != null) client.setScreen(parent);
    }

    @Override
    public boolean shouldPause() {
        return false;
    }
}
