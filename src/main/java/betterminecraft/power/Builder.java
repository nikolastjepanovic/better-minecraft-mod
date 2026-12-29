package betterminecraft.power;

import betterminecraft.BetterMinecraftMod;
import betterminecraft.Compat;
import betterminecraft.blueprint.Blueprint;
import betterminecraft.blueprint.Library;
import betterminecraft.blueprint.Materials;
import java.io.IOException;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;

/**
 * Lets drones build a blueprint. First they clear the place from top to bottom, then they build from bottom to top, and at last
 * they place what hangs on something else. The world is the only record of what is done, so it can stop and go on at any time.
 */
public final class Builder extends Device.Job {
    public static final int MOST_DRONES = 8;
    /** Ticks a drone needs for one block. */
    private static final int WORK = 5;
    /** Cells it looks at in a tick. */
    private static final int LOOKS = 6000;
    private static final int SHOWN_TICKS = 20 * 60;
    /** Seconds until it looks again for what was missing. */
    private static final int WAIT = 5;
    /** Rows of the floor plan that are shown on the ground. */
    private static final int MOST_ROWS = 160;

    /** What the player has chosen. Kept in {@link Device#choice}. The place is where the corner with the lowest numbers goes. */
    public record Settings(boolean running, boolean clearing, int drones, int turns, boolean mirrored, int x, int y, int z, String name) {
        private static final Settings FRESH = new Settings(false, true, 2, 0, false, 0, 0, 0, "");
        private static final int FARTHEST = 30_000_000;

        /** If a damaged save file has made them impossible, the station begins anew. */
        public static Settings of(Device device) {
            String[] p = device.choice.split(";", 9);
            if (p.length < 9) {
                return FRESH;
            }
            try {
                Settings found = new Settings(p[0].equals("run"), p[1].equals("clear"), Integer.parseInt(p[2]), Integer.parseInt(p[3]), p[4].equals("mirror"),
                    Integer.parseInt(p[5]), Integer.parseInt(p[6]), Integer.parseInt(p[7]), p[8]);
                boolean possible = found.drones >= 1 && found.drones <= MOST_DRONES && isPlace(found.x) && isPlace(found.y) && isPlace(found.z);
                return possible ? found : FRESH;
            } catch (NumberFormatException e) {
                return FRESH;
            }
        }

        private static boolean isPlace(int coordinate) {
            return coordinate >= -FARTHEST && coordinate <= FARTHEST;
        }

        @Override
        public String toString() {
            return (running ? "run" : "stop") + ";" + (clearing ? "clear" : "keep") + ";" + drones + ";" + turns + ";" + (mirrored ? "mirror" : "plain")
                + ";" + x + ";" + y + ";" + z + ";" + name;
        }

        public Settings running(boolean now) {
            return new Settings(now, clearing, drones, turns, mirrored, x, y, z, name);
        }

        public Settings at(int newX, int newY, int newZ) {
            return new Settings(running, clearing, drones, turns, mirrored, newX, newY, newZ, name);
        }

        public Settings turned(int newTurns, boolean newMirrored) {
            return new Settings(running, clearing, drones, newTurns, newMirrored, x, y, z, name);
        }

        public Settings with(boolean newClearing, int newDrones) {
            return new Settings(running, newClearing, newDrones, turns, mirrored, x, y, z, name);
        }
    }

    private enum Phase { CLEAR, BUILD, FINISH, DONE }

    private enum Action { NOTHING, REMOVE, PLACE, LATER, IN_THE_WAY }

    private static final class Drone {
        Shape body;
        Shape load;
        BlockPos target;
        boolean removing;
        int ticks;
    }

    private final ServerLevel level;
    private final Device device;
    private Settings settings;
    private Blueprint plan;
    private String problem = "";
    private String waiting = "";
    private List<Container> chests = new ArrayList<>();
    private Phase phase = Phase.CLEAR;
    private int cursor;
    private boolean somethingMissing;
    /** Whether somebody stands where a block has to go. */
    private boolean occupied;
    /** What it waits for during a pause. */
    private String excuse = "";
    private boolean worked;
    private int pause;
    /** Cells that were built since the start, which are not looked at again: grass may turn into dirt, and somebody may take a flower. */
    private BitSet built = new BitSet();
    private double owed;
    private int age;
    private int shown;
    private int placed;
    private int removed;
    private int blocked;
    private int unsupported;
    private final List<Drone> drones = new ArrayList<>();
    private List<Shape> frame = new ArrayList<>();
    private Map<Item, Integer> needed;
    private int countedAt;

    private Builder(ServerLevel level, Device device) {
        this.level = level;
        this.device = device;
        this.settings = Settings.of(device);
        load();
        Shape.clear(level, device.pos, box().minmax(new AABB(device.pos)).inflate(8));
    }

    public static Builder of(ServerLevel level, Device device) {
        if (device.job == null) {
            device.job = new Builder(level, device);
        }
        return (Builder) device.job;
    }

    // --- settings

    private void load() {
        plan = null;
        problem = "";
        if (!settings.name.isEmpty()) {
            try {
                plan = Library.load(settings.name).turned(settings.turns, settings.mirrored);
            } catch (IOException | RuntimeException e) {
                problem = e.getMessage() == null ? "This blueprint cannot be read" : e.getMessage();
                BetterMinecraftMod.LOGGER.warn("Cannot read the blueprint {}", settings.name, e);
            }
        }
        restart();
    }

    private void restart() {
        phase = settings.clearing ? Phase.CLEAR : Phase.BUILD;
        cursor = 0;
        pause = 0;
        somethingMissing = false;
        worked = false;
        built = new BitSet();
        placed = 0;
        removed = 0;
        blocked = 0;
        unsupported = 0;
        needed = null;
        for (Drone drone : drones) {
            drone.target = null;
        }
        AABB box = box();
        device.area = settings.running && plan != null ? new int[] {(int) box.minX, (int) box.minZ, (int) box.maxX, (int) box.maxZ} : null;
        PowerGrid grid = PowerGrid.of(level);
        if (grid != null) {
            grid.moved();
        }
    }

    public Settings settings() {
        return settings;
    }

    /** The building as it will stand, or null. */
    public Blueprint plan() {
        return plan;
    }

    public void change(PowerGrid grid, Settings next) {
        boolean other = !next.name.equals(settings.name) || next.turns != settings.turns || next.mirrored != settings.mirrored;
        boolean again = next.x != settings.x || next.y != settings.y || next.z != settings.z || next.running != settings.running || next.clearing != settings.clearing;
        settings = next;
        grid.choose(device, next.toString());
        if (other) {
            load();
        } else if (again) {
            restart();
        }
        remove(frame);
        frame = new ArrayList<>();
        show();
    }

    /** Puts a building in front of the player, on the ground the station stands on. */
    public void choose(PowerGrid grid, String name, Direction ahead) {
        settings = new Settings(false, settings.clearing, settings.drones, 0, false, 0, 0, 0, name);
        load();
        if (plan != null) {
            settings = settings.turned(turnsFor(ahead), false);
            load();
        }
        change(grid, plan == null ? settings : place(ahead, device.pos, 3));
    }

    /** Our own designs have their front in the south, so it faces the player who looks at it. */
    private static int turnsFor(Direction ahead) {
        return switch (ahead) {
            case EAST -> 1;
            case SOUTH -> 2;
            case WEST -> 3;
            default -> 0;
        };
    }

    /** The middle of the front of the building comes this many blocks ahead of a place. */
    public Settings place(Direction ahead, BlockPos from, int distance) {
        int across = ahead.getAxis() == Direction.Axis.X ? plan.width : plan.length;
        BlockPos middle = from.relative(ahead, distance + across / 2);
        int floor = settings.name.startsWith(Library.BUILT_IN) ? from.getY() - 1 : from.getY();
        return settings.at(middle.getX() - plan.width / 2, floor, middle.getZ() - plan.length / 2);
    }

    /** The place of the building. */
    public AABB box() {
        return plan == null ? new AABB(device.pos)
            : new AABB(settings.x, settings.y, settings.z, settings.x + plan.width, settings.y + plan.height, settings.z + plan.length);
    }

    public void show() {
        shown = SHOWN_TICKS;
    }

    public boolean isDone() {
        return phase == Phase.DONE;
    }

    public String status() {
        if (plan == null) {
            return problem.isEmpty() ? "Choose a blueprint first" : problem;
        }
        if (phase == Phase.DONE) {
            return "Finished";
        }
        if (!settings.running) {
            return "Not started";
        }
        String now = switch (phase) {
            case CLEAR -> "Clearing the place, height " + (settings.y + plan.height - 1 - cursor / (plan.width * plan.length));
            case BUILD -> "Building at height " + (settings.y + cursor / (plan.width * plan.length));
            default -> "Placing the last things";
        };
        return !waiting.isEmpty() ? waiting : budget == 0 ? "Not enough electricity" : now;
    }

    /** What happened so far, in lines. */
    public List<String> report() {
        List<String> lines = new ArrayList<>();
        lines.add(String.format(java.util.Locale.ROOT, "Placed: %,d, removed: %,d", placed, removed));
        if (blocked > 0) {
            lines.add(String.format(java.util.Locale.ROOT, "Something is in the way: %,d", blocked));
        }
        if (unsupported > 0) {
            lines.add(String.format(java.util.Locale.ROOT, "Nothing to hold on to: %,d", unsupported));
        }
        return lines;
    }

    // --- material

    private BlockPos pos(int index) {
        int layer = plan.width * plan.length;
        return new BlockPos(settings.x + index % plan.width, settings.y + index / layer, settings.z + index % layer / plan.width);
    }

    private int index(BlockPos pos) {
        int x = pos.getX() - settings.x;
        int y = pos.getY() - settings.y;
        int z = pos.getZ() - settings.z;
        return plan.contains(x, y, z) ? plan.index(x, y, z) : -1;
    }

    /** Everything that still has to be placed, by item. Counted anew every few seconds. */
    public Map<Item, Integer> needed() {
        if (plan == null) {
            return Map.of();
        }
        if (needed == null || age - countedAt > 20 * 10 || age < countedAt) {
            countedAt = age;
            needed = new LinkedHashMap<>();
            for (int i = 0; i < plan.size(); i++) {
                BlockState wanted = Materials.clean(plan.get(i));
                if (wanted == null || wanted.isAir() || built.get(i)) {
                    continue;
                }
                BlockPos pos = pos(i);
                if (Materials.base(pos, wanted) != null || !level.isInsideBuildHeight(pos.getY())
                        || level.hasChunkAt(pos) && (Materials.matches(level.getBlockState(pos), wanted) || sameBlock(pos, level.getBlockState(pos), wanted))) {
                    continue;
                }
                for (ItemStack stack : new ItemStack[] {Materials.cost(wanted), Materials.second(wanted)}) {
                    if (stack.getItem() == Items.WATER_BUCKET) {
                        needed.put(stack.getItem(), 1);
                    } else if (!stack.isEmpty()) {
                        needed.merge(stack.getItem(), stack.getCount(), Integer::sum);
                    }
                }
            }
        }
        return needed;
    }

    /** How much of each item is in the chests. */
    public Map<Item, Integer> stock() {
        Map<Item, Integer> stock = new LinkedHashMap<>();
        Storage.contents(Storage.chests(level, device.pos)).forEach((kind, count) -> {
            if (Compat.extraData(kind.one).isEmpty()) {
                stock.merge(kind.one.getItem(), count, Integer::sum);
            }
        });
        return stock;
    }

    /** Puts bought material into the chests, or on the ground beside the station if they are full. */
    public void deliver(ItemStack stack) {
        Storage.insert(Storage.chests(level, device.pos), stack);
        if (!stack.isEmpty()) {
            Block.popResource(level, device.pos.above(), stack);
        }
    }

    public int freeSlots() {
        return Storage.chests(level, device.pos).stream().mapToInt(Storage::free).sum();
    }

    private boolean take(ItemStack stack) {
        if (stack.isEmpty()) {
            return true;
        }
        Storage.Kind kind = new Storage.Kind(stack);
        int there = 0;
        for (Container chest : chests) {
            for (int i = 0; i < chest.getContainerSize() && there < stack.getCount(); i++) {
                ItemStack other = chest.getItem(i);
                there += other.getItem() == stack.getItem() && ItemStack.isSameItemSameComponents(other, stack) ? other.getCount() : 0;
            }
        }
        if (there < stack.getCount()) {
            return false;
        }
        if (stack.getItem() != Items.WATER_BUCKET) { // one bucket fills everything
            Storage.remove(chests, kind, stack.getCount());
        }
        if (stack.getItem() == Items.LAVA_BUCKET || stack.getItem() == Items.POWDER_SNOW_BUCKET) {
            Drill.store(level, device, chests, new ItemStack(Items.BUCKET));
        }
        return true;
    }

    // --- work

    @Override
    int wanted() {
        budget = 0;
        waiting = "";
        if (!settings.running || plan == null || phase == Phase.DONE) {
            return 0;
        }
        chests = Storage.chests(level, device.pos);
        if (chests.isEmpty()) {
            waiting = "Put a chest with the material beside it";
            return 0;
        }
        for (String name : new ArrayList<>(device.out.keySet())) {
            int count = device.out.get(name);
            ItemStack stack = new ItemStack(betterminecraft.shop.Goods.item(name), count);
            Storage.insert(chests, stack);
            Device.add(device.out, name, stack.getCount() - count);
        }
        if (!device.out.isEmpty()) {
            waiting = "The chests are full";
            return 0;
        }
        if (pause > 0) {
            pause--;
            waiting = excuse;
            return 0;
        }
        AABB box = box();
        for (int x = (int) box.minX >> 4; x <= (int) box.maxX - 1 >> 4; x++) {
            for (int z = (int) box.minZ >> 4; z <= (int) box.maxZ - 1 >> 4; z++) {
                if (!level.hasChunkAt(new BlockPos(x << 4, settings.y, z << 4))) {
                    waiting = "Waiting for the land to load";
                    return 0;
                }
            }
        }
        return settings.drones * 20 / WORK;
    }

    /** What has to happen with a cell now. */
    private Action action(int index) {
        BlockState design = plan.get(index);
        BlockPos pos = pos(index);
        if (design == null || !level.isInsideBuildHeight(pos.getY()) || pos.equals(device.pos)) {
            return Action.NOTHING;
        }
        BlockState wanted = Materials.clean(design);
        BlockState there = level.getBlockState(pos);
        if (wanted == null || Materials.matches(there, wanted) || built.get(index)) {
            return Action.NOTHING;
        }
        boolean free = there.isAir() || there.canBeReplaced();
        if (phase == Phase.CLEAR) {
            return there.isAir() || Drill.isLiquid(there) || free && !wanted.isAir() || sameBlock(pos, there, wanted) || !Drill.isDiggable(level, pos, there)
                ? Action.NOTHING : Action.REMOVE;
        }
        if (wanted.isAir() || Materials.base(pos, wanted) != null) {
            return Action.NOTHING; // the second half comes with the first
        }
        if (!free && !sameBlock(pos, there, wanted) || !hasRoom(pos, wanted)) {
            return Action.IN_THE_WAY;
        }
        if (phase == Phase.BUILD && (Drill.isLiquid(wanted) || !wanted.canSurvive(level, pos))) {
            return Action.LATER;
        }
        return wanted.canSurvive(level, pos) ? Action.PLACE : Action.LATER;
    }

    /** Turning a block is free, but only if that does not make more of it. The halves of a door or bed have to be in the same places. */
    private static boolean sameBlock(BlockPos pos, BlockState there, BlockState wanted) {
        return there.getBlock() == wanted.getBlock() && Materials.cost(there).getCount() == Materials.cost(wanted).getCount()
            && Objects.equals(Materials.base(pos, there), Materials.base(pos, wanted)) && Objects.equals(Materials.follower(pos, there), Materials.follower(pos, wanted));
    }

    /** The cell of the other half that is placed together with this block, or -1. */
    private int secondCell(BlockPos pos, BlockState wanted) {
        BlockPos second = Materials.follower(pos, wanted);
        int cell = second == null ? -1 : index(second);
        return cell >= 0 && plan.get(cell) != null && plan.get(cell).getBlock() == wanted.getBlock() ? cell : -1;
    }

    /** Whether nothing else is where the other half of a door or bed comes. */
    private boolean hasRoom(BlockPos pos, BlockState wanted) {
        int cell = secondCell(pos, wanted);
        BlockState there = cell < 0 ? Blocks.AIR.defaultBlockState() : level.getBlockState(pos(cell));
        return there.isAir() || there.canBeReplaced() || there.getBlock() == wanted.getBlock() && pos.equals(Materials.base(pos(cell), there));
    }

    /** The next cell with something to do, or -1 if there is none among so many. Goes on to the next phase by itself. */
    private int next() {
        for (int looks = 0; looks < LOOKS && phase != Phase.DONE; looks++) {
            if (cursor >= plan.size()) {
                if (drones.stream().allMatch(drone -> drone.target == null)) { // what they carry still belongs to this phase
                    advance();
                }
                return -1;
            }
            int layer = plan.width * plan.length;
            int index = phase == Phase.CLEAR ? (plan.height - 1 - cursor / layer) * layer + cursor % layer : cursor;
            cursor++;
            switch (action(index)) {
                case REMOVE:
                    return index;
                case PLACE:
                    if (isOccupied(Materials.clean(plan.get(index)), pos(index))) {
                        break;
                    }
                    if (has(Materials.clean(plan.get(index)), pos(index))) {
                        return index;
                    }
                    somethingMissing = true;
                    break;
                case IN_THE_WAY:
                    blocked += phase == Phase.FINISH ? 1 : 0;
                    break;
                case LATER:
                    unsupported += phase == Phase.FINISH ? 1 : 0;
                    break;
                default:
            }
        }
        return -1;
    }

    private void advance() {
        cursor = 0;
        if (phase == Phase.CLEAR) {
            phase = Phase.BUILD;
        } else if (phase == Phase.BUILD) {
            phase = Phase.FINISH;
            blocked = 0;
            unsupported = 0;
        } else if (somethingMissing || worked && unsupported > 0) {
            // Once more for what was missing, and for what may have something to hold on to now
            pause = somethingMissing && !worked ? WAIT : 0;
            excuse = occupied ? "Somebody stands in the way" : "Waiting for material";
            phase = Phase.BUILD;
        } else {
            phase = Phase.DONE;
            device.area = null;
            settings = settings.running(false); // or it would begin again when the world is opened
            PowerGrid grid = PowerGrid.of(level);
            if (grid != null) {
                grid.choose(device, settings.toString());
                grid.moved();
            }
            tellOwner();
        }
        if (phase == Phase.BUILD) {
            somethingMissing = false;
            occupied = false;
            worked = false;
        }
    }

    private void tellOwner() {
        net.minecraft.server.level.ServerPlayer owner = level.getServer().getPlayerList().getPlayer(device.owner);
        if (owner != null && placed > 0) {
            Compat.tell(owner, Compat.text("Your drones have finished: " + Library.title(settings.name), net.minecraft.ChatFormatting.GREEN));
        }
    }

    /** Whether somebody stands where this block goes, or its other half. They would suffocate in it. */
    private boolean isOccupied(BlockState wanted, BlockPos pos) {
        BlockPos second = Materials.follower(pos, wanted);
        boolean there = !level.isUnobstructed(wanted, pos, CollisionContext.empty())
            || second != null && !level.isUnobstructed(wanted, second, CollisionContext.empty());
        occupied |= there;
        somethingMissing |= there; // so that it comes back later
        return there;
    }

    /** Whether the chests have what this block needs. A block that only has to be turned needs nothing. */
    private boolean has(BlockState wanted, BlockPos pos) {
        if (sameBlock(pos, level.getBlockState(pos), wanted)) {
            return true;
        }
        for (ItemStack stack : new ItemStack[] {Materials.cost(wanted), Materials.second(wanted)}) {
            int there = stack.isEmpty() ? 1 : 0;
            for (Container chest : chests) {
                for (int i = 0; i < chest.getContainerSize() && there < Math.max(1, stack.getCount()); i++) {
                    ItemStack other = chest.getItem(i);
                    there += other.getItem() == stack.getItem() && ItemStack.isSameItemSameComponents(other, stack) ? other.getCount() : 0;
                }
            }
            if (there < stack.getCount()) {
                return false;
            }
        }
        return true;
    }

    @Override
    void tick() {
        age++;
        chests.removeIf(Storage::isGone);
        boolean working = settings.running && phase != Phase.DONE && plan != null;
        if (working && budget > 0) {
            owed = Math.min(owed + budget / 20.0, budget);
        }
        arrange(working ? settings.drones : 0);
        boolean searched = false;
        for (int i = 0; i < drones.size(); i++) {
            Drone drone = drones.get(i);
            if (drone.target != null) {
                if (--drone.ticks <= 0) {
                    finish(drone);
                }
            }
            if (drone.target == null) {
                int index = owed >= 1 && !searched && device.out.isEmpty() ? next() : -1;
                searched |= index < 0;
                if (index >= 0) {
                    owed--;
                    send(drone, index);
                } else if (budget == 0 && age % 20 == 0) {
                    drone.body.moveTo(parking(i));
                }
            }
        }
        if (shown > 0) {
            shown--;
        }
        boolean visible = plan != null && phase != Phase.DONE && (shown > 0 || settings.running);
        if (visible && (frame.isEmpty() || age % 20 == 0 && frame.stream().anyMatch(Shape::isGone))) { // gone with land that was not loaded for a while
            remove(frame);
            drawFrame();
        } else if (!visible && !frame.isEmpty()) {
            remove(frame);
            frame = new ArrayList<>();
        }
    }

    private void send(Drone drone, int index) {
        drone.target = pos(index);
        drone.removing = phase == Phase.CLEAR;
        drone.ticks = WORK;
        BlockState state = drone.removing ? level.getBlockState(drone.target) : Materials.clean(plan.get(index));
        Vec3 above = Compat.center(drone.target).add(0, 1.45, 0);
        drone.body.moveTo(above);
        drone.load.moveTo(above.add(0, -0.42, 0));
        drone.load.show(drone.removing ? Blocks.AIR.defaultBlockState() : state);
    }

    private void finish(Drone drone) {
        BlockPos pos = drone.target;
        int index = index(pos);
        drone.target = null;
        if (index < 0) {
            return;
        }
        BlockState there = level.getBlockState(pos);
        if (drone.removing) {
            if (Drill.isDiggable(level, pos, there) && !there.isAir()) {
                for (ItemStack stack : Compat.drops(there, level, pos)) {
                    Drill.store(level, device, chests, stack);
                }
                level.levelEvent(2001, pos, Block.getId(there));
                level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
                drone.load.show(there);
                removed++;
                worked = true;
            }
            return;
        }
        BlockState wanted = Materials.clean(plan.get(index));
        boolean turned = sameBlock(pos, there, wanted);
        if (wanted == null || !turned && !(there.isAir() || there.canBeReplaced()) || !hasRoom(pos, wanted)) {
            return;
        }
        if (isOccupied(wanted, pos)) {
            return;
        }
        if (!turned && (!has(wanted, pos) || !take(Materials.cost(wanted)) || !take(Materials.second(wanted)))) {
            somethingMissing = true;
            return;
        }
        if (needed != null && !turned) {
            needed.computeIfPresent(Materials.cost(wanted).getItem(), (item, count) -> item == Items.WATER_BUCKET ? count : count - Materials.cost(wanted).getCount());
        }
        put(pos, turned ? Materials.keep(there, wanted) : wanted, Materials.follower(pos, wanted) != null);
        if (!turned) {
            betterminecraft.jobs.Work.placedFor(level.getServer(), device.owner, wanted);
        }
        built.set(index);
        int other = secondCell(pos, wanted);
        if (other >= 0) {
            put(pos(other), Materials.clean(plan.get(other)), true);
            built.set(other);
        }
        drone.load.show(Blocks.AIR.defaultBlockState());
        placed++;
        worked = true;
        if (placed % 3 == 0) {
            net.minecraft.world.level.block.sounds.BlockSoundSet sounds = wanted.getSounds(level);
            sounds.placeSound().ifPresent(sound -> level.playSound(null, pos, sound.value(), net.minecraft.sounds.SoundSource.BLOCKS, 0.7F, sounds.pitch() * 0.8F));
        }
    }

    /** @param half of something that breaks as long as the other half is not there */
    private void put(BlockPos pos, BlockState state, boolean half) {
        if (!half && settings.name.startsWith(Library.BUILT_IN)) { // fences, panes and stairs of our own designs find their shape here
            level.setBlock(pos, Block.updateFromNeighbourShapes(state, level, pos), Block.UPDATE_ALL);
        } else {
            // Nothing around may change its shape, because the blueprint already knows it. Liquids have to start flowing.
            level.setBlock(pos, state, Drill.isLiquid(state) ? Block.UPDATE_ALL : Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        }
    }

    // --- what one sees

    private Vec3 parking(int number) {
        double angle = 2 * Math.PI * number / Math.max(1, settings.drones);
        return Compat.center(device.pos).add(1.1 * Math.cos(angle), 1.6, 1.1 * Math.sin(angle));
    }

    /** Makes the number of drones right. */
    private void arrange(int count) {
        while (drones.size() > count) {
            Drone drone = drones.removeLast();
            remove(List.of(drone.body, drone.load));
        }
        drones.removeIf(drone -> drone.body.isGone() || drone.load.isGone());
        while (drones.size() < count) {
            Drone drone = new Drone();
            Vec3 start = parking(drones.size());
            drone.body = Shape.model(level, device.pos, "builder_drone", start, WORK);
            drone.body.size(1.1F, 1.1F, 1.1F, 0);
            drone.load = Shape.block(level, device.pos, Blocks.AIR.defaultBlockState(), start.add(0, -0.42, 0), WORK);
            drone.load.shrink(0.42F);
            drones.add(drone);
        }
    }

    /** The edges of the building, and its lowest floor as stripes on the ground. */
    private void drawFrame() {
        frame = Shape.frame(level, device.pos, "blueprint_beam", box().inflate(0.02), 0.07F);
        int rows = 0;
        int floor = 0;
        for (int z = 0; z < plan.length; z++) {
            for (int x = 0; x < plan.width && rows < MOST_ROWS; x++) {
                int start = x;
                while (x < plan.width && plan.get(x, floor, z) != null && !plan.get(x, floor, z).isAir()) {
                    x++;
                }
                if (x > start) {
                    Vec3 from = new Vec3(settings.x + start + 0.1, settings.y + 1.06, settings.z + z + 0.5);
                    frame.add(Shape.beam(level, device.pos, "blueprint_beam", from, from.add(x - start - 0.2, 0, 0), 0.05F));
                    rows++;
                }
            }
        }
    }

    private static void remove(List<Shape> shapes) {
        shapes.forEach(Shape::remove);
    }

    @Override
    void stop() {
        arrange(0);
        remove(frame);
        Shape.clear(level, device.pos, box().minmax(new AABB(device.pos)).inflate(8));
    }
}
