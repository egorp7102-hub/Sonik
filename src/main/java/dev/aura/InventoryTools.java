package dev.aura;

import net.minecraft.client.MinecraftClient;
import net.minecraft.item.ItemStack;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.registry.Registries;
import net.minecraft.screen.PlayerScreenHandler;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.screen.slot.SlotActionType;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Deque;
import java.util.List;

/**
 * Built-in inventory profiles helper.
 * Uses vanilla slot-click actions so changes are sent through the normal
 * inventory protocol instead of editing the local inventory array directly.
 */
public final class InventoryTools {
    private static final Deque<Swap> PENDING = new ArrayDeque<>();
    private static int activeSyncId = -1;
    private static boolean sorting;
    private static long lastAutoRefillTick = Long.MIN_VALUE;

    private InventoryTools() {}

    private static final class Swap {
        final int first;
        final int second;

        Swap(int first, int second) {
            this.first = first;
            this.second = second;
        }
    }

    /** Sorts the 27 main-inventory and 9 hotbar slots; armor/offhand are untouched. */
    public static void sort(MinecraftClient client) {
        if (client == null || client.player == null || client.interactionManager == null) return;
        if (sorting) {
            Notifications.show(client, "Сортировка уже выполняется");
            return;
        }

        ScreenHandler handler = client.player.currentScreenHandler;
        if (!(handler instanceof PlayerScreenHandler) || handler.slots.size() < 46) {
            Notifications.show(client, "Сначала закройте окно сундука");
            return;
        }
        if (!handler.getCursorStack().isEmpty()) {
            Notifications.show(client, "Сначала уберите предмет с курсора");
            return;
        }

        // PlayerScreenHandler: 9..35 = main inventory, 36..44 = hotbar; offhand is left untouched.
        int[] slotIds = new int[36];
        List<String> current = new ArrayList<>(36);
        int index = 0;
        for (int slot = 9; slot <= 44; slot++) {
            slotIds[index++] = slot;
            current.add(sortKey(handler.slots.get(slot).getStack()));
        }

        List<String> desired = new ArrayList<>(current);
        desired.sort(Comparator.naturalOrder());
        PENDING.clear();

        // Build a stable swap plan. Equal item keys stay in their current order,
        // so stacks of the same item are never needlessly merged by click actions.
        for (int target = 0; target < desired.size(); target++) {
            String wanted = desired.get(target);
            if (current.get(target).equals(wanted)) continue;

            int found = -1;
            for (int candidate = target + 1; candidate < current.size(); candidate++) {
                if (current.get(candidate).equals(wanted)) {
                    found = candidate;
                    break;
                }
            }
            if (found < 0) continue;

            PENDING.addLast(new Swap(slotIds[target], slotIds[found]));
            Collections.swap(current, target, found);
        }

        if (PENDING.isEmpty()) {
            Notifications.show(client, "Инвентарь уже отсортирован");
            return;
        }

        activeSyncId = handler.syncId;
        sorting = true;
        Notifications.show(client, "Сортировка инвентаря запущена");
    }

    /** Processes one slot swap per client tick to avoid sending a burst of clicks. */
    public static void tick(MinecraftClient client) {
        tickAutoRefill(client);
        if (!sorting) return;
        if (client == null || client.player == null || client.interactionManager == null) {
            cancel();
            return;
        }

        ScreenHandler handler = client.player.currentScreenHandler;
        if (!(handler instanceof PlayerScreenHandler) || handler.syncId != activeSyncId
                || !handler.getCursorStack().isEmpty()) {
            cancel();
            Notifications.show(client, "Сортировка остановлена: окно инвентаря изменилось");
            return;
        }

        Swap swap = PENDING.pollFirst();
        if (swap == null) {
            sorting = false;
            activeSyncId = -1;
            Notifications.show(client, "Инвентарь отсортирован");
            return;
        }

        client.interactionManager.clickSlot(handler.syncId, swap.first, 0, SlotActionType.PICKUP, client.player);
        client.interactionManager.clickSlot(handler.syncId, swap.second, 0, SlotActionType.PICKUP, client.player);
        client.interactionManager.clickSlot(handler.syncId, swap.first, 0, SlotActionType.PICKUP, client.player);

        if (PENDING.isEmpty()) {
            sorting = false;
            activeSyncId = -1;
            Notifications.show(client, "Инвентарь отсортирован");
        }
    }

    /**
     * Refills a low selected hotbar stack from the main inventory.
     * Uses normal slot clicks and only runs while no screen is open.
     */
    private static void tickAutoRefill(MinecraftClient client) {
        if (AuraClient.config == null || !AuraClient.config.inventoryAutoRefill
                || sorting || client == null || client.player == null
                || client.world == null || client.interactionManager == null
                || client.currentScreen != null || client.player.isUsingItem()) return;
        long now = client.world.getTime();
        if (now - lastAutoRefillTick < 12) return;

        ScreenHandler handler = client.player.currentScreenHandler;
        if (!(handler instanceof PlayerScreenHandler) || handler.slots.size() < 46
                || !handler.getCursorStack().isEmpty()) return;

        int hotbarSlot = 36 + client.player.getInventory().getSelectedSlot();
        ItemStack selected = handler.slots.get(hotbarSlot).getStack();
        if (selected.isEmpty() || selected.getCount() > 4
                || selected.getCount() >= selected.getMaxCount()) return;

        int sourceSlot = -1;
        int sourceCount = 0;
        for (int slot = 9; slot <= 35; slot++) {
            ItemStack candidate = handler.slots.get(slot).getStack();
            if (!candidate.isEmpty() && ItemStack.areItemsAndComponentsEqual(candidate, selected)
                    && candidate.getCount() > sourceCount) {
                sourceSlot = slot;
                sourceCount = candidate.getCount();
            }
        }
        if (sourceSlot < 0) return;

        lastAutoRefillTick = now;
        client.interactionManager.clickSlot(handler.syncId, sourceSlot, 0, SlotActionType.PICKUP, client.player);
        client.interactionManager.clickSlot(handler.syncId, hotbarSlot, 0, SlotActionType.PICKUP, client.player);
        client.interactionManager.clickSlot(handler.syncId, sourceSlot, 0, SlotActionType.PICKUP, client.player);
        Notifications.show(client, "Хотбар пополнен");
    }

    private static void cancel() {
        PENDING.clear();
        sorting = false;
        activeSyncId = -1;
    }

    private static String sortKey(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return "99:";
        String id = Registries.ITEM.getId(stack.getItem()).getPath();
        int group;
        if (id.endsWith("_sword") || id.endsWith("_axe") || id.endsWith("_pickaxe")
                || id.endsWith("_shovel") || id.endsWith("_hoe") || id.equals("trident")
                || id.equals("bow") || id.equals("crossbow")) {
            group = 0;
        } else if (id.endsWith("_helmet") || id.endsWith("_chestplate")
                || id.endsWith("_leggings") || id.endsWith("_boots")
                || id.equals("elytra") || id.equals("shield")) {
            group = 1;
        } else if (stack.get(DataComponentTypes.FOOD) != null || id.contains("potion")
                || id.contains("golden_apple") || id.equals("enchanted_golden_apple")) {
            group = 2;
        } else if (id.contains("planks") || id.contains("stone") || id.contains("dirt")
                || id.contains("deepslate") || id.contains("glass") || id.contains("wool")
                || id.contains("concrete") || id.contains("terracotta")) {
            group = 3;
        } else if (id.contains("ingot") || id.contains("nugget") || id.contains("ore")
                || id.contains("gem") || id.contains("dust") || id.contains("raw_")) {
            group = 4;
        } else {
            group = 5;
        }
        return String.format(java.util.Locale.ROOT, "%02d:%s", group, id);
    }
}
