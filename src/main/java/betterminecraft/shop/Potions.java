package betterminecraft.shop;

import betterminecraft.economy.Price;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.Potion;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.crafting.BrewingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;

/**
 * Every potion with an effect. The price is what the shop charges for the ingredients of a single one, so brewing three at
 * once is much cheaper. It follows the recipes of the game, and new potions get a price by themselves.
 */
public final class Potions {
    /** What a potion comes in. */
    enum Form {
        DRINK("Potions", Items.POTION, 1),
        SPLASH("Splash potions", Items.SPLASH_POTION, 1),
        LINGERING("Lingering potions", Items.LINGERING_POTION, 1),
        ARROWS("Tipped arrows", Items.TIPPED_ARROW, 8);

        final String title;
        final Item item;
        /** How many the shop sells at once. */
        final int count;

        Form(String title, Item item, int count) {
            this.title = title;
            this.item = item;
            this.count = count;
        }
    }

    /** One thing to buy. */
    public static final class Offer {
        public final ItemStack stack;
        public final long cents;

        private Offer(ItemStack stack, long cents) {
            this.stack = stack;
            this.cents = cents;
        }
    }

    /** The same as for crafted goods. */
    private static final double MARKUP = 1.05;
    /** Potions that nobody can brew. */
    private static final long UNBREWABLE_CENTS = 250_00;

    private static MinecraftServer known;
    private static final Map<Form, List<Offer>> OFFERS = new HashMap<>();

    private Potions() {
    }

    /** The recipes belong to the world, so the prices are worked out once for each. */
    static List<Offer> offers(MinecraftServer server, Form form) {
        if (known != server) {
            OFFERS.clear();
            Map<String, Long> costs = brew(server);
            for (Form each : Form.values()) {
                OFFERS.put(each, list(server, each, costs));
            }
            known = server;
        }
        return OFFERS.get(form);
    }

    public static List<Offer> all(MinecraftServer server) {
        List<Offer> all = new ArrayList<>();
        for (Form form : Form.values()) {
            all.addAll(offers(server, form));
        }
        return all;
    }

    /** Offers whose name contains every word. "potion" alone finds all of them. */
    static List<Offer> search(MinecraftServer server, Form form, String query) {
        List<Offer> found = new ArrayList<>();
        for (Offer offer : offers(server, form)) {
            String name = offer.stack.getHoverName().getString().toLowerCase(Locale.ROOT);
            if (Arrays.stream(query.trim().toLowerCase(Locale.ROOT).split("[\\s_]+"))
                    .allMatch(word -> name.contains(word) || word.matches("(splash|lingering|potions?|tipped|arrows?|of)"))) {
                found.add(offer);
            }
        }
        return found;
    }

    static boolean isPotion(Item item) {
        return Arrays.stream(Form.values()).anyMatch(form -> form.item == item);
    }

    private static List<Offer> list(MinecraftServer server, Form form, Map<String, Long> costs) {
        List<Offer> offers = new ArrayList<>();
        for (Potion potion : BuiltInRegistries.POTION) {
            if (potion.getEffects().isEmpty() || !potion.isEnabled(server.getWorldData().enabledFeatures())) {
                continue;
            }
            ItemStack stack = PotionContents.createItemStack(form.item, BuiltInRegistries.POTION.wrapAsHolder(potion));
            stack.setCount(form.count);
            // Eight arrows are made of one lingering potion
            Long cost = costs.get(key(form == Form.ARROWS ? Items.LINGERING_POTION : form.item, stack));
            if (cost != null && form == Form.ARROWS) {
                cost += form.count * Goods.price(Items.ARROW).buyCents;
            }
            offers.add(new Offer(stack, cost == null ? UNBREWABLE_CENTS : Math.round(cost * MARKUP)));
        }
        return offers;
    }

    private static String key(Item item, ItemStack contents) {
        PotionContents potion = contents.get(DataComponents.POTION_CONTENTS);
        Holder<Potion> holder = potion == null ? null : potion.potion().orElse(null);
        return item + " " + (holder == null ? "" : BuiltInRegistries.POTION.getKey(holder.value()));
    }

    /** The cheapest way to every potion, starting with a bottle of water. */
    private static Map<String, Long> brew(MinecraftServer server) {
        List<BrewingRecipe> recipes = new ArrayList<>();
        for (RecipeHolder<?> holder : server.getRecipeManager().getRecipes()) {
            if (holder.value() instanceof BrewingRecipe recipe) {
                recipes.add(recipe);
            }
        }
        Map<String, Long> costs = new HashMap<>();
        Map<String, ItemStack> stacks = new HashMap<>();
        ItemStack water = PotionContents.createItemStack(Items.POTION, net.minecraft.world.item.alchemy.Potions.WATER);
        costs.put(key(Items.POTION, water), Goods.price(Items.POTION).buyCents);
        stacks.put(key(Items.POTION, water), water);
        for (boolean better = true; better;) {
            better = false;
            for (BrewingRecipe recipe : recipes) {
                long reagent = reagent(recipe);
                if (reagent < 0) {
                    continue;
                }
                for (Map.Entry<String, ItemStack> from : new ArrayList<>(stacks.entrySet())) {
                    if (recipe.getInput().test(from.getValue())) {
                        ItemStack result = recipe.getOutput().create();
                        String key = key(result.getItem(), result);
                        long cost = costs.get(from.getKey()) + reagent;
                        if (cost < costs.getOrDefault(key, Long.MAX_VALUE)) {
                            costs.put(key, cost);
                            stacks.put(key, result);
                            better = true;
                        }
                    }
                }
            }
        }
        return costs;
    }

    /** The cheapest ingredient that fits, or -1 if the shop has none. */
    private static long reagent(BrewingRecipe recipe) {
        return recipe.getReagent().ingredient().items().map(item -> Goods.price(item.value())).filter(price -> price != null && price.buyable)
            .mapToLong((Price price) -> price.buyCents).min().orElse(-1);
    }
}
