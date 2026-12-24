package betterminecraft.jobs;

import betterminecraft.economy.Economy;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.function.ToLongFunction;

/**
 * The offers and the jobs of all players in one world. Contains no Minecraft classes.
 *
 * <p>Every type of job is a deck of cards: a job that was offered does not come back before all others were.
 */
public final class JobBoard {
    public static final int OFFERS = 3;
    public static final int MOST_AT_ONCE = 3;

    private static final class Desk {
        /** The day on which the offers of a type were made. */
        final Map<Job.Type, Long> days = new EnumMap<>(Job.Type.class);
        final Map<Job.Type, List<Offer>> offers = new EnumMap<>(Job.Type.class);
        final Map<Job.Type, Set<String>> shown = new EnumMap<>(Job.Type.class);
        final List<Contract> contracts = new ArrayList<>();
        /** The job in the bar at the top of the screen, or null. */
        Contract watched;
    }

    private final Path file;
    private final Random random;
    private final Map<UUID, Desk> desks = new HashMap<>();
    private boolean dirty;

    public JobBoard(Path file) throws IOException {
        this(file, new Random());
    }

    JobBoard(Path file, Random random) throws IOException {
        this.file = file;
        this.random = random;
        if (Files.exists(file)) {
            load();
        }
    }

    private Desk desk(UUID player) {
        return desks.computeIfAbsent(player, p -> new Desk());
    }

    // --- offers

    /**
     * Today's offers of one type. They are made when somebody looks, so no job is used up unseen.
     *
     * @param possible whether the player has got far enough for a job
     * @param base what the player's statistics say about a job
     */
    public List<Offer> offers(UUID player, Job.Type type, long now, Predicate<Job> possible, ToLongFunction<Job> base) {
        Desk desk = desk(player);
        long day = now / Economy.DAY;
        if (!Long.valueOf(day).equals(desk.days.get(type))) {
            List<Offer> offers = new ArrayList<>();
            for (Job job : draw(desk, type, possible)) {
                offers.add(Offer.make(job, random, base.applyAsLong(job)));
            }
            desk.offers.put(type, offers);
            desk.days.put(type, day);
            dirty = true;
        }
        return Collections.unmodifiableList(desk.offers.get(type));
    }

    private List<Job> draw(Desk desk, Job.Type type, Predicate<Job> possible) {
        Set<String> shown = desk.shown.computeIfAbsent(type, t -> new HashSet<>());
        List<Job> deck = new ArrayList<>(JobTable.of(type));
        deck.removeIf(job -> !possible.test(job) || desk.contracts.stream().anyMatch(c -> c.job == job));
        Collections.shuffle(deck, random);
        List<Job> drawn = new ArrayList<>();
        take(deck, shown, drawn, true);
        take(deck, shown, drawn, false);
        if (drawn.size() < OFFERS) { // all were shown: shuffle the deck and start again
            shown.clear();
            drawn.forEach(job -> shown.add(job.id));
            take(deck, shown, drawn, true);
            take(deck, shown, drawn, false);
        }
        return drawn;
    }

    /** @param different whether to leave out jobs that are about the same thing as one that is drawn already */
    private static void take(List<Job> deck, Set<String> shown, List<Job> drawn, boolean different) {
        for (Job job : deck) {
            if (drawn.size() < OFFERS && !shown.contains(job.id)
                    && !(different && drawn.stream().anyMatch(d -> d.targets()[0].equals(job.targets()[0])))) {
                drawn.add(job);
                shown.add(job.id);
            }
        }
    }

    /** Notes a purchase, so that goods from the shop do not count for an offer that is already on the board. */
    public void bought(UUID player, String market, long cents) {
        for (List<Offer> offers : desk(player).offers.values()) {
            for (Offer offer : offers) {
                if (offer.job.goal == Job.Goal.SUPPLY && Offer.price(offer.job).market.equals(market)) {
                    offer.bought += cents;
                    dirty = true;
                }
            }
        }
    }

    /** The job for which the player has to find such goods alone, or null. The shop does not sell them until it is done. */
    public Job forbids(UUID player, String market) {
        for (Contract contract : contracts(player)) {
            if (contract.job.goal == Job.Goal.SUPPLY && Offer.price(contract.job).market.equals(market)) {
                return contract.job;
            }
        }
        return null;
    }

    // --- contracts

    public List<Contract> contracts(UUID player) {
        Desk desk = desks.get(player);
        return desk == null ? Collections.emptyList() : Collections.unmodifiableList(desk.contracts);
    }

    /** Takes the entry fee. Null if the player cannot take the job. */
    Contract accept(UUID player, Offer offer, Economy economy, long now, String dimension, int x, int z) {
        Desk desk = desk(player);
        if (offer.taken || desk.contracts.size() >= MOST_AT_ONCE || !economy.pay(player, offer.fee, "Entry fee: " + offer.job.title, "writable_book")) {
            return null;
        }
        offer.taken = true;
        Contract contract = new Contract(offer, now + offer.time(), dimension, x, z);
        desk.contracts.add(contract);
        desk.watched = contract;
        dirty = true;
        return contract;
    }

    /** Returns what the bank kept. */
    long finish(UUID player, Contract contract, Economy economy) {
        remove(player, contract);
        return economy.finishJob(player, contract.fee, contract.pay, contract.job.level, contract.job.title);
    }

    /** Too late, a broken rule, or the player gave up. */
    void fail(UUID player, Contract contract, Economy economy) {
        remove(player, contract);
        economy.failJob(player);
    }

    private void remove(UUID player, Contract contract) {
        Desk desk = desk(player);
        if (!desk.contracts.remove(contract)) {
            throw new IllegalStateException("This job is over already");
        }
        if (desk.watched == contract) {
            desk.watched = desk.contracts.isEmpty() ? null : desk.contracts.get(desk.contracts.size() - 1);
        }
        dirty = true;
    }

    /** The job in the bar at the top of the screen, or null. */
    public Contract watched(UUID player) {
        Desk desk = desks.get(player);
        return desk == null ? null : desk.watched;
    }

    /** Shows this job at the top of the screen, or hides it if it is there already. */
    public void watch(UUID player, Contract contract) {
        Desk desk = desk(player);
        desk.watched = desk.watched == contract ? null : contract;
        dirty = true;
    }

    void changed() {
        dirty = true;
    }

    // --- storage

    private void load() throws IOException {
        Properties p = new Properties();
        try (InputStream in = Files.newInputStream(file)) {
            p.load(in);
        }
        try {
            for (String key : p.stringPropertyNames()) {
                String[] name = key.split("\\.");
                String[] parts = p.getProperty(key).split("\\|", -1);
                Desk desk = desk(UUID.fromString(name[1]));
                if (name[0].equals("offers")) {
                    Job.Type type = Job.Type.valueOf(name[2]);
                    List<Offer> offers = new ArrayList<>();
                    for (int i = 1; i < parts.length; i++) {
                        String[] f = parts[i].split("~");
                        if (JobTable.get(f[0]) != null) { // an update can remove jobs
                            Offer offer = new Offer(JobTable.get(f[0]), Integer.parseInt(f[1]), Long.parseLong(f[2]), Long.parseLong(f[3]), Long.parseLong(f[4]));
                            offer.bought = Long.parseLong(f[5]);
                            offer.taken = Boolean.parseBoolean(f[6]);
                            offers.add(offer);
                        }
                    }
                    desk.offers.put(type, offers);
                    desk.days.put(type, Long.parseLong(parts[0]));
                } else if (name[0].equals("shown")) {
                    desk.shown.put(Job.Type.valueOf(name[2]), new HashSet<>(List.of(parts)));
                } else if (name[0].equals("contracts")) {
                    for (int i = 1; i < parts.length; i++) {
                        String[] f = parts[i].split("~");
                        Job job = JobTable.get(f[0]);
                        if (job == null) {
                            continue;
                        }
                        Contract c = new Contract(job, Integer.parseInt(f[1]), Long.parseLong(f[2]), Long.parseLong(f[3]), Long.parseLong(f[4]),
                            f[5], Integer.parseInt(f[6]), Integer.parseInt(f[7]));
                        c.base = Long.parseLong(f[8]);
                        c.ruleBase = Long.parseLong(f[9]);
                        c.deathBase = Long.parseLong(f[10]);
                        c.count = Long.parseLong(f[11]);
                        c.toX = Integer.parseInt(f[12]);
                        c.toZ = Integer.parseInt(f[13]);
                        c.bought = Long.parseLong(f[14]);
                        desk.contracts.add(c);
                        if (parts[0].equals(job.id)) {
                            desk.watched = c;
                        }
                    }
                }
            }
        } catch (RuntimeException e) {
            throw new IOException("Cannot read " + file, e);
        }
    }

    /** Called together with the world save. */
    public void save() throws IOException {
        if (!dirty) {
            return;
        }
        Properties p = new Properties();
        desks.forEach((id, desk) -> {
            desk.offers.forEach((type, offers) -> {
                StringBuilder text = new StringBuilder().append(desk.days.get(type));
                for (Offer o : offers) {
                    text.append('|').append(join(o.job.id, o.amount, o.fee, o.pay, o.base, o.bought, o.taken));
                }
                p.setProperty("offers." + id + "." + type, text.toString());
            });
            desk.shown.forEach((type, shown) -> p.setProperty("shown." + id + "." + type, String.join("|", shown)));
            StringBuilder text = new StringBuilder(desk.watched == null ? "" : desk.watched.job.id);
            for (Contract c : desk.contracts) {
                text.append('|').append(join(c.job.id, c.amount, c.fee, c.pay, c.deadline, c.dimension, c.x, c.z,
                    c.base, c.ruleBase, c.deathBase, c.count, c.toX, c.toZ, c.bought));
            }
            p.setProperty("contracts." + id, text.toString());
        });
        Files.createDirectories(file.getParent());
        Path temp = file.resolveSibling(file.getFileName() + ".tmp");
        try (OutputStream out = Files.newOutputStream(temp)) {
            p.store(out, "Better Minecraft Mod jobs. Money is in cents.");
        }
        Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
        dirty = false;
    }

    private static String join(Object... parts) {
        StringBuilder text = new StringBuilder();
        for (Object part : parts) {
            text.append(text.length() == 0 ? "" : "~").append(part);
        }
        return text.toString();
    }
}
