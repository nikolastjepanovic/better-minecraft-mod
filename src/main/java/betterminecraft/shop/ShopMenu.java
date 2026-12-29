package betterminecraft.shop;

import static betterminecraft.shop.Screens.button;
import static betterminecraft.shop.Screens.gray;

import betterminecraft.BetterMinecraftMod;
import betterminecraft.Compat;
import betterminecraft.economy.Economy;
import betterminecraft.economy.Money;
import betterminecraft.inventory.ExtraSlots;
import betterminecraft.economy.Price;
import betterminecraft.tools.SuperTool;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** The /shop window: a start page with the main groups, a page for each of them, and pages of goods. Every slot is a button. */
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
    private static final int HOMES = 46;
    // Only on the start page
    private static final int SEARCH = 45;
    private static final int STOCKS = 48;
    private static final int GUIDE = 50;
    private static final int DEMAND_TITLE = 36;
    private static final int FIRST_DEMAND = 37;
    /** Main inventory and hotbar, without armor and off-hand. */
    private static final int INVENTORY_SLOTS = 36;

    private enum Category {
        BUILDING("building", "Building Blocks", Items.BRICKS),
        WOOD("wood", "Wood", Items.OAK_LOG),
        COLORED("colored", "Colored Blocks", Items.TERRACOTTA),
        NATURE("nature", "Nature", Items.GRASS_BLOCK),
        FOOD("food", "Farming & Food", Items.WHEAT),
        MINERALS("minerals", "Ores & Minerals", Items.DIAMOND),
        DROPS("drops", "Mob Drops & Materials", Items.BONE),
        TREASURE("treasure", "Treasure", Items.NETHER_STAR),
        TOOLS("tools", "Tools & Utilities", Items.IRON_PICKAXE),
        COMBAT("combat", "Combat", Items.IRON_SWORD),
        REDSTONE("redstone", "Redstone & Rails", Items.REDSTONE),
        DECOR("decor", "Decoration", Items.LANTERN);

        final String key;
        final String title;
        final Item icon;

        Category(String key, String title, Item icon) {
            this.key = key;
            this.title = title;
            this.icon = icon;
        }
    }

    /** What the start page offers. Everything else is on the pages of these four. */
    enum Group {
        BLOCKS("Blocks & Materials", 19, new int[] {10, 12, 14, 16, 28, 30, 32, 34}, "Building blocks, wood, food,", "ores and what monsters drop"),
        TOOLS("Tools & Equipment", 21, new int[] {11, 13, 15, 29, 31, 33}, "Tools, weapons, redstone, potions,", "super tools and more inventory"),
        HOME("Home & Decoration", 23, new int[] {19, 20, 21, 22, 23, 24, 25}, "Furniture, paintings, flags", "and decoration"),
        ELECTRICITY("Electricity", 25, new int[] {19, 20, 21, 22, 23, 24, 25}, "Power plants, cables, machines, lights,", "defense, vehicles and the power suit");

        final String title;
        /** Its place on the start page. */
        final int slot;
        /** Where its pages are listed. */
        final int[] places;
        final String[] description;

        Group(String title, int slot, int[] places, String... description) {
            this.title = title;
            this.slot = slot;
            this.places = places;
            this.description = description;
        }

        ItemStack icon() {
            return switch (this) {
                case BLOCKS -> new ItemStack(Items.BRICKS);
                case TOOLS -> new ItemStack(Items.IRON_PICKAXE);
                case HOME -> HomeMenu.Tab.LIVING.icon();
                case ELECTRICITY -> BlueprintMenu.Section.PLANTS.icon();
            };
        }
    }

    /** A page of a group. */
    private record Part(ItemStack icon, Runnable open) {
    }

    /** One thing on a page: an item of the game that can also be sold, or something from another page of the shop. */
    private record Entry(Item item, Catalog.Find find) {
    }

    /** Null on the start page and in a search. */
    private Group group;
    /** Null on the start page and on the page of a group. */
    private List<Entry> goods;
    /** What was searched for, or null. */
    private String searched;
    private String title;
    private int page;

    ShopMenu(int id, Inventory inventory, ServerPlayer player, MinecraftServer server, Economy economy, String query, Group group) {
        super(id, inventory, player, server, economy, gray("Click a category to start"));
        this.group = group;
        if (query != null) {
            search(query);
        }
        redraw();
    }

    // --- clicks

    @Override
    protected void handle(int slot, boolean left, boolean shift) {
        if (slot >= Screens.SIZE) {
            ItemStack stack = getItems().get(slot);
            if (Goods.price(stack.getItem()) != null) {
                search(Goods.price(stack.getItem()).item);
            } else if (!stack.isEmpty() && !found(stack.getHoverName().getString()).isEmpty()) {
                search(stack.getHoverName().getString());
            }
        } else if (slot == SELL) {
            try {
                Screens.openSell(player, server);
            } catch (IOException e) {
                BetterMinecraftMod.LOGGER.error("Could not open the sell window", e);
            }
        } else if (slot == JOBS) {
            open(() -> Screens.openJobs(player, server));
        } else if (slot == HOMES) {
            open(() -> Screens.openHomes(player, server));
        } else if (slot == HISTORY) {
            open(() -> Screens.openHistory(player, server));
        } else if (slot == LOAN) {
            open(() -> Screens.openLoan(player, server));
        } else if (goods == null && group == null && slot == SEARCH) {
            open(() -> Screens.openText(player, server, "Search the shop", "diamond", "Click to search", text -> {
                try {
                    Screens.openShop(player, server, text);
                } catch (IOException e) {
                    BetterMinecraftMod.LOGGER.error("Could not open the shop", e);
                }
            }));
        } else if (goods == null && group == null) {
            clickStartPage(slot);
        } else if (goods == null) {
            List<Part> parts = parts();
            for (int i = 0; i < parts.size(); i++) {
                if (group.places[i] == slot) {
                    parts.get(i).open.run();
                }
            }
            if (slot == BACK) {
                group = null;
            }
        } else if (slot < PAGE_SIZE) {
            int index = page * PAGE_SIZE + slot;
            if (index < goods.size()) {
                Item item = goods.get(index).item;
                if (item == null) {
                    choose(goods.get(index).find, left, shift);
                } else if (left && Potions.isPotion(item)) {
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
        for (Group each : Group.values()) {
            if (each.slot == slot) {
                group = each;
            }
        }
        if (slot == GUIDE) {
            buyHandbook();
            return;
        }
        if (slot == STOCKS) {
            open(() -> Screens.openStocks(player, server));
            return;
        }
        int demand = slot - FIRST_DEMAND;
        List<Item> demands = demands();
        if (demand >= 0 && demand < demands.size()) {
            search(Goods.price(demands.get(demand)).item);
        }
    }

    private List<Part> parts() {
        List<Part> parts = new ArrayList<>();
        switch (group) {
            case BLOCKS -> parts.addAll(categories(Category.BUILDING, Category.WOOD, Category.COLORED, Category.NATURE, Category.FOOD, Category.MINERALS,
                Category.DROPS, Category.TREASURE));
            case TOOLS -> {
                parts.addAll(categories(Category.TOOLS, Category.COMBAT, Category.REDSTONE));
                parts.add(new Part(button(Items.BREWING_STAND, Compat.text("Potions", ChatFormatting.AQUA), gray("Every potion to drink or throw,"), gray("and tipped arrows")),
                    () -> open(() -> Screens.openPotions(player, server, ""))));
                parts.add(new Part(Compat.icon(new SuperTool(SuperTool.Kind.PICKAXE, SuperTool.MAX_SIZE).create(player), Compat.text("Super Tools", ChatFormatting.AQUA),
                    List.of(gray("An axe that cuts down whole trees,"), gray("pickaxes and shovels that dig up to 5x5"))), () -> open(() -> Screens.openTools(player, server))));
                parts.add(new Part(extraSlots(), () -> open(() -> Screens.openSlots(player, server))));
            }
            case HOME -> {
                for (HomeMenu.Tab tab : HomeMenu.Tab.values()) {
                    parts.add(new Part(Compat.icon(tab.icon(), Compat.text(tab.title, ChatFormatting.AQUA),
                        tab == HomeMenu.Tab.FLAGS ? List.of(gray("Every country of the world")) : List.of()), () -> open(() -> Screens.openHome(player, server, tab))));
                }
                parts.addAll(categories(Category.DECOR));
            }
            case ELECTRICITY -> {
                for (BlueprintMenu.Section section : BlueprintMenu.Section.values()) {
                    parts.add(new Part(Compat.icon(section.icon(), Compat.text(section.title, ChatFormatting.AQUA), List.of(gray(section.description))),
                        () -> open(() -> Screens.openBlueprints(player, server, section))));
                }
            }
        }
        return parts;
    }

    private List<Part> categories(Category... categories) {
        return Arrays.stream(categories).map(category -> new Part(
            button(category.icon, Compat.text(category.title, ChatFormatting.AQUA), gray(Goods.category(category.key).size() + " items")), () -> {
                searched = null;
                show(Goods.category(category.key).stream().map(item -> new Entry(item, null)).toList(), category.title);
            })).toList();
    }

    private void search(String query) {
        group = null;
        searched = query;
        show(found(query), "Search: " + query.replace('_', ' '));
    }

    /** Everything that the shop sells and that fits, best matches first. */
    private List<Entry> found(String query) {
        Map<Entry, Integer> ranks = new LinkedHashMap<>();
        for (Item item : Goods.search(query)) {
            ranks.put(new Entry(item, null), Goods.rank(item, query));
        }
        List<Catalog.Find> others = Catalog.all(player, server, economy, Compat.inventory(player));
        others.add(new Catalog.Find("The Handbook", "Guide", handbook(), false, (left, shift) -> {
            buyHandbook();
            return status;
        }));
        others.add(new Catalog.Find("Extra Inventory", "Slots", extraSlots(), false, (left, shift) -> {
            open(() -> Screens.openSlots(player, server));
            return status;
        }));
        for (Catalog.Find find : others) {
            int rank = Catalog.rank(find.name(), find.place(), query);
            if (rank >= 0) {
                ranks.put(new Entry(null, find), rank);
            }
        }
        if (PotionMenu.isFor(server, query)) {
            ranks.put(new Entry(null, new Catalog.Find("Potions", "", button(Items.BREWING_STAND, Compat.text("Potions: " + query, ChatFormatting.GREEN)), false, (left, shift) -> {
                open(() -> Screens.openPotions(player, server, query));
                return status;
            })), 2);
        }
        return ranks.entrySet().stream().sorted(Map.Entry.comparingByValue()).map(Map.Entry::getKey).toList();
    }

    /** Whether something from the other pages of the shop fits. */
    boolean hasOthers() {
        return goods != null && goods.stream().anyMatch(entry -> entry.find != null && !entry.find.name().equals("Potions"));
    }

    private void choose(Catalog.Find find, boolean left, boolean shift) {
        if (!left && !find.both()) {
            fail("The shop does not buy this back");
            return;
        }
        status = find.click().apply(left, shift);
        if (searched != null) {
            goods = found(searched); // a blueprint that was just bought now shows its materials
        }
    }

    private void show(List<Entry> items, String newTitle) {
        goods = items;
        title = newTitle;
        page = 0;
        status = gray(items.isEmpty() ? "Nothing found" : "Left-click to buy, right-click to sell");
    }

    // --- trading

    private void buyHandbook() {
        if (Compat.inventory(player).getFreeSlot() < 0) {
            fail("Not enough room in your inventory");
        } else if (!economy.pay(player.getUUID(), Handbook.CENTS, "Bought the Handbook", "written_book")) {
            fail("You need " + Money.format(Handbook.CENTS) + " for this");
        } else {
            Compat.give(player, Handbook.create());
            succeed(Compat.text("Open it with a right-click", ChatFormatting.GREEN));
        }
    }

    private void buy(Item item, int count) {
        Price price = Goods.price(item);
        if (!price.buyable) {
            fail("The shop only buys this item");
        } else if (room(item) < count) {
            fail("Not enough room in your inventory");
        } else if (!economy.buy(player.getUUID(), price, count)) {
            fail("You need " + Money.format(price.buyCents * count) + " for this");
        } else {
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
        if (goods == null && group == null) {
            drawStartPage();
        } else if (goods == null) {
            List<Part> parts = parts();
            for (int i = 0; i < parts.size(); i++) {
                slots.setItem(group.places[i], parts.get(i).icon);
            }
            slots.setItem(4, Compat.icon(group.icon(), Compat.text(group.title, ChatFormatting.GOLD, ChatFormatting.BOLD), List.of()));
            slots.setItem(BACK, button(Items.OAK_DOOR, Compat.text("Back to the shop", ChatFormatting.AQUA)));
        } else {
            drawGoods();
        }
        slots.setItem(STATUS, button(Items.GOLD_INGOT, balance(), status));
        slots.setItem(JOBS, button(Items.WRITABLE_BOOK, Compat.text("Careers and Missions", ChatFormatting.GREEN),
            gray("Get paid for mining, hunting, farming and more, or hunt outlaws"), gray("Same as /jobs")));
        slots.setItem(HOMES, button(Goods.item("red_bed"), Compat.text("Homes", ChatFormatting.GREEN),
            gray("Places to return to, and the way back to where you died"), gray("Same as /homes")));
        slots.setItem(HISTORY, button(Items.BOOK, Compat.text("History", ChatFormatting.GREEN),
            gray("Where your money came from and where it went"), gray("Same as /history")));
        slots.setItem(LOAN, button(Items.EMERALD, Compat.text("Bank loan", ChatFormatting.GREEN),
            gray("Up to " + Money.format(economy.limit(player.getUUID())) + ", repaid in installments"), gray("Same as /loan")));
        slots.setItem(SELL, button(Items.HOPPER, Compat.text("Sell items", ChatFormatting.GREEN),
            gray("Opens a window to sell many items at once"), gray("Same as /sell")));
    }

    /** The name of a row. */
    private void label(int slot, String color, String title, String... lines) {
        slots.setItem(slot, Compat.icon(new ItemStack(Goods.item(color + "_stained_glass_pane")), Compat.text(title, ChatFormatting.GOLD, ChatFormatting.BOLD),
            Arrays.stream(lines).map(Screens::gray).toList()));
    }

    private void drawStartPage() {
        for (Group each : Group.values()) {
            slots.setItem(each.slot, Compat.icon(each.icon(), Compat.text(each.title, ChatFormatting.AQUA, ChatFormatting.BOLD),
                Arrays.stream(each.description).map(Screens::gray).toList()));
        }
        slots.setItem(SEARCH, button(Items.SPYGLASS, Compat.text("Search", ChatFormatting.GREEN), gray("Finds everything that is for sale here"), gray("Same as /search <what you look for>")));
        slots.setItem(STOCKS, button(Items.GOLD_BLOCK, Compat.text("Stock Exchange", ChatFormatting.GREEN),
            gray("Buy shares of nine companies"), gray("Same as /stocks")));
        slots.setItem(GUIDE, handbook());
        label(DEMAND_TITLE, "purple", "Today's demand", "The shop pays 50% more for these goods", "and for most things made from them");
        List<Item> demands = demands();
        for (int i = 0; i < demands.size(); i++) {
            slots.setItem(FIRST_DEMAND + i, offer(demands.get(i)));
        }
    }

    private static ItemStack handbook() {
        return Compat.icon(Handbook.icon(), Compat.text("The Handbook", ChatFormatting.GREEN), List.of(
            gray("Explains every machine and how to place it,"), gray("and everything else that this mod adds"),
            Compat.text("Price: " + Money.format(Handbook.CENTS), ChatFormatting.GOLD)));
    }

    private ItemStack extraSlots() {
        return button(Items.BUNDLE, Compat.text("Extra Inventory", ChatFormatting.AQUA),
            gray("Up to " + ExtraSlots.ROWS * ExtraSlots.COLUMNS + " more slots for your inventory,"), gray("now you have " + ExtraSlots.of(player).size()));
    }

    private void drawGoods() {
        int first = page * PAGE_SIZE;
        for (int i = 0; i < PAGE_SIZE && first + i < goods.size(); i++) {
            Entry entry = goods.get(first + i);
            slots.setItem(i, entry.item == null ? entry.find.icon().copy() : offer(entry.item));
        }
        int pages = Math.max(1, (goods.size() + PAGE_SIZE - 1) / PAGE_SIZE);
        Component where = gray(title + ", page " + (page + 1) + " of " + pages);
        slots.setItem(BACK, button(Items.OAK_DOOR, Compat.text(group == null ? "Back to the shop" : "Back to " + group.title, ChatFormatting.AQUA)));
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
