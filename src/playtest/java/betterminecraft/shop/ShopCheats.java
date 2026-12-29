package betterminecraft.shop;

import betterminecraft.Compat;
import betterminecraft.economy.Economy;
import betterminecraft.economy.Price;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** Clicks through whole pages of the shop at once, on the server only. */
public final class ShopCheats {
    private ShopCheats() {
    }

    public static boolean canSell(ItemStack stack) {
        return Goods.canSell(stack);
    }

    public static boolean isPlain(ItemStack stack) {
        return Goods.isPlain(stack);
    }

    public static Item item(String name) {
        return Goods.item(name);
    }

    public static ItemStack handbook() {
        return Handbook.create();
    }

    public static List<Item> all() {
        List<Item> all = new ArrayList<>();
        Compat.items().forEach(item -> {
            if (Goods.price(item) != null) {
                all.add(item);
            }
        });
        return all;
    }

    /** The categories of the groups, so that nothing with a price is on no page. */
    public static List<Item> onPages(ServerPlayer player, MinecraftServer server, Economy economy) {
        List<Item> found = new ArrayList<>();
        Map<ShopMenu.Group, int[]> categories = Map.of(ShopMenu.Group.BLOCKS, ShopMenu.Group.BLOCKS.places, ShopMenu.Group.TOOLS,
            Arrays.copyOf(ShopMenu.Group.TOOLS.places, 3), ShopMenu.Group.HOME, new int[] {25});
        for (ShopMenu.Group group : categories.keySet()) {
            for (int category : categories.get(group)) {
                addPages(new ShopMenu(99, Compat.inventory(player), player, server, economy, null, group), category, found);
            }
        }
        return found;
    }

    private static void addPages(ShopMenu menu, int category, List<Item> found) {
        menu.handle(category, true, false);
        for (int page = 0; page < 40; page++) {
            menu.redraw();
            for (int slot = 0; slot < 45; slot++) {
                ItemStack shown = menu.slots.getItem(slot);
                if (!Compat.lore(shown).isEmpty()) {
                    found.add(shown.getItem());
                }
            }
            ItemStack next = menu.slots.getItem(50);
            if (Compat.lore(next).isEmpty()) {
                break;
            }
            menu.handle(50, true, false);
        }
    }

    /** Buys one of these, looks at it, and sells it again. Returns what is wrong. */
    public static List<String> trade(ServerPlayer player, MinecraftServer server, Economy economy, List<Item> items) {
        List<String> wrong = new ArrayList<>();
        Inventory inventory = Compat.inventory(player);
        for (Item item : items) {
            Price price = Goods.price(item);
            ShopMenu menu = new ShopMenu(99, inventory, player, server, economy, price.item.replace('_', ' '), null);
            menu.redraw();
            if (menu.slots.getItem(0).getItem() != item) {
                wrong.add(price.item + " is not the first result of a search for it");
                continue;
            }
            if (Potions.isPotion(item)) {
                continue;
            }
            for (int i = 0; i < 36; i++) {
                inventory.setItem(i, ItemStack.EMPTY);
            }
            long before = economy.balance(player.getUUID());
            menu.clicked(0, 0, ContainerInput.PICKUP, player);
            long paid = before - economy.balance(player.getUUID());
            int count = 0;
            for (int i = 0; i < 36; i++) {
                ItemStack stack = inventory.getItem(i);
                count += stack.getCount();
                if (!stack.isEmpty() && (stack.getItem() != item || !Goods.isPlain(stack))) {
                    wrong.add(price.item + " gives " + stack + " " + Compat.extraData(stack));
                }
            }
            if (!price.buyable) {
                if (count != 0 || paid != 0) {
                    wrong.add(price.item + " is not for sale, but was sold");
                }
                inventory.setItem(0, new ItemStack(item));
            } else if (count != 1 || paid != price.buyCents) {
                wrong.add(price.item + ": got " + count + " for " + paid + " instead of " + price.buyCents);
            }
            before = economy.balance(player.getUUID());
            menu.clicked(0, 1, ContainerInput.PICKUP, player);
            long got = economy.balance(player.getUUID()) - before;
            if (!inventory.getItem(0).isEmpty()) {
                wrong.add(price.item + " cannot be sold again");
            } else if (got >= price.buyCents && price.buyCents > 1 || got != economy.quote(Compat.now(server)).add(price, 1, 1)) {
                wrong.add(price.item + " sells for " + got + " and costs " + price.buyCents);
            }
        }
        for (int i = 0; i < 36; i++) {
            inventory.setItem(i, ItemStack.EMPTY);
        }
        return wrong;
    }

    /** Buys every potion in every form once. */
    public static List<String> potions(ServerPlayer player, MinecraftServer server, Economy economy) {
        List<String> wrong = new ArrayList<>();
        Inventory inventory = Compat.inventory(player);
        int[] forms = {46, 47, 50, 51};
        for (int form = 0; form < forms.length; form++) {
            PotionMenu menu = new PotionMenu(99, inventory, player, server, economy, "");
            menu.handle(forms[form], true, false);
            List<Potions.Offer> offers = Potions.offers(server, Potions.Form.values()[form]);
            for (int i = 0; i < offers.size(); i++) {
                if (i > 0 && i % 45 == 0) {
                    menu.handle(53, true, false);
                }
                for (int slot = 0; slot < 36; slot++) {
                    inventory.setItem(slot, ItemStack.EMPTY);
                }
                long before = economy.balance(player.getUUID());
                menu.handle(i % 45, true, false);
                Potions.Offer offer = offers.get(i);
                if (before - economy.balance(player.getUUID()) != offer.cents || !ItemStack.matches(inventory.getItem(0), offer.stack)) {
                    wrong.add(offer.stack.getHoverName().getString() + " gives " + inventory.getItem(0));
                }
            }
        }
        for (int slot = 0; slot < 36; slot++) {
            inventory.setItem(slot, ItemStack.EMPTY);
        }
        return wrong;
    }

    /** What the shop pays for this in the window, and with a right-click, without selling it. -1 if it does not take it. */
    public static long worth(ServerPlayer player, MinecraftServer server, Economy economy, ItemStack stack) {
        return Goods.canSell(stack) ? economy.quote(Compat.now(server)).add(Goods.price(stack.getItem()), stack.getCount(), Goods.condition(stack)) : -1;
    }

    /** Whether a window with the goods of the player is open. */
    public static boolean isSelling(ServerPlayer player) {
        return player.containerMenu instanceof SellMenu;
    }
}
