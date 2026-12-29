package betterminecraft.jobs;

import betterminecraft.economy.Economy;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Random;
import java.util.UUID;

/** Lets the simulation work with the real careers and missions. */
public final class SimJobs {
    public final Careers careers;
    private final MissionBoard board;
    private final UUID player;
    /** Ticks. */
    public long now;
    private long birthDay;
    private int births;

    public SimJobs(Path folder, long seed, UUID player) throws IOException {
        careers = new Careers(folder.resolve("careers"));
        board = new MissionBoard(folder.resolve("missions"), new Random(seed));
        this.player = player;
    }

    /** Everything as in {@link Work#pay}, but without the player. */
    public void work(Economy economy, String what, int count) {
        boolean farm = what.startsWith("farm:") || what.startsWith("extra:"); // extra is what a super tool takes along
        String name = what.substring(what.indexOf(':') + 1);
        Career career;
        long cents;
        if (Wages.MINING.containsKey(name)) {
            career = Career.MINER;
            cents = Wages.MINING.get(name);
        } else if (Wages.HARVEST.containsKey(name)) {
            career = Career.FARMER;
            cents = Wages.HARVEST.get(name);
        } else {
            switch (name) {
                case "fish": career = Career.FISHER; cents = Wages.FISH; break;
                case "breed": career = Career.FARMER; cents = Wages.BREED; break;
                case "tame": career = Career.FARMER; cents = Wages.TAME; break;
                case "build": career = Career.BUILDER; cents = Wages.BUILD; break;
                case "land": career = Career.EXPLORER; cents = Wages.LAND; break;
                case "biome": career = Career.EXPLORER; cents = Wages.BIOME; break;
                case "chest": career = Career.EXPLORER; cents = Wages.CHEST; break;
                default:
                    boolean structure = Wages.STRUCTURES.containsKey(name) || name.startsWith("village");
                    career = structure ? Career.EXPLORER : Career.HUNTER;
                    cents = structure ? Wages.structure(name) : Wages.hunting(name, true);
            }
        }
        if (!careers.has(player, career) || count <= 0) {
            return;
        }
        if (farm) {
            cents = cents * Work.FARM_SHARE / 100;
        }
        long sum = name.equals("breed") ? births(count) : cents * count;
        int before = careers.level(player, career);
        economy.earn(player, careers.earn(player, career, sum), "Work", "paper");
        for (int level = before + 1; level <= careers.level(player, career); level++) {
            economy.earn(player, Career.LEVEL_BONUS * level, "Level", "paper");
        }
    }

    /** How many births in full so many a day are worth. */
    public static double paidBirths(double perDay) {
        return Math.min(perDay, Work.FULL_BIRTHS) + Math.max(0, perDay - Work.FULL_BIRTHS) * Work.FARM_SHARE / 100;
    }

    /** Somebody has these blocks in the statistics when the mod sees them for the first time. How many of them are paid when they are broken? */
    public static int paidPlaced(Careers careers, UUID player, String block, int before, int after, int drones) {
        careers.watch(player, block, before);
        for (int i = 0; i < drones; i++) {
            careers.placedFor(player, block);
        }
        int paid = 0;
        for (int i = 0; i < after - before + drones; i++) {
            paid += careers.wasPlaced(player, block, after) ? 0 : 1;
        }
        return paid;
    }

    private long births(int count) {
        if (now / Economy.DAY != birthDay) {
            birthDay = now / Economy.DAY;
            births = 0;
        }
        long sum = 0;
        for (int i = 0; i < count; i++) {
            sum += Work.birth(++births);
        }
        return sum;
    }

    /** What a kill or a harvest gives on average compared with somebody without the career. */
    public double drops(boolean hunting) {
        return 1 + Career.luck(careers.activeLevel(player, hunting ? Career.HUNTER : Career.FARMER)) / 100.0;
    }

    /** Today's offers, for somebody who lives near a village. */
    public List<Mission> offers(long now) {
        return board.offers(player, now, kind -> true);
    }

    public void begin(Mission mission) {
        board.begin(player, mission);
    }

    public void end() {
        board.end(player);
    }
}
