package dev.aura;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.pack.PackScreen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.option.CloudRenderMode;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.text.Text;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/** Меню по правому Shift с вкладками слева. */
public class AuraScreen extends Screen {
    private static final String[] TABS = {"PvP", "Визуалы", "Экран", "HUD", "Косметика", "Руки", "Мир", "Ещё"};
    private static final String[] CROSSHAIRS = {"обычный", "точка", "крест", "квадрат", "свой"};
    private static final String[] PARTICLES = {"нет", "нимб", "аура", "огненный след"};
    private static final String[] HITS = {"нет", "сердца", "искры", "криты"};
    private static final String[] COLORS = {"белый", "фиолетовый", "красный", "золотой"};
    private static final String[] HATS = {"нет", "цилиндр", "корона", "колпак мага", "кошачьи уши", "рога", "шапка Санты", "наушники", "очки", "нимб", "пиратская", "гриб", "кристальная корона", "лягушка"};
    private static final String[] WINGS = {"нет", "ангел", "демон", "аура", "бабочка", "ледяные", "дракон"};
    private static final String[] TONES = {"обычный", "тёплый", "холодный", "фиолетовый", "закат", "нуар", "dreamcore", "film"};
    private static final String[] STRENGTH = {"слабо", "средне", "сильно"};
    private static final String[] WEATHER = {"как на сервере", "ясно", "дождь", "гроза"};
    private static final String[] CAPES = {"нет", "фиолетовый", "чёрный", "красный", "золотой"};
    private static final String[] FX = {"нет", "спираль", "квадратик"};
    private static final String[] BACKS = {"нет", "рюкзак", "меч", "ракетный ранец"};
    private static final String[] TAILS = {"нет", "дьявольский", "лисий"};
    private static final String[] BOXES = {"нет", "игроки", "мобы", "все"};
    private static final String[] BOX_COLORS = {"белый", "фиолетовый", "красный", "зелёный", "жёлтый", "голубой"};
    private static final Item[] TAB_ICONS = {Items.DIAMOND_SWORD, Items.SPYGLASS, Items.PAINTING, Items.MAP,
            Items.DIAMOND_HELMET, Items.STICK, Items.GRASS_BLOCK, Items.NETHER_STAR};
    /** Значок кнопки подбирается по началу её надписи. */
    private static final Object[][] ICONS = {
            {"Рамка", Items.ITEM_FRAME}, {"Цвет рамки", Items.GLOWSTONE_DUST}, {"Здоровье", Items.GOLDEN_APPLE},
            {"Эффект на цели", Items.BLAZE_POWDER}, {"Душа", Items.SOUL_LANTERN}, {"Тотемы", Items.TOTEM_OF_UNDYING},
            {"Таймеры", Items.CLOCK}, {"Прицел", Items.TARGET}, {"Частицы вокруг", Items.END_ROD},
            {"Частицы удара", Items.REDSTONE}, {"Погода", Items.SUNFLOWER}, {"Кольцо", Items.RABBIT_FOOT},
            {"Буст", Items.FIREWORK_ROCKET}, {"Сонар", Items.COMPASS}, {"Цвет экрана", Items.PAINTING},
            {"Сила цвета", Items.GLOWSTONE_DUST}, {"Тёмные края", Items.BLACK_DYE}, {"Полоска", Items.COOKED_BEEF},
            {"Что даст", Items.BREAD}, {"Яркость", Items.TORCH}, {"Уровень", Items.LANTERN},
            {"Переместить", Items.COMPASS}, {"FPS", Items.REDSTONE}, {"Координаты", Items.MAP},
            {"Пинг", Items.ENDER_PEARL}, {"Клавиши", Items.LEVER}, {"Броня", Items.IRON_CHESTPLATE},
            {"Друзья", Items.PLAYER_HEAD}, {"Шляпа", Items.LEATHER_HELMET}, {"Крылья", Items.ELYTRA},
            {"Плащ", Items.RED_BANNER}, {"Свой скин", Items.ARMOR_STAND}, {"За спиной", Items.CHEST},
            {"Хвост", Items.FEATHER}, {"Летающий", Items.AMETHYST_SHARD}, {"Настроить руки", Items.STICK},
            {"Светлячки", Items.GLOW_BERRIES}, {"Пыль", Items.GUNPOWDER}, {"Падающие", Items.OAK_LEAVES},
            {"Брызги", Items.WATER_BUCKET}, {"Луч", Items.BEACON}, {"Эффекты кристаллов", Items.END_CRYSTAL},
            {"Границы", Items.GLASS}, {"Физика", Items.DIAMOND}, {"Ресурспаки", Items.BOOK},
            {"Нарисовать", Items.WRITABLE_BOOK}, {"Небо и цвет", Items.NETHER_STAR}, {"Бой и обзор", Items.IRON_SWORD}, {"Хитбоксы", Items.BOW}, {"Цвет хитбоксов", Items.PURPLE_DYE}};
    private final List<ButtonWidget> iconButtons = new ArrayList<>();
    private final List<ItemStack> icons = new ArrayList<>();
    private static int tab;
    private int row;

    public AuraScreen() {
        super(Text.literal("Aura Launcher"));
    }

    @Override
    protected void init() {
        Config c = AuraClient.config;
        iconButtons.clear();
        icons.clear();
        for (int i = 0; i < TABS.length; i++) {
            int index = i;
            String label = (tab == i ? "▶ " : "") + TABS[i];
            icon(addDrawableChild(ButtonWidget.builder(Text.literal(label), pressed -> {
                tab = index;
                clearAndInit();
            }).dimensions(width / 2 - 166, height / 2 - 70 + i * 22, 101, 20).build()), TAB_ICONS[i]);
        }
        row = 0;
        if (tab == 0) {
            toggle("Рамка на цели", () -> c.marker, () -> c.marker = !c.marker);
            cycle("Цвет рамки", COLORS, () -> c.markerColor, () -> c.markerColor = (c.markerColor + 1) % COLORS.length);
            toggle("Здоровье цели", () -> c.targetHud, () -> c.targetHud = !c.targetHud);
            cycle("Эффект на цели", FX, () -> c.targetFx, () -> c.targetFx = (c.targetFx + 1) % FX.length);
            toggle("Душа при убийстве", () -> c.killSoul, () -> c.killSoul = !c.killSoul);
            toggle("Тотемы, яблоки, стрелы", () -> c.items, () -> c.items = !c.items);
            toggle("Таймеры эффектов", () -> c.effects, () -> c.effects = !c.effects);
        } else if (tab == 1) {
            cycle("Прицел", CROSSHAIRS, () -> c.crosshair, () -> c.crosshair = (c.crosshair + 1) % CROSSHAIRS.length);
            cycle("Частицы вокруг", PARTICLES, () -> c.cosmetic, () -> c.cosmetic = (c.cosmetic + 1) % 4);
            cycle("Частицы удара", HITS, () -> c.hitParticles, () -> c.hitParticles = (c.hitParticles + 1) % HITS.length);
            cycle("Погода", WEATHER, () -> c.weather, () -> c.weather = (c.weather + 1) % WEATHER.length);
            toggle("Кольцо при прыжке", () -> c.jumpRing, () -> c.jumpRing = !c.jumpRing);
            add(() -> "Буст FPS (применить)", this::boost);
            add(() -> "Сонар (клавиша V)", () -> {
                Extras.sonar(client);
                close();
            });
        } else if (tab == 2) {
            cycle("Цвет экрана", TONES, () -> c.screenTone, () -> c.screenTone = (c.screenTone + 1) % TONES.length);
            cycle("Сила цвета", STRENGTH, () -> c.toneStrength, () -> c.toneStrength = (c.toneStrength + 1) % 3);
            toggle("Тёмные края", () -> c.vignette, () -> c.vignette = !c.vignette);
            toggle("Полоска насыщения", () -> c.saturation, () -> c.saturation = !c.saturation);
            toggle("Что даст еда в руке", () -> c.foodPreview, () -> c.foodPreview = !c.foodPreview);
            toggle("Яркость (G)", () -> c.fullBright, () -> c.fullBright = !c.fullBright);
            toggle("Уровень освещения", () -> c.lightLevel, () -> c.lightLevel = !c.lightLevel);
        } else if (tab == 3) {
            add(() -> "Переместить и размер...", () -> client.setScreen(new HudEditScreen()));
            toggle("FPS", () -> c.fps, () -> c.fps = !c.fps);
            toggle("Координаты", () -> c.coords, () -> c.coords = !c.coords);
            toggle("Пинг", () -> c.ping, () -> c.ping = !c.ping);
            toggle("Клавиши", () -> c.keys, () -> c.keys = !c.keys);
            toggle("Броня", () -> c.armor, () -> c.armor = !c.armor);
            toggle("Друзья", () -> c.friends, () -> c.friends = !c.friends);
        } else if (tab == 7) {
            cycle("Хитбоксы (H)", BOXES, () -> c.hitboxes, () -> c.hitboxes = (c.hitboxes + 1) % BOXES.length);
            cycle("Цвет хитбоксов", BOX_COLORS, () -> c.hitboxColor, () -> c.hitboxColor = (c.hitboxColor + 1) % BOX_COLORS.length);
            toggle("Физика предметов", () -> c.itemPhysics, () -> c.itemPhysics = !c.itemPhysics);
            add(() -> "Ресурспаки...", () -> client.setScreen(new PackScreen(client.getResourcePackManager(), manager -> {
                client.options.refreshResourcePacks(manager);
                client.setScreen(this);
            }, client.getResourcePackDir(), Text.translatable("resourcePack.title"))));
            add(() -> "Нарисовать прицел...", () -> client.setScreen(new CrosshairScreen()));
            add(() -> "Небо и цвет...", () -> client.setScreen(new SkyScreen()));
            add(() -> "Бой и обзор...", () -> client.setScreen(new CombatScreen()));
        } else if (tab == 6) {
            toggle("Светлячки ночью", () -> c.fireflies, () -> c.fireflies = !c.fireflies);
            toggle("Пыль в пещерах", () -> c.caveDust, () -> c.caveDust = !c.caveDust);
            toggle("Падающие листья", () -> c.fallingLeaves, () -> c.fallingLeaves = !c.fallingLeaves);
            toggle("Брызги воды", () -> c.waterSplashes, () -> c.waterSplashes = !c.waterSplashes);
            toggle("Луч редкости предметов", () -> c.rarityBeam, () -> c.rarityBeam = !c.rarityBeam);
            toggle("Эффекты кристаллов Энда", () -> c.crystalEffects, () -> c.crystalEffects = !c.crystalEffects);
            toggle("Границы чанка", () -> c.chunkBorders, () -> c.chunkBorders = !c.chunkBorders);
        } else if (tab == 5) {
            add(() -> "Настроить руки и меч...", () -> client.setScreen(new HandScreen()));
        } else {
            cycle("Шляпа", HATS, () -> c.hat, () -> c.hat = (c.hat + 1) % HATS.length);
            cycle("Крылья", WINGS, () -> c.wings, () -> c.wings = (c.wings + 1) % WINGS.length);
            cycle("Плащ", CAPES, () -> c.cape, () -> c.cape = (c.cape + 1) % CAPES.length);
            toggle("Свой скин", () -> c.skin, () -> c.skin = !c.skin);
            cycle("За спиной", BACKS, () -> c.back, () -> c.back = (c.back + 1) % BACKS.length);
            cycle("Хвост", TAILS, () -> c.tail, () -> c.tail = (c.tail + 1) % TAILS.length);
            toggle("Летающий дух", () -> c.pet, () -> c.pet = !c.pet);
        }
    }

    private void toggle(String name, Supplier<Boolean> value, Runnable action) {
        add(() -> name + ": " + (value.get() ? "вкл" : "выкл"), action);
    }

    private void cycle(String name, String[] options, Supplier<Integer> value, Runnable action) {
        add(() -> name + ": " + options[Math.floorMod(value.get(), options.length)], action);
    }

    private void add(Supplier<String> label, Runnable action) {
        ButtonWidget button = addDrawableChild(ButtonWidget.builder(Text.literal(label.get()), pressed -> {
            action.run();
            AuraClient.config.save();
            pressed.setMessage(Text.literal(label.get()));
        }).dimensions(width / 2 - 55, height / 2 - 70 + row++ * 24, 215, 20).build());
        for (Object[] entry : ICONS) {
            if (label.get().startsWith((String) entry[0])) {
                icon(button, (Item) entry[1]);
                break;
            }
        }
    }

    private void icon(ButtonWidget button, Item item) {
        iconButtons.add(button);
        icons.add(new ItemStack(item));
    }

    private void boost() {
        client.options.getViewDistance().setValue(6);
        client.options.getSimulationDistance().setValue(5);
        client.options.getCloudRenderMode().setValue(CloudRenderMode.OFF);
        client.options.getEntityShadows().setValue(false);
        client.options.write();
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        int left = width / 2 - 170;
        int top = height / 2 - 100;
        context.fill(left, top, left + 340, top + 220, 0xD0100E1C);
        context.fill(left, top, left + 340, top + 2, 0xFF783CFF);
        context.fill(width / 2 - 63, top + 28, width / 2 - 62, top + 200, 0xFF3A3358);
        super.render(context, mouseX, mouseY, delta);
        for (int i = 0; i < iconButtons.size(); i++) {
            context.drawItem(icons.get(i), iconButtons.get(i).getX() + 2, iconButtons.get(i).getY() + 2);
        }
        context.drawTextWithShadow(textRenderer, "AURA LAUNCHER", left + 10, top + 11, 0xFFB48CFF);
        context.drawTextWithShadow(textRenderer, TABS[tab], width / 2 - 55, top + 11, 0xFFFFFFFF);
        context.drawCenteredTextWithShadow(textRenderer, "C: зум   Левый Alt: фрилук",
                width / 2, top + 207, 0xFFBBBBCC);
    }

    @Override
    public boolean shouldPause() {
        return false;
    }
}
