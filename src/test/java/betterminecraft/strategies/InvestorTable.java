package betterminecraft.strategies;

import betterminecraft.economy.Exchange.Company;
import betterminecraft.simulation.Simulator;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.function.Supplier;

/**
 * How patient investors do on the stock exchange. Prints everything again in one run.
 * Two numbers can follow: worlds for every strategy, and worlds for the shares themselves.
 */
public final class InvestorTable {
    private static final Company[] ALL = Company.values();
    private static final Company[] CALM = {Company.BANK, Company.CARROT, Company.OCEAN, Company.GOLEM};
    private static final List<String> MULTIPLES = new ArrayList<>();
    private static int worlds;

    private InvestorTable() {
    }

    public static void main(String[] args) {
        worlds = args.length > 0 ? Integer.parseInt(args[0]) : 100;
        new InvestorMarket(args.length > 1 ? Integer.parseInt(args[1]) : 1000).print();

        System.out.println();
        System.out.println("## Strategies, " + worlds + " worlds");
        System.out.println("What is put in once counts as money too, also in \"$ per hour\".");
        System.out.println();
        Simulator.header();
        small();
        alone();
        together();
        sizes();
        regular();

        System.out.println();
        System.out.println("## The same as a multiple of what was put in");
        System.out.println("Average with its standard error. Shares count with what selling them brings after the fee.");
        System.out.println();
        System.out.println("| Strategy | Put in until day 1,000 | Day 10: middle, average | Day 100 | Day 1,000 | Worst and best tenth, day 1,000 | Less than put in, day 10 / 100 / 1,000 | Profit per hour: middle, average | Window of the exchange shows a loss, but there is a profit |");
        System.out.println("| --- | --- | --- | --- | --- | --- | --- | --- | --- |");
        MULTIPLES.forEach(System.out::println);
    }

    private static Investor all(long dollars) {
        return new Investor(dollars, ALL);
    }

    private static Investor calm(long dollars) {
        return new Investor(dollars, CALM);
    }

    private static void small() {
        for (Company company : new Company[] {Company.CARROT, Company.OCEAN, Company.CREEPER}) {
            run("$100 in " + company.sign + ", dividends back in", () -> new Investor(100, company).dividends());
        }
        run("$100 in whatever it buys, dividends back in", () -> all(100).dividends());
    }

    private static void alone() {
        for (Company company : ALL) {
            run("$100k in " + company.sign + ", dividends back in", () -> new Investor(100_000, company).dividends());
        }
        run("$100k in VBK, dividends kept as cash", () -> new Investor(100_000, Company.BANK));
        for (Company company : new Company[] {Company.REDSTONE, Company.CREEPER}) {
            run("$100k in " + company.sign + ", and again after every bankruptcy", () -> new Investor(100_000, company).dividends().paysAgain());
        }
    }

    private static void together() {
        run("$100k in all nine, never touched, dividends kept as cash", () -> all(100_000));
        run("$100k in all nine, dividends back in", () -> all(100_000).dividends());
        run("$100k in all nine, dividends back in, buys back", () -> all(100_000).dividends().buysBack());
        for (int days : new int[] {10, 50, 200}) {
            run("$100k in all nine, equal again every " + days + " days, buys back", () -> all(100_000).rebalance(days).dividends().buysBack());
        }
        run("$100k in all nine, equal again every 50 days, does not buy back", () -> all(100_000).rebalance(50).dividends());
        run("$100k in all nine, equal every 50 days, out below 10% of the first price", () -> all(100_000).rebalance(50).dividends().buysBack().leaves(0.1));
        run("$100k in the calm four, never touched, dividends kept as cash", () -> calm(100_000));
        run("$100k in the calm four, dividends back in", () -> calm(100_000).dividends());
        for (int days : new int[] {10, 50, 200}) {
            run("$100k in the calm four, equal again every " + days + " days", () -> calm(100_000).rebalance(days).dividends().buysBack());
        }
    }

    private static void sizes() {
        for (long dollars : new long[] {10_000, 1_000_000, 10_000_000}) {
            String name = Simulator.format(dollars);
            run(name + " in all nine, dividends back in", () -> all(dollars).dividends());
            run(name + " in the calm four, equal again every 200 days", () -> calm(dollars).rebalance(200).dividends().buysBack());
        }
        run("$1M in VBK, dividends back in", () -> new Investor(1_000_000, Company.BANK).dividends());
        run("$1M in OCN, dividends back in", () -> new Investor(1_000_000, Company.OCEAN).dividends());
    }

    private static void regular() {
        run("$570 every day into all nine in turn", () -> all(570).adds(570));
        run("$570 every day into the calm four in turn", () -> calm(570).adds(570));
        run("$5,700 every day into all nine in turn", () -> all(5700).adds(5700));
        run("$5,700 every day into the calm four in turn", () -> calm(5700).adds(5700));
        run("Mines all day, buys no shares", () -> all(100).mines(0));
        run("Mines all day, a tenth into the calm four", () -> calm(100).mines(0.1));
        run("Mines all day, everything into all nine", () -> all(100).mines(1));
        run("Mines all day, everything into the calm four", () -> calm(100).mines(1));
    }

    private static void run(String name, Supplier<Investor> investors) {
        ConcurrentLinkedQueue<Investor> made = new ConcurrentLinkedQueue<>();
        Simulator.Result result = Simulator.print(Simulator.run(name, worlds, () -> {
            Investor investor = investors.get();
            made.add(investor);
            return investor;
        }));
        made.forEach(Investor::finish);
        StringBuilder line = new StringBuilder("| " + name + " | " + Simulator.format(average(made, i -> i.paid(2))) + " |");
        StringBuilder losses = new StringBuilder();
        double[] last = null;
        for (int mark = 0; mark < 3; mark++) {
            int m = mark;
            last = made.stream().mapToDouble(i -> i.worth(m) / i.paid(m)).sorted().toArray();
            line.append(String.format(Locale.ROOT, " %.2f, %s |", last[last.length / 2], InvestorMarket.with(InvestorMarket.mean(last), 1, mark == 0 ? 3 : 2)));
            losses.append(mark == 0 ? "" : " / ").append(Math.round(100.0 * Arrays.stream(last).filter(v -> v < 1).count() / last.length)).append('%');
        }
        double[] profit = made.stream().mapToDouble(i -> (i.worth(2) - i.paid(2)) / result.hours).sorted().toArray();
        double[] mean = InvestorMarket.mean(profit);
        line.append(String.format(Locale.ROOT, " %.2f to %.2f | %s | ", last[last.length / 10], last[last.length - 1 - last.length / 10], losses))
            .append(Simulator.format(profit[profit.length / 2])).append(", ").append(Simulator.format(mean[0])).append(" +- ").append(Simulator.format(mean[1])).append(" | ")
            .append(Math.round(100.0 * made.stream().filter(i -> i.shown() < 0 && i.worth(2) > i.paid(2)).count() / made.size())).append("% |");
        if (result.activeHours == 0) { // a multiple of $100 says nothing about somebody who works
            MULTIPLES.add(line.toString());
        }
    }

    private static double average(Iterable<Investor> made, java.util.function.ToDoubleFunction<Investor> what) {
        double sum = 0;
        int count = 0;
        for (Investor investor : made) {
            sum += what.applyAsDouble(investor);
            count++;
        }
        return sum / count;
    }
}
