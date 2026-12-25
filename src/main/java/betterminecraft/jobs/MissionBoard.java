package betterminecraft.jobs;

import betterminecraft.economy.Economy;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;

/** The missions of all players in one world: three offers a day, and the one that is under way. Contains no Minecraft classes. */
public final class MissionBoard {
    /** Cents for each level. */
    static final long[] PAY = {1_500_00, 3_500_00, 8_000_00};
    static final String[][] REWARDS = {
        {"golden_apple:2", "ender_pearl:8", "experience_bottle:16", "saddle:1", "iron_block:2", "gold_block:1"},
        {"diamond:4", "totem_of_undying:1", "heart_of_the_sea:1", "nautilus_shell:4", "golden_apple:6", "echo_shard:4"},
        {"netherite_ingot:1", "enchanted_golden_apple:1", "trident:1", "diamond_block:2", "wither_skeleton_skull:1", "music_disc_pigstep:1"}};
    /** The entity and the name, for each level. */
    static final String[][] OUTLAWS = {
        {"vindicator:Black Jack", "husk:Dusty Pete", "skeleton:Crooked Tom", "vindicator:Iron Rosa"},
        {"vindicator:The Butcher", "husk:Sandstorm Sam", "stray:Cold Clara", "vindicator:Red Barbara"},
        {"vindicator:The Red Baron", "husk:The Pharaoh", "wither_skeleton:The Black Knight", "skeleton:Deadeye"}};
    static final String[][] BEASTS = {
        {"spider:Old Eight-Legs", "husk:The Ogre", "cave_spider:The Lurker"},
        {"cave_spider:The Black Widow", "husk:The Mountain Troll", "ravager:The Ram"},
        {"ravager:The Horned Fury", "iron_golem:The Iron Giant", "spider:The Queen of the Woods"}};
    private static final String[] PARCELS = {"Medicine", "Crown jewels", "Secret letters", "A dragon egg, maybe", "Rare spices", "A love letter",
        "The mayor's wig", "Wedding rings", "An old map", "Blueprints"};
    private static final String[] PIRATES = {"Captain Redbeard", "One-Eyed Mary", "the Lost King", "the Sand Queen", "Barnacle Bill", "the Drowned Duke"};
    static final String[] LOOT = {"golden_helmet:The Golden Crown", "clock:The Duke's Watch", "prismarine_crystals:The Star of the North",
        "goat_horn:The Horn of the Hills", "spyglass:The Admiral's Spyglass", "amethyst_shard:The Violet Eye"};

    private static final class Desk {
        long day = -1;
        List<Mission> offers = new ArrayList<>();
        /** Under way, or null. */
        Mission current;
    }

    private final Path file;
    private final Random random;
    private final Map<UUID, Desk> desks = new HashMap<>();
    /** Bandits and customers of missions that are over. They leave as soon as somebody comes near. */
    final Set<UUID> leaving = new LinkedHashSet<>();
    private boolean dirty;

    public MissionBoard(Path file) throws IOException {
        this(file, new Random());
    }

    MissionBoard(Path file, Random random) throws IOException {
        this.file = file;
        this.random = random;
        if (Files.exists(file)) {
            load();
        }
    }

    private Desk desk(UUID player) {
        return desks.computeIfAbsent(player, p -> new Desk());
    }

    /** The mission under way, or null. */
    public Mission current(UUID player) {
        Desk desk = desks.get(player);
        return desk == null ? null : desk.current;
    }

    /**
     * Today's three offers, one of each level and all different.
     *
     * @param possible what can be done where the player is; only asked when there are new offers
     */
    public List<Mission> offers(UUID player, long now, Predicate<Mission.Kind> possible) {
        Desk desk = desk(player);
        long day = now / Economy.DAY;
        if (desk.day != day) {
            List<Mission.Kind> kinds = new ArrayList<>(Arrays.asList(Mission.Kind.values()));
            kinds.removeIf(possible.negate());
            Collections.shuffle(kinds, random);
            desk.offers = new ArrayList<>();
            for (int level = 1; level <= Mission.LEVELS; level++) {
                desk.offers.add(make(kinds.get(level - 1), level));
            }
            desk.day = day;
            dirty = true;
        }
        return Collections.unmodifiableList(desk.offers);
    }

    private String pick(String... from) {
        return from[random.nextInt(from.length)];
    }

    Mission make(Mission.Kind kind, int level) {
        String subject = "";
        String name;
        switch (kind) {
            case BOUNTY:
            case BEAST:
            case HEIST:
                String[] pair = pick(kind == Mission.Kind.BOUNTY ? OUTLAWS[level - 1] : kind == Mission.Kind.BEAST ? BEASTS[level - 1] : LOOT).split(":");
                subject = pair[0];
                name = pair[1];
                break;
            case DELIVERY:
                name = pick(PARCELS);
                break;
            case TREASURE:
                name = pick(PIRATES);
                break;
            default:
                name = "The village";
        }
        String[] reward = pick(REWARDS[level - 1]).split(":");
        long pay = Math.round(PAY[level - 1] * (0.9 + 0.3 * random.nextDouble()) / 50_00) * 50_00;
        return new Mission(kind, level, name, subject, pay, reward[0], Integer.parseInt(reward[1]));
    }

    /** Begins one of today's offers. */
    void begin(UUID player, Mission offer) {
        Desk desk = desk(player);
        if (desk.current != null) {
            throw new IllegalStateException("There is a mission already");
        }
        desk.offers.remove(offer);
        desk.current = offer;
        dirty = true;
    }

    void end(UUID player) {
        Desk desk = desk(player);
        leaving.addAll(desk.current.enemies);
        if (desk.current.customer != null) {
            leaving.add(desk.current.customer);
        }
        desk.current = null;
        dirty = true;
    }

    Map<UUID, Mission> all() {
        Map<UUID, Mission> all = new HashMap<>();
        desks.forEach((id, desk) -> {
            if (desk.current != null) {
                all.put(id, desk.current);
            }
        });
        return all;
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
                String value = p.getProperty(key);
                if (key.equals("leaving")) {
                    leaving.addAll(Mission.ids(value));
                } else if (key.startsWith("offers.")) {
                    Desk desk = desk(UUID.fromString(key.substring("offers.".length())));
                    String[] parts = value.split("\\|");
                    desk.day = Long.parseLong(parts[0]);
                    for (int i = 1; i < parts.length; i++) {
                        desk.offers.add(Mission.read(parts[i]));
                    }
                } else if (key.startsWith("current.")) {
                    desk(UUID.fromString(key.substring("current.".length()))).current = Mission.read(value);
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
        desks.forEach((id, desk) -> {
            StringBuilder offers = new StringBuilder(Long.toString(desk.day));
            desk.offers.forEach(offer -> offers.append('|').append(offer.write()));
            p.setProperty("offers." + id, offers.toString());
            if (desk.current != null) {
                p.setProperty("current." + id, desk.current.write());
            }
        });
        p.setProperty("leaving", Mission.join(leaving));
        Careers.store(p, file, "Better Minecraft Mod missions. Money is in cents.");
        dirty = false;
    }
}
