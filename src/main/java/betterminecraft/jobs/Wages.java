package betterminecraft.jobs;

import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/** What every kind of work pays at level 1, in cents. Contains no Minecraft classes; names are ids without "minecraft:". */
public final class Wages {
    static final long FISH = 20_00;
    static final long BREED = 15_00;
    static final long TAME = 60_00;
    static final long BUILD = 50;
    /** A square of land, {@link #REGION} blocks wide, that the explorer has never seen. */
    static final long LAND = 10_00;
    static final int REGION = 128;
    static final long BIOME = 100_00;
    static final long CHEST = 75_00;
    /** Any structure that is not in the list. */
    private static final long STRUCTURE = 200_00;
    /** Any monster that is not in the list. */
    private static final long MONSTER = 8_00;

    public static final Map<String, Long> MINING = new HashMap<>();
    /** What a farmer harvests. Those with an age only count when they are ripe. */
    public static final Map<String, Long> HARVEST = new HashMap<>();
    public static final Map<String, Long> HUNTING = new HashMap<>();
    public static final Map<String, Long> STRUCTURES = new HashMap<>();

    static {
        put(MINING, 20, "stone deepslate andesite diorite granite tuff calcite netherrack blackstone basalt end_stone sandstone red_sandstone cinnabar sulfur");
        ore(8_00, "coal");
        ore(8_00, "copper");
        ore(15_00, "iron");
        ore(25_00, "gold");
        ore(12_00, "redstone");
        ore(25_00, "lapis");
        ore(120_00, "diamond");
        ore(150_00, "emerald");
        put(MINING, 8_00, "nether_quartz_ore nether_gold_ore");
        put(MINING, 10_00, "obsidian amethyst_cluster");
        put(MINING, 300_00, "ancient_debris");

        put(HARVEST, 2_00, "wheat carrots potatoes beetroots nether_wart cocoa pumpkin melon");
        put(HARVEST, 1_00, "sugar_cane cactus");
        put(HARVEST, 1_50, "oak_log spruce_log birch_log jungle_log acacia_log dark_oak_log mangrove_log cherry_log pale_oak_log poplar_log crimson_stem warped_stem");

        put(HUNTING, 3_00, "slime magma_cube silverfish endermite vex");
        put(HUNTING, 10_00, "skeleton stray bogged husk drowned cave_spider zombie_villager zombified_piglin piglin");
        put(HUNTING, 15_00, "creeper enderman phantom blaze guardian");
        put(HUNTING, 25_00, "pillager wither_skeleton hoglin zoglin breeze");
        put(HUNTING, 35_00, "vindicator witch shulker ghast");
        put(HUNTING, 100_00, "evoker piglin_brute");
        put(HUNTING, 150_00, "ravager");
        put(HUNTING, 750_00, "elder_guardian");
        put(HUNTING, 2_500_00, "warden wither ender_dragon");

        put(STRUCTURES, 100_00, "ruined_portal shipwreck shipwreck_beached ocean_ruin_cold ocean_ruin_warm buried_treasure nether_fossil");
        put(STRUCTURES, 500_00, "trail_ruins trial_chambers fortress igloo swamp_hut pillager_outpost jungle_pyramid desert_pyramid");
        put(STRUCTURES, 1_000_00, "stronghold monument bastion_remnant ancient_city end_city");
        put(STRUCTURES, 2_000_00, "mansion");
    }

    private Wages() {
    }

    private static void ore(long cents, String name) {
        put(MINING, cents, name + "_ore deepslate_" + name + "_ore");
    }

    private static void put(Map<String, Long> table, long cents, String names) {
        for (String name : names.split(" ")) {
            table.put(name, cents);
        }
    }

    /** Whether this is found by looking for it, unlike the stone around it. */
    static boolean isTreasure(String block) {
        return MINING.getOrDefault(block, 0L) >= 5_00;
    }

    /** @param monster whether the game counts it as one; animals pay nothing */
    static long hunting(String id, boolean monster) {
        return HUNTING.getOrDefault(id, monster ? MONSTER : 0L);
    }

    static long structure(String id) {
        return STRUCTURES.getOrDefault(id, STRUCTURE);
    }

    private static final Set<String> BUILDING = new HashSet<>(Arrays.asList("planks", "stairs", "slab", "bricks", "tiles", "glass", "pane",
        "concrete", "wool", "terracotta", "fence", "gate", "wall", "door", "trapdoor", "lantern", "bookshelf", "bars", "pillar"));
    private static final String[] WORKED = {"polished_", "smooth_", "chiseled_", "cut_", "stripped_"};

    /** Things people build with, but nothing that lies around in the world and is dug up again. */
    static boolean isBuilding(String id) {
        for (String start : WORKED) {
            if (id.startsWith(start)) {
                return true;
            }
        }
        return BUILDING.contains(id.substring(id.lastIndexOf('_') + 1));
    }
}
