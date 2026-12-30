package betterminecraft.power;

import static org.junit.jupiter.api.Assertions.assertTrue;

import betterminecraft.economy.Economy;
import betterminecraft.economy.Price;
import betterminecraft.economy.PriceTable;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** What machines earn in the long run. Prices do not fall, so more machines always earn more. Run with a view of the output to tune prices. */
class PowerIncomeTest {
    private static final double DAYS_PER_HOUR = 3600 * 20.0 / Economy.DAY;

    @TempDir
    Path folder;

    /** Dollars per hour from selling this many of each item per hour, twice a Minecraft day, without demand bonus. */
    private double income(Map<Price, Double> perHour) throws Exception {
        Path file = folder.resolve("economy" + Math.random());
        Economy economy = new Economy(file);
        UUID player = new UUID(1, 2);
        int rounds = 120;
        long start = 0;
        for (int i = 0; i < rounds; i++) {
            if (i == rounds / 2) {
                start = economy.balance(player);
            }
            for (Map.Entry<Price, Double> e : perHour.entrySet()) {
                double each = e.getValue() / DAYS_PER_HOUR / 2;
                Economy.Quote quote = economy.quote(i * Economy.DAY / 2);
                quote.add(e.getKey(), (int) ((i + 1) * each) - (int) (i * each), 1);
                quote.accept(player);
            }
        }
        double hours = rounds / 2 / 2 / DAYS_PER_HOUR;
        Files.deleteIfExists(file);
        return (economy.balance(player) - start) / 100.0 / hours;
    }

    private double sell(Price price, double perHour) throws Exception {
        Map<Price, Double> one = new LinkedHashMap<>();
        one.put(price, perHour);
        return income(one);
    }

    private static Price price(String item) {
        return PriceTable.get("minecraft:" + item);
    }

    private static double cost(Machine machine) {
        double cents = machine.cents;
        for (Map.Entry<String, Integer> e : machine.materials.entrySet()) {
            cents += price(e.getKey()).buyCents * e.getValue();
        }
        return cents / 100;
    }

    private static double again(Machine machine) {
        return machine.needsBlueprint() ? cost(machine) - machine.cents / 100.0 : cost(machine);
    }

    private static double report(String what, double cost, double perHour) {
        System.out.printf("INCOME %-44s costs $%,9.0f  earns $%,6.0f an hour  pays back in %.1f hours%n", what, cost, perHour, cost / perHour);
        return cost / perHour;
    }

    @Test
    void investmentsPayBackInReasonableTime() throws Exception {
        double exporter = cost(Machine.SELLER);
        double solarPower = Machine.SOLAR_POWER * 3600 * 0.5;
        double first = report("1 generator with own coal, exporter", cost(Machine.GENERATOR) + exporter, sell(PowerGrid.ENERGY, Machine.GENERATOR_POWER * 3600));
        double solar = report("1 solar panel, exporter", cost(Machine.SOLAR) + exporter, sell(PowerGrid.ENERGY, solarPower));
        report("4 solar panels, exporter", cost(Machine.SOLAR) + 3 * again(Machine.SOLAR) + exporter, sell(PowerGrid.ENERGY, 4 * solarPower));
        report("10 solar panels, exporter", cost(Machine.SOLAR) + 9 * again(Machine.SOLAR) + exporter, sell(PowerGrid.ENERGY, 10 * solarPower));

        double fuelledPower = cost(Machine.GENERATOR) + again(Machine.GENERATOR);
        double miner = report("1 miner (iron), 2 generators with own coal", cost(Machine.MINER) + fuelledPower,
            sell(price("iron_ingot"), PowerGrid.perHour("raw_iron")));
        double farm = report("1 farm (carrots), 2 generators with own coal", cost(Machine.FARM) + fuelledPower,
            sell(price("carrot"), 3600 / 7.0 * 2.7));

        String[] ores = {"coal", "raw_copper", "raw_iron", "raw_gold", "redstone", "lapis_lazuli", "quartz", "emerald", "diamond", "ancient_debris"};
        Map<Price, Double> all = new LinkedHashMap<>();
        for (String ore : ores) {
            all.put(price(ore), PowerGrid.perHour(ore));
        }
        double end = report("10 miners on 10 markets, 40 solar panels", cost(Machine.MINER) + 9 * again(Machine.MINER)
            + cost(Machine.SOLAR) + 39 * again(Machine.SOLAR) + cost(Machine.LARGE_BATTERY) + cost(Machine.HUB), income(all));

        double rods = 3600.0 * Machine.REACTOR_POWER / Machine.ROD_ENERGY * Machine.ROD_CENTS / 100;
        double reactor = report("1 reactor, exporter (rods paid)", cost(Machine.REACTOR) + exporter,
            sell(PowerGrid.ENERGY, Machine.REACTOR_POWER * 3600) - rods);
        double more = report("another reactor", again(Machine.REACTOR),
            sell(PowerGrid.ENERGY, 2 * Machine.REACTOR_POWER * 3600) - sell(PowerGrid.ENERGY, Machine.REACTOR_POWER * 3600) - rods);
        double fed = report("10 miners and 1 reactor", cost(Machine.MINER) + 9 * again(Machine.MINER) + cost(Machine.REACTOR), income(all) - rods * 10 * Machine.MINER_USE / Machine.REACTOR_POWER);
        double lava = report("1 geothermal plant, exporter", cost(Machine.GEOTHERMAL) + exporter, sell(PowerGrid.ENERGY, 9 * Machine.LAVA_POWER * 3600));
        report("5 geothermal plants, exporter", cost(Machine.GEOTHERMAL) + 4 * again(Machine.GEOTHERMAL) + exporter,
            sell(PowerGrid.ENERGY, 5 * 9 * Machine.LAVA_POWER * 3600));
        double bio = report("1 farm feeding 1 bioreactor, exporter", cost(Machine.FARM) + cost(Machine.BIOREACTOR) + exporter,
            sell(PowerGrid.ENERGY, (Math.min(Machine.BIOREACTOR_POWER, 2.7 / 7 * Machine.BIOREACTOR.fuel("carrot")) - Machine.FARM_USE) * 3600));
        // One reactor earns a little more than somebody who plays with the best equipment, which is $64,000 an hour, and not twice that
        assertTrue(sell(PowerGrid.ENERGY, Machine.REACTOR_POWER * 3600) - rods < 75_000);
        assertTrue(reactor > 9 && reactor < 25, "reactor " + reactor);
        assertTrue(more > 4 && more < 12, "more reactors " + more);
        assertTrue(Machine.FARM_USE * 3600 * Machine.ENERGY_CENTS < 3600 / 7.0 * 2.7 * price("carrot").buyCents, "a farm is worth its electricity");
        for (Machine plant : new Machine[] {Machine.WIND, Machine.WATER, Machine.GEOTHERMAL}) {
            double power = plant == Machine.WIND ? 10 : plant == Machine.WATER ? Machine.WATER_MAX : 9 * Machine.LAVA_POWER;
            double next = report("another " + plant.id, again(plant), sell(PowerGrid.ENERGY, power * 3600));
            assertTrue(next > 3 && next < 8, plant.id + " " + next);
        }
        double coal = PowerGrid.perHour("coal") * Machine.GENERATOR.fuel("coal") / 3600;
        int burners = (int) Math.ceil(coal / Machine.GENERATOR_POWER);
        double mined = report("another miner (coal) with " + burners + " generators", again(Machine.MINER) + burners * again(Machine.GENERATOR),
            sell(PowerGrid.ENERGY, (coal - Machine.MINER_USE) * 3600));
        assertTrue(mined > 4 && mined < 8, "a miner that feeds generators is no better than other power plants: " + mined);
        assertTrue(fed > 10 && fed < 60, "reactor with miners " + fed);
        assertTrue(lava > first && lava < 60, "lava " + lava);
        assertTrue(bio > first, "bioreactor " + bio);

        assertTrue(first > 3 && first < 8, "the first investment pays back in an evening or two, not " + first);
        assertTrue(solar > first, "power without fuel costs more time");
        assertTrue(miner > first && miner < 40, "miner " + miner);
        assertTrue(farm > first && farm < 40, "farm " + farm);
        assertTrue(end > 10 && end < 40, "endgame " + end);
    }

    @Test
    void boughtFuelCannotPayForFarming() {
        double carrots = 2.7 / 7 * price("carrot").buyCents / Machine.FARM_USE; // cents per E, one stage of seven each second
        for (String fuel : new String[] {"coal", "charcoal", "coal_block"}) {
            double each = price(fuel).buyCents / (double) Machine.GENERATOR.fuel(fuel);
            assertTrue(each > carrots * 0.35, fuel);
            assertTrue(carrots * 0.35 * 1.5 - each < Machine.ENERGY_CENTS * 0.35, fuel + " on days of demand");
        }
    }

    @Test
    void everythingElectricIsExpensive() {
        for (Machine machine : Machine.values()) {
            System.out.printf("COST %-18s blueprint $%,8.0f  each $%,8.0f%n", machine.id, machine.needsBlueprint() ? machine.cents / 100.0 : 0, again(machine));
        }
    }
}
