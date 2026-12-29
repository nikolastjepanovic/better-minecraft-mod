package betterminecraft.strategies;

import betterminecraft.economy.Economy;
import betterminecraft.jobs.Career;
import betterminecraft.power.Drill;
import betterminecraft.power.Machine;
import betterminecraft.power.PowerGrid;
import betterminecraft.power.SimPower;
import betterminecraft.simulation.Activity;
import betterminecraft.simulation.SimWorld;
import betterminecraft.simulation.Simulator;
import betterminecraft.strategies.IndustryStrategy.Rules;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.ToDoubleFunction;

/** What every machine brings, and 1,000 days of somebody who lives from machines. */
public final class IndustryTable {
    private static final int WORLDS = 16;
    /** For what differs very little between the worlds. */
    private static final int FEW = 4;
    private static final int MANY = Integer.MAX_VALUE;

    private IndustryTable() {
    }

    /** Machines that only make sense together. */
    private record Unit(String name, double energy, double other, double extra, Map<Machine, Integer> parts) {
        /** Dollars an hour, by the rules. */
        double income(Rules rules) {
            double rods = parts.getOrDefault(Machine.REACTOR, 0) * 3600.0 * IndustryNumbers.REACTOR / Machine.ROD_ENERGY * rules.rod();
            return IndustryNumbers.sold(energy * 3600) * rules.energy() + other - rods;
        }

        double blueprints() {
            return parts.keySet().stream().mapToDouble(IndustryNumbers::blueprint).sum();
        }

        double material() {
            return parts.entrySet().stream().mapToDouble(e -> IndustryNumbers.again(e.getKey()) * e.getValue()).sum() + extra;
        }

        /** The nth of its kind, with the share of the exporter that it needs. */
        double cost(int n, Rules rules) {
            double fee = parts.entrySet().stream().mapToDouble(e -> IndustryNumbers.blueprint(e.getKey()) * e.getValue() * rules.fee(n)).sum();
            double seller = IndustryNumbers.again(Machine.SELLER);
            return material() + fee + (n == 1 ? blueprints() + IndustryNumbers.blueprint(Machine.SELLER) + seller : seller * Math.max(0, energy) / 1000);
        }
    }

    private static Unit unit(String name, double energy, double other, double extra, Object... parts) {
        Map<Machine, Integer> map = new TreeMap<>();
        for (int i = 0; i < parts.length; i += 2) {
            map.put((Machine) parts[i], (Integer) parts[i + 1]);
        }
        return new Unit(name, energy, other, extra, map);
    }

    private static List<Unit> units() {
        List<Unit> units = new ArrayList<>();
        double coalEach = 3600 * IndustryNumbers.GENERATOR / IndustryNumbers.fuel(Machine.GENERATOR, "coal");
        units.add(unit("Fuel Generator, own coal counted as free", IndustryNumbers.GENERATOR, 0, 0, Machine.GENERATOR, 1));
        units.add(unit("Fuel Generator, less what the coal would bring", IndustryNumbers.GENERATOR, -IndustryNumbers.sold(Map.of("coal", coalEach)), 0, Machine.GENERATOR, 1));
        units.add(unit("Solar Panel", IndustryNumbers.SOLAR, 0, 0, Machine.SOLAR, 1));
        units.add(unit("Wind Turbine, Y 112", 8, 0, 0, Machine.WIND, 1));
        units.add(unit("Wind Turbine, Y 144", IndustryNumbers.WIND, 0, 0, Machine.WIND, 1));
        units.add(unit("Water Turbine, 4 sides", IndustryNumbers.WATER, 0, 0, Machine.WATER, 1));
        units.add(unit("Geothermal Plant, 9 bought lava buckets", IndustryNumbers.GEOTHERMAL, 0, 9 * IndustryNumbers.price("lava_bucket"), Machine.GEOTHERMAL, 1));
        units.add(unit("Lightning Collector, 2 exporters", SimPower.LIGHTNING, 0, 2 * IndustryNumbers.again(Machine.SELLER), Machine.LIGHTNING, 1));
        units.add(unit("Nuclear Reactor", IndustryNumbers.REACTOR, 0, 0, Machine.REACTOR, 1));
        double carrots = IndustryNumbers.harvest("carrot").get("carrot") * IndustryNumbers.fuel(Machine.BIOREACTOR, "carrot") / 3600;
        units.add(unit("Auto Farm (carrots) with a Bioreactor", Math.min(IndustryNumbers.BIOREACTOR, carrots) - IndustryNumbers.FARM_USE, 0, 0, Machine.FARM, 1, Machine.BIOREACTOR, 1));
        double coal = PowerGrid.perHour("coal") * IndustryNumbers.fuel(Machine.GENERATOR, "coal") / 3600;
        units.add(unit("Auto Miner (coal) with 4 generators", Math.min(4 * IndustryNumbers.GENERATOR, coal) - IndustryNumbers.MINER_USE, 0, 0, Machine.MINER, 1, Machine.GENERATOR, 4));
        return units;
    }

    private static String line(Object... cells) {
        StringBuilder line = new StringBuilder("|");
        for (Object cell : cells) {
            line.append(' ').append(cell instanceof Double d ? Simulator.format(d) : cell).append(" |");
        }
        return line.toString();
    }

    private static String hours(double cost, double income) {
        return income <= 0 ? "never" : String.format(Locale.ROOT, "%.1f h", cost / income);
    }

    private static void plants() {
        System.out.println("\n### Power plants that sell everything\n");
        System.out.println("| Plant | Blueprint | Each: material bought | Own material, at what it would bring | $ per hour | First, with exporter | Tenth | Tenth, own material |\n| --- | --- | --- | --- | --- | --- | --- | --- |");
        for (Unit unit : units()) {
            double income = unit.income(Rules.NOW);
            double own = unit.cost(10, Rules.NOW) * Economy.SOLD_SHARE;
            System.out.println(line(unit.name, unit.blueprints(), unit.material(), unit.material() * Economy.SOLD_SHARE, income,
                hours(unit.cost(1, Rules.NOW), income), hours(unit.cost(10, Rules.NOW), income), hours(own, income)));
        }
    }

    /** Machines that use electricity which could be sold instead. */
    private static void users() {
        System.out.println("\n### Machines that use electricity, compared with selling it\n");
        System.out.println("| Machine | Blueprint | Each: material | Brings an hour | Its electricity would bring | More than selling | First | Tenth |\n| --- | --- | --- | --- | --- | --- | --- | --- |");
        double electricity = IndustryNumbers.sold(IndustryNumbers.MINER_USE * 3600);
        // PowerGrid.ores() needs the items of the game
        for (String ore : new String[] {"coal", "raw_copper", "raw_iron", "raw_gold", "redstone", "lapis_lazuli", "quartz", "emerald", "diamond", "ancient_debris"}) {
            user("Auto Miner, " + ore, Machine.MINER, IndustryNumbers.sold(Map.of(ore, PowerGrid.perHour(ore))), electricity);
        }
        user("Auto Miner, diamonds kept until they are in demand", Machine.MINER, 1.5 * IndustryNumbers.sold(Map.of("diamond", PowerGrid.perHour("diamond"))), electricity);
        user("Auto Miner, coal burned in generators", Machine.MINER,
            IndustryNumbers.sold(PowerGrid.perHour("coal") * IndustryNumbers.fuel(Machine.GENERATOR, "coal")), electricity);
        electricity = IndustryNumbers.sold(IndustryNumbers.FARM_USE * 3600);
        for (String crop : new String[] {"wheat", "carrot", "potato", "beetroot"}) {
            Map<String, Double> harvest = IndustryNumbers.harvest(crop);
            user("Auto Farm, " + crop, Machine.FARM, IndustryNumbers.sold(harvest), electricity);
            double fuel = harvest.entrySet().stream().mapToDouble(e -> e.getValue() * IndustryNumbers.fuel(Machine.BIOREACTOR, e.getKey())).sum();
            user("Auto Farm, " + crop + " burned in a Bioreactor", Machine.FARM, IndustryNumbers.sold(fuel), electricity);
        }
    }

    private static void user(String name, Machine machine, double brings, double electricity) {
        double more = brings - electricity;
        System.out.println(line(name, IndustryNumbers.blueprint(machine), IndustryNumbers.again(machine), brings, electricity, more,
            hours(IndustryNumbers.blueprint(machine) + IndustryNumbers.again(machine), more), hours(IndustryNumbers.again(machine), more)));
    }

    private static void drills() {
        System.out.println("\n### Laser Drill: one shaft from Y 64, electricity counted at what it would bring\n");
        System.out.println("| Shaft | Blocks | Chests | Minutes at " + Arrays.toString(Drill.SPEEDS) + " a second | Electricity | Ores only, less electricity | With stone, less electricity | Minutes of play: moving and selling the stone"
            + " | $ per minute of play | First pays after shafts |\n| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |");
        double cost = IndustryNumbers.blueprint(Machine.DRILL) + IndustryNumbers.again(Machine.DRILL);
        for (int size : Drill.SIZES) {
            double blocks = size * size * IndustryNumbers.COLUMN;
            double power = IndustryNumbers.sold(blocks * Machine.DRILL_USE);
            double chests = Math.ceil(blocks / (54 * 64));
            double all = blocks * IndustryNumbers.sold(IndustryNumbers.veins(true)) - power;
            double minutes = IndustryStrategy.DRILL_MOVE + IndustryStrategy.DOUBLE_CHEST * chests + blocks / SimWorld.SOLD_PER_MINUTE;
            StringBuilder times = new StringBuilder();
            for (int speed : Drill.SPEEDS) {
                times.append(times.isEmpty() ? "" : " / ").append(String.format(Locale.ROOT, "%.1f", blocks / speed / 60));
            }
            System.out.println(line(size + "x" + size, String.format(Locale.ROOT, "%,.0f", blocks), String.format(Locale.ROOT, "%.0f", chests), times, power,
                blocks * IndustryNumbers.sold(IndustryNumbers.veins(false)) - power, all, String.format(Locale.ROOT, "%.1f", minutes), all / minutes, String.format(Locale.ROOT, "%.0f", cost / all)));
        }
        System.out.println("\nA drill that never stops, an hour (moving left out):");
        for (int speed : Drill.SPEEDS) {
            double each = speed * 3600.0;
            System.out.printf(Locale.ROOT, "- %d blocks a second, %d E per second: ores %s, with stone %s, the electricity alone %s; %.0f minutes of selling, %.0f double chests%n", speed,
                speed * Machine.DRILL_USE, Simulator.format(each * IndustryNumbers.sold(IndustryNumbers.veins(false))), Simulator.format(each * IndustryNumbers.sold(IndustryNumbers.veins(true))),
                Simulator.format(IndustryNumbers.sold(each * Machine.DRILL_USE)), each / SimWorld.SOLD_PER_MINUTE, each / (54 * 64));
        }
    }

    // --- 1,000 days

    private static double middle(List<IndustryStrategy> played, ToDoubleFunction<IndustryStrategy> what) {
        double[] sorted = played.stream().mapToDouble(what).sorted().toArray();
        return sorted[sorted.length / 2];
    }

    private static String at(List<IndustryStrategy> played, Machine machine, boolean tenth) {
        double hours = middle(played, s -> (tenth ? s.tenth : s.first).getOrDefault(machine, Double.POSITIVE_INFINITY));
        return Double.isInfinite(hours) ? "-" : String.format(Locale.ROOT, "%.1f", hours);
    }

    private static final List<String> GROWTH = new ArrayList<>();

    private static void run(String name, Rules rules, boolean loans, boolean waits, Activity activity, Object... plan) {
        run(name, WORLDS, rules, loans, waits, activity, plan);
    }

    private static void run(String name, int worlds, Rules rules, boolean loans, boolean waits, Activity activity, Object... plan) {
        List<IndustryStrategy> played = new ArrayList<>();
        Simulator.print(Simulator.run(name, worlds, () -> {
            IndustryStrategy strategy = new IndustryStrategy(rules, loans, waits, activity, plan);
            synchronized (played) {
                played.add(strategy);
            }
            return strategy;
        }));
        List<Object> cells = new ArrayList<>(List.of(name));
        double first = middle(played, s -> s.first.entrySet().stream().filter(e -> e.getKey().isPlant()).mapToDouble(Map.Entry::getValue).min().orElse(Double.POSITIVE_INFINITY));
        cells.add(Double.isInfinite(first) ? "-" : String.format(Locale.ROOT, "%.1f", first));
        cells.add(at(played, Machine.REACTOR, false));
        cells.add(at(played, Machine.REACTOR, true));
        double overtakes = middle(played, s -> Double.isNaN(s.overtakes) ? Double.POSITIVE_INFINITY : s.overtakes);
        cells.add(Double.isInfinite(overtakes) ? "never" : String.format(Locale.ROOT, "%.1f", overtakes));
        double hours = IndustryStrategy.PERIOD * SimWorld.DAY / 60;
        for (int day : new int[] {20, 50, 100, 300, 990}) {
            int i = day / IndustryStrategy.PERIOD;
            cells.add(middle(played, s -> (s.brought[i] - s.brought[i - 1]) / 100.0 / hours));
        }
        cells.add(String.format(Locale.ROOT, "%.0f%%", 100.0 * played.stream().filter(s -> s.ruined).count() / played.size()));
        GROWTH.add(line(cells.toArray()));
    }

    private static void growth() {
        System.out.println("\n### What the machines bring an hour, middle world\n");
        System.out.println("| Strategy | First plant, hours | First reactor | Tenth reactor | Electricity alone over $22,000 an hour | Day 20 | Day 50 | Day 100 | Day 300 | Day 990 | Lost 9/10 of more than $20,000 |\n| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |");
        GROWTH.forEach(System.out::println);
        GROWTH.clear();
    }

    private static void pairs(String name, Activity activity, Object... plan) {
        for (boolean waits : new boolean[] {false, true}) {
            for (boolean loans : new boolean[] {false, true}) {
                run(name + (waits ? ", then waits" : ", plays on") + (loans ? ", loans" : ""), Rules.NOW, loans, waits, activity, plan);
            }
        }
    }

    private static final Object[] ENDLESS = {Machine.SELLER, 1, Machine.WATER, 30, Machine.REACTOR, MANY};
    private static final Object[] PARK = {Machine.SELLER, 1, Machine.WATER, 5, Machine.WIND, 5, Machine.SOLAR, 10, Machine.GEOTHERMAL, 2, Machine.MINER, 5,
        Machine.LIGHTNING, 1, Machine.REACTOR, 1, Machine.MINER, 10};

    /** A water turbine to start with, then always one of the first and some of the second. */
    private static Object[] inTurn(int times, int each, Machine one, Machine other) {
        List<Object> plan = new ArrayList<>(List.of(Machine.SELLER, 1, Machine.WATER, 2));
        for (int i = 1; i <= times; i++) {
            plan.addAll(List.of(one, i, other, i * each));
        }
        return plan.toArray();
    }

    private static void strategies() {
        System.out.println("\n### 1,000 days\n");
        Simulator.header();
        run("Only plays (mining)", Rules.NOW, false, false, Activity.MINE_DEEP);
        run("Only plays (crops)", Rules.NOW, false, false, Activity.CROPS);
        run("Only plays (missions)", Rules.NOW, false, false, null);
        run("3 generators, coal from caves, plays on", Rules.NOW, false, false, Activity.CAVES, Machine.SELLER, 1, Machine.GENERATOR, 3);
        run("3 generators, coal from caves, plays on, loans", Rules.NOW, true, false, Activity.CAVES, Machine.SELLER, 1, Machine.GENERATOR, 3);
        run("1 generator, coal from caves, then waits", Rules.NOW, false, true, Activity.CAVES, Machine.SELLER, 1, Machine.GENERATOR, 1);
        run("1 generator, coal from caves, then waits, loans", Rules.NOW, true, true, Activity.CAVES, Machine.SELLER, 1, Machine.GENERATOR, 1);
        pairs("100 solar panels", Activity.MINE_DEEP, Machine.SELLER, 1, Machine.SOLAR, 100);
        pairs("50 water turbines", Activity.MINE_DEEP, Machine.SELLER, 1, Machine.WATER, 50);
        pairs("Balanced park, 1 reactor, 10 miners", Activity.MINE_DEEP, PARK);
        pairs("10 water turbines, 10 reactors", Activity.MINE_DEEP, Machine.SELLER, 1, Machine.WATER, 10, Machine.REACTOR, 10);
        pairs("30 water turbines, reactors for ever", Activity.MINE_DEEP, ENDLESS);
        run("Saves for a reactor at once, for ever, plays on", Rules.NOW, false, false, Activity.CROPS, Machine.SELLER, 1, Machine.REACTOR, MANY);
        run("Missions, 30 water turbines, reactors for ever", Rules.NOW, false, false, null, ENDLESS);
        run("Missions, 30 water turbines, reactors for ever, loans", Rules.NOW, true, false, null, ENDLESS);
        pairs("20 water turbines, 1 reactor, 2 drills", Activity.CROPS, Machine.SELLER, 1, Machine.WATER, 20, Machine.REACTOR, 1, Machine.DRILL, 2);
        pairs("10 farms with bioreactors", Activity.MINE_DEEP, inTurn(10, 1, Machine.FARM, Machine.BIOREACTOR));
        pairs("5 coal miners, 20 generators", Activity.MINE_DEEP, inTurn(5, 4, Machine.MINER, Machine.GENERATOR));
        run("Plays (crops), burns them in 5 bioreactors", Rules.NOW, false, false, Activity.CROPS, Machine.SELLER, 1, Machine.BIOREACTOR, 5);
        growth();
    }

    /** The first loan, spent on a generator without coal and forgotten until some day. Then somebody mines and sells all the time. */
    private static void debts() {
        System.out.println("\n### A loan of $10,000 in 10 daily installments that is forgotten for a while\n");
        Simulator.header();
        for (int days : new int[] {5, 10, 15, 20, 1000}) {
            Simulator.print(Simulator.run("Mines from day " + days + " on", FEW, () -> world -> {
                if (world.day() == 0) {
                    world.careers(Career.MINER, Career.HUNTER);
                    world.economy.borrow(world.player, Economy.FIRST_LIMIT, 10, 1, world.now);
                    world.power.build(Machine.SELLER);
                    world.power.build(Machine.GENERATOR);
                }
                if (world.day() < days) {
                    world.rest(SimWorld.DAY);
                } else {
                    world.play(Activity.MINE_DEEP, SimWorld.DAY);
                    world.sellAll();
                }
            }));
        }
    }

    private static void proposals() {
        double rod = Rules.NOW.rod();
        Rules[] all = {Rules.NOW, new Rules(0.5, rod, 0, 0), new Rules(1.0 / 3, rod, 0, 0), new Rules(1, 50_000, 0, 0), new Rules(1, rod, 1, 0),
            new Rules(1, 50_000, 1, 0), new Rules(1, 50_000, 0.5, 0.1), new Rules(1, 50_000, 1, 0.05)};
        System.out.println("\n### Hours until a machine has paid for itself with other numbers: first / second / tenth / thirtieth\n");
        StringBuilder head = new StringBuilder("| Plant |");
        StringBuilder rule = new StringBuilder("| --- |");
        for (Rules rules : all) {
            head.append(' ').append(rules).append(" |");
            rule.append(" --- |");
        }
        System.out.println(head + "\n" + rule);
        List<Unit> units = units();
        units.add(unit("Auto Farm (carrots) with a Bioreactor, if the farm used 12 E", IndustryNumbers.BIOREACTOR - 12, 0, 0, Machine.FARM, 1, Machine.BIOREACTOR, 1));
        for (Unit unit : units) {
            List<Object> cells = new ArrayList<>(List.of(unit.name));
            for (Rules rules : all) {
                double income = unit.income(rules);
                StringBuilder times = new StringBuilder();
                for (int n : new int[] {1, 2, 10, 30}) {
                    times.append(times.isEmpty() ? "" : " / ").append(income <= 0 ? "never" : String.format(Locale.ROOT, "%.1f", unit.cost(n, rules) / income));
                }
                cells.add(times);
            }
            System.out.println(line(cells.toArray()));
        }
        System.out.println("\n### The strongest plan with other numbers\n");
        Simulator.header();
        for (Rules rules : new Rules[] {all[2], all[3], all[4], all[7]}) {
            run("Reactors for ever, plays on: " + rules, FEW, rules, false, false, Activity.MINE_DEEP, ENDLESS);
            run("Park, waits: " + rules, FEW, rules, false, true, Activity.MINE_DEEP, PARK);
        }
        growth();
    }

    public static void main(String[] args) {
        System.out.printf(Locale.ROOT, "1,000 E bring $%.2f. $ per hour of drilling is before moving.%n", IndustryNumbers.sold(1000));
        plants();
        users();
        drills();
        strategies();
        debts();
        proposals();
        System.err.println("Processor time: " + ProcessHandle.current().info().totalCpuDuration().orElseThrow().toSeconds() + " s");
    }
}
