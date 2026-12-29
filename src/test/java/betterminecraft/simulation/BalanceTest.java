package betterminecraft.simulation;

import static org.junit.jupiter.api.Assertions.assertTrue;

import betterminecraft.economy.Exchange;
import betterminecraft.economy.Exchange.Company;
import betterminecraft.power.Machine;
import org.junit.jupiter.api.Test;

/**
 * What must stay true whenever a number of the economy changes. The complete tables come from the classes in
 * betterminecraft.strategies; these are the parts of them that are quick.
 */
class BalanceTest {
    private static final long[] DAYS = {10, 100};

    /** All money in equal parts in all companies, and never anything else. */
    private static Strategy investor(long start) {
        boolean[] bought = {false};
        return world -> {
            if (!bought[0]) {
                bought[0] = true;
                if (start > 0) {
                    world.grant(start);
                }
                long each = world.balance() / Company.values().length;
                for (Company company : Company.values()) {
                    world.stocks.buy(world.economy, world.player, company, world.stocks.affordable(world.player, company, each));
                }
            }
            world.rest(SimWorld.DAY);
        };
    }

    @Test
    void sharesPayALittleAndCanLose() {
        Simulator.Result result = Simulator.run("Investor", 300, DAYS, () -> investor(100_000_00));
        double[] end = result.money[1];
        assertTrue(result.mean(1) > 100_000 && result.mean(1) < 140_000, "mean " + result.mean(1));
        assertTrue(end[end.length / 5] < 100_100, "every fifth loses money, but " + end[end.length / 5]);
        assertTrue(end[0] > 20_000, "nobody loses everything with nine companies, but " + end[0]);
    }

    @Test
    void nobodyGetsRichInTheFirstDaysByWaiting() {
        Simulator.Result shares = Simulator.run("The first $100 in shares", 300, DAYS, () -> investor(0));
        assertTrue(shares.money[0][299] < 250, "best of all worlds " + shares.money[0][299]);
        Simulator.Result gamble = Simulator.run("The first $100 in one company", 300, DAYS, () -> world -> {
            if (world.stocks.shares(world.player, Company.CREEPER) == 0) {
                world.stocks.buy(world.economy, world.player, Company.CREEPER, world.stocks.affordable(world.player, Company.CREEPER, world.balance()));
            }
            world.rest(SimWorld.DAY);
        });
        assertTrue(gamble.money[0][299] < 1000, "best of all worlds " + gamble.money[0][299]);
    }

    @Test
    void buyingAndSellingAllDayRuins() {
        Simulator.Result result = Simulator.run("Day trader", 40, DAYS, () -> new Strategy() {
            private boolean ready;

            @Override
            public void play(SimWorld world) {
                if (!ready) {
                    ready = true;
                    world.grant(100_000_00);
                }
                Company company = Company.values()[world.random.nextInt(Company.values().length)];
                world.stocks.buy(world.economy, world.player, company, world.stocks.affordable(world.player, company, world.balance()));
                world.rest(SimWorld.DAY / 2);
                world.stocks.sell(world.economy, world.player, company, world.stocks.shares(world.player, company));
            }
        });
        assertTrue(result.median(1) < 50_000, "middle world " + result.median(1));
        assertTrue(Exchange.FEE > 0);
    }

    /** Even in a day of work somebody earns more than with the first machine that runs alone. */
    @Test
    void playingPaysFromTheFirstDayOn() {
        Simulator.Result mining = Simulator.run("Mines", 4, new long[] {10}, () -> world -> {
            world.play(Activity.MINE_DEEP, SimWorld.DAY / 2);
            world.sellAll();
        });
        assertTrue(mining.median(0) > 10_000 && mining.median(0) < 80_000, "middle world " + mining.median(0));
        assertTrue(mining.perActiveHour() > Machine.GENERATOR.cents / 100.0, "an hour of work pays for a machine");
    }

    /** 200 chickens that breed all the time must not pay more than work on the fields. */
    @Test
    void breedingWithoutEndPaysNoMoreThanFarming() {
        Simulator.Result chickens = Simulator.run("Breeds", 4, new long[] {10}, () -> world -> {
            world.careers(betterminecraft.jobs.Career.FARMER);
            world.jobs.work(world.economy, "breed", 100);
            world.busy(5);
        });
        Simulator.Result crops = Simulator.run("Farms", 4, new long[] {10}, () -> world -> {
            world.careers(betterminecraft.jobs.Career.FARMER);
            world.play(Activity.CROPS, SimWorld.DAY / 2);
            world.sellAll();
        });
        assertTrue(chickens.median(0) < 1.25 * crops.median(0), chickens.median(0) + " and " + crops.median(0));
    }
}
