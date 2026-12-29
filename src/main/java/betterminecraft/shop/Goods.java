package betterminecraft.shop;

import betterminecraft.Compat;
import betterminecraft.economy.Economy;
import betterminecraft.economy.Price;
import betterminecraft.economy.PriceTable;
import betterminecraft.tools.SuperTool;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** The part of the price table that exists in the running Minecraft version, and rules on which stacks can be sold. */
public final class Goods {
    /** Data that means "something is inside". Selling it would silently destroy the contents. */
    private static final Set<String> CONTENTS = new HashSet<>(Arrays.asList(
        "BlockEntityTag", "EntityTag", "Items", "ChargedProjectiles",
        "container", "container_loot", "bundle_contents", "charged_projectiles", "block_entity_data", "entity_data", "bees"));

    private static final Map<Item, Price> PRICES = new HashMap<>();
    private static final Map<String, Item> ITEMS = new HashMap<>();
    private static final Map<String, List<Item>> CATEGORIES = new HashMap<>();

    static {
        for (Item item : Compat.items()) {
            Price price = PriceTable.get(Compat.id(item));
            if (price != null) {
                PRICES.put(item, price);
                ITEMS.put(price.item, item);
                CATEGORIES.computeIfAbsent(price.category, c -> new ArrayList<>()).add(item);
            }
        }
    }

    private Goods() {
    }

    /** Null if the shop does not trade this item. */
    static Price price(Item item) {
        return PRICES.get(item);
    }

    /** Null if this Minecraft version does not have the item. */
    public static Item item(String name) {
        return ITEMS.get(name);
    }

    /** The category of the shop in which something is, or an empty text. */
    public static String category(ItemStack stack) {
        Price price = PRICES.get(stack.getItem());
        return price == null || SuperTool.of(stack) != null ? "" : price.category;
    }

    /** Things with the same text belong together, such as all blocks made of oak. */
    public static String family(ItemStack stack) {
        Price price = PRICES.get(stack.getItem());
        return price == null ? "" : price.market;
    }

    static List<Item> category(String category) {
        return CATEGORIES.getOrDefault(category, Collections.emptyList());
    }

    /** Items whose id contains every word of the query, best matches first. */
    static List<Item> search(String query) {
        String[] words = query.trim().toLowerCase(Locale.ROOT).split("[\\s_]+");
        String exact = String.join("_", words);
        List<Item> found = new ArrayList<>();
        for (Item item : Compat.items()) {
            Price price = PRICES.get(item);
            if (price != null && Arrays.stream(words).allMatch(price.item::contains)) {
                found.add(item);
            }
        }
        found.sort((a, b) -> Integer.compare(rank(a, exact), rank(b, exact)));
        return found;
    }

    private static int rank(Item item, String query) {
        String name = PRICES.get(item).item;
        return name.equals(query) ? 0 : name.startsWith(query) ? 1 : 2;
    }

    static boolean canSell(ItemStack stack) {
        return !stack.isEmpty() && PRICES.containsKey(stack.getItem()) && SuperTool.of(stack) == null && Collections.disjoint(Compat.extraData(stack), CONTENTS);
    }

    /** True for stacks without enchantments, names, damage and so on. Bulk actions only touch these. */
    public static boolean isPlain(ItemStack stack) {
        return canSell(stack) && Compat.extraData(stack).isEmpty();
    }

    /** What a stack is worth when it is lost: what the shop would pay for it, and a third of the price of things it only sells. */
    public static long worth(ItemStack stack) {
        SuperTool tool = SuperTool.of(stack);
        if (tool != null) {
            return tool.priceOf(stack) / 3;
        }
        Price price = stack.isEmpty() ? null : PRICES.get(stack.getItem());
        return price == null ? stack.getCount() * betterminecraft.power.PowerItems.price(stack) / 3
            : (long) (price.buyCents * Economy.SOLD_SHARE * condition(stack) * stack.getCount());
    }

    /** Remaining durability from 0 to 1. */
    static double condition(ItemStack stack) {
        return stack.isDamaged() ? 1 - stack.getDamageValue() / (double) stack.getMaxDamage() : 1;
    }
}
