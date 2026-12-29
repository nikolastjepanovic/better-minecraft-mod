package betterminecraft.strategies;

import betterminecraft.economy.Economy;
import betterminecraft.economy.Exchange;
import betterminecraft.economy.Exchange.Company;
import betterminecraft.jobs.Career;
import betterminecraft.simulation.Activity;
import betterminecraft.simulation.SimWorld;
import betterminecraft.simulation.Simulator;
import betterminecraft.simulation.Strategy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.function.Supplier;
import java.util.stream.Collectors;

/** Everybody who only trades shares, with what the window of the stock exchange shows. */
public final class TraderTable {
    private static final Company[] ALL = Company.values();
    private static final int DAY = Exchange.STEPS_PER_DAY;
    /** The price of a bankruptcy, as a share of the first price. The window does not show it. */
    private static final double RUIN = TraderStats.constant("RUIN");

    private TraderTable() {
    }

    abstract static class Trader implements Strategy {
        final long start;
        SimWorld world;
        Exchange stocks;
        /** The same in every strategy that plays in the same world. */
        String key;
        /** What it is all worth on the days of the table. */
        final double[] worth = new double[Simulator.DAYS.length];
        final long[] boughtAt = new long[ALL.length];
        int trades;
        double fees;
        double halved = -1;
        /** Added up over all steps in which there was still money: what the shares gained and what the fees took, as parts of everything. */
        double gained;
        double lost;
        int counted;
        private double before;
        private long newsAt = -1;
        private List<Exchange.News> news;

        Trader(long dollars) {
            start = dollars * 100;
        }

        @Override
        public void play(SimWorld world) {
            if (this.world == null) {
                this.world = world;
                stocks = world.stocks;
                key = Arrays.stream(ALL).map(c -> "" + stocks.price(c)).collect(Collectors.joining(" "));
                if (start > world.balance()) {
                    world.grant(start - world.balance());
                }
                begin();
            }
            pass();
        }

        void pass() {
            world.rest(SimWorld.DAY);
        }

        void begin() {
        }

        abstract void trade();

        @Override
        public final void step(SimWorld world) {
            if (this.world != null) {
                double all = gross();
                double paid = fees;
                trade();
                if (before > start / 50.0 && all > 0) {
                    gained += all / before - 1;
                    lost += (fees - paid) / all;
                    counted++;
                }
                before = gross();
                for (int i = 0; i < worth.length; i++) {
                    long left = Simulator.DAYS[i] * Economy.DAY - world.now;
                    if (left >= 0 && left <= Exchange.STEP) {
                        worth[i] = world.worth() / (double) start;
                    }
                }
                if (halved < 0 && before * (1 - Exchange.FEE) < start / 2.0 && world.worth() < start / 2.0) {
                    halved = world.now / (double) Economy.DAY;
                }
            }
        }

        /** Money and shares without the fee for selling them. */
        private double gross() {
            double sum = world.balance();
            for (Company c : ALL) {
                sum += stocks.price(c) * (double) stocks.shares(world.player, c);
            }
            return sum;
        }

        long step() {
            return world.now / Exchange.STEP;
        }

        boolean chance(double odds) {
            return world.random.nextDouble() < odds;
        }

        boolean has(Company c) {
            return stocks.shares(world.player, c) > 0;
        }

        void buy(Company c, double cents) {
            int count = stocks.affordable(world.player, c, (long) Math.min(cents, world.balance()));
            if (count > 0 && stocks.buy(world.economy, world.player, c, count)) {
                fees += stocks.cost(c, count) - stocks.price(c) * (double) count;
                trades++;
                boughtAt[c.ordinal()] = step();
            }
        }

        void sell(Company c, int count) {
            if (count > 0 && stocks.sell(world.economy, world.player, c, count) >= 0) {
                fees += stocks.price(c) * (double) count - stocks.proceeds(c, count);
                trades++;
            }
        }

        void sell(Company c) {
            sell(c, stocks.shares(world.player, c));
        }

        /** The profit that the window shows. */
        double gain(Company c) {
            return stocks.value(world.player, c) / (double) stocks.paid(world.player, c) - 1;
        }

        double toRuin(Company c) {
            return stocks.price(c) / (RUIN * c.start);
        }

        private List<Exchange.News> news() {
            if (newsAt != world.now) {
                newsAt = world.now;
                news = stocks.news().stream().filter(n -> n.time == world.now).collect(Collectors.toList());
            }
            return news;
        }

        /** 1 for good news that came with this step, -1 for bad. */
        int news(Company c) {
            for (Exchange.News item : news()) {
                if (item.company == c && !item.text.startsWith("is b") && !item.text.startsWith("makes ")) {
                    return item.good ? 1 : -1;
                }
            }
            return 0;
        }

        boolean isAfter(Company c, String text) {
            return news().stream().anyMatch(n -> n.company == c && n.text.startsWith(text));
        }

        Company any() {
            return ALL[world.random.nextInt(ALL.length)];
        }

        /** Sells what was bought so many steps ago. */
        void sellAfter(int steps) {
            for (Company c : ALL) {
                if (has(c) && step() - boughtAt[c.ordinal()] >= steps) {
                    sell(c);
                }
            }
        }
    }

    /** Buys all nine once, or only some, and never sells. Dividends buy more every ten days. */
    static final class Keeps extends Trader {
        private final Company[] what;

        Keeps(long dollars, Company... what) {
            super(dollars);
            this.what = what;
        }

        @Override
        void begin() {
            for (int i = 0; i < what.length; i++) {
                buy(what[i], world.balance() / (double) (what.length - i));
            }
        }

        @Override
        void trade() {
            if (step() % (10 * DAY) == 5) {
                Arrays.stream(what).filter(stocks::isOpen).min((a, b) -> Long.compare(stocks.value(world.player, a), stocks.value(world.player, b)))
                    .ifPresent(c -> buy(c, world.balance()));
            }
        }
    }

    /** Keeps nine equal parts, sells what comes close to a bankruptcy and buys only what is far from it. */
    static class Careful extends Trader {
        private final double close;
        private final double far;
        /** Trades when a part is this much too large or too small. */
        private final double tolerance;

        Careful(long dollars, double close, double far, double tolerance) {
            super(dollars);
            this.close = close;
            this.far = far;
            this.tolerance = tolerance;
        }

        @Override
        void begin() {
            for (int i = 0; i < ALL.length; i++) {
                buy(ALL[i], world.balance() / (double) (ALL.length - i));
            }
        }

        @Override
        void trade() {
            for (Company c : ALL) {
                if (has(c) && toRuin(c) < close) {
                    sell(c);
                }
            }
            if (step() % DAY != 5) {
                return;
            }
            double part = world.worth() / (double) ALL.length;
            for (Company c : ALL) {
                double value = stocks.value(world.player, c);
                if (value > part * (1 + tolerance)) {
                    sell(c, (int) ((value - part) / stocks.price(c)));
                }
            }
            for (Company c : ALL) {
                double value = stocks.value(world.player, c);
                if (value < part / (1 + tolerance) && toRuin(c) > far) {
                    buy(c, part - value);
                }
            }
        }
    }

    /** Buys and sells by what the price did over some steps. */
    static final class Pattern extends Trader {
        private final int steps;
        private final double buy;
        private final double sell;

        /** Follows the trend if buy is more than 0, and buys dips if it is less. */
        Pattern(long dollars, int steps, double buy, double sell) {
            super(dollars);
            this.steps = steps;
            this.buy = buy;
            this.sell = sell;
        }

        @Override
        void trade() {
            for (Company c : ALL) {
                double change = stocks.change(c, steps);
                if (has(c) && (sell < 0 ? change < sell : change > sell)) {
                    sell(c);
                } else if (!has(c) && (buy < 0 ? change < buy : change > buy)) {
                    buy(c, world.balance() / 3.0);
                }
            }
        }
    }

    interface Signal {
        boolean is(Trader trader, Company c);
    }

    /** Buys when something happens, with a third of the cash, and sells after some time. */
    static final class Event extends Trader {
        private final Signal signal;
        private final int keep;

        Event(long dollars, int keep, Signal signal) {
            super(dollars);
            this.signal = signal;
            this.keep = keep;
        }

        @Override
        void trade() {
            sellAfter(keep);
            for (Company c : ALL) {
                if (!has(c) && signal.is(this, c)) {
                    buy(c, world.balance() / 3.0);
                }
            }
        }
    }

    /** Owns all nine only at the moment of a dividend. */
    static final class Dividends extends Trader {
        private final int every = (int) TraderStats.constant("DIVIDEND_DAYS") * DAY;

        Dividends(long dollars) {
            super(dollars);
        }

        @Override
        void trade() {
            if (step() % every == 0) {
                sellAfter(1);
            } else if ((step() + 1) % every == 0) {
                for (int i = 0; i < ALL.length; i++) {
                    buy(ALL[i], world.balance() / (double) (ALL.length - i));
                }
            }
        }
    }

    /** Buys shares that are nearly worthless and waits until they are worth three times as much. */
    static final class Bargain extends Trader {
        Bargain(long dollars) {
            super(dollars);
        }

        @Override
        void trade() {
            for (Company c : ALL) {
                if (has(c) && gain(c) > 2) {
                    sell(c);
                } else if (!has(c) && stocks.isOpen(c) && toRuin(c) < 1.5) {
                    buy(c, world.balance() / 3.0);
                }
            }
        }
    }

    /** Puts a share of the money into a random company and changes it after some steps. */
    static final class Switches extends Trader {
        private final int steps;
        private final double part;

        Switches(long dollars, int steps, double part) {
            super(dollars);
            this.steps = steps;
            this.part = part;
        }

        @Override
        void trade() {
            sellAfter(steps);
            if (part < 1 || Arrays.stream(ALL).noneMatch(this::has)) {
                Company c = any();
                if (!has(c)) {
                    buy(c, world.worth() * part);
                }
            }
        }
    }

    /** Looks at the window now and then, takes small profits, gives up after losses, and buys what looks interesting. */
    static class Typical extends Trader {
        private final double looksPerDay;
        private final double win;
        private final double lose;

        Typical(long dollars, double looksPerDay, double win, double lose) {
            super(dollars);
            this.looksPerDay = looksPerDay;
            this.win = win;
            this.lose = lose;
        }

        @Override
        void trade() {
            if (!chance(looksPerDay / DAY)) {
                return;
            }
            for (Company c : ALL) {
                if (has(c) && (gain(c) > win || gain(c) < -lose)) {
                    sell(c);
                }
            }
            if (world.balance() < world.worth() * 0.2) {
                return;
            }
            double kind = world.random.nextDouble();
            Company wanted = null;
            if (kind < 0.4) { // the last good news
                wanted = stocks.news().stream().filter(n -> n.good && world.now - n.time < Economy.DAY).map(n -> n.company).findFirst().orElse(null);
            }
            for (Company c : ALL) { // or what rose or fell most since yesterday
                if (kind >= 0.4 && stocks.isOpen(c) && (wanted == null || (kind < 0.7 ? 1 : -1)
                    * (stocks.change(c, DAY) - stocks.change(wanted, DAY)) > 0)) {
                    wanted = c;
                }
            }
            if (wanted != null) {
                buy(wanted, world.balance() / 2.0);
            }
        }
    }

    /** Mines for half of every day and does something with the money. */
    private static Supplier<Trader> works(Supplier<Trader> trader) {
        return () -> new Trader(100) {
            private final Trader with = trader.get();

            @Override
            void begin() {
                world.careers(Career.MINER, Career.HUNTER);
                with.world = world;
                with.stocks = stocks;
            }

            @Override
            void pass() {
                world.play(Activity.MINE_DEEP, SimWorld.DAY / 2);
                world.sellAll();
                world.rest(Math.max(0.1, SimWorld.DAY - world.now % Economy.DAY / 1200.0));
            }

            @Override
            void trade() {
                with.trade();
                trades = with.trades;
                fees = with.fees;
            }
        };
    }

    private static final Map<String, Map<String, double[]>> WORTH = new HashMap<>();
    private static final List<String> DETAILS = new ArrayList<>();

    private static void run(String name, int worlds, String compared, Supplier<Trader> traders) {
        ConcurrentLinkedQueue<Trader> all = new ConcurrentLinkedQueue<>();
        Simulator.print(Simulator.run(name, worlds, () -> {
            Trader trader = traders.get();
            all.add(trader);
            return trader;
        }));
        Map<String, double[]> own = new HashMap<>();
        all.forEach(t -> own.put(t.key, t.worth));
        WORTH.put(name, own);
        StringBuilder line = new StringBuilder("| " + name + " |");
        for (int i = 0; i < Simulator.DAYS.length; i++) {
            int mark = i;
            TraderStats.Mean mean = new TraderStats.Mean();
            TraderStats.Mean more = new TraderStats.Mean();
            own.forEach((key, worth) -> {
                mean.add(worth[mark], 1);
                if (compared != null) {
                    more.add(worth[mark] - WORTH.get(compared).get(key)[mark], 1);
                }
            });
            double won = own.values().stream().filter(w -> w[mark] > 1).count() / (double) own.size();
            line.append(String.format(Locale.ROOT, " %.3g +- %.2g; %.0f%% |", mean.value(), mean.error(), won * 100));
            if (compared != null && i > 0) {
                line.append(String.format(Locale.ROOT, " %+.3f +- %.2g |", more.value(), more.error()));
            } else if (i > 0) {
                line.append(" |");
            }
        }
        TraderStats.Mean gained = new TraderStats.Mean();
        TraderStats.Mean lost = new TraderStats.Mean();
        all.forEach(t -> gained.add(t.gained, t.counted));
        all.forEach(t -> lost.add(t.lost, t.counted));
        double[] halved = all.stream().mapToDouble(t -> t.halved < 0 ? Double.MAX_VALUE : t.halved).sorted().toArray();
        double half = halved[halved.length / 2];
        long days = Simulator.DAYS[Simulator.DAYS.length - 1];
        DETAILS.add(line.append(String.format(Locale.ROOT, " %s | %.2f | %s | %s |", half == Double.MAX_VALUE ? "never" : String.format(Locale.ROOT, "%.1f", half),
            all.stream().mapToInt(t -> t.trades).average().orElse(0) / days,
            Simulator.format(all.stream().mapToDouble(t -> t.fees).average().orElse(0) / 100),
            name.startsWith("Works") ? "" : String.format(Locale.ROOT, "%+.3f +- %.3f, fees -%.3f", 100 * DAY * gained.value(), 100 * DAY * gained.error(),
                100 * DAY * lost.value()))).toString());
    }

    private static void group(String title, Runnable runs) {
        System.out.println("\n" + title + "\n");
        Simulator.header();
        DETAILS.clear();
        runs.run();
        System.out.println("\n| Strategy | Day 10: average x start, +- error; worlds with a profit | Day 100 | more than keeping | Day 1,000 | more than keeping | Half is gone on day (middle) | Trades a day | Fees paid | Average gain of a day before fees, in % |");
        System.out.println("| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |");
        DETAILS.forEach(System.out::println);
    }

    public static void main(String[] args) {
        int worlds = args.length > 0 ? Integer.parseInt(args[0]) : 100;
        long rich = 100_000;
        String keep = "Keeps all nine";
        System.out.printf(Locale.ROOT, "Growth without fees and bankruptcies: x %.3f, x %.3f, x %.3f%n", Arrays.stream(Simulator.DAYS)
            .mapToObj(d -> (Object) Math.exp(TraderStats.constant("GROWTH") * d)).toArray());
        if (args.length > 1) { // only whether it helps to stay away from bankruptcies, in many worlds
            group("Start with $100,000", () -> {
                run("Nine equal parts, ruin ignored", worlds, null, () -> new Careful(rich, 0, 0, 0.5));
                run("Nine equal parts, nothing close to ruin", worlds, "Nine equal parts, ruin ignored", () -> new Careful(rich, 2, 4, 0.5));
                run(keep, worlds, "Nine equal parts, ruin ignored", () -> new Keeps(rich, ALL));
            });
            return;
        }
        group("Start with $100,000", () -> {
            run(keep, worlds, null, () -> new Keeps(rich, ALL));
            run("Keeps only Villager Bank", worlds, keep, () -> new Keeps(rich, Company.BANK));
            run("Keeps only Creeper Chemicals", worlds, keep, () -> new Keeps(rich, Company.CREEPER));
            run("Nine equal parts, nothing close to ruin", worlds, keep, () -> new Careful(rich, 2, 4, 0.5));
            run("Nine equal parts, ruin ignored", worlds, keep, () -> new Careful(rich, 0, 0, 0.5));
            run("Trend: buys after +15% in 3 days", worlds, keep, () -> new Pattern(rich, 3 * DAY, 0.15, -0.1));
            run("Trend: buys after +5% in a day", worlds, keep, () -> new Pattern(rich, DAY, 0.05, -0.03));
            run("Dips: buys after -15% in 3 days", worlds, keep, () -> new Pattern(rich, 3 * DAY, -0.15, 0.1));
            run("Dips: buys after -5% in a day", worlds, keep, () -> new Pattern(rich, DAY, -0.05, 0.03));
            run("Bad news, keeps 3 days", worlds, keep, () -> new Event(rich, 3 * DAY, (t, c) -> t.news(c) < 0));
            run("Good news, keeps 3 days", worlds, keep, () -> new Event(rich, 3 * DAY, (t, c) -> t.news(c) > 0));
            run("Splits, keeps 10 days", worlds, keep, () -> new Event(rich, 10 * DAY, (t, c) -> t.isAfter(c, "makes ")));
            run("New companies, keeps 10 days", worlds, keep, () -> new Event(rich, 10 * DAY, (t, c) -> t.isAfter(c, "is back")));
            run("Dividend hunter", worlds, keep, () -> new Dividends(rich));
            run("Bankruptcy bargains", worlds, keep, () -> new Bargain(rich));
            run("Many small trades, 2% every step", worlds, keep, () -> new Switches(rich, DAY, 0.02));
            run("All in one, new every 10 days", worlds, keep, () -> new Switches(rich, 10 * DAY, 1));
            run("All in one, new every day", worlds, keep, () -> new Switches(rich, DAY, 1));
            run("All in one, new every step", worlds, keep, () -> new Switches(rich, 1, 1));
            run("Typical day trader, 6 looks a day", worlds, keep, () -> new Typical(rich, 6, 0.05, 0.1));
            run("Patient trader, 1 look a day", worlds, keep, () -> new Typical(rich, 1, 0.2, 0.2));
        });
        for (long little : new long[] {1000, 100}) {
            group("Start with $" + little, () -> {
                run(keep, worlds, null, () -> new Keeps(little, ALL));
                run("Nine equal parts, nothing close to ruin", worlds, keep, () -> new Careful(little, 2, 4, 0.5));
                run("Dips: buys after -5% in a day", worlds, keep, () -> new Pattern(little, DAY, -0.05, 0.03));
                run("Dividend hunter", worlds, keep, () -> new Dividends(little));
                run("All in one, new every day", worlds, keep, () -> new Switches(little, DAY, 1));
                run("Typical day trader, 6 looks a day", worlds, keep, () -> new Typical(little, 6, 0.05, 0.1));
                run("Patient trader, 1 look a day", worlds, keep, () -> new Typical(little, 1, 0.2, 0.2));
            });
        }
        group("Starts with $100 and mines for half of every day", () -> {
            String cash = "Works, keeps the cash";
            int few = Math.min(worlds, 40); // mining itself is almost the same in every world
            run(cash, few, null, works(() -> new Event(0, 0, (t, c) -> false)));
            run("Works, typical day trader", few, cash, works(() -> new Typical(0, 6, 0.05, 0.1)));
            run("Works, patient trader", few, cash, works(() -> new Typical(0, 1, 0.2, 0.2)));
            run("Works, nine equal parts", few, cash, works(() -> new Careful(0, 2, 4, 0.5)));
        });
        TraderStats.trades(5_000_000, 40, 1000);
        TraderStats.window(7_000_000, 400);
        TraderStats.jumps(6_000_000, 1200);
        System.out.println("\nTraderStats prints what was looked for to predict prices.");
    }
}
