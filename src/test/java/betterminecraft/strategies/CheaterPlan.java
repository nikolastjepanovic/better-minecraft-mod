package betterminecraft.strategies;

import betterminecraft.economy.PriceTable;
import betterminecraft.jobs.Career;
import betterminecraft.jobs.SimJobs;
import betterminecraft.simulation.Activity;
import betterminecraft.simulation.SimWorld;
import betterminecraft.simulation.Strategy;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Something that is done over and over again: what goes in is bought, what comes out is sold, and work is paid. The
 * numbers of things and minutes are assumptions about Minecraft; all money comes from the classes of the mod.
 */
final class CheaterPlan {
    final String name;
    final Career first;
    final Career second;
    /** What has to be there before, in cents. It is earned with mining. */
    final long start;
    /** Minutes from one time to the next, and how many of them take somebody at the keyboard. */
    final double cycle;
    final double active;
    final Map<String, Double> in;
    final Map<String, Double> out;
    final Map<String, Double> work;
    /** Whether the luck of the hunter or the farmer doubles what comes out: 'h', 'f' or ' '. */
    final char luck;
    /** Deaths in each cycle. */
    final double deaths;
    /** The good whose price makes the difference, or empty. */
    final String key;

    CheaterPlan(String name, Career first, Career second, double startDollars, double cycle, double active, String in, String out, String work,
                char luck, double deaths, String key) {
        this.name = name;
        this.first = first;
        this.second = second;
        start = Math.round(startDollars * 100);
        this.cycle = cycle;
        this.active = active;
        this.in = parse(in);
        this.out = parse(out);
        this.work = parse(work);
        this.luck = luck;
        this.deaths = deaths;
        this.key = key;
        this.in.keySet().forEach(item -> check(item, true));
        this.out.keySet().forEach(item -> check(item, false));
    }

    private static void check(String item, boolean bought) {
        if (PriceTable.get("minecraft:" + item) == null || bought && !PriceTable.get("minecraft:" + item).buyable) {
            throw new IllegalArgumentException(item);
        }
    }

    static Map<String, Double> parse(String text) {
        Map<String, Double> map = new LinkedHashMap<>();
        for (String part : text.isEmpty() ? new String[0] : text.split(", ")) {
            map.put(part.split(" ")[0], Double.parseDouble(part.split(" ")[1]));
        }
        return map;
    }

    private double more(int level) {
        return luck == ' ' ? 1 : 1 + Career.luck(level) / 100.0;
    }

    /** Dollars an hour once everything is running. @param bonus 1.5 if everything waits for its day of demand */
    double perHour(int level, double bonus, String without) {
        double cents = 0;
        for (Map.Entry<String, Double> e : in.entrySet()) {
            cents -= e.getKey().equals(without) ? 0 : CheaterData.buy(e.getKey()) * e.getValue();
        }
        for (Map.Entry<String, Double> e : out.entrySet()) {
            if (!e.getKey().equals(without)) {
                cents += CheaterData.sell(e.getKey()) * e.getValue() * more(level) * bonus;
            }
        }
        for (Map.Entry<String, Double> e : work.entrySet()) {
            cents += CheaterTable.wage(e.getKey(), level)
                * (e.getKey().equals("breed") ? SimJobs.paidBirths(e.getValue() * SimWorld.DAY / cycle) * cycle / SimWorld.DAY : e.getValue());
        }
        return cents / 100 * 60 / cycle;
    }

    /** Dollars in the price table, also for what is only sold. */
    static double price(String item) {
        return PriceTable.get("minecraft:" + item).buyCents / 100.0;
    }

    /** The price in the shop with which this pays no more than an honest hour, or NaN. */
    double fairPrice(double honest) {
        if (key.isEmpty()) {
            return Double.NaN;
        }
        double each = (perHour(1, 1, "") - perHour(1, 1, key)) / price(key);
        // the time that somebody spends counts, not the time that it takes
        return (honest * active / cycle - perHour(1, 1, key)) / each;
    }

    Strategy strategy() {
        return new Strategy() {
            private boolean ready;

            @Override
            public void play(SimWorld world) {
                double cost = 0;
                for (Map.Entry<String, Double> e : in.entrySet()) {
                    cost += CheaterData.buy(e.getKey()) * e.getValue();
                }
                if (!ready || world.balance() < cost + 100) {
                    world.careers(Career.MINER, Career.HUNTER);
                    world.play(Activity.MINE_DEEP, SimWorld.DAY / 2);
                    world.sellAll();
                    if (!ready && world.balance() >= start + cost) {
                        ready = start == 0 || world.spend(start, "Preparation");
                    }
                    if (ready) {
                        world.careers(first, second);
                    }
                    return;
                }
                world.careers(first, second);
                int rounds = (int) Math.max(1, Math.floor(20 / cycle));
                for (int i = 0; i < rounds && world.balance() >= cost + 100; i++) {
                    boolean paid = true;
                    for (Map.Entry<String, Double> e : in.entrySet()) {
                        int count = whole(world, e.getValue());
                        paid &= count == 0 || world.buy(e.getKey(), count);
                        world.take(e.getKey(), count);
                    }
                    if (!paid) {
                        break;
                    }
                    world.busy(active);
                    out.forEach((item, count) -> world.give(item, count * (luck == ' ' ? 1 : world.jobs.drops(luck == 'h'))));
                    work.forEach((what, count) -> {
                        for (int left = whole(world, count); left > 0; left -= 50) { // in parts, because the level rises
                            world.jobs.work(world.economy, what, Math.min(50, left));
                        }
                    });
                    if (world.random.nextDouble() < deaths) {
                        world.die();
                    }
                    if (cycle > active) {
                        world.rest(cycle - active);
                    }
                }
                world.sellAll();
            }
        };
    }

    private static int whole(SimWorld world, double count) {
        return (int) count + (world.random.nextDouble() < count - (int) count ? 1 : 0);
    }
}
