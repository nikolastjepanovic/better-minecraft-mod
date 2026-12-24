package betterminecraft.economy;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class EconomyTest {
    private static final UUID PLAYER = new UUID(1, 2);
    private static final Price IRON = PriceTable.get("minecraft:iron_ingot");
    private static final Price IRON_BLOCK = PriceTable.get("minecraft:iron_block");
    private static final Price ELYTRA = PriceTable.get("minecraft:elytra");

    @TempDir
    Path dir;
    private Economy economy;

    @BeforeEach
    void setUp() throws IOException {
        economy = new Economy(dir.resolve("data/economy.properties"));
    }

    /** A day on which iron has no bonus, so prices are predictable. */
    private long quietDay() {
        long now = 0;
        while (economy.isDemanded(IRON.market, now)) {
            now += Economy.DAY;
        }
        return now;
    }

    @Test
    void buyingTakesExactlyThePriceAndNeverMore() {
        assertTrue(economy.buy(PLAYER, IRON, 3));
        assertEquals(10000 - 3 * IRON.buyCents, economy.balance(PLAYER));
        assertFalse(economy.buy(PLAYER, IRON, 3), "only $10 left");
        assertEquals(1000, economy.balance(PLAYER));
        assertFalse(economy.buy(PLAYER, IRON, -5), "negative amounts must not pay out");
    }

    @Test
    void sellPriceFallsWithVolumeAndRecovers() {
        long now = quietDay();
        assertEquals(1.0, economy.rate(IRON, now));
        Economy.Quote quote = economy.quote(now);
        long first = quote.add(IRON, 1, 1);
        assertEquals((long) (IRON.buyCents * Economy.SELL_RATIO), first);
        long rest = quote.add(IRON, 640, 1);
        assertTrue(rest < 640 * first, "bulk must pay less per item");
        assertEquals(10000, economy.balance(PLAYER), "a quote alone changes nothing");
        quote.accept(PLAYER);
        assertEquals(10000 + first + rest, economy.balance(PLAYER));

        double flooded = economy.rate(IRON, now);
        assertTrue(flooded < 0.25);
        assertTrue(economy.rate(IRON, now + Economy.DAY) > flooded);
        assertTrue(economy.rate(IRON, now + 10 * Economy.DAY) > 0.99);
    }

    /** Spends everything, so that no installment can be paid. */
    private void spendAll() {
        economy.pay(PLAYER, economy.balance(PLAYER));
        assertEquals(0, economy.balance(PLAYER));
    }

    /** What $10,000 in 5 daily installments cost, and each of them. */
    private static final long COST = 450_00;
    private static final long INSTALLMENT = 2_090_00;

    @Test
    void loansStopAtTheLimit() {
        assertFalse(economy.borrow(PLAYER, 0, 5, 1, 0));
        assertFalse(economy.borrow(PLAYER, -5, 5, 1, 0), "negative loans must not take money");
        assertFalse(economy.borrow(PLAYER, 10_000_01, 5, 1, 0));
        assertFalse(economy.borrow(PLAYER, 10_000_00, 4, 1, 0));
        assertFalse(economy.borrow(PLAYER, 10_000_00, 5, 2, 0));
        assertEquals(0, economy.debt(PLAYER));
        assertTrue(economy.borrow(PLAYER, 4_000_00, 5, 1, 0));
        assertFalse(economy.borrow(PLAYER, 1_000_00, 5, 1, 0), "one loan at a time");
        assertEquals(10000 + 4_000_00, economy.balance(PLAYER));
    }

    @Test
    void longLoansCostMoreThanShortOnes() {
        long before = 0;
        for (int every : Economy.INTERVALS) {
            for (int count : Economy.INSTALLMENTS) {
                long cost = Economy.cost(10_000_00, count, every);
                assertEquals(200_00 + 50_00 * count * every, cost);
                assertTrue(count == 3 || cost > before);
                before = cost;
            }
        }
        assertEquals(350_00, Economy.cost(10_000_00, 3, 1));
        assertEquals(COST, Economy.cost(10_000_00, 5, 1));
        assertEquals(950_00, Economy.cost(10_000_00, 5, 3));
    }

    @Test
    void installmentsAreTakenOnTimeAndRaiseTheLimit() {
        economy.collect(500);
        economy.borrow(PLAYER, 10_000_00, 5, 1, 500);
        assertTrue(economy.collect(500 + Economy.DAY - 1).isEmpty());
        assertEquals(1, economy.untilPayment(PLAYER, 500 + Economy.DAY - 1));
        for (int day = 1; day <= 5; day++) {
            assertEquals(INSTALLMENT, economy.nextPayment(PLAYER));
            assertTrue(economy.collect(500 + day * Economy.DAY).get(0).good);
            assertTrue(economy.collect(500 + day * Economy.DAY).isEmpty(), "only once");
            if (day == 4) {
                earn(COST); // the price of the loan has to be earned
            }
        }
        assertEquals(0, economy.debt(PLAYER));
        assertEquals(10000, economy.balance(PLAYER), "repaid with what was borrowed and the cost");
        assertEquals(15_000_00, economy.limit(PLAYER));
        for (int i = 0; i < 20; i++) {
            long start = (100 + 10 * i) * Economy.DAY;
            assertTrue(economy.borrow(PLAYER, economy.limit(PLAYER), 5, 1, start));
            earn(20_000_00);
            economy.collect(start + 5 * Economy.DAY);
        }
        assertEquals(Economy.HIGHEST_LIMIT, economy.limit(PLAYER));
    }

    /** Adds money without a job or a sale. */
    private void earn(long cents) {
        long before = economy.balance(PLAYER);
        Economy.Quote quote = economy.quote(quietDay());
        while (quote.total() < cents) {
            quote.add(ELYTRA, 1, 1);
        }
        quote.accept(PLAYER);
        economy.pay(PLAYER, economy.balance(PLAYER) - before - cents);
    }

    @Test
    void installmentsCanBeDaysApart() {
        long now = 10 * Economy.DAY;
        economy.collect(now);
        for (int every : Economy.INTERVALS) {
            for (int count : Economy.INSTALLMENTS) {
                long limit = economy.limit(PLAYER);
                earn(5_000_00);
                assertTrue(economy.borrow(PLAYER, 10_000_00, count, every, now));
                long first = economy.untilPayment(PLAYER, now);
                assertTrue(every == 7 ? first >= 2 * Economy.DAY && first <= 9 * Economy.DAY : first == every * Economy.DAY);
                now += first + (long) (count - 1) * every * Economy.DAY;
                economy.collect(now - 1);
                assertTrue(economy.debt(PLAYER) > 0);
                assertEquals(0, economy.overdue(PLAYER));
                economy.collect(now);
                assertEquals(0, economy.debt(PLAYER));
                assertTrue(economy.limit(PLAYER) >= limit + 4_900_00 || economy.limit(PLAYER) == Economy.HIGHEST_LIMIT);
            }
        }
    }

    @Test
    void weeklyInstallmentsComeWithTheWages() {
        economy.collect(0);
        economy.borrow(PLAYER, 10_000_00, 5, 7, 0);
        spendAll();
        assertEquals(Economy.untilPayday(0), economy.untilPayment(PLAYER, 0));
        economy.finishJob(PLAYER, 0, 12_000_00, 1);
        spendAll();
        assertEquals(6_000_00, economy.funds(PLAYER, 0));
        assertTrue(economy.collect(Economy.WEEK - Economy.WARNING).isEmpty(), "the wages are enough, so no warning");
        List<Economy.Notice> notices = economy.collect(Economy.WEEK);
        assertEquals(2, notices.size());
        assertTrue(notices.get(0).good && notices.get(1).good);
        assertEquals(0, economy.overdue(PLAYER));
    }

    @Test
    void repayingAtOnceIsCheapAndDoesNotRaiseTheLimit() {
        economy.borrow(PLAYER, 10_000_00, 5, 1, 0);
        assertEquals(10_450_00, economy.debt(PLAYER));
        assertEquals(10_090_00, economy.payoff(PLAYER), "only the first of five parts of the cost");
        assertEquals(10_090_00, economy.repay(PLAYER, Long.MAX_VALUE));
        assertEquals(0, economy.debt(PLAYER));
        assertEquals(Economy.FIRST_LIMIT, economy.limit(PLAYER));
        earn(1_000_00);
        economy.borrow(PLAYER, 10_000_00, 5, 1, 0);
        economy.collect(Economy.DAY);
        assertEquals(8_360_00 - 3 * 90_00, economy.payoff(PLAYER));
        economy.repay(PLAYER, Long.MAX_VALUE);
        assertEquals(11_000_00, economy.limit(PLAYER), "only the installment that fell due counts");
    }

    @Test
    void payingAheadMovesTheNextInstallment() {
        economy.collect(0);
        economy.borrow(PLAYER, 10_000_00, 5, 3, 0); // 5 x $2,190
        economy.repay(PLAYER, 190_00);
        assertEquals(2_000_00, economy.nextPayment(PLAYER), "a part of it: the same day, less to pay");
        assertEquals(3 * Economy.DAY, economy.untilPayment(PLAYER, 0));
        economy.repay(PLAYER, 2_000_00);
        assertEquals(2_190_00, economy.nextPayment(PLAYER));
        assertEquals(6 * Economy.DAY, economy.untilPayment(PLAYER, 0), "one installment ahead: three days more");
        spendAll();
        assertTrue(economy.collect(3 * Economy.DAY).isEmpty(), "nothing to pay and nothing missed");
        assertEquals(0, economy.overdue(PLAYER));
        assertEquals(3 * Economy.DAY, economy.untilPayment(PLAYER, 3 * Economy.DAY));
        assertFalse(economy.collect(6 * Economy.DAY).get(0).good);
        assertEquals((10_950_00 - 2_190_00) * 11 / 10, economy.debt(PLAYER));
    }

    @Test
    void missedInstallmentsCostInterestOnTheWholeDebt() {
        economy.collect(0);
        economy.borrow(PLAYER, 10_000_00, 5, 1, 0);
        spendAll();
        assertEquals(1, economy.collect(Economy.DAY - Economy.WARNING).size(), "a warning five minutes before");
        assertFalse(economy.collect(Economy.DAY).get(0).good);
        assertEquals(11_495_00, economy.debt(PLAYER));
        assertEquals(INSTALLMENT + 1_045_00, economy.overdue(PLAYER));
        economy.collect(7 * Economy.DAY);
        assertEquals(economy.debt(PLAYER), economy.overdue(PLAYER));
        assertEquals(economy.debt(PLAYER), economy.payoff(PLAYER));
        economy.collect(1000 * Economy.DAY);
        assertEquals(Economy.HIGHEST_DEBT, economy.debt(PLAYER));
        assertEquals(0, economy.balance(PLAYER), "never below zero");
    }

    @Test
    void lateLoansDoNotRaiseTheLimit() {
        economy.borrow(PLAYER, 10_000_00, 5, 1, 0);
        economy.pay(PLAYER, 9_100_00);
        economy.collect(Economy.DAY);
        assertEquals(0, economy.balance(PLAYER));
        assertEquals(9_450_00 * 11 / 10, economy.debt(PLAYER), "$1,000 paid, then 10% of the rest");
        earn(30_000_00);
        economy.repay(PLAYER, Long.MAX_VALUE);
        assertEquals(0, economy.debt(PLAYER));
        assertEquals(Economy.FIRST_LIMIT, economy.limit(PLAYER));
    }

    @Test
    void repayingTakesNoMoreThanTheDebtOrTheBalance() {
        assertEquals(0, economy.repay(PLAYER, 500));
        economy.borrow(PLAYER, 1_000_00, 5, 1, 0);
        assertEquals(0, economy.repay(PLAYER, -500));
        assertEquals(400_00, economy.repay(PLAYER, 400_00));
        assertEquals(609_00, economy.repay(PLAYER, Long.MAX_VALUE));
        assertEquals(10000 - 9_00, economy.balance(PLAYER));
        economy.borrow(PLAYER, 1_000_00, 5, 1, 0);
        economy.pay(PLAYER, 1_041_00);
        assertEquals(50_00, economy.repay(PLAYER, Long.MAX_VALUE));
        assertEquals(995_00, economy.debt(PLAYER));
    }

    @Test
    void theBankKeepsHalfOfSalesWhileAnInstallmentIsOverdue() {
        long now = quietDay();
        economy.borrow(PLAYER, 10_000_00, 5, 1, now);
        spendAll();
        Economy.Quote quote = economy.quote(now);
        quote.add(IRON, 64, 1);
        assertEquals(0, quote.accept(PLAYER), "nothing is overdue yet");
        spendAll();
        economy.collect(now + Economy.DAY);
        quote = economy.quote(now);
        long total = quote.add(IRON, 64, 1);
        assertEquals(total / 2, quote.accept(PLAYER));
        assertEquals(total - total / 2, economy.balance(PLAYER));
        assertEquals(11_495_00 - total / 2, economy.debt(PLAYER));
        spendAll();
        assertEquals(250_00, economy.finishJob(PLAYER, 80_00, 1_000_00, 1), "the same with the pay for a job");
        assertEquals(330_00, economy.balance(PLAYER), "but the entry fee is the player's own money");
    }

    @Test
    void aDeathPutsOffOneInstallmentPerLoan() {
        economy.died(PLAYER);
        economy.borrow(PLAYER, 10_000_00, 5, 3, 0);
        assertFalse(economy.postpone(PLAYER), "only after a death");
        economy.died(PLAYER);
        long debt = economy.debt(PLAYER);
        assertTrue(economy.postpone(PLAYER));
        assertEquals(6 * Economy.DAY, economy.untilPayment(PLAYER, 0));
        assertEquals(debt, economy.debt(PLAYER));
        economy.died(PLAYER);
        assertFalse(economy.postpone(PLAYER), "only once");
    }

    @Test
    void halfOfThePayComesOnPaydayWithABonus() {
        economy.collect(100);
        for (int i = 0; i < 6; i++) {
            economy.pay(PLAYER, 50_00);
            economy.finishJob(PLAYER, 50_00, 1_000_00, 1);
        }
        assertEquals(10000 + 6 * 500_00, economy.balance(PLAYER));
        assertEquals(3_000_00, economy.wages(PLAYER));
        assertTrue(economy.collect(Economy.WEEK - 1).isEmpty());
        assertEquals(1, economy.collect(Economy.WEEK).size());
        assertEquals(10000 + 3_000_00 + 3_300_00, economy.balance(PLAYER));
        assertEquals(0, economy.wages(PLAYER));
        assertEquals(0, economy.jobsThisWeek(PLAYER));
        assertTrue(economy.collect(2 * Economy.WEEK).isEmpty(), "no job, no pay");
        assertEquals(3, Economy.jobsForNextBonus(0));
        assertEquals(15, Economy.jobsForNextBonus(10));
        assertEquals(0, Economy.jobsForNextBonus(20));
    }

    @Test
    void goodWorkersCanBorrowMore() {
        for (int i = 0; i < 9; i++) {
            economy.finishJob(PLAYER, 0, 0, 2);
        }
        assertEquals(Economy.FIRST_LIMIT, economy.limit(PLAYER), "a few jobs are not enough");
        economy.finishJob(PLAYER, 0, 0, 2);
        assertEquals(Economy.FIRST_LIMIT + 20_000_00, economy.limit(PLAYER));
        economy.failJob(PLAYER);
        economy.failJob(PLAYER);
        assertEquals(83, economy.success(PLAYER));
        long lower = economy.limit(PLAYER);
        assertTrue(lower < Economy.FIRST_LIMIT + 20_000_00 && lower > Economy.FIRST_LIMIT);
        economy.failJob(PLAYER);
        assertEquals(Economy.FIRST_LIMIT, economy.limit(PLAYER), "too many failures");
        for (int i = 0; i < 1000; i++) {
            economy.finishJob(PLAYER, 0, 0, 4);
        }
        assertEquals(Economy.FIRST_LIMIT + Economy.HIGHEST_JOB_LIMIT, economy.limit(PLAYER), "a bad start can be made good");
    }

    @Test
    void loansAndWagesSurviveARestart() throws IOException {
        economy.collect(0);
        economy.borrow(PLAYER, 10_000_00, 5, 3, 0);
        economy.finishJob(PLAYER, 0, 600_00, 3);
        economy.failJob(PLAYER);
        economy.died(PLAYER);
        assertTrue(economy.isTimerShown(PLAYER));
        economy.switchTimer(PLAYER);
        economy.collect(3 * Economy.DAY);
        economy.save();
        Economy loaded = new Economy(dir.resolve("data/economy.properties"));
        assertFalse(loaded.isTimerShown(PLAYER));
        assertEquals(economy.debt(PLAYER), loaded.debt(PLAYER));
        assertEquals(economy.payoff(PLAYER), loaded.payoff(PLAYER));
        assertEquals(2_190_00, loaded.nextPayment(PLAYER));
        assertEquals(3 * Economy.DAY, loaded.untilPayment(PLAYER, 3 * Economy.DAY));
        assertEquals(300_00, loaded.wages(PLAYER));
        assertEquals(1, loaded.jobsFinished(PLAYER));
        assertEquals(50, loaded.success(PLAYER));
        assertTrue(loaded.canPostpone(PLAYER));
        assertEquals(1, loaded.collect(Economy.WEEK).stream().filter(n -> n.text.startsWith("Payday")).count());
    }

    @Test
    void loansFromOlderVersionsStayAsTheyWere() throws IOException {
        Path file = dir.resolve("old.properties");
        Files.write(file, ("salt=1\nbalance." + PLAYER + "=5000000\nloan." + PLAYER + "=800000@800000@200000@48000@200000@false\n").getBytes());
        Economy old = new Economy(file);
        assertEquals(8_000_00, old.payoff(PLAYER));
        assertEquals(2_000_00, old.nextPayment(PLAYER));
        old.collect(48000);
        assertEquals(6_000_00, old.debt(PLAYER));
        assertEquals(Economy.DAY, old.untilPayment(PLAYER, 48000), "still daily");
        old.collect(48000 + 3 * Economy.DAY);
        assertEquals(0, old.debt(PLAYER));
        assertEquals(50_000_00 - 8_000_00, old.balance(PLAYER), "and still free");
        assertEquals(15_000_00, old.limit(PLAYER));
    }

    @Test
    void convertingGoodsDoesNotDodgeAFloodedMarket() {
        long now = quietDay();
        Economy.Quote quote = economy.quote(now);
        quote.add(IRON, 640, 1);
        quote.accept(PLAYER);
        assertEquals(IRON.market, IRON_BLOCK.market);
        assertTrue(economy.rate(IRON_BLOCK, now) < 0.25);
    }

    @Test
    void sellingNeverPaysBackTheBuyPrice() {
        for (long day = 0; day < 50; day++) {
            Economy.Quote quote = economy.quote(day * Economy.DAY);
            assertTrue(quote.add(IRON, 10, 1) < 10 * IRON.buyCents);
        }
    }

    @Test
    void damagedItemsPayLess() {
        long now = quietDay();
        long whole = economy.quote(now).add(ELYTRA, 1, 1);
        assertEquals(whole / 2, economy.quote(now).add(ELYTRA, 1, 0.5));
        assertEquals(0, economy.quote(now).add(ELYTRA, 1, 0));
    }

    @Test
    void demandsAreStableForADayAndThenChange() {
        assertEquals(economy.demands(0), economy.demands(Economy.DAY - 1));
        assertNotEquals(economy.demands(0), economy.demands(Economy.DAY));
    }

    @Test
    void stateSurvivesSaveAndLoad() throws IOException {
        Economy.Quote quote = economy.quote(5);
        quote.add(IRON, 200, 1);
        quote.accept(PLAYER);
        economy.save();
        Economy loaded = new Economy(dir.resolve("data/economy.properties"));
        assertEquals(economy.balance(PLAYER), loaded.balance(PLAYER));
        assertEquals(economy.rate(IRON, 500), loaded.rate(IRON, 500));
        assertEquals(economy.demands(500), loaded.demands(500));
    }

    @Test
    void aBrokenFileIsReportedInsteadOfResettingMoney() throws IOException {
        Path file = dir.resolve("broken.properties");
        Files.write(file, "balance.not-a-uuid=5".getBytes());
        assertThrows(IOException.class, () -> new Economy(file));
    }

    @Test
    void moneyFormat() {
        assertEquals("$1,234,567.05", Money.format(123456705));
        assertEquals("$0.07", Money.format(7));
    }
}
