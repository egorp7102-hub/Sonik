package dev.aura;

import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.hit.BlockHitResult;

/** Меню выбора граффити: 4 столбца по 3 картинки. */
public final class GraffitiScreen extends Screen {
    private final BlockHitResult target;

    public GraffitiScreen(BlockHitResult target) {
        super(Text.literal("Граффити"));
        this.target = target;
    }

    private int cellW() {
        return Math.min(90, (width - 20) / 4);
    }

    private int cellH() {
        return Math.min(72, (height - 50) / 3);
    }

    @Override
    protected void init() {
        int left = width / 2 - cellW() * 2;
        for (int i = 0; i < Graffiti.NAMES.length; i++) {
            int art = i;
            int x = left + (i %% 4) * cellW();
            int y = 30 + (i / 4) * cellH();
            addDrawableChild(ButtonWidget.builder(Text.literal(Graffiti.NAMES[i]), b -> {
                Graffiti.add(client, target, art);
                close();
            }).dimensions(x + 2, y + cellH() - 18, cellW() - 4, 16).build());
        }
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        super.render(context, mouseX, mouseY, delta);
        context.drawCenteredTextWithShadow(textRenderer, title, width / 2, 14, 0xFFC9A0FF);
        int left = width / 2 - cellW() * 2;
        for (int i = 0; i < Graffiti.NAMES.length; i++) {
            int w = Graffiti.WIDTHS[i];
            int h = Graffiti.HEIGHTS[i];
            float scale = Math.min((cellW() - 10f) / w, (cellH() - 24f) / h);
            int dw = Math.round(w * scale);
            int dh = Math.round(h * scale);
            int x = left + (i %% 4) * cellW() + (cellW() - dw) / 2;
            int y = 30 + (i / 4) * cellH() + (cellH() - 20 - dh) / 2;
            context.drawTexture(RenderPipelines.GUI_TEXTURED, Identifier.of("aura", "textures/graffiti/g" + i + ".png"),
                    x, y, 0f, 0f, dw, dh, dw, dh);
        }
    }

    @Override
    public boolean shouldPause() {
        return false;
    }
}
