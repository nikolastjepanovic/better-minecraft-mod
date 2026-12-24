package betterminecraft;

import betterminecraft.economy.Economy;
import betterminecraft.economy.PriceTable;
import betterminecraft.economy.ToolPrices;
import betterminecraft.jobs.Contract;
import betterminecraft.jobs.Job;
import betterminecraft.jobs.JobBoard;
import betterminecraft.jobs.JobCheats;
import betterminecraft.jobs.JobTable;
import betterminecraft.jobs.JobTracker;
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
public final class PlayTest implements ClientModInitializer {
    private static final int INVENTORY = 54;
    private static final int HOTBAR = INVENTORY + 27;
    private static final int CONFIRM = 49;
    private static final String[] CLICK_TYPES = {"PICKUP", "QUICK_MOVE", "SWAP", "CLONE", "THROW", "QUICK_CRAFT", "PICKUP_ALL"};

    private Minecraft client;

    @Override
    public void onInitializeClient() {
        Thread thread = new Thread(() -> {
            try {
                client = Minecraft.getInstance();
                createWorld();
                // Everything, or one part of it, so that several games can share the work: trade, power, newest or jobs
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
    private static void finish(String result) {
        System.out.println("PLAYTEST " + result);
        try {
            Files.write(Paths.get("result.txt"), result.getBytes(StandardCharsets.UTF_8));
        } catch (IOException e) {
            e.printStackTrace(System.out);
        }
    }

    // --- scenario

    /** A model that does not load, or a click that fails, only leaves a line in the log. */
    private static void checkLog() throws IOException {
        for (String line : Files.readAllLines(Paths.get("logs/latest.log"), StandardCharsets.UTF_8)) {
            check(!line.contains("Error executing task") && !line.contains("Failed to handle packet"), line);
            check(!line.contains("bmm:") || !line.matches(".*(missing|Missing|Exception|Unable|Failed|Couldn't).*"), line);
        }
    }

    private void createWorld() throws Exception {
        pause(1000);
        waitFor("the game to load", 240, () -> onClient(() -> {
            return client.gui.screen() != null && client.gui.overlay() == null;
        }));
        waitFor("a new world", 240, () -> {
            if (client.player != null && client.getSingleplayerServer() != null) {
                return true;
            }
            onClient(() -> press("Singleplayer") || press("Create New World"));
            pause(1000);
            return false;
        });
        pause(3000);
    }

    private void buyAndSell() throws Exception {
        long price = PriceTable.get("minecraft:iron_ingot").buyCents;
        check(balance() == Economy.STARTING_BALANCE, "players start with $100");
        open("shop");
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

    private void stealFromShop() throws Exception {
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

    private void sellWindow() throws Exception {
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

    private void sellHand() throws Exception {
        clear();
        for (int i = 0; i < 9; i++) {
            put(i, new ItemStack(Items.GOLD_INGOT, 2)); // whichever slot is selected
        }
        long before = balance();
        command("sell hand");
        check(count(Items.GOLD_INGOT) == 16 && balance() > before, "/sell hand sells the held stack");
        command("balance");
    }

    private void saveFile() throws Exception {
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

    private void loans() throws Exception {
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
        check(debt() == 0 && onServer(() -> economy().limit(player().getUUID())) == 11_000_00, "an installment paid on time raises the limit");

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
    private void borrowADayAgo(boolean spendEverything) throws Exception {
        onServer(() -> {
            java.util.UUID id = player().getUUID();
            economy().borrow(id, Economy.FIRST_LIMIT, 5, 1, Compat.now(client.getSingleplayerServer()) - Economy.DAY);
            return spendEverything && economy().pay(id, economy().balance(id));
        });
    }

    private boolean isTimerShown() throws Exception {
        return onServer(() -> BetterMinecraftMod.LOAN_TIMER.isShown(player().getUUID()));
    }

    private Economy economy() throws java.io.IOException {
        return BetterMinecraftMod.economy(client.getSingleplayerServer());
    }

    private long debt() throws Exception {
        return onServer(() -> economy().debt(player().getUUID()));
    }

    private void superTools() throws Exception {
        clear();
        earn(2_000_000_00L);
        long before = balance();
        open("shop");
        click(3, 0, "PICKUP");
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

    private void electricity() throws Exception {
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
        click(5, 0, "PICKUP");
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
    private void defenses() throws Exception {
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
        check(onServer(() -> PowerItems.energy(held())) == 20_000, "a battery charges a raygun");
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
    private void expansion() throws Exception {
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
    private void farAway() throws Exception {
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

    private void suit(BlockPos battery) throws Exception {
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
    private void repulsor() throws Exception {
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

    private JobBoard board() {
        return BetterMinecraftMod.jobs(client.getSingleplayerServer());
    }

    private void take(String id, int amount) throws Exception {
        onServer(() -> JobCheats.take(player(), board(), economy(), id, amount, client.getSingleplayerServer()));
    }

    private int jobsNow() throws Exception {
        return onServer(() -> board().contracts(player().getUUID()).size());
    }

    private long progress() throws Exception {
        pause(1200);
        return onServer(() -> board().contracts(player().getUUID()).get(0).progress());
    }

    private int finished() throws Exception {
        return onServer(() -> economy().jobsFinished(player().getUUID()));
    }

    /** Waits until the only job is over. */
    private void waitUntilDone(String what) throws Exception {
        int before = finished();
        waitFor(what, 10, () -> jobsNow() == 0);
        check(finished() >= before, what);
    }

    private <T extends Entity> T spawn(String id) {
        @SuppressWarnings("unchecked")
        T entity = (T) net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getValue(net.minecraft.resources.Identifier.withDefaultNamespace(id))
            .create((ServerLevel) Compat.level(player()), net.minecraft.world.entity.EntitySpawnReason.COMMAND);
        entity.setPos(player().getX() + 2, player().getY(), player().getZ());
        Compat.level(player()).addFreshEntity(entity);
        return entity;
    }

    private void kill(String id) throws Exception {
        onServer(() -> {
            LivingEntity victim = spawn(id);
            return victim.hurtServer((ServerLevel) Compat.level(player()), player().damageSources().playerAttack(player()), 1000);
        });
    }

    /** Places the held item on the block below, like a player. */
    private void placeOn(BlockPos ground, ItemStack stack) throws Exception {
        onServer(() -> {
            player().setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, stack);
            return stack.useOn(new net.minecraft.world.item.context.UseOnContext(player(), net.minecraft.world.InteractionHand.MAIN_HAND,
                new net.minecraft.world.phys.BlockHitResult(Compat.center(ground).add(0, 0.5, 0), net.minecraft.core.Direction.UP, ground, false)));
        });
    }

    private void breakAt(BlockPos pos) throws Exception {
        onServer(() -> player().gameMode.destroyBlock(pos));
    }

    private void jobs() throws Exception {
        java.util.List<String> impossible = onServer(() -> JobTable.all().stream().filter(job -> !isPossible(job))
            .map(job -> job.id).collect(java.util.stream.Collectors.toList()));
        check(impossible.isEmpty(), "these jobs need something that does not exist: " + impossible);
        clear();
        earn(10_000_00);

        // The window
        open("jobs");
        screenshot("jobs");
        for (int slot = 0; slot < 9; slot++) {
            click(slot, 0, "PICKUP");
            pause(200);
            screenshot("jobs-type-" + slot);
        }
        long before = balance();
        for (String type : CLICK_TYPES) {
            if (!type.equals("PICKUP")) {
                click(20, 0, type);
            }
        }
        check(jobsNow() == 0 && balance() == before && count(null) == 0, "only a plain click takes a job");
        click(0, 0, "PICKUP");
        click(20, 0, "PICKUP");
        check(jobsNow() == 1 && balance() < before, "a click takes the job and the fee");
        click(20, 0, "PICKUP");
        check(jobsNow() == 1, "and only once");
        waitFor("the bar", 5, () -> onServer(() -> BetterMinecraftMod.JOB_TRACKER.isShown(player().getUUID())));
        screenshot("job-taken");
        click(38, 1, "PICKUP");
        waitFor("the bar to hide", 5, () -> !onServer(() -> BetterMinecraftMod.JOB_TRACKER.isShown(player().getUUID())));
        click(38, 1, "QUICK_MOVE");
        check(jobsNow() == 0 && onServer(() -> economy().success(player().getUUID())) == 0, "giving up fails the job");
        close();

        // Hunting
        before = balance();
        take("kill:zombie:15", 3);
        kill("zombie");
        kill("cow");
        kill("zombie");
        check(progress() == 2, "two zombies");
        screenshot("job-bar");
        kill("zombie");
        waitUntilDone("the hunt");
        check(finished() == 1 && balance() == before + 50_00 && onServer(() -> economy().wages(player().getUUID())) == 50_00,
            "half of the pay at once and the fee back");
        take("kill:monster/sword:20", 1);
        kill("zombie");
        check(progress() == 0, "not with the bare hand");
        put(0, new ItemStack(Items.IRON_SWORD));
        select(0);
        pause(300);
        kill("zombie");
        waitUntilDone("the sword");
        check(finished() == 2, "a sword counts");
        take("kill:monster:20:unhurt", 5);
        onServer(() -> player().hurtServer((ServerLevel) Compat.level(player()), player().damageSources().generic(), 1));
        waitUntilDone("the wound");
        check(finished() == 2, "a broken rule fails the job");

        // Mining: what was placed does not count
        BlockPos ground = onServer(() -> {
            BlockPos corner = position().offset(3, 30, 3);
            for (int x = 0; x < 12; x++) {
                for (int y = 0; y < 5; y++) {
                    set(corner.offset(x, y, 0), y == 0 ? Blocks.DIRT.defaultBlockState() : Blocks.AIR.defaultBlockState());
                }
            }
            return corner;
        });
        take("mine:clay:48", 3);
        for (int i = 0; i < 3; i++) {
            placeOn(ground, new ItemStack(Items.CLAY));
            breakAt(ground.above());
        }
        check(progress() == 0, "placing and breaking the same block is no mining");
        for (int i = 0; i < 3; i++) {
            onServer(() -> {
                set(ground.above(), Blocks.CLAY.defaultBlockState());
                return null;
            });
            breakAt(ground.above());
        }
        waitUntilDone("the clay");
        check(finished() == 3, "natural blocks count");

        // Planting: digging up again does not count
        take("plant:oak_sapling=oak_sapling:24", 3);
        for (int i = 0; i < 4; i++) {
            placeOn(ground, new ItemStack(Items.OAK_SAPLING));
            breakAt(ground.above());
        }
        check(progress() == 0, "planting one tree again and again is no wood");
        for (int i = 0; i < 3; i++) {
            placeOn(ground.offset(i, 0, 0), new ItemStack(Items.OAK_SAPLING));
        }
        waitUntilDone("the trees");
        check(finished() == 4, "three trees are planted");
        take("build:torch:96", 2);
        placeOn(ground.offset(6, 0, 0), new ItemStack(Items.TORCH));
        breakAt(ground.offset(6, 1, 0));
        placeOn(ground.offset(6, 0, 0), new ItemStack(Items.TORCH));
        check(progress() == 1, "one torch stands");
        placeOn(ground.offset(7, 0, 0), new ItemStack(Items.TORCH));
        waitUntilDone("the torches");
        check(finished() == 5, "two torches stand");

        // Goods
        clear();
        take("supply:bread:" + breadLimit(), 20);
        before = balance();
        open("shop bread");
        click(0, 0, "PICKUP");
        check(balance() == before && count(Items.BREAD) == 0, "the shop does not sell what the job asks for");
        close();
        put(5, new ItemStack(Items.BREAD, 15));
        put(6, named(new ItemStack(Items.BREAD, 30)));
        open("jobs");
        click(38, 0, "PICKUP");
        check(jobsNow() == 1 && count(Items.BREAD) == 45, "15 are not enough, and the named ones stay");
        put(7, new ItemStack(Items.BREAD, 10));
        pause(1000);
        screenshot("job-goods");
        click(38, 0, "PICKUP");
        check(jobsNow() == 0 && finished() == 6 && count(Items.BREAD) == 35, "20 of the 25 are taken");
        close();
        clear();

        // Animals and chests
        take("breed:cow:6", 1);
        onServer(() -> {
            Animal mother = spawn("cow");
            Animal father = spawn("cow");
            mother.setInLove(player());
            father.setInLove(player());
            mother.spawnChildFromBreeding((ServerLevel) Compat.level(player()), father);
            return null;
        });
        waitUntilDone("the calf");
        check(finished() == 7, "a calf is born");
        take("tame:wolf:2", 1);
        onServer(() -> {
            net.minecraft.world.entity.TamableAnimal wolf = spawn("wolf");
            wolf.tame(player());
            return null;
        });
        waitUntilDone("the wolf");
        check(finished() == 8, "the wolf is tame");
        take("loot:simple_dungeon:2", 1);
        onServer(() -> {
            BlockPos at = ground.offset(9, 1, 0);
            set(at, Blocks.CHEST.defaultBlockState());
            net.minecraft.world.level.block.entity.ChestBlockEntity chest = (net.minecraft.world.level.block.entity.ChestBlockEntity) Compat.level(player()).getBlockEntity(at);
            chest.setLootTable(net.minecraft.world.level.storage.loot.BuiltInLootTables.SIMPLE_DUNGEON);
            chest.unpackLootTable(player());
            return null;
        });
        waitUntilDone("the chest");
        check(finished() == 9, "the chest is found");

        // Statistics
        take("stat:jump:600", 50);
        onServer(() -> {
            player().awardStat(net.minecraft.stats.Stats.JUMP, 50);
            return null;
        });
        waitUntilDone("the jumps");
        take("distance:walk_one_cm:1500", 100);
        onServer(() -> {
            player().awardStat(net.minecraft.stats.Stats.WALK_ONE_CM, 10_000);
            return null;
        });
        waitUntilDone("the walk");
        check(finished() == 11, "statistics count");

        // A parcel, and a village
        take("deliver:Letter:800", 800);
        pause(1200);
        screenshot("parcel");
        check(onServer(() -> JobTracker.carriesParcel(player())), "the teleporter refuses parcels");
        onServer(() -> {
            Contract parcel = board().contracts(player().getUUID()).get(0);
            check(Math.abs(Math.hypot(parcel.destinationX() - player().getX(), parcel.destinationZ() - player().getZ()) - 800) < 3, "800 blocks away");
            player().getAbilities().invulnerable = true; // it is a long way down
            Compat.teleport(player(), (ServerLevel) Compat.level(player()), parcel.destinationX(), 200, parcel.destinationZ());
            return null;
        });
        waitUntilDone("the parcel");
        check(finished() == 12, "the parcel is delivered");
        take("structure:village.*:1", 1);
        BlockPos village = onServer(() -> ((ServerLevel) Compat.level(player())).findNearestMapStructure(
            net.minecraft.tags.StructureTags.VILLAGE, position().offset(1500, 0, 1500), 100, false));
        check(village != null, "there is a village somewhere");
        onServer(() -> {
            ServerLevel level = (ServerLevel) Compat.level(player());
            level.getChunk(village.getX() >> 4, village.getZ() >> 4);
            int y = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.WORLD_SURFACE, village.getX(), village.getZ());
            Compat.teleport(player(), level, village.getX() + 0.5, y, village.getZ() + 0.5);
            return null;
        });
        for (int i = 0; i < 40 && jobsNow() > 0; i++) { // the first corner of a village can be empty
            int step = i;
            onServer(() -> {
                ServerLevel level = (ServerLevel) Compat.level(player());
                int x = village.getX() + step % 5 * 8;
                int z = village.getZ() + step / 5 % 5 * 8;
                Compat.teleport(player(), level, x, level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.WORLD_SURFACE, x, z), z);
                return null;
            });
            pause(2100);
        }
        check(jobsNow() == 0 && finished() == 13, "the village is found");
        String biome = onServer(() -> Compat.biome(player()).replace("minecraft:", ""));
        System.out.println("PLAYTEST the village is in " + biome);
        take("biome:" + biome + ":1", 1);
        check(progress() == 0, "a place next door does not count");
        onServer(() -> {
            JobTracker.giveUp(player(), board().contracts(player().getUUID()).get(0), economy(), board());
            return null;
        });
        open("jobs");
        screenshot("jobs-wages");
        close();
        clear();
        onServer(() -> client.getSingleplayerServer().saveEverything(true, true, true));
        check(Files.exists(Compat.worldFolder(client.getSingleplayerServer()).resolve("better-minecraft-mod/jobs.properties")), "the jobs are saved");
    }

    private static int breadLimit() {
        return JobTable.all().stream().filter(job -> job.goal == Job.Goal.SUPPLY && job.target.equals("bread")).findFirst().get().amount;
    }

    /** Whether the game has everything a job is about, also the biomes, structures and treasure of this world. */
    private boolean isPossible(Job job) {
        if (!java.util.Arrays.stream(job.targets()).allMatch(target -> SelfTest.exists(job, target))) {
            return false;
        }
        net.minecraft.core.HolderLookup.Provider world = Compat.level(player()).registryAccess();
        if (job.goal == Job.Goal.BIOME) {
            return world.lookupOrThrow(net.minecraft.core.registries.Registries.BIOME).listElementIds()
                .anyMatch(key -> key.identifier().getPath().equals(job.target));
        } else if (job.goal == Job.Goal.STRUCTURE) {
            return world.lookupOrThrow(net.minecraft.core.registries.Registries.STRUCTURE).listElementIds()
                .anyMatch(key -> key.identifier().getPath().matches(job.target));
        } else if (job.goal == Job.Goal.LOOT) {
            return client.getSingleplayerServer().reloadableRegistries().lookup().lookupOrThrow(net.minecraft.core.registries.Registries.LOOT_TABLE).listElementIds()
                .map(key -> key.identifier().getPath()).anyMatch(name -> name.startsWith("chests/") && name.substring(7).matches(job.target));
        }
        return true;
    }

    private void potions() throws Exception {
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
        click(4, 0, "PICKUP");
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

    private void drone() throws Exception {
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
        click(5, 0, "PICKUP");
        waitFor("the electricity page", 5, () -> title().equals("Electricity"));
        click(47, 0, "PICKUP");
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
        check(!isDrone() && onServer(() -> player().position().distanceTo(left)) < 0.6, "the player is back in their body");
        check(onServer(() -> !Compat.abilities(player()).mayfly && player().entityTags().isEmpty()) && bodies() == 0, "and there is only one of them");
        clear();
    }

    private void select(int slot) throws Exception {
        onClient(() -> {
            Compat.inventory(client.player).setSelectedSlot(slot);
            return null;
        });
        pause(200);
    }

    private ItemStack droneItem() {
        return Compat.inventory(player()).getItem(0);
    }

    private boolean isDrone() throws Exception {
        return onServer(() -> betterminecraft.power.Drone.isFlying(player())) && onClient(() -> betterminecraft.power.Drone.isFlying(client.player));
    }

    private net.minecraft.world.entity.decoration.Mannequin body() {
        return Compat.level(player()).getEntitiesOfClass(net.minecraft.world.entity.decoration.Mannequin.class, player().getBoundingBox().inflate(100)).get(0);
    }

    private int bodies() throws Exception {
        return onServer(() -> Compat.level(player()).getEntitiesOfClass(net.minecraft.world.entity.decoration.Mannequin.class,
            player().getBoundingBox().inflate(100)).size());
    }

    /** Presses a key as long as this. */
    private void hold(net.minecraft.client.KeyMapping key, int millis) throws Exception {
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

    private void press(net.minecraft.client.KeyMapping key) throws Exception {
        onClient(() -> {
            net.minecraft.client.KeyMapping.click(key.getDefaultKey());
            return null;
        });
        settle();
    }

    /** Looks north, and this many degrees down. */
    private void aim(float down) throws Exception {
        onClient(() -> {
            client.player.setYRot(180);
            client.player.setXRot(down);
            return null;
        });
        pause(100);
    }

    /** What the right mouse button does. */
    private void use() throws Exception {
        onClient(() -> {
            java.lang.reflect.Method method = Minecraft.class.getDeclaredMethod("startUseItem");
            method.setAccessible(true);
            client.hitResult = client.player.raycastHitResult(1, client.player);
            method.invoke(client);
            return null;
        });
        settle();
    }

    private ItemStack worn() {
        return Compat.inventory(player()).getItem(38);
    }

    private void thirdPerson(boolean on) throws Exception {
        onClient(() -> {
            client.options.setCameraType(on ? net.minecraft.client.CameraType.THIRD_PERSON_FRONT : net.minecraft.client.CameraType.FIRST_PERSON);
            return null;
        });
    }

    private net.minecraft.server.level.ServerLevel nether() {
        for (net.minecraft.server.level.ServerLevel level : client.getSingleplayerServer().getAllLevels()) {
            if (Compat.dimension(level).equals("minecraft:the_nether")) {
                return level;
            }
        }
        throw new AssertionError("no Nether");
    }

    private void place(net.minecraft.server.level.ServerLevel level, BlockPos pos, Machine machine) {
        ItemStack stack = PowerItems.create(machine, 0);
        Block block = ((net.minecraft.world.item.BlockItem) stack.getItem()).getBlock();
        level.setBlock(pos, block.defaultBlockState(), 2 | 16);
        block.setPlacedBy(level, pos, block.defaultBlockState(), player(), stack);
    }

    private net.minecraft.world.Container chest(BlockPos pos) {
        return net.minecraft.world.level.block.entity.HopperBlockEntity.getContainerAt(Compat.level(player()), pos);
    }

    private net.minecraft.world.entity.monster.Creeper creeper(int x, int z, boolean named) throws Exception {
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

    private void face(double x, double y, double z, float yaw) throws Exception {
        onServer(() -> {
            net.minecraft.server.level.ServerLevel level = (net.minecraft.server.level.ServerLevel) Compat.level(player());
            player().teleportTo(level, lab.getX() + x, lab.getY() + y, lab.getZ() + z, java.util.Collections.emptySet(), yaw, 10, true);
            return null;
        });
    }

    private BlockPos lab;

    private betterminecraft.power.PowerGrid grid() {
        return BetterMinecraftMod.power(client.getSingleplayerServer());
    }

    private Device device(BlockPos pos) {
        return grid().at(Compat.level(player()), pos);
    }

    private BlockPos place(Machine machine, int x, int y, int z, long energy) throws Exception {
        return onServer(() -> {
            BlockPos pos = lab.offset(x, y, z);
            ItemStack stack = PowerItems.create(machine, energy);
            Block block = ((net.minecraft.world.item.BlockItem) stack.getItem()).getBlock();
            set(pos, block.defaultBlockState());
            block.setPlacedBy(Compat.level(player()), pos, block.defaultBlockState(), player(), stack);
            return pos;
        });
    }

    private boolean property(BlockPos pos, net.minecraft.world.level.block.state.properties.BooleanProperty property) throws Exception {
        return onServer(() -> Compat.level(player()).getBlockState(pos).getValue(property));
    }

    private void openMachine(BlockPos pos) throws Exception {
        onServer(() -> {
            betterminecraft.shop.Screens.openMachine(player(), client.getSingleplayerServer(), grid(), device(pos));
            return null;
        });
        waitFor("a machine window", 10, () -> client.player.containerMenu.containerId != 0);
        pause(200);
    }

    /** Energy in the battery that lies on the platform, which is then taken away. */
    private long dropped() throws Exception {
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

    private void clickBlock(BlockPos pos) throws Exception {
        onClient(() -> {
            net.minecraft.world.phys.BlockHitResult hit = new net.minecraft.world.phys.BlockHitResult(
                new net.minecraft.world.phys.Vec3(pos.getX() + 0.5, pos.getY() + 1, pos.getZ() + 0.5), net.minecraft.core.Direction.UP, pos, false);
            client.gameMode.useItemOn(client.player, net.minecraft.world.InteractionHand.MAIN_HAND, hit);
            return null;
        });
        pause(300);
    }

    /** Puts one of each machine in front of the player, for a picture. */
    private void look() throws Exception {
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

    private ItemStack held() {
        return player().getMainHandItem();
    }

    private String title() throws Exception {
        return onClient(() -> {
            Screen screen = client.gui.screen();
            return screen == null ? "" : screen.getTitle().getString();
        });
    }

    private void earn(long cents) throws Exception {
        onServer(() -> {
            java.lang.reflect.Method add = Economy.class.getDeclaredMethod("add", java.util.UUID.class, long.class);
            add.setAccessible(true);
            add.invoke(BetterMinecraftMod.economy(client.getSingleplayerServer()), player().getUUID(), cents);
            return null;
        });
    }

    private ItemStack anvil(ItemStack left, ItemStack right) {
        AnvilMenu menu = new AnvilMenu(99, Compat.inventory(player()));
        menu.getSlot(0).set(left);
        menu.getSlot(1).set(right);
        return menu.getSlot(2).getItem().copy();
    }

    private ItemStack crafted(ItemStack left, ItemStack right) {
        AbstractContainerMenu menu = player().inventoryMenu;
        menu.getSlot(1).set(left);
        menu.getSlot(2).set(right);
        ItemStack result = menu.getSlot(0).getItem().copy();
        menu.getSlot(1).set(ItemStack.EMPTY);
        menu.getSlot(2).set(ItemStack.EMPTY);
        return result;
    }

    private void set(BlockPos pos, BlockState state) {
        Compat.level(player()).setBlock(pos, state, 2 | 16);
    }

    private BlockPos position() {
        return player().blockPosition();
    }

    private boolean isAir(BlockPos pos) {
        return Compat.level(player()).getBlockState(pos).isAir();
    }

    /** Digs into the middle of a 7x7 plate above the player and returns how many blocks are gone. */
    private int dig(Block block, boolean sneaking) throws Exception {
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

    private String cutTrees() {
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
    private void screenshot(String name) throws Exception {
        onClient(() -> {
            java.io.File folder = new java.io.File(".");
            Screenshot.grab(client, false);
            return null;
        });
        pause(500);
    }

    // --- player actions

    private void open(String command) throws Exception {
        command(command);
        waitFor("/" + command + " to open a window", 10, () -> client.player.containerMenu.containerId != 0);
        pause(150);
    }

    private void close() throws Exception {
        onClient(() -> {
            client.player.closeContainer();
            return null;
        });
        pause(250);
        settle();
    }

    private void command(String command) throws Exception {
        onClient(() -> {
            client.player.connection.sendCommand(command);
            return null;
        });
        pause(250);
        settle();
    }

    private void click(int slot, int button, String type) throws Exception {
        onClient(() -> {
            client.gameMode.handleContainerInput(client.player.containerMenu.containerId, slot, button, ContainerInput.valueOf(type), client.player);
            return null;
        });
        pause(150);
        settle();
    }

    private boolean press(String label) {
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

    private ServerPlayer player() {
        return client.getSingleplayerServer().getPlayerList().getPlayers().get(0);
    }

    private long balance() throws Exception {
        return onServer(() -> BetterMinecraftMod.economy(client.getSingleplayerServer()).balance(player().getUUID()));
    }

    private void put(int slot, ItemStack stack) throws Exception {
        onServer(() -> {
            Compat.inventory(player()).setItem(slot, stack);
            return null;
        });
        pause(150);
    }

    private void clear() throws Exception {
        for (int slot = 0; slot < 36; slot++) {
            int index = slot;
            onServer(() -> {
                Compat.inventory(player()).setItem(index, ItemStack.EMPTY);
                return null;
            });
        }
        pause(200);
    }

    private static ItemStack named(ItemStack stack) {
        return Compat.icon(stack, Compat.text("Keep me"), java.util.Collections.emptyList());
    }

    /** Counts on both sides, because a client that shows something else is a bug too. A null item counts everything. */
    private int count(Item item) throws Exception {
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

    private static int count(Inventory inventory, Item item) {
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

    private <T> T onClient(Callable<T> action) throws Exception {
        return on(client, action);
    }

    private <T> T onServer(Callable<T> action) throws Exception {
        return on(client.getSingleplayerServer(), action);
    }

    private static <T> T on(Executor side, Callable<T> action) throws Exception {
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

    private interface Condition {
        boolean met() throws Exception;
    }

    private static void waitFor(String what, int seconds, Condition condition) throws Exception {
        long end = System.nanoTime() + seconds * 1_000_000_000L;
        while (!condition.met()) {
            check(System.nanoTime() < end, "timed out waiting for " + what);
            pause(50);
        }
    }

    /** Waits until the server has worked on what was sent and the answer has arrived. A busy computer needs longer than usual. */
    private void settle() throws Exception {
        MinecraftServer server = client.getSingleplayerServer();
        int start = server.getTickCount();
        for (int i = 0; i < 200 && server.getTickCount() < start + 3; i++) {
            pause(25);
        }
        onClient(() -> null);
        pause(50);
    }

    private static void pause(long millis) throws InterruptedException {
        Thread.sleep(millis);
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }
}
