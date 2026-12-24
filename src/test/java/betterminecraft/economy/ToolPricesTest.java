package betterminecraft.economy;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ToolPricesTest {
    @Test
    void everyLevelCostsMoreThanTheOneBefore() {
        for (String id : new String[] {"efficiency", "fortune"}) {
            for (int level = 2; level <= ToolPrices.maxLevel(id, 0); level++) {
                assertTrue(ToolPrices.step(id, level) > ToolPrices.step(id, level - 1), id + " " + level);
            }
        }
    }

    @Test
    void biggerToolsCostMore() {
        for (int size = 3; size <= 5; size++) {
            assertTrue(ToolPrices.base("shovel", size) >= 2 * ToolPrices.base("shovel", size - 1));
            assertTrue(ToolPrices.base("pickaxe", size) >= 2 * ToolPrices.base("pickaxe", size - 1));
        }
    }

    @Test
    void repairCostsTenPercentForAFullRepair() {
        assertEquals(1_000_00, ToolPrices.repair(10_000_00, 1));
        assertEquals(250_00, ToolPrices.repair(10_000_00, 0.25));
        assertEquals(1, ToolPrices.repair(1, 0.001), "never free");
    }

    @Test
    void payingNeedsTheMoney(@TempDir Path dir) throws Exception {
        Economy economy = new Economy(dir.resolve("economy.properties"));
        UUID player = new UUID(1, 2);
        assertFalse(economy.pay(player, Economy.STARTING_BALANCE + 1, "Test", "paper"));
        assertFalse(economy.pay(player, -5, "Test", "paper"));
        assertEquals(Economy.STARTING_BALANCE, economy.balance(player));
        assertTrue(economy.pay(player, Economy.STARTING_BALANCE, "Test", "paper"));
        assertEquals(0, economy.balance(player));
    }

    /** Prices are only expensive in relation to this: what a player with several farms can earn. */
    @Test
    void incomeStaysInTheRangeThePricesWereMadeFor(@TempDir Path dir) throws Exception {
        String[] goods = {"minecraft:iron_ingot", "minecraft:coal", "minecraft:oak_log", "minecraft:wheat", "minecraft:gold_ingot"};
        Economy economy = new Economy(dir.resolve("economy.properties"));
        UUID player = new UUID(1, 2);
        long start = economy.balance(player);
        int days = 30;
        for (int day = 0; day < days; day++) {
            Economy.Quote quote = economy.quote(day * Economy.DAY);
            for (String id : goods) {
                Price price = PriceTable.get(id);
                quote.add(price, (int) (3_000_00 / price.buyCents), 1);
            }
            quote.accept(player);
        }
        long perHour = (economy.balance(player) - start) / days * 3; // a day takes 20 minutes
        System.out.println("INCOME PER HOUR " + Money.format(perHour));
        assertTrue(perHour > 5_000_00 && perHour < 20_000_00, Money.format(perHour));
    }
}
