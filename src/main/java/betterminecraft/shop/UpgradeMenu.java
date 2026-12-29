package betterminecraft.shop;

import static betterminecraft.shop.Screens.button;
import static betterminecraft.shop.Screens.gray;

import betterminecraft.Compat;
import betterminecraft.economy.Economy;
import betterminecraft.economy.Money;
import betterminecraft.economy.ToolPrices;
import betterminecraft.tools.Enchants;
import betterminecraft.tools.SuperTool;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** The /upgrade window: buys enchantments for one item, level by level. */
final class UpgradeMenu extends ButtonMenu {
    private static final int TOOL = 4;
    private static final int FIRST = 9;
    private static final int SHOP = 45;
    private static final int STATUS = 49;
    private static final int REPAIR = 53;

    /** The very stack in the player's inventory, not a copy. */
    private final ItemStack item;
    private final List<Enchants.Kind> kinds;

    UpgradeMenu(int id, Inventory inventory, ServerPlayer player, MinecraftServer server, Economy economy, ItemStack item) {
        super(id, inventory, player, server, economy, gray("Click a book to buy the next level"));
        this.item = item;
        this.kinds = Enchants.possible(player, item);
        redraw();
    }

    private boolean stillThere() {
        Inventory inventory = Compat.inventory(player);
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            if (inventory.getItem(i) == item && !item.isEmpty()) {
                return true;
            }
        }
        return false;
    }

    @Override
    protected void handle(int slot, boolean left, boolean shift) {
        if (slot == SHOP) {
            open(() -> Screens.openShop(player, server, (String) null));
        } else if (!stillThere()) {
            fail("The item is gone");
        } else if (slot == REPAIR && SuperTool.of(item) != null) {
            Component problem = repair(economy, player, item);
            if (problem == null) {
                succeed(Compat.text("Repaired", ChatFormatting.GREEN));
            } else {
                fail(problem.getString());
            }
        } else if (slot >= FIRST && slot < FIRST + kinds.size() && slot < SHOP) {
            buy(kinds.get(slot - FIRST));
        }
    }

    private int level(Enchants.Kind kind) {
        return Enchants.get(item).getOrDefault(kind.id, 0);
    }

    private void buy(Enchants.Kind kind) {
        int next = level(kind) + 1;
        long price = ToolPrices.step(kind.id, next);
        if (next > max(kind)) {
            fail("This is already the highest level");
        } else if (isBlocked(kind)) {
            fail("Does not work together with the other enchantments");
        } else if (!economy.pay(player.getUUID(), price, "Enchantment: " + kind.name(next).getString(), "enchanted_book")) {
            fail("You need " + Money.format(price) + " for this");
        } else {
            Enchants.set(player, item, kind.id, next);
            succeed(Compat.join(Compat.text("Bought ", ChatFormatting.GREEN), kind.name(next),
                Compat.text(" for " + Money.format(price), ChatFormatting.GREEN)));
        }
    }

    private static int max(Enchants.Kind kind) {
        return ToolPrices.maxLevel(kind.id, kind.vanillaMax());
    }

    private boolean isBlocked(Enchants.Kind kind) {
        // Super tools can only be repaired with money
        return kind.id.equals("mending") && SuperTool.of(item) != null || Enchants.blocked(player, item, kind);
    }

    /** Shared with /repair. Null if it worked, otherwise the reason why not. */
    static Component repair(Economy economy, ServerPlayer player, ItemStack stack) {
        SuperTool tool = SuperTool.of(stack);
        if (tool == null) {
            return Compat.text("Only super tools from the shop can be repaired with money");
        }
        if (!stack.isDamaged()) {
            return Compat.text("This tool is not damaged");
        }
        long cost = tool.repairCost(stack);
        if (!economy.pay(player.getUUID(), cost, "Repaired a super tool", "anvil")) {
            return Compat.text("You need " + Money.format(cost) + " to repair this");
        }
        stack.setDamageValue(0);
        return null;
    }

    @Override
    protected void draw() {
        slots.setItem(TOOL, item.copy());
        for (int i = 0; i < kinds.size() && FIRST + i < SHOP; i++) {
            slots.setItem(FIRST + i, offer(kinds.get(i)));
        }
        slots.setItem(SHOP, button(Items.OAK_DOOR, Compat.text("Open the shop", ChatFormatting.AQUA)));
        slots.setItem(STATUS, button(Items.GOLD_INGOT, balance(), status));
        SuperTool tool = SuperTool.of(item);
        if (tool != null) {
            slots.setItem(REPAIR, button(Items.ANVIL, Compat.text("Repair", ChatFormatting.AQUA),
                item.isDamaged() ? Compat.text("Price: " + Money.format(tool.repairCost(item)), ChatFormatting.GOLD) : gray("Not damaged"),
                gray("Same as /repair")));
        }
    }

    private ItemStack offer(Enchants.Kind kind) {
        int level = level(kind);
        Component now = level == 0 ? gray("Not on this item yet") : Compat.join(gray("Now: "), kind.name(level));
        if (level >= max(kind)) {
            return button(Items.ENCHANTED_BOOK, kind.name(level), Compat.text("Highest level reached", ChatFormatting.GREEN));
        }
        if (isBlocked(kind)) {
            return button(Items.BOOK, kind.name(level + 1), Compat.text("Not possible with this item", ChatFormatting.RED));
        }
        return button(level == 0 ? Items.BOOK : Items.ENCHANTED_BOOK, kind.name(level + 1), now,
            Compat.text("Price: " + Money.format(ToolPrices.step(kind.id, level + 1)), ChatFormatting.GOLD),
            gray("Highest level: " + max(kind)));
    }
}
