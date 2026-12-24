package betterminecraft.jobs;

import java.util.Locale;

/** One line of jobs.txt. Contains no Minecraft classes. */
public final class Job {
    /** What the player chooses from in /jobs. */
    public enum Type {
        HUNTING("Hunting", "Kill monsters and animals"),
        MINING("Mining", "Dig up ores, stone and wood"),
        FARMING("Farming", "Plant, breed, tame and fish"),
        SUPPLY("Supplies", "Bring goods you gathered or made yourself"),
        COURIER("Courier", "Carry a parcel to a far place in time"),
        EXPLORING("Exploring", "Find places and treasure"),
        TRAVELLING("Travelling", "Cover distance in many ways"),
        BUILDING("Building", "Place blocks"),
        CHALLENGE("Challenges", "Odd jobs and special ways to fight");

        public final String title;
        public final String text;

        Type(String title, String text) {
            this.title = title;
            this.text = text;
        }
    }

    public enum Goal { KILL, MINE, PLANT, BREED, TAME, STAT, SUPPLY, DELIVER, BIOME, STRUCTURE, LOOT, HEIGHT, DISTANCE, BUILD, USE }

    /** Fails the job when it is broken. */
    public enum Rule {
        NONE(""),
        UNHURT("Do not take any damage"),
        QUIET("Do not kill anything"),
        NOJUMP("Jump at most " + JobRules.JUMPS + " times"),
        NOSPRINT("Do not sprint"),
        DRY("Do not swim"),
        OVERWORLD("Do not leave the Overworld"),
        NOFLY("Do not fly"),
        SWIFT("There is only half the time");

        public final String text;

        Rule(String text) {
            this.text = text;
        }
    }

    public final Type type;
    public final Goal goal;
    public final String target;
    /** For supplies, the most that is asked for. */
    public final int amount;
    /** How long it takes, roughly. 0 for supplies. */
    public final int minutes;
    /** 1 to 4. */
    public final int level;
    /** What the player must have reached, or an empty text. */
    public final String need;
    public final Rule rule;
    public final String title;
    /** The same in every version of the mod, unless the job itself changes. */
    public final String id;

    Job(Type type, Goal goal, String target, int amount, int minutes, int level, String need, Rule rule, String title) {
        this.type = type;
        this.goal = goal;
        this.target = target;
        this.amount = amount;
        this.minutes = minutes;
        this.level = level;
        this.need = need;
        this.rule = rule;
        this.title = title;
        id = goal.name().toLowerCase(Locale.ROOT) + ":" + target + ":" + amount
            + (rule == Rule.NONE ? "" : ":" + rule.name().toLowerCase(Locale.ROOT));
    }

    /** Several ids that all count, without what follows "=" or "/". */
    public String[] targets() {
        return target.replaceAll("[=/].*", "").split(",");
    }

    /** For a plant: the block it grows as, or null if breaking it again does not matter. */
    String plantedBlock() {
        int at = target.indexOf('=');
        return at < 0 ? null : target.substring(at + 1);
    }

    /** For a fight: how the enemy has to be killed, or an empty text. */
    String way() {
        int at = target.indexOf('/');
        return goal != Goal.KILL || at < 0 ? "" : target.substring(at + 1);
    }

    public String levelName() {
        return new String[] {"Easy", "Medium", "Hard", "Extreme"}[level - 1];
    }

    /** What to do, in one line. */
    public String describe(int count) {
        String many = String.format(Locale.ROOT, "%,d", count);
        switch (goal) {
            case KILL:
                return "Kill " + many + " x " + (targets()[0].equals("monster") ? "any monster" : name()) + way(way());
            case MINE:
                return "Mine " + many + " x " + name();
            case PLANT:
                return targets()[0].equals("bone_meal") ? "Use " + many + " x Bone Meal" : "Plant " + many + " x " + name();
            case BREED:
                return "Breed " + (target.equals("any") ? "animals, " + many + " times" : name() + ", " + many + (count == 1 ? " time" : " times"));
            case TAME:
                return "Tame " + many + " x " + name();
            case SUPPLY:
                return "Bring " + many + " x " + name();
            case DELIVER:
                return "Bring the " + target + " to a place " + many + " blocks away";
            case BIOME:
                return "Go to the biome " + name() + ", far from here";
            case STRUCTURE:
                return "Find: " + pretty(target.replaceAll("[^a-z_].*", "")) + ", far from here";
            case LOOT:
                String place = target.replaceAll("(_treasure|_chest)?[^a-z_].*|_treasure$|_chest$", "");
                return "Open " + many + " full " + (count == 1 ? "chest" : "chests") + (place.isEmpty() ? " anywhere" : ": " + pretty(place));
            case HEIGHT:
                return (target.startsWith("-") ? "Go down to height " : "Climb to height ") + target;
            case DISTANCE:
                return distance(many + " blocks");
            case BUILD:
                return "Place " + many + " x " + name();
            case USE:
                return "Use " + many + " x " + name();
            default:
                return statistic(many);
        }
    }

    private String name() {
        StringBuilder names = new StringBuilder();
        for (String one : targets()) {
            if (!one.startsWith("deepslate_") || targets().length == 1) {
                names.append(names.length() == 0 ? "" : " / ").append(pretty(one));
            }
        }
        return names.toString();
    }

    static String pretty(String id) {
        StringBuilder text = new StringBuilder();
        for (String word : id.split("_")) {
            text.append(text.length() == 0 ? "" : " ").append(word.substring(0, 1).toUpperCase(Locale.ROOT)).append(word.substring(1));
        }
        return text.toString();
    }

    private static String way(String way) {
        switch (way) {
            case "": return "";
            case "hand": return " with your bare hands";
            case "riding": return " while riding";
            case "sneaking": return " while sneaking";
            case "naked": return " without armor";
            case "night": return " at night";
            case "day": return " by day";
            case "rain": return " while it rains";
            case "deep": return " below height 0";
            case "high": return " above height 120";
            case "axe": return " with an axe";
            default: return " with a " + way;
        }
    }

    private String distance(String blocks) {
        switch (target) {
            case "walk_one_cm": return "Walk " + blocks;
            case "sprint_one_cm": return "Sprint " + blocks;
            case "crouch_one_cm": return "Sneak " + blocks;
            case "climb_one_cm": return "Climb " + blocks;
            case "swim_one_cm": return "Swim " + blocks;
            case "walk_under_water_one_cm": return "Walk " + blocks + " under water";
            case "aviate_one_cm": return "Glide " + blocks + " with an elytra";
            case "fall_one_cm": return "Fall " + blocks + " in total";
            case "fly": return "Fly " + blocks + " with the power suit or a drone";
            default: return "Travel " + blocks + " by " + pretty(target.replace("_one_cm", ""));
        }
    }

    private String statistic(String many) {
        switch (target) {
            case "fish_caught": return "Catch " + many + " x anything with a fishing rod";
            case "traded_with_villager": return "Trade " + many + " times with villagers";
            case "raid_win": return "Win a raid";
            case "enchant_item": return "Enchant " + many + " items at an enchanting table";
            case "target_hit": return "Hit a target block " + many + " times";
            case "sleep_in_bed": return "Sleep in a bed " + many + " times";
            case "play_record": return "Play " + many + " music discs";
            case "pot_flower": return "Put " + many + " plants into flower pots";
            case "bell_ring": return "Ring a bell " + many + " times";
            case "damage_blocked_by_shield": return "Block hits with a shield until the bar is full";
            case "jump": return "Jump " + many + " times";
            case "eat_cake_slice": return "Eat " + many + " slices of cake";
            case "clean_armor": return "Wash the dye off " + many + " pieces of armor in a cauldron";
            default: throw new IllegalStateException("No text for " + target);
        }
    }
}
