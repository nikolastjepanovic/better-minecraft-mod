package betterminecraft.shop;

import static betterminecraft.shop.Screens.button;
import static betterminecraft.shop.Screens.gray;

import betterminecraft.BetterMinecraftMod;
import betterminecraft.Compat;
import betterminecraft.economy.Economy;
import betterminecraft.economy.Money;
import betterminecraft.inventory.ExtraSlots;
import betterminecraft.economy.Price;
import betterminecraft.jobs.Job;
import betterminecraft.jobs.JobBoard;
import betterminecraft.power.Machine;
import betterminecraft.power.PowerItems;
import betterminecraft.tools.SuperTool;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** The /shop window: a start page with categories, and pages of goods. Every slot is a button. */
final class ShopMenu extends ButtonMenu {
    private static final int PAGE_SIZE = 45;
    private static final int BACK = 45;
    private static final int HISTORY = 47;
    private static final int PREVIOUS = 48;
    private static final int STATUS = 49;
    private static final int NEXT = 50;
    private static final int JOBS = 51;
    private static final int LOAN = 52;
    private static final int SELL = 53;
    private static final int SUPER_TOOLS = 3;
    private static final int POTIONS = 4;
    private static final int ELECTRICITY = 5;
    private static final int EXTRA_SLOTS = 13;
    private static final int DEMAND_TITLE = 31;
    private static final int FIRST_DEMAND = 39;
    /** Main inventory and hotbar, without armor and off-hand. */
    private static final int INVENTORY_SLOTS = 36;

    private enum Category {
        BUILDING("building", "Building Blocks", Items.BRICKS, 10),
        WOOD("wood", "Wood", Items.OAK_LOG, 11),
        COLORED("colored", "Colored Blocks", Items.TERRACOTTA, 12),
        NATURE("nature", "Nature", Items.GRASS_BLOCK, 14),
        FOOD("food", "Farming & Food", Items.WHEAT, 15),
        MINERALS("minerals", "Ores & Minerals", Items.DIAMOND, 16),
        DROPS("drops", "Mob Drops & Materials", Items.BONE, 19),
        TOOLS("tools", "Tools & Utilities", Items.IRON_PICKAXE, 20),
        COMBAT("combat", "Combat", Items.IRON_SWORD, 21),
        REDSTONE("redstone", "Redstone & Rails", Items.REDSTONE, 23),
        DECOR("decor", "Furniture & Decoration", Items.LANTERN, 24),
        TREASURE("treasure", "Treasure", Items.NETHER_STAR, 25);

        final String key;
        final String title;
        final Item icon;
        final int slot;

        Category(String key, String title, Item icon, int slot) {
            this.key = key;
            this.title = title;
            this.icon = icon;
            this.slot = slot;
        }
    }

    /** Null on the start page. */
    private List<Item> goods;
    private String title;
    private int page;

    ShopMenu(int id, Inventory inventory, ServerPlayer player, MinecraftServer server, Economy economy, String query) {
        super(id, inventory, player, server, economy, gray("Click a category to start"));
        if (query != null) {
            show(Goods.search(query), "Search: " + query);
        }
        redraw();
    }

    // --- clicks

    @Override
    protected void handle(int slot, boolean left, boolean shift) {
        if (slot >= Screens.SIZE) {
            Item item = getItems().get(slot).getItem();
            if (Goods.price(item) != null) {
                show(Goods.search(Goods.price(item).item), "Search: " + Goods.price(item).item.replace('_', ' '));
            }
        } else if (slot == SELL) {
            try {
                Screens.openSell(player, server);
            } catch (IOException e) {
                BetterMinecraftMod.LOGGER.error("Could not open the sell window", e);
            }
        } else if (slot == JOBS) {
            open(() -> Screens.openJobs(player, server));
        } else if (slot == HISTORY) {
            open(() -> Screens.openHistory(player, server));
        } else if (slot == LOAN) {
            open(() -> Screens.openLoan(player, server));
        } else if (goods == null) {
            clickStartPage(slot);
        } else if (slot < PAGE_SIZE) {
            int index = page * PAGE_SIZE + slot;
            if (index < goods.size()) {
                Item item = goods.get(index);
                if (left && Potions.isPotion(item)) {
                    open(() -> Screens.openPotions(player, server, Goods.price(item).item.replace('_', ' ')));
                } else if (left) {
                    buy(item, shift ? new ItemStack(item).getMaxStackSize() : 1);
                } else {
                    sell(item, shift ? Integer.MAX_VALUE : 1);
                }
            }
        } else if (slot == BACK) {
            goods = null;
        } else if (slot == PREVIOUS && page > 0) {
            page--;
        } else if (slot == NEXT && (page + 1) * PAGE_SIZE < goods.size()) {
            page++;
        }
    }

    private void clickStartPage(int slot) {
        if (slot == ELECTRICITY) {
            open(() -> Screens.openBlueprints(player, server));
            return;
        }
        if (slot == EXTRA_SLOTS) {
            open(() -> Screens.openSlots(player, server));
            return;
        }
        if (slot == POTIONS) {
            open(() -> Screens.openPotions(player, server, ""));
            return;
        }
        if (slot == SUPER_TOOLS) {
            open(() -> Screens.openTools(player, server));
            return;
        }
        for (Category category : Category.values()) {
            if (category.slot == slot) {
                show(Goods.category(category.key), category.title);
            }
        }
        int demand = slot - FIRST_DEMAND;
        List<Item> demands = demands();
        if (demand >= 0 && demand < demands.size()) {
            String name = Goods.price(demands.get(demand)).item;
            show(Goods.search(name), "Search: " + name.replace('_', ' '));
        }
    }

    private void show(List<Item> items, String newTitle) {
        goods = items;
        title = newTitle;
        page = 0;
        status = gray(items.isEmpty() ? "Nothing found" : "Left-click to buy, right-click to sell");
    }

    // --- trading

    private void buy(Item item, int count) {
        Price price = Goods.price(item);
        JobBoard board = BetterMinecraftMod.jobs(server);
        Job job = board == null ? null : board.forbids(player.getUUID(), price.market);
        if (!price.buyable) {
            fail("The shop only buys this item");
        } else if (room(item) < count) {
            fail("Not enough room in your inventory");
        } else if (job != null) {
            fail("Not while you have the job \"" + job.title + "\". Get it yourself");
        } else if (!economy.buy(player.getUUID(), price, count)) {
            fail("You need " + Money.format(price.buyCents * count) + " for this");
        } else {
            if (board != null) {
                board.bought(player.getUUID(), price.market, price.buyCents * count);
            }
            Compat.give(player, new ItemStack(item, count));
            status = done("Bought " + count + " x ", item, price.buyCents * count);
            Compat.playSound(player, SoundEvents.EXPERIENCE_ORB_PICKUP, 0.8F);
        }
    }

    private void sell(Item item, int limit) {
        Inventory inventory = Compat.inventory(player);
        int count = 0;
        for (int i = 0; i < INVENTORY_SLOTS && count < limit; i++) {
            ItemStack stack = inventory.getItem(i);
            if (stack.getItem() == item && Goods.isPlain(stack)) {
                int taken = Math.min(stack.getCount(), limit - count);
                stack.shrink(taken);
                count += taken;
            }
        }
        if (count == 0) {
            fail("You have none to sell here. Use /sell for used or enchanted items");
            return;
        }
        inventory.setChanged();
        Economy.Quote quote = economy.quote(Compat.now(server));
        long paid = quote.add(Goods.price(item), count, 1);
        long kept = quote.accept(player.getUUID());
        status = Screens.afterBank(done("Sold " + count + " x ", item, paid), kept);
        Compat.playSound(player, SoundEvents.EXPERIENCE_ORB_PICKUP, 1.2F);
    }

    /** How many more of an item fit into the inventory. */
    private int room(Item item) {
        int max = new ItemStack(item).getMaxStackSize();
        int room = 0;
        for (int i = 0; i < INVENTORY_SLOTS; i++) {
            ItemStack stack = Compat.inventory(player).getItem(i);
            if (stack.isEmpty()) {
                room += max;
            } else if (stack.getItem() == item && Goods.isPlain(stack)) {
                room += max - stack.getCount();
            }
        }
        return room;
    }

    private int owned(Item item) {
        int count = 0;
        for (int i = 0; i < INVENTORY_SLOTS; i++) {
            ItemStack stack = Compat.inventory(player).getItem(i);
            if (stack.getItem() == item && Goods.isPlain(stack)) {
                count += stack.getCount();
            }
        }
        return count;
    }

    private static Component done(String verb, Item item, long cents) {
        return Compat.join(Compat.text(verb, ChatFormatting.GREEN), new ItemStack(item).getHoverName(),
            Compat.text(" for " + Money.format(cents), ChatFormatting.GREEN));
    }

    // --- drawing

    @Override
    protected void draw() {
        if (goods == null) {
            drawStartPage();
        } else {
            drawGoods();
        }
        slots.setItem(STATUS, button(Items.GOLD_INGOT, balance(), status));
        slots.setItem(JOBS, button(Items.WRITABLE_BOOK, Compat.text("Jobs", ChatFormatting.GREEN),
            gray("Earn money by hunting, mining, planting, exploring and more"), gray("Same as /jobs")));
        slots.setItem(HISTORY, button(Items.BOOK, Compat.text("History", ChatFormatting.GREEN),
            gray("Where your money came from and where it went"), gray("Same as /history")));
        slots.setItem(LOAN, button(Items.EMERALD, Compat.text("Bank loan", ChatFormatting.GREEN),
            gray("Up to " + Money.format(economy.limit(player.getUUID())) + ", repaid in installments"), gray("Same as /loan")));
        slots.setItem(SELL, button(Items.HOPPER, Compat.text("Sell items", ChatFormatting.GREEN),
            gray("Opens a window to sell many items at once"), gray("Same as /sell")));
    }

    private void drawStartPage() {
        for (Category category : Category.values()) {
            slots.setItem(category.slot, button(category.icon, Compat.text(category.title, ChatFormatting.AQUA),
                gray(Goods.category(category.key).size() + " items")));
        }
        slots.setItem(SUPER_TOOLS, Compat.icon(new SuperTool(SuperTool.Kind.PICKAXE, SuperTool.MAX_SIZE).create(player),
            Compat.text("Super Tools", ChatFormatting.GREEN, ChatFormatting.BOLD), java.util.Arrays.asList(
                gray("An axe that cuts down whole trees,"), gray("pickaxes and shovels that dig up to 5x5"))));
        slots.setItem(EXTRA_SLOTS, button(Items.BUNDLE, Compat.text("Extra Inventory", ChatFormatting.GREEN, ChatFormatting.BOLD),
            gray("Up to " + ExtraSlots.ROWS * ExtraSlots.COLUMNS + " more slots for your inventory,"), gray("now you have " + ExtraSlots.of(player).size())));
        slots.setItem(POTIONS, button(Items.BREWING_STAND, Compat.text("Potions", ChatFormatting.GREEN, ChatFormatting.BOLD),
            gray("Every potion to drink or throw,"), gray("and tipped arrows")));
        slots.setItem(ELECTRICITY, Compat.icon(PowerItems.create(Machine.LARGE_BATTERY, 0),
            Compat.text("Electricity", ChatFormatting.GREEN, ChatFormatting.BOLD), java.util.Arrays.asList(
                gray("Generators, batteries, an ore miner,"), gray("lamps, a teleporter and more"))));
        slots.setItem(DEMAND_TITLE, button(Items.CLOCK, Compat.text("Today's demand", ChatFormatting.YELLOW),
            gray("The shop pays 50% more for the goods below"), gray("and for most things made from them.")));
        List<Item> demands = demands();
        for (int i = 0; i < demands.size(); i++) {
            slots.setItem(FIRST_DEMAND + i, offer(demands.get(i)));
        }
    }

    private void drawGoods() {
        int first = page * PAGE_SIZE;
        for (int i = 0; i < PAGE_SIZE && first + i < goods.size(); i++) {
            slots.setItem(i, offer(goods.get(first + i)));
        }
        int pages = Math.max(1, (goods.size() + PAGE_SIZE - 1) / PAGE_SIZE);
        Component where = gray(title + ", page " + (page + 1) + " of " + pages);
        slots.setItem(BACK, button(Items.OAK_DOOR, Compat.text("Back to categories", ChatFormatting.AQUA)));
        if (page > 0) {
            slots.setItem(PREVIOUS, button(Items.ARROW, Compat.text("Previous page", ChatFormatting.AQUA), where));
        }
        if (page + 1 < pages) {
            slots.setItem(NEXT, button(Items.ARROW, Compat.text("Next page", ChatFormatting.AQUA), where));
        }
    }

    private ItemStack offer(Item item) {
        Price price = Goods.price(item);
        long now = Compat.now(server);
        int stack = new ItemStack(item).getMaxStackSize();
        List<Component> lore = new ArrayList<>();
        if (Potions.isPotion(item)) {
            lore.add(Compat.text("Left-click to choose one to buy", ChatFormatting.GREEN));
        } else if (price.buyable) {
            lore.add(Compat.text("Buy: " + Money.format(price.buyCents)
                + (stack > 1 ? "  (" + stack + " for " + Money.format(price.buyCents * stack) + ")" : ""), ChatFormatting.GREEN));
        } else {
            lore.add(Compat.text("Not for sale", ChatFormatting.RED));
        }
        lore.add(Compat.text("Sell: " + Money.format(economy.quote(now).add(price, 1, 1))
            + (stack > 1 ? "  (" + stack + " for " + Money.format(economy.quote(now).add(price, stack, 1)) + ")" : ""), ChatFormatting.GOLD));
        if (economy.isDemanded(price.market, now)) {
            lore.add(Compat.text("In demand today: +50%", ChatFormatting.LIGHT_PURPLE));
        }
        lore.add(gray("You have: " + owned(item)));
        if (goods != null) {
            if (price.buyable) {
                lore.add(Compat.text("Left: buy 1   Shift+left: buy " + stack, ChatFormatting.DARK_GRAY));
            }
            lore.add(Compat.text("Right: sell 1   Shift+right: sell all", ChatFormatting.DARK_GRAY));
        }
        return Compat.icon(new ItemStack(item), null, lore);
    }

    private List<Item> demands() {
        List<Item> items = new ArrayList<>();
        for (Price price : economy.demands(Compat.now(server))) {
            Item item = Goods.item(price.item);
            if (item != null) {
                items.add(item);
            }
        }
        return items;
    }
}
