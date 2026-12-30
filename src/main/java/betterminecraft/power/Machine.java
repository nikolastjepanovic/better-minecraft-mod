package betterminecraft.power;

import betterminecraft.economy.Price;
import betterminecraft.economy.PriceTable;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Everything that has to do with electricity, with its price and strength. Energy is measured in E.
 * Contains no Minecraft classes. The balance is checked by PowerPricesTest.
 */
public enum Machine {
    STREET_LIGHT("street_light", "Street Light", 0, 1500, "", "8 blocks high, with an arm over the street", "Switches itself on at night",
        Machine.STREET_USE + " E per second while it shines"),
    DOUBLE_STREET_LIGHT("double_street_light", "Double Street Light", 0, 2500, "", "8 blocks high, with an arm on both sides", "Switches itself on at night",
        2 * Machine.STREET_USE + " E per second while it shines"),
    PARK_LIGHT("park_light", "Park Light", 0, 800, "", "5 blocks high, for paths and gardens", "Switches itself on at night",
        Machine.PARK_USE + " E per second while it shines"),
    CONDUIT("conduit", "Power Conduit", 0, 25, "", "Carries electricity between the blocks it touches"),
    LAMP("lamp", "Electric Lamp", 0, 100, "", "Shines while it has power: " + Machine.LAMP_USE + " E per second"),
    SHIELD("shield", "Energy Shield", 0, 250000, "diamond_block 8, obsidian 64, redstone_block 32, ender_eye 16",
        "Keeps monsters " + Machine.SHIELD_RADIUS + " blocks away, on all sides and below", "Creepers near it do not explode",
        "Lets named and neutral ones pass", Machine.SHIELD_USE + " E per second"),
    RADAR("radar", "Radar", 0, 30000, "gold_block 4, redstone_block 16, ender_eye 4, compass 1",
        "Warns you of monsters within " + Machine.RADAR_RANGE + " blocks", "and makes them glow through walls", Machine.RADAR_USE + " E per second"),
    GENERATOR("generator", "Fuel Generator", 0, 2500, "iron_block 4, redstone 32",
        "Burns coal for " + Machine.GENERATOR_POWER + " E per second", "Coal gives 150 E, charcoal 75 E, a coal block 1,350 E",
        "Holds " + Machine.FUEL_STACKS + " stacks, and hoppers can fill it"),
    SOLAR("solar_panel", "Solar Panel", 0, 12000, "glass 16, lapis_block 4, gold_ingot 32, redstone_block 8, iron_ingot 16",
        Machine.SOLAR_POWER + " E per second in daylight, half in rain", "Needs open sky"),
    WIND("wind_turbine", "Wind Turbine", 0, 15000, "iron_block 16, redstone_block 16, gold_ingot 48",
        "2 to " + Machine.WIND_MAX + " E per second, day and night", "Stronger the higher it stands, and in storms", "Needs open sky and free sides"),
    WATER("water_turbine", "Water Turbine", 0, 15000, "iron_block 16, diamond 10, redstone_block 16",
        Machine.WATER_POWER + " E per second for every side with flowing water", "Up to " + Machine.WATER_MAX + " E per second"),
    BIOREACTOR("bioreactor", "Bioreactor", 0, 20000, "iron_block 8, redstone_block 8, composter 2, bucket 4",
        "Turns crops, leaves and rotten flesh into " + Machine.BIOREACTOR_POWER + " E per second", "Takes them from a chest beside it, too"),
    GEOTHERMAL("geothermal_plant", "Geothermal Plant", 0, 40000, "iron_block 16, obsidian 32, redstone_block 16, gold_block 4, diamond_block 2",
        Machine.LAVA_POWER + " E per second for every lava source in the 3x3 below it", "Up to " + 9 * Machine.LAVA_POWER + " E per second, day and night"),
    LIGHTNING("lightning_collector", "Lightning Collector", 0, 80000, "gold_block 16, diamond_block 2, redstone_block 32",
        "Attracts lightning in a thunderstorm", String.format(java.util.Locale.ROOT, "%,d E per strike. Needs open sky", Machine.STRIKE_ENERGY),
        "Have room in your batteries"),
    REACTOR("nuclear_reactor", "Nuclear Reactor", 0, 400000, "diamond_block 48, iron_block 64, gold_block 32, redstone_block 64, obsidian 64, netherite_ingot 8",
        Machine.REACTOR_POWER + " E per second from Uranium Rods", "Needs water on at least " + Machine.REACTOR_WATER + " sides",
        "Overheats and EXPLODES without it"),
    SMALL_BATTERY("small_battery", "Small Battery", 10_000, 5000, "iron_ingot 16, redstone_block 4, gold_ingot 4", "Stores 10,000 E"),
    MEDIUM_BATTERY("medium_battery", "Medium Battery", 100_000, 20000, "iron_block 4, redstone_block 16, gold_block 4", "Stores 100,000 E"),
    LARGE_BATTERY("large_battery", "Large Battery", 1_000_000, 60000, "diamond_block 2, gold_block 16, redstone_block 64", "Stores 1,000,000 E"),
    HUGE_BATTERY("huge_battery", "Huge Battery", 5_000_000, 120000, "diamond_block 6, gold_block 32, redstone_block 128, obsidian 16", "Stores 5,000,000 E"),
    VAULT("power_vault", "Power Vault", 21_600_000, 250000, "diamond_block 16, gold_block 64, redstone_block 256, obsidian 64",
        "Stores 21,600,000 E", "As much as 40 double chests of portable batteries"),
    MEGA_VAULT("mega_vault", "Mega Vault", 100_000_000, 600000, "netherite_ingot 4, diamond_block 40, gold_block 128, redstone_block 512, obsidian 128",
        "Stores 100,000,000 E", "The largest battery there is"),
    CHARGER("battery_station", "Battery Station", 0, 25000, "iron_block 8, redstone_block 16, hopper 4",
        "Charges everything in the chests beside it:", "portable batteries, weapons and suits",
        "Can also empty portable batteries into the network", String.format(java.util.Locale.ROOT, "%,d E per second", Machine.CHARGER_SPEED)),
    RELAY("dimension_relay", "Dimension Relay", 0, 60000, "obsidian 32, ender_eye 12, diamond_block 2, redstone_block 16",
        "All your relays are connected with each other,", "at any distance and between dimensions", "Place one at your power plant and one at home"),
    SCREEN("control_screen", "Control Screen", 0, 15000, "glass 8, gold_block 2, redstone_block 8, iron_block 2",
        "Shows and switches everything in its network,", "in other dimensions, too"),
    HUB("wireless_hub", "Wireless Hub", 0, 25000, "ender_pearl 16, diamond 4, redstone_block 8",
        "Links everything electric within " + Machine.HUB_RADIUS + " blocks, without conduits", "Hubs reach each other over " + Machine.HUB_LINK + " blocks"),
    LINK("wireless_link", "Portable Wireless Link", Machine.PORTABLE_CAPACITY, 5000, "",
        "Powers one machine of your choice within " + Machine.HUB_RADIUS + " blocks", "Fills up next to a power source and holds 10,000 E",
        "Keeps its energy when you carry it elsewhere"),
    SELLER("grid_exporter", "Grid Exporter", 0, 2500, "gold_ingot 16, redstone_block 4", "Sells electricity for money", "The price is always the same"),
    FURNACE("electric_furnace", "Electric Furnace", 0, 8000, "furnace 1, iron_block 2, redstone_block 2",
        "Smelts five times as fast as a furnace", "and gives the same experience", Machine.SMELT_ENERGY + " E per item"),
    MINER("auto_miner", "Auto Miner", 0, 40000, "diamond_block 2, iron_block 16, redstone_block 16, diamond_pickaxe 1",
        "Finds the ore of your choice while it has power", Machine.MINER_USE + " E per second, a chance every 10 seconds"),
    TELEPORTER("teleporter", "Teleporter", 500_000, 150000, "obsidian 64, ender_eye 16, diamond_block 8",
        "Takes you anywhere in this dimension for 1 E per block", "Stores 500,000 E", "You get a remote that brings you back"),
    FENCE("electric_fence", "Electric Fence", 0, 150, "", "Hurts everything that touches it, you included",
        Machine.FENCE_USE + " E per second", "Fences and conduits next to each other share power"),
    FARM("auto_farm", "Auto Farm", 0, 30000, "diamond_hoe 1, iron_block 12, redstone_block 16, water_bucket 1",
        "Sows, grows and harvests a field of 9x9 around it", "Wheat, carrots, potatoes and beetroot", Machine.FARM_USE + " E per second"),
    MAGNET("item_magnet", "Item Magnet", 0, 30000, "iron_block 8, redstone_block 16, ender_pearl 8, hopper 2",
        "Puts items lying within " + Machine.MAGNET_RADIUS + " blocks into the chests beside it", Machine.MAGNET_USE + " E per second"),
    STORAGE("smart_storage", "Smart Storage", 0, 50000, "iron_block 8, redstone_block 16, hopper 4, ender_pearl 16",
        "Makes one store of all chests, barrels and wardrobes", "that touch it or each other, and keeps them sorted",
        "Stores away what you put into a chest on top of it", Machine.STORAGE_USE + " E per second"),
    REPAIR("repair_station", "Repair Station", 0, 60000, "anvil 2, diamond_block 2, redstone_block 16",
        "Repairs worn items in a chest beside it", "or on players within " + Machine.REPAIR_RADIUS + " blocks",
        "Not for super tools", Machine.REPAIR_USE + " E per second for " + Machine.REPAIR_POINTS + " durability"),
    TURRET("defense_turret", "Defense Turret", 0, 90000, "diamond_block 3, iron_block 16, redstone_block 16, blaze_rod 16",
        "Shoots monsters it can see within " + Machine.TURRET_RANGE + " blocks", "Leaves named and neutral ones alone",
        Machine.TURRET_USE + " E per shot, 1 E per second on watch"),
    ELEVATOR("elevator", "Elevator", 1000, 20000, "iron_block 6, redstone_block 6, ender_pearl 8",
        "Place one on every floor, above each other", "Jump to go up, sneak to go down", Machine.ELEVATOR_USE + " E per ride"),
    BUILDER("builder_station", "Builder Station", 0, 100000, "diamond_block 4, iron_block 16, redstone_block 16, hopper 4",
        "Its drones build whole houses and castles from blueprints", "They take the blocks from all chests that touch it or each other",
        Machine.BUILD_USE + " E per block"),
    DRILL("laser_drill", "Laser Drill", 0, 150000, "diamond_block 6, iron_block 32, redstone_block 32, obsidian 32",
        "Digs everything below it, down to bedrock", "Puts all of it into the chests that touch it or each other", Machine.DRILL_USE + " E per block");

    static final int LAMP_USE = 1;
    static final int STREET_USE = 3;
    static final int PARK_USE = 2;
    public static final int GENERATOR_POWER = 15;
    /** Stacks of coal that fit into a generator. */
    public static final int FUEL_STACKS = 18;
    static final int SOLAR_POWER = 10;
    static final int WIND_MAX = 12;
    static final int WATER_POWER = 4;
    static final int WATER_MAX = 16;
    static final int HUB_RADIUS = 16;
    static final int HUB_LINK = 64;
    static final int SMELT_ENERGY = 20;
    static final int SMELT_SECONDS = 2;
    static final int MINER_USE = 20;
    static final int MINER_SECONDS = 10;
    /** What the miner finds in one attempt is worth this much on average, in cents, whichever ore it looks for. */
    static final long MINER_VALUE = 30_00;
    /** Buy price of 1 E in cents. Nobody can buy it, but the sell price of every market derives from it. */
    static final long ENERGY_CENTS = 12;
    static final int FENCE_USE = 1;
    static final int FENCE_DAMAGE = 3;
    static final int FARM_USE = 12;
    static final int FARM_RADIUS = 4;
    /** Plants harvested or sown per second. */
    static final int FARM_SPEED = 4;
    static final int MAGNET_USE = 3;
    static final int MAGNET_RADIUS = 8;
    public static final int STORAGE_USE = 5;
    public static final int DRILL_USE = 10;
    public static final int BUILD_USE = 5;
    static final int REPAIR_USE = 10;
    static final int REPAIR_POINTS = 2;
    static final int REPAIR_RADIUS = 4;
    static final int TURRET_USE = 100;
    static final int TURRET_RANGE = 12;
    static final int TURRET_DAMAGE = 6;
    static final int ELEVATOR_USE = 10;
    /** Bought in packs of 16. */
    public static final long ELECTRIC_ARROW_CENTS = 25_00;
    static final int SHIELD_USE = 50;
    static final int SHIELD_RADIUS = 24;
    static final int RADAR_USE = 5;
    static final int RADAR_RANGE = 48;
    static final int BIOREACTOR_POWER = 30;
    static final int LAVA_POWER = 3;
    static final int STRIKE_ENERGY = 100_000;
    /** A strike hits each collector once in this many seconds of thunderstorm, on average. */
    static final int STRIKE_SECONDS = 30;
    static final int COLLECTOR_POWER = 2000;
    static final int REACTOR_POWER = 1000;
    static final int REACTOR_WATER = 3;
    /** Half an hour. */
    public static final int ROD_ENERGY = REACTOR_POWER * 1800;
    public static final long ROD_CENTS = 40_000_00;
    static final int CHARGER_SPEED = 2000;
    /** What the bioreactor takes, next to leaves. */
    private static final List<String> ORGANIC = Arrays.asList("wheat", "wheat_seeds", "carrot", "potato", "poisonous_potato", "beetroot",
        "beetroot_seeds", "rotten_flesh", "spider_eye", "apple", "melon_slice", "pumpkin", "sugar_cane", "cactus", "bamboo", "kelp");
    /** Bioreactor fuel costs this much per E, so that bought plants never pay off. */
    private static final int ORGANIC_CENTS = 5;
    public static final int PORTABLE_CAPACITY = 10_000;

    public final String id;
    public final String title;
    /** How much energy it keeps, in E. */
    public final long capacity;
    /** Price of the blueprint, or of the finished block if it needs no materials. */
    public final long cents;
    /** Item names and amounts for building one. Empty if the shop sells it ready to use. */
    public final Map<String, Integer> materials = new LinkedHashMap<>();
    public final String[] description;

    Machine(String id, String title, long capacity, long dollars, String materials, String... description) {
        this.id = id;
        this.title = title;
        this.capacity = capacity;
        this.cents = dollars * 100;
        this.description = description;
        for (String part : materials.split(", ")) {
            if (!part.isEmpty()) {
                this.materials.put(part.split(" ")[0], Integer.parseInt(part.split(" ")[1]));
            }
        }
    }

    public boolean needsBlueprint() {
        return !materials.isEmpty();
    }

    public boolean isBattery() {
        return this == SMALL_BATTERY || this == MEDIUM_BATTERY || this == LARGE_BATTERY || this == HUGE_BATTERY || this == VAULT || this == MEGA_VAULT;
    }

    /** Holds electricity that others can use, or that it needs for something large. */
    public boolean keepsEnergy() {
        return capacity > 0;
    }

    /** Makes electricity. */
    public boolean isPlant() {
        return burnsFuel() || this == SOLAR || this == WIND || this == WATER || this == GEOTHERMAL || this == LIGHTNING;
    }

    /** Has a window of its own. */
    public boolean hasMenu() {
        return !isThin();
    }

    public boolean isStreetLight() {
        return this == STREET_LIGHT || this == DOUBLE_STREET_LIGHT || this == PARK_LIGHT;
    }

    /** A cable or fence with arms towards its neighbors, and no light. */
    public boolean isThin() {
        return this == CONDUIT || this == FENCE;
    }

    /** Can be told not to use electricity, or not to burn fuel. */
    public boolean hasSwitch() {
        return isLinkable() || burnsFuel() || this == LIGHTNING || this == SELLER || this == LINK || this == CHARGER || this == RELAY;
    }

    /** Works all the time and not only once a second, and slower if there is little electricity. */
    public boolean isWorker() {
        return this == DRILL || this == BUILDER;
    }

    /** Has to be fed. */
    public boolean burnsFuel() {
        return this == GENERATOR || this == BIOREACTOR || this == REACTOR;
    }

    /** Makes or stores electricity. The chunks of its network stay loaded, wherever the player is. */
    boolean isSource() {
        return burnsFuel() || this == SOLAR || this == WIND || this == WATER || this == GEOTHERMAL || this == LIGHTNING
            || isBattery() || this == LINK || this == CHARGER;
    }

    /** Can be powered by a wireless link. */
    public boolean isLinkable() {
        return this == LAMP || isStreetLight() || this == FURNACE || this == MINER || this == TELEPORTER || this == FARM || this == MAGNET
            || this == REPAIR || this == TURRET || this == ELEVATOR || this == SHIELD || this == RADAR || this == STORAGE || isWorker();
    }

    /** Keeps its fuel as items, which can be taken out again. */
    public boolean keepsFuel() {
        return this == GENERATOR;
    }

    /** Energy in one item of fuel, 0 if this machine cannot use it. */
    int fuel(String item) {
        if (this == GENERATOR) {
            return coal(item);
        }
        if (this == REACTOR) {
            return item.equals("bmm:uranium_rod") ? ROD_ENERGY : 0;
        }
        Price price = this == BIOREACTOR && (ORGANIC.contains(item) || item.endsWith("_leaves")) ? PriceTable.get("minecraft:" + item) : null;
        return price == null ? 0 : (int) (price.buyCents / ORGANIC_CENTS);
    }

    /** How much fuel fits, in E. */
    long maxFuel() {
        return this == REACTOR ? 8L * ROD_ENERGY : 10_000;
    }

    private static int coal(String item) {
        switch (item) {
            case "coal":
                return 150;
            case "charcoal":
                return 75;
            case "coal_block":
                return 1350;
            default:
                return 0;
        }
    }

    public static Machine byId(String id) {
        for (Machine machine : values()) {
            if (machine.id.equals(id)) {
                return machine;
            }
        }
        return null;
    }
}
