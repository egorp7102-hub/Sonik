package dev.aura;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.option.CloudRenderMode;
import net.minecraft.text.Text;

import java.util.function.Supplier;

/** Меню по правому Shift с вкладками слева. */
public class AuraScreen extends Screen {
    private static final String[] TABS = {"PvP", "Визуалы", "Экран", "HUD", "Косметика", "Руки", "Мир"};
    private static final String[] CROSSHAIRS = {"обычный", "точка", "крест", "квадрат"};
    private static final String[] PARTICLES = {"нет", "нимб", "аура", "огненный след"};
    private static final String[] HITS = {"нет", "сердца", "искры", "криты"};
    private static final String[] COLORS = {"белый", "фиолетовый", "красный", "золотой"};
    private static final String[] HATS = {"нет", "цилиндр", "корона", "колпак мага", "кошачьи уши", "рога", "шапка Санты", "наушники", "очки", "нимб"};
    private static final String[] WINGS = {"нет", "ангел", "демон", "аура", "бабочка", "ледяные"};
    private static final String[] TONES = {"обычный", "тёплый", "холодный", "фиолетовый", "закат", "нуар", "dreamcore", "film"};
    private static final String[] STRENGTH = {"слабо", "средне", "сильно"};
    private static final String[] WEATHER = {"как на сервере", "ясно", "дождь", "гроза"};
    private static final String[] CAPES = {"нет", "фиолетовый", "чёрный", "красный", "золотой"};
    private static int tab;
    private int row;

    public AuraScreen() {
        super(Text.literal("Aura Launcher"));
    }

    @Override
    protected void init() {
        Config c = AuraClient.config;
        for (int i = 0; i < TABS.length; i++) {
            int index = i;
            String label = (tab == i ? "▶ " : "") + TABS[i];
            addDrawableChild(ButtonWidget.builder(Text.literal(label), pressed -> {
                tab = index;
                clearAndInit();
            }).dimensions(width / 2 - 160, height / 2 - 70 + i * 24, 90, 20).build());
        }
        row = 0;
        if (tab == 0) {
            toggle("Рамка на цели", () -> c.marker, () -> c.marker = !c.marker);
            cycle("Цвет рамки", COLORS, () -> c.markerColor, () -> c.markerColor = (c.markerColor + 1) % COLORS.length);
            toggle("Здоровье цели", () -> c.targetHud, () -> c.targetHud = !c.targetHud);
            cycle("Частицы удара", HITS, () -> c.hitParticles, () -> c.hitParticles = (c.hitParticles + 1) % HITS.length);
            toggle("Тотемы, яблоки, стрелы", () -> c.items, () -> c.items = !c.items);
            toggle("Таймеры эффектов", () -> c.effects, () -> c.effects = !c.effects);
        } else if (tab == 1) {
            cycle("Прицел", CROSSHAIRS, () -> c.crosshair, () -> c.crosshair = (c.crosshair + 1) % 4);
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
        }
    }

    private void toggle(String name, Supplier<Boolean> value, Runnable action) {
        add(() -> name + ": " + (value.get() ? "вкл" : "выкл"), action);
    }

    private void cycle(String name, String[] options, Supplier<Integer> value, Runnable action) {
        add(() -> name + ": " + options[Math.floorMod(value.get(), options.length)], action);
    }

    private void add(Supplier<String> label, Runnable action) {
        addDrawableChild(ButtonWidget.builder(Text.literal(label.get()), pressed -> {
            action.run();
            AuraClient.config.save();
            pressed.setMessage(Text.literal(label.get()));
        }).dimensions(width / 2 - 55, height / 2 - 70 + row++ * 24, 215, 20).build());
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
