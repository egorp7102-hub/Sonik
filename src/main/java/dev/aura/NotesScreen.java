package dev.aura;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.text.Text;

/** Заметки: восемь строк, сохраняются при закрытии. */
public class NotesScreen extends Screen {
    private static final int LINES = 8;
    private final TextFieldWidget[] fields = new TextFieldWidget[LINES];

    public NotesScreen() {
        super(Text.literal("Заметки"));
    }

    @Override
    protected void init() {
        String[] saved = AuraClient.config.notes;
        int w = Math.min(320, width - 40);
        int top = Math.max(28, height / 2 - 110);
        for (int i = 0; i < LINES; i++) {
            // при изменении размера окна не теряем набранное
            String old = fields[i] != null ? fields[i].getText()
                    : (saved != null && i < saved.length && saved[i] != null ? saved[i] : "");
            fields[i] = new TextFieldWidget(textRenderer, width / 2 - w / 2, top + i * 22, w, 18, Text.literal("Строка"));
            fields[i].setMaxLength(100);
            fields[i].setText(old);
            addDrawableChild(fields[i]);
        }
        addDrawableChild(ButtonWidget.builder(Text.literal("Готово"), button -> close())
                .dimensions(width / 2 - 60, top + LINES * 22 + 6, 120, 20).build());
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        super.render(context, mouseX, mouseY, delta);
        context.drawCenteredTextWithShadow(textRenderer, "Заметки", width / 2, Math.max(10, height / 2 - 126), 0xFFE6D0FF);
    }

    @Override
    public void removed() {
        String[] out = new String[LINES];
        for (int i = 0; i < LINES; i++) out[i] = fields[i] == null ? "" : fields[i].getText();
        AuraClient.config.notes = out;
        AuraClient.config.save();
    }
}
