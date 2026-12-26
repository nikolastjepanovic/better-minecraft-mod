package betterminecraft.power;

import betterminecraft.Compat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;

/** One placed machine. Kept in the save file of {@link PowerGrid} rather than in the block. */
public final class Device {
    public final Machine machine;
    public final BlockPos pos;
    public final UUID owner;
    public long energy;
    /** Energy in the fuel that is waiting to be burned. */
    public long fuel;
    /** What a furnace has earned for its owner to collect, in thousandths of an experience point. */
    public long experience;
    /** Seconds spent on the current item. */
    int progress;
    /** The ore of a miner, the mode of an exporter, the target of a teleporter or wireless link. */
    public String choice = "";
    /** Given by the player, or empty. */
    public String name = "";
    /** Whether it may use electricity. */
    public boolean enabled = true;
    /** Plain items by name, without namespace. */
    public final Map<String, Integer> in = new TreeMap<>();
    public final Map<String, Integer> out = new TreeMap<>();

    /** The network it belonged to in the last second, or null. */
    public Network network;
    boolean active;
    /** Energy it wants in this second to do its work. */
    int need;
    /** The dimension it is in, once the world is running. */
    ServerLevel level;
    /** Temperature of a reactor, from 0 to 100. It explodes at 100. */
    public int heat;
    /** What a radar sees, closest first. */
    public List<String> signals = Collections.emptyList();

    Device(Machine machine, BlockPos pos, UUID owner) {
        this.machine = machine;
        this.pos = pos;
        this.owner = owner;
    }

    public String label() {
        return name.isEmpty() ? machine.title : name;
    }

    public boolean isActive() {
        return active;
    }

    static String key(BlockPos pos) {
        return pos.getX() + "," + pos.getY() + "," + pos.getZ();
    }

    public boolean isIn(Level other) {
        return level == other;
    }

    public String dimension() {
        return level == null ? "" : Compat.dimension(level).replace("minecraft:", "").replace('_', ' ');
    }

    public boolean isLinkedTo(Device other) {
        return choice.equals(key(other.pos));
    }

    static int total(Map<String, Integer> items) {
        int sum = 0;
        for (int count : items.values()) {
            sum += count;
        }
        return sum;
    }

    static void add(Map<String, Integer> items, String item, int count) {
        items.merge(item, count, Integer::sum);
        if (items.get(item) <= 0) {
            items.remove(item);
        }
    }

    /** What a network did in the last second. */
    public static final class Network {
        public long produced;
        public long used;
        public long stored;
        public long capacity;
        public int devices;
        /** Everything with a window, for the control screen. */
        public final List<Device> machines = new ArrayList<>();
    }
}
