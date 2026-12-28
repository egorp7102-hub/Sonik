package dev.aura;

import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/** Inventory Profiles-style local sorting and optional hotbar refill for 26.3. */
public final class InventoryTools {
    private static boolean sorting;
    private static long lastRefillTick = Long.MIN_VALUE;
    private InventoryTools() {}

    public static void sort(Minecraft client) {
        if (client == null || client.player == null || client.gameMode == null) return;
        Player player = client.player;
        AbstractContainerMenu menu = player.inventoryMenu;
        if (player.containerMenu != menu || !menu.getCarried().isEmpty() || sorting) return;

        List<String> current = new ArrayList<>(36);
        int[] slotIds = new int[36];
        int index = 0;
        Inventory inventory = player.getInventory();
        for (int inventorySlot = 9; inventorySlot < 36; inventorySlot++) {
            current.add(key(inventory.getItem(inventorySlot)));
            slotIds[index++] = inventorySlot;
        }
        for (int inventorySlot = 0; inventorySlot < 9; inventorySlot++) {
            current.add(key(inventory.getItem(inventorySlot)));
            slotIds[index++] = 36 + inventorySlot;
        }

        List<String> desired = new ArrayList<>(current);
        desired.sort(Comparator.naturalOrder());
        List<int[]> swaps = new ArrayList<>();
        for (int target = 0; target < current.size(); target++) {
            if (current.get(target).equals(desired.get(target))) continue;
            int found = -1;
            for (int candidate = target + 1; candidate < current.size(); candidate++) {
                if (current.get(candidate).equals(desired.get(target))) {
                    found = candidate;
                    break;
                }
            }
            if (found >= 0) {
                swaps.add(new int[]{slotIds[target], slotIds[found]});
                Collections.swap(current, target, found);
            }
        }
        if (swaps.isEmpty()) return;

        sorting = true;
        for (int[] swap : swaps) {
            int firstSlotId = menuSlot(swap[0]);
            int secondSlotId = menuSlot(swap[1]);
            click(client, menu, player, firstSlotId);
            click(client, menu, player, secondSlotId);
            click(client, menu, player, firstSlotId);
        }
        sorting = false;
    }

    public static void tick(Minecraft client) {
        if (client == null || client.player == null || client.gameMode == null
                || !AuraClient.config.inventoryProfiles || client.gui.screen() != null
                || client.player.isUsingItem() || client.level == null) return;
        long now = client.level.getGameTime();
        if (now - lastRefillTick < 12) return;

        Player player = client.player;
        AbstractContainerMenu menu = player.inventoryMenu;
        if (player.containerMenu != menu || !menu.getCarried().isEmpty()) return;
        Inventory inventory = player.getInventory();
        int selected = inventory.getSelectedSlot();
        ItemStack target = inventory.getItem(selected);
        if (target.isEmpty() || target.getCount() > 4 || target.getCount() >= target.getMaxStackSize()) return;

        int source = -1;
        int sourceCount = 0;
        for (int slot = 9; slot < 36; slot++) {
            ItemStack candidate = inventory.getItem(slot);
            if (!candidate.isEmpty() && ItemStack.isSameItemSameComponents(candidate, target)
                    && candidate.getCount() > sourceCount) {
                source = slot;
                sourceCount = candidate.getCount();
            }
        }
        if (source < 0) return;
        lastRefillTick = now;
        int sourceMenuSlot = menuSlot(source);
        int targetMenuSlot = menuSlot(36 + selected);
        click(client, menu, player, sourceMenuSlot);
        click(client, menu, player, targetMenuSlot);
        click(client, menu, player, sourceMenuSlot);
    }

    private static void click(Minecraft client, AbstractContainerMenu menu, Player player, int slotId) {
        client.gameMode.handleContainerInput(menu.containerId, slotId, 0, ContainerInput.PICKUP, player);
    }

    private static int menuSlot(int inventorySlot) {
        return inventorySlot < 9 ? 36 + inventorySlot : inventorySlot;
    }

    private static String key(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return "99:";
        String id = BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
        return id;
    }
}
