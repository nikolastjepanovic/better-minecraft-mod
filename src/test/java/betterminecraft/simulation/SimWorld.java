package betterminecraft.simulation;

import betterminecraft.economy.Economy;
import betterminecraft.economy.Exchange;
import betterminecraft.economy.Price;
import betterminecraft.economy.PriceTable;
import betterminecraft.economy.SimMoney;
import betterminecraft.jobs.Career;
import betterminecraft.jobs.Mission;
import betterminecraft.jobs.SimJobs;
import betterminecraft.power.SimPower;
import betterminecraft.travel.Homes;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

/** One world with one player, without the game. All money goes through the real classes of the mod. */
public final class SimWorld {
    /** A Minecraft day in minutes. */
    public static final double DAY = 20;
    /** Items that somebody carries from chests to the shop and sells in a minute. */
    public static final double SOLD_PER_MINUTE = 4000;
    /** What the things somebody loses with a death would bring in the shop, in cents, apart from what is not sold yet. */
    public static final long EQUIPMENT = 3_000_00;
    /** Fortune adds up to its level to 4 or 5 dust, but multiplies everything else. */
    private static final double REDSTONE_LUCK = 0.28;
    /** Minutes for a mission of each level with the way there, and how often somebody with good equipment succeeds. */
    private static final double[] MISSION_MINUTES = {7, 10, 15};
    private static final double[] MISSION_SUCCESS = {0.95, 0.85, 0.65};
    /** Those that fall on the way, for whoever is a hunter. */
    private static final int[] BANDITS = {3, 5, 8};

    /** Whoever never had this much has nothing to be ruined with. */
    private static final long FORTUNE = 20_000_00;

    /** The time is over. */
    static final class End extends RuntimeException {
        End() {
            super(null, null, false, false);
        }
    }

    public final UUID player = new UUID(0, 1);
    public final Economy economy;
    public final Exchange stocks;
    public final SimJobs jobs;
    public final Homes homes;
    public final SimPower power;
    public final Random random;
    /** Ticks. */
    public long now;

    private final Map<String, Double> goods = new HashMap<>();
    private final long end;
    private final Strategy strategy;
    final long[] marks;
    final long[] wealth;
    final long[] machines;
    /** Minutes in which somebody did something, and all of them. */
    public double active;
    public double minutes;
    public int missed;
    public int deaths;
    /** Money that a strategy was given to try something with, and what it spent on things that are not sold again. */
    long granted;
    long spent;
    long peak;
    /** The smallest part of its highest value that the fortune ever had. */
    double low = 1;

    SimWorld(long seed, long[] days, Strategy strategy) throws IOException {
        Path folder = Files.createTempDirectory("bmm-sim");
        economy = SimMoney.economy(folder, seed * 31 + 7);
        Files.delete(folder.resolve("economy"));
        stocks = SimMoney.exchange(seed * 7919);
        jobs = new SimJobs(folder, seed, player);
        homes = new Homes(folder.resolve("homes"));
        Files.delete(folder);
        random = new Random(seed ^ 0x5DEECE66DL);
        power = new SimPower(this);
        marks = days;
        wealth = new long[days.length];
        machines = new long[days.length];
        end = days[days.length - 1] * Economy.DAY;
        this.strategy = strategy;
        stocks.tick(0, economy);
        economy.collect(0);
    }

    // --- money

    public long balance() {
        return economy.balance(player);
    }

    /** Cash and what the shares would bring, less the debt. What is in chests and machines does not count. */
    public long worth() {
        return balance() + stocks.value(player) - economy.payoff(player);
    }

    /** Gives money to begin with. It does not count as earned. */
    public void grant(long cents) {
        economy.earn(player, cents, "Savings", "paper");
        granted += cents;
        look();
    }

    /** Pays for something that is not sold again. False if the money is not there. */
    public boolean spend(long cents, String what) {
        if (!economy.pay(player, cents, what, "paper")) {
            return false;
        }
        spent += cents;
        return true;
    }

    public long day() {
        return now / Economy.DAY;
    }

    // --- time

    /** Lets time pass without doing anything. Machines, loans and shares go on. */
    public void rest(double minutes) {
        pass(minutes, false);
    }

    /** The same while the player is busy. */
    public void busy(double minutes) {
        pass(minutes, true);
    }

    private void pass(double minutes, boolean isActive) {
        long until = now + Math.max(1, Math.round(minutes * 1200));
        while (now < until) {
            long next = Math.min(until, (Math.floorDiv(now, (long) Exchange.STEP) + 1) * Exchange.STEP);
            if (economy.debt(player) > 0) {
                next = Math.min(next, now + Math.max(1, economy.untilPayment(player, now)));
            }
            double seconds = (next - now) / 20.0;
            now = next;
            jobs.now = now;
            this.minutes += seconds / 60;
            active += isActive ? seconds / 60 : 0;
            power.run(seconds);
            for (Economy.Notice notice : economy.collect(now)) {
                missed += notice.text.startsWith("You could not pay") ? 1 : 0;
            }
            stocks.tick(now, economy);
            look();
            if (now >= end) {
                throw new End();
            }
            if (now % Exchange.STEP == 0) {
                strategy.step(this);
            }
        }
    }

    private void look() {
        long worth = worth();
        for (int i = 0; i < marks.length; i++) {
            if (now <= marks[i] * Economy.DAY) {
                wealth[i] = worth;
                machines[i] = power.spent;
            }
        }
        // Only what is lost counts: with shares, by dying or as interest. Whatever was bought is no loss.
        long all = worth + spent + power.spent + power.spentOnRods;
        peak = Math.max(peak, all);
        if (peak >= FORTUNE) {
            low = Math.min(low, all / (double) peak);
        }
    }

    // --- things

    public int owned(String item) {
        return (int) (double) goods.getOrDefault(item, 0.0);
    }

    public List<String> goods() {
        return new ArrayList<>(goods.keySet());
    }

    public void give(String item, double count) {
        goods.merge(item, count, Double::sum);
    }

    /** Takes as many as there are, up to this number. */
    public void take(String item, int count) {
        goods.computeIfPresent(item, (i, has) -> Math.max(0, has - count));
    }

    /** Buys things. False if the money is not there. */
    public boolean buy(String item, int count) {
        long before = balance();
        if (!economy.buy(player, PriceTable.get("minecraft:" + item), count)) {
            return false;
        }
        spent += before - balance();
        give(item, count);
        return true;
    }

    public boolean isDemanded(String item) {
        return economy.isDemanded(PriceTable.get("minecraft:" + item).market, now);
    }

    /** Sells all of one item. Takes the time to carry it. */
    public void sell(String item) {
        int count = owned(item);
        Economy.Quote quote = economy.quote(now);
        quote.add(PriceTable.get("minecraft:" + item), count, 1);
        quote.accept(player);
        take(item, count);
        busy(count / SOLD_PER_MINUTE);
    }

    /** Sells everything but these things. */
    public void sellAll(String... kept) {
        List<String> keep = List.of(kept);
        Economy.Quote quote = economy.quote(now);
        double count = 0;
        for (String item : goods()) {
            Price price = PriceTable.get("minecraft:" + item);
            int has = keep.contains(item) ? 0 : owned(item);
            if (has > 0) {
                quote.add(price, has, 1);
                take(item, has);
                count += has;
            }
        }
        quote.accept(player);
        busy(0.3 + count / SOLD_PER_MINUTE);
    }

    // --- playing

    private int whole(double count) {
        return (int) count + (random.nextDouble() < count - (int) count ? 1 : 0);
    }

    public void play(Activity activity, double minutes) {
        play(activity, minutes, 1, 1);
    }

    /**
     * @param speed how much more gets done than with diamond tools without enchantments
     * @param luck how much more ores drop, 1 without Fortune
     */
    public void play(Activity activity, double minutes, double speed, double luck) {
        for (double left = minutes; left > 0; left -= DAY / 2) { // in parts, because levels and prices change
            double part = Math.min(left, DAY / 2);
            double wanted = part / 60 * speed;
            double done = 1; // less if the material cannot be paid
            for (Map.Entry<String, Double> e : activity.items.entrySet()) {
                int needed = (int) Math.ceil(-e.getValue() * wanted);
                int missing = needed - owned(e.getKey());
                if (missing > 0 && !buy(e.getKey(), missing)) {
                    long price = PriceTable.get("minecraft:" + e.getKey()).buyCents;
                    buy(e.getKey(), (int) Math.min(missing, Math.max(0, balance()) / price));
                    done = Math.min(done, owned(e.getKey()) / (double) needed);
                }
            }
            double share = wanted * done;
            activity.items.forEach((item, count) -> {
                if (count < 0) {
                    take(item, (int) Math.ceil(-count * share));
                } else {
                    boolean ore = activity.name().equals("MINE_DEEP") || activity == Activity.CAVES;
                    double more = activity == Activity.HUNT || activity == Activity.MOB_FARM ? jobs.drops(true)
                        : activity == Activity.CROPS || activity == Activity.WOOD ? jobs.drops(false)
                        : !ore || item.startsWith("cobble") ? 1
                        : item.equals("redstone") ? 1 + (luck - 1) * REDSTONE_LUCK : luck;
                    give(item, count * share * more);
                }
            });
            busy(part);
            activity.work.forEach((what, count) -> jobs.work(economy, what, whole(count * share)));
            if (random.nextDouble() < activity.deaths * part / 60) {
                die();
            }
        }
    }

    /** Somebody dies and pays for the way back to their things. */
    public void die() {
        deaths++;
        homes.died(player, new Homes.Place("minecraft:overworld", 0, 0, 0));
        homes.lost(player, EQUIPMENT);
        economy.died(player);
        economy.pay(player, homes.back(player, balance()), "Back", "recovery_compass");
        homes.forgetDeath(player);
        busy(1);
    }

    /** Does those of today's missions that are at most this hard. The rewards are kept for selling. */
    public void missions(int hardest) {
        for (Mission mission : new ArrayList<>(jobs.offers(now))) {
            if (mission.level <= hardest && jobs.offers(now).contains(mission)) { // a new day may have begun
                jobs.begin(mission);
                busy(MISSION_MINUTES[mission.level - 1]);
                if (random.nextDouble() < MISSION_SUCCESS[mission.level - 1]) {
                    economy.finishMission(player, mission.pay, mission.level, mission.title());
                    jobs.work(economy, "pillager", BANDITS[mission.level - 1]);
                    give(mission.item, mission.count);
                } else if (random.nextBoolean()) {
                    die();
                }
                jobs.end();
            }
        }
    }

    public void careers(Career... wanted) {
        for (Career career : new ArrayList<>(jobs.careers.chosen(player))) {
            jobs.careers.leave(player, career);
        }
        for (Career career : wanted) {
            jobs.careers.join(player, career);
        }
    }
}
