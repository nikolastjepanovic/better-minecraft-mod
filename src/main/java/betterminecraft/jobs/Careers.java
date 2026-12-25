package betterminecraft.jobs;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;

/** The careers of all players in one world. Contains no Minecraft classes. */
public final class Careers {
    private static final class Worker {
        final List<Career> chosen = new ArrayList<>();
        /** What was done in each career so far. It stays when the player does something else for a while. */
        final Map<Career, Long> work = new EnumMap<>(Career.class);
        /** Land, biomes and structures the explorer was paid for. */
        final Set<String> found = new TreeSet<>();
        /** How many of the blocks a player has placed are accounted for. */
        final Map<String, Long> placed = new HashMap<>();
    }

    private final Path file;
    private final Map<UUID, Worker> workers = new HashMap<>();
    private boolean dirty;

    public Careers(Path file) throws IOException {
        this.file = file;
        if (Files.exists(file)) {
            load();
        }
    }

    private Worker worker(UUID player) {
        return workers.computeIfAbsent(player, p -> new Worker());
    }

    public List<Career> chosen(UUID player) {
        Worker worker = workers.get(player);
        return worker == null ? Collections.emptyList() : Collections.unmodifiableList(worker.chosen);
    }

    public boolean has(UUID player, Career career) {
        return chosen(player).contains(career);
    }

    /** False if the player has too many already. */
    public boolean join(UUID player, Career career) {
        List<Career> chosen = worker(player).chosen;
        if (chosen.contains(career) || chosen.size() >= Career.MOST_AT_ONCE) {
            return false;
        }
        dirty = true;
        return chosen.add(career);
    }

    public void leave(UUID player, Career career) {
        dirty |= worker(player).chosen.remove(career);
    }

    public long work(UUID player, Career career) {
        Worker worker = workers.get(player);
        return worker == null ? 0 : worker.work.getOrDefault(career, 0L);
    }

    public int level(UUID player, Career career) {
        return Career.level(work(player, career));
    }

    /** The level, or 0 if this is not what the player does at the moment. */
    public int activeLevel(UUID player, Career career) {
        return has(player, career) ? level(player, career) : 0;
    }

    /**
     * Notes some work.
     *
     * @param cents what it is worth at level 1
     * @return the pay
     */
    public long earn(UUID player, Career career, long cents) {
        int level = level(player, career);
        worker(player).work.merge(career, cents, Long::sum);
        dirty = true;
        return cents * Career.percent(level) / 100;
    }

    /** Whether the explorer has not been paid for this yet. It is noted as well. */
    boolean find(UUID player, String what) {
        boolean isNew = worker(player).found.add(what);
        dirty |= isNew;
        return isNew;
    }

    /**
     * Whether a broken block is one that the player placed before, and so is no work.
     *
     * @param used how often the player has placed such blocks, ever
     */
    boolean wasPlaced(UUID player, String block, long used) {
        Map<String, Long> placed = worker(player).placed;
        Long known = placed.get(block);
        if (known != null && known < used) {
            placed.put(block, known + 1);
            dirty = true;
            return true;
        }
        if (known == null || known > used) { // what was placed long ago is forgiven
            placed.put(block, used);
            dirty = true;
        }
        return false;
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
                String value = p.getProperty(key);
                Worker worker = worker(UUID.fromString(name[1]));
                switch (name[0]) {
                    case "chosen":
                        for (String career : value.split(" ")) {
                            if (!career.isEmpty()) {
                                worker.chosen.add(Career.valueOf(career));
                            }
                        }
                        break;
                    case "work":
                        worker.work.put(Career.valueOf(name[2]), Long.parseLong(value));
                        break;
                    case "found":
                        worker.found.addAll(Arrays.asList(value.split(" ")));
                        break;
                    case "placed":
                        worker.placed.put(name[2], Long.parseLong(value));
                        break;
                    default:
                        break;
                }
            }
        } catch (RuntimeException e) {
            throw new IOException("Cannot read " + file, e);
        }
    }

    public void save() throws IOException {
        if (!dirty) {
            return;
        }
        Properties p = new Properties();
        workers.forEach((id, worker) -> {
            StringBuilder chosen = new StringBuilder();
            worker.chosen.forEach(career -> chosen.append(career.name()).append(' '));
            p.setProperty("chosen." + id, chosen.toString().trim());
            worker.work.forEach((career, work) -> p.setProperty("work." + id + "." + career.name(), Long.toString(work)));
            if (!worker.found.isEmpty()) {
                p.setProperty("found." + id, String.join(" ", worker.found));
            }
            worker.placed.forEach((block, count) -> p.setProperty("placed." + id + "." + block, Long.toString(count)));
        });
        store(p, file, "Better Minecraft Mod careers. Work is in cents of level 1.");
        dirty = false;
    }

    static void store(Properties p, Path file, String comment) throws IOException {
        Files.createDirectories(file.getParent());
        Path temp = file.resolveSibling(file.getFileName() + ".tmp");
        try (OutputStream out = Files.newOutputStream(temp)) {
            p.store(out, comment);
        }
        Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
    }
}
