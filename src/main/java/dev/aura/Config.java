package dev.aura;

import com.google.gson.Gson;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

public class Config {
    public boolean fps = false;
    public boolean coords = false;
    public boolean ping = false;
    public boolean keys = false;
    public boolean armor = false;
    public int crosshair = 0;   // 0 обычный, 1 точка, 2 крест, 3 квадрат
    public int hat = 0;        // 0 нет, 1 цилиндр, 2 корона, 3 колпак мага, 4 кошачьи уши, 5 рога
    public int hatColor = 0;   // 0 как задумано, 1 красный, 2 синий, 3 зелёный, 4 золотой, 5 чёрный, 6 белый, 7 розовый
    public int wings = 0;      // 0 нет, 1 ангел, 2 демон, 3 аура
    public boolean marker = true;      // рамка вокруг игрока, которого ударил
    public boolean targetHud = true;
    public boolean items = false;       // счётчик тотемов, яблок, стрел
    public boolean effects = false;
    public boolean saturation = false;
    public boolean foodPreview = false;
    public boolean directionHud = false;
    public boolean biomeHud = false;
    public boolean vitalsHud = false;
    public int markerColor = 0;
    public int hitParticles = 0;       // 0 нет, 1 сердца, 2 искры, 3 криты
    public int screenTone = 0;        // 0 обычный, 1 тёплый, 2 холодный, 3 фиолетовый, 4 закат
    public int toneStrength = 1;
    public boolean vignette = false;
    public boolean auraPulse = false; // мягкое пульсирующее кольцо вокруг прицела
    public int auraPulseStrength = 1; // 1..3
    public int weather = 0;           // 0 как на сервере, 1 ясно, 2 дождь, 3 гроза
    public boolean jumpRing = false;
    public int jumpRingColor = 0; // 0 фиолетовый, 1 белый, 2 золотой
    public int cape = 0;
    public java.util.Map<String, Pos> hud = new java.util.HashMap<>();

    /** Место элемента HUD: доли экрана и размер в процентах. */
    public static class Pos {
        public float x;
        public float y;
        public int scale = 100;

        public Pos() {
        }

        public Pos(float x, float y) {
            this.x = x;
            this.y = y;
        }
    }

    public HandPos rightHand = new HandPos();
    public HandPos leftHand = new HandPos();

    /** Сдвиг и размер предмета в руке. Сдвиг в сотых долях блока, размер в процентах. */
    public static class HandPos {
        public int x;       // вправо (+) / влево (-)
        public int y;       // вверх (+) / вниз (-)
        public int z;       // дальше (+) / ближе (-)
        public int scale = 100;
    }

    public boolean fullBright = false;
    public boolean lightLevel = false;
    public boolean fireflies = false;
    public boolean caveDust = false;
    public boolean fallingLeaves = false;
    public boolean waterSplashes = false;
    public boolean rarityBeam = false;
    public boolean crystalEffects = false;
    public boolean chunkBorders = false;
    public int targetFx = 1;          // 0 нет, 1 спираль, 2 квадратик
    public boolean killSoul = true;
    public boolean joinFx = true;         // кольца и искры при входе в мир
    public int swordTrail = 0;            // след от меча: 0 нет, 1 фиолетовый, 2 белый, 3 красный, 4 голубой, 5 золотой
    public boolean damageNumbers = false; // цифры урона над тем, кого бьёшь
    public int killSound = 0;             // 0 нет, 1 уровень, 2 колокол, 3 гром, 4 наковальня
    public int menuBackground = 0;        // 0 фиолетовый, 1 снег, 2 звёзды, 3 закат
    public int cursorFx = 0;              // 0 обычный курсор, 1 фиолетовый, 2 белый, 3 золотой
    public int timerChoice = 0;           // 0 секундомер, дальше таймер, см. Tools.TIMER_MINUTES
    public boolean killCounter = false;   // счётчик убийств и смертей
    public boolean festiveMenu = true;    // снег и салюты в главном меню
    public int quickMessage = 0;          // сообщение на кнопку U, см. QuickChat.NAMES
    public int musicVolume = 2;           // 0..4
    public boolean rainbow = false;       // переливающиеся цвета следа меча, крыльев и прицела
    public boolean deathScreen = true;    // счёт на экране смерти
    public boolean killStreak = true;     // надписи за серию убийств
    public boolean deathMark = false;     // метка на месте смерти
    public boolean reminders = false;     // напоминания
    public int footsteps = 0;             // 0 нет, 1 цветы, 2 огонь, 3 снежинки
    public boolean jumpFx = false;        // искры при прыжке и приземлении
    public boolean levelFx = true;        // салют за новый уровень
    public boolean lowPulse = false;      // красный пульс при низком здоровье
    public boolean snowballFx = true;     // красивый разлёт снежков
    public boolean achievementsOn = true; // уведомления об ачивках
    public int statKills = 0;
    public double statWalked = 0;
    public int awards = 0;
    public boolean friendBadge = true;    // сердечко над друзьями
    public String[] notes = new String[0];
    public int killFx = 0;            // 0 тело, 1 чёрная дыра, 2 шарик, 3 заморозка, 4 частицы, 5 шахед, 6 рояль, 7 чайка, 8 пропеллер, 9 чекушка, 10 на колени, 11 цыплёнок
    public boolean itemPhysics = true;
    public int crosshairColor = 0;
    public int crosshairSize = 6;
    public int crosshairThickness = 2;
    public int crosshairGap = 3;
    public int crosshairOpacity = 100;
    public boolean crosshairOutline = false;
    public int[] crosshairRows = defaultCrosshair();
    public int back = 0;              // 0 нет, 1 рюкзак, 2 меч, 3 ракетный ранец
    public int tail = 0;              // 0 нет, 1 дьявольский, 2 лисий
    public boolean pet = false;
    public int hitboxes = 0;          // 0 нет, 1 игроки, 2 мобы, 3 все
    public int hitboxColor = 1;
    public int imgSaturation = 3;
    public int imgContrast = 1;
    public int imgBrightness = 1;
    public int fogMode = 0;
    public int fogRed = 183;
    public int fogGreen = 140;
    public int fogBlue = 255;
    public int fogStrength = 50;
    public int skyEffect = 0;
    public int totemMode = 0;
    public boolean hitstop = false;
    public boolean hurtEdge = false;
    public boolean lowFire = false;
    public boolean lowShield = false;
    public boolean outline = false;
    public boolean trajectory = false;
    public boolean pickupFlash = false;
    public boolean friends = true;
    public boolean freelookEnabled = true; // разрешить свободную камеру на Left Alt
    public boolean autoFps = true;    // сам отключать тяжёлые эффекты при низком FPS
    public int autoFpsLimit = 2;      // порог: 0 это 30, 1 это 45, 2 это 60, 3 это 90 FPS
    public int swingAnim = 0;         // анимация меча: 0 обычная, 1 слэш, 2 рубящий, 3 тычок, 4 вращение, 5 как в старых версиях
    public int swingPower = 1;        // сила анимации: 0 слабая, 1 обычная, 2 сильная
    public int hitAnim = 1;           // 0 нет, 1 кольцо, 2 осколки, 3 разрез, 4 звезда, 5 спираль, 6 сердечки, 7 молния
    public int petType = 0;           // 0 нет, см. Pets.NAMES
    public boolean snowCloud = false; // новогоднее облако со снегом над головой
    public boolean starSteps = false;  // звёзды при ходьбе
    public boolean lightning = false;  // молнии вокруг персонажа
    public boolean glowEyes = false;   // светящиеся фиолетовые глаза
    public boolean targetCard = false; // карточка с именем и сердцами того, кого бьёшь
    public boolean topBar = true;     // верхняя плашка
    public boolean topBarName = true;
    public boolean topBarPing = true;
    public boolean topBarFps = true;
    public boolean topBarTime = true;
    public boolean durability = true; // прочность предмета и брони у прицела
    public boolean keySounds = false; // звуки нажатия клавиш и мыши
    public boolean uiSounds = true; // звуки интерфейса Aura
    public int keySoundVolume = 3;    // 1..5
    public boolean shulkerTip = true; // содержимое шалкера в подсказке
    public int menuQuery = 0;
    public int targetSpeed = 3;       // 1..10, скорость вращения формы на цели
    public boolean targetFlash = true; // вспышка формы при ударе
    public boolean minimap = false;
    public boolean minimapEntities = true;
    public boolean minimapPlayers = true;
    public boolean minimapHostile = true;
    public boolean minimapPassive = true;
    public int minimapSize = 1; // 0 компактная, 1 обычная, 2 большая
    public int minimapZoom = 3; // 0 ближе, 3 обычно, 6 дальше
    public boolean marks = true;
    public java.util.List<Mark> markList = new java.util.ArrayList<>();
    public boolean customTitle = true; // главное меню Aura вместо ванильного
    public boolean potionsHud = false;  // список эффектов слева
    public boolean hotkeysHud = false; // список клавиш Aura слева
    public boolean noFireOverlay = false;
    public int petSize = 100;
    public int menuTheme = 0;         // см. AuraScreen.THEMES
    public int menuAccent = 0;        // цвет акцента меню
    public int hudColor = 0;          // цвет панелей HUD
    public int customMenuColor = -1;  // пользовательский RGB цвет меню, -1 = цвет темы
    public int customHudColor = -1;   // пользовательский RGB цвет HUD, -1 = цвет темы
    public boolean menuAnimations = true;
    public int animationSpeed = 1; // 0 медленно, 1 обычно, 2 быстро
    public boolean notifications = true; // уведомления Aura при изменении настроек
    public int notificationDuration = 1; // 0 коротко, 1 обычно, 2 долго
    public boolean nameHealth = true; // здоровье у ника игроков рядом
    public boolean nearby = false;     // список игроков рядом
    public int nearbyRange = 70;

    // ===== Новые настройки (пока только хранятся, логика не подключена) =====
    public boolean armorColorOn = false;   // цвет полосы брони в HUD
    public boolean armorModelColorOn = false; // цвет окрашиваемых слоёв 3D-брони
    public int armorColor = 0;             // 0 обычный, 1 красный, 2 синий, 3 зелёный, 4 золотой, 5 фиолетовый
    public int armorColor2 = 0;            // второй цвет для градиента
    public boolean armorGradient = false;  // переход между цветами
    public boolean armorShimmer = false;   // мерцание
    public int timeOfDay = -1;             // -1 как на сервере, 0..24000 своё время суток
    public int hitSound = 0;               // 0 нет, 1 удар, 2 крит, 3 слабый удар
    public int totemSound = 0;             // 0 как в игре, 1 тихо, 2 колокольчик
    public int disorientSound = 0;         // 0 нет, 1 звон, 2 гул
    public int tabAnim = 0;                // 0 нет, 1 плавное появление, 2 выезд
    public int chatAnim = 0;               // 0 нет, 1 плавное появление, 2 выезд
    public int hotbarAnim = 0;             // 0 нет, 1 подпрыгивание выбранного слота, 2 плавный переход
    public int handShader = 0;             // 0 нет, 1 свечение, 2 неон
    public boolean handOutline = false;    // обводка руки
    public int handOutlineColor = 0;       // 0 фиолетовый, 1 белый, 2 золотой

    public static class Mark {
        public String name = "Метка";
        public int colorIndex = 0;
        public int iconIndex = 0; // 0 метка, 1 дом, 2 шахта, 3 деревня, 4 портал
        public double x;
        public double y;
        public double z;
    }
    public boolean skin = true;
    public int cosmetic = 0;    // 0 нет, 1 нимб, 2 аура, 3 след

    public static int[] defaultCrosshair() {
        int[] rows = new int[15];
        for (int i = 3; i <= 11; i++) {
            if (i >= 6 && i <= 8) continue;
            rows[7] |= 1 << i;
            rows[i] |= 1 << 7;
        }
        return rows;
    }

    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("aura.json");
    private static final Path BACKUP_FILE = FILE.resolveSibling("aura.json.bak");
    private static final Path BROKEN_FILE = FILE.resolveSibling("aura.json.broken");

    private static Config readConfig(Path path) throws IOException {
        String raw = Files.readString(path);
        com.google.gson.JsonElement json;
        try {
            json = com.google.gson.JsonParser.parseString(raw);
        } catch (RuntimeException e) {
            throw new IOException("повреждённый JSON", e);
        }
        if (!json.isJsonObject()) throw new IOException("корень файла настроек не является объектом");
        com.google.gson.JsonObject object = json.getAsJsonObject();
        if (!object.has("fps") && !object.has("coords") && !object.has("crosshair")
                && !object.has("marker") && !object.has("minimap") && !object.has("menuTheme")) {
            throw new IOException("файл не похож на настройки Aura");
        }
        Config config = new Gson().fromJson(object, Config.class);
        if (config == null) throw new IOException("файл настроек пустой");
        if (config.crosshairRows == null || config.crosshairRows.length != 15) {
            config.crosshairRows = defaultCrosshair();
        }
        return config;
    }

    private static void moveReplace(Path source, Path target) throws IOException {
        try {
            Files.move(source, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException ignored) {
            Files.move(source, target, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private static void preserveBroken(Path path) {
        try {
            Files.copy(path, BROKEN_FILE, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            System.err.println("Aura: не удалось сохранить повреждённый файл " + path + ": " + e);
        }
    }

    public static Config load() {
        if (!Files.isRegularFile(FILE)) {
            if (Files.isRegularFile(BACKUP_FILE)) {
                try {
                    Config restored = readConfig(BACKUP_FILE);
                    Path temp = FILE.resolveSibling(FILE.getFileName() + ".restore.tmp");
                    Files.createDirectories(FILE.getParent());
                    Files.copy(BACKUP_FILE, temp, StandardCopyOption.REPLACE_EXISTING);
                    moveReplace(temp, FILE);
                    System.err.println("Aura: настройки восстановлены из aura.json.bak");
                    return restored;
                } catch (IOException | RuntimeException e) {
                    preserveBroken(BACKUP_FILE);
                    System.err.println("Aura: резервная копия настроек недоступна: " + e);
                }
            }
            return new Config();
        }

        try {
            return readConfig(FILE);
        } catch (IOException | RuntimeException primaryError) {
            preserveBroken(FILE);
            if (Files.isRegularFile(BACKUP_FILE)) {
                try {
                    Config restored = readConfig(BACKUP_FILE);
                    Path temp = FILE.resolveSibling(FILE.getFileName() + ".restore.tmp");
                    Files.createDirectories(FILE.getParent());
                    Files.copy(BACKUP_FILE, temp, StandardCopyOption.REPLACE_EXISTING);
                    moveReplace(temp, FILE);
                    System.err.println("Aura: повреждённый aura.json сохранён как aura.json.broken; настройки восстановлены из копии");
                    return restored;
                } catch (IOException | RuntimeException backupError) {
                    preserveBroken(BACKUP_FILE);
                    System.err.println("Aura: не удалось прочитать резервную копию: " + backupError);
                }
            } else {
                System.err.println("Aura: aura.json повреждён, резервной копии нет: " + primaryError);
            }
            return new Config();
        }
    }

    public void save() {
        Path temporary = FILE.resolveSibling(FILE.getFileName() + ".tmp");
        Path backupTemporary = BACKUP_FILE.resolveSibling(BACKUP_FILE.getFileName() + ".tmp");
        try {
            Files.createDirectories(FILE.getParent());
            Files.writeString(temporary, new Gson().toJson(this));

            // Перед заменой текущего файла сохраняем последнюю исправную версию.
            if (Files.isRegularFile(FILE)) {
                try {
                    readConfig(FILE);
                    Files.copy(FILE, backupTemporary, StandardCopyOption.REPLACE_EXISTING);
                    moveReplace(backupTemporary, BACKUP_FILE);
                } catch (IOException | RuntimeException invalidCurrent) {
                    preserveBroken(FILE);
                }
            }
            moveReplace(temporary, FILE);
        } catch (IOException e) {
            try { Files.deleteIfExists(temporary); } catch (IOException cleanupError) { e.addSuppressed(cleanupError); }
            try { Files.deleteIfExists(backupTemporary); } catch (IOException cleanupError) { e.addSuppressed(cleanupError); }
            System.err.println("Aura: не удалось сохранить настройки: " + e);
        }
    }
}
