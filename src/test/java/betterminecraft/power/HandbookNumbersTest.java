package betterminecraft.power;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import betterminecraft.blueprint.Designs;
import betterminecraft.economy.Economy;
import betterminecraft.economy.Exchange;
import betterminecraft.furniture.Art;
import betterminecraft.jobs.Career;
import betterminecraft.travel.Homes;
import betterminecraft.vehicle.ElectricVehicle;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Every number in the handbook has to be the one in the code. */
class HandbookNumbersTest {
    /** Numbers that are no numbers of the code: headings of a list, drawings, advice, and what follows from the game itself. */
    private static final String[] ADVICE = {
        "Place the turbine on flat, solid ground with 3 free blocks on all sides", "Empty a water bucket 2 blocks away", "touches all 4 sides", "Dig a hole of 3x3 blocks, one deep",
        "in the 3x3 blocks right below it", "Fill it with 9 buckets of lava", "At least 3 of its 6 sides", "Put water on all 4 sides", "on at least 2 of its 4 sides",
        "A shaft of 3x3 from height 64 fits into one double chest", "3 blocks wide", "Air on at least 2"};

    private static String text;

    @BeforeAll
    static void load() throws Exception {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        try (InputStream in = Machine.class.getResourceAsStream("/betterminecraft/handbook.txt")) {
            text = new String(in.readAllBytes(), StandardCharsets.UTF_8).replace("\r", "");
        }
    }

    private static long number(Class<?> type, String name) throws Exception {
        Field field = type.getDeclaredField(name);
        field.setAccessible(true);
        return ((Number) field.get(null)).longValue();
    }

    private static double decimal(Class<?> type, String name) throws Exception {
        Field field = type.getDeclaredField(name);
        field.setAccessible(true);
        return field.getDouble(null);
    }

    private static String e(long energy) {
        return String.format(Locale.ROOT, "%,d E", energy);
    }

    private static String dollars(long cents) {
        return String.format(Locale.ROOT, "$%,d", cents / 100);
    }

    /** What the handbook says, by the title of its chapter, made from the numbers of the code. */
    private static List<String[]> facts() throws Exception {
        List<String[]> facts = new ArrayList<>();
        java.util.function.BiConsumer<String, String> fact = (title, line) -> facts.add(new String[] {title, line});
        fact.accept("Your first network", "Buy the Fuel Generator, for " + dollars(Machine.GENERATOR.cents));
        fact.accept("Connections", "A Wireless Hub within " + Machine.HUB_RADIUS + " blocks");
        fact.accept("Moving machines", decimal(PowerGrid.class, "SALVAGE") == 0.5 ? "An explosion drops it with half of that" : "?");
        fact.accept("Which one first?", "Generator " + Machine.GENERATOR_POWER + ", " + dollars(Machine.GENERATOR.cents));
        fact.accept("Which one first?", "Solar " + Machine.SOLAR_POWER + ", " + dollars(Machine.SOLAR.cents));
        fact.accept("Which one first?", "Wind up to " + Machine.WIND_MAX + ", " + dollars(Machine.WIND.cents));
        fact.accept("Which one first?", "Water up to " + Machine.WATER_MAX + ", " + dollars(Machine.WATER.cents));
        fact.accept("Which one first?", "Bioreactor " + Machine.BIOREACTOR_POWER + ", " + dollars(Machine.BIOREACTOR.cents));
        fact.accept("Which one first?", "Geothermal " + 9 * Machine.LAVA_POWER + ", " + dollars(Machine.GEOTHERMAL.cents));
        fact.accept("Which one first?", String.format(Locale.ROOT, "Reactor %,d, ", Machine.REACTOR_POWER) + dollars(Machine.REACTOR.cents));
        fact.accept("Fuel Generator", "Burns coal for " + Machine.GENERATOR_POWER + " E per second");
        fact.accept("Fuel Generator", "Coal: " + e(Machine.GENERATOR.fuel("coal")));
        fact.accept("Fuel Generator", "Charcoal: " + e(Machine.GENERATOR.fuel("charcoal")));
        fact.accept("Fuel Generator", "Coal block: " + e(Machine.GENERATOR.fuel("coal_block")));
        fact.accept("Fuel Generator", "It holds " + Machine.FUEL_STACKS + " stacks");
        fact.accept("Solar Panel", Machine.SOLAR_POWER + " E per second in daylight, " + Machine.SOLAR_POWER / 2 + " in rain, 0 at night");
        fact.accept("Wind Turbine", "2 to " + Machine.WIND_MAX + " E per second");
        fact.accept("Wind Turbine", "At sea level it makes only 2 E. Every 8 blocks higher add 1 E");
        for (int height : new int[] {64, 96, 128, 144}) {
            fact.accept("Wind Turbine", "Height " + height + ": " + e(Math.min(Machine.WIND_MAX, 2 + (height - 64) / 8)));
        }
        fact.accept("Wind Turbine", "never more than " + Machine.WIND_MAX);
        fact.accept("Water Turbine", Machine.WATER_POWER + " E per second for every side");
        fact.accept("Water Turbine", "With 4 sides you get the most: " + e(Machine.WATER_MAX));
        fact.accept("Water Turbine", "If it makes 0 E");
        fact.accept("Bioreactor", Machine.BIOREACTOR_POWER + " E per second from");
        fact.accept("Geothermal Plant", Machine.LAVA_POWER + " E per second for every LAVA SOURCE");
        fact.accept("Geothermal Plant", "up to " + e(9 * Machine.LAVA_POWER));
        fact.accept("Lightning Collector", "about every " + Machine.STRIKE_SECONDS + " seconds");
        fact.accept("Lightning Collector", "Each strike gives " + e(Machine.STRIKE_ENERGY));
        fact.accept("Lightning Collector", "gives off up to " + e(Machine.COLLECTOR_POWER) + " per second");
        fact.accept("Nuclear Reactor", e(Machine.REACTOR_POWER) + " per second, as much as " + Machine.REACTOR_POWER / Machine.SOLAR_POWER + " solar panels");
        fact.accept("Nuclear Reactor", "One Uranium Rod (" + dollars(Machine.ROD_CENTS) + ") lasts for half an hour");
        fact.accept("Nuclear Reactor", "At least " + Machine.REACTOR_WATER + " of its 6 sides");
        fact.accept("Nuclear Reactor", "heats up by 2% every second and EXPLODES at 100%");
        fact.accept("Nuclear Reactor", "cools down by 5% every second");
        fact.accept("Power Conduit", "A thin cable for " + dollars(Machine.CONDUIT.cents));
        fact.accept("Batteries", "Small: " + e(Machine.SMALL_BATTERY.capacity));
        fact.accept("Batteries", "Medium: " + e(Machine.MEDIUM_BATTERY.capacity));
        fact.accept("Batteries", "Large: " + e(Machine.LARGE_BATTERY.capacity));
        fact.accept("Batteries", "a house with 10 lamps and 5 street lights needs about " + e(600 * (10 * Machine.LAMP_USE + 5 * Machine.STREET_USE)));
        fact.accept("Batteries", "Huge: " + e(Machine.HUGE_BATTERY.capacity));
        fact.accept("Vaults", e(Machine.VAULT.capacity) + " in one block, as much as " + Machine.VAULT.capacity / Machine.PORTABLE_CAPACITY / 54 + " double chests");
        fact.accept("Vaults", "Mega Vault: " + e(Machine.MEGA_VAULT.capacity));
        fact.accept("Vaults", "fills it in " + Machine.VAULT.capacity / Machine.REACTOR_POWER / 3600 + " hours");
        fact.accept("Portable Battery", "Small: " + e(Portable.SMALL.capacity));
        fact.accept("Portable Battery", "Large: " + e(Portable.LARGE.capacity));
        fact.accept("Portable Battery", "Huge: " + e(Portable.HUGE.capacity));
        fact.accept("Battery Station", "within " + number(betterminecraft.power.Field.class, "PARKING") + " blocks. " + e(Machine.CHARGER_SPEED) + " per second");
        fact.accept("Wireless Hub", "within " + Machine.HUB_RADIUS + " blocks around it");
        fact.accept("Wireless Hub", "find each other over " + Machine.HUB_LINK + " blocks");
        fact.accept("Wireless Link", "within " + Machine.HUB_RADIUS + " blocks, and holds " + e(Machine.LINK.capacity));
        fact.accept("Electric Furnace", "one item in " + Machine.SMELT_SECONDS + " seconds, five times as fast as a furnace, for " + e(Machine.SMELT_ENERGY));
        fact.accept("Auto Miner", "It uses " + Machine.MINER_USE + " E per second and has a chance every " + Machine.MINER_SECONDS + " seconds");
        fact.accept("Laser Drill", Machine.DRILL_USE + " E for each block");
        int farm = 2 * Machine.FARM_RADIUS + 1;
        fact.accept("Auto Farm", "in the " + farm + "x" + farm + " blocks around it. " + Machine.FARM_USE + " E per second");
        fact.accept("Item Magnet", "within " + Machine.MAGNET_RADIUS + " blocks into the chests beside it. " + Machine.MAGNET_USE + " E per second");
        fact.accept("Smart Storage", Machine.STORAGE_USE + " E per second");
        fact.accept("Smart Storage", "Up to " + Storage.MOST + " chests");
        fact.accept("Builder Station", Machine.BUILD_USE + " E for each block");
        fact.accept("Builder Station", Designs.values().length == 7 ? "There are seven designs" : "?");
        fact.accept("Builder Station", Builder.MOST_DRONES == 8 ? "One to eight drones" : "?");
        fact.accept("Copying buildings", "with the Surveyor (" + dollars(Surveyor.CENTS) + ")");
        fact.accept("Repair Station", "within " + Machine.REPAIR_RADIUS + " blocks. " + Machine.REPAIR_USE + " E per second for " + Machine.REPAIR_POINTS + " durability");
        fact.accept("Elevator", Machine.ELEVATOR_USE + " E per ride");
        fact.accept("Elevator", "enough for " + Machine.ELEVATOR.capacity / Machine.ELEVATOR_USE + " rides");
        fact.accept("Teleporter", "for 1 E per block. It holds " + e(Machine.TELEPORTER.capacity));
        fact.accept("Lamps and lights", "Electric Lamp: " + Machine.LAMP_USE + " E per second");
        fact.accept("Lamps and lights", "Street Light: " + (1 + StreetLight.height(Machine.STREET_LIGHT)) + " blocks high, " + e(Machine.STREET_USE));
        fact.accept("Lamps and lights", "Double Street Light: " + e(2 * Machine.STREET_USE));
        fact.accept("Lamps and lights", "Park Light: " + (1 + StreetLight.height(Machine.PARK_LIGHT)) + " blocks high, " + e(Machine.PARK_USE));
        fact.accept("Lamps and lights", "a hub within " + Machine.HUB_RADIUS + " blocks");
        fact.accept("Electric Fence", Machine.FENCE_USE + " E per second");
        fact.accept("Defense Turret", "within " + Machine.TURRET_RANGE + " blocks. " + Machine.TURRET_USE + " E per shot, and 1 E per second on watch");
        fact.accept("Energy Shield", "Keeps monsters " + Machine.SHIELD_RADIUS + " blocks away");
        fact.accept("Energy Shield", Machine.SHIELD_USE + " E per second");
        fact.accept("Radar", "within " + Machine.RADAR_RANGE + " blocks and makes them glow through walls. " + Machine.RADAR_USE + " E per second");
        EnergyWeapon.Kind raygun = EnergyWeapon.Kind.RAYGUN;
        fact.accept("Weapons", "Raygun: " + raygun.damage + " damage at up to " + raygun.range + " blocks, " + raygun.use + " E per shot");
        fact.accept("Weapons", "for 5 seconds, " + EnergyWeapon.Kind.STUNNER.use + " E per shot");
        long minutes = SuitPiece.CAPACITY / number(Suit.class, "FLYING_USE") / 60;
        fact.accept("Power Suit", "holds " + e(SuitPiece.CAPACITY) + ", enough for " + minutes / 5 * 5 + " minutes");
        fact.accept("Helicopter", ElectricVehicle.Kind.HELICOPTER.minutes(ElectricVehicle.Kind.HELICOPTER.capacity) + " minutes with a full battery");
        fact.accept("Boat", ElectricVehicle.Kind.BOAT.minutes(ElectricVehicle.Kind.BOAT.capacity) + " minutes with a full battery");
        fact.accept("Charging them", "within " + number(betterminecraft.power.Field.class, "PARKING") + " blocks");
        fact.accept("Paintings", "Each of the " + Art.values().length + " paintings");
        fact.accept("Flags", "for " + dollars(betterminecraft.flag.Flag.CENTS) + " each");
        Field heights = betterminecraft.flag.Flag.class.getDeclaredField("HEIGHTS");
        heights.setAccessible(true);
        int[] h = (int[]) heights.get(null);
        fact.accept("Flags", h[0] + ", " + h[1] + ", " + h[2] + ", " + h[3] + " or " + h[4] + " blocks");
        fact.accept("Homes", "Stand still for " + number(betterminecraft.travel.Travel.class, "WAIT") / 20 + " seconds");
        Field prices = Homes.class.getDeclaredField("PRICES");
        prices.setAccessible(true);
        long[] p = (long[]) prices.get(null);
        fact.accept("Homes", "The first home costs " + dollars(p[0]) + ". More of them cost " + dollars(p[1]) + ", " + dollars(p[2]) + ", " + dollars(p[3]) + " and so on, up to " + (Homes.MOST == 9 ? "nine" : "?"));
        fact.accept("After you died", "It costs " + Math.round(100 * decimal(Homes.class, "BACK_SHARE")) + "% of what the things you lost there are worth, at least " + dollars(number(Homes.class, "CHEAPEST_BACK")));
        fact.accept("Buying and selling", "Selling pays " + Math.round(100 * Economy.SOLD_SHARE) + "% of the price");
        fact.accept("Buying and selling", "and " + Math.round(100 * decimal(Economy.class, "USED_RATIO")) + "% for diamond gear and chainmail");
        fact.accept("Buying and selling", "Goods in demand pay " + Math.round(100 * decimal(Economy.class, "DEMAND_BONUS") - 100) + "% more");
        fact.accept("Jobs", Career.values().length == 6 ? "shows six careers" : "?");
        fact.accept("Stock Exchange", Exchange.Company.values().length == 9 ? "shows nine companies" : "?");
        fact.accept("Stock Exchange", String.format(Locale.ROOT, "1,000 shares of Deepslate Mining by %.1f%%", 100 * new Exchange(null).push(Exchange.Company.DEEPSLATE, 1000)));
        fact.accept("Stock Exchange", "every " + Exchange.STEP / 20 + " seconds");
        fact.accept("Stock Exchange", "The bank keeps " + Math.round(100 * Exchange.FEE) + "% of every trade");
        double growth = 100 * decimal(Exchange.class, "GROWTH");
        fact.accept("Stock Exchange", String.format(Locale.ROOT, "Shares grow by about %.2f%% a day, so buying and selling costs as much as %d days bring", growth, Math.round(200 * Exchange.FEE / growth)));
        return facts;
    }

    /** The chapters by title, without the machine that belongs to them. */
    private static String chapter(String title) {
        Matcher matcher = Pattern.compile("(?m)^## " + Pattern.quote(title) + "( = .*)?$").matcher(text);
        assertTrue(matcher.find(), "there is a chapter " + title);
        int end = text.indexOf("\n#", matcher.end());
        return text.substring(matcher.end(), end < 0 ? text.length() : end);
    }

    @Test
    void agreesWithTheCode() throws Exception {
        List<String> wrong = new ArrayList<>();
        for (String[] fact : facts()) {
            if (!chapter(fact[0]).contains(fact[1])) {
                wrong.add(fact[0] + ": " + fact[1]);
            }
        }
        assertEquals(List.of(), wrong);
    }

    /** A number that somebody adds has to be added above, too. */
    @Test
    void noNumberIsLeftOut() throws Exception {
        String rest = text.replaceAll("(?m)^[|{].*$", "").replaceAll("(?m)^\\d+\\. ", "").replaceAll("(?m)^## .*$", "");
        List<String> known = new ArrayList<>(List.of(ADVICE));
        facts().forEach(fact -> known.add(fact[1]));
        known.sort(java.util.Comparator.comparingInt(line -> -line.length()));
        for (String line : known) {
            rest = line.isEmpty() ? rest : rest.replace(line, "");
        }
        List<String> left = rest.lines().filter(line -> line.matches(".*\\d.*")).toList();
        assertEquals(List.of(), left);
    }
}
