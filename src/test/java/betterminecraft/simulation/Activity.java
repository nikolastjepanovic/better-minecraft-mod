package betterminecraft.simulation;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * What a player does in an hour (three Minecraft days), with diamond tools without enchantments. These are the
 * assumptions of the simulation: numbers of vanilla Minecraft, not of the mod. What it pays comes from the mod.
 */
public enum Activity {
    /** Branch mining near Y -54: 2,400 blocks an hour, and about 12,000 blocks seen. */
    MINE_DEEP(0.05, "cobbled_deepslate 2100, redstone 315, raw_gold 18, raw_iron 25, lapis_lazuli 52, diamond 12",
        "deepslate 2100, redstone_ore 70, gold_ore 18, iron_ore 25, lapis_ore 8, diamond_ore 12"),
    /** Walking through caves. */
    CAVES(0.25, "cobblestone 400, coal 120, raw_copper 210, raw_iron 90, raw_gold 10, redstone 135, lapis_lazuli 52, diamond 4, bone 10, rotten_flesh 12, string 6, gunpowder 4",
        "stone 400, coal_ore 120, copper_ore 60, iron_ore 90, gold_ore 10, redstone_ore 30, lapis_ore 8, diamond_ore 4, zombie 12, skeleton 8, spider 5, creeper 4"),
    /** Harvesting and replanting by hand, 2,000 ripe plants an hour from fields that are large enough. */
    CROPS(0, "carrot 2700, potato 2700", "carrots 1000, potatoes 1000"),
    /** Felling trees and planting new ones. */
    WOOD(0, "oak_log 900, oak_sapling 60, apple 8", "oak_log 900"),
    /** Outside at night. */
    HUNT(0.35, "rotten_flesh 30, bone 25, arrow 20, string 14, spider_eye 5, gunpowder 12, ender_pearl 3",
        "zombie 30, skeleton 22, spider 14, creeper 11, enderman 5, witch 1"),
    /** Killing by hand at a dark room or a spawner. Only 40 kills are paid in full. */
    MOB_FARM(0, "rotten_flesh 400, bone 350, arrow 350, string 100, gunpowder 120", "zombie 18, skeleton 16, creeper 6, farm:zombie 382, farm:skeleton 334, farm:creeper 114"),
    /** 150 catches: 85% fish, 10% junk, 5% treasure. */
    FISH(0, "cod 77, salmon 32, tropical_fish 3, pufferfish 16, enchanted_book 1.3, name_tag 1.3, saddle 1.3, nautilus_shell 1.3, leather 2, string 2, bone 2", "fish 150"),
    /** Feeding, waiting and slaughtering 60 cows. Each pair can breed every five minutes. */
    ANIMALS(0, "wheat -480, beef 480, leather 240", "breed 240"),
    /** Building a house. The material is bought. */
    BUILD(0, "oak_planks -600, stone_bricks -600", "build 1200"),
    /** Running through new land: a new square of 128 blocks every 30 seconds. Each of about 60 biomes pays only once. */
    EXPLORE(0.15, "gold_ingot 12, iron_ingot 15, diamond 1, emerald 5", "land 110, biome 0.18, ruined_portal 1, village_plains 0.7, desert_pyramid 0.3, chest 5");

    /** Deaths in an hour. */
    public final double deaths;
    /** What it brings in an hour, by the name of the item. Less than 0 for what it takes, which is bought. */
    public final Map<String, Double> items;
    /** What is done in an hour, by the names of {@link betterminecraft.jobs.Wages}. */
    public final Map<String, Double> work;

    Activity(double deaths, String items, String work) {
        this.deaths = deaths;
        this.items = parse(items);
        this.work = parse(work);
    }

    private static Map<String, Double> parse(String text) {
        Map<String, Double> map = new LinkedHashMap<>();
        for (String part : text.split(", ")) {
            map.put(part.split(" ")[0], Double.parseDouble(part.split(" ")[1]));
        }
        return map;
    }
}
