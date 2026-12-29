package betterminecraft.strategies;

import betterminecraft.economy.Economy;
import betterminecraft.economy.PriceTable;
import betterminecraft.jobs.Career;
import betterminecraft.power.Machine;
import betterminecraft.simulation.Activity;
import betterminecraft.simulation.SimWorld;
import betterminecraft.simulation.Strategy;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/** Builds machines in a fixed order as soon as the money is there, and plays or waits in between. */
final class IndustryStrategy implements Strategy {
    /** Raw things that become others in a furnace or on a crafting table: what comes out, what goes in, how many. */
    private static final String[][] CRAFTS = {{"iron_ingot", "raw_iron", "1"}, {"gold_ingot", "raw_gold", "1"}, {"iron_block", "iron_ingot", "9"},
        {"gold_block", "gold_ingot", "9"}, {"diamond_block", "diamond", "9"}, {"redstone_block", "redstone", "9"}, {"lapis_block", "lapis_lazuli", "9"}};
    /** Drills: the largest shaft at the highest speed. Placing, wiring and starting one, and each double chest. */
    static final int DRILL_SIZE = 31;
    static final int DRILL_SPEED = 40;
    static final double DRILL_MOVE = 6;
    static final double DOUBLE_CHEST = 0.1;
    /** Part of the income that somebody dares to promise to the bank. */
    private static final double PROMISED = 0.6;
    static final int PERIOD = 10;

    /**
     * Other numbers than those of the mod: a factor for the price of electricity, dollars for a rod, and the share of the
     * price of the blueprint that every machine after the first costs again, with a part that grows with each of them.
     */
    record Rules(double energy, double rod, double again, double more) {
        static final Rules NOW = new Rules(1, Machine.ROD_CENTS / 100.0, 0, 0);

        /** For the nth machine of a kind, as a share of its blueprint. */
        double fee(int n) {
            return n == 1 ? 0 : again + more * (n - 1);
        }

        @Override
        public String toString() {
            return String.format(java.util.Locale.ROOT, "electricity x%.2f, rod $%,.0f%s", energy, rod, again + more == 0 ? ""
                : String.format(java.util.Locale.ROOT, ", again %.0f%% + %.0f%% each", 100 * again, 100 * more));
        }
    }

    /** Assumptions: minutes to craft, place, supply and connect one machine. */
    static double minutes(Machine machine) {
        return switch (machine) {
            case SELLER -> 0.5;
            case GENERATOR, SOLAR -> 1;
            case WATER, WIND, BIOREACTOR, MINER, LIGHTNING -> 2;
            case GEOTHERMAL -> 5;
            case FARM -> 8;
            case REACTOR, DRILL -> 10;
            default -> 1;
        };
    }

    private final Object[] plan;
    private final Rules rules;
    private final boolean loans;
    private final boolean waits;
    private final Activity activity;
    private final boolean missions;

    /** In hours, by machine: when the first one stood, and the tenth. */
    final Map<Machine, Double> first = new EnumMap<>(Machine.class);
    final Map<Machine, Double> tenth = new EnumMap<>(Machine.class);
    /** What machines brought until then, in cents, every {@link #PERIOD} days. */
    final long[] brought = new long[1000 / PERIOD + 1];
    double overtakes = Double.NaN;
    /** Whether a fortune of more than this, machines included, ever fell to a tenth. A first loan alone does not count, unlike in the simulator. */
    boolean ruined;
    private static final long FORTUNE = 20_000_00;
    private long peak;
    SimWorld last;
    private long goodsSold;
    private long seenEarned;
    private long seenRods;
    private long lost;
    private double shaftLeft;

    /** @param plan machines and how many of them to have, one after the other */
    IndustryStrategy(Rules rules, boolean loans, boolean waits, Activity activity, Object... plan) {
        this.rules = rules;
        this.loans = loans;
        this.waits = waits;
        this.activity = activity;
        this.missions = activity == null;
        this.plan = plan;
    }

    private long machines(SimWorld world) {
        return world.power.earned - world.power.spentOnRods - lost + goodsSold;
    }

    // --- every 50 seconds

    @Override
    public void step(SimWorld world) {
        last = world;
        long less = Math.round((world.power.earned - seenEarned) * (1 - rules.energy)
            + (world.power.spentOnRods - seenRods) * (rules.rod * 100 / Machine.ROD_CENTS - 1));
        seenEarned = world.power.earned;
        seenRods = world.power.spentOnRods;
        if (less > 0) {
            world.spend(Math.min(less, world.balance()), "Other rules");
        }
        lost += less;
        long all = world.worth() + world.power.spent;
        peak = Math.max(peak, all);
        ruined |= peak > FORTUNE && all < peak / 10;
        int period = (int) (world.now / Economy.DAY / PERIOD);
        for (int i = period; i < brought.length; i++) {
            brought[i] = machines(world);
        }
    }

    /** Dollars an hour that the machines make now, without what waits in chests. */
    private double income(SimWorld world) {
        double energy = produced(world) - world.power.count(Machine.MINER) * IndustryNumbers.MINER_USE - world.power.count(Machine.FARM) * IndustryNumbers.FARM_USE;
        double sold = Math.min(energy, 1000.0 * world.power.count(Machine.SELLER));
        double rods = world.power.count(Machine.REACTOR) * 3600.0 * IndustryNumbers.REACTOR / Machine.ROD_ENERGY * rules.rod;
        return Math.max(0, IndustryNumbers.sold(sold * 3600) * rules.energy - rods);
    }

    private double produced(SimWorld world) {
        return world.power.count(Machine.WATER) * IndustryNumbers.WATER + world.power.count(Machine.SOLAR) * IndustryNumbers.SOLAR
            + world.power.count(Machine.WIND) * 8.0 + world.power.count(Machine.GEOTHERMAL) * IndustryNumbers.GEOTHERMAL
            + world.power.count(Machine.BIOREACTOR) * IndustryNumbers.BIOREACTOR + world.power.count(Machine.REACTOR) * IndustryNumbers.REACTOR
            + Math.min(world.power.count(Machine.GENERATOR), 4 * world.power.count(Machine.MINER)) * IndustryNumbers.GENERATOR;
    }

    // --- building

    private Machine target(SimWorld world) {
        if (world.power.count(Machine.SELLER) > 0 && produced(world) > 1000.0 * world.power.count(Machine.SELLER) - 1 && world.power.count(Machine.DRILL) == 0) {
            return Machine.SELLER;
        }
        for (int i = 0; i < plan.length; i += 2) {
            if (world.power.count((Machine) plan[i]) < (int) plan[i + 1]) {
                return (Machine) plan[i];
            }
        }
        return null;
    }

    private long fee(SimWorld world, Machine machine) {
        return machine.needsBlueprint() ? Math.round(machine.cents * rules.fee(world.power.count(machine) + 1)) : 0;
    }

    /** Uses what is in the chests before anything is bought. */
    private static void craft(SimWorld world, Machine machine) {
        for (int round = 0; round < 2; round++) {
            for (String[] craft : CRAFTS) {
                int each = Integer.parseInt(craft[2]);
                int wanted = machine.materials.getOrDefault(craft[0], 0) - world.owned(craft[0]);
                if (craft[0].endsWith("ingot")) { // also for the blocks
                    wanted += 9 * Math.max(0, machine.materials.getOrDefault(craft[0].replace("ingot", "block"), 0) - world.owned(craft[0].replace("ingot", "block")));
                }
                int made = Math.min(wanted, world.owned(craft[1]) / each);
                if (made > 0) {
                    world.take(craft[1], made * each);
                    world.give(craft[0], made);
                }
            }
        }
    }

    private boolean build(SimWorld world, Machine machine) {
        craft(world, machine);
        long extra = fee(world, machine);
        long price = world.power.price(machine) + extra;
        double hours = world.economy.untilPayment(world.player, world.now) / 72000.0;
        long kept = (long) Math.max(0, world.economy.nextPayment(world.player) - hours * 100 * income(world));
        if (loans && world.economy.debt(world.player) == 0 && world.balance() < price) {
            borrow(world);
        }
        if (world.balance() - price < kept) {
            return false;
        }
        world.busy(minutes(machine) + (world.power.count(machine) == 0 ? 5 : 0)); // the first of its kind takes longer
        if (!world.power.build(machine)) {
            return false;
        }
        if (extra > 0) {
            world.spend(Math.min(extra, world.balance()), "Other rules");
            world.power.spent += extra;
        }
        double now = world.now / 72000.0;
        first.putIfAbsent(machine, now);
        if (world.power.count(machine) == 10) {
            tenth.put(machine, now);
        }
        if (Double.isNaN(overtakes) && income(world) > 22_000) {
            overtakes = now;
        }
        return true;
    }

    /** As much as the income can pay back in ten parts, every three days. */
    private void borrow(SimWorld world) {
        double hourly = income(world) + (waits && !world.power.built.isEmpty() ? 0 : 12_000);
        double most = PROMISED * hourly * 10 / (1 + Economy.cost(1000_00, 10, 3) / 1000_00.0) * 100;
        long cents = (long) Math.min(world.economy.credit(world.player), most);
        if (cents > 1000_00) {
            world.economy.borrow(world.player, cents, 10, 3, world.now);
        }
    }

    // --- playing

    private void sell(SimWorld world, Machine next) {
        List<String> kept = new ArrayList<>(List.of("coal", "carrot", "potato"));
        if (world.power.count(Machine.BIOREACTOR) == 0) {
            kept.removeAll(List.of("carrot", "potato"));
        }
        if (world.power.count(Machine.GENERATOR) == 0) {
            kept.remove("coal");
        }
        if (next != null) {
            craft(world, next);
            kept.addAll(next.materials.keySet());
        }
        for (String item : world.goods()) {
            boolean dug = world.power.count(Machine.DRILL) > 0 && IndustryNumbers.veins(true).containsKey(item);
            if (!kept.contains(item) && (dug || item.equals(world.power.ore) && world.power.count(Machine.MINER) > 0
                    || item.equals(world.power.crop) && world.power.count(Machine.FARM) > 0)) {
                goodsSold += (long) (world.owned(item) * PriceTable.get("minecraft:" + item).buyCents * Economy.SOLD_SHARE * (world.isDemanded(item) ? 1.5 : 1));
            }
        }
        if (world.goods().stream().anyMatch(item -> !kept.contains(item) && world.owned(item) > 0)) {
            world.sellAll(kept.toArray(new String[0]));
        }
    }

    @Override
    public void play(SimWorld world) {
        last = world;
        if (world.jobs.careers.chosen(world.player).isEmpty()) {
            world.careers(activity == Activity.CROPS ? Career.FARMER : Career.MINER, Career.HUNTER);
            world.power.ore = plan.length > 0 && List.of(plan).contains(Machine.GENERATOR) ? "coal" : "emerald";
        }
        while (true) {
            Machine next = target(world);
            if (next == null || !build(world, next)) {
                break;
            }
        }
        drill(world);
        double part = SimWorld.DAY / 2;
        if (world.power.count(Machine.DRILL) > 0) {
            part = Math.max(0.1, Math.min(part, shaftLeft / 60));
        }
        boolean idle = waits && world.power.built.keySet().stream().anyMatch(machine -> machine.isPlant());
        if (idle) {
            world.rest(part);
        } else if (missions) {
            long before = world.now;
            world.missions(3);
            if (world.now == before) {
                world.play(Activity.MINE_DEEP, part);
            }
        } else {
            world.play(activity, part);
        }
        shaftLeft -= part * 60;
        if (!idle || world.day() % 5 == 0) {
            sell(world, target(world));
        }
    }

    /** When the shafts are done, the stone is sold and the drills are carried to the next place. */
    private void drill(SimWorld world) {
        int drills = world.power.count(Machine.DRILL);
        if (drills == 0 || shaftLeft > 0) {
            return;
        }
        world.power.drillSpeed = 0;
        sell(world, target(world));
        double blocks = DRILL_SIZE * DRILL_SIZE * IndustryNumbers.COLUMN;
        world.busy(drills * (DRILL_MOVE + DOUBLE_CHEST * Math.ceil(blocks / (54 * 64))));
        world.power.drillSpeed = DRILL_SPEED;
        double share = Math.min(1, produced(world) / (drills * DRILL_SPEED * (double) Machine.DRILL_USE));
        shaftLeft = blocks / (DRILL_SPEED * share);
    }
}
