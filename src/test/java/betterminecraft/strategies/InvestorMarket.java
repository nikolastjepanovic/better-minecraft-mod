package betterminecraft.strategies;

import betterminecraft.economy.Economy;
import betterminecraft.economy.Exchange;
import betterminecraft.economy.Exchange.Company;
import betterminecraft.economy.SimMoney;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Locale;
import java.util.UUID;
import java.util.stream.IntStream;

/**
 * What the shares themselves do, without fees and without a strategy, in many more worlds than the other table. In every
 * world one owner per company always has shares of it. What the owner has a day later, with dividends, is the result.
 */
final class InvestorMarket {
    static final int DAYS = 1000;
    private static final int[] MARKS = {10, 100, 1000};
    private static final Company[] ALL = Company.values();
    /** Prices as a part of the price at which the company started. */
    private static final double[] LEVELS = {0.05, 0.07, 0.1, 0.2, 0.5, 1, 3, 100};

    private static final class World {
        /** By company, and all of them together as the last one. */
        final double[] daily = new double[ALL.length + 1];
        final int[] days = new int[ALL.length + 1];
        final int[] ruins = new int[ALL.length];
        final int[] splits = new int[ALL.length];
        /** What a dollar becomes with dividends put back in, without fees. By company, then by mark. */
        final double[][] dollar = new double[ALL.length + 1][MARKS.length];
        final double[] byLevel = new double[LEVELS.length];
        final int[] daysByLevel = new int[LEVELS.length];
        double paidOut;
    }

    private final World[] worlds;

    InvestorMarket(int count) {
        worlds = new World[count];
        IntStream.range(0, count).parallel().forEach(i -> worlds[i] = run(1_000_003L * (i + 1)));
    }

    private static World run(long seed) {
        try {
            Path folder = Files.createTempDirectory("bmm-market");
            Economy economy = SimMoney.economy(folder, seed);
            Files.delete(folder.resolve("economy"));
            Files.delete(folder);
            Exchange exchange = SimMoney.exchange(seed);
            exchange.tick(0, economy);
            World world = new World();
            UUID[] owners = new UUID[ALL.length];
            double[] dollar = new double[ALL.length + 1];
            Arrays.fill(dollar, 1);
            for (int c = 0; c < ALL.length; c++) {
                owners[c] = new UUID(0, c + 1);
            }
            int mark = 0;
            for (int day = 1; day <= DAYS; day++) {
                long[] value = new long[ALL.length];
                long[] cash = new long[ALL.length];
                int[] shares = new int[ALL.length];
                for (int c = 0; c < ALL.length; c++) {
                    int has = exchange.shares(owners[c], ALL[c]);
                    if (has > 4000) { // after a split
                        exchange.sell(economy, owners[c], ALL[c], has - 1000);
                    } else if (has == 0 && exchange.isOpen(ALL[c])) {
                        economy.earn(owners[c], exchange.cost(ALL[c], 1000), "Test", "paper");
                        exchange.buy(economy, owners[c], ALL[c], 1000);
                    }
                    shares[c] = exchange.shares(owners[c], ALL[c]);
                    value[c] = shares[c] * exchange.price(ALL[c]);
                    cash[c] = economy.balance(owners[c]);
                }
                for (long now = (day - 1) * Economy.DAY + Exchange.STEP; now <= day * Economy.DAY; now += Exchange.STEP) {
                    exchange.tick(now, economy);
                }
                double sum = 0;
                int open = 0;
                for (int c = 0; c < ALL.length; c++) {
                    if (value[c] == 0) {
                        continue; // closed
                    }
                    int has = exchange.shares(owners[c], ALL[c]);
                    long dividend = economy.balance(owners[c]) - cash[c];
                    double gain = (has * exchange.price(ALL[c]) + dividend) / (double) value[c] - 1;
                    world.ruins[c] += has == 0 ? 1 : 0;
                    world.splits[c] += has > shares[c] ? 1 : 0;
                    world.daily[c] += gain;
                    world.days[c]++;
                    world.paidOut += dividend / (double) value[c];
                    dollar[c] *= 1 + gain;
                    int level = 0;
                    while (value[c] / (double) shares[c] >= LEVELS[level] * ALL[c].start) {
                        level++;
                    }
                    world.byLevel[level] += gain;
                    world.daysByLevel[level]++;
                    sum += gain;
                    open++;
                }
                world.daily[ALL.length] += sum / open;
                world.days[ALL.length]++;
                dollar[ALL.length] *= 1 + sum / open;
                if (day == MARKS[mark]) {
                    for (int c = 0; c <= ALL.length; c++) {
                        world.dollar[c][mark] = dollar[c];
                    }
                    mark++;
                }
            }
            return world;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** The average and its standard error. */
    static double[] mean(double[] values) {
        double mean = Arrays.stream(values).average().orElse(0);
        double squares = Arrays.stream(values).map(v -> (v - mean) * (v - mean)).sum();
        return new double[] {mean, Math.sqrt(squares / (values.length - 1) / values.length)};
    }

    static String with(double[] mean, double factor, int digits) {
        return String.format(Locale.ROOT, "%." + digits + "f +- %." + digits + "f", mean[0] * factor, mean[1] * factor);
    }

    private double[] of(java.util.function.ToDoubleFunction<World> what) {
        return Arrays.stream(worlds).mapToDouble(what).toArray();
    }

    void print() {
        System.out.println("## The shares themselves, no fees, " + worlds.length + " worlds of " + DAYS + " days");
        System.out.println("Growth is the average change of a day with dividends, in % (+- standard error). \"A dollar\" is one that is put in on day 0 and left there with its dividends.");
        System.out.println();
        System.out.println("| Company | Growth per day, money the same every day | Bankruptcies in 1,000 days | Bankrupt at least once | Splits | A dollar after 1,000 days: average | middle | below $1 | nothing left |");
        System.out.println("| --- | --- | --- | --- | --- | --- | --- | --- | --- |");
        for (int c = 0; c <= ALL.length; c++) {
            int i = c;
            double[] ends = of(w -> w.dollar[i][MARKS.length - 1]);
            double[] sorted = ends.clone();
            Arrays.sort(sorted);
            boolean single = c < ALL.length;
            System.out.printf(Locale.ROOT, "| %s | %s | %s | %s | %s | %s | %.2f | %.0f%% | %.0f%% |%n", single ? ALL[c].sign : "All, equal every day",
                with(mean(of(w -> w.daily[i] / w.days[i])), 100, 3),
                single ? with(mean(of(w -> w.ruins[i])), 1, 2) : "", single ? share(of(w -> w.ruins[i] > 0 ? 1 : 0)) : "",
                single ? with(mean(of(w -> w.splits[i])), 1, 2) : "",
                with(mean(ends), 1, 2), sorted[sorted.length / 2], 100 * Arrays.stream(ends).filter(e -> e < 1).count() / (double) ends.length,
                100 * Arrays.stream(ends).filter(e -> e == 0).count() / (double) ends.length);
        }
        System.out.println();
        System.out.println("| Price of a share today, as a part of the first price | Days seen | Growth on the next day in % |");
        System.out.println("| --- | --- | --- |");
        for (int level = 0; level < LEVELS.length; level++) {
            int l = level;
            // The error of a ratio: from what every world adds beyond the common average
            double sum = Arrays.stream(of(w -> w.byLevel[l])).sum();
            double days = Arrays.stream(of(w -> w.daysByLevel[l])).sum();
            double all = sum / days;
            double error = Math.sqrt(Arrays.stream(of(w -> Math.pow(w.byLevel[l] - all * w.daysByLevel[l], 2))).sum()) / days;
            System.out.printf(Locale.ROOT, "| %s | %,.0f | %s |%n", level == 0 ? "below " + LEVELS[0]
                : level == LEVELS.length - 1 ? "above " + LEVELS[level - 1] : LEVELS[level - 1] + " to " + LEVELS[level], days,
                with(new double[] {all, error}, 100, 3));
        }
        System.out.println();
        double days = Arrays.stream(of(w -> Arrays.stream(w.days).limit(ALL.length).sum())).sum();
        System.out.printf(Locale.ROOT, "Dividends: %.3f%% of the value on a day, on average.%n", 100 * Arrays.stream(of(w -> w.paidOut)).sum() / days);
    }

    private static String share(double[] yes) {
        return String.format(Locale.ROOT, "%.0f%%", 100 * Arrays.stream(yes).average().orElse(0));
    }
}
