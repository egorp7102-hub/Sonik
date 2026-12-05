package dev.aura;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;

import java.util.function.Supplier;

/** Боевые эффекты и обзор. */
public class CombatScreen extends Screen {
    private static final String[] TOTEM = {"обычная", "скрыта", "с сиянием"};
    private int row;

    public CombatScreen() {
        super(Text.literal("Бой и обзор"));
    }

    @Override
    protected void init() {
        Config c = AuraClient.config;
        row = 0;
        add(() -> "Тотем: " + TOTEM[Math.floorMod(c.totemMode, 3)], () -> c.totemMode = (c.totemMode + 1) % 3);
        add(() -> "Hitstop (толчок): " + onOff(c.hitstop), () -> c.hitstop = !c.hitstop);
        add(() -> "Красные края: " + onOff(c.hurtEdge), () -> c.hurtEdge = !c.hurtEdge);
        add(() -> "Низкий огонь: " + onOff(c.lowFire), () -> c.lowFire = !c.lowFire);
        add(() -> "Низкий щит: " + onOff(c.lowShield), () -> c.lowShield = !c.lowShield);
        add(() -> "Обводка блока: " + onOff(c.outline), () -> c.outline = !c.outline);
        add(() -> "Траектория: " + onOff(c.trajectory), () -> c.trajectory = !c.trajectory);
        add(() -> "Вспышка подбора: " + onOff(c.pickupFlash), () -> c.pickupFlash = !c.pickupFlash);
        add(() -> "Сбросить", () -> {
            c.totemMode = 0;
            c.hitstop = c.hurtEdge = c.lowFire = c.lowShield = c.outline = c.trajectory = c.pickupFlash = false;
            clearAndInit();
        });
        add(() -> "Готово", () -> close());
    }

    private static String onOff(boolean value) {
        return value ? "вкл" : "выкл";
    }

    private void add(Supplier<String> label, Runnable action) {
        int x = width / 2 - 155 + (row % 2) * 160;
        int y = 36 + (row++ / 2) * 24;
        addDrawableChild(ButtonWidget.builder(Text.literal(label.get()), pressed -> {
            action.run();
            AuraClient.config.save();
            pressed.setMessage(Text.literal(label.get()));
        }).dimensions(x, y, 150, 20).build());
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        super.render(context, mouseX, mouseY, delta);
        context.drawCenteredTextWithShadow(textRenderer, "Бой и обзор", width / 2, 16, 0xFFB48CFF);
    }

    @Override
    public boolean shouldPause() {
        return false;
    }
}
