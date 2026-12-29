package betterminecraft.shop;

import static betterminecraft.shop.Screens.button;
import static betterminecraft.shop.Screens.gray;

import betterminecraft.BetterMinecraftMod;
import betterminecraft.Compat;
import betterminecraft.economy.Economy;
import betterminecraft.economy.Money;
import betterminecraft.travel.Homes;
import betterminecraft.travel.Travel;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Items;

/** The /homes window: go home, buy more homes, and go back to the last death. */
final class HomesMenu extends ButtonMenu {
    private static final int FIRST = 18;
    private static final int DEATH = 40;
    private static final int BACK = 45;
    private static final int STATUS = 49;
    private static final String[] BEDS = {"red", "blue", "lime", "yellow", "purple", "orange", "cyan", "pink", "white"};

    private final Homes homes;

    HomesMenu(int id, Inventory inventory, ServerPlayer player, MinecraftServer server, Economy economy, Homes homes) {
        super(id, inventory, player, server, economy, gray("Click a home to go there"));
        this.homes = homes;
        redraw();
    }

    private List<String> names() {
        return new ArrayList<>(homes.of(player.getUUID()).keySet());
    }

    @Override
    protected void handle(int slot, boolean left, boolean shift) {
        int index = slot - FIRST;
        List<String> names = names();
        if (slot == BACK) {
            open(() -> Screens.openShop(player, server, (String) null));
        } else if (slot == DEATH) {
            leave(BetterMinecraftMod.TRAVEL.back(player, economy, homes));
        } else if (index >= 0 && index < names.size()) {
            String name = names.get(index);
            if (left) {
                leave(BetterMinecraftMod.TRAVEL.home(player, economy, homes, name));
            } else if (shift) {
                homes.remove(player.getUUID(), name);
                succeed(Compat.text("Removed " + name + ". You can use its place for another home", ChatFormatting.GREEN));
            } else {
                homes.set(player.getUUID(), name, Travel.place(player));
                succeed(Compat.text(name + " is here now", ChatFormatting.GREEN));
            }
        } else if (index == names.size() && index < Homes.MOST) {
            String name = homes.freeName(player.getUUID());
            String problem = add(economy, homes, player, name, true);
            if (problem == null) {
                succeed(Compat.text(name + " is here now", ChatFormatting.GREEN));
            } else {
                fail(problem);
            }
        }
    }

    /** Null if there is now a home with this name, otherwise what is wrong. */
    static String add(Economy economy, Homes homes, ServerPlayer player, String name, boolean buy) {
        Homes.Place here = Travel.place(player);
        if (homes.set(player.getUUID(), name, here)) {
            return null;
        }
        long price = homes.price(player.getUUID());
        if (price == 0) {
            return "You have all " + Homes.MOST + " homes already. Move or remove one";
        }
        if (!buy) {
            return "Another home costs " + Money.format(price) + ". Buy it in /homes";
        }
        if (!economy.pay(player.getUUID(), price, "Home number " + (homes.bought(player.getUUID()) + 1), "red_bed")) {
            return "You need " + Money.format(price) + " for this";
        }
        homes.buy(player.getUUID());
        homes.set(player.getUUID(), name, here);
        return null;
    }

    private void leave(String problem) {
        if (problem == null) {
            player.closeContainer();
        } else {
            fail(problem);
        }
    }

    @Override
    protected void draw() {
        List<String> names = names();
        for (int i = 0; i < Homes.MOST; i++) {
            if (i < names.size()) {
                String name = names.get(i);
                slots.setItem(FIRST + i, button(Goods.item(BEDS[i] + "_bed"), Compat.text(name, ChatFormatting.GREEN), gray(homes.of(player.getUUID()).get(name).text()),
                    Compat.text("Click to go there for " + Money.format(homes.trip(player.getUUID(), name, Travel.place(player))), ChatFormatting.GOLD),
                    gray("Right-click: move it to where you stand"), gray("Shift+right-click: remove it")));
            } else if (i < homes.bought(player.getUUID())) {
                slots.setItem(FIRST + i, button(Items.OAK_DOOR, Compat.text("Free place for a home", ChatFormatting.AQUA),
                    i == names.size() ? gray("Click to set it where you stand") : gray("Already paid for")));
            } else {
                slots.setItem(FIRST + i, button(i == names.size() ? Goods.item("green_bed") : Items.BARRIER, Compat.text("Home number " + (i + 1), ChatFormatting.AQUA),
                    Compat.text("Price: " + Money.format(Homes.price(i)), ChatFormatting.GOLD),
                    i == names.size() ? gray("Click to buy it and set it where you stand") : gray("Buy the ones before it first")));
            }
        }
        Homes.Place death = homes.death(player.getUUID());
        slots.setItem(DEATH, death == null ? button(Items.SKELETON_SKULL, Compat.text("Back to where you died", ChatFormatting.GRAY), gray("Nothing to go back for"))
            : button(Items.RECOVERY_COMPASS, Compat.text("Back to where you died", ChatFormatting.GREEN), gray(death.text()),
                Compat.text("Price: " + Money.format(homes.back(player.getUUID(), economy.balance(player.getUUID()))), ChatFormatting.GOLD),
                gray("10% of what the shop pays for what you lost,"), gray("and never more than half of your money"), gray("Same as /back")));
        slots.setItem(BACK, button(Items.OAK_DOOR, Compat.text("Back to the shop", ChatFormatting.AQUA)));
        slots.setItem(STATUS, button(Items.GOLD_INGOT, balance(), status));
    }
}
