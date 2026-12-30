package betterminecraft;

import betterminecraft.power.Device;
import betterminecraft.power.EnergyWeapon;
import betterminecraft.power.Machine;
import betterminecraft.power.PowerCheats;
import betterminecraft.power.PowerGrid;
import betterminecraft.power.PowerItems;
import betterminecraft.power.Smelting;
import betterminecraft.power.SuitPiece;
import betterminecraft.shop.Goods;
import betterminecraft.vehicle.ElectricVehicle;
import betterminecraft.vehicle.Vehicles;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.Callable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;

/** Networks, machines and chunks. */
final class MachinePlay extends MorePlay {
    private final List<String> problems = new ArrayList<>();

    private interface Step {
        void run() throws Exception;
    }

    @Override
    void play(String part) throws Exception {
        boolean everything = part.equals("all");
        if (everything || part.equals("network")) {
            begin();
            step("conduits", this::conduits);
            step("shine", this::shine);
            step("agreement", this::agreement);
            step("wireless", this::wireless);
            step("exporter", this::exporter);
            step("chunks", this::chunks);
            step("edge", this::edge);
            step("borderTurret", this::borderTurret);
            step("netherWater", this::netherWater);
            step("awayReactor", this::awayReactor);
            step("speed", this::speed);
            step("rejoin", this::rejoinWithMachines);
            end();
        }
        if (everything || part.equals("machines")) {
            begin();
            step("generator", this::generator);
            step("sun", this::sun);
            step("wind", this::wind);
            step("water", this::water);
            step("bioreactor", this::bioreactor);
            step("lava", this::lava);
            step("lightning", this::lightning);
            step("reactor", this::reactor);
            step("batteries", this::batteries);
            step("station", this::station);
            step("furnace", this::furnace);
            step("miner", this::miner);
            step("farm", this::farm);
            step("magnet", this::magnet);
            step("deathDrops", this::deathDrops);
            step("repair", this::repair);
            step("guards", this::guards);
            step("elevator", this::elevator);
            step("riding", this::riding);
            step("lights", this::lights);
            step("machineWindows", this::machineWindows);
            step("blueprints", this::blueprints);
            end();
        }
    }

    // --- helpers

    private void begin() throws Exception {
        problems.clear();
        safe(true);
        console("gamerule spawn_mobs false");
        console("gamerule advance_time false");
        console("gamerule advance_weather false");
        console("time set noon");
        console("weather clear");
        onServer(() -> {
            BlockPos here = position();
            lab = new BlockPos((here.getX() >> 4 << 4) + 8, 200, (here.getZ() >> 4 << 4) + 8);
            return null;
        });
        fresh();
        pause(1500);
    }

    private void end() {
        for (String problem : problems) {
            System.out.println("PLAYTEST PROBLEM " + problem);
        }
        check(problems.isEmpty(), problems.size() + " problems: " + String.join(" | ", problems));
    }

    private void step(String name, Step step) throws Exception {
        String only = System.getenv().getOrDefault("PLAYTEST_STEP", "");
        if (!only.isEmpty() && !Arrays.asList(only.split(",")).contains(name)) {
            return;
        }
        long start = System.nanoTime();
        try {
            fresh();
            step.run();
        } catch (Throwable e) {
            e.printStackTrace(System.out);
            problems.add(name + " stopped: " + e + " at " + Arrays.stream(e.getStackTrace()).filter(line -> line.getClassName().contains("MachinePlay")).findFirst().orElse(null));
        }
        System.out.println("PLAYTEST step " + name + ": " + (System.nanoTime() - start) / 1_000_000 + " ms, " + problems.size() + " problems so far");
    }

    private void expect(boolean condition, String message) {
        if (!condition) {
            problems.add(message);
        }
    }

    private void same(Object expected, Object actual, String message) {
        expect(java.util.Objects.equals(expected, actual), message + ": expected " + expected + ", but was " + actual);
    }

    /** Also from within the server, which would wait for itself otherwise. */
    @Override
    <T> T onServer(Callable<T> action) throws Exception {
        return server().isSameThread() ? action.call() : super.onServer(action);
    }

    private ServerLevel level() {
        return (ServerLevel) Compat.level(player());
    }

    private MinecraftServer server() {
        return client.getSingleplayerServer();
    }

    /** Runs in a tick in which the machines work, so that {@link #seconds} can let them work more often. */
    private <T> T now(Callable<T> work) throws Exception {
        return atTick(0, work);
    }

    private <T> T atTick(int tick, Callable<T> work) throws Exception {
        while (true) {
            Object[] result = onServer(() -> server().getTickCount() % 20 == tick ? new Object[] {work.call()} : null);
            if (result != null) {
                @SuppressWarnings("unchecked")
                T value = (T) result[0];
                return value;
            }
        }
    }

    private void doNow(Step step) throws Exception {
        now(() -> {
            step.run();
            return null;
        });
    }

    private void seconds(int count) throws Exception {
        for (int i = 0; i < count; i++) {
            PowerCheats.second(server());
        }
    }

    /** An empty place in the air, with a small floor for the player beside it. */
    private void fresh() throws Exception {
        onServer(() -> {
            player().closeContainer();
            for (ServerLevel level : server().getAllLevels()) {
                for (Device device : new ArrayList<>(PowerCheats.all(grid(), level))) {
                    PowerCheats.remove(grid(), level, device.pos);
                    level.setBlock(device.pos, Blocks.AIR.defaultBlockState(), 2 | 16);
                }
            }
            for (int x = -20; x <= 20; x++) {
                for (int z = -20; z <= 20; z++) {
                    for (int y = -8; y <= 14; y++) {
                        set(lab.offset(x, y, z), Blocks.AIR.defaultBlockState());
                    }
                }
            }
            for (int x = -1; x <= 1; x++) {
                for (int z = 18; z <= 20; z++) {
                    set(lab.offset(x, -1, z), Blocks.GLASS.defaultBlockState());
                }
            }
            for (Entity entity : level().getEntitiesOfClass(Entity.class, new AABB(lab).inflate(60))) {
                if (entity != player()) {
                    entity.discard();
                }
            }
            Compat.inventory(player()).clearContent();
            Compat.teleport(player(), level(), lab.getX() + 0.5, lab.getY(), lab.getZ() + 19.5);
            return null;
        });
        pause(400);
    }

    /** Like {@link #place}, but in the middle of a tick. */
    private Device make(Machine machine, int x, int y, int z, long energy) throws Exception {
        return device(place(machine, x, y, z, energy));
    }

    private Container box(int x, int y, int z) {
        BlockPos pos = lab.offset(x, y, z);
        set(pos, Blocks.CHEST.defaultBlockState());
        return chest(pos);
    }

    private static int in(Container container, Item item) {
        int count = 0;
        for (int i = 0; i < container.getContainerSize(); i++) {
            count += container.getItem(i).getItem() == item ? container.getItem(i).getCount() : 0;
        }
        return count;
    }

    private static void full(Container container) {
        for (int i = 0; i < container.getContainerSize(); i++) {
            container.setItem(i, new ItemStack(Items.DIRT, 64));
        }
    }

    private boolean lit(Device device) {
        return level().getBlockState(device.pos).getValue(BlockStateProperties.LIT);
    }

    private boolean isMachine(BlockState state) {
        return Arrays.stream(Machine.values()).anyMatch(machine -> PowerCheats.block(machine) == state.getBlock());
    }

    /** The blocks around the lab and what the grid knows must be the same. */
    private void agree(String when) {
        Set<BlockPos> known = new HashSet<>();
        for (Device device : PowerCheats.all(grid(), level())) {
            known.add(device.pos);
            BlockState state = level().getBlockState(device.pos);
            expect(state.getBlock() == PowerCheats.block(device.machine), when + ": " + device.machine.id + " is known, but the block is " + state);
            if (device.machine.isThin() && state.getBlock() == PowerCheats.block(device.machine)) {
                for (Direction side : Direction.values()) {
                    boolean arm = state.getValue(net.minecraft.world.level.block.PipeBlock.PROPERTY_BY_DIRECTION.get(side));
                    expect(arm == (device(device.pos.relative(side)) != null), when + ": the arm " + side + " of " + device.machine.id + " is " + arm);
                }
            }
        }
        for (BlockPos pos : BlockPos.betweenClosed(lab.offset(-20, -8, -20), lab.offset(20, 14, 20))) {
            expect(!isMachine(level().getBlockState(pos)) || known.contains(pos), when + ": nobody knows the block " + level().getBlockState(pos));
        }
    }

    private long energy(Device... devices) {
        return Arrays.stream(devices).mapToLong(device -> device.energy).sum();
    }

    // --- networks

    private void conduits() throws Exception {
        doNow(() -> {
            Device middle = make(Machine.CONDUIT, 0, 0, 0, 0);
            for (Direction side : Direction.values()) {
                make(Machine.LAMP, side.getStepX(), side.getStepY(), side.getStepZ(), 0);
            }
            make(Machine.LAMP, 1, 1, 0, 0);
            agree("six sides");
            set(middle.pos.above(), Blocks.STONE.defaultBlockState());
            seconds(1);
            agree("one replaced by stone");
        });
        fresh();
        doNow(() -> {
            Random random = new Random(3);
            for (int i = 0; i < 400; i++) {
                make(random.nextInt(5) == 0 ? Machine.FENCE : Machine.CONDUIT, random.nextInt(9), random.nextInt(9), random.nextInt(9), 0);
            }
            agree("a heap of conduits");
            for (int turn = 0; turn < 6; turn++) {
                List<Device> all = new ArrayList<>(PowerCheats.all(grid(), level()));
                for (int i = 0; i < 40; i++) {
                    BlockPos pos = all.get(random.nextInt(all.size())).pos;
                    switch (turn % 3) {
                        case 0 -> set(pos, Blocks.AIR.defaultBlockState());
                        case 1 -> player().gameMode.destroyBlock(pos);
                        default -> set(pos, Blocks.OAK_PLANKS.defaultBlockState());
                    }
                }
                seconds(1);
                agree("after breaking some, turn " + turn);
            }
            Compat.explode(level(), Compat.center(lab.offset(4, 4, 4)), 4);
            seconds(1);
            agree("after an explosion");
        });
        fresh();
        // A piston cannot move a conduit
        onServer(() -> {
            make(Machine.CONDUIT, 0, 0, 0, 0);
            make(Machine.LAMP, 1, 0, 0, 0);
            level().setBlock(lab.west(), Blocks.PISTON.defaultBlockState().setValue(BlockStateProperties.FACING, Direction.EAST), 3);
            level().setBlock(lab.west(2), Blocks.REDSTONE_BLOCK.defaultBlockState(), 3);
            return null;
        });
        pause(700);
        doNow(() -> agree("beside a piston"));
    }

    private void shine() throws Exception {
        doNow(() -> {
            Device battery = make(Machine.SMALL_BATTERY, 0, 0, 0, 1000);
            Device cable = make(Machine.CONDUIT, 1, 0, 0, 0);
            Device cut = make(Machine.CONDUIT, 2, 0, 0, 0);
            Device lamp = make(Machine.LAMP, 3, 0, 0, 0);
            Device apart = make(Machine.CONDUIT, 3, 1, 1, 0);
            seconds(1);
            expect(lit(cable) && lit(lamp) && !lit(apart), "conduits shine while a lamp uses something, but not the diagonal one");
            set(cut.pos, Blocks.AIR.defaultBlockState());
            seconds(1);
            expect(!lit(lamp), "a cut conduit switches the lamp off");
            seconds(3);
            expect(!lit(cable), "nothing flows any more");
            make(Machine.CONDUIT, 2, 0, 0, 0);
            seconds(1);
            expect(lit(lamp) && lit(cable), "joined again");
            same(998L, battery.energy, "two seconds of light");
            // Full battery and a power plant: nothing flows
            PowerCheats.remove(grid(), level(), lamp.pos);
            set(lamp.pos, Blocks.AIR.defaultBlockState());
            battery.energy = battery.machine.capacity;
            Device generator = make(Machine.GENERATOR, 0, 1, 0, 0);
            generator.fuel = 500;
            seconds(5);
            expect(!lit(cable) && generator.fuel == 500 && !lit(generator), "nothing is burned and nothing shines while the battery is full");
        });
    }

    private void agreement() throws Exception {
        doNow(() -> {
            Device battery = make(Machine.SMALL_BATTERY, 0, 0, 0, 10_000);
            seconds(1);
            dropped();
            // Gone, and in the same moment something else is placed there
            set(battery.pos, Blocks.AIR.defaultBlockState());
            make(Machine.LAMP, 0, 0, 0, 0);
            seconds(1);
            same(5000L, dropped(), "a battery that was destroyed a moment before drops half of its energy");
            agree("a lamp in the place of a battery");
            // A command puts another machine there
            Device lamp = device(lab);
            set(lamp.pos, PowerCheats.block(Machine.SMALL_BATTERY).defaultBlockState());
            seconds(1);
            expect(device(lab) == null, "a lamp that is a battery now is forgotten");
            grid();
            betterminecraft.power.PowerBlock block = (betterminecraft.power.PowerBlock) PowerCheats.block(Machine.SMALL_BATTERY);
            block.defaultBlockState().useWithoutItem(level(), player(), new net.minecraft.world.phys.BlockHitResult(Compat.center(lab), Direction.UP, lab, false));
            expect(device(lab) != null && device(lab).machine == Machine.SMALL_BATTERY, "a machine placed by a command works once its window was open");
            player().closeContainer();
            agree("after opening it");
        });
    }

    private void wireless() throws Exception {
        doNow(() -> {
            Device link = make(Machine.LINK, 0, 0, 0, 5000);
            Device lamp = make(Machine.LAMP, 5, 0, 0, 0);
            grid().link(link, lamp);
            seconds(2);
            expect(lit(lamp) && link.energy == 4998, "a link powers a lamp, and has " + link.energy);
            set(lamp.pos, Blocks.AIR.defaultBlockState());
            seconds(3);
            same(4998L, link.energy, "without its target a link gives nothing");
            Device shield = make(Machine.SHIELD, 5, 0, 0, 0);
            seconds(1);
            expect(shield.isActive() && link.energy == 4948, "a new machine at the same place is powered");
            ServerLevel nether = nether();
            nether.getChunk(link.pos);
            place(nether, link.pos, Machine.LINK);
            Device other = grid().at(nether, link.pos);
            other.energy = 5000;
            other.choice = link.choice;
            link.energy = 0;
            seconds(2);
            expect(!shield.isActive() && other.energy == 5000, "a link in the Nether powers nothing in the overworld");
        });
        fresh();
        doNow(() -> {
            // A hub does not need electricity itself, and gives none
            Device hub = make(Machine.HUB, 0, 0, 0, 0);
            Device lamp = make(Machine.LAMP, 5, 0, 0, 0);
            seconds(1);
            expect(!lit(lamp) && lit(hub), "a hub alone powers nothing");
            Device a = make(Machine.SMALL_BATTERY, 0, 1, 0, 6000);
            Device b = make(Machine.MEDIUM_BATTERY, 10, 0, 0, 0);
            Device second = make(Machine.HUB, 12, 0, 0, 0);
            make(Machine.CONDUIT, 11, 0, 0, 0);
            seconds(100);
            expect(lit(lamp) && energy(a, b) == 5900, "one network of two hubs that overlap: " + energy(a, b));
            expect(a.network == second.network && a.network.devices == 6, "every machine counts once: " + a.network.devices);
            // Relays
            Device relay = make(Machine.RELAY, 0, 0, 1, 0);
            nether().getChunk(lab);
            place(nether(), lab, Machine.RELAY);
            place(nether(), lab.above(), Machine.LAMP);
            Device far = grid().at(nether(), lab.above());
            seconds(2);
            expect(far.isActive(), "a relay powers a lamp in the Nether");
            grid().toggle(relay);
            seconds(2);
            expect(!far.isActive(), "a relay that is switched off does not");
            expect(energy(a, b) == 5900 - 2 * 2 - 2, "energy after the Nether: " + energy(a, b));
        });
    }

    private void exporter() throws Exception {
        long[] before = {0, 0};
        doNow(() -> {
            before[0] = BetterMinecraftMod.economy(server()).balance(player().getUUID());
            before[1] = BetterMinecraftMod.economy(server()).history().of(player().getUUID()).size();
            Device battery = make(Machine.MEDIUM_BATTERY, 0, 0, 0, 90_000);
            Device seller = make(Machine.SELLER, 1, 0, 0, 0);
            seconds(20);
            expect(battery.energy == 90_000 && seller.energy == 0, "the surplus does not empty batteries: " + battery.energy);
            grid().choose(seller, "all");
            long last = before[0];
            int paid = 0;
            for (int i = 0; i < 60; i++) {
                seconds(1);
                long now = BetterMinecraftMod.economy(server()).balance(player().getUUID());
                if (now != last) {
                    paid++;
                    last = now;
                }
            }
            same(6, paid, "it pays every ten seconds");
            same(30_000L, battery.energy, "1,000 E per second");
            long earned = last - before[0];
            System.out.println("PLAYTEST 60,000 E were sold for " + earned + " cents, " + seller.energy + " E wait");
            long history = BetterMinecraftMod.economy(server()).history().of(player().getUUID()).size();
            expect(history - before[1] <= 1, "sales are one line in the history, not " + (history - before[1]));
            // The rest waits in the exporter while it is carried
            grid().choose(seller, "all");
            seconds(5);
            long inside = seller.energy;
            expect(inside == 5000, "five seconds wait in the exporter: " + inside);
            player().getAbilities().instabuild = false;
            player().gameMode.destroyBlock(seller.pos);
            long item = dropped();
            same(inside, item, "the exporter keeps what it has not sold");
            Device again = make(Machine.SELLER, 1, 0, 0, item);
            same(inside, again.energy, "and still has it when it is placed again");
            // Empty network
            battery.energy = 0;
            seconds(12);
            same(0L, battery.energy, "nothing comes from an empty battery");
        });
        // A debt does not stop the exporter
        command("loan borrow 100");
        doNow(() -> {
            Device battery = make(Machine.MEDIUM_BATTERY, 5, 0, 0, 90_000);
            Device seller = make(Machine.SELLER, 6, 0, 0, 0);
            grid().choose(seller, "all");
            long debt = BetterMinecraftMod.economy(server()).debt(player().getUUID());
            long money = BetterMinecraftMod.economy(server()).balance(player().getUUID());
            seconds(40);
            System.out.println("PLAYTEST debt " + debt + " -> " + BetterMinecraftMod.economy(server()).debt(player().getUUID()) + ", balance +"
                + (BetterMinecraftMod.economy(server()).balance(player().getUUID()) - money) + ", battery " + battery.energy);
            expect(battery.energy == 50_000, "it sells with a debt");
        });
        command("loan repay all");
    }

    private int forcedChunks() {
        return level().getForceLoadedChunks().size();
    }

    private void chunks() throws Exception {
        doNow(() -> {
            seconds(1);
            int before = forcedChunks();
            // Two chunks beside each other, joined by a hub at the corner of a third one
            Device battery = make(Machine.SMALL_BATTERY, -9, 0, -9, 10_000);
            Device hub = make(Machine.HUB, -8, 0, -9, 0);
            Device lamp = make(Machine.LAMP, 7, 0, -8, 0);
            seconds(2);
            same(before + 3, forcedChunks(), "three chunks stay loaded");
            expect(lamp.isActive(), "across the corner of chunks");
            player().gameMode.destroyBlock(hub.pos);
            seconds(2);
            same(before + 1, forcedChunks(), "without the hub only the battery does");
            Device link = make(Machine.LINK, -7, 5, -7, 100);
            grid().link(link, lamp);
            seconds(2);
            same(before + 2, forcedChunks(), "battery, link in its own chunk, and its lamp in the same one");
            for (Device device : new Device[] {battery, link, lamp}) {
                player().gameMode.destroyBlock(device.pos);
            }
            seconds(2);
            same(before, forcedChunks(), "all chunks are released");
            same(0, PowerCheats.forced(grid()), "and nothing is remembered");
            make(Machine.SMALL_BATTERY, 0, 0, 0, 0);
            seconds(1);
            set(lab, Blocks.AIR.defaultBlockState());
            seconds(3);
            same(before, forcedChunks(), "also after an explosion");
        });
        // Every chunk goes back, even if the player leaves in the same moment
        int before = onServer(this::forcedChunks);
        BlockPos pos = place(Machine.SMALL_BATTERY, 0, 0, 0, 4321);
        pause(1500);
        same(before + 1, onServer(this::forcedChunks), "a battery keeps its chunk");
        console("forceload remove all");
        doNow(() -> {
            seconds(3);
            System.out.println("PLAYTEST after /forceload remove all: " + forcedChunks() + " chunks");
            expect(device(pos).network != null, "the machines go on near the player");
        });
        rejoin();
        pause(1500);
        same(before + 1, onServer(this::forcedChunks), "the chunk is kept again after the next start");
        same(4321L, device(pos).energy, "and the energy is still there");
        now(() -> {
            seconds(1);
            player().gameMode.destroyBlock(pos);
            server().halt(false); // before the next second
            return null;
        });
        waitFor("the world to close", 60, () -> client.level == null || client.getSingleplayerServer() == null);
        pause(1500);
        reopen();
        pause(1500);
        same(before, onServer(this::forcedChunks), "a chunk is released when the last machine is broken right before the world closes");
        same(null, onServer(() -> device(pos)), "the battery is gone");
        safe(true);
    }

    /** Opens the newest world from the menu. */
    private void reopen() throws Exception {
        waitFor("the menu", 60, () -> client.getSingleplayerServer() == null && client.level == null);
        java.io.File[] worlds = new java.io.File("saves").listFiles(java.io.File::isDirectory);
        String world = Arrays.stream(worlds).max(java.util.Comparator.comparingLong(file -> new java.io.File(file, "level.dat").lastModified())).get().getName();
        onClient(() -> {
            client.createWorldOpenFlows().openWorld(world, () -> { });
            return null;
        });
        waitFor("the world again", 120, () -> client.player != null && client.getSingleplayerServer() != null
            && !client.getSingleplayerServer().getPlayerList().getPlayers().isEmpty() && client.gui.screen() == null);
        pause(1500);
    }

    /** Machines without electricity in the last loaded chunk must not load the next one every second. */
    private void edge() throws Exception {
        BlockPos center = lab;
        BlockPos farm = lab.offset(7, 0, 0); // the last column of its chunk
        doNow(() -> {
            place(Machine.FARM, 7, 0, 0, 0);
            place(Machine.MAGNET, 7, 2, 0, 0);
            place(Machine.REPAIR, 7, 4, 0, 0);
            place(Machine.FURNACE, 7, 6, 0, 0);
        });
        int chunk = farm.getX() >> 4;
        int row = farm.getZ() >> 4;
        boolean seen = false;
        for (int away = 1; away <= 16; away++) {
            int step = away;
            onServer(() -> {
                Compat.teleport(player(), level(), center.getX() - 16 * step, 220, center.getZ());
                return null;
            });
            pause(1500);
            // Right before the machines work, and right after that
            String state = atTick(19, () -> !level().getChunkSource().hasChunk(chunk, row) ? "gone" : level().getChunkSource().hasChunk(chunk + 1, row) ? "" : "edge");
            if (state.equals("gone")) {
                break;
            }
            if (state.equals("edge")) {
                boolean loaded = atTick(0, () -> level().getChunkSource().hasChunk(chunk + 1, row));
                System.out.println("PLAYTEST at the edge of the loaded chunks, " + step + " away, the next chunk was " + (loaded ? "loaded" : "left alone"));
                seen = true;
                expect(!loaded, "machines at the edge load the next chunk every second");
            }
        }
        expect(seen, "the edge was not found");
        onServer(() -> {
            level().getChunk(farm);
            Compat.teleport(player(), level(), center.getX(), center.getY(), center.getZ() + 19.5);
            return null;
        });
        pause(2000);
    }

    private void go(double x, double y, double z) throws Exception {
        onServer(() -> {
            Compat.teleport(player(), level(), lab.getX() + x, lab.getY() + y, lab.getZ() + z);
            return null;
        });
    }

    /** The chunk of a turret stays loaded without a player, but monsters in the next one do not move, and cannot be hurt again and again. */
    private void borderTurret() throws Exception {
        onServer(() -> {
            make(Machine.LARGE_BATTERY, 7, -1, 0, 1_000_000);
            grid().toggle(make(Machine.TURRET, 7, 0, 0, 0));
            return null;
        });
        pause(1500);
        go(400, 20, 0);
        BlockPos next = lab.offset(12, 0, 0);
        waitFor("the next chunk to stand still", 60, () -> onServer(() -> !level().isPositionEntityTicking(next)));
        expect(onServer(() -> level().isPositionEntityTicking(lab) && level().hasChunkAt(next)), "the turret's own chunk goes on, and the next one is loaded");
        net.minecraft.world.entity.monster.Creeper outside = creeper(12, 0, false);
        onServer(() -> {
            outside.setNoGravity(true);
            outside.setPersistenceRequired();
            grid().toggle(device(lab.offset(7, 0, 0)));
            return null;
        });
        long before = onServer(() -> device(lab.offset(7, -1, 0)).energy);
        pause(10_000);
        long spent = before - onServer(() -> device(lab.offset(7, -1, 0)).energy);
        System.out.println("PLAYTEST a turret and a creeper behind the chunk border, nobody there: " + spent + " E in ten seconds, health " + outside.getHealth() + ", alive " + outside.isAlive());
        expect(!outside.isAlive() || spent < 100, "a turret shoots for " + spent + " E at a creeper that keeps " + outside.getHealth() + " health");
        // One in its own chunk
        net.minecraft.world.entity.monster.Creeper inside = creeper(2, 0, false);
        onServer(() -> {
            inside.setNoGravity(true);
            inside.setPersistenceRequired();
            return null;
        });
        waitFor("the turret without a player", 15, () -> onServer(() -> !inside.isAlive()));
        // Somebody comes, and the other one moves again
        go(0.5, 0, 19.5);
        waitFor("the turret across the border", 20, () -> onServer(() -> !outside.isAlive()));
    }

    private void netherWater() throws Exception {
        BlockPos at = new BlockPos(8, 100, 8);
        String here = at.getX() + " " + at.getY() + " " + at.getZ();
        onServer(() -> {
            for (BlockPos pos : BlockPos.betweenClosed(at.offset(-3, -1, -3), at.offset(5, 3, 3))) {
                nether().setBlock(pos, pos.getY() < at.getY() || pos.getZ() != at.getZ() || pos.getX() > at.getX() + 3 ? Blocks.STONE.defaultBlockState() : Blocks.AIR.defaultBlockState(), 2 | 16);
            }
            place(nether(), at, Machine.WATER);
            place(nether(), at.west(), Machine.SMALL_BATTERY);
            return null;
        });
        // A source two blocks away flows to it. Behind it is a wall, because water only runs toward a drop if there is one
        console("execute in minecraft:the_nether positioned " + here + " run setblock ~3 ~ ~ minecraft:water");
        waitFor("water in the Nether to flow", 40, () -> onServer(() -> !nether().getFluidState(at.east()).isEmpty()));
        pause(1500);
        doNow(() -> {
            seconds(1);
            Device turbine = grid().at(nether(), at);
            net.minecraft.world.level.material.FluidState beside = nether().getFluidState(at.east());
            System.out.println("PLAYTEST a water turbine in the Nether makes " + turbine.made + " E beside " + beside + ", battery " + grid().at(nether(), at.west()).energy);
            expect(nether().getFluidState(at.east(3)).isSource(), "water that was placed by a command stays in the Nether");
            expect(!beside.isEmpty() && !beside.isSource() && turbine.made == 4 && grid().at(nether(), at.west()).energy >= 8, "a turbine works in the Nether");
        });
        console("execute in minecraft:the_nether positioned " + here + " run setblock ~3 ~ ~ minecraft:air");
        pause(8000);
        doNow(() -> {
            seconds(1);
            same(0L, grid().at(nether(), at).made, "and stops when the water has run off");
        });
    }

    /** At the border of a chunk, with its water in the next one. */
    private Device border(int z, boolean wet) throws Exception {
        for (int x = 6; x <= 8; x++) {
            for (int dz = -1; dz <= 1; dz++) {
                for (int y = -2; y <= 1; y++) {
                    set(lab.offset(x, y, z + dz), Blocks.STONE.defaultBlockState());
                }
            }
        }
        Device reactor = make(Machine.REACTOR, 7, 0, z, 0);
        make(Machine.VAULT, 7, 1, z, 0);
        reactor.fuel = 3_600_000;
        if (wet) {
            set(lab.offset(8, 0, z), Blocks.WATER.defaultBlockState());
            set(lab.offset(7, 0, z - 1), Blocks.WATER.defaultBlockState());
            set(lab.offset(7, 0, z + 1), Blocks.WATER.defaultBlockState());
        }
        return reactor;
    }

    private void awayReactor() throws Exception {
        BlockPos wet = lab.offset(7, 0, 0);
        BlockPos dry = lab.offset(7, 0, 8); // the next chunk to the south, so that they do not share one
        doNow(() -> {
            border(0, true);
            border(8, false);
            seconds(10);
            expect(device(wet).heat == 0 && device(dry).heat == 20, "with and without water: " + device(wet).heat + ", " + device(dry).heat);
        });
        // Nobody near: both chunks go on, so this one is in danger
        go(400, 20, 0);
        pause(3000);
        long[] fuel = new long[2];
        int[] heat = new int[1];
        doNow(() -> {
            expect(device(dry).heat > 20 && device(wet).heat == 0, "a reactor goes on without a player: " + device(dry).heat);
            // Now the chunks are unloaded
            console0("forceload remove all");
        });
        waitFor("the chunks to unload", 60, () -> onServer(() -> !level().hasChunkAt(wet) && !level().hasChunkAt(dry)));
        pause(1500);
        onServer(() -> {
            fuel[0] = device(wet).fuel + device(wet.above()).energy;
            fuel[1] = device(dry).fuel;
            heat[0] = device(dry).heat;
            return null;
        });
        pause(4000);
        onServer(() -> {
            expect(device(dry).heat == heat[0] && device(dry).fuel == fuel[1], "an unloaded reactor stands still at " + heat[0] + "%, now " + device(dry).heat);
            expect(!level().hasChunkAt(wet) && !level().hasChunkAt(dry), "and its chunk stays unloaded");
            same(3_600_000L, fuel[0], "fuel and stored energy of the one with water");
            return null;
        });
        go(0.5, 0, 19.5);
        waitFor("the chunks again", 30, () -> onServer(() -> level().hasChunkAt(wet) && level().hasChunkAt(dry) && device(dry).network != null && device(wet).network != null));
        pause(2500);
        doNow(() -> {
            expect(device(wet).heat == 0, "with water in the next chunk it does not heat up while loading: " + device(wet).heat);
            expect(device(dry).heat > heat[0] && device(dry).heat < heat[0] + 20, "the other one goes on from " + heat[0] + "%: " + device(dry).heat);
            same(3_600_000L, device(wet).fuel + device(wet.above()).energy, "nothing is lost on the way");
            same(3_600_000L, device(dry).fuel + device(dry.above()).energy, "nor in the other one");
            device(dry).heat = 60;
        });
        // The world is closed while they run
        rejoin();
        doNow(() -> {
            System.out.println("PLAYTEST after opening the world again: " + device(wet).heat + "% with water, " + device(dry).heat + "% without");
            expect(device(wet).heat == 0 && device(wet).isActive(), "the one with water runs again, at " + device(wet).heat + "%");
            expect(device(dry).isActive() && device(dry).heat > 0 && device(dry).heat < 60, "the other one runs again and starts cool: " + device(dry).heat);
            same(3_600_000L, device(wet).fuel + device(wet.above()).energy, "nothing is lost while the world is closed");
            same(3_600_000L, device(dry).fuel + device(dry.above()).energy, "nor in the other one");
            expect(level().getForceLoadedChunks().size() >= 2, "their chunks are kept again");
        });
        int before = warnings();
        doNow(() -> {
            device(dry).heat = 0;
            seconds(49);
            expect(device(dry) != null && device(dry).heat == 98, "nearly");
            seconds(1);
            expect(device(dry) == null, "without water it explodes after 50 seconds");
            seconds(1);
            agree("after the explosion");
        });
        same(5, warnings() - before, "with all warnings");
    }

    private void speed() throws Exception {
        for (int[] size : new int[][] {{100, 0, 0}, {1000, 0, 0}, {5000, 0, 0}, {5000, 500, 0}, {5000, 500, 100}}) {
            fresh();
            now(() -> {
                seconds(1);
                long start = System.nanoTime();
                BlockState cable = PowerCheats.block(Machine.CONDUIT).defaultBlockState();
                for (int i = 0; i < size[0]; i++) {
                    place(Machine.CONDUIT, i % 40 - 20, -8 + i / 1600 * 2, i / 40 % 40 - 20, 0);
                }
                for (int i = 0; i < size[1]; i++) {
                    Machine machine = i % 5 == 0 ? Machine.SMALL_BATTERY : i % 5 == 1 ? Machine.LINK : i % 5 == 2 ? Machine.FURNACE : Machine.LAMP;
                    place(machine, i % 40 - 20, -7, i / 40 - 20, machine == Machine.SMALL_BATTERY ? 8000 : 0);
                }
                for (int i = 0; i < size[2]; i++) {
                    place(Machine.HUB, i % 10 * 4 - 20, 12, i / 10 * 4 - 20, 0);
                }
                long built = System.nanoTime();
                PowerCheats.second(server()); // the first one also finds the chunks
                long first = System.nanoTime();
                seconds(20);
                long[] times = new long[60];
                for (int i = 0; i < times.length; i++) {
                    long from = System.nanoTime();
                    PowerCheats.second(server());
                    times[i] = System.nanoTime() - from;
                }
                Arrays.sort(times);
                long[] changed = new long[20];
                for (int i = 0; i < changed.length; i++) {
                    place(Machine.CONDUIT, 20, i / 2 - 8, i % 2, 0);
                    long from = System.nanoTime();
                    PowerCheats.second(server());
                    changed[i] = System.nanoTime() - from;
                }
                Arrays.sort(changed);
                long save = System.nanoTime();
                grid().save();
                long saved = System.nanoTime();
                java.nio.file.Path file = Compat.worldFolder(server()).resolve(BetterMinecraftMod.ID).resolve("electricity.tsv");
                new PowerGrid(file);
                long loaded = System.nanoTime();
                System.out.printf("PLAYTEST speed of %d conduits, %d machines, %d hubs: placed in %.0f ms, first second %.1f ms, then %.2f ms (worst %.2f), with a new conduit %.2f ms (worst %.2f), "
                    + "saved in %.1f ms, loaded in %.1f ms, %d KB%n", size[0], size[1], size[2], (built - start) / 1e6, (first - built) / 1e6, times[30] / 1e6, times[59] / 1e6,
                    changed[10] / 1e6, changed[19] / 1e6, (saved - save) / 1e6, (loaded - saved) / 1e6, Files.size(file) / 1024);
                expect(times[30] < 25_000_000, "a second takes " + times[30] / 1e6 + " ms");
                return null;
            });
        }
        // The game as a whole, with everything lit up
        pause(3000);
        System.out.println("PLAYTEST average tick with the largest network: " + onServer(() -> server().getAverageTickTimeNanos() / 1e6) + " ms");
        view("speed", 0, 20, 34, 0, -8, 0);
    }

    private void rejoinWithMachines() throws Exception {
        List<BlockPos> places = new ArrayList<>();
        doNow(() -> {
            places.add(place(Machine.LARGE_BATTERY, 0, 0, 0, 500_000));
            places.add(place(Machine.CONDUIT, 1, 0, 0, 0));
            places.add(place(Machine.FURNACE, 2, 0, 0, 0));
            places.add(place(Machine.LAMP, 1, 1, 0, 0));
            places.add(place(Machine.REACTOR, 0, 1, 0, 0));
            Device furnace = device(places.get(2));
            grid().insert(furnace, new ItemStack(Items.RAW_IRON, 64));
            grid().rename(furnace, "\u010cudo \u2603 'x' \"y\" \\n =");
            device(places.get(4)).fuel = 3_600_000;
            device(places.get(4)).enabled = false;
            seconds(5);
            device(places.get(4)).heat = 50;
        });
        rejoin();
        doNow(() -> {
            Device furnace = device(places.get(2));
            Device battery = device(places.get(0));
            int items = furnace.in.getOrDefault("raw_iron", 0) + furnace.out.getOrDefault("iron_ingot", 0);
            same(64, items, "no iron is lost while the world is closed");
            same("\u010cudo \u2603 'x' \"y\" \\n =", furnace.name, "the name");
            long spent = 500_000 - battery.energy;
            int smelted = furnace.out.getOrDefault("iron_ingot", 0);
            expect(spent >= smelted * 20L && spent < smelted * 21L + 60, smelted + " ingots and the lamp took " + spent + " E");
            expect(!device(places.get(4)).enabled && device(places.get(4)).fuel == 3_600_000, "the reactor is still off, with its rods");
            System.out.println("PLAYTEST heat of a reactor after starting again: " + device(places.get(4)).heat);
            agree("after starting the world again");
            Compat.inventory(player()).clearContent();
            for (BlockPos pos : places) {
                player().gameMode.destroyBlock(pos);
            }
            int rods = 0;
            for (ItemEntity entity : level().getEntitiesOfClass(ItemEntity.class, new AABB(lab).inflate(10))) {
                rods += entity.getItem().getItem() == PowerItems.uraniumRod() ? entity.getItem().getCount() : 0;
            }
            same(2, rods, "the reactor gives its rods back");
        });
    }

    // --- power plants

    private Set<String> fuels(Machine machine) {
        Set<String> fuels = new TreeSet<>();
        for (Item item : Compat.items()) {
            ItemStack stack = new ItemStack(item);
            int each = stack.isEmpty() ? 0 : PowerCheats.fuel(machine, stack);
            if (each > 0) {
                fuels.add(Compat.id(item) + "=" + each);
            }
        }
        return fuels;
    }

    private void generator() throws Exception {
        doNow(() -> {
            same(Set.of("minecraft:coal=150", "minecraft:charcoal=75", "minecraft:coal_block=1350"), new HashSet<>(fuels(Machine.GENERATOR)), "fuels of a generator");
            same(Set.of("bmm:uranium_rod=1800000"), new HashSet<>(fuels(Machine.REACTOR)), "fuels of a reactor");
            Device generator = make(Machine.GENERATOR, 0, 0, 0, 0);
            Device battery = make(Machine.SMALL_BATTERY, 1, 0, 0, 0);
            Container chest = box(0, 1, 0);
            chest.setItem(5, new ItemStack(Items.LAVA_BUCKET));
            chest.setItem(6, named(new ItemStack(Items.COAL, 5)));
            chest.setItem(7, new ItemStack(Items.OAK_LOG, 5));
            seconds(5);
            expect(battery.energy == 0 && in(chest, Items.COAL) == 5 && in(chest, Items.LAVA_BUCKET) == 1, "other things and named coal stay in the chest");
            chest.setItem(8, new ItemStack(Items.CHARCOAL, 3));
            chest.setItem(9, new ItemStack(Items.COAL_BLOCK, 2));
            seconds(300);
            same(3 * 75L + 2700, battery.energy + generator.allFuel(), "charcoal and coal blocks from a chest");
            expect(battery.energy == 2925 && generator.allFuel() == 0, "all of it is burned: " + battery.energy);
            // Full window
            for (int i = 0; i < 18; i++) {
                ItemStack coal = new ItemStack(Items.COAL, 64);
                expect(grid().insert(generator, coal) && coal.isEmpty(), "stack " + (i + 1) + " fits");
            }
            ItemStack more = new ItemStack(Items.COAL, 64);
            expect(!grid().insert(generator, more) && more.getCount() == 64, "a 19th stack does not fit: " + more.getCount());
            same(172_800L, generator.allFuel(), "18 stacks of coal");
            ItemStack back = grid().takeFuel(generator, "coal");
            expect(back.is(Items.COAL) && back.getCount() == 64 && grid().take(generator, "coal").isEmpty(), "a stack can be taken out again");
            // Hoppers
            set(lab.offset(0, 0, -1), Blocks.HOPPER.defaultBlockState().setValue(BlockStateProperties.FACING_HOPPER, Direction.SOUTH));
            set(lab.offset(0, 0, 1), Blocks.HOPPER.defaultBlockState().setValue(BlockStateProperties.FACING_HOPPER, Direction.SOUTH));
            chest(lab.offset(0, 0, -1)).setItem(0, new ItemStack(Items.COAL, 60));
            chest(lab.offset(0, 0, -1)).setItem(1, new ItemStack(Items.STICK, 3));
            chest(lab.offset(0, 0, 1)).setItem(0, new ItemStack(Items.COAL, 9));
            battery.energy = battery.machine.capacity;
            seconds(1);
            expect(in(chest(lab.offset(0, 0, -1)), Items.COAL) == 0 && in(chest(lab.offset(0, 0, -1)), Items.STICK) == 3, "a hopper fills it with coal and nothing else");
            same(9, in(chest(lab.offset(0, 0, 1)), Items.COAL), "a hopper that points away keeps its coal while the generator has some");
            long full = generator.allFuel();
            expect(!grid().insert(generator, new ItemStack(Items.LAVA_BUCKET)), "lava is no fuel");
            battery.energy = battery.machine.capacity;
            seconds(50);
            same(full, generator.allFuel(), "nothing is burned without need");
            // Not enough for the only machine that wants something
            PowerCheats.remove(grid(), level(), battery.pos);
            set(battery.pos, Blocks.AIR.defaultBlockState());
            Device shield = make(Machine.SHIELD, 1, 0, 0, 0);
            seconds(10);
            expect(!shield.isActive() && generator.allFuel() == full, "nothing is burned for a shield that needs more: " + generator.allFuel());
        });
        fresh();
        doNow(() -> {
            Device generator = make(Machine.GENERATOR, 0, 0, 0, 0);
            Device battery = make(Machine.SMALL_BATTERY, 1, 0, 0, 0);
            Entity cart = net.minecraft.world.entity.EntityTypes.CHEST_MINECART.create(level(), net.minecraft.world.entity.EntitySpawnReason.EVENT);
            cart.setPos(lab.getX() - 0.5, lab.getY() + 0.1, lab.getZ() + 0.5);
            level().addFreshEntity(cart);
            ((Container) cart).setItem(0, new ItemStack(Items.COAL, 2));
            seconds(30);
            same(300L, battery.energy, "coal from a minecart with a chest");
        });
    }

    private void sun() throws Exception {
        Map<String, Integer> expected = new LinkedHashMap<>();
        List<BlockPos> panels = new ArrayList<>();
        String[] above = {"", "glass", "oak_leaves", "water", "snow", "stone", "oak_slab", "white_carpet", "torch", "glass_pane"};
        onServer(() -> {
            for (int i = 0; i < above.length; i++) {
                panels.add(place(Machine.SOLAR, i * 3 - 14, 0, 0, 0));
                if (!above[i].isEmpty()) {
                    set(lab.offset(i * 3 - 14, i == 5 ? 6 : 1, 0), Compat.block(above[i]).defaultBlockState());
                }
            }
            return null;
        });
        pause(2500);
        doNow(() -> {
            seconds(1);
            StringBuilder text = new StringBuilder();
            for (int i = 0; i < above.length; i++) {
                text.append(above[i].isEmpty() ? "nothing" : above[i]).append(" above: ").append(device(panels.get(i)).made).append(" E, ");
            }
            System.out.println("PLAYTEST solar panels at noon, " + text);
            same(10L, device(panels.get(0)).made, "a panel at noon");
            for (int i : new int[] {2, 3, 5}) {
                same(0L, device(panels.get(i)).made, "a panel below " + above[i]);
                expect(PowerGrid.state(device(panels.get(i))).startsWith("r"), "and it says why");
            }
            level().setRainLevel(1);
            seconds(1);
            same(5L, device(panels.get(0)).made, "a panel in rain");
            level().setRainLevel(0);
        });
        console("time set midnight");
        pause(1500);
        doNow(() -> {
            seconds(1);
            same(0L, device(panels.get(0)).made, "a panel at night");
            same("wIt is night", PowerGrid.state(device(panels.get(0))), "and why");
        });
        console("time set noon");
        pause(1500);
        doNow(() -> {
            seconds(1);
            same(10L, device(panels.get(0)).made, "/time set noon");
        });
        console("weather thunder");
        pause(7000);
        doNow(() -> {
            seconds(1);
            System.out.println("PLAYTEST a panel in a thunderstorm at noon makes " + device(panels.get(0)).made + " E, bright: " + PowerCheats.isBright(level()) + ", "
                + PowerGrid.state(device(panels.get(0))));
        });
        console("weather clear");
        pause(7000);
        doNow(() -> {
            for (ServerLevel other : server().getAllLevels()) {
                if (other != level()) {
                    BlockPos pos = new BlockPos(0, 140, 0);
                    other.getChunk(pos);
                    place(other, pos, Machine.SOLAR);
                    place(other, pos.offset(3, 0, 0), Machine.WIND);
                    place(other, pos.offset(6, 0, 0), Machine.LIGHTNING);
                    place(other, pos.offset(9, 0, 0), Machine.LAMP);
                    seconds(2);
                    System.out.println("PLAYTEST in " + Compat.dimension(other) + ": sun " + grid().at(other, pos).made + " " + PowerGrid.state(grid().at(other, pos)) + ", wind "
                        + grid().at(other, pos.offset(3, 0, 0)).made + " " + PowerGrid.state(grid().at(other, pos.offset(3, 0, 0))));
                    same(0L, grid().at(other, pos).made, "no sun in " + Compat.dimension(other));
                }
            }
        });
    }

    private void wind() throws Exception {
        int x = 40;
        int[] heights = {-50, 0, 63, 64, 71, 72, 100, 143, 144, 200, 319};
        List<BlockPos> turbines = new ArrayList<>();
        BlockPos at = lab.offset(x, 0, 0);
        onServer(() -> {
            for (int i = 0; i < heights.length; i++) {
                int column = at.getX() + i * 6;
                for (int y = Math.max(level().getMinY(), heights[i] - 1); y < 200; y++) { // a shaft down to it
                    for (int dx = -1; dx <= 1; dx++) {
                        for (int dz = -1; dz <= 1; dz++) {
                            set(new BlockPos(column + dx, y, at.getZ() + dz), Blocks.AIR.defaultBlockState());
                        }
                    }
                }
                turbines.add(place(Machine.WIND, x + i * 6, heights[i] - lab.getY(), 0, 0));
            }
            Compat.teleport(player(), level(), at.getX() + 30, 215, at.getZ() + 10);
            return null;
        });
        pause(4000);
        BlockPos[] pair = new BlockPos[4];
        doNow(() -> {
            for (int turn = 0; turn < 2; turn++) {
                level().setRainLevel(turn);
                level().setThunderLevel(turn);
                seconds(1);
                for (int i = 0; i < heights.length; i++) {
                    int calm = 2 + Math.max(0, heights[i] - 64) / 8;
                    same((long) Math.min(12, turn == 1 ? calm * 3 / 2 : calm), device(turbines.get(i)).made, "wind at " + heights[i] + (turn == 1 ? " in a storm" : ""));
                }
            }
            level().setRainLevel(0);
            level().setThunderLevel(0);
            BlockPos last = turbines.get(9);
            Direction[] sides = {Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST};
            for (int i = 0; i < 4; i++) {
                set(last.relative(sides[i]), Blocks.STONE.defaultBlockState());
                seconds(1);
                same(i < 2 ? 12L : 0L, device(last).made, "wind with " + (i + 1) + " sides blocked");
            }
            same("rNeeds air on at least 2 sides", PowerGrid.state(device(last)), "and why");
        });
        onServer(() -> {
            for (BlockPos pos : turbines) {
                PowerCheats.remove(grid(), level(), pos);
                set(pos, Blocks.AIR.defaultBlockState());
            }
            return null;
        });
    }

    private void water() throws Exception {
        doNow(() -> {
            Device turbine = make(Machine.WATER, 0, 0, 0, 0);
            BlockState[] states = {
                Blocks.WATER.defaultBlockState(), Blocks.WATER.defaultBlockState().setValue(BlockStateProperties.LEVEL, 1),
                Blocks.WATER.defaultBlockState().setValue(BlockStateProperties.LEVEL, 7), Blocks.WATER.defaultBlockState().setValue(BlockStateProperties.LEVEL, 8),
                Blocks.OAK_SLAB.defaultBlockState().setValue(BlockStateProperties.WATERLOGGED, true), Blocks.BUBBLE_COLUMN.defaultBlockState(), Blocks.ICE.defaultBlockState(),
                Blocks.LAVA.defaultBlockState().setValue(BlockStateProperties.LEVEL, 2), Blocks.KELP.defaultBlockState(), Blocks.AIR.defaultBlockState()};
            long[] expected = {0, 4, 4, 4, 0, 0, 0, 0, 0, 0};
            for (int i = 0; i < states.length; i++) {
                set(lab.east(), states[i]);
                seconds(1);
                same(expected[i], turbine.made, "a turbine beside " + states[i]);
            }
            int count = 0;
            for (Direction side : Direction.values()) {
                set(lab.relative(side), states[1]);
                seconds(1);
                count++;
                if (side != Direction.EAST) {
                    same((long) Math.min(16, 4 * count), turbine.made, count + " sides with flowing water");
                }
            }
            for (Direction side : Direction.values()) {
                set(lab.relative(side), Blocks.AIR.defaultBlockState());
            }
            seconds(1);
            same("rNo flowing water touches it", PowerGrid.state(turbine), "a dry turbine");
        });
    }

    private void bioreactor() throws Exception {
        doNow(() -> {
            Set<String> fuels = fuels(Machine.BIOREACTOR);
            System.out.println("PLAYTEST bioreactor: " + fuels);
            Set<String> leaves = new TreeSet<>();
            for (Item item : Compat.items()) {
                if (Compat.id(item).endsWith("_leaves")) {
                    leaves.add(Compat.id(item));
                }
            }
            for (String leaf : leaves) {
                expect(fuels.stream().anyMatch(fuel -> fuel.startsWith(leaf + "=")), "the handbook says all leaves, but not " + leaf);
            }
            for (String plant : "wheat wheat_seeds carrot potato beetroot apple melon_slice pumpkin sugar_cane cactus bamboo kelp rotten_flesh spider_eye".split(" ")) {
                expect(fuels.stream().anyMatch(fuel -> fuel.startsWith("minecraft:" + plant + "=")), "the handbook says " + plant);
            }
            Device reactor = make(Machine.BIOREACTOR, 0, 0, 0, 0);
            Device battery = make(Machine.MEDIUM_BATTERY, 1, 0, 0, 0);
            Container chest = box(0, 1, 0);
            long sum = 0;
            int slot = 0;
            for (String fuel : fuels) {
                if (slot < 24) {
                    chest.setItem(slot++, new ItemStack(Compat.item(fuel.split("=")[0].substring(10)), 3));
                    sum += 3 * Long.parseLong(fuel.split("=")[1]);
                }
            }
            chest.setItem(24, new ItemStack(Items.HONEY_BOTTLE));
            chest.setItem(25, new ItemStack(Items.BONE_MEAL, 5));
            chest.setItem(26, new ItemStack(Items.BREAD, 5));
            seconds((int) (sum / 30) + 60);
            same(sum, battery.energy + reactor.fuel, "3 of each plant");
            expect(in(chest, Items.HONEY_BOTTLE) == 1 && in(chest, Items.BONE_MEAL) == 5 && in(chest, Items.BREAD) == 5, "other things stay");
            expect(count(chest) == 11, "all plants are eaten, but left " + count(chest));
            ItemStack stack = new ItemStack(Items.PUMPKIN, 64);
            long fuel = reactor.fuel;
            grid().insert(reactor, stack);
            expect(reactor.fuel <= 10_000 && (reactor.fuel - fuel) % (64 - stack.getCount()) == 0, "a stack does not overfill it: " + reactor.fuel);
        });
    }

    private static int count(Container container, Item item) {
        return in(container, item);
    }

    private static int count(Container container) {
        int count = 0;
        for (int i = 0; i < container.getContainerSize(); i++) {
            count += container.getItem(i).getCount();
        }
        return count;
    }

    private void lava() throws Exception {
        doNow(() -> {
            Device plant = make(Machine.GEOTHERMAL, 0, 0, 0, 0);
            int count = 0;
            seconds(1);
            same(0L, plant.made, "without lava");
            for (int x = -1; x <= 1; x++) {
                for (int z = -1; z <= 1; z++) {
                    set(lab.offset(x, -1, z), Blocks.LAVA.defaultBlockState());
                    seconds(1);
                    same(3L * ++count, plant.made, count + " lava sources");
                }
            }
            same("g9 of 9 lava sources below it", PowerGrid.state(plant), "the window");
            Device second = make(Machine.GEOTHERMAL, 1, 0, 0, 0);
            seconds(1);
            System.out.println("PLAYTEST two plants over the same lava make " + plant.made + " and " + second.made);
            set(lab.offset(0, -1, 0), Blocks.LAVA.defaultBlockState().setValue(BlockStateProperties.LEVEL, 3));
            set(lab.offset(-1, -1, 0), Blocks.LAVA_CAULDRON.defaultBlockState());
            set(lab.offset(-1, -1, 1), Blocks.WATER.defaultBlockState());
            seconds(1);
            same(18L, plant.made, "flowing lava, a cauldron and water do not count");
        });
    }

    private void lightning() throws Exception {
        List<Device> open = new ArrayList<>();
        Device[] covered = new Device[1];
        onServer(() -> {
            for (int i = 0; i < 4; i++) {
                open.add(make(Machine.LIGHTNING, i * 3 - 12, 0, 0, 0));
            }
            covered[0] = make(Machine.LIGHTNING, 3, 0, 0, 0);
            set(lab.offset(3, 5, 0), Blocks.STONE.defaultBlockState());
            set(lab.offset(-11, 0, 0), Compat.block("lightning_rod").defaultBlockState());
            return null;
        });
        pause(1500);
        doNow(() -> {
            seconds(100);
            expect(open.stream().allMatch(device -> device.fuel == 0), "no lightning without a storm");
            level().setRainLevel(1);
            level().setThunderLevel(1);
            long strikes = 0;
            for (int i = 0; i < 300; i++) {
                long before = open.stream().mapToLong(device -> device.fuel).sum();
                seconds(1);
                long after = open.stream().mapToLong(device -> device.fuel).sum();
                expect((after - before) % 100_000 == 0 && after >= before, "a strike gives 100,000 E");
                strikes += (after - before) / 100_000;
                expect(open.stream().allMatch(device -> device.fuel <= 200_000), "two strikes at most");
            }
            same(8L, strikes, "after five minutes of storm all four are full");
            same(0L, covered[0].fuel, "a covered one gets nothing");
            level().setRainLevel(0);
            level().setThunderLevel(0);
            Device battery = make(Machine.LARGE_BATTERY, -12, 1, 0, 0);
            seconds(1);
            same(2000L, battery.energy, "2,000 E per second");
            seconds(120);
            expect(battery.energy == 200_000 && open.get(0).fuel == 0, "all of it arrives: " + battery.energy);
        });
        fresh();
    }

    private int warnings() throws Exception {
        pause(700);
        return (int) Files.readAllLines(Paths.get("logs/latest.log"), StandardCharsets.UTF_8).stream()
            .filter(line -> line.contains("[CHAT]") && line.contains("Your reactor is overheating")).count();
    }

    private void reactor() throws Exception {
        doNow(() -> {
            Device reactor = make(Machine.REACTOR, 0, 0, 0, 0);
            Device vault = make(Machine.VAULT, 0, 1, 0, 0);
            grid().insert(reactor, new ItemStack(PowerItems.uraniumRod(), 1));
            BlockState flowing = Blocks.WATER.defaultBlockState().setValue(BlockStateProperties.LEVEL, 3);
            BlockState logged = Blocks.OAK_SLAB.defaultBlockState().setValue(BlockStateProperties.WATERLOGGED, true);
            BlockState[] kinds = {Blocks.WATER.defaultBlockState(), flowing, logged};
            Direction[] sides = {Direction.DOWN, Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST};
            for (BlockState kind : kinds) {
                for (int count = 0; count <= 5; count++) {
                    for (int i = 0; i < 5; i++) {
                        set(lab.relative(sides[i]), i < count ? kind : Blocks.AIR.defaultBlockState());
                    }
                    reactor.heat = 0;
                    seconds(5);
                    same(count >= 3 ? 0 : 10, reactor.heat, "heat after 5 seconds with " + count + " x " + kind);
                }
            }
            same(1_800_000L, reactor.fuel + vault.energy, "a rod is 1,800,000 E");
            for (Direction side : sides) {
                set(lab.relative(side), Blocks.AIR.defaultBlockState());
            }
            // Only under load
            long fuel = reactor.fuel;
            vault.energy = vault.machine.capacity;
            reactor.heat = 40;
            seconds(3);
            expect(reactor.fuel == fuel && reactor.heat == 25, "without load it burns nothing and cools down, even without water: " + reactor.heat);
            vault.energy = 0;
            seconds(2);
            same(29, reactor.heat, "and heats up again");
            grid().toggle(reactor);
            fuel = reactor.fuel;
            seconds(4);
            expect(reactor.heat == 9 && reactor.fuel == fuel, "switched off, it cools down: " + reactor.heat);
            same("rSwitched off", PowerGrid.state(reactor), "the window");
        });
        // The warning has to come whatever its temperature was
        for (int start : new int[] {0, 1}) {
            int before = warnings();
            doNow(() -> {
                Device reactor = device(lab);
                grid().toggle(reactor);
                reactor.heat = start;
                seconds(48);
                same(96 + start, reactor.heat, "hot");
                reactor.heat = 0;
                grid().toggle(reactor);
            });
            same(5, warnings() - before, "warnings on the way from " + start + "% to 100%");
        }
        // Rods from a chest, and the explosion of two beside each other
        fresh();
        doNow(() -> {
            Device reactor = make(Machine.REACTOR, 0, 0, 0, 0);
            Device second = make(Machine.REACTOR, 1, 0, 0, 0);
            Device battery = make(Machine.LARGE_BATTERY, 0, -1, 0, 0);
            make(Machine.CONDUIT, 5, 5, 5, 0);
            Container chest = box(0, 1, 0);
            chest.setItem(0, new ItemStack(PowerItems.uraniumRod(), 3));
            seconds(1);
            expect(in(chest, PowerItems.uraniumRod()) == 2 && battery.energy == 1000, "a rod from the chest: " + in(chest, PowerItems.uraniumRod()) + ", " + battery.energy);
            second.fuel = 1_800_000;
            reactor.heat = 99;
            second.heat = 99;
            seconds(1);
            expect(device(lab) == null && device(lab.east()) == null, "both explode");
            seconds(1);
            agree("after two explosions");
        });
    }

    // --- batteries

    private void batteries() throws Exception {
        for (Machine size : new Machine[] {Machine.SMALL_BATTERY, Machine.MEDIUM_BATTERY, Machine.LARGE_BATTERY, Machine.HUGE_BATTERY, Machine.VAULT, Machine.MEGA_VAULT}) {
            fresh();
            doNow(() -> {
                player().getAbilities().instabuild = false;
                for (long energy : new long[] {0, 1, size.capacity / 3, size.capacity - 1, size.capacity}) {
                    Device battery = make(size, 0, 0, 0, energy);
                    seconds(3);
                    same(energy, battery.energy, size.id + " keeps");
                    player().gameMode.destroyBlock(battery.pos);
                    List<ItemEntity> items = level().getEntitiesOfClass(ItemEntity.class, new AABB(lab).inflate(3));
                    same(1, items.size(), "one item of " + size.id);
                    ItemStack stack = items.get(0).getItem().copy();
                    same(energy, PowerItems.energy(stack), size.id + " as an item");
                    items.forEach(Entity::discard);
                    // Two equal ones in one stack
                    stack.setCount(2);
                    Block block = PowerCheats.block(size);
                    for (int x = 0; x < 2; x++) {
                        BlockPos pos = lab.offset(x * 3, 0, 0);
                        set(pos, block.defaultBlockState());
                        block.setPlacedBy(level(), pos, block.defaultBlockState(), player(), stack);
                        same(energy, device(pos).energy, "each of a stack of " + size.id);
                        PowerCheats.remove(grid(), level(), pos);
                        set(pos, Blocks.AIR.defaultBlockState());
                    }
                }
            });
        }
        // Portable batteries, both ways and with too little room
        BlockPos small = place(Machine.SMALL_BATTERY, 5, 0, 0, 9500);
        put(9, PowerItems.createPortable(7000));
        put(10, PowerItems.createPortable(0));
        openMachine(small);
        click(24, 0, "PICKUP");
        onServer(() -> {
            same(10_000L, device(small).energy, "emptied into a battery that is nearly full");
            same(6500L, PowerItems.energy(Compat.inventory(player()).getItem(9)), "the rest stays in the portable one");
            return null;
        });
        click(20, 0, "PICKUP");
        click(20, 0, "PICKUP");
        onServer(() -> {
            long carried = PowerItems.energy(Compat.inventory(player()).getItem(9)) + PowerItems.energy(Compat.inventory(player()).getItem(10));
            same(16_500L, carried + device(small).energy, "nothing is lost on the way back");
            same(16_500L, carried, "both are filled");
            return null;
        });
        close();
        // From all connected batteries, but not from one that was just taken away
        fresh();
        BlockPos little = place(Machine.SMALL_BATTERY, 0, 0, 0, 0);
        BlockPos huge = place(Machine.MEGA_VAULT, 1, 0, 0, 1_000_000);
        doNow(() -> seconds(2));
        put(9, PowerItems.create(EnergyWeapon.Kind.RAYGUN, 0));
        openMachine(little);
        click(20, 0, "PICKUP");
        onServer(() -> {
            same(20_000L, PowerItems.energy(Compat.inventory(player()).getItem(9)), "a raygun is full after one click");
            same(980_000L, device(little).energy + device(huge).energy, "and both batteries gave it");
            Compat.inventory(player()).setItem(9, PowerItems.create(EnergyWeapon.Kind.RAYGUN, 0));
            PowerCheats.remove(grid(), level(), huge); // the network still knows it until the next second
            long left = device(little).energy;
            player().containerMenu.clicked(20, 0, net.minecraft.world.inventory.ContainerInput.PICKUP, player());
            same(left, PowerItems.energy(Compat.inventory(player()).getItem(9)), "nothing comes from a battery that is gone");
            return null;
        });
        close();
    }

    private void station() throws Exception {
        doNow(() -> {
            Device vault = make(Machine.VAULT, 0, 0, 0, 3_000_000);
            Device station = make(Machine.CHARGER, 1, 0, 0, 0);
            Container chest = box(1, 1, 0);
            ItemStack[] things = {PowerItems.createPortable(1), PowerItems.create(EnergyWeapon.Kind.RAYGUN, 0), PowerItems.create(EnergyWeapon.Kind.STUNNER, 30),
                PowerItems.create(SuitPiece.Kind.CHESTPLATE, 0), PowerItems.createDrone(5), Vehicles.create(ElectricVehicle.Kind.HELICOPTER, 7),
                Vehicles.create(ElectricVehicle.Kind.BOAT, 0), PowerItems.create(SuitPiece.Kind.HELMET, 0), new ItemStack(Items.DIAMOND)};
            long missing = 0;
            for (int i = 0; i < things.length; i++) {
                chest.setItem(i, things[i]);
                missing += PowerItems.missing(things[i]);
            }
            seconds((int) (missing / 2000) + 30);
            for (int i = 0; i < 7; i++) {
                same(0L, PowerItems.missing(chest.getItem(i)), chest.getItem(i).getHoverName().getString() + " is full");
                expect(PowerItems.energy(chest.getItem(i)) <= PowerItems.capacity(chest.getItem(i)), "and not more than that");
            }
            same(3_000_000 - missing, vault.energy, "exactly what they were missing");
            // Back into the network: only portable batteries
            grid().choose(station, "empty");
            vault.energy = 0;
            seconds(20);
            expect(vault.energy == 10_000 && PowerItems.energy(chest.getItem(1)) == 20_000, "only portable batteries are emptied: " + vault.energy);
        });
        fresh();
        doNow(() -> {
            // Every size of portable battery, there and back
            Device vault = make(Machine.MEGA_VAULT, 0, 0, 0, 1_000_000);
            Device station = make(Machine.CHARGER, 1, 0, 0, 0);
            Container chest = box(1, 1, 0);
            long all = 0;
            for (betterminecraft.power.Portable size : betterminecraft.power.Portable.values()) {
                chest.setItem(size.ordinal(), PowerItems.createPortable(size, 0));
                same((long) size.capacity, PowerItems.missing(chest.getItem(size.ordinal())), size.id + " holds");
                same(size.cents, PowerItems.price(chest.getItem(size.ordinal())), size.id + " costs");
                same(size.title, new ItemStack(chest.getItem(size.ordinal()).getItem()).getHoverName().getString(), "the name of " + size.id);
                all += size.capacity;
            }
            seconds((int) (all / 2000) + 10);
            same(1_000_000 - all, vault.energy, "all sizes are full");
            for (betterminecraft.power.Portable size : betterminecraft.power.Portable.values()) {
                same((long) size.capacity, PowerItems.energy(chest.getItem(size.ordinal())), size.id + " is full");
            }
            grid().choose(station, "empty");
            seconds((int) (all / 2000) + 10);
            same(1_000_000L, vault.energy, "all of it is back");
        });
        fresh();
        doNow(() -> {
            // Two stations at one chest
            Device battery = make(Machine.MEDIUM_BATTERY, 0, 0, 0, 100_000);
            make(Machine.CHARGER, 0, 1, 0, 0);
            make(Machine.CONDUIT, 1, 0, 0, 0);
            make(Machine.CONDUIT, 2, 0, 0, 0);
            make(Machine.CHARGER, 2, 1, 0, 0);
            Container chest = box(1, 1, 0);
            chest.setItem(0, PowerItems.createPortable(8500));
            chest.setItem(1, PowerItems.createPortable(9990));
            chest.setItem(2, PowerItems.createPortable(0));
            seconds(15);
            long inside = 0;
            for (int i = 0; i < 3; i++) {
                expect(PowerItems.energy(chest.getItem(i)) <= 10_000, "two stations overfill a battery: " + PowerItems.energy(chest.getItem(i)));
                inside += PowerItems.energy(chest.getItem(i));
            }
            same(118_490L, battery.energy + inside, "two stations at one chest lose nothing");
        });
        fresh();
        doNow(() -> {
            // Emptying for somebody who needs more than there is
            Device station = make(Machine.CHARGER, 0, 0, 0, 0);
            grid().choose(station, "empty");
            Container chest = box(0, 1, 0);
            chest.setItem(0, PowerItems.createPortable(30));
            Device shield = make(Machine.SHIELD, 1, 0, 0, 0);
            seconds(3);
            expect(!shield.isActive() && PowerItems.energy(chest.getItem(0)) == 30, "a portable battery is not emptied for nothing: " + PowerItems.energy(chest.getItem(0)));
        });
        fresh();
        // A wardrobe, a shulker box and vehicles
        BlockPos wardrobe = furnish("oak_wardrobe", 0, 1, 0, Direction.SOUTH);
        doNow(() -> {
            make(Machine.MEDIUM_BATTERY, 0, -1, 0, 100_000);
            make(Machine.CHARGER, 0, 0, 0, 0);
            expect(chest(wardrobe) != null, "a wardrobe is a container");
            chest(wardrobe).setItem(0, PowerItems.createPortable(0));
            BlockPos shulker = lab.offset(1, 0, 0);
            set(shulker, Compat.block("white_shulker_box").defaultBlockState());
            chest(shulker).setItem(0, PowerItems.createPortable(0));
            Entity boat = Vehicles.boat().create(level(), net.minecraft.world.entity.EntitySpawnReason.EVENT);
            boat.setPos(lab.getX() + 4, lab.getY(), lab.getZ());
            boat.setNoGravity(true);
            level().addFreshEntity(boat);
            Entity distant = Vehicles.boat().create(level(), net.minecraft.world.entity.EntitySpawnReason.EVENT);
            distant.setPos(lab.getX() + 12, lab.getY(), lab.getZ());
            distant.setNoGravity(true);
            level().addFreshEntity(distant);
            seconds(40);
            same(10_000L, PowerItems.energy(chest(wardrobe).getItem(0)), "a battery in a wardrobe");
            same(10_000L, PowerItems.energy(chest(shulker).getItem(0)), "a battery in a shulker box");
            expect(((ElectricVehicle) boat).energy() == 40_000 && ((ElectricVehicle) distant).energy() == 0, "a boat beside it: " + ((ElectricVehicle) boat).energy());
        });
    }

    // --- machines

    private void furnace() throws Exception {
        doNow(() -> {
            int recipes = 0;
            Set<String> known = new HashSet<>();
            for (net.minecraft.world.item.crafting.RecipeHolder<?> holder : server().getRecipeManager().getRecipes()) {
                if (holder.value() instanceof net.minecraft.world.item.crafting.SmeltingRecipe recipe) {
                    recipe.input().items().forEach(item -> {
                        String name = Compat.id(item.value()).replace("minecraft:", "");
                        ItemStack result = recipe.assemble(new net.minecraft.world.item.crafting.SingleRecipeInput(new ItemStack(item.value())));
                        known.add(name);
                        same(Compat.id(result.getItem()).replace("minecraft:", ""), Smelting.result(name), "smelting " + name);
                        same(1, result.getCount(), "results of " + name);
                    });
                    recipes++;
                }
            }
            System.out.println("PLAYTEST " + recipes + " furnace recipes with " + known.size() + " items");
            expect(recipes > 50, "recipes were found");
        });
        doNow(() -> {
            Device battery = make(Machine.LARGE_BATTERY, 1, 0, 0, 500_000);
            Device furnace = make(Machine.FURNACE, 0, 0, 0, 0);
            Container top = box(0, 1, 0);
            Container below = box(0, -1, 0);
            Container beside = box(0, 0, 1);
            full(beside);
            top.setItem(3, new ItemStack(Items.DIRT, 5));
            top.setItem(4, new ItemStack(Items.RAW_IRON, 10));
            seconds(40);
            expect(in(below, Items.IRON_INGOT) == 10 && in(top, Items.RAW_IRON) == 0 && in(top, Items.DIRT) == 5,
                "a chest on top fills an empty furnace, a chest below gets " + in(below, Items.IRON_INGOT) + " ingots, on top " + in(top, Items.RAW_IRON));
            // Output full, then room again
            full(below);
            furnace.out.put("iron_ingot", 576);
            furnace.in.put("raw_iron", 5);
            seconds(5);
            expect(furnace.in.getOrDefault("raw_iron", 0) == 5, "a full furnace waits");
            below.clearContent();
            seconds(20);
            expect(furnace.out.isEmpty() && in(below, Items.IRON_INGOT) == 581, "and goes on once there is room: " + furnace.out + ", " + in(below, Items.IRON_INGOT));
            // No electricity in the middle
            below.clearContent();
            furnace.in.put("raw_gold", 3);
            long before = furnace.experience;
            seconds(1);
            long energy = battery.energy;
            battery.energy = 0;
            seconds(10);
            expect(furnace.in.getOrDefault("raw_gold", 0) == 3 && furnace.out.isEmpty(), "without electricity nothing is smelted and nothing lost");
            same("rNot enough electricity", PowerGrid.state(furnace), "the window says why");
            battery.energy = energy;
            seconds(6);
            same(3, in(below, Items.GOLD_INGOT), "it goes on afterwards");
            same(before + 3000, furnace.experience, "with all of the experience");
        });
        fresh();
        // Hoppers
        onServer(() -> {
            make(Machine.LARGE_BATTERY, 1, 0, 0, 500_000);
            make(Machine.FURNACE, 0, 0, 0, 0);
            level().setBlock(lab.above(), Blocks.HOPPER.defaultBlockState(), 3);
            box(0, 2, 0).setItem(0, new ItemStack(Items.COBBLESTONE, 3));
            level().setBlock(lab.below(), Blocks.HOPPER.defaultBlockState(), 3);
            box(0, -2, 0);
            return null;
        });
        pause(12_000);
        same(3, onServer(() -> in(chest(lab.below(2)), Items.STONE)), "through hoppers from chest to chest");
    }

    private void miner() throws Exception {
        doNow(() -> {
            make(Machine.VAULT, 0, -1, 0, 21_600_000);
            List<Device> miners = new ArrayList<>();
            List<String> ores = PowerGrid.ores();
            for (int i = 0; i < ores.size(); i++) {
                make(Machine.CONDUIT, i, -2, 0, 0);
                if (i > 0) {
                    make(Machine.CONDUIT, i, -1, 0, 0);
                }
                Device miner = make(Machine.MINER, i, 0, 0, 0);
                grid().choose(miner, ores.get(i));
                miners.add(miner);
            }
            int[] found = new int[ores.size()];
            int hours = 4;
            for (int second = 0; second < hours * 3600; second++) {
                seconds(1);
                for (int i = 0; i < found.length; i++) {
                    found[i] += miners.get(i).out.getOrDefault(ores.get(i), 0);
                    miners.get(i).out.clear();
                }
            }
            for (int i = 0; i < found.length; i++) {
                double expected = hours * PowerGrid.perHour(ores.get(i));
                System.out.println("PLAYTEST miner: " + ores.get(i) + " " + found[i] + " in " + hours + " hours, expected " + Math.round(expected));
                expect(Math.abs(found[i] - expected) <= 5 * Math.sqrt(expected) + 2, "the miner finds " + found[i] + " " + ores.get(i) + " instead of " + expected);
            }
        });
        fresh();
        BlockPos wardrobe = furnish("oak_wardrobe", 4, 0, 1, Direction.SOUTH);
        doNow(() -> {
            Device battery = make(Machine.LARGE_BATTERY, 0, -1, 0, 1_000_000);
            Device miner = make(Machine.MINER, 0, 0, 0, 0);
            seconds(3);
            same(1_000_000L, battery.energy, "a miner without an ore needs nothing");
            grid().choose(miner, "coal");
            Container chest = box(0, 1, 0);
            full(chest);
            miner.out.put("coal", 576);
            seconds(3);
            same(1_000_000L, battery.energy, "a full miner stops");
            chest.clearContent();
            seconds(25);
            expect(in(chest, Items.COAL) > 576 && miner.out.isEmpty(), "a miner goes on once its chest has room: " + in(chest, Items.COAL) + " in the chest, " + miner.out);
            // Without electricity
            battery.energy = 0;
            int coal = in(chest, Items.COAL);
            seconds(60);
            same(coal, in(chest, Items.COAL), "without electricity it finds nothing");
            // Containers that take only some things
            battery.energy = 1_000_000;
            chest.clearContent();
            set(lab.above(), Blocks.CHISELED_BOOKSHELF.defaultBlockState());
            miner.out.put("coal", 100);
            seconds(1);
            same(100, miner.out.getOrDefault("coal", 0), "a bookshelf swallows coal");
            set(lab.above(), Blocks.BREWING_STAND.defaultBlockState());
            seconds(1);
            expect(count(chest(lab.above())) == 0, "a brewing stand is not filled with coal: " + count(chest(lab.above())));
            // Wardrobe
            make(Machine.LARGE_BATTERY, 4, -1, 0, 1_000_000);
            Device other = make(Machine.MINER, 4, 0, 0, 0);
            grid().choose(other, "coal");
            seconds(21);
            expect(in(chest(wardrobe), Items.COAL) > 0, "coal goes into a wardrobe");
        });
    }

    /** A field of 9x9 around a farm that stands on the same height as the plants. */
    private void field(int x0, int z0, int offset) {
        BlockState wet = Blocks.FARMLAND.defaultBlockState().setValue(BlockStateProperties.MOISTURE, 7);
        for (int x = -4; x <= 4; x++) {
            for (int z = -4; z <= 4; z++) {
                BlockPos pos = lab.offset(x0 + x, offset, z0 + z);
                if (level().getBlockState(pos).isAir()) {
                    set(pos.below(), wet);
                }
            }
        }
    }

    private void farm() throws Exception {
        doNow(() -> {
            // At the corner of four chunks
            make(Machine.VAULT, -8, 1, -8, 5_000_000);
            Device farm = make(Machine.FARM, -8, 0, -8, 0);
            field(-8, -8, 0);
            seconds(3);
            expect(!farm.isActive(), "without seeds and plants it needs nothing");
            for (Item seed : new Item[] {Items.WHEAT_SEEDS, Items.CARROT, Items.POTATO, Items.BEETROOT_SEEDS}) {
                expect(grid().insert(farm, new ItemStack(seed, 20)), "it takes " + seed);
            }
            expect(!grid().insert(farm, new ItemStack(Items.PUMPKIN_SEEDS, 5)), "but no pumpkin seeds");
            seconds(40);
            Map<String, Integer> plants = new java.util.TreeMap<>();
            for (int x = -4; x <= 4; x++) {
                for (int z = -4; z <= 4; z++) {
                    plants.merge(Compat.id(level().getBlockState(lab.offset(-8 + x, 0, -8 + z)).getBlock()), 1, Integer::sum);
                }
            }
            System.out.println("PLAYTEST field: " + plants);
            expect(plants.getOrDefault("minecraft:wheat", 0) == 20 && plants.getOrDefault("minecraft:carrots", 0) == 20
                && plants.getOrDefault("minecraft:potatoes", 0) == 20 && plants.getOrDefault("minecraft:beetroots", 0) == 20, "80 plants of four kinds: " + plants);
            expect(farm.in.isEmpty(), "all seeds are used: " + farm.in);
            // Trampled, and other blocks
            set(lab.offset(-7, -1, -7), Blocks.DIRT.defaultBlockState());
            set(lab.offset(-7, 0, -7), Blocks.AIR.defaultBlockState());
            set(lab.offset(-6, 0, -7), Blocks.STONE.defaultBlockState());
            set(lab.offset(-5, 0, -7), Blocks.MELON_STEM.defaultBlockState());
            seconds(2500);
            expect(level().getBlockState(lab.offset(-7, 0, -7)).isAir() && level().getBlockState(lab.offset(-6, 0, -7)).getBlock() == Blocks.STONE
                && level().getBlockState(lab.offset(-5, 0, -7)).getBlock() == Blocks.MELON_STEM, "it leaves other things alone");
            System.out.println("PLAYTEST harvest: " + farm.out);
            for (String crop : new String[] {"wheat", "wheat_seeds", "carrot", "potato", "beetroot", "beetroot_seeds"}) {
                expect(farm.out.getOrDefault(crop, 0) > 0, "no " + crop + " was harvested");
            }
            // Full, then a chest
            farm.out.put("wheat", 700);
            long energy = energy(device(lab.offset(-8, 1, -8)));
            seconds(3);
            same(energy, energy(device(lab.offset(-8, 1, -8))), "a full farm stops");
            Container chest = box(-8, -1, -8);
            seconds(5);
            expect(in(chest, Items.WHEAT) >= 700, "and goes on when it gets a chest: " + in(chest, Items.WHEAT));
            // A second one over the same field
            Device second = make(Machine.FARM, -7, 1, -8, 0);
            chest.clearContent();
            seconds(500);
            expect(second.isActive() && Device_total(second) + count(chest) + Device_total(farm) > 0, "two farms share a field");
        });
        console("time set midnight");
        pause(3000);
        doNow(() -> {
            Device farm = device(lab.offset(-8, 0, -8));
            chest(lab.offset(-8, -1, -8)).clearContent();
            farm.out.clear();
            seconds(500);
            expect(count(chest(lab.offset(-8, -1, -8))) + Device_total(farm) > 0, "it works at night");
            int plants = 0;
            for (int x = -4; x <= 4; x++) {
                for (int z = -4; z <= 4; z++) {
                    plants += level().getBlockState(lab.offset(-8 + x, 0, -8 + z)).getBlock() instanceof net.minecraft.world.level.block.CropBlock ? 1 : 0;
                }
            }
            expect(plants >= 74, "the plants survive the night: " + plants);
        });
        console("time set noon");
    }

    private static int Device_total(Device device) {
        return device.out.values().stream().mapToInt(Integer::intValue).sum();
    }

    private ItemEntity throwItem(Item item, int count, double x, double y, double z, int delay) {
        ItemEntity entity = new ItemEntity(level(), lab.getX() + x, lab.getY() + y, lab.getZ() + z, new ItemStack(item, count));
        entity.setPickUpDelay(delay);
        entity.setNoGravity(true);
        entity.setDeltaMovement(0, 0, 0);
        level().addFreshEntity(entity);
        return entity;
    }

    private void magnet() throws Exception {
        doNow(() -> {
            Device battery = make(Machine.SMALL_BATTERY, 0, -1, 0, 10_000);
            make(Machine.MAGNET, 0, 0, 0, 0);
            ItemEntity early = throwItem(Items.EMERALD, 1, 3, 0, 0, 0);
            seconds(5);
            expect(battery.energy == 10_000 && early.isAlive(), "a magnet without a chest does nothing");
            Container chest = box(0, 1, 0);
            ItemEntity thrown = throwItem(Items.DIAMOND, 5, 3, 0, 0, 40);
            ItemEntity never = throwItem(Items.GOLD_INGOT, 5, 3, 0, 0, 32767);
            ItemEntity outside = throwItem(Items.IRON_INGOT, 5, 10, 0, 0, 0);
            throwItem(Items.APPLE, 64, 7, 3, 3, 0);
            net.minecraft.world.entity.ExperienceOrb.award(level(), Compat.center(lab.offset(2, 0, 2)), 5);
            seconds(1);
            expect(in(chest, Items.APPLE) == 64 && in(chest, Items.EMERALD) == 1, "it takes what lies there");
            same(5, level().getEntitiesOfClass(net.minecraft.world.entity.ExperienceOrb.class, new AABB(lab).inflate(8)).stream()
                .mapToInt(net.minecraft.world.entity.ExperienceOrb::getValue).sum(), "a magnet leaves experience for the player");
            expect(in(chest, Items.DIAMOND) == 0 && thrown.getItem().getCount() == 5, "but not what was just thrown");
            expect(never.getItem().getCount() == 5 && in(chest, Items.IRON_INGOT) == 0 && outside.isAlive(), "nor what nobody may take, nor what is too far away");
            // Several magnets and a chest with little room
            make(Machine.MAGNET, 1, 1, 0, 0);
            make(Machine.CONDUIT, 1, 0, 0, 0);
            chest.clearContent();
            for (int i = 1; i < 27; i++) {
                chest.setItem(i, new ItemStack(Items.DIRT, 64));
            }
            ItemEntity big = throwItem(Items.BREAD, 64, 2, 0, 2, 0);
            ItemEntity second = throwItem(Items.BREAD, 40, -2, 0, 2, 0);
            seconds(3);
            int lying = (big.isAlive() ? big.getItem().getCount() : 0) + (second.isAlive() ? second.getItem().getCount() : 0);
            expect(in(chest, Items.BREAD) == 64 && lying == 40, "64 fit, the rest stays: " + in(chest, Items.BREAD) + " and " + lying);
        });
    }

    /** Dies on the floor beside the magnet, and begins a new life far away. */
    private void dieThere() throws Exception {
        go(4.5, 0, 0.5);
        pause(500);
        onServer(() -> {
            Compat.abilities(player()).invulnerable = false;
            player().hurtServer(level(), level().damageSources().genericKill(), Float.MAX_VALUE);
            return null;
        });
        waitFor("the death", 10, () -> client.gui.screen() instanceof net.minecraft.client.gui.screens.DeathScreen);
        onClient(() -> {
            client.player.respawn();
            client.gui.setScreen(null);
            return null;
        });
        waitFor("a new life", 20, () -> client.player.isAlive() && onServer(() -> player().isAlive()));
        safe(true);
    }

    private int onFloor(Item item) {
        return level().getEntitiesOfClass(ItemEntity.class, new AABB(lab).inflate(20)).stream().filter(entity -> entity.getItem().getItem() == item)
            .mapToInt(entity -> entity.getItem().getCount()).sum();
    }

    private void deathDrops() throws Exception {
        earn(100_000_00L);
        onServer(() -> {
            for (int x = -12; x <= 12; x++) {
                for (int z = -12; z <= 12; z++) {
                    set(lab.offset(x, -1, z), Blocks.STONE.defaultBlockState());
                    set(lab.offset(x + 100, -1, z), Blocks.STONE.defaultBlockState());
                }
            }
            make(Machine.SMALL_BATTERY, 0, 0, 0, 10_000);
            make(Machine.MAGNET, 0, 1, 0, 0);
            box(0, 2, 0);
            return null;
        });
        console("setworldspawn " + (lab.getX() + 100) + " " + lab.getY() + " " + lab.getZ());
        BlockPos top = lab.above(2);
        for (boolean room : new boolean[] {true, false}) {
            onServer(() -> {
                Container chest = chest(top);
                chest.clearContent();
                for (int i = 1; i < 27 && !room; i++) {
                    chest.setItem(i, new ItemStack(Items.DIRT, 64));
                }
                Compat.inventory(player()).clearContent();
                return null;
            });
            ItemStack sword = named(new ItemStack(Items.DIAMOND_SWORD));
            onServer(() -> {
                betterminecraft.tools.Enchants.set(player(), sword, "sharpness", 5);
                return null;
            });
            put(5, new ItemStack(Items.DIAMOND_BLOCK, 64));
            put(6, new ItemStack(Items.DIAMOND_BLOCK, 10));
            put(7, sword);
            dieThere();
            long first = onServer(() -> BetterMinecraftMod.homes(server()).back(player().getUUID(), Long.MAX_VALUE));
            pause(5000);
            onServer(() -> {
                Container chest = chest(top);
                int blocks = in(chest, Items.DIAMOND_BLOCK);
                System.out.println("PLAYTEST death beside a magnet, " + (room ? "empty" : "nearly full") + " chest: " + blocks + " blocks in the chest, " + onFloor(Items.DIAMOND_BLOCK) + " on the floor, /back costs " + first);
                same(74, blocks + onFloor(Items.DIAMOND_BLOCK), "diamond blocks after the death");
                same(1, in(chest, Items.DIAMOND_SWORD) + onFloor(Items.DIAMOND_SWORD), "swords after the death");
                same(room ? 74 : blocks, blocks, "all of it goes into an empty chest");
                for (int i = 0; i < 27; i++) {
                    if (chest.getItem(i).getItem() == Items.DIAMOND_SWORD) {
                        same(1, betterminecraft.tools.Enchants.get(chest.getItem(i)).size(), "the enchantment of the sword");
                        same(sword.getHoverName().getString(), chest.getItem(i).getHoverName().getString(), "the name of the sword");
                    }
                }
                for (ItemEntity entity : level().getEntitiesOfClass(ItemEntity.class, new AABB(lab).inflate(20))) {
                    expect(entity.isPermanentlyInvulnerable(), "what does not fit is still safe on the floor");
                }
                same(first, BetterMinecraftMod.homes(server()).back(player().getUUID(), Long.MAX_VALUE), "the magnet does not change the price of /back");
                return null;
            });
            long money = balance();
            long price = onServer(() -> BetterMinecraftMod.homes(server()).back(player().getUUID(), money));
            command("back");
            waitFor("the way back", 8, () -> onServer(() -> player().distanceToSqr(lab.getX() + 4.5, lab.getY(), lab.getZ() + 0.5) < 9));
            same(money - price, balance(), "/back costs what it said");
            pause(500);
            command("back");
            pause(3500);
            same(money - price, balance(), "and works once");
            // What lies there can be picked up, the rest is in the chest
            onServer(() -> {
                level().getEntitiesOfClass(ItemEntity.class, new AABB(lab).inflate(20)).forEach(entity -> entity.setPos(player().position()));
                return null;
            });
            pause(1000);
            onServer(() -> {
                same(74, in(chest(top), Items.DIAMOND_BLOCK) + in(Compat.inventory(player()), Items.DIAMOND_BLOCK) + onFloor(Items.DIAMOND_BLOCK), "nothing is lost or doubled");
                return null;
            });
        }
        console("setworldspawn " + lab.getX() + " " + lab.getY() + " " + (lab.getZ() + 19));
        onServer(() -> {
            for (int x = -12; x <= 12; x++) {
                for (int z = -12; z <= 12; z++) {
                    set(lab.offset(x + 100, -1, z), Blocks.AIR.defaultBlockState());
                }
            }
            return null;
        });
    }

    private void repair() throws Exception {
        doNow(() -> {
            Device battery = make(Machine.MEDIUM_BATTERY, 0, -1, 0, 100_000);
            Device station = make(Machine.REPAIR, 0, 0, 0, 0);
            Container chest = box(0, 1, 0);
            chest.setItem(0, new ItemStack(Items.IRON_PICKAXE));
            seconds(3);
            expect(battery.energy == 100_000 && !station.isActive(), "nothing to repair, nothing to pay");
            ItemStack elytra = new ItemStack(Items.ELYTRA);
            elytra.setDamageValue(21);
            ItemStack cursed = new ItemStack(Items.DIAMOND_SWORD);
            betterminecraft.tools.Enchants.set(player(), cursed, "vanishing_curse", 1);
            betterminecraft.tools.Enchants.set(player(), cursed, "sharpness", 5);
            cursed.setDamageValue(10);
            chest.setItem(1, elytra);
            chest.setItem(2, cursed);
            seconds(16);
            expect(!chest.getItem(1).isDamaged() && !chest.getItem(2).isDamaged(), "elytra and an enchanted sword are repaired: " + chest.getItem(1).getDamageValue());
            same(2, betterminecraft.tools.Enchants.get(chest.getItem(2)).size(), "with their enchantments");
            same(100_000L - 16 * 10, battery.energy, "11 + 5 seconds");
            ItemStack tool = new betterminecraft.tools.SuperTool(betterminecraft.tools.SuperTool.Kind.PICKAXE, 3).create(player());
            tool.setDamageValue(50);
            chest.clearContent();
            chest.setItem(0, tool);
            long before = battery.energy;
            seconds(5);
            expect(tool.getDamageValue() == 50 && battery.energy == before, "super tools have their own /repair");
            // Worn by the player
            ItemStack boots = new ItemStack(Items.IRON_BOOTS);
            boots.setDamageValue(4);
            player().setItemSlot(net.minecraft.world.entity.EquipmentSlot.FEET, boots);
            seconds(3);
            expect(boots.isDamaged(), "too far away");
            Compat.teleport(player(), level(), lab.getX() + 2, lab.getY(), lab.getZ() + 0.5);
            seconds(3);
            expect(!player().getItemBySlot(net.minecraft.world.entity.EquipmentSlot.FEET).isDamaged(), "worn boots are repaired");
            player().setItemSlot(net.minecraft.world.entity.EquipmentSlot.FEET, ItemStack.EMPTY);
        });
    }

    private void guards() throws Exception {
        BlockPos[] at = new BlockPos[5];
        onServer(() -> {
            at[0] = place(Machine.LARGE_BATTERY, 0, -1, 0, 1_000_000);
            at[1] = place(Machine.TURRET, 0, 0, 0, 0);
            grid().toggle(device(at[1]));
            return null;
        });
        net.minecraft.world.entity.monster.Creeper near = creeper(4, 0, false);
        net.minecraft.world.entity.monster.Creeper far = creeper(-13, 0, false);
        doNow(() -> {
            near.setNoGravity(true);
            far.setNoGravity(true);
            Device turret = device(at[1]);
            for (int y = 0; y <= 3; y++) {
                for (int z = -3; z <= 3; z++) {
                    set(lab.offset(2, y, z), Blocks.STONE.defaultBlockState());
                }
            }
            grid().toggle(turret);
            seconds(2);
            expect(near.getHealth() == 20 && turret.spent == 1, "a wall protects, on watch for " + turret.spent + " E");
            for (int y = 0; y <= 3; y++) {
                for (int z = -3; z <= 3; z++) {
                    set(lab.offset(2, y, z), Blocks.AIR.defaultBlockState());
                }
            }
            grid().toggle(turret);
            seconds(2);
            same(20F, near.getHealth(), "a turret that is switched off");
            grid().toggle(turret);
            device(at[0]).energy = 50;
            seconds(2);
            same(20F, near.getHealth(), "a turret without enough electricity");
            device(at[0]).energy = 1_000_000;
            seconds(1);
            expect(near.getHealth() < 20 && turret.spent == 100, "with electricity it shoots: " + near.getHealth());
            same(20F, far.getHealth(), "13 blocks are too far");
            near.setHealth(20);
            grid().toggle(turret);
            // Radar and shield, switched off and on
            Device radar = make(Machine.RADAR, 0, -2, 0, 0);
            seconds(1);
            same(2, radar.signals.size(), "the radar sees both");
            Device shield = make(Machine.SHIELD, 0, -3, 0, 0);
            grid().toggle(shield);
            seconds(2);
            expect(near.isAlive() && far.isAlive(), "a shield that is switched off");
            device(at[0]).energy = 20;
            grid().toggle(shield);
            seconds(2);
            expect(near.isAlive() && far.isAlive(), "a shield without enough electricity");
            Device fence = make(Machine.FENCE, 4, 0, 0, 0);
            seconds(2);
            same(20F, near.getHealth(), "a fence without electricity");
            PowerCheats.remove(grid(), level(), fence.pos);
        });
    }

    private void elevator() throws Exception {
        doNow(() -> {
            Device[] floors = {make(Machine.ELEVATOR, 0, 0, 0, 100), make(Machine.ELEVATOR, 0, 3, 0, 100), make(Machine.ELEVATOR, 0, 100, 0, 0)};
            Device beside = make(Machine.ELEVATOR, 1, 50, 0, 100);
            java.util.function.Consumer<Device> stand = floor -> Compat.teleport(player(), level(), floor.pos.getX() + 0.5, floor.pos.getY() + 1, floor.pos.getZ() + 0.5);
            java.util.function.DoubleSupplier feet = () -> Compat.feet(player()) - lab.getY() - 1;
            stand.accept(floors[0]);
            PowerCheats.ride(grid(), player(), floors[0], true);
            expect(feet.getAsDouble() == 3 && floors[0].energy == 90, "the next floor, two blocks of room: " + feet.getAsDouble());
            PowerCheats.ride(grid(), player(), floors[1], true);
            expect(feet.getAsDouble() == 100 && floors[1].energy == 90, "the third floor: " + feet.getAsDouble());
            PowerCheats.ride(grid(), player(), floors[2], false);
            same(100.0, feet.getAsDouble(), "no ride without electricity");
            PowerCheats.ride(grid(), player(), floors[2], true);
            same(100.0, feet.getAsDouble(), "nothing is above the last one");
            floors[2].energy = 9;
            PowerCheats.ride(grid(), player(), floors[2], false);
            same(9L, floors[2].energy, "9 E are not enough");
            floors[2].energy = 10;
            PowerCheats.ride(grid(), player(), floors[2], false);
            expect(feet.getAsDouble() == 3 && floors[2].energy == 0, "back to the second one: " + feet.getAsDouble());
            grid().toggle(floors[1]);
            PowerCheats.ride(grid(), player(), floors[1], false);
            same(3.0, feet.getAsDouble(), "switched off");
            grid().toggle(floors[1]);
            set(floors[0].pos.above(2), Blocks.STONE.defaultBlockState());
            PowerCheats.ride(grid(), player(), floors[1], false);
            expect(feet.getAsDouble() == 3 && floors[1].energy == 90, "a blocked floor costs nothing");
            set(floors[0].pos.above(2), Blocks.TORCH.defaultBlockState());
            PowerCheats.ride(grid(), player(), floors[1], false);
            same(0.0, feet.getAsDouble(), "a torch is no obstacle");
            same(100L, beside.energy, "the one in the next column has nothing to do with it");
            for (Device floor : new Device[] {floors[0], floors[1], floors[2], beside}) {
                PowerCheats.remove(grid(), level(), floor.pos);
                set(floor.pos, Blocks.AIR.defaultBlockState());
            }
            // From the bottom of the world to the top
            Device low = make(Machine.ELEVATOR, 0, level().getMinY() + 1 - lab.getY(), 0, 100);
            set(low.pos.above(), Blocks.AIR.defaultBlockState());
            set(low.pos.above(2), Blocks.AIR.defaultBlockState());
            Device high = make(Machine.ELEVATOR, 0, 310 - lab.getY(), 0, 100);
            stand.accept(high);
            PowerCheats.ride(grid(), player(), high, false);
            expect(Compat.feet(player()) == low.pos.getY() + 1 && high.energy == 90, "373 blocks down for 10 E");
            PowerCheats.ride(grid(), player(), low, true);
            expect(Compat.feet(player()) == 311 && low.energy == 90, "and up");
            for (Device floor : new Device[] {low, high}) {
                PowerCheats.remove(grid(), level(), floor.pos);
                set(floor.pos, Blocks.AIR.defaultBlockState());
            }
        });
    }

    /** Only somebody who stands on it travels. */
    private void riding() throws Exception {
        Entity[] pig = new Entity[1];
        doNow(() -> {
            make(Machine.ELEVATOR, 0, 0, 0, 100);
            make(Machine.ELEVATOR, 0, 5, 0, 100);
            pig[0] = net.minecraft.world.entity.EntityTypes.PIG.create(level(), net.minecraft.world.entity.EntitySpawnReason.EVENT);
            pig[0].setPos(lab.getX() + 0.5, lab.getY() + 1, lab.getZ() + 0.5);
            ((net.minecraft.world.entity.Mob) pig[0]).setNoAi(true);
            level().addFreshEntity(pig[0]);
            Compat.teleport(player(), level(), lab.getX() + 0.5, lab.getY() + 1, lab.getZ() + 0.5);
            player().startRiding(pig[0]);
        });
        pause(1500);
        doNow(() -> {
            expect(player().getVehicle() == pig[0] && Math.abs(pig[0].getY() - lab.getY() - 1) < 0.1 && device(lab).energy == 100, "a pig on an elevator stays where it is, at " + pig[0].getY());
            player().stopRiding();
        });
    }

    private void lights() throws Exception {
        List<Device> lights = new ArrayList<>();
        BlockPos middle = lab.offset(0, 0, 0);
        onServer(() -> {
            make(Machine.MEDIUM_BATTERY, -7, 0, 0, 100_000);
            for (int x = -6; x <= 6; x++) {
                make(Machine.CONDUIT, x, 0, 0, 0);
            }
            Machine[] kinds = {Machine.LAMP, Machine.STREET_LIGHT, Machine.DOUBLE_STREET_LIGHT, Machine.PARK_LIGHT};
            for (int i = 0; i < 4; i++) {
                lights.add(make(kinds[i], i * 4 - 6, 1, 0, 0));
            }
            return null;
        });
        long[] costs = {1, 3, 6, 2};
        doNow(() -> {
            seconds(1);
            for (int i = 0; i < 4; i++) {
                same(i == 0, lit(lights.get(i)), lights.get(i).machine.id + " by day");
            }
        });
        console("weather thunder");
        pause(7000);
        doNow(() -> {
            seconds(1);
            System.out.println("PLAYTEST street lights in a thunderstorm at noon: " + lit(lights.get(1)) + ", bright: " + PowerCheats.isBright(level()));
        });
        console("weather clear");
        console("time set midnight");
        pause(7000);
        doNow(() -> {
            seconds(1);
            for (int i = 0; i < 4; i++) {
                Device light = lights.get(i);
                expect(lit(light) && light.spent == costs[i], light.machine.id + " at night takes " + light.spent);
                if (i > 0) {
                    BlockPos top = light.pos.above(i == 3 ? 4 : 7);
                    expect(level().getBlockState(top).getBlock() == PowerCheats.pole(light.machine) && level().getBlockState(top).getValue(BlockStateProperties.LIT),
                        "the lamp of " + light.machine.id + " is " + level().getBlockState(top));
                }
            }
            // Half of the street is cut off
            set(middle, Blocks.AIR.defaultBlockState());
            seconds(1);
            expect(lit(lights.get(0)) && lit(lights.get(1)) && !lit(lights.get(2)) && !lit(lights.get(3)), "only the first half shines");
            // A hub near the top is not near the bottom
            Device hub = make(Machine.HUB, 12, 13, 0, 0);
            Device battery = make(Machine.SMALL_BATTERY, 12, 14, 0, 1000);
            seconds(1);
            double distance = Math.sqrt(hub.pos.distSqr(lights.get(3).pos));
            same(distance <= 16, lit(lights.get(3)), "a hub " + distance + " blocks from the bottom of a park light");
            expect(battery.energy < 1000, "a light is powered by the hub");
        });
        console("time set noon");
        pause(1500);
        doNow(() -> {
            seconds(1);
            expect(!lit(lights.get(1)) && lit(lights.get(0)), "the morning switches street lights off");
            nether().getChunk(lab);
            place(nether(), lab, Machine.PARK_LIGHT);
            place(nether(), lab.below(), Machine.SMALL_BATTERY);
            Device light = grid().at(nether(), lab);
            grid().at(nether(), lab.below()).energy = 1000;
            seconds(2);
            expect(light.isActive(), "in the Nether they always shine");
        });
    }

    private void machineWindows() throws Exception {
        List<BlockPos> places = new ArrayList<>();
        tidy = true;
        doNow(() -> {
            int i = 0;
            for (Machine machine : Machine.values()) {
                if (machine.hasMenu() && !machine.isWorker() && machine != Machine.STORAGE) {
                    places.add(place(machine, i % 8 * 3 - 12, i / 8 * -2, 0, machine.capacity / 2));
                    i++;
                }
            }
            seconds(1);
        });
        for (BlockPos pos : places) {
            Machine machine = onServer(() -> device(pos).machine);
            openMachine(pos);
            same(machine.title, title(), "the title");
            pause(1200);
            screenshot("machine-" + machine.id);
            onServer(() -> {
                net.minecraft.world.inventory.AbstractContainerMenu menu = player().containerMenu;
                Compat.inventory(player()).clearContent(); // also what the machines before this one dropped
                Compat.inventory(player()).setItem(9, new ItemStack(Items.DIAMOND, 3));
                Device device = device(pos);
                boolean enabled = device.enabled;
                String choice = device.choice;
                for (ContainerInput type : ContainerInput.values()) {
                    for (int slot = -999; slot < menu.slots.size(); slot = slot < -1 ? -1 : slot + 1) {
                        if (slot != 47) {
                            for (int button = 0; button < 2; button++) {
                                if (player().containerMenu == menu) {
                                    menu.clicked(slot, button, type, player());
                                }
                            }
                        }
                    }
                }
                expect(menu.getCarried().isEmpty(), "nothing hangs on the mouse in the window of " + machine.id);
                same(3, count(Compat.inventory(player()), Items.DIAMOND), "diamonds after all clicks in " + machine.id);
                // A teleporter gives a remote control for the way back
                same(machine == Machine.TELEPORTER ? 4 : 3, count(Compat.inventory(player())), "nothing was taken out of " + machine.id);
                device.enabled = enabled;
                device.choice = choice;
                // Broken while its window is open
                player().gameMode.destroyBlock(pos);
                if (player().containerMenu == menu) {
                    for (int slot : new int[] {4, 9, 20, 22, 24, 27, 40, 49, 51, 53, 54}) {
                        menu.clicked(slot, 0, ContainerInput.PICKUP, player());
                    }
                    menu.broadcastChanges();
                }
                expect(device(pos) == null, "a broken " + machine.id + " does not come back");
                Compat.inventory(player()).clearContent();
                dropped();
                return null;
            });
            close();
        }
        tidy = false;
        // Why nothing works
        fresh();
        doNow(() -> {
            for (Machine machine : Machine.values()) {
                if (machine.isPlant()) {
                    Device device = make(machine, 0, -5, 0, 0);
                    set(lab, Blocks.STONE.defaultBlockState());
                    seconds(1);
                    expect(!PowerGrid.state(device).isEmpty(), machine.id + " says why it makes nothing");
                    PowerCheats.remove(grid(), level(), device.pos);
                    set(device.pos, Blocks.AIR.defaultBlockState());
                }
            }
        });
        // Two pages of a control screen, with a long name in it
        fresh();
        BlockPos screen = onServer(() -> {
            BlockPos pos = place(Machine.SCREEN, 0, 0, 0, 0);
            for (int i = 0; i < 40; i++) {
                make(Machine.LAMP, i % 10 - 5, 1, i / 10, 0);
            }
            make(Machine.SMALL_BATTERY, -1, 0, 0, 9000);
            grid().rename(device(lab.above()), "W".repeat(60));
            return pos;
        });
        pause(1500);
        openMachine(screen);
        pause(1200);
        screenshot("machine-screen-page1");
        click(53, 0, "PICKUP");
        pause(300);
        screenshot("machine-screen-page2");
        int lamps = onServer(() -> {
            int found = 0;
            for (int slot = 9; slot < 45; slot++) {
                found += player().containerMenu.getSlot(slot).getItem().getItem() == PowerItems.item(Machine.LAMP) ? 1 : 0;
            }
            return found;
        });
        same(4 + 0, lamps, "lamps on the second page");
        close();
        openMachine(lab.above());
        pause(300);
        same("W".repeat(30), title(), "a long name");
        screenshot("machine-long-name");
        close();
    }

    private void blueprints() throws Exception {
        clear();
        earn(100_000_00L);
        // Too little money
        long money = balance();
        onServer(() -> BetterMinecraftMod.economy(server()).pay(player().getUUID(), money - 10_00, "Test", "paper"));
        open("shop");
        click(25, 0, "PICKUP");
        click(19, 0, "PICKUP");
        waitFor("the electricity page", 10, () -> title().equals("Electricity"));
        click(1, 0, "PICKUP");
        boolean known = onServer(() -> grid().hasBlueprint(player().getUUID(), Machine.SMALL_BATTERY));
        click(27 + 9, 0, "PICKUP");
        same(known, onServer(() -> grid().hasBlueprint(player().getUUID(), Machine.SMALL_BATTERY)), "no blueprint without money");
        same(10_00L, balance(), "and nothing is paid");
        earn(100_000_00L);
        long before = balance();
        click(27 + 9, 0, "PICKUP");
        same(before - Machine.SMALL_BATTERY.cents, balance(), "the blueprint");
        // One material is one short, or lies in the off-hand
        put(9, new ItemStack(Items.IRON_INGOT, 16));
        put(10, new ItemStack(Items.REDSTONE_BLOCK, 4));
        put(11, new ItemStack(Items.GOLD_INGOT, 3));
        put(40, new ItemStack(Items.GOLD_INGOT, 1));
        click(27 + 9, 0, "PICKUP");
        same(0, count(PowerItems.item(Machine.SMALL_BATTERY)), "nothing is built with too little");
        expect(count(Items.IRON_INGOT) == 16 && count(Items.GOLD_INGOT) == 3, "and nothing is used up");
        int columns = onServer(() -> {
            extra().buy();
            extra().setItem(0, new ItemStack(Items.GOLD_INGOT, 5));
            return extra().columns();
        });
        click(27 + 9, 0, "PICKUP");
        expect(columns > 0 && count(PowerItems.item(Machine.SMALL_BATTERY)) == 0 && onServer(() -> extra().getItem(0).getCount()) == 5, "extra slots do not count for building");
        // A stack that is not plain does not count, a full inventory builds nothing
        put(12, named(new ItemStack(Items.GOLD_INGOT, 5)));
        click(27 + 9, 0, "PICKUP");
        same(0, count(PowerItems.item(Machine.SMALL_BATTERY)), "named gold is not used");
        put(11, new ItemStack(Items.GOLD_INGOT, 8));
        put(12, ItemStack.EMPTY);
        put(9, new ItemStack(Items.IRON_INGOT, 64));
        put(10, new ItemStack(Items.REDSTONE_BLOCK, 64));
        onServer(() -> {
            for (int i = 0; i < 36; i++) {
                if (Compat.inventory(player()).getItem(i).isEmpty()) {
                    Compat.inventory(player()).setItem(i, new ItemStack(Items.DIRT, 64));
                }
            }
            return null;
        });
        click(27 + 9, 0, "PICKUP");
        expect(count(Items.IRON_INGOT) == 64 && count(PowerItems.item(Machine.SMALL_BATTERY)) == 0, "a full inventory loses nothing");
        put(20, ItemStack.EMPTY);
        put(21, ItemStack.EMPTY);
        click(27 + 9, 0, "PICKUP");
        click(27 + 9, 0, "PICKUP");
        click(27 + 9, 0, "PICKUP");
        expect(count(PowerItems.item(Machine.SMALL_BATTERY)) == 2 && count(Items.IRON_INGOT) == 32 && count(Items.GOLD_INGOT) == 0 && count(Items.REDSTONE_BLOCK) == 56,
            "two are built from materials for two");
        same(before - Machine.SMALL_BATTERY.cents, balance(), "without paying again");
        close();
        onServer(() -> {
            Compat.inventory(player()).setItem(40, ItemStack.EMPTY);
            return null;
        });
    }
}
