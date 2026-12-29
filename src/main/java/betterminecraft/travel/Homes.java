package betterminecraft.travel;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Properties;
import java.util.UUID;

/** Where the homes of all players are, where they died last, and what it costs to go there. Contains no Minecraft classes. */
public final class Homes {
    public static final String FIRST = "home";
    /** What each further home costs, in cents. */
    private static final long[] PRICES = {100_00, 2_500_00, 7_500_00, 15_000_00, 30_000_00, 60_000_00, 120_000_00, 250_000_00, 500_000_00};
    public static final int MOST = PRICES.length;

    static final long FIRST_TRIP = 10_00;
    static final long TRIP = 25_00;
    /** One more dollar for every so many blocks. */
    static final int BLOCKS_PER_DOLLAR = 20;
    static final long LONGEST_TRIP = 500_00;

    /** Going back to where you died costs this share of what the shop would pay for the things you lost there. */
    static final double BACK_SHARE = 0.10;
    static final long CHEAPEST_BACK = 100_00;
    static final long DEAREST_BACK = 10_000_00;

    /** A place in some dimension. */
    public static final class Place {
        public final String dimension;
        public final double x;
        public final double y;
        public final double z;

        public Place(String dimension, double x, double y, double z) {
            this.dimension = dimension;
            this.x = x;
            this.y = y;
            this.z = z;
        }

        public String text() {
            return (int) Math.floor(x) + ", " + (int) Math.floor(y) + ", " + (int) Math.floor(z)
                + (dimension.equals("minecraft:overworld") ? "" : " in the " + dimension.replaceAll("^\\w+:(the_)?", "").replace('_', ' '));
        }

        private String write() {
            return x + "@" + y + "@" + z + "@" + dimension;
        }

        private static Place read(String text) {
            String[] parts = text.split("@", 4);
            return new Place(parts[3], Double.parseDouble(parts[0]), Double.parseDouble(parts[1]), Double.parseDouble(parts[2]));
        }
    }

    private static final class Owner {
        /** In the order in which they were set. The first one is the cheap one. */
        final Map<String, Place> homes = new LinkedHashMap<>();
        int bought;
        Place death;
        /** What the shop would pay for everything that was lost there. */
        long lost;
    }

    private final Path file;
    private final Map<UUID, Owner> owners = new HashMap<>();
    private boolean dirty;

    public Homes(Path file) throws IOException {
        this.file = file;
        if (Files.exists(file)) {
            load();
        }
    }

    private Owner owner(UUID player) {
        return owners.computeIfAbsent(player, p -> new Owner());
    }

    // --- homes

    public Map<String, Place> of(UUID player) {
        return owners.containsKey(player) ? Collections.unmodifiableMap(owners.get(player).homes) : Collections.emptyMap();
    }

    /** How many homes the player has paid for. */
    public int bought(UUID player) {
        return owners.containsKey(player) ? owners.get(player).bought : 0;
    }

    /** Of the next home, or 0 if there is none left. */
    public long price(UUID player) {
        return bought(player) < MOST ? PRICES[bought(player)] : 0;
    }

    public static long price(int index) {
        return PRICES[index];
    }

    public void buy(UUID player) {
        Owner owner = owner(player);
        owner.bought = Math.min(MOST, owner.bought + 1);
        dirty = true;
    }

    /** Names a place, or moves the home that has this name. Returns false if all homes are in use. */
    public boolean set(UUID player, String name, Place place) {
        Owner owner = owner(player);
        if (!owner.homes.containsKey(name) && owner.homes.size() >= owner.bought) {
            return false;
        }
        owner.homes.put(name, place);
        dirty = true;
        return true;
    }

    /** What was paid for it stays paid, so another home can take its place. */
    public boolean remove(UUID player, String name) {
        boolean removed = owners.containsKey(player) && owners.get(player).homes.remove(name) != null;
        dirty |= removed;
        return removed;
    }

    /** "home", "home2" and so on: the first name that is free. */
    public String freeName(UUID player) {
        String name = FIRST;
        for (int i = 2; of(player).containsKey(name); i++) {
            name = FIRST + i;
        }
        return name;
    }

    public static boolean isName(String text) {
        return text.matches("[a-z0-9_-]{1,16}");
    }

    /** What the way to a home costs. The first one is always cheap. */
    public long trip(UUID player, String name, Place from) {
        Place home = of(player).get(name);
        boolean first = of(player).keySet().iterator().next().equals(name);
        if (first) {
            return FIRST_TRIP;
        }
        if (!home.dimension.equals(from.dimension)) {
            return LONGEST_TRIP;
        }
        long blocks = Math.round(Math.hypot(home.x - from.x, home.z - from.z));
        return Math.min(LONGEST_TRIP, TRIP + blocks / BLOCKS_PER_DOLLAR * 100);
    }

    // --- the last death

    public void died(UUID player, Place place) {
        Owner owner = owner(player);
        owner.death = place;
        owner.lost = 0;
        dirty = true;
    }

    /** Something fell out of the inventory. */
    public void lost(UUID player, long cents) {
        owner(player).lost += cents;
        dirty = true;
    }

    /** Null if the player has not died, or was back already. */
    public Place death(UUID player) {
        return owners.containsKey(player) ? owners.get(player).death : null;
    }

    public void forgetDeath(UUID player) {
        owner(player).death = null;
        owner(player).lost = 0;
        dirty = true;
    }

    /**
     * What it costs to go back. Never more than half of the money somebody has, because whoever has just lost everything
     * would otherwise be stuck.
     */
    public long back(UUID player, long balance) {
        long cents = Math.round(owner(player).lost * BACK_SHARE);
        cents = Math.max(CHEAPEST_BACK, Math.min(DEAREST_BACK, cents));
        return Math.min(cents - cents % 100, Math.max(0, balance / 2));
    }

    // --- storage

    private void load() throws IOException {
        Properties p = new Properties();
        try (InputStream in = Files.newInputStream(file)) {
            p.load(in);
        }
        try {
            for (String key : p.stringPropertyNames()) {
                Owner owner = owner(UUID.fromString(key));
                for (String line : p.getProperty(key).split("\n")) {
                    String[] parts = line.split("=", 2);
                    if (parts[0].equals("bought")) {
                        owner.bought = Integer.parseInt(parts[1]);
                    } else if (parts[0].equals("lost")) {
                        owner.lost = Long.parseLong(parts[1]);
                    } else if (parts[0].equals("death")) {
                        owner.death = Place.read(parts[1]);
                    } else if (parts[0].startsWith("home:")) {
                        owner.homes.put(parts[0].substring("home:".length()), Place.read(parts[1]));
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
        owners.forEach((id, owner) -> {
            StringBuilder text = new StringBuilder("bought=" + owner.bought + "\nlost=" + owner.lost);
            if (owner.death != null) {
                text.append("\ndeath=").append(owner.death.write());
            }
            owner.homes.forEach((name, place) -> text.append("\nhome:").append(name).append('=').append(place.write()));
            p.setProperty(id.toString(), text.toString());
        });
        Files.createDirectories(file.getParent());
        Path temp = file.resolveSibling(file.getFileName() + ".tmp");
        try (OutputStream out = Files.newOutputStream(temp)) {
            p.store(out, "Better Minecraft Mod homes");
        }
        Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
        dirty = false;
    }
}
