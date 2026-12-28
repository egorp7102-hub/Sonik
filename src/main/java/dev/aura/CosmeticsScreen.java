package dev.aura;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;

import java.util.function.IntConsumer;
import java.util.function.IntSupplier;

/** Выбор косметики с превью скина. Открывается кнопкой «Косметика» на главном экране. */
public class CosmeticsScreen extends Screen {
    private final Screen parent;
    private int rowX;
    private int rowW;

    public CosmeticsScreen(Screen parent) {
        super(Text.literal("Косметика"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        Config c = AuraClient.config;
        rowW = Math.min(200, width / 2 - 30);
        rowX = width - rowW - 24;
        int y = Math.max(28, height / 2 - 100);
        cycle("Шапка", AuraScreen.HATS, () -> c.hat, v -> c.hat = v, y);
        cycle("Крылья", AuraScreen.WINGS, () -> c.wings, v -> c.wings = v, y + 24);
        cycle("Нимб, аура, след", AuraScreen.PARTICLES, () -> c.cosmetic, v -> c.cosmetic = v, y + 48);
        cycle("Плащ", AuraScreen.CAPES, () -> c.cape, v -> c.cape = v, y + 72);
        cycle("За спиной", AuraScreen.BACKS, () -> c.back, v -> c.back = v, y + 96);
        cycle("Хвост", AuraScreen.TAILS, () -> c.tail, v -> c.tail = v, y + 120);
        cycle("Питомец", Pets.NAMES, () -> c.petType, v -> c.petType = v, y + 144);
        cycle("Облако со снегом", new String[]{"выкл", "вкл"}, () -> c.snowCloud ? 1 : 0, v -> c.snowCloud = v == 1, y + 168);
        addDrawableChild(ButtonWidget.builder(Text.literal("Редактор скина"), button -> client.setScreen(new SkinStudioScreen(this)))
                .dimensions(rowX, y + 196, rowW, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("Редактор текстур"), button -> client.setScreen(new TextureStudioScreen(this)))
                .dimensions(rowX, y + 220, rowW, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("Готово"), button -> close())
                .dimensions(rowX, y + 244, rowW, 20).build());
    }

    private void cycle(String label, String[] names, IntSupplier get, IntConsumer set, int y) {
        addDrawableChild(ButtonWidget.builder(label(label, names, get.getAsInt()), button -> {
            set.accept((Math.floorMod(get.getAsInt(), names.length) + 1) % names.length);
            AuraClient.config.save();
            button.setMessage(label(label, names, get.getAsInt()));
        }).dimensions(rowX, y, rowW, 20).build());
    }

    private static Text label(String label, String[] names, int value) {
        return Text.literal(label + ": " + names[Math.floorMod(value, names.length)]);
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        super.render(context, mouseX, mouseY, delta);
        int unit = Math.max(2, Math.min(6, (height - 90) / 36));
        int cx = (rowX - 20) / 2 + 10;
        int top = height / 2 - 16 * unit;
        Skin3D.draw(context, cx, top, unit, Skin3D.yawFor(mouseX, cx, width));
        context.drawCenteredTextWithShadow(textRenderer, "Косметика", cx, top + 32 * unit + 12, 0xFFFFFFFF);
    }

    @Override
    public void close() {
        client.setScreen(parent);
    }
}
