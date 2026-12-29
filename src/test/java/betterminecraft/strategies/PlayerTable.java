package betterminecraft.strategies;

import static betterminecraft.simulation.Simulator.format;

import betterminecraft.economy.Economy;
import betterminecraft.economy.PriceTable;
import betterminecraft.economy.ToolPrices;
import betterminecraft.jobs.Career;
import betterminecraft.power.Machine;
import betterminecraft.simulation.Activity;
import betterminecraft.simulation.SimWorld;
import betterminecraft.simulation.Simulator;
import betterminecraft.simulation.Strategy;
import betterminecraft.strategies.PlayerWork.Dig;
import betterminecraft.strategies.PlayerWork.Job;
import betterminecraft.strategies.PlayerWork.Skill;
import betterminecraft.travel.Homes;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.function.Supplier;
import java.util.function.ToDoubleFunction;

/** Everything about somebody who plays normally. Prints all tables of the role; arguments choose some of them. */
public final class PlayerTable {
    /** Worlds for everything with luck in it, and for everything else. The argument "full" takes 100 and 16, which needs some minutes. */
    private static int luck = 10;
    private static int few = 4;

    private PlayerTable() {
    }

    public static void main(String[] args) {
        List<String> only = new ArrayList<>(Arrays.asList(args));
        if (only.remove("full")) {
            luck = 100;
            few = 16;
        }
        run(only, "work", PlayerTable::work);
        run(only, "careers", PlayerTable::careers);
        run(only, "tools", PlayerTable::tools);
        run(only, "missions", PlayerTable::missions);
        run(only, "beginner", PlayerTable::beginner);
        run(only, "goals", PlayerTable::goals);
        run(only, "stages", PlayerTable::stages);
    }

    private static void run(List<String> only, String name, Runnable table) {
        if (only.isEmpty() || only.contains(name)) {
            long start = System.nanoTime();
            table.run();
            System.out.printf(Locale.ROOT, "(%s: %.1f s)%n%n", name, (System.nanoTime() - start) / 1e9);
        }
    }

    // --- one kind of work

    private static Career[] careersFor(String name) {
        if (name.contains("EXPLORE") || name.contains("xploring") || name.contains("End cit")) {
            return new Career[] {Career.EXPLORER, Career.HUNTER};
        }
        if (name.contains("BUILD") || name.contains("Building") || name.contains("panes")) {
            return new Career[] {Career.BUILDER, Career.HUNTER};
        }
        if (name.contains("FISH") || name.contains("Fishing")) {
            return new Career[] {Career.FISHER, Career.HUNTER};
        }
        return name.contains("MINE") || name.contains("CAVES") || name.contains("bsidian") || name.contains("debris") || name.contains("Mining")
            ? new Career[] {Career.MINER, Career.HUNTER} : new Career[] {Career.FARMER, Career.HUNTER};
    }

    private static Strategy only(Job job, double speed, double luck, Career... careers) {
        return world -> {
            if (world.now == 0) {
                world.careers(careers);
            }
            PlayerWork.work(world, job, PlayerWork.minutesLeft(world), speed, luck);
            world.sellAll();
        };
    }

    private static void work() {
        System.out.println("## One kind of work all the time, two careers");
        Simulator.header();
        for (Activity activity : Activity.values()) {
            Job job = Job.of(activity);
            for (double speed : new double[] {1, 0.5, 2}) {
                Simulator.print(Simulator.run(activity + (speed == 1 ? "" : speed < 1 ? ", half" : ", double"), few, () -> only(job, speed, 1, careersFor(activity.name()))));
            }
        }
        System.out.println();
        System.out.println("Better numbers, and work the simulator does not have (estimates):");
        Simulator.header();
        for (Job job : new Job[] {PlayerWork.HUNT_NIGHTS, PlayerWork.EXPLORE, PlayerWork.ANIMALS_OWN, PlayerWork.BUILD_OWN, PlayerWork.PANES, PlayerWork.FISH_LURE,
            PlayerWork.HELICOPTER, PlayerWork.END, PlayerWork.OBSIDIAN, PlayerWork.DEBRIS, PlayerWork.TAIGA, PlayerWork.OAK_SUPER, PlayerWork.TAIGA_SUPER}) {
            Simulator.print(Simulator.run(job.name(), few, () -> only(job, 1, 1, careersFor(job.name()))));
        }
        Dig enchanted = new Dig(1, 5, 3, 0);
        Simulator.print(Simulator.run("Mining, Efficiency V, Fortune III", few, () -> only(enchanted.job(), 1, enchanted.luck(), Career.MINER)));
        Simulator.print(Simulator.run("The same through SimWorld.play", few, () -> world -> {
            world.careers(Career.MINER);
            world.play(Activity.MINE_DEEP, SimWorld.DAY, enchanted.ores(), enchanted.luck());
            world.sellAll();
        }));
        Simulator.print(Simulator.run("Mix: mining, farming, wood, hunting", few, () -> world -> {
            world.careers(Career.MINER, Career.FARMER);
            world.play(Activity.MINE_DEEP, 10);
            world.play(Activity.CROPS, 5);
            world.play(Activity.WOOD, 2);
            world.play(Activity.HUNT, 3);
            world.sellAll();
        }));
        Simulator.print(Simulator.run("The same mix without careers", few, () -> world -> {
            world.play(Activity.MINE_DEEP, 10);
            world.play(Activity.CROPS, 5);
            world.play(Activity.WOOD, 2);
            world.play(Activity.HUNT, 3);
            world.sellAll();
        }));
    }

    // --- careers

    private static void careers() {
        System.out.println("## A career alone");
        System.out.println("| Career | Work | Hours to level 5 | 10 | 20 | 30 | 40 | 50 | $ an hour up to level 10 | Levels 40 to 50 | At level 50 | Without a career |");
        System.out.println("| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |");
        climb(Career.MINER, Job.of(Activity.MINE_DEEP));
        climb(Career.MINER, new Dig(3, 5, 3, 0).job());
        climb(Career.FARMER, Job.of(Activity.CROPS));
        climb(Career.FARMER, Job.of(Activity.WOOD));
        climb(Career.FARMER, PlayerWork.ANIMALS_OWN);
        climb(Career.FARMER, PlayerWork.TAIGA_SUPER);
        climb(Career.FISHER, Job.of(Activity.FISH));
        climb(Career.FISHER, PlayerWork.FISH_LURE);
        climb(Career.HUNTER, Job.of(Activity.HUNT));
        climb(Career.HUNTER, PlayerWork.HUNT_NIGHTS);
        climb(Career.HUNTER, Job.of(Activity.MOB_FARM));
        climb(Career.BUILDER, Job.of(Activity.BUILD));
        climb(Career.BUILDER, PlayerWork.BUILD_OWN);
        climb(Career.EXPLORER, PlayerWork.EXPLORE);
        climb(Career.EXPLORER, PlayerWork.HELICOPTER);
    }

    private static final int[] LEVELS = {5, 10, 20, 30, 40, 50};

    private static void climb(Career career, Job job) {
        double[] hours = new double[LEVELS.length];
        double[] money = new double[LEVELS.length + 1];
        double[] end = new double[1];
        Simulator.run("Climb", 1, new long[] {1500}, () -> world -> {
            world.careers(career);
            PlayerWork.work(world, job, SimWorld.DAY / 4, 1, 1);
            world.sellAll();
            int level = world.jobs.careers.level(world.player, career);
            for (int i = 0; i < LEVELS.length; i++) {
                if (hours[i] == 0 && level >= LEVELS[i]) {
                    hours[i] = world.minutes / 60;
                    money[i] = world.worth() / 100.0;
                }
            }
            end[0] = world.worth() / 100.0;
        });
        double[] none = {0};
        Simulator.run("None", 1, new long[] {100}, () -> world -> {
            world.careers();
            PlayerWork.work(world, job, SimWorld.DAY, 1, 1);
            world.sellAll();
            none[0] = world.worth() / 100.0;
        });
        StringBuilder line = new StringBuilder("| " + career.title + " | " + job.name() + " |");
        for (double h : hours) {
            line.append(h == 0 ? " more than 500 |" : String.format(Locale.ROOT, " %.1f |", h));
        }
        line.append(" ").append(hours[1] == 0 ? "-" : format(money[1] / hours[1])).append(" | ")
            .append(hours[5] == 0 ? "-" : format((money[5] - money[4]) / (hours[5] - hours[4]))).append(" | ")
            .append(hours[5] == 0 ? "-" : format((end[0] - money[5]) / (500 - hours[5]))).append(" | ")
            .append(format(none[0] / (100 / 3.0))).append(" |");
        System.out.println(line);
    }

    // --- tools

    private static void tools() {
        System.out.println("## Pickaxes in a tunnel at Y -54, dollars an hour at level 1, 20 and 50 of the miner");
        System.out.println("| Pickaxe | Price | Blocks an hour | Ores, x diamond pickaxe | Diamonds an hour | $ level 1 | $ level 20 | $ level 50 | Repairs an hour | Pays back in hours (against Efficiency V, Fortune III) |");
        System.out.println("| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |");
        Dig own = new Dig(1, 5, 3, 0);
        dig("Diamond, no enchantments", new Dig(1, 0, 0, 0), null);
        dig("Diamond, Efficiency V", new Dig(1, 5, 0, 0), null);
        dig("Diamond, Efficiency V, Fortune III", own, null);
        dig("Diamond, Efficiency IX, Fortune III", new Dig(1, 9, 3, 0), own);
        dig("Diamond, Efficiency XXV, Fortune III", new Dig(1, 25, 3, 0), own);
        dig("Diamond, Efficiency V, Fortune VI", new Dig(1, 5, 6, 0), own);
        for (int size = 2; size <= 5; size++) {
            dig("Super " + size + "x" + size, new Dig(size, 5, 0, 0), own);
            dig("Super " + size + "x" + size + ", Fortune III", new Dig(size, 5, 3, 0), own);
        }
        dig("Super 3x3, Efficiency IX, Fortune III", new Dig(3, 9, 3, 0), own);
        dig("Super 3x3, Efficiency XXV, Fortune III", new Dig(3, 25, 3, 0), own);
        dig("Super 5x5, Efficiency IX, Fortune III", new Dig(5, 9, 3, 0), own);
        dig("Super 5x5, Efficiency IX, Fortune VI", new Dig(5, 9, 6, 0), own);
        long axe = ToolPrices.base("axe", 1) + ToolPrices.total("efficiency", ToolPrices.INCLUDED_EFFICIENCY) + ToolPrices.total("unbreaking", ToolPrices.INCLUDED_UNBREAKING);
        System.out.println();
        System.out.println("The Super Axe costs " + format(axe / 100.0) + ". What it brings is in the table of work.");
    }

    private static void dig(String name, Dig dig, Dig before) {
        double more = before == null ? 0 : dig.perHour(20) - before.perHour(20);
        double price = (dig.price() - (dig.size() == 1 && before != null ? before.price() : 0)) / 100.0;
        System.out.printf(Locale.ROOT, "| %s | %s | %,.0f | %.1f | %.0f | %s | %s | %s | %s | %s |%n", name, format(price), dig.blocksPerHour(), dig.ores(),
            12 * dig.ores() * dig.luck(), format(dig.perHour(1)), format(dig.perHour(20)), format(dig.perHour(50)), format(dig.repairs() / 100.0),
            before == null ? "-" : more <= 0 ? "never" : String.format(Locale.ROOT, "%.1f", price / more));
    }

    // --- missions

    private static Strategy onlyMissions(int easiest, int hardest, Skill skill, boolean waits) {
        return world -> {
            if (world.now == 0) {
                world.careers(Career.HUNTER, Career.MINER);
            }
            long day = world.day();
            PlayerWork.missions(world, easiest, hardest, skill, false);
            if (world.day() == day && PlayerWork.minutesLeft(world) > 1) {
                if (waits) {
                    PlayerWork.restOfDay(world);
                } else {
                    PlayerWork.work(world, Job.of(Activity.MINE_DEEP), PlayerWork.minutesLeft(world) - 0.6, 1, 1);
                }
            }
            if (!world.goods().isEmpty()) {
                world.sellAll();
            }
        };
    }

    private static void missions() {
        System.out.println("## Missions, with a hunter who is paid for the bandits");
        Simulator.header();
        for (Skill skill : Skill.values()) {
            String with = " (" + skill.name().toLowerCase(Locale.ROOT) + ")";
            Simulator.print(Simulator.run("Easy ones, then waiting" + with, luck, () -> onlyMissions(1, 1, skill, true)));
            Simulator.print(Simulator.run("Easy and hard, then waiting" + with, luck, () -> onlyMissions(1, 2, skill, true)));
            Simulator.print(Simulator.run("All three, then waiting" + with, luck, () -> onlyMissions(1, 3, skill, true)));
            Simulator.print(Simulator.run("All three, then mining" + with, luck, () -> onlyMissions(1, 3, skill, false)));
        }
    }

    // --- somebody who saves

    private record Kind(String name, Supplier<PlayerGoals> make) {
    }

    private static PlayerGoals set(PlayerGoals player, java.util.function.Consumer<PlayerGoals> change) {
        change.accept(player);
        return player;
    }

    /** Runs it and keeps the players, to ask them when they bought what. */
    private static List<PlayerGoals> play(Kind kind, long[] days, int worlds, boolean print) {
        List<PlayerGoals> players = Collections.synchronizedList(new ArrayList<>());
        Simulator.Result result = Simulator.run(kind.name, worlds, days, () -> {
            PlayerGoals player = kind.make.get();
            players.add(player);
            return player;
        });
        if (print) {
            Simulator.print(result);
        }
        return players;
    }

    private static double middle(List<PlayerGoals> players, ToDoubleFunction<PlayerGoals> value) {
        double[] all = players.stream().mapToDouble(value).sorted().toArray();
        return all[all.length / 2];
    }

    private static double[] reached(List<PlayerGoals> players, String goal) {
        double[] hours = new double[2];
        for (int i = 0; i < 2; i++) {
            int index = i;
            hours[i] = middle(players, p -> p.reached.getOrDefault(goal, new double[] {1e9, 1e9})[index]);
        }
        return hours;
    }

    private static void beginner() {
        System.out.println("## The first 30 days of a beginner (money after 3, 10 and 30 days)");
        long[] days = {3, 10, 30};
        List<Kind> kinds = Arrays.asList(
            new Kind("First steps of the README, careers after the generator", () -> set(PlayerGoals.usual(), p -> p.careersAfter = 12)),
            new Kind("Careers from the first day", PlayerGoals::usual),
            new Kind("Careers from the first day, no generator", () -> PlayerGoals.of("pickaxe", "miner", "reactor")),
            new Kind("Generator with a loan", () -> set(PlayerGoals.usual(), p -> p.loans = PlayerGoals.Loans.FOR_WHAT_EARNS)),
            new Kind("Borrows the first limit for something nice, 3 installments in 3 days", () -> set(PlayerGoals.of("something nice"), p -> p.loans = PlayerGoals.Loans.FOR_EVERYTHING)),
            new Kind("Saves for something nice instead", () -> PlayerGoals.of("something nice")),
            new Kind("Buys nothing", () -> PlayerGoals.of()),
            new Kind("Buys nothing, no careers", () -> set(PlayerGoals.of(), p -> p.careersAfter = 1e6)));
        System.out.println("| Strategy | Day 3 | Day 10 | Day 30 | Machines | $ per hour of play | $ per hour | Active | Ruined | Missed a loan |");
        System.out.println("| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |");
        List<List<PlayerGoals>> all = new ArrayList<>();
        for (Kind kind : kinds) {
            all.add(play(kind, days, luck, true));
        }
        System.out.println();
        for (int i = 0; i < kinds.size(); i++) {
            List<PlayerGoals> players = all.get(i);
            System.out.printf(Locale.ROOT, "- %s: earned in all %s; of it machines %s; generator after %s, pickaxe after %s hours%n", kinds.get(i).name,
                format(middle(players, p -> last(p)[0])), format(middle(players, p -> last(p)[1])), hours(reached(players, "Generator and exporter")[0]),
                hours(reached(players, "Super Pickaxe 3x3, Fortune III")[0]));
        }
        System.out.println();
        System.out.printf(Locale.ROOT, "A coal is sold for $%.2f, or burnt for $%.2f. A generator needs %.0f coal an hour and then earns %s more than selling the coal.%n",
            PriceTable.get("minecraft:coal").buyCents * Economy.SOLD_SHARE / 100, 100 * betterminecraft.power.PowerGrid.ENERGY.buyCents * Economy.SOLD_SHARE / 100, 360.0,
            format(360 * (100 * betterminecraft.power.PowerGrid.ENERGY.buyCents - PriceTable.get("minecraft:coal").buyCents) * Economy.SOLD_SHARE / 100));
    }

    private static double[] last(PlayerGoals player) {
        double[] last = new double[3];
        for (double[] now : player.flow.values()) {
            last = now;
        }
        return last;
    }

    private static String hours(double hours) {
        return hours > 1e8 ? "never" : String.format(Locale.ROOT, hours < 10 ? "%.1f" : "%.0f", hours);
    }

    private static final List<Kind> SAVERS = Arrays.asList(
        new Kind("Mixed player, all goals", PlayerGoals::usual),
        new Kind("10% of the income in shares", () -> set(PlayerGoals.usual(), p -> p.shares = 0.1)),
        new Kind("Without any machine", PlayerGoals::withoutMachines),
        new Kind("Without any machine, 10% in shares", () -> set(PlayerGoals.withoutMachines(), p -> p.shares = 0.1)),
        new Kind("Auto miner, but no reactor", () -> PlayerGoals.of("generator", "pickaxe", "miner", "suit", "helicopter", "slots", "homes")),
        new Kind("No super pickaxe", () -> PlayerGoals.of("generator", "miner", "reactor", "suit", "helicopter", "slots", "homes")),
        new Kind("Neither super pickaxe nor machines", () -> PlayerGoals.of("suit", "helicopter", "slots", "homes")),
        new Kind("Straight to the reactor", () -> PlayerGoals.of("reactor", "pickaxe", "suit", "helicopter", "slots", "homes")),
        new Kind("Five reactors", () -> PlayerGoals.of("generator", "pickaxe", "miner", "reactor", "more reactors", "suit", "helicopter", "slots", "homes")),
        new Kind("Everything half as good as assumed", () -> set(PlayerGoals.usual(), p -> p.effort = 0.5)),
        new Kind("Everything twice as good", () -> set(PlayerGoals.usual(), p -> p.effort = 2)),
        new Kind("Without any machine, half as good", () -> set(PlayerGoals.withoutMachines(), p -> p.effort = 0.5)),
        new Kind("Plays half of the days, waits otherwise", () -> set(PlayerGoals.usual(), p -> p.half = true)),
        new Kind("Stops playing after the last goal", () -> set(PlayerGoals.usual(), p -> p.stops = true)),
        new Kind("Sells only what is in demand", () -> set(PlayerGoals.usual(), p -> p.demandOnly = true)),
        new Kind("The same without any machine", () -> set(PlayerGoals.withoutMachines(), p -> p.demandOnly = true)),
        new Kind("No missions", () -> set(PlayerGoals.usual(), p -> p.missionsEvery = 0)),
        new Kind("All missions every day, hunter and miner", () -> set(PlayerGoals.usual(), p -> {
            p.missionsEvery = 1;
            p.hardest = 3;
            p.careers = new Career[] {Career.MINER, Career.HUNTER};
        })),
        new Kind("No careers", () -> set(PlayerGoals.usual(), p -> p.careersAfter = 1e6)),
        new Kind("Loans for what earns money", () -> set(PlayerGoals.usual(), p -> p.loans = PlayerGoals.Loans.FOR_WHAT_EARNS)),
        new Kind("One large loan for the reactor", () -> set(PlayerGoals.of("generator", "reactor", "pickaxe", "suit", "helicopter", "slots", "homes"), p -> {
            p.loans = PlayerGoals.Loans.FOR_THE_REACTOR;
            p.missionsEvery = 1;
        })),
        new Kind("The same without the loan", () -> set(PlayerGoals.of("generator", "reactor", "pickaxe", "suit", "helicopter", "slots", "homes"), p -> p.missionsEvery = 1)),
        new Kind("Loans for everything, 3 days in a row", () -> set(PlayerGoals.usual(), p -> p.loans = PlayerGoals.Loans.FOR_EVERYTHING)),
        new Kind("The same without any machine", () -> set(PlayerGoals.withoutMachines(), p -> p.loans = PlayerGoals.Loans.FOR_EVERYTHING)));

    private static void goals() {
        System.out.println("## Somebody who saves for one goal after another. Money without what was bought");
        Simulator.header();
        List<List<PlayerGoals>> all = new ArrayList<>();
        for (Kind kind : SAVERS) {
            all.add(play(kind, Simulator.DAYS, luck, true));
        }
        System.out.println();
        String[] goals = {"Generator and exporter", "Super Pickaxe 3x3, Fortune III", "Auto Miner, 4 solar panels", "Reactor", "Power suit", "Helicopter",
            "Extra slots " + PlayerGoals.slots().length + " of " + PlayerGoals.slots().length, "Home " + Homes.MOST + " of " + Homes.MOST};
        System.out.println("Hours of the world until each goal, in the middle world (3 days are an hour; 333 is the end)");
        System.out.println("| Player | " + String.join(" | ", goals) + " | Earned in all | Of it machines | Loans |");
        System.out.println("| --- |" + " --- |".repeat(goals.length + 3));
        for (int i = 0; i < SAVERS.size(); i++) {
            List<PlayerGoals> players = all.get(i);
            StringBuilder line = new StringBuilder("| " + SAVERS.get(i).name + " |");
            for (String goal : goals) {
                line.append(' ').append(hours(reached(players, goal)[0])).append(" |");
            }
            line.append(' ').append(format(middle(players, p -> last(p)[0]))).append(" | ").append(format(middle(players, p -> last(p)[1]))).append(" | ")
                .append(String.format(Locale.ROOT, "%.0f |", middle(players, p -> p.loansTaken)));
            System.out.println(line);
        }
        System.out.println();
        for (int i : new int[] {1, 3}) {
            double[] with = all.get(i).stream().mapToDouble(p -> last(p)[0]).toArray();
            double[] without = all.get(i - 1).stream().mapToDouble(p -> last(p)[0]).toArray();
            System.out.printf(Locale.ROOT, "%s: average of all worlds %s, standard error %s; without shares %s, standard error %s%n", SAVERS.get(i).name,
                format(average(with)), format(error(with)), format(average(without)), format(error(without)));
        }
    }

    private static double average(double[] values) {
        return Arrays.stream(values).average().orElse(0);
    }

    private static double error(double[] values) {
        double average = average(values);
        return Math.sqrt(Arrays.stream(values).map(v -> (v - average) * (v - average)).sum() / (values.length - 1.0) / values.length);
    }

    // --- playing and waiting

    private static void stages() {
        System.out.println("## Dollars an hour from playing and from machines, average of the days before");
        long[] marks = {10, 30, 60, 100, 150, 200, 300, 600, 999};
        System.out.println("| Player |" + Arrays.stream(marks).mapToObj(day -> " Day " + day + " |").reduce("", String::concat));
        System.out.println("| --- |" + " --- |".repeat(marks.length));
        for (int kind : new int[] {0, 2, 4, 8}) {
            List<PlayerGoals> players = play(SAVERS.get(kind), Simulator.DAYS, few, false);
            StringBuilder line = new StringBuilder("| " + SAVERS.get(kind).name + " |");
            for (long mark : marks) {
                long from = Math.max(1, mark - (mark <= 30 ? 9 : 20));
                double hours = (mark - from) / 3.0;
                double machines = middle(players, p -> (p.flow.get(mark)[1] - p.flow.get(from)[1]) / hours);
                double rest = middle(players, p -> (p.flow.get(mark)[0] - p.flow.get(from)[0] - p.flow.get(mark)[1] + p.flow.get(from)[1]) / hours);
                line.append(' ').append(format(rest)).append(" / ").append(format(machines)).append(" |");
            }
            System.out.println(line);
        }
        System.out.println();
        double machines = Arrays.stream(Machine.values()).mapToDouble(machine -> machine.cents
            + machine.materials.entrySet().stream().mapToDouble(e -> e.getValue() * (double) PriceTable.get("minecraft:" + e.getKey()).buyCents).sum()).sum() / 100;
        double tools = 0;
        for (String kind : new String[] {"pickaxe", "shovel", "axe"}) {
            tools += (ToolPrices.base(kind, 5) + ToolPrices.total("efficiency", ToolPrices.MAX_EFFICIENCY) + ToolPrices.total("fortune", ToolPrices.MAX_FORTUNE)
                + ToolPrices.total("unbreaking", 3)) / 100.0;
        }
        double homes = 0;
        for (int i = 0; i < Homes.MOST; i++) {
            homes += Homes.price(i) / 100.0;
        }
        double others = (PlayerGoals.suit() + Arrays.stream(betterminecraft.vehicle.ElectricVehicle.Kind.values()).mapToLong(kind -> kind.cents).sum()) / 100.0;
        double slots = Arrays.stream(PlayerGoals.slots()).sum() / 100.0;
        System.out.printf(Locale.ROOT, "One of everything: machines %s, three super tools with all enchantments %s, homes %s, slots %s, suit and vehicles %s, together %s%n",
            format(machines), format(tools), format(homes), format(slots), format(others), format(machines + tools + homes + slots + others));
    }
}
