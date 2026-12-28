package dev.aura;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.text.Text;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.UUID;

/**
 * Просмотр сохранённых профилей Aura и выбор профиля для следующего запуска.
 * Активную игровую сессию Minecraft нельзя безопасно заменить на лету.
 */
public final class AccountScreen extends Screen {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private final Screen parent;
    private JsonObject root;
    private JsonArray profiles;
    private TextFieldWidget nickname;
    private String status = "Выбери профиль для следующего запуска";
    private float openingAnimation;
    private Path accountsFile;
    private static final int ACCOUNTS_PER_PAGE = 7;
    private int accountPage;
    private boolean accountsLoadFailed;
    private boolean loadedFromBackup;

    public AccountScreen(Screen parent) {
        super(Text.literal("Аккаунты Aura"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        loadAccounts();
        int center = width / 2;
        int top = 38;
        int profileCount = profiles == null ? 0 : profiles.size();
        int pageCount = Math.max(1, (profileCount + ACCOUNTS_PER_PAGE - 1) / ACCOUNTS_PER_PAGE);
        accountPage = Math.max(0, Math.min(accountPage, pageCount - 1));
        int firstProfile = accountPage * ACCOUNTS_PER_PAGE;
        int lastProfile = Math.min(profileCount, firstProfile + ACCOUNTS_PER_PAGE);
        for (int i = firstProfile; i < lastProfile; i++) {
            final JsonObject profile = profiles.get(i).getAsJsonObject();
            String type = string(profile, "type", "Офлайн");
            String name = string(profile, "nickname", "Player");
            String selectedName = string(root, "selectedNickname", "");
            String selectedType = string(root, "selectedType", "");
            String prefix = name.equals(selectedName) && type.equals(selectedType) ? "✓ " : "";
            int rowY = top + (i - firstProfile) * 22;
            addDrawableChild(ButtonWidget.builder(Text.literal(prefix + "[" + type + "] " + name), b -> select(profile))
                    .dimensions(center - 120, rowY, 188, 20).build());
            addDrawableChild(ButtonWidget.builder(Text.literal("Удалить"), b -> remove(profile))
                    .dimensions(center + 72, rowY, 48, 20).build());
        }
        int pageY = top + ACCOUNTS_PER_PAGE * 22 + 4;
        ButtonWidget previousPage = ButtonWidget.builder(Text.literal("← Назад"), b -> changePage(-1))
                .dimensions(center - 120, pageY, 112, 20).build();
        previousPage.active = accountPage > 0;
        addDrawableChild(previousPage);
        ButtonWidget nextPage = ButtonWidget.builder(Text.literal("Вперёд →"), b -> changePage(1))
                .dimensions(center + 8, pageY, 112, 20).build();
        nextPage.active = accountPage + 1 < pageCount;
        addDrawableChild(nextPage);
        int addY = pageY + 25;
        nickname = new TextFieldWidget(textRenderer, center - 120, addY, 240, 20, Text.literal("Ник офлайн-профиля"));
        nickname.setMaxLength(16);
        nickname.setPlaceholder(Text.literal("Новый офлайн-ник"));
        addDrawableChild(nickname);
        addDrawableChild(ButtonWidget.builder(Text.literal("Добавить офлайн-профиль"), b -> addOffline())
                .dimensions(center - 120, addY + 24, 240, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("Назад"), b -> close())
                .dimensions(center - 120, addY + 50, 240, 20).build());
    }

    private static String string(JsonObject object, String key, String fallback) {
        return object != null && object.has(key) && !object.get(key).isJsonNull()
                ? object.get(key).getAsString() : fallback;
    }

    private JsonObject readAccountsFile(Path file) throws IOException {
        var parsed = JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8));
        if (!parsed.isJsonObject()) throw new IOException("корень accounts.json не является объектом");
        JsonObject object = parsed.getAsJsonObject();
        if (!object.has("profiles") || !object.get("profiles").isJsonArray()) {
            throw new IOException("в accounts.json отсутствует список profiles");
        }
        for (var profile : object.getAsJsonArray("profiles")) {
            if (!profile.isJsonObject()) throw new IOException("в списке аккаунтов есть повреждённая запись");
        }
        return object;
    }

    private void preserveBrokenFile(Path file) {
        try {
            Files.copy(file, file.resolveSibling(file.getFileName() + ".broken"),
                    StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException ignored) {
            // Не удаляем оригинал, даже если резервную копию создать не удалось.
        }
    }

    private void loadAccounts() {
        accountsLoadFailed = false;
        loadedFromBackup = false;
        try {
            Path gameDir = FabricLoader.getInstance().getGameDir().toAbsolutePath().normalize();
            Path dataDir = null;
            // Launcher stores accounts.json beside its executable. Search upward so
            // instances/<version> still shares the same profiles as the launcher.
            Path cursor = gameDir;
            for (int i = 0; i < 4 && cursor != null; i++, cursor = cursor.getParent()) {
                if (Files.isRegularFile(cursor.resolve("accounts.json"))) {
                    dataDir = cursor;
                    break;
                }
            }
            if (dataDir == null) {
                Path parentDir = gameDir.getParent();
                if (parentDir != null && "instances".equals(parentDir.getFileName().toString())
                        && parentDir.getParent() != null && parentDir.getParent().getParent() != null) {
                    dataDir = parentDir.getParent().getParent();
                } else if (parentDir != null) {
                    dataDir = parentDir;
                } else {
                    dataDir = FabricLoader.getInstance().getConfigDir();
                }
            }
            accountsFile = dataDir.resolve("accounts.json");
            Path backupFile = accountsFile.resolveSibling("accounts.json.bak");
            if (Files.isRegularFile(accountsFile)) {
                try {
                    root = readAccountsFile(accountsFile);
                } catch (Exception mainError) {
                    preserveBrokenFile(accountsFile);
                    if (!Files.isRegularFile(backupFile)) throw mainError;
                    try {
                        root = readAccountsFile(backupFile);
                        loadedFromBackup = true;
                        status = "Основной список повреждён: восстановлены данные из резервной копии";
                    } catch (Exception backupError) {
                        preserveBrokenFile(backupFile);
                        throw new IOException("основной файл и резервная копия повреждены", backupError);
                    }
                }
            } else if (Files.isRegularFile(backupFile)) {
                root = readAccountsFile(backupFile);
                loadedFromBackup = true;
                status = "Список аккаунтов восстановлен из резервной копии";
            } else {
                root = new JsonObject();
                root.add("profiles", new JsonArray());
            }
            profiles = root.getAsJsonArray("profiles");
        } catch (Exception e) {
            accountsLoadFailed = true;
            root = new JsonObject();
            profiles = new JsonArray();
            root.add("profiles", profiles);
            status = "Аккаунты не загружены: файл повреждён или недоступен. Исходный файл сохранён.";
        }
    }

    private void select(JsonObject profile) {
        root.addProperty("selectedNickname", string(profile, "nickname", "Player"));
        root.addProperty("selectedType", string(profile, "type", "Офлайн"));
        saveAccounts();
        status = "Профиль выбран. Перезапусти лаунчер после выхода из игры.";
    }

    private void remove(JsonObject profile) {
        String name = string(profile, "nickname", "Player");
        String type = string(profile, "type", "Офлайн");
        for (int i = profiles.size() - 1; i >= 0; i--) {
            JsonObject item = profiles.get(i).getAsJsonObject();
            if (name.equals(string(item, "nickname", "")) && type.equals(string(item, "type", ""))) {
                profiles.remove(i);
            }
        }
        if (name.equals(string(root, "selectedNickname", ""))
                && type.equals(string(root, "selectedType", ""))) {
            root.remove("selectedNickname");
            root.remove("selectedType");
        }
        saveAccounts();
        status = "Профиль " + name + " удалён из списка лаунчера";
        clearAndRebuild();
    }

    private void addOffline() {
        String name = nickname.getText().trim();
        if (!name.matches("[A-Za-z0-9_]{3,16}")) {
            status = "Ник: 3–16 символов, латиница, цифры и _";
            return;
        }
        for (int i = 0; i < profiles.size(); i++) {
            JsonObject p = profiles.get(i).getAsJsonObject();
            if ("Офлайн".equals(string(p, "type", "")) && name.equals(string(p, "nickname", ""))) {
                status = "Такой офлайн-профиль уже существует";
                return;
            }
        }
        JsonObject profile = new JsonObject();
        profile.addProperty("type", "Офлайн");
        profile.addProperty("nickname", name);
        profile.addProperty("uuid", UUID.nameUUIDFromBytes(("OfflinePlayer:" + name).getBytes(StandardCharsets.UTF_8)).toString());
        profile.addProperty("token", "");
        profiles.add(profile);
        select(profile);
        status = "Офлайн-профиль добавлен и выбран для следующего запуска";
        nickname.setText("");
        clearAndRebuild();
    }

    private void saveAccounts() {
        if (accountsLoadFailed || accountsFile == null) {
            status = "Сохранение отключено: сначала восстанови файл аккаунтов лаунчера";
            return;
        }
        Path temp = accountsFile.resolveSibling(accountsFile.getFileName() + ".aura-tmp");
        Path backup = accountsFile.resolveSibling("accounts.json.bak");
        Path backupTemp = backup.resolveSibling(backup.getFileName() + ".aura-tmp");
        try {
            Files.createDirectories(accountsFile.getParent());
            // Сохраняем прошлую исправную версию перед заменой. Если данные были
            // загружены из .bak, не перезаписываем эту копию повреждённым файлом.
            if (Files.isRegularFile(accountsFile) && !loadedFromBackup) {
                Files.copy(accountsFile, backupTemp, StandardCopyOption.REPLACE_EXISTING);
                moveReplace(backupTemp, backup);
            }
            Files.writeString(temp, GSON.toJson(root), StandardCharsets.UTF_8);
            moveReplace(temp, accountsFile);
            loadedFromBackup = false;
        } catch (IOException e) {
            status = "Не удалось сохранить список аккаунтов: " + e.getMessage();
            try { Files.deleteIfExists(temp); } catch (IOException ignored) {}
            try { Files.deleteIfExists(backupTemp); } catch (IOException ignored) {}
        }
    }

    private static void moveReplace(Path source, Path target) throws IOException {
        try {
            Files.move(source, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (java.nio.file.AtomicMoveNotSupportedException ignored) {
            Files.move(source, target, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private void changePage(int delta) {
        int count = Math.max(1, (profiles.size() + ACCOUNTS_PER_PAGE - 1) / ACCOUNTS_PER_PAGE);
        accountPage = Math.max(0, Math.min(count - 1, accountPage + delta));
        clearAndRebuild();
    }

    private void clearAndRebuild() {
        clearChildren();
        init();
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        boolean animate = AuraClient.config != null && AuraClient.config.menuAnimations;
        if (animate) {
            int speed = AuraClient.config.animationSpeed;
            float step = 0.045f + Math.floorMod(speed, 3) * 0.035f;
            openingAnimation = Math.min(1.0f, openingAnimation + step);
        } else {
            openingAnimation = 1.0f;
        }
        // Screen.render already draws the background; do not draw it twice.
        int panelW = Math.min(width - 20, 470);
        int panelH = Math.min(height - 20, 370);
        int panelX = (width - panelW) / 2;
        int panelY = (height - panelH) / 2;
        context.fill(panelX, panelY, panelX + panelW, panelY + panelH, 0xF2101020);
        context.fill(panelX, panelY, panelX + panelW, panelY + 2, 0xFF7A5CFF);
        context.fill(panelX, panelY + 2, panelX + 1, panelY + panelH - 1, 0xFF5140A8);
        context.fill(panelX + panelW - 1, panelY + 2, panelX + panelW, panelY + panelH - 1, 0xFF5140A8);
        context.fill(panelX, panelY + panelH - 1, panelX + panelW, panelY + panelH, 0xFF5140A8);

        context.drawCenteredTextWithShadow(textRenderer, "✦ A U R A   /   АККАУНТЫ", width / 2, panelY + 10, 0xFFFFFFFF);
        context.drawCenteredTextWithShadow(textRenderer, "Выбери профиль для следующего запуска", width / 2, panelY + 23, 0xFFB9A5FF);

        int cardTop = panelY + 43;
        for (int i = 0; i < 7; i++) {
            int y = cardTop + i * 22;
            if (y + 20 > panelY + panelH - 105) break;
            context.fill(width / 2 - 126, y, width / 2 + 126, y + 21, 0xFF1A1830);
            context.fill(width / 2 - 126, y, width / 2 - 124, y + 21, 0xFF6550C8);
        }
        int addPanelY = panelY + panelH - 96;
        context.fill(width / 2 - 130, addPanelY, width / 2 + 130, panelY + panelH - 32, 0xFF19162B);
        context.fill(width / 2 - 130, addPanelY, width / 2 + 130, addPanelY + 1, 0xFF5140A8);
        context.drawCenteredTextWithShadow(textRenderer, "НОВЫЙ ОФЛАЙН-ПРОФИЛЬ", width / 2, addPanelY + 5, 0xFFB9A5FF);
        context.drawCenteredTextWithShadow(textRenderer, status, width / 2, panelY + panelH - 19, 0xFFEDEBFF);
        if (animate) {
            int fadeAlpha = Math.round((1.0f - openingAnimation) * 105);
            if (fadeAlpha > 0) context.fill(0, 0, width, height, (fadeAlpha << 24));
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
