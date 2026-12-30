package betterminecraft;

import betterminecraft.economy.Economy;
import betterminecraft.economy.PriceTable;
import betterminecraft.economy.ToolPrices;
import betterminecraft.jobs.Career;
import betterminecraft.jobs.Careers;
import betterminecraft.jobs.JobCheats;
import betterminecraft.jobs.Mission;
import betterminecraft.jobs.MissionBoard;
import betterminecraft.jobs.Missions;
import betterminecraft.power.Device;
import betterminecraft.power.Machine;
import betterminecraft.power.PowerItems;
import betterminecraft.shop.Goods;
import betterminecraft.tools.Enchants;
import betterminecraft.tools.SuperTool;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import net.fabricmc.api.ClientModInitializer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/**
 * Plays the game: creates a world through the menus, trades, tries to cheat, and checks the save file.
 * Run it with "gradlew playTest".
 */
public class PlayTest implements ClientModInitializer {
    static final int INVENTORY = 54;
    static final int HOTBAR = INVENTORY + 27;
    static final int CONFIRM = 49;
    static final String[] CLICK_TYPES = {"PICKUP", "QUICK_MOVE", "SWAP", "CLONE", "THROW", "QUICK_CRAFT", "PICKUP_ALL"};

    Minecraft client;

    @Override
    public void onInitializeClient() {
        Thread thread = new Thread(() -> {
            try {
                client = Minecraft.getInstance();
                createWorld();
                // Everything, or one part of it, so that several games can share the work: trade, power, newest, jobs, home, slots, buttons, travel, vehicles, workers, house, windows or store
                String part = System.getenv().getOrDefault("PLAYTEST_PART", "all");
                boolean everything = part.equals("all");
                if (everything || part.equals("trade")) {
                    buyAndSell();
                    stealFromShop();
                    sellWindow();
                    sellHand();
                    superTools();
                    farAway();
                    loans();
                    history();
                    saveFile();
                }
                if (everything || part.equals("power")) {
                    electricity();
                    defenses();
                    expansion();
                    repulsor();
                }
                if (everything || part.equals("newest")) {
                    potions();
                    drone();
                }
                if (everything || part.equals("jobs")) {
                    jobs();
                    growth();
                }
                if (everything || part.equals("home")) {
                    streetLights();
                    furniture();
                    wardrobe();
                }
                if (everything || part.equals("travel")) {
                    homes();
                    stocks();
                }
                if (everything || part.equals("workers")) {
                    platform(60, -4, 14, -4, 12, Blocks.STONE);
                    storage();
                    builder();
                    drill();
                }
                if (everything || part.equals("house")) {
                    tidy = true;
                    furnitureStore();
                    rooms();
                    paintings();
                    flags();
                    tidy = false;
                }
                if (everything || part.equals("windows")) {
                    tidy = true;
                    turbine();
                    tidy = false;
                }
                if (everything || part.equals("store")) {
                    shopPages();
                    sideBoard();
                }
                if (part.equals("designs")) { // only to look at
                    platform(60, -4, 4, -4, 4, Blocks.STONE);
                    designs();
                }
                if (everything || part.equals("vehicles")) {
                    helicopter();
                    boat();
                }
                if (everything || part.equals("slots")) {
                    extraSlots();
                }
                if (everything || part.equals("slots") || part.equals("buttons")) {
                    buttons();
                }
                for (MorePlay more : new MorePlay[] {new MoneyPlay(), new MobPlay(), new MachinePlay(), new WorldPlay(), new ItemPlay()}) {
                    more.client = client;
                    more.play(part);
                }
                checkLog();
                finish("OK");
                Runtime.getRuntime().halt(0);
            } catch (Throwable e) {
                e.printStackTrace(System.out);
                finish("FAILED: " + e);
                Runtime.getRuntime().halt(1);
            }
        }, "Play test");
        thread.setDaemon(true);
        thread.start();
    }

    /** The exit code of a game that is stopped like this is not reliable, so Gradle reads this file instead. */
    static void finish(String result) {
        System.out.println("PLAYTEST " + result);
        try {
            Files.write(Paths.get("result.txt"), result.getBytes(StandardCharsets.UTF_8));
        } catch (IOException e) {
            e.printStackTrace(System.out);
        }
    }

    // --- scenario

    /** A model that does not load, or a click that fails, only leaves a line in the log. */
    static void checkLog() throws IOException {
        for (String line : Files.readAllLines(Paths.get("logs/latest.log"), StandardCharsets.UTF_8)) {
            check(!line.contains("Error executing task") && !line.contains("Failed to handle packet"), line);
            check(!line.contains("bmm:") || !line.matches(".*(missing|Missing|Exception|Unable|Failed|Couldn't).*"), line);
        }
    }

    void createWorld() throws Exception {
        pause(1000);
        waitFor("the game to load", 120, () -> onClient(() -> {
            return client.gui.screen() != null && client.gui.overlay() == null;
        }));
        waitFor("a new world, and no other screen", 90, () -> {
            if (client.player != null && client.getSingleplayerServer() != null) {
                return true;
            }
            onClient(() -> press("Singleplayer") || press("Create New World"));
            pause(1000);
            return false;
        });
        pause(3000);
    }

    void buyAndSell() throws Exception {
        long price = PriceTable.get("minecraft:iron_ingot").buyCents;
        check(balance() == Economy.STARTING_BALANCE, "players start with $100");
        open("shop");
        click(19, 0, "PICKUP");
        click(16, 0, "PICKUP");
        click(45, 0, "PICKUP");
        close();
        open("shop iron ingot");
        click(0, 0, "PICKUP");
        check(count(Items.IRON_INGOT) == 1 && balance() == 10000 - price, "left-click buys one");
        click(0, 0, "QUICK_MOVE");
        check(count(Items.IRON_INGOT) == 1 && balance() == 10000 - price, "a stack is too expensive");
        long before = balance();
        click(0, 1, "PICKUP");
        check(count(Items.IRON_INGOT) == 0 && balance() > before && balance() < 10000, "right-click sells one for less");
        close();

        put(10, new ItemStack(Items.IRON_INGOT, 64));
        put(11, new ItemStack(Items.IRON_INGOT, 64));
        put(12, named(new ItemStack(Items.IRON_INGOT)));
        open("shop iron ingot");
        click(0, 1, "QUICK_MOVE");
        check(count(Items.IRON_INGOT) == 1, "shift+right-click sells all but the renamed one");
        close();
    }

    void stealFromShop() throws Exception {
        clear();
        long before = balance();
        open("shop netherite");
        for (String type : CLICK_TYPES) {
            for (int slot : new int[] {0, 5, 46, CONFIRM}) {
                if (!type.equals("PICKUP") && !(type.equals("QUICK_MOVE") && slot < 45)) {
                    click(slot, 0, type);
                }
            }
        }
        click(0, 0, "QUICK_MOVE"); // far too expensive
        close();
        check(count(null) == 0, "icons must not end up in the inventory");
        check(balance() == before, "and nothing may be charged");
    }

    void sellWindow() throws Exception {
        ItemStack pickaxe = new ItemStack(Items.DIAMOND_PICKAXE);
        pickaxe.setDamageValue(700);
        put(0, new ItemStack(Items.COBBLESTONE, 64));
        put(1, new ItemStack(Items.COBBLESTONE, 64));
        put(2, pickaxe);
        put(3, new ItemStack(Items.BEDROCK));
        put(9, new ItemStack(Items.DIRT, 20));
        int items = count(null);
        long before = balance();

        open("sell");
        for (int i = 0; i < 9; i++) {
            click(HOTBAR + i, 0, "QUICK_MOVE");
        }
        check(count(Items.COBBLESTONE) == 0 && count(Items.DIAMOND_PICKAXE) == 0, "shift-click moves goods into the window");
        check(count(Items.BEDROCK) == 1, "but not untraded items");
        for (String type : CLICK_TYPES) {
            if (!type.equals("PICKUP")) {
                click(CONFIRM, 0, type);
                click(46, 0, type);
            }
        }
        check(balance() == before, "only a click on the button sells");
        close();
        check(count(null) == items, "closing the window returns everything");
        check(balance() == before, "closing the window sells nothing");

        clear();
        put(0, new ItemStack(Items.COBBLESTONE, 10));
        put(9, new ItemStack(Items.COBBLESTONE, 64));
        put(10, new ItemStack(Items.BEDROCK));
        open("sell");
        click(47, 0, "PICKUP");
        check(count(Items.COBBLESTONE) == 10, "\"Add everything\" leaves the hotbar alone");
        click(CONFIRM, 0, "PICKUP");
        check(balance() > before, "the button pays");
        long after = balance();
        click(CONFIRM, 0, "PICKUP");
        close();
        check(balance() == after, "nothing is paid twice");
        check(count(null) == 11, "sold items are gone");
    }

    void history() throws Exception {
        clear();
        put(0, new ItemStack(Items.IRON_INGOT, 5));
        open("shop iron ingot");
        click(0, 1, "PICKUP");
        click(0, 1, "PICKUP");
        close();
        long left = balance();
        open("shop");
        click(47, 0, "PICKUP");
        pause(500);
        check(title().equals("History"), "the shop opens the history");
        screenshot("history");
        betterminecraft.economy.History.Entry newest = onServer(() -> economy().history().of(player().getUUID()).get(0));
        check(newest.text().equals("Sold 2 x Iron Ingot"), "both sales are the newest entry: " + newest.text());
        check(newest.balance == left, "with the balance");
        check(button(0).getItem() == Items.IRON_INGOT && button(0).getCount() == 2, "and its picture");
        for (String type : CLICK_TYPES) {
            click(0, 0, type);
        }
        check(count(Items.IRON_INGOT) == 3 && balance() == left, "the entries cannot be taken");
        click(47, 0, "PICKUP");
        click(47, 0, "PICKUP");
        check(button(0).getCount() != 2, "only what was spent");
        click(45, 0, "PICKUP");
        pause(500);
        check(title().equals("Shop"), "the door leads back");
        close();
        open("history");
        check(title().equals("History"), "/history opens it too");
        close();
        clear();
    }

    ItemStack button(int slot) throws Exception {
        return onServer(() -> player().containerMenu.getItems().get(slot).copy());
    }

    void sellHand() throws Exception {
        clear();
        for (int i = 0; i < 9; i++) {
            put(i, new ItemStack(Items.GOLD_INGOT, 2)); // whichever slot is selected
        }
        long before = balance();
        command("sell hand");
        check(count(Items.GOLD_INGOT) == 16 && balance() > before, "/sell hand sells the held stack");
        command("balance");
    }

    void saveFile() throws Exception {
        long before = balance();
        MinecraftServer server = client.getSingleplayerServer();
        onServer(() -> {
            server.saveAllChunks(true, true, true);
            return null;
        });
        Economy saved = new Economy(Compat.worldFolder(server).resolve("better-minecraft-mod/economy.properties"));
        check(saved.balance(player().getUUID()) == before, "the balance is saved together with the world");
        check(saved.debt(player().getUUID()) == 1_370_00, "and so is the debt");
    }

    void loans() throws Exception {
        clear();
        long before = balance();
        open("loan");
        check(debt() == 0, "nobody starts with a debt");
        screenshot("no-loan");
        click(23, 0, "PICKUP");
        check(debt() == 0, "the first limit is below $20,000");
        click(16, 0, "PICKUP");
        click(11, 0, "PICKUP");
        screenshot("ten-installments");
        click(9, 0, "PICKUP");
        click(25, 0, "PICKUP");
        long owes = Economy.FIRST_LIMIT + Economy.cost(Economy.FIRST_LIMIT, 10, 1);
        check(onServer(() -> economy().nextPayment(player().getUUID())) == owes / 10, "in ten daily installments");
        check(debt() == owes && balance() == before + Economy.FIRST_LIMIT, "the last button lends all of it");
        for (String type : CLICK_TYPES) {
            click(19, 0, type);
        }
        check(debt() == owes && count(null) == 0, "one loan at a time");
        waitFor("the countdown", 5, this::isTimerShown);
        click(12, 0, "PICKUP");
        waitFor("the countdown to hide", 5, () -> !isTimerShown());
        click(12, 0, "PICKUP");
        waitFor("the countdown to come back", 5, this::isTimerShown);
        click(28, 0, "PICKUP");
        click(28, 0, "PICKUP");
        check(onServer(() -> economy().untilPayment(player().getUUID(), Compat.now(client.getSingleplayerServer()))) > Economy.DAY,
            "an installment paid ahead gives another day");
        close();
        screenshot("countdown");
        open("loan");
        long due = onServer(() -> economy().untilPayment(player().getUUID(), Compat.now(client.getSingleplayerServer())));
        onServer(() -> {
            player().awardStat(net.minecraft.stats.Stats.DEATHS);
            return null;
        });
        waitFor("the bank to hear of the death", 5, () -> onServer(() -> economy().canPostpone(player().getUUID())));
        pause(1200);
        screenshot("loan");
        click(14, 0, "PICKUP");
        check(onServer(() -> economy().untilPayment(player().getUUID(), Compat.now(client.getSingleplayerServer()))) > due + Economy.DAY / 2,
            "a death puts off an installment");
        click(34, 0, "PICKUP");
        check(debt() == 0 && balance() > before - 100_00 && balance() < before, "repaying early costs little");
        waitFor("the countdown to end", 5, () -> !isTimerShown());
        close();

        command("loan borrow 10,000.01");
        command("loan borrow -5");
        check(debt() == 0, "no loans beyond the limit or below zero");
        borrowADayAgo(false);
        waitFor("the first installment", 5, () -> debt() == 8_360_00);
        command("loan repay all");
        check(debt() == 0 && onServer(() -> economy().limit(player().getUUID())) == 20_000_00, "a loan repaid early raises the limit by all of it");

        borrowADayAgo(true);
        waitFor("the interest", 5, () -> onServer(() -> economy().overdue(player().getUUID())) > 0);
        for (int i = 0; i < 9; i++) {
            put(i, new ItemStack(Items.GOLD_INGOT, 2));
        }
        long owed = debt();
        command("sell hand");
        check(debt() < owed && debt() > owed - 100_00, "the bank keeps a part of the sale");
        pause(1200);
        screenshot("overdue-bar");
        open("loan");
        screenshot("overdue");
        close();
        earn(30_000_00);
        command("loan repay all");
        check(debt() == 0, "/loan repay all repays everything");
        command("loan borrow 1000 4");
        check(debt() == 0, "four installments are not offered");
        command("loan borrow 1000 5 2");
        check(debt() == 0, "and paying every two days is not either");
        command("loan borrow $1,000 10 weekly");
        check(debt() == 1_370_00 && onServer(() -> economy().nextPayment(player().getUUID())) == 137_00, "/loan borrow lends money");
        open("shop");
        screenshot("shop-with-debt");
        click(52, 0, "PICKUP");
        waitFor("the loan window", 5, () -> title().equals("Bank loan"));
        close();
        clear();
    }

    /** The first installment is due at once. */
    void borrowADayAgo(boolean spendEverything) throws Exception {
        onServer(() -> {
            java.util.UUID id = player().getUUID();
            economy().borrow(id, Economy.FIRST_LIMIT, 5, 1, Compat.now(client.getSingleplayerServer()) - Economy.DAY);
            return spendEverything && economy().pay(id, economy().balance(id), "Test", "paper");
        });
    }

    boolean isTimerShown() throws Exception {
        return onServer(() -> BetterMinecraftMod.LOAN_TIMER.isShown(player().getUUID()));
    }

    Economy economy() throws java.io.IOException {
        return BetterMinecraftMod.economy(client.getSingleplayerServer());
    }

    long debt() throws Exception {
        return onServer(() -> economy().debt(player().getUUID()));
    }

    void superTools() throws Exception {
        clear();
        earn(2_000_000_00L);
        long before = balance();
        open("shop");
        click(21, 0, "PICKUP");
        click(31, 0, "PICKUP");
        waitFor("the tools page", 10, () -> title().equals("Super Tools"));
        pause(1000);
        screenshot("tools");
        click(21, 1, "SWAP");
        check(count(null) == 0 && balance() == before, "tools cannot be taken for free");
        click(21, 0, "PICKUP");
        waitFor("the upgrade window", 10, () -> title().equals("Upgrade"));
        check(count(null) == 1, "one tool is bought");
        SuperTool pickaxe = onServer(() -> SuperTool.of(held()));
        check(pickaxe != null && pickaxe.kind == SuperTool.Kind.PICKAXE && pickaxe.size == 3, "a 3x3 pickaxe");
        check(balance() == before - pickaxe.price(), "it costs its price");

        // The books are sorted by name: efficiency, fortune, mending, silk_touch, unbreaking
        before = balance();
        click(9, 0, "PICKUP");
        click(10, 0, "PICKUP");
        click(11, 0, "PICKUP");
        click(12, 0, "PICKUP");
        pause(500);
        screenshot("upgrade");
        java.util.Map<String, Integer> levels = onServer(() -> Enchants.get(held()));
        check(levels.toString().equals("{efficiency=6, fortune=1, unbreaking=3}"), "wrong enchantments " + levels);
        check(balance() == before - ToolPrices.step("efficiency", 6) - ToolPrices.step("fortune", 1), "only those two are charged");
        close();
        put(0, onServer(() -> SuperTool.of(held()).create(player())));

        check(dig(Blocks.STONE, false) == 9, "3x3 digs 9 blocks");
        check(dig(Blocks.STONE, true) == 1, "sneaking digs one");
        check(dig(Blocks.DIRT, false) == 1, "a pickaxe digs only one block of dirt");
        check(onServer(() -> held().getDamageValue()) <= 9, "digging must not use up much durability");

        onServer(() -> {
            held().setDamageValue(held().getMaxDamage() / 2);
            return null;
        });
        before = balance();
        long cost = onServer(() -> pickaxe.repairCost(held()));
        check(Math.abs(cost * 20 - pickaxe.price()) < 100_00, "half a repair costs 5% of a new one, not " + cost);
        command("repair");
        check(onServer(() -> held().getDamageValue()) == 0 && balance() == before - cost, "/repair repairs for money");
        command("repair");
        check(balance() == before - cost, "a repaired tool costs nothing");

        // Only money repairs super tools, but ordinary tools still work as always
        String anvils = onServer(() -> {
            ItemStack worn = pickaxe.create(player());
            worn.setDamageValue(500);
            ItemStack plain = new ItemStack(Items.DIAMOND_PICKAXE);
            plain.setDamageValue(500);
            ItemStack strong = plain.copy();
            Enchants.set(player(), strong, "efficiency", 10);
            ItemStack weak = plain.copy();
            Enchants.set(player(), weak, "efficiency", 1);
            return anvil(worn, worn.copy()) + " " + crafted(worn, worn.copy()) + " "
                + !anvil(strong, weak).isEmpty() + " " + Enchants.get(anvil(strong, weak)) + " " + !crafted(plain, plain.copy()).isEmpty();
        });
        ItemStack nothing = ItemStack.EMPTY;
        check(anvils.equals(nothing + " " + nothing + " true {efficiency=10} true"), "anvil and crafting: " + anvils);

        put(0, onServer(() -> new SuperTool(SuperTool.Kind.SHOVEL, 5).create(player())));
        check(dig(Blocks.DIRT, false) == 25, "5x5 digs 25 blocks");
        put(0, onServer(() -> new SuperTool(SuperTool.Kind.SHOVEL, 2).create(player())));
        check(dig(Blocks.DIRT, false) == 4, "2x2 digs 4 blocks");
        put(0, onServer(() -> new SuperTool(SuperTool.Kind.AXE, 1).create(player())));
        String trees = onServer(this::cutTrees);
        check(trees.equals("tree 0 placed leaves 1 house 4"), "wrong blocks left: " + trees);

        // It does break in the end, from normal use
        put(0, onServer(() -> new SuperTool(SuperTool.Kind.PICKAXE, 3).create(player())));
        onServer(() -> {
            held().setDamageValue(held().getMaxDamage() - 1);
            return null;
        });
        for (int i = 0; i < 200 && onServer(() -> SuperTool.of(held()) != null); i++) {
            dig(Blocks.STONE, false);
        }
        check(onServer(() -> SuperTool.of(held()) == null), "a worn out tool breaks");

        put(0, new ItemStack(Items.DIAMOND_PICKAXE));
        check(dig(Blocks.STONE, false) == 1, "ordinary tools dig one block");
        command("upgrade");
        waitFor("the upgrade window", 10, () -> title().equals("Upgrade"));
        close();
        clear();
    }

    void electricity() throws Exception {
        clear();
        onServer(() -> { // a platform high above the trees
            lab = position().above(60);
            for (int x = -3; x <= 14; x++) {
                for (int z = -4; z <= 8; z++) {
                    set(lab.offset(x, -1, z), Blocks.STONE.defaultBlockState());
                }
            }
            Compat.teleport(player(), (net.minecraft.server.level.ServerLevel) Compat.level(player()), lab.getX() + 0.5, lab.getY(), lab.getZ() + 0.5);
            return null;
        });
        pause(1500);
        clear();
        earn(2_000_000_00L);

        // Blueprint first, then materials
        long before = balance();
        open("shop");
        click(25, 0, "PICKUP");
        click(19, 0, "PICKUP");
        waitFor("the electricity page", 10, () -> title().equals("Electricity"));
        click(18, 0, "PICKUP");
        check(balance() == before - Machine.GENERATOR.cents, "the blueprint costs its price");
        click(18, 0, "PICKUP");
        check(balance() == before - Machine.GENERATOR.cents && count(null) == 0, "nothing is built without materials");
        int slot = 9;
        for (java.util.Map.Entry<String, Integer> e : Machine.GENERATOR.materials.entrySet()) {
            put(slot++, new ItemStack(Goods.item(e.getKey()), e.getValue()));
        }
        click(18, 0, "PICKUP");
        check(count(null) == 1, "building uses up exactly the materials");
        pause(1100);
        screenshot("electricity");
        close();

        // Coal -> conduits -> lamp, furnace and battery
        BlockPos generator = place(Machine.GENERATOR, 2, 0, 0, 0);
        BlockPos conduit = place(Machine.CONDUIT, 3, 0, 0, 0);
        BlockPos lamp = place(Machine.LAMP, 3, 1, 0, 0);
        place(Machine.CONDUIT, 4, 0, 0, 0);
        BlockPos battery = place(Machine.SMALL_BATTERY, 5, 0, 0, 0);
        BlockPos furnace = place(Machine.FURNACE, 4, 0, 1, 0);
        onServer(() -> {
            set(furnace.offset(0, 0, 1), Blocks.CHEST.defaultBlockState());
            return null;
        });
        check(property(conduit, BlockStateProperties.WEST) && property(conduit, BlockStateProperties.EAST)
            && property(conduit, BlockStateProperties.UP) && !property(conduit, BlockStateProperties.NORTH), "conduits connect to their neighbors");
        pause(1500);
        check(!property(lamp, BlockStateProperties.LIT), "no fuel, no light");
        clear();
        put(9, new ItemStack(Items.COAL, 20));
        openMachine(generator);
        click(54, 0, "PICKUP");
        check(count(null) == 0, "the generator takes the coal");
        close();
        put(9, new ItemStack(Items.COBBLESTONE, 2));
        openMachine(furnace);
        click(54, 0, "PICKUP");
        close();
        waitFor("smelted stone in the chest", 20, () -> onServer(() -> {
            net.minecraft.world.Container chest = net.minecraft.world.level.block.entity.HopperBlockEntity.getContainerAt(
                Compat.level(player()), furnace.offset(0, 0, 1));
            return chest.getItem(0).getItem() == Items.STONE && chest.getItem(0).getCount() == 2;
        }));
        check(property(lamp, BlockStateProperties.LIT), "the lamp shines");
        long stored = device(battery).energy;
        check(stored > 0 && stored <= 200, "the battery fills with what is left, but has " + stored);

        // 2 x 0.1 for the stone above, and 10 x 0.7 for iron: 7.2, and the rest is a chance for one more
        put(9, new ItemStack(Items.RAW_IRON, 10));
        openMachine(furnace);
        click(54, 0, "PICKUP");
        waitFor("ten smelted iron", 40, () -> device(furnace).experience >= 7000);
        check(device(furnace).experience == 7200, "a furnace earns what the game's own does, but has " + device(furnace).experience);
        pause(1100);
        screenshot("furnace-experience");
        int oldExperience = onServer(() -> player().totalExperience);
        click(53, 0, "PICKUP");
        close();
        waitFor("the experience", 10, () -> onServer(() -> player().totalExperience) >= oldExperience + 7);
        pause(1500);
        int gained = onServer(() -> player().totalExperience) - oldExperience;
        check(gained == 7 || gained == 8, "it is collected once, but gave " + gained);
        check(device(furnace).experience == 0, "nothing is left to collect");

        // Without conduits, through a hub
        BlockPos far = place(Machine.LAMP, 2, 0, 7, 0);
        pause(1500);
        check(!property(far, BlockStateProperties.LIT), "a lamp far away stays dark");
        BlockPos hub = place(Machine.HUB, 6, 0, 0, 0);
        pause(2500);
        check(property(far, BlockStateProperties.LIT), "a hub powers it");

        // A hub switches machines by name, a link powers a single one
        openMachine(far);
        click(47, 0, "PICKUP");
        waitFor("the name window", 10, () -> title().equals("Name this machine"));
        pause(500);
        onClient(() -> {
            client.player.connection.send(new net.minecraft.network.protocol.game.ServerboundRenameItemPacket("Porch light"));
            return null;
        });
        pause(500);
        click(2, 0, "PICKUP");
        waitFor("the named machine", 10, () -> title().equals("Porch light"));
        check(device(far).label().equals("Porch light"), "a machine can be named");
        screenshot("named");
        close();
        check(count(Items.NAME_TAG) == 0, "no name tag is left over");
        openMachine(hub);
        int row = onServer(() -> grid().around(Compat.level(player()), device(hub)).indexOf(device(far)));
        click(9 + row, 0, "PICKUP");
        screenshot("hub");
        close();
        pause(1500);
        check(!device(far).enabled && !property(far, BlockStateProperties.LIT) && property(lamp, BlockStateProperties.LIT), "only that lamp is switched off");
        onServer(() -> {
            grid().toggle(device(far));
            set(hub, Blocks.AIR.defaultBlockState());
            return null;
        });
        BlockPos link = place(Machine.LINK, 0, 0, 5, 500);
        BlockPos beside = place(Machine.LAMP, 3, 0, 7, 0);
        pause(1500);
        check(!property(far, BlockStateProperties.LIT), "a link that is not set powers nothing");
        openMachine(link);
        int target = onServer(() -> grid().around(Compat.level(player()), device(link)).indexOf(device(far)));
        click(9 + target, 0, "PICKUP");
        close();
        pause(2500);
        check(property(far, BlockStateProperties.LIT) && !property(beside, BlockStateProperties.LIT), "a link powers one lamp, not its neighbor");
        check(device(link).energy < 500 && device(link).energy > 480, "the lamp uses the energy of the link");
        BlockPos source = place(Machine.SMALL_BATTERY, -1, 0, 5, 9000);
        pause(2500);
        check(device(link).energy > 1000, "a battery beside the link fills it");
        onServer(() -> {
            for (BlockPos pos : new BlockPos[] {link, source, beside, far}) {
                set(pos, Blocks.AIR.defaultBlockState());
            }
            return null;
        });
        pause(1500);
        dropped();

        // Mining, with a charged battery placed from an item
        BlockPos cable = place(Machine.CONDUIT, 6, 0, 0, 0);
        BlockPos miner = place(Machine.MINER, 6, 0, 1, 0);
        BlockPos big = place(Machine.LARGE_BATTERY, 7, 0, 0, 800_000);
        openMachine(miner);
        click(9, 0, "PICKUP");
        close();
        check(device(miner).choice.equals("coal"), "the miner can be set");
        waitFor("coal", 25, () -> device(miner).out.getOrDefault("coal", 0) >= 3);

        // Breaking keeps the energy, an explosion half of it
        clear();
        onServer(() -> {
            set(cable, Blocks.AIR.defaultBlockState()); // so that the batteries below are on their own
            return null;
        });
        pause(1500);
        dropped();
        long inside = device(big).energy;
        check(inside > 750_000, "the energy of the item is used");
        onServer(() -> {
            player().gameMode.destroyBlock(big);
            return null;
        });
        check(dropped() == inside, "a broken battery keeps its energy");
        BlockPos second = place(Machine.LARGE_BATTERY, 10, 0, 5, 600_000);
        onServer(() -> {
            set(second, Blocks.AIR.defaultBlockState());
            return null;
        });
        pause(1500);
        check(dropped() == 300_000 && device(second) == null, "a destroyed battery loses half");

        // Portable battery and selling
        BlockPos medium = place(Machine.MEDIUM_BATTERY, 10, 0, 6, 100_000);
        clear();
        put(9, PowerItems.createPortable(0));
        openMachine(medium);
        click(20, 0, "PICKUP");
        close();
        check(onServer(() -> PowerItems.energy(Compat.inventory(player()).getItem(9))) == 10_000 && device(medium).energy == 90_000, "a portable battery is filled");
        BlockPos seller = place(Machine.SELLER, 13, 0, 3, 0);
        before = balance();
        openMachine(seller);
        click(24, 0, "PICKUP");
        close();
        long start = before;
        waitFor("the exporter to pay", 15, () -> balance() > start);
        check(balance() - before > 300_00 && balance() - before < 421_00, "10,000 E sell for about $400, not " + (balance() - before));

        // The whole trip, with real clicks for placing and opening
        clear();
        put(0, PowerItems.create(Machine.TELEPORTER, 5000));
        check(count(null) == 1, "the teleporter is in the hand");
        BlockPos floor = lab.offset(0, -1, 2);
        clickBlock(floor);
        BlockPos teleporter = floor.above();
        waitFor("the teleporter to be placed", 10, () -> device(teleporter) != null);
        check(device(teleporter).energy == 5000, "the placed teleporter is charged");
        clear();
        clickBlock(teleporter);
        waitFor("the teleporter window", 10, () -> title().equals("Teleporter"));
        click(9 + 6, 0, "PICKUP");
        click(9 + 6, 0, "PICKUP");
        check(device(teleporter).choice.equals((teleporter.getX() + 2000) + "," + teleporter.getZ()), "the target can be set");
        pause(500);
        screenshot("teleporter");
        close();
        command("teleporter " + (teleporter.getX() + 90_000) + " " + teleporter.getZ());
        check(onServer(() -> position().distManhattan(teleporter)) < 20, "too far for the energy inside");
        command("teleporter " + (teleporter.getX() + 2000) + " " + teleporter.getZ());
        waitFor("the trip", 60, () -> onServer(() -> position().getX() - teleporter.getX()) > 1900);
        check(count(PowerItems.returnRemote()) == 1, "a remote is handed out");
        pause(2000);
        onServer(() -> held().use(Compat.level(player()), player(), net.minecraft.world.InteractionHand.MAIN_HAND));
        waitFor("the way back", 30, () -> onServer(() -> position().distManhattan(teleporter)) < 20);
        pause(1000);
        check(count(null) == 0, "the remote works once");
        check(device(teleporter).energy == 3000, "2,000 blocks cost 2,000 E, but left " + device(teleporter).energy);
        look();
    }

    /** A second platform, for the machines that work on what is around them. */
    void defenses() throws Exception {
        onServer(() -> {
            lab = lab.above(30);
            for (int x = -10; x <= 24; x++) {
                for (int z = -10; z <= 14; z++) {
                    set(lab.offset(x, -1, z), Blocks.STONE.defaultBlockState());
                }
            }
            return null;
        });
        face(20.5, 0, 0.5, 0);
        pause(1000);
        clear();

        // Farm
        BlockPos farm = place(Machine.FARM, 0, 0, 0, 0);
        BlockPos plant = lab.offset(2, 0, 0);
        BlockPos empty = lab.offset(3, 0, 0);
        onServer(() -> {
            // Dry farmland without a plant can turn to dirt before the farm gets to it.
            BlockState wet = Blocks.FARMLAND.defaultBlockState().setValue(BlockStateProperties.MOISTURE, 7);
            set(plant.below(), wet);
            set(empty.below(), wet);
            set(plant, ((net.minecraft.world.level.block.CropBlock) Blocks.WHEAT).getStateForAge(7));
            return null;
        });
        put(9, new ItemStack(Items.CARROT, 5));
        openMachine(farm);
        click(54, 0, "PICKUP");
        close();
        check(count(Items.CARROT) == 0 && device(farm).in.get("carrot") == 5, "the farm takes seeds");
        BlockPos battery = place(Machine.LARGE_BATTERY, 0, 1, 0, 900_000);
        waitFor("the harvest", 10, () -> device(farm).out.getOrDefault("wheat", 0) == 1);
        waitFor("the farm to sow", 10, () -> onServer(() -> Compat.level(player()).getBlockState(empty).getBlock() == Blocks.CARROTS));
        check(onServer(() -> Compat.level(player()).getBlockState(plant).getBlock() == Blocks.WHEAT), "the wheat is replanted");
        waitFor("a second harvest", 40, () -> device(farm).out.getOrDefault("wheat", 0) >= 2);

        // Magnet and repair station share a chest
        BlockPos magnet = place(Machine.MAGNET, 0, 2, 0, 0);
        BlockPos chest = magnet.above();
        BlockPos station = place(Machine.REPAIR, 0, 4, 0, 0);
        onServer(() -> {
            set(chest, Blocks.CHEST.defaultBlockState());
            ItemStack worn = new ItemStack(Items.IRON_PICKAXE);
            worn.setDamageValue(6);
            chest(chest).setItem(20, worn);
            Block.popResource(Compat.level(player()), magnet.offset(3, 0, 0), new ItemStack(Items.DIAMOND, 7));
            return null;
        });
        place(Machine.CONDUIT, 1, 2, 0, 0);
        place(Machine.CONDUIT, 1, 3, 0, 0);
        place(Machine.CONDUIT, 1, 4, 0, 0);
        waitFor("the magnet", 15, () -> onServer(() -> chest(chest).getItem(0).getItem() == Items.DIAMOND && chest(chest).getItem(0).getCount() == 7));
        waitFor("the repair", 15, () -> onServer(() -> !chest(chest).getItem(20).isDamaged()));

        // Turret and fence. Named creepers are left alone by the turret.
        BlockPos hub = place(Machine.HUB, 0, 0, 1, 0);
        BlockPos turret = place(Machine.TURRET, 8, 0, 0, 0);
        net.minecraft.world.entity.monster.Creeper wild = creeper(8, 5, false);
        waitFor("the turret", 15, () -> onServer(() -> wild.getHealth() < 20));
        BlockPos fence = place(Machine.FENCE, 12, 0, 0, 0);
        place(Machine.FENCE, 13, 0, 0, 0);
        check(property(fence, BlockStateProperties.EAST) && !property(fence, BlockStateProperties.WEST), "fences connect");
        net.minecraft.world.entity.monster.Creeper tame = creeper(12, 0, true);
        waitFor("the fence", 15, () -> onServer(() -> tame.getHealth() < 20));
        onServer(() -> {
            tame.setPos(lab.getX() + 20.5, lab.getY(), lab.getZ() + 6.5);
            tame.setHealth(20);
            return null;
        });

        // Weapons
        clear();
        put(0, PowerItems.create(betterminecraft.power.EnergyWeapon.Kind.RAYGUN, 0));
        openMachine(battery);
        click(20, 0, "PICKUP");
        close();
        check(onServer(() -> PowerItems.energy(held())) == 20_000, "a battery charges a raygun, but it holds " + onServer(() -> PowerItems.energy(held())) + " in " + onServer(() -> held().toString()) + " and the battery " + device(battery).energy);
        face(20.5, 0, 0.5, 0);
        pause(1000);
        onServer(() -> held().use(Compat.level(player()), player(), net.minecraft.world.InteractionHand.MAIN_HAND));
        check(onServer(() -> tame.getHealth()) == 8, "the raygun hits, health is " + onServer(() -> tame.getHealth()));
        check(onServer(() -> PowerItems.energy(held())) == 19_800, "a shot takes energy");
        put(0, PowerItems.create(betterminecraft.power.EnergyWeapon.Kind.STUNNER, 150));
        pause(1000);
        onServer(() -> held().use(Compat.level(player()), player(), net.minecraft.world.InteractionHand.MAIN_HAND));
        check(onServer(() -> tame.getActiveEffects().size()) == 2, "the stunner stuns");
        float health = onServer(() -> tame.getHealth());
        pause(1500);
        onServer(() -> held().use(Compat.level(player()), player(), net.minecraft.world.InteractionHand.MAIN_HAND));
        check(onServer(() -> tame.getHealth()) == health, "an empty stunner does nothing");
        onServer(() -> {
            tame.removeAllEffects();
            tame.setHealth(20);
            BlockPos dispenser = lab.offset(20, 1, 4);
            set(dispenser, Blocks.DISPENSER.defaultBlockState().setValue(net.minecraft.world.level.block.DispenserBlock.FACING, net.minecraft.core.Direction.SOUTH));
            chest(dispenser).setItem(0, Compat.electricArrows(3));
            Compat.level(player()).setBlock(dispenser.above(), Blocks.REDSTONE_BLOCK.defaultBlockState(), 3);
            return null;
        });
        waitFor("the arrow", 10, () -> onServer(() -> tame.getActiveEffects().size() == 2));
        int ticks = onServer(() -> tame.getActiveEffects().iterator().next().getDuration());
        check(ticks > 40 && ticks <= 100, "an electric arrow stuns for five seconds, not " + ticks + " ticks");

        // Elevator
        BlockPos low = place(Machine.ELEVATOR, 22, 0, 0, 500);
        BlockPos high = place(Machine.ELEVATOR, 22, 9, 0, 500);
        face(22.5, 1, 0.5, 0);
        pause(1500);
        onClient(() -> {
            client.player.jumpFromGround();
            return null;
        });
        waitFor("the ride up", 5, () -> onServer(() -> Compat.feet(player()) - high.getY() >= 1));
        pause(1500);
        check(onServer(() -> Compat.feet(player()) - high.getY()) < 1.1, "the player stands on the upper floor");
        onServer(() -> {
            player().setShiftKeyDown(true);
            return null;
        });
        waitFor("the ride down", 5, () -> onServer(() -> Compat.feet(player()) - low.getY() < 2));
        check(device(low).energy >= 490 && device(high).energy >= 490, "a ride takes 10 E");
        onServer(() -> {
            player().setShiftKeyDown(false);
            return null;
        });
        face(10.5, 0, 12.5, 180);
        pause(2500);
        screenshot("defenses");
    }

    /** A third platform: power plants, the Nether, storage, shield, radar and suit. */
    void expansion() throws Exception {
        onServer(() -> {
            lab = lab == null ? position().above(60) : lab.above(25);
            for (int x = -4; x <= 34; x++) {
                for (int z = -6; z <= 14; z++) {
                    set(lab.offset(x, -1, z), Blocks.STONE.defaultBlockState());
                }
            }
            return null;
        });
        face(0.5, 0, 12.5, 180);
        pause(1000);
        clear();

        // A bioreactor takes plants out of a chest
        place(Machine.BIOREACTOR, 0, 0, 0, 0);
        BlockPos food = lab.offset(0, 1, 0);
        onServer(() -> {
            set(food, Blocks.CHEST.defaultBlockState());
            chest(food).setItem(3, new ItemStack(Items.CARROT, 3));
            chest(food).setItem(4, new ItemStack(Items.DIAMOND, 3));
            return null;
        });
        BlockPos small = place(Machine.SMALL_BATTERY, 1, 0, 0, 0);
        waitFor("the bioreactor", 25, () -> device(small).energy == 240);
        check(onServer(() -> chest(food).getItem(3).isEmpty() && chest(food).getItem(4).getCount() == 3), "it eats only plants");

        // A geothermal plant in the Nether powers a battery up here, while nobody is there
        BlockPos below = new BlockPos(1000, 140, 1000);
        net.minecraft.server.level.ServerLevel nether = nether();
        onServer(() -> {
            nether.getChunk(below.getX() >> 4, below.getZ() >> 4);
            nether.setBlock(below.below(), Blocks.LAVA.defaultBlockState(), 2 | 16);
            place(nether, below, Machine.GEOTHERMAL);
            place(nether, below.above(), Machine.RELAY);
            return null;
        });
        BlockPos home = place(Machine.RELAY, 5, 0, 0, 0);
        BlockPos stock = place(Machine.SMALL_BATTERY, 6, 0, 0, 0);
        BlockPos screen = place(Machine.SCREEN, 5, 1, 0, 0);
        waitFor("electricity from the Nether", 20, () -> device(stock).energy > 0);
        pause(6000);
        long arrived = device(stock).energy;
        pause(3000);
        check(device(stock).energy > arrived, "the Nether keeps working while nobody is there");
        check(device(stock).network.produced == 3 && device(stock).network.devices == 5, "one lava source makes 3 E");
        openMachine(screen);
        pause(1500);
        screenshot("screen");
        click(9 + 2, 0, "PICKUP");
        close();
        boolean here = device(home).enabled;
        check(here != onServer(() -> grid().at(nether, below.above()).enabled), "the control screen switches one relay off");
        waitFor("the networks to separate", 5, () -> device(stock).network.produced == 0);

        // Battery station
        BlockPos charger = place(Machine.CHARGER, 10, 0, 0, 0);
        BlockPos medium = place(Machine.MEDIUM_BATTERY, 11, 0, 0, 50_000);
        BlockPos crate = lab.offset(10, 1, 0);
        onServer(() -> {
            set(crate, Blocks.CHEST.defaultBlockState());
            return null;
        });
        put(9, PowerItems.createPortable(0));
        openMachine(charger);
        click(54, 0, "PICKUP");
        check(count(null) == 0 && onServer(() -> PowerItems.isPortable(chest(crate).getItem(0))), "a click puts the battery into the chest");
        waitFor("the station to charge", 15, () -> onServer(() -> PowerItems.energy(chest(crate).getItem(0)) == 10_000));
        waitFor("the bill", 5, () -> device(medium).energy == 40_000);
        click(22, 0, "PICKUP");
        close();
        waitFor("the station to empty the battery", 15, () -> device(medium).energy == 50_000);
        check(onServer(() -> PowerItems.energy(chest(crate).getItem(0))) == 0, "the battery is empty again");

        // Lightning
        java.util.List<BlockPos> collectors = new java.util.ArrayList<>();
        for (int i = 0; i < 8; i++) {
            collectors.add(place(Machine.LIGHTNING, 14 + 2 * i, 0, -3, 0));
        }
        waitFor("lightning", 60, () -> onServer(() -> {
            Compat.level(player()).setRainLevel(1);
            Compat.level(player()).setThunderLevel(1);
            return collectors.stream().anyMatch(pos -> device(pos).fuel == 100_000);
        }));
        onServer(() -> {
            Compat.level(player()).setRainLevel(0);
            Compat.level(player()).setThunderLevel(0);
            return null;
        });

        // Radar, then shield
        place(Machine.LARGE_BATTERY, 15, 0, 6, 1_000_000);
        BlockPos radar = place(Machine.RADAR, 14, 0, 6, 0);
        net.minecraft.world.entity.monster.Creeper near = creeper(14, 0, false);
        waitFor("the radar", 10, () -> device(radar).signals.stream().anyMatch(line -> line.matches("Creeper, [67] blocks to the north")));
        check(onServer(() -> near.getActiveEffects().size()) == 1, "the radar marks what it sees");
        net.minecraft.world.entity.monster.Creeper tame = creeper(12, 2, true);
        BlockPos shield = place(Machine.SHIELD, 16, 0, 6, 0);
        waitFor("the shield", 10, () -> onServer(() -> !near.isAlive()));
        check(onServer(() -> tame.isAlive()), "named monsters may stay");
        net.minecraft.world.entity.monster.Creeper outside = creeper(-11, 6, false);
        onServer(() -> {
            outside.setSwellDir(1);
            return null;
        });
        pause(500);
        check(onServer(() -> outside.isAlive() && outside.getSwellDir() == -1), "a creeper outside does not explode");
        check(device(shield).isActive(), "the shield has power");

        // Reactor, far enough away
        BlockPos reactor = place(Machine.REACTOR, 70, 0, 0, 0);
        BlockPos vault = place(Machine.VAULT, 70, 1, 0, 0);
        BlockPos[] water = {reactor.west(), reactor.east(), reactor.south()};
        onServer(() -> {
            for (int x = -2; x <= 2; x++) {
                for (int z = -2; z <= 2; z++) {
                    set(reactor.offset(x, -1, z), Blocks.STONE.defaultBlockState());
                    if (x != 0 || z != 0) {
                        set(reactor.offset(x, 0, z), Blocks.STONE.defaultBlockState());
                    }
                }
            }
            for (BlockPos pos : water) {
                set(pos, Blocks.WATER.defaultBlockState());
            }
            return null;
        });
        put(9, new ItemStack(PowerItems.uraniumRod(), 2));
        openMachine(reactor);
        click(54, 0, "PICKUP");
        close();
        check(count(null) == 0, "the reactor takes rods");
        waitFor("the reactor", 10, () -> device(vault).energy >= 4000);
        check(device(reactor).heat == 0, "water cools it");
        onServer(() -> {
            set(water[0], Blocks.STONE.defaultBlockState());
            return null;
        });
        waitFor("it to get hot", 10, () -> device(reactor).heat >= 6);
        onServer(() -> {
            device(reactor).heat = 94;
            return null;
        });
        waitFor("the explosion", 15, () -> device(reactor) == null);
        check(onServer(() -> Compat.level(player()).getBlockState(water[1]).isAir() || Compat.level(player()).getBlockState(water[1]).getBlock() != Blocks.STONE),
            "nothing is left");
        waitFor("the vault to be gone or saved", 5, () -> device(vault) == null || device(vault).energy > 0);

        suit(place(Machine.LARGE_BATTERY, 0, 0, 5, 500_000));
    }

    /** Everything that has electricity keeps working while the player is thousands of blocks away. */
    void farAway() throws Exception {
        onServer(() -> {
            BlockPos corner = position().above(40); // the platform starts at the edge of a chunk
            lab = new BlockPos((corner.getX() >> 4) * 16 + 64, corner.getY(), (corner.getZ() >> 4) * 16);
            for (int x = -2; x <= 24; x++) {
                for (int z = 0; z <= 3; z++) {
                    set(lab.offset(x, -1, z), Blocks.STONE.defaultBlockState());
                }
            }
            return null;
        });
        clear();
        face(20, 0, 2.5, 180);
        pause(1000);
        // Far apart, because the game also loads what is next to a chunk that stays loaded
        BlockPos generator = place(Machine.GENERATOR, 1, 0, 0, 0);
        BlockPos generator2 = place(Machine.GENERATOR, 1, 1, 0, 0);
        BlockPos stock = place(Machine.SMALL_BATTERY, 2, 0, 0, 0);
        BlockPos battery = place(Machine.LARGE_BATTERY, 20, 0, 0, 900_000);
        BlockPos charged = place(Machine.MINER, 21, 0, 0, 0);
        BlockPos link = place(Machine.LINK, 136, 0, 0, 9000);
        BlockPos linked = place(Machine.MINER, 145, 0, 0, 0);
        BlockPos without = place(Machine.MINER, -100, 0, 0, 0);
        onServer(() -> {
            device(generator).fuel = 10_000;
            device(generator2).fuel = 10_000;
            grid().choose(device(charged), "coal");
            grid().choose(device(linked), "coal");
            grid().choose(device(without), "coal");
            grid().link(device(link), device(linked));
            return null;
        });
        pause(2500);
        check(device(charged).isActive() && device(linked).isActive() && !device(without).isActive(), "both miners have power");
        BlockPos home = lab;
        onServer(() -> {
            set(new BlockPos(home.getX() + 5000, 199, home.getZ()), Blocks.STONE.defaultBlockState());
            Compat.teleport(player(), (net.minecraft.server.level.ServerLevel) Compat.level(player()), home.getX() + 5000.5, 200, home.getZ() + 0.5);
            return null;
        });
        waitFor("the area without electricity to unload", 60, () -> onServer(() -> !Compat.level(player()).hasChunkAt(without)));
        long[] before = {device(stock).energy, device(battery).energy, device(link).energy};
        int coal = device(charged).out.getOrDefault("coal", 0) + device(linked).out.getOrDefault("coal", 0);
        pause(30_000);
        long[] after = {device(stock).energy, device(battery).energy, device(link).energy};
        int mined = device(charged).out.getOrDefault("coal", 0) + device(linked).out.getOrDefault("coal", 0) - coal;
        System.out.println("PLAYTEST far away: " + java.util.Arrays.toString(before) + " -> " + java.util.Arrays.toString(after) + ", coal " + mined);
        check(onServer(() -> position().distManhattan(home)) > 4000, "the player is far away");
        check(after[0] - before[0] >= 400, "the power plant keeps working");
        check(before[1] - after[1] >= 400, "a miner with a battery keeps working");
        check(before[2] - after[2] >= 400, "a miner with a wireless link keeps working");
        check(mined > 0, "the miners find coal");
        onServer(() -> {
            set(link, Blocks.AIR.defaultBlockState());
            return null;
        });
        waitFor("the miner without a link to unload", 60, () -> onServer(() -> !Compat.level(player()).hasChunkAt(linked)));
        face(20, 0, 2.5, 180);
        pause(3000);
    }

    /** How much of a hard hit comes through the armor. */
    float damage() throws Exception {
        return onServer(() -> {
            player().setHealth(20);
            player().hurtServer((ServerLevel) Compat.level(player()), player().damageSources().cactus(), 20);
            float lost = 20 - player().getHealth();
            player().setHealth(20);
            return lost;
        });
    }

    void suit(BlockPos battery) throws Exception {
        betterminecraft.power.SuitPiece.Kind[] kinds = betterminecraft.power.SuitPiece.Kind.values();
        face(0.5, 0, 9.5, 180);
        onServer(() -> {
            player().setHealth(20);
            return null;
        });
        for (int i = 0; i < 4; i++) {
            put(39 - i, PowerItems.create(kinds[i], 0));
        }
        pause(500);
        check(!onClient(() -> Compat.abilities(client.player).mayfly), "an empty suit does not fly");
        float suit = damage();
        for (int i = 0; i < 4; i++) {
            put(39 - i, new ItemStack(new net.minecraft.world.item.Item[] {Items.NETHERITE_HELMET, Items.NETHERITE_CHESTPLATE,
                Items.NETHERITE_LEGGINGS, Items.NETHERITE_BOOTS}[i]));
        }
        pause(500);
        float netherite = damage();
        check(Math.abs(netherite / suit - 3.5) < 0.1, "the suit is 3.5 times as strong as netherite: " + netherite + " and " + suit);
        for (int i = 0; i < 4; i++) {
            put(39 - i, PowerItems.create(kinds[i], 0));
        }
        face(0.5, 40, 9.5, 180); // and down, without energy
        waitFor("the landing", 15, () -> onServer(() -> Compat.feet(player()) < lab.getY() + 0.1));
        pause(500);
        check(onServer(() -> player().getHealth()) == 20, "an empty suit prevents fall damage as well");
        openMachine(battery);
        click(20, 0, "PICKUP");
        close();
        check(onServer(() -> PowerItems.energy(worn())) > 99_000, "a battery charges the suit that is worn");
        waitFor("the suit", 5, () -> onClient(() -> Compat.abilities(client.player).mayfly));
        check(onServer(() -> player().getArmorValue()) == 20, "the suit protects");
        thirdPerson(true);
        pause(1500);
        screenshot("suit");
        thirdPerson(false);
        face(0.5, 14, 9.5, 180); // and down
        waitFor("the landing", 10, () -> onServer(() -> Compat.feet(player()) < lab.getY() + 0.1));
        pause(500);
        check(onServer(() -> player().getHealth()) == 20, "the suit prevents fall damage");
        face(0.5, 6, 9.5, 180);
        onClient(() -> {
            Compat.abilities(client.player).flying = true;
            client.player.onUpdateAbilities();
            return null;
        });
        waitFor("the flight", 5, () -> onServer(() -> Compat.abilities(player()).flying));
        onServer(() -> {
            PowerItems.charge(worn(), 100);
            return null;
        });
        waitFor("the suit to run out", 10, () -> onServer(() -> !Compat.abilities(player()).mayfly));
        pause(300);
        check(!onClient(() -> Compat.abilities(client.player).mayfly), "no energy, no flying");
        check(onServer(() -> player().getActiveEffects().stream().anyMatch(effect -> effect.getDuration() > 300)), "the player glides down");
        for (int i = 36; i < 40; i++) {
            put(i, ItemStack.EMPTY);
        }
    }

    /** Shots out of the hand of the suit, a battery to load it again, and clicks that must not shoot. */
    void repulsor() throws Exception {
        onServer(() -> {
            lab = position().above(40);
            for (int x = -8; x <= 8; x++) {
                for (int z = -16; z <= 4; z++) {
                    set(lab.offset(x, -1, z), Blocks.STONE.defaultBlockState());
                }
            }
            return null;
        });
        clear();
        face(0.5, 0, 0.5, 180);
        betterminecraft.power.SuitPiece.Kind[] kinds = betterminecraft.power.SuitPiece.Kind.values();
        net.minecraft.world.entity.monster.zombie.Zombie zombie = onServer(() -> {
            net.minecraft.world.entity.monster.zombie.Zombie one = new net.minecraft.world.entity.monster.zombie.Husk( // does not burn in the sun
                net.minecraft.world.entity.EntityTypes.HUSK, Compat.level(player()));
            one.setNoAi(true);
            one.setPos(lab.getX() + 0.5, lab.getY(), lab.getZ() - 9.5);
            one.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(200);
            one.setHealth(200);
            Compat.level(player()).addFreshEntity(one);
            return one;
        });
        pause(1000);
        aim(0);
        for (int i = 1; i < 4; i++) {
            put(39 - i, PowerItems.create(kinds[i], 0));
        }
        use();
        check(onServer(zombie::getHealth) == 200, "three parts do not shoot");
        put(39, PowerItems.create(kinds[0], 0));
        use();
        pause(1500);
        check(onServer(zombie::getHealth) == 200 && PowerItems.repulsor(worn()) == 0, "an empty repulsor does not shoot");

        // It loads itself from a battery
        put(9, PowerItems.createPortable(10_000));
        use();
        pause(500);
        check(onServer(() -> PowerItems.repulsor(worn())) == 0, "loading takes a moment");
        waitFor("the battery to load", 5, () -> onServer(() -> PowerItems.repulsor(worn()) == 6000));
        check(onServer(() -> PowerItems.energy(Compat.inventory(player()).getItem(9))) == 4000, "the battery pays for it");
        check(onServer(() -> PowerItems.energy(worn())) == 0, "the energy for flying stays apart");

        screenshot("repulsor-idle");
        use();
        pause(20);
        screenshot("repulsor-shot");
        pause(400);
        screenshot("repulsor-after");
        float hurt = 200 - onServer(zombie::getHealth);
        check(hurt > 8 && hurt <= 10, "a shot does about 10 damage, not " + hurt);
        check(onServer(() -> PowerItems.repulsor(worn())) == 5700, "a shot takes 300 E");
        check(onServer(zombie::getDeltaMovement) != null, "it is pushed");
        thirdPerson(true);
        pause(1000);
        use();
        pause(60);
        screenshot("repulsor-front");
        thirdPerson(false);
        pause(700);

        // The magazine is empty after 20 shots, however fast somebody clicks
        long end = System.nanoTime() + 40_000_000_000L;
        while (onServer(() -> PowerItems.repulsor(worn())) >= 300) {
            check(System.nanoTime() < end, "it has to run out");
            long before = onServer(() -> PowerItems.repulsor(worn()));
            use();
            use();
            pause(100);
            check(before - onServer(() -> PowerItems.repulsor(worn())) <= 300, "one shot at a time");
            pause(450);
        }
        hurt = 200 - onServer(zombie::getHealth);
        check(hurt > 170, "20 shots hit, with " + hurt + " damage");

        // With the battery in the hand; what is left is not enough for all shots
        pause(1000);
        put(9, ItemStack.EMPTY);
        put(0, PowerItems.createPortable(4000));
        use();
        waitFor("the battery in the hand to load", 5, () -> onServer(() -> PowerItems.repulsor(worn()) == 4000));

        // Hands are busy with other things
        clear();
        put(0, new ItemStack(Items.STICK));
        use();
        pause(300);
        check(onServer(() -> PowerItems.repulsor(worn())) == 4000, "only an empty hand shoots");
        clear();
        BlockPos chest = lab.offset(0, 0, -2);
        onServer(() -> {
            set(chest, Blocks.CHEST.defaultBlockState());
            return null;
        });
        aim(30);
        pause(500);
        use();
        waitFor("the chest", 5, () -> title().equals("Chest"));
        close();
        check(onServer(() -> PowerItems.repulsor(worn())) == 4000, "a chest opens as always");

        // The window of a battery fills both
        BlockPos battery = place(Machine.LARGE_BATTERY, 3, 0, 0, 500_000);
        openMachine(battery);
        click(20, 0, "PICKUP");
        close();
        check(onServer(() -> PowerItems.repulsor(worn()) == 6000 && PowerItems.energy(worn()) > 99_000), "a battery charges both");

        // In the air, because flying ends on the ground
        waitFor("the suit", 5, () -> onClient(() -> Compat.abilities(client.player).mayfly));
        face(0.5, 6, 0.5, 180);
        onClient(() -> {
            Compat.abilities(client.player).flying = true;
            client.player.onUpdateAbilities();
            return null;
        });
        waitFor("the flight", 5, () -> onServer(() -> Compat.abilities(player()).flying));
        use();
        pause(300);
        check(onServer(() -> PowerItems.repulsor(worn())) == 5700, "it shoots while flying");
        onServer(() -> {
            zombie.discard();
            return null;
        });
        for (int i = 36; i < 40; i++) {
            put(i, ItemStack.EMPTY);
        }
        pause(1500);
    }

    // --- jobs

    Careers careers() {
        return BetterMinecraftMod.careers(client.getSingleplayerServer());
    }

    MissionBoard board() {
        return BetterMinecraftMod.missions(client.getSingleplayerServer());
    }

    /** Leaves all careers and begins this one, at this level or higher. */
    void become(Career career, int level) throws Exception {
        onServer(() -> {
            for (Career other : Career.values()) {
                careers().leave(player().getUUID(), other);
            }
            check(careers().join(player().getUUID(), career), "a " + career.title);
            while (careers().level(player().getUUID(), career) < level) {
                careers().earn(player().getUUID(), career, 10_00);
            }
            return null;
        });
        pause(2200); // so that the builder's blocks are counted
    }

    /** What the player earns with this, in cents. */
    long pay(Callable<Object> work) throws Exception {
        pause(1100);
        long before = balance();
        onServer(work);
        pause(2200);
        return balance() - before;
    }

    boolean hasMission() throws Exception {
        return onServer(() -> board().current(player().getUUID()) != null);
    }

    int finished() throws Exception {
        return onServer(() -> economy().missionsFinished(player().getUUID()));
    }

    Mission begin(Mission.Kind kind, int level) throws Exception {
        return onServer(() -> JobCheats.begin(player(), kind, level));
    }

    /** Takes the player to a place on the ground, and waits until it is there. */
    void goTo(double x, double z) throws Exception {
        onServer(() -> {
            ServerLevel level = (ServerLevel) Compat.level(player());
            level.getChunk((int) Math.floor(x) >> 4, (int) Math.floor(z) >> 4);
            Compat.teleport(player(), level, x, Compat.ground(level, (int) Math.floor(x), (int) Math.floor(z)), z);
            return null;
        });
        pause(1200);
    }

    /** Nobody wants to fight or dig under water. */
    void dry(Mission mission) throws Exception {
        onServer(() -> {
            ServerLevel level = (ServerLevel) Compat.level(player());
            int x = JobCheats.x(mission);
            int z = JobCheats.z(mission);
            check(level.getFluidState(new BlockPos(x, Compat.ground(level, x, z) - 1, z)).isEmpty(), mission.title() + " is on land");
            return null;
        });
    }

    /** Beats everybody who is there now. */
    void beat(Mission mission) throws Exception {
        onServer(() -> {
            for (LivingEntity enemy : JobCheats.enemies(player(), mission)) {
                enemy.hurtServer((ServerLevel) Compat.level(player()), player().damageSources().playerAttack(player()), 100_000);
            }
            return null;
        });
        pause(700);
    }

    void waitForStep(Mission mission, int step) throws Exception {
        waitFor(mission.title() + ", step " + step, 30, () -> onServer(() -> JobCheats.step(mission) >= step));
    }

    /** Turns to the enemies, so that the picture shows them. */
    void picture(Mission mission, String name) throws Exception {
        onServer(() -> {
            java.util.List<LivingEntity> enemies = JobCheats.enemies(player(), mission);
            Entity boss = JobCheats.boss(player(), mission);
            Entity at = boss != null ? boss : enemies.isEmpty() ? JobCheats.customer(player(), mission) : enemies.get(0);
            if (at != null) {
                player().lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, at.getEyePosition());
            }
            return null;
        });
        pause(900);
        screenshot("mission-" + name);
    }

    void safe(boolean safe) throws Exception {
        onServer(() -> {
            player().getAbilities().invulnerable = safe;
            player().onUpdateAbilities();
            player().setHealth(player().getMaxHealth());
            return null;
        });
    }

    <T extends Entity> T spawn(String id) {
        @SuppressWarnings("unchecked")
        T entity = (T) net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getValue(net.minecraft.resources.Identifier.withDefaultNamespace(id))
            .create((ServerLevel) Compat.level(player()), net.minecraft.world.entity.EntitySpawnReason.COMMAND);
        entity.setPos(player().getX() + 2, player().getY(), player().getZ());
        Compat.level(player()).addFreshEntity(entity);
        return entity;
    }

    void kill(String id) throws Exception {
        onServer(() -> {
            LivingEntity victim = spawn(id);
            return victim.hurtServer((ServerLevel) Compat.level(player()), player().damageSources().playerAttack(player()), 1000);
        });
    }

    /** Places the held item on the block below, like a player. */
    void placeOn(BlockPos ground, ItemStack stack) throws Exception {
        onServer(() -> {
            player().setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, stack);
            return stack.useOn(new net.minecraft.world.item.context.UseOnContext(player(), net.minecraft.world.InteractionHand.MAIN_HAND,
                new net.minecraft.world.phys.BlockHitResult(Compat.center(ground).add(0, 0.5, 0), net.minecraft.core.Direction.UP, ground, false)));
        });
    }

    void breakAt(BlockPos pos) throws Exception {
        onServer(() -> player().gameMode.destroyBlock(pos));
    }

    void jobs() throws Exception {
        java.util.List<String> unknown = onServer(() -> JobCheats.unknownStructures(player()));
        check(unknown.isEmpty(), "these structures do not exist: " + unknown);
        clear();
        jobsWindow();
        careersPay();
        perks();
        missions();
        onServer(() -> client.getSingleplayerServer().saveEverything(true, true, true));
        java.nio.file.Path folder = Compat.worldFolder(client.getSingleplayerServer()).resolve("better-minecraft-mod");
        check(Files.exists(folder.resolve("careers.properties")) && Files.exists(folder.resolve("missions.properties")), "everything is saved");
        clear();
    }

    int chosen() throws Exception {
        return onServer(() -> careers().chosen(player().getUUID()).size());
    }

    void jobsWindow() throws Exception {
        long before = balance();
        open("jobs");
        screenshot("jobs");
        for (String type : CLICK_TYPES) {
            for (int slot : new int[] {10, 29, 40}) {
                if (!type.equals("PICKUP")) {
                    click(slot, 0, type);
                }
            }
        }
        check(chosen() == 0 && !hasMission() && count(null) == 0, "only a plain click does something");
        click(10, 0, "PICKUP");
        click(11, 0, "PICKUP");
        check(chosen() == 2, "a miner and a hunter");
        click(12, 0, "PICKUP");
        check(chosen() == 2, "but no third career");
        screenshot("jobs-two-careers");
        click(10, 0, "PICKUP");
        check(chosen() == 1, "a second click leaves it");
        click(29, 0, "PICKUP");
        check(hasMission(), "a click begins the mission, but: " + lines(49));
        click(31, 0, "PICKUP");
        waitFor("the bar", 5, () -> onServer(() -> BetterMinecraftMod.MISSIONS.isShown(player().getUUID())));
        screenshot("jobs-mission-taken");
        click(40, 1, "PICKUP");
        check(hasMission(), "a right-click alone does not give up");
        click(40, 1, "QUICK_MOVE");
        check(!hasMission() && balance() == before, "giving up costs nothing");
        waitFor("the bar to hide", 5, () -> !onServer(() -> BetterMinecraftMod.MISSIONS.isShown(player().getUUID())));
        close();
    }

    void careersPay() throws Exception {
        BlockPos ground = onServer(() -> {
            BlockPos corner = position().offset(3, 30, 3);
            for (int x = 0; x < 12; x++) {
                for (int y = 0; y < 5; y++) {
                    set(corner.offset(x, y, 0), y == 0 ? Blocks.DIRT.defaultBlockState() : Blocks.AIR.defaultBlockState());
                }
            }
            return corner;
        });
        BlockPos up = ground.above();
        safe(true);

        // Mining
        put(0, new ItemStack(Items.DIAMOND_PICKAXE));
        select(0);
        check(pay(() -> {
            set(up, Blocks.IRON_ORE.defaultBlockState());
            return player().gameMode.destroyBlock(up);
        }) == 0, "only miners are paid for mining");
        become(Career.MINER, 1);
        check(pay(() -> {
            set(up, Blocks.IRON_ORE.defaultBlockState());
            return player().gameMode.destroyBlock(up);
        }) == 15_00, "a miner gets $15 for iron ore");
        screenshot("career-pay");
        placeOn(ground, new ItemStack(Items.IRON_ORE));
        check(pay(() -> player().gameMode.destroyBlock(up)) == 0, "but not for ore the player has placed");
        placeOn(ground, new ItemStack(Items.GOLD_ORE));
        check(pay(() -> player().gameMode.destroyBlock(up)) == 0, "also not if the first one of its kind was placed");
        check(pay(() -> {
            set(up, Blocks.GOLD_ORE.defaultBlockState());
            betterminecraft.jobs.Work.placedFor(client.getSingleplayerServer(), player().getUUID(), Blocks.GOLD_ORE.defaultBlockState());
            return player().gameMode.destroyBlock(up);
        }) == 0, "and not for ore that a drone has placed");
        check(pay(() -> {
            set(up, Blocks.GOLD_ORE.defaultBlockState());
            return player().gameMode.destroyBlock(up);
        }) > 0, "but for a real one");

        // Farming
        become(Career.FARMER, 1);
        check(pay(() -> {
            set(up, Blocks.WHEAT.defaultBlockState());
            return player().gameMode.destroyBlock(up);
        }) == 0, "unripe wheat pays nothing");
        check(pay(() -> {
            set(up, Blocks.WHEAT.defaultBlockState().setValue(BlockStateProperties.AGE_7, 7));
            return player().gameMode.destroyBlock(up);
        }) == 2_00, "ripe wheat pays");
        check(pay(() -> {
            Animal mother = spawn("cow");
            Animal father = spawn("cow");
            mother.setInLove(player());
            father.setInLove(player());
            mother.spawnChildFromBreeding((ServerLevel) Compat.level(player()), father);
            return null;
        }) == 15_00, "a calf pays");
        check(pay(() -> {
            net.minecraft.world.entity.TamableAnimal wolf = spawn("wolf");
            wolf.tame(player());
            return null;
        }) == 60_00, "a tame wolf pays");

        // Hunting
        become(Career.HUNTER, 1);
        long before = balance();
        kill("creeper");
        kill("cow");
        pause(700);
        check(balance() == before + 15_00, "a creeper pays, a cow does not");
        become(Career.HUNTER, 45);
        before = balance();
        for (int i = 0; i < 39; i++) {
            kill("creeper");
        }
        pause(700);
        long good = balance() - before;
        before = balance();
        for (int i = 0; i < 39; i++) {
            kill("creeper");
        }
        pause(700);
        check(balance() - before < good * 0.35, "a monster farm pays less: " + good + " and then " + (balance() - before));

        // Fishing
        become(Career.FISHER, 1);
        check(pay(() -> {
            player().awardStat(net.minecraft.stats.Stats.FISH_CAUGHT, 2);
            return null;
        }) == 40_00, "two fish pay $40");

        // Building
        become(Career.BUILDER, 1);
        before = balance();
        for (int i = 0; i < 4; i++) {
            placeOn(ground.offset(i, 0, 0), new ItemStack(Items.OAK_PLANKS));
        }
        pause(2200);
        check(balance() == before + 4 * 50, "four planks pay $2");
        breakAt(up);
        placeOn(ground, new ItemStack(Items.OAK_PLANKS));
        pause(2200);
        check(balance() == before + 4 * 50, "the same place again pays nothing");

        // Exploring
        become(Career.EXPLORER, 1);
        check(pay(() -> {
            BlockPos at = ground.offset(9, 1, 0);
            set(at, Blocks.CHEST.defaultBlockState());
            net.minecraft.world.level.block.entity.ChestBlockEntity chest = (net.minecraft.world.level.block.entity.ChestBlockEntity) Compat.level(player()).getBlockEntity(at);
            chest.setLootTable(net.minecraft.world.level.storage.loot.BuiltInLootTables.SIMPLE_DUNGEON);
            chest.unpackLootTable(player());
            return null;
        }) == 75_00, "a treasure chest pays");
        BlockPos here = onServer(() -> position());
        before = balance();
        goTo(here.getX() + 200, here.getZ());
        pause(2200);
        long found = balance() - before;
        check(found >= 10_00, "new land pays");
        before = balance();
        goTo(here.getX(), here.getZ());
        pause(2200);
        check(balance() == before, "known land does not");
    }

    void perks() throws Exception {
        become(Career.MINER, 10);
        put(0, new ItemStack(Items.DIAMOND_PICKAXE));
        select(0);
        waitFor("haste", 5, () -> onServer(() -> player().hasEffect(net.minecraft.world.effect.MobEffects.HASTE)));
        put(0, ItemStack.EMPTY);
        waitFor("haste to end", 5, () -> !onServer(() -> player().hasEffect(net.minecraft.world.effect.MobEffects.HASTE)));
        become(Career.FISHER, 15);
        put(0, new ItemStack(Items.FISHING_ROD));
        waitFor("luck", 5, () -> onServer(() -> player().hasEffect(net.minecraft.world.effect.MobEffects.LUCK)));
        double reach = onServer(() -> player().blockInteractionRange());
        become(Career.BUILDER, 25);
        check(onServer(() -> player().blockInteractionRange()) == reach + 2, "a builder reaches further");
        double speed = onServer(() -> player().getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED));
        become(Career.EXPLORER, 50);
        double faster = onServer(() -> player().getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED));
        check(Math.abs(faster / speed - 1.25) < 0.01, "an explorer is 25% faster: " + faster / speed);
        check(onServer(() -> player().blockInteractionRange()) == reach, "the builder's arms are gone");
        onServer(() -> {
            careers().leave(player().getUUID(), Career.EXPLORER);
            return null;
        });
        pause(1200);
        check(onServer(() -> player().getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED)) == speed, "as fast as before");
        clear();
    }

    void missions() throws Exception {
        int done = finished();
        safe(true);

        // An outlaw who fights back
        long before = balance();
        Mission mission = begin(Mission.Kind.BOUNTY, 1);
        Mission bounty = mission;
        check(onServer(() -> JobCheats.enemies(player(), bounty).isEmpty()), "nobody is there yet");
        goTo(JobCheats.x(mission) + 9, JobCheats.z(mission) + 9);
        waitForStep(mission, 1);
        dry(mission);
        safe(false);
        waitFor("the gang to attack", 20, () -> onServer(() -> {
            player().setHealth(player().getMaxHealth());
            return JobCheats.enemies(player(), bounty).stream().anyMatch(enemy -> ((net.minecraft.world.entity.Mob) enemy).getTarget() == player());
        }));
        picture(mission, "bounty");
        safe(true);
        beat(mission);
        waitFor("the bounty", 5, () -> !hasMission());
        check(finished() == ++done && balance() == before + bounty.pay, "the bounty is paid");
        check(onServer(() -> Compat.inventory(player()).countItem(Compat.item(bounty.item))) >= bounty.count, "and " + Missions.reward(bounty) + " on top");

        // Beasts of every size
        for (int level = 1; level <= 3; level++) {
            Mission beast = begin(Mission.Kind.BEAST, level);
            goTo(JobCheats.x(beast) + 9, JobCheats.z(beast) + 9);
            waitForStep(beast, 1);
            dry(beast);
            picture(beast, "beast-" + level);
            beat(beast);
            waitFor("the beast", 5, () -> !hasMission());
            check(finished() == ++done, "the beast is dead");
        }

        // A parcel: one ambush on the way, the other at the end
        Mission parcel = begin(Mission.Kind.DELIVERY, 2);
        pause(700);
        check(onServer(() -> Missions.carriesParcel(player())), "the teleporter refuses parcels");
        BlockPos start = JobCheats.start(parcel);
        goTo(start.getX() + (JobCheats.x(parcel) - start.getX()) * 0.4, start.getZ() + (JobCheats.z(parcel) - start.getZ()) * 0.4);
        waitForStep(parcel, 1);
        picture(parcel, "ambush");
        beat(parcel);
        goTo(JobCheats.x(parcel) + 10, JobCheats.z(parcel));
        waitForStep(parcel, 2);
        check(onServer(() -> JobCheats.customer(player(), parcel) == null), "the customer hides from the bandits");
        beat(parcel);
        waitFor("the customer", 10, () -> onServer(() -> JobCheats.customer(player(), parcel) != null));
        picture(parcel, "customer");
        check(hasMission(), "the customer wants the parcel in hand");
        goTo(JobCheats.x(parcel) + 1.5, JobCheats.z(parcel) + 0.5);
        waitFor("the delivery", 5, () -> !hasMission());
        check(finished() == ++done, "the parcel is delivered");
        waitFor("the customer to leave", 5, () -> onServer(() -> JobCheats.left(player()) == 0));

        // A parcel that is lost
        begin(Mission.Kind.DELIVERY, 1);
        pause(700);
        onServer(() -> {
            player().awardStat(net.minecraft.stats.Stats.DEATHS);
            return null;
        });
        waitFor("the loss", 5, () -> !hasMission());
        check(finished() == done, "a dead courier is not paid");

        // Treasure
        Mission treasure = begin(Mission.Kind.TREASURE, 2);
        for (int step = 1; step <= JobCheats.steps(treasure); step++) {
            pause(700);
            if (step == 1) {
                screenshot("mission-clue");
            }
            goTo(JobCheats.x(treasure) + (step == JobCheats.steps(treasure) ? 9 : 0), JobCheats.z(treasure));
            waitForStep(treasure, step);
        }
        dry(treasure);
        picture(treasure, "treasure");
        beat(treasure);
        check(hasMission(), "the guards alone are not the treasure");
        onServer(() -> {
            ServerLevel level = (ServerLevel) Compat.level(player());
            BlockPos at = JobCheats.chest(treasure);
            check(level.getBlockState(at).is(Blocks.CHEST), "the chest is there");
            net.minecraft.world.level.block.entity.ChestBlockEntity chest = (net.minecraft.world.level.block.entity.ChestBlockEntity) level.getBlockEntity(at);
            Compat.teleport(player(), level, at.getX() + 0.5, Compat.ground(level, at.getX(), at.getZ()), at.getZ() + 0.5);
            chest.unpackLootTable(player());
            check(!chest.isEmpty(), "and it is not empty");
            return null;
        });
        waitFor("the treasure", 5, () -> !hasMission());
        check(finished() == ++done, "the treasure is found");

        // A heist
        BlockPos home = onServer(() -> position());
        Mission heist = begin(Mission.Kind.HEIST, 1);
        goTo(JobCheats.x(heist) + 8, JobCheats.z(heist) + 8);
        waitForStep(heist, 1);
        dry(heist);
        picture(heist, "camp");
        java.util.List<String> camp = JobCheats.blocks(heist);
        check(camp.stream().anyMatch(block -> block.endsWith("campfire")) && camp.stream().anyMatch(block -> block.endsWith("barrel")), "the camp stands: " + camp);
        onServer(() -> { // a hill can be in the way of the tent, but nothing else may be missing
            String[] fire = camp.stream().filter(block -> block.endsWith("campfire")).findFirst().get().split(",");
            for (int z = -4; z <= -3; z++) {
                for (int[] part : new int[][] {{-2, 0}, {-2, 1}, {1, 0}, {1, 1}, {-1, 2}, {0, 2}}) {
                    BlockPos at = new BlockPos(JobCheats.x(heist) + part[0], Integer.parseInt(fire[1]) + part[1], JobCheats.z(heist) + z);
                    check(!Compat.level(player()).getBlockState(at).canBeReplaced(), "a part of the tent is missing at " + at + ": " + camp);
                }
            }
            return null;
        });
        onServer(() -> {
            String[] f = camp.stream().filter(block -> block.endsWith("barrel")).findFirst().get().split(",");
            net.minecraft.world.Container barrel = (net.minecraft.world.Container) Compat.level(player()).getBlockEntity(
                new BlockPos(Integer.parseInt(f[0]), Integer.parseInt(f[1]), Integer.parseInt(f[2])));
            Compat.inventory(player()).setItem(20, barrel.removeItem(13, 1));
            check(!Compat.inventory(player()).getItem(20).isEmpty(), "the goods are in the barrel");
            return null;
        });
        waitForStep(heist, 2);
        picture(heist, "heist");
        beat(heist);
        goTo(home.getX() + 0.5, home.getZ() + 0.5);
        waitFor("the heist", 5, () -> !hasMission());
        check(finished() == ++done && onServer(() -> Compat.inventory(player()).getItem(20).isEmpty()), "the goods are back");
        onServer(() -> {
            for (String block : camp) {
                String[] f = block.split(",");
                check(isAir(new BlockPos(Integer.parseInt(f[0]), Integer.parseInt(f[1]), Integer.parseInt(f[2]))), "the camp is gone, but not " + block);
            }
            return null;
        });

        // A village
        BlockPos village = onServer(() -> Compat.village((ServerLevel) Compat.level(player()), position()));
        if (village == null) {
            village = onServer(() -> ((ServerLevel) Compat.level(player())).findNearestMapStructure(net.minecraft.tags.StructureTags.VILLAGE, position(), 100, false));
        }
        check(village != null, "there is a village somewhere");
        goTo(village.getX() + 8, village.getZ() + 8);
        for (int level = 1; level <= 2; level++) {
            Mission defense = begin(Mission.Kind.DEFENSE, level);
            for (int wave = 1; wave <= JobCheats.steps(defense); wave++) {
                waitForStep(defense, wave);
                pause(level == 1 && wave == 1 ? 3000 : 700);
                if (level == 1) {
                    picture(defense, "wave-" + wave);
                }
                if (level == 2 && wave == 2) { // running away
                    goTo(village.getX() + 300, village.getZ());
                    waitFor("the village to give up", 45, () -> !hasMission());
                    break;
                }
                beat(defense);
            }
            waitFor("the end of the fight", 10, () -> !hasMission());
            check(finished() == (level == 1 ? ++done : done), "the village is " + (level == 1 ? "safe" : "lost"));
        }
        open("jobs");
        screenshot("jobs-later");
        close();
        safe(false);
        clear();
    }

    void growth() throws Exception {
        clear();
        net.minecraft.world.entity.AgeableMob child = onServer(() -> {
            net.minecraft.world.entity.AgeableMob villager = spawn("villager");
            villager.setBaby(true);
            villager.setPermanentlyInvulnerable(true); // it may stand in a wall
            return villager;
        });
        Animal calf = onServer(() -> {
            Animal cow = spawn("cow");
            cow.setBaby(true);
            return cow;
        });
        int start = onServer(() -> child.getAge());
        pause(2000);
        int usual = onServer(() -> child.getAge()) - start;
        check(usual > 20 && usual < 100, "a baby grows as usual at first: " + usual);
        command("growth 500");
        check(onServer(() -> Growth.speed()) == 1, "500 is too much");
        command("growth 100");
        waitFor("the new speed", 5, () -> onServer(() -> Growth.speed()) == 100);
        waitFor("the villager to grow up", 25, () -> !onServer(() -> child.isBaby()));
        check(onServer(() -> calf.getAge()) < -20_000, "animals still take their time");
        check(new String(Files.readAllBytes(net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir().resolve("better-minecraft-mod.properties")))
            .contains("growth=100"), "the speed is saved");
        command("growth 1");
        waitFor("the usual speed", 5, () -> onServer(() -> Growth.speed()) == 1);
        onServer(() -> {
            child.discard();
            calf.discard();
            return null;
        });
    }

    void potions() throws Exception {
        clear();
        earn(100_000_00);
        java.util.List<betterminecraft.shop.Potions.Offer> offers = onServer(() -> betterminecraft.shop.Potions.all(client.getSingleplayerServer()));
        int kinds = 0;
        for (net.minecraft.world.item.alchemy.Potion potion : net.minecraft.core.registries.BuiltInRegistries.POTION) {
            kinds += potion.getEffects().isEmpty() || !potion.isEnabled(client.getSingleplayerServer().getWorldData().enabledFeatures()) ? 0 : 1;
        }
        check(kinds > 40 && offers.size() == 4 * kinds, "every potion is for sale in every form, " + offers.size() + " of " + 4 * kinds);
        StringBuilder prices = new StringBuilder();
        for (betterminecraft.shop.Potions.Offer offer : offers) {
            long worth = PriceTable.get(Compat.id(offer.stack.getItem())).buyCents * offer.stack.getCount();
            check(offer.cents > worth * 0.35 * 1.5, offer.stack.getHoverName().getString() + " must not sell for more than it costs");
            prices.append(offer.stack.getHoverName().getString()).append(' ').append(offer.cents / 100.0).append(", ");
        }
        System.out.println("PLAYTEST potions: " + prices);

        open("shop");
        click(21, 0, "PICKUP");
        click(29, 0, "PICKUP");
        waitFor("the potions", 5, () -> title().equals("Potions"));
        screenshot("potions");
        long before = balance();
        ItemStack first = offers.get(0).stack;
        click(0, 0, "PICKUP");
        check(count(first.getItem()) == 1 && balance() == before - offers.get(0).cents, "a click buys one potion");
        click(0, 0, "QUICK_MOVE");
        check(count(first.getItem()) == 9 && balance() == before - 9 * offers.get(0).cents, "Shift buys eight more");
        check(onServer(() -> ItemStack.isSameItemSameComponents(Compat.inventory(player()).getItem(0), first)), "without the text of the shop on it");
        click(51, 0, "PICKUP");
        click(0, 0, "PICKUP");
        check(count(Items.TIPPED_ARROW) == 8, "arrows come in eights");
        close();
        open("shop strong healing splash"); // no such words, so an empty search
        check(title().equals("Shop"), "unknown words stay in the shop");
        close();
        open("shop swiftness");
        check(title().equals("Potions"), "potions can be searched");
        clear();
        click(0, 0, "PICKUP");
        check(count(Items.POTION) == 1 && onServer(() -> Compat.inventory(player()).getItem(0).getHoverName().getString()).contains("Swiftness"), "and bought");
        close();
        clear();
    }

    // --- the pages of the shop, its search, and the board at the right

    private void shopPages() throws Exception {
        clear();
        earn(20_000_000_00L);
        open("shop");
        pause(400);
        screenshot("store-start");
        for (int slot = 0; slot < 36; slot++) {
            check(button(slot).getItem() == Goods.item("gray_stained_glass_pane") != java.util.List.of(19, 21, 23, 25).contains(slot), "only the four groups are above: " + slot);
        }
        int[] pages = {8, 6, 7, 7};
        for (int group = 0; group < 4; group++) {
            click(19 + 2 * group, 0, "PICKUP");
            pause(300);
            screenshot("store-group-" + group);
            int found = 0;
            for (int slot = 9; slot < 45; slot++) {
                found += button(slot).getItem() == Goods.item("gray_stained_glass_pane") ? 0 : 1;
            }
            check(found == pages[group], "group " + group + " has " + found + " pages");
            click(45, 0, "PICKUP");
        }
        // Into a page and back, one step at a time
        click(19, 0, "PICKUP");
        click(30, 0, "PICKUP");
        check(name(0).length() > 0 && !name(45).isEmpty() && name(45).equals("Back to Blocks & Materials"), "back to the group");
        click(45, 0, "PICKUP");
        check(name(45).equals("Back to the shop") && name(4).equals("Blocks & Materials"), "the page of the group");
        click(45, 0, "PICKUP");
        click(25, 0, "PICKUP");
        click(20, 0, "PICKUP");
        waitFor("cables and batteries", 5, () -> title().equals("Electricity"));
        click(45, 0, "PICKUP");
        waitFor("the way back", 5, () -> title().equals("Shop"));
        check(name(4).equals("Electricity"), "back to the electricity");
        close();

        // Everything that is for sale can be found
        for (String[] each : new String[][] {{"solar", "Solar Panel"}, {"solar panels", "Solar Panel"}, {"Water Turbine", "Water Turbine"}, {"turbine", "Turbine"},
                {"helicopter", "Helicopter"}, {"laser", "Laser Drill"}, {"red sofa", "Red Sofa"}, {"croatia", "Croatia"}, {"super axe", "Super Axe"},
                {"handbook", "The Handbook"}, {"sticks", "Stick"}, {"iron ingot", "Iron Ingot"}, {"chestplate suit", "Chestplate"}, {"stove", "Stove"}}) {
            open("search " + each[0]);
            check(title().equals("Shop") && name(0).contains(each[1]), "/search " + each[0] + " finds " + each[1] + ", not " + name(0));
            close();
        }
        open("shop solar");
        pause(300);
        screenshot("store-search");
        long before = balance();
        click(0, 1, "PICKUP");
        check(balance() == before - Machine.SOLAR.cents, "the blueprint is bought from the search");
        pause(300);
        check(lore(0).contains("Right-click to build one for "), "and shows at once what it takes: " + lore(0));
        screenshot("store-known");
        long all = 0;
        for (java.util.Map.Entry<String, Integer> e : Machine.SOLAR.materials.entrySet()) {
            all += betterminecraft.economy.PriceTable.get("minecraft:" + e.getKey()).buyCents * e.getValue();
        }
        before = balance();
        click(0, 0, "PICKUP");
        check(balance() == before && count(null) == 0, "nothing without materials");
        click(0, 1, "PICKUP");
        check(balance() == before - all && count(null) == 1, "paid for all materials");
        close();
        clear();
        onServer(() -> {
            int slot = 9;
            for (java.util.Map.Entry<String, Integer> e : Machine.SOLAR.materials.entrySet()) {
                Compat.inventory(player()).setItem(slot++, new ItemStack(Goods.item(e.getKey()), e.getValue()));
            }
            return null;
        });
        open("shop solar");
        before = balance();
        click(0, 0, "PICKUP");
        check(balance() == before && count(null) == 1 && onServer(() -> {
            int things = 0;
            for (int i = 0; i < 36; i++) {
                things += Compat.inventory(player()).getItem(i).isEmpty() ? 0 : 1;
            }
            return things;
        }) == 1, "a left-click takes the materials");
        close();
        clear();
        open("shop red sofa");
        before = balance();
        click(0, 1, "PICKUP");
        check(balance() == before && count(furnitureItem("red_sofa")) == 0, "a right-click, which sells other things, buys no sofa");
        click(0, 0, "PICKUP");
        check(balance() == before - 350_00 && count(furnitureItem("red_sofa")) == 1, "a left-click does");
        close();
        clear();
    }

    private String name(int slot) throws Exception {
        return button(slot).getHoverName().getString();
    }

    private String lore(int slot) throws Exception {
        return button(slot).get(net.minecraft.core.component.DataComponents.LORE).lines().stream().map(line -> line.getString()).collect(java.util.stream.Collectors.joining("|"));
    }

    private void sideBoard() throws Exception {
        console("gamerule minecraft:advance_time false");
        console("time set noon");
        console("weather clear");
        platform(60, -4, 6, -4, 4, Blocks.STONE);
        place(Machine.SMALL_BATTERY, 2, 0, 0, 0);
        place(Machine.SOLAR, 3, 0, 0, 0);
        place(Machine.SOLAR, 1, 0, 0, 0);
        waitFor("the panels on the board", 15, () -> onServer(() -> grid().made(player().getUUID()) > 0 && shown().size() == 3
            && shown().get(1).equals(PowerItems.format(grid().made(player().getUUID())) + "/s")));
        check(onServer(() -> shown().get(0).equals(betterminecraft.economy.Money.format(BetterMinecraftMod.economy(client.getSingleplayerServer()).balance(player().getUUID())))), "the money is on the board");
        check(sidebar().equals("better-minecraft-mod"), "the player sees it");
        check(onServer(() -> shown().get(2).equals("$0.00/s")), "nothing is sold yet");
        long start = balance();
        BlockPos exporter = place(Machine.SELLER, 2, 1, 0, 0);
        pause(2200);
        check(onServer(() -> shown().get(2).equals("$0.00/s") && grid().made(player().getUUID()) == 20), "the battery is filled first");
        onServer(() -> {
            device(lab.offset(2, 0, 0)).energy = Machine.SMALL_BATTERY.capacity;
            return null;
        });
        BlockPos panel = lab.offset(3, 0, 0);
        waitFor("a sale on the board", 15, () -> onServer(() -> grid().sold(player().getUUID()) == 20 && shown().get(2).equals("$0.84/s")));
        waitFor("the money for it", 30, () -> balance() > start);
        long first = balance(); // for less than ten seconds, as the battery was filled in the first ones
        waitFor("the next money", 30, () -> balance() > first);
        check(balance() - first == 10 * 84, "ten seconds bring what the board says: " + (balance() - first));
        check(meters(exporter).equals("20 E/s\n$0.84/s|20 E/s\n$0.84/s|20 E/s\n$0.84/s|20 E/s\n$0.84/s"), "all sides say it: " + meters(exporter));
        face(2.5, 0, 2.2, 180);
        pause(800);
        screenshot("meter");
        onServer(() -> {
            set(exporter.east(), Blocks.STONE.defaultBlockState());
            return null;
        });
        pause(1500);
        check(meters(exporter).split("\\|").length == 3, "not on a side that is covered");
        onServer(() -> {
            grid().stop(client.getSingleplayerServer());
            return null;
        });
        check(meters(exporter).isEmpty(), "they are not saved with the world");
        pause(1500);
        check(meters(exporter).split("\\|").length == 3, "and come back");
        openMachine(panel);
        pause(700);
        screenshot("earning-plant");
        close();
        openMachine(exporter);
        pause(700);
        screenshot("earning-exporter");
        close();
        screenshot("board");
        earn(1_00);
        pause(1000);
        check(onServer(() -> shown().get(0).equals(betterminecraft.economy.Money.format(BetterMinecraftMod.economy(client.getSingleplayerServer()).balance(player().getUUID())))), "and it follows the money");
        // A world with a sidebar of its own keeps it
        console("scoreboard objectives add mine dummy");
        console("scoreboard objectives setdisplay sidebar mine");
        pause(1500);
        check(sidebar().equals("mine"), "the world comes first: " + sidebar());
        console("scoreboard objectives remove mine");
        pause(1500);
        check(sidebar().equals("better-minecraft-mod"), "and then it is back: " + sidebar());
        command("board");
        pause(1200);
        check(sidebar().isEmpty(), "/board hides it");
        command("board");
        pause(1200);
        check(sidebar().equals("better-minecraft-mod"), "and shows it again");
        check(onServer(() -> client.getSingleplayerServer().getScoreboard().getObjectives().isEmpty()), "nothing of it is in the world");
    }

    /** What the screens of a Grid Exporter say. */
    private String meters(BlockPos pos) throws Exception {
        return onServer(() -> {
            java.util.List<String> texts = new java.util.ArrayList<>();
            for (net.minecraft.world.entity.Display.TextDisplay display : Compat.level(player()).getEntitiesOfClass(
                    net.minecraft.world.entity.Display.TextDisplay.class, new net.minecraft.world.phys.AABB(pos).inflate(1))) {
                java.lang.reflect.Method text = net.minecraft.world.entity.Display.TextDisplay.class.getDeclaredMethod("getText");
                text.setAccessible(true);
                texts.add(((net.minecraft.network.chat.Component) text.invoke(display)).getString());
            }
            return String.join("|", texts);
        });
    }

    private java.util.List<String> shown() {
        return BetterMinecraftMod.BOARD.shown(player());
    }

    private String sidebar() throws Exception {
        return onClient(() -> {
            net.minecraft.world.scores.Objective objective = client.level.getScoreboard().getDisplayObjective(net.minecraft.world.scores.DisplaySlot.SIDEBAR);
            return objective == null ? "" : objective.getName();
        });
    }

    void drone() throws Exception {
        onServer(() -> {
            lab = position().above(40);
            for (int x = -8; x <= 8; x++) {
                for (int z = -24; z <= 8; z++) {
                    set(lab.offset(x, -1, z), Blocks.STONE.defaultBlockState());
                }
            }
            return null;
        });
        clear();
        face(0.5, 0, 0.5, 180);
        select(0);
        earn(100_000_00);
        long money = balance();
        open("shop");
        click(25, 0, "PICKUP");
        click(24, 0, "PICKUP");
        waitFor("the electricity page", 5, () -> title().equals("Electricity"));
        click(20, 0, "PICKUP");
        close();
        check(balance() == money - betterminecraft.power.Drone.CENTS && onServer(() -> droneItem().getItem() instanceof betterminecraft.power.Drone), "the shop sells it");
        use();
        pause(500);
        check(!isDrone(), "an empty drone stays on the ground");
        put(9, PowerItems.createPortable(10_000));
        put(10, PowerItems.createPortable(10_000));
        pause(1000);
        use();
        waitFor("the batteries", 5, () -> onServer(() -> PowerItems.energy(droneItem()) == 20_000));
        check(onServer(() -> PowerItems.energy(Compat.inventory(player()).getItem(9))) == 0, "the energy comes out of the batteries");
        BlockPos battery = place(Machine.LARGE_BATTERY, 3, 0, 0, 500_000);
        openMachine(battery);
        click(20, 0, "PICKUP");
        close();
        check(onServer(() -> PowerItems.energy(droneItem())) == betterminecraft.power.Drone.CAPACITY, "a battery charges it");
        aim(0);
        pause(1000);

        // Off it goes
        net.minecraft.world.phys.Vec3 home = onServer(() -> player().position());
        use();
        waitFor("the drone", 5, this::isDrone);
        waitFor("the body", 5, () -> bodies() == 1);
        pause(500);
        net.minecraft.world.phys.Vec3 start = onServer(() -> player().position());
        check(start.distanceTo(home) > 0.5 && start.distanceTo(home) < 3, "it starts in front of the player, " + start.distanceTo(home));
        check(onServer(() -> player().getBbHeight()) < 0.8 && onClient(() -> client.player.getBbHeight()) < 0.8, "it is small on both sides");
        screenshot("drone-start");
        hold(client.options.keyUp, 1200);
        net.minecraft.world.phys.Vec3 ahead = onServer(() -> player().position());
        check(start.z - ahead.z > 4, "W flies ahead, " + (start.z - ahead.z));
        check(onServer(() -> body().position().distanceTo(home)) < 0.1, "the body stays");
        onClient(() -> {
            client.player.setYRot(0);
            client.player.setXRot(8);
            return null;
        });
        pause(400);
        screenshot("drone-looks-back");
        hold(client.options.keyJump, 700);
        double high = onServer(() -> player().getY());
        check(high > ahead.y + 1.5, "Space flies up");
        hold(client.options.keyShift, 2500);
        pause(300);
        check(onServer(() -> player().getY()) < lab.getY() + 0.2 && onClient(() -> Compat.abilities(client.player).flying), "it touches the ground and still flies");
        hold(client.options.keyJump, 60);
        pause(100);
        hold(client.options.keyJump, 60);
        pause(300);
        check(onClient(() -> Compat.abilities(client.player).flying) && isDrone(), "two jumps do not switch it off");

        // It has no hands
        BlockPos below = lab.offset(0, -1, -10);
        onServer(() -> {
            net.minecraft.world.entity.item.ItemEntity item = new net.minecraft.world.entity.item.ItemEntity(Compat.level(player()),
                player().getX(), player().getY(), player().getZ(), new ItemStack(Items.EMERALD));
            item.setNoPickUpDelay();
            Compat.level(player()).addFreshEntity(item);
            return null;
        });
        onClient(() -> {
            client.player.setXRot(90);
            return null;
        });
        hold(client.options.keyAttack, 1500);
        check(count(Items.EMERALD) == 0, "it picks nothing up");
        check(onServer(() -> !isAir(below)), "and breaks nothing");
        onServer(() -> {
            player().hurtServer((net.minecraft.server.level.ServerLevel) Compat.level(player()), Compat.level(player()).damageSources().generic(), 5);
            return null;
        });
        check(onServer(() -> player().getHealth()) == 20, "nothing hurts it");
        thirdPerson(true);
        pause(500);
        screenshot("drone-outside");
        thirdPerson(false);

        // A long way off, and back with a click
        long energy = onServer(() -> PowerItems.energy(droneItem()));
        onServer(() -> {
            Compat.teleport(player(), (net.minecraft.server.level.ServerLevel) Compat.level(player()), home.x + 600, 200, home.z);
            return null;
        });
        waitFor("the world around the drone", 60, () -> onClient(() -> client.level.hasChunkAt(client.player.blockPosition()) && client.player.getX() > home.x + 500));
        pause(1500);
        screenshot("drone-far");
        waitFor("flying to take energy", 20, () -> onServer(() -> PowerItems.energy(droneItem())) < energy);
        press(client.options.keyUse);
        waitFor("the way back", 20, () -> !isDrone());
        waitFor("the body to be gone", 20, () -> bodies() == 0);
        check(onServer(() -> player().position().distanceTo(home)) < 0.1, "the player is where they were");
        check(onServer(() -> !Compat.abilities(player()).mayfly && !Compat.abilities(player()).invulnerable && player().getBbHeight() > 1.7), "and is as before");
        check(onServer(() -> PowerItems.home(droneItem()) == null && player().entityTags().isEmpty()), "nothing is left over");

        // A monster goes for the body
        pause(1500);
        waitFor("the ground", 10, () -> onServer(() -> player().onGround()));
        use();
        waitFor("the second flight", 5, this::isDrone);
        hold(client.options.keyUp, 800);
        onServer(() -> {
            net.minecraft.world.entity.monster.zombie.Zombie one = new net.minecraft.world.entity.monster.zombie.Husk(
                net.minecraft.world.entity.EntityTypes.HUSK, Compat.level(player()));
            one.setPos(home.x + 4, home.y, home.z + 3);
            Compat.level(player()).addFreshEntity(one);
            return null;
        });
        waitFor("an attack on the body", 30, () -> !isDrone());
        pause(200);
        check(onServer(() -> player().getHealth()) < 20, "the player feels it");
        onServer(() -> {
            for (net.minecraft.world.entity.monster.zombie.Husk one : Compat.level(player()).getEntitiesOfClass(
                    net.minecraft.world.entity.monster.zombie.Husk.class, player().getBoundingBox().inflate(40))) {
                one.discard();
            }
            player().setHealth(20);
            return null;
        });

        // Out of energy
        pause(1500);
        face(0.5, 0, 0.5, 180);
        put(0, PowerItems.createDrone(30));
        waitFor("the ground", 10, () -> onServer(() -> player().onGround()));
        use();
        waitFor("the third flight", 5, this::isDrone);
        waitFor("the end of the energy", 10, () -> !isDrone());

        // Leaving the world in the air
        pause(1500);
        put(0, PowerItems.createDrone(10_000));
        waitFor("the ground", 10, () -> onServer(() -> player().onGround()));
        net.minecraft.world.phys.Vec3 left = onServer(() -> player().position());
        use();
        waitFor("the fourth flight", 5, this::isDrone);
        hold(client.options.keyUp, 1500);
        rejoin();
        check(!isDrone() && onServer(() -> player().position().distanceTo(left)) < 0.6, "the player is back in their body");
        check(onServer(() -> !Compat.abilities(player()).mayfly && player().entityTags().isEmpty()) && bodies() == 0, "and there is only one of them");
        clear();
    }

    /** Leaves the world and opens it again. */
    void rejoin() throws Exception {
        String world = Compat.worldFolder(client.getSingleplayerServer()).normalize().getFileName().toString();
        onClient(() -> {
            client.disconnectFromWorld(net.minecraft.network.chat.Component.empty());
            return null;
        });
        waitFor("the menu", 60, () -> client.level == null && client.getSingleplayerServer() == null);
        onClient(() -> {
            client.createWorldOpenFlows().openWorld(world, () -> { });
            return null;
        });
        waitFor("the world again", 120, () -> client.player != null && client.getSingleplayerServer() != null
            && !client.getSingleplayerServer().getPlayerList().getPlayers().isEmpty() && client.gui.screen() == null);
        pause(1500);
    }

    void select(int slot) throws Exception {
        onClient(() -> {
            Compat.inventory(client.player).setSelectedSlot(slot);
            return null;
        });
        pause(200);
    }

    ItemStack droneItem() {
        return Compat.inventory(player()).getItem(0);
    }

    boolean isDrone() throws Exception {
        return onServer(() -> betterminecraft.power.Drone.isFlying(player())) && onClient(() -> betterminecraft.power.Drone.isFlying(client.player));
    }

    net.minecraft.world.entity.decoration.Mannequin body() {
        return Compat.level(player()).getEntitiesOfClass(net.minecraft.world.entity.decoration.Mannequin.class, player().getBoundingBox().inflate(100)).get(0);
    }

    int bodies() throws Exception {
        return onServer(() -> Compat.level(player()).getEntitiesOfClass(net.minecraft.world.entity.decoration.Mannequin.class,
            player().getBoundingBox().inflate(100)).size());
    }

    /** Presses a key as long as this. */
    void hold(net.minecraft.client.KeyMapping key, int millis) throws Exception {
        onClient(() -> {
            key.setDown(true);
            return null;
        });
        pause(millis);
        onClient(() -> {
            key.setDown(false);
            return null;
        });
        settle();
    }

    void press(net.minecraft.client.KeyMapping key) throws Exception {
        onClient(() -> {
            net.minecraft.client.KeyMapping.click(key.getDefaultKey());
            return null;
        });
        settle();
    }

    /** Looks north, and this many degrees down. */
    void aim(float down) throws Exception {
        onClient(() -> {
            client.player.setYRot(180);
            client.player.setXRot(down);
            return null;
        });
        pause(100);
    }

    /** What the right mouse button does. */
    void use() throws Exception {
        onClient(() -> {
            java.lang.reflect.Method method = Minecraft.class.getDeclaredMethod("startUseItem");
            method.setAccessible(true);
            client.hitResult = client.player.raycastHitResult(1, client.player);
            method.invoke(client);
            return null;
        });
        settle();
    }

    ItemStack worn() {
        return Compat.inventory(player()).getItem(38);
    }

    // --- street lights and furniture

    void console(String command) throws Exception {
        onServer(() -> {
            net.minecraft.server.MinecraftServer server = client.getSingleplayerServer();
            server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), command);
            return null;
        });
        pause(300);
    }

    /** Looks at a place on the platform from another one. */
    void view(String name, double x, double y, double z, double atX, double atY, double atZ) throws Exception {
        double dx = atX - x;
        double dy = atY - y - 1.62;
        double dz = atZ - z;
        onServer(() -> {
            net.minecraft.server.level.ServerLevel level = (net.minecraft.server.level.ServerLevel) Compat.level(player());
            Compat.abilities(player()).mayfly = true;
            Compat.abilities(player()).flying = true;
            player().onUpdateAbilities();
            player().teleportTo(level, lab.getX() + x, lab.getY() + y, lab.getZ() + z, java.util.Collections.emptySet(),
                (float) Math.toDegrees(Math.atan2(-dx, dz)), (float) -Math.toDegrees(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz))), true);
            return null;
        });
        pause(1500);
        screenshot(name);
    }

    void platform(int up, int fromX, int toX, int fromZ, int toZ, Block floor) throws Exception {
        onServer(() -> {
            lab = position().above(up);
            for (int x = fromX; x <= toX; x++) {
                for (int z = fromZ; z <= toZ; z++) {
                    set(lab.offset(x, -1, z), floor.defaultBlockState());
                }
            }
            Compat.teleport(player(), (net.minecraft.server.level.ServerLevel) Compat.level(player()), lab.getX() + 0.5, lab.getY(), lab.getZ() + 0.5);
            return null;
        });
        pause(1500);
        clear();
    }

    /** With the item in hand and a real click on the ground. */
    void placeByHand(ItemStack stack, int x, int y, int z, float yaw) throws Exception {
        select(0);
        put(0, stack);
        face(x + 0.5 + Math.sin(Math.toRadians(yaw)) * 2, y, z + 0.5 - Math.cos(Math.toRadians(yaw)) * 2, yaw);
        onClient(() -> { // or it would open what it is placed on
            client.options.keyShift.setDown(true);
            return null;
        });
        pause(400);
        clickBlock(lab.offset(x, y - 1, z));
        onClient(() -> {
            client.options.keyShift.setDown(false);
            return null;
        });
        pause(150);
    }

    void streetLights() throws Exception {
        console("gamerule minecraft:advance_time false");
        console("time set noon");
        platform(60, -12, 20, -12, 12, Blocks.SMOOTH_STONE);
        earn(2_000_000_00L);
        long before = balance();
        open("shop");
        click(25, 0, "PICKUP");
        click(22, 0, "PICKUP");
        waitFor("the electricity page", 10, () -> title().equals("Electricity"));
        click(19, 0, "PICKUP");
        click(20, 0, "PICKUP");
        click(21, 0, "PICKUP");
        screenshot("street-lights-shop");
        close();
        check(before - balance() == Machine.STREET_LIGHT.cents + Machine.DOUBLE_STREET_LIGHT.cents + Machine.PARK_LIGHT.cents,
            "street lights are bought ready to use");
        check(count(PowerItems.item(Machine.STREET_LIGHT)) == 1 && count(PowerItems.item(Machine.PARK_LIGHT)) == 1, "and arrive");
        clear();

        placeByHand(PowerItems.create(Machine.STREET_LIGHT, 0), -4, 0, -4, 0);
        placeByHand(PowerItems.create(Machine.DOUBLE_STREET_LIGHT, 0), 2, 0, -4, 90);
        placeByHand(PowerItems.create(Machine.PARK_LIGHT, 0), 7, 0, -4, 0);
        BlockPos single = lab.offset(-4, 0, -4);
        BlockPos twin = lab.offset(2, 0, -4);
        BlockPos park = lab.offset(7, 0, -4);
        check(onServer(() -> !isAir(single.above(7)) && !isAir(twin.above(7)) && !isAir(park.above(4)) && isAir(park.above(5))), "they are high");
        check(count(null) == 0, "placing uses up the items");
        onServer(() -> {
            set(lab.offset(12, 5, -4), Blocks.STONE.defaultBlockState());
            return null;
        });
        placeByHand(PowerItems.create(Machine.STREET_LIGHT, 0), 12, 0, -4, 0);
        check(count(null) == 1 && onServer(() -> isAir(lab.offset(12, 0, -4))), "they need free height");
        clear();
        place(Machine.HUB, 0, 0, 6, 0);
        BlockPos battery = place(Machine.LARGE_BATTERY, 1, 0, 6, 400_000);
        pause(2500);
        check(!property(single, BlockStateProperties.LIT), "dark at noon");
        view("street-lights-day", 1, 1.2, 9, 1, 4, -4);
        console("time set midnight");
        waitFor("light at night", 10, () -> property(single, BlockStateProperties.LIT) && property(twin, BlockStateProperties.LIT)
            && property(park, BlockStateProperties.LIT));
        waitFor("light on the street", 10, () -> onServer(() -> Compat.level(player()).getBrightness(net.minecraft.world.level.LightLayer.BLOCK,
            single.offset(0, 0, 1))) >= 10);
        view("street-lights-night", 1, 1.2, 9, 1, 4, -4);
        view("street-light-close", -4, 5, 4, -3.5, 7, -3);
        view("street-light-double", 2.5, 5, 2, 2.5, 7, -3.5);
        view("street-light-park", 7.5, 2.5, 0.5, 7.5, 4, -3.5);
        // Breaking any part takes the whole light, and gives it back once
        onServer(() -> {
            player().gameMode.destroyBlock(single.above(5));
            return null;
        });
        pause(500);
        check(onServer(() -> {
            for (int i = 0; i <= 7; i++) {
                for (int z = 0; z <= 1; z++) {
                    if (!isAir(single.offset(0, i, z)) || Compat.level(player()).getBlockState(single.offset(0, i, z)).is(Blocks.LIGHT)) {
                        return false;
                    }
                }
            }
            return true;
        }), "nothing is left of it");
        check(lying(PowerItems.item(Machine.STREET_LIGHT)) == 1, "one item comes out");
        onServer(() -> {
            Compat.level(player()).explode(null, park.getX() + 0.5, park.getY() + 4, park.getZ() + 1.5, 3, net.minecraft.world.level.Level.ExplosionInteraction.TNT);
            return null;
        });
        pause(2500);
        check(onServer(() -> isAir(park) && isAir(park.above(4))), "an explosion takes all of it");
        check(lying(PowerItems.item(Machine.PARK_LIGHT)) == 1, "and leaves the item");
        console("time set noon");
        waitFor("dark in the morning", 10, () -> !property(twin, BlockStateProperties.LIT));
        check(device(battery).energy < 400_000, "light takes energy");
    }

    /** How many of an item lie on the platform. */
    int lying(Item item) throws Exception {
        return onServer(() -> {
            int count = 0;
            for (net.minecraft.world.entity.item.ItemEntity entity : Compat.level(player()).getEntitiesOfClass(
                    net.minecraft.world.entity.item.ItemEntity.class, new net.minecraft.world.phys.AABB(
                        lab.getX() - 30, lab.getY() - 60, lab.getZ() - 30, lab.getX() + 30, lab.getY() + 15, lab.getZ() + 30))) {
                count += entity.getItem().getItem() == item ? entity.getItem().getCount() : 0;
            }
            return count;
        });
    }

    void furniture() throws Exception {
        platform(12, -4, 20, -12, 12, Blocks.SMOOTH_QUARTZ);
        java.util.List<String> woods = betterminecraft.furniture.Furniture.WOODS;
        betterminecraft.furniture.Furniture.Kind[] kinds = betterminecraft.furniture.Furniture.Kind.values();
        // Every kind in a row, once per wood
        onServer(() -> {
            for (int w = 0; w < woods.size(); w++) {
                for (int k = 0; k < kinds.length; k++) {
                    BlockState state = betterminecraft.furniture.Furniture.block(woods.get(w), kinds[k]).defaultBlockState();
                    set(lab.offset(k * 2, 0, -w), state.hasProperty(BlockStateProperties.HORIZONTAL_FACING)
                        ? state.setValue(BlockStateProperties.HORIZONTAL_FACING, net.minecraft.core.Direction.SOUTH) : state);
                }
            }
            return null;
        });
        view("furniture-front", 5, 1.4, 4.5, 6, 0.3, 0);
        view("furniture-front-right", 12, 1.4, 4.5, 12.5, 0.3, 0);
        view("furniture-all", 8.5, 7, 6, 8.5, 0, -5);
        check(onServer(() -> {
            for (String wood : woods) {
                for (betterminecraft.furniture.Furniture.Kind kind : kinds) {
                    net.minecraft.resources.Identifier id = Compat.modId(betterminecraft.furniture.Furniture.id(wood, kind));
                    if (!client.getSingleplayerServer().getRecipeManager().byKey(net.minecraft.resources.ResourceKey.create(
                            net.minecraft.core.registries.Registries.RECIPE, id)).isPresent()) {
                        System.out.println("PLAYTEST no recipe for " + id);
                        return false;
                    }
                    if (!betterminecraft.furniture.Furniture.block(wood, kind).defaultBlockState().is(net.minecraft.tags.BlockTags.MINEABLE_WITH_AXE)) {
                        return false;
                    }
                }
            }
            return true;
        }), "everything can be crafted, and an axe is the right tool");
    }

    Item furnitureItem(String wood, betterminecraft.furniture.Furniture.Kind kind) {
        return betterminecraft.furniture.Furniture.block(wood, kind).asItem();
    }

    void wardrobe() throws Exception {
        betterminecraft.furniture.Furniture.Kind kind = betterminecraft.furniture.Furniture.Kind.WARDROBE;
        platform(12, -8, 8, -6, 8, Blocks.SMOOTH_STONE);
        // Two on two of one wood become one piece
        for (int x = 0; x <= 1; x++) {
            for (int y = 0; y <= 1; y++) {
                placeByHand(new ItemStack(furnitureItem("spruce", kind)), x, y, 0, 180);
            }
        }
        placeByHand(new ItemStack(furnitureItem("birch", kind)), 3, 0, 0, 180);
        for (int x = -4; x <= -2; x++) {
            placeByHand(new ItemStack(furnitureItem("oak", betterminecraft.furniture.Furniture.Kind.DINING_TABLE)), x, 0, 0, 180);
        }
        BlockPos pos = lab;
        check(onServer(() -> {
            BlockState state = Compat.level(player()).getBlockState(pos);
            return state.getValue(BlockStateProperties.HORIZONTAL_FACING) == net.minecraft.core.Direction.SOUTH && state.getValue(BlockStateProperties.UP);
        }), "a wardrobe faces the player and joins the one above");
        check(property(lab.offset(-3, 0, 0), BlockStateProperties.EAST) && property(lab.offset(-3, 0, 0), BlockStateProperties.WEST), "tables join");
        clear();
        Item[] things = {Items.DIAMOND_CHESTPLATE, Items.IRON_HELMET, Items.BREAD, Items.OAK_LOG, Items.DIAMOND, Items.BOOK, Items.TORCH, Items.GOLDEN_APPLE,
            Items.CHEST, Items.EMERALD};
        for (int i = 0; i < things.length; i++) {
            put(9 + i, new ItemStack(things[i], Math.min(3, new ItemStack(things[i]).getMaxStackSize())));
        }
        select(0);
        face(0.5, 0, 2.5, 180);
        pause(300);
        clickBlock(pos);
        waitFor("the wardrobe", 10, () -> title().equals("Spruce Wardrobe"));
        for (int i = 0; i < things.length; i++) {
            click(54 + i, 0, "QUICK_MOVE");
        }
        check(count(null) == 0, "it takes things");
        check(property(pos, BlockStateProperties.OPEN), "its door is open");
        screenshot("wardrobe-window");
        close();
        waitFor("the closed door", 10, () -> !property(pos, BlockStateProperties.OPEN));
        check(onClient(() -> client.level.getBlockEntity(pos) instanceof betterminecraft.furniture.WardrobeContents contents
            && contents.visible().size() == betterminecraft.furniture.WardrobeContents.VISIBLE), "the client knows what is inside");
        onServer(() -> {
            for (int i = 0; i < 9; i++) {
                chest(lab.offset(1, 0, 0)).setItem(i, new ItemStack(things[(i * 3 + 1) % things.length]));
                chest(lab.offset(0, 1, 0)).setItem(i, new ItemStack(Items.LEATHER_BOOTS));
                chest(lab.offset(1, 1, 0)).setItem(i, new ItemStack(new Item[] {Items.STICK, Items.SHIELD, Items.IRON_SWORD, Items.LANTERN, Items.BOW,
                    Items.APPLE, Items.CAKE, Items.PAINTING, Items.BUCKET}[i]));
            }
            return null;
        });
        view("wardrobes", 1.6, 0.2, 3.4, 1, 1, 0);
        view("wardrobe-close", 0.5, -0.8, 2.2, 0.5, 0.5, 0);
        onServer(() -> {
            Compat.level(player()).setBlock(pos, Compat.level(player()).getBlockState(pos).setValue(BlockStateProperties.OPEN, true), 3);
            return null;
        });
        view("wardrobe-open", 1, 0, 3, 1, 1, 0);
        view("tables-joined", -2.5, 0.6, 3.5, -2.5, 0.5, 0);
        onServer(() -> {
            player().gameMode.destroyBlock(pos);
            return null;
        });
        pause(500);
        check(lying(furnitureItem("spruce", kind)) == 1 && lying(Items.DIAMOND_CHESTPLATE) == 1 && lying(Items.EMERALD) == 3, "breaking it drops everything");
    }

    // --- vehicles

    <T extends net.minecraft.world.entity.Entity> T nearest(Class<T> type) {
        java.util.List<T> found = Compat.level(player()).getEntitiesOfClass(type, player().getBoundingBox().inflate(60));
        return found.isEmpty() ? null : found.get(0);
    }

    void camera(net.minecraft.client.CameraType type) throws Exception {
        onClient(() -> {
            client.options.setCameraType(type);
            return null;
        });
        pause(400);
    }

    void helicopter() throws Exception {
        console("gamerule minecraft:advance_time false");
        console("time set noon");
        platform(50, -14, 14, -14, 14, Blocks.SMOOTH_STONE);
        earn(1_000_000_00L);
        long before = balance();
        open("shop");
        click(25, 0, "PICKUP");
        click(24, 0, "PICKUP");
        waitFor("the electricity page", 10, () -> title().equals("Electricity"));
        click(18, 0, "PICKUP");
        click(19, 0, "PICKUP");
        screenshot("vehicles-shop");
        close();
        check(before - balance() == betterminecraft.vehicle.ElectricVehicle.Kind.HELICOPTER.cents + betterminecraft.vehicle.ElectricVehicle.Kind.BOAT.cents,
            "both vehicles are sold there");
        select(0);
        face(0.5, 0, 0.5, 180);
        aim(55);
        use();
        pause(500);
        check(onServer(() -> nearest(betterminecraft.vehicle.Helicopter.class) == null), "there must be room for it");
        aim(28);
        use();
        waitFor("a helicopter", 5, () -> onServer(() -> nearest(betterminecraft.vehicle.Helicopter.class) != null));
        betterminecraft.vehicle.Helicopter helicopter = onServer(() -> nearest(betterminecraft.vehicle.Helicopter.class));
        view("helicopter-side", helicopter.getX() - lab.getX() + 5.5, 1.2, helicopter.getZ() - lab.getZ() + 2.5, helicopter.getX() - lab.getX(), 1.2, helicopter.getZ() - lab.getZ());
        view("helicopter-front", helicopter.getX() - lab.getX() - 2.5, 0.8, helicopter.getZ() - lab.getZ() - 5, helicopter.getX() - lab.getX(), 1.2, helicopter.getZ() - lab.getZ());

        // Charged by a battery station
        place(Machine.LARGE_BATTERY, 4, 0, 0, 400_000);
        BlockPos station = place(Machine.CHARGER, 3, 0, 0, 0);
        waitFor("the battery station", 20, () -> onServer(helicopter::energy) >= 4000);
        onServer(() -> {
            grid().toggle(device(station));
            return null;
        });
        pause(1500);
        onServer(() -> {
            helicopter.setEnergy(0);
            Compat.abilities(player()).flying = false;
            Compat.abilities(player()).mayfly = false;
            player().onUpdateAbilities();
            return null;
        });
        clear();
        face(helicopter.getX() - lab.getX() + 2, 0, helicopter.getZ() - lab.getZ(), 90);
        pause(500);
        put(9, PowerItems.createPortable(10_000));
        ride(helicopter);
        check(onServer(helicopter::energy) > 9_900 && onServer(() -> PowerItems.energy(Compat.inventory(player()).getItem(9))) == 0, "it takes the energy of portable batteries");
        pause(2500);
        screenshot("helicopter-cockpit");
        camera(net.minecraft.client.CameraType.THIRD_PERSON_BACK);
        screenshot("helicopter-rotor");
        double ground = onServer(helicopter::getY);
        hold(client.options.keyJump, 2500);
        double high = onServer(helicopter::getY);
        check(high - ground > 10, "Space flies up, " + (high - ground));
        pause(1200);
        double hover = onServer(helicopter::getY);
        pause(1000);
        check(Math.abs(onServer(helicopter::getY) - hover) < 0.5, "it hovers");
        net.minecraft.world.phys.Vec3 start = onServer(helicopter::position);
        onClient(() -> {
            client.options.keyUp.setDown(true);
            client.options.keyLeft.setDown(true);
            return null;
        });
        pause(1500);
        screenshot("helicopter-turning");
        onClient(() -> {
            client.options.keyLeft.setDown(false);
            return null;
        });
        pause(1500);
        screenshot("helicopter-flying");
        onClient(() -> {
            client.options.keyUp.setDown(false);
            return null;
        });
        double far = onServer(helicopter::position).distanceTo(start);
        check(far > 15, "W flies ahead, " + far);
        check(Math.abs(net.minecraft.util.Mth.wrapDegrees(onServer(helicopter::getYRot) - 180)) > 40, "A turns it");
        check(onServer(() -> client.getSingleplayerServer().getPlayerList().getPlayers().size()) == 1 && onServer(() -> player().getVehicle() == helicopter), "nobody is thrown out");
        long energy = onServer(helicopter::energy);
        check(energy < 10_000 && energy > 8_500, "it uses energy, " + energy);
        hold(client.options.keyShift, 500);
        pause(300);
        check(onServer(() -> player().getVehicle() == helicopter), "Shift does not throw anybody out in the air");
        camera(net.minecraft.client.CameraType.THIRD_PERSON_FRONT);
        screenshot("helicopter-outside");
        camera(net.minecraft.client.CameraType.FIRST_PERSON);
        // Back over the platform, and down
        onServer(() -> {
            console0("tp @e[type=bmm:helicopter] " + (lab.getX() + 0.5) + " " + (lab.getY() + 6) + " " + (lab.getZ() + 5.5));
            return null;
        });
        pause(500);
        onClient(() -> {
            client.options.keyShift.setDown(true);
            return null;
        });
        waitFor("the landing", 20, () -> onServer(() -> player().getVehicle() == null));
        onClient(() -> {
            client.options.keyShift.setDown(false);
            return null;
        });
        check(onServer(() -> player().getHealth()) == 20 && Math.abs(onServer(() -> player().getY()) - lab.getY()) < 1.1, "holding Shift lands and gets out unhurt");
        // Empty in the air. The game lets nobody in again for three seconds
        pause(3500);
        ride(helicopter);
        pause(2000);
        hold(client.options.keyJump, 1500);
        onServer(() -> {
            helicopter.setEnergy(0);
            return null;
        });
        waitFor("a soft landing", 30, () -> onServer(() -> helicopter.getY() - lab.getY() < 0.1));
        check(onServer(() -> player().getHealth()) == 20, "an empty battery is not deadly");
        pause(700);
        hold(client.options.keyShift, 500);
        waitFor("getting out", 10, () -> onServer(() -> player().getVehicle() == null));
        // Picking it up
        onServer(() -> {
            helicopter.setEnergy(1234);
            for (int i = 0; i < 6 && !helicopter.isRemoved(); i++) {
                helicopter.hurtServer((net.minecraft.server.level.ServerLevel) Compat.level(player()), Compat.level(player()).damageSources().playerAttack(player()), 1);
            }
            return null;
        });
        waitFor("the item", 10, () -> countAll(betterminecraft.vehicle.Vehicles.item(betterminecraft.vehicle.ElectricVehicle.Kind.HELICOPTER))
            + lying(betterminecraft.vehicle.Vehicles.item(betterminecraft.vehicle.ElectricVehicle.Kind.HELICOPTER)) == 1);
        clear();
    }

    void console0(String command) {
        net.minecraft.server.MinecraftServer server = client.getSingleplayerServer();
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), command);
    }

    /** Right-clicks a vehicle. */
    void ride(net.minecraft.world.entity.Entity vehicle) throws Exception {
        onClient(() -> {
            net.minecraft.world.entity.Entity shown = client.level.getEntity(vehicle.getId());
            client.gameMode.interact(client.player, shown, new net.minecraft.world.phys.EntityHitResult(shown), net.minecraft.world.InteractionHand.MAIN_HAND);
            return null;
        });
        waitFor("getting in", 5, () -> onServer(() -> player().getVehicle() == vehicle) && onClient(() -> client.player.getVehicle() != null));
    }

    void boat() throws Exception {
        onServer(() -> { // a pool
            lab = lab.above(30);
            for (int x = -5; x <= 5; x++) {
                for (int z = -40; z <= 5; z++) {
                    set(lab.offset(x, -2, z), Blocks.SMOOTH_STONE.defaultBlockState());
                    set(lab.offset(x, -1, z), Math.abs(x) == 5 || z == 5 || z == -40 ? Blocks.SMOOTH_STONE.defaultBlockState() : Blocks.WATER.defaultBlockState());
                }
            }
            return null;
        });
        clear();
        put(0, betterminecraft.vehicle.Vehicles.create(betterminecraft.vehicle.ElectricVehicle.Kind.BOAT, 5_000));
        select(0);
        face(0.5, 0, 5.5, 180);
        aim(40);
        pause(600);
        use();
        waitFor("a boat", 5, () -> onServer(() -> nearest(betterminecraft.vehicle.ElectricBoat.class) != null));
        betterminecraft.vehicle.ElectricBoat boat = onServer(() -> nearest(betterminecraft.vehicle.ElectricBoat.class));
        check(onServer(boat::energy) == 5_000 && count(null) == 0, "the energy moves into the boat");
        pause(1200);
        view("boat-side", boat.getX() - lab.getX() + 3.6, 0.3, boat.getZ() - lab.getZ() + 2.5, boat.getX() - lab.getX(), 0.2, boat.getZ() - lab.getZ());
        view("boat-front", boat.getX() - lab.getX() - 2.2, 0.4, boat.getZ() - lab.getZ() - 4, boat.getX() - lab.getX(), 0.2, boat.getZ() - lab.getZ());
        ride(boat);
        pause(500);
        screenshot("boat-inside");
        camera(net.minecraft.client.CameraType.THIRD_PERSON_BACK);
        double from = onServer(boat::getZ);
        hold(client.options.keyUp, 1500);
        screenshot("boat-drives");
        double fast = from - onServer(boat::getZ);
        waitFor("energy to be used", 5, () -> onServer(boat::energy) < 5_000);
        pause(1500);
        onServer(() -> {
            boat.setEnergy(0);
            return null;
        });
        pause(300);
        double middle = onServer(boat::getZ);
        hold(client.options.keyUp, 1500);
        double slow = middle - onServer(boat::getZ);
        System.out.println("PLAYTEST boat: " + fast + " blocks with energy, " + slow + " without");
        check(fast > 2 * slow && slow > 1, "the motor makes it fast");
        camera(net.minecraft.client.CameraType.FIRST_PERSON);
        hold(client.options.keyShift, 500);
        waitFor("getting out", 10, () -> onServer(() -> player().getVehicle() == null));
        rejoin();
        check(onServer(() -> nearest(betterminecraft.vehicle.ElectricBoat.class) != null), "it is saved with the world");
    }

    // --- extra slots

    betterminecraft.inventory.ExtraSlots extra() {
        return betterminecraft.inventory.ExtraSlots.of(player());
    }

    /** In the main inventory and the extra slots, on both sides. */
    int countAll(Item item) throws Exception {
        pause(300);
        int main = count(item);
        int server = onServer(() -> extra().getItems().stream().filter(stack -> stack.getItem() == item).mapToInt(ItemStack::getCount).sum());
        int shown = onClient(() -> betterminecraft.inventory.ExtraSlots.of(client.player).getItems().stream()
            .filter(stack -> stack.getItem() == item).mapToInt(ItemStack::getCount).sum());
        check(server == shown, "client shows " + shown + " x " + item + " in the extra slots, server has " + server);
        return main + server;
    }

    /** The extra slots must not catch clicks that are meant for something else in the window. */
    void buttons() throws Exception {
        platform(30, -6, 6, -6, 6, Blocks.SMOOTH_STONE);
        Block[] blocks = {null, Blocks.CRAFTING_TABLE, Blocks.FURNACE, Blocks.ANVIL};
        for (int i = 1; i < blocks.length; i++) {
            Block block = blocks[i];
            BlockPos pos = lab.offset(i, 0, 0);
            onServer(() -> {
                set(pos, block.defaultBlockState());
                return null;
            });
        }
        for (int columns = 0; columns < 2; columns++) {
            for (int i = 0; i < blocks.length; i++) {
                if (blocks[i] == null) {
                    onClient(() -> {
                        client.gui.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(client.player));
                        return null;
                    });
                } else {
                    face(i + 0.5, 0, 2.5, 180);
                    select(0);
                    clickBlock(lab.offset(i, 0, 0));
                    waitFor("the window", 10, () -> client.player.containerMenu.containerId != 0);
                }
                pause(400);
                String covered = onClient(() -> {
                    Screen screen = client.gui.screen();
                    for (net.minecraft.client.gui.components.events.GuiEventListener child : screen.children()) {
                        if (child instanceof net.minecraft.client.gui.components.AbstractWidget widget && widget.isActive()
                                && !(child instanceof net.minecraft.client.gui.components.inventory.SlotGroup)) {
                            Object hit = screen.getChildAt(widget.getX() + widget.getWidth() / 2.0, widget.getY() + widget.getHeight() / 2.0).orElse(null);
                            if (hit != child) {
                                return child + " is covered by " + hit;
                            }
                        }
                    }
                    return "";
                });
                check(covered.isEmpty(), screenName() + ": " + covered);
                if (blocks[i] != Blocks.ANVIL) {
                    int before = bookButton(false);
                    bookButton(true);
                    pause(400);
                    check(bookButton(false) == before + 77, "the recipe book opens in " + screenName());
                    screenshot("recipe-book");
                    bookButton(true);
                    pause(200);
                    check(bookButton(false) == before, "and closes");
                }
                close();
            }
            onServer(() -> {
                extra().buy();
                return null;
            });
        }
    }

    String screenName() throws Exception {
        return onClient(() -> client.gui.screen().getClass().getSimpleName());
    }

    /** Where the button of the recipe book is. It moves aside with the window when the book opens. */
    int bookButton(boolean click) throws Exception {
        return onClient(() -> {
            Screen screen = client.gui.screen();
            for (net.minecraft.client.gui.components.events.GuiEventListener child : screen.children()) {
                if (child instanceof net.minecraft.client.gui.components.ImageButton button && child.getClass().getSimpleName().equals("RecipeBookToggleButton")) {
                    if (click) {
                        screen.mouseClicked(new net.minecraft.client.input.MouseButtonEvent(button.getX() + 10, button.getY() + 9,
                            new net.minecraft.client.input.MouseButtonInfo(1, 0)), false);
                    }
                    return button.getX();
                }
            }
            throw new AssertionError("no button for the recipe book");
        });
    }

    void extraSlots() throws Exception {
        platform(30, -6, 6, -6, 6, Blocks.SMOOTH_STONE);
        earn(400_000_00L);
        long before = balance();
        open("shop");
        screenshot("shop-start");
        click(21, 0, "PICKUP");
        click(33, 0, "PICKUP");
        waitFor("the page", 10, () -> title().equals("Extra Inventory"));
        click(20, 0, "PICKUP");
        check(balance() == before, "columns are bought in order");
        click(19, 0, "PICKUP");
        click(19, 0, "PICKUP");
        check(balance() == before - 50_000_00L && onServer(() -> extra().columns()) == 1, "the first one costs $50,000, once");
        click(20, 0, "PICKUP");
        click(21, 0, "PICKUP");
        check(balance() == before - 300_000_00L, "then $100,000 and $150,000");
        click(23, 0, "PICKUP");
        check(onServer(() -> extra().columns()) == 3 && onClient(() -> betterminecraft.inventory.ExtraSlots.of(client.player).columns()) == 3, "both sides know");
        pause(600);
        screenshot("slots-page");
        close();

        // A full inventory
        for (int i = 0; i < 36; i++) {
            put(i, new ItemStack(Items.DIRT, 64));
        }
        onServer(() -> {
            Compat.inventory(player()).add(new ItemStack(Items.DIAMOND, 40));
            Compat.inventory(player()).add(new ItemStack(Items.DIAMOND, 40));
            Compat.inventory(player()).add(new ItemStack(Items.IRON_PICKAXE));
            return null;
        });
        check(countAll(Items.DIAMOND) == 80 && countAll(Items.IRON_PICKAXE) == 1, "what does not fit goes to the extra slots");
        onClient(() -> {
            client.gui.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(client.player));
            return null;
        });
        pause(800);
        screenshot("slots-inventory");
        // 46 is the first extra slot; to the hand and into another one
        click(46, 0, "PICKUP");
        click(46 + 26, 0, "PICKUP");
        check(countAll(Items.DIAMOND) == 80 && onServer(() -> extra().getItem(26).getItem()) == Items.DIAMOND, "they work like all others");
        click(46 + 26, 0, "PICKUP");
        click(46 + 27, 0, "PICKUP");
        check(onServer(() -> extra().getItem(27).isEmpty()), "but only those that were bought");
        click(46 + 26, 0, "PICKUP");
        click(46 + 26, 0, "QUICK_MOVE");
        check(countAll(Items.DIAMOND) == 80, "nothing doubles");
        close();

        // Windows of blocks
        onServer(() -> {
            set(lab.offset(2, 0, 0), Blocks.CHEST.defaultBlockState());
            set(lab.offset(3, 0, 2), Blocks.CRAFTING_TABLE.defaultBlockState());
            chest(lab.offset(2, 0, 0)).setItem(0, new ItemStack(Items.EMERALD, 64));
            chest(lab.offset(2, 0, 0)).setItem(1, new ItemStack(Items.EMERALD, 64));
            return null;
        });
        face(2.5, 0, 2.5, 180);
        select(0);
        clickBlock(lab.offset(2, 0, 0));
        waitFor("the chest", 10, () -> client.player.containerMenu.containerId != 0);
        click(0, 0, "QUICK_MOVE");
        click(1, 0, "QUICK_MOVE");
        check(countAll(Items.EMERALD) == 128 && onServer(() -> chest(lab.offset(2, 0, 0)).isEmpty()), "shift-click fills the extra slots");
        pause(500);
        screenshot("slots-chest");
        int emeralds = 27 + 36 + onServer(() -> {
            for (int i = 0; i < 27; i++) {
                if (extra().getItem(i).getItem() == Items.EMERALD) {
                    return i;
                }
            }
            return -1;
        });
        click(emeralds, 0, "QUICK_MOVE");
        check(countAll(Items.EMERALD) == 64 && onServer(() -> chest(lab.offset(2, 0, 0)).getItem(0).getCount()) == 64, "and empties them");
        close();
        put(9, ItemStack.EMPTY);
        clickBlock(lab.offset(2, 0, 0));
        waitFor("the chest", 10, () -> client.player.containerMenu.containerId != 0);
        click(0, 0, "QUICK_MOVE");
        check(onServer(() -> Compat.inventory(player()).getItem(9).getItem()) == Items.EMERALD, "the normal inventory comes first");
        close();
        clickBlock(lab.offset(3, 0, 2));
        waitFor("the crafting table", 10, () -> client.player.containerMenu.containerId != 0);
        pause(500);
        screenshot("slots-crafting");
        close();
        put(10, ItemStack.EMPTY);

        // Kept over a restart, dropped by a death
        rejoin();
        check(countAll(Items.DIAMOND) == 80 && onServer(() -> extra().columns()) == 3 && onClient(() -> betterminecraft.inventory.ExtraSlots.of(client.player).columns()) == 3,
            "they are saved");
        die();
        check(countAll(Items.DIAMOND) == 0, "a death empties them");
        check(lying(Items.DIAMOND) == 80, "and drops what was in them, " + lying(Items.DIAMOND));
        check(onServer(() -> extra().columns()) == 3 && onClient(() -> betterminecraft.inventory.ExtraSlots.of(client.player).columns()) == 3, "but not the slots");
        console("gamerule minecraft:keep_inventory true");
        clear();
        onServer(() -> {
            extra().insert(new ItemStack(Items.EMERALD, 5));
            return null;
        });
        die();
        check(countAll(Items.EMERALD) == 5, "keepInventory keeps them");
        console("clear @a minecraft:emerald");
        check(countAll(Items.EMERALD) == 0, "/clear clears them");
        console("gamerule minecraft:keep_inventory false");
    }

    // --- homes and shares

    double distance(BlockPos pos) throws Exception {
        return onServer(() -> Compat.center(pos).distanceTo(player().position()));
    }

    void homes() throws Exception {
        platform(60, -4, 4, -4, 4, Blocks.STONE);
        earn(100_000_00);
        long before = balance();
        BlockPos home = onServer(this::position);
        command("home");
        check(distance(home) < 2 && balance() == before, "there is no home yet");
        command("sethome");
        check(before - balance() == betterminecraft.travel.Homes.price(0), "the first home is cheap");
        command("sethome mine");
        check(before - balance() == betterminecraft.travel.Homes.price(0), "the second one has to be bought in the window");
        face(3.5, 0, 3.5, 0);
        pause(500);
        open("homes");
        screenshot("homes");
        click(19, 0, "PICKUP");
        check(before - balance() == betterminecraft.travel.Homes.price(0) + betterminecraft.travel.Homes.price(1), "a click buys the next one");
        click(20, 1, "PICKUP");
        close();
        before = balance();
        onServer(() -> {
            Compat.level(player()).getChunk(lab.offset(200, 0, 0));
            set(lab.offset(200, -1, 0), Blocks.STONE.defaultBlockState());
            return null;
        });
        face(200.5, 0, 0.5, 0);
        pause(1500);
        command("home");
        pause(1500);
        check(distance(home) > 100, "it takes three seconds");
        waitFor("the way home", 5, () -> distance(home) < 2);
        check(before - balance() == 10_00, "the way to the first home costs $10");
        before = balance();
        command("home home2");
        pause(500);
        face(2.5, 0, 0.5, 0);
        pause(4000);
        check(balance() == before && distance(lab.offset(2, 0, 0)) < 2, "whoever moves stays where they are");

        // Death
        clear();
        console("setworldspawn " + (lab.getX() + 200) + " " + lab.getY() + " " + lab.getZ()); // or the new life may begin on the platform
        put(5, new ItemStack(Items.DIAMOND_BLOCK, 64));
        put(6, new ItemStack(Items.DIRT, 10));
        set(lab.offset(2, -1, 0), Blocks.LAVA.defaultBlockState());
        onServer(() -> {
            Compat.abilities(player()).invulnerable = false;
            player().hurtServer((net.minecraft.server.level.ServerLevel) Compat.level(player()), Compat.level(player()).damageSources().genericKill(), Float.MAX_VALUE);
            return null;
        });
        waitFor("the death", 10, () -> client.gui.screen() instanceof net.minecraft.client.gui.screens.DeathScreen);
        onClient(() -> {
            client.player.respawn();
            client.gui.setScreen(null);
            return null;
        });
        waitFor("a new life", 20, () -> client.player.isAlive() && onServer(() -> player().isAlive()));
        pause(3000);
        check(count(Items.DIAMOND_BLOCK) == 0 && distance(home) > 20, "everything is still up there");
        long worth = (long) (64 * PriceTable.get("minecraft:diamond_block").buyCents * 0.35);
        before = balance();
        open("homes");
        screenshot("homes-after-death");
        close();
        command("back");
        waitFor("the way back", 8, () -> distance(home) < 5);
        long paid = before - balance();
        check(Math.abs(paid - Math.min(10_000_00, Math.min(before / 2, worth / 10))) < 5_00, "a tenth of what was lost: " + paid);
        check(onServer(() -> player().hasEffect(net.minecraft.world.effect.MobEffects.RESISTANCE)), "and nothing hurts for a moment");
        // Some of it may have fallen off the platform, and the chunks need a moment to load
        waitFor("the lost things", 15, () -> {
            onServer(() -> {
                Compat.level(player()).getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, player().getBoundingBox().inflate(150)).forEach(item -> {
                    check(item.isPermanentlyInvulnerable() || item.getItem().getItem() != Items.DIAMOND_BLOCK, "nothing destroys what was lost");
                    item.setPos(player().position());
                });
                return null;
            });
            pause(500);
            return count(Items.DIAMOND_BLOCK) == 64 && count(Items.DIRT) == 10;
        });
        before = balance();
        command("back");
        pause(3500);
        check(balance() == before, "only once");
        set(lab.offset(2, -1, 0), Blocks.STONE.defaultBlockState());
        clear();
    }

    /** What the player reads when pointing at a slot of the open window. */
    private String lines(int slot) throws Exception {
        String text = onClient(() -> {
            ItemStack stack = client.player.containerMenu.slots.get(slot).getItem();
            StringBuilder all = new StringBuilder(stack.getHoverName().getString());
            Compat.lore(stack).forEach(line -> all.append(" | ").append(line.getString()));
            return all.toString();
        });
        System.out.println("PLAYTEST slot " + slot + ": " + text);
        return text;
    }

    void stocks() throws Exception {
        earn(1_000_000_00);
        open("shop");
        screenshot("shop-with-stocks");
        click(48, 0, "PICKUP");
        pause(500);
        check(title().equals("Stock Exchange"), "the shop opens the exchange");
        screenshot("stocks");
        for (int slot = 18; slot < 27; slot++) {
            String text = lines(slot);
            check(text.contains("Risk: ") && text.contains("Over 10 days"), "the window tells how risky a company is: " + text);
        }
        check(lines(4).contains("can also lose nearly everything"), "and warns: " + lines(4));
        click(20, 0, "PICKUP");
        pause(300);
        screenshot("stock-chart");
        long before = balance();
        betterminecraft.economy.Exchange exchange = BetterMinecraftMod.stocks(client.getSingleplayerServer());
        betterminecraft.economy.Exchange.Company company = betterminecraft.economy.Exchange.Company.REDSTONE;
        check(exchange.past(company).size() == betterminecraft.economy.Exchange.KEPT, "a new world has a chart already");
        long ten = exchange.cost(company, 10);
        check(lines(38).contains("On average ") && lines(38).contains("The price goes to ") && lines(38).contains("(+0.1%)"), "buying 100 says how far it lifts the price: " + lines(38));
        click(37, 0, "PICKUP");
        check(exchange.shares(player().getUUID(), company) == 10 && before - balance() == ten, "ten shares");
        pause(300);
        check(lines(37).contains("with the fee of 1%"), "buying names the fee: " + lines(37));
        check(lines(42).contains("less the fee of 1%"), "selling names the fee: " + lines(42));
        for (String type : CLICK_TYPES) {
            if (!type.equals("PICKUP") && !type.equals("QUICK_MOVE")) {
                click(36, 0, type);
                click(40, 0, type);
            }
        }
        check(exchange.shares(player().getUUID(), company) == 10 && count(null) == 0, "nothing can be taken out");
        click(43, 0, "PICKUP");
        check(exchange.shares(player().getUUID(), company) == 10, "one cannot sell 100 of 10");
        click(47, 0, "PICKUP");
        pause(300);
        screenshot("stock-chart-days");
        click(44, 0, "PICKUP");
        check(exchange.shares(player().getUUID(), company) == 0, "all sold");
        check(before > balance() && before - balance() < exchange.price(company) / 4 + 100, "for the fee");
        close();
    }

    void floor(int x0, int z0, int x1, int z1, Block block) throws Exception {
        onServer(() -> {
            for (int x = x0; x <= x1; x++) {
                for (int z = z0; z <= z1; z++) {
                    Compat.level(player()).getChunk(lab.offset(x, 0, z));
                    set(lab.offset(x, -1, z), block.defaultBlockState());
                }
            }
            return null;
        });
    }

    void storage() throws Exception {
        floor(-4, 0, 14, 12, Blocks.STONE);
        face(4.5, 0, 6.5, 180);
        BlockPos vault = place(Machine.VAULT, 0, 0, 3, 2_000_000);
        BlockPos hub = place(Machine.STORAGE, 1, 0, 3, 0);
        onServer(() -> {
            net.minecraft.world.level.block.state.BlockState chest = Blocks.CHEST.defaultBlockState();
            set(lab.offset(1, 1, 3), chest); // the intake
            for (int x : new int[] {2, 4, 6}) {
                set(lab.offset(x, 0, 3), chest.setValue(net.minecraft.world.level.block.ChestBlock.TYPE, net.minecraft.world.level.block.state.properties.ChestType.RIGHT)
                    .setValue(net.minecraft.world.level.block.ChestBlock.FACING, net.minecraft.core.Direction.SOUTH));
                set(lab.offset(x + 1, 0, 3), chest.setValue(net.minecraft.world.level.block.ChestBlock.TYPE, net.minecraft.world.level.block.state.properties.ChestType.LEFT)
                    .setValue(net.minecraft.world.level.block.ChestBlock.FACING, net.minecraft.core.Direction.SOUTH));
            }
            set(lab.offset(8, 0, 3), Blocks.BARREL.defaultBlockState());
            set(lab.offset(8, 1, 3), Blocks.BARREL.defaultBlockState());
            check(chest(lab.offset(2, 0, 3)).getContainerSize() == 54, "double chests");
            Item[] mess = {Items.COBBLESTONE, Items.DIAMOND, Items.BREAD, Items.OAK_LOG, Items.REDSTONE, Items.COBBLESTONE, Items.STONE_BRICKS, Items.CARROT, Items.IRON_SWORD};
            for (int i = 0; i < 90; i++) {
                net.minecraft.world.Container into = chest(lab.offset(2 + i % 7, 0, 3));
                into.setItem(i * 5 % into.getContainerSize(), new ItemStack(mess[i % mess.length], mess[i % mess.length] == Items.IRON_SWORD ? 1 : 7));
            }
            ItemStack special = new ItemStack(Items.IRON_SWORD);
            special.setDamageValue(50);
            chest(lab.offset(1, 1, 3)).setItem(5, named(special));
            chest(lab.offset(1, 1, 3)).setItem(6, new ItemStack(Items.EMERALD, 30));
            return null;
        });
        java.util.Map<Item, Integer> before = onServer(this::stored);
        waitFor("everything in order", 10, () -> onServer(() -> chest(lab.offset(1, 1, 3)).isEmpty() && groups() == stored().size() + 1));
        check(onServer(this::stored).equals(before), "nothing got lost: " + before + " " + onServer(this::stored));
        clickBlock(hub);
        waitFor("the window", 10, () -> client.player.containerMenu.containerId != 0);
        pause(1200);
        screenshot("storage");
        String first = onServer(() -> Compat.id(player().containerMenu.slots.get(0).getItem().getItem()));
        Item item = Compat.item(first.replace("minecraft:", ""));
        click(0, 0, "PICKUP");
        int taken = count(item);
        check(taken == Math.min(64, before.get(item)), "a stack: " + taken + " of " + first);
        click(81, 0, "PICKUP"); // the first slot of the hotbar
        check(count(item) == 0 && onServer(this::stored).equals(before), "and back");
        for (String type : CLICK_TYPES) {
            click(1, 0, type);
        }
        close();
        onServer(() -> {
            java.util.Map<Item, Integer> all = stored();
            for (int i = 0; i < 41; i++) {
                ItemStack stack = Compat.inventory(player()).getItem(i);
                all.merge(stack.getItem(), stack.getCount(), Integer::sum);
            }
            all.remove(Items.AIR);
            check(all.equals(before), "no click makes more of anything: " + before + " " + all);
            return null;
        });
        clear();
        onServer(() -> {
            grid().toggle(device(hub));
            chest(lab.offset(1, 1, 3)).setItem(0, new ItemStack(Items.EMERALD, 3));
            return null;
        });
        pause(2500);
        check(onServer(() -> !chest(lab.offset(1, 1, 3)).isEmpty()), "nothing happens while it is off");
        onServer(() -> {
            for (int x = 1; x <= 8; x++) {
                for (int y = 0; y <= 1; y++) {
                    chest(lab.offset(x, 0, 3)); // the contents would lie around otherwise
                    if (chest(lab.offset(x, y, 3)) != null) {
                        chest(lab.offset(x, y, 3)).clearContent();
                    }
                    set(lab.offset(x, y, 3), Blocks.AIR.defaultBlockState());
                }
            }
            set(vault, Blocks.AIR.defaultBlockState());
            return null;
        });
        pause(1500);
        dropped();
    }

    java.util.List<net.minecraft.world.Container> store() {
        java.util.List<net.minecraft.world.Container> all = new java.util.ArrayList<>();
        for (BlockPos pos : new BlockPos[] {lab.offset(2, 0, 3), lab.offset(4, 0, 3), lab.offset(6, 0, 3), lab.offset(8, 0, 3), lab.offset(8, 1, 3), lab.offset(1, 1, 3)}) {
            all.add(chest(pos));
        }
        return all;
    }

    java.util.Map<Item, Integer> stored() {
        java.util.Map<Item, Integer> all = new java.util.HashMap<>();
        for (net.minecraft.world.Container container : store()) {
            for (int i = 0; i < container.getContainerSize(); i++) {
                if (!container.getItem(i).isEmpty()) {
                    all.merge(container.getItem(i).getItem(), container.getItem(i).getCount(), Integer::sum);
                }
            }
        }
        return all;
    }

    /** How often one meets another thing when looking through all slots. As few as possible if everything is sorted. */
    int groups() {
        int groups = 0;
        ItemStack last = ItemStack.EMPTY;
        for (net.minecraft.world.Container container : store()) {
            for (int i = 0; i < container.getContainerSize(); i++) {
                ItemStack stack = container.getItem(i);
                if (!stack.isEmpty() && !ItemStack.isSameItemSameComponents(stack, last)) {
                    groups++;
                    last = stack;
                }
            }
        }
        return groups;
    }

    void builder() throws Exception {
        floor(-14, -32, 20, 12, Blocks.GRASS_BLOCK);
        face(3.5, 0, 6.5, 180);
        place(Machine.VAULT, 0, 0, 3, 3_000_000);
        BlockPos station = place(Machine.BUILDER, 1, 0, 3, 0);
        onServer(() -> {
            for (int x = 2; x <= 7; x++) {
                set(lab.offset(x, 0, 3), Blocks.BARREL.defaultBlockState());
            }
            set(lab.offset(1, 1, -8), Blocks.STONE.defaultBlockState()); // in the way of the house
            return null;
        });
        clickBlock(station);
        waitFor("the window", 10, () -> client.player.containerMenu.containerId != 0);
        pause(300);
        screenshot("builder-list");
        click(0, 0, "PICKUP");
        pause(600);
        screenshot("builder-main");
        betterminecraft.power.Builder builder = onServer(() -> betterminecraft.power.Builder.of((net.minecraft.server.level.ServerLevel) Compat.level(player()), device(station)));
        check(builder.plan() != null, "the cottage is chosen");
        click(37, 0, "PICKUP");
        pause(300);
        screenshot("builder-material");
        earn(2_000_000_00);
        long before = balance();
        click(47, 0, "PICKUP");
        long paid = before - balance();
        check(paid > 0, "the material is bought");
        System.out.println("PLAYTEST a cottage costs " + paid / 100);
        click(45, 0, "PICKUP");
        click(38, 0, "PICKUP");
        pause(300);
        screenshot("builder-place");
        click(42, 0, "PICKUP");
        click(42, 0, "PICKUP");
        click(42, 0, "PICKUP");
        click(42, 0, "PICKUP");
        click(45, 0, "PICKUP");
        for (int i = 0; i < 4; i++) {
            click(41, 0, "PICKUP");
        }
        check(builder.settings().drones() == 6, "six drones");
        click(44, 0, "PICKUP");
        close();
        pause(6000);
        screenshot("builder-working");
        waitFor("the house", 90, () -> onServer(builder::isDone));
        System.out.println("PLAYTEST " + onServer(builder::report));
        pause(1000);
        screenshot("builder-done");
        face(12.5, 1, -1.5, 135);
        pause(1500);
        screenshot("builder-done-side");
        onServer(() -> {
            compare(builder);
            check(builder.needed().values().stream().allMatch(count -> count <= 0 || count == 1), "nothing is missing: " + builder.needed());
            return null;
        });
        become(Career.FARMER, 1);
        check(onServer(() -> {
            betterminecraft.power.Builder.Settings where = builder.settings();
            for (BlockPos pos : BlockPos.betweenClosed(where.x(), where.y(), where.z(), where.x() + builder.plan().width - 1,
                    where.y() + builder.plan().height - 1, where.z() + builder.plan().length - 1)) {
                BlockState log = Compat.level(player()).getBlockState(pos);
                if (betterminecraft.jobs.Wages.HARVEST.containsKey(Compat.id(log.getBlock()).replace("minecraft:", "")) && !Compat.hasAge(log)) {
                    long cash = BetterMinecraftMod.economy(client.getSingleplayerServer()).balance(player().getUUID());
                    check(player().gameMode.destroyBlock(pos.immutable()), "a log is dug out of the house");
                    set(pos.immutable(), log);
                    return BetterMinecraftMod.economy(client.getSingleplayerServer()).balance(player().getUUID()) - cash;
                }
            }
            return -1L;
        }) == 0, "wood that the drones have placed is no work");
        // Copy it with the surveyor and look whether the copy is the same
        betterminecraft.power.Builder.Settings at = builder.settings();
        java.util.List<String> filesBefore = betterminecraft.blueprint.Library.files();
        put(0, new ItemStack(PowerItems.surveyor()));
        onClient(() -> {
            Compat.inventory(client.player).setSelectedSlot(0);
            return null;
        });
        for (int[] corner : new int[][] {{at.x(), at.y(), at.z()},
                {at.x() + builder.plan().width - 1, at.y() + builder.plan().height - 1, at.z() + builder.plan().length - 1}}) {
            onServer(() -> {
                Compat.abilities(player()).mayfly = true;
                Compat.abilities(player()).flying = true;
                player().onUpdateAbilities();
                set(new BlockPos(corner[0], corner[1], corner[2]).above(40), Blocks.AIR.defaultBlockState());
                Compat.teleport(player(), (net.minecraft.server.level.ServerLevel) Compat.level(player()), corner[0] + 0.5, corner[1] + (corner[1] == at.y() ? 30 : 0), corner[2] + 0.5);
                return null;
            });
            pause(300);
            onServer(() -> {
                // Far from any block, so the place of the player counts. The first corner is in the ground, so it is set by hand
                ItemStack stack = Compat.inventory(player()).getItem(0);
                player().setXRot(-90);
                Item surveyor = PowerItems.surveyor();
                surveyor.use(Compat.level(player()), player(), net.minecraft.world.InteractionHand.MAIN_HAND);
                if (corner[1] == at.y()) {
                    Compat.setMark(stack, "corners:" + Compat.dimension(Compat.level(player())) + ";" + corner[0] + "," + corner[1] + "," + corner[2]);
                }
                return null;
            });
        }
        pause(500);
        face(12.5, 1, -1.5, 135);
        pause(800);
        screenshot("surveyor");
        onServer(() -> {
            player().setShiftKeyDown(true);
            PowerItems.surveyor().use(Compat.level(player()), player(), net.minecraft.world.InteractionHand.MAIN_HAND);
            player().setShiftKeyDown(false);
            return null;
        });
        waitFor("the name window", 10, () -> client.player.containerMenu.containerId != 0);
        pause(400);
        click(2, 0, "PICKUP");
        pause(800);
        java.util.List<String> filesAfter = new java.util.ArrayList<>(betterminecraft.blueprint.Library.files());
        filesAfter.removeAll(filesBefore);
        check(filesAfter.size() == 1, "one more file: " + filesAfter);
        betterminecraft.blueprint.Blueprint copy = betterminecraft.blueprint.Library.load(filesAfter.get(0));
        check(copy.width == builder.plan().width && copy.height == builder.plan().height && copy.length == builder.plan().length, "the same size");
        for (int i = 0; i < copy.size(); i++) {
            net.minecraft.world.level.block.state.BlockState wanted = betterminecraft.blueprint.Materials.clean(builder.plan().get(i));
            check(wanted == null || betterminecraft.blueprint.Materials.matches(copy.get(i), wanted), "the same block: " + copy.get(i) + " " + wanted);
        }
        clear();
        onServer(() -> {
            Compat.abilities(player()).flying = false;
            Compat.abilities(player()).mayfly = false;
            player().onUpdateAbilities();
            for (int x = 0; x <= 7; x++) {
                if (chest(lab.offset(x, 0, 3)) != null) {
                    chest(lab.offset(x, 0, 3)).clearContent();
                }
                set(lab.offset(x, 0, 3), Blocks.AIR.defaultBlockState());
            }
            return null;
        });
        pause(1500);
        check(onServer(() -> shapes()) == 0, "nothing of the drones is left");
        dropped();
    }

    int shapes() {
        return Compat.level(player()).getEntitiesOfClass(net.minecraft.world.entity.Display.class, player().getBoundingBox().inflate(200)).size();
    }

    void compare(betterminecraft.power.Builder builder) {
        int wrong = 0;
        betterminecraft.power.Builder.Settings at = builder.settings();
        for (int i = 0; i < builder.plan().size(); i++) {
            net.minecraft.world.level.block.state.BlockState wanted = betterminecraft.blueprint.Materials.clean(builder.plan().get(i));
            int layer = builder.plan().width * builder.plan().length;
            BlockPos pos = new BlockPos(at.x() + i % builder.plan().width, at.y() + i / layer, at.z() + i % layer / builder.plan().width);
            net.minecraft.world.level.block.state.BlockState there = Compat.level(player()).getBlockState(pos);
            if (wanted != null && !betterminecraft.blueprint.Materials.matches(there, wanted) && wrong++ < 10) {
                System.out.println("PLAYTEST wrong at " + pos.subtract(new BlockPos(at.x(), at.y(), at.z())) + ": " + there + " instead of " + wanted);
            }
        }
        check(wrong == 0, wrong + " wrong blocks");
    }

    void drill() throws Exception {
        int[] at = onServer(() -> {
            net.minecraft.server.level.ServerLevel level = (net.minecraft.server.level.ServerLevel) Compat.level(player());
            int x = lab.getX() + 100;
            int z = lab.getZ() + 100;
            level.getChunk(x >> 4, z >> 4);
            return new int[] {x, Compat.ground(level, x, z) + 1, z};
        });
        BlockPos old = lab;
        lab = new BlockPos(at[0], at[1], at[2]);
        floor(-4, -4, 8, 8, Blocks.STONE);
        onServer(() -> {
            for (int x = -4; x <= 8; x++) {
                for (int z = -4; z <= 8; z++) {
                    for (int y = 0; y < 8; y++) {
                        set(lab.offset(x, y, z), Blocks.AIR.defaultBlockState());
                    }
                }
            }
            return null;
        });
        face(3.2, 0, 3.2, 135);
        place(Machine.VAULT, -1, 0, 0, 3_000_000);
        BlockPos pos = place(Machine.DRILL, 0, 0, 0, 0);
        onServer(() -> {
            for (int y = 1; y <= 4; y++) {
                set(lab.offset(0, y, 0), Blocks.BARREL.defaultBlockState());
            }
            return null;
        });
        clickBlock(pos);
        waitFor("the window", 10, () -> client.player.containerMenu.containerId != 0);
        click(10, 0, "PICKUP"); // 3 x 3
        click(22, 0, "PICKUP"); // 40 per second
        pause(300);
        screenshot("drill-window");
        click(40, 0, "PICKUP");
        close();
        pause(3500);
        screenshot("drill-working");
        face(1.5, 0, 3.0, 180);
        onServer(() -> {
            player().setXRot(60);
            player().connection.teleport(player().getX(), player().getY(), player().getZ(), 160, 60);
            return null;
        });
        pause(1500);
        screenshot("drill-shaft");
        betterminecraft.power.Drill drill = onServer(() -> betterminecraft.power.Drill.of((net.minecraft.server.level.ServerLevel) Compat.level(player()), device(pos)));
        waitFor("bedrock", 150, () -> onServer(drill::isFinished));
        System.out.println("PLAYTEST drill: " + onServer(drill::status) + ", " + onServer(drill::dug));
        onServer(() -> {
            int left = 0;
            for (int y = drill.bottom(); y < pos.getY(); y++) {
                for (int x = -1; x <= 1; x++) {
                    for (int z = -1; z <= 1; z++) {
                        net.minecraft.world.level.block.state.BlockState state = Compat.level(player()).getBlockState(new BlockPos(pos.getX() + x, y, pos.getZ() + z));
                        left += !state.isAir() && !state.is(Blocks.BEDROCK) && !Compat.hasBlockEntity(state) ? 1 : 0;
                    }
                }
            }
            check(left == 0, left + " blocks are left");
            int found = 0;
            for (int y = 1; y <= 4; y++) {
                net.minecraft.world.Container barrel = chest(lab.offset(0, y, 0));
                for (int i = 0; i < barrel.getContainerSize(); i++) {
                    found += barrel.getItem(i).getCount();
                }
            }
            check(found > 500, "the chests are filled: " + found);
            return null;
        });
        pause(2500);
        check(onServer(() -> device(pos).choice).endsWith("stop"), "it stays stopped");
        onServer(() -> {
            for (int y = 1; y <= 4; y++) {
                chest(lab.offset(0, y, 0)).clearContent();
                set(lab.offset(0, y, 0), Blocks.AIR.defaultBlockState());
            }
            set(pos, Blocks.AIR.defaultBlockState());
            set(lab.offset(-1, 0, 0), Blocks.AIR.defaultBlockState());
            return null;
        });
        pause(1500);
        check(onServer(() -> shapes()) == 0, "nothing of the laser is left");
        dropped();
        lab = old;
        face(0.5, 0, 0.5, 180);
    }

    /** Puts all designs into the world and takes pictures of them. */
    // --- a furnished house, flags and the handbook

    void furnitureStore() throws Exception {
        clear();
        earn(1_000_000_00L);
        open("shop");
        pause(500);
        screenshot("shop");
        long before = balance();
        click(50, 0, "PICKUP");
        check(balance() == before - 1000_00 && count(Items.WRITTEN_BOOK) == 1, "the handbook is sold");
        click(23, 0, "PICKUP");
        click(19, 0, "PICKUP");
        waitFor("the furniture store", 10, () -> title().equals("Furniture Store"));
        pause(500);
        screenshot("store-living");
        before = balance();
        click(30, 0, "PICKUP"); // the sofas
        pause(500);
        screenshot("store-sofas");
        click(18 + 5, 0, "PICKUP");
        check(count(furnitureItem("red_sofa")) == 1 && balance() == before - 350_00, "a red sofa");
        click(18 + 5, 0, "QUICK_MOVE");
        check(count(furnitureItem("red_sofa")) == 17 && balance() == before - 17 * 350_00, "and sixteen more");
        for (int tab = 1; tab <= 4; tab++) {
            click(tab, 0, "PICKUP");
            pause(400);
            screenshot("store-" + tab);
        }
        click(5, 0, "PICKUP");
        pause(300);
        click(28, 0, "PICKUP");
        pause(400);
        screenshot("store-flags");
        before = balance();
        click(18 + 7, 0, "PICKUP");
        check(count(furnitureItem("croatia_flag")) == 1 && balance() == before - 250_00, "a flag");
        close();
        // Every page of the electricity part
        open("shop");
        click(25, 0, "PICKUP");
        click(19, 0, "PICKUP");
        for (int section = 0; section < 7; section++) {
            click(section, 0, "PICKUP");
            pause(400);
            screenshot("electric-" + section);
        }
        close();
        onServer(() -> {
            Compat.inventory(player()).setItem(0, betterminecraft.shop.Handbook.create());
            return null;
        });
        pause(300);
        select(0);
        for (int page : new int[] {0, 1, 2, 5, 21, 22, 23, 24, 25, 26, 30, 33}) {
            onClient(() -> {
                net.minecraft.client.gui.screens.inventory.BookViewScreen screen = new net.minecraft.client.gui.screens.inventory.BookViewScreen(
                    net.minecraft.client.gui.screens.inventory.BookViewScreen.BookAccess.fromItem(client.player.getMainHandItem()));
                client.gui.setScreen(screen);
                screen.setPage(page);
                return null;
            });
            pause(200);
            screenshot("handbook-" + page);
        }
        onClient(() -> {
            client.gui.setScreen(null);
            return null;
        });
        clear();
    }

    static Item furnitureItem(String id) {
        return net.minecraft.core.registries.BuiltInRegistries.ITEM.getValue(Compat.modId(id));
    }

    /** Puts a piece where it knows its neighbors, as if a player had placed it. */
    BlockPos furnish(String id, int x, int y, int z, net.minecraft.core.Direction facing) throws Exception {
        return onServer(() -> {
            BlockPos pos = lab.offset(x, y, z);
            Block block = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getValue(Compat.modId(id));
            check(block != Blocks.AIR, id + " exists");
            BlockState state = block.defaultBlockState();
            if (state.hasProperty(BlockStateProperties.HORIZONTAL_FACING)) {
                state = state.setValue(BlockStateProperties.HORIZONTAL_FACING, facing);
            }
            Compat.level(player()).setBlock(pos, state, 3);
            Compat.level(player()).setBlock(pos, Block.updateFromNeighbourShapes(Compat.level(player()).getBlockState(pos), Compat.level(player()), pos), 3);
            return pos;
        });
    }

    void wall(int x0, int x1, int z0, int z1, String block) throws Exception {
        onServer(() -> {
            for (int x = x0; x <= x1; x++) {
                for (int z = z0; z <= z1; z++) {
                    for (int y = 0; y < 4; y++) {
                        set(lab.offset(x, y, z), Goods.item(block) instanceof net.minecraft.world.item.BlockItem item ? item.getBlock().defaultBlockState() : null);
                    }
                }
            }
            return null;
        });
    }

    BlockState at(BlockPos pos) throws Exception {
        return onServer(() -> Compat.level(player()).getBlockState(pos));
    }

    static String shown(BlockState state, String property) {
        return state.getProperties().stream().filter(p -> p.getName().equals(property)).map(p -> String.valueOf(state.getValue(p))).findFirst().orElse("");
    }

    void rooms() throws Exception {
        net.minecraft.core.Direction south = net.minecraft.core.Direction.SOUTH;
        net.minecraft.core.Direction east = net.minecraft.core.Direction.EAST;
        console("gamerule minecraft:advance_time false");
        console("time set noon");
        console("weather clear");
        platform(60, -8, 24, -6, 12, Blocks.OAK_PLANKS);
        wall(-5, 19, -3, -3, "white_concrete");
        wall(-5, -5, -3, 1, "white_concrete");
        wall(5, 5, -3, 1, "white_concrete");
        wall(12, 12, -3, 1, "white_concrete");
        wall(19, 19, -3, 1, "white_concrete");
        onServer(() -> {
            for (int x = 2; x <= 4; x++) {
                for (int y = 1; y <= 2; y++) {
                    set(lab.offset(x, y, -3), Blocks.GLASS.defaultBlockState());
                }
            }
            return null;
        });
        // Living room
        BlockPos sofa = furnish("red_sofa", -4, 0, -2, south);
        furnish("red_sofa", -3, 0, -2, south);
        furnish("red_sofa", -4, 0, -1, east);
        furnish("red_sofa", -4, 0, 0, east);
        check(!shown(at(sofa), "corner").equals("none"), "sofas go around the corner");
        furnish("spruce_coffee_table", -2, 0, 0, south);
        BlockPos tv = furnish("tv", 0, 1, -2, south);
        onServer(() -> {
            BlockState state = Compat.level(player()).getBlockState(tv);
            for (net.minecraft.world.level.block.state.properties.Property<?> property : state.getProperties()) {
                if (property.getName().equals("wall")) {
                    set(tv, state.setValue((net.minecraft.world.level.block.state.properties.BooleanProperty) property, true));
                }
            }
            return null;
        });
        for (int x = -1; x <= 1; x++) {
            furnish("spruce_console_table", x, 0, -2, south);
        }
        BlockPos curtain = null;
        for (int x = 2; x <= 4; x++) {
            for (int y = 2; y >= 0; y--) {
                curtain = furnish("blue_curtain", x, y, -2, south);
            }
        }
        // Kitchen
        BlockPos fridge = furnish("fridge", 6, 0, -2, south);
        furnish("fridge", 6, 1, -2, south);
        furnish("spruce_kitchen_counter", 7, 0, -2, south);
        BlockPos sink = furnish("spruce_kitchen_sink", 8, 0, -2, south);
        furnish("spruce_kitchen_counter", 9, 0, -2, south);
        BlockPos stove = furnish("stove", 10, 0, -2, south);
        furnish("spruce_kitchen_counter", 11, 0, -2, south);
        for (int x : new int[] {7, 8, 9, 11}) {
            furnish("spruce_wall_cabinet", x, 2, -2, south);
        }
        BlockPos hood = furnish("range_hood", 10, 2, -2, south);
        // Bathroom
        BlockPos tub = furnish("bathtub", 13, 0, -2, south);
        furnish("bathtub", 14, 0, -2, south);
        BlockPos basin = furnish("washbasin", 15, 0, -2, south);
        BlockPos mirror = furnish("bathroom_mirror", 15, 1, -2, south);
        BlockPos toilet = furnish("toilet", 16, 0, -2, south);
        BlockPos shower = furnish("shower", 18, 0, -2, south);

        clear();
        face(0.5, 0, 3.2, 180);
        pause(3000);
        screenshot("living-room");
        for (int channel = 1; channel <= 5; channel++) {
            clickBlock(tv);
            check(shown(at(tv), "channel").equals("" + channel), "channel " + channel);
            pause(500);
            screenshot("tv-" + channel);
        }
        face(1.5, 0, 1.2, 180);
        clickBlock(curtain);
        check(onServer(() -> {
            for (int x = 2; x <= 4; x++) {
                for (int y = 0; y <= 2; y++) {
                    if (!shown(Compat.level(player()).getBlockState(lab.offset(x, y, -2)), "open").equals("true")) {
                        return false;
                    }
                }
            }
            return true;
        }), "the whole curtain opens");
        face(3.5, 0, 1.5, 180);
        pause(500);
        screenshot("curtain-open");
        face(-1.5, 0, 1.2, 135);
        pause(500);
        screenshot("sofa");
        clickBlock(sofa);
        waitFor("the player to sit", 5, () -> onServer(() -> player().getVehicle() != null) && client.player.getVehicle() != null);
        pause(700);
        screenshot("sitting");
        onServer(() -> {
            player().stopRiding();
            return null;
        });
        pause(700);
        check(onServer(() -> Compat.level(player()).getEntitiesOfClass(net.minecraft.world.entity.Display.class, new net.minecraft.world.phys.AABB(sofa).inflate(3)).isEmpty()),
            "the seat is gone");

        face(8.9, 0, 2.4, 180);
        clickBlock(hood);
        check(shown(at(hood), "lit").equals("true"), "the light of the hood");
        onServer(() -> {
            net.minecraft.world.Container in = chest(stove);
            in.setItem(0, new ItemStack(Items.BEEF, 2));
            in.setItem(1, new ItemStack(Items.COAL, 1));
            for (int i = 0; i < 6; i++) {
                chest(fridge).setItem(i * 4, new ItemStack(new Item[] {Items.APPLE, Items.CARROT, Items.MILK_BUCKET, Items.MELON_SLICE, Items.CAKE, Items.BEEF}[i]));
            }
            chest(fridge).setChanged();
            return null;
        });
        waitFor("the stove to cook", 20, () -> onServer(() -> chest(stove).getItem(2).getItem() == Items.COOKED_BEEF));
        pause(500);
        screenshot("kitchen");
        select(0);
        put(0, new ItemStack(Items.BUCKET));
        clickBlock(sink);
        check(count(Items.WATER_BUCKET) == 1, "the sink fills a bucket");
        clear();
        clickBlock(stove);
        waitFor("the window of the stove", 5, () -> client.player.containerMenu.containerId != 0);
        screenshot("stove");
        close();
        clickBlock(fridge);
        waitFor("the window of the fridge", 5, () -> client.player.containerMenu.containerId != 0);
        screenshot("fridge");
        close();

        face(15.5, 0, 2.2, 180);
        pause(500);
        screenshot("bathroom");
        clickBlock(mirror);
        clickBlock(shower);
        clickBlock(basin);
        onClient(() -> {
            client.options.keyShift.setDown(true);
            return null;
        });
        pause(400);
        clickBlock(tub);
        onClient(() -> {
            client.options.keyShift.setDown(false);
            return null;
        });
        check(shown(at(tub), "filled").equals("true") && shown(at(lab.offset(14, 0, -2)), "filled").equals("true"), "the whole tub is full");
        pause(500);
        screenshot("bathroom-on");
        clickBlock(toilet);
        waitFor("the player to sit", 5, () -> onServer(() -> player().getVehicle() != null));
        onServer(() -> {
            set(toilet, Blocks.AIR.defaultBlockState());
            return null;
        });
        waitFor("the player to stand up when the seat is broken", 5, () -> onServer(() -> player().getVehicle() == null));

        console("time set midnight");
        face(8.9, 0, 3.4, 180);
        pause(1500);
        screenshot("kitchen-night");
        face(0.5, 0, 3.2, 180);
        pause(500);
        screenshot("living-room-night");
        console("time set noon");
        for (String color : betterminecraft.furniture.Home.COLORS) {
            int i = betterminecraft.furniture.Home.COLORS.indexOf(color);
            furnish(color + "_sofa", -4 + i * 2 % 16, i / 8 * 2, 8 + i / 8, net.minecraft.core.Direction.NORTH);
        }
        face(3.5, 0, 2.5, 0);
        pause(800);
        screenshot("sofa-colors");
    }

    void paintings() throws Exception {
        platform(12, -8, 24, -6, 12, Blocks.SMOOTH_QUARTZ);
        wall(-6, 22, -3, -3, "white_concrete");
        onServer(() -> {
            for (int x = -6; x <= 22; x++) {
                for (int y = 4; y < 8; y++) {
                    set(lab.offset(x, y, -3), ((net.minecraft.world.item.BlockItem) Goods.item("white_concrete")).getBlock().defaultBlockState());
                }
            }
            int[][] at = {{-4, 1}, {1, 1}, {5, 1}, {9, 1}, {13, 1}, {-3, 4}, {0, 4}, {3, 4}, {6, 4}, {9, 4}, {11, 4}, {13, 4}, {15, 4}, {17, 4}};
            for (betterminecraft.furniture.Art art : betterminecraft.furniture.Art.values()) {
                ItemStack stack = art.create(client.getSingleplayerServer());
                check(!stack.isEmpty(), art.title + " is a painting");
                net.minecraft.world.entity.decoration.painting.Painting painting = new net.minecraft.world.entity.decoration.painting.Painting(Compat.level(player()),
                    lab.offset(at[art.ordinal()][0], at[art.ordinal()][1], -2), net.minecraft.core.Direction.SOUTH, stack.get(net.minecraft.core.component.DataComponents.PAINTING_VARIANT));
                Compat.level(player()).addFreshEntity(painting);
            }
            return null;
        });
        face(1.5, 0, 6, 180, -15);
        pause(1500);
        screenshot("paintings-1");
        face(13.5, 0, 6, 180, -15);
        pause(500);
        screenshot("paintings-2");
        // By hand, and back into the inventory
        clear();
        onServer(() -> {
            Compat.level(player()).getEntitiesOfClass(net.minecraft.world.entity.decoration.painting.Painting.class, new net.minecraft.world.phys.AABB(lab).inflate(40)).forEach(Entity::discard);
            Compat.inventory(player()).setItem(0, betterminecraft.furniture.Art.KOI_POND.create(client.getSingleplayerServer()));
            return null;
        });
        select(0);
        face(2.5, 0, 0.5, 180);
        pause(800);
        use();
        waitFor("the painting on the wall", 5, () -> onServer(() -> Compat.level(player()).getEntitiesOfClass(net.minecraft.world.entity.decoration.painting.Painting.class,
            new net.minecraft.world.phys.AABB(lab).inflate(10)).size() == 1));
        pause(500);
        screenshot("painting-by-hand");
        onServer(() -> {
            net.minecraft.server.level.ServerLevel level = (net.minecraft.server.level.ServerLevel) Compat.level(player());
            level.getEntitiesOfClass(net.minecraft.world.entity.decoration.painting.Painting.class, new net.minecraft.world.phys.AABB(lab).inflate(10))
                .forEach(painting -> painting.hurtServer(level, level.damageSources().playerAttack(player()), 1));
            return null;
        });
        face(2.5, 0, -1.2, 180);
        waitFor("the same painting", 8, () -> onServer(() -> ItemStack.isSameItemSameComponents(Compat.inventory(player()).getItem(0),
            betterminecraft.furniture.Art.KOI_POND.create(client.getSingleplayerServer()))));
        clear();
    }

    /** Just as the handbook explains it. */
    void turbine() throws Exception {
        platform(12, -10, 10, -10, 10, Blocks.STONE);
        BlockPos turbine = place(Machine.WATER, 0, 0, 0, 0);
        place(Machine.CONDUIT, 0, -1, 0, 0);
        BlockPos battery = place(Machine.SMALL_BATTERY, 0, -2, 0, 0);
        onServer(() -> {
            Compat.level(player()).setBlock(lab.offset(2, 0, 0), Blocks.WATER.defaultBlockState(), 3);
            return null;
        });
        waitFor("16 E per second from one bucket of water", 20, () -> onServer(() -> device(battery).network != null && device(battery).network.produced == 16));
        face(0.5, 0, 5.5, 180);
        pause(500);
        screenshot("turbine");
        check(device(turbine).isActive(), "it turns");

        // The window is about one kind only
        onServer(() -> { // a tall tree of the forest below may stand over them
            for (BlockPos pos : BlockPos.betweenClosed(lab.offset(4, 0, 5), lab.offset(8, 40, 7))) {
                set(pos.immutable(), Blocks.AIR.defaultBlockState());
            }
            return null;
        });
        for (int x = 0; x < 3; x++) {
            place(Machine.SOLAR, 5 + x, 0, 6, 0);
        }
        BlockPos solar = lab.offset(5, 0, 6);
        BlockPos cable = place(Machine.CONDUIT, 5, -1, 6, 0);
        for (int z = 5; z >= 0; z--) {
            place(Machine.CONDUIT, 5, -1, z, 0);
        }
        for (int x = 4; x >= 1; x--) {
            place(Machine.CONDUIT, x, -1, 0, 0);
        }
        BlockPos lamp = place(Machine.LAMP, 8, 0, 6, 0);
        console("time set noon");
        waitFor("all in one network", 10, () -> onServer(() -> device(solar).network == device(turbine).network && device(turbine).network.used == 1));
        onServer(() -> {
            betterminecraft.power.Device.Group panels = device(solar).network.groups.get(Machine.SOLAR);
            check(panels.count == 3 && panels.made == 30 && device(solar).made == 10, "3 panels make 30 E, without the turbine: " + panels.made + java.util.stream.IntStream.range(0, 3)
                .mapToObj(x -> ", " + betterminecraft.power.PowerGrid.state(device(solar.east(x)))).collect(java.util.stream.Collectors.joining()));
            betterminecraft.power.Device.Group turbines = device(solar).network.groups.get(Machine.WATER);
            check(turbines.count == 1 && turbines.made == 16, "and the turbine 16 E");
            String state = betterminecraft.power.PowerGrid.state(device(turbine));
            check(state.equals("gFlowing water on 4 sides"), state);
            return null;
        });
        waitFor("the cable to shine", 5, () -> property(cable, BlockStateProperties.LIT));
        BlockPos second = place(Machine.SMALL_BATTERY, 1, -2, 0, 5000);
        check(second != null, "two batteries");
        pause(1100);
        for (BlockPos pos : new BlockPos[] {solar, turbine, battery, lamp}) {
            openMachine(pos);
            pause(1300);
            screenshot("window-" + onServer(() -> device(pos).machine.id));
            close();
        }
        // Everything else, to look at
        int x = -8;
        for (Machine machine : new Machine[] {Machine.GENERATOR, Machine.WIND, Machine.SELLER, Machine.CHARGER, Machine.FURNACE, Machine.TELEPORTER, Machine.SCREEN,
                Machine.HUB, Machine.STORAGE, Machine.DRILL, Machine.REACTOR}) {
            BlockPos pos = place(machine, x++, 0, 8, 0);
            if (machine == Machine.GENERATOR) {
                coal(pos);
                continue;
            }
            pause(1100);
            openMachine(pos);
            pause(1300);
            screenshot("window-" + machine.id);
            close();
            onServer(() -> {
                betterminecraft.power.PowerBlock.brokenBy(player(), pos);
                set(pos, Blocks.AIR.defaultBlockState());
                return null;
            });
        }
        // Nothing flows without a turbine, sun and lamp
        onServer(() -> {
            for (BlockPos pos : new BlockPos[] {turbine, lamp, solar, solar.east(), solar.east(2)}) {
                betterminecraft.power.PowerBlock.brokenBy(player(), pos);
                set(pos, Blocks.AIR.defaultBlockState());
            }
            return null;
        });
        face(3.5, 1, 9.5, 180, 30);
        waitFor("the cable to go dark", 10, () -> !property(cable, BlockStateProperties.LIT));
        pause(500);
        screenshot("cable-dark");
    }

    void flags() throws Exception {
        console("time set noon");
        platform(20, -30, 30, -30, 14, Blocks.GRASS_BLOCK);
        String[] near = {"croatia", "germany", "france", "japan", "italy"};
        for (int i = 0; i < near.length; i++) {
            furnish(near[i] + "_flag", -6 + i * 3, 0, 0, net.minecraft.core.Direction.NORTH);
        }
        BlockPos pole = lab.offset(-6, 0, 0);
        face(0.5, 1, 6.5, 180, -18);
        pause(2500);
        screenshot("flags-calm");
        face(-5.5, 0, 3.5, 150, -35);
        pause(500);
        screenshot("flag-close");
        face(0.5, 1, 6.5, 180, -18);
        console("weather thunder");
        pause(7000);
        screenshot("flags-storm-1");
        pause(300);
        screenshot("flags-storm-2");
        console("weather clear");
        face(-5.5, 0, 2.5, 180);
        for (int size = 0; size < 3; size++) {
            clickBlock(pole);
        }
        check(betterminecraft.flag.Flag.height(at(pole)) == 18, "a click makes the pole higher");
        java.util.List<betterminecraft.flag.Flag> all = betterminecraft.flag.Flag.all();
        for (int i = 0; i < all.size(); i++) {
            String id = all.get(i).country.id();
            furnish(id, -28 + i % 20 * 3, 0, -4 - i / 20 * 2, net.minecraft.core.Direction.NORTH);
        }
        face(0.5, 6, 12.5, 180, 12);
        pause(6000);
        screenshot("flags-all");
    }

    void designs() throws Exception {
        for (betterminecraft.blueprint.Designs design : betterminecraft.blueprint.Designs.values()) {
            betterminecraft.blueprint.Blueprint plan = design.build();
            int distance = Math.max(plan.width, plan.height) * 3 / 4 + 4;
            onServer(() -> {
                net.minecraft.server.level.ServerLevel level = (net.minecraft.server.level.ServerLevel) Compat.level(player());
                for (int x = -40; x <= 40; x++) {
                    for (int z = -60; z <= 50; z++) {
                        set(lab.offset(x, -1, z), Blocks.GRASS_BLOCK.defaultBlockState());
                        for (int y = 0; y < 48; y++) {
                            if (!level.getBlockState(lab.offset(x, y, z)).isAir()) {
                                set(lab.offset(x, y, z), Blocks.AIR.defaultBlockState());
                            }
                        }
                    }
                }
                for (int round = 0; round < 2; round++) {
                    for (int i = 0; i < plan.size(); i++) {
                        net.minecraft.world.level.block.state.BlockState state = betterminecraft.blueprint.Materials.clean(plan.get(i));
                        int layer = plan.width * plan.length;
                        BlockPos pos = lab.offset(i % plan.width - plan.width / 2, i / layer - 1, i % layer / plan.width - plan.length / 2);
                        if (state != null && !state.isAir()) {
                            level.setBlock(pos, Block.updateFromNeighbourShapes(state, level, pos), 2 | 16);
                        }
                    }
                }
                Compat.abilities(player()).mayfly = true;
                Compat.abilities(player()).flying = true;
                player().onUpdateAbilities();
                return null;
            });
            int[][] views = {{0, distance + plan.length / 2, 180, 5}, {distance, distance, 135, 20}, {-distance, -distance, 315, 20}};
            for (int i = 0; i < views.length; i++) {
                int[] view = views[i];
                onServer(() -> {
                    player().teleportTo((net.minecraft.server.level.ServerLevel) Compat.level(player()), lab.getX() + 0.5 + view[0], lab.getY() + (i0(view) ? plan.height / 4.0 : plan.height / 1.6), lab.getZ() + 0.5 + view[1],
                        java.util.Collections.emptySet(), view[2], view[3], true);
                    return null;
                });
                pause(1500);
                screenshot("design-" + design.id + "-" + i);
            }
            onServer(() -> { // inside, just behind the door
                player().teleportTo((net.minecraft.server.level.ServerLevel) Compat.level(player()), lab.getX() + 0.5, lab.getY() + 0.1, lab.getZ() + 0.5,
                    java.util.Collections.emptySet(), 200, 5, true);
                return null;
            });
            pause(1200);
            screenshot("design-" + design.id + "-inside");
        }
    }

    static boolean i0(int[] view) {
        return view[0] == 0;
    }

    void die() throws Exception {
        onServer(() -> {
            Compat.abilities(player()).invulnerable = false;
            player().hurtServer((net.minecraft.server.level.ServerLevel) Compat.level(player()), Compat.level(player()).damageSources().genericKill(), Float.MAX_VALUE);
            return null;
        });
        waitFor("the death", 10, () -> client.gui.screen() instanceof net.minecraft.client.gui.screens.DeathScreen);
        pause(500);
        // The new life can begin right next to the old one, and would pick everything up again
        onServer(() -> {
            Compat.level(player()).getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, player().getBoundingBox().inflate(30))
                .forEach(net.minecraft.world.entity.item.ItemEntity::setNeverPickUp);
            return null;
        });
        onClient(() -> {
            client.player.respawn();
            client.gui.setScreen(null);
            return null;
        });
        waitFor("a new life", 20, () -> client.player.isAlive() && onServer(() -> player().isAlive()));
        pause(1500);
    }

    void thirdPerson(boolean on) throws Exception {
        onClient(() -> {
            client.options.setCameraType(on ? net.minecraft.client.CameraType.THIRD_PERSON_FRONT : net.minecraft.client.CameraType.FIRST_PERSON);
            return null;
        });
    }

    net.minecraft.server.level.ServerLevel nether() {
        for (net.minecraft.server.level.ServerLevel level : client.getSingleplayerServer().getAllLevels()) {
            if (Compat.dimension(level).equals("minecraft:the_nether")) {
                return level;
            }
        }
        throw new AssertionError("no Nether");
    }

    void place(net.minecraft.server.level.ServerLevel level, BlockPos pos, Machine machine) {
        ItemStack stack = PowerItems.create(machine, 0);
        Block block = ((net.minecraft.world.item.BlockItem) stack.getItem()).getBlock();
        level.setBlock(pos, block.defaultBlockState(), 2 | 16);
        block.setPlacedBy(level, pos, block.defaultBlockState(), player(), stack);
    }

    net.minecraft.world.Container chest(BlockPos pos) {
        return net.minecraft.world.level.block.entity.HopperBlockEntity.getContainerAt(Compat.level(player()), pos);
    }

    net.minecraft.world.entity.monster.Creeper creeper(int x, int z, boolean named) throws Exception {
        return onServer(() -> {
            net.minecraft.world.entity.monster.Creeper creeper = new net.minecraft.world.entity.monster.Creeper(
                net.minecraft.world.entity.EntityTypes.CREEPER,
                Compat.level(player()));
            creeper.setNoAi(true);
            creeper.setPos(lab.getX() + x + 0.5, lab.getY(), lab.getZ() + z + 0.5);
            if (named) {
                creeper.setCustomName(Compat.text("Target"));
            }
            Compat.level(player()).addFreshEntity(creeper);
            return creeper;
        });
    }

    void face(double x, double y, double z, float yaw) throws Exception {
        face(x, y, z, yaw, 10);
    }

    void face(double x, double y, double z, float yaw, float pitch) throws Exception {
        onServer(() -> {
            net.minecraft.server.level.ServerLevel level = (net.minecraft.server.level.ServerLevel) Compat.level(player());
            player().teleportTo(level, lab.getX() + x, lab.getY() + y, lab.getZ() + z, java.util.Collections.emptySet(), yaw, pitch, true);
            return null;
        });
    }

    BlockPos lab;

    betterminecraft.power.PowerGrid grid() {
        return BetterMinecraftMod.power(client.getSingleplayerServer());
    }

    Device device(BlockPos pos) {
        return grid().at(Compat.level(player()), pos);
    }

    BlockPos place(Machine machine, int x, int y, int z, long energy) throws Exception {
        return onServer(() -> {
            BlockPos pos = lab.offset(x, y, z);
            ItemStack stack = PowerItems.create(machine, energy);
            Block block = ((net.minecraft.world.item.BlockItem) stack.getItem()).getBlock();
            set(pos, block.defaultBlockState());
            block.setPlacedBy(Compat.level(player()), pos, block.defaultBlockState(), player(), stack);
            return pos;
        });
    }

    boolean property(BlockPos pos, net.minecraft.world.level.block.state.properties.BooleanProperty property) throws Exception {
        return onServer(() -> Compat.level(player()).getBlockState(pos).getValue(property));
    }

    /** The window of a generator that sells together with a solar panel. */
    private void coal(BlockPos pos) throws Exception {
        java.util.List<BlockPos> built = new java.util.ArrayList<>(java.util.List.of(pos));
        for (Machine machine : new Machine[] {Machine.SELLER, Machine.SOLAR, Machine.SOLAR}) {
            built.add(place(machine, pos.getX() - lab.getX(), 0, pos.getZ() - lab.getZ() + built.size(), 0));
        }
        onServer(() -> {
            Compat.inventory(player()).clearContent();
            return null;
        });
        for (int i = 0; i < 5; i++) {
            put(9 + i, new ItemStack(Items.COAL, 64));
        }
        put(14, new ItemStack(Items.CHARCOAL, 20));
        put(15, new ItemStack(Items.COBBLESTONE, 7));
        openMachine(pos);
        click(45, 0, "PICKUP");
        waitFor("all the coal in the generator", 5, () -> count(Items.COAL) == 0 && count(Items.CHARCOAL) == 0);
        check(count(Items.COBBLESTONE) == 7, "the stone stays");
        pause(2300);
        screenshot("window-generator");
        long all = onServer(() -> device(pos).allFuel());
        check(all > 49_200 && all <= 49_500, "5 stacks of coal and 20 charcoal: " + all);
        onServer(() -> {
            betterminecraft.power.Device.Network network = device(pos).network;
            check(network.produced == 35 && network.soldBy(Machine.SOLAR) == 20 && network.soldBy(Machine.GENERATOR) == 15,
                "every kind has its share: " + network.produced + ", " + network.soldBy(Machine.SOLAR) + ", " + network.soldBy(Machine.GENERATOR));
            return null;
        });
        click(10, 0, "PICKUP"); // the first slot holds the charcoal
        waitFor("a stack of coal in the inventory", 5, () -> count(Items.COAL) == 64);
        close();
        openMachine(built.get(2));
        pause(1300);
        screenshot("window-solar-and-coal");
        close();
        onServer(() -> {
            for (BlockPos block : built) {
                betterminecraft.power.PowerBlock.brokenBy(player(), block);
                set(block, Blocks.AIR.defaultBlockState());
            }
            return null;
        });
        waitFor("the coal on the ground", 5, () -> onServer(() -> Compat.level(player()).getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
            new net.minecraft.world.phys.AABB(pos).inflate(8), item -> item.getItem().is(Items.COAL)).stream().mapToInt(item -> item.getItem().getCount()).sum()
                + count(Compat.inventory(player()), Items.COAL)) >= 5 * 64 - 2);
    }

    void openMachine(BlockPos pos) throws Exception {
        onServer(() -> {
            betterminecraft.shop.Screens.openMachine(player(), client.getSingleplayerServer(), grid(), device(pos));
            return null;
        });
        waitFor("a machine window", 10, () -> client.player.containerMenu.containerId != 0);
        pause(200);
    }

    /** Energy in the battery that lies on the platform, which is then taken away. */
    long dropped() throws Exception {
        return onServer(() -> {
            long energy = -1;
            for (net.minecraft.world.entity.item.ItemEntity entity : Compat.level(player()).getEntitiesOfClass(
                    net.minecraft.world.entity.item.ItemEntity.class, new net.minecraft.world.phys.AABB(
                        lab.getX() - 20, lab.getY() - 5, lab.getZ() - 20, lab.getX() + 20, lab.getY() + 5, lab.getZ() + 20))) {
                energy = Math.max(energy, PowerItems.energy(entity.getItem()));
                entity.setItem(ItemStack.EMPTY);
            }
            return energy;
        });
    }

    void clickBlock(BlockPos pos) throws Exception {
        onClient(() -> {
            net.minecraft.world.phys.BlockHitResult hit = new net.minecraft.world.phys.BlockHitResult(
                new net.minecraft.world.phys.Vec3(pos.getX() + 0.5, pos.getY() + 1, pos.getZ() + 0.5), net.minecraft.core.Direction.UP, pos, false);
            client.gameMode.useItemOn(client.player, net.minecraft.world.InteractionHand.MAIN_HAND, hit);
            return null;
        });
        pause(300);
    }

    /** Puts one of each machine in front of the player, for a picture. */
    void look() throws Exception {
        int i = 0;
        for (Machine machine : Machine.values()) {
            BlockPos pos = place(machine, 1 + i % 9, 7 - i / 9 * 2, -5, 0);
            if (machine == Machine.RELAY) { // or it would share the energy of the relays placed later
                onServer(() -> {
                    grid().toggle(device(pos));
                    return null;
                });
            }
            i++;
        }
        onServer(() -> {
            Compat.level(player()).getBlockState(lab);
            net.minecraft.server.level.ServerLevel level = (net.minecraft.server.level.ServerLevel) Compat.level(player());
            player().teleportTo(level, lab.getX() + 5.5, lab.getY(), lab.getZ() + 2.8, java.util.Collections.emptySet(), 180, -12, true);
            return null;
        });
        pause(2500);
        screenshot("world");
        onServer(() -> {
            Compat.teleport(player(), (net.minecraft.server.level.ServerLevel) Compat.level(player()), lab.getX() + 0.5, lab.getY(), lab.getZ() + 0.5);
            return null;
        });
        pause(500);
    }

    ItemStack held() {
        return player().getMainHandItem();
    }

    String title() throws Exception {
        return onClient(() -> {
            Screen screen = client.gui.screen();
            return screen == null ? "" : screen.getTitle().getString();
        });
    }

    void earn(long cents) throws Exception {
        onServer(() -> {
            java.lang.reflect.Method add = Economy.class.getDeclaredMethod("add", java.util.UUID.class, long.class, int.class, String.class, String.class);
            add.setAccessible(true);
            add.invoke(BetterMinecraftMod.economy(client.getSingleplayerServer()), player().getUUID(), cents, 0, "Test", "paper");
            return null;
        });
    }

    ItemStack anvil(ItemStack left, ItemStack right) {
        AnvilMenu menu = new AnvilMenu(99, Compat.inventory(player()));
        menu.getSlot(0).set(left);
        menu.getSlot(1).set(right);
        return menu.getSlot(2).getItem().copy();
    }

    ItemStack crafted(ItemStack left, ItemStack right) {
        AbstractContainerMenu menu = player().inventoryMenu;
        menu.getSlot(1).set(left);
        menu.getSlot(2).set(right);
        ItemStack result = menu.getSlot(0).getItem().copy();
        menu.getSlot(1).set(ItemStack.EMPTY);
        menu.getSlot(2).set(ItemStack.EMPTY);
        return result;
    }

    void set(BlockPos pos, BlockState state) {
        Compat.level(player()).setBlock(pos, state, 2 | 16);
    }

    BlockPos position() {
        return player().blockPosition();
    }

    boolean isAir(BlockPos pos) {
        return Compat.level(player()).getBlockState(pos).isAir();
    }

    /** Digs into the middle of a 7x7 plate above the player and returns how many blocks are gone. */
    int dig(Block block, boolean sneaking) throws Exception {
        return onServer(() -> {
            BlockPos center = position().above(6);
            java.util.List<BlockPos> plate = new java.util.ArrayList<>();
            for (int x = -3; x <= 3; x++) {
                for (int z = -3; z <= 3; z++) {
                    plate.add(center.offset(x, 0, z));
                }
            }
            plate.forEach(p -> set(p, block.defaultBlockState()));
            player().setShiftKeyDown(sneaking);
            player().gameMode.destroyBlock(center);
            player().setShiftKeyDown(false);
            int gone = 0;
            for (BlockPos p : plate) {
                gone += isAir(p) ? 1 : 0;
                set(p, Blocks.AIR.defaultBlockState());
            }
            return gone;
        });
    }

    String cutTrees() {
        BlockState log = Blocks.OAK_LOG.defaultBlockState();
        BlockState leaf = Blocks.OAK_LEAVES.defaultBlockState();
        BlockPos root = position().above(50); // clear of real trees
        for (int x = -8; x <= 20; x++) {
            for (int z = -8; z <= 8; z++) {
                for (int y = 0; y <= 8; y++) {
                    set(root.offset(x, y, z), Blocks.AIR.defaultBlockState());
                }
            }
        }
        java.util.List<BlockPos> tree = new java.util.ArrayList<>();
        for (int x = -2; x <= 2; x++) {
            for (int z = -2; z <= 2; z++) {
                for (int y = 3; y <= 5; y++) {
                    tree.add(root.offset(x, y, z));
                }
            }
        }
        tree.forEach(p -> set(p, leaf));
        for (int y = 0; y < 5; y++) {
            tree.add(root.above(y));
            set(root.above(y), log);
        }
        BlockPos placed = root.offset(3, 4, 0);
        set(placed, leaf.setValue(LeavesBlock.PERSISTENT, true));
        java.util.List<BlockPos> house = new java.util.ArrayList<>();
        for (int y = 0; y < 5; y++) {
            house.add(root.offset(12, y, 0));
            set(root.offset(12, y, 0), log);
        }
        player().gameMode.destroyBlock(root);
        player().gameMode.destroyBlock(house.get(0));
        String result = "tree " + tree.stream().filter(p -> !isAir(p)).count() + " placed leaves " + (isAir(placed) ? 0 : 1)
            + " house " + house.stream().filter(p -> !isAir(p)).count();
        set(placed, Blocks.AIR.defaultBlockState());
        house.forEach(p -> set(p, Blocks.AIR.defaultBlockState()));
        return result;
    }

    /** Saved in the screenshots folder, to look at the textures. */
    /** Without the lines of the chat. */
    boolean tidy;

    void screenshot(String name) throws Exception {
        if (tidy) {
            onClient(() -> {
                client.gui.hud.getChat().clearMessages(false);
                return null;
            });
            pause(120);
        }
        onClient(() -> {
            java.io.File folder = new java.io.File(".");
            Screenshot.grab(client, false);
            return null;
        });
        pause(500);
    }

    // --- player actions

    void open(String command) throws Exception {
        command(command);
        waitFor("/" + command + " to open a window", 10, () -> client.player.containerMenu.containerId != 0);
        pause(150);
    }

    void close() throws Exception {
        onClient(() -> {
            client.player.closeContainer();
            return null;
        });
        pause(250);
        settle();
    }

    void command(String command) throws Exception {
        onClient(() -> {
            client.player.connection.sendCommand(command);
            return null;
        });
        pause(250);
        settle();
    }

    void click(int slot, int button, String type) throws Exception {
        onClient(() -> {
            client.gameMode.handleContainerInput(client.player.containerMenu.containerId, slot, button, ContainerInput.valueOf(type), client.player);
            return null;
        });
        pause(150);
        settle();
    }

    boolean press(String label) {
        Screen screen = client.gui.screen();
        if (screen == null) {
            return false;
        }
        for (GuiEventListener child : screen.children()) {
            if (child instanceof Button) {
                Button button = (Button) child;
                String text = button.getMessage().getString();
                if (text.equals(label) && button.active) {
                    button.onPress(new KeyEvent(257, 0, 0, false));
                    return true;
                }
            }
        }
        return false;
    }

    // --- looking at and preparing the world

    ServerPlayer player() {
        return client.getSingleplayerServer().getPlayerList().getPlayers().get(0);
    }

    long balance() throws Exception {
        return onServer(() -> BetterMinecraftMod.economy(client.getSingleplayerServer()).balance(player().getUUID()));
    }

    void put(int slot, ItemStack stack) throws Exception {
        onServer(() -> {
            Compat.inventory(player()).setItem(slot, stack);
            return null;
        });
        pause(150);
    }

    void clear() throws Exception {
        for (int slot = 0; slot < 36; slot++) {
            int index = slot;
            onServer(() -> {
                Compat.inventory(player()).setItem(index, ItemStack.EMPTY);
                return null;
            });
        }
        pause(200);
    }

    static ItemStack named(ItemStack stack) {
        return Compat.icon(stack, Compat.text("Keep me"), java.util.Collections.emptyList());
    }

    /** Counts on both sides, because a client that shows something else is a bug too. A null item counts everything. */
    int count(Item item) throws Exception {
        int server;
        int shown;
        int tries = 0;
        do { // a slow computer may need a moment, but a difference that stays is a bug
            pause(tries == 0 ? 0 : 250);
            server = onServer(() -> count(Compat.inventory(player()), item));
            shown = onClient(() -> count(Compat.inventory(client.player), item));
        } while (server != shown && ++tries < 20);
        if (tries > 0) {
            System.out.println("PLAYTEST client and server agreed after " + tries + " tries");
        }
        check(server == shown, "client shows " + shown + " x " + item + ", server has " + server);
        return server;
    }

    static int count(Inventory inventory, Item item) {
        int count = 0;
        for (int i = 0; i < 36; i++) {
            ItemStack stack = inventory.getItem(i);
            if (item == null || stack.getItem() == item) {
                count += stack.getCount();
            }
        }
        return count;
    }

    // --- threads

    <T> T onClient(Callable<T> action) throws Exception {
        return on(client, action);
    }

    <T> T onServer(Callable<T> action) throws Exception {
        return on(client.getSingleplayerServer(), action);
    }

    static <T> T on(Executor side, Callable<T> action) throws Exception {
        CompletableFuture<T> result = new CompletableFuture<>();
        side.execute(() -> {
            try {
                result.complete(action.call());
            } catch (Throwable e) {
                result.completeExceptionally(e);
            }
        });
        return result.get(150, java.util.concurrent.TimeUnit.SECONDS);
    }

    interface Condition {
        boolean met() throws Exception;
    }

    static void waitFor(String what, int seconds, Condition condition) throws Exception {
        long end = System.nanoTime() + seconds * 1_000_000_000L;
        while (!condition.met()) {
            check(System.nanoTime() < end, "timed out waiting for " + what);
            pause(50);
        }
    }

    /** Waits until the server has worked on what was sent and the answer has arrived. A busy computer needs longer than usual. */
    void settle() throws Exception {
        MinecraftServer server = client.getSingleplayerServer();
        int start = server.getTickCount();
        for (int i = 0; i < 200 && server.getTickCount() < start + 3; i++) {
            pause(25);
        }
        onClient(() -> null);
        pause(50);
    }

    static void pause(long millis) throws InterruptedException {
        Thread.sleep(millis);
    }

    static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }
}
