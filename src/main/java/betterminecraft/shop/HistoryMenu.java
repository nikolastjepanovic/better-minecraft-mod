package betterminecraft.shop;

import static betterminecraft.shop.Screens.button;
import static betterminecraft.shop.Screens.gray;

import betterminecraft.Compat;
import betterminecraft.economy.Economy;
import betterminecraft.economy.History;
import betterminecraft.economy.Money;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** The /history window: everything that changed the money of the player, newest first. */
final class HistoryMenu extends ButtonMenu {
    private static final int PAGE_SIZE = 45;
    private static final int BACK = 45;
    private static final int FILTER = 47;
    private static final int PREVIOUS = 48;
    private static final int STATUS = 49;
    private static final int NEXT = 50;
    private static final long DAY = 24 * 60 * 60_000L;
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("d MMM, HH:mm", Locale.ENGLISH);

    private enum Filter {
        ALL("Everything"), EARNED("Only what you got"), SPENT("Only what you spent");

        final String title;

        Filter(String title) {
            this.title = title;
        }

        boolean shows(History.Entry entry) {
            return this == ALL || entry.cents < 0 == (this == SPENT);
        }
    }

    private Filter filter = Filter.ALL;
    private int page;

    HistoryMenu(int id, Inventory inventory, ServerPlayer player, MinecraftServer server, Economy economy) {
        super(id, inventory, player, server, economy, gray(""));
        redraw();
    }

    @Override
    protected void handle(int slot, boolean left, boolean shift) {
        if (slot == BACK) {
            open(() -> Screens.openShop(player, server, (String) null));
        } else if (slot == FILTER) {
            filter = Filter.values()[(filter.ordinal() + 1) % Filter.values().length];
            page = 0;
        } else if (slot == PREVIOUS && page > 0) {
            page--;
        } else if (slot == NEXT && page + 1 < pages(entries().size())) {
            page++;
        }
    }

    private List<History.Entry> entries() {
        List<History.Entry> shown = new ArrayList<>(economy.history().of(player.getUUID()));
        shown.removeIf(entry -> !filter.shows(entry));
        return shown;
    }

    private static int pages(int entries) {
        return Math.max(1, (entries + PAGE_SIZE - 1) / PAGE_SIZE);
    }

    @Override
    protected void draw() {
        List<History.Entry> shown = entries();
        for (int i = 0; i < PAGE_SIZE && page * PAGE_SIZE + i < shown.size(); i++) {
            slots.setItem(i, icon(shown.get(page * PAGE_SIZE + i)));
        }
        long earned = 0;
        long spent = 0;
        for (History.Entry entry : economy.history().of(player.getUUID())) {
            if (System.currentTimeMillis() - entry.time < DAY) {
                earned += Math.max(0, entry.cents);
                spent += Math.max(0, -entry.cents);
            }
        }
        Component where = gray("Page " + (page + 1) + " of " + pages(shown.size()));
        slots.setItem(BACK, button(Items.OAK_DOOR, Compat.text("Back to the shop", ChatFormatting.AQUA)));
        slots.setItem(FILTER, button(Items.HOPPER, Compat.text(filter.title, ChatFormatting.AQUA), gray("Click to change what is shown")));
        if (page > 0) {
            slots.setItem(PREVIOUS, button(Items.ARROW, Compat.text("Newer", ChatFormatting.AQUA), where));
        }
        slots.setItem(STATUS, button(Items.GOLD_INGOT, balance(), gray("In the last 24 hours:"),
            Compat.text("+" + Money.format(earned), ChatFormatting.GREEN), Compat.text("-" + Money.format(spent), ChatFormatting.RED),
            shown.isEmpty() ? gray("Nothing happened yet") : where));
        if (page + 1 < pages(shown.size())) {
            slots.setItem(NEXT, button(Items.ARROW, Compat.text("Older", ChatFormatting.AQUA), where));
        }
    }

    private static ItemStack icon(History.Entry entry) {
        Item item = Goods.item(entry.icon);
        ItemStack icon = button(item == null ? Items.PAPER : item,
            Compat.text((entry.cents > 0 ? "+" : "") + Money.format(entry.cents), entry.cents > 0 ? ChatFormatting.GREEN : ChatFormatting.RED),
            Compat.text(entry.text(), ChatFormatting.WHITE), gray("Balance afterwards: " + Money.format(entry.balance)),
            gray(TIME.format(Instant.ofEpochMilli(entry.time).atZone(ZoneId.systemDefault()))));
        icon.setCount(Math.max(1, Math.min(64, entry.count)));
        return icon;
    }
}
