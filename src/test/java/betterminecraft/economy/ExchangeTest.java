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
        assertEquals(100_000_00 - (long) Math.ceil(price * 101.0), economy.balance(PLAYER), 1);
        assertFalse(exchange.sell(economy, PLAYER, Company.CARROT, 101) >= 0, "nobody can sell what is not there");
        assertEquals(0, exchange.sell(economy, PLAYER, Company.CARROT, 100));
        assertEquals(100_000_00 - price * 2, economy.balance(PLAYER), 2);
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

    /** In version 1.13 the exchange did not note what shares had paid out. */
    @Test
    void sharesOfOlderVersionsStay() throws IOException {
        Path file = dir.resolve("old");
        StringBuilder text = new StringBuilder("seed=5\nstep=2400\n");
        for (Company company : Company.values()) {
            text.append("stock.").append(company.name()).append('=').append((double) company.start).append("@1.0@0@").append(company.start).append('\n');
        }
        java.nio.file.Files.writeString(file, text + "shares." + PLAYER + ".BANK=70@123456\n");
        Economy economy = rich("a", 0, PLAYER);
        Exchange exchange = new Exchange(file);
        assertEquals(70, exchange.shares(PLAYER, Company.BANK));
        assertEquals(123456, exchange.paid(PLAYER, Company.BANK));
        assertEquals(0, exchange.dividends(PLAYER, Company.BANK));
        exchange.tick(6 * Economy.DAY + 2400L * Exchange.STEP, economy);
        long paidOut = exchange.dividends(PLAYER, Company.BANK);
        assertTrue(paidOut > 0);
        assertEquals(paidOut, economy.balance(PLAYER), "the dividends are the only income");
        exchange.save();
        assertEquals(paidOut, new Exchange(file).dividends(PLAYER, Company.BANK));
        exchange.sell(economy, PLAYER, Company.BANK, 35);
        assertEquals(paidOut / 2.0, exchange.dividends(PLAYER, Company.BANK), 1, "half of the shares, half of what they paid");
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
