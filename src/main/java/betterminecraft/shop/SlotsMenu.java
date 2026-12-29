package betterminecraft.shop;

import static betterminecraft.shop.Screens.button;
import static betterminecraft.shop.Screens.gray;

import betterminecraft.Compat;
import betterminecraft.economy.Economy;
import betterminecraft.economy.Money;
import betterminecraft.inventory.ExtraSlots;
import net.minecraft.ChatFormatting;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Items;

/** Sells more inventory slots. */
final class SlotsMenu extends ButtonMenu {
    private static final int[] PLACES = {19, 20, 21, 23, 24, 25};
    private static final int BACK = 45;
    private static final int STATUS = 49;

    private final ExtraSlots extra;

    SlotsMenu(int id, Inventory inventory, ServerPlayer player, MinecraftServer server, Economy economy) {
        super(id, inventory, player, server, economy, gray("Every column adds " + ExtraSlots.ROWS + " slots"));
        extra = ExtraSlots.of(player);
        redraw();
    }

    @Override
    protected void handle(int slot, boolean left, boolean shift) {
        if (slot == BACK) {
            open(() -> Screens.openShop(player, server, ShopMenu.Group.TOOLS));
        } else if (extra.columns() < ExtraSlots.COLUMNS && slot == PLACES[extra.columns()]) {
            long price = extra.price();
            if (economy.pay(player.getUUID(), price, "Extra Inventory, column " + (extra.columns() + 1), "chest")) {
                extra.buy();
                succeed(Compat.text("You now have " + extra.size() + " extra slots", ChatFormatting.GREEN));
            } else {
                fail("You need " + Money.format(price) + " for this");
            }
        }
    }

    @Override
    protected void draw() {
        for (int i = 0; i < ExtraSlots.COLUMNS; i++) {
            String title = "Column " + (i + 1) + ": " + ExtraSlots.ROWS + " more slots";
            slots.setItem(PLACES[i], i < extra.columns()
                ? button(Items.CHEST, Compat.text(title, ChatFormatting.GREEN), gray("Bought"))
                : i == extra.columns()
                ? button(Items.BUNDLE, Compat.text(title, ChatFormatting.AQUA), Compat.text("Price: " + Money.format(ExtraSlots.price(i)), ChatFormatting.GOLD),
                    gray("Shown to the right of your inventory"), gray("Yours for good, even after a death"))
                : button(Items.BARRIER, Compat.text(title, ChatFormatting.GRAY), Compat.text("Price: " + Money.format(ExtraSlots.price(i)), ChatFormatting.GOLD),
                    gray("Buy the columns before it first")));
        }
        slots.setItem(BACK, button(Items.OAK_DOOR, Compat.text("Back to the shop", ChatFormatting.AQUA)));
        slots.setItem(STATUS, button(Items.GOLD_INGOT, balance(), status));
    }
}
