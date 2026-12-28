package dev.aura;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;

/** Боевые визуальные эффекты, которые действительно подключены в версии 1.21.4. */
public final class CombatScreen extends Screen {
    private static final String[] HITS = {"нет", "искры", "сердца"};
    private static final String[] TARGET_PARTICLES = {"нет", "сердца", "искры", "криты"};

    public CombatScreen() {
        super(Text.literal("Бой и обзор"));
    }

    @Override
    protected void init() {
        Config c = AuraClient.config;
        int x = width / 2 - 110;
        int y = height / 2 - 44;
        addDrawableChild(ButtonWidget.builder(targetLabel(c.targetCard), b -> {
            c.targetCard = !c.targetCard;
            b.setMessage(targetLabel(c.targetCard));
            c.save();
        }).dimensions(x, y, 220, 20).build());
        addDrawableChild(ButtonWidget.builder(hitLabel(c.hitAnim), b -> {
            c.hitAnim = c.hitAnim == 0 ? 1 : c.hitAnim == 1 ? 6 : 0;
            b.setMessage(hitLabel(c.hitAnim));
            c.save();
        }).dimensions(x, y + 26, 220, 20).build());
        addDrawableChild(ButtonWidget.builder(particlesLabel(c.hitParticles), b -> {
            c.hitParticles = (c.hitParticles + 1) % TARGET_PARTICLES.length;
            b.setMessage(particlesLabel(c.hitParticles));
            c.save();
        }).dimensions(x, y + 52, 220, 20).build());
        addDrawableChild(ButtonWidget.builder(toggleLabel("Красные края", c.hurtEdge), b -> {
            c.hurtEdge = !c.hurtEdge;
            b.setMessage(toggleLabel("Красные края", c.hurtEdge));
            c.save();
        }).dimensions(x, y + 78, 220, 20).build());
        addDrawableChild(ButtonWidget.builder(toggleLabel("Вспышка подбора", c.pickupFlash), b -> {
            c.pickupFlash = !c.pickupFlash;
            b.setMessage(toggleLabel("Вспышка подбора", c.pickupFlash));
            c.save();
        }).dimensions(x, y + 104, 220, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("Готово"), b -> close())
                .dimensions(x, y + 136, 220, 20).build());
    }

    private static Text targetLabel(boolean value) {
        return toggleLabel("Карточка цели", value);
    }

    private static Text hitLabel(int value) {
        String label = value == 0 ? HITS[0] : value == 6 ? HITS[2] : HITS[1];
        return Text.literal("Эффект удара: " + label);
    }

    private static Text particlesLabel(int value) {
        return Text.literal("Частицы попадания: " +
                TARGET_PARTICLES[Math.floorMod(value, TARGET_PARTICLES.length)]);
    }

    private static Text toggleLabel(String label, boolean value) {
        return Text.literal(label + ": " + (value ? "вкл" : "выкл"));
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        super.render(context, mouseX, mouseY, delta);
        context.drawCenteredTextWithShadow(textRenderer, "Бой и обзор", width / 2, 14, 0xFFB48CFF);
    }

    @Override
    public boolean shouldPause() {
        return false;
    }
}
