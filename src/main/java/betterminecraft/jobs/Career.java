package betterminecraft.jobs;

/** What a player can be. A career pays for work the player does anyway. Contains no Minecraft classes. */
public enum Career {
    MINER("Miner", "Every ore and stone you break pays", "Digs faster with a pickaxe from level 10, and again from 30"),
    HUNTER("Hunter", "Every monster you kill pays", "A kill sometimes drops everything twice"),
    FARMER("Farmer", "Ripe crops, wood, and bred or tamed animals pay", "A harvest sometimes gives twice as much"),
    FISHER("Fisher", "Every catch pays", "Finds more treasure while holding a fishing rod"),
    BUILDER("Builder", "Every building block you place pays", "Reaches further: 1 block at level 10, 2 at 25, 3 at 50"),
    EXPLORER("Explorer", "New land, biomes, structures and treasure chests pay", "Runs faster, up to 25%");

    /** How many of them one player can be at the same time. */
    public static final int MOST_AT_ONCE = 2;
    public static final int HIGHEST_LEVEL = 50;
    /** Every level adds this to the pay, in percent of what level 1 gets. */
    static final int RAISE = 3;
    /** Paid once for reaching a level, multiplied by that level, in cents. */
    static final long LEVEL_BONUS = 50_00;

    public final String title;
    public final String text;
    public final String perk;

    Career(String title, String text, String perk) {
        this.title = title;
        this.text = text;
        this.perk = perk;
    }

    /** For the history: a miner, an explorer. */
    String withArticle() {
        return (this == EXPLORER ? "an " : "a ") + title.toLowerCase(java.util.Locale.ROOT);
    }

    /** Work, in cents of level 1, that it takes from this level to the next. 0 at the end. */
    public static long needed(int level) {
        return level >= HIGHEST_LEVEL ? 0 : (150 + 60 * level) * 100L;
    }

    public static int level(long work) {
        int level = 1;
        while (level < HIGHEST_LEVEL && work >= needed(level)) {
            work -= needed(level);
            level++;
        }
        return level;
    }

    /** Paid for all the levels between these two, in cents. One job can be worth several levels. */
    static long bonus(int before, int after) {
        long cents = 0;
        for (int level = before + 1; level <= after; level++) {
            cents += LEVEL_BONUS * level;
        }
        return cents;
    }

    /** The part of the current level that is done, from 0 to 1. */
    public static double progress(long work) {
        for (int level = 1; level < HIGHEST_LEVEL; level++) {
            if (work < needed(level)) {
                return work / (double) needed(level);
            }
            work -= needed(level);
        }
        return 1;
    }

    /** Percent of the pay of level 1. */
    public static int percent(int level) {
        return 100 + RAISE * (level - 1);
    }

    /** How often, in percent, a hunter or a farmer gets twice as much. */
    public static int luck(int level) {
        return level;
    }

    /** What the perk does at this level, in a few words. */
    public String perkAt(int level) {
        switch (this) {
            case MINER:
                return level < 10 ? "Nothing yet" : level < 30 ? "Haste" : "Haste II";
            case HUNTER:
            case FARMER:
                return luck(level) + "% of the time";
            case FISHER:
                return "Luck " + fishingLuck(level);
            case BUILDER:
                return reach(level) == 0 ? "Nothing yet" : "+" + reach(level) + (reach(level) == 1 ? " block" : " blocks");
            default:
                return "+" + speed(level) + "%";
        }
    }

    static int fishingLuck(int level) {
        return 1 + level / 15;
    }

    static int reach(int level) {
        return level >= 50 ? 3 : level >= 25 ? 2 : level >= 10 ? 1 : 0;
    }

    /** Percent. */
    static int speed(int level) {
        return (level + 1) / 2;
    }
}
