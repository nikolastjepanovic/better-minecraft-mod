package betterminecraft.shop;

import static betterminecraft.shop.Screens.button;
import static betterminecraft.shop.Screens.gray;

import betterminecraft.Compat;
import betterminecraft.economy.Economy;
import betterminecraft.power.Device;
import betterminecraft.power.PowerGrid;
import betterminecraft.power.Storage;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Everything in the chests of a Smart Storage on one list. */
final class StorageMenu extends WorkMenu {
    private static final int PAGE = 45;
    private static final int BEFORE = 45;
    private static final int SEARCH = 46;
    private static final int INFO = 48;
    private static final int PUT_ALL = 50;
    private static final int CLEAR = 52;
    private static final int NEXT = 53;

    private final String search;
    private List<Map.Entry<Storage.Kind, Integer>> shown = new ArrayList<>();
    private int page;

    StorageMenu(int id, Inventory inventory, ServerPlayer player, MinecraftServer server, Economy economy, PowerGrid grid, Device device, String search) {
        super(id, inventory, player, server, economy, grid, device, "Click a thing in your inventory to store it");
        this.search = search;
        redraw();
    }

    @Override
    protected void press(int slot, boolean left, boolean shift) {
        if (slot == BEFORE || slot == NEXT) {
            page += slot == NEXT ? 1 : -1;
        } else if (slot == SEARCH) {
            open(() -> Screens.openText(player, server, "Search the storage", search, "Click to search",
                text -> Screens.openStorage(player, server, economy, grid, device, text)));
        } else if (slot == CLEAR && !search.isEmpty()) {
            open(() -> Screens.openStorage(player, server, economy, grid, device, ""));
        } else if (slot == PUT_ALL || slot >= Screens.SIZE || slot >= 0 && slot < PAGE && page * PAGE + slot < shown.size()) {
            if (!device.isActive()) {
                fail(device.enabled ? "It needs electricity and a chest beside it" : "It is switched off");
            } else if (slot == PUT_ALL) {
                putAll();
            } else if (slot >= Screens.SIZE) {
                put(getItems().get(slot), shift);
            } else {
                take(shown.get(page * PAGE + slot), left, shift);
            }
        }
    }

    private void take(Map.Entry<Storage.Kind, Integer> entry, boolean left, boolean shift) {
        ItemStack one = entry.getKey().one;
        Inventory inventory = Compat.inventory(player);
        int room = 0;
        for (int i = 0; i < 36; i++) {
            ItemStack there = inventory.getItem(i);
            room += there.isEmpty() ? one.getMaxStackSize() : ItemStack.isSameItemSameComponents(there, one) ? one.getMaxStackSize() - there.getCount() : 0;
        }
        ItemStack taken = Storage.take(level(), device, entry.getKey(), Math.min(room, shift ? 36 * 64 : left ? one.getMaxStackSize() : 1));
        if (taken.isEmpty()) {
            fail(room == 0 ? "Not enough room in your inventory" : "It is not there any more");
            return;
        }
        succeed(Compat.text("Taken: " + taken.getCount(), ChatFormatting.GREEN));
        while (!taken.isEmpty()) {
            Compat.give(player, taken.split(one.getMaxStackSize()));
        }
    }

    /** @param same with everything equal in the inventory */
    private void put(ItemStack stack, boolean same) {
        if (stack.isEmpty()) {
            return;
        }
        ItemStack like = stack.copy();
        boolean moved = Storage.put(level(), device, stack);
        for (int i = 0; same && i < 36; i++) {
            ItemStack other = Compat.inventory(player).getItem(i);
            if (ItemStack.isSameItemSameComponents(other, like)) {
                moved |= Storage.put(level(), device, other);
            }
        }
        stored(moved);
    }

    /** The hotbar stays as it is. */
    private void putAll() {
        boolean moved = false;
        for (int i = 9; i < 36; i++) {
            ItemStack stack = Compat.inventory(player).getItem(i);
            moved |= !stack.isEmpty() && Storage.put(level(), device, stack);
        }
        stored(moved);
    }

    private void stored(boolean moved) {
        Compat.inventory(player).setChanged();
        if (moved) {
            succeed(Compat.text("Stored", ChatFormatting.GREEN));
        } else {
            fail("Nothing to store, or the chests are full");
        }
    }

    @Override
    protected boolean hasName() {
        return true;
    }

    @Override
    protected void draw() {
        shown = new ArrayList<>(Storage.contents(level(), device).entrySet());
        if (!search.isEmpty()) {
            String wanted = search.toLowerCase(Locale.ROOT);
            shown.removeIf(entry -> !entry.getKey().one.getHoverName().getString().toLowerCase(Locale.ROOT).contains(wanted)
                && !entry.getKey().category().contains(wanted));
        }
        page = Math.max(0, Math.min(page, (shown.size() - 1) / PAGE));
        for (int i = 0; i < PAGE && page * PAGE + i < shown.size(); i++) {
            Map.Entry<Storage.Kind, Integer> entry = shown.get(page * PAGE + i);
            ItemStack stack = entry.getKey().one.copyWithCount(Math.min(entry.getValue(), entry.getKey().one.getMaxStackSize()));
            List<Component> lore = new ArrayList<>(Compat.lore(stack));
            lore.add(Compat.text(String.format(Locale.ROOT, "%,d stored", entry.getValue()), ChatFormatting.GOLD));
            if (i == 0) {
                lore.add(gray("Click: a stack"));
                lore.add(gray("Right-click: one"));
                lore.add(gray("Shift-click: as many as fit"));
            }
            slots.setItem(i, Compat.icon(stack, null, lore));
        }
        if (page > 0) {
            slots.setItem(BEFORE, button(Items.ARROW, Compat.text("Previous page", ChatFormatting.AQUA)));
        }
        if (shown.size() > (page + 1) * PAGE) {
            slots.setItem(NEXT, button(Items.ARROW, Compat.text("Next page", ChatFormatting.AQUA)));
        }
        slots.setItem(SEARCH, button(Items.SPYGLASS, Compat.text("Search", ChatFormatting.AQUA),
            gray(search.isEmpty() ? "Finds things by their name" : "Showing: " + search)));
        if (!search.isEmpty()) {
            slots.setItem(CLEAR, button(Items.BARRIER, Compat.text("Show everything again", ChatFormatting.AQUA)));
        }
        int[] room = Storage.room(level(), device);
        slots.setItem(INFO, info(Compat.text(String.format(Locale.ROOT, "%,d of %,d slots free", room[0], room[1]), ChatFormatting.GREEN),
            device.isActive() ? Compat.text("Working", ChatFormatting.GREEN) : Compat.text("Not working", ChatFormatting.RED)));
        slots.setItem(PUT_ALL, button(Items.HOPPER, Compat.text("Store your inventory", ChatFormatting.AQUA), gray("All but the hotbar")));
        drawCommon();
    }
}
