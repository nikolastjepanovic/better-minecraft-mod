package betterminecraft.power;

import betterminecraft.Compat;
import betterminecraft.furniture.WardrobeContents;
import betterminecraft.mixin.CompoundContainerAccess;
import betterminecraft.shop.Goods;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.CompoundContainer;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;

/**
 * Chests, barrels and wardrobes that touch each other are one store. The hub keeps it sorted: every category of the shop
 * begins in a chest of its own as long as there are enough, and equal things are always together.
 */
public final class Storage {
    /** Blocks of one store. */
    static final int MOST = 512;
    /** The order of the categories in the chests. */
    private static final List<String> ORDER = Arrays.asList("building", "wood", "colored", "nature", "food", "minerals", "drops", "tools",
        "combat", "redstone", "decor", "treasure", "");

    /** Something that can be in many slots. Two of them are equal if the game would stack them. */
    public static final class Kind {
        public final ItemStack one;
        private final int hash;

        public Kind(ItemStack stack) {
            one = stack.copyWithCount(1);
            hash = ItemStack.hashItemAndComponents(one);
        }

        @Override
        public boolean equals(Object other) {
            return other instanceof Kind kind && kind.hash == hash && ItemStack.isSameItemSameComponents(one, kind.one);
        }

        @Override
        public int hashCode() {
            return hash;
        }

        public String category() {
            return Goods.category(one);
        }
    }

    private Storage() {
    }

    // --- which chests belong to it

    private static boolean isChest(BlockEntity entity) {
        return entity instanceof ChestBlockEntity || entity instanceof BarrelBlockEntity || entity instanceof WardrobeContents;
    }

    /** The other half of a double chest, or null. */
    private static BlockPos partner(ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        return state.getBlock() instanceof ChestBlock && state.getValue(ChestBlock.TYPE) != ChestType.SINGLE ? ChestBlock.getConnectedBlockPos(pos, state) : null;
    }

    /** Everything that can be reached from a machine through chests that touch each other. The nearest ones come first. */
    static List<Container> chests(ServerLevel level, BlockPos start) {
        return chests(level, start, new ArrayList<>());
    }

    /** @param hubs gets the place of every other Smart Storage of the same store */
    private static List<Container> chests(ServerLevel level, BlockPos start, List<BlockPos> hubs) {
        List<Container> found = new ArrayList<>();
        Set<BlockPos> seen = new HashSet<>(Collections.singleton(start));
        Deque<BlockPos> queue = new ArrayDeque<>(Collections.singleton(start));
        while (!queue.isEmpty() && seen.size() < 20 * MOST && found.size() < MOST) {
            BlockPos pos = queue.remove();
            BlockPos intake = level.getBlockState(pos).getBlock() == PowerItems.block(Machine.STORAGE) ? pos.above() : null;
            if (intake != null && isChest(level.getBlockEntity(intake))) {
                seen.add(intake);
                BlockPos other = partner(level, intake);
                if (other != null) {
                    seen.add(other);
                }
            }
            for (Direction side : Direction.values()) {
                BlockPos next = pos.relative(side);
                if (!level.hasChunkAt(next) || !seen.add(next)) {
                    continue;
                }
                if (isChest(level.getBlockEntity(next))) {
                    BlockPos other = partner(level, next);
                    if (other != null && seen.add(other)) {
                        queue.add(other);
                    }
                    Container container = HopperBlockEntity.getContainerAt(level, next);
                    if (container != null) {
                        found.add(container);
                        queue.add(next);
                    }
                } else if (level.getBlockState(next).getBlock() instanceof PowerBlock block
                        && (block.machine == Machine.STORAGE || block.machine == Machine.BUILDER || block.machine == Machine.DRILL)) {
                    if (block.machine == Machine.STORAGE) {
                        hubs.add(next);
                    }
                    queue.add(next);
                }
            }
        }
        return found;
    }

    /** The chest on top of the hub. What is put there is stored away. */
    private static Container intake(ServerLevel level, Device device) {
        return isChest(level.getBlockEntity(device.pos.above())) ? HopperBlockEntity.getContainerAt(level, device.pos.above()) : null;
    }

    /** Whether a chest was broken or has unloaded since it was found. What is put into it then is lost. */
    static boolean isGone(Container chest) {
        return chest instanceof BlockEntity entity ? entity.isRemoved()
            : chest instanceof CompoundContainerAccess both && (isGone(both.betterMinecraftMod$first()) || isGone(both.betterMinecraftMod$second()));
    }

    // --- what is inside

    static Map<Kind, Integer> contents(List<Container> chests) {
        Map<Kind, Integer> contents = new LinkedHashMap<>();
        for (Container chest : chests) {
            for (int i = 0; i < chest.getContainerSize(); i++) {
                ItemStack stack = chest.getItem(i);
                if (!stack.isEmpty()) {
                    contents.merge(new Kind(stack), stack.getCount(), Integer::sum);
                }
            }
        }
        return contents;
    }

    /** For the window: everything in it, sorted as in the chests. */
    public static Map<Kind, Integer> contents(ServerLevel level, Device device) {
        Map<Kind, Integer> all = contents(chests(level, device.pos));
        Map<Kind, Integer> sorted = new LinkedHashMap<>();
        all.entrySet().stream().sorted(Map.Entry.comparingByKey(BY_PLACE)).forEach(e -> sorted.put(e.getKey(), e.getValue()));
        return sorted;
    }

    /** Free slots and all slots. */
    public static int[] room(ServerLevel level, Device device) {
        int[] room = new int[2];
        for (Container chest : chests(level, device.pos)) {
            room[0] += free(chest);
            room[1] += chest.getContainerSize();
        }
        return room;
    }

    static int free(Container chest) {
        int free = 0;
        for (int i = 0; i < chest.getContainerSize(); i++) {
            free += chest.getItem(i).isEmpty() ? 1 : 0;
        }
        return free;
    }

    /** Puts as much as fits into the chests, first onto equal stacks. What is left stays in the stack. */
    static void insert(List<Container> chests, ItemStack stack) {
        for (boolean empty : new boolean[] {false, true}) {
            for (Container chest : chests) {
                for (int i = 0; i < chest.getContainerSize() && !stack.isEmpty(); i++) {
                    ItemStack there = chest.getItem(i);
                    int most = Math.min(stack.getMaxStackSize(), chest.getMaxStackSize());
                    if (there.isEmpty() ? empty : !empty && ItemStack.isSameItemSameComponents(there, stack)) {
                        int moved = Math.min(stack.getCount(), most - there.getCount());
                        if (moved > 0) {
                            chest.setItem(i, stack.copyWithCount(there.getCount() + moved));
                            chest.setChanged();
                            stack.shrink(moved);
                        }
                    }
                }
            }
        }
    }

    /** Takes up to this many out of the chests, the last ones first, so that the rest stays together. Returns how many. */
    static int remove(List<Container> chests, Kind kind, int count) {
        int left = count;
        for (int c = chests.size() - 1; c >= 0; c--) {
            Container chest = chests.get(c);
            for (int i = chest.getContainerSize() - 1; i >= 0 && left > 0; i--) {
                ItemStack stack = chest.getItem(i);
                if (!stack.isEmpty() && stack.getItem() == kind.one.getItem() && ItemStack.isSameItemSameComponents(stack, kind.one)) {
                    int taken = Math.min(left, stack.getCount());
                    ItemStack rest = stack.copyWithCount(stack.getCount() - taken);
                    chest.setItem(i, rest.isEmpty() ? ItemStack.EMPTY : rest);
                    chest.setChanged();
                    left -= taken;
                }
            }
        }
        return count - left;
    }

    /** For the window. */
    public static ItemStack take(ServerLevel level, Device device, Kind kind, int count) {
        int taken = remove(chests(level, device.pos), kind, count);
        return taken == 0 ? ItemStack.EMPTY : kind.one.copyWithCount(taken);
    }

    /** For the window. Returns false if nothing fits. */
    public static boolean put(ServerLevel level, Device device, ItemStack stack) {
        int before = stack.getCount();
        insert(chests(level, device.pos), stack);
        return stack.getCount() < before;
    }

    // --- every second

    static boolean isEmpty(ServerLevel level, Device device) {
        for (Direction side : Direction.values()) {
            if (isChest(level.getBlockEntity(device.pos.relative(side)))) {
                return false;
            }
        }
        return true;
    }

    static void work(ServerLevel level, Device device) {
        List<BlockPos> hubs = new ArrayList<>();
        List<Container> chests = chests(level, device.pos, hubs);
        Container intake = intake(level, device);
        if (chests.isEmpty() || isOpen(level, chests)) {
            return; // or things would move away under somebody's cursor
        }
        if (intake != null) {
            for (int i = 0; i < intake.getContainerSize(); i++) {
                ItemStack stack = intake.getItem(i);
                if (!stack.isEmpty()) {
                    ItemStack left = stack.copy();
                    insert(chests, left);
                    if (left.getCount() < stack.getCount()) {
                        intake.setItem(i, left.isEmpty() ? ItemStack.EMPTY : left);
                        intake.setChanged();
                    }
                }
            }
        }
        if (hubs.stream().anyMatch(other -> other.compareTo(device.pos) < 0)) {
            return; // two that sort the same chests would never finish
        }
        long now = fingerprint(chests);
        if (now != device.sorted) {
            sort(chests);
            device.sorted = fingerprint(chests);
        }
    }

    private static boolean isOpen(ServerLevel level, List<Container> chests) {
        for (ServerPlayer player : level.players()) {
            if (player.containerMenu instanceof ChestMenu menu && !(menu.getContainer() instanceof SimpleContainer)) {
                for (Container chest : chests) {
                    // The two halves of a double chest get a new container every time, so any open one counts
                    if (chest == menu.getContainer() || chest instanceof CompoundContainer && menu.getContainer() instanceof CompoundContainer) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private static long fingerprint(List<Container> chests) {
        long print = chests.size() + 1;
        for (Container chest : chests) {
            for (int i = 0; i < chest.getContainerSize(); i++) {
                ItemStack stack = chest.getItem(i);
                print = print * 31 + (stack.isEmpty() ? 7 : ItemStack.hashItemAndComponents(stack) * 131L + stack.getCount());
            }
        }
        return print;
    }

    private static final Comparator<Kind> BY_PLACE = Comparator.comparing((Kind kind) -> ORDER.indexOf(kind.category()))
        .thenComparing(kind -> Goods.family(kind.one)).thenComparing(kind -> Compat.id(kind.one.getItem()))
        .thenComparing(kind -> kind.one.getHoverName().getString()).thenComparingInt(kind -> kind.hash);

    /** Puts everything where it belongs, all at once. If that is not possible, nothing changes. */
    static void sort(List<Container> chests) {
        List<Map.Entry<Kind, Integer>> all = new ArrayList<>(contents(chests).entrySet());
        all.sort(Map.Entry.comparingByKey(BY_PLACE));
        List<List<ItemStack>> groups = new ArrayList<>();
        String category = null;
        int stacks = 0;
        for (Map.Entry<Kind, Integer> e : all) {
            if (!e.getKey().category().equals(category)) {
                category = e.getKey().category();
                groups.add(new ArrayList<>());
            }
            for (int left = e.getValue(); left > 0; left -= e.getKey().one.getMaxStackSize()) {
                groups.get(groups.size() - 1).add(e.getKey().one.copyWithCount(Math.min(left, e.getKey().one.getMaxStackSize())));
                stacks++;
            }
        }
        List<ItemStack[]> plan = new ArrayList<>();
        int room = 0;
        for (Container chest : chests) {
            ItemStack[] slots = new ItemStack[chest.getContainerSize()];
            Arrays.fill(slots, ItemStack.EMPTY);
            plan.add(slots);
            room += slots.length;
        }
        if (stacks > room) {
            return;
        }
        int chest = 0;
        int slot = 0;
        for (List<ItemStack> group : groups) {
            // A new category begins in the next chest if everything still fits afterwards
            if (slot > 0 && chest < plan.size() && room - (plan.get(chest).length - slot) >= stacks) {
                room -= plan.get(chest).length - slot;
                chest++;
                slot = 0;
            }
            for (ItemStack stack : group) {
                if (slot == plan.get(chest).length) {
                    chest++;
                    slot = 0;
                }
                plan.get(chest)[slot++] = stack;
                room--;
                stacks--;
            }
        }
        for (int c = 0; c < chests.size(); c++) {
            Container container = chests.get(c);
            boolean changed = false;
            for (int i = 0; i < plan.get(c).length; i++) {
                if (!ItemStack.matches(container.getItem(i), plan.get(c)[i])) {
                    container.setItem(i, plan.get(c)[i]);
                    changed = true;
                }
            }
            if (changed) {
                container.setChanged();
            }
        }
    }
}
