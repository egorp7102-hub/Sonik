package dev.aura;

import net.minecraft.client.gui.Click;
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
            "ковбойская шляпа", "ушанка", "венок из цветов", "викингский шлем", "кепка", "бандана", "тыквенная голова", "сомбреро", "кроличьи уши",
            "колпак повара", "клубничка", "уши панды", "пчелиные усики", "летающая тарелка", "кепка с пропеллером", "уши мишки", "росток"};
    static final String[] WINGS = {"нет", "ангел", "демон", "аура", "бабочка", "ледяные", "дракон",
            "снежные", "призрачные", "снежинки",
            "огненные", "кленовые", "летучей мыши", "золотые ангельские", "неоновые", "кристальные", "радужные", "костяные", "сердечные", "пчелиные", "лепестки сакуры"};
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
            int row = i / 2 - scroll;
            if (row < 0 || row >= visibleRows) continue;
            Mod mod = shown.get(i);
            int x = left + 132 + (i % 2) * (cardW + GAP);
            int y = top + 78 + row * (CARD_H + GAP);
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
                toggle(out, "Рамка на цели", "Вращающаяся рамка вокруг игрока", () -> c.marker, () -> c.marker = !c.marker);
                list(out, "Цвет рамки", "Цвет рамки и эффектов на цели", COLORS, () -> c.markerColor, v -> c.markerColor = v);
                toggle(out, "Карточка цели", "Имя, сердца и полоска здоровья того, кого бьёшь", () -> c.targetCard, () -> c.targetCard = !c.targetCard);
                list(out, "Анимация меча", "Как выглядит замах предмета в руке от первого лица", new String[]{"обычная", "слэш", "рубящий", "тычок", "вращение", "как в старых версиях"}, () -> c.swingAnim, v -> c.swingAnim = v);
                list(out, "Сила анимации меча", "Насколько сильно меняется замах", new String[]{"слабая", "обычная", "сильная"}, () -> c.swingPower, v -> c.swingPower = v);
                list(out, "Анимация удара", "Объёмный эффект при каждом ударе", Fx3D.HIT_NAMES, () -> c.hitAnim, v -> c.hitAnim = v);
                list(out, "Цель ESP", "Фигура вокруг цели: спираль, квадрат, ромбы, призраки, кольцо, 2D кубики, 2D череп", FX, () -> c.targetFx, v -> c.targetFx = v);
                list(out, "Скорость цели", "Как быстро вращается фигура, от 1 до 10", new String[]{"1", "2", "3", "4", "5", "6", "7", "8", "9", "10"}, () -> c.targetSpeed - 1, v -> c.targetSpeed = v + 1);
                toggle(out, "Вспышка удара", "Фигура на цели вспыхивает при ударе", () -> c.targetFlash, () -> c.targetFlash = !c.targetFlash);
                toggle(out, "Тело при смерти", "Из убитого вылетает его тело и разлетается кубами", () -> c.killSoul, () -> c.killSoul = !c.killSoul);
                list(out, "Эффект убийства", "Что происходит с убитым: тело, дыра, шарик, заморозка, вспышка, шахед, рояль, чайка, пропеллер, чекушка, на колени, цыплёнок", new String[]{"тело", "чёрная дыра", "шарик", "заморозка", "вспышка частиц", "шахед", "рояль", "чайка", "пропеллер", "чекушка из портала", "на колени", "цыплёнок"}, () -> c.killFx, v -> c.killFx = v);
                list(out, "Звук убийства", "Что слышно, когда вы кого-то убили", new String[]{"выкл", "новый уровень", "колокол", "гром", "наковальня"}, () -> c.killSound, v -> c.killSound = v);
                list(out, "След от меча", "Светящаяся дуга при взмахе мечом или топором", new String[]{"выкл", "фиолетовый", "белый", "красный", "голубой", "золотой"}, () -> c.swordTrail, v -> c.swordTrail = v);
                toggle(out, "Цифры урона", "Сколько здоровья сняли. На серверах проверьте правила", () -> c.damageNumbers, () -> c.damageNumbers = !c.damageNumbers);
                toggle(out, "Эффект входа в мир", "Фиолетовые кольца и искры, когда вы заходите", () -> c.joinFx, () -> c.joinFx = !c.joinFx);
                list(out, "Фон главного меню", "Работает в главном меню Aura", new String[]{"фиолетовый", "снег", "звёзды", "закат"}, () -> c.menuBackground, v -> c.menuBackground = v);
                list(out, "Курсор в меню", "Свой курсор со следом", new String[]{"обычный", "фиолетовый", "белый", "золотой"}, () -> c.cursorFx, v -> c.cursorFx = v);
                list(out, "Таймер (J и K)", "J: старт и пауза, K: сброс", new String[]{"секундомер", "1 мин", "3 мин", "5 мин", "10 мин", "30 мин"}, () -> c.timerChoice, v -> c.timerChoice = v);
                toggle(out, "Счётчик убийств и смертей", "Справа на экране, обнуляется при выходе из мира", () -> c.killCounter, () -> c.killCounter = !c.killCounter);
                toggle(out, "Новогоднее меню", "Снег и салюты в главном меню", () -> c.festiveMenu, () -> c.festiveMenu = !c.festiveMenu);
                list(out, "Сообщение в чат (U)", "Что отправить по кнопке U. Свой текст: config/aura_message.txt", QuickChat.NAMES, () -> c.quickMessage, v -> c.quickMessage = v);
                open(out, "Музыка: играть или стоп", "Свои песни .ogg из папки aura_music", Music::toggle);
                open(out, "Музыка: следующая песня", "Переключить на следующую", Music::next);
                open(out, "Музыка: открыть папку", "Положи сюда файлы .ogg", Music::openFolder);
                list(out, "Музыка: громкость", "Громкость своих песен", new String[]{"очень тихо", "тихо", "средне", "громко", "максимум"}, () -> c.musicVolume, v -> c.musicVolume = v);
                toggle(out, "Радуга", "Переливаются след меча, крылья и свой прицел", () -> c.rainbow, () -> c.rainbow = !c.rainbow);
                toggle(out, "Экран смерти Aura", "Искры и счёт за игру", () -> c.deathScreen, () -> c.deathScreen = !c.deathScreen);
                toggle(out, "Серии убийств", "Крупные надписи: двойное, тройное", () -> c.killStreak, () -> c.killStreak = !c.killStreak);
                toggle(out, "Метка смерти", "Запоминает, где вы умерли", () -> c.deathMark, () -> c.deathMark = !c.deathMark);
                toggle(out, "Напоминания", "Инструмент, голод, каждый час игры", () -> c.reminders, () -> c.reminders = !c.reminders);
                list(out, "Следы под ногами", "Что остаётся там, где вы идёте", new String[]{"выкл", "цветы", "огонь", "снежинки"}, () -> c.footsteps, v -> c.footsteps = v);
                toggle(out, "Эффект прыжка", "Искры при прыжке и приземлении", () -> c.jumpFx, () -> c.jumpFx = !c.jumpFx);
                toggle(out, "Салют за уровень", "Фейерверк при новом уровне", () -> c.levelFx, () -> c.levelFx = !c.levelFx);
                toggle(out, "Красный пульс", "Когда здоровья три сердца и меньше", () -> c.lowPulse, () -> c.lowPulse = !c.lowPulse);
                toggle(out, "Эффект снежков", "Снежки красиво разлетаются", () -> c.snowballFx, () -> c.snowballFx = !c.snowballFx);
                toggle(out, "Уведомления об ачивках", "Говорить, когда получена ачивка", () -> c.achievementsOn, () -> c.achievementsOn = !c.achievementsOn);
                open(out, "Мои ачивки", "Сколько получено и что дальше", () -> Fun.showAwards(client));
                toggle(out, "Значок над друзьями", "Сердечко над игроками из списка друзей", () -> c.friendBadge, () -> c.friendBadge = !c.friendBadge);
                open(out, "Метка: скопировать код", "Последнюю метку можно отправить другу", () -> Social.copyMark(client));
                open(out, "Метка: вставить код", "Добавить метку друга из буфера обмена", () -> Social.pasteMark(client));
                open(out, "Заметки", "Что построить и куда идти", () -> client.setScreen(new NotesScreen()));
                open(out, "Калькулятор ресурсов", "Стаки, брёвна, палки и факелы", () -> client.setScreen(new CalcScreen()));
                open(out, "Тренировка прицела", "Попади по кругам за 30 секунд", () -> client.setScreen(new GamesScreen(this, GamesScreen.AIM)));
                open(out, "Кликер CPS", "Сколько кликов в секунду вы делаете", () -> client.setScreen(new GamesScreen(this, GamesScreen.CPS)));
                open(out, "Змейка", "Ещё есть кнопка в меню паузы", () -> client.setScreen(new GamesScreen(this, GamesScreen.SNAKE)));
                list(out, "Частицы удара", "Сердца, искры или криты при ударе по игроку", HITS, () -> c.hitParticles, v -> c.hitParticles = v);
                list(out, "Тотем", "Анимация тотема бессмертия", TOTEM, () -> c.totemMode, v -> c.totemMode = v);
                toggle(out, "Hitstop", "Короткий толчок камеры при ударе", () -> c.hitstop, () -> c.hitstop = !c.hitstop);
                toggle(out, "Красные края", "Края экрана краснеют при уроне", () -> c.hurtEdge, () -> c.hurtEdge = !c.hurtEdge);
                toggle(out, "Траектория", "Линия полёта лука, жемчуга, снежка", () -> c.trajectory, () -> c.trajectory = !c.trajectory);
                list(out, "Хитбоксы (H)", "Коробки вокруг игроков и мобов", BOXES, () -> c.hitboxes, v -> c.hitboxes = v);
                list(out, "Цвет хитбоксов", "Цвет линий хитбокса", BOX_COLORS, () -> c.hitboxColor, v -> c.hitboxColor = v);
            }
            case 1 -> {
                list(out, "Готовый образ", "Вся косметика одной кнопкой", Outfits.NAMES, () -> Outfits.current(c), v -> Outfits.apply(c, v));
                list(out, "Шляпа", "Объёмные шляпы: китайская, ёлочка, олень, эльф", HATS, () -> c.hat, v -> c.hat = v);
                list(out, "Крылья", "Крылья дракона, снежные, призрачные, снежинки", WINGS, () -> c.wings, v -> c.wings = v);
                list(out, "Нимб, аура, след", "Объёмный нимб, аура или светящийся след", PARTICLES, () -> c.cosmetic, v -> c.cosmetic = v);
                list(out, "Плащ", "Плащ с цветом, в том числе новогодний", CAPES, () -> c.cape, v -> c.cape = v);
                list(out, "За спиной", "Рюкзак, меч, ранец, мешок подарков, гирлянда", BACKS, () -> c.back, v -> c.back = v);
                list(out, "Хвост", "Хвост, который виляет", TAILS, () -> c.tail, v -> c.tail = v);
                list(out, "Питомец", "Объёмный питомец бегает за тобой", Pets.NAMES, () -> c.petType, v -> c.petType = v);
                toggle(out, "Облако со снегом", "Новогоднее облако над головой", () -> c.snowCloud, () -> c.snowCloud = !c.snowCloud);
                toggle(out, "Звёзды при ходьбе", "Звёзды под ногами, видно от третьего лица", () -> c.starSteps, () -> c.starSteps = !c.starSteps);
                toggle(out, "Молнии", "Электрические искры вокруг персонажа", () -> c.lightning, () -> c.lightning = !c.lightning);
                toggle(out, "Светящиеся глаза", "Фиолетовые глаза, заметны в темноте", () -> c.glowEyes, () -> c.glowEyes = !c.glowEyes);
                toggle(out, "Летающий дух", "Кубик-дух (если питомец не выбран)", () -> c.pet, () -> c.pet = !c.pet);
                toggle(out, "Свой скин", "Скин из лаунчера", () -> c.skin, () -> c.skin = !c.skin);
            }
            case 2 -> {
                toggle(out, "Светлячки ночью", "Светящиеся точки в темноте", () -> c.fireflies, () -> c.fireflies = !c.fireflies);
                toggle(out, "Пыль в пещерах", "Пылинки в воздухе пещер", () -> c.caveDust, () -> c.caveDust = !c.caveDust);
                toggle(out, "Падающие листья", "Листья летят из крон", () -> c.fallingLeaves, () -> c.fallingLeaves = !c.fallingLeaves);
                toggle(out, "Брызги воды", "Брызги при беге по воде", () -> c.waterSplashes, () -> c.waterSplashes = !c.waterSplashes);
                toggle(out, "Луч редкости", "Объёмный луч над редкими предметами", () -> c.rarityBeam, () -> c.rarityBeam = !c.rarityBeam);
                toggle(out, "Кристаллы Энда", "Объёмные кубики вокруг кристаллов", () -> c.crystalEffects, () -> c.crystalEffects = !c.crystalEffects);
                toggle(out, "Границы чанка", "Объёмная рамка текущего чанка", () -> c.chunkBorders, () -> c.chunkBorders = !c.chunkBorders);
                toggle(out, "Физика предметов", "Предметы лежат плоско и вращаются", () -> c.itemPhysics, () -> c.itemPhysics = !c.itemPhysics);
                list(out, "Погода", "Своя погода только у тебя", WEATHER, () -> c.weather, v -> c.weather = v);
                toggle(out, "Кольцо при прыжке", "Анимированное кольцо частиц при отрыве от земли", () -> c.jumpRing, () -> c.jumpRing = !c.jumpRing);
                list(out, "Цвет кольца прыжка", "Фиолетовый, белый или золотой", new String[]{"фиолетовый", "белый", "золотой"}, () -> Math.floorMod(c.jumpRingColor, 3), v -> c.jumpRingColor = v);
                toggle(out, "Мини-карта Aura", "Радар в правом верхнем углу: игроки, мобы и метки", () -> c.minimap, () -> c.minimap = !c.minimap);
                toggle(out, "Сущности на карте", "Показывать отметки существ на мини-карте", () -> c.minimapEntities, () -> c.minimapEntities = !c.minimapEntities);
                toggle(out, "Игроки на карте", "Отдельно показывать других игроков", () -> c.minimapPlayers, () -> c.minimapPlayers = !c.minimapPlayers);
                toggle(out, "Враждебные мобы", "Показывать зомби, скелетов, криперов и других врагов", () -> c.minimapHostile, () -> c.minimapHostile = !c.minimapHostile);
                toggle(out, "Мирные существа", "Показывать животных и других мирных существ", () -> c.minimapPassive, () -> c.minimapPassive = !c.minimapPassive);
                list(out, "Размер мини-карты", "Компактная, обычная или большая", new String[]{"компактная", "обычная", "большая"}, () -> c.minimapSize, v -> c.minimapSize = v);
                list(out, "Приближение карты", "Меняет дальность обзора: ближе или дальше", new String[]{"16 м", "24 м", "32 м", "40 м", "52 м", "64 м", "80 м"}, () -> c.minimapZoom, v -> c.minimapZoom = v);
                toggle(out, "Метки", "Метки в мире с именем и расстоянием", () -> c.marks, () -> c.marks = !c.marks);
                open(out, "Поставить метку (M)", "Метка на блоке под прицелом или под ногами", () -> Marks.add(client));
                open(out, "Переименовать метки", "Выбери точку и дай ей имя: Дом, Шахта, Деревня", () -> client.setScreen(new WaypointScreen(this)));
                open(out, "Убрать последнюю метку", "Удалить только последнюю добавленную точку", Marks::removeLast);
                open(out, "Убрать все метки", "Удалить все сохранённые точки", Marks::clear);
                open(out, "Небо и цвет", "Галактика, туманность, кровавое, луна, закат, аврора", () -> client.setScreen(new SkyScreen()));
                open(out, "Сонар (V)", "Объёмная волна вокруг тебя", () -> {
                    Extras.sonar(client);
                    close();
                });
            }
            case 3 -> {
                toggle(out, "Цвет брони HUD", "Включает выбранный цвет полос прочности брони", () -> c.armorColorOn, () -> c.armorColorOn = !c.armorColorOn);
                toggle(out, "Цвет 3D-брони", "Перекрашивает окрашиваемые слои кожаной брони", () -> c.armorModelColorOn, () -> c.armorModelColorOn = !c.armorModelColorOn);
                list(out, "Основной цвет брони", "Цвет полосы прочности", new String[]{"фиолетовый", "красный", "синий", "зелёный", "золотой", "розовый"}, () -> c.armorColor, v -> c.armorColor = v);
                list(out, "Второй цвет брони", "Второй оттенок для градиента", new String[]{"фиолетовый", "красный", "синий", "зелёный", "золотой", "розовый"}, () -> c.armorColor2, v -> c.armorColor2 = v);
                toggle(out, "Градиент брони", "Плавный переход между двумя выбранными цветами", () -> c.armorGradient, () -> c.armorGradient = !c.armorGradient);
                toggle(out, "Мерцание брони", "Движущийся световой блик на полосе прочности", () -> c.armorShimmer, () -> c.armorShimmer = !c.armorShimmer);
                list(out, "Цвет экрана", "Цветовой фильтр поверх картинки", TONES, () -> c.screenTone, v -> c.screenTone = v);
                list(out, "Сила цвета", "Насколько сильный фильтр", STRENGTH, () -> c.toneStrength, v -> c.toneStrength = v);
                toggle(out, "Тёмные края", "Виньетка по краям", () -> c.vignette, () -> c.vignette = !c.vignette);
                toggle(out, "Пульс Aura", "Мягкое анимированное кольцо вокруг прицела", () -> c.auraPulse, () -> c.auraPulse = !c.auraPulse);
                list(out, "Сила пульса", "Интенсивность свечения кольца: слабая, обычная, яркая", new String[]{"слабая", "обычная", "яркая"}, () -> Math.max(0, Math.min(2, c.auraPulseStrength - 1)), v -> c.auraPulseStrength = v + 1);
                toggle(out, "Яркость (G)", "Полная яркость без ночного зрения у других", () -> c.fullBright, () -> c.fullBright = !c.fullBright);
                toggle(out, "Уровень освещения", "Показывает свет блоков и неба", () -> c.lightLevel, () -> c.lightLevel = !c.lightLevel);
                toggle(out, "Обводка блока", "Фиолетовая обводка блока под прицелом", () -> c.outline, () -> c.outline = !c.outline);
                toggle(out, "Вспышка подбора", "Белая вспышка по краям при подборе", () -> c.pickupFlash, () -> c.pickupFlash = !c.pickupFlash);
                open(out, "Небо и цвет", "Насыщенность, контраст, яркость, туман", () -> client.setScreen(new SkyScreen()));
                open(out, "Бой и обзор", "Тотем, hitstop и другие эффекты боя", () -> client.setScreen(new CombatScreen()));
            }
            case 4 -> {
                open(out, "Запись экрана", "Включает и выключает запись через Xbox Game Bar (Win+Alt+R). Только Windows, Game Bar должен быть включён", Rec::toggle);
                toggle(out, "Главное меню Aura", "Своё главное меню с часами и скином. Применится при следующем входе в меню", () -> c.customTitle, () -> c.customTitle = !c.customTitle);
                toggle(out, "Эффекты слева (Potions)", "Список эффектов с уровнем и временем", () -> c.potionsHud, () -> c.potionsHud = !c.potionsHud);
                toggle(out, "Список клавиш (Hotkeys)", "Горячие клавиши Aura на экране", () -> c.hotkeysHud, () -> c.hotkeysHud = !c.hotkeysHud);
                toggle(out, "Авто-режим FPS", "Если FPS долго низкий, сам отключает 3D-эффекты, частицы мира и здоровье над ником", () -> c.autoFps, () -> c.autoFps = !c.autoFps);
                list(out, "Порог авто-режима", "Ниже этого FPS включается облегчённый режим", new String[]{"30 FPS", "45 FPS", "60 FPS", "90 FPS"}, () -> c.autoFpsLimit, v -> c.autoFpsLimit = v);
                toggle(out, "Без огня на экране", "Убирает пламя перед глазами, когда горишь", () -> c.noFireOverlay, () -> c.noFireOverlay = !c.noFireOverlay);
                list(out, "Размер питомца", "Насколько большой питомец рядом", PET_SIZES, () -> {
                    for (int i = 0; i < PET_SIZE_VALUES.length; i++) if (PET_SIZE_VALUES[i] == c.petSize) return i;
                    return 2;
                }, v -> c.petSize = PET_SIZE_VALUES[v]);
                list(out, "Тема меню", "Аура, Ember, Rose, Midnight, Emerald", THEMES, () -> c.menuTheme, v -> { c.menuTheme = v; applyTheme(); });
                open(out, "Двигать HUD", "Перетащи элементы и поменяй размер 10-100%", () -> client.setScreen(new HudEditScreen()));
                toggle(out, "Кто рядом", "Список игроков рядом с расстоянием", () -> c.nearby, () -> c.nearby = !c.nearby);
                list(out, "Дистанция «Кто рядом»", "До скольки блоков показывать", RANGES, () -> {
                    for (int i = 0; i < RANGE_VALUES.length; i++) if (RANGE_VALUES[i] == c.nearbyRange) return i;
                    return 2;
                }, v -> c.nearbyRange = RANGE_VALUES[v]);
                toggle(out, "Верхняя плашка", "Название, пинг, FPS и время", () -> c.topBar, () -> c.topBar = !c.topBar);
                toggle(out, "FPS", "Счётчик кадров", () -> c.fps, () -> c.fps = !c.fps);
                toggle(out, "Координаты", "XYZ игрока", () -> c.coords, () -> c.coords = !c.coords);
                toggle(out, "Пинг", "Задержка до сервера", () -> c.ping, () -> c.ping = !c.ping);
                toggle(out, "Направление", "Показывать сторону света, куда смотришь", () -> c.directionHud, () -> c.directionHud = !c.directionHud);
                toggle(out, "Биом", "Название текущего биома", () -> c.biomeHud, () -> c.biomeHud = !c.biomeHud);
                toggle(out, "Здоровье и голод", "Текущие значения здоровья и шкалы еды", () -> c.vitalsHud, () -> c.vitalsHud = !c.vitalsHud);
                toggle(out, "Клавиатура и мышь", "Кнопки светятся при нажатии", () -> c.keys, () -> c.keys = !c.keys);
                toggle(out, "Броня", "Броня и её прочность", () -> c.armor, () -> c.armor = !c.armor);
                toggle(out, "Друзья", "Кто из друзей на сервере", () -> c.friends, () -> c.friends = !c.friends);
                toggle(out, "Полоска насыщения", "Насыщение под едой", () -> c.saturation, () -> c.saturation = !c.saturation);
                toggle(out, "Что даст еда", "Подсказка по еде в руке", () -> c.foodPreview, () -> c.foodPreview = !c.foodPreview);
            }
            case 6 -> {
                toggle(out, "Свободная камера", "Left Alt: осматривать мир, не поворачивая персонажа", () -> c.freelookEnabled, () -> c.freelookEnabled = !c.freelookEnabled);
                open(out, "Настройки Minecraft", "Открой настройки игры, чтобы изменить клавиши Left Alt, C и Right Shift", () -> client.setScreen(new net.minecraft.client.gui.screen.option.OptionsScreen(this, client.options)));
            }
            case 7 -> {
                toggle(out, "Низкий огонь", "Огонь на экране ниже", () -> c.lowFire, () -> c.lowFire = !c.lowFire);
                toggle(out, "Низкий щит", "Щит в руке опущен ниже", () -> c.lowShield, () -> c.lowShield = !c.lowShield);
                toggle(out, "Прочность у прицела", "Проценты прочности предмета и брони", () -> c.durability, () -> c.durability = !c.durability);
                toggle(out, "Тотемы, яблоки, стрелы", "Счётчик нужных предметов", () -> c.items, () -> c.items = !c.items);
                toggle(out, "Таймеры эффектов", "Сколько осталось у зелий", () -> c.effects, () -> c.effects = !c.effects);
                toggle(out, "Здоровье под ником", "Сколько сердец у игрока рядом", () -> c.nameHealth, () -> c.nameHealth = !c.nameHealth);
            }
            case 8 -> {
                open(out, "Менеджер аккаунтов", "Добавляй офлайн-профили и выбирай сохранённый аккаунт для следующего запуска", () -> client.setScreen(new AccountScreen(this)));
                open(out, "Показать активный аккаунт", "Имя текущей игровой сессии", () -> {
                    if (client.inGameHud != null) client.inGameHud.getChatHud().addMessage(
                            Text.literal("Aura: активный аккаунт — " + client.getSession().getUsername()
                                    + ". Для смены профиля выйди из игры и выбери аккаунт в Aura Launcher."));
                });
            }
            case 5 -> {
                list(out, "Звук удара", "Локальный звук при атаке", new String[]{"выкл", "сильный удар", "критический удар", "слабый удар", "монетка", "наковальня"}, () -> c.hitSound, v -> c.hitSound = v);
                toggle(out, "Звуки интерфейса Aura", "Мягкий звук при уведомлениях и действиях меню", () -> c.uiSounds, () -> c.uiSounds = !c.uiSounds);
                toggle(out, "Звуки клавиш и мыши", "Короткий звук при нажатии клавиш или кнопок мыши", () -> c.keySounds, () -> c.keySounds = !c.keySounds);
                list(out, "Громкость звуков клавиш", "Пять уровней громкости", new String[]{"очень тихо", "тихо", "средне", "громко", "максимум"},
                        () -> Math.max(0, Math.min(4, c.keySoundVolume - 1)),
                        v -> c.keySoundVolume = v + 1);
                volume(out, "Общая громкость", SoundCategory.MASTER);
                volume(out, "Музыка", SoundCategory.MUSIC);
                volume(out, "Блоки", SoundCategory.BLOCKS);
                volume(out, "Враждебные существа", SoundCategory.HOSTILE);
                volume(out, "Игроки", SoundCategory.PLAYERS);
                volume(out, "Погода", SoundCategory.WEATHER);
                volume(out, "Окружение", SoundCategory.AMBIENT);
                list(out, "Частицы игры", "Все, меньше или минимум: заметно поднимает FPS", PARTICLE_LEVELS,
                        () -> client.options.getParticles().getValue().ordinal(),
                        v -> {
                            var option = client.options.getParticles();
                            var levels = option.getValue().getDeclaringClass().getEnumConstants();
                            option.setValue(levels[Math.floorMod(v, levels.length)]);
                        });
            }
            default -> {
                open(out, "Руки и меч", "Положение и размер предмета в руках", () -> client.setScreen(new HandScreen()));
                list(out, "Прицел", "Стиль прицела", CROSSHAIRS, () -> c.crosshair, v -> c.crosshair = v);
                open(out, "Редактор прицела Aura", "Форма, размер, цвет, прозрачность, обводка и сохранение четырёх пресетов", () -> client.setScreen(new CrosshairScreen()));
                open(out, "Aura Inventory", "Обзор 36 слотов, подсчёт предметов и быстрый выбор хотбара", () -> client.setScreen(new AuraInventoryScreen(this)));
                open(out, "Ресурспаки Aura", "6 паков Aura: включи стрелкой", () -> client.setScreen(new PackScreen(client.getResourcePackManager(), manager -> {
                    client.options.refreshResourcePacks(manager);
                    client.setScreen(this);
                }, client.getResourcePackDir(), Text.translatable("resourcePack.title"))));
                open(out, "Буст FPS", "Самые лёгкие настройки игры, выключает украшения", this::boost);
                toggle(out, "Шалкер в подсказке", "Что лежит внутри шалкера", () -> c.shulkerTip, () -> c.shulkerTip = !c.shulkerTip);
                open(out, "Профили настроек", "Сохраняй до четырёх наборов и возвращайся к ним позже", () -> client.setScreen(new ProfileScreen(this)));
                open(out, "Aura Cloud", "Резервные копии и синхронизация настроек через OneDrive или Google Drive", () -> client.setScreen(new AuraCloudScreen(this)));
                toggle(out, "Анимации меню", "Плавное появление меню и переходы между вкладками", () -> c.menuAnimations, () -> c.menuAnimations = !c.menuAnimations);
                list(out, "Скорость анимаций", "Медленно, обычно или быстро", new String[]{"медленно", "обычно", "быстро"}, () -> c.animationSpeed, v -> c.animationSpeed = v);
                toggle(out, "Уведомления Aura", "Показывать сообщения при изменении настроек и профилей", () -> c.notifications, () -> c.notifications = !c.notifications);
                list(out, "Длительность уведомлений", "Коротко, обычно или долго", new String[]{"коротко", "обычно", "долго"}, () -> c.notificationDuration, v -> c.notificationDuration = v);
                list(out, "Цвет меню", "Цвет акцента меню Aura", MENU_ACCENTS, () -> c.menuAccent, v -> { c.menuAccent = v; applyTheme(); });
                list(out, "Цвет HUD", "Цвет фона панелей HUD", HUD_COLORS, () -> c.hudColor, v -> c.hudColor = v);
                open(out, "Клавиши Aura", "Посмотреть стандартные клавиши и открыть их переназначение", () -> client.setScreen(new AuraKeybindScreen(this)));
                open(out, "Редактор тем Aura", "Выбирай готовые палитры, настраивай цвета и сохраняй свои темы", () -> client.setScreen(new ThemeEditorScreen(this)));
                open(out, "Обновления Aura", "Проверить версию, прочитать изменения и открыть скачивание", () -> client.setScreen(new UpdateScreen(this)));
                open(out, "Галерея скриншотов", "Просмотр, открытие папки и удаление снимков Minecraft", () -> client.setScreen(new ScreenshotGalleryScreen(this)));
                open(out, "Сбросить всё", "Вернуть все настройки по умолчанию", () -> {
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
        // по умолчанию игра держит не больше 120 кадров: снимаем ограничение
        client.options.getMaxFps().setValue(260);
        client.options.getEnableVsync().setValue(false);
        client.options.getEntityDistanceScaling().setValue(0.5);
        client.options.getBiomeBlendRadius().setValue(0);
        client.options.getAo().setValue(false);
        // украшения Aura тоже стоят кадров
        Config c = AuraClient.config;
        c.rainbow = false;
        c.swordTrail = 0;
        c.footsteps = 0;
        c.jumpFx = false;
        c.levelFx = false;
        c.snowballFx = false;
        c.joinFx = false;
        c.save();
        client.options.write();
    }

    // ---------- рисование ----------

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        Config animationConfig = AuraClient.config;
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

        // Две колонки функциональных карточек. Все действия по-прежнему связаны
        // с исходными настройками Config и обработчиками модулей.
        for (int i = 0; i < shown.size(); i++) {
            int row = i / 2 - scroll;
            if (row < 0 || row >= visibleRows) continue;
            Mod mod = shown.get(i);
            int x = left + 132 + (i % 2) * (cardW + GAP);
            int y = top + 80 + row * (CARD_H + GAP);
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
    public boolean mouseClicked(Click click, boolean doubled) {
        int mx = (int) click.x();
        int my = (int) click.y();
        int button = click.button();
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
                int row = i / 2 - scroll;
                if (row < 0 || row >= visibleRows) continue;
                Mod mod = shown.get(i);
                int x = left + 132 + (i % 2) * (cardW + GAP);
                int y = top + 78 + row * (CARD_H + GAP);
                boolean inside = mx >= x && mx < x + cardW && my >= y && my < y + CARD_H;
                if (inside && (mod.options != null || mod.on != null)) {
                    popup = mod;
                    popupX = Math.min(mx, width - POP_W - 4);
                    popupY = Math.min(my, height - popupHeight(mod) - 4);
                    return true;
                }
            }
        }
        return super.mouseClicked(click, doubled);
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
