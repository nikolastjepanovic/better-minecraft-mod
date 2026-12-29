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
    /** Energy it made and took in the last second. */
    public long made;
    public long spent;
    /** Seconds for which a conduit still shows that something flows through it. */
    int flow;
    /** The dimension it is in, once the world is running. */
    ServerLevel level;
    /** Temperature of a reactor, from 0 to 100. It explodes at 100. */
    public int heat;
    /** What a radar sees, closest first. */
    public List<String> signals = Collections.emptyList();
    /** What a storage contained when it was sorted the last time. */
    long sorted;
    /** What a drill or builder is doing, or null before its first second. */
    Job job;
    /** The chunks a drill or builder needs besides its own: the first and last block, x and z. */
    int[] area;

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

    /** Energy in all the fuel that is in it. */
    public long allFuel() {
        long all = fuel;
        if (machine.keepsFuel()) {
            for (Map.Entry<String, Integer> e : in.entrySet()) {
                all += (long) machine.fuel(e.getKey()) * e.getValue();
            }
        }
        return all;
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

    /** The part of a machine that works in every tick. */
    abstract static class Job {
        /** Blocks for which there is electricity in this second. */
        int budget;

        /** Blocks it would like to handle in the next second. */
        abstract int wanted();

        abstract void tick();

        /** Takes away what it shows. */
        abstract void stop();
    }

    /** What all machines of one kind in a network did in the last second. */
    public static final class Group {
        public int count;
        public long made;
        public long used;
        public long stored;
        public long capacity;
    }

    /** What a network did in the last second. */
    public static final class Network {
        public long produced;
        public long used;
        public long stored;
        public long capacity;
        public int devices;
        /** What the batteries got in this second, or less than 0 if they gave something. */
        public long gain;
        /** All machines of one kind together. */
        public final Map<Machine, Group> groups = new java.util.EnumMap<>(Machine.class);
        /** Whether electricity goes from one block to another. */
        boolean flows() {
            return used > 0 || gain != 0;
        }

        /** How much of the energy that is sold comes from the machines of one kind. What batteries add belongs to nobody. */
        public long soldBy(Machine machine) {
            Group sellers = groups.get(Machine.SELLER);
            Group kind = groups.get(machine);
            return sellers == null || kind == null || produced <= 0 ? 0 : Math.round((double) Math.min(sellers.used, produced) * kind.made / produced);
        }

        /** Everything with a window, for the control screen. */
        public final List<Device> machines = new ArrayList<>();
    }
}
