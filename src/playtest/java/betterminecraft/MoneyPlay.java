package betterminecraft;

import betterminecraft.economy.Economy;
import betterminecraft.economy.Exchange;
import betterminecraft.economy.History;
import betterminecraft.economy.Money;
import betterminecraft.economy.PriceTable;
import betterminecraft.jobs.Career;
import betterminecraft.jobs.Mission;
import betterminecraft.power.Machine;
import betterminecraft.power.PowerItems;
import betterminecraft.shop.ShopCheats;
import betterminecraft.travel.Homes;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import net.minecraft.commands.CommandSource;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.BundleContents;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

/** Shop, bank, stock exchange, homes and commands with wrong and extreme input, and old saves. */
final class MoneyPlay extends MorePlay {
    private interface Step {
        void run() throws Exception;
    }

    /** Everything that went wrong, so that one game shows all of it. */
    private final List<String> failed = new ArrayList<>();

    @Override
    void play(String part) throws Exception {
        if (part.equals("money") || part.equals("all")) {
            platform(60, -7, 7, -7, 7, Blocks.STONE);
            step("buying", this::buying);
            step("everything in the shop", this::everything);
            step("buttons", this::shopButtons);
            step("searching", this::searching);
            step("what can be sold", this::sellable);
            step("the sell window", this::selling);
            step("/sell hand", this::sellingByHand);
            step("one price everywhere", this::onePrice);
            step("potions", this::allPotions);
            step("loan commands", this::loanCommands);
            step("the bar of the loan", this::loanBar);
            step("the exchange", this::exchangeWindow);
            step("the history", this::longHistory);
            step("tools", this::tools);
            step("other commands", this::otherCommands);
            step("the handbook", this::handbook);
            step("what the history says", this::sources);
            report(part);
        }
        if (part.equals("homes2") || part.equals("all")) {
            platform(60, -7, 7, -7, 7, Blocks.STONE);
            step("names of homes", this::homeNames);
            step("ways home", this::waysHome);
            step("other dimensions", this::homesElsewhere);
            step("back to a death", this::deaths);
            step("the teleporter", this::teleporter);
            step("two teleporters", this::twoTeleporters);
            step("the edge of the world", this::worldEdge);
            step("the remote of a drone", this::remoteOfDrone);
            step("mountains", this::mountains);
            report(part);
        }
        if (part.equals("saves") || part.equals("all")) {
            platform(60, -7, 7, -7, 7, Blocks.STONE);
            step("closing /sell in every way", this::sellWindowEnds);
            step("everything comes back", this::everythingIsSaved);
            step("a file that cannot be written", this::cannotWrite);
            step("broken files", this::brokenFiles);
            step("old files", this::oldFiles);
            report(part);
        }
    }

    private void step(String name, Step step) {
        long start = System.nanoTime();
        try {
            step.run();
        } catch (Throwable e) {
            failed.add(name + " stopped: " + e);
            e.printStackTrace(System.out);
        }
        try {
            close();
            clear();
        } catch (Throwable e) {
            failed.add(name + ", cleaning up: " + e);
        }
        System.out.println("PLAYTEST step " + name + ": " + (System.nanoTime() - start) / 1_000_000_000 + " s, " + failed.size() + " failures");
    }

    private void expect(boolean condition, String what) {
        if (!condition) {
            failed.add(what);
            System.out.println("PLAYTEST wrong: " + what);
        }
    }

    private void report(String part) {
        failed.forEach(line -> System.out.println("PLAYTEST failure: " + line));
        check(failed.isEmpty(), part + ": " + failed.size() + " failures: " + String.join(" | ", failed));
    }

    // --- helpers

    private MinecraftServer server() {
        return client.getSingleplayerServer();
    }

    private UUID id() {
        return player().getUUID();
    }

    private long now() {
        return Compat.now(server());
    }

    private ServerLevel level() {
        return (ServerLevel) Compat.level(player());
    }

    private void money(long cents) throws Exception {
        earn(cents - balance());
        check(balance() == cents, "the test needs " + Money.format(cents));
    }

    /** Runs a command on the server, as the player or as nobody, and returns the answer. */
    private String say(String command, boolean asPlayer) throws Exception {
        return onServer(() -> sayNow(command, asPlayer));
    }

    /** On the server thread. */
    private String sayNow(String command, boolean asPlayer) {
        StringBuilder answer = new StringBuilder();
        CommandSource source = new CommandSource() {
            @Override
            public void sendSystemMessage(Component message) {
                answer.append(answer.isEmpty() ? "" : " / ").append(message.getString());
            }

            @Override
            public boolean acceptsSuccess() {
                return true;
            }

            @Override
            public boolean acceptsFailure() {
                return true;
            }

            @Override
            public boolean shouldInformAdmins() {
                return false;
            }
        };
        CommandSourceStack stack = (asPlayer ? player().createCommandSourceStack() : server().createCommandSourceStack()).withSource(source);
        server().getCommands().performPrefixedCommand(stack, command);
        return answer.toString();
    }

    private String say(String command) throws Exception {
        return say(command, true);
    }

    private void expectAnswer(String command, String part) throws Exception {
        String answer = say(command);
        expect(answer.contains(part), "/" + command + " answers \"" + answer + "\" and not \"" + part + "\"");
    }

    /** What is open on the server. */
    private boolean isWindowOpen() throws Exception {
        return onServer(() -> player().containerMenu != player().inventoryMenu);
    }

    private void fill(ItemStack with) throws Exception {
        onServer(() -> {
            for (int i = 0; i < 36; i++) {
                Compat.inventory(player()).setItem(i, with.copy());
            }
            return null;
        });
        pause(250);
    }

    private int lyingAround() throws Exception {
        return onServer(() -> level().getEntitiesOfClass(ItemEntity.class, player().getBoundingBox().inflate(20)).stream()
            .mapToInt(item -> item.getItem().getCount()).sum());
    }

    private void sweep() throws Exception {
        onServer(() -> {
            level().getEntitiesOfClass(ItemEntity.class, player().getBoundingBox().inflate(60)).forEach(ItemEntity::discard);
            return null;
        });
    }

    private static String lore(ItemStack stack) {
        return Compat.lore(stack).stream().map(Component::getString).collect(Collectors.joining(" / "));
    }

    /** A mission needs land, so an ocean sends the player to look for it further away. */
    private Mission begin(Mission.Kind kind) throws Exception {
        for (int i = 0; i < 12; i++) {
            try {
                return begin(kind, 2);
            } catch (java.util.concurrent.ExecutionException e) {
                System.out.println("PLAYTEST " + e.getCause().getMessage());
                goTo(lab.getX() + 1500 * (i + 1), lab.getZ() + 700 * i);
            }
        }
        throw new AssertionError("no land for " + kind);
    }

    // --- 1.01

    private void buying() throws Exception {
        long price = PriceTable.get("minecraft:ender_pearl").buyCents;
        money(price);
        open("shop ender pearl");
        click(0, 0, "PICKUP");
        expect(count(Items.ENDER_PEARL) == 1 && balance() == 0, "exactly enough money buys one");
        money(price - 1);
        click(0, 0, "PICKUP");
        expect(count(Items.ENDER_PEARL) == 1 && balance() == price - 1, "one cent too little buys nothing");
        expect(lore(button(49)).contains("You need " + Money.format(price)), "and the shop says so: " + lore(button(49)));
        money(16 * price - 1);
        click(0, 0, "QUICK_MOVE");
        expect(count(Items.ENDER_PEARL) == 1, "a cent too little for a stack");
        money(16 * price);
        click(0, 0, "QUICK_MOVE");
        expect(count(Items.ENDER_PEARL) == 17 && balance() == 0, "a stack of pearls has 16");

        // Room for 15 more
        money(100_000_00);
        fill(new ItemStack(Items.DIRT, 64));
        put(20, new ItemStack(Items.ENDER_PEARL, 1));
        long before = balance();
        click(0, 0, "QUICK_MOVE");
        expect(count(Items.ENDER_PEARL) == 1 && balance() == before, "sixteen do not fit where there is room for fifteen");
        for (int i = 0; i < 15; i++) {
            click(0, 0, "PICKUP");
        }
        expect(count(Items.ENDER_PEARL) == 16 && balance() == before - 15 * price, "fifteen single ones do");
        before = balance();
        click(0, 0, "PICKUP");
        expect(count(Items.ENDER_PEARL) == 16 && balance() == before && lyingAround() == 0, "a full inventory buys nothing and drops nothing");
        onServer(() -> {
            extra().buy();
            return null;
        });
        click(0, 0, "PICKUP");
        expect(balance() == before && lyingAround() == 0, "the shop only looks at the normal inventory");
        put(20, named(new ItemStack(Items.ENDER_PEARL, 1)));
        click(0, 0, "PICKUP");
        expect(balance() == before && lyingAround() == 0, "a named pearl is no room for others");
        close();
        clear();
        open("shop diamond sword");
        before = balance();
        click(0, 0, "QUICK_MOVE");
        expect(count(Items.DIAMOND_SWORD) == 1 && balance() == before - PriceTable.get("minecraft:diamond_sword").buyCents, "a stack of swords is one sword");
        close();
    }

    // --- 1.04

    private void everything() throws Exception {
        money(1_000_000_000_00L);
        List<Item> all = onServer(ShopCheats::all);
        List<Item> onPages = onServer(() -> ShopCheats.onPages(player(), server(), economy()));
        List<Item> hidden = new ArrayList<>(all);
        hidden.removeAll(onPages);
        expect(hidden.isEmpty() && onPages.size() == all.size(), all.size() + " items have a price, " + onPages.size() + " are on the pages, not " + hidden);
        for (int i = 0; i < all.size(); i += 100) {
            List<Item> some = all.subList(i, Math.min(all.size(), i + 100));
            failed.addAll(onServer(() -> ShopCheats.trade(player(), server(), economy(), some)));
        }
        System.out.println("PLAYTEST traded " + all.size() + " items");
    }

    // --- 1.03

    private String page() throws Exception {
        return onServer(() -> {
            List<ItemStack> items = player().containerMenu.getItems();
            StringBuilder names = new StringBuilder();
            for (int i = 0; i < 48; i++) {
                names.append(items.get(i).getHoverName().getString()).append(',');
            }
            return names.toString();
        });
    }

    /** Every button of the start page opens something, and the door there leads back. */
    private void shopButtons() throws Exception {
        money(1_000_00);
        open("shop");
        String start = page();
        StringBuilder found = new StringBuilder();
        for (int slot = 0; slot < 54; slot++) {
            ItemStack button = button(slot);
            if (slot == 49 || slot == 50 || Compat.id(button.getItem()).endsWith("glass_pane")) {
                continue;
            }
            String name = button.getHoverName().getString();
            click(slot, 0, "PICKUP");
            pause(100);
            String title = title();
            expect(!title.equals("Shop") || !page().equals(start), "\"" + name + "\" opens nothing");
            found.append(name).append(" = ").append(title).append("; ");
            if (title.equals("Search the shop")) {
                close();
                open("shop");
                continue;
            }
            click(45, 0, "PICKUP");
            pause(100);
            boolean back = title().equals("Shop");
            expect(back && page().equals(start), "the door of \"" + name + "\" does not lead back to the start page, but to " + title());
            if (!back || !page().equals(start)) {
                close();
                open("shop");
            }
        }
        System.out.println("PLAYTEST buttons: " + found);
        // Pages of a long category
        click(19, 0, "PICKUP");
        click(10, 0, "PICKUP");
        String first = page();
        click(50, 0, "PICKUP");
        String second = page();
        expect(!first.equals(second), "the arrow turns the page");
        click(48, 0, "PICKUP");
        expect(page().equals(first), "and back");
        click(48, 0, "PICKUP");
        expect(page().equals(first), "there is nothing before the first page");
        for (int i = 0; i < 12; i++) {
            click(50, 0, "PICKUP");
        }
        expect(lore(button(48)).matches(".*page (\\d+) of \\1$"), "the last page is the last: " + lore(button(48)));
        close();
    }

    private void searching() throws Exception {
        String[] queries = {"a", "\"", "'", "%s", "%s %d %n", "\\", "[a-z", "(", "*", ".*", "$1", "\u00fc\u00f6\u00e4 \u010d\u0107\u017e", "\ud83d\ude00", "  stone  ", "_", "__", "minecraft:stone",
            "STONE", "stone stone", "\u00a7ared", "x".repeat(250), "potion", "splash", "arrow", "of", "tipped arrow of poison", "lingering"};
        for (String query : queries) {
            String answer = say("shop " + query);
            String title = onServer(() -> player().containerMenu == player().inventoryMenu ? "" : "open");
            expect(answer.isEmpty() && title.equals("open"), "/shop " + query + " answers \"" + answer + "\", window: " + title);
            settle();
            page();
        }
        close();
        open("shop STONE  bricks");
        expect(button(0).getItem() == Items.STONE_BRICKS, "capital letters and spaces do not matter");
        close();
        open("shop no such thing");
        expect(lore(button(49)).contains("Nothing found"), "nothing is found: " + lore(button(49)));
        click(0, 0, "PICKUP");
        click(48, 0, "PICKUP");
        click(50, 0, "PICKUP");
        click(45, 0, "PICKUP");
        expect(button(19).getHoverName().getString().equals("Blocks & Materials"), "back to the start");

        // The field where one types, with nothing, spaces and odd letters
        for (String text : new String[] {"", "   ", "\"%s\u00fc\\", "Oak STAIRS"}) {
            click(45, 0, "PICKUP");
            waitFor("the text field", 5, () -> title().equals("Search the shop"));
            onClient(() -> {
                client.player.connection.send(new net.minecraft.network.protocol.game.ServerboundRenameItemPacket(text));
                return null;
            });
            settle();
            click(2, 0, "PICKUP");
            waitFor("the shop after \"" + text + "\"", 5, () -> title().equals("Shop"));
            expect(count(null) == 0, "the name tags stay in the window");
            if (text.startsWith("Oak")) {
                expect(button(0).getItem() == Items.OAK_STAIRS, "typed words are found");
            }
            click(45, 0, "PICKUP");
        }
        close();
    }

    // --- 1.02

    private static ItemStack with(Item item, java.util.function.Consumer<ItemStack> change) {
        ItemStack stack = new ItemStack(item);
        change.accept(stack);
        return stack;
    }

    /** Things the shop takes, and things it must not take because something would be lost. */
    private void sellable() throws Exception {
        Map<String, ItemStack> no = new HashMap<>();
        ItemContainerContents things = ItemContainerContents.fromItems(NonNullList.of(ItemStack.EMPTY, new ItemStack(Items.DIAMOND, 3)));
        for (Item item : new Item[] {Items.SHULKER_BOX, ShopCheats.item("white_shulker_box"), Items.CHEST, Items.BARREL, Items.FURNACE, Items.DECORATED_POT, Items.CHISELED_BOOKSHELF}) {
            no.put(item + " with diamonds", with(item, stack -> stack.set(DataComponents.CONTAINER, things)));
        }
        no.put("bundle", with(Items.BUNDLE, stack -> stack.set(DataComponents.BUNDLE_CONTENTS, new BundleContents(List.of(new ItemStackTemplate(Items.DIAMOND))))));
        no.put("super tool", onServer(() -> new betterminecraft.tools.SuperTool(betterminecraft.tools.SuperTool.Kind.AXE, 1).create(player())));
        no.put("a cube with a block", with(ShopCheats.item("sulfur_cube_bucket"), stack -> stack.set(DataComponents.SULFUR_CUBE_CONTENT,
            net.minecraft.world.item.component.SulfurCubeContent.ofNonEmpty(new ItemStack(Items.DIAMOND_BLOCK)))));
        no.put("air", ItemStack.EMPTY);
        no.put("bedrock", new ItemStack(Items.BEDROCK));
        no.put("teleporter", PowerItems.create(Machine.TELEPORTER, 0));
        no.put("portable battery", PowerItems.createPortable(100));
        no.forEach((name, stack) -> expect(!ShopCheats.canSell(stack), "the shop takes " + name));

        for (Item item : new Item[] {Items.SHULKER_BOX, Items.CHEST, Items.BARREL}) {
            expect(ShopCheats.isPlain(with(item, stack -> stack.set(DataComponents.CONTAINER, ItemContainerContents.EMPTY))), "an empty " + item + " is like a new one");
        }
        expect(ShopCheats.isPlain(with(Items.BUNDLE, stack -> stack.set(DataComponents.BUNDLE_CONTENTS, BundleContents.EMPTY))), "an empty bundle is like a new one");

        // A right-click with Shift in the shop leaves the special ones alone
        ItemStack worn = with(Items.DIAMOND_PICKAXE, stack -> stack.setDamageValue(500));
        ItemStack enchanted = onServer(() -> {
            ItemStack stack = new ItemStack(Items.DIAMOND_PICKAXE);
            betterminecraft.tools.Enchants.set(player(), stack, "unbreaking", 1);
            return stack;
        });
        put(1, new ItemStack(Items.DIAMOND_PICKAXE));
        put(2, worn);
        put(3, enchanted);
        put(4, named(new ItemStack(Items.DIAMOND_PICKAXE)));
        put(40, new ItemStack(Items.DIAMOND_PICKAXE)); // in the other hand
        open("shop diamond pickaxe");
        long before = balance();
        long one = onServer(() -> ShopCheats.worth(player(), server(), economy(), new ItemStack(Items.DIAMOND_PICKAXE)));
        click(0, 1, "QUICK_MOVE");
        expect(count(Items.DIAMOND_PICKAXE) == 3 && balance() == before + one, "only the plain one of the inventory is sold");
        click(0, 1, "PICKUP");
        expect(count(Items.DIAMOND_PICKAXE) == 3 && balance() == before + one, "and then none");
        expect(onServer(() -> Compat.inventory(player()).getItem(40).getItem()) == Items.DIAMOND_PICKAXE, "what is in the other hand stays");
        close();
        put(40, ItemStack.EMPTY);
        put(39, new ItemStack(Items.DIAMOND_HELMET));
        open("shop diamond helmet");
        click(0, 1, "QUICK_MOVE");
        close();
        expect(onServer(() -> Compat.inventory(player()).getItem(39).getItem()) == Items.DIAMOND_HELMET, "and so does what is worn");
        put(39, ItemStack.EMPTY);
    }

    // --- 1.05

    private void selling() throws Exception {
        clear();
        sweep();
        ItemStack box = with(Items.SHULKER_BOX, stack -> stack.set(DataComponents.CONTAINER,
            ItemContainerContents.fromItems(NonNullList.of(ItemStack.EMPTY, new ItemStack(Items.DIAMOND, 3)))));
        put(9, new ItemStack(Items.COBBLESTONE, 64));
        put(10, box);
        put(11, new ItemStack(Items.GOLD_INGOT, 10));
        long before = balance();
        open("sell");
        // Dragging over the goods and the buttons, 54 is the first slot of the inventory
        click(54, 0, "PICKUP");
        click(-999, 0, "QUICK_CRAFT");
        for (int slot : new int[] {40, 41, 44, 45, 46, 49, 53}) {
            click(slot, 1, "QUICK_CRAFT");
        }
        click(-999, 2, "QUICK_CRAFT");
        settle();
        int inWindow = onServer(() -> {
            int sum = 0;
            for (int i = 0; i < 45; i++) {
                ItemStack stack = player().containerMenu.getItems().get(i);
                sum += stack.getItem() == Items.COBBLESTONE ? stack.getCount() : 0;
            }
            return sum + player().containerMenu.getCarried().getCount();
        });
        expect(inWindow == 64, "dragging keeps all 64: " + inWindow);
        click(0, 0, "PICKUP"); // puts down what is left in the hand
        // A box with something inside goes in by hand only, is refused, and comes back
        click(55, 0, "QUICK_MOVE");
        expect(count(Items.SHULKER_BOX) == 1, "Shift does not move a filled box");
        click(55, 0, "PICKUP");
        click(10, 0, "PICKUP");
        expect(lore(button(49)).contains("1 stacks cannot be sold") || lore(button(49)).contains("cannot be sold"), "the window warns: " + lore(button(49)));
        // Number keys, the drop key and a double click
        click(12, 0, "SWAP");
        put(3, new ItemStack(Items.GOLD_INGOT, 5));
        click(12, 3, "SWAP");
        expect(button(12).getItem() == Items.GOLD_INGOT, "the number keys work");
        click(49, 3, "SWAP");
        click(47, 3, "SWAP");
        click(12, 0, "PICKUP");
        click(12, 0, "PICKUP_ALL");
        expect(onServer(() -> player().containerMenu.getCarried().getCount()) == 15, "a double click collects from the window and the inventory");
        click(12, 0, "PICKUP");
        click(12, 0, "THROW");
        expect(lyingAround() == 1, "the drop key drops one");
        sweep();
        expect(balance() == before, "nothing is sold yet");
        click(49, 0, "PICKUP");
        long paid = onServer(() -> ShopCheats.worth(player(), server(), economy(), new ItemStack(Items.COBBLESTONE, 64))
            + ShopCheats.worth(player(), server(), economy(), new ItemStack(Items.GOLD_INGOT, 14)));
        expect(Math.abs(balance() - before - paid) <= 5, "all that is in the window is sold: " + (balance() - before) + ", not " + paid);
        close();
        expect(count(Items.SHULKER_BOX) == 1 && count(null) == 1, "the box is back, and nothing else");
        expect(onServer(() -> {
            for (int i = 0; i < 36; i++) {
                ItemStack stack = Compat.inventory(player()).getItem(i);
                if (stack.getItem() == Items.SHULKER_BOX) {
                    return stack.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).nonEmptyItemCopyStream().mapToInt(ItemStack::getCount).sum() == 3;
                }
            }
            return false;
        }), "with everything inside");

        // Forty-five stacks and more
        fill(new ItemStack(Items.COBBLESTONE, 64));
        open("sell");
        click(47, 0, "PICKUP");
        for (int i = 0; i < 9; i++) {
            click(HOTBAR + i, 0, "QUICK_MOVE");
        }
        onServer(() -> {
            for (int i = 0; i < 36; i++) {
                Compat.inventory(player()).setItem(i, new ItemStack(Items.DIRT, 64));
            }
            return null;
        });
        settle();
        click(47, 0, "PICKUP");
        click(54, 0, "QUICK_MOVE");
        expect(onServer(() -> player().containerMenu.getItems().subList(0, 45).stream().mapToInt(ItemStack::getCount).sum()) == 45 * 64, "the window is full");
        expect(count(Items.DIRT) == 27 * 64, "and takes no more: " + count(Items.DIRT));
        // Back into an inventory that has no room any more: first the extra slots, then the ground
        onServer(() -> {
            for (int i = 0; i < 36; i++) {
                Compat.inventory(player()).setItem(i, new ItemStack(Items.DIRT, 64));
            }
            extra().clearContent();
            return null;
        });
        settle();
        close();
        int kept = countAll(Items.COBBLESTONE) + countAll(Items.DIRT);
        expect(kept + lyingAround() == (36 + 45) * 64, "nothing is lost when there is no room: " + kept + " and " + lyingAround() + " on the ground");
        expect(onServer(() -> extra().getItems().stream().mapToInt(ItemStack::getCount).sum()) == onServer(() -> extra().size()) * 64,
            "the extra slots are filled before anything falls on the ground");
        onServer(() -> {
            extra().clearContent();
            return null;
        });
        sweep();
        clear();
    }

    // --- 1.06

    private void sellingByHand() throws Exception {
        select(0);
        clear();
        expectAnswer("sell hand", "You are not holding anything");
        for (ItemStack stack : new ItemStack[] {new ItemStack(Items.BEDROCK), PowerItems.createPortable(5),
            with(Items.BARREL, s -> s.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(NonNullList.of(ItemStack.EMPTY, new ItemStack(Items.DIRT))))),
            onServer(() -> new betterminecraft.tools.SuperTool(betterminecraft.tools.SuperTool.Kind.PICKAXE, 5).create(player()))}) {
            put(0, stack);
            long before = balance();
            expectAnswer("sell hand", "The shop does not buy this item");
            expect(count(null) == 1 && balance() == before, "it stays in the hand: " + stack);
        }
        put(0, with(Items.IRON_SWORD, stack -> stack.setDamageValue(stack.getMaxDamage() - 1)));
        long before = balance();
        String answer = say("sell hand");
        expect(count(null) == 0 && balance() - before < 100 && balance() >= before, "a sword that is nearly broken is nearly worthless: " + answer);
        expectAnswer("sell", "");
        expectAnswer("sell something", "Incorrect argument");
    }

    // --- 1.07

    private void onePrice() throws Exception {
        List<String> goods = new ArrayList<>(List.of("iron_ingot", "cobblestone"));
        onServer(() -> {
            economy().demands(now()).forEach(price -> goods.add(price.item));
            return null;
        });
        for (String name : goods) {
            Item item = ShopCheats.item(name);
            int stack = Math.min(16, new ItemStack(item).getMaxStackSize());
            long expected = onServer(() -> ShopCheats.worth(player(), server(), economy(), new ItemStack(item, stack)));
            long[] paid = new long[3];
            clear();
            put(0, new ItemStack(item, stack));
            open("shop " + name.replace('_', ' '));
            String shown = lore(button(0));
            long before = balance();
            click(0, 1, "QUICK_MOVE");
            paid[0] = balance() - before;
            close();
            put(0, new ItemStack(item, stack));
            open("sell");
            click(HOTBAR, 0, "QUICK_MOVE");
            before = balance();
            click(49, 0, "PICKUP");
            paid[1] = balance() - before;
            close();
            select(0);
            put(0, new ItemStack(item, stack));
            before = balance();
            say("sell hand");
            paid[2] = balance() - before;
            expect(paid[0] == expected && paid[1] == expected && paid[2] == expected, name + " pays " + expected + " but " + java.util.Arrays.toString(paid));
            long single = onServer(() -> ShopCheats.worth(player(), server(), economy(), new ItemStack(item)));
            expect(shown.contains("Sell: " + Money.format(single)), "the shop shows that price: " + shown);
            expect(shown.contains("In demand today") == !(name.equals("iron_ingot") || name.equals("cobblestone")) || goods.indexOf(name) < 2, name + " is in demand: " + shown);
        }
        // The time of day has nothing to do with it
        String before = onServer(() -> economy().demands(now()).stream().map(price -> price.item).toList().toString());
        console("time set 0");
        console("time add 500000");
        console("time set night");
        expect(before.equals(onServer(() -> economy().demands(now()).stream().map(price -> price.item).toList().toString())), "/time changes no demand");
        console("time set day");
    }

    // --- 1.08

    private void allPotions() throws Exception {
        money(1_000_000_000_00L);
        failed.addAll(onServer(() -> ShopCheats.potions(player(), server(), economy())));
        long cents = onServer(() -> betterminecraft.shop.Potions.all(server()).get(0).cents);
        fill(new ItemStack(Items.DIRT, 64));
        open("shop potion");
        long before = balance();
        click(0, 0, "PICKUP");
        expect(balance() == before && lyingAround() == 0, "no potion without room");
        for (int i = 0; i < 7; i++) {
            put(i, ItemStack.EMPTY);
        }
        click(0, 0, "QUICK_MOVE");
        expect(balance() == before && count(Items.POTION) == 0, "eight potions need eight free slots");
        put(7, ItemStack.EMPTY);
        click(0, 0, "QUICK_MOVE");
        expect(balance() == before - 8 * cents && count(Items.POTION) == 8, "and now they fit");
        clear();
        money(cents - 1);
        click(0, 0, "PICKUP");
        expect(balance() == cents - 1 && count(null) == 0, "a cent too little");
        close();
        money(1_000_000_00);
        open("shop arrow of poison");
        expect(onServer(() -> player().containerMenu.getItems().get(0).getItem()) == Items.TIPPED_ARROW, "arrows are found: " + button(0));
        click(0, 0, "QUICK_MOVE");
        expect(count(Items.TIPPED_ARROW) == 64, "eight times eight arrows");
        close();
    }

    // --- 1.10

    private void loanCommands() throws Exception {
        money(100_00);
        expectAnswer("loan repay 100", "You have no debt");
        expectAnswer("loan repay all", "You have no debt");
        for (String wrong : new String[] {"abc", "-5", "1e9", "1.234", "5 000 10 7 1", "$", ",", ".5", "5.", "NaN", "0x10", "9999999999", "\u0665", "all all all all"}) {
            for (String what : new String[] {"borrow", "repay"}) {
                String answer = say("loan " + what + " " + wrong);
                expect(debt() == 0 && balance() == 100_00, "/loan " + what + " " + wrong + " did something");
                expect(answer.startsWith("Type an amount") || answer.startsWith("You can repay in") || answer.startsWith("You can pay every"), "/loan " + what + " " + wrong + ": " + answer);
            }
        }
        for (String zero : new String[] {"0", "0.00", "$0"}) {
            expectAnswer("loan borrow " + zero, "Type an amount");
            expectAnswer("loan repay " + zero, "Type an amount");
        }
        expectAnswer("loan borrow 999999999", "You can borrow at most $10,000.00");
        expectAnswer("loan borrow 10000.01", "You can borrow at most");
        expectAnswer("loan borrow 5000 4", "You can repay in 3, 5, 7 or 10");
        expectAnswer("loan borrow 5000 10 2", "You can pay every 1, 3 or 7");
        expectAnswer("loan borrow 5000 10 monthly", "You can pay every 1, 3 or 7");
        expectAnswer("loan borrow", "Unknown or incomplete");
        expect(debt() == 0, "still no loan");

        for (int count : Economy.INSTALLMENTS) {
            for (String every : new String[] {"1", "3", "7", "daily", "weekly"}) {
                String answer = say("loan borrow 1,234.56 " + count + " " + every);
                int days = every.equals("daily") ? 1 : every.equals("weekly") ? 7 : Integer.parseInt(every);
                expect(debt() == 1_234_56 + Economy.cost(1_234_56, count, days) && balance() == 100_00 + 1_234_56, count + " " + every + ": " + answer);
                expectAnswer("loan borrow 1", "Repay your loan first");
                money(50_000_00);
                expectAnswer("loan repay all", "You are free of debt");
                money(100_00);
            }
        }
        say("loan borrow all");
        expect(debt() > 10_000_00 && balance() == 10_100_00, "all of it");
        long before = debt();
        expectAnswer("loan repay 0.01", "Repaid $0.01");
        expect(debt() == before - 1, "a single cent");
        money(50);
        expectAnswer("loan repay 5000", "You do not have that much money");
        expectAnswer("loan repay all", "Repaid $0.50");
        expectAnswer("loan repay all", "You do not have any money");
        expect(balance() == 0, "nothing below zero");
        expectAnswer("balance", "Debt: ");
        money(20_000_00);
        expectAnswer("loan repay 999999", "You are free of debt");
        expect(debt() == 0 && balance() > 9_000_00, "no more than the debt");
    }

    // --- 1.12

    private void loanBar() throws Exception {
        onServer(() -> economy().borrow(id(), 5_000_00, 3, 1, now()));
        money(50_000_00);
        waitFor("the bar", 5, this::isTimerShown);
        begin(Mission.Kind.TREASURE);
        face(0.5, 0, 0.5, 0);
        waitFor("the bar of the mission", 5, () -> onServer(() -> BetterMinecraftMod.MISSIONS.isShown(id())));
        pause(1200);
        screenshot("both-bars");
        expect(bars().size() == 2, "both bars are on the screen: " + bars());
        money(10);
        pause(1500);
        expect(bars().stream().anyMatch(text -> text.contains("missing, 10% interest in")), "the bar warns: " + bars());
        screenshot("both-bars-red");
        rejoin();
        waitFor("the bar after joining again", 5, this::isTimerShown);
        pause(1500);
        expect(bars().size() == 2, "both are there after joining again, once: " + bars());
        onServer(() -> {
            economy().switchTimer(id());
            return null;
        });
        waitFor("the bar to hide", 5, () -> !isTimerShown());
        pause(500);
        expect(bars().size() == 1, "only the mission is left: " + bars());
        onServer(() -> {
            economy().switchTimer(id());
            return null;
        });
        money(50_000_00);
        say("loan repay all");
        waitFor("the bar to go", 5, () -> !isTimerShown());
        onServer(() -> {
            BetterMinecraftMod.MISSIONS.giveUp(player(), BetterMinecraftMod.missions(server()));
            return null;
        });
        waitFor("the other bar to go", 5, () -> bars().isEmpty());
        // Five minutes before, somebody without the money is told so
        onServer(() -> economy().borrow(id(), 5_000_00, 3, 1, now() - Economy.DAY + 6000 + 40));
        money(1);
        pause(4000);
        expect(chat().contains("The bank wants"), "the bank warns five minutes before");
        money(50_000_00);
        say("loan repay all");
    }

    /** What the bars at the top of the screen say. */
    private List<String> bars() throws Exception {
        return onClient(() -> {
            java.lang.reflect.Field field = net.minecraft.client.gui.components.BossHealthOverlay.class.getDeclaredField("events");
            field.setAccessible(true);
            Map<?, ?> events = (Map<?, ?>) field.get(client.gui.hud.getBossOverlay());
            return events.values().stream().map(event -> ((net.minecraft.world.BossEvent) event).getName().getString()).toList();
        });
    }

    private String chat() throws Exception {
        return new String(Files.readAllBytes(Path.of("logs/latest.log")), StandardCharsets.UTF_8);
    }

    // --- 1.13

    private void exchangeWindow() throws Exception {
        money(3_000_000_00);
        Exchange exchange = BetterMinecraftMod.stocks(server());
        open("stocks");
        for (Exchange.Company company : Exchange.Company.values()) {
            int slot = 18 + company.ordinal();
            expect(button(slot).getHoverName().getString().equals(company.title), company.title + " is there");
            click(slot, 0, "PICKUP");
            int[] amounts = {1, 10, 100};
            for (int i = 0; i < 3 && exchange.isOpen(company); i++) {
                int count = amounts[i];
                int which = i;
                long before = balance();
                onServer(() -> { // both in one moment, so that no price can change between them
                    long cost = exchange.cost(company, count), first = exchange.price(company), then = exchange.priceAfter(company, count);
                    player().containerMenu.clicked(36 + which, 0, net.minecraft.world.inventory.ContainerInput.PICKUP, player());
                    expect(exchange.shares(id(), company) == count && before - economy().balance(id()) == cost && exchange.price(company) == then && then >= first, company + ": buys " + count);
                    player().containerMenu.clicked(41 + which, 0, net.minecraft.world.inventory.ContainerInput.PICKUP, player());
                    long lost = before - economy().balance(id());
                    expect(exchange.shares(id(), company) == 0 && lost >= 0.0199 * exchange.price(company) * count, company + ": " + count + " cost " + lost);
                    expect(Math.abs(exchange.price(company) - first) <= 1, company + ": the price is back at " + first);
                    return null;
                });
            }
            click(45, 0, "PICKUP");
        }
        click(18, 0, "PICKUP");
        money(exchange.cost(Exchange.Company.DEEPSLATE, 1) - 1);
        click(39, 0, "PICKUP");
        expect(exchange.shares(id(), Exchange.Company.DEEPSLATE) == 0 && lore(button(49)).contains("You need"), "nobody buys without money: " + lore(button(49)));
        click(44, 0, "PICKUP");
        expect(lore(button(49)).contains("You have no shares"), "or sells what is not there: " + lore(button(49)));
        money(100_000_000_00L);
        click(39, 0, "PICKUP");
        expect(exchange.shares(id(), Exchange.Company.DEEPSLATE) == Exchange.MOST_SHARES, "as many as allowed");
        expect(lore(button(40)).contains("Buying 1,000 shares lifts the price by 1.0%"), "what a purchase does: " + lore(button(40)));
        expect(lore(button(44)).contains("The price goes to") && lore(button(44)).contains("(-9.5%)"), "what the sale of all does: " + lore(button(44)));
        click(36, 0, "PICKUP");
        expect(lore(button(49)).contains("Nobody may own more than 10,000"), "and no more: " + lore(button(49)));
        for (int i = 0; i < 9; i++) {
            click(50, 0, "PICKUP");
        }
        expect(button(40).getHoverName().getString().equals(Exchange.Company.DEEPSLATE.title), "nine arrows lead back to the first company: " + button(40).getHoverName().getString());
        screenshot("stocks-most");
        click(44, 0, "PICKUP");
        expect(exchange.shares(id(), Exchange.Company.DEEPSLATE) == 0, "all sold");
        close();
        // Shares from before 1.17 are paid back, once, while the player is there to read it
        money(5_00);
        onServer(() -> {
            java.lang.reflect.Field refunds = Exchange.class.getDeclaredField("refunds");
            refunds.setAccessible(true);
            @SuppressWarnings("unchecked")
            Map<java.util.UUID, Long> all = (Map<java.util.UUID, Long>) refunds.get(exchange);
            all.put(id(), 74_184_50L);
            return null;
        });
        waitFor("the old shares to be paid back", 10, () -> balance() == 74_189_50L);
        waitFor("the message about it", 10, () -> chat().contains("You got $74,184.50 back for your old shares"));
        pause(1500);
        expect(balance() == 74_189_50L, "only once: " + balance());
    }

    // --- 1.14

    private void longHistory() throws Exception {
        onServer(() -> {
            for (int i = 0; i < 500; i++) {
                if (i % 3 == 0) {
                    economy().earn(id(), 1000 + i, "Test " + i, "diamond");
                } else {
                    economy().pay(id(), 1 + i, 1 + i % 80, "Bought # x Test " + i, i % 5 == 0 ? "nothing" : "dirt");
                }
            }
            return null;
        });
        open("history");
        expect(lore(button(48)).isEmpty() && lore(button(50)).contains("Page 1 of 10"), "ten pages: " + lore(button(50)));
        expect(lore(button(0)).startsWith("Bought 20 x Test 499"), "the newest comes first: " + lore(button(0)));
        for (int i = 0; i < 12; i++) {
            click(50, 0, "PICKUP");
        }
        expect(lore(button(48)).contains("Page 10 of 10") && lore(button(0)).contains("Test 94"), "the last page: " + lore(button(48)) + ", " + lore(button(0)));
        screenshot("history-last");
        click(47, 0, "PICKUP");
        expect(lore(button(50)).contains("Page 1 of 4") && lore(button(0)).startsWith("Test 498"), "what was earned: " + lore(button(50)) + ", " + lore(button(0)));
        click(47, 0, "PICKUP");
        expect(lore(button(50)).contains("Page 1 of 7") && lore(button(0)).contains("Test 499"), "what was spent: " + lore(button(50)) + ", " + lore(button(0)));
        click(47, 0, "PICKUP");
        close();
        List<History.Entry> all = onServer(() -> economy().history().of(id()));
        expect(all.size() == 450, "450 entries");
    }

    private int entries;

    /** Does something, and compares the entries that it leaves behind, newest first, with these texts and with the balance. */
    private void leaves(Step step, String... texts) throws Exception {
        String between = "Between " + ++entries;
        onServer(() -> economy().earn(id(), 1, between, "paper"));
        long before = balance();
        step.run();
        pause(100);
        onServer(() -> {
            List<History.Entry> added = new ArrayList<>(economy().history().of(id()));
            added = added.subList(0, added.stream().map(History.Entry::text).toList().indexOf(between));
            String said = added.stream().map(History.Entry::text).collect(Collectors.joining(" / "));
            System.out.println("PLAYTEST history: " + said);
            expect(said.equals(String.join(" / ", texts)), "the history says \"" + said + "\" and not \"" + String.join(" / ", texts) + "\"");
            expect(added.stream().mapToLong(entry -> entry.cents).sum() == economy().balance(id()) - before && (added.isEmpty() || added.get(0).balance == economy().balance(id())),
                said + ": not what the balance did");
            for (History.Entry entry : added) {
                expect(entry.cents != 0 && betterminecraft.shop.Goods.item(entry.icon) != null, said + ": no picture for " + entry.icon);
            }
            return null;
        });
    }

    /** Clicks a slot of the open window on the server, with empty hands. */
    private void press(int slot) {
        Compat.inventory(player()).clearContent();
        player().containerMenu.clicked(slot, 0, net.minecraft.world.inventory.ContainerInput.PICKUP, player());
    }

    /** Clicks everything between two slots, and compares what is bought with the name of the button. Returns how many things were bought. */
    private int buyAll(int from, int to, boolean inside) throws Exception {
        return onServer(() -> {
            int bought = 0;
            for (int slot = from; slot < to; slot++) {
                ItemStack button = player().containerMenu.getItems().get(slot).copy();
                if (button.isEmpty() || Compat.id(button.getItem()).endsWith("glass_pane")) {
                    continue;
                }
                String between = "Between " + ++entries;
                economy().earn(id(), 1, between, "paper");
                long before = economy().balance(id());
                press(slot);
                History.Entry entry = economy().history().of(id()).get(0);
                if (entry.text().equals(between) && inside) { // the kinds of this piece are shown now
                    int first = 18;
                    while (player().containerMenu.getItems().get(first).isEmpty() || Compat.id(player().containerMenu.getItems().get(first).getItem()).endsWith("glass_pane")) {
                        first++;
                    }
                    button = player().containerMenu.getItems().get(first).copy();
                    press(first);
                    entry = economy().history().of(id()).get(0);
                    press(45);
                }
                String name = button.getHoverName().getString().replace("16 Electric Arrows", "Electric Arrow");
                int count = Math.max(1, button.getCount());
                expect(entry.text().equals("Bought " + count + " x " + name) || entry.text().equals("Blueprint: " + name), "\"" + name + "\" is in the history as \"" + entry.text() + "\"");
                expect(entry.cents < 0 && entry.cents == economy().balance(id()) - before, name + ": " + entry.cents + " is not what was paid");
                expect(betterminecraft.shop.Goods.item(entry.icon) != null, name + ": no picture for " + entry.icon);
                bought++;
            }
            return bought;
        });
    }

    /** Every source of money, each in the way a player uses it. */
    private void sources() throws Exception {
        platformAgain();
        money(1_000_000_000_00L);
        // The shop
        open("shop ender pearl");
        leaves(() -> click(0, 0, "PICKUP"), "Bought 1 x Ender Pearl");
        leaves(() -> click(0, 0, "QUICK_MOVE"), "Bought 16 x Ender Pearl");
        leaves(() -> click(0, 1, "PICKUP"), "Sold 1 x Ender Pearl");
        close();
        clear();
        select(0);
        put(0, new ItemStack(Items.IRON_INGOT, 5));
        leaves(() -> say("sell hand"), "Sold 5 x Iron Ingot");
        open("sell");
        onServer(() -> {
            player().containerMenu.getSlot(0).set(new ItemStack(Items.GOLD_INGOT, 3));
            player().containerMenu.getSlot(1).set(new ItemStack(Items.GOLD_INGOT, 4));
            return null;
        });
        leaves(() -> click(49, 0, "PICKUP"), "Sold 7 x Gold Ingot");
        close();
        clear();
        open("shop");
        leaves(() -> click(50, 0, "PICKUP"), "Bought the Handbook");
        // Everything in the electricity part
        click(25, 0, "PICKUP");
        click(19, 0, "PICKUP");
        waitFor("the electricity page", 10, () -> title().equals("Electricity"));
        int bought = 0;
        for (int section = 0; section < 7; section++) {
            int tab = section;
            onServer(() -> {
                press(tab);
                return null;
            });
            bought += buyAll(18, 45, false);
        }
        leaves(() -> onServer(() -> {
            press(8);
            return null;
        }), "Bought 1 x " + ShopCheats.handbook().getHoverName().getString());
        System.out.println("PLAYTEST " + bought + " things for electricity");
        expect(bought > 40, "only " + bought + " things for electricity");
        close();
        // Furniture, paintings and flags
        open("shop");
        click(23, 0, "PICKUP");
        click(19, 0, "PICKUP");
        waitFor("the furniture store", 10, () -> title().equals("Furniture Store"));
        bought = 0;
        for (int section = 0; section < 6; section++) {
            int tab = section;
            onServer(() -> {
                press(tab);
                return null;
            });
            bought += buyAll(18, 45, true);
        }
        System.out.println("PLAYTEST " + bought + " things for the home");
        expect(bought > 40, "only " + bought + " things for the home");
        close();
        // Potions
        open("shop");
        click(21, 0, "PICKUP");
        click(29, 0, "PICKUP");
        waitFor("the potions", 10, () -> !title().equals("Shop"));
        expect(buyAll(0, 45, false) > 10, "potions");
        close();
        clear();
        // Super tools
        open("shop");
        click(21, 0, "PICKUP");
        click(31, 0, "PICKUP");
        waitFor("the tools page", 10, () -> title().equals("Super Tools"));
        leaves(() -> click(21, 0, "PICKUP"), "Super tool");
        waitFor("the upgrade window", 10, () -> title().equals("Upgrade"));
        String level = button(9).getHoverName().getString();
        leaves(() -> click(9, 0, "PICKUP"), "Enchantment: Efficiency VI");
        System.out.println("PLAYTEST the button was " + level + " and is " + button(9).getHoverName().getString());
        close();
        onServer(() -> {
            held().setDamageValue(500);
            return null;
        });
        leaves(() -> say("repair"), "Repaired a super tool");
        clear();
        // Extra slots
        int columns = onServer(() -> extra().columns());
        open("shop");
        click(21, 0, "PICKUP");
        click(33, 0, "PICKUP");
        waitFor("the page", 10, () -> title().equals("Extra Inventory"));
        leaves(() -> click(19 + columns, 0, "PICKUP"), "Extra Inventory, column " + (columns + 1));
        close();
        // Shares
        Exchange exchange = BetterMinecraftMod.stocks(server());
        open("stocks");
        int index = 0;
        while (!exchange.isOpen(Exchange.Company.values()[index])) {
            index++;
        }
        Exchange.Company company = Exchange.Company.values()[index];
        click(18 + index, 0, "PICKUP");
        leaves(() -> click(37, 0, "PICKUP"), "Bought 10 x " + company.title);
        leaves(() -> click(41, 0, "PICKUP"), "Sold 1 x " + company.title);
        close();
        // The bank
        leaves(() -> say("loan borrow 5000"), "Borrowed from the bank");
        leaves(() -> say("loan repay 100"), "Repaid the loan");
        leaves(() -> say("loan repay all"), "Repaid the loan");
        leaves(() -> {
            borrowADayAgo(false);
            waitFor("the installment", 5, () -> debt() < 8_400_00);
        }, "Loan installment", "Borrowed from the bank");
        say("loan repay all");
        money(0);
        leaves(() -> {
            onServer(() -> {
                economy().borrow(id(), 5_000_00, 5, 1, now() - Economy.DAY);
                return economy().pay(id(), economy().balance(id()) - 12_34, "Test", "paper");
            });
            waitFor("the interest", 5, () -> onServer(() -> economy().overdue(id())) > 0);
        }, "Part of a loan installment, all you had", "Test", "Borrowed from the bank");
        put(0, new ItemStack(Items.DIAMOND, 3));
        select(0);
        leaves(() -> say("sell hand"), "Half goes to the bank, the loan is overdue", "Sold 3 x Diamond");
        money(1_000_000_00);
        say("loan repay all");
        // Work, with a new level
        become(Career.MINER, 1);
        onServer(() -> {
            while (Career.progress(careers().work(id(), Career.MINER)) < 0.99) {
                careers().earn(id(), Career.MINER, 10);
            }
            return null;
        });
        put(0, new ItemStack(Items.NETHERITE_PICKAXE));
        leaves(() -> {
            onServer(() -> {
                for (int i = 0; i < 12; i++) {
                    set(lab.offset(2, 1, 2), Blocks.DEEPSLATE_DIAMOND_ORE.defaultBlockState());
                    if (careers().level(id(), Career.MINER) == 1) {
                        player().gameMode.destroyBlock(lab.offset(2, 1, 2));
                    }
                }
                set(lab.offset(2, 1, 2), Blocks.AIR.defaultBlockState());
                return null;
            });
            pause(2200);
        }, "Level 2 as a miner", "Work as a miner");
        sweep();
        clear();
        // Electricity
        BlockPos battery = place(Machine.LARGE_BATTERY, 3, 0, -3, 100_000);
        BlockPos seller = place(Machine.SELLER, 4, 0, -3, 0);
        openMachine(seller);
        click(22, 0, "PICKUP"); // everything, and not only the surplus
        close();
        leaves(() -> waitFor("the sale", 30, () -> onServer(() -> economy().history().of(id()).get(0).text().startsWith("Sold"))), "Sold electricity");
        onServer(() -> {
            set(seller, Blocks.AIR.defaultBlockState());
            set(battery, Blocks.AIR.defaultBlockState());
            return null;
        });
        material();
        // Trips
        say("sethome");
        int homes = BetterMinecraftMod.homes(server()).bought(id());
        open("homes");
        leaves(() -> click(18 + homes, 0, "PICKUP"), "Home number " + (homes + 1));
        close();
        face(3.5, 0, 3.5, 0);
        ticks(5);
        leaves(() -> travel("home"), "Trip to home");
        kill();
        respawn();
        leaves(() -> travel("back"), "Back to where you died");
        // Dividends: five days of the exchange at once
        onServer(() -> exchange.shares(id(), company) > 0 ? null : exchange.cost(company, 1));
        leaves(() -> onServer(() -> {
            for (int i = 1; i < 200 && economy().history().of(id()).get(0).text().startsWith("Between"); i++) {
                exchange.tick(now() + i * Economy.DAY / 4, economy());
            }
            return null;
        }), "Dividends for your shares");
        // A mission
        Mission treasure = begin(Mission.Kind.TREASURE);
        for (int step = 1; step <= betterminecraft.jobs.JobCheats.steps(treasure); step++) {
            pause(700);
            goTo(betterminecraft.jobs.JobCheats.x(treasure) + (step == betterminecraft.jobs.JobCheats.steps(treasure) ? 9 : 0), betterminecraft.jobs.JobCheats.z(treasure));
            waitForStep(treasure, step);
        }
        leaves(() -> {
            beat(treasure);
            onServer(() -> {
                BlockPos chest = betterminecraft.jobs.JobCheats.chest(treasure);
                Compat.teleport(player(), level(), chest.getX() + 0.5, Compat.ground(level(), chest.getX(), chest.getZ()), chest.getZ() + 0.5);
                ((net.minecraft.world.level.block.entity.ChestBlockEntity) level().getBlockEntity(chest)).unpackLootTable(player());
                return null;
            });
            waitFor("the treasure", 10, () -> !hasMission());
        }, "Mission done: " + treasure.title());
        open("history");
        screenshot("history-sources");
        close();
        platformAgain();
        sweep();
    }

    /** The material for a building whose file has a # in its name. */
    private void material() throws Exception {
        Path file = betterminecraft.blueprint.Library.folder().resolve("Shed #2.nbt");
        Files.createDirectories(file.getParent());
        betterminecraft.blueprint.Blueprint shed = new betterminecraft.blueprint.Blueprint(3, 1, 3);
        for (int i = 0; i < 9; i++) {
            shed.set(i % 3, 0, i / 3, Blocks.STONE.defaultBlockState());
        }
        betterminecraft.blueprint.BlueprintFiles.write(shed, file);
        BlockPos station = place(Machine.BUILDER, 3, 0, 3, 0);
        set0(4, 0, 3, Blocks.BARREL);
        try {
            openMachine(station);
            int slot = 9;
            while (slot < 44 && !button(slot).getHoverName().getString().contains("Shed #2")) {
                slot++;
            }
            click(slot, 0, "PICKUP");
            pause(300);
            click(37, 0, "PICKUP");
            pause(300);
            leaves(() -> click(47, 0, "PICKUP"), "Bought 9 blocks for Shed #2");
            close();
        } finally {
            Files.delete(file);
            set0(4, 0, 3, Blocks.AIR);
            set0(3, 0, 3, Blocks.AIR);
            sweep();
        }
    }

    // --- 1.19

    private void tools() throws Exception {
        select(0);
        money(10_000_000_00L);
        for (ItemStack stack : new ItemStack[] {ItemStack.EMPTY, new ItemStack(Items.DIRT, 64), new ItemStack(Items.BOOK), new ItemStack(Items.ENCHANTED_BOOK), new ItemStack(Items.STONE)}) {
            put(0, stack);
            expectAnswer("upgrade", "Hold the tool, weapon or armor");
            expectAnswer("repair", "Only super tools");
            expect(!isWindowOpen(), "no window for " + stack);
        }
        put(0, new ItemStack(Items.IRON_PICKAXE));
        expectAnswer("repair", "Only super tools");
        ItemStack tool = onServer(() -> new betterminecraft.tools.SuperTool(betterminecraft.tools.SuperTool.Kind.PICKAXE, 5).create(player()));
        put(0, tool);
        expectAnswer("repair", "This tool is not damaged");
        onServer(() -> {
            Compat.inventory(player()).getItem(0).setDamageValue(4000);
            return null;
        });
        long cost = onServer(() -> betterminecraft.tools.SuperTool.of(held()).repairCost(held()));
        money(cost - 1);
        expectAnswer("repair", "You need " + Money.format(cost));
        money(cost);
        expectAnswer("repair", "Repaired for " + Money.format(cost));
        expect(balance() == 0 && onServer(() -> !held().isDamaged()), "with the last cent");

        // The tool leaves while the window is open
        money(10_000_000_00L);
        put(0, new ItemStack(Items.IRON_PICKAXE));
        open("upgrade");
        int efficiency = -1;
        for (int slot = 9; slot < 45; slot++) {
            efficiency = efficiency < 0 && button(slot).getHoverName().getString().startsWith("Efficiency") ? slot : efficiency;
        }
        long before = balance();
        click(efficiency, 0, "PICKUP");
        expect(balance() == before - 100_00 && onServer(() -> betterminecraft.tools.Enchants.get(held()).get("efficiency")) == 1, "the first level costs $100");
        before = balance();
        put(0, new ItemStack(Items.IRON_PICKAXE)); // another one in its place
        click(efficiency, 0, "PICKUP");
        expect(balance() == before && lore(button(49)).contains("The item is gone"), "another tool in its place: " + lore(button(49)));
        expect(onServer(() -> betterminecraft.tools.Enchants.get(held()).isEmpty()), "and gets nothing");
        close();
        open("upgrade");
        onServer(() -> {
            player().drop(true);
            return null;
        });
        click(efficiency, 0, "PICKUP");
        expect(balance() == before, "nothing is bought for a dropped tool");
        close();
        sweep();
    }

    // --- 1.18, 1.20

    private void otherCommands() throws Exception {
        for (String wrong : new String[] {"0", "101", "-1", "1.5", "ten", "1e1", "1000", "999999999999", "5 5", "\u0665"}) {
            expectAnswer("growth " + wrong, "Type a number from 1 to 100");
            expect(Growth.speed() == 1, "/growth " + wrong + " changed something");
        }
        expectAnswer("growth 100", "100 times as fast");
        expectAnswer("growth", "100 times as fast");
        expect(Files.readString(Path.of("config/better-minecraft-mod.properties")).contains("growth=100"), "it is saved");
        expectAnswer("growth 1", "as fast as usual");

        String[] commands = {"shop", "shop diamond", "sell", "sell hand", "loan", "loan borrow 100", "loan repay all", "jobs", "history", "stocks", "homes", "home", "home x", "sethome", "sethome x",
            "delhome x", "back", "growth", "growth 5", "upgrade", "repair", "teleporter 1 1", "balance", "bal"};
        for (String command : commands) {
            String answer = say(command, false);
            expect(answer.contains("A player is required"), "/" + command + " without a player answers \"" + answer + "\"");
        }
        expect(Growth.speed() == 1, "the console cannot change it");
        // A real command block
        onServer(() -> {
            BlockPos pos = lab.offset(5, 0, 5);
            set(pos, Blocks.COMMAND_BLOCK.defaultBlockState());
            net.minecraft.world.level.block.entity.CommandBlockEntity block = (net.minecraft.world.level.block.entity.CommandBlockEntity) level().getBlockEntity(pos);
            block.getCommandBlock().setCommand("execute as @p run balance");
            block.getCommandBlock().performCommand(level());
            String output = block.getCommandBlock().getLastOutput().getString();
            expect(output.contains("Balance: "), "a command block can act for a player: " + output);
            set(pos, Blocks.AIR.defaultBlockState());
            return null;
        });

        // One window after another, without closing
        for (String command : new String[] {"shop", "jobs", "sell", "stocks", "history", "homes", "loan", "shop"}) {
            open(command);
        }
        say("balance");
        expect(isWindowOpen(), "/balance closes no window");
        close();

        // Only watching
        onServer(() -> player().setGameMode(GameType.SPECTATOR));
        pause(500);
        long before = balance();
        for (String command : new String[] {"shop", "jobs", "stocks", "history", "homes", "loan", "sell"}) {
            expect(say(command).isEmpty() && isWindowOpen(), "a spectator can open /" + command);
            settle();
        }
        open("shop dirt");
        click(0, 0, "PICKUP");
        expect(balance() == before && count(null) == 0, "but not buy");
        close();
        onServer(() -> player().setGameMode(GameType.CREATIVE));
        pause(500);
        open("shop dirt");
        click(0, 0, "PICKUP");
        expect(balance() < before && count(Items.DIRT) == 1, "in creative mode the shop works as usual");
        close();
        onServer(() -> player().setGameMode(GameType.SURVIVAL));
        pause(300);
        clear();

        // Dead
        onServer(() -> {
            player().getAbilities().invulnerable = false;
            player().hurtServer(level(), level().damageSources().genericKill(), Float.MAX_VALUE);
            for (String command : commands) {
                if (!command.startsWith("loan borrow") && !command.startsWith("growth")) {
                    say0(command);
                }
            }
            return null;
        });
        waitFor("the death", 10, () -> client.gui.screen() instanceof net.minecraft.client.gui.screens.DeathScreen);
        pause(3500);
        respawn();
        expect(onServer(() -> player().isAlive()), "alive again after all commands while dead");
        onServer(() -> {
            say0("delhome x");
            say0("delhome home");
            return null;
        });
        face(0.5, 0, 0.5, 0);
        pause(1000);
        sweep();
    }

    /** On the server thread. */
    private void say0(String command) {
        server().getCommands().performPrefixedCommand(player().createCommandSourceStack(), command);
    }

    private void respawn() throws Exception {
        onClient(() -> {
            client.player.respawn();
            client.gui.setScreen(null);
            return null;
        });
        waitFor("a new life", 20, () -> client.player.isAlive() && onServer(() -> player().isAlive()));
        expect(onServer(() -> Compat.dimension(level())).equals("minecraft:overworld"), "a new life begins in the overworld");
        onServer(() -> { // away from the water or the monsters of the world, which would end a trip
            for (BlockPos pos : BlockPos.betweenClosed(lab.offset(58, -1, -2), lab.offset(62, -1, 2))) {
                set(pos, Blocks.STONE.defaultBlockState());
            }
            Compat.teleport(player(), level(), lab.getX() + 60.5, lab.getY(), lab.getZ() + 0.5);
            return null;
        });
        pause(1000);
    }

    // --- 1.24

    private static List<Component> flat(Component text) {
        List<Component> parts = new ArrayList<>(List.of(text));
        text.getSiblings().forEach(part -> parts.addAll(flat(part)));
        return parts;
    }

    private void handbook() throws Exception {
        select(0);
        money(1_000_000_00);
        long before = balance();
        open("shop");
        click(50, 0, "PICKUP");
        close();
        expect(before - balance() == betterminecraft.shop.Handbook.CENTS && count(Items.WRITTEN_BOOK) == 1, "the handbook is bought");
        long price = before - balance();
        use();
        waitFor("the book", 5, () -> client.gui.screen() instanceof net.minecraft.client.gui.screens.inventory.BookViewScreen);
        screenshot("handbook");
        int pages = onServer(() -> held().get(DataComponents.WRITTEN_BOOK_CONTENT).pages().size());
        int links = onServer(() -> {
            int found = 0;
            for (net.minecraft.server.network.Filterable<Component> page : held().get(DataComponents.WRITTEN_BOOK_CONTENT).pages()) {
                for (Component part : flat(page.raw())) {
                    if (part.getStyle().getClickEvent() instanceof net.minecraft.network.chat.ClickEvent.ChangePage to) {
                        expect(to.page() >= 1 && to.page() <= pages, "a link to page " + to.page());
                        found++;
                    }
                }
            }
            return found;
        });
        expect(links > 30, links + " links on " + pages + " pages");
        onClient(() -> {
            client.gui.setScreen(null);
            return null;
        });
        before = balance();
        String answer = say("sell hand");
        expect(balance() - before < price, "a handbook sells for " + (balance() - before) + " and costs " + price + ": " + answer);
    }

    // --- 1.15

    private void homeNames() throws Exception {
        money(10_000_000_00L);
        expectAnswer("home", "You have no home yet");
        expectAnswer("home nowhere", "You have no home yet");
        expectAnswer("delhome x", "You have no home called x");
        for (String wrong : new String[] {"a b", "seventeen_letters", "x.y", "\u010du\u0107", "%s", "\"", "a=b", "home:1", "@p", "x".repeat(200)}) {
            expectAnswer("sethome " + wrong, "A name has up to 16 letters");
        }
        long before = balance();
        expectAnswer("sethome  MINE ", "Home set: mine, for $100.00");
        expect(before - balance() == 100_00, "the first one costs $100");
        expectAnswer("sethome mine", "Home set: mine");
        expect(before - balance() == 100_00, "moving it costs nothing");
        expectAnswer("sethome sixteen__letters", "Another home costs $2,500.00");
        expectAnswer("delhome MINE", "Removed mine");
        expectAnswer("sethome sixteen__letters", "Home set: sixteen__letters");
        expect(before - balance() == 100_00, "what was paid for stays paid for");
        // All nine of them
        long sum = 100_00;
        open("homes");
        for (int i = 1; i < Homes.MOST; i++) {
            money(Homes.price(i) - 1);
            click(18 + i, 0, "PICKUP");
            expect(BetterMinecraftMod.homes(server()).bought(id()) == i, "a cent too little for home " + (i + 1));
            money(Homes.price(i));
            click(18 + i, 0, "PICKUP");
            expect(BetterMinecraftMod.homes(server()).bought(id()) == i + 1 && balance() == 0, "home " + (i + 1));
            sum += Homes.price(i);
        }
        System.out.println("PLAYTEST nine homes cost " + Money.format(sum));
        screenshot("nine-homes");
        money(10_000_000_00L);
        click(27, 0, "PICKUP");
        expect(balance() == 10_000_000_00L, "there is no tenth button");
        close();
        expectAnswer("sethome tenth", "You have all 9 homes already");
        expectAnswer("home tenth", "You have no home called tenth. Your homes: sixteen__letters, home, home2");
        open("homes");
        click(26, 1, "QUICK_MOVE");
        expect(BetterMinecraftMod.homes(server()).of(id()).size() == 8, "Shift and a right-click remove one");
        click(26, 0, "PICKUP");
        expect(BetterMinecraftMod.homes(server()).of(id()).size() == 9 && balance() == 10_000_000_00L, "a free place costs nothing");
        close();
    }

    /** Waits until a trip is over, one way or the other. */
    private void travel(String command) throws Exception {
        String answer = say(command);
        expect(answer.isEmpty(), "/" + command + " answers " + answer);
        waitForTrip();
    }

    /** The three seconds are counted in ticks, and a busy computer has fewer of them. */
    private void waitForTrip() throws Exception {
        ticks(66);
        settle();
    }

    private void ticks(int count) throws Exception {
        long until = onServer(this::now) + count;
        waitFor(count + " ticks", 60, () -> onServer(this::now) >= until);
    }

    private boolean isAt(double x, double y, double z, double distance) throws Exception {
        return onServer(() -> player().position().distanceTo(new net.minecraft.world.phys.Vec3(lab.getX() + x, lab.getY() + y, lab.getZ() + z)) < distance);
    }

    private void setHome(String name, String dimension, double x, double y, double z) throws Exception {
        onServer(() -> BetterMinecraftMod.homes(server()).set(id(), name, new Homes.Place(dimension, lab.getX() + x, lab.getY() + y, lab.getZ() + z)));
    }

    /** Back on the platform, well and not on fire, because every wound ends a trip. */
    private void again() throws Exception {
        face(0.5, 0, 0.5, 0);
        ticks(10);
        onServer(() -> {
            System.out.println("PLAYTEST again: health " + player().getHealth() + ", fire " + player().getRemainingFireTicks() + ", food "
                + player().getFoodData().getFoodLevel() + ", at " + player().position().subtract(lab.getX(), lab.getY(), lab.getZ()));
            player().clearFire();
            player().setHealth(player().getMaxHealth());
            return null;
        });
        ticks(5);
    }

    private void waysHome() throws Exception {
        String world = "minecraft:overworld";
        money(1_000_00);
        onServer(() -> {
            level().getChunk(lab.offset(40, 0, 0));
            for (int x = -5; x <= 5; x++) {
                for (int z = -5; z <= 5; z++) {
                    set(lab.offset(40 + x, -1, z), Blocks.STONE.defaultBlockState());
                }
            }
            return null;
        });
        setHome("home", world, 40.5, 0, 0.5);

        // Walled in, under lava, in the air
        set0(40, 0, 0, Blocks.STONE);
        set0(40, 1, 0, Blocks.STONE);
        face(0.5, 0, 0.5, 0);
        travel("home home");
        expect(isAt(40.5, 0, 0.5, 3) && onServer(() -> !player().isInWall()), "a home full of stone: beside it");
        again();
        set0(40, 1, 0, Blocks.AIR);
        set0(40, 0, 0, Blocks.LAVA);
        ticks(150); // until it flows no further, which it only does close to the player
        travel("home home");
        ticks(20);
        expect(isAt(40.5, 0, 0.5, 5) && onServer(() -> !player().isInLava() && player().isAlive()), "a home full of lava: beside it");
        onServer(() -> {
            for (BlockPos pos : BlockPos.betweenClosed(lab.offset(35, -3, -5), lab.offset(45, 3, 5))) {
                set(pos, Blocks.AIR.defaultBlockState());
            }
            return null;
        });
        again();
        long before = balance();
        travel("home home");
        expect(isAt(0.5, 0, 0.5, 2) && balance() == before, "a home without ground: nobody goes, nobody pays");
        // A torch is nothing to stand on
        set0(40, 3, 1, Blocks.STONE);
        onServer(() -> {
            set(lab.offset(40, 3, 0), Blocks.WALL_TORCH.defaultBlockState());
            set(lab.offset(41, 3, 0), Blocks.VINE.defaultBlockState());
            return null;
        });
        for (int x = 39; x < 43; x++) {
            set0(x, 4, 1, Blocks.STONE);
            set0(x, 5, 1, Blocks.STONE);
        }
        again();
        travel("home home");
        expect(onServer(() -> player().onGround() || !level().getBlockState(player().blockPosition().below()).getCollisionShape(level(), player().blockPosition().below()).isEmpty())
            || isAt(0.5, 0, 0.5, 2), "nobody is put down on a torch or a vine high above the ground: " + onServer(() -> position().subtract(lab)));

        // Money
        money(24_99);
        setHome("home2", world, 5.5, 0, 5.5);
        again();
        expectAnswer("home home2", "You need $25.00 for this");
        money(25_00);
        String answer = say("home home2");
        expect(answer.isEmpty(), "exactly enough: " + answer);
        ticks(20);
        money(20_00); // spent on the way
        waitForTrip();
        expect(isAt(0.5, 0, 0.5, 2) && balance() == 20_00, "whoever has spent the money meanwhile stays");

        // Being hurt
        money(1_000_00);
        say("home home2");
        pause(700);
        onServer(() -> {
            player().getAbilities().invulnerable = false;
            player().hurtServer(level(), level().damageSources().generic(), 1);
            return null;
        });
        waitForTrip();
        expect(isAt(0.5, 0, 0.5, 2) && balance() == 1_000_00, "whoever is hurt stays");

        // In a boat that stands still
        onServer(() -> {
            net.minecraft.world.entity.Entity boat = Compat.create(level(), "oak_boat");
            boat.setPos(lab.getX() + 0.5, lab.getY(), lab.getZ() + 0.5);
            level().addFreshEntity(boat);
            return player().startRiding(boat);
        });
        pause(1000);
        travel("home home2");
        expect(isAt(5.5, 0, 5.5, 2) && onServer(() -> !player().isPassenger()), "out of a boat: " + onServer(() -> position().subtract(lab)));
        console("kill @e[type=oak_boat]");
        sweep();

        // With a parcel, taken before or during the three seconds
        say("home home2");
        pause(500);
        waitForTrip();
        begin(Mission.Kind.DELIVERY); // once, to see where there is land
        onServer(() -> {
            BetterMinecraftMod.MISSIONS.giveUp(player(), BetterMinecraftMod.missions(server()));
            return null;
        });
        ticks(30);
        money(50_000_00);
        before = balance();
        say("home home2");
        begin(Mission.Kind.DELIVERY);
        waitForTrip();
        expect(balance() == before, "a parcel that is taken meanwhile is not teleported either, which would cost money");
        expectAnswer("home home2", "Your parcel must not be teleported");
        expectAnswer("back", "You have not died");
        onServer(() -> {
            BetterMinecraftMod.MISSIONS.giveUp(player(), BetterMinecraftMod.missions(server()));
            return null;
        });

        // As a drone
        clear();
        select(0);
        face(0.5, 0, 0.5, 180);
        pause(500);
        onServer(() -> {
            Compat.inventory(player()).setItem(0, PowerItems.createDrone(10_000));
            return null;
        });
        pause(500);
        use();
        waitFor("the drone", 5, this::isDrone);
        expectAnswer("home home2", "Land the drone first");
        BlockPos teleporter = place(Machine.TELEPORTER, 1, 0, -2, 5000);
        expectAnswer("teleporter " + (teleporter.getX() + 100) + " " + teleporter.getZ(), "Land the drone first");
        expect(device(teleporter).energy == 5000, "a drone uses no teleporter");
        pause(800);
        press(client.options.keyUse);
        waitFor("the player again", 5, () -> !isDrone());
        onServer(() -> {
            set(teleporter, Blocks.AIR.defaultBlockState());
            return null;
        });
        pause(500);
        sweep();
        clear();
    }

    private void set0(int x, int y, int z, Block block) throws Exception {
        onServer(() -> {
            set(lab.offset(x, y, z), block.defaultBlockState());
            return null;
        });
    }

    private ServerLevel end() {
        for (ServerLevel level : server().getAllLevels()) {
            if (Compat.dimension(level).equals("minecraft:the_end")) {
                return level;
            }
        }
        throw new AssertionError("no End");
    }

    /** A small platform in another dimension. */
    private BlockPos island(ServerLevel level, int x, int y, int z) throws Exception {
        return onServer(() -> {
            BlockPos center = new BlockPos(x, y, z);
            level.getChunk(center);
            for (BlockPos pos : BlockPos.betweenClosed(center.offset(-7, 0, -7), center.offset(7, 3, 7))) {
                level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2 | 16);
            }
            for (BlockPos pos : BlockPos.betweenClosed(center.offset(-7, -1, -7), center.offset(7, -1, 7))) {
                level.setBlock(pos, Blocks.OBSIDIAN.defaultBlockState(), 2 | 16);
            }
            return center;
        });
    }

    private void homesElsewhere() throws Exception {
        for (ServerLevel level : new ServerLevel[] {nether(), end()}) {
            BlockPos there = island(level, 200, 60, 200);
            String name = Compat.dimension(level);
            money(500_00);
            onServer(() -> {
                Compat.teleport(player(), level, there.getX() + 0.5, there.getY(), there.getZ() + 0.5);
                return null;
            });
            pause(2500);
            expectAnswer("sethome home3", "Home set: home3");
            travel("home sixteen__letters");
            expect(isAt(0.5, 0, 0.5, 3) && balance() == 490_00, "home from " + name + " for $10: " + balance());
            expectAnswer("home home3", "You need $500.00");
            money(500_00);
            travel("home home3");
            pause(1500);
            expect(onServer(() -> level() == level && position().distManhattan(there) < 3) && balance() == 0, "to " + name + " for $500");
            open("homes");
            expect(lore(button(21)).contains(level == end() ? "in the end" : "in the nether"), "the window says where it is: " + lore(button(21)));
            close();
            money(500_00);
            travel("home sixteen__letters");
            pause(1000);
        }
    }

    // --- 1.16

    private void kill() throws Exception {
        onServer(() -> {
            player().getAbilities().invulnerable = false;
            player().hurtServer(level(), level().damageSources().genericKill(), Float.MAX_VALUE);
            return null;
        });
        waitFor("the death", 10, () -> client.gui.screen() instanceof net.minecraft.client.gui.screens.DeathScreen);
        pause(300);
    }

    private void deaths() throws Exception {
        expectAnswer("back", "You have not died, or you were back already");
        console("setworldspawn " + (lab.getX() + 200) + " " + lab.getY() + " " + lab.getZ());
        clear();
        // Without money, and with the extra slots full
        onServer(() -> {
            while (extra().columns() < 1) {
                extra().buy();
            }
            extra().setItem(0, new ItemStack(Items.DIAMOND_BLOCK, 10));
            return null;
        });
        put(3, new ItemStack(Items.EMERALD_BLOCK, 5));
        face(1.5, 0, 1.5, 0);
        pause(500);
        long worth = onServer(() -> betterminecraft.shop.Goods.worth(new ItemStack(Items.DIAMOND_BLOCK, 10)) + betterminecraft.shop.Goods.worth(new ItemStack(Items.EMERALD_BLOCK, 5)));
        kill();
        money(0);
        respawn();
        expect(BetterMinecraftMod.homes(server()).back(id(), Long.MAX_VALUE) == Math.max(100_00, Math.min(10_000_00, Math.round(worth * 0.1) / 100 * 100)),
            "10% of the extra slots as well: " + BetterMinecraftMod.homes(server()).back(id(), Long.MAX_VALUE) + " for " + worth);
        travel("back");
        expect(isAt(1.5, 0, 1.5, 3) && balance() == 0, "whoever has nothing pays nothing");
        pause(1000);
        expect(countAll(Items.DIAMOND_BLOCK) + lying(Items.DIAMOND_BLOCK) == 10 && countAll(Items.EMERALD_BLOCK) + lying(Items.EMERALD_BLOCK) == 5, "everything is still there");
        sweep();
        expectAnswer("back", "You have not died, or you were back already");
        clear();
        onServer(() -> {
            extra().clearContent();
            return null;
        });

        // Two deaths: only the last one counts
        money(1_000_00);
        face(-5.5, 0, -5.5, 0);
        pause(300);
        kill();
        respawn();
        face(5.5, 0, -5.5, 0);
        pause(300);
        kill();
        respawn();
        travel("back");
        expect(isAt(5.5, 0, -5.5, 3) && balance() == 900_00, "to the last one, for $100: " + balance());

        // In debt, and with the handbook
        say("loan borrow 1000");
        long debt = debt();
        put(3, ShopCheats.handbook());
        face(0.5, 0, 0.5, 0); // so that nothing falls over the edge
        pause(300);
        kill();
        respawn();
        expect(count(Items.WRITTEN_BOOK) == 0, "the handbook is lost at death like anything else");
        expect(onServer(() -> economy().canPostpone(id())) && debt() == debt, "a death lets the player put the loan off, once");
        travel("back");
        expect(balance() == 1_800_00 && debt() == debt, "/back costs the same with a loan: " + balance());
        pause(1000);
        expect(count(Items.WRITTEN_BOOK) + lying(Items.WRITTEN_BOOK) == 1, "and there it lies: " + onServer(() -> level().getEntitiesOfClass(ItemEntity.class,
            player().getBoundingBox().inflate(100)).stream().map(item -> item.getItem() + " at " + item.position().subtract(lab.getX(), lab.getY(), lab.getZ())).toList()));
        say("loan repay all");
        clear();
        sweep();
        money(900_00);

        // With keepInventory
        console("gamerule keep_inventory true");
        put(3, new ItemStack(Items.NETHERITE_BLOCK, 64));
        kill();
        respawn();
        expect(count(Items.NETHERITE_BLOCK) == 64 && BetterMinecraftMod.homes(server()).back(id(), Long.MAX_VALUE) == 100_00, "nothing lost, so the least");
        travel("back");
        expect(balance() == 800_00, "costs $100");
        console("gamerule keep_inventory false");
        clear();

        // In the Nether
        BlockPos there = island(nether(), 200, 60, 200);
        onServer(() -> {
            Compat.teleport(player(), nether(), there.getX() + 0.5, there.getY(), there.getZ() + 0.5);
            return null;
        });
        pause(2000);
        put(3, new ItemStack(Items.QUARTZ_BLOCK, 3)); // piglins would take gold
        kill();
        respawn();
        travel("back");
        pause(1500);
        expect(onServer(() -> level() == nether() && position().distManhattan(there) < 5), "back into the Nether");
        int found = count(Items.QUARTZ_BLOCK) + lyingAround();
        expect(found == 3, "what was lost is there: " + found);
        clear();

        // In the void of the End, far from every island
        onServer(() -> {
            Compat.teleport(player(), end(), 500.5, -100, 500.5);
            return null;
        });
        waitFor("the death in the void", 30, () -> client.gui.screen() instanceof net.minecraft.client.gui.screens.DeathScreen);
        respawn();
        long before = balance();
        travel("back");
        expect(onServer(() -> Compat.dimension(level())).equals("minecraft:overworld") && balance() == before, "there is no way back into the void, and it costs nothing");
        expect(BetterMinecraftMod.homes(server()).death(id()) != null, "the place is not forgotten");
        face(0.5, 0, 0.5, 0);
        pause(1500);
    }

    // --- 1.17

    private void teleporter() throws Exception {
        clear();
        BlockPos pos = place(Machine.TELEPORTER, 0, 0, 2, 5000);
        int x = pos.getX();
        int z = pos.getZ();
        for (String wrong : new String[] {"here", "1", "1 2 3", "1.5 2", "~ ~", "1e5 0", "999999999 0", "- 5", "\u0665 5", "5"}) {
            expectAnswer("teleporter " + wrong, "Type two whole numbers");
        }
        expectAnswer("teleporter 99999999 0", "is stored");
        for (String far : new String[] {"teleporter 99999999 0", "teleporter -99999999 -99999999"}) {
            String answer = onServer(() -> {
                grid().at(level(), pos).energy = 1_000_000_000L; // more than it can hold, for this moment
                return sayNow(far, true);
            });
            expect(answer.contains("That is outside the world border"), "/" + far + " answers " + answer);
        }
        ticks(5);
        fill(new ItemStack(Items.DIRT, 64));
        expectAnswer("teleporter " + (x + 100) + " " + z, "You need a free inventory slot");
        clear();
        // To the edge of a small world
        console("worldborder center " + (x + 0.5) + " " + (z + 0.5));
        console("worldborder set 200");
        expectAnswer("teleporter " + (x + 105) + " " + z, "That is outside the world border");
        console("worldborder set 59999968");
        console("worldborder center 0 0");
        // Its own place
        long energy = onServer(() -> device(pos).energy);
        expectAnswer("teleporter " + x + " " + z, "Right-click the remote to return");
        pause(1000);
        long left = onServer(() -> device(pos).energy);
        expect(left == energy - 1 && isAt(0.5, 1, 2.5, 6), "to where it stands: " + energy + " E, then " + left + " E, at " + onServer(() -> position().subtract(lab)));
        clear();
        // Away, and then nothing is left of it
        face(0.5, 0, 0.5, 0);
        pause(500);
        expectAnswer("teleporter " + (x + 300) + " " + (z + 300), "Right-click the remote to return");
        waitFor("the trip", 30, () -> onServer(() -> position().getX() - x) > 250);
        pause(1500);
        expect(onServer(() -> player().isAlive() && !player().isInWall()), "arrived safely");
        screenshot("arrived");
        expectAnswer("teleporter " + x + " " + z, "Stand next to a teleporter");
        onServer(() -> {
            for (BlockPos each : BlockPos.betweenClosed(lab.offset(-7, -1, -7), lab.offset(7, 4, 7))) {
                set(each, Blocks.AIR.defaultBlockState());
            }
            return null;
        });
        ItemStack remote = onServer(() -> {
            for (int i = 0; i < 36; i++) {
                if (Compat.inventory(player()).getItem(i).getItem() == PowerItems.returnRemote()) {
                    return Compat.inventory(player()).getItem(i).copy();
                }
            }
            return ItemStack.EMPTY;
        });
        expect(!remote.isEmpty(), "there is a remote");
        // Used in another dimension, when the ground around the teleporter is gone
        BlockPos there = island(nether(), 200, 60, 200);
        onServer(() -> {
            Compat.teleport(player(), nether(), there.getX() + 0.5, there.getY(), there.getZ() + 0.5);
            return null;
        });
        pause(2000);
        clear();
        put(0, remote);
        select(0);
        onServer(() -> held().use(level(), player(), net.minecraft.world.InteractionHand.MAIN_HAND));
        pause(1500);
        String where = onServer(() -> Compat.dimension(level()) + " " + position().subtract(lab) + " health " + player().getHealth() + " falling " + player().fallDistance);
        System.out.println("PLAYTEST the remote without a teleporter: " + where);
        expect(where.startsWith("minecraft:overworld"), "the remote works from other dimensions: " + where);
        onServer(() -> {
            player().fallDistance = 0;
            Compat.teleport(player(), level(), lab.getX() + 40.5, lab.getY() + 6, lab.getZ() + 1.5);
            return null;
        });
        // Under the roof of the Nether
        onServer(() -> {
            Compat.teleport(player(), nether(), there.getX() + 0.5, there.getY(), there.getZ() + 0.5);
            place(nether(), there.offset(2, 0, 0), Machine.TELEPORTER);
            grid().at(nether(), there.offset(2, 0, 0)).energy = 100_000;
            return null;
        });
        pause(1500);
        clear();
        String answer = say("teleporter " + (there.getX() + 150) + " " + there.getZ());
        pause(2000);
        int height = onServer(() -> position().getY());
        expect(answer.contains("remote") || answer.contains("no safe place"), "in the Nether: " + answer);
        expect(height < 120 && onServer(() -> player().isAlive() && !player().isInLava()), "below the roof: " + height);
        platformAgain();
    }

    /** One of them is empty. Which one the game finds first depends on where they stand, so both ways are tried. */
    private void twoTeleporters() throws Exception {
        platformAgain();
        int x = lab.getX() + 60;
        for (int full = 0; full < 2; full++) {
            BlockPos left = place(Machine.TELEPORTER, -2, 0, 2, full == 0 ? 5000 : 0);
            BlockPos right = place(Machine.TELEPORTER, 2, 0, 2, full == 1 ? 5000 : 20);
            face(0.5, 0, 0.5, 0);
            ticks(5);
            String answer = say("teleporter " + x + " " + lab.getZ());
            expect(answer.contains("Right-click the remote to return"), "one of two teleporters is full, the " + (full == 0 ? "left" : "right") + " one: " + answer);
            long most = Math.max(device(left).energy, device(right).energy);
            expect(most < 5000 && most > 4900, "it uses the energy of the full one: " + most);
            pause(500);
            again();
            answer = say("teleporter " + (x + 6000) + " " + lab.getZ());
            expect(answer.contains("only " + PowerItems.format(most) + " is stored"), "neither has enough, and the fuller one is named: " + answer);
            for (BlockPos pos : new BlockPos[] {left, right}) {
                onServer(() -> {
                    set(pos, Blocks.AIR.defaultBlockState());
                    return null;
                });
            }
            clear();
            sweep();
        }
    }

    /** The border cuts through the chunk of the target, and the closest place to stand is behind it. */
    private void worldEdge() throws Exception {
        platformAgain();
        BlockPos pos = place(Machine.TELEPORTER, 0, 0, 2, 5000);
        int chunkX = lab.getX() + 48 >> 4 << 4;
        int chunkZ = lab.getZ() >> 4 << 4;
        int y = lab.getY() + 20;
        onServer(() -> {
            for (int x = 0; x < 16; x++) {
                for (int z = 0; z < 16; z++) { // nothing to stand on just inside
                    level().setBlock(new BlockPos(chunkX + x, y - 1, chunkZ + z), (x > 1 && x < 8 ? Blocks.MAGMA_BLOCK : Blocks.STONE).defaultBlockState(), 2 | 16);
                }
            }
            return null;
        });
        try {
            for (double edge : new double[] {8, 8.3, 1.5, 2}) {
                console("worldborder center " + (chunkX + edge - 100) + " " + (lab.getZ() + 0.5));
                console("worldborder set 200");
                int target = chunkX + (int) Math.ceil(edge) - 1;
                again();
                String answer = say("teleporter " + target + " " + (chunkZ + 8));
                pause(700);
                String where = onServer(() -> position().subtract(new BlockPos(chunkX, y, chunkZ)) + ", " + (chunkX + edge - player().getX()) + " blocks inside");
                System.out.println("PLAYTEST the border at " + edge + ": " + where);
                expect(answer.contains("Right-click the remote") && onServer(() -> level().getWorldBorder().isWithinBounds(player().getBoundingBox()) && position().getY() == y),
                    "at the edge at " + edge + ": " + answer + ", " + where);
                screenshot("edge-" + edge);
                clear();
            }
            // Nothing safe on this side
            onServer(() -> {
                for (int x = 0; x < 8; x++) {
                    for (int z = 0; z < 16; z++) {
                        level().setBlock(new BlockPos(chunkX + x, y - 1, chunkZ + z), Blocks.MAGMA_BLOCK.defaultBlockState(), 2 | 16);
                    }
                }
                return null;
            });
            console("worldborder center " + (chunkX + 8.0 - 100) + " " + (lab.getZ() + 0.5));
            again();
            long before = onServer(() -> device(pos).energy);
            expectAnswer("teleporter " + (chunkX + 7) + " " + (chunkZ + 8), "There is no safe place to land");
            expect(isAt(0.5, 0, 0.5, 2) && onServer(() -> device(pos).energy) == before && count(PowerItems.returnRemote()) == 0, "nobody goes, nothing is used");
        } finally {
            console("worldborder set 59999968");
            console("worldborder center 0 0");
            onServer(() -> {
                set(pos, Blocks.AIR.defaultBlockState());
                return null;
            });
        }
    }

    private void remoteOfDrone() throws Exception {
        platformAgain();
        BlockPos teleporter = place(Machine.TELEPORTER, 4, 0, 6, 5000);
        face(4.5, 0, 4.5, 180);
        ticks(5);
        expectAnswer("teleporter " + (lab.getX() + 60) + " " + lab.getZ(), "Right-click the remote to return");
        ItemStack remote = onServer(() -> {
            for (int i = 0; i < 36; i++) {
                ItemStack stack = Compat.inventory(player()).getItem(i);
                if (stack.getItem() == PowerItems.returnRemote()) {
                    return stack.copy();
                }
            }
            throw new AssertionError("no remote");
        });
        clear();
        select(0);
        face(0.5, 0, 0.5, 180);
        onServer(() -> {
            set(teleporter, Blocks.AIR.defaultBlockState());
            Compat.inventory(player()).setItem(0, PowerItems.createDrone(10_000));
            return null;
        });
        pause(1000);
        use();
        waitFor("the drone", 5, this::isDrone);
        pause(1000);
        onServer(() -> {
            Compat.inventory(player()).setItem(1, remote.copy());
            return null;
        });
        select(1);
        pause(300);
        expect(onServer(() -> held().getItem() == PowerItems.returnRemote()), "the remote is in the hand");
        String wrong = onServer(() -> {
            net.minecraft.world.phys.Vec3 drone = player().position();
            net.minecraft.world.phys.Vec3 body = body().position();
            held().use(level(), player(), net.minecraft.world.InteractionHand.MAIN_HAND);
            ItemStack kept = Compat.inventory(player()).getItem(1);
            return (player().position().distanceTo(drone) > 0.1 ? "the drone moved " : "") + (body().position().distanceTo(body) > 0.1 ? "the body moved " : "")
                + (kept.getCount() != 1 ? "the remote is used up" : "");
        });
        expect(wrong.isEmpty() && isDrone(), "the remote while flying: " + wrong);
        pause(500);
        expect(chat().contains("Land the drone first"), "it says why");
        // With the real keys
        screenshot("remote-drone");
        press(client.options.keyUse);
        waitFor("the player again", 5, () -> !isDrone());
        pause(700);
        expect(isAt(0.5, 0, 0.5, 2) && count(PowerItems.returnRemote()) == 1, "the first click only lands: " + onServer(() -> player().position().subtract(lab.getX(), lab.getY(), lab.getZ())));
        select(1);
        pause(500);
        face(0.5, 0, 0.5, 180);
        pause(300);
        press(client.options.keyUse);
        pause(1000);
        expect(isAt(4.5, 0, 4.5, 1) && count(PowerItems.returnRemote()) == 0, "the next one works: " + onServer(() -> player().position().subtract(lab.getX(), lab.getY(), lab.getZ())));
        clear();
        sweep();
    }

    private void mountains() throws Exception {
        platformAgain();
        BlockPos pos = place(Machine.TELEPORTER, 0, 0, 2, 500_000);
        // A block of stone as large as a chunk, and the target in the middle of it
        int chunkX = lab.getX() + 80 >> 4 << 4;
        int chunkZ = lab.getZ() >> 4 << 4;
        int top = lab.getY() + 90;
        onServer(() -> {
            for (BlockPos each : BlockPos.betweenClosed(new BlockPos(chunkX, lab.getY() - 20, chunkZ), new BlockPos(chunkX + 15, top - 1, chunkZ + 15))) {
                level().setBlock(each, Blocks.STONE.defaultBlockState(), 2 | 16);
            }
            return null;
        });
        expectAnswer("teleporter " + (chunkX + 8) + " " + (chunkZ + 8), "Right-click the remote to return");
        pause(1500);
        expect(onServer(() -> position()).equals(new BlockPos(chunkX + 8, top, chunkZ + 8)), "on top of the stone: " + onServer(() -> position().subtract(new BlockPos(chunkX, top, chunkZ))));
        clear();
        // Real ones
        int found = 0;
        for (String biome : new String[] {"jagged_peaks", "frozen_peaks", "stony_peaks", "windswept_hills"}) {
            again();
            onServer(() -> grid().at(level(), pos).energy = 500_000);
            String located = say("locate biome minecraft:" + biome, false);
            java.util.regex.Matcher at = java.util.regex.Pattern.compile("\\[(-?\\d+), [^,]+, (-?\\d+)]").matcher(located);
            if (!at.find()) {
                System.out.println("PLAYTEST " + located);
                continue;
            }
            String answer = say("teleporter " + at.group(1) + " " + at.group(2));
            pause(2500);
            String where = onServer(() -> position() + " on " + level().getBlockState(position().below()) + ", surface " + level().getHeight(
                net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, position().getX(), position().getZ()) + ", health " + player().getHealth());
            System.out.println("PLAYTEST " + biome + ": " + answer + ", " + where);
            if (answer.contains("no safe place")) {
                expect(isAt(0.5, 0, 0.5, 2), biome + ": nobody goes");
                continue;
            }
            expect(answer.contains("Right-click the remote") && onServer(() -> player().isAlive() && player().getHealth() == player().getMaxHealth() && !player().isInWall()
                && !player().isInPowderSnow && (player().onGround() || player().isInWater())), biome + ": " + answer + ", " + where);
            screenshot("mountain-" + biome);
            found++;
            clear();
        }
        expect(found > 0, "no mountains in this world");
        platformAgain();
    }

    private void platformAgain() throws Exception {
        onServer(() -> {
            ServerLevel level = server().overworld();
            level.getChunk(lab);
            for (int x = -7; x <= 7; x++) {
                for (int z = -7; z <= 7; z++) {
                    level.setBlock(lab.offset(x, -1, z), Blocks.STONE.defaultBlockState(), 2 | 16);
                }
            }
            Compat.teleport(player(), level, lab.getX() + 0.5, lab.getY(), lab.getZ() + 0.5);
            return null;
        });
        pause(2000);
        clear();
    }

    // --- 1.05 and 1.21

    private void leave() throws Exception {
        onClient(() -> {
            client.disconnectFromWorld(Component.empty());
            return null;
        });
        waitFor("the menu", 60, () -> client.level == null && client.getSingleplayerServer() == null);
    }

    private void join(String world) throws Exception {
        onClient(() -> {
            client.createWorldOpenFlows().openWorld(world, () -> { });
            return null;
        });
        waitFor("the world again", 120, () -> client.player != null && client.getSingleplayerServer() != null
            && !client.getSingleplayerServer().getPlayerList().getPlayers().isEmpty() && client.gui.screen() == null);
        pause(1500);
    }

    private void goodsInTheWindow() throws Exception {
        clear();
        sweep();
        put(9, new ItemStack(Items.DIAMOND_BLOCK, 11));
        put(10, new ItemStack(Items.GOLD_BLOCK, 7));
        open("sell");
        click(54, 0, "QUICK_MOVE");
        click(55, 0, "PICKUP"); // in the hand of the mouse
        check(count(null) == 0, "the goods are in the window");
    }

    private void sellWindowEnds() throws Exception {
        money(1_000_00);
        // Another window opens
        goodsInTheWindow();
        open("shop");
        close();
        expect(count(Items.DIAMOND_BLOCK) == 11 && count(Items.GOLD_BLOCK) == 7, "another window gives everything back");
        goodsInTheWindow();
        click(12, 0, "PICKUP");
        click(45, 0, "PICKUP");
        waitFor("the shop", 5, () -> title().equals("Shop"));
        close();
        expect(count(Items.DIAMOND_BLOCK) == 11 && count(Items.GOLD_BLOCK) == 7, "and so does its own door");
        // Another place
        goodsInTheWindow();
        onServer(() -> {
            BlockPos there = new BlockPos(200, 60, 200);
            nether().getChunk(there);
            nether().setBlock(there.below(), Blocks.OBSIDIAN.defaultBlockState(), 2 | 16);
            nether().setBlock(there, Blocks.AIR.defaultBlockState(), 2 | 16);
            nether().setBlock(there.above(), Blocks.AIR.defaultBlockState(), 2 | 16);
            Compat.teleport(player(), nether(), there.getX() + 0.5, there.getY(), there.getZ() + 0.5);
            return null;
        });
        pause(1500);
        close();
        expect(count(Items.DIAMOND_BLOCK) == 11 && count(Items.GOLD_BLOCK) == 7, "in another dimension");
        onServer(() -> {
            Compat.teleport(player(), server().overworld(), lab.getX() + 0.5, lab.getY(), lab.getZ() + 0.5);
            return null;
        });
        pause(1500);
        // Leaving the game
        goodsInTheWindow();
        rejoin();
        int diamonds = count(Items.DIAMOND_BLOCK) + lying(Items.DIAMOND_BLOCK);
        int gold = count(Items.GOLD_BLOCK) + lying(Items.GOLD_BLOCK);
        expect(diamonds == 11 && gold == 7, "leaving the game with an open /sell window loses goods: " + diamonds + " of 11 and " + gold + " of 7 are left");
        // Dying
        console("setworldspawn " + (lab.getX() + 200) + " " + lab.getY() + " " + lab.getZ());
        face(0.5, 0, 0.5, 0);
        pause(500);
        goodsInTheWindow();
        kill();
        respawn();
        face(3.5, 0, 3.5, 0);
        pause(1500);
        diamonds = count(Items.DIAMOND_BLOCK) + lying(Items.DIAMOND_BLOCK);
        gold = count(Items.GOLD_BLOCK) + lying(Items.GOLD_BLOCK);
        expect(diamonds == 11 && gold == 7, "dying with an open /sell window loses goods: " + diamonds + " of 11 and " + gold + " of 7 are left");
        sweep();
        console("gamerule keep_inventory true");
        goodsInTheWindow();
        kill();
        respawn();
        expect(count(Items.DIAMOND_BLOCK) == 11, "and with keepInventory they are kept: " + count(Items.DIAMOND_BLOCK) + ", " + count(Items.GOLD_BLOCK));
        console("gamerule keep_inventory false");
        face(0.5, 0, 0.5, 0);
        pause(1000);
    }

    private static final String[] FILES = {"economy.properties", "electricity.tsv", "careers.properties", "missions.properties", "stocks.properties", "homes.properties"};

    private Map<String, String> files(Path folder) throws Exception {
        Map<String, String> files = new HashMap<>();
        for (String name : FILES) {
            List<String> lines = new ArrayList<>(Files.readAllLines(folder.resolve(name), StandardCharsets.UTF_8));
            lines.removeIf(line -> line.startsWith("#"));
            java.util.Collections.sort(lines);
            files.put(name, String.join("\n", lines));
        }
        return files;
    }

    private Path folder() {
        return Compat.worldFolder(server()).resolve(BetterMinecraftMod.ID).toAbsolutePath().normalize();
    }

    /** Money, a loan, shares, homes, a career, a mission and machines. */
    private void everythingIsSaved() throws Exception {
        money(700_000_00);
        say("loan borrow 5000 7 3");
        say("sethome");
        become(Career.FARMER, 5);
        begin(Mission.Kind.TREASURE);
        face(0.5, 0, 0.5, 0);
        pause(1000);
        expectAnswer("loan repay 0", "Type an amount");
        BlockPos battery = place(Machine.LARGE_BATTERY, 2, 0, 2, 123_456);
        onServer(() -> {
            BetterMinecraftMod.stocks(server()).buy(economy(), id(), Exchange.Company.BANK, 12);
            grid().rename(device(battery), "Ba\u010dva \"1\" = #");
            grid().addBlueprint(id(), Machine.REACTOR);
            return null;
        });
        Path folder = folder();
        String world = folder.getParent().getFileName().toString();
        leave();
        Map<String, String> before = files(folder);
        join(world);
        expect(debt() == 5_000_00 + Economy.cost(5_000_00, 7, 3), "the loan");
        expect(BetterMinecraftMod.stocks(server()).shares(id(), Exchange.Company.BANK) == 12, "the shares");
        expect(BetterMinecraftMod.homes(server()).of(id()).size() == 1, "the home");
        expect(careers().level(id(), Career.FARMER) >= 5 && careers().has(id(), Career.FARMER), "the career");
        expect(hasMission(), "the mission");
        expect(device(battery) != null && device(battery).energy == 123_456 && device(battery).name.equals("Ba\u010dva \"1\" = #"), "the battery");
        expect(grid().hasBlueprint(id(), Machine.REACTOR), "the blueprint");
        leave();
        Map<String, String> after = files(folder);
        for (String name : FILES) {
            if (!name.equals("stocks.properties") && !name.equals("missions.properties")) { // time goes on in these
                expect(before.get(name).equals(after.get(name)), name + " is not the same after joining again:\n" + before.get(name) + "\n---\n" + after.get(name));
            }
            expect(Files.notExists(folder.resolve(name + ".tmp")), name + ".tmp is left over");
        }
        join(world);
        onServer(() -> {
            BetterMinecraftMod.MISSIONS.giveUp(player(), BetterMinecraftMod.missions(server()));
            return null;
        });
    }

    /** A folder in the way of the first file must not keep the others from being saved. */
    private void cannotWrite() throws Exception {
        Path folder = folder();
        Path inTheWay = folder.resolve("economy.properties.tmp");
        Files.createDirectories(inTheWay.resolve("full"));
        money(4_321_00);
        say("delhome home");
        say("sethome afterwards");
        onServer(() -> server().saveEverything(true, false, true));
        pause(1500);
        expect(Files.readString(folder.resolve("homes.properties")).contains("afterwards"), "the homes are saved although the economy cannot be");
        expect(!Files.readString(folder.resolve("economy.properties")).contains("=432100"), "the economy cannot be saved");
        Files.delete(inTheWay.resolve("full"));
        Files.delete(inTheWay);
        onServer(() -> server().saveEverything(true, false, true));
        pause(1500);
        expect(Files.readString(folder.resolve("economy.properties")).contains("=432100"), "and is saved the next time");
    }

    // --- 1.22

    private void brokenFiles() throws Exception {
        Path folder = folder();
        String world = folder.getParent().getFileName().toString();
        leave();
        Map<String, byte[]> good = new HashMap<>();
        for (String name : FILES) {
            good.put(name, Files.readAllBytes(folder.resolve(name)));
        }
        byte[][] wrong = {{}, "half a li".getBytes(StandardCharsets.UTF_8), "loan.x=\\u12\nstep=x\nnot a line\tat all\tgenerator\tx\n".getBytes(StandardCharsets.UTF_8)};
        for (int round = 0; round < wrong.length; round++) {
            for (String name : FILES) {
                Files.write(folder.resolve(name), wrong[round]);
            }
            join(world);
            if (round == 0) {
                for (String command : new String[] {"shop", "sell", "sell hand", "loan", "loan borrow 100", "jobs", "history", "stocks", "homes", "home", "sethome", "back", "balance", "upgrade", "repair"}) {
                    String answer = say(command);
                    expect(answer.contains("cannot be read") && !isWindowOpen(), "/" + command + " with an unreadable file answers \"" + answer + "\"");
                }
                expectAnswer("teleporter 1 1", "cannot be read");
                kill();
                respawn();
                screenshot("unreadable");
            }
            onServer(() -> server().saveEverything(true, false, true));
            pause(1000);
            leave();
            for (String name : FILES) {
                byte[] now = Files.readAllBytes(folder.resolve(name));
                expect(java.util.Arrays.equals(now, wrong[round]), "round " + round + ": " + name + " was written over with " + now.length + " bytes");
            }
        }
        // One at a time: the others go on
        for (String name : new String[] {"homes.properties", "stocks.properties", "electricity.tsv"}) {
            good.forEach((each, bytes) -> {
                try {
                    Files.write(folder.resolve(each), each.equals(name) ? new byte[0] : bytes);
                } catch (java.io.IOException e) {
                    throw new java.io.UncheckedIOException(e);
                }
            });
            join(world);
            expect(debt() > 0 && say("balance").contains("Balance"), "money works without " + name);
            expect(say("homes").contains("cannot be read") == name.startsWith("homes"), "/homes without " + name);
            expect(say("stocks").contains("cannot be read") == name.startsWith("stocks"), "/stocks without " + name);
            close();
            leave();
            expect(Files.size(folder.resolve(name)) == 0, name + " alone was written over");
        }
        good.forEach((each, bytes) -> {
            try {
                Files.write(folder.resolve(each), bytes);
            } catch (java.io.IOException e) {
                throw new java.io.UncheckedIOException(e);
            }
        });
        join(world);
        expect(debt() > 0 && BetterMinecraftMod.homes(server()).of(id()).size() == 1, "with the good files everything is back");
    }

    // --- 1.23

    /** A world as 1.5.1 and 1.11.0 left it. */
    private void oldFiles() throws Exception {
        Path folder = folder();
        String world = folder.getParent().getFileName().toString();
        String me = id().toString();
        BlockPos at = lab.offset(-3, 0, -3);
        long time = now();
        leave();
        for (String name : FILES) {
            Files.delete(folder.resolve(name));
        }
        Files.writeString(folder.resolve("economy.properties"), "#Better Minecraft Mod economy. Money is in cents.\n#Tue Dec 22 11:05:44 CET 2026\nsalt=5\nbalance." + me
            + "=12844595\nloan." + me + "=540000@540000@180000@" + (time + 20_000) + "@360000@false\nsupply.iron_ingot=1500000.0@5\n");
        Files.writeString(folder.resolve("electricity.tsv"), "# Better Minecraft Mod electricity\nblueprint\t" + me + "\tauto_miner\ndevice\tminecraft:overworld\tlarge_battery\t"
            + at.getX() + "\t" + at.getY() + "\t" + at.getZ() + "\t" + me + "\t777\t0\t\t\t\ton\tOld one\n");
        join(world);
        expect(balance() == 128_445_95 && debt() == 5_400_00, "money and loan of 1.5.1");
        expect(grid().hasBlueprint(id(), Machine.MINER), "the blueprint of 1.5.1");
        waitFor("the bar of the old loan", 5, this::isTimerShown);
        open("loan");
        screenshot("old-loan");
        close();
        say("loan repay all");
        expect(debt() == 0, "it can be repaid");
        leave();
        Files.writeString(folder.resolve("economy.properties"), "#Better Minecraft Mod economy. Money is in cents.\nsalt=5\nweek=0\nbalance." + me + "=13450208\nwork." + me
            + "=75050@1@2@1@+\nhidden-timer." + me + "=true\nhistory." + me + "=525000\\t535000\\t1798538748856\\t500\\tiron_ingot\\tSold \\# x Iron Ingot\\n\n");
        Files.writeString(folder.resolve("jobs.properties"), "contracts." + me + "=\n");
        join(world);
        pause(1000);
        expect(balance() == 134_502_08 + 750_50, "the wages that 1.11.0 held back: " + balance());
        expect(chat().contains("You get the last $750.50"), "and the player hears of it");
        History.Entry wages = onServer(() -> economy().history().of(id()).get(0));
        expect(wages.text().equals("The rest of your pay from the old jobs") && wages.cents == 750_50, "and reads it later: " + wages.text() + " " + wages.cents);
        open("history");
        expect(lore(button(1)).startsWith("Sold 500 x Iron Ingot"), "the old history: " + lore(button(1)));
        close();
        expect(Files.exists(folder.resolve("jobs.properties")), "files nobody needs any more stay");
    }
}
