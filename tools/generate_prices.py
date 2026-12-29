#!/usr/bin/env python3
"""Builds src/main/resources/better-minecraft-mod/prices.tsv from vanilla recipes.

usage: python generate_prices.py <folder with <version>.jar client jars>

The price of a crafted item is the cheapest way to make it in ANY supported
Minecraft version, plus a small crafting bonus. Afterwards the script proves
that no chain of recipes turns shop goods into profit, and fails if one does.
"""
import collections
import glob
import json
import math
import os
import re
import sys
import zipfile
from concurrent.futures import ProcessPoolExecutor

HERE = os.path.dirname(os.path.abspath(__file__))
OUT = os.path.join(HERE, "../src/main/resources/better-minecraft-mod/prices.tsv")

CRAFT_BONUS = 1.05
FUEL = 0.2              # kept low: smelting with free fuel must not beat the shop
# Keep in sync with Economy.java
SELL_RATIO = 0.35
USED_RATIO = 0.05
DEMAND_BONUS = 1.5

# Creative-only, technical, or impossible to hold in survival.
NOT_TRADED = re.compile(
    r"air|barrier|bedrock|light|jigsaw|.*structure_(block|void)|.*command_block.*|debug_stick|knowledge_book"
    r"|.*_spawn_egg|spawner|trial_spawner|vault|end_portal_frame|budding_amethyst|reinforced_deepslate"
    r"|petrified_oak_slab|player_head|infested_.*|farmland|dirt_path|grass_path|chorus_plant|test_(block|instance_block)"
    r"|.*_coral_wall_fan")



def ore(least, most):
    """Average drops of an ore: Fortune multiplies them by 1 with weight 2, and by 2, 3, ... with weight 1 each."""
    return lambda level: (least + most) / 2 * (1 + level * (level + 1) / 2 / (level + 2))


# What a block drops: average amount for a Fortune level, then the things it can be sold as and how many
MINED = {
    "coal_ore": (ore(1, 1), ("coal", 1)),
    "iron_ore": (ore(1, 1), ("raw_iron", 1), ("iron_ingot", 1)),
    "copper_ore": (ore(2, 5), ("raw_copper", 1), ("copper_ingot", 1)),
    "gold_ore": (ore(1, 1), ("raw_gold", 1), ("gold_ingot", 1)),
    "diamond_ore": (ore(1, 1), ("diamond", 1)),
    "emerald_ore": (ore(1, 1), ("emerald", 1)),
    "lapis_ore": (ore(4, 9), ("lapis_lazuli", 1)),
    "nether_quartz_ore": (ore(1, 1), ("quartz", 1)),
    "nether_gold_ore": (ore(2, 6), ("gold_nugget", 1), ("gold_ingot", 1 / 9)),
    "amethyst_cluster": (ore(4, 4), ("amethyst_shard", 1)),
    "redstone_ore": (lambda level: 4.5 + level / 2, ("redstone", 1)),
    "glowstone": (lambda level: 4, ("glowstone_dust", 1)),
    "melon": (lambda level: 9, ("melon_slice", 1)),
    "sea_lantern": (lambda level: 5, ("prismarine_crystals", 1)),
    "gravel": (lambda level: 1, ("flint", 1)),
}
MINED.update({"deepslate_" + k: v for k, v in list(MINED.items()) if k.endswith("_ore") and "nether" not in k})

REMAINDER = {"milk_bucket": "bucket", "water_bucket": "bucket", "lava_bucket": "bucket", "honey_bottle": "glass_bottle"}

COLORS = "white|orange|magenta|light_blue|yellow|lime|pink|gray|light_gray|cyan|purple|blue|brown|green|red|black"
WOODS = "oak|spruce|birch|jungle|acacia|dark_oak|mangrove|cherry|pale_oak|poplar|crimson|warped|bamboo"
CATEGORIES = [
    ("treasure", r"elytra|dragon_(egg|head)|.*_(skull|head)|totem_of_undying|heavy_core|.*trial_key|ominous_bottle|goat_horn"
                 r"|disc_fragment_5|music_disc_.*|pottery_shard_.*|.*_pottery_sherd|.*_banner_pattern|.*_smithing_template"
                 r"|nether_star|beacon|conduit|heart_of_the_sea|nautilus_shell|enchanted_(golden_apple|book)|echo_shard"
                 r"|sniffer_egg|sponge|wet_sponge|.*shulker_(box|shell)|end_crystal|.*_map|map|experience_bottle"),
    ("minerals", r".*_ore|coal|charcoal|coal_block|raw_.*|(iron|gold|copper|netherite)_(ingot|nugget|block)|netherite_scrap"
                 r"|ancient_debris|diamond(_block)?|emerald(_block)?|lapis_(lazuli|block)|redstone|quartz|amethyst_.*"
                 r"|.*_amethyst_bud|prismarine_(shard|crystals)|flint|clay_ball|brick|nether_brick|glowstone_dust|obsidian|crying_obsidian"),
    ("combat", r".*_(sword|helmet|chestplate|leggings|boots|horse_armor|nautilus_armor|spear)|bow|crossbow|.*arrow|shield"
               r"|trident|mace|tnt|wind_charge|wolf_armor|firework_.*"),
    ("tools", r".*_(pickaxe|axe|shovel|hoe)|shears|flint_and_steel|fishing_rod|.*bucket|compass|recovery_compass|clock|spyglass"
              r"|brush|lead|name_tag|saddle|.*_on_a_stick|(.*_)?bundle|(.*_)?harness|fire_charge|ender_(pearl|eye)|bone_meal"
              r"|writable_book|written_book"),
    ("redstone", r"redstone_.*|repeater|comparator|(sticky_)?piston|observer|hopper|dispenser|dropper|crafter|lever|tripwire_hook"
                 r"|.*rail|.*minecart|daylight_detector|target|note_block|jukebox|(calibrated_)?sculk_sensor|trapped_chest"
                 r"|(iron|.*copper)_(door|trapdoor)|.*_weighted_pressure_plate|stone_button|stone_pressure_plate"
                 r"|polished_blackstone_(button|pressure_plate)|.*lightning_rod|.*copper_bulb|slime_block|honey_block"),
    ("food", r"wheat|hay_block|.*_seeds|carrot|potato|beetroot|.*_potato|sugar_cane|sugar|pumpkin|carved_pumpkin|melon.*"
             r"|glistering_melon_slice|apple|golden_(apple|carrot)|.*_berries|cocoa_beans|(blue_|brown_)?egg|(cooked_)?(beef|porkchop"
             r"|mutton|chicken|rabbit|cod|salmon)|tropical_fish|pufferfish|bread|cookie|cake|pumpkin_pie|.*_stew|beetroot_soup"
             r"|honey.*|dried_kelp.*|chorus_fruit|popped_chorus_fruit|bamboo|cactus|kelp|nether_wart|pitcher_pod"),
    ("drops", r"leather|rabbit_(hide|foot)|feather|string|ink_sac|glow_ink_sac|bone|rotten_flesh|(fermented_)?spider_eye"
              r"|gunpowder|slime_ball|magma_cream|blaze_(rod|powder)|breeze_rod|ghast_tear|phantom_membrane|.*scute|dragon_breath"
              r"|paper|book|stick|bowl|glass_bottle|.*potion|resin_(clump|brick)|.*_dye|cobweb|brewing_stand|cauldron"),
    ("wood", rf"(stripped_)?({WOODS})_(?!leaves|sapling|fungus|roots|nylium|wart).*|mangrove_roots|muddy_mangrove_roots|stripped_bamboo_block"),
    ("colored", rf"({COLORS})_(wool|carpet|concrete|terracotta|stained_glass|bed|banner|candle|glazed|cushion).*|glass|glass_pane"
                r"|tinted_glass|terracotta|candle|straw_bed"),
    ("nature", r"dirt|coarse_dirt|rooted_dirt|grass.*|podzol|mycelium|mud|.*_nylium|.*sand|gravel|suspicious_.*|clay|.*_leaves"
               r"|.*_sapling|.*propagule|.*azalea.*|.*mushroom.*|.*_(fungus|roots)|.*fern|.*grass|dead_bush|red_shrub|nether_sprouts"
               r"|.*vines?|lily_pad|glow_lichen|.*moss.*|.*bush|.*dripleaf|spore_blossom|dandelion|golden_dandelion|poppy|blue_orchid"
               r"|allium|azure_bluet|.*_tulip|oxeye_daisy|cornflower|lily_of_the_valley|sunflower|lilac|peony|pink_petals|wildflowers"
               r"|leaf_litter|cactus_flower|.*eyeblossom|wither_rose|torchflower|pitcher_plant|chorus_flower|seagrass|sea_pickle"
               r"|.*coral.*|shroomlight|.*wart_block|.*froglight|(brittle_|packed_|blue_)?ice|ice_.*|icicle|snow|snow_block|snowball"
               r"|magma_block|soul_soil|netherrack|end_stone|obsidian|sculk.*|turtle_egg|frogspawn|bee_nest|pointed_dripstone"
               r"|sulfur_spike|bone_block|dried_ghast|creaking_heart"),
    ("decor", r".*(torch|lantern|campfire|chest|barrel|furnace|smoker|_table|loom|composter|anvil|ladder|scaffolding|bookshelf"
              r"|lectern|painting|item_frame|armor_stand|flower_pot|decorated_pot|bell|enchanting|beehive|lodestone|respawn_anchor"
              r"|stonecutter|grindstone|chain|_bars|sign|statue|end_rod|sea_lantern|glowstone|heavy_core)"),
    ("building", r".*"),
]


def bare(name):
    return name.split(":")[-1]


def load(path):
    """Item ids, item tags and recipes of one client jar."""
    jar = zipfile.ZipFile(path)
    names = jar.namelist()
    lang = json.loads(jar.read("assets/minecraft/lang/en_us.json"))
    folder = "assets/minecraft/items/"
    if not any(n.startswith(folder) for n in names):
        folder = "assets/minecraft/models/item/"
    items, tags, recipes = set(), {}, []
    for n in names:
        if not n.endswith(".json"):
            continue
        if n.startswith(folder):
            i = n[len(folder):-5]
            if f"item.minecraft.{i}" in lang or f"block.minecraft.{i}" in lang:
                items.add(i)
        elif m := re.match(r"data/minecraft/tags/items?/(.*)\.json$", n):
            tags[m[1]] = json.loads(jar.read(n))["values"]
        elif re.match(r"data/minecraft/recipes?/", n):
            recipes.append(json.loads(jar.read(n)))

    def tag(name):
        found = set()
        for v in tags.get(bare(name), ()):
            v = v["id"] if isinstance(v, dict) else v
            found |= tag(v[1:]) if v.startswith("#") else {bare(v)}
        return found

    def options(ing):
        if isinstance(ing, list):
            return set().union(*map(options, ing))
        if isinstance(ing, dict):
            if "tag" in ing:
                return tag(ing["tag"])
            ing = ing.get("item", ing.get("id"))
            return options(ing) if ing else set()
        return tag(ing[1:]) if ing.startswith("#") else {bare(ing)}

    parsed, smelting = set(), set()
    for r in recipes:
        kind = bare(r["type"])
        res = r.get("result")
        if kind in ("brewing", "smithing_trim", "crafting_dye", "crafting_imbue") or kind.startswith("crafting_special") or not res:
            continue
        count = r.get("count", 1)
        if isinstance(res, dict):
            count = res.get("count", 1)
            res = res.get("item", res.get("id"))
        extra = 0.0
        if kind == "smelting":
            smelting.update((bare(i), bare(res), r.get("experience", 0)) for i in options(r["ingredient"]))
        if "pattern" in r:
            cells = [c for c in "".join(r["pattern"]) if c != " "]
            need = [r["key"][c] for c in cells]
        elif "ingredients" in r:
            need = r["ingredients"]
        elif "ingredient" in r:
            need = [r["ingredient"]]
            extra = 0.0 if kind == "stonecutting" else FUEL
        else:
            need = [r[k] for k in ("template", "base", "addition", "input", "material") if k in r]
        opts = tuple(sorted(tuple(sorted(options(i))) for i in need))
        if opts and all(opts):
            parsed.add((bare(res), count, opts, extra))
    return items, parsed, smelting


def world_conversions(items):
    """Changes that happen in the world and therefore have no recipe file."""
    for i in items:
        if i.endswith("_concrete"):
            yield i, 1, ((i + "_powder",),), 0.0
        if i.startswith("stripped_") and i[9:] in items:
            yield i, 1, ((i[9:],),), 0.0
        for stage, before in (("exposed_", ""), ("weathered_", "exposed_"), ("oxidized_", "weathered_")):
            if i.startswith(stage):
                src = before + i[len(stage):]
                yield i, 1, (("copper_block" if src == "copper" else src,),), 0.1
    yield "chipped_anvil", 2, (("anvil",),), 0.0
    yield "damaged_anvil", 4, (("anvil",),), 0.0


def cost(recipe, value):
    _, count, need, extra = recipe
    total = extra
    for opts in need:
        total += min(value.get(o, math.inf) - value.get(REMAINDER.get(o), 0) for o in opts)
    return total / count


def main():
    jars = glob.glob(os.path.join(sys.argv[1], "*.jar"))
    items, recipes, smelting = set(), set(), {}
    with ProcessPoolExecutor(8) as pool:
        for i, r, s in pool.map(load, sorted(jars)):
            items |= i
            recipes |= r
            smelting.update((i, (o, xp)) for i, o, xp in sorted(s))
    recipes |= set(world_conversions(items))
    recipes = sorted(recipes)

    rules = []
    for line in open(os.path.join(HERE, "base_prices.txt"), encoding="utf-8"):
        parts = line.split("#")[0].split()
        if parts:
            rules.append((re.compile(parts[0]), float(parts[1]), set(parts[2:])))
    base, flags = {}, collections.defaultdict(set)
    traded = {i for i in items if not NOT_TRADED.fullmatch(i)}
    unused = set(range(len(rules)))
    for i in traded:
        for n, (rx, price, fl) in enumerate(rules):
            if rx.fullmatch(i):
                base[i], flags[i] = price, fl
                unused.discard(n)
                break

    # Cheapest way to obtain each item; "via" remembers the recipe for the market lookup.
    value, via = dict(base), {}
    changed = True
    while changed:
        changed = False
        for r in recipes:
            new = cost(r, value) * CRAFT_BONUS
            if r[0] in traded and new < value.get(r[0], math.inf) - 1e-9:
                value[r[0]], via[r[0]] = new, r
                changed = True

    # Everything made mostly from one material shares that material's demand,
    # so converting ingots to blocks or tools does not dodge a flooded market.
    def market(item, seen=()):
        if item in base and item not in via or item in seen or item not in via:
            return item
        opts = max(via[item][2], key=lambda o: min(value.get(x, math.inf) for x in o))
        return market(min(opts, key=lambda x: (value.get(x, math.inf), not x.startswith("oak"), x)), seen + (item,))

    missing = sorted(traded - set(value))
    buy = {i: math.ceil(round(v * 100, 4)) for i, v in value.items()}
    get = {i: float(b) for i, b in buy.items() if "sell" not in flags[i]}
    changed = True
    while changed:
        changed = False
        for r in recipes:
            c = cost((r[0], r[1], r[2], 0.0), get)
            if c < get.get(r[0], math.inf) - 1e-9:
                get[r[0]] = c
                changed = True
    best = {i: buy[i] * (USED_RATIO if "used" in flags[i] else SELL_RATIO) * DEMAND_BONUS / get[i] for i in buy if i in get}
    worst = max(best, key=best.get)
    print(f"{len(items)} items in {len(jars)} versions, {len(value)} priced, {len(items - traded)} not traded")
    print(f"closest to an exploit: {worst} pays back {best[worst]:.0%} of what it costs to make")
    for n in sorted(unused):
        print("rule matches nothing:", rules[n][0].pattern)
    if missing:
        sys.exit("no price for: " + " ".join(missing))
    if best[worst] >= 0.95:
        sys.exit("profit loop: " + ", ".join(i for i in best if best[i] >= 0.95))

    # Buying ore and mining it must not pay either, not even with the best Fortune from /upgrade.
    source = open(os.path.join(HERE, "../src/main/java/betterminecraft/economy/ToolPrices.java"), encoding="utf-8").read()
    fortune = int(re.search(r"MAX_FORTUNE = (\d+)", source).group(1))
    for block, drops in MINED.items():
        amount, *products = drops
        payback = amount(fortune) * max(buy[p] * n for p, n in products) * SELL_RATIO * DEMAND_BONUS / buy[block]
        if payback >= 1:
            sys.exit(f"profit loop: mining {block} with Fortune {fortune} pays back {payback:.0%}")

    os.makedirs(os.path.dirname(OUT), exist_ok=True)
    with open(OUT, "w", encoding="utf-8", newline="\n") as f:
        f.write("# Generated by tools/generate_prices.py. Do not edit; change tools/base_prices.txt instead.\n")
        f.write("# item\tbuy price in cents\tmarket\tcategory\tflags\n")
        for i in sorted(value):
            cat = next(c for c, rx in CATEGORIES if re.fullmatch(rx, i))
            f.write("\t".join((i, str(buy[i]), market(i), cat, ",".join(sorted(flags[i])))) + "\n")
    with open(os.path.join(os.path.dirname(OUT), "smelting.tsv"), "w", encoding="utf-8", newline="\n") as f:
        f.write("# Generated by tools/generate_prices.py: what the Electric Furnace turns into what, and the experience for it.\n")
        f.write("".join(f"{a}\t{b}\t{xp:g}\n" for a, (b, xp) in sorted(smelting.items())))


if __name__ == "__main__":
    main()
