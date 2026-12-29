package betterminecraft.economy;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

import betterminecraft.economy.Exchange.Company;
import java.io.IOException;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Random;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Random and extreme use of the money, the bank and the exchange: nothing may come out of nothing. */
class MoneyRulesTest {
    private static final UUID PLAYER = new UUID(1, 2);
    private static final Price IRON = PriceTable.get("minecraft:iron_ingot");

    @TempDir
    Path dir;
    private Economy economy;

    @BeforeEach
    void setUp() throws IOException {
        economy = new Economy(dir.resolve("economy.properties"));
    }

    /** What would be left if the bank was paid off now. */
    private long wealth() {
        return economy.balance(PLAYER) - economy.payoff(PLAYER);
    }

    @Test
    void noOrderOfBorrowingAndRepayingMakesMoney() throws IOException {
        for (int life = 0; life < 100; life++) {
            Random random = new Random(life);
            economy = new Economy(dir.resolve("life" + life));
            long now = random.nextInt(100_000);
            for (int i = 0; i < 300; i++) {
                long before = wealth();
                long earned = 0;
                String what;
                switch (random.nextInt(9)) {
                    case 0:
                        long wanted = random.nextBoolean() ? economy.credit(PLAYER) : random.nextInt(2) == 0 ? 1 + random.nextInt(20) : random.nextInt(2_000_000);
                        int count = Economy.INSTALLMENTS.get(random.nextInt(4));
                        int every = Economy.INTERVALS.get(random.nextInt(3));
                        what = "borrow " + wanted + " " + count + " " + every;
                        economy.borrow(PLAYER, wanted, count, every, now);
                        break;
                    case 1:
                        long part = random.nextBoolean() ? random.nextInt(1_000_000) : Math.max(0, economy.payoff(PLAYER) - random.nextInt(3));
                        what = "repay " + part;
                        long paid = economy.repay(PLAYER, part);
                        assertTrue(paid >= 0 && paid <= part, what);
                        break;
                    case 2:
                        what = "sell";
                        Economy.Quote quote = economy.quote(now);
                        earned = quote.add(IRON, 1 + random.nextInt(500), 1);
                        quote.accept(PLAYER);
                        break;
                    case 3:
                        long spent = economy.balance(PLAYER) * random.nextInt(101) / 100;
                        what = "spend " + spent;
                        if (economy.pay(PLAYER, spent, "Test", "paper")) {
                            earned = -spent;
                        }
                        break;
                    case 4:
                        what = "die and postpone";
                        economy.died(PLAYER);
                        economy.postpone(PLAYER);
                        break;
                    default:
                        what = "wait";
                        now += random.nextInt(4) == 0 ? random.nextInt(500_000) : random.nextInt(20_000);
                        economy.collect(now);
                }
                String where = "life " + life + ", step " + i + ", " + what;
                assertTrue(wealth() <= before + earned, where + " made " + (wealth() - before - earned));
                assertTrue(economy.balance(PLAYER) >= 0 && economy.debt(PLAYER) >= 0 && economy.overdue(PLAYER) >= 0, where);
                assertTrue(economy.payoff(PLAYER) <= economy.debt(PLAYER) && economy.nextPayment(PLAYER) <= economy.debt(PLAYER), where);
                assertTrue(economy.debt(PLAYER) <= Economy.HIGHEST_DEBT, where);
                assertEquals(economy.debt(PLAYER) == 0, economy.nextPayment(PLAYER) == 0, where + ": a debt that is never asked for");
                assertTrue(economy.limit(PLAYER) >= Economy.FIRST_LIMIT && economy.limit(PLAYER) <= Economy.HIGHEST_LIMIT, where);
                assertEquals(economy.debt(PLAYER) == 0, economy.credit(PLAYER) > 0, where);
                assertTrue(economy.debt(PLAYER) == 0 || economy.untilPayment(PLAYER, now) > 0 || economy.collect(now).isEmpty(), where);
                if (i % 30 == 0) { // the game is closed and opened again
                    long[] is = {economy.balance(PLAYER), economy.debt(PLAYER), economy.payoff(PLAYER), economy.nextPayment(PLAYER), economy.overdue(PLAYER),
                        economy.untilPayment(PLAYER, now), economy.limit(PLAYER), economy.canPostpone(PLAYER) ? 1 : 0};
                    economy.save();
                    economy = new Economy(dir.resolve("life" + life));
                    assertArrayEquals(is, new long[] {economy.balance(PLAYER), economy.debt(PLAYER), economy.payoff(PLAYER), economy.nextPayment(PLAYER), economy.overdue(PLAYER),
                        economy.untilPayment(PLAYER, now), economy.limit(PLAYER), economy.canPostpone(PLAYER) ? 1 : 0}, where + ", loaded again");
                }
            }
            long sum = Economy.STARTING_BALANCE;
            for (History.Entry entry : economy.history().of(PLAYER)) {
                sum += entry.cents;
                assertTrue(entry.cents != 0);
            }
            if (economy.history().of(PLAYER).size() < History.KEPT) {
                assertEquals(economy.balance(PLAYER), sum, "life " + life + ": the history explains every cent");
            }
        }
    }

    /** Every count and interval, for the smallest and the largest loans. */
    @Test
    void everyKindOfLoanCostsWhatItSaid() {
        long now = 0;
        for (int count : Economy.INSTALLMENTS) {
            for (int every : Economy.INTERVALS) {
                for (long cents : new long[] {1, 2, 3, 7, 99, 100, 12_345, 999_999, 1_000_000}) {
                    long before = economy.balance(PLAYER);
                    assertTrue(economy.borrow(PLAYER, cents, count, every, now));
                    assertTrue(economy.payoff(PLAYER) >= cents, "repaying at once is not free money");
                    economy.earn(PLAYER, 2 * cents + 10, "Test", "paper");
                    int paid = 0;
                    for (int i = 0; i < count; i++) {
                        now += every * Economy.DAY - 1;
                        assertTrue(economy.collect(now).isEmpty(), "not a tick too early");
                        now++;
                        long due = economy.nextPayment(PLAYER);
                        long balance = economy.balance(PLAYER);
                        economy.collect(now);
                        assertEquals(due, balance - economy.balance(PLAYER), "what it said");
                        paid += due > 0 ? 1 : 0;
                    }
                    assertEquals(0, economy.debt(PLAYER), cents + " in " + count);
                    assertTrue(paid <= count);
                    assertEquals(2 * cents + 10 - Economy.cost(cents, count, every), economy.balance(PLAYER) - before, "borrowed, earned and paid back with the price");
                }
            }
        }
    }

    @Test
    void severalMissedInstallmentsAtOnce() {
        economy.borrow(PLAYER, 10_000_00, 10, 1, 0);
        economy.pay(PLAYER, economy.balance(PLAYER), "Test", "paper");
        List<Economy.Notice> notices = economy.collect(4 * Economy.DAY);
        assertEquals(4, notices.size());
        assertEquals((long) Math.ceil(Math.ceil(Math.ceil(Math.ceil(10_700_00 * 1.1) * 1.1) * 1.1) * 1.1), economy.debt(PLAYER), 3);
        assertTrue(economy.overdue(PLAYER) > 4 * 1_070_00);
        assertEquals(Economy.DAY, economy.untilPayment(PLAYER, 4 * Economy.DAY));
        // Back in time, for example an older copy of the world: nothing is taken twice
        long debt = economy.debt(PLAYER);
        assertTrue(economy.collect(Economy.DAY).isEmpty());
        assertEquals(debt, economy.debt(PLAYER));
    }

    @Test
    void aForgottenLoanStopsAtAMillion() {
        for (int i = 0; i < 200; i++) {
            economy.finishMission(PLAYER, 0, 3, "Test");
        }
        assertEquals(410_000_00, economy.credit(PLAYER));
        economy.borrow(PLAYER, Economy.FIRST_LIMIT + Economy.HIGHEST_MISSION_LIMIT, 3, 1, 0);
        economy.pay(PLAYER, economy.balance(PLAYER), "Test", "paper");
        assertTimeoutPreemptively(Duration.ofSeconds(5), () -> economy.collect(1000 * Economy.DAY));
        assertEquals(1_000_000_00, economy.debt(PLAYER));
        assertEquals(1_000_000_00, economy.nextPayment(PLAYER));
        Economy.Quote quote = economy.quote(1000 * Economy.DAY);
        long paid = quote.add(PriceTable.get("minecraft:netherite_block"), 64, 1);
        assertEquals(paid / 2, quote.accept(PLAYER), "half of a sale");
        assertEquals(paid - paid / 2, economy.balance(PLAYER));
        assertEquals(1_000_000_00 - paid / 2, economy.debt(PLAYER));
        assertFalse(economy.postpone(PLAYER), "only after a death");
        economy.died(PLAYER);
        assertTrue(economy.postpone(PLAYER));
        economy.died(PLAYER);
        assertFalse(economy.postpone(PLAYER), "once for each loan");
    }

    @Test
    void aDeathBeforeTheLoanPutsNothingOff() {
        economy.died(PLAYER);
        economy.borrow(PLAYER, 1_000_00, 3, 1, 0);
        assertFalse(economy.canPostpone(PLAYER));
        economy.died(PLAYER);
        assertTrue(economy.canPostpone(PLAYER));
        economy.repay(PLAYER, Long.MAX_VALUE);
        assertFalse(economy.canPostpone(PLAYER));
        economy.borrow(PLAYER, 1_000_00, 3, 1, 0);
        assertFalse(economy.canPostpone(PLAYER), "the next loan has not seen a death");
    }

    /** The most a number can hold is $92,233,720,368,547,758.07. */
    @Test
    void hugeAmountsDoNotTurnIntoDebts() {
        economy.earn(PLAYER, Long.MAX_VALUE - 5, "Test", "paper");
        assertTrue(economy.balance(PLAYER) > 0, "is " + economy.balance(PLAYER));
        economy.earn(PLAYER, Long.MAX_VALUE, "Test", "paper");
        assertEquals(Long.MAX_VALUE, economy.balance(PLAYER));
        assertEquals("$92,233,720,368,547,758.07", Money.format(economy.balance(PLAYER)));
        assertTrue(economy.pay(PLAYER, Long.MAX_VALUE, "Test", "paper"));
        assertEquals(0, economy.balance(PLAYER));
        assertFalse(economy.pay(PLAYER, 1, "Test", "paper"));
        assertFalse(economy.pay(PLAYER, 0, "Test", "paper"));
        assertFalse(economy.pay(PLAYER, -100, "Test", "paper"), "a negative price is no income");
        assertEquals(0, economy.repay(PLAYER, 100));
    }

    @Test
    void aSaleNeverPaysMoreInOneOrInManyParts() {
        for (long day = 0; day < 30; day++) {
            long now = day * Economy.DAY + 7;
            for (Price price : new Price[] {IRON, PriceTable.get("minecraft:cobblestone"), PriceTable.get("minecraft:netherite_block")}) {
                long one = 0;
                Economy.Quote quote = economy.quote(now);
                for (int i = 0; i < 64; i++) {
                    one += quote.add(price, 1, 1);
                }
                long together = economy.quote(now).add(price, 64, 1);
                assertTrue(one <= together && together - one <= 64, price.item);
                assertTrue(together < 64 * price.buyCents, price.item);
                assertEquals(0, economy.quote(now).add(price, 0, 1));
            }
        }
    }

    /** In every shape: sold on its own, a stack, in demand. */
    @Test
    void nothingSellsForMoreThanItCosts() {
        int buyable = 0;
        for (Price price : PriceTable.demandable()) {
            assertTrue(price.buyCents > 0, price.item);
            for (int count : new int[] {1, 16, 64, 2304}) {
                long most = (long) (price.buyCents * Economy.SELL_RATIO * Economy.DEMAND_BONUS * count + 1e-6);
                assertTrue(most < price.buyCents * count, price.item);
            }
            buyable++;
        }
        assertTrue(buyable > 20, "only " + buyable);
    }

    // --- the exchange

    private Exchange exchange(long seed) throws IOException {
        Exchange exchange = new Exchange(null, seed);
        exchange.tick(0, economy);
        return exchange;
    }

    @Test
    void buyingAndSellingAtOnceAlwaysLosesTheFee() throws IOException {
        economy.earn(PLAYER, 1_000_000_000_00L, "Test", "paper");
        for (int world = 0; world < 20; world++) {
            Exchange exchange = exchange(world);
            for (int day = 0; day < 60; day++) {
                exchange.tick(day * Economy.DAY, economy);
                for (Company company : Company.values()) {
                    for (int count : new int[] {1, 2, 3, 10, 99, 100, 9_999, 10_000}) {
                        long before = economy.balance(PLAYER);
                        if (exchange.buy(economy, PLAYER, company, count)) {
                            for (int left = count; left > 0;) { // in parts
                                int part = left > 3 ? left / 2 : left;
                                exchange.sell(economy, PLAYER, company, part);
                                left -= part;
                            }
                            long lost = before - economy.balance(PLAYER);
                            assertTrue(lost >= 0.0199 * exchange.price(company) * count, company + " x " + count + " lost only " + lost);
                            assertEquals(0, exchange.paid(PLAYER, company));
                        } else {
                            assertFalse(exchange.isOpen(company));
                        }
                    }
                }
            }
        }
    }

    @Test
    void ridiculousOrdersChangeNothing() throws IOException {
        Exchange exchange = exchange(1);
        economy.earn(PLAYER, 5_000_000_00, "Test", "paper");
        long before = economy.balance(PLAYER);
        for (int count : new int[] {0, -1, Integer.MIN_VALUE, Integer.MAX_VALUE, Exchange.MOST_SHARES + 1}) {
            assertFalse(exchange.buy(economy, PLAYER, Company.OCEAN, count));
            assertEquals(-1, exchange.sell(economy, PLAYER, Company.OCEAN, count));
        }
        assertTrue(exchange.buy(economy, PLAYER, Company.OCEAN, Exchange.MOST_SHARES));
        assertEquals(0, exchange.affordable(PLAYER, Company.OCEAN, Long.MAX_VALUE));
        assertFalse(exchange.buy(economy, PLAYER, Company.OCEAN, 1));
        assertEquals(-1, exchange.sell(economy, PLAYER, Company.OCEAN, Exchange.MOST_SHARES + 1));
        exchange.sell(economy, PLAYER, Company.OCEAN, Exchange.MOST_SHARES);
        assertTrue(economy.balance(PLAYER) < before);
        assertTrue(exchange.affordable(PLAYER, Company.OCEAN, Long.MAX_VALUE) == Exchange.MOST_SHARES);
        assertEquals(0, exchange.affordable(PLAYER, Company.OCEAN, 0));
    }

    /** Whoever buys right before a dividend and sells after it gains nothing. */
    @Test
    void dividendsAreNoFreeMoney() throws IOException {
        long total = 0;
        int count = 0;
        for (int world = 0; world < 60; world++) {
            Exchange exchange = exchange(world);
            for (int i = 1; i < 40; i++) {
                long pays = i * Exchange.DIVIDEND_DAYS * Economy.DAY;
                exchange.tick(pays - 1, economy);
                economy.earn(PLAYER, 100_000_000_00L - economy.balance(PLAYER), "Test", "paper");
                Company company = Company.values()[i % 9];
                long before = economy.balance(PLAYER);
                if (exchange.buy(economy, PLAYER, company, 1000)) {
                    exchange.tick(pays, economy);
                    if (exchange.shares(PLAYER, company) > 0) {
                        exchange.sell(economy, PLAYER, company, exchange.shares(PLAYER, company));
                        total += Math.round((economy.balance(PLAYER) - before) * 10000.0 / exchange.price(company) / 1000);
                        count++;
                    }
                }
            }
        }
        System.out.println("Buying right before a dividend: " + total / count / 100.0 + "% on average");
        assertTrue(total < 0, "on average " + total / count);
    }

    @Test
    void jumpsInTimeAreFastAndDoNoHarm() throws IOException {
        Exchange exchange = exchange(5);
        economy.earn(PLAYER, 1_000_000_00, "Test", "paper");
        exchange.buy(economy, PLAYER, Company.BANK, 100);
        assertTimeoutPreemptively(Duration.ofSeconds(2), () -> {
            for (int year = 1; year < 50; year++) {
                exchange.tick(year * 365 * Economy.DAY, economy);
            }
            exchange.tick(Long.MAX_VALUE / 2, economy);
        });
        int shares = exchange.shares(PLAYER, Company.BANK);
        long price = exchange.price(Company.GOLEM);
        assertTrue(exchange.tick(0, economy).isEmpty(), "back in time nothing happens");
        assertEquals(price, exchange.price(Company.GOLEM));
        assertEquals(shares, exchange.shares(PLAYER, Company.BANK));
        assertEquals(1000, exchange.untilNext(0));
        assertEquals(1, exchange.untilNext(999));
    }

    /** Longer than anybody will play, so that the shares of somebody who never sells are split again and again. */
    @Test
    void sharesNeverOverflow() throws IOException {
        int most = 0;
        for (int world = 0; world < 12; world++) {
            Economy money = new Economy(dir.resolve("old" + world));
            Path file = dir.resolve("shares" + world);
            Exchange exchange = new Exchange(file, world);
            exchange.tick(0, money);
            money.earn(PLAYER, 100_000_000_00L, "Test", "paper");
            for (Company company : Company.values()) {
                exchange.buy(money, PLAYER, company, Exchange.MOST_SHARES);
            }
            for (long step = 0; step < 24 * 20_000; step++) {
                exchange.tick(step * Exchange.STEP, money);
                if (step % 5003 == 0) {
                    exchange.save();
                    exchange = new Exchange(file); // whatever happened, the file can be read
                }
                if (step % 240 == 0) {
                    for (Company company : Company.values()) {
                        int shares = exchange.shares(PLAYER, company);
                        assertTrue(shares >= 0, "world " + world + ", day " + step / 24 + ": " + shares);
                        assertTrue(exchange.value(PLAYER, company) >= 0 && money.balance(PLAYER) >= 0);
                        most = Math.max(most, shares);
                    }
                }
            }
        }
        System.out.println("The most shares of one company in 20,000 days: " + most);
    }

    // --- the history

    /** The number of blocks stands before the name of a file, which can be anything. */
    @Test
    void onlyTheFirstNumberSignIsTheCount() {
        economy.pay(PLAYER, 5, 9, "Bought # blocks for Shed #2", "bricks");
        assertEquals("Bought 9 blocks for Shed #2", economy.history().of(PLAYER).get(0).text());
    }

    @Test
    void oddTextsDoNotBreakTheHistory() throws IOException {
        String odd = "Tab\there, line\nbreak, 100% # \\u12 \u010cu\u010do \ud83d\ude00 = : @ ~ |";
        economy.pay(PLAYER, 5, 3, odd, "paper");
        economy.pay(PLAYER, 6, 0, odd + "!", "no_such_item");
        economy.save();
        Economy loaded = new Economy(dir.resolve("economy.properties"));
        List<History.Entry> entries = loaded.history().of(PLAYER);
        assertEquals(2, entries.size());
        assertEquals("Tab here, line break, 100% # \\u12 \u010cu\u010do \ud83d\ude00 = : @ ~ |!", entries.get(0).text());
        assertEquals("Tab here, line break, 100% 3 \\u12 \u010cu\u010do \ud83d\ude00 = : @ ~ |", entries.get(1).text());
        assertEquals(3, entries.get(1).count);
    }
}
