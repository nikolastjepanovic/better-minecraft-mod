package betterminecraft.strategies;

import betterminecraft.economy.Price;
import betterminecraft.economy.PriceTable;
import betterminecraft.economy.ToolPrices;
import betterminecraft.jobs.Mission;
import betterminecraft.simulation.Activity;
import betterminecraft.simulation.SimWorld;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Work that {@link Activity} does not have, missions with other times, and what tools are worth. Numbers of vanilla Minecraft. */
final class PlayerWork {
    /** Something to do for an hour. As in {@link Activity}, less than 0 is taken and bought if it is missing. */
    record Job(String name, double deaths, Map<String, Double> items, Map<String, Double> work) {
        static Job of(Activity activity) {
            return new Job(activity.name(), activity.deaths, activity.items, activity.work);
        }

        static Job of(String name, double deaths, String items, String work) {
            return new Job(name, deaths, parse(items), parse(work));
        }

        private static Map<String, Double> parse(String text) {
            Map<String, Double> map = new LinkedHashMap<>();
            for (String part : text.isEmpty() ? new String[0] : text.split(", ")) {
                map.put(part.split(" ")[0], Double.parseDouble(part.split(" ")[1]));
            }
            return map;
        }

        /** The same with some numbers changed. */
        Job with(String name, String items, String work) {
            Map<String, Double> newItems = new LinkedHashMap<>(this.items);
            Map<String, Double> newWork = new LinkedHashMap<>(this.work);
            newItems.putAll(parse(items));
            newWork.putAll(parse(work));
            return new Job(name, deaths, newItems, newWork);
        }
    }

    /** Diamond pickaxe with Efficiency V in the caves full of lava below Y -50. A block takes 2.5 seconds, half of the time is for finding and cooling lava. */
    static final Job OBSIDIAN = Job.of("Obsidian, Efficiency V", 0.1, "obsidian 700", "obsidian 700");
    /** A tunnel at Y 15 in the Nether with Efficiency V, about 8,000 blocks long. */
    static final Job DEBRIS = Job.of("Ancient debris, Efficiency V", 0.15, "ancient_debris 25, netherrack 4000", "ancient_debris 25, netherrack 14000");
    /** Spruces with trunks of 2x2 and about 70 logs. */
    static final Job TAIGA = Job.of("Large spruces, Efficiency V", 0.02, "spruce_log 3500, spruce_sapling 40", "spruce_log 3500");
    static final Job TAIGA_SUPER = Job.of("Large spruces, Super Axe", 0.02, "spruce_log 15000, spruce_sapling 1000", "spruce_log 220, extra:spruce_log 14780");
    static final Job OAK_SUPER = Job.of("Oaks, Super Axe", 0, "oak_log 4500, oak_sapling 1000, apple 100", "oak_log 900, extra:oak_log 3600");
    static final Job FISH_LURE = Job.of("Fishing, Lure III", 0, "cod 160, salmon 67, tropical_fish 5, pufferfish 35, enchanted_book 2.7, name_tag 2.7, saddle 2.7, nautilus_shell 2.7, leather 4, string 4, bone 4", "fish 310");
    /** 32 blocks a second: a new square every five seconds. */
    static final Job HELICOPTER = Job.of("Exploring by helicopter", 0.03, "gold_ingot 12, iron_ingot 15, diamond 1, emerald 5", "land 650, ruined_portal 2, village_plains 2, desert_pyramid 0.5, chest 5");
    /** With an elytra. The cities have to be new ones. */
    static final Job END = Job.of("End cities", 0.3, "elytra 2, diamond 12, gold_ingot 30, iron_ingot 40, emerald 12, diamond_chestplate 2, diamond_boots 2, diamond_pickaxe 2", "end_city 4, chest 20, land 150, shulker 25, enderman 4");
    /** As in the activity, but only during the night; by day there is nothing to kill outside. */
    static final Job HUNT_NIGHTS = Job.of("Hunting, nights only", 0.2, "rotten_flesh 18, bone 15, arrow 12, string 8, spider_eye 3, gunpowder 7, ender_pearl 2",
        "zombie 18, skeleton 13, spider 8, creeper 7, enderman 3, witch 0.6");
    /** There are about 60 biomes, and each one pays once in a world. */
    static final Job EXPLORE = Job.of(Activity.EXPLORE).with("Exploring, every biome paid once", "", "biome 0.18");
    static final Job BUILD_OWN = Job.of("Building, own material", 0, "", "build 1200");
    static final Job ANIMALS_OWN = Job.of(Activity.ANIMALS).with("Animals, own wheat", "wheat 0", "");
    /** The cheapest block that counts, placed as fast as the game allows. */
    static final Job PANES = Job.of("Placing glass panes all the time", 0, "glass_pane -15000", "build 15000");

    /** Minutes and success of a mission of each level. */
    enum Skill {
        /** The numbers of the simulator. */
        SIMULATOR(new double[] {7, 10, 15}, new double[] {0.95, 0.85, 0.65}),
        IRON(new double[] {6, 9, 14}, new double[] {0.85, 0.6, 0.3}),
        DIAMOND(new double[] {4, 6, 9}, new double[] {0.97, 0.88, 0.7}),
        SUIT(new double[] {3, 4, 5}, new double[] {0.99, 0.97, 0.93});

        final double[] minutes;
        final double[] success;

        Skill(double[] minutes, double[] success) {
            this.minutes = minutes;
            this.success = success;
        }
    }

    private PlayerWork() {
    }

    // --- working

    private static int whole(SimWorld world, double count) {
        return (int) count + (world.random.nextDouble() < count - (int) count ? 1 : 0);
    }

    /** Like {@link SimWorld#play}, but with less material somebody does less instead of nothing. */
    static void work(SimWorld world, Job job, double minutes, double speed, double luck) {
        for (double left = minutes; left > 0.001; left -= SimWorld.DAY / 2) {
            double part = Math.min(left, SimWorld.DAY / 2);
            double wanted = part / 60 * speed;
            double done = 1;
            for (Map.Entry<String, Double> e : job.items.entrySet()) {
                int needed = (int) Math.ceil(-e.getValue() * wanted);
                int missing = needed - world.owned(e.getKey());
                if (missing > 0) {
                    long each = PriceTable.get("minecraft:" + e.getKey()).buyCents;
                    int bought = (int) Math.min(missing, world.balance() / 2 / each);
                    if (bought > 0) {
                        world.buy(e.getKey(), bought);
                    }
                    done = Math.min(done, world.owned(e.getKey()) / (double) needed);
                }
            }
            double share = wanted * done;
            boolean hunting = !job.work.containsKey("diamond_ore") && (job.work.containsKey("zombie") || job.work.containsKey("farm:zombie"));
            boolean harvest = job.items.containsKey("carrot") || job.work.containsKey("oak_log") || job.work.containsKey("spruce_log");
            boolean ore = job.work.containsKey("diamond_ore");
            job.items.forEach((item, count) -> {
                if (count < 0) {
                    world.take(item, (int) Math.ceil(-count * share));
                } else if (count > 0) {
                    double more = hunting ? world.jobs.drops(true) : harvest ? world.jobs.drops(false) : !ore || item.startsWith("cobble") ? 1
                        : item.equals("redstone") ? 1 + (luck - 1) / 3.6 : luck; // Fortune gives redstone much less
                    world.give(item, count * share * more);
                }
            });
            world.busy(part);
            job.work.forEach((what, count) -> world.jobs.work(world.economy, what, whole(world, count * share)));
            if (world.random.nextDouble() < job.deaths * part / 60) {
                world.die();
            }
        }
    }

    /** What a mission pays a hunter: everybody it sends counts as a monster. Counted from Missions. */
    private static void kills(SimWorld world, Mission mission) {
        int level = mission.level;
        int bandits = 0;
        String boss = "vindicator";
        switch (mission.kind) {
            case BOUNTY: bandits = level + 1; break;
            case BEAST: boss = level == 3 ? "ravager" : "husk"; world.jobs.work(world.economy, "spider", level); break;
            case DELIVERY: bandits = level * (level + 1); boss = ""; break;
            case TREASURE: boss = "husk"; world.jobs.work(world.economy, "skeleton", level + 1); break;
            case DEFENSE:
                for (int wave = 1; wave <= level + 2; wave++) {
                    bandits += level + 1 + wave;
                }
                boss = level == 3 ? "ravager" : "vindicator";
                break;
            default: bandits = 3 * level + 2; boss = "";
        }
        world.jobs.work(world.economy, "pillager", (bandits + 1) / 2);
        world.jobs.work(world.economy, "vindicator", bandits / 2);
        if (!boss.isEmpty()) {
            world.jobs.work(world.economy, boss, 1);
        }
    }

    /** Today's missions, the best paid first or last. The offers of a day are gone when it is over. */
    static void missions(SimWorld world, int easiest, int hardest, Skill skill, boolean hardFirst) {
        long day = world.day();
        List<Mission> offers = new ArrayList<>(world.jobs.offers(world.now));
        offers.sort((a, b) -> hardFirst ? b.level - a.level : a.level - b.level);
        for (Mission mission : offers) {
            if (mission.level < easiest || mission.level > hardest || world.day() != day) {
                continue;
            }
            world.jobs.begin(mission);
            world.busy(skill.minutes[mission.level - 1]);
            if (world.random.nextDouble() < skill.success[mission.level - 1]) {
                world.economy.finishMission(world.player, mission.pay, mission.level, mission.title());
                world.give(mission.item, mission.count);
                kills(world, mission);
            } else if (world.random.nextBoolean()) {
                world.die();
            }
            world.jobs.end();
        }
    }

    static void restOfDay(SimWorld world) {
        world.rest(minutesLeft(world));
    }

    static double minutesLeft(SimWorld world) {
        return SimWorld.DAY - world.now % 24000 / 1200.0;
    }

    // --- tools

    static double fortune(int level) {
        return level == 0 ? 1 : 1.0 / (level + 2) + (level + 1) / 2.0;
    }

    /**
     * Digging a tunnel through deepslate.
     *
     * @param size of the square, 1 for an ordinary pickaxe, which digs a tunnel of 1x2
     * @param haste the level of the effect, from the career
     */
    record Dig(int size, int efficiency, int fortune, int haste) {
        /** Of the time in which somebody is in the mine, the part spent on digging and on ores. Chosen so that 1x2 without enchantments gives the 2,400 blocks an hour of the simulator. */
        private static final double BUSY = 0.71;
        /** Ticks for one ore in the wall, with picking it up. */
        private static final double WALL_ORE = 30;
        /** Ticks lost with every meter, for example a stop of four seconds every 20 meters to stop lava. */
        private static final double TROUBLE = 4;
        /** Ores in every block that comes into view, as in MINE_DEEP. */
        private static final double DENSITY = 133.0 / 9600;
        /** What is picked up while walking through the middle of the tunnel. */
        private static final double[] PICKED_UP = {1, 1, 1, 0.9, 0.75, 0.6};

        double ticksPerBlock() {
            double speed = ((size == 1 ? 8 : 9) + (efficiency == 0 ? 0 : efficiency * efficiency + 1)) * (1 + 0.2 * haste);
            double ticks = Math.ceil(3 * 30 / speed);
            return ticks <= 1 ? 1 : ticks + 6;
        }

        private int seen() {
            return size == 1 ? 8 : size * size + 4 * size;
        }

        private int wall() {
            return size == 1 ? 6 : 4 * size;
        }

        double metersPerHour() {
            double dig = Math.max(ticksPerBlock() * (size == 1 ? 2 : 1), 20 / 4.317);
            return 72000 * BUSY / (dig + wall() * DENSITY * WALL_ORE + TROUBLE);
        }

        double blocksPerHour() {
            return metersPerHour() * (size == 1 ? 2 : size * size);
        }

        /** How many times as many ores as in MINE_DEEP. */
        double ores() {
            return metersPerHour() * seen() * DENSITY / 133;
        }

        double luck() {
            return PlayerWork.fortune(fortune);
        }

        /** The hour in the mine. Only the stone that was hit pays the miner, but every ore does. */
        Job job() {
            double stone = blocksPerHour() * PICKED_UP[size] * 0.96;
            double hits = metersPerHour() * (size == 1 ? 2 : 1);
            Map<String, Double> items = new LinkedHashMap<>();
            Map<String, Double> work = new LinkedHashMap<>();
            Activity.MINE_DEEP.items.forEach((item, count) -> items.put(item, item.startsWith("cobble") ? stone : count * ores()));
            Activity.MINE_DEEP.work.forEach((what, count) -> work.put(what, what.equals("deepslate") ? hits : count * ores()));
            return new Job("Mining", Activity.MINE_DEEP.deaths, items, work);
        }

        long price() {
            long price = ToolPrices.total("efficiency", efficiency) + ToolPrices.total("fortune", fortune);
            return size == 1 ? price : price + ToolPrices.base("pickaxe", size) + ToolPrices.total("unbreaking", ToolPrices.INCLUDED_UNBREAKING);
        }

        /** Cents for the wear of an hour, with Unbreaking III. Ordinary pickaxes have Mending. */
        long repairs() {
            return size == 1 ? 0 : (long) (metersPerHour() * size / 4 / 4062 * ToolPrices.repair(price(), 1));
        }

        /** An hour, or a part of it. */
        void work(SimWorld world, double minutes, double speed) {
            PlayerWork.work(world, job(), minutes, speed, luck());
            if (repairs() > 0) {
                world.spend(Math.min(world.balance(), Math.round(repairs() * speed * minutes / 60)), "Repair");
            }
        }

        /** Dollars an hour at a level of the career, without demand. */
        double perHour(int level) {
            double cents = -repairs();
            Job job = job();
            for (Map.Entry<String, Double> e : job.items.entrySet()) {
                Price price = PriceTable.get("minecraft:" + e.getKey());
                double more = e.getKey().startsWith("cobble") ? 1 : e.getKey().equals("redstone") ? 1 + (luck() - 1) / 3.6 : luck();
                cents += e.getValue() * more * price.buyCents * price.soldShare;
            }
            for (Map.Entry<String, Double> e : job.work.entrySet()) {
                cents += e.getValue() * betterminecraft.jobs.Wages.MINING.get(e.getKey()) * betterminecraft.jobs.Career.percent(level) / 100;
            }
            return cents / 100;
        }
    }
}
