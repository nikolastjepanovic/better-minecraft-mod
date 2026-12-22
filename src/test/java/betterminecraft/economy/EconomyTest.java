package betterminecraft.economy;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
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

    @Test
    void loansStopAtTheLimit() {
        assertFalse(economy.borrow(PLAYER, 0, 5, 0));
        assertFalse(economy.borrow(PLAYER, -5, 5, 0), "negative loans must not take money");
        assertFalse(economy.borrow(PLAYER, 10_000_01, 5, 0));
        assertEquals(0, economy.debt(PLAYER));
        assertTrue(economy.borrow(PLAYER, 4_000_00, 5, 0));
        assertFalse(economy.borrow(PLAYER, 1_000_00, 5, 0), "one loan at a time");
        assertEquals(10000 + 4_000_00, economy.balance(PLAYER));
    }

    @Test
    void installmentsAreTakenDailyAndRaiseTheLimit() {
        economy.borrow(PLAYER, 10_000_00, 5, 500);
        assertTrue(economy.collect(500 + Economy.DAY - 1).isEmpty());
        assertEquals(1, economy.untilPayment(PLAYER, 500 + Economy.DAY - 1));
        for (int day = 1; day <= 5; day++) {
            assertEquals(2_000_00, economy.nextPayment(PLAYER));
            assertTrue(economy.collect(500 + day * Economy.DAY).get(0).good);
            assertTrue(economy.collect(500 + day * Economy.DAY).isEmpty(), "only once");
            assertEquals(10_000_00 - day * 2_000_00, economy.debt(PLAYER));
            assertEquals(day < 5 ? 10_000_00 : 15_000_00, economy.limit(PLAYER));
        }
        assertEquals(10000, economy.balance(PLAYER), "a loan repaid on time costs nothing");
        for (int i = 0; i < 20; i++) {
            long start = (100 + 10 * i) * Economy.DAY;
            assertTrue(economy.borrow(PLAYER, economy.limit(PLAYER), 5, start));
            economy.collect(start + 5 * Economy.DAY);
        }
        assertEquals(Economy.HIGHEST_LIMIT, economy.limit(PLAYER));
    }

    @Test
    void thePlayerChoosesTheInstallments() {
        assertFalse(economy.borrow(PLAYER, 10_000_00, 4, 0));
        assertFalse(economy.borrow(PLAYER, 10_000_00, 0, 0));
        long start = 0;
        for (int count : Economy.INSTALLMENTS) {
            long limit = economy.limit(PLAYER);
            assertTrue(economy.borrow(PLAYER, 10_000_00, count, start));
            economy.collect(start + (count - 1) * Economy.DAY);
            assertTrue(economy.debt(PLAYER) > 0);
            start += count * Economy.DAY;
            economy.collect(start);
            assertEquals(0, economy.debt(PLAYER));
            assertEquals(limit + 5_000_00, economy.limit(PLAYER));
            assertEquals(10000, economy.balance(PLAYER));
        }
    }

    @Test
    void repayingAtOnceDoesNotRaiseTheLimit() {
        economy.borrow(PLAYER, 10_000_00, 5, 0);
        assertEquals(10_000_00, economy.repay(PLAYER, Long.MAX_VALUE));
        assertEquals(Economy.FIRST_LIMIT, economy.limit(PLAYER));
        economy.borrow(PLAYER, 10_000_00, 5, 0);
        economy.collect(Economy.DAY);
        economy.repay(PLAYER, Long.MAX_VALUE);
        assertEquals(11_000_00, economy.limit(PLAYER), "only the installment that fell due counts");
    }

    @Test
    void payingAheadMovesTheNextInstallment() {
        economy.borrow(PLAYER, 10_000_00, 5, 0);
        economy.repay(PLAYER, 500_00);
        assertEquals(1_500_00, economy.nextPayment(PLAYER), "a part of it: the same day, less to pay");
        assertEquals(Economy.DAY, economy.untilPayment(PLAYER, 0));
        economy.repay(PLAYER, 1_500_00);
        assertEquals(2_000_00, economy.nextPayment(PLAYER));
        assertEquals(2 * Economy.DAY, economy.untilPayment(PLAYER, 0), "one installment ahead: a day more");
        economy.repay(PLAYER, 2_500_00);
        assertEquals(1_500_00, economy.nextPayment(PLAYER));
        assertEquals(3 * Economy.DAY, economy.untilPayment(PLAYER, 0), "two ahead: two days more");
        spendAll();
        assertTrue(economy.collect(Economy.DAY).isEmpty(), "nothing to pay and nothing missed");
        assertTrue(economy.collect(2 * Economy.DAY).isEmpty());
        assertEquals(Economy.DAY, economy.untilPayment(PLAYER, 2 * Economy.DAY));
        assertEquals(5_500_00, economy.debt(PLAYER));
        assertEquals(0, economy.overdue(PLAYER));
        assertFalse(economy.collect(3 * Economy.DAY).get(0).good);
        assertEquals(6_050_00, economy.debt(PLAYER));
        assertEquals(Economy.DAY, economy.untilPayment(PLAYER, 3 * Economy.DAY));
    }

    @Test
    void missedInstallmentsCostInterestOnTheWholeDebt() {
        economy.borrow(PLAYER, 10_000_00, 5, 0);
        spendAll();
        assertEquals(1, economy.collect(Economy.DAY - Economy.WARNING).size(), "a warning five minutes before");
        assertFalse(economy.collect(Economy.DAY).get(0).good);
        assertEquals(11_000_00, economy.debt(PLAYER));
        assertEquals(3_000_00, economy.overdue(PLAYER));
        economy.collect(7 * Economy.DAY);
        assertEquals(19_487_18, economy.debt(PLAYER), 2);
        assertEquals(economy.debt(PLAYER), economy.overdue(PLAYER));
        economy.collect(1000 * Economy.DAY);
        assertEquals(Economy.HIGHEST_DEBT, economy.debt(PLAYER));
        assertEquals(0, economy.balance(PLAYER), "never below zero");
    }

    @Test
    void theBankTakesWhatThereIsAndLateLoansDoNotRaiseTheLimit() {
        economy.borrow(PLAYER, 10_000_00, 5, 0);
        economy.pay(PLAYER, 9_100_00);
        economy.collect(Economy.DAY);
        assertEquals(0, economy.balance(PLAYER));
        assertEquals(9_900_00, economy.debt(PLAYER), "$1,000 paid, then 10% of the remaining $9,000");
        Economy.Quote quote = economy.quote(quietDay());
        quote.add(ELYTRA, 10, 1);
        quote.accept(PLAYER);
        economy.repay(PLAYER, Long.MAX_VALUE);
        assertEquals(0, economy.debt(PLAYER));
        assertEquals(Economy.FIRST_LIMIT, economy.limit(PLAYER));
    }

    @Test
    void repayingTakesNoMoreThanTheDebtOrTheBalance() {
        assertEquals(0, economy.repay(PLAYER, 500));
        economy.borrow(PLAYER, 1_000_00, 5, 0);
        assertEquals(0, economy.repay(PLAYER, -500));
        assertEquals(400_00, economy.repay(PLAYER, 400_00));
        assertEquals(600_00, economy.repay(PLAYER, Long.MAX_VALUE));
        assertEquals(10000, economy.balance(PLAYER));
        economy.borrow(PLAYER, 1_000_00, 5, 0);
        economy.pay(PLAYER, 1_050_00);
        assertEquals(50_00, economy.repay(PLAYER, Long.MAX_VALUE));
        assertEquals(950_00, economy.debt(PLAYER));
    }

    @Test
    void theBankKeepsHalfOfSalesWhileAnInstallmentIsOverdue() {
        long now = quietDay();
        economy.borrow(PLAYER, 10_000_00, 5, now);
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
        assertEquals(11_000_00 - total / 2, economy.debt(PLAYER));
    }

    @Test
    void loansSurviveARestart() throws IOException {
        economy.borrow(PLAYER, 10_000_00, 5, 0);
        economy.collect(5 * Economy.DAY);
        economy.borrow(PLAYER, 15_000_00, 5, 0);
        assertTrue(economy.isTimerShown(PLAYER));
        economy.switchTimer(PLAYER);
        economy.collect(Economy.DAY);
        economy.save();
        assertFalse(new Economy(dir.resolve("data/economy.properties")).isTimerShown(PLAYER));
        Economy loaded = new Economy(dir.resolve("data/economy.properties"));
        assertEquals(12_000_00, loaded.debt(PLAYER));
        assertEquals(15_000_00, loaded.limit(PLAYER));
        assertEquals(3_000_00, loaded.nextPayment(PLAYER));
        assertEquals(Economy.DAY, loaded.untilPayment(PLAYER, Economy.DAY));
        loaded.collect(5 * Economy.DAY);
        assertEquals(22_500_00, loaded.limit(PLAYER), "the first installment still counts");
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
