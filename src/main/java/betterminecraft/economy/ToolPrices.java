package betterminecraft.economy;

/**
 * Prices of super tools and enchantments, in cents. A player who keeps five
 * different markets busy earns a little under $9,000 an hour, see ToolPricesTest. Contains no Minecraft classes.
 */
public final class ToolPrices {
    /** Included with every super tool. */
    public static final int INCLUDED_EFFICIENCY = 5;
    public static final int INCLUDED_UNBREAKING = 3;

    public static final int MAX_EFFICIENCY = 25;
    /** Fortune VII would make it profitable to buy ore and mine it. Checked by tools/generate_prices.py. */
    public static final int MAX_FORTUNE = 6;

    /** A full repair costs this share of a new tool with the same enchantments. */
    static final double REPAIR_SHARE = 0.10;

    private static final int[] EFFICIENCY = {100, 300, 700, 1400, 2500};
    private static final int[] FORTUNE = {3000, 7000, 15000, 75000, 150000, 300000};
    private static final int[] UNBREAKING = {1000, 2000, 4000};

    private ToolPrices() {
    }

    public static int maxLevel(String enchantment, int vanillaMax) {
        switch (enchantment) {
            case "efficiency":
                return MAX_EFFICIENCY;
            case "fortune":
                return MAX_FORTUNE;
            default:
                return vanillaMax;
        }
    }

    /** Price of going from {@code level - 1} to {@code level}. */
    public static long step(String enchantment, int level) {
        switch (enchantment) {
            case "efficiency":
                return level <= EFFICIENCY.length ? dollars(EFFICIENCY[level - 1])
                    : dollars(Math.round(50 * Math.pow(1.2, level - EFFICIENCY.length)) * 100);
            case "fortune":
                return dollars(FORTUNE[Math.min(level, FORTUNE.length) - 1]);
            case "unbreaking":
                return dollars(UNBREAKING[Math.min(level, UNBREAKING.length) - 1]);
            case "silk_touch":
                return dollars(15000);
            case "mending":
                return dollars(20000);
            default:
                return dollars(1000L * level * level);
        }
    }

    /** Price of all levels up to and including {@code level}. */
    public static long total(String enchantment, int level) {
        long sum = 0;
        for (int i = 1; i <= level; i++) {
            sum += step(enchantment, i);
        }
        return sum;
    }

    /** Price of a super tool without any enchantment. The size of an axe does not matter. */
    public static long base(String kind, int size) {
        switch (kind) {
            case "axe":
                return dollars(18000);
            case "shovel":
                return dollars(new int[] {8000, 18000, 38000, 78000}[size - 2]);
            case "pickaxe":
                return dollars(new int[] {18000, 48000, 108000, 238000}[size - 2]);
            default:
                throw new IllegalArgumentException(kind);
        }
    }

    /** @param damage share of the durability that is used up, from 0 to 1 */
    public static long repair(long newPrice, double damage) {
        return (long) Math.ceil(newPrice * REPAIR_SHARE * damage);
    }

    private static long dollars(long amount) {
        return amount * 100;
    }
}
