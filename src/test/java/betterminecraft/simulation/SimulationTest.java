package betterminecraft.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import betterminecraft.economy.Economy;
import betterminecraft.economy.Exchange;
import betterminecraft.power.Machine;
import org.junit.jupiter.api.Test;

/** The simulation has to agree with what can be calculated by hand. */
class SimulationTest {
    private static final long[] TEN = {10};

    @Test
    void waitingEarnsNothing() {
        Simulator.Result result = Simulator.run("Waits", 4, TEN, () -> world -> world.rest(7));
        assertEquals(100, result.median(0));
        assertEquals(10 / 3.0, result.hours, 0.001);
        assertEquals(0, result.activeHours);
    }

    /** 1,000 E per second for 12 cents, of which the shop pays 35%, and two rods an hour. */
    @Test
    void aReactorEarnsWhatItsPriceSays() {
        long[] at = new long[2];
        Simulator.run("Reactor", 1, TEN, () -> world -> {
            world.economy.earn(world.player, 1_000_000_00, "Test", "paper");
            assertTrue(world.power.build(Machine.REACTOR) && world.power.build(Machine.SELLER));
            at[0] = world.balance();
            world.rest(9 * SimWorld.DAY);
            at[1] = world.balance();
            world.rest(9 * SimWorld.DAY);
        });
        double hours = 3;
        double rods = Math.ceil(hours * 3600 * 1000 / Machine.ROD_ENERGY) * Machine.ROD_CENTS;
        assertEquals(hours * 3600 * 1000 * 12 * Economy.SOLD_SHARE - rods, at[1] - at[0], 1000);
    }

    @Test
    void aLoanCostsWhatTheBankSays() {
        long[] at = new long[1];
        Simulator.run("Loan", 1, TEN, () -> world -> {
            world.economy.earn(world.player, 1_000_00, "Test", "paper");
            assertTrue(world.economy.borrow(world.player, 10_000_00, 3, 1, world.now));
            world.rest(4 * SimWorld.DAY);
            at[0] = world.balance();
            assertEquals(0, world.missed);
            world.rest(6 * SimWorld.DAY);
        });
        assertEquals(Economy.STARTING_BALANCE + 1_000_00 - 350_00, at[0]);
    }

    @Test
    void theSharesAreThoseOfTheGame() {
        int[] steps = new int[1];
        Simulator.run("Steps", 1, TEN, () -> new Strategy() {
            @Override
            public void play(SimWorld world) {
                world.rest(13);
            }

            @Override
            public void step(SimWorld world) {
                steps[0]++;
            }
        });
        assertEquals(10 * Exchange.STEPS_PER_DAY - 1, steps[0], "after every change of the prices but the last");
    }
}
