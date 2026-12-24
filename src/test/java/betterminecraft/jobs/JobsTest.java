package betterminecraft.jobs;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import betterminecraft.economy.Economy;
import betterminecraft.economy.Money;
import java.io.IOException;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class JobsTest {
    private static final UUID PLAYER = new UUID(1, 2);
    /** The highest bonus applies to the half that comes on payday. */
    private static final double WITH_BONUS = 1 + Economy.bonus(1000) / 100.0 / 2;

    @TempDir
    Path dir;
    private JobBoard board;
    private Economy economy;

    @BeforeEach
    void setUp() throws IOException {
        board = new JobBoard(dir.resolve("jobs.properties"), new Random(5));
        economy = new Economy(dir.resolve("economy.properties"));
    }

    private List<Offer> offers(Job.Type type, long day) {
        return board.offers(PLAYER, type, day * Economy.DAY, job -> true, job -> 0);
    }

    @Test
    void thereAreManyJobsOfEveryType() {
        assertTrue(JobTable.all().size() >= 700, "only " + JobTable.all().size());
        for (Job.Type type : Job.Type.values()) {
            System.out.println(type + " " + JobTable.of(type).size());
            assertTrue(JobTable.of(type).size() >= 30);
            assertTrue(JobTable.of(type).stream().filter(job -> job.need.isEmpty()).count() >= 12, "beginners need a choice of " + type);
        }
    }

    @Test
    void everyJobIsWellFormed() {
        Set<String> titles = new HashSet<>();
        for (Job job : JobTable.all()) {
            assertTrue(job.level >= 1 && job.level <= 4, job.id);
            assertTrue(titles.add(job.title), "title used twice: " + job.title);
            assertFalse(job.describe(job.amount).isEmpty());
            assertTrue(job.id.matches("[^~|]+"), job.id);
            assertEquals(job.goal == Job.Goal.SUPPLY, job.minutes == 0, job.id);
        }
    }

    /** The heart of it: nobody gets richer by buying what a job asks for. */
    @Test
    void goodsForAJobAlwaysCostMoreInTheShopThanTheJobPays() {
        // A crafted thing costs 5% more than its ingredients, so buying those saves at most this much over six steps.
        double cheapest = Math.pow(1 / 1.05, 6);
        for (Job job : JobTable.of(Job.Type.SUPPLY)) {
            for (double size : new double[] {0.75, 1, 1.25, 1.5}) {
                Offer offer = Offer.make(job, size, 0);
                long shop = Offer.price(job).buyCents * offer.amount;
                assertTrue(offer.pay * WITH_BONUS < shop * cheapest, job.id + " pays " + Money.format(offer.pay) + " for " + Money.format(shop));
                assertTrue(offer.pay > shop * 0.55, job.id + " must pay far more than a sale");
                assertTrue(offer.amount <= job.amount);
                assertTrue(offer.pay >= 200_00, job.id + " is not worth it: " + Money.format(offer.pay));
            }
        }
    }

    @Test
    void payIsInProportionToTheWork() {
        for (Job job : JobTable.all()) {
            if (job.goal == Job.Goal.SUPPLY) {
                continue;
            }
            for (double size : new double[] {0.75, 1, 1.5}) {
                Offer offer = Offer.make(job, size, 0);
                double minutes = job.minutes * (offer.amount / (double) job.amount);
                double perMinute = offer.pay / minutes / 100;
                assertTrue(perMinute > 145 && perMinute < 325, job.id + " pays $" + perMinute + " a minute");
                assertTrue(offer.time() >= minutes * 1200 * 1.4, job.id + " leaves too little time");
                assertTrue(offer.fee > 0 && offer.fee < offer.pay * 0.25, job.id);
                assertTrue(job.level > 1 || offer.fee <= 100_00, "beginners can afford " + job.id);
            }
        }
    }

    @Test
    void noJobComesBackBeforeAllOthersWereShown() {
        for (Job.Type type : Job.Type.values()) {
            int jobs = JobTable.of(type).size();
            Set<Job> seen = new HashSet<>();
            int days = jobs / JobBoard.OFFERS;
            for (int day = 0; day < days; day++) {
                for (Offer offer : offers(type, day)) {
                    assertTrue(seen.add(offer.job), offer.job.id + " came back on day " + day);
                }
                assertEquals((day + 1) * JobBoard.OFFERS, seen.size());
            }
            offers(type, days).forEach(offer -> seen.add(offer.job));
            offers(type, days + 1).forEach(offer -> seen.add(offer.job));
            assertEquals(jobs, seen.size(), "and all of them come");
            assertEquals(JobBoard.OFFERS, offers(type, days + 2).size(), "then it starts again");
        }
    }

    @Test
    void offersStayForADayAndWaitUntilSomebodyLooks() {
        List<Offer> today = List.copyOf(offers(Job.Type.HUNTING, 3));
        assertEquals(today, offers(Job.Type.HUNTING, 3));
        assertFalse(today.stream().anyMatch(offers(Job.Type.HUNTING, 9)::contains));
    }

    @Test
    void impossibleJobsAreNotOffered() {
        for (int day = 0; day < 100; day++) {
            for (Offer offer : board.offers(PLAYER, Job.Type.HUNTING, day * Economy.DAY, job -> job.need.isEmpty(), job -> 0)) {
                assertEquals("", offer.job.need);
            }
        }
    }

    private Contract accept(Offer offer) {
        return board.accept(PLAYER, offer, economy, 0, "minecraft:overworld", 0, 0);
    }

    @Test
    void aFinishedJobPaysAndAFailedOneCostsTheFee() {
        Offer offer = Offer.make(JobTable.get("kill:zombie:15"), 1, 0);
        assertEquals(1_050_00, offer.pay);
        Contract contract = accept(offer);
        assertEquals(100_00 - offer.fee, economy.balance(PLAYER));
        assertNull(accept(offer), "only once");
        board.finish(PLAYER, contract, economy);
        assertEquals(100_00 + 525_00, economy.balance(PLAYER));
        assertEquals(525_00, economy.wages(PLAYER));

        offer = Offer.make(JobTable.get("kill:skeleton:12"), 1, 0);
        board.fail(PLAYER, accept(offer), economy);
        assertEquals(625_00 - offer.fee, economy.balance(PLAYER));
        assertEquals(50, economy.success(PLAYER));
        assertTrue(board.contracts(PLAYER).isEmpty());
    }

    @Test
    void threeJobsAtOnceAndNoneWithoutTheFee() {
        for (int i = 0; i < 3; i++) {
            assertNotNull(accept(new Offer(JobTable.get("kill:zombie:15"), 5, 10_00, 100_00, 0)));
        }
        assertNull(accept(new Offer(JobTable.get("kill:zombie:15"), 5, 10_00, 100_00, 0)));
        assertEquals(70_00, economy.balance(PLAYER));
        board.fail(PLAYER, board.contracts(PLAYER).get(0), economy);
        assertNull(accept(new Offer(JobTable.get("kill:zombie:15"), 5, 71_00, 100_00, 0)));
    }

    @Test
    void goodsFromTheShopDoNotCount() {
        Offer offer = null;
        for (int day = 0; offer == null; day++) {
            for (Offer one : offers(Job.Type.SUPPLY, day)) {
                offer = one.job.id.startsWith("supply:wheat:") ? one : offer;
            }
        }
        long price = Offer.price(offer.job).buyCents;
        String market = Offer.price(offer.job).market;
        board.bought(PLAYER, "iron_ingot", 500_00);
        assertEquals(0, offer.boughtGoods());
        board.bought(PLAYER, market, 10 * price);
        assertEquals(10, offer.boughtGoods());
        assertNull(board.forbids(PLAYER, market));
        Contract contract = accept(offer);
        assertEquals(offer.amount + 10, contract.needed());
        assertSame(offer.job, board.forbids(PLAYER, market), "and the shop stops selling them");
        assertNull(board.forbids(PLAYER, "iron_ingot"));
    }

    @Test
    void everythingSurvivesARestart() throws IOException {
        List<Offer> offers = offers(Job.Type.COURIER, 0);
        Contract contract = accept(new Offer(offers.get(0).job, 1000, 50_00, 900_00, 0));
        contract.toX = -700;
        contract.count = 3;
        contract.ruleBase = 77;
        board.save();
        JobBoard loaded = new JobBoard(dir.resolve("jobs.properties"));
        Contract same = loaded.contracts(PLAYER).get(0);
        assertSame(contract.job, same.job);
        assertEquals(contract.deadline, same.deadline);
        assertEquals(-700, same.toX);
        assertEquals(3, same.count);
        assertEquals(77, same.ruleBase);
        assertSame(same, loaded.watched(PLAYER));
        List<Offer> again = loaded.offers(PLAYER, Job.Type.COURIER, 5, job -> true, job -> 0);
        for (int i = 0; i < offers.size(); i++) {
            assertSame(offers.get(i).job, again.get(i).job);
            assertEquals(offers.get(i).pay, again.get(i).pay);
        }
        for (Offer offer : loaded.offers(PLAYER, Job.Type.COURIER, Economy.DAY, job -> true, job -> 0)) {
            assertFalse(offers.stream().anyMatch(o -> o.job == offer.job));
        }
    }

    @Test
    void theArrowPointsFromWhereThePlayerLooks() {
        assertEquals("\u2191", JobTracker.arrow(0));
        assertEquals("\u2192", JobTracker.arrow(90));
        assertEquals("\u2193", JobTracker.arrow(-180));
        assertEquals("\u2190", JobTracker.arrow(630));
    }
}
