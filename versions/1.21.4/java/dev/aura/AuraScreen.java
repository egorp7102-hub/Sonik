package dev.aura;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.client.option.CloudRenderMode;
import net.minecraft.sound.SoundCategory;
import net.minecraft.text.Text;
import net.minecraft.util.Util;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.IntConsumer;
import java.util.function.IntSupplier;
import java.util.function.Supplier;

/** Меню по правому Shift для 1.21.4: вкладки сверху, карточки модулей, поиск. */
public class AuraScreen extends Screen {
    private static final String[] TABS = {"Visuals", "HUD", "World", "Movement", "Settings"};
    private static final String[] CROSSHAIRS = {"обычный", "точка", "крест", "квадрат", "свой"};
    private static final String[] TONES = {"обычный", "тёплый", "холодный", "фиолетовый", "закат", "нуар", "dreamcore", "film"};
    private static final String[] STRENGTH = {"слабо", "средне", "сильно"};
    private static final String[] VOLUME = {"0%", "25%", "50%", "75%", "100%"};
    private static final String[] PARTICLE_LEVELS = {"все", "меньше", "минимум"};
    public static final String[] THEMES = {"Аура", "Ember", "Rose", "Midnight", "Emerald"};
    private static final String[] MENU_ACCENTS = {"фиолетовый", "синий", "розовый", "зелёный", "золотой"};
    private static final int[] MENU_ACCENT_COLORS = {0xFF7A5CFF, 0xFF4C8CFF, 0xFFFF5C9A, 0xFF2EE08A, 0xFFFFC04C};
    private static final String[] HUD_COLORS = {"фиолетовый", "синий", "розовый", "зелёный", "золотой"};
    private static final int[][] THEME_COLORS = {
            {0xF2101020, 0xFF1A1830, 0xFF25224A, 0xFF7A5CFF},
            {0xF2181008, 0xFF2A1A10, 0xFF3C2616, 0xFFFF8A3C},
            {0xF2180E16, 0xFF2A1624, 0xFF3C2034, 0xFFFF5C9A},
            {0xF2080C18, 0xFF101A30, 0xFF182848, 0xFF4C8CFF},
            {0xF2081410, 0xFF102A20, 0xFF163C2E, 0xFF2EE08A},
    };

    private static int PANEL = 0xF2101020;
    private static int CARD = 0xFF1A1830;
    private static int CARD_HOVER = 0xFF25224A;
    private static int ACCENT = 0xFF7A5CFF;
    private static final int TEXT = 0xFFEDEBFF;
    private static final int MUTED = 0xFF9A96BE;
    private static final int CARD_H = 46;
    private static final int GAP = 6;

    private static int tab;
    private static String query = "";

    private static final class Mod {
        final String name;
        final String desc;
        final Supplier<Boolean> on;
        final Supplier<String> value;
        final Runnable action;

        Mod(String name, String desc, Supplier<Boolean> on, Supplier<String> value, Runnable action) {
            this.name = name;
            this.desc = desc;
            this.on = on;
            this.value = value;
            this.action = action;
        }
    }

    private final List<Mod> shown = new ArrayList<>();
    private final List<ButtonWidget> cardButtons = new ArrayList<>();
    private TextFieldWidget search;
    private int scroll;
    private int left;
    private int top;
    private int panelW;
    private int panelH;
    private int cardW;
    private int visibleRows;

    public AuraScreen() {
        super(Text.literal("Aura Client"));
    }

    public static void applyTheme() {
        int[] t = THEME_COLORS[Math.floorMod(AuraClient.config.menuTheme, THEME_COLORS.length)];
        PANEL = t[0];
        CARD = t[1];
        CARD_HOVER = t[2];
        ACCENT = AuraClient.config.customMenuColor >= 0
                ? (0xFF000000 | (AuraClient.config.customMenuColor & 0x00FFFFFF))
                : t[3];
    }

    @Override
    protected void init() {
        applyTheme();
        panelW = Math.min(width - 24, 840);
        panelH = Math.min(height - 24, 500);
        left = (width - panelW) / 2;
        top = (height - panelH) / 2;
        cardW = (panelW - 148 - GAP) / 2;
        visibleRows = Math.max(1, (panelH - 112) / (CARD_H + GAP));

        for (int i = 0; i < TABS.length; i++) {
            int index = i;
            int tabX = left + 10;
            int tabY = top + 48 + i * 25;
            int w = 106;
            ButtonWidget button = ButtonWidget.builder(Text.empty(), pressed -> {
                tab = index;
                scroll = 0;
                rebuildCards();
            }).dimensions(tabX, tabY, w, 21).build();
            button.setAlpha(0f);
            addDrawableChild(button);
        }
        search = new TextFieldWidget(textRenderer, left + 132, top + 48, panelW - 144, 20, Text.literal("Поиск"));
        search.setPlaceholder(Text.literal("Поиск..."));
        search.setText(query);
        search.setChangedListener(text -> {
            query = text;
            scroll = 0;
            rebuildCards();
        });
        addDrawableChild(search);
        rebuildCards();
    }

    private void rebuildCards() {
        for (ButtonWidget button : cardButtons) remove(button);
        cardButtons.clear();
        shown.clear();
        String q = query.toLowerCase(Locale.ROOT).trim();
        if (q.isEmpty()) {
            fill(shown);
        } else {
            int saved = tab;
            for (int t = 0; t < TABS.length; t++) {
                tab = t;
                List<Mod> part = new ArrayList<>();
                fill(part);
                for (Mod mod : part) {
                    if (mod.name.toLowerCase(Locale.ROOT).contains(q) || mod.desc.toLowerCase(Locale.ROOT).contains(q)) shown.add(mod);
                }
            }
            tab = saved;
        }
        int rows = (shown.size() + 1) / 2;
        scroll = Math.max(0, Math.min(scroll, Math.max(0, rows - visibleRows)));
        for (int i = 0; i < shown.size(); i++) {
            int row = i / 2 - scroll;
            if (row < 0 || row >= visibleRows) continue;
            Mod mod = shown.get(i);
            int x = left + 132 + (i % 2) * (cardW + GAP);
            int y = top + 78 + row * (CARD_H + GAP);
            ButtonWidget button = ButtonWidget.builder(Text.empty(), pressed -> {
                mod.action.run();
                AuraClient.config.save();
                if (AuraClient.config.notifications && client.inGameHud != null) {
                    client.inGameHud.setOverlayMessage(Text.literal("Aura: " + mod.name), false);
                }
            }).dimensions(x, y, cardW, CARD_H).build();
            button.setAlpha(0f);
            cardButtons.add(button);
            addDrawableChild(button);
        }
    }

    private void fill(List<Mod> out) {
        Config c = AuraClient.config;
        switch (tab) {
            case 0 -> {
                list(out, "Цвет экрана", "Цветовой фильтр поверх картинки", TONES, () -> c.screenTone, v -> c.screenTone = v);
                list(out, "Сила цвета", "Насколько сильный фильтр", STRENGTH, () -> c.toneStrength, v -> c.toneStrength = v);
                toggle(out, "Тёмные края", "Виньетка по краям", () -> c.vignette, () -> c.vignette = !c.vignette);
                toggle(out, "Уровень освещения", "Показывает свет блоков и неба", () -> c.lightLevel, () -> c.lightLevel = !c.lightLevel);
                list(out, "Прицел", "Стиль прицела", CROSSHAIRS, () -> c.crosshair, v -> c.crosshair = v);
                open(out, "Нарисовать свой прицел", "Редактор прицела 15 на 15 клеток", () -> client.setScreen(new CrosshairScreen()));
                toggle(out, "Полная яркость", "Ночное зрение только на твоём клиенте", () -> c.fullBright, () -> c.fullBright = !c.fullBright);
            }
            case 1 -> {
                toggle(out, "FPS", "Счётчик кадров", () -> c.fps, () -> c.fps = !c.fps);
                toggle(out, "Координаты", "XYZ игрока", () -> c.coords, () -> c.coords = !c.coords);
                toggle(out, "Пинг", "Задержка до сервера", () -> c.ping, () -> c.ping = !c.ping);
                toggle(out, "Клавиатура и мышь", "Кнопки светятся при нажатии", () -> c.keys, () -> c.keys = !c.keys);
                toggle(out, "Броня", "Броня и её прочность", () -> c.armor, () -> c.armor = !c.armor);
                toggle(out, "Тотемы, яблоки, стрелы", "Счётчик нужных предметов", () -> c.items, () -> c.items = !c.items);
                toggle(out, "Таймеры эффектов", "Сколько осталось у зелий", () -> c.effects, () -> c.effects = !c.effects);
                toggle(out, "Полоска насыщения", "Насыщение под едой", () -> c.saturation, () -> c.saturation = !c.saturation);
                toggle(out, "Что даст еда", "Подсказка по еде в руке", () -> c.foodPreview, () -> c.foodPreview = !c.foodPreview);
                toggle(out, "Верхняя панель", "Aura, FPS, пинг и время над экраном", () -> c.topBar, () -> c.topBar = !c.topBar);
                open(out, "Настроить верхнюю панель", "Выбери, что показывать сверху", () -> client.setScreen(new TopBarSettingsScreen()));
                list(out, "Тема меню", "Аура, Ember, Rose, Midnight, Emerald", THEMES, () -> c.menuTheme, v -> {
                    c.menuTheme = v;
                    applyTheme();
                });
                open(out, "Двигать HUD", "Перетаскивай элементы и меняй размер от 10 до 100%", () -> client.setScreen(new HudEditScreen()));
            }
            case 2 -> {
                toggle(out, "Светлячки", "Небольшие частицы ночью", () -> c.fireflies, () -> c.fireflies = !c.fireflies);
                toggle(out, "Пыль в пещерах", "Лёгкие частицы в тёмных местах", () -> c.caveDust, () -> c.caveDust = !c.caveDust);
                toggle(out, "Падающие листья", "Частицы под листвой деревьев", () -> c.fallingLeaves, () -> c.fallingLeaves = !c.fallingLeaves);
                toggle(out, "Брызги воды", "Частицы при движении в воде", () -> c.waterSplashes, () -> c.waterSplashes = !c.waterSplashes);
                toggle(out, "Авто-FPS", "Временно отключает частицы при просадке FPS", () -> c.autoFps, () -> c.autoFps = !c.autoFps);
                list(out, "Порог авто-FPS", "Ниже этого FPS включается облегчение", new String[]{"30 FPS", "45 FPS", "60 FPS", "90 FPS"},
                        () -> c.autoFpsLimit, v -> c.autoFpsLimit = v);
                list(out, "Частицы Minecraft", "Все, меньше или минимум", PARTICLE_LEVELS,
                        () -> client.options.getParticles().getValue().ordinal(),
                        v -> {
                            var option = client.options.getParticles();
                            var levels = option.getValue().getDeclaringClass().getEnumConstants();
                            option.setValue(levels[Math.floorMod(v, levels.length)]);
                        });
                open(out, "Буст FPS", "Уменьшает дальность, облака и тени", this::boost);
            }
            case 3 -> {
                toggle(out, "Свободная камера", "Удерживай Left Alt для осмотра вокруг", () -> c.freelookEnabled,
                        () -> c.freelookEnabled = !c.freelookEnabled);
                open(out, "Клавиши Aura", "Посмотреть и переназначить клавиши", () -> client.setScreen(new AuraKeybindScreen(this)));
            }
            default -> {
                volume(out, "Общая громкость", SoundCategory.MASTER);
                volume(out, "Музыка", SoundCategory.MUSIC);
                volume(out, "Блоки", SoundCategory.BLOCKS);
                volume(out, "Враждебные существа", SoundCategory.HOSTILE);
                volume(out, "Игроки", SoundCategory.PLAYERS);
                open(out, "Профили настроек", "Сохраняй до четырёх наборов и возвращайся к ним позже", () -> client.setScreen(new ProfileScreen(this)));
                open(out, "Aura Cloud", "Синхронизируй настройки через OneDrive или Google Drive", () -> client.setScreen(new AuraCloudScreen(this)));
                open(out, "Менеджер аккаунтов", "Добавляй офлайн-профили и выбирай аккаунт для следующего запуска", () -> client.setScreen(new AccountScreen(this)));
                toggle(out, "Уведомления Aura", "Показывать сообщения при изменении настроек и профилей", () -> c.notifications, () -> c.notifications = !c.notifications);
                list(out, "Цвет меню", "Цвет акцента меню Aura", MENU_ACCENTS, () -> c.menuAccent, v -> { c.menuAccent = v; applyTheme(); });
                list(out, "Цвет HUD", "Цвет фона панелей HUD", HUD_COLORS, () -> c.hudColor, v -> c.hudColor = v);
                open(out, "Пользовательские цвета", "Введи собственные HEX-цвета меню и HUD", () -> client.setScreen(new ColorEditorScreen(this)));
                open(out, "Обновления Aura", "Открыть страницу релизов проекта", () -> Util.getOperatingSystem().open("https://github.com/egorp7102-hub/Sonik/releases"));
                open(out, "Сбросить всё", "Вернуть все настройки по умолчанию", () -> {
                    AuraClient.config = new Config();
                    AuraClient.config.save();
                    applyTheme();
                    rebuildCards();
                });
            }
        }
    }

    private void volume(List<Mod> out, String name, SoundCategory category) {
        list(out, name, "Громкость: 0, 25, 50, 75 или 100%", VOLUME,
                () -> (int) Math.round(client.options.getSoundVolume(category) * 4),
                v -> client.options.getSoundVolumeOption(category).setValue(v / 4.0));
    }

    private static void toggle(List<Mod> out, String name, String desc, Supplier<Boolean> value, Runnable action) {
        out.add(new Mod(name, desc, value, null, action));
    }

    private static void list(List<Mod> out, String name, String desc, String[] options, IntSupplier get, IntConsumer set) {
        out.add(new Mod(name, desc, null, () -> options[Math.floorMod(get.getAsInt(), options.length)],
                () -> set.accept((Math.floorMod(get.getAsInt(), options.length) + 1) % options.length)));
    }

    private static void open(List<Mod> out, String name, String desc, Runnable action) {
        out.add(new Mod(name, desc, null, null, action));
    }

    private void boost() {
        client.options.getViewDistance().setValue(6);
        client.options.getSimulationDistance().setValue(5);
        client.options.getCloudRenderMode().setValue(CloudRenderMode.OFF);
        client.options.getEntityShadows().setValue(false);
        client.options.write();
    }

    /** Панель и карточки рисуются вместо фона, а кнопки и поиск Minecraft рисует уже поверх них. */
    @Override
    public void renderBackground(DrawContext context, int mouseX, int mouseY, float delta) {
        super.renderBackground(context, mouseX, mouseY, delta);
        Hud.pill(context, left - 3, top - 3, panelW + 6, panelH + 6, 0x887A3CFF);
        Hud.pill(context, left - 1, top - 1, panelW + 2, panelH + 2, 0xAA39206A);
        Hud.pill(context, left, top, panelW, panelH, PANEL);
        Hud.pill(context, left + 8, top + 8, 112, panelH - 16, 0xE6080712);
        context.fill(left + 124, top + 43, left + panelW - 10, top + 44, 0xFF49316F);

        Hud.pill(context, left + 16, top + 12, 28, 28, ACCENT);
        context.drawCenteredTextWithShadow(textRenderer, "A", left + 30, top + 22, 0xFFFFFFFF);
        context.drawTextWithShadow(textRenderer, "AURA", left + 51, top + 16, TEXT);
        context.drawTextWithShadow(textRenderer, "CLIENT", left + 51, top + 28, MUTED);
        context.drawTextWithShadow(textRenderer, "Настройки клиента", left + 132, top + 17, TEXT);
        context.drawTextWithShadow(textRenderer, "Игровые функции и оформление",
                left + 132, top + 29, MUTED);

        int profileX = left + panelW - 124;
        Hud.pill(context, profileX, top + 11, 108, 26, CARD);
        context.drawTextWithShadow(textRenderer, "ПРОФИЛЬ  DEFAULT  v",
                profileX + 8, top + 20, 0xFFD7C9FF);
        context.drawTextWithShadow(textRenderer, "x", left + panelW - 20, top + 18, 0xFFE5D9FF);
        context.fill(left + 124, top + 43, left + panelW - 10, top + 44, 0xFF49316F);

        for (int i = 0; i < TABS.length; i++) {
            int tabX = left + 10;
            int tabY = top + 50 + i * 25;
            int w = 108;
            boolean active = query.isEmpty() && tab == i;
            boolean hover = mouseX >= tabX && mouseX < tabX + w && mouseY >= tabY && mouseY < tabY + 21;
            if (active) {
                Hud.pill(context, tabX, tabY, w, 21, ACCENT);
                context.fill(tabX, tabY + 5, tabX + 2, tabY + 16, 0xFFFFFFFF);
            } else if (hover) {
                Hud.pill(context, tabX, tabY, w, 21, CARD_HOVER);
            }
            context.drawTextWithShadow(textRenderer, TABS[i], tabX + 9, tabY + 7,
                    active ? 0xFFFFFFFF : MUTED);
        }

        for (int i = 0; i < shown.size(); i++) {
            int row = i / 2 - scroll;
            if (row < 0 || row >= visibleRows) continue;
            Mod mod = shown.get(i);
            int x = left + 132 + (i % 2) * (cardW + GAP);
            int y = top + 80 + row * (CARD_H + GAP);
            boolean hover = mouseX >= x && mouseX < x + cardW && mouseY >= y && mouseY < y + CARD_H;
            boolean on = mod.on != null && mod.on.get();
            Hud.pill(context, x, y, cardW, CARD_H, hover ? CARD_HOVER : CARD);
            if (on) context.fill(x + 1, y + 7, x + 3, y + CARD_H - 7, ACCENT);
            context.drawTextWithShadow(textRenderer,
                    textRenderer.trimToWidth(mod.name, cardW - 48), x + 9, y + 7, TEXT);
            context.drawTextWithShadow(textRenderer,
                    textRenderer.trimToWidth(mod.desc, cardW - 18), x + 9, y + 20, MUTED);
            if (mod.on != null) {
                int sx = x + cardW - 27;
                Hud.pill(context, sx, y + 7, 21, 11, on ? ACCENT : 0xFF39334F);
                int knob = on ? sx + 12 : sx + 1;
                Hud.pill(context, knob, y + 8, 9, 9, 0xFFFFFFFF);
            } else if (mod.value != null) {
                context.drawTextWithShadow(textRenderer,
                        textRenderer.trimToWidth(mod.value.get(), cardW - 72), x + 9, y + 31, ACCENT);
                context.drawTextWithShadow(textRenderer, "›", x + cardW - 13, y + 7, MUTED);
            } else {
                context.drawTextWithShadow(textRenderer, "›", x + cardW - 13, y + 7, ACCENT);
            }
        }
        if (shown.isEmpty()) {
            context.drawCenteredTextWithShadow(textRenderer, "Ничего не найдено",
                    width / 2, top + 90, MUTED);
        }
        context.drawCenteredTextWithShadow(textRenderer,
                "AURA CLIENT  •  RIGHT SHIFT: МЕНЮ  •  ESC: ЗАКРЫТЬ",
                width / 2, top + panelH - 18, MUTED);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        int rows = (shown.size() + 1) / 2;
        int max = Math.max(0, rows - visibleRows);
        int next = Math.max(0, Math.min(max, scroll - (int) Math.signum(verticalAmount)));
        if (next != scroll) {
            scroll = next;
            rebuildCards();
        }
        return true;
    }

    @Override
    public boolean shouldPause() {
        return false;
    }
}
