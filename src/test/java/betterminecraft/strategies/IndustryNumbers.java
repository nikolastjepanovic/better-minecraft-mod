package betterminecraft.strategies;

import betterminecraft.economy.Economy;
import betterminecraft.economy.PriceTable;
import betterminecraft.power.Machine;
import betterminecraft.power.PowerGrid;
import betterminecraft.power.SimPower;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.LinkedHashMap;
import java.util.Map;

/** What the machines of the mod make, use and cost, asked from the real classes. Most of it is not public there. */
final class IndustryNumbers {
    /** Blocks that a drill finds in every column from Y 64 to bedrock: a tenth is caves, as in {@link SimPower}. */
    static final double COLUMN = 128 * 0.9;
    /** Wind turbines on a tower that is high enough, and plants with nine sources of lava or water on four sides. */
    static final double WIND = number("WIND_MAX");
    static final double WATER = number("WATER_MAX");
    static final double GEOTHERMAL = 9 * number("LAVA_POWER");
    static final double SOLAR = number("SOLAR_POWER") * SimPower.DAYLIGHT * SimPower.CLEAR;
    static final double GENERATOR = number("GENERATOR_POWER");
    static final double BIOREACTOR = number("BIOREACTOR_POWER");
    static final double REACTOR = number("REACTOR_POWER");
    static final double FARM_USE = number("FARM_USE");
    static final double MINER_USE = number("MINER_USE");

    private IndustryNumbers() {
    }

    private static Object read(Class<?> from, String name) {
        try {
            Field field = from.getDeclaredField(name);
            field.setAccessible(true);
            return field.get(null);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(name, e);
        }
    }

    static double number(String name) {
        return ((Number) read(Machine.class, name)).doubleValue();
    }

    /** What one block of a shaft gives, by item. */
    static Map<String, Double> veins(boolean stone) {
        Map<String, Double> found = new LinkedHashMap<>();
        for (String vein : (String[]) read(SimPower.class, "VEINS")) {
            found.put(vein.split(" ")[0], Double.parseDouble(vein.split(" ")[1]));
        }
        if (stone) { // as in SimPower
            found.put("cobblestone", 0.52);
            found.put("cobbled_deepslate", 0.45);
        }
        return found;
    }

    /** E in one piece of fuel. */
    static int fuel(Machine machine, String item) {
        try {
            Method method = Machine.class.getDeclaredMethod("fuel", String.class);
            method.setAccessible(true);
            return (int) method.invoke(machine, item);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    /** What the shop charges, in dollars. */
    static double price(String item) {
        return PriceTable.get("minecraft:" + item).buyCents / 100.0;
    }

    static double sold(Map<String, Double> items) {
        return items.entrySet().stream().mapToDouble(e -> e.getValue() * price(e.getKey()) * Economy.SOLD_SHARE).sum();
    }

    /** What this many E bring. */
    static double sold(double energy) {
        return energy * PowerGrid.ENERGY.buyCents / 100 * Economy.SOLD_SHARE;
    }

    static double blueprint(Machine machine) {
        return machine.needsBlueprint() ? machine.cents / 100.0 : 0;
    }

    /** One more, without the blueprint, with all material bought. */
    static double again(Machine machine) {
        double sum = machine.needsBlueprint() ? 0 : machine.cents / 100.0;
        for (Map.Entry<String, Integer> e : machine.materials.entrySet()) {
            sum += price(e.getKey()) * e.getValue();
        }
        return sum;
    }

    /** Harvest of an Auto Farm in an hour: one stage a second, ripe after 7 of them, beetroot after 3. One of the seeds is sown again. */
    static Map<String, Double> harvest(String crop) {
        double plants = 3600.0 / (crop.equals("beetroot") ? 3 : 7);
        double extra = 3 * 0.5714286; // of the loot tables of the game
        Map<String, Double> items = new LinkedHashMap<>();
        if (crop.equals("carrot") || crop.equals("potato")) {
            items.put(crop, plants * (1 + extra));
        } else {
            items.put(crop, plants);
            items.put(crop + "_seeds", plants * extra);
        }
        return items;
    }
}
