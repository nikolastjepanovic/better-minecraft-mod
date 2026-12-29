package betterminecraft.strategies;

import betterminecraft.economy.Economy;
import betterminecraft.economy.Exchange;
import betterminecraft.economy.Price;
import betterminecraft.economy.PriceTable;
import betterminecraft.inventory.ExtraSlots;
import betterminecraft.jobs.Career;
import betterminecraft.power.Machine;
import betterminecraft.power.SuitPiece;
import betterminecraft.simulation.Activity;
import betterminecraft.simulation.SimWorld;
import betterminecraft.simulation.Strategy;
import betterminecraft.strategies.PlayerWork.Dig;
import betterminecraft.strategies.PlayerWork.Job;
import betterminecraft.strategies.PlayerWork.Skill;
import betterminecraft.travel.Homes;
import betterminecraft.vehicle.ElectricVehicle;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import java.util.function.ToLongFunction;

/** A normal player who mines, farms, hunts, does missions and saves for one goal after another. */
final class PlayerGoals implements Strategy {
    /** Something to save for. */
    record Goal(String name, boolean earns, ToLongFunction<SimWorld> price, Predicate<SimWorld> buy) {
    }

    enum Loans { NEVER, FOR_WHAT_EARNS, FOR_EVERYTHING, FOR_THE_REACTOR }

    /** The part of the time that brings no money: building for oneself, looking around, sorting chests. */
    double own = 0.25;
    /** Whether half of all days are only waited for. */
    boolean half;
    /** Whether anybody does anything after the last goal. */
    boolean stops;
    boolean demandOnly;
    /** The part of the income that goes into shares. */
    double shares;
    Loans loans = Loans.NEVER;
    int hardest = 2;
    /** Days between the days with missions. */
    int missionsEvery = 2;
    Career[] careers = {Career.MINER, Career.FARMER};
    /** Days until somebody thinks of the careers. */
    double careersAfter;
    /** False for a beginner in the first hours. */
    boolean experienced;
    /** How much gets done compared with the assumptions, to see how much depends on them. */
    double effort = 1;

    private final List<Goal> goals;
    private int next;
    /** Hours of the world until each goal was reached, and hours of play. */
    final Map<String, double[]> reached = new LinkedHashMap<>();
    /** What was paid for goals that are no machines. */
    long spent;
    private Dig pick = new Dig(1, 0, 0, 0);
    private Skill skill = Skill.IRON;
    private long before;
    private boolean hasCareers;
    int loansTaken;
    /** By day: everything earned so far, and the part of it that machines earned. */
    final Map<Long, double[]> flow = new LinkedHashMap<>();
    double machines;

    PlayerGoals(List<Goal> goals) {
        this.goals = goals;
    }

    // --- goals

    static Goal machine(String name, Object... wanted) {
        return new Goal(name, true, world -> {
            long cents = 0;
            for (int i = 0; i < wanted.length; i += 2) {
                Machine machine = (Machine) wanted[i];
                long first = world.power.price(machine);
                long again = machine.needsBlueprint() && world.power.count(machine) == 0 ? first - machine.cents : first;
                cents += first + again * ((int) wanted[i + 1] - 1);
            }
            return cents;
        }, world -> {
            boolean ok = true;
            for (int i = 0; i < wanted.length; i += 2) {
                for (int n = 0; n < (int) wanted[i + 1]; n++) {
                    ok &= world.power.build((Machine) wanted[i]);
                }
            }
            return ok;
        });
    }

    private Goal thing(String name, boolean earns, long cents, Runnable effect) {
        return new Goal(name, earns, world -> cents, world -> {
            if (!world.spend(cents, name)) {
                return false;
            }
            spent += cents;
            effect.run();
            return true;
        });
    }

    static long[] slots() {
        try {
            Field field = ExtraSlots.class.getDeclaredField("PRICES");
            field.setAccessible(true);
            return (long[]) field.get(null);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    static long suit() {
        return Arrays.stream(SuitPiece.Kind.values()).mapToLong(kind -> kind.cents).sum();
    }

    /** The first goal pays the first time. */
    PlayerGoals add(String... names) {
        for (String name : names) {
            switch (name) {
                case "generator":
                    goals.add(machine("Generator and exporter", Machine.GENERATOR, 1, Machine.SELLER, 1));
                    break;
                case "pickaxe":
                    long price = new Dig(3, 5, 3, 0).price();
                    goals.add(thing("Super Pickaxe 3x3, Fortune III", true, price, () -> pick = new Dig(3, 5, 3, 0)));
                    break;
                case "miner":
                    goals.add(machine("Auto Miner, 4 solar panels", Machine.MINER, 1, Machine.SOLAR, 4));
                    break;
                case "reactor":
                    goals.add(new Goal("Reactor", true, world -> machine("", Machine.REACTOR, 1).price.applyAsLong(world)
                        + (world.power.count(Machine.SELLER) == 0 ? world.power.price(Machine.SELLER) : 0) + Machine.ROD_CENTS, world -> world.power.build(Machine.REACTOR)
                        && (world.power.count(Machine.SELLER) > 0 || world.power.build(Machine.SELLER))));
                    break;
                case "more reactors":
                    for (int i = 2; i <= 5; i++) {
                        goals.add(machine("Reactor " + i, Machine.REACTOR, 1, Machine.SELLER, 1));
                    }
                    break;
                case "suit":
                    goals.add(thing("Power suit", false, suit(), () -> skill = Skill.SUIT));
                    break;
                case "helicopter":
                    goals.add(thing("Helicopter", false, ElectricVehicle.Kind.HELICOPTER.cents, () -> { }));
                    break;
                case "slots":
                    for (int i = 0; i < slots().length; i++) {
                        goals.add(thing("Extra slots " + (i + 1) + " of " + slots().length, false, slots()[i], () -> { }));
                    }
                    break;
                case "homes":
                    for (int i = 0; i < Homes.MOST; i++) {
                        goals.add(thing("Home " + (i + 1) + " of " + Homes.MOST, false, Homes.price(i), () -> { }));
                    }
                    break;
                case "something nice":
                    goals.add(thing("Something nice", false, Economy.FIRST_LIMIT, () -> { }));
                    break;
                default:
                    throw new IllegalArgumentException(name);
            }
        }
        return this;
    }

    static PlayerGoals of(String... names) {
        return new PlayerGoals(new ArrayList<>()).add(names);
    }

    /** All goals in the order of the task. */
    static PlayerGoals usual() {
        return of("generator", "pickaxe", "miner", "reactor", "suit", "helicopter", "slots", "homes");
    }

    static PlayerGoals withoutMachines() {
        return of("pickaxe", "suit", "helicopter", "slots", "homes");
    }

    boolean isDone() {
        return next >= goals.size();
    }

    // --- playing

    /** How much gets done, by hours of play: a house, food and iron come first. */
    private double pace(SimWorld world) {
        double hours = world.active / 60;
        return effort * (experienced || hours >= 10 ? 1 : hours < 1 ? 0.3 : hours < 3 ? 0.5 : 0.75);
    }

    private Dig pick(SimWorld world) {
        double hours = world.active / 60;
        int miner = world.jobs.careers.activeLevel(world.player, Career.MINER);
        int haste = miner >= 30 ? 2 : miner >= 10 ? 1 : 0;
        // From the enchanting table. The super pickaxe replaces it
        Dig now = pick.size() > 1 || hours < 15 ? pick : new Dig(1, 5, 3, 0);
        return new Dig(now.size(), now.efficiency(), now.fortune(), haste);
    }

    @Override
    public void play(SimWorld world) {
        if (!hasCareers && world.now >= careersAfter * Economy.DAY) {
            hasCareers = true;
            world.careers(careers);
        }
        if (skill == Skill.IRON && world.active / 60 > 10) {
            skill = Skill.DIAMOND;
        }
        long day = world.day();
        if (half && day % 2 == 1 || stops && isDone()) {
            PlayerWork.restOfDay(world);
            trade(world);
            return;
        }
        if (missionsEvery > 0 && day % missionsEvery == 0 && (world.active > 120 || experienced)) {
            PlayerWork.missions(world, 1, skill == Skill.SUIT ? 3 : skill == Skill.IRON ? 1 : hardest, skill, false);
        }
        double left = world.day() == day ? PlayerWork.minutesLeft(world) - 0.5 : 0;
        if (left > 1) {
            double pace = pace(world);
            world.busy(left * own);
            double work = left * (1 - own);
            if (pick(world).size() > 1) {
                pick(world).work(world, work * 0.7, pace);
            } else {
                Dig dig = pick(world);
                PlayerWork.work(world, dig.job(), work * 0.45, pace, dig.luck());
                PlayerWork.work(world, Job.of(Activity.CAVES), work * 0.25, pace, dig.luck());
            }
            PlayerWork.work(world, Job.of(Activity.CROPS), work * 0.15, pace * 0.7, 1);
            PlayerWork.work(world, Job.of(Activity.WOOD), work * 0.05, pace, 1);
            PlayerWork.work(world, Job.of(Activity.HUNT), work * 0.1, pace, 1);
        }
        trade(world);
    }

    private void trade(SimWorld world) {
        List<String> kept = new ArrayList<>();
        if (world.power.count(Machine.GENERATOR) > 0 && world.power.count(Machine.REACTOR) == 0) {
            kept.add("coal");
        }
        if (demandOnly) {
            smelt(world, "raw_iron", "iron_ingot");
            smelt(world, "raw_gold", "gold_ingot");
            for (String item : world.goods()) {
                Price market = PriceTable.get("minecraft:" + PriceTable.get("minecraft:" + item).market);
                if (market != null && market.demandable && !world.isDemanded(item)) {
                    kept.add(item);
                }
            }
        }
        if (!world.goods().isEmpty()) {
            world.sellAll(kept.toArray(new String[0]));
        }
        shop(world);
        if (shares > 0) {
            invest(world);
        }
    }

    private static void smelt(SimWorld world, String raw, String done) {
        int count = world.owned(raw);
        world.take(raw, count);
        world.give(done, count);
    }

    private void shop(SimWorld world) {
        while (!isDone()) {
            Goal goal = goals.get(next);
            long price = goal.price.applyAsLong(world);
            if (world.balance() < price) {
                borrow(world, goal, price);
            }
            // Whoever owes money keeps the next installment
            if (world.balance() - (goal.earns ? 0 : world.economy.nextPayment(world.player)) < price || !goal.buy.test(world)) {
                return;
            }
            reached.put(goal.name, new double[] {world.minutes / 60, world.active / 60});
            next++;
        }
    }

    private void borrow(SimWorld world, Goal goal, long price) {
        long missing = price - world.balance();
        boolean wants = loans == Loans.FOR_EVERYTHING || loans == Loans.FOR_WHAT_EARNS && goal.earns
            || loans == Loans.FOR_THE_REACTOR && goal.name.equals("Reactor");
        long credit = world.economy.credit(world.player);
        if (!wants || missing > credit) {
            return;
        }
        double perDay = earned(world) / Math.max(1.0, world.day());
        boolean careful = loans != Loans.FOR_EVERYTHING;
        long cents = (missing + 99_99) / 100_00 * 100_00;
        if (cents > credit) {
            return;
        }
        if (goal.name.equals("Reactor")) { // it pays the installments itself
            world.economy.borrow(world.player, cents, 10, 1, world.now);
            loansTaken++;
        } else if (!careful || perDay * 9 > cents) {
            world.economy.borrow(world.player, cents, careful ? 5 : 3, careful ? 3 : 1, world.now);
            loansTaken++;
        }
    }

    private void invest(SimWorld world) {
        long now = earned(world);
        long part = Math.min((long) ((now - before) * shares), world.balance());
        before = now;
        if (part <= 0) {
            return;
        }
        Exchange.Company[] all = Exchange.Company.values();
        for (int i = 0; i < all.length; i++) {
            Exchange.Company company = all[(int) ((world.day() + i) % all.length)];
            int count = world.stocks.affordable(world.player, company, part);
            if (count > 0) {
                world.stocks.buy(world.economy, world.player, company, count);
                return;
            }
        }
    }

    // --- looking back

    /** Everything that was ever earned, in cents: what is there, and what was spent on goals. */
    long earned(SimWorld world) {
        return world.worth() + spent + world.power.spent;
    }

    @Override
    public void step(SimWorld world) {
        // What an auto miner finds is sold with everything else, so it is counted by its value
        double seconds = Exchange.STEP / 20.0;
        double miner = world.power.count(Machine.MINER) * Math.min(1, world.power.count(Machine.REACTOR) > 0 ? 1
            : world.power.count(Machine.SOLAR) * 0.24) * seconds * 3 * 100 * Economy.SOLD_SHARE;
        machines += miner;
        if (world.now % Economy.DAY == 0) {
            flow.put(world.day(), new double[] {earned(world) / 100.0,
                (machines + world.power.earned - world.power.spentOnRods) / 100.0, world.active / 60});
        }
    }
}
