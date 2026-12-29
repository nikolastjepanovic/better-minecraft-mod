package betterminecraft.strategies;

import betterminecraft.economy.Economy;
import betterminecraft.economy.Exchange;
import betterminecraft.economy.SimMoney;
import betterminecraft.economy.ToolPrices;
import betterminecraft.jobs.Career;
import betterminecraft.jobs.Careers;
import betterminecraft.jobs.SimJobs;
import betterminecraft.jobs.Wages;
import betterminecraft.power.Machine;
import betterminecraft.simulation.Activity;
import betterminecraft.simulation.SimWorld;
import betterminecraft.simulation.Simulator;
import betterminecraft.simulation.Strategy;
import betterminecraft.vehicle.ElectricVehicle;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/** Every way that was found to get money without earning it. Prints all tables again from the classes of the mod. */
public final class CheaterTable {
    /** What an hour of honest play brings at most, in dollars. It comes from the simulation of the best activity. */
    private static double honest;
    private static final Map<String, Long> SINGLE = new HashMap<>();

    private CheaterTable() {
    }

    /** Pay for one piece of work, in cents, from the real careers. */
    static synchronized double wage(String what, int level) {
        long first = SINGLE.computeIfAbsent(what, w -> {
            String name = w.replace("farm:", "");
            long known = Wages.MINING.getOrDefault(name, Wages.HARVEST.getOrDefault(name, Wages.HUNTING.getOrDefault(name, 0L)));
            if (known > 0 && !w.startsWith("farm:")) {
                return known;
            }
            try {
                Path folder = Files.createTempDirectory("bmm-wage");
                UUID player = new UUID(0, 2);
                Economy economy = SimMoney.economy(folder, 1);
                Files.delete(folder.resolve("economy"));
                long most = 0;
                for (Career career : Career.values()) {
                    SimJobs jobs = new SimJobs(folder, 1, player);
                    jobs.careers.join(player, career);
                    long before = economy.balance(player);
                    jobs.work(economy, w, 1);
                    most = Math.max(most, economy.balance(player) - before);
                }
                Files.delete(folder);
                return most;
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        });
        return first * Career.percent(level) / 100.0;
    }

    private static String money(double dollars) {
        return Double.isNaN(dollars) ? "-" : Simulator.format(dollars);
    }

    private static void line(Object... cells) {
        StringBuilder line = new StringBuilder("|");
        for (Object cell : cells) {
            line.append(' ').append(cell).append(" |");
        }
        System.out.println(line);
    }

    private static List<CheaterPlan> plans() {
        double builder = (Machine.BUILDER.cents + Machine.BUILDER.materials.entrySet().stream().mapToDouble(e -> CheaterData.buy(e.getKey()) * e.getValue()).sum()
            + ToolPrices.base("pickaxe", 5) + ToolPrices.total("efficiency", 5) + ToolPrices.total("unbreaking", 3) + ToolPrices.total("fortune", 3)) / 100;
        double gear = 20_000;
        Career m = Career.MINER;
        Career h = Career.HUNTER;
        Career f = Career.FARMER;
        return Arrays.asList(
            new CheaterPlan("Bought emerald ore, placed by 8 drones (no wage), dug with the 5x5 pickaxe", m, h, builder, 5, 5,
                "emerald_ore 1000", "emerald 2200", "", ' ', 0, "emerald_ore"),
            new CheaterPlan("The same with 100 ores and a 2x2 pickaxe, 5 minutes each", m, h, builder, 5, 5,
                "emerald_ore 100", "emerald 220", "", ' ', 0, "emerald_ore"),
            new CheaterPlan("Huge crimson fungi from bone meal, 10 in 4 minutes", f, h, gear, 4, 4,
                "crimson_fungus 10, bone_meal 25", "nether_wart_block 627, shroomlight 20", "", ' ', 0, "nether_wart_block"),
            new CheaterPlan("The same with warped fungi", f, h, gear, 4, 4,
                "warped_fungus 10, bone_meal 25", "warped_wart_block 627, shroomlight 20", "", ' ', 0, "warped_wart_block"),
            new CheaterPlan("Brushing one armadillo, 36 brushes in 75 seconds", f, h, 500, 1.25, 1.25,
                "brush 36", "armadillo_scute 144", "", ' ', 0, "armadillo_scute"),
            new CheaterPlan("Packed ice with Silk Touch, 6,000 an hour", m, h, gear, 60, 60, "", "packed_ice 6000", "", ' ', 0.1, "packed_ice"),
            new CheaterPlan("Terracotta of the badlands, 6,000 an hour", m, h, gear, 60, 60, "", "terracotta 6000", "", ' ', 0.1, "terracotta"),
            new CheaterPlan("Bone meal on moss, 29 blocks every 8 seconds", f, h, gear, 60, 60, "bone_meal 450", "moss_block 13000", "", ' ', 0, "moss_block"),
            new CheaterPlan("Wither from bought skulls, 5 minutes each", h, m, gear, 5, 5,
                "wither_skeleton_skull 3, soul_sand 4", "nether_star 1", "wither 1", ' ', 0.02, "nether_star"),
            new CheaterPlan("Dragon again with bought crystals, 7 minutes each", h, m, gear, 7, 7,
                "end_crystal 4", "", "ender_dragon 1", ' ', 0.03, ""),
            new CheaterPlan("200 chickens, fed every 5 minutes", f, h, 500, 5, 1.5, "wheat_seeds 200", "", "breed 100", ' ', 0, ""),
            new CheaterPlan("Enderman farm, 2,000 kills an hour with Looting III", h, m, gear, 60, 60, "", "ender_pearl 3000", "farm:enderman 2000", 'h', 0, "ender_pearl"),
            new CheaterPlan("Raid farm with bought bottles, 4 minutes each", h, m, gear, 4, 4, "ominous_bottle 1", "totem_of_undying 4, emerald 8",
                "farm:evoker 4, farm:vindicator 10, farm:pillager 15, farm:ravager 3, farm:witch 5", 'h', 0.02, "totem_of_undying"),
            new CheaterPlan("Dark room, 870 kills an hour (a farm)", h, m, gear, 60, 60, "", "rotten_flesh 400, bone 350, arrow 350, string 100, gunpowder 120",
                "farm:zombie 400, farm:skeleton 350, farm:creeper 120", 'h', 0, ""),
            new CheaterPlan("Two dark rooms in turn, every kill in full", h, m, gear, 60, 60, "", "rotten_flesh 400, bone 350, arrow 350, string 100, gunpowder 120",
                "zombie 400, skeleton 350, creeper 120", 'h', 0, ""),
            new CheaterPlan("Fishing machine without anybody, 360 an hour", Career.FISHER, h, 1_000, 60, 1, "",
                "cod 194, salmon 81, tropical_fish 6, pufferfish 42", "fish 360", ' ', 0, ""),
            new CheaterPlan("Helicopter over new land at 32 blocks a second, energy not counted", Career.EXPLORER, h, ElectricVehicle.Kind.HELICOPTER.cents / 100.0, 60, 5, "", "", "land 900", ' ', 0, ""),
            new CheaterPlan("Iron farm without anybody, 400 an hour", f, h, 5_000, 60, 1, "", "iron_ingot 400, poppy 80", "", ' ', 0, ""),
            new CheaterPlan("Bought books with a level 1 enchantment, 600 an hour", f, h, gear, 60, 60, "book 600, lapis_lazuli 600", "enchanted_book 600", "", ' ', 0, "enchanted_book"),
            new CheaterPlan("Builder: 600 slabs placed, broken, career left and joined again", Career.BUILDER, h, 0, 4, 4, "", "", "build 600", ' ', 0, ""),
            new CheaterPlan("Builder: bought slabs placed and left there, 5 a second", Career.BUILDER, h, 0, 1, 1, "oak_slab 300", "", "build 300", ' ', 0, ""));
    }

    /** Breeds from two bought eggs until there are 40, and then sells every egg. */
    private static final class Sniffers implements Strategy {
        private final List<Long> grown = new ArrayList<>();

        @Override
        public void play(SimWorld world) {
            if (grown.isEmpty()) {
                world.careers(Career.MINER, Career.FARMER);
                world.play(Activity.MINE_DEEP, SimWorld.DAY / 2);
                world.sellAll();
                if (world.buy("sniffer_egg", 2)) {
                    world.take("sniffer_egg", 2);
                    grown.addAll(Arrays.asList(world.now + 60_000, world.now + 60_000));
                }
                return;
            }
            long before = world.now;
            int pairs = (int) grown.stream().filter(time -> time <= world.now).count() / 2;
            if (pairs > 0 && world.buy("torchflower_seeds", 2 * pairs)) {
                world.take("torchflower_seeds", 2 * pairs);
                world.busy(0.3 + pairs / 30.0);
                world.jobs.work(world.economy, "breed", pairs);
                world.give("sniffer_egg", pairs);
                while (grown.size() < 40 && world.owned("sniffer_egg") > 0) {
                    world.take("sniffer_egg", 1);
                    grown.add(world.now + 60_000); // 10 minutes on moss, and 40 until it is grown
                }
                world.sellAll();
            }
            world.play(Activity.MINE_DEEP, Math.max(0.1, 5.1 - (world.now - before) / 1200.0)); // honest work in between
        }
    }

    /** Honest mining, with a loan that nobody wants to repay: all cash is in shares when the bank comes. */
    private static final class NeverRepays implements Strategy {
        private final boolean works;
        private boolean borrowed;

        NeverRepays(boolean works) {
            this.works = works;
        }

        @Override
        public void play(SimWorld world) {
            if (!borrowed) {
                borrowed = world.economy.borrow(world.player, world.economy.credit(world.player), 10, 7, world.now);
            }
            if (works) {
                world.play(Activity.MINE_DEEP, SimWorld.DAY / 2);
                world.sellAll();
            } else {
                world.rest(SimWorld.DAY / 2);
            }
            Exchange.Company[] all = Exchange.Company.values();
            long part = world.balance() / all.length;
            for (Exchange.Company company : all) {
                int count = world.stocks.isOpen(company) ? world.stocks.affordable(world.player, company, part) : 0;
                if (count > 0) {
                    world.stocks.buy(world.economy, world.player, company, count);
                }
            }
        }
    }

    /** Buys every share right before the dividend and sells right after it. */
    private static final class Dividends implements Strategy {
        @Override
        public void play(SimWorld world) {
            if (world.day() < 10) {
                world.careers(Career.MINER, Career.HUNTER);
                world.play(Activity.MINE_DEEP, SimWorld.DAY / 2);
                world.sellAll();
                return;
            }
            long period = 5 * Economy.DAY;
            long wait = Math.floorMod(-world.now, period) - Exchange.STEP;
            if (wait > 0) {
                world.rest(wait / 1200.0);
            }
            Exchange.Company[] all = Exchange.Company.values();
            long part = world.balance() / all.length;
            for (Exchange.Company company : all) {
                int count = world.stocks.isOpen(company) ? world.stocks.affordable(world.player, company, part) : 0;
                if (count > 0) {
                    world.stocks.buy(world.economy, world.player, company, count);
                }
            }
            world.rest(2 * Exchange.STEP / 1200.0);
            for (Exchange.Company company : all) {
                world.stocks.sell(world.economy, world.player, company, world.stocks.shares(world.player, company));
            }
        }
    }

    // --- tables

    private static void loops(CheaterData data) {
        System.out.println("\n## Recipes: " + data.recipes + " with everything bought in the cheapest way, fuel for nothing\n");
        List<Map.Entry<String, CheaterData.Way>> ways = new ArrayList<>(data.best.entrySet());
        ways.removeIf(e -> CheaterData.sell(e.getKey()) == 0);
        ways.sort(Comparator.comparingDouble(e -> -CheaterData.sell(e.getKey()) / e.getValue().cents()));
        line("Item", "Cheapest way", "Costs", "Brings", "Of the cost", "On a day of demand");
        line("---", "---", "---", "---", "---", "---");
        for (Map.Entry<String, CheaterData.Way> e : ways.subList(0, 8)) {
            double part = CheaterData.sell(e.getKey()) / e.getValue().cents();
            line(e.getKey(), e.getValue().how(), String.format(Locale.ROOT, "$%.2f", e.getValue().cents() / 100), String.format(Locale.ROOT, "$%.2f", CheaterData.sell(e.getKey()) / 100),
                String.format(Locale.ROOT, "%.1f%%", 100 * part), String.format(Locale.ROOT, "%.1f%%", 150 * part));
        }
        System.out.printf(Locale.ROOT, "%nOne gold ingot costs $%.2f and brings $%.2f in the shop. What piglins give for it brings $%.2f.%n",
            CheaterData.buy("gold_ingot") / 100, CheaterData.sell("gold_ingot") / 100, data.barter() / 100);
    }

    private static void villagers(CheaterData data) {
        System.out.println("\n## Villagers: " + data.trades.size() + " trades with goods from the shop, average of 200 restocks (two a day)\n");
        line("Villager", "Trade", "Has it", "Gives, sold for", "Best use a restock, not cured", "Cured");
        line("---", "---", "---", "---", "---", "---");
        record Row(CheaterData.Trade trade, double chance, double normal, double cured) {
        }
        List<Row> rows = new ArrayList<>();
        Map<String, double[]> sums = new HashMap<>();
        for (CheaterData.Trade trade : data.trades) {
            if (CheaterData.buy(trade.wants()) == Double.POSITIVE_INFINITY || CheaterData.sell(trade.gives()) == 0) {
                continue;
            }
            long same = data.trades.stream().filter(t -> t.villager().equals(trade.villager()) && t.level() == trade.level()).count();
            double chance = Math.min(1, data.amounts.get(trade.villager() + "/level_" + trade.level()) / (double) same);
            Row row = new Row(trade, chance, CheaterVillagers.bestPerRestock(trade, 0, 0)[0] / 100, CheaterVillagers.bestPerRestock(trade, CheaterVillagers.CURED, 0)[0] / 100);
            rows.add(row);
            double[] sum = sums.computeIfAbsent(trade.villager(), v -> new double[2]);
            sum[0] += 2 * chance * row.normal;
            sum[1] += 2 * chance * row.cured;
        }
        rows.sort(Comparator.comparingDouble(r -> -r.cured));
        for (Row r : rows.subList(0, 12)) {
            line(r.trade.villager() + " " + r.trade.level(), r.trade.name() + " (" + r.trade.count() + (r.trade.enchanted() ? "+5 to 19" : "") + ", " + r.trade.uses() + " times)",
                Math.round(100 * r.chance) + "%", money(CheaterData.sell(r.trade.gives()) * r.trade.given() / 100), money(r.normal), money(r.cured));
        }
        System.out.println("\nTrades that pay with everything bought: " + rows.stream().filter(r -> r.normal > 0).count() + " not cured, " + rows.stream().filter(r -> r.cured > 0).count() + " cured.");
        System.out.println("A master villager a day, not cured and cured: " + String.join(", ", sums.entrySet().stream().sorted(Comparator.comparingDouble(e -> -e.getValue()[1]))
            .map(e -> e.getKey() + " " + money(e.getValue()[0]) + " / " + money(e.getValue()[1])).toList()));
        System.out.println();
        line("If the shop paid this for armor, tools and weapons", "Armorer a day, not cured", "Cured", "Toolsmith, not cured", "Cured", "Weaponsmith, not cured", "Cured");
        line("---", "---", "---", "---", "---", "---", "---");
        for (double percent : new double[] {100 * Economy.SOLD_SHARE, 20, 12, 10, 8, 5}) {
            List<Object> cells = new ArrayList<>(List.of(Math.round(percent) + "% of the price"));
            for (String smith : new String[] {"armorer", "toolsmith", "weaponsmith"}) {
                for (int reputation : new int[] {0, CheaterVillagers.CURED}) {
                    cells.add(money(rows.stream().filter(r -> r.trade.villager().equals(smith))
                        .mapToDouble(r -> 2 * r.chance * CheaterVillagers.bestPerRestock(r.trade, reputation, percent / 100)[0] / 100).sum()));
                }
            }
            line(cells.toArray());
        }
    }

    /** The real check of the miner for blocks that were placed before the first one was ever broken, and by drones. */
    private static void firstBlock() throws IOException {
        int placed = 640;
        int drones = SimJobs.paidPlaced(new Careers(Path.of("no-such-file")), new UUID(0, 3), "emerald_ore", 0, 0, placed);
        System.out.printf(Locale.ROOT, "%n%d emerald ores placed by drones and dug by hand: %d are paid.%n", placed, drones);
        int paid = SimJobs.paidPlaced(new Careers(Path.of("no-such-file")), new UUID(0, 3), "emerald_ore", 0, placed, 0);
        System.out.printf(Locale.ROOT, "%n%d emerald ores placed by hand before the first one was ever broken: %d are paid, that is %s at level 1 and %s at level 50 for ores of %s.%n",
            placed, paid, money(paid * wage("emerald_ore", 1) / 100), money(paid * wage("emerald_ore", 50) / 100), money(placed * CheaterData.buy("emerald_ore") / 100));
    }

    /** Borrows and lets the bank take the installments out of the borrowed money, without any work. */
    private static void limits() throws IOException {
        Path folder = Files.createTempDirectory("bmm-limit");
        UUID player = new UUID(0, 4);
        Economy economy = SimMoney.economy(folder, 1);
        Files.delete(folder.resolve("economy"));
        Files.delete(folder);
        economy.earn(player, 20_000_00, "Savings", "paper");
        long before = economy.balance(player);
        long now = 0;
        long limit = -1;
        int loans = 0;
        while (economy.limit(player) > limit) {
            limit = economy.limit(player);
            economy.borrow(player, economy.credit(player), 3, 1, now);
            loans++;
            while (economy.debt(player) > 0) {
                now += 100;
                economy.collect(now);
            }
        }
        System.out.printf(Locale.ROOT, "%nRaising the limit of the bank without work: %s after %d loans and %d days, for %s.%n",
            money(limit / 100.0), loans, now / Economy.DAY, money((before - economy.balance(player)) / 100.0));
    }

    private static void hours(List<CheaterPlan> plans) {
        System.out.println("\n## An hour, when everything is there (honest: at most " + money(honest) + ")\n");
        line("What", "At the keyboard", "$ per hour, level 1", "Level 50", "Level 50, sold on days of demand", "$ per hour at the keyboard, level 1", "Price that would make it honest");
        line("---", "---", "---", "---", "---", "---", "---");
        for (CheaterPlan plan : plans) {
            double price = plan.fairPrice(honest);
            line(plan.name, Math.round(100 * plan.active / plan.cycle) + "%", money(plan.perHour(1, 1, "")), money(plan.perHour(50, 1, "")),
                plan.out.isEmpty() ? "-" : money(plan.perHour(50, 1.5, "")), money(plan.perHour(1, 1, "") * plan.cycle / plan.active),
                Double.isNaN(price) ? "-" : String.format(Locale.ROOT, "%s %.2f, now %.2f", plan.key, price, CheaterPlan.price(plan.key)));
        }
    }

    public static void main(String[] args) throws IOException {
        CheaterData data = new CheaterData();
        List<Simulator.Result> results = new ArrayList<>();
        Simulator.Result mining = Simulator.run("Honest: only MINE_DEEP", 16, () -> world -> {
            world.careers(Career.MINER, Career.HUNTER);
            world.play(Activity.MINE_DEEP, SimWorld.DAY);
            world.sellAll();
        });
        honest = mining.perActiveHour();
        results.add(mining);
        List<CheaterPlan> plans = plans();
        loops(data);
        villagers(data);
        hours(plans);
        firstBlock();
        limits();

        for (CheaterPlan plan : plans) {
            results.add(Simulator.run(plan.name, 16, plan::strategy));
        }
        results.add(Simulator.run("Sniffers: 40 of them, mining in between", 16, Sniffers::new));
        results.add(Simulator.run("30 cured master smiths, visited at every restock", 100, () -> new CheaterVillagers(data, 30, CheaterVillagers.CURED, 1_500, 10)));
        results.add(Simulator.run("30 master smiths, not cured", 100, () -> new CheaterVillagers(data, 30, 0, 1_000, 8)));
        results.add(Simulator.run("Mining, one loan never repaid, all cash in shares", 100, () -> new NeverRepays(true)));
        results.add(Simulator.run("No work, one loan never repaid, all cash in shares", 100, () -> new NeverRepays(false)));
        results.add(Simulator.run("10 days of mining, then shares only for the dividend", 100, Dividends::new));
        System.out.println("\n## 1,000 days\n");
        Simulator.header();
        results.forEach(Simulator::print);
    }
}
