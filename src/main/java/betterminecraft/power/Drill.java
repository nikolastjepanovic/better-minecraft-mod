package betterminecraft.power;

import betterminecraft.Compat;
import betterminecraft.economy.Price;
import betterminecraft.economy.PriceTable;
import betterminecraft.shop.Goods;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Digs a square shaft under a Laser Drill, layer by layer, and walls off the water and lava around it. */
public final class Drill extends Device.Job {
    public static final int[] SIZES = {3, 5, 9, 15, 21, 31};
    /** Blocks per second. */
    public static final int[] SPEEDS = {5, 10, 20, 40};
    /** Things that cost up to this much are thrown away if the player only wants ores. */
    private static final long JUNK_CENTS = 1_50;
    /** Blocks it looks at in a tick, so that empty caves take no time and no lag. */
    private static final int LOOKS = 3000;
    /** Falling sand can fill a layer again, but not for ever. */
    private static final int MOST_PASSES = 4;
    private static final int SHOWN_TICKS = 20 * 30;

    /** What the player has chosen. Kept in {@link Device#choice}. */
    public record Settings(int size, int speed, boolean everything, boolean running) {
        /** If a damaged save file has made them impossible, the drill begins anew. */
        public static Settings of(Device device) {
            String[] parts = device.choice.split(",");
            for (int size : SIZES) {
                for (int speed : SPEEDS) {
                    if (parts.length >= 4 && parts[0].equals("" + size) && parts[1].equals("" + speed)) {
                        return new Settings(size, speed, parts[2].equals("all"), parts[3].equals("run"));
                    }
                }
            }
            return new Settings(5, 10, true, false);
        }

        @Override
        public String toString() {
            return size + "," + speed + "," + (everything ? "all" : "ores") + "," + (running ? "run" : "stop");
        }
    }

    private final ServerLevel level;
    private final Device device;
    private Settings settings;
    private List<Container> chests = new ArrayList<>();
    private int y;
    private int index;
    private int passes;
    private boolean prepared;
    private boolean dugInLayer;
    private boolean dugAtAll;
    private boolean done;
    private double owed;
    private int age;
    private int shown;
    private int frameSize;
    private String problem = "";
    /** Since it was started or the world was opened. */
    private int dug;

    private Shape beam;
    private Shape glow;
    private Shape spot;
    private List<Shape> frame = new ArrayList<>();
    private List<Shape> ring = new ArrayList<>();

    private Drill(ServerLevel level, Device device) {
        this.level = level;
        this.device = device;
        this.settings = Settings.of(device);
        restart();
        Shape.clear(level, device.pos, box(SIZES[SIZES.length - 1]).inflate(2));
    }

    public static Drill of(ServerLevel level, Device device) {
        if (device.job == null) {
            device.job = new Drill(level, device);
        }
        return (Drill) device.job;
    }

    private void restart() {
        y = device.pos.getY() - 1;
        index = 0;
        passes = 0;
        wholePasses = 0;
        prepared = false;
        dugInLayer = false;
        dugAtAll = false;
        done = false;
        int reach = settings.size / 2 + 1;
        int[] area = {device.pos.getX() - reach, device.pos.getZ() - reach, device.pos.getX() + reach, device.pos.getZ() + reach};
        device.area = settings.running ? area : null;
        PowerGrid grid = PowerGrid.of(level);
        if (grid != null) {
            grid.moved();
        }
    }

    public Settings settings() {
        return settings;
    }

    public void change(PowerGrid grid, Settings next) {
        if (next.running && !settings.running) {
            dug = 0;
        }
        boolean again = next.size != settings.size || next.running != settings.running;
        settings = next;
        grid.choose(device, next.toString());
        if (again) {
            restart();
        }
        shown = SHOWN_TICKS;
    }

    /** Lets the frame around the shaft be visible for a while. */
    public void show() {
        shown = SHOWN_TICKS;
    }

    public int depth() {
        return y;
    }

    public int dug() {
        return dug;
    }

    public int bottom() {
        return level.getMinY();
    }

    /** What it is doing now, for the window. */
    public String status() {
        return done ? "Finished: everything down to bedrock is dug" : !settings.running ? "Not started" : !problem.isEmpty() ? problem
            : budget == 0 ? "Not enough electricity" : "Digging at height " + y;
    }

    public boolean isFinished() {
        return done;
    }

    @Override
    int wanted() {
        budget = 0;
        problem = "";
        if (!settings.running || done) {
            return 0;
        }
        chests = Storage.chests(level, device.pos);
        if (chests.isEmpty()) {
            problem = "Put a chest beside it";
            return 0;
        }
        flush();
        if (!device.out.isEmpty()) {
            problem = "The chests are full";
            return 0;
        }
        int r = settings.size / 2 + 1;
        for (int x = -r; x <= r + 15; x += 16) {
            for (int z = -r; z <= r + 15; z += 16) {
                if (!level.hasChunkAt(device.pos.offset(Math.min(x, r), 0, Math.min(z, r)))) {
                    problem = "Waiting for the land to load";
                    return 0;
                }
            }
        }
        return settings.speed;
    }

    /** Tries again to put away what did not fit. */
    private void flush() {
        for (String name : new ArrayList<>(device.out.keySet())) {
            int count = device.out.get(name);
            ItemStack stack = new ItemStack(Goods.item(name), count);
            Storage.insert(chests, stack);
            Device.add(device.out, name, stack.getCount() - count);
        }
    }

    @Override
    void tick() {
        age++;
        chests.removeIf(Storage::isGone);
        if (budget > 0) {
            owed = Math.min(owed + budget / 20.0, budget);
            int looks = LOOKS;
            BlockPos last = null;
            while (owed >= 1 && !done && looks > 0 && device.out.isEmpty()) {
                BlockPos pos = next(looks);
                looks -= lookedAt;
                if (pos == null) {
                    break;
                }
                dig(pos);
                owed--;
                last = pos;
            }
            if (last != null) {
                aim(last);
            }
        }
        if (shown > 0) {
            shown--;
        }
        draw();
    }

    private int lookedAt;

    /** Goes on to the next block that has to go. Null if there is none among so many. */
    private BlockPos next(int looks) {
        int size = settings.size;
        for (lookedAt = 0; lookedAt < looks; lookedAt++) {
            if (!prepared) {
                prepared = true;
                drain();
            }
            if (index >= size * size) {
                index = 0;
                prepared = false;
                if (dugInLayer && passes < MOST_PASSES) { // something may have fallen or flowed in
                    dugInLayer = false;
                    passes++;
                    continue;
                }
                dugInLayer = false;
                passes = 0;
                y--;
                if (y < level.getMinY()) {
                    finish();
                    return null;
                }
                continue;
            }
            int row = index / size;
            int column = row % 2 == 0 ? index % size : size - 1 - index % size; // back and forth, so that the beam does not jump
            index++;
            BlockPos pos = new BlockPos(device.pos.getX() - size / 2 + column, y, device.pos.getZ() - size / 2 + row);
            if (isDiggable(level, pos, level.getBlockState(pos))) {
                return pos;
            }
        }
        return null;
    }

    private void finish() {
        if (dugAtAll && ++wholePasses < 2) { // sand from the walls
            dugAtAll = false;
            y = device.pos.getY() - 1;
            return;
        }
        done = true;
        device.area = null;
        settings = new Settings(settings.size, settings.speed, settings.everything, false); // or it would search again when the world is opened
        PowerGrid grid = PowerGrid.of(level);
        if (grid != null) {
            grid.choose(device, settings.toString());
            grid.moved();
        }
    }

    private int wholePasses;

    /** Blocks with contents, machines and what cannot be broken stay. */
    static boolean isDiggable(ServerLevel level, BlockPos pos, BlockState state) {
        return !state.isAir() && !isLiquid(state) && state.getDestroySpeed(level, pos) >= 0 && !Compat.hasBlockEntity(state)
            && !(state.getBlock() instanceof PowerBlock) && !(state.getBlock() instanceof StreetLight.Pole);
    }

    static boolean isLiquid(BlockState state) {
        return !state.getFluidState().isEmpty() && state.canBeReplaced();
    }

    /** Takes the water and lava out of a layer, and builds a wall where more would flow in. */
    private void drain() {
        int r = settings.size / 2;
        BlockState wall = (y < 0 ? Blocks.COBBLED_DEEPSLATE : Blocks.COBBLESTONE).defaultBlockState();
        for (int x = -r - 1; x <= r + 1; x++) {
            for (int z = -r - 1; z <= r + 1; z++) {
                boolean outsideX = Math.abs(x) > r;
                boolean outsideZ = Math.abs(z) > r;
                BlockPos pos = new BlockPos(device.pos.getX() + x, y, device.pos.getZ() + z);
                if (outsideX && outsideZ || !isLiquid(level.getBlockState(pos))) {
                    continue;
                }
                level.setBlock(pos, outsideX || outsideZ ? wall : Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
            }
        }
    }

    private void dig(BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        for (ItemStack stack : Compat.drops(state, level, pos)) {
            if (settings.everything || !isJunk(stack)) {
                store(level, device, chests, stack);
            }
        }
        if (dug % 3 == 0) {
            level.levelEvent(2001, pos, Block.getId(state));
        }
        level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        dugInLayer = true;
        dugAtAll = true;
        dug++;
    }

    static boolean isJunk(ItemStack stack) {
        Price price = PriceTable.get(Compat.id(stack.getItem()));
        return price != null && price.buyCents <= JUNK_CENTS;
    }

    /** Puts something into the chests. What does not fit waits in the machine. */
    static void store(ServerLevel level, Device device, List<Container> chests, ItemStack stack) {
        Storage.insert(chests, stack);
        if (!stack.isEmpty()) {
            if (Goods.isPlain(stack)) {
                Device.add(device.out, PowerGrid.name(stack), stack.getCount());
            } else {
                Block.popResource(level, device.pos.above(), stack);
            }
        }
    }

    // --- what one sees

    private AABB box(int size) {
        double r = size / 2.0;
        Vec3 c = Compat.center(device.pos);
        return new AABB(c.x - r, level.getMinY(), c.z - r, c.x + r, device.pos.getY(), c.z + r);
    }

    private Vec3 muzzle() {
        return Compat.center(device.pos).add(0, -0.45, 0);
    }

    private void aim(BlockPos pos) {
        Vec3 target = Compat.center(pos).add(0, 0.4, 0);
        if (beam == null || beam.isGone()) {
            beam = Shape.model(level, device.pos, "laser_core", muzzle(), 0);
            glow = Shape.model(level, device.pos, "laser_glow", muzzle(), 0);
            spot = Shape.model(level, device.pos, "laser_glow", target, 2);
            spot.size(1.15F, 1.15F, 1.15F, 0);
        }
        float flicker = 0.02F * (age % 3);
        beam.reach(target, 0.07F + flicker, 2);
        glow.reach(target, 0.24F + 2 * flicker, 2);
        spot.moveTo(target.add(0, -0.4, 0));
        if (age % 4 == 0) {
            Compat.flames(level, target.x, target.y, target.z);
        }
    }

    private void draw() {
        boolean working = budget > 0 && !done;
        if (!working && beam != null) {
            remove(List.of(beam, glow, spot));
            beam = null;
        }
        boolean visible = shown > 0 || settings.running && !done;
        if (!frame.isEmpty() && (!visible || frameSize != settings.size || age % 20 == 0 && frame.stream().anyMatch(Shape::isGone))) {
            remove(frame);
            frame = new ArrayList<>();
        }
        if (visible && frame.isEmpty()) {
            frameSize = settings.size;
            AABB box = box(settings.size);
            AABB top = new AABB(box.minX, box.maxY + 0.05, box.minZ, box.maxX, box.maxY + 0.05, box.maxZ);
            frame = Shape.frame(level, device.pos, "hazard_beam", top, 0.09F);
        }
        if (working && age % 10 == 0 || !working && !ring.isEmpty()) {
            remove(ring);
            ring = new ArrayList<>();
            if (working) {
                AABB box = box(settings.size);
                ring = Shape.frame(level, device.pos, "laser_core", new AABB(box.minX + 0.05, y + 1.02, box.minZ + 0.05, box.maxX - 0.05, y + 1.02, box.maxZ - 0.05), 0.04F);
            }
        }
    }

    private static void remove(List<Shape> shapes) {
        shapes.forEach(Shape::remove);
    }

    @Override
    void stop() {
        if (beam != null) {
            remove(List.of(beam, glow, spot));
        }
        remove(frame);
        remove(ring);
        Shape.clear(level, device.pos, box(SIZES[SIZES.length - 1]).inflate(2));
    }
}
