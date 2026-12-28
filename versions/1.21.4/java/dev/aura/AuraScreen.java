package dev.aura;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.pack.PackScreen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.client.option.CloudRenderMode;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Util;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.IntConsumer;
import java.util.function.IntSupplier;
import java.util.function.Supplier;

/** Меню по правому Shift: вкладки сверху, карточки модулей с переключателями, поиск. */
public class AuraScreen extends Screen {
    private static final String[] TABS = {"Combat", "Cosmetics", "World", "Visuals", "HUD", "Sounds", "Movement", "Player", "Accounts", "Settings"};
    private static final String[] CROSSHAIRS = {"обычный", "точка", "крест", "квадрат", "свой", "круг"};
    static final String[] PARTICLES = {"нет", "нимб", "аура", "след"};
    private static final String[] HITS = {"нет", "сердца", "искры", "криты"};
    private static final String[] COLORS = {"белый", "фиолетовый", "красный", "золотой"};
    static final String[] HATS = {"нет", "цилиндр", "корона", "колпак мага", "кошачьи уши", "рога", "шапка Санты",
            "наушники", "очки", "нимб", "пиратская", "гриб", "кристальная корона", "лягушка", "китайская шляпа",
            "ёлочка", "рога оленя", "колпак эльфа", "ведьмина шляпа", "звёздная корона", "пламенный венец",
            "ковбойская шляпа", "ушанка", "венок из цветов", "викингский шлем", "кепка", "бандана", "тыквенная голова", "сомбреро", "кроличьи уши"};
    static final String[] WINGS = {"нет", "ангел", "демон", "аура", "бабочка", "ледяные", "дракон",
            "снежные", "призрачные", "снежинки",
            "огненные", "кленовые", "летучей мыши", "золотые ангельские", "неоновые", "кристальные", "радужные", "костяные"};
    private static final String[] TONES = {"обычный", "тёплый", "холодный", "фиолетовый", "закат", "нуар", "dreamcore", "film"};
    private static final String[] STRENGTH = {"слабо", "средне", "сильно"};
    private static final String[] WEATHER = {"как на сервере", "ясно", "дождь", "гроза"};
    static final String[] CAPES = {"нет", "фиолетовый", "чёрный", "красный", "золотой", "новогодний", "ёлочный"};
    private static final String[] FX = {"нет", "спираль", "квадрат", "ромбы", "призраки", "кольцо", "череп", "атом", "2D кубики", "2D череп"};
    private static final String[] VOLUME = {"0%", "25%", "50%", "75%", "100%"};
    private static final String[] PARTICLE_LEVELS = {"все", "меньше", "минимум"};
    private static final String[] PET_SIZES = {"50%", "75%", "100%", "130%", "170%"};
    private static final int[] PET_SIZE_VALUES = {50, 75, 100, 130, 170};
    private static final String[] RANGES = {"30", "50", "70", "100", "150"};
    private static final int[] RANGE_VALUES = {30, 50, 70, 100, 150};
    static final String[] BACKS = {"нет", "рюкзак", "меч", "ракетный ранец", "мешок с подарками", "гирлянда",
            "кристаллы", "сундук", "котомка", "факелы", "ледяные шипы", "сфера с орбитами"};
    static final String[] TAILS = {"нет", "дьявольский", "лисий", "павлиний", "змеиный", "полосатый", "пиксельный", "драконий", "огненный"};
    private static final String[] BOXES = {"нет", "игроки", "мобы", "все"};
    private static final String[] BOX_COLORS = {"белый", "фиолетовый", "красный", "зелёный", "жёлтый", "голубой"};
    private static final String[] TOTEM = {"обычная", "скрыта", "с сиянием"};

    private static int PANEL = 0xF2101020;
    private static int CARD = 0xFF1A1830;
    private static int CARD_HOVER = 0xFF25224A;
    private static int ACCENT = 0xFF7A5CFF;
    private static final int TEXT = 0xFFEDEBFF;
    private static final int MUTED = 0xFF9A96BE;

    private static int tab;
    private static String query = "";

    /** Одна карточка: название, описание и либо переключатель, либо значение, либо стрелка. */
    private static final class Mod {
        final String name;
        final String desc;
        final Supplier<Boolean> on;      // переключатель
        final Supplier<String> value;    // значение списка
        final Runnable action;
        String[] options;        // варианты для окна настроек (правый клик)
        IntSupplier index;       // текущий вариант
        IntConsumer setIndex;    // выбрать вариант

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
    private Mod popup;          // окно настроек, открытое правой кнопкой
    private int popupX;
    private int popupY;
    private static final int POP_W = 170;
    private static final int ROW_H = 14;
    private static final int CARD_H = 46;
    private static final int GAP = 6;
    private float openingAnimation;
    private float tabAnimation = 1.0f;
    private float scrollPosition;

    public AuraScreen() {
        super(Text.literal("Aura Client"));
    }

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

    public static void applyTheme() {
        int[] t = THEME_COLORS[Math.floorMod(AuraClient.config.menuTheme, THEME_COLORS.length)];
        PANEL = t[0]; CARD = t[1]; CARD_HOVER = t[2];
        ACCENT = AuraClient.config.customMenuColor >= 0
                ? (0xFF000000 | (AuraClient.config.customMenuColor & 0x00FFFFFF))
                : MENU_ACCENT_COLORS[Math.floorMod(AuraClient.config.menuAccent, MENU_ACCENT_COLORS.length)];
    }

    @Override
    protected void init() {
        playUiSound(1.05f);
        applyTheme();
        panelW = Math.min(width - 24, 840);
        panelH = Math.min(height - 24, 500);
        left = (width - panelW) / 2;
        top = (height - panelH) / 2;
        cardW = (panelW - 148 - GAP) / 2;
        visibleRows = Math.max(1, (panelH - 116) / (CARD_H + GAP));

        for (int i = 0; i < TABS.length; i++) {
            int index = i;
            int tabX = left + 10;
            int tabY = top + 48 + i * 25;
            int w = 106;
            ButtonWidget button = ButtonWidget.builder(Text.empty(), pressed -> {
                playUiSound(1.2f);
                tab = index;
                tabAnimation = 0.0f;
                scroll = 0;
                scrollPosition = 0.0f;
                rebuild();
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
            scrollPosition = 0.0f;
            rebuildCards();
        });
        addDrawableChild(search);
        rebuildCards();
    }

    private void rebuild() {
        rebuildCards();
    }

    private void rebuildCards() {
        for (ButtonWidget button : cardButtons) remove(button);
        cardButtons.clear();
        shown.clear();
        List<Mod> all = new ArrayList<>();
        fill(all);
        String q = query.toLowerCase(Locale.ROOT).trim();
        for (Mod mod : all) {
            if (q.isEmpty() || mod.name.toLowerCase(Locale.ROOT).contains(q) || mod.desc.toLowerCase(Locale.ROOT).contains(q)) {
                shown.add(mod);
            }
        }
        // при поиске ищем по всем вкладкам
        if (!q.isEmpty()) {
            shown.clear();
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
            int x = left + 132 + (i % 2) * (cardW + GAP);
            int y = top + 78 + (i / 2) * (CARD_H + GAP);
            Mod mod = shown.get(i);
            ButtonWidget button = ButtonWidget.builder(Text.empty(), pressed -> {
                mod.action.run();
                AuraClient.config.save();
                Notifications.show(client, mod.name);
            }).dimensions(x, y, cardW, CARD_H).build();
            button.setAlpha(0f);
            cardButtons.add(button);
            addDrawableChild(button);
        }
    }

    // ---------- содержимое вкладок ----------

    private void fill(List<Mod> out) {
        Config c = AuraClient.config;
        switch (tab) {
            case 0 -> {
                list(out, "Анимация рук (Punchy!)", "Стиль замаха предмета от первого лица", new String[]{"обычная", "слэш", "рубящий", "тычок", "вращение", "старый стиль"}, () -> Math.floorMod(c.swingAnim, 6), v -> c.swingAnim = v);
                toggle(out, "Dynamic Crosshair", "Прицел раскрывается при движении, прыжке и наведении на сущность", () -> c.dynamicCrosshair, () -> c.dynamicCrosshair = !c.dynamicCrosshair);
                list(out, "Сила анимации рук", "Насколько сильно меняется замах", new String[]{"слабая", "обычная", "сильная"}, () -> Math.floorMod(c.swingPower, 3), v -> c.swingPower = v);
                toggle(out, "Карточка цели", "Показывает имя и здоровье последней атакованной цели", () -> c.targetCard, () -> c.targetCard = !c.targetCard);
                list(out, "Эффект удара", "Локальные частицы при атаке", new String[]{"нет", "искры", "сердца"},
                        () -> c.hitAnim == 0 ? 0 : c.hitAnim == 6 ? 2 : 1,
                        v -> c.hitAnim = v == 0 ? 0 : v == 2 ? 6 : 1);
                list(out, "Частицы попадания", "Сердца, искры или критические частицы", HITS,
                        () -> Math.floorMod(c.hitParticles, HITS.length), v -> c.hitParticles = v);
                toggle(out, "Красные края", "Края экрана подсвечиваются при получении урона", () -> c.hurtEdge, () -> c.hurtEdge = !c.hurtEdge);
                toggle(out, "Вспышка подбора", "Короткая вспышка при подборе предметов", () -> c.pickupFlash, () -> c.pickupFlash = !c.pickupFlash);
                open(out, "Бой и обзор", "Дополнительные настройки совместимых боевых эффектов", () -> client.setScreen(new CombatScreen()));
            }
            case 1 -> {
                list(out, "Нимб, аура, след", "Локальные частицы вокруг персонажа", PARTICLES,
                        () -> Math.floorMod(c.cosmetic, PARTICLES.length), v -> c.cosmetic = v);
                list(out, "Компаньон-частицы", "Локальный эффект-компаньон рядом с игроком", Pets.NAMES,
                        () -> Math.floorMod(c.petType, Pets.NAMES.length), v -> c.petType = v);
                open(out, "Косметика", "Настроить только поддерживаемые частицы и компаньона", () -> client.setScreen(new CosmeticsScreen(this)));
            }
            case 2 -> {
                toggle(out, "Физика предметов (Physics Mod)", "Выброшенные предметы лежат плашмя и вращаются в воздухе", () -> c.itemPhysics, () -> c.itemPhysics = !c.itemPhysics);
                toggle(out, "Aura Map / Minimap", "Встроенная карта местности в углу экрана", () -> c.minimap, () -> c.minimap = !c.minimap);
                toggle(out, "LambDynamicLights", "Свет от светящихся предметов в руке и рядом", () -> c.dynamicLights, () -> c.dynamicLights = !c.dynamicLights);
                toggle(out, "ETF: варианты текстур Aura", "Дополнительные варианты текстур существ _aura_1…_aura_8", () -> c.entityTextures, () -> c.entityTextures = !c.entityTextures);
                toggle(out, "EMF: модели Aura", "Простой масштаб модели через aura/entity_models/<entity>.json", () -> c.entityModels, () -> c.entityModels = !c.entityModels);
                list(out, "Размер мини-карты", "Маленькая, средняя или большая", new String[]{"маленькая", "средняя", "большая"}, () -> Math.floorMod(c.minimapSize, 3), v -> c.minimapSize = v);
                list(out, "Масштаб мини-карты", "Выбрать радиус отображаемой местности", new String[]{"близко", "средне", "далеко", "очень далеко"}, () -> Math.floorMod(c.minimapZoom, 4), v -> c.minimapZoom = v);
                toggle(out, "Светлячки ночью", "Локальные светящиеся частицы ночью", () -> c.fireflies, () -> c.fireflies = !c.fireflies);
                toggle(out, "Пыль в пещерах", "Локальные частицы пыли в тёмных пещерах", () -> c.caveDust, () -> c.caveDust = !c.caveDust);
                toggle(out, "Падающие листья", "Локальные частицы рядом с листвой", () -> c.fallingLeaves, () -> c.fallingLeaves = !c.fallingLeaves);
                toggle(out, "Брызги воды", "Локальные частицы при движении в воде", () -> c.waterSplashes, () -> c.waterSplashes = !c.waterSplashes);
                list(out, "Погода", "Локальный дождь или ясная погода", WEATHER, () -> c.weather, v -> c.weather = v);
                toggle(out, "Кольцо при прыжке", "Кольцо частиц при отрыве от земли", () -> c.jumpRing, () -> c.jumpRing = !c.jumpRing);
                toggle(out, "Метки", "Показывает сохранённые ориентиры", () -> c.marks, () -> c.marks = !c.marks);
                open(out, "Поставить метку (M)", "Сохранить точку под прицелом или у игрока", () -> Marks.add(client));
                open(out, "Метки и названия", "Переименовать или удалить сохранённые ориентиры", () -> client.setScreen(new WaypointScreen(this)));
                open(out, "Убрать последнюю метку", "Удалить последнюю добавленную точку", Marks::removeLast);
                open(out, "Убрать все метки", "Очистить список ориентиров", Marks::clear);
                open(out, "Добавить световую метку", "Оставить локальную световую точку на блоке под прицелом", () -> Graffiti.add(client));
                open(out, "Сбросить световые метки", "Удалить все оставленные световые точки", Graffiti::reset);
                open(out, "Атмосфера", "Включить или выключить локальные атмосферные частицы", () -> client.setScreen(new SkyScreen()));
                open(out, "Сонар", "Короткое кольцо частиц вокруг игрока", () -> {
                    if (client.player != null) Fx3D.sonar(client.player.getX(), client.player.getY() + 0.2, client.player.getZ());
                    close();
                });
            }
            case 3 -> {
                toggle(out, "Dynamic Crosshair", "Прицел плавно раскрывается при движении и наведении на цель", () -> c.dynamicCrosshair, () -> c.dynamicCrosshair = !c.dynamicCrosshair);
                list(out, "Цвет экрана", "Локальный цветовой фильтр поверх изображения", TONES, () -> c.screenTone, v -> c.screenTone = v);
                list(out, "Сила цвета", "Интенсивность цветового фильтра", STRENGTH, () -> c.toneStrength, v -> c.toneStrength = v);
                toggle(out, "Тёмные края", "Локальная виньетка по краям экрана", () -> c.vignette, () -> c.vignette = !c.vignette);
                toggle(out, "Полная яркость (G)", "Локальное ночное зрение для повышения видимости", () -> c.fullBright, () -> c.fullBright = !c.fullBright);
                toggle(out, "Уровень освещения", "Показывает свет блока и неба в HUD", () -> c.lightLevel, () -> c.lightLevel = !c.lightLevel);
                open(out, "Атмосфера", "Настройки локальных частиц атмосферы", () -> client.setScreen(new SkyScreen()));
            }
            case 4 -> {
                toggle(out, "Верхняя плашка", "Название Aura, пинг, FPS и время", () -> c.topBar, () -> c.topBar = !c.topBar);
                toggle(out, "Название в плашке", "Показывает подпись Aura Client", () -> c.topBarName, () -> c.topBarName = !c.topBarName);
                toggle(out, "Пинг в плашке", "Показывает задержку сервера", () -> c.topBarPing, () -> c.topBarPing = !c.topBarPing);
                toggle(out, "FPS в плашке", "Показывает FPS", () -> c.topBarFps, () -> c.topBarFps = !c.topBarFps);
                toggle(out, "Время в плашке", "Показывает местное время", () -> c.topBarTime, () -> c.topBarTime = !c.topBarTime);
                toggle(out, "FPS", "Счётчик кадров в HUD", () -> c.fps, () -> c.fps = !c.fps);
                toggle(out, "Координаты", "XYZ игрока", () -> c.coords, () -> c.coords = !c.coords);
                toggle(out, "Пинг", "Задержка до сервера", () -> c.ping, () -> c.ping = !c.ping);
                toggle(out, "Клавиатура и мышь", "Подсветка нажатых кнопок", () -> c.keys, () -> c.keys = !c.keys);
                toggle(out, "Броня", "Броня и оставшаяся прочность", () -> c.armor, () -> c.armor = !c.armor);
                toggle(out, "Предметы", "Счётчик тотемов, яблок, жемчуга и стрел", () -> c.items, () -> c.items = !c.items);
                toggle(out, "Эффекты", "Список зелий и время действия", () -> c.effects, () -> c.effects = !c.effects);
                toggle(out, "Насыщение", "Показывает текущий уровень насыщения", () -> c.saturation, () -> c.saturation = !c.saturation);
                toggle(out, "Подсказка по еде", "Показывает насыщение еды в руке", () -> c.foodPreview, () -> c.foodPreview = !c.foodPreview);
                toggle(out, "AppleSkin: подсказки еды", "Показывает голод и насыщение в подсказке каждого продукта", () -> c.foodTooltip, () -> c.foodTooltip = !c.foodTooltip);
                toggle(out, "Кто рядом", "Список игроков рядом с расстоянием", () -> c.nearby, () -> c.nearby = !c.nearby);
                toggle(out, "Эффекты зелий слева", "Список активных эффектов и времени действия", () -> c.potionsHud, () -> c.potionsHud = !c.potionsHud);
                toggle(out, "Список клавиш слева", "Показывает горячие клавиши Aura и их состояние", () -> c.hotkeysHud, () -> c.hotkeysHud = !c.hotkeysHud);
                list(out, "Chat Animation [Smooth Chat]", "Плавное появление новых сообщений в чате", new String[]{"выкл", "плавный въезд"}, () -> Math.floorMod(c.chatAnim, 2), v -> c.chatAnim = v);
                open(out, "Двигать HUD", "Перетащи поддерживаемые элементы HUD", () -> client.setScreen(new HudEditScreen()));
            }
            case 6 -> {
                toggle(out, "Свободная камера", "Удерживай Left Alt: камера осматривает мир, не поворачивая персонажа",
                        () -> c.freelookEnabled, () -> c.freelookEnabled = !c.freelookEnabled);
                open(out, "Приближение (C)", "Удерживай C для приближения камеры", () ->
                        Notifications.show(client, "Удерживай C для приближения камеры"));
            }
            case 7 -> {
                toggle(out, "Здоровье над игроками", "Показывает здоровье видимых игроков рядом", () -> c.nameHealth, () -> c.nameHealth = !c.nameHealth);
            }
            case 8 -> {
                open(out, "Менеджер аккаунтов", "Открыть сохранённые офлайн-профили", () -> client.setScreen(new AccountScreen(this)));
                open(out, "Показать активный аккаунт", "Показывает имя активной игровой сессии в чате", () -> {
                    if (client.inGameHud != null) client.inGameHud.getChatHud().addMessage(
                            Text.literal("Aura: активный аккаунт — " + client.getSession().getUsername()));
                });
            }
            case 5 -> {
                list(out, "Звук удара", "Локальный звук при атаке", new String[]{"выкл", "сильный удар", "критический удар", "слабый удар"}, () -> c.hitSound, v -> c.hitSound = v);
                toggle(out, "Звуки интерфейса Aura", "Короткий звук при действиях меню", () -> c.uiSounds, () -> c.uiSounds = !c.uiSounds);
                toggle(out, "Звуки клавиш и мыши", "Короткий звук при каждом новом нажатии", () -> c.keySounds, () -> c.keySounds = !c.keySounds);
                list(out, "Громкость звуков клавиш", "Пять уровней громкости",
                        new String[]{"очень тихо", "тихо", "средне", "громко", "максимум"},
                        () -> Math.max(0, Math.min(4, c.keySoundVolume - 1)),
                        v -> c.keySoundVolume = v + 1);
                volume(out, "Общая громкость", SoundCategory.MASTER);
                volume(out, "Музыка", SoundCategory.MUSIC);
                volume(out, "Блоки", SoundCategory.BLOCKS);
                volume(out, "Враждебные существа", SoundCategory.HOSTILE);
                volume(out, "Игроки", SoundCategory.PLAYERS);
                volume(out, "Погода", SoundCategory.WEATHER);
                volume(out, "Окружение", SoundCategory.AMBIENT);
            }
            default -> {
                toggle(out, "Авто-режим FPS", "Уменьшает количество локальных эффектов при низком FPS", () -> c.autoFps, () -> c.autoFps = !c.autoFps);
                list(out, "Порог авто-режима", "Порог включения облегчённого режима", new String[]{"30 FPS", "45 FPS", "60 FPS", "90 FPS"}, () -> c.autoFpsLimit, v -> c.autoFpsLimit = v);
                toggle(out, "Анимации меню", "Плавное появление и переходы меню", () -> c.menuAnimations, () -> c.menuAnimations = !c.menuAnimations);
                toggle(out, "Smooth Scrolling", "Плавная прокрутка карточек меню Aura", () -> c.smoothScrolling, () -> c.smoothScrolling = !c.smoothScrolling);
                toggle(out, "Smooth HUD", "Плавное перемещение панелей HUD при изменении их положения", () -> c.smoothHud, () -> c.smoothHud = !c.smoothHud);
                toggle(out, "Smooth Swapping", "Более мягкое ускорение анимации смены предмета в руке", () -> c.smoothSwapping, () -> c.smoothSwapping = !c.smoothSwapping);
                list(out, "Скорость анимаций", "Медленно, обычно или быстро", new String[]{"медленно", "обычно", "быстро"}, () -> c.animationSpeed, v -> c.animationSpeed = v);
                toggle(out, "Уведомления Aura", "Сообщения при изменении настроек", () -> c.notifications, () -> c.notifications = !c.notifications);
                list(out, "Тема меню", "Аура, Ember, Rose, Midnight, Emerald", THEMES, () -> c.menuTheme, v -> { c.menuTheme = v; applyTheme(); });
                list(out, "Цвет меню", "Цвет акцента меню Aura", MENU_ACCENTS, () -> c.menuAccent, v -> { c.menuAccent = v; applyTheme(); });
                list(out, "Цвет HUD", "Цвет фона панелей HUD", HUD_COLORS, () -> c.hudColor, v -> c.hudColor = v);
                open(out, "Ресурспаки Aura", "Каталог из 13 паков с проверкой версии и официальной установкой", () -> client.setScreen(new AuraPacksScreen(this, "1.21.4")));
                open(out, "Буст FPS", "Настройка дальности прорисовки, облаков и теней", this::boost);
                toggle(out, "Smooth Boot (Reloaded)", "Снижает приоритет только фоновых потоков загрузки ресурсов", () -> c.smoothBoot, () -> c.smoothBoot = !c.smoothBoot);
                toggle(out, "Shulker Box Tooltip", "Показывает содержимое шалкера прямо в подсказке предмета", () -> c.shulkerTip, () -> c.shulkerTip = !c.shulkerTip);
                open(out, "Aura Inventory Tools", "Просмотр слотов, подсчёт предметов и сортировка инвентаря", () -> client.setScreen(new AuraInventoryScreen(this)));
                toggle(out, "Автопополнение хотбара", "Пополнять выбранный стак из основного инвентаря при остатке 4 предмета или меньше", () -> c.inventoryAutoRefill, () -> c.inventoryAutoRefill = !c.inventoryAutoRefill);
                open(out, "Профили настроек", "Сохранять и загружать наборы настроек", () -> client.setScreen(new ProfileScreen(this)));
                open(out, "Клавиши Aura", "Посмотреть и настроить клавиши клиента", () -> client.setScreen(new AuraKeybindScreen(this)));
                open(out, "Редактор тем Aura", "Настройка пользовательских цветов меню", () -> client.setScreen(new ThemeEditorScreen(this)));
                open(out, "Галерея скриншотов", "Открыть и просмотреть скриншоты Minecraft", () -> client.setScreen(new ScreenshotGalleryScreen(this)));
                open(out, "Сбросить всё", "Вернуть настройки Aura по умолчанию", () -> {
                    AuraClient.config = new Config();
                    AuraClient.config.save();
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
        Mod mod = new Mod(name, desc, null, () -> options[Math.floorMod(get.getAsInt(), options.length)],
                () -> set.accept((Math.floorMod(get.getAsInt(), options.length) + 1) % options.length));
        mod.options = options;
        mod.index = () -> Math.floorMod(get.getAsInt(), options.length);
        mod.setIndex = set;
        out.add(mod);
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

    // ---------- рисование ----------

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        Config animationConfig = AuraClient.config;
        if (!animationConfig.smoothScrolling) {
            scrollPosition = scroll;
        } else {
            float easing = Math.min(0.28f, Math.max(0.10f, delta * 0.16f));
            scrollPosition += (scroll - scrollPosition) * easing;
            if (Math.abs(scroll - scrollPosition) < 0.005f) scrollPosition = scroll;
        }
        for (int i = 0; i < cardButtons.size(); i++) {
            float row = i / 2.0f - scrollPosition;
            int x = left + 132 + (i % 2) * (cardW + GAP);
            int y = top + 78 + Math.round(row * (CARD_H + GAP));
            ButtonWidget button = cardButtons.get(i);
            button.setPosition(x, y);
            button.active = row >= 0.0f && row < visibleRows;
        }
        if (animationConfig.menuAnimations) {
            float step = 0.045f + Math.floorMod(animationConfig.animationSpeed, 3) * 0.035f;
            openingAnimation = Math.min(1.0f, openingAnimation + step);
            tabAnimation = Math.min(1.0f, tabAnimation + step * 1.35f);
        } else {
            openingAnimation = 1.0f;
            tabAnimation = 1.0f;
        }
        // Мягкая фиолетовая окантовка и глубокая панель Aura.
        Island.pill(context, left - 3, top - 3, panelW + 6, panelH + 6, 0x887A3CFF);
        Island.pill(context, left - 1, top - 1, panelW + 2, panelH + 2, 0xAA39206A);
        Island.pill(context, left, top, panelW, panelH, PANEL);
        Island.pill(context, left + 8, top + 8, 112, panelH - 16, 0xE6080712);
        context.fill(left + 124, top + 43, left + panelW - 10, top + 44, 0xFF49316F);

        // Логотип и заголовок.
        Island.pill(context, left + 16, top + 12, 28, 28, ACCENT);
        context.drawCenteredTextWithShadow(textRenderer, "A", left + 30, top + 22, 0xFFFFFFFF);
        context.drawTextWithShadow(textRenderer, "AURA", left + 51, top + 16, TEXT);
        context.drawTextWithShadow(textRenderer, "CLIENT", left + 51, top + 28, MUTED);
        context.drawTextWithShadow(textRenderer, "Настройки клиента", left + 132, top + 17, TEXT);
        context.drawTextWithShadow(textRenderer, "Игровые функции и оформление",
                left + 132, top + 29, MUTED);

        int profileX = left + panelW - 124;
        Island.pill(context, profileX, top + 11, 108, 26, CARD);
        context.drawTextWithShadow(textRenderer, "ПРОФИЛЬ  DEFAULT  ▾",
                profileX + 8, top + 20, 0xFFD7C9FF);
        context.drawTextWithShadow(textRenderer, "×", left + panelW - 20, top + 18, 0xFFE5D9FF);
        context.fill(left + 124, top + 43, left + panelW - 10, top + 44, 0xFF49316F);

        // Левая навигация.
        for (int i = 0; i < TABS.length; i++) {
            int tabX = left + 10;
            int tabY = top + 50 + i * 25;
            int w = 108;
            boolean active = query.isEmpty() && tab == i;
            boolean hover = mouseX >= tabX && mouseX < tabX + w && mouseY >= tabY && mouseY < tabY + 21;
            if (active) {
                // Двойная подложка и тонкая световая полоса выделяют открытую категорию.
                Island.pill(context, tabX - 1, tabY - 1, w + 2, 23, 0x665A3AA8);
                Island.pill(context, tabX, tabY, w, 21, ACCENT);
                context.fill(tabX, tabY + 4, tabX + 2, tabY + 17, 0xFFFFFFFF);
            } else if (hover) {
                Island.pill(context, tabX, tabY, w, 21, CARD_HOVER);
            }
            // Номер категории помогает быстрее ориентироваться в длинном списке разделов.
            int badgeColor = active ? 0x55FFFFFF : 0x332D2850;
            Island.pill(context, tabX + 5, tabY + 3, 19, 15, badgeColor);
            String tabNumber = String.format(Locale.ROOT, "%02d", i + 1);
            context.drawCenteredTextWithShadow(textRenderer, tabNumber,
                    tabX + 14, tabY + 7, active ? 0xFFFFFFFF : 0xFF777293);
            context.drawTextWithShadow(textRenderer, TABS[i], tabX + 29, tabY + 7,
                    active ? 0xFFFFFFFF : MUTED);
            if (active) {
                Island.pill(context, tabX + w - 10, tabY + 8, 4, 5, 0xFFFFFFFF);
            }
        }

        // Плавная прокрутка карточек, их невидимые кнопки двигаются синхронно.
        context.enableScissor(left + 126, top + 72, left + panelW - 8, top + panelH - 28);
        for (int i = 0; i < shown.size(); i++) {
            float row = i / 2.0f - scrollPosition;
            if (row < -1.0f || row > visibleRows) continue;
            Mod mod = shown.get(i);
            int x = left + 132 + (i % 2) * (cardW + GAP);
            int y = top + 80 + Math.round(row * (CARD_H + GAP));
            boolean hover = mouseX >= x && mouseX < x + cardW && mouseY >= y && mouseY < y + CARD_H;
            boolean on = mod.on != null && mod.on.get();
            Island.pill(context, x, y, cardW, CARD_H,
                    hover ? CARD_HOVER : CARD);
            if (on) {
                context.fill(x + 1, y + 7, x + 3, y + CARD_H - 7, ACCENT);
            }
            context.drawTextWithShadow(textRenderer,
                    textRenderer.trimToWidth(mod.name, cardW - 48), x + 9, y + 7, TEXT);
            context.drawTextWithShadow(textRenderer,
                    textRenderer.trimToWidth(mod.desc, cardW - 18), x + 9, y + 20, MUTED);
            if (mod.on != null) {
                int sx = x + cardW - 27;
                Island.pill(context, sx, y + 7, 21, 11,
                        on ? ACCENT : 0xFF39334F);
                int knob = on ? sx + 12 : sx + 1;
                Island.pill(context, knob, y + 8, 9, 9, 0xFFFFFFFF);
            } else if (mod.value != null) {
                context.drawTextWithShadow(textRenderer,
                        textRenderer.trimToWidth(mod.value.get(), cardW - 72),
                        x + 9, y + 31, ACCENT);
                context.drawTextWithShadow(textRenderer, "›", x + cardW - 13, y + 7, MUTED);
            } else {
                context.drawTextWithShadow(textRenderer, "›", x + cardW - 13, y + 7, ACCENT);
            }
        }
        context.disableScissor();
        if (shown.isEmpty()) {
            context.drawCenteredTextWithShadow(textRenderer, "Ничего не найдено",
                    width / 2, top + 90, MUTED);
        }
        context.drawTextWithShadow(textRenderer,
                "AURA CLIENT  •  RIGHT SHIFT: МЕНЮ  •  ESC: ЗАКРЫТЬ",
                left + 132, top + panelH - 18, MUTED);
        drawPopup(context, mouseX, mouseY);
        if (animationConfig.menuAnimations) {
            int openAlpha = Math.round((1.0f - openingAnimation) * 105);
            if (openAlpha > 0) context.fill(0, 0, width, height, (openAlpha << 24));
            int tabAlpha = Math.round((1.0f - tabAnimation) * 95);
            if (tabAlpha > 0) context.fill(left + 126, top + 45, left + panelW - 8, top + panelH - 28, (tabAlpha << 24) | 0x000914);
        }
        super.render(context, mouseX, mouseY, delta);
    }

    private int popupHeight(Mod mod) {
        int rows = mod.options != null ? mod.options.length : 1;
        return 34 + rows * ROW_H + 6;
    }

    private void drawPopup(DrawContext context, int mouseX, int mouseY) {
        if (popup == null) return;
        int rows = popup.options != null ? popup.options.length : 1;
        Island.pill(context, popupX, popupY, POP_W, popupHeight(popup), PANEL);
        context.drawTextWithShadow(textRenderer, textRenderer.trimToWidth(popup.name, POP_W - 16), popupX + 8, popupY + 6, TEXT);
        context.drawTextWithShadow(textRenderer, textRenderer.trimToWidth(popup.desc, POP_W - 16), popupX + 8, popupY + 18, MUTED);
        for (int i = 0; i < rows; i++) {
            int y = popupY + 34 + i * ROW_H;
            String label;
            boolean selected;
            if (popup.options != null) {
                label = popup.options[i];
                selected = popup.index.getAsInt() == i;
            } else {
                selected = popup.on != null && popup.on.get();
                label = selected ? "Включено" : "Выключено";
            }
            boolean hover = mouseX >= popupX + 4 && mouseX < popupX + POP_W - 4 && mouseY >= y && mouseY < y + ROW_H;
            if (selected) Island.pill(context, popupX + 4, y, POP_W - 8, ROW_H, ACCENT);
            else if (hover) Island.pill(context, popupX + 4, y, POP_W - 8, ROW_H, CARD_HOVER);
            context.drawTextWithShadow(textRenderer, label, popupX + 10, y + 3, selected ? 0xFFFFFFFF : MUTED);
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        int mx = (int) mouseX;
        int my = (int) mouseY;
        if (popup != null) {
            if (mx >= popupX && mx < popupX + POP_W && my >= popupY && my < popupY + popupHeight(popup)) {
                int row = (my - popupY - 34) / ROW_H;
                int rows = popup.options != null ? popup.options.length : 1;
                if (my >= popupY + 34 && row >= 0 && row < rows) {
                    if (popup.options != null) popup.setIndex.accept(row);
                    else popup.action.run();
                    AuraClient.config.save();
                    Notifications.show(client, popup.name);
                }
                return true;
            }
            popup = null;
        }
        if (button == 1) {
            for (int i = 0; i < shown.size(); i++) {
                float row = i / 2.0f - scrollPosition;
                if (row < 0.0f || row >= visibleRows) continue;
                Mod mod = shown.get(i);
                int x = left + 132 + (i % 2) * (cardW + GAP);
                int y = top + 78 + Math.round(row * (CARD_H + GAP));
                boolean inside = mx >= x && mx < x + cardW && my >= y && my < y + CARD_H;
                if (inside && (mod.options != null || mod.on != null)) {
                    popup = mod;
                    popupX = Math.min(mx, width - POP_W - 4);
                    popupY = Math.min(my, height - popupHeight(mod) - 4);
                    return true;
                }
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        int rows = (shown.size() + 1) / 2;
        int max = Math.max(0, rows - visibleRows);
        int next = Math.max(0, Math.min(max, scroll - (int) Math.signum(verticalAmount)));
        if (next != scroll) {
            scroll = next;
        }
        return true;
    }

    private void playUiSound(float pitch) {
        if (AuraClient.config != null && AuraClient.config.uiSounds && client != null && client.player != null) {
            client.player.playSound(SoundEvents.UI_BUTTON_CLICK.value(), 0.4f, pitch);
        }
    }

    @Override
    public void close() {
        playUiSound(0.85f);
        super.close();
    }

    @Override
    public boolean shouldPause() {
        return false;
    }
}
