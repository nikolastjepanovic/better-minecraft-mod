package betterminecraft;

import betterminecraft.furniture.Art;
import betterminecraft.power.Device;
import betterminecraft.power.Machine;
import betterminecraft.power.PowerItems;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** Fire, water, explosions, pistons and hoppers, other dimensions, death and creative mode. */
final class WorldPlay extends MorePlay {
    /** Blocks between two pieces, and pieces in a row. */
    private static final int SPACE = 4;
    private static final int ROW = 21;
    /** Free height that is looked after above every piece. */
    private static final int HIGH = 9;
    private static final long ENERGY = 1000;

    /** Everything that went wrong. The parts go on, so that one game shows all of it. */
    private final List<String> problems = new ArrayList<>();
    /** Every block that can be held, and the first corner of the field on which they stand. */
    private final List<BlockItem> all = new ArrayList<>();
    private ServerLevel level;
    private BlockPos corner;

    @Override
    void play(String part) throws Exception {
        boolean everything = part.equals("all");
        if (everything || part.equals("elements")) {
            prepare();
            blocks();
            step("containers", this::containers);
            step("parts", this::parts);
            step("paintings", this::pictures);
            step("seats", this::seatsTest);
            step("pipes", this::pipes);
            step("items", this::items);
            step("weather", this::weather);
            step("deaths", this::deaths);
            step("switching", this::modes);
            step("shots", this::shots);
            step("corners", this::corners);
            finishPart(part);
        }
        if (everything || part.equals("elements2")) {
            prepare();
            step("blasts", () -> blasts("creeper", "end crystal", "tnt", "tnt minecart", "respawn anchor"));
            step("wither", this::witherFight);
            step("lost", this::lostThings);
            step("clones", this::clones);
            step("sponges", this::sponges);
            step("locks", this::locks);
            step("wind", () -> wind("the overworld"));
            step("friends", this::friends);
            step("drones", this::droneTrips);
            step("old", this::oldChunks);
            step("beds", () -> {
                travel("the_nether", 200);
                blasts("bed");
                wind("the_nether");
            });
            step("dragon", () -> {
                travel("the_end", 200);
                dragonFlight();
            });
            travel("overworld", 200);
            finishPart(part);
        }
        if (everything || part.equals("dimensions")) {
            prepare();
            step("vehicles", this::vehicleTest);
            dimensions();
            finishPart(part);
        }
    }

    private interface Step {
        void run() throws Exception;
    }

    /** Goes on after a problem. PLAYTEST_STEPS can name the only ones to play. */
    private void step(String name, Step step) throws Exception {
        String only = System.getenv().getOrDefault("PLAYTEST_STEPS", "");
        if (!only.isEmpty() && !Arrays.asList(only.split(",")).contains(name)) {
            return;
        }
        long start = System.nanoTime();
        try {
            step.run();
        } catch (Throwable e) {
            e.printStackTrace(System.out);
            expect(false, name + " stopped: " + e);
        }
        System.out.println("PLAYTEST step " + name + " took " + (System.nanoTime() - start) / 1_000_000 + " ms");
    }

    private void expect(boolean right, String what) {
        if (!right) {
            problems.add(what);
            System.out.println("PLAYTEST problem: " + what);
        }
    }

    private void finishPart(String part) {
        check(problems.isEmpty(), problems.size() + " problems in " + part + ": " + String.join("; ", problems));
    }

    // --- the field

    private void prepare() throws Exception {
        problems.clear();
        all.clear();
        for (String rule : new String[] {"advance_time false", "advance_weather false", "spawn_mobs false", "send_command_feedback false", "random_tick_speed 0"}) {
            console("gamerule minecraft:" + rule);
        }
        console("time set noon");
        console("weather clear");
        for (Block block : BuiltInRegistries.BLOCK) {
            if (Compat.id(block).startsWith("bmm:") && block.asItem() instanceof BlockItem item) {
                all.add(item);
            }
        }
        System.out.println("PLAYTEST blocks of the mod: " + all.size());
        check(all.size() > 400, "all blocks are found, " + all.size());
        onServer(() -> {
            level = (ServerLevel) Compat.level(player());
            lab = new BlockPos(position().getX(), 200, position().getZ());
            corner = lab.offset(-SPACE * ROW / 2, 0, -SPACE * ROW / 2);
            return null;
        });
        floor();
        rest();
        onServer(() -> {
            Compat.abilities(player()).mayfly = true;
            Compat.abilities(player()).flying = true;
            player().onUpdateAbilities();
            return null;
        });
        clear();
        pause(3000);
    }

    private void floor() throws Exception {
        onServer(() -> {
            for (BlockPos pos : BlockPos.betweenClosed(corner.offset(-2, -1, -2), corner.offset(SPACE * ROW, -1, SPACE * ROW))) {
                level.setBlock(pos, Blocks.SMOOTH_STONE.defaultBlockState(), 2 | 16);
            }
            return null;
        });
    }

    private BlockPos cell(int index) {
        return corner.offset(index % ROW * SPACE, 0, index / ROW * SPACE);
    }

    private AABB field() {
        return new AABB(corner.getX() - 16, level.getMinY() - 8, corner.getZ() - 16, corner.getX() + SPACE * ROW + 16, level.getMaxY() + 20, corner.getZ() + SPACE * ROW + 16);
    }

    /** Takes everything off the field, without drops. */
    private void sweep() throws Exception {
        onServer(() -> {
            for (Device device : devices()) {
                remove(device.pos);
            }
            for (BlockPos pos : BlockPos.betweenClosed(corner.offset(-3, 0, -3), corner.offset(SPACE * ROW, HIGH + 1, SPACE * ROW))) {
                if (!level.getBlockState(pos).isAir()) {
                    level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2 | 16 | Block.UPDATE_SKIP_BLOCK_ENTITY_SIDEEFFECTS);
                }
            }
            collect();
            return null;
        });
    }

    @SuppressWarnings("unchecked")
    private List<Device> devices() {
        try {
            java.lang.reflect.Method method = grid().getClass().getDeclaredMethod("devices", Level.class);
            method.setAccessible(true);
            return new ArrayList<>((Collection<Device>) method.invoke(grid(), level));
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    private void remove(BlockPos pos) {
        try {
            java.lang.reflect.Method method = grid().getClass().getDeclaredMethod("remove", Level.class, BlockPos.class, double.class, boolean.class);
            method.setAccessible(true);
            method.invoke(grid(), level, pos, 0.0, false);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    /** Picks up everything that lies around, on the server. */
    private List<ItemStack> collect() {
        List<ItemStack> found = new ArrayList<>();
        for (ItemEntity entity : level.getEntitiesOfClass(ItemEntity.class, field())) {
            boolean ours = entity.getY() > corner.getY() - 80 || Compat.id(entity.getItem().getItem()).startsWith("bmm:");
            if (!entity.getItem().isEmpty() && ours && !entity.getItem().is(Items.SMOOTH_STONE)) { // flowers on the ground below, and the floor
                found.add(entity.getItem().copy());
            }
            entity.discard();
        }
        return found;
    }

    private static Map<String, Integer> tally(List<ItemStack> stacks) {
        Map<String, Integer> tally = new TreeMap<>();
        stacks.forEach(stack -> tally.merge(Compat.id(stack.getItem()), stack.getCount(), Integer::sum));
        return tally;
    }

    private static Machine machine(Item item) {
        return Machine.byId(Compat.id(item).replace("bmm:", ""));
    }

    private static ItemStack fresh(BlockItem item) {
        Machine machine = machine(item);
        return machine == null ? new ItemStack(item) : PowerItems.create(machine, Math.min(ENERGY, machine.capacity));
    }

    /** What a player does with an item in the hand and a click on the top of a block. */
    private net.minecraft.world.InteractionResult click(ItemStack stack, BlockPos on, Direction side) {
        Compat.inventory(player()).setSelectedSlot(0);
        Compat.inventory(player()).setItem(0, stack);
        Vec3 at = Compat.center(on).add(side.getStepX() * 0.5, side.getStepY() * 0.5, side.getStepZ() * 0.5);
        return player().gameMode.useItemOn(player(), level, stack, InteractionHand.MAIN_HAND, new BlockHitResult(at, side, on, false));
    }

    /** Puts every block on the field as a player would, and says which ones do not stand there afterwards. */
    private void fill(String when, int y) {
        List<String> missing = new ArrayList<>();
        for (int i = 0; i < all.size(); i++) {
            BlockPos pos = cell(i).above(y);
            click(fresh(all.get(i)), pos.below(), Direction.UP);
            if (level.getBlockState(pos).getBlock() != all.get(i).getBlock()) {
                missing.add(name(i));
            }
        }
        expect(missing.isEmpty(), when + ": cannot be placed: " + shorten(missing));
    }

    private String name(int i) {
        return Compat.id(all.get(i)).replace("bmm:", "");
    }

    private static String shorten(Collection<String> names) {
        return names.size() + " " + (names.size() > 14 ? new ArrayList<>(names).subList(0, 14) + "..." : names.toString());
    }

    /** Puts a diamond into everything that holds something. */
    private int load() {
        int loaded = 0;
        for (int i = 0; i < all.size(); i++) {
            if (level.getBlockEntity(cell(i)) instanceof Container container) {
                container.setItem(container.getContainerSize() - 1, new ItemStack(Items.DIAMOND));
                loaded++;
            }
            Device device = grid().at(level, cell(i));
            if (device != null && device.machine == Machine.MINER) {
                device.out.put("diamond", 100);
                loaded += 100;
            }
        }
        return loaded;
    }

    /** Everything of the mod that still stands somewhere, invisible light as well, except these. */
    private List<String> standing(boolean expected) {
        List<String> found = new ArrayList<>();
        Map<BlockPos, Integer> cells = new HashMap<>();
        for (int i = 0; i < all.size(); i++) {
            cells.put(cell(i), i);
        }
        for (BlockPos pos : BlockPos.betweenClosed(corner.offset(-3, 0, -3), corner.offset(SPACE * ROW, HIGH + 1, SPACE * ROW))) {
            BlockState state = level.getBlockState(pos);
            if (Compat.id(state.getBlock()).startsWith("bmm:") || state.is(Blocks.LIGHT)) {
                Integer i = cells.get(pos);
                if (!expected || i == null && !Compat.id(state.getBlock()).endsWith("_pole") && !state.is(Blocks.LIGHT)) {
                    found.add(Compat.id(state.getBlock()) + "@" + pos.subtract(corner).toShortString());
                }
            }
        }
        if (expected) {
            for (int i = 0; i < all.size(); i++) {
                if (level.getBlockState(cell(i)).getBlock() != all.get(i).getBlock()) {
                    found.add("no " + name(i));
                }
            }
        }
        return found;
    }

    /** Compares what came out with one of each, and this many diamonds. */
    private void compare(String when, List<ItemStack> found, int each, int diamonds, double energy) {
        Map<String, Integer> tally = tally(found);
        List<String> wrong = new ArrayList<>();
        for (BlockItem item : all) {
            int count = tally.getOrDefault(Compat.id(item), 0);
            tally.remove(Compat.id(item));
            if (count != each) {
                wrong.add(count + " x " + Compat.id(item).replace("bmm:", ""));
            }
        }
        expect(wrong.isEmpty(), when + ": not " + each + " of each: " + shorten(wrong));
        int stones = tally.getOrDefault("minecraft:diamond", 0);
        tally.remove("minecraft:diamond");
        expect(stones == diamonds, when + ": contents: " + stones + " instead of " + diamonds);
        tally.remove("minecraft:cobblestone"); // of lava and water
        expect(tally.isEmpty(), when + ": also drops " + tally);
        for (ItemStack stack : found) {
            Machine machine = machine(stack.getItem());
            if (machine != null && PowerItems.energy(stack) != (long) (Math.min(ENERGY, machine.capacity) * energy)) {
                expect(false, when + ": " + machine.id + " comes back with " + PowerItems.energy(stack) + " E");
            }
        }
    }

    /** No machine may be left in the file, and no block on the field. */
    private void nothingLeft(String when) {
        List<Device> left = devices();
        expect(left.isEmpty(), when + ": machines left in the list: " + shorten(left.stream().map(device -> device.machine.id).toList()));
        List<String> blocks = standing(false);
        expect(blocks.isEmpty(), when + ": blocks left: " + shorten(blocks));
    }

    private void mode(GameType type) throws Exception {
        onServer(() -> {
            player().setGameMode(type);
            Compat.abilities(player()).mayfly = true;
            Compat.abilities(player()).flying = true;
            Compat.abilities(player()).invulnerable = true;
            player().onUpdateAbilities();
            return null;
        });
        pause(100);
    }

    // --- all blocks

    private void blocks() throws Exception {
        step("hand", () -> {
            Item[] tools = {Items.AIR, Items.WOODEN_SWORD, Items.NETHERITE_PICKAXE};
            for (Item tool : tools) {
                String when = "broken with " + Compat.id(tool);
                sweep();
                onServer(() -> {
                    fill(when, 0);
                    int machines = (int) all.stream().filter(item -> machine(item) != null).count();
                    expect(devices().size() == machines, when + ": " + devices().size() + " machines in the list instead of " + machines);
                    return null;
                });
                pause(300);
                if (tool == Items.AIR) {
                    sameOnBothSides(when);
                }
                onServer(() -> {
                    sweepDevicesEnergy();
                    int diamonds = load();
                    for (int i = 0; i < all.size(); i++) {
                        ItemStack held = new ItemStack(tool);
                        if (tool == Items.NETHERITE_PICKAXE) {
                            held.enchant(level.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT)
                                .getOrThrow(net.minecraft.world.item.enchantment.Enchantments.SILK_TOUCH), 1);
                        }
                        Compat.inventory(player()).setItem(0, held);
                        expect(player().gameMode.destroyBlock(cell(i)), when + ": does not break: " + name(i));
                    }
                    compare(when, collect(), 1, diamonds, 1);
                    nothingLeft(when);
                    return null;
                });
                pause(2200);
                onServer(() -> {
                    expect(tally(collect()).isEmpty(), when + ": more drops later");
                    return null;
                });
            }
        });
        step("creative", () -> {
            sweep();
            mode(GameType.CREATIVE);
            onServer(() -> {
                fill("creative", 0);
                ItemStack held = Compat.inventory(player()).getItem(0);
                expect(held.getCount() == 1, "creative: the item stays in the hand");
                Compat.inventory(player()).setItem(0, ItemStack.EMPTY);
                for (int i = 0; i < all.size(); i++) {
                    player().gameMode.destroyBlock(cell(i));
                }
                expect(tally(collect()).isEmpty(), "creative: drops something");
                nothingLeft("creative");
                return null;
            });
            pause(2200);
            onServer(() -> {
                Map<String, Integer> later = tally(collect());
                expect(later.isEmpty(), "creative: drops later: " + later);
                return null;
            });
            mode(GameType.SURVIVAL);
        });
        step("modes", () -> {
            for (GameType type : new GameType[] {GameType.ADVENTURE, GameType.SPECTATOR}) {
                sweep();
                mode(type);
                onServer(() -> {
                    List<String> placed = new ArrayList<>();
                    for (int i = 0; i < all.size(); i++) {
                        ItemStack stack = fresh(all.get(i));
                        click(stack, cell(i).below(), Direction.UP);
                        if (!level.getBlockState(cell(i)).isAir() || stack.getCount() != 1) {
                            placed.add(name(i));
                        }
                    }
                    expect(placed.isEmpty(), type + " can place " + shorten(placed));
                    return null;
                });
                mode(GameType.SURVIVAL);
                sweep();
                onServer(() -> {
                    fill("before " + type, 0);
                    return null;
                });
                mode(type);
                onServer(() -> {
                    List<String> broken = new ArrayList<>();
                    List<String> changed = new ArrayList<>();
                    for (int i = 0; i < all.size(); i++) {
                        BlockState before = level.getBlockState(cell(i));
                        click(ItemStack.EMPTY, cell(i), Direction.UP);
                        player().closeContainer();
                        player().stopRiding();
                        if (level.getBlockState(cell(i)) != before) {
                            changed.add(name(i));
                        }
                        player().gameMode.destroyBlock(cell(i));
                        if (level.getBlockState(cell(i)).getBlock() != all.get(i).getBlock()) {
                            broken.add(name(i));
                        }
                    }
                    expect(broken.isEmpty(), type + " can break " + shorten(broken));
                    expect(type != GameType.SPECTATOR || changed.isEmpty(), "a spectator changes " + shorten(changed));
                    expect(collect().isEmpty(), type + " gets drops");
                    return null;
                });
                mode(GameType.SURVIVAL);
            }
        });
        step("fire", () -> {
            for (boolean soul : new boolean[] {false, true}) {
                String when = soul ? "soul fire" : "fire";
                sweep();
                floor();
                onServer(() -> {
                    fill(when, 0);
                    for (int i = 0; i < all.size(); i++) {
                        for (Direction side : Direction.Plane.HORIZONTAL) {
                            BlockPos pos = cell(i).relative(side);
                            if (level.getBlockState(pos).isAir()) {
                                level.setBlock(pos.below(), (soul ? Blocks.SOUL_SAND : Blocks.NETHERRACK).defaultBlockState(), 2);
                                level.setBlock(pos, net.minecraft.world.level.block.BaseFireBlock.getState(level, pos), 3);
                            }
                        }
                    }
                    for (int time = 0; time < 40; time++) {
                        for (int i = 0; i < all.size(); i++) {
                            for (Direction side : Direction.Plane.HORIZONTAL) {
                                BlockPos pos = cell(i).relative(side);
                                if (level.getBlockState(pos).is(Blocks.FIRE)) {
                                    level.getBlockState(pos).tick(level, pos, level.getRandom());
                                }
                            }
                        }
                    }
                    expect(standing(true).isEmpty(), when + " burns " + shorten(standing(true)));
                    expect(tally(collect()).isEmpty(), when + ": something fell out");
                    List<String> lit = new ArrayList<>();
                    for (int i = 0; i < all.size(); i++) {
                        ItemStack flint = new ItemStack(Items.FLINT_AND_STEEL);
                        player().setShiftKeyDown(true);
                        click(flint, cell(i), Direction.UP);
                        player().setShiftKeyDown(false);
                        if (level.getBlockState(cell(i).above()).is(Blocks.FIRE)) {
                            lit.add(name(i));
                        }
                    }
                    System.out.println("PLAYTEST fire can stand on " + shorten(lit));
                    expect(standing(true).isEmpty(), "flint and steel changes " + shorten(standing(true)));
                    return null;
                });
                pause(2500);
                onServer(() -> {
                    expect(standing(true).isEmpty(), when + " burns later " + shorten(standing(true)));
                    expect(devices().size() == Machine.values().length, when + ": machines in the list: " + devices().size());
                    return null;
                });
            }
            sweep();
            floor();
        });
        for (Block fluid : new Block[] {Blocks.WATER, Blocks.LAVA}) {
            String when = Compat.id(fluid).replace("minecraft:", "");
            step(when, () -> {
                sweep();
                TreeSet<String> ignited = new TreeSet<>();
                onServer(() -> {
                    fill(when, 0);
                    load();
                    for (int i = 0; i < all.size(); i++) {
                        level.setBlock(cell(i).offset(1, 0, 0), fluid.defaultBlockState(), 3);
                        if (level.getBlockState(cell(i).above()).isAir()) {
                            level.setBlock(cell(i).above(2), fluid.defaultBlockState(), 3);
                        }
                        if (level.getBlockState(cell(i)).ignitedByLava()) {
                            ignited.add(name(i));
                        }
                    }
                    return null;
                });
                pause(fluid == Blocks.LAVA ? 6000 : 3000);
                onServer(() -> {
                    if (fluid == Blocks.LAVA) {
                        for (int time = 0; time < 30; time++) {
                            for (int i = 0; i < all.size(); i++) {
                                BlockPos pos = cell(i).offset(1, 0, 0);
                                level.getBlockState(pos).randomTick(level, pos, level.getRandom());
                            }
                        }
                    }
                    expect(standing(true).isEmpty(), when + " takes away " + shorten(standing(true)));
                    expect(tally(collect()).isEmpty(), when + ": something fell out");
                    expect(devices().size() == Machine.values().length, when + ": machines in the list: " + devices().size());
                    System.out.println("PLAYTEST ignited by lava: " + shorten(ignited));
                    return null;
                });
                sameOnBothSides(when);
                if (fluid == Blocks.WATER) {
                    // Into the water, and out again
                    sweep();
                    onServer(() -> {
                        for (int i = 0; i < all.size(); i++) {
                            level.setBlock(cell(i), Blocks.WATER.defaultBlockState(), 2 | 16);
                            click(fresh(all.get(i)), cell(i).below(), Direction.UP);
                        }
                        expect(standing(true).isEmpty(), "cannot be placed in water: " + shorten(standing(true)));
                        List<String> wet = new ArrayList<>();
                        for (int i = 0; i < all.size(); i++) {
                            if (!level.getFluidState(cell(i)).isEmpty()) {
                                wet.add(name(i));
                            }
                            click(new ItemStack(Items.WATER_BUCKET), cell(i), Direction.UP);
                            player().closeContainer();
                            player().stopRiding();
                        }
                        System.out.println("PLAYTEST waterlogged: " + shorten(wet));
                        collect();
                        for (int i = 0; i < all.size(); i++) {
                            player().gameMode.destroyBlock(cell(i));
                        }
                        compare("broken in water", collect(), 1, 0, 1);
                        nothingLeft("broken in water");
                        return null;
                    });
                }
                sweep();
            });
        }
        for (Level.ExplosionInteraction kind : new Level.ExplosionInteraction[] {Level.ExplosionInteraction.TNT, Level.ExplosionInteraction.MOB, Level.ExplosionInteraction.BLOCK}) {
            step("explosion-" + kind.name().toLowerCase(java.util.Locale.ROOT), () -> {
                String when = "explosion by " + kind;
                sweep();
                List<ItemStack> found = new ArrayList<>();
                int diamonds = onServer(() -> {
                    fill(when, 0);
                    int loaded = load();
                    for (int i = 0; i < all.size(); i++) {
                        Vec3 at = Compat.center(cell(i)).add(0, 0.8, 0);
                        if (level.getBlockState(cell(i)).getBlock() == all.get(i).getBlock()) {
                            level.explode(null, at.x, at.y, at.z, 4, kind);
                        }
                        found.addAll(collect());
                    }
                    return loaded;
                });
                pause(2500);
                onServer(() -> {
                    found.addAll(collect());
                    if (kind == Level.ExplosionInteraction.TNT) {
                        compare(when, found, 1, diamonds, 0.5);
                    } else { // like every block of the game, some are lost
                        Map<String, Integer> tally = tally(found);
                        for (BlockItem item : all) {
                            int count = tally.getOrDefault(Compat.id(item), 0);
                            expect(count == 1 || count == 0 && machine(item) == null, when + ": " + count + " x " + Compat.id(item));
                        }
                        System.out.println("PLAYTEST " + when + " leaves " + tally.keySet().stream().filter(id -> id.startsWith("bmm:")).count() + " of " + all.size()
                            + ", diamonds " + tally.get("minecraft:diamond") + " of " + diamonds);
                    }
                    nothingLeft(when);
                    return null;
                });
                floor();
            });
        }
        step("pistons", () -> {
            sweep();
            Map<Integer, Boolean> pushable = new HashMap<>();
            onServer(() -> {
                fill("pistons", 0);
                for (int i = 0; i < all.size(); i++) {
                    pushable.put(i, net.minecraft.world.level.block.piston.PistonBaseBlock.isPushable(level.getBlockState(cell(i)), level, cell(i), Direction.EAST, true, Direction.EAST));
                    level.setBlock(cell(i).west(), Blocks.STICKY_PISTON.defaultBlockState().setValue(BlockStateProperties.FACING, Direction.EAST), 3);
                }
                System.out.println("PLAYTEST a piston moves " + pushable.values().stream().filter(can -> can).count() + " of " + all.size());
                for (int i = 0; i < all.size(); i++) {
                    level.setBlock(cell(i).west().above(), Blocks.REDSTONE_BLOCK.defaultBlockState(), 3);
                }
                return null;
            });
            pause(1500);
            onServer(() -> {
                pushed("pushed", pushable, 1);
                for (int i = 0; i < all.size(); i++) {
                    level.setBlock(cell(i).west().above(), Blocks.AIR.defaultBlockState(), 3);
                }
                return null;
            });
            pause(1500);
            onServer(() -> {
                pushed("pulled back", pushable, 0);
                return null;
            });
            for (Block glue : new Block[] {Blocks.SLIME_BLOCK, Blocks.HONEY_BLOCK}) {
                sweep();
                onServer(() -> {
                    fill("glue", 0);
                    for (int i = 0; i < all.size(); i++) { // the block is only carried along, on the side of the glue
                        level.setBlock(cell(i).north(), glue.defaultBlockState(), 2);
                        level.setBlock(cell(i).north().west(), Blocks.PISTON.defaultBlockState().setValue(BlockStateProperties.FACING, Direction.EAST), 2);
                        level.setBlock(cell(i).north().west().above(), Blocks.REDSTONE_BLOCK.defaultBlockState(), 3);
                    }
                    return null;
                });
                pause(1500);
                onServer(() -> {
                    for (int i = 0; i < all.size(); i++) {
                        int here = level.getBlockState(cell(i)).getBlock() == all.get(i).getBlock() ? 1 : 0;
                        int there = level.getBlockState(cell(i).east()).getBlock() == all.get(i).getBlock() ? 1 : 0;
                        expect(here + there == 1, Compat.id(glue) + ": " + (here + there) + " x " + name(i));
                        expect(machine(all.get(i)) == null || here == 1, Compat.id(glue) + " carries the machine " + name(i));
                    }
                    expect(collect().isEmpty(), Compat.id(glue) + ": something fell out");
                    expect(devices().size() == Machine.values().length, "glue: machines in the list: " + devices().size());
                    return null;
                });
            }
            sweep();
        });
        step("support", () -> {
            sweep();
            onServer(() -> {
                fill("support", 0);
                for (int i = 0; i < all.size(); i++) {
                    level.setBlock(cell(i).below(), Blocks.AIR.defaultBlockState(), 3);
                }
                Map<String, Integer> fallen = tally(collect());
                System.out.println("PLAYTEST fall without ground: " + fallen.size());
                for (BlockItem item : all) {
                    int count = fallen.getOrDefault(Compat.id(item), 0);
                    boolean stands = level.getBlockState(cell(all.indexOf(item))).getBlock() == item.getBlock();
                    expect(count + (stands ? 1 : 0) == 1, "without ground: " + count + " x " + Compat.id(item) + " lie there, stands: " + stands);
                    expect(stands || item.getBlock() instanceof betterminecraft.flag.Flag, Compat.id(item) + " falls without ground");
                }
                return null;
            });
            sweep();
            floor();
            // Sand from above
            onServer(() -> {
                fill("sand", 0);
                for (int i = 0; i < all.size(); i++) {
                    if (level.getBlockState(cell(i).above()).isAir()) {
                        level.addFreshEntity(net.minecraft.world.entity.item.FallingBlockEntity.fall(level, cell(i).above(3), Blocks.SAND.defaultBlockState()));
                    }
                }
                return null;
            });
            pause(3000);
            onServer(() -> {
                expect(standing(true).isEmpty(), "sand destroys " + shorten(standing(true)));
                Map<String, Integer> lying = tally(collect());
                int sand = lying.getOrDefault("minecraft:sand", 0);
                int thrown = 0;
                for (int i = 0; i < all.size(); i++) {
                    thrown += Compat.id(level.getBlockState(cell(i).above()).getBlock()).endsWith("_pole") ? 0 : 1;
                    sand += level.getBlockState(cell(i).above()).is(Blocks.SAND) ? 1 : 0;
                }
                expect(sand == thrown, "sand is lost: " + sand + " of " + thrown);
                System.out.println("PLAYTEST sand: " + thrown + " thrown, items " + lying);
                return null;
            });
            sweep();
        });
        step("tools", () -> {
            sweep();
            Item[] tools = {Items.BONE_MEAL, Items.DIAMOND_AXE, Items.DIAMOND_SHOVEL, Items.DIAMOND_HOE, Items.SHEARS, Items.BRUSH, Items.NAME_TAG, Items.HONEYCOMB,
                Items.LEAD, Compat.item("red_dye"), Items.GLOW_INK_SAC, Items.INK_SAC, Items.LAVA_BUCKET, Items.FIRE_CHARGE, Items.POTION, Items.DEBUG_STICK, Items.FIREWORK_ROCKET,
                Items.REDSTONE, Items.TORCH, Items.SCAFFOLDING, Items.ARMOR_STAND, Items.MINECART, Items.WRITTEN_BOOK, Items.COMPASS, Items.ENDER_EYE, Items.WIND_CHARGE};
            onServer(() -> {
                fill("tools", 0);
                return null;
            });
            for (Item tool : tools) {
                onServer(() -> {
                    for (int i = 0; i < all.size(); i++) {
                        ItemStack stack = new ItemStack(tool);
                        if (tool == Items.NAME_TAG) {
                            named(stack);
                        }
                        click(stack, cell(i), Direction.UP);
                        player().closeContainer();
                        player().stopRiding();
                    }
                    List<String> gone = standing(true);
                    expect(gone.isEmpty(), Compat.id(tool) + " takes away " + shorten(gone));
                    level.getEntitiesOfClass(Entity.class, field(), entity -> !(entity instanceof net.minecraft.world.entity.player.Player)).forEach(Entity::discard);
                    for (int i = 0; i < all.size(); i++) { // what was put on top
                        BlockPos above = cell(i).above();
                        if (!Compat.id(level.getBlockState(above).getBlock()).startsWith("bmm:")) {
                            level.setBlock(above, Blocks.AIR.defaultBlockState(), 2 | 16);
                        }
                    }
                    return null;
                });
            }
            sweep();
        });
        step("commands", this::commands);
        step("states", () -> onServer(() -> {
            int states = 0;
            for (Block block : BuiltInRegistries.BLOCK) {
                if (!Compat.id(block).startsWith("bmm:")) {
                    continue;
                }
                for (BlockState state : block.getStateDefinition().getPossibleStates()) {
                    states++;
                    BlockState turned = state;
                    for (int i = 0; i < 4; i++) {
                        turned = turned.rotate(Rotation.CLOCKWISE_90);
                    }
                    boolean right = turned == state && state.rotate(Rotation.CLOCKWISE_180).rotate(Rotation.CLOCKWISE_180) == state;
                    for (Mirror mirror : Mirror.values()) {
                        right &= state.mirror(mirror).mirror(mirror) == state;
                    }
                    // Mirrored on both axes is the same as half a turn
                    right &= state.mirror(Mirror.FRONT_BACK).mirror(Mirror.LEFT_RIGHT) == state.rotate(Rotation.CLOCKWISE_180);
                    if (!right) {
                        expect(false, "turning and mirroring changes " + state);
                        break;
                    }
                }
            }
            System.out.println("PLAYTEST states turned: " + states);
            return null;
        }));
        step("height", this::heights);
    }

    private void heights() throws Exception {
        sweep();
        onServer(() -> {
            int top = level.getMaxY();
            int bottom = level.getMinY();
            for (int y : new int[] {top, bottom}) {
                List<String> refused = new ArrayList<>();
                for (int i = 0; i < all.size(); i++) {
                    BlockPos pos = cell(i).atY(y);
                    BlockState below = level.getBlockState(pos.below());
                    BlockState before = level.getBlockState(pos);
                    level.setBlock(pos, Blocks.WATER.defaultBlockState(), 2 | 16);
                    if (y == top) {
                        level.setBlock(pos.below(), Blocks.STONE.defaultBlockState(), 2 | 16);
                    }
                    ItemStack stack = fresh(all.get(i));
                    click(stack, y == top ? pos.below() : pos, Direction.UP);
                    if (level.getBlockState(pos).getBlock() != all.get(i).getBlock()) {
                        refused.add(name(i));
                        expect(stack.getCount() == 1, name(i) + " is used up at " + y);
                    } else {
                        expect(player().gameMode.destroyBlock(pos), name(i) + " does not break at " + y);
                        int count = tally(collect()).getOrDefault(Compat.id(all.get(i)), 0);
                        expect(count == 1, count + " x " + name(i) + " come back at " + y);
                    }
                    level.setBlock(pos, before, 2 | 16);
                    level.setBlock(pos.below(), below, 2 | 16);
                }
                System.out.println("PLAYTEST refused at " + y + ": " + shorten(refused));
                expect(y != top || refused.contains("shower"), "a shower stands with its head above the world");
            }
            expect(devices().isEmpty(), "height: machines left: " + devices().size());
            return null;
        });
    }

    private void pushed(String when, Map<Integer, Boolean> pushable, int by) {
        for (int i = 0; i < all.size(); i++) {
            boolean moves = pushable.get(i);
            BlockPos wanted = moves ? cell(i).east(by) : cell(i);
            BlockPos other = moves ? cell(i).east(1 - by) : cell(i).east();
            Block block = all.get(i).getBlock();
            expect(level.getBlockState(wanted).getBlock() == block && level.getBlockState(other).getBlock() != block, when + ": " + name(i) + " is not where it belongs");
            expect(!moves || machine(all.get(i)) == null, when + ": the machine " + name(i) + " moves");
        }
        Map<String, Integer> lying = tally(collect());
        expect(lying.isEmpty(), when + ": fell out: " + lying);
        expect(devices().size() == Machine.values().length, when + ": machines in the list: " + devices().size());
    }

    private void sweepDevicesEnergy() {
        for (Device device : devices()) { // what happened in the meantime does not matter
            device.energy = Math.min(ENERGY, device.machine.capacity);
        }
    }

    /** What the player sees is what is there. */
    private void sameOnBothSides(String when) throws Exception {
        settle();
        Map<BlockPos, BlockState> there = onServer(() -> {
            Map<BlockPos, BlockState> states = new HashMap<>();
            for (int i = 0; i < all.size(); i++) {
                for (int y = 0; y <= 1; y++) {
                    states.put(cell(i).above(y), level.getBlockState(cell(i).above(y)));
                }
            }
            return states;
        });
        List<String> wrong = onClient(() -> {
            List<String> different = new ArrayList<>();
            there.forEach((pos, state) -> {
                BlockState shown = client.level.getBlockState(pos);
                if (shown.getBlock() != state.getBlock() && client.level.hasChunkAt(pos)) {
                    different.add(shown + " instead of " + state);
                }
            });
            return different;
        });
        expect(wrong.isEmpty(), when + ": the client shows " + shorten(wrong));
    }

    private void commands() throws Exception {
        sweep();
        BlockPos end = corner.offset(SPACE * ROW - 1, HIGH, SPACE * ROW - 1);
        onServer(() -> {
            fill("commands", 0);
            return null;
        });
        // Every row by itself: more would be too much for one command
        for (int row = 0; row <= all.size() / ROW; row++) {
            int z = corner.getZ() + row * SPACE;
            console0Now("fill " + corner.getX() + " " + corner.getY() + " " + z + " " + end.getX() + " " + corner.getY() + " " + z + " minecraft:air destroy");
        }
        pause(2500);
        onServer(() -> {
            Map<String, Integer> tally = tally(collect());
            for (BlockItem item : all) {
                int count = tally.getOrDefault(Compat.id(item), 0);
                expect(count == 1, "/fill destroy: " + count + " x " + Compat.id(item));
            }
            nothingLeft("/fill destroy");
            return null;
        });
        // A copy, a structure that is turned, and what is left when they are taken away
        sweep();
        onServer(() -> {
            for (int i = 0; i < all.size(); i++) {
                if (i / ROW < ROW / 2) {
                    click(fresh(all.get(i)), cell(i).below(), Direction.UP);
                }
            }
            load();
            net.minecraft.core.Vec3i size = new net.minecraft.core.Vec3i(SPACE * ROW, HIGH, SPACE * (ROW / 2));
            net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate copy =
                net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate.createFromWorld(level, corner, size, "", false, List.of(Blocks.AIR));
            net.minecraft.nbt.CompoundTag tag = copy.save(new net.minecraft.nbt.CompoundTag());
            copy = net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate.load(BuiltInRegistries.BLOCK, tag);
            BlockPos to = corner.offset(0, 0, SPACE * (ROW / 2));
            copy.placeInWorld(level, to, to, new net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings(), level.getRandom(), 2);
            List<String> missing = new ArrayList<>();
            for (int i = 0; i < ROW * (ROW / 2); i++) {
                Block there = level.getBlockState(cell(i).offset(0, 0, SPACE * (ROW / 2))).getBlock();
                if (there != all.get(i).getBlock()) {
                    missing.add(name(i));
                }
            }
            expect(missing.isEmpty(), "missing in the copy: " + shorten(missing));
            // A copied machine works after a click. Taking a copy away must not leave anything, and a player gets it back
            Map<String, String> strange = new TreeMap<>();
            for (int i = 0; i < ROW * (ROW / 2); i++) {
                BlockPos pos = cell(i).offset(0, 0, SPACE * (ROW / 2));
                collect();
                Compat.inventory(player()).setItem(0, ItemStack.EMPTY);
                player().gameMode.destroyBlock(pos);
                Map<String, Integer> tally = tally(collect());
                if (tally.getOrDefault(Compat.id(all.get(i)), 0) != 1) {
                    strange.put(name(i), tally.toString());
                }
            }
            System.out.println("PLAYTEST copies that do not come back: " + strange);
            return null;
        });
        pause(1500);
        onServer(() -> {
            collect();
            return null;
        });
        sweep();
    }

    private void console0Now(String command) throws Exception {
        onServer(() -> {
            console0(command);
            return null;
        });
    }

    // --- hoppers and their like

    private static Block block(String id) {
        return BuiltInRegistries.BLOCK.getValue(Compat.modId(id));
    }

    private void put(BlockPos pos, Block block) {
        level.setBlock(pos, block.defaultBlockState(), 3);
    }

    private static BlockState facing(Block block, Direction side) {
        BlockState state = block.defaultBlockState();
        return state.hasProperty(BlockStateProperties.FACING_HOPPER) ? state.setValue(BlockStateProperties.FACING_HOPPER, side)
            : state.hasProperty(BlockStateProperties.FACING) ? state.setValue(BlockStateProperties.FACING, side) : state.setValue(BlockStateProperties.HORIZONTAL_FACING, side);
    }

    private Container container(BlockPos pos) {
        return level.getBlockEntity(pos) instanceof Container container ? container : null;
    }

    private static int inside(Container container, Item item) {
        int count = 0;
        for (int i = 0; container != null && i < container.getContainerSize(); i++) {
            count += container.getItem(i).is(item) ? container.getItem(i).getCount() : 0;
        }
        return count;
    }

    private void containers() throws Exception {
        sweep();
        String[] ids = {"oak_wardrobe", "warped_wall_cabinet", "fridge"};
        onServer(() -> {
            for (int i = 0; i < ids.length; i++) {
                BlockPos pos = cell(i).above(2);
                level.setBlock(pos.below(2), Blocks.CHEST.defaultBlockState(), 3);
                level.setBlock(pos.below(), facing(Blocks.HOPPER, Direction.DOWN), 3);
                put(pos, block(ids[i]));
                level.setBlock(pos.above(), facing(Blocks.HOPPER, Direction.DOWN), 3);
                container(pos.above()).setItem(0, new ItemStack(Items.COBBLESTONE, 5));
                // From the side: a dropper, a dispenser and a crafter
                BlockPos other = cell(i + 6);
                put(other, block(ids[i]));
                level.setBlock(other.west(), facing(Blocks.DROPPER, Direction.EAST), 3);
                container(other.west()).setItem(0, new ItemStack(Items.EMERALD, 2));
                level.setBlock(other.east(), facing(Blocks.DISPENSER, Direction.WEST), 3);
                container(other.east()).setItem(0, new ItemStack(Items.GOLD_INGOT, 2));
                console0("setblock " + other.getX() + " " + other.getY() + " " + (other.getZ() - 1) + " minecraft:crafter[orientation=south_up]{Items:[{Slot:0b,id:\"minecraft:oak_log\",count:1}]}");
                put(other.north().above(), Blocks.REDSTONE_BLOCK);
                put(other.west().above(), Blocks.REDSTONE_BLOCK);
                put(other.east().above(), Blocks.REDSTONE_BLOCK);
                level.setBlock(other.south(), facing(Blocks.COMPARATOR, Direction.NORTH), 3);
                // A minecart below
                BlockPos third = cell(i + 12).above();
                put(third, block(ids[i]));
                container(third).setItem(53, new ItemStack(Items.DIAMOND, 3));
                put(third.below(), Blocks.RAIL);
                Entity cart = net.minecraft.world.entity.EntityTypes.HOPPER_MINECART.create(level, net.minecraft.world.entity.EntitySpawnReason.EVENT);
                cart.setPos(third.getX() + 0.5, third.getY() - 0.9, third.getZ() + 0.5);
                level.addFreshEntity(cart);
            }
            // The stove: food from above, fuel from the side, the meal below
            BlockPos stove = cell(18).above(2);
            level.setBlock(stove.below(2), Blocks.CHEST.defaultBlockState(), 3);
            level.setBlock(stove.below(), facing(Blocks.HOPPER, Direction.DOWN), 3);
            put(stove, block("stove"));
            level.setBlock(stove.above(), facing(Blocks.HOPPER, Direction.DOWN), 3);
            container(stove.above()).setItem(0, new ItemStack(Items.BEEF, 1));
            level.setBlock(stove.west(), facing(Blocks.HOPPER, Direction.EAST), 3);
            container(stove.west()).setItem(0, new ItemStack(Items.COAL, 1));
            // A machine is no container for them
            int i = 21;
            for (Machine machine : Machine.values()) {
                BlockPos pos = cell(i++);
                click(PowerItems.create(machine, 0), pos.below(), Direction.UP);
                if (level.getBlockState(pos.above()).isAir()) {
                    level.setBlock(pos.above(), facing(Blocks.HOPPER, Direction.DOWN), 3);
                    container(pos.above()).setItem(0, new ItemStack(Items.COAL, 4));
                }
            }
            return null;
        });
        pause(14000);
        onServer(() -> {
            int gold = level.getEntitiesOfClass(ItemEntity.class, field()).stream().filter(item -> item.getItem().is(Items.GOLD_INGOT)).mapToInt(item -> item.getItem().getCount()).sum();
            for (int i = 0; i < ids.length; i++) {
                BlockPos pos = cell(i).above(2);
                expect(inside(container(pos.below(2)), Items.COBBLESTONE) == 5, ids[i] + ": 5 cobblestone went through hoppers, "
                    + inside(container(pos.below(2)), Items.COBBLESTONE) + " arrive");
                BlockPos other = cell(i + 6);
                expect(inside(container(other), Items.EMERALD) == 1 && inside(container(other.west()), Items.EMERALD) == 1, ids[i] + ": a dropper puts one in");
                expect(inside(container(other), Items.OAK_PLANKS) == 4, ids[i] + ": a crafter puts " + inside(container(other), Items.OAK_PLANKS) + " planks in");
                expect(level.getBlockEntity(other.south()) instanceof net.minecraft.world.level.block.entity.ComparatorBlockEntity comparator
                    && comparator.getOutputSignal() > 0, ids[i] + ": a comparator sees the contents");
                gold += inside(container(other.east()), Items.GOLD_INGOT) + inside(container(other), Items.GOLD_INGOT);
                expect(inside(container(cell(i + 12).above()), Items.DIAMOND) == 0, ids[i] + ": a hopper minecart takes things out");
            }
            expect(gold == 2 * ids.length, "dispensers lose nothing: " + gold);
            BlockPos stove = cell(18).above(2);
            expect(inside(container(stove.below(2)), Items.COOKED_BEEF) == 1, "the stove cooks with hoppers: " + inside(container(stove.below(2)), Items.COOKED_BEEF));
            int i = 21;
            for (Machine machine : Machine.values()) {
                Container hopper = container(cell(i++).above());
                expect(hopper == null || inside(hopper, Items.COAL) + tally(collect()).getOrDefault("minecraft:coal", 0) == 4
                    || machine.burnsFuel(), machine.id + ": the hopper on it loses coal, " + inside(hopper, Items.COAL) + " left");
            }
            return null;
        });
        // What has a name keeps it, as a chest does
        sweep();
        onServer(() -> {
            for (String id : new String[] {"oak_wardrobe", "warped_wall_cabinet", "fridge", "stove"}) {
                click(named(new ItemStack(block(id))), cell(0).below(), Direction.UP);
                player().gameMode.destroyBlock(cell(0));
                List<ItemStack> found = collect();
                expect(found.size() == 1 && found.get(0).get(DataComponents.CUSTOM_NAME) != null, id + " keeps its name when it is broken: " + found);
            }
            return null;
        });
        sweep();
        onServer(() -> { // or the hopper minecarts take what the next steps drop
            level.getEntitiesOfClass(net.minecraft.world.entity.vehicle.minecart.MinecartHopper.class, field()).forEach(Entity::discard);
            return null;
        });
    }

    // --- blocks of several parts

    private void parts() throws Exception {
        Machine[] lights = {Machine.STREET_LIGHT, Machine.DOUBLE_STREET_LIGHT, Machine.PARK_LIGHT};
        sweep();
        for (GameType type : new GameType[] {GameType.SURVIVAL, GameType.CREATIVE}) {
            mode(type);
            onServer(() -> {
                for (Machine light : lights) {
                    int height = light == Machine.PARK_LIGHT ? 4 : 7;
                    for (int part = 0; part <= height; part++) {
                        click(PowerItems.create(light, 0), cell(0).below(), Direction.UP);
                        expect(Compat.id(level.getBlockState(cell(0).above(part)).getBlock()).startsWith("bmm:"), light.id + " has a part " + part);
                        ItemStack picked = level.getBlockState(cell(0).above(part)).getCloneItemStack(level, cell(0).above(part), true);
                        expect(picked.is(PowerItems.item(light)), "picking part " + part + " of " + light.id + " gives " + picked);
                        Compat.inventory(player()).setItem(0, ItemStack.EMPTY);
                        player().gameMode.destroyBlock(cell(0).above(part));
                        int count = tally(collect()).getOrDefault("bmm:" + light.id, 0);
                        expect(count == (type == GameType.SURVIVAL ? 1 : 0), type + ": part " + part + " of " + light.id + " gives " + count);
                        nothingLeft(type + " part " + part + " of " + light.id);
                    }
                }
                return null;
            });
            mode(GameType.SURVIVAL);
            pause(1500);
            onServer(() -> {
                expect(collect().isEmpty(), type + ": lights give nothing later");
                return null;
            });
        }
        // Removed by a command, one part at a time
        for (Machine light : lights) {
            onServer(() -> {
                for (int part = 0; part <= 4; part++) {
                    click(PowerItems.create(light, 0), cell(part).below(), Direction.UP);
                    level.setBlock(cell(part).above(part), Blocks.STONE.defaultBlockState(), 3);
                }
                return null;
            });
            pause(1500);
            onServer(() -> {
                int count = tally(collect()).getOrDefault("bmm:" + light.id, 0);
                expect(count == 5, "a stone in each part of " + light.id + " gives " + count + " of 5 back");
                nothingLeft("a stone in " + light.id);
                return null;
            });
            sweep();
        }
        // Something in the way
        onServer(() -> {
            for (Machine light : lights) {
                int height = light == Machine.PARK_LIGHT ? 4 : 7;
                for (int up = 1; up <= height + 1; up++) {
                    level.setBlock(cell(0).above(up), Blocks.STONE.defaultBlockState(), 3);
                    ItemStack stack = PowerItems.create(light, 0);
                    click(stack, cell(0).below(), Direction.UP);
                    boolean stands = !level.getBlockState(cell(0)).isAir();
                    expect(stands == (up > height) && stack.isEmpty() == stands, light.id + " below a stone at " + up + ": " + stands);
                    expect(level.getBlockState(cell(0).above(up)).is(Blocks.STONE), "the stone at " + up + " stays");
                    remove(cell(0));
                    for (int y = 0; y <= HIGH; y++) {
                        level.setBlock(cell(0).above(y), Blocks.AIR.defaultBlockState(), 2 | 16);
                    }
                }
            }
            for (String id : new String[] {"shower"}) {
                level.setBlock(cell(0).above(), Blocks.STONE.defaultBlockState(), 3);
                click(new ItemStack(block(id)), cell(0).below(), Direction.UP);
                expect(level.getBlockState(cell(0)).isAir(), id + " needs two blocks");
                level.setBlock(cell(0).above(), Blocks.AIR.defaultBlockState(), 3);
            }
            level.setBlock(cell(0).east(), Blocks.STONE.defaultBlockState(), 3);
            ItemStack television = new ItemStack(block("tv"));
            click(television, cell(0).below(), Direction.UP);
            expect(level.getBlockState(cell(0)).isAir() && television.getCount() == 1, "the television needs three blocks");
            collect();
            return null;
        });
        sweep();
        // The light on the street, which is made of invisible blocks
        BlockPos light = cell(ROW * 2 + 2);
        BlockPos beam = light.above().relative(Direction.SOUTH, 2);
        onServer(() -> {
            click(PowerItems.create(Machine.STREET_LIGHT, 0), light.below(), Direction.UP);
            click(PowerItems.create(Machine.LARGE_BATTERY, 100_000), light.north().below(), Direction.UP);
            expect(level.getBlockState(light).getValue(BlockStateProperties.HORIZONTAL_FACING) == Direction.SOUTH, "the light looks south");
            return null;
        });
        console("time set midnight");
        waitFor("the street light", 10, () -> onServer(() -> level.getBlockState(beam).is(Blocks.LIGHT)));
        onServer(() -> {
            BlockPos ground = beam.below();
            put(ground, Blocks.STONE);
            // A bucket of water, emptied into the invisible block
            Compat.inventory(player()).setItem(0, new ItemStack(Items.WATER_BUCKET));
            ((net.minecraft.world.item.BucketItem) Items.WATER_BUCKET).emptyContents(player(), level, beam, null);
            expect(level.getFluidState(beam).isSource(), "there is water below the light");
            return null;
        });
        pause(1000);
        console("time set noon");
        pause(2500);
        onServer(() -> {
            expect(!level.getBlockState(light).getValue(BlockStateProperties.LIT), "the light is off");
            expect(level.getFluidState(beam).isSource(), "the water below a street light is still there in the morning, not " + level.getBlockState(beam));
            level.setBlock(beam, Blocks.AIR.defaultBlockState(), 3);
            return null;
        });
        console("time set midnight");
        pause(2500);
        onServer(() -> {
            // Flowing water must not stop at something that nobody sees
            for (int x = -1; x <= 1; x++) { // a ditch as wide as the light
                put(beam.offset(x, -1, 1), Blocks.STONE);
                put(beam.offset(x, -1, 0), Blocks.STONE);
                put(beam.offset(x, -1, 2), Blocks.STONE);
            }
            put(beam.offset(-1, 0, 1), Blocks.STONE);
            put(beam.offset(1, 0, 1), Blocks.STONE);
            put(beam.offset(-1, 0, 0), Blocks.STONE);
            put(beam.offset(1, 0, 0), Blocks.STONE);
            level.setBlock(beam.offset(0, 0, 1), Blocks.WATER.defaultBlockState(), 3);
            System.out.println("PLAYTEST below the light at night: " + level.getBlockState(beam));
            return null;
        });
        pause(2000);
        onServer(() -> {
            System.out.println("PLAYTEST water beside the light on the street: " + level.getBlockState(beam));
            player().gameMode.destroyBlock(light.above(3));
            return null;
        });
        pause(1500);
        onServer(() -> {
            expect(!level.getFluidState(beam).isEmpty(), "water flows on when the light is gone, there is " + level.getBlockState(beam));
            level.setBlock(beam.offset(0, 0, 1), Blocks.AIR.defaultBlockState(), 3);
            return null;
        });
        pause(1500);
        onServer(() -> {
            remove(light.north());
            level.setBlock(light.north(), Blocks.AIR.defaultBlockState(), 3);
            nothingLeft("the street light that was broken at night");
            return null;
        });
        console("time set noon");
        sweep();
        // Flags of each size
        onServer(() -> {
            for (int size = 0; size < 5; size++) {
                click(new ItemStack(betterminecraft.flag.Flag.all().get(size)), cell(0).below(), Direction.UP);
                put(cell(0).above(), Blocks.STONE);
                for (int i = 0; i < size; i++) {
                    click(ItemStack.EMPTY, cell(0), Direction.NORTH);
                }
                expect(betterminecraft.flag.Flag.height(level.getBlockState(cell(0))) == new int[] {5, 8, 12, 18, 3}[size], "the flag grows " + size + " times");
                Compat.inventory(player()).setItem(0, ItemStack.EMPTY);
                if (size % 2 == 0) {
                    player().gameMode.destroyBlock(cell(0));
                } else {
                    level.destroyBlock(cell(0).below(), false);
                }
                expect(level.getBlockState(cell(0)).isAir(), "the flag is gone");
                int count = collect().stream().mapToInt(ItemStack::getCount).sum();
                expect(count == 1, "a flag of size " + size + " gives " + count);
                put(cell(0).below(), Blocks.SMOOTH_STONE);
                level.setBlock(cell(0).above(), Blocks.AIR.defaultBlockState(), 3);
            }
            return null;
        });
        sweep();
    }

    // --- paintings

    private net.minecraft.world.entity.decoration.painting.Painting hang(Art art, BlockPos wall) {
        for (int x = -3; x <= 3; x++) {
            for (int y = 0; y <= 5; y++) {
                put(wall.offset(x, y, 0), Blocks.STONE);
            }
        }
        click(art.create(level.getServer()), wall.above(2), Direction.SOUTH);
        List<net.minecraft.world.entity.decoration.painting.Painting> found = level.getEntitiesOfClass(net.minecraft.world.entity.decoration.painting.Painting.class,
            new AABB(wall).inflate(6));
        expect(found.size() == 1, art + " hangs, " + found.size());
        return found.isEmpty() ? null : found.get(0);
    }

    private void pictures() throws Exception {
        sweep();
        rest();
        String[] ways = {"a hit", "a hit in creative mode", "an arrow", "an explosion", "a missing wall", "water", "fire", "a block in front", "a piston", "a name"};
        // Every painting on its own wall, and what needs time all together
        List<Picture> slow = new ArrayList<>();
        for (String way : ways) {
            List<Picture> batch = new ArrayList<>();
            boolean slowly = way.contains("missing") || way.equals("water") || way.equals("fire") || way.contains("front") || way.equals("a piston");
            for (Art art : slowly ? new Art[] {Art.ALPINE_LAKE, Art.SIR_CREEPER} : Art.values()) {
                List<Picture> to = slowly ? slow : batch;
                to.add(new Picture(way, art, cell(ROW * (2 + 4 * (to.size() / 5)) + 2 + 4 * (to.size() % 5))));
            }
            if (!slowly) {
                pictures(batch, way.equals("an arrow") ? 900 : 60);
            }
        }
        pictures(slow, 6500);
        floor();
        sweep();
    }

    private record Picture(String way, Art art, BlockPos wall) {}

    private void pictures(List<Picture> batch, int time) throws Exception {
        List<net.minecraft.world.entity.decoration.painting.Painting> hanging = onServer(() -> {
            collect();
            List<net.minecraft.world.entity.decoration.painting.Painting> made = new ArrayList<>();
            for (Picture picture : batch) {
                made.add(hang(picture.art, picture.wall));
            }
            collect();
            for (int i = 0; i < batch.size(); i++) {
                String way = batch.get(i).way;
                BlockPos wall = batch.get(i).wall;
                var hung = made.get(i);
                Vec3 at = hung.position();
                switch (way) {
                    case "a hit" -> hung.hurtServer(level, level.damageSources().playerAttack(player()), 1);
                    case "a name" -> {
                        hung.setCustomName(Compat.text("Mine"));
                        hung.hurtServer(level, level.damageSources().playerAttack(player()), 1);
                    }
                    case "a hit in creative mode" -> {
                        player().setGameMode(GameType.CREATIVE);
                        hung.hurtServer(level, level.damageSources().playerAttack(player()), 1);
                        player().setGameMode(GameType.SURVIVAL);
                    }
                    case "an arrow" -> {
                        var arrow = new net.minecraft.world.entity.projectile.arrow.Arrow(level, at.x, at.y, at.z + 2, new ItemStack(Items.ARROW), new ItemStack(Items.BOW));
                        arrow.shoot(0, 0, -1, 2, 0);
                        level.addFreshEntity(arrow);
                    }
                    case "an explosion" -> level.explode(null, at.x, at.y, at.z + 1, 2, Level.ExplosionInteraction.TNT);
                    case "a missing wall" -> level.setBlock(wall.above(2), Blocks.AIR.defaultBlockState(), 3);
                    case "water" -> level.setBlock(wall.above(3).south(), Blocks.WATER.defaultBlockState(), 3);
                    case "fire" -> level.setBlock(wall.above(2).south(), Blocks.FIRE.defaultBlockState(), 2 | 16);
                    case "a block in front" -> level.setBlock(wall.above(2).south(), Blocks.STONE.defaultBlockState(), 3);
                    default -> {
                        level.setBlock(wall.offset(0, 2, 2), facing(Blocks.PISTON, Direction.NORTH), 3);
                        put(wall.offset(0, 3, 2), Blocks.REDSTONE_BLOCK);
                    }
                }
            }
            return made;
        });
        pause(time);
        onServer(() -> {
            for (int i = 0; i < batch.size(); i++) {
                String way = batch.get(i).way;
                Art art = batch.get(i).art;
                BlockPos wall = batch.get(i).wall;
                var painting = hanging.get(i);
                List<ItemStack> found = new ArrayList<>();
                for (ItemEntity entity : level.getEntitiesOfClass(ItemEntity.class, new AABB(wall).inflate(7.9))) {
                    if (entity.getItem().is(Items.PAINTING)) {
                        found.add(entity.getItem().copy());
                        entity.discard();
                    }
                }
                boolean stays = way.equals("water") || way.equals("fire");
                if (stays) {
                    System.out.println("PLAYTEST a painting in " + way + ": gone " + painting.isRemoved() + ", items " + found.size());
                    expect(painting.isRemoved() == !found.isEmpty(), art + " in " + way + ": gone " + painting.isRemoved() + ", items " + found.size());
                } else if (way.contains("creative")) {
                    expect(painting.isRemoved() && found.isEmpty(), art + " after " + way + ": " + found);
                } else {
                    ItemStack wanted = art.create(level.getServer());
                    if (way.equals("a name")) {
                        wanted.set(DataComponents.CUSTOM_NAME, Compat.text("Mine"));
                    }
                    expect(painting.isRemoved() && found.size() == 1 && found.get(0).getCount() == 1 && ItemStack.isSameItemSameComponents(found.get(0), wanted),
                        art + " after " + way + ": gone " + painting.isRemoved() + ", " + found);
                }
                painting.discard();
                for (BlockPos pos : BlockPos.betweenClosed(wall.offset(-4, 0, -2), wall.offset(4, 6, 5))) {
                    level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2 | 16);
                }
            }
            level.getEntitiesOfClass(net.minecraft.world.entity.projectile.arrow.Arrow.class, field()).forEach(Entity::discard);
            expect(collect().stream().noneMatch(stack -> stack.is(Items.PAINTING)), "a painting too many after " + batch.get(0).way);
            return null;
        });
    }

    // --- seats

    private int seats() throws Exception {
        return onServer(() -> level.getEntitiesOfClass(net.minecraft.world.entity.Display.ItemDisplay.class, field(), seat -> seat.entityTags().contains("bmm_seat")).size());
    }

    private void walk() throws Exception {
        onServer(() -> {
            player().setGameMode(GameType.SURVIVAL);
            Compat.abilities(player()).mayfly = false;
            Compat.abilities(player()).flying = false;
            Compat.abilities(player()).invulnerable = false;
            player().fallDistance = 0; // from before
            player().setHealth(20);
            player().onUpdateAbilities();
            return null;
        });
        pause(100);
    }

    /** Sits down with a real click, from a place beside it. */
    private void sit(BlockPos pos) throws Exception {
        clear();
        walk();
        face(pos.getX() + 0.5 - lab.getX(), pos.getY() - lab.getY(), pos.getZ() + 2.2 - lab.getZ(), 180);
        pause(300);
        clickBlock(pos);
        waitFor("sitting down", 5, () -> onServer(() -> player().getVehicle() != null) && onClient(() -> client.player.getVehicle() != null));
    }

    private void seatsTest() throws Exception {
        sweep();
        String[] ids = {"red_sofa", "bathtub", "toilet"};
        BlockPos pos = cell(ROW * 5 + 5);
        for (String id : ids) {
            for (String way : new String[] {"stand up", "break", "water", "piston", "explosion", "teleport", "nether", "death", "logout", "walls", "ceiling", "creature", "spectator"}) {
                String when = id + ", " + way;
                try {
                    onServer(() -> {
                        for (BlockPos near : BlockPos.betweenClosed(pos.offset(-3, 0, -3), pos.offset(3, 5, 5))) {
                            level.setBlock(near, Blocks.AIR.defaultBlockState(), 2 | 16);
                        }
                        level.setBlock(pos, block(id).defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.SOUTH), 3);
                        if (way.equals("ceiling")) {
                            put(pos.above(), Blocks.STONE);
                        } else if (way.equals("walls")) { // a small room: walls on three sides and above
                            for (int y = 0; y <= 2; y++) {
                                put(pos.offset(-1, y, 0), Blocks.STONE);
                                put(pos.offset(1, y, 0), Blocks.STONE);
                                put(pos.offset(0, y, -1), Blocks.STONE);
                            }
                            put(pos.above(2), Blocks.STONE);
                        }
                        return null;
                    });
                    sit(pos);
                    switch (way) {
                        case "break" -> onServer(() -> level.destroyBlock(pos, true));
                        case "water" -> onServer(() -> level.setBlock(pos, Blocks.WATER.defaultBlockState(), 3));
                        case "piston" -> onServer(() -> {
                            level.setBlock(pos.west(), facing(Blocks.PISTON, Direction.EAST), 3);
                            put(pos.west().above(), Blocks.REDSTONE_BLOCK);
                            return null;
                        });
                        case "explosion" -> onServer(() -> {
                            player().setHealth(20);
                            level.explode(null, pos.getX() + 0.5, pos.getY() + 0.2, pos.getZ() - 1, 2.5F, Level.ExplosionInteraction.TNT);
                            expect(level.getBlockState(pos).isAir(), when + ": it breaks");
                            return null;
                        });
                        case "teleport" -> console("tp @p " + (pos.getX() + 10) + " " + pos.getY() + " " + pos.getZ());
                        case "nether" -> {
                            onServer(() -> {
                                Compat.teleport(player(), nether(), 0.5, 200, 0.5);
                                return null;
                            });
                            pause(1500);
                            onServer(() -> {
                                player().fallDistance = 0;
                                player().setHealth(20);
                                Compat.teleport(player(), level, pos.getX() + 3, pos.getY(), pos.getZ());
                                return null;
                            });
                        }
                        case "death" -> die();
                        case "logout" -> {
                            rejoin();
                            onServer(() -> level = (ServerLevel) Compat.level(player()));
                            System.out.println("PLAYTEST " + when + ": still sitting " + onServer(() -> player().getVehicle() != null) + ", seats " + seats());
                            expect(seats() == (onServer(() -> player().getVehicle() != null) ? 1 : 0), when + ": one seat for one player, " + seats());
                            onServer(() -> {
                                player().stopRiding();
                                return null;
                            });
                        }
                        case "creature" -> {
                            onServer(() -> { // nobody else sits down on a taken seat
                                Entity seat = player().getVehicle();
                                var pig = Compat.mob(level, "pig");
                                pig.setPos(pos.getX() + 0.5, pos.getY() + 1, pos.getZ() + 0.5);
                                level.addFreshEntity(pig);
                                expect(seat.getPassengers().size() == 1, when + ": " + seat.getPassengers().size() + " sit");
                                return null;
                            });
                            pause(700);
                            expect(onServer(() -> player().getVehicle() != null), when + ": the player stays there");
                            onServer(() -> {
                                level.getEntitiesOfClass(net.minecraft.world.entity.animal.Animal.class, field()).forEach(Entity::discard);
                                player().stopRiding();
                                return null;
                            });
                        }
                        case "spectator" -> onServer(() -> {
                            player().setGameMode(GameType.SPECTATOR);
                            return null;
                        });
                        default -> hold(client.options.keyShift, 300);
                    }
                    pause(800);
                    expect(onServer(() -> player().getVehicle() == null) && onClient(() -> client.player.getVehicle() == null), when + ": the player stands");
                    expect(seats() == 0, when + ": seats left " + seats());
                    if (!way.equals("spectator")) {
                        float health = onServer(() -> player().getHealth());
                        System.out.println("PLAYTEST " + when + ": health " + health + ", at " + onServer(() -> player().position().subtract(Vec3.atLowerCornerOf(pos)))
                            + ", in a wall " + onServer(() -> player().isInWall()));
                        expect(!onServer(() -> player().isInWall()), when + ": the player is in a wall");
                        expect(health == 20 || way.equals("explosion"), when + ": the player is hurt, " + health);
                    }
                } catch (Throwable e) {
                    e.printStackTrace(System.out);
                    expect(false, when + " stopped: " + e);
                }
                onServer(() -> {
                    player().stopRiding();
                    player().setGameMode(GameType.SURVIVAL);
                    return null;
                });
            }
        }
        rest();
        sweep();
        floor();
    }

    private boolean isReady() {
        for (int x = -SPACE; x <= SPACE * ROW + SPACE; x += SPACE) {
            for (int z = -SPACE; z <= SPACE * ROW + SPACE; z += SPACE) {
                if (!level.isPositionEntityTicking(corner.offset(x, 0, z))) {
                    return false;
                }
            }
        }
        return true;
    }

    /** Out of the way, above the field. */
    private void rest() throws Exception {
        mode(GameType.SURVIVAL);
        onServer(() -> { // on glass, so that nobody picks up what falls out below
            level.setBlock(lab.above(HIGH + 14), Blocks.GLASS.defaultBlockState(), 2 | 16);
            return null;
        });
        face(0.5, HIGH + 15, 0.5, 0);
        clear();
        for (int time = 0; onServer(() -> !isReady()); time++) { // what lies in a chunk that is not ready is not found
            if (time == 60) {
                throw new AssertionError("the field is not loaded: " + onServer(() -> "the player is at " + player().position() + " in " + Compat.dimension(Compat.level(player()))
                    + " instead of " + lab + " in " + Compat.dimension(level) + ", alive " + player().isAlive() + ", removed " + player().isRemoved() + ", rides " + player().getVehicle())
                    + ", screen " + onClient(() -> client.gui.screen()));
            }
            pause(500);
        }
    }

    // --- water pipes

    private void pipes() throws Exception {
        sweep();
        for (String id : new String[] {"oak_kitchen_sink", "warped_kitchen_sink", "washbasin", "toilet", "bathtub", "shower"}) {
            for (GameType type : new GameType[] {GameType.SURVIVAL, GameType.CREATIVE}) {
                mode(type);
                onServer(() -> {
                    BlockPos pos = cell(0);
                    put(pos, block(id));
                    Object[][] vessels = {{Items.BUCKET, 1}, {Items.BUCKET, 16}, {Items.GLASS_BOTTLE, 1}, {Items.GLASS_BOTTLE, 64}, {Items.LAVA_BUCKET, 1}, {Items.WATER_BUCKET, 1},
                        {Items.MILK_BUCKET, 1}, {Items.POTION, 1}};
                    for (Object[] vessel : vessels) {
                        for (boolean full : new boolean[] {false, true}) {
                            Item item = (Item) vessel[0];
                            int count = (Integer) vessel[1];
                            for (int i = 1; i < 36; i++) {
                                Compat.inventory(player()).setItem(i, full ? new ItemStack(Items.DIRT, 64) : ItemStack.EMPTY);
                            }
                            boolean empty = item == Items.BUCKET || item == Items.GLASS_BOTTLE;
                            Item filled = item == Items.BUCKET ? Items.WATER_BUCKET : Items.POTION;
                            click(new ItemStack(item, count), pos, Direction.UP);
                            player().closeContainer();
                            player().stopRiding();
                            Map<String, Integer> after = tally(collect());
                            for (int i = 0; i < 36; i++) {
                                ItemStack stack = Compat.inventory(player()).getItem(i);
                                if (!stack.isEmpty()) {
                                    after.merge(Compat.id(stack.getItem()), stack.getCount(), Integer::sum);
                                }
                            }
                            after.remove("minecraft:dirt");
                            Map<String, Integer> wanted = new TreeMap<>();
                            boolean creative = type == GameType.CREATIVE;
                            if (!empty) {
                                wanted.put(Compat.id(item), count);
                            } else {
                                if (count > 1 || creative) {
                                    wanted.put(Compat.id(item), creative ? count : count - 1);
                                }
                                wanted.put(Compat.id(filled), 1);
                            }
                            // With a full inventory, a creative player gets nothing more, as from a river
                            boolean same = after.equals(wanted) || creative && full && empty && after.equals(Map.of(Compat.id(item), count));
                            expect(same, id + ", " + type + (full ? ", full" : "") + ": " + count + " x " + Compat.id(item) + " becomes " + after);
                            expect(level.getBlockState(pos).getBlock() == block(id), id + " is still there");
                        }
                    }
                    if (id.endsWith("sink") || id.equals("washbasin")) {
                        if (type == GameType.SURVIVAL) {
                            Compat.abilities(player()).invulnerable = false;
                            player().setRemainingFireTicks(200);
                            click(ItemStack.EMPTY, pos, Direction.UP);
                            expect(player().getRemainingFireTicks() <= 0, id + " puts out a burning player");
                        }
                    }
                    return null;
                });
            }
        }
        rest();
        sweep();
    }

    // --- vehicles

    private <T extends Entity> T vehicle(ServerLevel in, betterminecraft.vehicle.ElectricVehicle.Kind kind, Vec3 at, int energy) {
        Entity vehicle = (kind == betterminecraft.vehicle.ElectricVehicle.Kind.BOAT ? betterminecraft.vehicle.Vehicles.boat() : betterminecraft.vehicle.Vehicles.helicopter())
            .create(in, net.minecraft.world.entity.EntitySpawnReason.EVENT);
        vehicle.snapTo(at.x, at.y, at.z, 0, 0);
        ((betterminecraft.vehicle.ElectricVehicle) vehicle).setEnergy(energy);
        in.addFreshEntity(vehicle);
        @SuppressWarnings("unchecked")
        T result = (T) vehicle;
        return result;
    }

    private List<Entity> vehicles(ServerLevel in) {
        List<Entity> found = new ArrayList<>();
        in.getAllEntities().forEach(entity -> {
            if (entity instanceof betterminecraft.vehicle.ElectricVehicle) {
                found.add(entity);
            }
        });
        return found;
    }

    /** The vehicle as a thing: the one item that came out of it, with its energy. */
    private void oneItem(String when, betterminecraft.vehicle.ElectricVehicle.Kind kind, int energy) throws Exception {
        List<ItemStack> found = onServer(this::collect);
        found.removeIf(stack -> !Compat.id(stack.getItem()).equals("bmm:" + kind.id));
        expect(found.size() == 1 && found.get(0).getCount() == 1 && PowerItems.energy(found.get(0)) == energy, when + ": gives " + found);
    }

    private void vehicleTest() throws Exception {
        sweep();
        rest();
        BlockPos pos = cell(ROW * 5 + 5);
        Vec3 at = new Vec3(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
        for (var kind : betterminecraft.vehicle.ElectricVehicle.Kind.values()) {
            for (String way : new String[] {"nothing", "rain", "water", "fire", "lava", "explosion", "cactus", "fall", "hits", "creative hit", "piston", "arrow", "pig", "narrow", "name"}) {
                String when = kind.id + ", " + way;
                onServer(() -> {
                    for (BlockPos near : BlockPos.betweenClosed(pos.offset(-5, 0, -5), pos.offset(5, 6, 5))) {
                        level.setBlock(near, Blocks.AIR.defaultBlockState(), 2 | 16);
                    }
                    vehicles(level).forEach(Entity::discard);
                    level.getEntitiesOfClass(net.minecraft.world.entity.animal.Animal.class, field()).forEach(Entity::discard);
                    for (BlockPos near : BlockPos.betweenClosed(pos.offset(-9, -1, -9), pos.offset(9, -1, 9))) {
                        level.setBlock(near, Blocks.SMOOTH_STONE.defaultBlockState(), 2 | 16);
                    }
                    collect();
                    return null;
                });
                Entity vehicle = onServer(() -> way.equals("name") || way.equals("narrow") ? null : vehicle(level, kind, way.equals("fall") ? at.add(0, 40, 0) : at.add(0, 0.01, 0), 12_345));
                boolean[] rode = {false};
                onServer(() -> {
                    switch (way) {
                        case "rain" -> console0("weather rain");
                        case "water" -> {
                            for (BlockPos near : BlockPos.betweenClosed(pos.offset(-4, 0, -4), pos.offset(4, 2, 4))) {
                                boolean edge = Math.abs(near.getX() - pos.getX()) == 4 || Math.abs(near.getZ() - pos.getZ()) == 4;
                                level.setBlock(near, (edge ? Blocks.GLASS : Blocks.WATER).defaultBlockState(), 2 | 16);
                            }
                        }
                        case "fire" -> {
                            put(pos.below(), Blocks.NETHERRACK);
                            level.setBlock(pos, Blocks.FIRE.defaultBlockState(), 2 | 16);
                        }
                        case "lava" -> level.setBlock(pos, Blocks.LAVA.defaultBlockState(), 2 | 16);
                        case "explosion" -> level.explode(null, at.x + 1, at.y + 1, at.z, 4, Level.ExplosionInteraction.MOB);
                        case "cactus" -> {
                            put(pos.offset(-2, -1, 0), Blocks.SAND);
                            for (int side = -1; side <= 1; side++) {
                                level.setBlock(pos.offset(side, 0, side == 0 ? 1 : 0), Blocks.CACTUS.defaultBlockState(), 2 | 16);
                            }
                        }
                        case "hits" -> {
                            for (int i = 0; i < 20 && !vehicle.isRemoved(); i++) {
                                vehicle.hurtServer(level, level.damageSources().playerAttack(player()), 1);
                            }
                        }
                        case "creative hit" -> {
                            player().setGameMode(GameType.CREATIVE);
                            vehicle.hurtServer(level, level.damageSources().playerAttack(player()), 1);
                            player().setGameMode(GameType.SURVIVAL);
                        }
                        case "piston" -> {
                            level.setBlock(pos.west(2), facing(Blocks.PISTON, Direction.EAST), 3);
                            put(pos.west(2).above(), Blocks.REDSTONE_BLOCK);
                        }
                        case "arrow" -> {
                            var arrow = new net.minecraft.world.entity.projectile.arrow.Arrow(level, at.x + 4, at.y + 0.3, at.z, new ItemStack(Items.ARROW), new ItemStack(Items.BOW));
                            arrow.shoot(-1, 0, 0, 2, 0);
                            level.addFreshEntity(arrow);
                        }
                        case "pig" -> {
                            var pig = Compat.mob(level, "pig");
                            pig.snapTo(at.x, at.y, at.z);
                            level.addFreshEntity(pig);
                            rode[0] = pig.startRiding(vehicle);
                        }
                        case "narrow", "name" -> {
                            if (way.equals("narrow")) {
                                for (BlockPos near : BlockPos.betweenClosed(pos.offset(-3, 0, -3), pos.offset(3, 1, 3))) {
                                    if (near.getX() != pos.getX() || near.getY() != pos.getY()) {
                                        level.setBlock(near, Blocks.STONE.defaultBlockState(), 2 | 16);
                                    }
                                }
                            }
                        }
                        default -> { }
                    }
                    return null;
                });
                if (way.equals("narrow") || way.equals("name")) { // with the item, as a player would
                    walk();
                    face(pos.getX() + 0.5 - lab.getX(), 0, pos.getZ() - 2.3 - lab.getZ(), 0, 30);
                    pause(300);
                    ItemStack item = betterminecraft.vehicle.Vehicles.create(kind, 12_345);
                    put(0, way.equals("name") ? named(item) : item);
                    onServer(() -> held().use(level, player(), InteractionHand.MAIN_HAND));
                    int placed = onServer(() -> vehicles(level).size());
                    expect(placed == (way.equals("name") ? 1 : 0), when + ": " + placed + " stand there");
                    expect(countAll(PowerItemsItem(kind)) == 1 - placed, when + ": the item is used up only if it stands there");
                    if (way.equals("name")) {
                        clear();
                        onServer(() -> {
                            for (Entity one : vehicles(level)) {
                                for (int i = 0; i < 20 && !one.isRemoved(); i++) {
                                    one.hurtServer(level, level.damageSources().playerAttack(player()), 1);
                                }
                            }
                            List<ItemStack> found = collect();
                            expect(found.size() == 1 && found.get(0).get(DataComponents.CUSTOM_NAME) != null, when + " is lost: " + found);
                            return null;
                        });
                    }
                    rest();
                    continue;
                }
                pause(way.equals("fall") ? 7000 : 2500);
                boolean gone = vehicle.isRemoved();
                switch (way) {
                    case "hits", "explosion" -> {
                        expect(gone, when + ": it breaks");
                        oneItem(when, kind, 12_345);
                    }
                    case "creative hit" -> expect(gone && onServer(this::collect).isEmpty(), when + ": it is gone without an item");
                    case "fire", "lava", "cactus" -> {
                        List<ItemStack> found = onServer(this::collect);
                        found.removeIf(stack -> !Compat.id(stack.getItem()).startsWith("bmm:"));
                        System.out.println("PLAYTEST " + when + ": gone " + gone + ", items " + found);
                        expect(found.size() <= (gone ? 1 : 0), when + ": gone " + gone + ", items " + found);
                    }
                    default -> {
                        expect(!gone, when + ": it is still there");
                        expect(((betterminecraft.vehicle.ElectricVehicle) vehicle).energy() == 12_345, when + ": it keeps its energy");
                        System.out.println("PLAYTEST " + when + ": at " + onServer(() -> vehicle.position().subtract(at)) + (way.equals("pig") ? ", the pig rides: " + rode[0] : ""));
                    }
                }
                if (way.equals("rain")) {
                    console("weather clear");
                }
            }
            // Left far behind, and there again. Then the world is closed while somebody sits in it, and the driver dies
            onServer(() -> {
                vehicles(level).forEach(Entity::discard);
                for (BlockPos near : BlockPos.betweenClosed(pos.offset(-5, 0, -5), pos.offset(5, 6, 5))) {
                    level.setBlock(near, Blocks.AIR.defaultBlockState(), 2 | 16);
                }
                vehicle(level, kind, at.add(0, 0.01, 0), 23_456);
                return null;
            });
            pause(300);
            face(2000, 40, 0, 0);
            pause(3500);
            expect(onServer(() -> vehicles(level).size()) == 0, kind.id + ": it is not loaded far away");
            face(pos.getX() + 0.5 - lab.getX(), 3, pos.getZ() + 3 - lab.getZ(), 180);
            waitFor("the " + kind.id + " again", 20, () -> onServer(() -> vehicles(level).size()) == 1);
            expect(onServer(() -> ((betterminecraft.vehicle.ElectricVehicle) vehicles(level).get(0)).energy()) == 23_456, kind.id + ": it keeps its energy while it is unloaded");
            walk();
            onServer(() -> player().startRiding(vehicles(level).get(0)));
            pause(500);
            rejoin();
            onServer(() -> level = (ServerLevel) Compat.level(player()));
            pause(1500);
            List<Entity> after = onServer(() -> vehicles(level));
            expect(after.size() == 1, kind.id + ": " + after.size() + " after the world was closed");
            expect(onServer(() -> player().getVehicle() == after.get(0)), kind.id + ": the driver still sits in it");
            int energy = ((betterminecraft.vehicle.ElectricVehicle) after.get(0)).energy();
            expect(energy <= 23_456 && energy > 23_000, kind.id + ": has " + energy + " after the world was closed");
            die();
            pause(500);
            expect(onServer(() -> vehicles(level).size() == 1 && player().getVehicle() == null && vehicles(level).get(0).getPassengers().isEmpty()), kind.id + ": it stays when its driver dies");
            onServer(() -> {
                vehicles(level).forEach(Entity::discard);
                return null;
            });
            rest();
        }
        sweep();
        floor();
    }

    private static Item PowerItemsItem(betterminecraft.vehicle.ElectricVehicle.Kind kind) {
        return betterminecraft.vehicle.Vehicles.item(kind);
    }

    // --- things on the ground

    private void items() throws Exception {
        sweep();
        rest();
        List<ItemStack> things = new ArrayList<>();
        for (Item item : BuiltInRegistries.ITEM) {
            if (Compat.id(item).startsWith("bmm:")) {
                ItemStack stack = new ItemStack(item);
                if (PowerItems.capacity(stack) > 0) {
                    PowerItems.charge(stack, 77);
                }
                things.add(stack);
            }
        }
        System.out.println("PLAYTEST things of the mod: " + things.size());
        check(things.size() <= ROW * ROW, "all of them fit on the field");
        for (String way : new String[] {"water", "hopper", "cactus", "fire", "lava", "explosion", "frame", "pot", "stand"}) {
            List<net.minecraft.world.entity.item.ItemEntity> lying = new ArrayList<>();
            onServer(() -> {
                collect();
                for (int i = 0; i < things.size(); i++) {
                    BlockPos pos = cell(i);
                    ItemStack stack = things.get(i).copy();
                    Vec3 at = Compat.center(pos);
                    switch (way) {
                        case "water" -> level.setBlock(pos, Blocks.WATER.defaultBlockState(), 2 | 16);
                        case "hopper" -> level.setBlock(pos.below(), Blocks.HOPPER.defaultBlockState(), 2 | 16);
                        case "cactus" -> level.setBlock(pos.below(), Blocks.CACTUS.defaultBlockState(), 2 | 16);
                        case "fire" -> level.setBlock(pos, Blocks.FIRE.defaultBlockState(), 2 | 16);
                        case "lava" -> level.setBlock(pos, Blocks.LAVA.defaultBlockState(), 2 | 16);
                        case "frame" -> {
                            put(pos.above(), Blocks.STONE);
                            var frame = new net.minecraft.world.entity.decoration.ItemFrame(level, pos.above().south(), Direction.SOUTH);
                            level.addFreshEntity(frame);
                            Compat.inventory(player()).setItem(0, stack);
                            frame.interact(player(), InteractionHand.MAIN_HAND, Vec3.ZERO);
                            expect(Compat.inventory(player()).getItem(0).isEmpty(), "a frame takes " + stack);
                            frame.hurtServer(level, level.damageSources().generic(), 1); // only the thing falls out
                            frame.discard();
                        }
                        case "pot" -> {
                            put(pos, Blocks.DECORATED_POT);
                            click(stack, pos, Direction.UP);
                            level.destroyBlock(pos, true);
                        }
                        case "stand" -> {
                            var stand = new net.minecraft.world.entity.decoration.ArmorStand(level, at.x, pos.getY(), at.z);
                            stand.setShowArms(true);
                            level.addFreshEntity(stand);
                            Compat.inventory(player()).setItem(0, stack);
                            stand.interact(player(), InteractionHand.MAIN_HAND, new Vec3(0, 1.2, 0));
                            expect(Compat.inventory(player()).getItem(0).isEmpty(), "an armor stand takes " + stack);
                            stand.hurtServer(level, level.damageSources().playerAttack(player()), 1);
                            stand.hurtServer(level, level.damageSources().playerAttack(player()), 1);
                        }
                        default -> { }
                    }
                    Compat.inventory(player()).setItem(0, ItemStack.EMPTY);
                    if (!List.of("frame", "pot", "stand").contains(way)) {
                        var entity = new net.minecraft.world.entity.item.ItemEntity(level, at.x, pos.getY() + 0.1, at.z, stack, 0, 0, 0);
                        level.addFreshEntity(entity);
                        lying.add(entity);
                        if (way.equals("explosion")) {
                            level.explode(null, at.x + 0.6, at.y, at.z, 2, Level.ExplosionInteraction.NONE);
                        }
                    }
                }
                return null;
            });
            pause(way.equals("frame") || way.equals("pot") || way.equals("stand") ? 100 : 3500);
            onServer(() -> {
                List<ItemStack> found = new ArrayList<>();
                if (way.equals("hopper")) {
                    for (int i = 0; i < things.size(); i++) {
                        found.add(container(cell(i).below()).getItem(0).copy());
                    }
                }
                found.addAll(collect());
                List<String> lost = new ArrayList<>();
                List<String> changed = new ArrayList<>();
                for (ItemStack thing : things) {
                    List<ItemStack> same = found.stream().filter(stack -> stack.is(thing.getItem())).toList();
                    if (same.isEmpty()) {
                        lost.add(Compat.id(thing.getItem()).replace("bmm:", ""));
                    } else if (same.size() != 1 || !ItemStack.matches(same.get(0), thing)) {
                        changed.add(same + "");
                    }
                }
                boolean dangerous = List.of("cactus", "fire", "lava", "explosion").contains(way);
                for (int i = 0; i < lying.size() && !dangerous && !way.equals("hopper"); i++) {
                    if (lost.contains(Compat.id(things.get(i).getItem()).replace("bmm:", ""))) {
                        var thing = lying.get(i);
                        System.out.println("PLAYTEST lost in " + way + ": " + things.get(i) + " from " + cell(i).subtract(corner).toShortString() + ", now at "
                            + thing.position().subtract(Vec3.atLowerCornerOf(corner)) + ", " + thing.getRemovalReason() + ", age " + thing.getAge() + ", in "
                            + level.getBlockState(thing.blockPosition()) + ", ticks " + level.isPositionEntityTicking(thing.blockPosition()));
                    }
                }
                System.out.println("PLAYTEST things in " + way + ": lost " + shorten(lost) + ", changed " + shorten(changed));
                expect(changed.isEmpty(), "things change in " + way + ": " + shorten(changed));
                expect(dangerous || lost.isEmpty(), "things get lost in " + way + ": " + shorten(lost));
                level.getEntitiesOfClass(Entity.class, field(), entity -> !(entity instanceof net.minecraft.world.entity.player.Player)).forEach(Entity::discard);
                return null;
            });
            sweep();
            floor();
        }
        // What falls out of somebody who dies survives, in lava as well
        BlockPos lava = cell(ROW * 5 + 5);
        onServer(() -> {
            for (BlockPos pos : BlockPos.betweenClosed(lava.offset(-4, 0, -4), lava.offset(4, 0, 4))) {
                level.setBlock(pos, Blocks.LAVA.defaultBlockState(), 2 | 16);
            }
            return null;
        });
        walk();
        face(lava.getX() + 0.5 - lab.getX(), 0, lava.getZ() + 0.5 - lab.getZ(), 0);
        clear();
        put(5, betterminecraft.vehicle.Vehicles.create(betterminecraft.vehicle.ElectricVehicle.Kind.HELICOPTER, 500));
        put(6, PowerItems.create(Machine.REACTOR, 0));
        die();
        rest();
        pause(4000);
        Map<String, Integer> left = onServer(() -> tally(collect()));
        expect(left.getOrDefault("bmm:helicopter", 0) == 1 && left.getOrDefault("bmm:nuclear_reactor", 0) == 1, "what a dead player lost lies in the lava: " + left);
        sweep();
        floor();
    }

    // --- weather

    private void weather() throws Exception {
        sweep();
        rest();
        onServer(() -> {
            for (int x = 0; x < SPACE * ROW; x += 28) {
                for (int z = 0; z < SPACE * ROW; z += 28) {
                    BlockPos from = corner.offset(x, -4, z);
                    BlockPos to = from.offset(27, 16, 27);
                    console0("fillbiome " + from.getX() + " " + from.getY() + " " + from.getZ() + " " + to.getX() + " " + to.getY() + " " + to.getZ() + " minecraft:snowy_plains");
                }
            }
            fill("weather", 0);
            return null;
        });
        console("weather thunder");
        pause(6000);
        onServer(() -> {
            for (int time = 0; time < 3; time++) {
                for (int i = 0; i < all.size(); i++) {
                    level.tickPrecipitation(cell(i));
                }
            }
            List<String> snowy = new ArrayList<>();
            for (int i = 0; i < all.size(); i++) {
                if (level.getBlockState(cell(i).above()).is(Blocks.SNOW)) {
                    snowy.add(name(i));
                }
            }
            put(corner.offset(2, 0, 2), Blocks.STONE);
            level.tickPrecipitation(corner.offset(2, 0, 2));
            for (BlockPos at : new BlockPos[] {corner.offset(2, 0, 2), cell(all.indexOf(PowerItems.item(Machine.LARGE_BATTERY)))}) {
                BlockPos top = level.getHeightmapPos(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, at);
                System.out.println("PLAYTEST snow on " + level.getBlockState(at) + ": top " + top.subtract(at) + ", light " + level.getBrightness(net.minecraft.world.level.LightLayer.BLOCK, top)
                    + ", " + level.getBlockState(top) + ", " + level.getBiome(top).value().shouldSnow(level, top));
            }
            System.out.println("PLAYTEST raining " + level.isRaining() + ", snow lies on " + shorten(snowy));
            expect(snowy.contains("large_battery") && snowy.contains("auto_miner") && !snowy.contains("conduit"), "snow lies on machines");
            expect(standing(true).isEmpty(), "snow takes away " + shorten(standing(true)));
            for (int i = 0; i < all.size(); i++) {
                if (machine(all.get(i)) != null || i % 10 == 0) {
                    var bolt = net.minecraft.world.entity.EntityTypes.LIGHTNING_BOLT.create(level, net.minecraft.world.entity.EntitySpawnReason.EVENT);
                    bolt.snapTo(Vec3.atBottomCenterOf(cell(i).above()));
                    level.addFreshEntity(bolt);
                }
            }
            return null;
        });
        pause(4000);
        onServer(() -> {
            expect(standing(true).isEmpty(), "lightning takes away " + shorten(standing(true)));
            expect(devices().size() == Machine.values().length, "lightning: machines in the list: " + devices().size());
            Map<String, Integer> lying = tally(collect());
            expect(lying.isEmpty(), "lightning: something fell out: " + lying);
            return null;
        });
        // Water that freezes beside them
        sweep();
        onServer(() -> {
            fill("ice", 0);
            for (int i = 0; i < all.size(); i++) {
                level.setBlock(cell(i).east().below(), Blocks.WATER.defaultBlockState(), 2 | 16);
                level.setBlock(cell(i).east(), Blocks.AIR.defaultBlockState(), 2 | 16);
                level.tickPrecipitation(cell(i).east());
                level.tickPrecipitation(cell(i).east());
            }
            int ice = 0;
            for (int i = 0; i < all.size(); i++) {
                ice += level.getBlockState(cell(i).east().below()).is(Blocks.ICE) ? 1 : 0;
            }
            System.out.println("PLAYTEST ice beside " + ice);
            expect(standing(true).isEmpty(), "ice takes away " + shorten(standing(true)));
            return null;
        });
        console("weather clear");
        sweep();
        floor();
        // A night in bed, between machines and lights
        onServer(() -> {
            click(PowerItems.create(Machine.LARGE_BATTERY, 100_000), cell(ROW * 2 + 2).below(), Direction.UP);
            click(PowerItems.create(Machine.STREET_LIGHT, 0), cell(ROW * 2 + 2).east().below(), Direction.UP);
            click(PowerItems.create(Machine.SOLAR, 0), cell(ROW * 2 + 2).west().below(), Direction.UP);
            console0("setblock " + cell(ROW * 2 + 4).getX() + " " + cell(ROW * 2 + 4).getY() + " " + cell(ROW * 2 + 4).getZ() + " minecraft:red_bed[part=head,facing=north]");
            console0("setblock " + cell(ROW * 2 + 4).getX() + " " + cell(ROW * 2 + 4).getY() + " " + (cell(ROW * 2 + 4).getZ() + 1) + " minecraft:red_bed[part=foot,facing=north]");
            return null;
        });
        BlockPos light = cell(ROW * 2 + 2).east();
        BlockPos bed = cell(ROW * 2 + 4);
        console("gamerule minecraft:advance_time true");
        console("time set 14000");
        waitFor("the light at night", 10, () -> onServer(() -> level.getBlockState(light).getValue(BlockStateProperties.LIT)));
        walk();
        face(bed.getX() + 1.8 - lab.getX(), 0, bed.getZ() + 0.5 - lab.getZ(), 90);
        clear();
        pause(300);
        clickBlock(bed);
        waitFor("sleeping", 5, () -> onServer(() -> player().isSleeping()));
        waitFor("the morning", 20, () -> onServer(() -> !player().isSleeping()));
        pause(1500);
        expect(onServer(() -> !level.getBlockState(light).getValue(BlockStateProperties.LIT)), "the street light is off after a night in bed");
        long stored = onServer(() -> grid().at(level, cell(ROW * 2 + 2)).energy);
        System.out.println("PLAYTEST after the night the battery has " + stored + " of 100000");
        expect(stored > 99_000 && stored <= 101_000, "a night in bed takes " + (100_000 - stored) + " E");
        console("gamerule minecraft:advance_time false");
        console("time set noon");
        rest();
        sweep();
        floor();
    }

    // --- death in every state

    private void wearSuit(int energy) throws Exception {
        betterminecraft.power.SuitPiece.Kind[] kinds = betterminecraft.power.SuitPiece.Kind.values();
        onServer(() -> {
            for (var kind : kinds) {
                player().setItemSlot(kind == betterminecraft.power.SuitPiece.Kind.HELMET ? net.minecraft.world.entity.EquipmentSlot.HEAD
                    : kind == betterminecraft.power.SuitPiece.Kind.CHESTPLATE ? net.minecraft.world.entity.EquipmentSlot.CHEST
                    : kind == betterminecraft.power.SuitPiece.Kind.LEGGINGS ? net.minecraft.world.entity.EquipmentSlot.LEGS : net.minecraft.world.entity.EquipmentSlot.FEET,
                    PowerItems.create(kind, energy));
            }
            return null;
        });
        pause(300);
    }

    private void fly() throws Exception {
        waitFor("the suit", 5, () -> onClient(() -> Compat.abilities(client.player).mayfly));
        onClient(() -> {
            Compat.abilities(client.player).flying = true;
            client.player.onUpdateAbilities();
            return null;
        });
        waitFor("the flight", 5, () -> onServer(() -> Compat.abilities(player()).flying));
    }

    /** Alive, on foot, in no window, of the right size, and in survival. */
    private void ordinary(String when) throws Exception {
        pause(600);
        onServer(() -> {
            expect(player().isAlive(), when + ": the player lives");
            expect(player().getVehicle() == null, when + ": sits in " + player().getVehicle());
            expect(player().getScale() == 1, when + ": is of the size " + player().getScale());
            expect(!Compat.abilities(player()).flying && !Compat.abilities(player()).mayfly && !Compat.abilities(player()).invulnerable, when + ": still flies, or cannot be hurt");
            expect(player().containerMenu == player().inventoryMenu, when + ": a window is open");
            expect(level.getEntitiesOfClass(net.minecraft.world.entity.decoration.Mannequin.class, field()).isEmpty(), when + ": a body is left");
            return null;
        });
        expect(onClient(() -> client.gui.screen() == null && client.player.getScale() == 1 && !Compat.abilities(client.player).mayfly), when + ": the client is not as before");
    }

    private void deaths() throws Exception {
        sweep();
        rest();
        BlockPos pos = cell(ROW * 5 + 5);
        double x = pos.getX() + 0.5 - lab.getX();
        double z = pos.getZ() + 0.5 - lab.getZ();
        for (String state : new String[] {"drone", "drone body", "suit", "elevator", "home", "machine", "storage", "wardrobe", "shop", "stove", "bed"}) {
            String when = "death with " + state;
            try {
                onServer(() -> {
                    collect();
                    return null;
                });
                walk();
                clear();
                face(x, 0, z + 2, 180);
                pause(400);
                switch (state) {
                    case "drone", "drone body" -> {
                        put(0, PowerItems.createDrone(5000));
                        onServer(() -> held().use(level, player(), InteractionHand.MAIN_HAND));
                        waitFor("the drone", 5, this::isDrone);
                        pause(700);
                        if (state.equals("drone body")) {
                            onServer(() -> {
                                var body = level.getEntitiesOfClass(net.minecraft.world.entity.decoration.Mannequin.class, field()).get(0);
                                body.hurtServer(level, level.damageSources().magic(), 1000);
                                return null;
                            });
                            waitFor("the end of the body", 5, () -> client.gui.screen() instanceof net.minecraft.client.gui.screens.DeathScreen);
                        }
                    }
                    case "suit" -> {
                        wearSuit(5000);
                        face(x, 8, z, 0);
                        fly();
                    }
                    case "elevator" -> {
                        onServer(() -> {
                            place(level, pos, Machine.ELEVATOR);
                            place(level, pos.above(5), Machine.ELEVATOR);
                            grid().at(level, pos).energy = 1000;
                            return null;
                        });
                        face(x, 1, z, 0);
                        pause(1000);
                        onClient(() -> {
                            client.player.jumpFromGround();
                            return null;
                        });
                        pause(100);
                    }
                    case "home" -> {
                        earn(1000_00);
                        command("sethome grave");
                        face(x + 6, 0, z, 0);
                        pause(300);
                        command("home grave");
                        pause(500);
                    }
                    case "machine", "storage" -> {
                        onServer(() -> {
                            place(level, pos, state.equals("machine") ? Machine.LARGE_BATTERY : Machine.STORAGE);
                            grid().at(level, pos).energy = 1000;
                            return null;
                        });
                        clickBlock(pos);
                        waitFor("the window", 5, () -> client.gui.screen() != null);
                    }
                    case "wardrobe", "stove" -> {
                        onServer(() -> {
                            put(pos, block(state.equals("stove") ? "stove" : "oak_wardrobe"));
                            return null;
                        });
                        clickBlock(pos);
                        waitFor("the window", 5, () -> client.gui.screen() != null);
                    }
                    case "shop" -> {
                        command("shop");
                        waitFor("the shop", 5, () -> client.gui.screen() != null);
                    }
                    default -> {
                        onServer(() -> {
                            console0("time set midnight");
                            put(pos, block("red_sofa"));
                            return null;
                        });
                        clickBlock(pos);
                    }
                }
                if (state.equals("drone body")) {
                    onClient(() -> {
                        client.player.respawn();
                        return null;
                    });
                    waitFor("a new life", 10, () -> onServer(() -> player().isAlive()) && client.gui.screen() == null);
                } else {
                    die();
                }
                ordinary(when);
                if (state.startsWith("drone") || state.equals("suit")) {
                    Map<String, Integer> lost = onServer(() -> tally(collect()));
                    expect(state.equals("suit") ? lost.values().stream().mapToInt(count -> count).sum() == 4 : lost.getOrDefault("bmm:drone", 0) == 1, when + ": lies there: " + lost);
                }
                if (state.equals("home")) {
                    Vec3 before = onServer(() -> player().position());
                    pause(3500);
                    expect(onServer(() -> player().position().distanceTo(before)) < 1, when + ": the trip goes on after the death");
                }
            } catch (Throwable e) {
                e.printStackTrace(System.out);
                expect(false, when + " stopped: " + e);
                close();
                onServer(() -> {
                    player().stopRiding();
                    return null;
                });
            }
            sweep();
        }
        console("time set noon");
        // With the rule that keeps everything
        console("gamerule minecraft:keep_inventory true");
        walk();
        clear();
        wearSuit(5000);
        put(3, PowerItems.createDrone(5000));
        face(x, 8, z, 0);
        fly();
        die();
        pause(700);
        expect(count(PowerItems.createDrone(0).getItem()) == 1 && onServer(() -> betterminecraft.power.Suit.isComplete(player())), "keep_inventory keeps suit and drone");
        expect(onServer(() -> Compat.abilities(player()).mayfly) && !onServer(() -> Compat.abilities(player()).flying), "the suit works again after the death");
        console("gamerule minecraft:keep_inventory false");
        clear();
        rest();
        sweep();
        floor();
    }

    // --- creative and spectator mode

    private void abilities(String when, boolean mayfly, boolean flying, boolean invulnerable) throws Exception {
        pause(400);
        onServer(() -> {
            var now = Compat.abilities(player());
            expect(now.mayfly == mayfly && now.flying == flying && now.invulnerable == invulnerable,
                when + ": may fly " + now.mayfly + ", flies " + now.flying + ", cannot be hurt " + now.invulnerable);
            return null;
        });
        expect(onClient(() -> Compat.abilities(client.player).mayfly == mayfly && Compat.abilities(client.player).flying == flying), when + ": the client knows it");
    }

    private void switchTo(GameType type) throws Exception {
        onServer(() -> player().setGameMode(type));
    }

    private void modes() throws Exception {
        sweep();
        rest();
        BlockPos pos = cell(ROW * 5 + 5);
        double x = pos.getX() + 0.5 - lab.getX();
        double z = pos.getZ() + 0.5 - lab.getZ();
        // The suit in the air
        walk();
        wearSuit(50_000);
        face(x, 6, z, 0);
        fly();
        switchTo(GameType.CREATIVE);
        abilities("suit, to creative mode in the air", true, true, true);
        long before = onServer(() -> PowerItems.energy(worn()));
        pause(2500);
        expect(onServer(() -> PowerItems.energy(worn())) == before, "the suit uses no energy in creative mode");
        switchTo(GameType.SURVIVAL);
        abilities("suit, from creative to survival mode in the air", true, false, false);
        pause(2000);
        expect(onServer(() -> player().getHealth()) == 20, "nobody is hurt by that");
        face(x, 6, z, 0);
        fly();
        switchTo(GameType.SPECTATOR);
        abilities("suit, to spectator mode", true, true, true);
        switchTo(GameType.ADVENTURE);
        abilities("suit, to adventure mode", true, false, false);
        switchTo(GameType.SURVIVAL);
        onServer(() -> {
            player().setItemSlot(net.minecraft.world.entity.EquipmentSlot.FEET, ItemStack.EMPTY);
            return null;
        });
        abilities("suit without boots", false, false, false);
        switchTo(GameType.CREATIVE);
        onServer(() -> {
            player().setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, ItemStack.EMPTY);
            return null;
        });
        abilities("creative mode without a helmet", true, false, true);
        switchTo(GameType.SURVIVAL);
        clear();
        onServer(() -> {
            for (var slot : net.minecraft.world.entity.EquipmentSlot.values()) {
                player().setItemSlot(slot, ItemStack.EMPTY);
            }
            return null;
        });
        // The drone
        for (GameType type : new GameType[] {GameType.CREATIVE, GameType.CREATIVE, GameType.CREATIVE, GameType.CREATIVE, GameType.SPECTATOR, GameType.ADVENTURE}) { // the first more often, because it depends on the moment
            walk();
            face(x, 0, z, 0);
            pause(600);
            put(0, PowerItems.createDrone(5000));
            onServer(() -> held().use(level, player(), InteractionHand.MAIN_HAND));
            waitFor("the drone", 5, this::isDrone);
            pause(700);
            switchTo(type);
            pause(500);
            expect(isDrone(), "the drone flies on in " + type);
            onServer(() -> {
                betterminecraft.power.Drone.stop(player());
                return null;
            });
            waitFor("the end of the drone", 5, () -> !isDrone());
            boolean free = type != GameType.ADVENTURE;
            abilities("landed in " + type, free, type == GameType.SPECTATOR, free);
            expect(onServer(() -> player().position().distanceTo(new Vec3(lab.getX() + x, lab.getY(), lab.getZ() + z))) < 0.5, "back in the body in " + type);
            expect(onServer(() -> level.getEntitiesOfClass(net.minecraft.world.entity.decoration.Mannequin.class, field()).isEmpty()), "no body is left in " + type);
            switchTo(GameType.SURVIVAL);
            clear();
        }
        // Windows of all machines, in creative and in spectator mode
        for (GameType type : new GameType[] {GameType.CREATIVE, GameType.SPECTATOR}) {
            switchTo(GameType.SURVIVAL);
            rest();
            sweep();
            onServer(() -> {
                fill("windows", 0);
                return null;
            });
            switchTo(type);
            onServer(() -> {
                List<String> open = new ArrayList<>();
                for (int i = 0; i < all.size(); i++) {
                    if (machine(all.get(i)) == null && !(level.getBlockEntity(cell(i)) instanceof Container)) {
                        continue;
                    }
                    player().closeContainer();
                    click(ItemStack.EMPTY, cell(i), Direction.UP);
                    if (player().containerMenu != player().inventoryMenu) {
                        open.add(name(i));
                    }
                }
                player().closeContainer();
                System.out.println("PLAYTEST windows in " + type + ": " + open);
                return null;
            });
            pause(500);
            close();
        }
        // The middle mouse button gives the thing itself
        switchTo(GameType.CREATIVE);
        onServer(() -> {
            List<String> wrong = new ArrayList<>();
            for (int i = 0; i < all.size(); i++) {
                for (boolean data : new boolean[] {false, true}) {
                    ItemStack picked = level.getBlockState(cell(i)).getCloneItemStack(level, cell(i), data);
                    if (!picked.is(all.get(i)) || PowerItems.energy(picked) != 0) {
                        wrong.add(name(i) + ": " + picked);
                    }
                }
            }
            expect(wrong.isEmpty(), "picked: " + shorten(wrong));
            return null;
        });
        clear();
        BlockPos wardrobe = cell(all.indexOf(block("oak_wardrobe").asItem()));
        onServer(() -> {
            container(wardrobe).setItem(4, new ItemStack(Items.DIAMOND, 7));
            return null;
        });
        face(wardrobe.getX() + 0.5 - lab.getX(), 0, wardrobe.getZ() + 2 - lab.getZ(), 180);
        pause(700);
        onClient(() -> {
            client.gameMode.handlePickItemFromBlock(wardrobe, true);
            return null;
        });
        waitFor("the wardrobe in the hand", 5, () -> onServer(() -> held().is(block("oak_wardrobe").asItem())));
        onServer(() -> {
            ItemStack copy = held().copy();
            click(copy, cell(ROW * 20 + 10).below(), Direction.UP);
            int diamonds = inside(container(cell(ROW * 20 + 10)), Items.DIAMOND);
            expect(diamonds == 7, "a wardrobe that was picked with its contents has " + diamonds + " diamonds");
            return null;
        });
        rest();
        sweep();
    }

    // --- what is in the way of shots

    private void shots() throws Exception {
        sweep();
        rest();
        BlockPos pos = cell(ROW * 5 + 5);
        double x = pos.getX() + 0.5 - lab.getX();
        double z = pos.getZ() + 0.5 - lab.getZ();
        Map<Block, Boolean> between = new java.util.LinkedHashMap<>();
        between.put(Blocks.AIR, true);
        between.put(Blocks.WATER, true);
        between.put(Blocks.LAVA, true);
        between.put(Blocks.NETHER_PORTAL, true);
        between.put(Blocks.SHORT_GRASS, true);
        between.put(Blocks.GLASS, false);
        between.put(Blocks.OAK_LEAVES, false);
        between.put(Blocks.STONE, false);
        walk();
        for (var one : between.entrySet()) {
            boolean hit = shoots(pos, one.getKey());
            expect(hit == one.getValue(), "a raygun through " + Compat.id(one.getKey()) + (hit ? " hits" : " does not hit"));
        }
        sweep();
        // From the back of a horse, at something on the ground in front of it
        onServer(() -> {
            var horse = Compat.mob(level, "horse");
            horse.setNoAi(true);
            horse.snapTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, 0, 0);
            level.addFreshEntity(horse);
            var pig = Compat.mob(level, "pig");
            pig.setNoAi(true);
            pig.snapTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 3, 0, 0);
            level.addFreshEntity(pig);
            player().snapTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, 0, 0);
            player().startRiding(horse, true, true);
            Vec3 eyes = player().getEyePosition(1);
            Vec3 way = pig.position().add(0, 0.5, 0).subtract(eyes);
            player().setXRot((float) -Math.toDegrees(Math.atan2(way.y, way.z)));
            player().setYRot(0);
            player().setYHeadRot(0);
            float full = horse.getHealth();
            Compat.inventory(player()).setItem(0, PowerItems.create(betterminecraft.power.EnergyWeapon.Kind.STUNNER, 5_000));
            Compat.inventory(player()).setSelectedSlot(0);
            held().use(level, player(), InteractionHand.MAIN_HAND);
            expect(horse.getHealth() == full, "a rider hits their own horse, looking down by " + player().getXRot());
            expect(pig.getHealth() < pig.getMaxHealth(), "a rider hits what is in front of the horse");
            player().stopRiding();
            horse.discard();
            pig.discard();
            return null;
        });
        clear();
        rest();
        sweep();
        // A drone and a suit in water and lava
        for (Block fluid : new Block[] {Blocks.WATER, Blocks.LAVA}) {
            walk();
            face(x, 0, z, 0);
            pause(600);
            put(0, PowerItems.createDrone(5000));
            onServer(() -> held().use(level, player(), InteractionHand.MAIN_HAND));
            waitFor("the drone", 5, this::isDrone);
            pause(500);
            onServer(() -> {
                BlockPos at = player().blockPosition();
                for (BlockPos near : BlockPos.betweenClosed(at.offset(-1, 0, 0), at.offset(1, 1, 1))) {
                    level.setBlock(near, fluid.defaultBlockState(), 2 | 16);
                }
                return null;
            });
            pause(2500);
            expect(isDrone(), "the drone flies in " + Compat.id(fluid));
            onServer(() -> {
                for (BlockPos near : BlockPos.betweenClosed(pos.offset(-6, 0, -6), pos.offset(6, 5, 6))) {
                    level.setBlock(near, Blocks.AIR.defaultBlockState(), 2 | 16);
                }
                betterminecraft.power.Drone.stop(player());
                return null;
            });
            pause(2500);
            expect(onServer(() -> player().getHealth()) == 20 && onServer(() -> player().getRemainingFireTicks()) <= 0, "nobody burns after a flight through " + Compat.id(fluid)
                + ", health " + onServer(() -> player().getHealth()));
            expect(count(PowerItems.createDrone(0).getItem()) == 1, "the drone comes back from " + Compat.id(fluid));
            onServer(() -> {
                player().getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.SCALE);
                return null;
            });
            clear();
        }
        rest();
        sweep();
        floor();
    }

    private boolean shoots(BlockPos pos, Block between) throws Exception {
        face(pos.getX() + 0.5 - lab.getX(), 0, pos.getZ() + 0.5 - lab.getZ(), 0, 0);
        put(0, PowerItems.create(betterminecraft.power.EnergyWeapon.Kind.RAYGUN, 20_000));
        pause(1000);
        return onServer(() -> {
            var cow = Compat.mob(level, "cow");
            cow.setNoAi(true);
            cow.setNoGravity(true);
            cow.snapTo(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 5.5, 0, 0);
            level.addFreshEntity(cow);
            for (BlockPos near : BlockPos.betweenClosed(pos.offset(-1, 0, 2), pos.offset(1, 3, 2))) {
                level.setBlock(near, between.defaultBlockState(), 2 | 16);
            }
            held().use(level, player(), InteractionHand.MAIN_HAND);
            boolean hit = cow.getHealth() < cow.getMaxHealth();
            cow.discard();
            for (BlockPos near : BlockPos.betweenClosed(pos.offset(-1, 0, 2), pos.offset(1, 3, 2))) {
                level.setBlock(near, Blocks.AIR.defaultBlockState(), 2 | 16);
            }
            return hit;
        });
    }

    // --- the Nether and the End

    private ServerLevel world(String id) {
        for (ServerLevel one : client.getSingleplayerServer().getAllLevels()) {
            if (Compat.dimension(one).equals("minecraft:" + id)) {
                return one;
            }
        }
        throw new AssertionError("no " + id);
    }

    /** Goes to a field of its own in another dimension. */
    private void travel(String id, int height) throws Exception {
        onServer(() -> {
            level = world(id);
            lab = new BlockPos(id.equals("overworld") ? 0 : 600, height, 0);
            corner = lab.offset(-SPACE * ROW / 2, 0, -SPACE * ROW / 2);
            player().stopRiding();
            Compat.teleport(player(), level, lab.getX() + 0.5, lab.getY() + HIGH + 15, lab.getZ() + 0.5);
            return null;
        });
        rest();
        waitFor("the field in " + id, 30, () -> onServer(() -> level.isLoaded(corner) && level.isLoaded(corner.offset(SPACE * ROW, 0, SPACE * ROW)))
            && client.level != null && Compat.dimension(client.level).equals("minecraft:" + id));
        floor();
        sweep();
        pause(1500);
    }

    private void dimensions() throws Exception {
        for (String id : new String[] {"the_nether", "the_end"}) {
            step(id, () -> {
                travel(id, 200);
                String when = "in " + id;
                onServer(() -> {
                    fill(when, 0);
                    int diamonds = load();
                    sweepDevicesEnergy();
                    Compat.inventory(player()).setItem(0, ItemStack.EMPTY);
                    for (int i = 0; i < all.size(); i++) {
                        player().gameMode.destroyBlock(cell(i));
                    }
                    compare(when, collect(), 1, diamonds, 1);
                    nothingLeft(when);
                    return null;
                });
                heights();
                pipes();
                // Every machine by itself with a battery beside it, and with what it needs
                sweep();
                onServer(() -> {
                    int i = ROW * 4; // away from the edge, where water would run to
                    for (Machine machine : Machine.values()) {
                        BlockPos pos = cell(i++);
                        click(PowerItems.create(machine, 0), pos.below(), Direction.UP);
                        if (!machine.isPlant() && machine != Machine.LARGE_BATTERY) {
                            click(PowerItems.create(Machine.LARGE_BATTERY, 100_000), pos.east().below(), Direction.UP);
                        }
                        switch (machine) {
                            case GEOTHERMAL -> level.setBlock(pos.below(), Blocks.LAVA.defaultBlockState(), 2 | 16);
                            case WATER -> level.setBlock(pos.east(2), Blocks.WATER.defaultBlockState(), 3);
                            case GENERATOR, BIOREACTOR, REACTOR -> {
                                put(pos.west(), Blocks.CHEST);
                                container(pos.west()).setItem(0, machine == Machine.GENERATOR ? new ItemStack(Items.COAL, 9) : machine == Machine.BIOREACTOR
                                    ? new ItemStack(Items.CARROT, 64) : new ItemStack(PowerItems.uraniumRod(), 2));
                                click(PowerItems.create(Machine.SMALL_BATTERY, 0), pos.east().below(), Direction.UP);
                                if (machine == Machine.REACTOR) {
                                    put(pos.north(), Blocks.WATER);
                                    put(pos.south(), Blocks.WATER);
                                }
                            }
                            default -> { }
                        }
                    }
                    return null;
                });
                pause(5000);
                onServer(() -> {
                    int i = ROW * 4; // away from the edge, where water would run to
                    for (Machine machine : Machine.values()) {
                        BlockPos pos = cell(i++);
                        Device device = grid().at(level, pos);
                        expect(device != null, machine.id + " " + when + " is not in the list");
                        if (device == null) {
                            continue;
                        }
                        String state = betterminecraft.power.PowerGrid.state(device);
                        System.out.println("PLAYTEST " + when + ": " + machine.id + ": " + state + ", made " + device.made);
                        if (List.of(Machine.GEOTHERMAL, Machine.WATER, Machine.GENERATOR, Machine.BIOREACTOR, Machine.REACTOR).contains(machine)) {
                            expect(device.made > 0, machine.id + " " + when + " makes " + device.made + ", " + state);
                        }
                        expect(!state.contains("Not enough electricity"), machine.id + " " + when + ": " + state);
                        if (machine == Machine.SOLAR || machine == Machine.WIND || machine == Machine.LIGHTNING) { // nothing is above it here
                            expect(!state.contains("something is above it") && !state.contains("It is night") && !state.contains("Waits for"), machine.id + " " + when + " says: " + state);
                        }
                        if (machine == Machine.STREET_LIGHT || machine == Machine.LAMP) {
                            expect(level.getBlockState(pos).getValue(BlockStateProperties.LIT), machine.id + " " + when + " is dark");
                        }
                    }
                    return null;
                });
                sweep();
                floor();
                portals(id);
            });
        }
        step("relays", () -> {
            travel("overworld", 200);
            BlockPos here = cell(ROW * 5 + 5);
            onServer(() -> {
                click(PowerItems.create(Machine.LARGE_BATTERY, 100_000), here.below(), Direction.UP);
                click(PowerItems.create(Machine.RELAY, 0), here.east().below(), Direction.UP);
                return null;
            });
            Map<String, BlockPos> far = new HashMap<>();
            for (String id : new String[] {"the_nether", "the_end"}) {
                travel(id, 200);
                onServer(() -> {
                    click(PowerItems.create(Machine.RELAY, 0), cell(0).below(), Direction.UP);
                    click(PowerItems.create(Machine.SMALL_BATTERY, 0), cell(0).east().below(), Direction.UP);
                    far.put(id, cell(0).east());
                    return null;
                });
            }
            waitFor("electricity in all three", 30, () -> onServer(() -> far.entrySet().stream().allMatch(one -> grid().at(world(one.getKey()), one.getValue()).energy > 0)));
            onServer(() -> {
                long sum = grid().at(world("overworld"), here).energy;
                for (var one : far.entrySet()) {
                    sum += grid().at(world(one.getKey()), one.getValue()).energy;
                }
                System.out.println("PLAYTEST between three dimensions: " + sum);
                expect(sum <= 100_000 && sum > 99_000, "relays keep the energy: " + sum);
                return null;
            });
            sweep();
            travel("the_nether", 200);
            sweep();
            travel("overworld", 200);
            sweep();
        });
        step("dragon", () -> {
            travel("the_end", 200);
            onServer(() -> {
                fill("dragon", 0);
                int loaded = load();
                var dragon = net.minecraft.world.entity.EntityTypes.ENDER_DRAGON.create(level, net.minecraft.world.entity.EntitySpawnReason.EVENT);
                dragon.setPos(Compat.center(corner));
                java.lang.reflect.Method walls = dragon.getClass().getDeclaredMethod("checkWalls", ServerLevel.class, AABB.class);
                walls.setAccessible(true);
                for (int i = 0; i < all.size(); i++) {
                    walls.invoke(dragon, level, new AABB(cell(i)).deflate(0.1));
                }
                dragon.discard();
                List<String> stands = new ArrayList<>();
                for (int i = 0; i < all.size(); i++) {
                    if (!level.getBlockState(cell(i)).isAir()) {
                        stands.add(name(i));
                    }
                }
                System.out.println("PLAYTEST a dragon leaves " + shorten(stands) + ", contents " + loaded);
                return null;
            });
            pause(2500);
            onServer(() -> {
                Map<String, Integer> tally = tally(collect());
                System.out.println("PLAYTEST after the dragon: " + tally.size() + " kinds, diamonds " + tally.get("minecraft:diamond"));
                for (Machine machine : Machine.values()) {
                    int count = tally.getOrDefault("bmm:" + machine.id, 0);
                    expect(count == 1, "a dragon that flies through " + machine.id + " leaves " + count);
                }
                nothingLeft("dragon");
                return null;
            });
            sweep();
        });
        travel("overworld", 200);
    }

    /** What else lives around the player. */
    private List<String> guests() {
        return Compat.level(player()).getEntitiesOfClass(net.minecraft.world.entity.Mob.class, player().getBoundingBox().inflate(16)).stream()
            .map(mob -> Compat.id(mob) + " at " + Math.round(mob.distanceTo(player()))).toList();
    }

    /** Vehicles with and without a driver, the drone and the suit in every kind of portal. */
    private void portals(String from) throws Exception {
        boolean end = from.equals("the_end");
        onServer(() -> player().seenCredits = true);
        BlockPos pos = cell(ROW * 5 + 5);
        // A portal may end in a cave with a monster spawner, which gamerules for mobs do not stop, and monsters come back through it
        String difficulty = onServer(() -> level.getDifficulty().getSerializedName());
        console("difficulty peaceful");
        for (String gate : end ? new String[] {"end_gateway", "end_portal"} : new String[] {"nether_portal"}) {
            for (var kind : betterminecraft.vehicle.ElectricVehicle.Kind.values()) {
                for (boolean driven : new boolean[] {false, true}) {
                    String when = kind.id + (driven ? " with its driver" : "") + " through " + gate + " in " + from;
                    ServerLevel start = level;
                    BlockPos exit = cell(ROW * 15 + 15);
                    Entity vehicle = onServer(() -> vehicle(level, kind, new Vec3(pos.getX() + 0.5, pos.getY() + 0.1, pos.getZ() + 0.5), 34_567));
                    if (driven) {
                        walk();
                        face(pos.getX() + 0.5 - lab.getX(), 1, pos.getZ() + 0.5 - lab.getZ(), 0);
                        pause(500);
                        onServer(() -> player().startRiding(vehicle));
                        pause(500);
                    }
                    onServer(() -> {
                        for (int up = 0; up <= 1; up++) {
                            level.setBlock(pos.above(up), BuiltInRegistries.BLOCK.getValue(net.minecraft.resources.Identifier.withDefaultNamespace(gate)).defaultBlockState(), 2 | 16);
                            if (level.getBlockEntity(pos.above(up)) instanceof net.minecraft.world.level.block.entity.TheEndGatewayBlockEntity gateway) {
                                gateway.setExitPosition(exit, true);
                            }
                        }
                        return null;
                    });
                    pause(driven ? 9000 : 4000);
                    onServer(() -> {
                        List<Entity> found = new ArrayList<>();
                        client.getSingleplayerServer().getAllLevels().forEach(one -> found.addAll(vehicles(one)));
                        System.out.println("PLAYTEST " + when + ": " + found.stream().map(one -> Compat.dimension(one.level()) + " " + one.blockPosition().toShortString()
                            + " " + ((betterminecraft.vehicle.ElectricVehicle) one).energy() + " E").toList() + ", the player is in " + Compat.dimension(Compat.level(player()))
                            + (driven ? ", rides " + (player().getVehicle() != null) : "") + ", mobs near the player: " + guests());
                        expect(found.size() <= 1 && (found.size() == 1 || !driven), when + ": " + found.size() + " afterwards"); // where nobody is, nothing is loaded
                        for (Entity one : found) {
                            int energy = ((betterminecraft.vehicle.ElectricVehicle) one).energy();
                            expect(energy <= 34_567 && energy > 33_000, when + ": has " + energy);
                            boolean through = one.level() != start || one.blockPosition().distManhattan(exit) < 9;
                            expect(through, when + ": did not go through");
                            if (driven) {
                                expect(player().getVehicle() == one, when + ": the driver was left behind");
                            }
                            one.ejectPassengers();
                            one.discard();
                        }
                        player().stopRiding();
                        for (BlockPos near : BlockPos.betweenClosed(player().blockPosition().offset(-3, -3, -3), player().blockPosition().offset(3, 3, 3))) {
                            if (Compat.level(player()).getBlockState(near).is(Blocks.NETHER_PORTAL)) { // or it takes the player back at once
                                Compat.level(player()).setBlock(near, Blocks.AIR.defaultBlockState(), 2 | 16);
                            }
                        }
                        for (int up = 0; up <= 1; up++) {
                            start.setBlock(pos.above(up), Blocks.AIR.defaultBlockState(), 2 | 16);
                        }
                        return null;
                    });
                    pause(1000);
                    travel(from, 200);
                }
            }
            walkers(from, gate, pos);
        }
        console("difficulty " + difficulty);
    }

    private void walkers(String from, String gate, BlockPos pos) throws Exception {
        // A drone does not go through, because its body stays here
        System.out.println("PLAYTEST before the drone in " + gate + ", mobs near the player: " + onServer(this::guests));
        walk();
        face(pos.getX() + 0.5 - lab.getX(), 0, pos.getZ() + 0.5 - lab.getZ(), 0);
        pause(700);
        put(0, PowerItems.createDrone(5000));
        onServer(() -> held().use(level, player(), InteractionHand.MAIN_HAND));
        waitFor("the drone", 5, this::isDrone);
        pause(700);
        onServer(() -> {
            player().seenCredits = false;
            BlockPos at = player().blockPosition();
            for (BlockPos near : BlockPos.betweenClosed(at.offset(-1, 0, -1), at.offset(1, 1, 1))) {
                level.setBlock(near, BuiltInRegistries.BLOCK.getValue(net.minecraft.resources.Identifier.withDefaultNamespace(gate)).defaultBlockState(), 2 | 16);
            }
            return null;
        });
        pause(6000);
        boolean left = onServer(() -> Compat.level(player()) != level || player().isRemoved() || player().wonGame);
        System.out.println("PLAYTEST a drone in " + gate + ": " + onServer(() -> player().position().subtract(Vec3.atLowerCornerOf(pos)) + " in " + level.getBlockState(player().blockPosition())
            + ", removed " + player().isRemoved() + ", won " + player().wonGame + ", " + Compat.dimension(Compat.level(player()))) + ", flies " + isDrone());
        expect(isDrone() && !left, "a drone stays on this side of " + gate);
        if (left) { // the game shows its end, and afterwards the player begins again
            close();
            pause(3000);
            travel(from, 200);
            return;
        }
        onServer(() -> {
            for (BlockPos near : BlockPos.betweenClosed(pos.offset(-5, 0, -5), pos.offset(5, 6, 5))) {
                level.setBlock(near, Blocks.AIR.defaultBlockState(), 2 | 16);
            }
            betterminecraft.power.Drone.stop(player());
            return null;
        });
        waitFor("the landing", 5, () -> !isDrone());
        pause(500);
        expect(onServer(() -> player().distanceToSqr(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5)) < 1, "back in the body beside " + gate);
        clear();
        // The suit flies through
        onServer(() -> player().seenCredits = true);
        wearSuit(5000);
        face(pos.getX() + 0.5 - lab.getX(), 2, pos.getZ() + 0.5 - lab.getZ(), 0);
        fly();
        ServerLevel start = level;
        onServer(() -> {
            BlockPos at = player().blockPosition().above(); // the End's portal is flat, and the feet are above it
            level.setBlock(at, BuiltInRegistries.BLOCK.getValue(net.minecraft.resources.Identifier.withDefaultNamespace(gate)).defaultBlockState(), 2 | 16);
            if (level.getBlockEntity(at) instanceof net.minecraft.world.level.block.entity.TheEndGatewayBlockEntity gateway) {
                gateway.setExitPosition(cell(ROW * 15 + 15), true);
            }
            return null;
        });
        List<String> way = new ArrayList<>();
        for (int time = 0; time < 45; time++) {
            pause(200);
            String now = onServer(() -> {
                Vec3 at = player().position().subtract(Vec3.atLowerCornerOf(pos));
                var source = player().getLastDamageSource();
                return Compat.dimension(Compat.level(player())) + " " + Math.round(at.x * 2) / 2.0 + " " + Math.round(at.y * 2) / 2.0 + " " + Math.round(at.z * 2) / 2.0 + " health " + player().getHealth()
                    + (source == null ? "" : " by " + source.type().msgId() + " of " + source.getEntity()) + " " + guests();
            });
            if (way.isEmpty() || !way.get(way.size() - 1).equals(now)) {
                way.add(now);
            }
        }
        close();
        onServer(() -> {
            System.out.println("PLAYTEST the suit after " + gate + ": " + Compat.dimension(Compat.level(player())) + ", flies " + Compat.abilities(player()).flying + ", on its way " + way);
            expect(Compat.level(player()) != start || gate.equals("end_gateway"), "the suit goes through " + gate);
            expect(Compat.abilities(player()).mayfly && way.stream().allMatch(now -> now.contains(" health 20.0")), "the suit works after " + gate + ", and nothing hurts its player");
            return null;
        });
        expect(onClient(() -> Compat.abilities(client.player).mayfly), "the client knows the suit after " + gate);
        onServer(() -> {
            for (var slot : net.minecraft.world.entity.EquipmentSlot.values()) {
                player().setItemSlot(slot, ItemStack.EMPTY);
            }
            return null;
        });
        travel(from, 200);
    }

    // --- what is left

    private void corners() throws Exception {
        sweep();
        rest();
        BlockPos pos = cell(ROW * 5 + 5);
        // Blown up, and built again at once
        onServer(() -> {
            click(PowerItems.create(Machine.LARGE_BATTERY, 100_000), pos.below(), Direction.UP);
            click(PowerItems.create(Machine.MINER, 0), pos.east(3).below(), Direction.UP);
            grid().at(level, pos.east(3)).out.put("diamond", 5);
            for (BlockPos one : new BlockPos[] {pos, pos.east(3)}) {
                level.setBlock(one, Blocks.AIR.defaultBlockState(), 3);
            }
            click(PowerItems.create(Machine.LARGE_BATTERY, 7), pos.below(), Direction.UP);
            click(PowerItems.create(Machine.MINER, 0), pos.east(3).below(), Direction.UP);
            return null;
        });
        pause(2300);
        onServer(() -> {
            List<ItemStack> found = collect();
            Map<String, Integer> tally = tally(found);
            expect(tally.equals(Map.of("bmm:large_battery", 1, "bmm:auto_miner", 1, "minecraft:diamond", 5)), "machines that were built again at once: the old ones leave " + tally);
            expect(grid().at(level, pos).energy == 7, "the new battery has its own energy, " + grid().at(level, pos).energy);
            return null;
        });
        sweep();
        // A cable through water
        onServer(() -> {
            for (BlockPos near : BlockPos.betweenClosed(pos.offset(-1, 0, -1), pos.offset(8, 2, 1))) {
                level.setBlock(near, Blocks.WATER.defaultBlockState(), 2 | 16);
            }
            click(PowerItems.create(Machine.LARGE_BATTERY, 100_000), pos.below(), Direction.UP);
            for (int i = 1; i < 6; i++) {
                click(PowerItems.create(Machine.CONDUIT, 0), pos.east(i).below(), Direction.UP);
            }
            click(PowerItems.create(Machine.SMALL_BATTERY, 0), pos.east(6).below(), Direction.UP);
            return null;
        });
        pause(3500);
        onServer(() -> {
            expect(grid().at(level, pos.east(6)).energy > 0, "a conduit works under water");
            return null;
        });
        sweep();
        // Two people at most, and nothing is left when the vehicle breaks below them
        for (var kind : betterminecraft.vehicle.ElectricVehicle.Kind.values()) {
            onServer(() -> {
                Entity vehicle = vehicle(level, kind, new Vec3(pos.getX() + 0.5, pos.getY() + 0.01, pos.getZ() + 0.5), 1000);
                List<Entity> pigs = new ArrayList<>();
                for (int i = 0; i < 3; i++) {
                    var pig = Compat.mob(level, "pig");
                    pig.snapTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
                    level.addFreshEntity(pig);
                    pig.startRiding(vehicle);
                    pigs.add(pig);
                }
                expect(vehicle.getPassengers().size() == 2, kind.id + " takes " + vehicle.getPassengers().size() + " pigs");
                for (int i = 0; i < 20 && !vehicle.isRemoved(); i++) {
                    vehicle.hurtServer(level, level.damageSources().playerAttack(player()), 1);
                }
                expect(vehicle.isRemoved() && pigs.stream().allMatch(pig -> pig.getVehicle() == null && pig.isAlive()), kind.id + " breaks below its passengers");
                expect(collect().size() == 1, kind.id + " with passengers leaves one item");
                pigs.forEach(Entity::discard);
                // Beyond the top of the world, and below its bottom
                vehicle(level, kind, new Vec3(pos.getX() + 0.5, level.getMaxY() + 30, pos.getZ() + 0.5), 1000);
                vehicle(level, kind, new Vec3(pos.getX() + 4.5, level.getMinY() - 70, pos.getZ() + 0.5), 1000);
                return null;
            });
            pause(1500);
            onServer(() -> {
                List<Entity> found = vehicles(level);
                expect(found.size() == 1 && found.get(0).getY() > level.getMaxY(), kind.id + ": above the world it stays, below it is lost, " + found.size() + " are left");
                found.forEach(Entity::discard);
                // On a lead
                Entity vehicle = vehicle(level, kind, new Vec3(pos.getX() + 0.5, pos.getY() + 0.01, pos.getZ() + 0.5), 1000);
                boolean leash = vehicle instanceof net.minecraft.world.entity.Leashable one && one.canBeLeashed();
                System.out.println("PLAYTEST " + kind.id + " can be on a lead: " + leash);
                if (leash) {
                    var pig = Compat.mob(level, "pig");
                    pig.setNoAi(true);
                    pig.snapTo(pos.getX() + 7.5, pos.getY(), pos.getZ() + 0.5);
                    level.addFreshEntity(pig);
                    ((net.minecraft.world.entity.Leashable) vehicle).setLeashedTo(pig, true);
                }
                return null;
            });
            pause(1500);
            onServer(() -> {
                expect(vehicles(level).size() == 1 && ((betterminecraft.vehicle.ElectricVehicle) vehicles(level).get(0)).energy() == 1000, kind.id + " on a lead");
                vehicles(level).forEach(Entity::discard);
                level.getEntitiesOfClass(net.minecraft.world.entity.animal.Animal.class, field()).forEach(Entity::discard);
                collect();
                return null;
            });
        }
        // A reactor that melts, with everything else around it
        floor();
        List<ItemStack> found = new ArrayList<>();
        int around = onServer(() -> {
            int placed = 0;
            for (int i = 0; i < all.size() && placed < 60; i += i < 40 ? 1 : 13) {
                BlockPos at = pos.offset(placed % 8 - 4, 0, placed / 8 - 4);
                if (at.equals(pos) || machine(all.get(i)) != null && machine(all.get(i)).id.contains("light")) {
                    placed++;
                    continue;
                }
                click(fresh(all.get(i)), at.below(), Direction.UP);
                placed++;
            }
            click(PowerItems.create(Machine.REACTOR, 0), pos.below(), Direction.UP);
            int machines = devices().size() - 1;
            grid().at(level, pos).heat = 200;
            return machines;
        });
        // Its fire burns what falls into it, so it is put out before the machines are missed
        for (int time = 0; time < 200 && onServer(() -> level.getBlockState(pos).is(block("nuclear_reactor"))); time++) {
            Thread.sleep(10);
        }
        int flames = onServer(() -> {
            int count = 0;
            for (BlockPos near : BlockPos.betweenClosed(pos.offset(-16, -8, -16), pos.offset(16, 10, 16))) {
                if (level.getBlockState(near).is(Blocks.FIRE)) {
                    level.setBlock(near, Blocks.AIR.defaultBlockState(), 2 | 16);
                    count++;
                }
            }
            return count;
        });
        System.out.println("PLAYTEST a reactor melts and lights " + flames + " fires");
        pause(4000);
        onServer(() -> {
            found.addAll(collect());
            int machines = found.stream().filter(stack -> machine(stack.getItem()) != null).mapToInt(ItemStack::getCount).sum();
            long stand = devices().size();
            System.out.println("PLAYTEST a reactor melts beside " + around + " machines: " + machines + " fall out, " + stand + " stand");
            expect(machines + stand == around, "a reactor melts beside " + around + " machines: " + machines + " fall out, " + stand + " stand");
            expect(devices().stream().allMatch(device -> level.getBlockState(device.pos).is(((BlockItem) PowerItems.item(device.machine)).getBlock())), "the list is right after the reactor");
            return null;
        });
        sweep();
        floor();
        // Flags on scaffolding, and scaffolding that goes away
        onServer(() -> {
            put(pos, Blocks.SCAFFOLDING);
            click(new ItemStack(betterminecraft.flag.Flag.all().get(0)), pos, Direction.UP);
            boolean stood = !level.getBlockState(pos.above()).isAir();
            level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
            int count = collect().size();
            System.out.println("PLAYTEST a flag on scaffolding: " + stood);
            expect(count == (stood ? 1 : 0) && level.getBlockState(pos.above()).isAir(), "a flag on scaffolding leaves " + count);
            return null;
        });
        // Extra slots while the mode changes
        int columns = onServer(() -> extra().columns());
        if (columns == 0) {
            onServer(() -> {
                extra().buy();
                return null;
            });
        }
        onServer(() -> {
            for (int i = 0; i < extra().size(); i++) {
                extra().setItem(i, new ItemStack(Items.EMERALD, 3));
            }
            return null;
        });
        for (GameType type : new GameType[] {GameType.CREATIVE, GameType.SPECTATOR, GameType.ADVENTURE, GameType.SURVIVAL}) {
            switchTo(type);
            pause(700);
            int emeralds = countAll(Items.EMERALD);
            expect(emeralds == 3 * onServer(() -> extra().size()), "extra slots in " + type + " hold " + emeralds);
        }
        onServer(() -> {
            extra().clearContent();
            return null;
        });
        // At the edge of the world
        walk();
        clear();
        face(pos.getX() + 0.5 - lab.getX(), 0, pos.getZ() + 0.5 - lab.getZ(), 0);
        onServer(() -> {
            console0("worldborder center " + (pos.getX() + 0.5) + " " + (pos.getZ() - 4.0));
            console0("worldborder set 10");
            return null;
        });
        pause(800);
        put(0, PowerItems.createDrone(5000));
        onServer(() -> held().use(level, player(), InteractionHand.MAIN_HAND));
        waitFor("the drone", 5, this::isDrone);
        pause(1000);
        hold(client.options.keyUp, 1500);
        System.out.println("PLAYTEST a drone at the border: " + onServer(() -> player().position().subtract(Vec3.atLowerCornerOf(pos))));
        expect(onServer(() -> level.getWorldBorder().isWithinBounds(player().position())), "a drone stays inside the border of the world");
        onServer(() -> {
            betterminecraft.power.Drone.stop(player());
            return null;
        });
        waitFor("the landing", 5, () -> !isDrone());
        pause(500);
        expect(onServer(() -> level.getWorldBorder().isWithinBounds(player().position()) && player().getHealth() == 20), "nobody is hurt at the border");
        clear();
        wearSuit(5000);
        face(pos.getX() + 0.5 - lab.getX(), 3, pos.getZ() - 0.5 - lab.getZ(), 0);
        fly();
        hold(client.options.keyUp, 1500);
        expect(onServer(() -> level.getWorldBorder().isWithinBounds(player().position())), "the suit stays inside the border of the world");
        onServer(() -> {
            console0("worldborder set 59999968");
            console0("worldborder center 0 0");
            for (var slot : net.minecraft.world.entity.EquipmentSlot.values()) {
                player().setItemSlot(slot, ItemStack.EMPTY);
            }
            return null;
        });
        rest();
        sweep();
    }


    // --- the real things, instead of what they do

    /** Waits, and picks up at once what falls out, so that nothing burns or is blown up later. */
    private List<ItemStack> gather(int millis) throws Exception {
        List<ItemStack> found = new ArrayList<>();
        for (long end = System.nanoTime() + millis * 1_000_000L; System.nanoTime() < end;) {
            found.addAll(onServer(this::collect));
            Thread.sleep(20);
        }
        return found;
    }

    /** What stands and what fell out together must be what was there. Furniture may be lost, as blocks of the game are. */
    private int account(String when, List<ItemStack> found, int loaded, boolean lossy) {
        Map<String, Integer> tally = tally(found);
        List<String> wrong = new ArrayList<>();
        int gone = 0;
        int inside = 0;
        for (int i = 0; i < all.size(); i++) {
            boolean stands = level.getBlockState(cell(i)).getBlock() == all.get(i).getBlock();
            int count = tally.getOrDefault(Compat.id(all.get(i)), 0) + (stands ? 1 : 0);
            gone += stands ? 0 : 1;
            if (count != 1 && !(count == 0 && lossy && machine(all.get(i)) == null)) {
                wrong.add(count + " x " + name(i));
            }
            if (stands && level.getBlockEntity(cell(i)) instanceof Container container) {
                inside += inside(container, Items.DIAMOND);
            }
            Device device = grid().at(level, cell(i));
            if (stands != (device != null) && machine(all.get(i)) != null) {
                wrong.add(name(i) + (stands ? " stands, but is not in the list" : " is still in the list"));
            }
            inside += device == null ? 0 : device.out.getOrDefault("diamond", 0);
        }
        expect(wrong.isEmpty(), when + ": " + shorten(wrong));
        int out = tally.getOrDefault("minecraft:diamond", 0);
        System.out.println("PLAYTEST " + when + ": " + gone + " of " + all.size() + " are gone, contents " + out + " outside and " + inside + " inside of " + loaded);
        expect(out + inside == loaded, when + ": contents: " + out + " outside and " + inside + " inside of " + loaded);
        List<String> rest = standing(true).stream().filter(what -> !what.startsWith("no ")).toList();
        expect(rest.isEmpty(), when + ": left behind: " + shorten(rest));
        return gone;
    }

    private int flames(BlockPos around) {
        int count = 0;
        for (BlockPos near : BlockPos.betweenClosed(around.offset(-9, -7, -9), around.offset(9, 9, 9))) {
            if (level.getBlockState(near).is(Blocks.FIRE)) {
                level.setBlock(near, Blocks.AIR.defaultBlockState(), 2 | 16);
                count++;
            }
        }
        return count;
    }

    /** Each source beside a battery, a miner, a street light that shines, a shower and a wardrobe. */
    private void blasts(String... sources) throws Exception {
        for (String source : sources) {
            boolean fire = source.equals("bed") || source.equals("respawn anchor");
            for (boolean put : fire ? new boolean[] {true, false} : new boolean[] {true}) { // the fire of beds and anchors
                String when = source + (put ? "" : ", again");
                sweep();
                floor();
                rest();
                BlockPos at = cell(ROW * 10 + 10);
                Map<BlockPos, Item> stood = new java.util.LinkedHashMap<>();
                onServer(() -> {
                    for (BlockPos near : BlockPos.betweenClosed(at.offset(-14, -6, -14), at.offset(14, -6, 14))) {
                        level.setBlock(near, Blocks.SMOOTH_STONE.defaultBlockState(), 2 | 16); // for what falls through the hole
                    }
                    stood.put(at.offset(1, 0, 1), PowerItems.item(Machine.LARGE_BATTERY));
                    stood.put(at.south(), PowerItems.item(Machine.STREET_LIGHT));
                    stood.put(at.north(), PowerItems.item(Machine.MINER));
                    stood.put(at.west(), block("oak_wardrobe").asItem());
                    stood.put(at.east(), block("shower").asItem());
                    for (var one : stood.entrySet()) {
                        Machine machine = machine(one.getValue());
                        click(machine == null ? new ItemStack(one.getValue()) : PowerItems.create(machine, machine == Machine.LARGE_BATTERY ? 50_000 : 0), one.getKey().below(), Direction.UP);
                        expect(level.getBlockState(one.getKey()).getBlock().asItem() == one.getValue(), when + ": " + one.getValue() + " stands");
                    }
                    Container wardrobe = container(at.west());
                    for (int i = 0; i < wardrobe.getContainerSize(); i++) {
                        wardrobe.setItem(i, new ItemStack(Items.DIAMOND, 2));
                    }
                    grid().at(level, at.north()).out.put("emerald", 200);
                    return wardrobe.getContainerSize();
                });
                int diamonds = onServer(() -> inside(container(at.west()), Items.DIAMOND));
                console("time set midnight");
                pause(2500);
                boolean shone = onServer(() -> level.getBlockState(at.south()).getValue(BlockStateProperties.LIT));
                expect(shone, when + ": the street light shines before");
                onServer(() -> {
                    Vec3 center = Vec3.atBottomCenterOf(at);
                    switch (source) {
                        case "creeper" -> {
                            var creeper = (net.minecraft.world.entity.monster.Creeper) Compat.mob(level, "creeper");
                            creeper.setNoAi(true);
                            creeper.snapTo(center.x, center.y, center.z);
                            level.addFreshEntity(creeper);
                            creeper.ignite();
                        }
                        case "end crystal" -> {
                            var crystal = new net.minecraft.world.entity.boss.enderdragon.EndCrystal(level, center.x, center.y, center.z);
                            level.addFreshEntity(crystal);
                            crystal.hurtServer(level, level.damageSources().playerAttack(player()), 1);
                        }
                        case "tnt" -> {
                            put(at, Blocks.TNT);
                            click(new ItemStack(Items.FLINT_AND_STEEL), at, Direction.UP);
                        }
                        case "tnt minecart" -> {
                            level.setBlock(at, Blocks.RAIL.defaultBlockState(), 2);
                            var cart = net.minecraft.world.entity.EntityTypes.TNT_MINECART.create(level, net.minecraft.world.entity.EntitySpawnReason.EVENT);
                            cart.setPos(center.x, center.y + 0.1, center.z);
                            level.addFreshEntity(cart);
                            cart.primeFuse(null);
                        }
                        case "respawn anchor" -> {
                            level.setBlock(at, Blocks.RESPAWN_ANCHOR.defaultBlockState().setValue(net.minecraft.world.level.block.RespawnAnchorBlock.CHARGE, 4), 3);
                            click(ItemStack.EMPTY, at, Direction.UP);
                        }
                        case "bed" -> {
                            level.setBlock(at.above(), BuiltInRegistries.BLOCK.getValue(net.minecraft.resources.Identifier.withDefaultNamespace("red_bed")).defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.WEST)
                                .setValue(BlockStateProperties.BED_PART, net.minecraft.world.level.block.state.properties.BedPart.HEAD), 2 | 16);
                            level.setBlock(at.above().east(), BuiltInRegistries.BLOCK.getValue(net.minecraft.resources.Identifier.withDefaultNamespace("red_bed")).defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.WEST), 2 | 16);
                            click(ItemStack.EMPTY, at.above(), Direction.UP);
                        }
                        default -> throw new AssertionError(source);
                    }
                    return null;
                });
                List<ItemStack> found = new ArrayList<>();
                int lit = 0;
                for (int time = 0; time < 700; time++) {
                    lit += put ? onServer(() -> flames(at)) : 0;
                    found.addAll(onServer(this::collect));
                    Thread.sleep(10);
                }
                console("time set noon");
                int flames = lit;
                onServer(() -> {
                    Map<String, Integer> tally = tally(found);
                    List<String> report = new ArrayList<>();
                    for (var one : stood.entrySet()) {
                        boolean stands = level.getBlockState(one.getKey()).getBlock().asItem() == one.getValue();
                        int count = tally.getOrDefault(Compat.id(one.getValue()), 0);
                        report.add(Compat.id(one.getValue()).replace("bmm:", "") + (stands ? " stands" : " gives " + count));
                        boolean machine = machine(one.getValue()) != null;
                        boolean sure = put && machine || source.startsWith("tnt");
                        expect(count + (stands ? 1 : 0) <= 1 && (!sure || count + (stands ? 1 : 0) == 1), when + ": " + Compat.id(one.getValue()) + ", stands " + stands + ", " + count + " fall out");
                        expect(!machine || (grid().at(level, one.getKey()) != null) == stands, when + ": the list of machines is right about " + one.getValue());
                    }
                    boolean wardrobe = level.getBlockEntity(at.west()) instanceof Container;
                    int left = tally.getOrDefault("minecraft:diamond", 0) + (wardrobe ? inside(container(at.west()), Items.DIAMOND) : 0);
                    int emeralds = tally.getOrDefault("minecraft:emerald", 0) + (grid().at(level, at.north()) == null ? 0 : grid().at(level, at.north()).out.getOrDefault("emerald", 0));
                    int poles = 0;
                    int lights = 0;
                    for (BlockPos near : BlockPos.betweenClosed(at.offset(-6, -6, -6), at.offset(6, 9, 6))) {
                        poles += Compat.id(level.getBlockState(near).getBlock()).endsWith("_pole") ? 1 : 0;
                        lights += level.getBlockState(near).is(Blocks.LIGHT) ? 1 : 0;
                    }
                    boolean light = level.getBlockState(at.south()).getBlock().asItem() == PowerItems.item(Machine.STREET_LIGHT);
                    System.out.println("PLAYTEST blast of " + when + ": " + report + ", contents " + left + " of " + diamonds + " and " + emeralds + " of 200, fires " + flames
                        + ", poles " + poles + ", light " + lights);
                    expect(!put || left == diamonds && emeralds == 200, when + ": contents " + left + " of " + diamonds + " and " + emeralds + " of 200");
                    expect(light ? poles > 0 : poles == 0 && lights == 0, when + ": the light stands " + light + ", with " + poles + " poles and " + lights + " invisible lights");
                    found.stream().filter(stack -> stack.is(PowerItems.item(Machine.LARGE_BATTERY))).forEach(stack ->
                        expect(PowerItems.energy(stack) <= 25_000 && PowerItems.energy(stack) > 24_000, when + ": the battery comes back with " + PowerItems.energy(stack)));
                    level.getEntitiesOfClass(Entity.class, field(), entity -> !(entity instanceof net.minecraft.world.entity.player.Player)).forEach(Entity::discard);
                    for (BlockPos near : BlockPos.betweenClosed(at.offset(-14, -6, -14), at.offset(14, -2, 14))) {
                        level.setBlock(near, Blocks.AIR.defaultBlockState(), 2 | 16);
                    }
                    return null;
                });
            }
        }
        sweep();
        floor();
    }

    /** Alive, and with its own will. */
    private void dragonFlight() throws Exception {
        sweep();
        int loaded = onServer(() -> {
            fill("a living dragon", 0);
            return load();
        });
        List<ItemStack> found = new ArrayList<>();
        for (int pass = 0; pass < 3; pass++) {
            double z = corner.getZ() + 6 + pass * 14;
            var dragon = onServer(() -> {
                var one = net.minecraft.world.entity.EntityTypes.ENDER_DRAGON.create(level, net.minecraft.world.entity.EntitySpawnReason.EVENT);
                one.setFightOrigin(lab);
                one.snapTo(corner.getX() - 30, corner.getY() + 0.2, z, 90, 0);
                level.addFreshEntity(one);
                one.getPhaseManager().setPhase(net.minecraft.world.entity.boss.enderdragon.phases.EnderDragonPhase.CHARGING_PLAYER);
                one.getPhaseManager().getPhase(net.minecraft.world.entity.boss.enderdragon.phases.EnderDragonPhase.CHARGING_PLAYER)
                    .setTarget(new Vec3(corner.getX() + SPACE * ROW + 30, corner.getY() + 0.2, z));
                return one;
            });
            for (int i = 0; i < 4; i++) {
                found.addAll(gather(2000));
                System.out.println("PLAYTEST the dragon is at " + onServer(() -> dragon.position().subtract(Vec3.atLowerCornerOf(corner)) + " " + dragon.getPhaseManager().getCurrentPhase().getPhase()));
            }
            onServer(() -> {
                dragon.discard();
                return null;
            });
        }
        found.addAll(gather(2000));
        int gone = onServer(() -> account("a living dragon", found, loaded, true));
        expect(gone > 10, "the dragon flew through something, " + gone);
        sweep();
        floor();
    }

    private void witherFight() throws Exception {
        sweep();
        int loaded = onServer(() -> {
            fill("a wither", 0);
            return load();
        });
        List<ItemStack> found = new ArrayList<>();
        var wither = onServer(() -> {
            for (int i = 0; i < 12; i++) {
                var cow = Compat.mob(level, "cow");
                cow.snapTo(corner.getX() + 10.5 + i % 4 * 16, corner.getY(), corner.getZ() + 10.5 + i / 4 * 16);
                level.addFreshEntity(cow);
            }
            var one = net.minecraft.world.entity.EntityTypes.WITHER.create(level, net.minecraft.world.entity.EntitySpawnReason.EVENT);
            one.snapTo(cell(ROW * 5 + 5).getX() + 2, corner.getY(), cell(ROW * 5 + 5).getZ() + 2);
            level.addFreshEntity(one);
            return one;
        });
        // It breaks what it touches, a second after somebody hurt it
        for (int i = 0; i < 8; i++) {
            BlockPos at = cell(ROW * (2 + i * 2) + 2 + i * 2);
            onServer(() -> wither.hurtServer(level, level.damageSources().playerAttack(player()), 1));
            for (int time = 0; time < 15; time++) {
                onServer(() -> {
                    wither.snapTo(at.getX() + 1.8, at.getY() + 0.1, at.getZ() + 1.8);
                    wither.setDeltaMovement(Vec3.ZERO);
                    return null;
                });
                found.addAll(gather(100));
            }
        }
        int touched = onServer(() -> (int) java.util.stream.IntStream.range(0, all.size()).filter(i -> level.getBlockState(cell(i)).getBlock() != all.get(i).getBlock()).count());
        // And its skulls, blue ones as well
        for (int i = 0; i < 6; i++) {
            BlockPos at = cell(ROW * (3 + i * 2) + 15 - i);
            boolean blue = i % 2 == 0;
            onServer(() -> {
                var skull = net.minecraft.world.entity.EntityTypes.WITHER_SKULL.create(level, net.minecraft.world.entity.EntitySpawnReason.EVENT);
                skull.setOwner(wither);
                skull.setDangerous(blue);
                skull.snapTo(at.getX() + 0.5, at.getY() + 6, at.getZ() + 0.5);
                skull.setDeltaMovement(0, -0.8, 0);
                level.addFreshEntity(skull);
                return null;
            });
            found.addAll(gather(700));
        }
        System.out.println("PLAYTEST the wither broke " + touched + " by touching them");
        expect(touched > 5, "the wither breaks what it touches, " + touched);
        onServer(() -> {
            wither.discard();
            level.getEntitiesOfClass(Entity.class, field(), entity -> !(entity instanceof net.minecraft.world.entity.player.Player) && !(entity instanceof ItemEntity)).forEach(Entity::discard);
            return null;
        });
        found.addAll(gather(2000));
        int gone = onServer(() -> account("a wither", found, loaded, true));
        expect(gone > 3, "the wither breaks something, " + gone);
        sweep();
        floor();
    }

    /** Things that nobody picks up. */
    private void lostThings() throws Exception {
        sweep();
        rest();
        List<ItemStack> things = List.of(PowerItems.create(Machine.LARGE_BATTERY, 500), PowerItems.create(Machine.STREET_LIGHT, 0), new ItemStack(block("red_sofa")),
            betterminecraft.vehicle.Vehicles.create(betterminecraft.vehicle.ElectricVehicle.Kind.HELICOPTER, 500), PowerItems.createDrone(500), new ItemStack(Items.STONE));
        java.lang.reflect.Field age = ItemEntity.class.getDeclaredField("age");
        age.setAccessible(true);
        List<ItemEntity> below = new ArrayList<>();
        List<ItemEntity> old = new ArrayList<>();
        List<ItemEntity> young = new ArrayList<>();
        onServer(() -> {
            for (int i = 0; i < things.size(); i++) {
                Vec3 at = Compat.center(cell(i));
                below.add(new ItemEntity(level, at.x, level.getMinY() - 60, at.z, things.get(i).copy(), 0, 0, 0));
                old.add(new ItemEntity(level, at.x, at.y, at.z, things.get(i).copy(), 0, 0, 0));
                young.add(new ItemEntity(level, at.x, at.y, at.z + 8, things.get(i).copy(), 0, 0, 0));
                age.setInt(old.get(i), 5980);
                age.setInt(young.get(i), 5000);
            }
            for (List<ItemEntity> some : List.of(below, old, young)) {
                some.forEach(level::addFreshEntity);
            }
            return null;
        });
        pause(3000);
        onServer(() -> {
            for (int i = 0; i < things.size(); i++) {
                String id = Compat.id(things.get(i).getItem());
                expect(below.get(i).isRemoved(), id + " is gone in the void");
                expect(old.get(i).isRemoved(), id + " is gone after five minutes");
                expect(!young.get(i).isRemoved(), id + " is still there after four minutes");
            }
            collect();
            return null;
        });
        // Somebody who dies on the ground and does not come back for five minutes, and somebody who falls out of the world
        walk();
        BlockPos grave = cell(ROW * 5 + 5);
        face(grave.getX() + 0.5 - lab.getX(), 0, grave.getZ() + 0.5 - lab.getZ(), 0);
        clear();
        put(5, things.get(3).copy());
        put(6, new ItemStack(Items.STONE, 3));
        die();
        rest();
        onServer(() -> {
            for (ItemEntity thing : level.getEntitiesOfClass(ItemEntity.class, field())) {
                if (age.getInt(thing) >= 0) {
                    age.setInt(thing, 5990);
                }
            }
            return null;
        });
        pause(2000);
        Map<String, Integer> lying = onServer(() -> tally(collect()));
        expect(lying.getOrDefault("bmm:helicopter", 0) == 1 && lying.getOrDefault("minecraft:stone", 0) == 3, "things of a dead player wait longer than five minutes: " + lying);
        clear();
        put(5, things.get(3).copy());
        put(6, things.get(0).copy());
        walk();
        onServer(() -> {
            player().teleportTo(level, grave.getX() + 0.5, level.getMinY() - 50, grave.getZ() + 0.5, java.util.Collections.emptySet(), 0, 0, true);
            return null;
        });
        waitFor("the end in the void", 30, () -> client.gui.screen() instanceof net.minecraft.client.gui.screens.DeathScreen);
        pause(1500);
        onClient(() -> {
            client.player.respawn();
            client.gui.setScreen(null);
            return null;
        });
        waitFor("a new life", 20, () -> client.player.isAlive() && onServer(() -> player().isAlive()));
        rest();
        Map<String, Integer> fallen = onServer(() -> tally(collect()));
        System.out.println("PLAYTEST things of somebody who fell out of the world: " + fallen);
        expect(fallen.isEmpty(), "the void takes everything once, " + fallen);
        ordinaryAgain("after the void");
    }

    private void ordinaryAgain(String when) throws Exception {
        expect(onServer(() -> player().isAlive() && player().getVehicle() == null && player().getScale() == 1), when + ": a normal life");
    }

    /** /clone, with everything in the first half of the field. */
    private void clones() throws Exception {
        int half = ROW * (ROW / 2);
        int far = SPACE * (ROW / 2);
        for (String way : new String[] {"", " replace move"}) {
            String when = "/clone" + way;
            sweep();
            int devices = onServer(() -> {
                for (int i = 0; i < half; i++) {
                    click(fresh(all.get(i)), cell(i).below(), Direction.UP);
                }
                load();
                return devices().size();
            });
            int copied = onServer(() -> inside());
            for (int row = 0; row < ROW / 2; row++) {
                int z = corner.getZ() + row * SPACE;
                console0Now("clone " + corner.getX() + " " + corner.getY() + " " + (z - 1) + " " + (corner.getX() + SPACE * ROW - 1) + " " + (corner.getY() + HIGH) + " " + (z + 2)
                    + " " + corner.getX() + " " + corner.getY() + " " + (z - 1 + far) + way);
            }
            pause(2500);
            onServer(() -> {
                List<String> missing = new ArrayList<>();
                List<String> parts = new ArrayList<>();
                for (int i = 0; i < half; i++) {
                    if (level.getBlockState(cell(i).south(far)).getBlock() != all.get(i).getBlock()) {
                        missing.add(name(i));
                    }
                }
                for (BlockPos pos : BlockPos.betweenClosed(corner.offset(0, 0, -1), corner.offset(SPACE * ROW - 1, HIGH, far - 2))) {
                    String here = Compat.id(level.getBlockState(pos).getBlock());
                    if (way.isEmpty() && here.startsWith("bmm:") && !here.equals(Compat.id(level.getBlockState(pos.south(far)).getBlock()))) {
                        parts.add(here);
                    }
                }
                expect(missing.isEmpty() && parts.isEmpty(), when + ": not copied: " + shorten(missing) + ", parts " + shorten(parts));
                Map<String, Integer> lying = tally(collect());
                System.out.println("PLAYTEST " + when + ": " + devices + " machines before, " + devices().size() + " in the list after, contents before " + copied + ", now " + inside()
                    + ", falls out: " + shorten(lying.entrySet().stream().map(Object::toString).toList()));
                expect(!way.isEmpty() || lying.isEmpty() && devices().size() == devices, when + ": falls out " + lying + ", machines " + devices().size());
                return null;
            });
            // A click makes a machine of a copy, which is empty
            onServer(() -> {
                int woken = 0;
                for (int i = 0; i < half; i++) {
                    Machine machine = machine(all.get(i));
                    BlockPos copy = cell(i).south(far);
                    if (machine == null || machine == Machine.CONDUIT) {
                        continue;
                    }
                    click(ItemStack.EMPTY, copy, Direction.UP);
                    player().closeContainer();
                    Device device = grid().at(level, copy);
                    if (device != null) {
                        woken++;
                        expect(device.energy == 0 && device.out.isEmpty(), when + ": the copy of " + machine.id + " has " + device.energy + " E and " + device.out);
                    }
                    player().gameMode.destroyBlock(copy);
                    int count = tally(collect()).getOrDefault("bmm:" + machine.id, 0);
                    expect(count == (device == null ? 0 : 1), when + ": the copy of " + machine.id + " gives " + count + ", woken " + (device != null));
                }
                System.out.println("PLAYTEST " + when + ": " + woken + " copies become machines after a click");
                // Furniture and lights, broken in both places, leave nothing
                for (int i = 0; i < half; i++) {
                    for (BlockPos pos : new BlockPos[] {cell(i), cell(i).south(far)}) {
                        if (!level.getBlockState(pos).isAir()) {
                            player().gameMode.destroyBlock(pos);
                        }
                    }
                }
                return null;
            });
            pause(1500);
            onServer(() -> {
                collect();
                nothingLeft(when);
                return null;
            });
        }
        // Two-part blocks by themselves, the copy broken at its upper half, and then the original
        sweep();
        onServer(() -> {
            BlockPos at = cell(0);
            for (String id : new String[] {"shower", "street_light", "park_light", "tv", "albania_flag"}) {
                ItemStack one = machine(block(id).asItem()) == null ? new ItemStack(block(id)) : PowerItems.create(machine(block(id).asItem()), 0);
                click(one, at.below(), Direction.UP);
                console0("clone " + (at.getX() - 1) + " " + at.getY() + " " + (at.getZ() - 1) + " " + (at.getX() + 1) + " " + (at.getY() + 8) + " " + (at.getZ() + 1)
                    + " " + (at.getX() + 5) + " " + at.getY() + " " + (at.getZ() - 1));
                BlockPos copy = at.east(6);
                expect(level.getBlockState(copy) == level.getBlockState(at) && level.getBlockState(copy.above()) == level.getBlockState(at.above()), id + ": the copy is whole");
                BlockPos upper = level.getBlockState(copy.above()).isAir() ? copy : copy.above();
                Compat.inventory(player()).setItem(0, ItemStack.EMPTY);
                player().gameMode.destroyBlock(upper);
                expect(level.getBlockState(copy).isAir() && level.getBlockState(copy.above()).isAir(), id + ": the copy goes away as a whole");
                expect(level.getBlockState(at).getBlock() == block(id), id + ": the original stays");
                player().gameMode.destroyBlock(at);
                int count = tally(collect()).getOrDefault("bmm:" + id, 0);
                System.out.println("PLAYTEST /clone of " + id + ": the copy and the original give " + count);
                expect(count == (machine(block(id).asItem()) == null ? 2 : 1), id + " and its copy give " + count);
                nothingLeft("/clone of " + id);
            }
            return null;
        });
        sweep();
    }

    private int inside() {
        int count = 0;
        for (int i = 0; i < all.size(); i++) {
            if (level.getBlockEntity(cell(i)) instanceof Container container) {
                count += inside(container, Items.DIAMOND);
            }
            Device device = grid().at(level, cell(i));
            count += device == null ? 0 : device.out.getOrDefault("diamond", 0);
        }
        return count;
    }

    private void sponges() throws Exception {
        sweep();
        onServer(() -> {
            fill("sponge", 0);
            for (int i = 0; i < all.size(); i++) {
                level.setBlock(cell(i).east(), Blocks.WATER.defaultBlockState(), 2 | 16);
                click(new ItemStack(Items.SPONGE), cell(i).east(2).below(), Direction.UP);
            }
            int wet = 0;
            int water = 0;
            for (int i = 0; i < all.size(); i++) {
                wet += level.getBlockState(cell(i).east(2)).is(Blocks.WET_SPONGE) ? 1 : 0;
                water += level.getFluidState(cell(i).east()).isEmpty() ? 0 : 1;
            }
            System.out.println("PLAYTEST sponges: " + wet + " wet, water left at " + water);
            expect(wet > 400 && water == 0, "sponges work beside blocks of the mod: " + wet + " wet, water at " + water);
            expect(standing(true).isEmpty(), "a sponge takes away " + shorten(standing(true)));
            expect(tally(collect()).isEmpty(), "a sponge makes something fall out");
            for (String id : new String[] {"oak_kitchen_sink", "washbasin", "bathtub"}) { // they have water as before
                BlockPos pos = cell(all.indexOf(block(id).asItem()));
                click(new ItemStack(Items.BUCKET), pos, Direction.UP);
                player().closeContainer();
                player().stopRiding();
                expect(Compat.inventory(player()).getItem(0).is(Items.WATER_BUCKET), id + " beside a sponge gives " + Compat.inventory(player()).getItem(0));
                click(new ItemStack(Items.SPONGE), pos, Direction.UP);
                player().closeContainer();
                player().stopRiding();
                expect(level.getBlockState(pos).getBlock() == block(id), id + " stays when a sponge is used on it");
            }
            return null;
        });
        sweep();
        BlockPos turbine = cell(ROW * 10 + 10);
        onServer(() -> {
            click(PowerItems.create(Machine.WATER, 0), turbine.below(), Direction.UP);
            level.setBlock(turbine.east(2), Blocks.WATER.defaultBlockState(), 3);
            return null;
        });
        waitFor("the turbine", 20, () -> onServer(() -> grid().at(level, turbine).made == 16));
        onServer(() -> {
            click(new ItemStack(Items.SPONGE), turbine.east(3).below(), Direction.UP);
            return null;
        });
        pause(2500);
        expect(onServer(() -> grid().at(level, turbine).made == 0 && !grid().at(level, turbine).isActive()), "a sponge stops a water turbine");
        onServer(() -> {
            level.setBlock(turbine.east(3), Blocks.AIR.defaultBlockState(), 3);
            level.setBlock(turbine.east(2), Blocks.WATER.defaultBlockState(), 3);
            return null;
        });
        waitFor("the turbine once more", 20, () -> onServer(() -> grid().at(level, turbine).made == 16));
        sweep();
    }

    private void locks() throws Exception {
        sweep();
        rest();
        onServer(() -> {
            int i = 0;
            for (Block block : new Block[] {Blocks.CHEST, block("oak_wardrobe"), block("oak_wall_cabinet"), block("fridge"), block("stove")}) {
                String id = Compat.id(block);
                BlockPos pos = cell(i++);
                click(new ItemStack(block), pos.below(), Direction.UP);
                container(pos).setItem(0, new ItemStack(Items.DIAMOND, 5));
                console0("data merge block " + pos.getX() + " " + pos.getY() + " " + pos.getZ() + " {lock:{components:{\"minecraft:custom_name\":\"Key\"}}}");
                expect(container(pos) instanceof net.minecraft.world.level.block.entity.BaseContainerBlockEntity one && one.isLocked(), id + " has a lock");
                click(ItemStack.EMPTY, pos, Direction.UP);
                boolean hand = player().containerMenu != player().inventoryMenu;
                player().closeContainer();
                ItemStack key = new ItemStack(Items.TRIPWIRE_HOOK);
                key.set(DataComponents.CUSTOM_NAME, net.minecraft.network.chat.Component.literal("Key"));
                click(key, pos, Direction.UP);
                boolean opened = player().containerMenu != player().inventoryMenu;
                player().closeContainer();
                Compat.inventory(player()).setItem(0, ItemStack.EMPTY);
                level.setBlock(pos.above(3), Blocks.AIR.defaultBlockState(), 3);
                player().gameMode.destroyBlock(pos);
                Map<String, Integer> tally = tally(collect());
                System.out.println("PLAYTEST a lock on " + id + ": opens without the key " + hand + ", with it " + opened + ", broken " + tally);
                expect(!hand && opened, id + " with a lock: opens without the key " + hand + ", with it " + opened);
                expect(tally.getOrDefault("minecraft:diamond", 0) == 5 && tally.getOrDefault(id, 0) == 1, id + " with a lock gives " + tally);
            }
            return null;
        });
        clear();
        sweep();
    }

    /** What the client draws, once at home and once in the Nether. */
    private void wind(String where) throws Exception {
        BlockPos pos = cell(ROW * 5 + 5);
        onServer(() -> {
            click(new ItemStack(betterminecraft.flag.Flag.all().get(0)), pos.below(), Direction.UP);
            return null;
        });
        face(pos.getX() + 0.5 - lab.getX(), 1, pos.getZ() + 7 - lab.getZ(), 180, -15);
        pause(1500);
        float least = 9;
        float most = 0;
        float before = 0;
        boolean moves = true;
        for (int i = 0; i < 12; i++) {
            float[] now = onClient(() -> {
                var flag = (betterminecraft.flag.Flag.Entity) client.level.getBlockEntity(pos);
                net.minecraft.client.renderer.blockentity.BlockEntityRenderer<betterminecraft.flag.Flag.Entity, net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState> renderer
                    = client.getBlockEntityRenderDispatcher().getRenderer(flag);
                var state = renderer.createRenderState();
                renderer.extractRenderState(flag, state, 0, client.player.position(), null);
                float[] values = new float[2];
                int at = 0;
                for (String name : new String[] {"wind", "time"}) {
                    var field = state.getClass().getDeclaredField(name);
                    field.setAccessible(true);
                    values[at++] = field.getFloat(state);
                }
                return values;
            });
            least = Math.min(least, now[0]);
            most = Math.max(most, now[0]);
            moves &= now[1] != before;
            before = now[1];
            pause(400);
        }
        System.out.println("PLAYTEST wind in " + where + ": " + least + " to " + most + ", moves " + moves);
        expect(moves && least > 0.2 && most < 0.8 && most - least > 0.02, "wind in " + where + ": " + least + " to " + most + ", moves " + moves);
        screenshot("wind " + where);
        rest();
        sweep();
    }

    // --- a second player

    private net.minecraft.server.level.ServerPlayer friend() throws Exception {
        return onServer(() -> {
            var server = level.getServer();
            var cookie = net.minecraft.server.network.CommonListenerCookie.createInitial(new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), "Friend"), false);
            var one = new net.minecraft.server.level.ServerPlayer(server, level, cookie.gameProfile(), cookie.clientInformation());
            var connection = new net.minecraft.network.Connection(net.minecraft.network.protocol.PacketFlow.SERVERBOUND);
            new io.netty.channel.embedded.EmbeddedChannel(connection);
            server.getPlayerList().placeNewPlayer(connection, one, cookie);
            one.setGameMode(GameType.SURVIVAL);
            return one;
        });
    }

    private void friends() throws Exception {
        sweep();
        rest();
        BlockPos pos = cell(ROW * 5 + 5);
        double x = pos.getX() + 0.5;
        double z = pos.getZ() + 0.5;
        var friend = friend();
        for (betterminecraft.power.EnergyWeapon.Kind kind : betterminecraft.power.EnergyWeapon.Kind.values()) {
            for (GameType type : new GameType[] {GameType.SPECTATOR, GameType.SURVIVAL}) {
                pause(1500);
                onServer(() -> {
                    player().teleportTo(level, x, pos.getY(), z, java.util.Collections.emptySet(), 0, 0, true);
                    friend.setGameMode(type);
                    friend.teleportTo(level, x, pos.getY(), z + 3, java.util.Collections.emptySet(), 0, 0, true);
                    friend.setHealth(20);
                    friend.setDeltaMovement(Vec3.ZERO);
                    var cow = Compat.mob(level, "cow");
                    cow.setNoAi(true);
                    cow.setNoGravity(true);
                    cow.snapTo(x, pos.getY() + 0.8, z + 6, 0, 0);
                    level.addFreshEntity(cow);
                    Compat.inventory(player()).setItem(0, PowerItems.create(kind, 20_000));
                    Compat.inventory(player()).setSelectedSlot(0);
                    player().getCooldowns().removeCooldown(player().getCooldowns().getCooldownGroup(held()));
                    float healthy = cow.getHealth();
                    held().use(level, player(), InteractionHand.MAIN_HAND);
                    boolean friendly = friend.getHealth() == 20 && friend.getDeltaMovement().horizontalDistance() < 0.01 && friend.getActiveEffects().isEmpty();
                    boolean spared = cow.getHealth() == healthy && cow.getDeltaMovement().horizontalDistance() < 0.01 && cow.getActiveEffects().isEmpty();
                    System.out.println("PLAYTEST " + kind + " at a friend in " + type + " and a cow behind: friend " + friend.getHealth() + " " + friend.getDeltaMovement() + ", cow " + cow.getHealth() + " of " + healthy);
                    expect(type != GameType.SPECTATOR || friendly && !spared, kind + " goes through a spectator, friend untouched " + friendly + ", cow untouched " + spared);
                    cow.discard();
                    friend.removeAllEffects();
                    return null;
                });
            }
        }
        // Whoever watches cannot shoot
        onServer(() -> {
            ItemStack gun = PowerItems.create(betterminecraft.power.EnergyWeapon.Kind.RAYGUN, 20_000);
            Compat.inventory(player()).setItem(0, gun);
            player().setGameMode(GameType.SPECTATOR);
            player().gameMode.useItem(player(), level, held(), InteractionHand.MAIN_HAND);
            expect(PowerItems.energy(held()) == 20_000, "a spectator shoots, " + PowerItems.energy(held()) + " E left");
            player().setGameMode(GameType.SURVIVAL);
            Compat.inventory(player()).setItem(0, ItemStack.EMPTY);
            return null;
        });
        // Two people and one seat, and two seats
        for (String id : new String[] {"red_sofa", "bathtub", "toilet"}) {
            onServer(() -> {
                level.setBlock(pos, block(id).defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.SOUTH), 3);
                friend.setGameMode(GameType.SURVIVAL);
                friend.teleportTo(level, x, pos.getY(), z + 1.5, java.util.Collections.emptySet(), 180, 0, true);
                friend.gameMode.useItemOn(friend, level, ItemStack.EMPTY, InteractionHand.MAIN_HAND, new BlockHitResult(Compat.center(pos), Direction.UP, pos, false));
                return null;
            });
            pause(300);
            onServer(() -> {
                expect(friend.getVehicle() != null, id + ": the friend sits");
                player().setGameMode(GameType.SURVIVAL);
                player().teleportTo(level, x + 1.5, pos.getY(), z + 1.5, java.util.Collections.emptySet(), 180, 0, true);
                click(ItemStack.EMPTY, pos, Direction.UP);
                return null;
            });
            pause(300);
            onServer(() -> {
                expect(friend.getVehicle() != null && player().getVehicle() == null, id + ": one seat for one, the friend sits " + (friend.getVehicle() != null) + ", the player " + (player().getVehicle() != null));
                friend.stopRiding();
                player().stopRiding();
                return null;
            });
            pause(600);
            expect(seats() == 0, id + ": seats left " + seats());
        }
        onServer(() -> {
            level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
            // Both in one helicopter: a shot forward spares the passenger
            var helicopter = vehicle(level, betterminecraft.vehicle.ElectricVehicle.Kind.HELICOPTER, new Vec3(x, pos.getY() + 0.01, z), 5000);
            helicopter.setYRot(0);
            player().startRiding(helicopter, true, true);
            friend.startRiding(helicopter, true, true);
            expect(helicopter.getPassengers().size() == 2, "two people sit in a helicopter, " + helicopter.getPassengers().size());
            friend.setHealth(20);
            Compat.inventory(player()).setItem(0, PowerItems.create(betterminecraft.power.EnergyWeapon.Kind.RAYGUN, 20_000));
            for (int yaw = 0; yaw < 360; yaw += 45) {
                player().setYRot(yaw);
                player().setYHeadRot(yaw);
                player().getCooldowns().removeCooldown(player().getCooldowns().getCooldownGroup(held()));
                held().use(level, player(), InteractionHand.MAIN_HAND);
            }
            expect(friend.getHealth() == 20 && !helicopter.isRemoved(), "the friend in the same helicopter is hit, health " + friend.getHealth());
            player().stopRiding();
            friend.stopRiding();
            helicopter.discard();
            level.getServer().getPlayerList().remove(friend);
            return null;
        });
        expect(onServer(() -> level.getServer().getPlayerList().getPlayers().size()) == 1, "the friend has left");
        rest();
        sweep();
    }

    /** Rain, glass and leaves. */
    private void droneTrips() throws Exception {
        sweep();
        rest();
        BlockPos pos = cell(ROW * 5 + 5);
        double x = pos.getX() + 0.5 - lab.getX();
        double z = pos.getZ() + 0.5 - lab.getZ();
        onServer(() -> {
            console0("fillbiome " + (pos.getX() - 12) + " " + (pos.getY() - 4) + " " + (pos.getZ() - 12) + " " + (pos.getX() + 12) + " " + (pos.getY() + 16) + " " + (pos.getZ() + 12) + " minecraft:plains");
            return null;
        });
        long[] used = new long[2];
        for (int wet = 0; wet < 2; wet++) {
            console(wet == 1 ? "weather thunder" : "weather clear");
            pause(5000);
            walk();
            face(x, 0, z, 0);
            pause(700);
            put(0, PowerItems.createDrone(5000));
            onServer(() -> held().use(level, player(), InteractionHand.MAIN_HAND));
            waitFor("the drone", 5, this::isDrone);
            pause(1000);
            if (wet == 1) {
                expect(onServer(() -> level.isRainingAt(player().blockPosition().above())), "it rains on the drone");
            }
            long before = onServer(() -> PowerItems.energy(Compat.inventory(player()).getItem(0)));
            pause(5000);
            expect(isDrone(), "a drone flies in " + (wet == 1 ? "a storm" : "the sun"));
            used[wet] = before - onServer(() -> PowerItems.energy(Compat.inventory(player()).getItem(0)));
            if (wet == 1) { // lightning strikes the drone and the body
                onServer(() -> {
                    for (Vec3 at : new Vec3[] {player().position(), Vec3.atBottomCenterOf(pos)}) {
                        var bolt = net.minecraft.world.entity.EntityTypes.LIGHTNING_BOLT.create(level, net.minecraft.world.entity.EntitySpawnReason.EVENT);
                        bolt.snapTo(at);
                        level.addFreshEntity(bolt);
                    }
                    return null;
                });
                pause(1500);
                System.out.println("PLAYTEST after lightning: flies " + isDrone() + ", health " + onServer(() -> player().getHealth()) + ", burns " + onServer(() -> player().getRemainingFireTicks()));
                expect(!isDrone() && onServer(() -> player().getHealth()) < 20, "lightning at the body brings the pilot back, hurt");
            }
            onServer(() -> {
                betterminecraft.power.Drone.stop(player());
                player().clearFire();
                player().setHealth(20);
                return null;
            });
            pause(1500);
            clear();
        }
        System.out.println("PLAYTEST a drone uses " + used[0] + " E in the sun and " + used[1] + " E in a storm");
        expect(Math.abs(used[0] - used[1]) <= 2 * betterminecraft.power.Drone.USE, "a drone uses " + used[0] + " E in the sun and " + used[1] + " E in a storm");
        console("weather clear");
        sweep();
        for (Block wall : new Block[] {Blocks.AIR, Blocks.GLASS, Blocks.GLASS_PANE, Blocks.OAK_LEAVES, Blocks.IRON_BARS, block("oak_wardrobe")}) {
            String id = Compat.id(wall);
            onServer(() -> {
                for (BlockPos near : BlockPos.betweenClosed(pos.offset(-8, 0, 6), pos.offset(8, 9, 6))) {
                    level.setBlock(near, wall.defaultBlockState(), 3);
                }
                return null;
            });
            walk();
            face(x, 0, z, 0);
            pause(700);
            put(0, PowerItems.createDrone(5000));
            onServer(() -> held().use(level, player(), InteractionHand.MAIN_HAND));
            waitFor("the drone", 5, this::isDrone);
            pause(500);
            hold(client.options.keyUp, 3000);
            double way = onServer(() -> player().getZ()) - pos.getZ();
            System.out.println("PLAYTEST a drone flies " + way + " blocks towards " + id);
            expect(isDrone() && (wall == Blocks.AIR ? way > 8 : way < 7 && way > 3), "a drone flies " + way + " blocks towards " + id);
            onServer(() -> {
                int left = 0;
                for (BlockPos near : BlockPos.betweenClosed(pos.offset(-8, 0, 6), pos.offset(8, 9, 6))) {
                    left += level.getBlockState(near).getBlock() == wall ? 1 : 0;
                    level.setBlock(near, Blocks.AIR.defaultBlockState(), 2 | 16 | Block.UPDATE_SKIP_BLOCK_ENTITY_SIDEEFFECTS);
                }
                expect(left == 170, "a drone breaks " + (170 - left) + " of " + id);
                betterminecraft.power.Drone.stop(player());
                return null;
            });
            waitFor("the end of the drone", 5, () -> !isDrone());
            clear();
        }
        rest();
        sweep();
    }

    // --- chunks from before rain stopped at machines and furniture

    private static final net.minecraft.world.level.levelgen.Heightmap.Types[] HEIGHTS = {net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING,
        net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, net.minecraft.world.level.levelgen.Heightmap.Types.OCEAN_FLOOR};

    /** Solid pieces through which it still rains. */
    private List<String> leaky() {
        List<String> leaky = new ArrayList<>();
        for (int i = 0; i < all.size(); i++) {
            BlockState state = level.getBlockState(cell(i));
            if (state.getBlock() == all.get(i).getBlock() && state.isSolid() && level.getHeight(HEIGHTS[0], cell(i).getX(), cell(i).getZ()) <= cell(i).getY()) {
                leaky.add(name(i));
            }
        }
        return leaky;
    }

    private void oldChunks() throws Exception {
        sweep();
        rest();
        console("time set noon");
        onServer(() -> {
            for (BlockPos near : BlockPos.betweenClosed(corner.offset(-2, -1, -2), corner.offset(SPACE * ROW, -1, SPACE * ROW))) {
                level.setBlock(near, Blocks.SMOOTH_STONE.defaultBlockState(), 3);
            }
            Map<net.minecraft.world.level.chunk.LevelChunk, List<long[]>> before = new java.util.LinkedHashMap<>();
            for (int x = corner.getX() >> 4; x <= corner.getX() + SPACE * ROW >> 4; x++) {
                for (int z = corner.getZ() >> 4; z <= corner.getZ() + SPACE * ROW >> 4; z++) {
                    var chunk = level.getChunk(x, z);
                    List<long[]> heights = new ArrayList<>();
                    for (var type : HEIGHTS) {
                        heights.add(chunk.getOrCreateHeightmapUnprimed(type).getRawData().clone());
                    }
                    before.put(chunk, heights);
                }
            }
            fill("old chunks", 0);
            expect(leaky().isEmpty(), "new chunks are tight, except " + shorten(leaky()));
            // The version before did not count blocks of the mod: the same heights as without them
            before.forEach((chunk, heights) -> {
                for (int i = 0; i < HEIGHTS.length; i++) {
                    chunk.setHeightmap(HEIGHTS[i], heights.get(i));
                }
                chunk.markUnsaved();
            });
            System.out.println("PLAYTEST chunks of the version before: it rains through " + shorten(leaky()));
            return null;
        });
        rejoin();
        onServer(() -> level = (ServerLevel) Compat.level(player()));
        rest();
        pause(2000);
        List<String> server = onServer(this::leaky);
        System.out.println("PLAYTEST the same chunks, opened with this version: it rains through " + shorten(server));
        int seen = onClient(() -> {
            int count = 0;
            for (int i = 0; i < all.size(); i++) {
                BlockState state = client.level.getBlockState(cell(i));
                count += state.isSolid() && client.level.getHeight(HEIGHTS[0], cell(i).getX(), cell(i).getZ()) <= cell(i).getY() ? 1 : 0;
            }
            return count;
        });
        System.out.println("PLAYTEST the player sees rain below " + seen);
        // What heals it: a night, and work on it
        console("time set midnight");
        pause(3000);
        console("time set noon");
        pause(3000);
        System.out.println("PLAYTEST after a night: " + shorten(onServer(this::leaky)));
        onServer(() -> {
            BlockPos stone = cell(all.indexOf(block("oak_wardrobe").asItem()));
            level.setBlock(stone.east(), Blocks.STONE.defaultBlockState(), 3);
            boolean beside = leaky().contains("oak_wardrobe");
            level.setBlock(stone.above(), Blocks.STONE.defaultBlockState(), 3);
            level.setBlock(stone.above(), Blocks.AIR.defaultBlockState(), 3);
            System.out.println("PLAYTEST the wardrobe leaks after a stone beside it " + beside + ", after a stone on it that is taken away again " + leaky().contains("oak_wardrobe"));
            return null;
        });
        expect(server.isEmpty() && seen == 0, "rain still goes through " + shorten(server) + " in chunks of an older version, the player sees it at " + seen);
        rest();
        sweep();
        floor();
    }
}
