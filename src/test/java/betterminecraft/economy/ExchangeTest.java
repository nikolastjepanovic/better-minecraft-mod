package betterminecraft.economy;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import betterminecraft.economy.Exchange.Company;
import java.io.IOException;
import java.nio.file.Path;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ExchangeTest {
    private static final UUID PLAYER = new UUID(1, 2);

    @TempDir
    Path dir;

    private Economy rich(String name, long cents, UUID... players) throws IOException {
        Economy economy = new Economy(dir.resolve(name));
        for (UUID player : players) {
            economy.earn(player, cents - economy.balance(player), "Test", "paper");
        }
        return economy;
    }

    @Test
    void buyingAndSellingCostsTheFeeAndNothingElse() throws IOException {
        Economy economy = rich("a", 100_000_00, PLAYER);
        Exchange exchange = new Exchange(null, 1);
        exchange.tick(0, economy);
        long price = exchange.price(Company.CARROT);
        assertTrue(exchange.buy(economy, PLAYER, Company.CARROT, 100));
        // A hundred shares lift the price by 0.08%, and on average they cost half of that more
        assertEquals(100_000_00 - price * 101.0 * (1 + 50 / 120_000.0), economy.balance(PLAYER), 52); // the price has fractions of a cent
        assertFalse(exchange.sell(economy, PLAYER, Company.CARROT, 101) >= 0, "nobody can sell what is not there");
        assertEquals(0, exchange.sell(economy, PLAYER, Company.CARROT, 100));
        assertEquals(100_000_00 - price * 2 * (1 + 50 / 120_000.0), economy.balance(PLAYER), 4);
        assertEquals(0, exchange.paid(PLAYER, Company.CARROT));
    }

    @Test
    void nobodyCanBuyWithoutMoneyOrMoreThanAllowed() throws IOException {
        Economy economy = rich("a", 1_000_000_000_00L, PLAYER);
        Exchange exchange = new Exchange(null, 1);
        exchange.tick(0, economy);
        assertFalse(exchange.buy(economy, PLAYER, Company.ENDER, Exchange.MOST_SHARES + 1));
        assertFalse(exchange.buy(economy, PLAYER, Company.ENDER, -5));
        assertTrue(exchange.buy(economy, PLAYER, Company.ENDER, Exchange.MOST_SHARES));
        assertEquals(0, exchange.affordable(PLAYER, Company.ENDER, Long.MAX_VALUE / 4));
        UUID poor = new UUID(3, 4);
        int most = exchange.affordable(poor, Company.CREEPER, economy.balance(poor));
        assertFalse(exchange.buy(economy, poor, Company.CREEPER, most + 1));
        assertTrue(exchange.buy(economy, poor, Company.CREEPER, most));
        assertTrue(economy.balance(poor) >= 0);
    }

    @Test
    void everythingIsSaved() throws IOException {
        Economy economy = rich("a", 100_000_00, PLAYER);
        Exchange exchange = new Exchange(dir.resolve("x"), 5);
        exchange.tick(0, economy);
        exchange.buy(economy, PLAYER, Company.BANK, 7);
        exchange.tick(30 * Economy.DAY, economy);
        exchange.save();
        Exchange loaded = new Exchange(dir.resolve("x"));
        assertEquals(7, loaded.shares(PLAYER, Company.BANK));
        assertEquals(exchange.paid(PLAYER, Company.BANK), loaded.paid(PLAYER, Company.BANK));
        assertEquals(exchange.news().size(), loaded.news().size());
        for (long now = 30 * Economy.DAY; now < 40 * Economy.DAY; now += Exchange.STEP) {
            exchange.tick(now, economy);
            loaded.tick(now, economy);
        }
        for (Company company : Company.values()) {
            assertEquals(exchange.price(company), loaded.price(company));
            assertEquals(exchange.past(company), loaded.past(company));
            assertEquals(Exchange.KEPT, exchange.past(company).size());
        }
    }

    @Test
    void buyingLiftsThePriceAndSellingLowersIt() throws IOException {
        for (Company company : Company.values()) {
            Economy economy = rich("push" + company, 1_000_000_000_00L, PLAYER);
            Exchange exchange = new Exchange(null, 1);
            exchange.tick(0, economy);
            long before = exchange.price(company);
            for (int count : new int[] {1, 10, 100, 1000, Exchange.MOST_SHARES}) {
                long cost = exchange.cost(company, count);
                long after = exchange.priceAfter(company, count);
                long balance = economy.balance(PLAYER);
                assertTrue(exchange.buy(economy, PLAYER, company, count));
                assertEquals(cost, balance - economy.balance(PLAYER), "the button says what it costs");
                assertEquals(after, exchange.price(company), "and where the price goes");
                List<Integer> past = exchange.past(company);
                assertEquals(after, (long) past.get(past.size() - 1), "the chart shows it at once");
                double average = cost / 1.01 / count;
                assertTrue(average >= before - 0.5 && average <= after + 0.5 + 1.0 / count, company + ": between the first and the last share, " + average);
                assertTrue(count < 1000 || after > before * 1.004, company + " goes up");
                long proceeds = exchange.proceeds(company, count);
                assertEquals(before, exchange.priceAfter(company, -count), 1);
                assertEquals(proceeds, exchange.value(PLAYER, company));
                balance = economy.balance(PLAYER);
                exchange.sell(economy, PLAYER, company, count);
                assertEquals(proceeds, economy.balance(PLAYER) - balance, "the button says what it brings");
                assertEquals(before, exchange.price(company), "back to where it was");
                assertEquals(cost / 1.01 * 0.99, proceeds, 3, "only the two fees are lost");
            }
        }
        Exchange exchange = new Exchange(null, 1);
        assertEquals(0.01, exchange.push(Company.DEEPSLATE, 1000), 0.0001);
        assertTrue(exchange.push(Company.BANK, 1000) < exchange.push(Company.CREEPER, 1000));
    }

    /** However the trades are cut into pieces: without a change of the price in between, nobody gets more than they paid. */
    @Test
    void noOrderOfTradesEarnsAnything() throws IOException {
        java.util.Random random = new java.util.Random(4);
        for (int round = 0; round < 3000; round++) {
            Company company = Company.values()[round % Company.values().length];
            UUID other = new UUID(9, round);
            Economy economy = rich("order", 10_000_000_00L, PLAYER, other);
            Exchange exchange = new Exchange(null, round);
            exchange.tick(0, economy);
            long before = exchange.price(company);
            for (int i = 0; i < 12; i++) {
                int has = exchange.shares(PLAYER, company);
                if (random.nextBoolean()) {
                    exchange.buy(economy, PLAYER, company, 1 + random.nextInt(Math.max(1, Exchange.MOST_SHARES - has)));
                } else if (has > 0) {
                    exchange.sell(economy, PLAYER, company, 1 + random.nextInt(has));
                }
            }
            if (exchange.shares(PLAYER, company) > 0) {
                exchange.sell(economy, PLAYER, company, exchange.shares(PLAYER, company));
            }
            assertTrue(economy.balance(PLAYER) <= 10_000_000_00L, company + " gives money away");
            assertEquals(before, exchange.price(company), 1);
        }
    }

    /** Whoever has shares from before version 1.17 gets back all that they paid, once, and starts again. */
    @Test
    void oldSharesArePaidBack() throws IOException {
        Path file = dir.resolve("before");
        UUID gained = new UUID(3, 3), late = new UUID(3, 4), none = new UUID(3, 5);
        StringBuilder text = new StringBuilder("seed=5\nstep=2400\n");
        for (Company company : Company.values()) {
            text.append("stock.").append(company.name()).append('=').append((double) company.start).append("@1.0@0@").append(company.start).append('\n');
        }
        java.nio.file.Files.writeString(file, text + "shares." + PLAYER + ".DEEPSLATE=1000@13418450@0\nshares." + PLAYER + ".BANK=10@151500@75\n"
            + "shares." + gained + ".DEEPSLATE=100@500000@0\nshares." + late + ".OCEAN=1@3030\n");
        Economy economy = rich("back", 100_00, PLAYER, gained, late, none);
        Exchange exchange = new Exchange(file);
        for (Company company : Company.values()) {
            assertEquals(0, exchange.shares(PLAYER, company), "as if they never bought any");
            assertEquals(company.start, exchange.price(company), "and the prices stay");
        }
        Economy.Notice notice = exchange.refund(PLAYER, economy);
        assertTrue(notice.text.contains("$135,699.50") && notice.good, notice.text);
        assertEquals(100_00 + 134_184_50 + 1_515_00, economy.balance(PLAYER), "all that they paid, with the fees");
        assertEquals(null, exchange.refund(PLAYER, economy), "only once");
        assertEquals(null, exchange.refund(none, economy));
        exchange.refund(gained, economy);
        assertEquals(100_00 + 120_00 * 99, economy.balance(gained), "nobody loses what they gained");
        // The third one comes much later
        assertTrue(exchange.buy(economy, PLAYER, Company.DEEPSLATE, 500));
        exchange.save();
        Exchange loaded = new Exchange(file);
        assertEquals(500, loaded.shares(PLAYER, Company.DEEPSLATE), "new shares stay");
        assertEquals(null, loaded.refund(PLAYER, economy));
        assertEquals(null, loaded.refund(gained, economy));
        loaded.refund(late, economy);
        assertEquals(100_00 + 30_30, economy.balance(late));
        loaded.save();
        assertEquals(null, new Exchange(file).refund(late, economy));
    }

    /** Many players buy all they can: the price has a limit, and the world can still be read afterwards. */
    @Test
    void manyBuyersCannotBreakTheExchange() throws IOException {
        Economy economy = rich("many", 0);
        Exchange exchange = new Exchange(dir.resolve("many-x"), 8);
        exchange.tick(0, economy);
        for (int i = 0; i < 60; i++) {
            UUID player = new UUID(5, i);
            economy.earn(player, 1_000_000_000_00L, "Test", "paper");
            int count = exchange.affordable(player, Company.CREEPER, economy.balance(player));
            assertEquals(count > 0, exchange.buy(economy, player, Company.CREEPER, count));
        }
        assertTrue(exchange.price(Company.CREEPER) <= 2 * Exchange.SPLIT_AT * Company.CREEPER.start);
        exchange.save();
        Exchange loaded = new Exchange(dir.resolve("many-x"));
        loaded.tick(2 * Exchange.STEP, economy);
        exchange.tick(2 * Exchange.STEP, economy);
        assertEquals(exchange.price(Company.CREEPER), loaded.price(Company.CREEPER));
        double push = loaded.push(Company.CREEPER, 4000);
        assertEquals(0.02, push, 0.001, "four times the shares after a split, and the same push");
        for (int i = 0; i < 60; i++) {
            UUID player = new UUID(5, i);
            loaded.sell(economy, player, Company.CREEPER, loaded.shares(player, Company.CREEPER));
        }
        assertTrue(loaded.price(Company.CREEPER) > 0);
        loaded.save();
        new Exchange(dir.resolve("many-x"));
    }

    /** Dividends, splits and bankruptcies included: 0.15% a day for every company, no more and no less. */
    @Test
    void everyCompanyGrowsAsPromised() {
        int worlds = 160;
        int days = 300;
        double[][] sums = new double[worlds][Company.values().length];
        IntStream.range(0, worlds).parallel().forEach(world -> {
            try {
                Company[] all = Company.values();
                UUID[] owners = IntStream.range(0, all.length).mapToObj(i -> new UUID(7, i)).toArray(UUID[]::new);
                Economy economy = rich("g" + world, 100_000_000_00L, owners);
                Exchange exchange = new Exchange(null, world * 104729L);
                exchange.tick(0, economy);
                for (int day = 1; day <= days; day++) {
                    for (int i = 0; i < all.length; i++) {
                        int has = exchange.shares(owners[i], all[i]);
                        if (exchange.isOpen(all[i]) && has < 1000) {
                            exchange.buy(economy, owners[i], all[i], 1000 - has);
                        }
                    }
                    long[] before = new long[all.length];
                    long[] cash = new long[all.length];
                    for (int i = 0; i < all.length; i++) {
                        before[i] = exchange.price(all[i]) * exchange.shares(owners[i], all[i]);
                        cash[i] = economy.balance(owners[i]);
                    }
                    exchange.tick(day * Economy.DAY, economy);
                    for (int i = 0; i < all.length; i++) {
                        if (before[i] > 0) {
                            long after = exchange.price(all[i]) * exchange.shares(owners[i], all[i]) + economy.balance(owners[i]) - cash[i];
                            sums[world][i] += after / (double) before[i] - 1;
                        }
                    }
                }
            } catch (IOException e) {
                throw new java.io.UncheckedIOException(e);
            }
        });
        double mean = java.util.Arrays.stream(sums).flatMapToDouble(java.util.Arrays::stream).sum() / worlds / days / Company.values().length;
        System.out.printf("Shares grow by %.3f%% a day%n", mean * 100);
        assertEquals(Exchange.GROWTH, mean, 0.0004);
    }

    @Test
    void theRiskIsWhatTheWindowSays() {
        assertEquals("low", Company.BANK.risk());
        assertEquals("medium", Company.DEEPSLATE.risk());
        assertEquals("high", Company.REDSTONE.risk());
        assertEquals("very high", Company.CREEPER.risk());
    }

    /** Five ways to trade, in many worlds. On average none of them earns much more than the companies themselves. */
    @Test
    void noWayOfTradingBeatsTheExchange() throws IOException {
        int worlds = 240;
        int days = 100;
        long money = 1_000_000_00;
        UUID keeps = new UUID(0, 1);
        UUID buysLow = new UUID(0, 2);
        UUID buysHigh = new UUID(0, 3);
        UUID buysBadNews = new UUID(0, 4);
        UUID buysWrecks = new UUID(0, 5);
        UUID[] all = {keeps, buysLow, buysHigh, buysBadNews, buysWrecks};
        double[][] ends = new double[all.length][worlds];
        IntStream.range(0, worlds).parallel().forEach(world -> {
            try {
                Economy economy = rich("w" + world, money, all);
                Exchange exchange = new Exchange(null, world * 7919L);
                exchange.tick(0, economy);
                for (Company company : Company.values()) {
                    exchange.buy(economy, keeps, company, exchange.affordable(keeps, company, money / Company.values().length));
                }
                for (long now = 0; now <= days * Economy.DAY; now += Exchange.STEP) {
                    exchange.tick(now, economy);
                    for (Company company : Company.values()) {
                        double change = exchange.change(company, 3 * Exchange.STEPS_PER_DAY);
                        trade(exchange, economy, buysLow, company, change < -0.15, change > 0.1);
                        trade(exchange, economy, buysHigh, company, change > 0.15, change < -0.1);
                        trade(exchange, economy, buysWrecks, company, exchange.isInDanger(company), !exchange.isInDanger(company));
                        List<Exchange.News> news = exchange.news();
                        boolean fresh = !news.isEmpty() && news.get(0).company == company && now - news.get(0).time < Exchange.STEP;
                        trade(exchange, economy, buysBadNews, company, fresh && !news.get(0).good, fresh && news.get(0).good);
                    }
                }
                for (int i = 0; i < all.length; i++) {
                    ends[i][world] = (economy.balance(all[i]) + exchange.value(all[i])) / (double) money - 1;
                }
            } catch (IOException e) {
                throw new java.io.UncheckedIOException(e);
            }
        });
        for (int i = 0; i < all.length; i++) {
            double mean = java.util.Arrays.stream(ends[i]).average().orElseThrow();
            double[] sorted = ends[i].clone();
            java.util.Arrays.sort(sorted);
            System.out.printf("Way %d: %+.1f%% on average in %d days, worst %+.0f%%, 10%% %+.0f%%, middle %+.0f%%, 90%% %+.0f%%, best %+.0f%%%n", i, mean * 100, days,
                sorted[0] * 100, sorted[worlds / 10] * 100, sorted[worlds / 2] * 100, sorted[worlds * 9 / 10] * 100, sorted[worlds - 1] * 100);
            assertTrue(mean < 0.25, "way " + i + " earns " + mean);
        }
        assertTrue(java.util.Arrays.stream(ends[0]).average().orElseThrow() > 0.05, "keeping shares pays");
    }

    private static void trade(Exchange exchange, Economy economy, UUID player, Company company, boolean buy, boolean sell) {
        if (buy && exchange.shares(player, company) == 0) {
            exchange.buy(economy, player, company, exchange.affordable(player, company, economy.balance(player) / 3));
        } else if (sell && exchange.shares(player, company) > 0) {
            exchange.sell(economy, player, company, exchange.shares(player, company));
        }
    }

    @Test
    void bankruptcyAndSplitsHappenAndAreFair() throws IOException {
        int ruined = 0;
        int split = 0;
        for (int world = 0; world < 40; world++) {
            Economy economy = rich("r" + world, 1_000_000_00, PLAYER);
            Exchange exchange = new Exchange(null, world);
            exchange.tick(0, economy);
            exchange.buy(economy, PLAYER, Company.CREEPER, 1000);
            for (long now = 0; now <= 400 * Economy.DAY; now += Exchange.STEP) {
                int shares = exchange.shares(PLAYER, Company.CREEPER);
                long value = exchange.value(PLAYER, Company.CREEPER);
                long balance = economy.balance(PLAYER);
                exchange.tick(now, economy);
                int left = exchange.shares(PLAYER, Company.CREEPER);
                if (left > shares) {
                    split++;
                    assertEquals(shares * Exchange.SPLIT, left);
                    assertTrue(exchange.value(PLAYER, Company.CREEPER) > value / 2, "a split takes nothing away");
                } else if (left < shares) {
                    ruined++;
                    assertEquals(0, exchange.price(Company.CREEPER));
                    assertTrue(economy.balance(PLAYER) >= balance + shares * 5L, "the owners get what is left");
                    assertTrue(economy.balance(PLAYER) <= balance + shares * (long) (Company.CREEPER.start * Exchange.RUIN + 1), "and no more");
                    assertFalse(exchange.buy(economy, PLAYER, Company.CREEPER, 1), "it is closed");
                }
                for (Company company : Company.values()) {
                    assertTrue(!exchange.isOpen(company) || exchange.price(company) > 0);
                }
            }
        }
        System.out.println("Creeper Chemicals in 40 worlds and 400 days: bankrupt " + ruined + " times, split " + split + " times");
        assertTrue(ruined > 0);
        assertEquals(Collections.emptyList(), new Exchange(null, 3).news());
    }
}
