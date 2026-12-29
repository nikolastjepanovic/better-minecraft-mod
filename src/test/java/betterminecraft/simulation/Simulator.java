package betterminecraft.simulation;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Arrays;
import java.util.Locale;
import java.util.function.Supplier;
import java.util.stream.IntStream;

/** Lets a strategy play in many worlds at the same time and adds up how it went. */
public final class Simulator {
    public static final long[] DAYS = {10, 100, 1000};
    /** A fortune, machines included, that lost all but this part of its highest value is ruined. */
    private static final double RUINED = 0.1;

    private Simulator() {
    }

    /** All numbers in dollars, sorted from the worst world to the best. */
    public static final class Result {
        public final String name;
        /** By day, then by world. */
        public final double[][] money;
        /** With what was paid for machines. */
        public final double[][] all;
        public double activeHours;
        public double hours;
        /** Shares of all worlds. */
        public double ruined;
        public double missed;
        public double deaths;
        /** Money that every world began with on top of the usual $100. */
        double granted;

        Result(String name, int marks, int worlds) {
            this.name = name;
            money = new double[marks][worlds];
            all = new double[marks][worlds];
        }

        public double median(int mark) {
            return money[mark][money[mark].length / 2];
        }

        public double mean(int mark) {
            return Arrays.stream(money[mark]).average().orElse(0);
        }

        /** Dollars for every hour in which somebody did something, in the middle world. */
        public double perActiveHour() {
            return activeHours == 0 ? 0 : (all[all.length - 1][all[0].length / 2] - granted) / activeHours;
        }

        public double perHour() {
            return (all[all.length - 1][all[0].length / 2] - granted) / hours;
        }
    }

    public static Result run(String name, int worlds, Supplier<Strategy> strategies) {
        return run(name, worlds, DAYS, strategies);
    }

    public static Result run(String name, int worlds, long[] days, Supplier<Strategy> strategies) {
        SimWorld[] done = new SimWorld[worlds];
        IntStream.range(0, worlds).parallel().forEach(i -> {
            try {
                Strategy strategy = strategies.get();
                SimWorld world = new SimWorld(i + 1, days, strategy);
                done[i] = world;
                while (true) {
                    long before = world.now;
                    strategy.play(world);
                    if (world.now == before) {
                        world.rest(SimWorld.DAY);
                    }
                }
            } catch (SimWorld.End end) {
                // the last day is over
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        });
        Result result = new Result(name, days.length, worlds);
        for (int mark = 0; mark < days.length; mark++) {
            for (int i = 0; i < worlds; i++) {
                result.money[mark][i] = done[i].wealth[mark] / 100.0;
                result.all[mark][i] = (done[i].wealth[mark] + done[i].machines[mark]) / 100.0;
            }
            Arrays.sort(result.money[mark]);
            Arrays.sort(result.all[mark]);
        }
        for (SimWorld world : done) {
            result.activeHours += world.active / 60 / worlds;
            result.hours += world.minutes / 60 / worlds;
            result.ruined += world.low < RUINED ? 1.0 / worlds : 0;
            result.granted += world.granted / 100.0 / worlds;
            result.missed += world.missed > 0 ? 1.0 / worlds : 0;
            result.deaths += world.deaths / (double) worlds;
        }
        return result;
    }

    /** The heads of the table that {@link #print} fills. */
    public static void header() {
        System.out.println("| Strategy | Day 10: middle (worst to best) | Day 100 | Day 1,000 | Machines | $ per hour of play | $ per hour | Active | Ruined | Missed a loan |");
        System.out.println("| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |");
    }

    public static Result print(Result r) {
        StringBuilder line = new StringBuilder("| " + r.name + " |");
        for (double[] money : r.money) {
            line.append(' ').append(format(money[money.length / 2])).append(" (").append(format(money[0])).append(" to ")
                .append(format(money[money.length - 1])).append(") |");
        }
        int last = r.all.length - 1;
        line.append(' ').append(format(r.all[last][r.all[last].length / 2] - r.median(last))).append(" | ")
            .append(r.activeHours < 0.5 ? "no play" : format(r.perActiveHour())).append(" | ").append(format(r.perHour())).append(" | ")
            .append(String.format(Locale.ROOT, "%.0f%% | %.1f%% | %.1f%% |", 100 * r.activeHours / r.hours, 100 * r.ruined, 100 * r.missed));
        System.out.println(line);
        return r;
    }

    public static String format(double dollars) {
        double size = Math.abs(dollars);
        return (dollars < 0 ? "-$" : "$") + (size >= 1e9 ? String.format(Locale.ROOT, "%.2fB", size / 1e9)
            : size >= 1e6 ? String.format(Locale.ROOT, "%.2fM", size / 1e6)
            : size >= 1e4 ? String.format(Locale.ROOT, "%.0fk", size / 1e3) : String.format(Locale.ROOT, "%,.0f", size));
    }
}
