package betterminecraft.power;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import betterminecraft.economy.PriceTable;
import org.junit.jupiter.api.Test;

/** Buying fuel must never pay by itself, however it is turned back into money. */
class PowerPricesTest {
    private static final double SELL_RATIO = 0.35;
    private static final double DEMAND_BONUS = 1.5;
    private static final String[] FUELS = {"coal", "charcoal", "coal_block"};

    private static double centsPerEnergy(String fuel) {
        return PriceTable.get("minecraft:" + fuel).buyCents / (double) Machine.GENERATOR.fuel(fuel);
    }

    @Test
    void boughtFuelCannotBeSoldAsElectricity() {
        for (String fuel : FUELS) {
            assertTrue(centsPerEnergy(fuel) > Machine.ENERGY_CENTS * SELL_RATIO, fuel);
        }
    }

    @Test
    void boughtFuelCannotPayForMining() {
        double perEnergy = Machine.MINER_VALUE / (double) (Machine.MINER_USE * Machine.MINER_SECONDS);
        for (String fuel : FUELS) {
            assertTrue(centsPerEnergy(fuel) > perEnergy * SELL_RATIO, fuel);
            // Who only sells on days of demand keeps less than the same electricity earns by itself
            assertTrue(perEnergy * SELL_RATIO * DEMAND_BONUS - centsPerEnergy(fuel) < Machine.ENERGY_CENTS * SELL_RATIO, fuel);
        }
    }

    @Test
    void miningIsWorthMoreThanSellingTheElectricity() {
        assertTrue(Machine.MINER_VALUE > Machine.ENERGY_CENTS * Machine.MINER_USE * Machine.MINER_SECONDS);
    }

    @Test
    void minerFindsTheAverageItPromises() {
        for (String ore : new String[] {"coal", "redstone", "diamond"}) {
            double sum = 0;
            for (int i = 0; i < 100_000; i++) {
                sum += PowerGrid.found(ore, i / 100_000.0);
            }
            assertEquals(Machine.MINER_VALUE, sum / 100_000 * PriceTable.get("minecraft:" + ore).buyCents, 5, ore);
        }
    }

    @Test
    void materialsHavePrices() {
        for (Machine machine : Machine.values()) {
            long value = 0;
            for (String name : machine.materials.keySet()) {
                assertNotNull(PriceTable.get("minecraft:" + name), name);
                value += PriceTable.get("minecraft:" + name).buyCents * machine.materials.get(name);
            }
            System.out.println("MATERIALS " + machine.id + " $" + value / 100);
        }
    }
}
