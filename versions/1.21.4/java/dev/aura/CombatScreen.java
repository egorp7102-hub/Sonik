package dev.aura;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;

/** Только реально подключённые боевые HUD-эффекты для 1.21.4. */
public class CombatScreen extends Screen {
    public CombatScreen() { super(Text.literal("Бой и обзор")); }

    @Override
    protected void init() {
        Config c = AuraClient.config;
        addToggle("Красные края", () -> c.hurtEdge, value -> c.hurtEdge = value, 36);
        addToggle("Вспышка подбора", () -> c.pickupFlash, value -> c.pickupFlash = value, 60);
        addDrawableChild(ButtonWidget.builder(Text.literal("Готово"), b -> close())
                .dimensions(width / 2 - 75, 88, 150, 20).build());
    }

    private void addToggle(String name, java.util.function.BooleanSupplier getter,
                           java.util.function.Consumer<Boolean> setter, int y) {
        addDrawableChild(ButtonWidget.builder(label(name, getter.getAsBoolean()), button -> {
            boolean value = !getter.getAsBoolean();
            setter.accept(value);
            AuraClient.config.save();
            button.setMessage(label(name, value));
        }).dimensions(width / 2 - 100, y, 200, 20).build());
    }

    private static Text label(String name, boolean value) {
        return Text.literal(name + ": " + (value ? "вкл" : "выкл"));
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        super.render(context, mouseX, mouseY, delta);
        context.drawCenteredTextWithShadow(textRenderer, "Бой и обзор", width / 2, 14, 0xFFB48CFF);
    }

    @Override public boolean shouldPause() { return false; }
}
