package betterminecraft.shop;

import static betterminecraft.shop.Screens.button;
import static betterminecraft.shop.Screens.gray;

import betterminecraft.Compat;
import betterminecraft.economy.Economy;
import betterminecraft.economy.Money;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** The potion page of the shop, with one button for each kind of bottle and one for arrows. */
final class PotionMenu extends ButtonMenu {
    private static final int PAGE_SIZE = 45;
    private static final int BACK = 45;
    private static final int[] FORMS = {46, 47, 50, 51};
    private static final int STATUS = 49;
    private static final int PREVIOUS = 52;
    private static final int NEXT = 53;
    /** How many a Shift-click buys. */
    private static final int MANY = 8;
    private static final int INVENTORY_SLOTS = 36;

    private final String query;
    private Potions.Form form = Potions.Form.DRINK;
    private int page;

    PotionMenu(int id, Inventory inventory, ServerPlayer player, MinecraftServer server, Economy economy, String query) {
        super(id, inventory, player, server, economy, gray("Left-click to buy"));
        this.query = query;
        if (query.toLowerCase(java.util.Locale.ROOT).contains("arrow")) {
            form = Potions.Form.ARROWS;
        } else if (query.toLowerCase(java.util.Locale.ROOT).contains("splash")) {
            form = Potions.Form.SPLASH;
        } else if (query.toLowerCase(java.util.Locale.ROOT).contains("lingering")) {
            form = Potions.Form.LINGERING;
        }
        redraw();
    }

    /** Whether somebody who types this looks for a potion, and not for another item. */
    static boolean isFor(MinecraftServer server, String query) {
        return (Goods.search(query).stream().allMatch(Potions::isPotion)) && !Potions.search(server, Potions.Form.DRINK, query).isEmpty();
    }

    private List<Potions.Offer> shown() {
        return Potions.search(server, form, query);
    }

    @Override
    protected void handle(int slot, boolean left, boolean shift) {
        List<Potions.Offer> shown = shown();
        if (slot == BACK) {
            open(() -> Screens.openShop(player, server, ShopMenu.Group.TOOLS));
        } else if (slot == PREVIOUS && page > 0) {
            page--;
        } else if (slot == NEXT && (page + 1) * PAGE_SIZE < shown.size()) {
            page++;
        } else if (slot < PAGE_SIZE && page * PAGE_SIZE + slot < shown.size()) {
            buy(shown.get(page * PAGE_SIZE + slot), shift ? MANY : 1);
        }
        for (int i = 0; i < FORMS.length; i++) {
            if (slot == FORMS[i]) {
                form = Potions.Form.values()[i];
                page = 0;
            }
        }
    }

    private void buy(Potions.Offer offer, int times) {
        int free = 0;
        for (int i = 0; i < INVENTORY_SLOTS; i++) {
            free += Compat.inventory(player).getItem(i).isEmpty() ? 1 : 0;
        }
        int count = offer.stack.getCount() * times;
        int max = offer.stack.getMaxStackSize();
        if (free < (count + max - 1) / max) {
            fail("Not enough room in your inventory");
        } else if (!economy.pay(player.getUUID(), offer.cents * times, count, "Bought # x " + offer.stack.getHoverName().getString(),
                Goods.price(offer.stack.getItem()).item)) {
            fail("You need " + Money.format(offer.cents * times) + " for this");
        } else {
            for (int left = count; left > 0; left -= max) {
                ItemStack stack = offer.stack.copy();
                stack.setCount(Math.min(left, max));
                Compat.give(player, stack);
            }
            succeed(Compat.join(Compat.text("Bought " + count + " x ", ChatFormatting.GREEN), offer.stack.getHoverName(),
                Compat.text(" for " + Money.format(offer.cents * times), ChatFormatting.GREEN)));
        }
    }

    @Override
    protected void draw() {
        List<Potions.Offer> shown = shown();
        for (int i = 0; i < PAGE_SIZE && page * PAGE_SIZE + i < shown.size(); i++) {
            slots.setItem(i, icon(shown.get(page * PAGE_SIZE + i)));
        }
        slots.setItem(BACK, button(Items.OAK_DOOR, Compat.text("Back to the shop", ChatFormatting.AQUA)));
        for (int i = 0; i < FORMS.length; i++) {
            Potions.Form each = Potions.Form.values()[i];
            slots.setItem(FORMS[i], Compat.icon(Potions.offers(server, each).get(0).stack.copyWithCount(1), Compat.text(each.title,
                each == form ? ChatFormatting.GREEN : ChatFormatting.AQUA), List.of(gray(each == form ? "Shown above" : "Click to show"))));
        }
        slots.setItem(STATUS, button(Items.GOLD_INGOT, balance(), status));
        int pages = Math.max(1, (shown.size() + PAGE_SIZE - 1) / PAGE_SIZE);
        Component where = gray("Page " + (page + 1) + " of " + pages);
        if (page > 0) {
            slots.setItem(PREVIOUS, button(Items.ARROW, Compat.text("Previous page", ChatFormatting.AQUA), where));
        }
        if (page + 1 < pages) {
            slots.setItem(NEXT, button(Items.ARROW, Compat.text("Next page", ChatFormatting.AQUA), where));
        }
    }

    private static ItemStack icon(Potions.Offer offer) {
        int count = offer.stack.getCount();
        List<Component> lore = new ArrayList<>();
        lore.add(Compat.text((count > 1 ? count + " for " : "Price: ") + Money.format(offer.cents), ChatFormatting.GOLD));
        lore.add(Compat.text("Left: buy " + count + "   Shift+left: buy " + count * MANY, ChatFormatting.DARK_GRAY));
        return Compat.icon(offer.stack.copy(), null, lore);
    }
}
