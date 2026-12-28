package dev.aura;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.ingame.InventoryScreen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.item.ItemStack;
import net.minecraft.text.Text;

/**
 * Aura inventory dashboard: quick hotbar selection, inventory overview,
 * and a shortcut to the vanilla inventory screen.
 */
public class AuraInventoryScreen extends Screen {
    private final Screen parent;
    private static final int SLOT_SIZE = 22;
    private int gridX;
    private int gridY;

    public AuraInventoryScreen(Screen parent) {
        super(Text.literal("Aura Inventory"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        int center = width / 2;
        gridX = center - (9 * SLOT_SIZE) / 2;
        gridY = Math.max(74, height / 2 - 54);

        addDrawableChild(ButtonWidget.builder(Text.literal("Сортировать"), button -> {
            InventoryTools.sort(client);
        }).dimensions(center - 150, height - 54, 94, 20).build());

        addDrawableChild(ButtonWidget.builder(Text.literal("Открыть инвентарь"), button -> {
            if (client != null && client.player != null) {
                client.setScreen(new InventoryScreen(client.player));
            }
        }).dimensions(center - 50, height - 54, 98, 20).build());

        addDrawableChild(ButtonWidget.builder(Text.literal("Назад"), button -> {
            if (client != null) client.setScreen(parent);
        }).dimensions(center + 54, height - 54, 70, 20).build());

        for (int slot = 0; slot < 9; slot++) {
            final int hotbarSlot = slot;
            addDrawableChild(ButtonWidget.builder(Text.literal(Integer.toString(slot + 1)), button -> {
                if (client != null && client.player != null) {
                    client.player.getInventory().setSelectedSlot(hotbarSlot);
                }
            }).dimensions(gridX + slot * SLOT_SIZE, gridY + 9 * SLOT_SIZE + 8, SLOT_SIZE - 2, 18).build());
        }
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        renderBackground(context, mouseX, mouseY, delta);
        int center = width / 2;
        context.drawCenteredTextWithShadow(textRenderer, "AURA INVENTORY", center, 24, 0xFFC9AEFF);
        context.drawCenteredTextWithShadow(textRenderer,
                "Обзор предметов, сортировка и быстрый выбор слота хотбара", center, 40, 0xFFB9B1D0);

        if (client != null && client.player != null) {
            var inventory = client.player.getInventory();
            int totalStacks = 0;
            int totalItems = 0;
            for (int slot = 0; slot < 36; slot++) {
                ItemStack stack = inventory.getStack(slot);
                if (!stack.isEmpty()) {
                    totalStacks++;
                    totalItems += stack.getCount();
                }
            }
            context.drawCenteredTextWithShadow(textRenderer,
                    "Занято слотов: " + totalStacks + "/36   •   Предметов: " + totalItems,
                    center, 57, 0xFFEDEBFF);

            for (int slot = 0; slot < 36; slot++) {
                int x = gridX + (slot % 9) * SLOT_SIZE;
                int y = gridY + (slot / 9) * SLOT_SIZE;
                boolean selected = slot == inventory.getSelectedSlot();
                context.fill(x, y, x + SLOT_SIZE - 2, y + SLOT_SIZE - 2,
                        selected ? 0xFF7655C9 : 0xAA28243D);
                context.fill(x, y, x + SLOT_SIZE - 2, y + 1, 0xFF65558A);
                context.fill(x, y + SLOT_SIZE - 3, x + SLOT_SIZE - 2, y + SLOT_SIZE - 2, 0xFF65558A);
                context.fill(x, y, x + 1, y + SLOT_SIZE - 2, 0xFF65558A);
                context.fill(x + SLOT_SIZE - 3, y, x + SLOT_SIZE - 2, y + SLOT_SIZE - 2, 0xFF65558A);
                ItemStack stack = inventory.getStack(slot);
                if (!stack.isEmpty()) {
                    context.drawItem(stack, x + 3, y + 3);
                    context.drawStackOverlay(textRenderer, stack, x + 3, y + 3);
                }
            }

            context.drawCenteredTextWithShadow(textRenderer, "Быстрый выбор хотбара",
                    center, gridY + 4 * SLOT_SIZE + 12, 0xFFC9AEFF);
            context.drawCenteredTextWithShadow(textRenderer,
                    "Нажми кнопку 1–9, чтобы выбрать соответствующий слот",
                    center, gridY + 4 * SLOT_SIZE + 25, 0xFFB9B1D0);
        } else {
            context.drawCenteredTextWithShadow(textRenderer, "Инвентарь доступен только в игровом мире",
                    center, height / 2, 0xFFFFC4A8);
        }
        super.render(context, mouseX, mouseY, delta);
    }

    @Override
    public boolean shouldPause() {
        return false;
    }
}
