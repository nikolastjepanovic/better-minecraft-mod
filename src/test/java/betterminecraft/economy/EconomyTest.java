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
