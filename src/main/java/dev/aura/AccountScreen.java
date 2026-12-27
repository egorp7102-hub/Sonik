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

    public AccountScreen(Screen parent) {
        super(Text.literal("Аккаунты Aura"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        loadAccounts();
        int center = width / 2;
        int top = 38;
        if (profiles != null) {
            for (int i = 0; i < profiles.size() && i < 7; i++) {
                final JsonObject profile = profiles.get(i).getAsJsonObject();
                String type = string(profile, "type", "Офлайн");
                String name = string(profile, "nickname", "Player");
                String selectedName = string(root, "selectedNickname", "");
                String selectedType = string(root, "selectedType", "");
                String prefix = name.equals(selectedName) && type.equals(selectedType) ? "✓ " : "";
                addDrawableChild(ButtonWidget.builder(Text.literal(prefix + "[" + type + "] " + name), b -> select(profile))
                        .dimensions(center - 120, top + i * 22, 188, 20).build());
                addDrawableChild(ButtonWidget.builder(Text.literal("Удалить"), b -> remove(profile))
                        .dimensions(center + 72, top + i * 22, 48, 20).build());
            }
        }
        int addY = top + 7 * 22 + 8;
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

    private void loadAccounts() {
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
            if (Files.isRegularFile(accountsFile)) {
                root = JsonParser.parseString(Files.readString(accountsFile)).getAsJsonObject();
            } else {
                root = new JsonObject();
            }
            if (!root.has("profiles") || !root.get("profiles").isJsonArray()) root.add("profiles", new JsonArray());
            profiles = root.getAsJsonArray("profiles");
        } catch (Exception e) {
            root = new JsonObject();
            profiles = new JsonArray();
            root.add("profiles", profiles);
            status = "Не удалось прочитать аккаунты лаунчера";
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
        try {
            Files.createDirectories(accountsFile.getParent());
            Path temp = accountsFile.resolveSibling(accountsFile.getFileName() + ".aura-tmp");
            Files.writeString(temp, GSON.toJson(root), StandardCharsets.UTF_8);
            try {
                Files.move(temp, accountsFile, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (java.nio.file.AtomicMoveNotSupportedException ignored) {
                Files.move(temp, accountsFile, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException e) {
            status = "Не удалось сохранить список аккаунтов: " + e.getMessage();
        }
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
