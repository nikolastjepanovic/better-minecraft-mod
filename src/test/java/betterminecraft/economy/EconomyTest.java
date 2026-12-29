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

    /** An emerald costs $40, and villagers give a diamond pickaxe for about twenty of them. */
    @Test
    void whatVillagersSellBringsLittle() {
        for (String item : new String[] {"diamond_pickaxe", "diamond_chestplate", "diamond_sword", "chainmail_helmet", "chainmail_leggings"}) {
            Price price = PriceTable.get("minecraft:" + item);
            assertEquals(price.buyCents * 0.05, economy.quote(0).add(price, 10, 1) / 10.0, price.buyCents * 0.03, item);
            assertTrue(price.buyable);
        }
        assertEquals(210_00, economy.quote(0).add(PriceTable.get("minecraft:diamond"), 1, 1), 105_00, "diamonds stay what they were");
    }

    @Test
    void sellPriceStaysTheSameHoweverMuchIsSold() {
        long now = quietDay();
        Economy.Quote quote = economy.quote(now);
        long first = quote.add(IRON, 1, 1);
        assertEquals((long) (IRON.buyCents * Economy.SELL_RATIO), first);
        long rest = quote.add(IRON, 640, 1);
        assertEquals(640 * first, rest);
        assertEquals(10000, economy.balance(PLAYER), "a quote alone changes nothing");
        quote.accept(PLAYER);
        assertEquals(10000 + first + rest, economy.balance(PLAYER));

        assertEquals(first, economy.quote(now).add(IRON, 1, 1), "the next sale pays the same");
    }

    /** Spends everything, so that no installment can be paid. */
    private void spendAll() {
        economy.pay(PLAYER, economy.balance(PLAYER), "Test", "paper");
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
        assertEquals(20_000_00, economy.limit(PLAYER));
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
        economy.pay(PLAYER, economy.balance(PLAYER) - before - cents, "Test", "paper");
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
    void weeklyInstallmentsWarnWhenTheMoneyIsNotThere() {
        economy.collect(0);
        economy.borrow(PLAYER, 10_000_00, 5, 7, 0);
        assertEquals(7 * Economy.DAY, economy.untilPayment(PLAYER, 0));
        spendAll();
        assertEquals(1, economy.collect(7 * Economy.DAY - Economy.WARNING).size(), "a warning");
        economy.earn(PLAYER, 12_000_00, "Test", "paper");
        List<Economy.Notice> notices = economy.collect(7 * Economy.DAY);
        assertEquals(1, notices.size());
        assertTrue(notices.get(0).good);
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
        assertEquals(20_000_00, economy.limit(PLAYER), "all of it counts, also when it is repaid early");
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
    void onlyTheAmountCountsNotTheNumberOfPayments() {
        earn(20_000_00);
        for (int parts : new int[] {1, 5, 500}) {
            economy.borrow(PLAYER, 10_000_00, 10, 7, 0); // 10 x $1,370
            for (int i = 1; i <= parts; i++) {
                assertEquals(5_000_00 / parts, economy.repay(PLAYER, 5_000_00 / parts));
                long paid = (long) i * 5_000_00 / parts;
                assertEquals(13_700_00 - paid, economy.debt(PLAYER));
                assertEquals((1 + paid / 1_370_00) * 7 * Economy.DAY, economy.untilPayment(PLAYER, 0));
                assertEquals(1_370_00 - paid % 1_370_00, economy.nextPayment(PLAYER));
            }
            assertEquals(5_370_00, economy.payoff(PLAYER), "however it was split");
            economy.repay(PLAYER, Long.MAX_VALUE);
        }
    }

    /** Like a bill for January that is paid in December: the one for February still comes in February. */
    @Test
    void payingEarlyDoesNotMoveTheDaysOfTheOthers() {
        economy.finishMission(PLAYER, 0, 8, "Test");
        economy.collect(0);
        assertTrue(economy.borrow(PLAYER, 18_000_00, 10, 7, 0)); // 10 x $2,466
        long now = 2 * Economy.DAY + 1234;
        economy.collect(now);
        economy.repay(PLAYER, 2_400_00);
        assertEquals(66_00, economy.nextPayment(PLAYER), "almost all of it: the rest on the same day");
        assertEquals(7 * Economy.DAY - now, economy.untilPayment(PLAYER, now));
        economy.repay(PLAYER, 66_00);
        assertEquals(2_466_00, economy.nextPayment(PLAYER));
        assertEquals(7 * Economy.DAY - now + 7 * Economy.DAY, economy.untilPayment(PLAYER, now), "the time that was left, and seven days");
        long before = economy.balance(PLAYER);
        assertTrue(economy.collect(7 * Economy.DAY).isEmpty(), "the first day is paid already");
        assertEquals(before, economy.balance(PLAYER));
        assertTrue(economy.collect(14 * Economy.DAY).get(0).good);
        assertEquals(before - 2_466_00, economy.balance(PLAYER));
        assertEquals(7 * Economy.DAY, economy.untilPayment(PLAYER, 14 * Economy.DAY));
    }

    @Test
    void theBankTakesWhatItAnnounced() {
        long start = 0;
        for (int count : Economy.INSTALLMENTS) {
            for (long ahead = 0; ahead <= 10_000_00; ahead += 250_00) {
                earn(5_000_00);
                economy.collect(start);
                assertTrue(economy.borrow(PLAYER, 10_000_00, count, 7, start));
                economy.repay(PLAYER, ahead);
                while (economy.debt(PLAYER) > 0) {
                    long announced = economy.nextPayment(PLAYER);
                    long before = economy.balance(PLAYER);
                    start += economy.untilPayment(PLAYER, start);
                    assertEquals(before, economy.balance(PLAYER));
                    economy.collect(start - 1);
                    assertEquals(announced, economy.nextPayment(PLAYER), "the same until the day comes");
                    economy.collect(start);
                    assertEquals(before - announced, economy.balance(PLAYER));
                }
                start += Economy.DAY;
            }
        }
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
        economy.pay(PLAYER, 9_100_00, "Test", "paper");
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
        economy.pay(PLAYER, 1_041_00, "Test", "paper");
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
        assertEquals(250_00, economy.finishMission(PLAYER, 500_00, 1, "Test"), "the same with a mission");
        assertEquals(250_00, economy.balance(PLAYER));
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
    void workPaysAtOnce() {
        long before = economy.balance(PLAYER);
        assertEquals(0, economy.earn(PLAYER, 15_00, "Work as a miner", "iron_pickaxe"));
        assertEquals(before + 15_00, economy.balance(PLAYER));
        assertEquals(0, economy.finishMission(PLAYER, 1_500_00, 1, "Test"));
        assertEquals(before + 1_515_00, economy.balance(PLAYER));
        assertEquals(1, economy.missionsFinished(PLAYER));
    }

    @Test
    void wagesFromOlderVersionsArePaidOut() throws IOException {
        Path file = dir.resolve("wages.properties");
        Files.write(file, ("salt=1\nweek=3\nbalance." + PLAYER + "=100\nwork." + PLAYER + "=60000@4@30@12@SSSF\n").getBytes());
        Economy old = new Economy(file);
        assertEquals(1, old.collect(5).size());
        assertEquals(601_00, old.balance(PLAYER));
        assertEquals(12, old.missionsFinished(PLAYER));
        assertEquals(90_000_00, old.missionLimit(PLAYER));
        assertTrue(old.collect(6).isEmpty(), "only once");
        old.save();
        assertEquals(601_00, new Economy(file).balance(PLAYER));
        assertTrue(new String(Files.readAllBytes(file)).contains("=0@0@30@12@"), "older versions can still read it");
    }

    @Test
    void missionsRaiseTheLimit() {
        economy.finishMission(PLAYER, 0, 2, "Test");
        assertEquals(Economy.FIRST_LIMIT + 6_000_00, economy.limit(PLAYER));
        for (int i = 0; i < 1000; i++) {
            economy.finishMission(PLAYER, 0, 3, "Test");
        }
        assertEquals(Economy.FIRST_LIMIT + Economy.HIGHEST_MISSION_LIMIT, economy.limit(PLAYER));
    }

    @Test
    void loansAndMissionsSurviveARestart() throws IOException {
        economy.collect(0);
        economy.borrow(PLAYER, 10_000_00, 5, 3, 0);
        economy.finishMission(PLAYER, 600_00, 3, "Test");
        economy.died(PLAYER);
        assertTrue(economy.isTimerShown(PLAYER));
        economy.switchTimer(PLAYER);
        assertTrue(economy.isBoardShown(PLAYER));
        assertFalse(economy.toggleBoard(PLAYER));
        economy.collect(3 * Economy.DAY);
        economy.save();
        Economy loaded = new Economy(dir.resolve("data/economy.properties"));
        assertFalse(loaded.isTimerShown(PLAYER));
        assertFalse(loaded.isBoardShown(PLAYER));
        assertTrue(loaded.toggleBoard(PLAYER));
        assertEquals(economy.debt(PLAYER), loaded.debt(PLAYER));
        assertEquals(economy.payoff(PLAYER), loaded.payoff(PLAYER));
        assertEquals(2_190_00, loaded.nextPayment(PLAYER));
        assertEquals(3 * Economy.DAY, loaded.untilPayment(PLAYER, 3 * Economy.DAY));
        assertEquals(economy.balance(PLAYER), loaded.balance(PLAYER));
        assertEquals(1, loaded.missionsFinished(PLAYER));
        assertEquals(9_000_00, loaded.missionLimit(PLAYER));
        assertTrue(loaded.canPostpone(PLAYER));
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
        assertEquals(20_000_00, old.limit(PLAYER));
    }

    @Test
    void aLoanHasToRunForFiveMinutesToRaiseTheLimit() {
        economy.collect(0);
        earn(5_000_00);
        for (long minutes = 4; minutes <= 5; minutes++) {
            economy.borrow(PLAYER, 10_000_00, 3, 7, 0);
            assertEquals(20_000_00, economy.limitAfterLoan(PLAYER));
            economy.collect(minutes * 1200);
            economy.repay(PLAYER, Long.MAX_VALUE);
            assertEquals(0, economy.debt(PLAYER));
            assertEquals(minutes == 4 ? 10_000_00 : 20_000_00, economy.limit(PLAYER));
        }
    }

    @Test
    void loansRepaidBeforeCountOnceMore() throws IOException {
        Path file = dir.resolve("before.properties");
        String loan = "1890000\\t1974049\\t1000000\\t0\\temerald\\tBorrowed from the bank\\n";
        String repaid = "-1662917\\t0\\t1518000\\t0\\tpaper\\tRepaid the loan\\n-244093\\t5\\t1593000\\t0\\tpaper\\tRepaid the loan\\n";
        String start = "salt=1\nbalance." + PLAYER + "=5\nwork." + PLAYER + "=0@0@6@5@\nlimit." + PLAYER + "=1290000\nhistory." + PLAYER + "=";
        Files.write(file, (start + loan + repaid + "\n").getBytes());
        Economy old = new Economy(file);
        assertEquals(10_000_00 + 2 * 2_900_00 + 18_900_00 + 6 * 3_000_00, old.limit(PLAYER));
        old.save();
        assertEquals(old.limit(PLAYER), new Economy(file).limit(PLAYER), "only once");
        // Repaid at once, late, or not yet
        Files.write(file, (start + loan + repaid.replace("1593000", "1200000") + "\n").getBytes());
        assertEquals(10_000_00 + 2 * 2_900_00 + 6 * 3_000_00, new Economy(file).limit(PLAYER));
        Files.write(file, (start + loan + "-5\\t0\\t1100000\\t0\\tpaper\\tPart of a loan installment, all you had\\n" + repaid + "\n").getBytes());
        assertEquals(10_000_00 + 2 * 2_900_00 + 6 * 3_000_00, new Economy(file).limit(PLAYER));
        Files.write(file, (start + loan + repaid + "\nloan." + PLAYER + "=595000@876000@219000@148412@200000@false@3@19000@4@NONE\n").getBytes());
        old = new Economy(file);
        assertEquals(10_000_00 + 2 * 2_900_00 + 6 * 3_000_00, old.limit(PLAYER));
        assertEquals(old.limit(PLAYER) + 10_000_00, old.limitAfterLoan(PLAYER), "the loan of now was $10,000");
        // Nobody gets more than the bank gives
        Files.write(file, (start.replace("1290000", "9000000") + loan + repaid + "\n").getBytes());
        assertEquals(Economy.HIGHEST_LIMIT + 6 * 3_000_00, new Economy(file).limit(PLAYER));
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
        assertEquals(economy.demands(500), loaded.demands(500));
    }

    @Test
    void worldsFromBeforeFixedPricesStillOpen() throws IOException {
        Path file = dir.resolve("old.properties");
        Files.write(file, ("balance." + PLAYER + "=500\nsupply.iron_ingot=90000.0@400\n").getBytes());
        Economy old = new Economy(file);
        assertEquals(500, old.balance(PLAYER));
        long now = 0;
        while (old.isDemanded(IRON.market, now)) {
            now += Economy.DAY;
        }
        assertEquals((long) (IRON.buyCents * Economy.SELL_RATIO), old.quote(now).add(IRON, 1, 1), "at the full price at once");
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

    /** What the history says that was spent and earned since the start. */
    private long sum() {
        return economy.history().of(PLAYER).stream().mapToLong(entry -> entry.cents).sum();
    }

    @Test
    void theHistoryExplainsEveryCent() throws IOException {
        long now = quietDay();
        economy.buy(PLAYER, IRON, 1);
        economy.buy(PLAYER, IRON, 1);
        History.Entry bought = economy.history().of(PLAYER).get(0);
        assertEquals(1, economy.history().of(PLAYER).size(), "the same purchase again is one entry");
        assertEquals("Bought 2 x Iron Ingot", bought.text());
        assertEquals(-2 * IRON.buyCents, bought.cents);
        assertEquals(economy.balance(PLAYER), bought.balance);

        Economy.Quote quote = economy.quote(now);
        quote.add(IRON, 3, 1);
        quote.add(IRON, 2, 0.5);
        quote.add(IRON_BLOCK, 1, 1);
        quote.accept(PLAYER);
        assertEquals("Sold 1 x Iron Block", economy.history().of(PLAYER).get(0).text());
        assertEquals("Sold 5 x Iron Ingot", economy.history().of(PLAYER).get(1).text());
        assertFalse(economy.pay(PLAYER, 1_000_000_00, "Too expensive", "paper"));

        economy.borrow(PLAYER, 5_000_00, 3, 1, now);
        economy.finishMission(PLAYER, 1_000_00, 1, "Dig");
        economy.collect(now + Economy.DAY);
        assertEquals("Loan installment", economy.history().of(PLAYER).get(0).text());
        spendAll();
        economy.collect(now + 2 * Economy.DAY); // overdue from here on
        quote = economy.quote(now);
        quote.add(IRON, 64, 1);
        long kept = quote.accept(PLAYER);
        assertTrue(kept > 0);
        assertEquals(-kept, economy.history().of(PLAYER).get(0).cents, "what the bank keeps is an entry of its own");
        economy.repay(PLAYER, Long.MAX_VALUE);
        assertEquals(economy.balance(PLAYER) - Economy.STARTING_BALANCE, sum());

        economy.save();
        List<History.Entry> before = economy.history().of(PLAYER);
        economy = new Economy(dir.resolve("data/economy.properties"));
        List<History.Entry> after = economy.history().of(PLAYER);
        assertEquals(before.size(), after.size());
        for (int i = 0; i < before.size(); i++) {
            assertEquals(before.get(i).text(), after.get(i).text());
            assertEquals(before.get(i).cents, after.get(i).cents);
            assertEquals(before.get(i).balance, after.get(i).balance);
            assertEquals(before.get(i).time, after.get(i).time);
            assertEquals(before.get(i).icon, after.get(i).icon);
        }
    }

    @Test
    void theHistoryForgetsWhatIsOld() {
        History history = new History();
        for (int i = 0; i < 2 * History.KEPT; i++) {
            history.add(PLAYER, 1, i, 0, 0, "Entry " + i, "paper");
        }
        assertEquals(History.KEPT, history.of(PLAYER).size());
        assertEquals("Entry " + (2 * History.KEPT - 1), history.of(PLAYER).get(0).text());
        history.add(PLAYER, 1, 0, History.TOGETHER, 0, "Entry " + (2 * History.KEPT - 1), "paper");
        assertEquals(1, history.of(PLAYER).get(0).cents, "much later it is a new entry");
        assertTrue(history.of(new UUID(3, 4)).isEmpty());
    }
}
