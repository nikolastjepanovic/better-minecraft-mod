package betterminecraft.shop;

import static betterminecraft.shop.Screens.button;
import static betterminecraft.shop.Screens.gray;

import betterminecraft.Compat;
import betterminecraft.economy.Economy;
import betterminecraft.economy.Money;
import betterminecraft.tools.SuperTool;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.ChatFormatting;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** The super tools page of the shop. */
final class ToolsMenu extends ButtonMenu {
    private static final int BACK = 45;
    private static final int STATUS = 49;

    private final Map<Integer, SuperTool> offers = new LinkedHashMap<>();

    ToolsMenu(int id, Inventory inventory, ServerPlayer player, MinecraftServer server, Economy economy) {
        super(id, inventory, player, server, economy, gray("Click a tool to buy it"));
        offers.put(13, new SuperTool(SuperTool.Kind.AXE, 1));
        int[] columns = {2, 3, 5, 6};
        for (int size = SuperTool.MIN_SIZE; size <= SuperTool.MAX_SIZE; size++) {
            offers.put(18 + columns[size - 2], new SuperTool(SuperTool.Kind.PICKAXE, size));
            offers.put(27 + columns[size - 2], new SuperTool(SuperTool.Kind.SHOVEL, size));
        }
        redraw();
    }

    @Override
    protected void handle(int slot, boolean left, boolean shift) {
        if (slot == BACK) {
            open(() -> Screens.openShop(player, server, ShopMenu.Group.TOOLS));
        } else if (offers.containsKey(slot)) {
            buy(offers.get(slot));
        }
    }

    /** Everything on this page, for the search of the shop. */
    List<Catalog.Find> finds() {
        List<Catalog.Find> finds = new ArrayList<>();
        offers.forEach((slot, tool) -> finds.add(new Catalog.Find(slots.getItem(slot).getHoverName().getString(), "Super Tools", slots.getItem(slot), false, (left, shift) -> {
            buy(tool);
            return status;
        })));
        return finds;
    }

    private void buy(SuperTool tool) {
        Inventory inventory = Compat.inventory(player);
        int free = inventory.getFreeSlot();
        if (free < 0) {
            fail("Not enough room in your inventory");
        } else if (!economy.pay(player.getUUID(), tool.price(), "Super tool", "netherite_pickaxe")) {
            fail("You need " + Money.format(tool.price()) + " for this");
        } else {
            ItemStack stack = tool.create(player);
            inventory.setItem(free, stack);
            succeed(gray(""));
            open(() -> Screens.openUpgrade(player, server, stack));
        }
    }

    @Override
    protected void draw() {
        offers.forEach((slot, tool) -> {
            ItemStack stack = tool.create(player);
            slots.setItem(slot, Compat.icon(stack, null, java.util.Arrays.asList(
                Compat.text(tool.kind == SuperTool.Kind.AXE ? "Cuts down the whole tree, leaves included"
                    : "Digs " + tool.size + "x" + tool.size + " blocks at once", ChatFormatting.GREEN),
                Compat.text("Price: " + Money.format(tool.price()), ChatFormatting.GOLD),
                gray("Twice the durability of netherite"),
                gray("Full repair: " + Money.format(tool.price() / 10) + " with /repair"),
                gray("Add Fortune, Silk Touch and more after buying"))));
        });
        slots.setItem(BACK, button(Items.OAK_DOOR, Compat.text("Back to the shop", ChatFormatting.AQUA)));
        slots.setItem(STATUS, button(Items.GOLD_INGOT, balance(), status));
    }
}
