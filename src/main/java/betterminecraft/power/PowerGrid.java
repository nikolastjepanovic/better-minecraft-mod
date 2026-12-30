package betterminecraft.power;

import betterminecraft.BetterMinecraftMod;
import betterminecraft.Compat;
import betterminecraft.SaveFile;
import betterminecraft.economy.Economy;
import betterminecraft.economy.Price;
import betterminecraft.economy.PriceTable;
import betterminecraft.shop.Goods;
import betterminecraft.shop.Screens;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.Deque;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.WaterFluid;

/** All machines of a world, and the blueprints its players own. Works once a second, in loaded chunks only. */
public final class PowerGrid {
    /** The market on which all electricity is sold. */
    public static final Price ENERGY = new Price("electricity", Machine.ENERGY_CENTS, "electricity", "power", false, false);

    private static final int SECOND = 20;
    private static final int MAX_ITEMS = 576;
    private static final int CHARGER_INPUT = 1000;
    static final int SELLER_INPUT = 1000;
    /** Share of the energy that survives when a machine is blown up. */
    private static final double SALVAGE = 0.5;
    /** Ores for the miner; the first name that exists in this version counts. */
    private static final String[][] ORES = {{"coal"}, {"raw_copper"}, {"raw_iron", "iron_ore"}, {"raw_gold", "gold_ore"},
        {"redstone"}, {"lapis_lazuli"}, {"quartz"}, {"emerald"}, {"diamond"}, {"ancient_debris"}};

    private final Path file;
    /** By dimension and position. */
    private final Map<String, Map<BlockPos, Device>> devices = new TreeMap<>();
    private final Map<UUID, Set<Machine>> blueprints = new HashMap<>();
    private final Random random = new Random();
    private final Lifts lifts = new Lifts(this);
    private final Guard guard = new Guard();
    /** Chunks kept loaded by this mod since the world was opened, by dimension. */
    private final Map<String, Set<Long>> forced = new HashMap<>();
    /** Drills and builders in loaded chunks. */
    private final List<Device> workers = new ArrayList<>();
    private boolean layoutChanged = true;
    private boolean dirty;

    public PowerGrid(Path file) throws IOException {
        this.file = file;
        if (Files.exists(file)) {
            load();
        }
    }

    /** Null on the client, and if the save file cannot be read. */
    static PowerGrid of(Level level) {
        return level instanceof ServerLevel ? BetterMinecraftMod.power(((ServerLevel) level).getServer()) : null;
    }

    void changed() {
        dirty = true;
    }

    /** Other chunks have to stay loaded from now on. */
    void moved() {
        layoutChanged = true;
    }

    Collection<Device> devices(Level level) {
        return in(level).values();
    }

    /** What all power plants of a player made in the last second, in every dimension. Nobody is there to run what is not loaded. */
    public long made(UUID player) {
        long made = 0;
        for (Map<BlockPos, Device> level : devices.values()) {
            for (Device device : level.values()) {
                made += device.network != null && device.owner.equals(player) ? device.made : 0;
            }
        }
        return made;
    }

    /** The energy that all Grid Exporters of a player took to sell in the last second. */
    public long sold(UUID player) {
        long sold = 0;
        for (Map<BlockPos, Device> level : devices.values()) {
            for (Device device : level.values()) {
                sold += device.network != null && device.machine == Machine.SELLER && device.owner.equals(player) ? device.spent : 0;
            }
        }
        return sold;
    }

    /** What a Grid Exporter gets for so much energy, in cents. */
    public static long saleCents(long energy) {
        return Math.round(ENERGY.buyCents * Economy.SOLD_SHARE * energy);
    }

    private Map<BlockPos, Device> in(Level level) {
        return devices.getOrDefault(Compat.dimension(level), Collections.emptyMap());
    }

    public Device at(Level level, BlockPos pos) {
        return in(level).get(pos);
    }

    /** Takes away everything that machines only show. */
    public void stop(MinecraftServer server) {
        if (layoutChanged) { // the world remembers which chunks stay loaded
            keepLoaded(server);
        }
        for (Device device : workers) {
            if (device.job != null) {
                device.job.stop();
                device.job = null;
            }
        }
    }

    // --- blueprints

    public boolean hasBlueprint(UUID player, Machine machine) {
        return blueprints.getOrDefault(player, Collections.emptySet()).contains(machine);
    }

    public void addBlueprint(UUID player, Machine machine) {
        blueprints.computeIfAbsent(player, p -> EnumSet.noneOf(Machine.class)).add(machine);
        dirty = true;
    }

    // --- placing and breaking

    Device place(Level level, BlockPos pos, Machine machine, UUID owner, long energy) {
        remove(level, pos, SALVAGE, true); // what was destroyed here in the same second
        Device device = new Device(machine, pos, owner);
        device.energy = machine == Machine.SELLER ? energy : Math.min(energy, machine.capacity); // an exporter only holds what it has not sold yet
        device.level = (ServerLevel) level;
        devices.computeIfAbsent(Compat.dimension(level), d -> new HashMap<>()).put(pos, device);
        dirty = true;
        layoutChanged = true;
        connect(level, pos);
        return device;
    }

    /** @param salvage share of the energy that is kept in the dropped item */
    void remove(Level level, BlockPos pos, double salvage, boolean drop) {
        Device device = in(level).remove(pos);
        if (device == null) {
            return;
        }
        dirty = true;
        layoutChanged = true;
        connect(level, pos);
        if (device.job != null) {
            device.job.stop();
        }
        if (drop) {
            for (long rods = device.machine == Machine.REACTOR ? device.fuel / Machine.ROD_ENERGY : 0; rods > 0; rods--) {
                Block.popResource(level, pos, new ItemStack(PowerItems.uraniumRod()));
            }
            Block.popResource(level, pos, PowerItems.create(device.machine, (long) (device.energy * salvage)));
            drop(level, pos, device.in);
            drop(level, pos, device.out);
            Compat.dropExperience((ServerLevel) level, Compat.center(pos), points(device));
        }
    }

    private static void drop(Level level, BlockPos pos, Map<String, Integer> items) {
        items.forEach((name, count) -> {
            Item item = Goods.item(name);
            int most = item == null ? 0 : new ItemStack(item).getMaxStackSize();
            for (int left = count; item != null && left > 0; left -= most) {
                Block.popResource(level, pos, new ItemStack(item, Math.min(most, left)));
            }
        });
    }

    /** Lets the conduits around a changed position grow or lose an arm. */
    private void connect(Level level, BlockPos changed) {
        shape(level, changed);
        for (Direction side : Direction.values()) {
            shape(level, changed.relative(side));
        }
    }

    private void shape(Level level, BlockPos pos) {
        Device device = at(level, pos);
        if (device != null && device.machine.isThin() && level.hasChunkAt(pos)) {
            PowerBlock.Conduit block = (PowerBlock.Conduit) PowerItems.block(device.machine);
            BlockState now = level.getBlockState(pos);
            if (now.getBlock() == block) {
                BlockState next = block.connected(now, side -> at(level, pos.relative(side)) != null);
                if (now != next) {
                    level.setBlock(pos, next, 2);
                }
            }
        }
    }

    void open(ServerPlayer player, Level level, BlockPos pos, Machine machine) {
        Device device = at(level, pos);
        if (device == null) { // placed by a command
            device = place(level, pos, machine, player.getUUID(), 0);
        }
        Screens.openMachine(player, ((ServerLevel) level).getServer(), this, device);
    }

    // --- every second

    /** How long a conduit still shines after the last electricity. */
    private static final int FLOW_SECONDS = 3;

    public void tick(MinecraftServer server, Economy economy) {
        if (devices.isEmpty()) {
            return;
        }
        lifts.tick(server);
        for (Device device : workers) {
            if (device.job != null && device.network != null) {
                device.job.tick();
            }
        }
        guard.tick(server.getTickCount());
        if (server.getTickCount() % SECOND != 0) {
            return;
        }
        if (layoutChanged) {
            layoutChanged = false;
            keepLoaded(server);
        }
        List<Device> running = new ArrayList<>();
        List<List<Device>> networks = new ArrayList<>();
        for (ServerLevel level : server.getAllLevels()) {
            Map<BlockPos, Device> loaded = new HashMap<>();
            for (Device device : new ArrayList<>(devices(level))) {
                if (device.level == null) {
                    repair(device);
                }
                device.level = level;
                if (!isLoaded(level, device)) {
                    device.network = null;
                } else if (level.getBlockState(device.pos).getBlock() != PowerItems.block(device.machine)) {
                    remove(level, device.pos, SALVAGE, true); // an explosion, or anything else that is not a player
                } else {
                    device.active = false;
                    loaded.put(device.pos, device);
                }
            }
            running.addAll(loaded.values());
            networks.addAll(networks(loaded));
        }
        List<Device> links = links(running);
        for (List<Device> network : join(networks)) {
            run(server, economy, network, links);
        }
        workers.clear();
        running.stream().filter(device -> device.machine.isWorker() || device.machine == Machine.SELLER).forEach(workers::add);
        guard.watch(running);
        for (Device device : running) { // last, because a link works for machines of other networks
            BlockState state = device.level.getBlockState(device.pos);
            if (device.machine == Machine.SELLER) {
                Meter.update((ServerLevel) device.level, device);
            }
            if (device.machine == Machine.CONDUIT) { // it shines a little longer, so that it does not flicker
                device.flow = device.network != null && device.network.flows() ? FLOW_SECONDS : Math.max(0, device.flow - 1);
                if (state.getBlock() == PowerItems.block(Machine.CONDUIT) && state.getValue(PowerBlock.LIT) != device.flow > 0) {
                    device.level.setBlock(device.pos, state.setValue(PowerBlock.LIT, device.flow > 0), 2);
                }
            }
            if (!device.machine.isThin() && state.getBlock() == PowerItems.block(device.machine) && state.getValue(PowerBlock.LIT) != device.active) {
                BlockState next = state.setValue(PowerBlock.LIT, device.active);
                device.level.setBlock(device.pos, next, 3);
                if (next.getBlock() instanceof StreetLight light) {
                    light.shine(device.level, device.pos, next);
                }
            }
        }
        for (Device device : running) {
            if (device.heat >= 100) {
                Plants.explode(this, device);
            }
        }
    }

    /** A machine also looks at the blocks around it, which must not load the next chunk again and again. */
    private static boolean isLoaded(ServerLevel level, Device device) {
        int reach = device.machine.isThin() ? 0 : Machine.FARM_RADIUS;
        return level.hasChunksAt(device.pos.offset(-reach, 0, -reach), device.pos.offset(reach, 0, reach));
    }

    /** Takes away what a damaged save file says and what does not exist, before the machine works with it for the first time. */
    private void repair(Device device) {
        if (device.machine == Machine.MINER && !device.choice.isEmpty() && !ores().contains(device.choice)) {
            choose(device, "");
        }
        for (Map<String, Integer> items : Arrays.asList(device.in, device.out)) {
            dirty |= items.entrySet().removeIf(e -> Goods.item(e.getKey()) == null || e.getValue() <= 0);
        }
        for (String name : new ArrayList<>(device.in.keySet())) {
            if (device.machine == Machine.FURNACE ? !canSmelt(new ItemStack(Goods.item(name)))
                    : device.machine.keepsFuel() ? device.machine.fuel(name) == 0 : !Field.isSeed(name)) {
                Device.add(device.out, name, device.in.remove(name));
                dirty = true;
            }
        }
    }

    /** The chunks of everything that can have electricity, by dimension. */
    static Map<String, Set<Long>> powered(Map<String, Map<BlockPos, Device>> devices) {
        List<List<Device>> networks = new ArrayList<>();
        Map<Device, String> dimensions = new HashMap<>();
        devices.forEach((dimension, map) -> {
            networks.addAll(networks(map));
            map.values().forEach(device -> dimensions.put(device, dimension));
        });
        Map<String, Set<Long>> chunks = new HashMap<>();
        Map<String, Map<String, Device>> targets = new HashMap<>();
        for (List<Device> network : join(networks)) {
            if (network.stream().noneMatch(device -> device.machine.isSource())) {
                continue;
            }
            for (Device device : network) {
                String dimension = dimensions.get(device);
                Set<Long> found = chunks.computeIfAbsent(dimension, d -> new HashSet<>());
                found.add(chunk(device));
                for (int x = device.area == null ? 1 : device.area[0] >> 4; device.area != null && x <= device.area[2] >> 4; x++) {
                    for (int z = device.area[1] >> 4; z <= device.area[3] >> 4; z++) {
                        found.add((long) x << 32 | z & 0xFFFFFFFFL);
                    }
                }
                if (device.machine == Machine.LINK && !device.choice.isEmpty()) { // its machine is not part of the network
                    Device target = targets.computeIfAbsent(dimension, d -> byKey(devices.get(d).values())).get(device.choice);
                    if (target != null) {
                        found.add(chunk(target));
                    }
                }
            }
        }
        return chunks;
    }

    private static Map<String, Device> byKey(Collection<Device> devices) {
        Map<String, Device> found = new HashMap<>();
        devices.forEach(device -> found.put(Device.key(device.pos), device));
        return found;
    }

    private static long chunk(Device device) {
        return (long) (device.pos.getX() >> 4) << 32 | (device.pos.getZ() >> 4) & 0xFFFFFFFFL;
    }

    /** Keeps everything that can have electricity running while the player is somewhere else. */
    private void keepLoaded(MinecraftServer server) {
        Map<String, Set<Long>> wanted = powered(devices);
        for (ServerLevel level : server.getAllLevels()) {
            Set<Long> now = wanted.getOrDefault(Compat.dimension(level), Collections.emptySet());
            Set<Long> before = forced.getOrDefault(Compat.dimension(level), Collections.emptySet());
            for (long chunk : now) {
                if (!before.contains(chunk)) {
                    level.setChunkForced((int) (chunk >> 32), (int) chunk, true);
                }
            }
            for (long chunk : before) {
                if (!now.contains(chunk)) {
                    level.setChunkForced((int) (chunk >> 32), (int) chunk, false);
                }
            }
        }
        forced.clear();
        forced.putAll(wanted);
    }

    /** Makes one network of all networks that have a relay of the same player. */
    static List<List<Device>> join(List<List<Device>> networks) {
        List<List<Device>> joined = new ArrayList<>();
        Map<UUID, List<Device>> byOwner = new HashMap<>();
        for (List<Device> network : networks) {
            List<Device> result = new ArrayList<>(network);
            for (Device device : network) {
                List<Device> other = device.machine == Machine.RELAY && device.enabled ? byOwner.put(device.owner, result) : null;
                if (other != null && other != result) {
                    result.addAll(other);
                    joined.removeIf(list -> list == other);
                    byOwner.replaceAll((owner, list) -> list == other ? result : list);
                }
            }
            joined.add(result);
        }
        return joined;
    }

    /** Groups machines that touch each other or share a wireless hub. */
    static List<List<Device>> networks(Map<BlockPos, Device> all) {
        List<Device> hubs = new ArrayList<>();
        for (Device device : all.values()) {
            if (device.machine == Machine.HUB) {
                hubs.add(device);
            }
        }
        List<List<Device>> networks = new ArrayList<>();
        Set<Device> seen = new HashSet<>();
        for (Device start : all.values()) {
            if (!seen.add(start)) {
                continue;
            }
            List<Device> network = new ArrayList<>();
            Deque<Device> queue = new ArrayDeque<>(Collections.singleton(start));
            while (!queue.isEmpty()) {
                Device device = queue.remove();
                network.add(device);
                List<Device> next = new ArrayList<>();
                for (Direction side : Direction.values()) {
                    Device neighbor = all.get(device.pos.relative(side));
                    if (neighbor != null) {
                        next.add(neighbor);
                    }
                }
                if (device.machine == Machine.HUB) {
                    for (Device other : all.values()) {
                        if (isNear(device, other, other.machine == Machine.HUB ? Machine.HUB_LINK : Machine.HUB_RADIUS)) {
                            next.add(other);
                        }
                    }
                } else {
                    for (Device hub : hubs) {
                        if (isNear(device, hub, Machine.HUB_RADIUS)) {
                            next.add(hub);
                        }
                    }
                }
                for (Device other : next) {
                    if (seen.add(other)) {
                        queue.add(other);
                    }
                }
            }
            networks.add(network);
        }
        return networks;
    }

    private static boolean isNear(Device a, Device b, int radius) {
        long x = a.pos.getX() - b.pos.getX();
        long y = a.pos.getY() - b.pos.getY();
        long z = a.pos.getZ() - b.pos.getZ();
        return x * x + y * y + z * z <= (long) radius * radius;
    }

    void run(MinecraftServer server, Economy economy, List<Device> network, List<Device> links) {
        Device.Network stats = new Device.Network();
        List<Device> batteries = new ArrayList<>();
        List<Device> users = new ArrayList<>();
        List<Device> generators = new ArrayList<>();
        List<Device> chargers = new ArrayList<>();
        List<Device> sellers = new ArrayList<>();
        long power = 0;
        long wanted = 0;
        for (Device device : network) {
            device.network = stats;
            device.made = 0;
            device.spent = 0;
            device.need = 0;
            if (!device.machine.isThin()) {
                stats.machines.add(device);
            }
            if (device.machine == Machine.LIGHTNING) {
                Plants.attract(device, random);
            }
            if (device.machine.isBattery()) {
                batteries.add(device);
                stats.stored += device.energy;
                stats.capacity += device.machine.capacity;
            } else if (!device.enabled) {
                continue;
            } else if (Plants.isAdjustable(device)) {
                generators.add(device);
            } else if (device.machine == Machine.TELEPORTER || device.machine == Machine.LINK || device.machine == Machine.ELEVATOR) {
                chargers.add(device);
                wanted += Math.min(CHARGER_INPUT, device.machine.capacity - device.energy);
            } else if (device.machine == Machine.SELLER) {
                sellers.add(device);
                wanted += SELLER_INPUT;
            } else if ((device.need = use(device.level, device)) > 0) {
                users.add(device);
                wanted += device.need;
            } else {
                long produced = harvest(device.level, device);
                device.active = produced > 0 || device.machine == Machine.HUB || device.machine == Machine.RELAY || device.machine == Machine.SCREEN;
                device.made = produced;
                power += produced;
            }
        }
        wanted += stats.capacity - stats.stored;

        // Fuel is only burned if something takes the energy
        generators.sort(java.util.Comparator.comparing((Device d) -> Plants.order(d.machine)));
        for (Device device : generators) {
            long burned = Plants.burn(device, Math.max(0, wanted - power));
            device.active = burned > 0;
            device.made = burned;
            power += burned;
        }
        stats.devices = network.size();

        long available = power + stats.stored;
        users.sort(java.util.Comparator.comparing((Device d) -> d.machine));
        for (Device device : users) {
            if (device.machine == Machine.CHARGER) { // another station may have filled the same battery already
                device.need = use(device.level, device);
            }
            if (device.machine.isWorker() && available < device.need && available >= Machine.DRILL_USE) {
                device.need = (int) available / Machine.DRILL_USE * Machine.DRILL_USE;
            }
            if (available >= device.need) {
                available -= device.need;
                stats.used += device.need;
                device.active = true;
            } else {
                device.active = receive(links, device, device.need, true) > 0;
            }
            device.spent = device.active ? device.need : 0;
            if (device.active) {
                work(device.level, device);
            }
        }
        for (Device device : chargers) {
            long room = Math.min(CHARGER_INPUT, device.machine.capacity - device.energy);
            long taken = Math.min(available, room);
            device.energy += taken;
            if (device.machine != Machine.LINK) {
                device.energy += receive(links, device, room - taken, false);
                device.active = device.energy > 0;
            }
            device.spent = taken;
            available -= taken;
            stats.used += taken;
        }
        for (Device device : sellers) {
            long offered = device.choice.equals("all") ? available : available - stats.capacity;
            long taken = Math.max(0, Math.min(SELLER_INPUT, offered));
            device.energy += taken;
            device.active = taken > 0;
            available -= taken;
            device.spent = taken;
            stats.used += taken;
            sell(server, economy, device);
        }
        // What nobody could use, because it was not enough for a machine, goes back
        for (int i = generators.size() - 1; i >= 0 && available > stats.capacity; i--) {
            long back = Math.min(available - stats.capacity, generators.get(i).made);
            Plants.giveBack(generators.get(i), back);
            available -= back;
            power -= back;
        }
        for (Device device : network) {
            if (device.machine == Machine.REACTOR) {
                Plants.heat(device);
            }
        }
        stats.produced = power;
        long before = stats.stored;
        stats.stored = Math.min(available, stats.capacity);
        stats.gain = stats.stored - before;
        store(batteries, stats.stored, stats.capacity);
        for (Device device : network) {
            Device.Group group = stats.groups.computeIfAbsent(device.machine, machine -> new Device.Group());
            group.count++;
            group.made += device.made;
            group.used += device.spent;
            group.stored += device.energy;
            group.capacity += device.machine.capacity;
        }

        dirty = true;
    }

    /** Why a machine does not do more, starting with r if that is bad and w or g if not. Empty if there is nothing to say. */
    public static String state(Device device) {
        return !device.enabled ? "rSwitched off" : device.level == null ? "" : device.machine.isPlant() ? Plants.state(device)
            : device.need > 0 && !device.active ? "rNot enough electricity" : "";
    }

    /** For things without a window: how many are connected. */
    void count(ServerPlayer player, Level level, BlockPos pos) {
        Device device = at(level, pos);
        Device.Group group = device == null || device.network == null ? null : device.network.groups.get(device.machine);
        if (group != null) {
            Compat.hint(player, Compat.text(group.count + " x " + device.machine.title + " connected"
                + (group.used > 0 ? ", together " + PowerItems.format(group.used) + " per second" : ""), net.minecraft.ChatFormatting.YELLOW));
        }
    }

    private static List<Device> links(List<Device> all) {
        List<Device> links = new ArrayList<>();
        for (Device device : all) {
            if (device.machine == Machine.LINK && device.enabled) {
                links.add(device);
            }
        }
        return links;
    }

    /** Takes energy out of the wireless links that are set to a machine. */
    static long receive(List<Device> links, Device device, long wanted, boolean allOrNothing) {
        for (Device link : links) {
            long taken = Math.min(wanted, link.energy);
            if (taken > 0 && (taken == wanted || !allOrNothing) && link.level == device.level && isNear(link, device, Machine.HUB_RADIUS) && link.isLinkedTo(device)) {
                link.energy -= taken;
                link.active = true;
                return taken;
            }
        }
        return 0;
    }

    /** The machines around a hub or link that can be switched off or, for a link, powered. */
    public List<Device> around(Level level, Device center) {
        List<Device> found = new ArrayList<>();
        for (Device device : devices(level)) {
            if (device != center && isNear(center, device, Machine.HUB_RADIUS)
                    && (center.machine == Machine.LINK ? device.machine.isLinkable() : device.machine.hasSwitch())) {
                found.add(device);
            }
        }
        found.sort(java.util.Comparator.comparing((Device d) -> d.machine).thenComparing(d -> d.pos));
        return found;
    }

    public void link(Device link, Device target) {
        choose(link, link.isLinkedTo(target) ? "" : Device.key(target.pos));
    }

    public void toggle(Device device) {
        device.enabled = !device.enabled;
        layoutChanged = true;
        dirty = true;
    }

    public void rename(Device device, String name) {
        String clean = name == null ? "" : name.replaceAll("\\p{Cntrl}|\u00a7", "").trim();
        int length = Math.min(30, clean.length());
        length -= length > 0 && Character.isHighSurrogate(clean.charAt(length - 1)) ? 1 : 0; // half of an emoji
        device.name = clean.equals(device.machine.title) ? "" : clean.substring(0, length);
        dirty = true;
    }

    /** Fills all batteries to the same level. */
    /**
     * Takes energy out of a battery and all others that are connected to it, or puts it in if the number is negative. A small
     * battery beside a large one holds only a small part of what there is.
     *
     * @return how much it was, also negative if it went in
     */
    public long draw(Device battery, long wanted) {
        List<Device> batteries = new ArrayList<>();
        batteries.add(battery);
        if (battery.network != null) {
            for (Device other : battery.network.machines) {
                // One that somebody took away within the last second carries its energy as an item already
                if (other != battery && other.machine.isBattery() && other.level != null && at(other.level, other.pos) == other) {
                    batteries.add(other);
                }
            }
        }
        dirty = true;
        return draw(batteries, wanted);
    }

    static long draw(List<Device> batteries, long wanted) {
        long left = wanted;
        for (Device battery : batteries) {
            long moved = Math.max(battery.energy - battery.machine.capacity, Math.min(battery.energy, left));
            battery.energy -= moved;
            left -= moved;
        }
        return wanted - left;
    }

    static void store(List<Device> batteries, long energy, long capacity) {
        for (Device device : batteries) {
            // Dividing what is left by the room that is left keeps the sum exact
            device.energy = capacity == 0 ? 0 : Math.round((double) energy * device.machine.capacity / capacity);
            energy -= device.energy;
            capacity -= device.machine.capacity;
            device.active = device.energy > 0;
        }
    }

    private static int use(ServerLevel level, Device device) {
        switch (device.machine) {
            case LAMP:
                return Machine.LAMP_USE;
            case STREET_LIGHT:
                return Compat.isDay(level) ? 0 : Machine.STREET_USE;
            case DOUBLE_STREET_LIGHT:
                return Compat.isDay(level) ? 0 : 2 * Machine.STREET_USE;
            case PARK_LIGHT:
                return Compat.isDay(level) ? 0 : Machine.PARK_USE;
            case FURNACE:
                exchange(level, device, device.in.isEmpty());
                return device.in.isEmpty() || Device.total(device.out) >= MAX_ITEMS ? 0 : Machine.SMELT_ENERGY / Machine.SMELT_SECONDS;
            case MINER:
                exchange(level, device, false);
                return device.choice.isEmpty() || Device.total(device.out) >= MAX_ITEMS ? 0 : Machine.MINER_USE;
            case FENCE:
                return Machine.FENCE_USE;
            case FARM:
                exchange(level, device, false);
                return Device.total(device.out) >= MAX_ITEMS || !Field.hasField(level, device) ? 0 : Machine.FARM_USE;
            case MAGNET:
                return Field.containers(level, device.pos).isEmpty() ? 0 : Machine.MAGNET_USE;
            case STORAGE:
                return Storage.isEmpty(level, device) ? 0 : Machine.STORAGE_USE;
            case DRILL:
                return Drill.of(level, device).wanted() * Machine.DRILL_USE;
            case BUILDER:
                return Builder.of(level, device).wanted() * Machine.BUILD_USE;
            case SHIELD:
                return Machine.SHIELD_USE;
            case RADAR:
                return Machine.RADAR_USE;
            case CHARGER:
                return (int) Math.min(Machine.CHARGER_SPEED, Field.missing(level, device));
            case REPAIR:
                return Field.worn(level, device).isEmpty() ? 0 : Machine.REPAIR_USE;
            case TURRET:
                return Field.target(level, device) == null ? 1 : Machine.TURRET_USE;
            default:
                return 0;
        }
    }

    /** A machine that is full or has nothing to do does not work, so its chests have to be looked at before. */
    private static void exchange(ServerLevel level, Device device, boolean waiting) {
        if (waiting || Device.total(device.out) >= MAX_ITEMS) {
            chests(level, device);
        }
    }

    private static long harvest(ServerLevel level, Device device) {
        BlockPos pos = device.pos;
        switch (device.machine) {
            case SOLAR:
                return !Compat.isDay(level) || !level.canSeeSky(pos.above()) ? 0
                    : level.isRaining() ? Machine.SOLAR_POWER / 2 : Machine.SOLAR_POWER;
            case WIND:
                int free = 0;
                for (Direction side : Direction.Plane.HORIZONTAL) {
                    free += level.getBlockState(pos.relative(side)).isAir() ? 1 : 0;
                }
                if (free < 2 || !level.canSeeSky(pos.above())) {
                    return 0;
                }
                int wind = 2 + Math.max(0, pos.getY() - 64) / 8;
                return Math.min(Machine.WIND_MAX, level.isThundering() ? wind * 3 / 2 : wind);
            case GEOTHERMAL:
                return Plants.lava(level, pos) * Machine.LAVA_POWER;
            case WATER:
                int power = 0;
                for (Direction side : Direction.values()) {
                    FluidState fluid = level.getFluidState(pos.relative(side));
                    if (fluid.getType() instanceof WaterFluid && !fluid.isSource()) {
                        power += Machine.WATER_POWER;
                    }
                }
                return Math.min(Machine.WATER_MAX, power);
            default:
                return 0;
        }
    }

    private void sell(MinecraftServer server, Economy economy, Device device) {
        if (++device.progress < 10 || device.energy == 0) {
            return;
        }
        device.progress = 0;
        Economy.Quote quote = economy.quote(Compat.now(server));
        quote.add(ENERGY, (int) Math.min(device.energy, 100_000), 1);
        quote.accept(device.owner, "Sold electricity", "redstone");
        device.energy = Math.max(0, device.energy - 100_000);
    }

    private void work(ServerLevel level, Device device) {
        device.progress++;
        if (device.machine == Machine.FURNACE && device.progress >= Machine.SMELT_SECONDS) {
            device.progress = 0;
            String item = device.in.keySet().iterator().next();
            Device.add(device.in, item, -1);
            Device.add(device.out, Smelting.result(item), 1);
            device.experience += Smelting.experience(item);
        } else if (device.machine == Machine.MINER && device.progress >= Machine.MINER_SECONDS) {
            device.progress = 0;
            int found = found(device.choice, random.nextDouble());
            if (found > 0) {
                Device.add(device.out, device.choice, found);
            }
        }
        switch (device.machine) {
            case FENCE:
                Field.sting(level, device);
                break;
            case FARM:
                Field.farm(level, device, random);
                chests(level, device);
                break;
            case MAGNET:
                Field.collect(level, device);
                break;
            case STORAGE:
                Storage.work(level, device);
                break;
            case DRILL:
                device.job.budget = device.need / Machine.DRILL_USE;
                break;
            case BUILDER:
                device.job.budget = device.need / Machine.BUILD_USE;
                break;
            case REPAIR:
                Field.repair(level, device);
                break;
            case CHARGER:
                Field.charge(level, device);
                break;
            case RADAR:
                guard.scan(device);
                break;
            case TURRET:
                Field.shoot(level, device);
                break;
            case FURNACE:
            case MINER:
                chests(level, device);
                break;
            default:
        }
    }

    /** How many items an attempt finds. Rare ores are found rarely, common ones several at a time. */
    static int found(String ore, double luck) {
        double average = Machine.MINER_VALUE / (double) PriceTable.get("minecraft:" + ore).buyCents;
        return (int) average + (luck < average - (int) average ? 1 : 0);
    }

    /** Finished items go into containers next to the machine. A furnace takes its input from the one on top. */
    private static void chests(Level level, Device device) {
        for (Direction side : Direction.values()) {
            Container container = device.out.isEmpty() && side != Direction.UP ? null
                : HopperBlockEntity.getContainerAt(level, device.pos.relative(side));
            if (container == null || container.getContainerSize() < 5) {
                continue;
            }
            if (side == Direction.UP && device.machine == Machine.FURNACE) {
                pull(container, device);
                continue;
            }
            for (String name : new ArrayList<>(device.out.keySet())) {
                int left = push(container, new ItemStack(Goods.item(name)), device.out.get(name));
                Device.add(device.out, name, left - device.out.get(name));
            }
        }
    }

    private static void pull(Container container, Device device) {
        for (int i = 0; i < container.getContainerSize() && Device.total(device.in) < 64; i++) {
            ItemStack stack = container.getItem(i);
            if (canSmelt(stack)) {
                Device.add(device.in, name(stack), 1);
                stack.shrink(1);
                container.setItem(i, stack.isEmpty() ? ItemStack.EMPTY : stack);
                container.setChanged();
                return;
            }
        }
    }

    private static int push(Container container, ItemStack item, int count) {
        for (int i = 0; i < container.getContainerSize() && count > 0; i++) {
            ItemStack stack = container.getItem(i);
            boolean same = stack.getItem() == item.getItem() && Goods.isPlain(stack);
            int room = stack.isEmpty() ? item.getMaxStackSize() : same ? stack.getMaxStackSize() - stack.getCount() : 0;
            int moved = Math.min(room, count);
            if (moved > 0 && container.canPlaceItem(i, item)) { // a bookshelf would swallow anything but books
                container.setItem(i, new ItemStack(item.getItem(), (same ? stack.getCount() : 0) + moved));
                container.setChanged();
                count -= moved;
            }
        }
        return count;
    }

    // --- items in machines

    static String name(ItemStack stack) {
        return Compat.id(stack.getItem()).replace("minecraft:", "");
    }

    private static boolean canSmelt(ItemStack stack) {
        String result = stack.isEmpty() || !Goods.isPlain(stack) ? null : Smelting.result(name(stack));
        return result != null && Goods.item(result) != null;
    }

    /** Moves as much of a stack as fits into a machine. Returns false if it does not belong there. */
    public boolean insert(Device device, ItemStack stack) {
        int count = 0;
        if (device.machine == Machine.CHARGER) {
            return Field.store(device, stack);
        }
        int each = Plants.fuel(device.machine, stack);
        if (each > 0 && device.machine.keepsFuel()) {
            count = Math.min(stack.getCount(), Plants.room(device, name(stack)));
            if (count > 0) {
                Device.add(device.in, name(stack), count);
            }
        } else if (each > 0) {
            count = (int) Math.min(stack.getCount(), Math.max(0, device.machine.maxFuel() - device.fuel) / each);
            device.fuel += (long) count * each;
        } else if (device.machine == Machine.FURNACE && canSmelt(stack)
                || device.machine == Machine.FARM && !stack.isEmpty() && Goods.isPlain(stack) && Field.isSeed(name(stack))) {
            count = Math.min(stack.getCount(), MAX_ITEMS - Device.total(device.in));
            if (count > 0) {
                Device.add(device.in, name(stack), count);
            }
        }
        stack.shrink(count);
        dirty = true;
        return count > 0;
    }

    /** Takes one stack of a finished item out of a machine. */
    public ItemStack take(Device device, String name) {
        return take(device.out, name);
    }

    /** Takes one stack of fuel out of a machine again. */
    public ItemStack takeFuel(Device device, String name) {
        return device.machine.keepsFuel() ? take(device.in, name) : ItemStack.EMPTY;
    }

    private ItemStack take(Map<String, Integer> items, String name) {
        Item item = Goods.item(name);
        int count = Math.min(items.getOrDefault(name, 0), item == null ? 0 : new ItemStack(item).getMaxStackSize());
        if (count == 0) {
            return ItemStack.EMPTY;
        }
        Device.add(items, name, -count);
        dirty = true;
        return new ItemStack(item, count);
    }

    /** Gives a player the experience that waits in a furnace. Returns false if there is none. */
    public boolean collectExperience(Device device, ServerPlayer player) {
        if (device.experience == 0) {
            return false;
        }
        Compat.dropExperience((ServerLevel) Compat.level(player), player.position(), points(device));
        return true;
    }

    /** Empties the experience of a furnace. As in the furnace of the game, a part of a point is a chance for a whole one. */
    private int points(Device device) {
        int points = (int) (device.experience / 1000) + (random.nextInt(1000) < device.experience % 1000 ? 1 : 0);
        device.experience = 0;
        dirty = true;
        return points;
    }

    public void choose(Device device, String choice) {
        device.choice = choice;
        device.progress = 0;
        layoutChanged |= device.machine == Machine.LINK;
        dirty = true;
    }

    /** What a miner can look for in this version of the game. */
    public static List<String> ores() {
        List<String> ores = new ArrayList<>();
        for (String[] names : ORES) {
            for (String name : names) {
                if (Goods.item(name) != null) {
                    ores.add(name);
                    break;
                }
            }
        }
        return ores;
    }

    /** Average number of finds in an hour. */
    public static double perHour(String ore) {
        return 3600.0 / Machine.MINER_SECONDS * Machine.MINER_VALUE / PriceTable.get("minecraft:" + ore).buyCents;
    }

    // --- storage

    private void load() throws IOException {
        try {
            for (String line : SaveFile.lines(file)) {
                String[] f = line.split("\t", -1);
                Machine machine = f.length < 3 ? null : Machine.byId(f[2]);
                if (f[0].equals("blueprint") && machine != null) {
                    addBlueprint(UUID.fromString(f[1]), machine);
                } else if (f[0].equals("device") && machine != null) {
                    BlockPos pos = new BlockPos(Integer.parseInt(f[3]), Integer.parseInt(f[4]), Integer.parseInt(f[5]));
                    Device device = new Device(machine, pos, UUID.fromString(f[6]));
                    device.energy = Long.parseLong(f[7]);
                    device.fuel = Long.parseLong(f[8]);
                    device.choice = f[9];
                    read(f[10], device.in);
                    read(f[11], device.out);
                    device.enabled = !f[12].equals("off");
                    device.name = f[13];
                    device.experience = f.length > 14 ? Long.parseLong(f[14]) : 0; // since 1.12.1
                    devices.computeIfAbsent(f[1], d -> new HashMap<>()).put(pos, device);
                }
            }
        } catch (RuntimeException e) {
            throw new IOException("Cannot read " + file, e);
        }
        dirty = false;
    }

    private static void read(String text, Map<String, Integer> items) {
        for (String part : text.split(" ")) {
            if (!part.isEmpty()) {
                items.put(part.split("=")[0], Integer.parseInt(part.split("=")[1]));
            }
        }
    }

    private static String write(Map<String, Integer> items) {
        StringBuilder text = new StringBuilder();
        items.forEach((item, count) -> text.append(text.length() == 0 ? "" : " ").append(item).append('=').append(count));
        return text.toString();
    }

    /** Called together with the world save. */
    public void save() throws IOException {
        if (!dirty) {
            return;
        }
        List<String> lines = new ArrayList<>();
        lines.add("# Better Minecraft Mod electricity");
        blueprints.forEach((player, set) -> set.forEach(m -> lines.add("blueprint\t" + player + "\t" + m.id)));
        devices.forEach((dimension, map) -> map.values().forEach(d -> lines.add(String.join("\t", "device", dimension, d.machine.id,
            "" + d.pos.getX(), "" + d.pos.getY(), "" + d.pos.getZ(), "" + d.owner, "" + d.energy, "" + d.fuel, d.choice, write(d.in), write(d.out), d.enabled ? "on" : "off", d.name, "" + d.experience))));
        SaveFile.write(file, lines);
        dirty = false;
    }
}
