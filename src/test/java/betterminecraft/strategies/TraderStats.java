package betterminecraft.strategies;

import betterminecraft.economy.Economy;
import betterminecraft.economy.Exchange;
import betterminecraft.economy.Exchange.Company;
import betterminecraft.economy.SimMoney;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

/** Looks for anything a player can see that says where the price of a share goes next. */
public final class TraderStats {
    static final int[] AHEAD = {1, 3, 24, 72, 240};
    private static final int DAY = Exchange.STEPS_PER_DAY;
    private static final Company[] ALL = Company.values();
    /** Shares below this multiple of the price of a bankruptcy are looked at on their own, because they lose all the time. */
    private static final double SAFE = 4;

    private TraderStats() {
    }

    /** A constant of the exchange that is not public. */
    static double constant(String name) {
        try {
            java.lang.reflect.Field field = Exchange.class.getDeclaredField(name);
            field.setAccessible(true);
            return ((Number) field.get(null)).doubleValue();
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("The exchange has no " + name + " any more", e);
        }
    }

    static Economy economy(long seed) throws IOException {
        Path folder = Files.createTempDirectory("bmm-trader");
        Economy economy = SimMoney.economy(folder, seed);
        Files.delete(folder.resolve("economy"));
        Files.delete(folder);
        return economy;
    }

    /** What happened in one world to somebody who holds shares of every company, by company and step. */
    static final class Market {
        final int steps;
        final long[][] price;
        /** The logarithm of what a share with all its dividends became. Goes on from the same value after a bankruptcy. */
        final double[][] total;
        /** The step of the next bankruptcy after this one. */
        final int[][] ruin;
        /** The last step with ordinary news, with splits, with the opening of a new company. */
        final int[][] good;
        final int[][] bad;
        final int[][] split;
        final int[][] back;
        final double[] swing = new double[ALL.length];

        Market(long seed, int days) {
            steps = days * DAY;
            price = new long[ALL.length][steps];
            total = new double[ALL.length][steps];
            ruin = new int[ALL.length][steps];
            good = new int[ALL.length][steps];
            bad = new int[ALL.length][steps];
            split = new int[ALL.length][steps];
            back = new int[ALL.length][steps];
            try {
                run(seed);
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }

        private void run(long seed) throws IOException {
            Economy economy = economy(seed);
            Exchange exchange = SimMoney.exchange(seed);
            int never = -1_000_000;
            for (int t = 0; t < steps; t++) {
                long now = t * (long) Exchange.STEP;
                long[] cash = new long[ALL.length];
                int[] had = new int[ALL.length];
                for (int c = 0; c < ALL.length; c++) {
                    cash[c] = economy.balance(new UUID(7, c));
                    had[c] = exchange.shares(new UUID(7, c), ALL[c]);
                }
                exchange.tick(now, economy);
                List<Exchange.News> news = exchange.news();
                for (int c = 0; c < ALL.length; c++) {
                    UUID owner = new UUID(7, c);
                    price[c][t] = exchange.price(ALL[c]);
                    int has = exchange.shares(owner, ALL[c]);
                    boolean opens = t > 0 && price[c][t] > 0 && price[c][t - 1] == 0;
                    double before = t == 0 ? 0 : total[c][t - 1];
                    double factor = had[c] == 0 || has == 0 ? 1
                        : (price[c][t] * (double) has + economy.balance(owner) - cash[c]) / (price[c][t - 1] * (double) had[c]);
                    total[c][t] = before + Math.log(factor);
                    split[c][t] = has > had[c] && had[c] > 0 ? t : t == 0 ? never : split[c][t - 1];
                    back[c][t] = opens ? t : t == 0 ? never : back[c][t - 1];
                    good[c][t] = t == 0 ? never : good[c][t - 1];
                    bad[c][t] = t == 0 ? never : bad[c][t - 1];
                    for (Exchange.News item : news) {
                        if (item.time == now && item.company == ALL[c] && price[c][t] > 0 && !opens && split[c][t] != t && t > 0) {
                            (item.good ? good : bad)[c][t] = t;
                        }
                    }
                    if (price[c][t] > 0 && has == 0) {
                        economy.earn(owner, exchange.cost(ALL[c], 1000), "Test", "paper");
                        exchange.buy(economy, owner, ALL[c], 1000);
                    } else if (has > 4000) { // so that a split never meets the limit
                        exchange.sell(economy, owner, ALL[c], has - 1000);
                    }
                }
            }
            for (int c = 0; c < ALL.length; c++) {
                double sum = 0;
                int next = Integer.MAX_VALUE;
                for (int t = steps - 1; t >= 0; t--) {
                    ruin[c][t] = next;
                    next = price[c][t] == 0 && t > 0 && price[c][t - 1] > 0 ? t : next;
                    sum += t == 0 ? 0 : square(total[c][t] - total[c][t - 1]);
                }
                swing[c] = Math.sqrt(sum / steps);
            }
        }

        /** What somebody gains who buys now and sells so many steps later, without fees. */
        double gain(int c, int t, int ahead) {
            return ruin[c][t] <= t + ahead ? -1 : Math.exp(total[c][t + ahead] - total[c][t]) - 1;
        }

        /** The change over the last steps, in units of what is usual for this company. */
        double before(int c, int t, int steps) {
            return (total[c][t] - total[c][t - steps]) / (swing[c] * Math.sqrt(steps));
        }

        double market(int without, int t, int steps) {
            double sum = 0;
            for (int c = 0; c < ALL.length; c++) {
                sum += c == without ? 0 : before(c, t, steps);
            }
            return sum / (ALL.length - 1);
        }
    }

    static double square(double x) {
        return x * x;
    }

    /** Averages with an error that allows for the fact that moments in the same world belong together. */
    static final class Mean {
        private final List<double[]> worlds = new ArrayList<>();

        synchronized void add(double sum, double count) {
            worlds.add(new double[] {sum, count});
        }

        double count() {
            return worlds.stream().mapToDouble(w -> w[1]).sum();
        }

        double value() {
            return worlds.stream().mapToDouble(w -> w[0]).sum() / count();
        }

        double error() {
            double mean = value();
            return Math.sqrt(worlds.stream().mapToDouble(w -> square(w[0] - mean * w[1])).sum()) / count();
        }

        double z() {
            return value() / error();
        }
    }

    private interface When {
        boolean is(Market m, int c, int t);
    }

    private static Map<String, When> conditions() {
        Map<String, When> all = new LinkedHashMap<>();
        all.put("any moment", (m, c, t) -> true);
        all.put("not close to bankruptcy", (m, c, t) -> true);
        all.put("good news just now", (m, c, t) -> m.good[c][t] == t);
        all.put("bad news just now", (m, c, t) -> m.bad[c][t] == t);
        all.put("good news 1-6 steps ago", (m, c, t) -> t - m.good[c][t] >= 1 && t - m.good[c][t] <= 6);
        all.put("bad news 1-6 steps ago", (m, c, t) -> t - m.bad[c][t] >= 1 && t - m.bad[c][t] <= 6);
        all.put("good news 7-24 steps ago", (m, c, t) -> t - m.good[c][t] >= 7 && t - m.good[c][t] <= 24);
        all.put("bad news 7-24 steps ago", (m, c, t) -> t - m.bad[c][t] >= 7 && t - m.bad[c][t] <= 24);
        all.put("no news for 10 days", (m, c, t) -> t - Math.max(m.good[c][t], m.bad[c][t]) > 240);
        for (int k : AHEAD) {
            all.put("rose much over " + k, (m, c, t) -> t >= k && m.before(c, t, k) > 1.5);
            all.put("fell much over " + k, (m, c, t) -> t >= k && m.before(c, t, k) < -1.5);
            all.put("the others rose over " + k, (m, c, t) -> t >= k && m.market(c, t, k) > 0.6);
            all.put("the others fell over " + k, (m, c, t) -> t >= k && m.market(c, t, k) < -0.6);
        }
        int dividend = (int) constant("DIVIDEND_DAYS") * DAY;
        all.put("1 step before a dividend", (m, c, t) -> (t + 1) % dividend == 0);
        all.put("right after a dividend", (m, c, t) -> t > 0 && t % dividend == 0);
        all.put("0-6 steps after a split", (m, c, t) -> t - m.split[c][t] <= 6);
        all.put("7-240 steps after a split", (m, c, t) -> t - m.split[c][t] >= 7 && t - m.split[c][t] <= 240);
        all.put("a new company opens", (m, c, t) -> m.back[c][t] == t);
        all.put("1-72 steps after that", (m, c, t) -> t - m.back[c][t] >= 1 && t - m.back[c][t] <= 72);
        double[] near = {1, 1.1, 1.25, 1.5, 2, 4, 8};
        for (int i = 1; i < near.length; i++) {
            double low = near[i - 1] * constant("RUIN");
            double high = near[i] * constant("RUIN");
            all.put(String.format(Locale.ROOT, "price %.2f-%.2f x the limit", near[i - 1], near[i]),
                (m, c, t) -> m.price[c][t] >= low * ALL[c].start && m.price[c][t] < high * ALL[c].start);
        }
        all.put("under $1", (m, c, t) -> m.price[c][t] < 100);
        all.put("under $1, just fell", (m, c, t) -> t > 0 && m.price[c][t] < 100 && m.price[c][t] < m.price[c][t - 1]);
        all.put("under $1, just rose", (m, c, t) -> t > 0 && m.price[c][t] < 100 && m.price[c][t] > m.price[c][t - 1] && m.price[c][t - 1] > 0);
        all.put("under $1, did not move", (m, c, t) -> t > 0 && m.price[c][t] < 100 && m.price[c][t] == m.price[c][t - 1]);
        all.put("$1 to $4", (m, c, t) -> m.price[c][t] >= 100 && m.price[c][t] < 400);
        all.put("day 1 of a world", (m, c, t) -> t < DAY);
        all.put("days 2-10 of a world", (m, c, t) -> t >= DAY && t < 10 * DAY);
        for (int hour = 0; hour < DAY; hour++) {
            int h = hour;
            all.put("time of the day: " + hour, (m, c, t) -> t % DAY == h);
        }
        return all;
    }

    /** The gain after every condition, less what all moments together bring. */
    static Map<String, Mean[]> look(long firstSeed, int worlds, int days) {
        Map<String, When> conditions = conditions();
        Map<String, Mean[]> found = new LinkedHashMap<>();
        conditions.keySet().forEach(name -> found.put(name, IntStream.range(0, AHEAD.length).mapToObj(i -> new Mean()).toArray(Mean[]::new)));
        double growth = constant("GROWTH") / DAY;
        double safe = SAFE * constant("RUIN");
        IntStream.range(0, worlds).parallel().forEach(world -> {
            Market m = new Market(firstSeed + world, days);
            conditions.forEach((name, when) -> {
                boolean nearRuin = name.startsWith("any") || name.startsWith("price") || name.startsWith("under") || name.startsWith("$");
                double[] sum = new double[AHEAD.length];
                double[] count = new double[AHEAD.length];
                for (int c = 0; c < ALL.length; c++) {
                    for (int t = 0; t < m.steps; t++) {
                        if (m.price[c][t] > (nearRuin ? 0 : safe * ALL[c].start) && when.is(m, c, t)) {
                            for (int i = 0; i < AHEAD.length && t + AHEAD[i] < m.steps; i++) {
                                sum[i] += m.gain(c, t, AHEAD[i]) - Math.expm1(growth * AHEAD[i]);
                                count[i]++;
                            }
                        }
                    }
                }
                for (int i = 0; i < AHEAD.length; i++) {
                    found.get(name)[i].add(sum[i], count[i]);
                }
            });
        });
        return found;
    }

    /** Correlations of the next change with changes before it, in the same company and in others. */
    static Map<String, Mean> correlate(long firstSeed, int worlds, int days) {
        Map<String, Mean> found = new java.util.concurrent.ConcurrentSkipListMap<>();
        IntStream.range(0, worlds).parallel().forEach(world -> {
            Market m = new Market(firstSeed + world, days);
            for (int before : AHEAD) {
                for (int ahead : AHEAD) {
                    double own = 0;
                    double others = 0;
                    double n = 0;
                    for (int c = 0; c < ALL.length; c++) {
                        for (int t = before; t + ahead < m.steps; t += ahead) {
                            if (m.price[c][t] > 0 && m.price[c][t - before] > 0 && m.ruin[c][t] > t + ahead) {
                                double next = clip((m.total[c][t + ahead] - m.total[c][t]) / (m.swing[c] * Math.sqrt(ahead)));
                                own += next * clip(m.before(c, t, before));
                                others += next * m.market(c, t, before);
                                n++;
                            }
                        }
                    }
                    String name = String.format("%03d steps before, %03d after", before, ahead);
                    found.computeIfAbsent("own change, " + name, x -> new Mean()).add(own, n);
                    found.computeIfAbsent("the others, " + name, x -> new Mean()).add(others, n);
                }
            }
            for (int a = 0; a < ALL.length; a++) {
                for (int b = 0; b < ALL.length; b++) {
                    double sum = 0;
                    for (int t = 1; t + 1 < m.steps; t++) {
                        sum += clip(m.before(a, t, 1)) * clip(m.before(b, t + 1, 1));
                    }
                    found.computeIfAbsent("pair " + ALL[a].sign + " then " + ALL[b].sign, x -> new Mean()).add(sum, m.steps);
                }
            }
        });
        return found;
    }

    private static double clip(double x) {
        return Math.max(-5, Math.min(5, x));
    }

    /** How often a single trade wins after both fees, and how much of the money is left on average. */
    static void trades(long firstSeed, int worlds, int days) {
        int[] ahead = {1, 6, DAY, 3 * DAY, 10 * DAY, 30 * DAY, 100 * DAY};
        System.out.println("\n| Company | Swing of a day | " + Arrays.stream(ahead).mapToObj(h -> h < DAY ? h + " step" + (h == 1 ? "" : "s")
            : h / DAY + " day" + (h == DAY ? "" : "s")).collect(Collectors.joining(" | ")) + " | Bankrupt in 100 days |");
        System.out.println("| --- | --- |" + " --- |".repeat(ahead.length + 1));
        double[][] won = new double[ALL.length][ahead.length];
        double[][] tried = new double[ALL.length][ahead.length];
        double[] ruined = new double[ALL.length];
        double[] swing = new double[ALL.length];
        List<Market> markets = IntStream.range(0, worlds).parallel().mapToObj(w -> new Market(firstSeed + w, days)).collect(Collectors.toList());
        double fee = square(1 - Exchange.FEE) / (1 - square(Exchange.FEE));
        for (Market m : markets) {
            for (int c = 0; c < ALL.length; c++) {
                swing[c] += m.swing[c] * Math.sqrt(DAY) / worlds;
                for (int t = 0; t < m.steps; t += 7) {
                    for (int i = 0; i < ahead.length && t + ahead[i] < m.steps && m.price[c][t] > 0; i++) {
                        tried[c][i]++;
                        won[c][i] += (1 + m.gain(c, t, ahead[i])) * fee > 1 ? 1 : 0;
                        ruined[c] += i == ahead.length - 1 && m.ruin[c][t] <= t + ahead[i] ? 1 : 0;
                    }
                }
            }
        }
        for (int c = 0; c < ALL.length; c++) {
            StringBuilder line = new StringBuilder(String.format(Locale.ROOT, "| %s | %.1f%% |", ALL[c].title, swing[c] * 100));
            for (int i = 0; i < ahead.length; i++) {
                line.append(String.format(Locale.ROOT, " %.0f%% |", 100 * won[c][i] / tried[c][i]));
            }
            System.out.println(line.append(String.format(Locale.ROOT, " %.1f%% |", 100 * ruined[c] / tried[c][ahead.length - 1])));
        }
    }

    /** What the window calls the profit of somebody who keeps nine equal parts, and what it is with the dividends. */
    static void window(long firstSeed, int worlds) {
        System.out.println("\n| Kept for | Profit in the window | Dividends, which it leaves out | Worlds with a loss in the window but a profit in truth |");
        System.out.println("| --- | --- | --- | --- |");
        for (int days : new int[] {30, 100, 300}) {
            Mean shown = new Mean();
            Mean dividends = new Mean();
            Mean wrong = new Mean();
            IntStream.range(0, worlds).parallel().forEach(w -> {
                try {
                    Economy economy = economy(firstSeed + w);
                    Exchange exchange = SimMoney.exchange(firstSeed + w);
                    UUID player = new UUID(9, 9);
                    exchange.tick(0, economy);
                    economy.earn(player, 1_000_000_00L, "Test", "paper");
                    long before = economy.balance(player);
                    for (Company company : ALL) {
                        exchange.buy(economy, player, company, exchange.affordable(player, company, 10_000_00));
                    }
                    long cash = economy.balance(player);
                    double paid = before - cash;
                    double inWindow = 0;
                    for (long now = 0; now <= days * Economy.DAY; now += Exchange.STEP) {
                        exchange.tick(now, economy);
                    }
                    for (Company company : ALL) {
                        inWindow += exchange.value(player, company) - exchange.paid(player, company);
                    }
                    double all = exchange.value(player) + economy.balance(player) - before;
                    shown.add(inWindow / paid, 1);
                    dividends.add((economy.balance(player) - cash) / paid, 1);
                    wrong.add(inWindow < 0 && all > 0 ? 1 : 0, 1);
                } catch (IOException e) {
                    throw new UncheckedIOException(e);
                }
            });
            System.out.printf(Locale.ROOT, "| %d days | %+.1f%% +- %.1f | %+.1f%% +- %.1f | %.0f%% |%n", days, 100 * shown.value(), 100 * shown.error(),
                100 * dividends.value(), 100 * dividends.error(), 100 * wrong.value());
        }
    }

    /** What shares are worth after the time jumped, compared with somebody for whom it passed. */
    static void jumps(long firstSeed, int worlds) {
        System.out.println("\n| Jump of the time | Gain of nine equal parts | Error | Growth of so many days | Payments of dividends |");
        System.out.println("| --- | --- | --- | --- | --- |");
        for (int days : new int[] {5, 10, 11, 20, 50, 200}) {
            Mean gain = new Mean();
            Mean paid = new Mean();
            IntStream.range(0, worlds).parallel().forEach(w -> {
                try {
                    Economy economy = economy(firstSeed + w);
                    Exchange exchange = SimMoney.exchange(firstSeed + w);
                    UUID player = new UUID(9, 9);
                    exchange.tick(0, economy);
                    double before = 0;
                    economy.earn(player, 10_000_000_00L, "Test", "paper");
                    for (Company company : ALL) {
                        int count = exchange.affordable(player, company, 20_000_00);
                        if (exchange.buy(economy, player, company, count)) {
                            before += count * (double) exchange.price(company);
                        }
                    }
                    long cash = economy.balance(player);
                    long payments = exchange.tick(days * Economy.DAY, economy).stream().filter(n -> n.text.contains("dividends")).count();
                    double after = economy.balance(player) - cash;
                    for (Company company : ALL) {
                        after += exchange.shares(player, company) * (double) exchange.price(company);
                    }
                    gain.add(after / before - 1, 1);
                    paid.add(payments, 1);
                } catch (IOException e) {
                    throw new UncheckedIOException(e);
                }
            });
            System.out.printf(Locale.ROOT, "| %d days | %+.2f%% | %.2f%% | %+.2f%% | %.1f |%n", days, 100 * gain.value(), 100 * gain.error(),
                100 * Math.expm1(constant("GROWTH") * days), paid.value());
        }
    }

    /** Prints everything that was looked for in one set of worlds, and once more in others. */
    static void print(int worlds, int days) {
        Map<String, Mean[]> first = look(1_000_000, worlds, days);
        Map<String, Mean[]> second = look(2_000_000, worlds, days);
        System.out.println("\nGain before fees after a moment like this, less the usual growth, in % (how many errors it is away from 0; the same in fresh worlds).");
        System.out.println("Shares below " + SAFE + " x the price of a bankruptcy are left out, except where the line is about them.");
        System.out.println("\n| Moment | Seen | " + Arrays.stream(AHEAD).mapToObj(h -> h + " step" + (h == 1 ? "" : "s")).collect(Collectors.joining(" | ")) + " |");
        System.out.println("| --- | --- |" + " --- |".repeat(AHEAD.length));
        double[] most = new double[2];
        first.forEach((name, means) -> {
            Mean[] again = second.get(name);
            if (name.startsWith("time of the day")) {
                for (int i = 0; i < 3; i++) {
                    most[0] = Math.max(most[0], Math.abs(means[i].z()));
                    most[1] = Math.max(most[1], Math.abs(again[i].z()));
                }
                return;
            }
            StringBuilder line = new StringBuilder(String.format(Locale.ROOT, "| %s | %.0f |", name, means[0].count()));
            for (int i = 0; i < AHEAD.length; i++) {
                line.append(means[i].count() < 30 ? " |" : String.format(Locale.ROOT, " %+.2f (%+.1f; %+.2f, %+.1f) |", 100 * means[i].value(), means[i].z(),
                    100 * again[i].value(), again[i].z()));
            }
            System.out.println(line);
        });
        System.out.printf(Locale.ROOT, "%nTime of the day: the largest of 72 deviations is %.1f errors, in fresh worlds %.1f (chance alone: about 2.6)%n", most[0], most[1]);

        Map<String, Mean> one = correlate(3_000_000, worlds, days);
        Map<String, Mean> two = correlate(4_000_000, worlds, days);
        System.out.println("\nThe strongest of " + one.size() + " correlations of a change with a later one (chance alone gives about 2.9 errors):");
        new TreeMap<>(one).entrySet().stream().sorted((a, b) -> Double.compare(Math.abs(b.getValue().z()), Math.abs(a.getValue().z()))).limit(8)
            .forEach(e -> System.out.printf(Locale.ROOT, "- %s: %+.4f (%+.1f errors), in fresh worlds %+.4f (%+.1f)%n", e.getKey(), e.getValue().value(), e.getValue().z(),
                two.get(e.getKey()).value(), two.get(e.getKey()).z()));
    }

    public static void main(String[] args) {
        int worlds = args.length > 0 ? Integer.parseInt(args[0]) : 60;
        int days = args.length > 1 ? Integer.parseInt(args[1]) : 1000;
        print(worlds, days);
        trades(5_000_000, Math.min(worlds, 60), days);
        jumps(6_000_000, 20 * worlds);
    }
}
