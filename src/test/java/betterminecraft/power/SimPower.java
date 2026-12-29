package betterminecraft.power;

import betterminecraft.economy.Price;
import betterminecraft.economy.PriceTable;
import betterminecraft.simulation.SimWorld;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

/**
 * The machines of a simulated player in one network. Prices, strength and fuel are those of {@link Machine}; only the
 * balance of one step is calculated here, because {@link PowerGrid} needs a world with blocks.
 */
public final class SimPower {
    /** Assumptions: the share of the time with daylight, what rain leaves of it, and turbines on a hill at Y 112. */
    public static final double DAYLIGHT = 0.52;
    public static final double CLEAR = 0.92;
    public static final int WIND = 8;
    /** Average of a collector. Thunderstorms are 1.5% of the time. */
    public static final double LIGHTNING = 0.015 * Machine.COLLECTOR_POWER;
    /** What one block of a shaft from Y 64 to bedrock gives on average, without the stone. A tenth of it is caves. */
    private static final String[] VEINS = {"coal 0.006", "raw_iron 0.005", "raw_copper 0.014", "redstone 0.016", "raw_gold 0.0008",
        "lapis_lazuli 0.0059", "diamond 0.00045"};

    private final SimWorld world;
    public final Map<Machine, Integer> built = new EnumMap<>(Machine.class);
    private final Set<Machine> blueprints = EnumSet.noneOf(Machine.class);
    /** What all machines cost, in cents. */
    public long spent;
    /** What the miners look for. */
    public String ore = "diamond";
    /** What the farms grow. */
    public String crop = "carrot";
    /** Whether the drills keep the stone. */
    public boolean stone = true;
    /** Blocks a second for each drill, one of {@link Drill#SPEEDS}, and 0 to switch them off. */
    public int drillSpeed;
    /** Whether machines are used at all, and whether reactors get new rods. */
    public boolean on = true;
    public boolean buyRods = true;
    /** Energy in the batteries, and fuel in the reactors, generators and bioreactors. */
    public double stored;
    private double rods;
    private double coal;
    private double organic;
    /** Since the beginning, in E and cents. */
    public double exported;
    public long earned;
    public long spentOnRods;

    public SimPower(SimWorld world) {
        this.world = world;
    }

    public int count(Machine machine) {
        return built.getOrDefault(machine, 0);
    }

    /** Of the next one, in cents. The blueprint is only paid once. */
    public long price(Machine machine) {
        long cents = machine.needsBlueprint() && blueprints.contains(machine) ? 0 : machine.cents;
        for (Map.Entry<String, Integer> e : machine.materials.entrySet()) {
            Price price = PriceTable.get("minecraft:" + e.getKey());
            cents += price.buyCents * Math.max(0, e.getValue() - world.owned(e.getKey()));
        }
        return cents;
    }

    /** Buys what is missing and builds it. False if the money is not there. */
    public boolean build(Machine machine) {
        long cents = price(machine);
        if (!world.economy.pay(world.player, cents, "Machine", "redstone")) {
            return false;
        }
        machine.materials.forEach((item, count) -> world.take(item, count));
        blueprints.add(machine);
        built.merge(machine, 1, Integer::sum);
        spent += cents;
        return true;
    }

    private double fuel(Machine machine, double has, double wanted) {
        for (String item : world.goods()) {
            int each = machine.fuel(item);
            if (each > 0 && has < wanted) {
                int count = (int) Math.min(world.owned(item), Math.ceil((wanted - has) / each));
                world.take(item, count);
                has += (double) count * each;
            }
        }
        return has;
    }

    public void run(double seconds) {
        if (built.isEmpty() || !on) {
            return;
        }
        double made = seconds * (count(Machine.SOLAR) * Machine.SOLAR_POWER * DAYLIGHT * CLEAR + count(Machine.WIND) * WIND
            + count(Machine.WATER) * Machine.WATER_MAX + count(Machine.GEOTHERMAL) * 9 * Machine.LAVA_POWER + count(Machine.LIGHTNING) * LIGHTNING);
        double capacity = built.entrySet().stream().filter(e -> e.getKey().isBattery()).mapToDouble(e -> (double) e.getKey().capacity * e.getValue()).sum();
        int drill = count(Machine.DRILL) * drillSpeed;
        double use = seconds * (count(Machine.MINER) * Machine.MINER_USE + count(Machine.FARM) * Machine.FARM_USE + drill * Machine.DRILL_USE);
        double sold = seconds * count(Machine.SELLER) * PowerGrid.SELLER_INPUT;
        double wanted = Math.max(0, use + sold + capacity - stored - made);

        double burned = 0;
        if (count(Machine.BIOREACTOR) > 0) {
            double most = Math.min(wanted, seconds * count(Machine.BIOREACTOR) * Machine.BIOREACTOR_POWER);
            organic = fuel(Machine.BIOREACTOR, organic, most);
            burned = Math.min(most, organic);
            organic -= burned;
        }
        if (count(Machine.REACTOR) > 0) {
            double most = Math.min(wanted - burned, seconds * count(Machine.REACTOR) * Machine.REACTOR_POWER);
            while (buyRods && rods < most && world.economy.pay(world.player, Machine.ROD_CENTS, "Uranium Rod", "redstone")) {
                rods += Machine.ROD_ENERGY;
                spentOnRods += Machine.ROD_CENTS;
            }
            double now = Math.min(most, rods);
            rods -= now;
            burned += now;
        }
        if (count(Machine.GENERATOR) > 0) {
            double most = Math.min(wanted - burned, seconds * count(Machine.GENERATOR) * Machine.GENERATOR_POWER);
            coal = fuel(Machine.GENERATOR, coal, most);
            double now = Math.min(most, coal);
            coal -= now;
            burned += now;
        }

        double available = made + burned + stored;
        double share = use == 0 ? 1 : Math.min(1, available / use);
        available -= use * share;
        double miners = count(Machine.MINER) * share * seconds / Machine.MINER_SECONDS;
        if (miners > 0) {
            world.give(ore, miners * Machine.MINER_VALUE / PriceTable.get("minecraft:" + ore).buyCents);
        }
        if (count(Machine.FARM) > 0) { // one of seven stages every second, and 2.7 carrots or potatoes for each plant
            world.give(crop, count(Machine.FARM) * share * seconds / 7 * (crop.equals("wheat") || crop.equals("beetroot") ? 1 : 2.7));
        }
        double dug = drill * share * seconds;
        if (dug > 0) {
            for (String vein : VEINS) {
                world.give(vein.split(" ")[0], dug * Double.parseDouble(vein.split(" ")[1]));
            }
            if (stone) {
                world.give("cobblestone", dug * 0.52);
                world.give("cobbled_deepslate", dug * 0.45);
            }
        }
        double export = Math.min(sold, available);
        if (export >= 1) {
            var quote = world.economy.quote(world.now);
            for (long left = (long) export; left > 0; left -= 100_000_000) {
                quote.add(PowerGrid.ENERGY, (int) Math.min(left, 100_000_000), 1);
            }
            earned += quote.total();
            quote.accept(world.player, "Sold electricity", "redstone");
            exported += export;
        }
        stored = Math.min(capacity, available - export);
    }
}
