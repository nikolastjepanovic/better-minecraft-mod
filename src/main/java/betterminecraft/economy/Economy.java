package betterminecraft.economy;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Random;
import java.util.UUID;

/**
 * Balances and market state of one world. Contains no Minecraft classes, so it is the same in every version.
 *
 * <p>Buy prices never change. Sell prices start at {@link #SELL_RATIO} of the buy price and fall as more of the
 * same market is sold, then recover over time. That keeps any single farm from being the only thing worth doing.
 */
public final class Economy {
    public static final long STARTING_BALANCE = 100_00;
    public static final long DAY = 24000;
    public static final int DEMANDS_PER_DAY = 3;

    // tools/generate_prices.py checks for profit loops with these two values. Change them together.
    static final double SELL_RATIO = 0.35;
    static final double DEMAND_BONUS = 1.5;

    /** Selling goods worth this much (at buy price) halves the market's sell price. */
    static final double MARKET_DEPTH = 5_000_00;
    /** Expensive goods get a deeper market: always enough for a few of them. */
    static final double MARKET_DEPTH_ITEMS = 4;
    static final double LOWEST_RATE = 0.1;

    private final Path file;
    private final Map<UUID, Long> balances = new HashMap<>();
    private final Map<String, Supply> supplies = new HashMap<>();
    private long salt = new Random().nextLong();
    private boolean dirty;

    /** How far a market is flooded, in cents of buy price, as of a point in time. */
    private static final class Supply {
        final double amount;
        final long time;

        Supply(double amount, long time) {
            this.amount = amount;
            this.time = time;
        }

        /** Half of the surplus is used up every Minecraft day. */
        double at(long now) {
            return amount * Math.pow(0.5, Math.max(0, now - time) / (double) DAY);
        }
    }

    public Economy(Path file) throws IOException {
        this.file = file;
        if (Files.exists(file)) {
            load();
        } else {
            dirty = true; // keep the salt, so today's demands survive a restart
        }
    }

    // --- balances

    public long balance(UUID player) {
        return balances.getOrDefault(player, STARTING_BALANCE);
    }

    private void add(UUID player, long cents) {
        balances.put(player, balance(player) + cents);
        dirty = true;
    }

    // --- buying

    /** Takes the money for {@code count} items. Returns false and changes nothing if the player cannot afford them. */
    public boolean buy(UUID player, Price price, int count) {
        return price.buyable && count > 0 && pay(player, price.buyCents * count);
    }

    /** Takes a positive amount of money. Returns false and changes nothing if the player does not have it. */
    public boolean pay(UUID player, long cents) {
        if (cents <= 0 || balance(player) < cents) {
            return false;
        }
        add(player, -cents);
        return true;
    }

    // --- selling

    /** Share of the full sell price that a market currently pays, from {@link #LOWEST_RATE} to 1. */
    public double rate(Price price, long now) {
        return rate(supply(price.market, now), depth(price.market));
    }

    private double supply(String market, long now) {
        Supply supply = supplies.get(market);
        return supply == null ? 0 : supply.at(now);
    }

    private static double rate(double supply, double depth) {
        return Math.max(LOWEST_RATE, 1 / (1 + supply / depth));
    }

    private static double depth(String market) {
        Price root = PriceTable.get("minecraft:" + market);
        return root == null ? MARKET_DEPTH : Math.max(MARKET_DEPTH, MARKET_DEPTH_ITEMS * root.buyCents);
    }

    public Quote quote(long now) {
        return new Quote(now);
    }

    /** Adds up a sale, each item lowering the price of the next. Nothing changes until {@link #accept}. */
    public final class Quote {
        private final long now;
        private final Map<String, Double> supply = new HashMap<>();
        private long total;

        private Quote(long now) {
            this.now = now;
        }

        /**
         * @param condition remaining durability from 0 to 1; 1 for anything that is not damaged
         * @return what this batch pays, in cents
         */
        public long add(Price price, int count, double condition) {
            double depth = depth(price.market);
            double surplus = supply.containsKey(price.market) ? supply.get(price.market) : supply(price.market, now);
            double worth = price.buyCents * condition;
            double full = worth * SELL_RATIO * (isDemanded(price.market, now) ? DEMAND_BONUS : 1);
            double pays = 0;
            for (int i = 0; i < count; i++) {
                pays += full * rate(surplus, depth);
                surplus += worth;
            }
            supply.put(price.market, surplus);
            long cents = (long) (pays + 1e-6);
            total += cents;
            return cents;
        }

        public long total() {
            return total;
        }

        /** Pays the player and lowers the market prices. */
        public void accept(UUID player) {
            for (Map.Entry<String, Double> e : supply.entrySet()) {
                supplies.put(e.getKey(), new Supply(e.getValue(), now));
            }
            supply.clear();
            Economy.this.add(player, total);
            total = 0;
        }
    }

    // --- daily demand

    /** The goods whose whole market pays extra today. The same for the entire Minecraft day. */
    public List<Price> demands(long now) {
        List<Price> goods = new ArrayList<>(PriceTable.demandable());
        Collections.shuffle(goods, new Random(salt ^ (now / DAY) * 0x9E3779B97F4A7C15L));
        return goods.subList(0, DEMANDS_PER_DAY);
    }

    public boolean isDemanded(String market, long now) {
        for (Price price : demands(now)) {
            if (price.market.equals(market)) {
                return true;
            }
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
                String value = p.getProperty(key);
                if (key.equals("salt")) {
                    salt = Long.parseLong(value);
                } else if (key.startsWith("balance.")) {
                    balances.put(UUID.fromString(key.substring("balance.".length())), Long.parseLong(value));
                } else if (key.startsWith("supply.")) {
                    String[] parts = value.split("@");
                    supplies.put(key.substring("supply.".length()), new Supply(Double.parseDouble(parts[0]), Long.parseLong(parts[1])));
                }
            }
        } catch (RuntimeException e) {
            throw new IOException("Cannot read " + file, e);
        }
    }

    /** Called together with the world save, so items and money always belong to the same moment. */
    public void save() throws IOException {
        if (!dirty) {
            return;
        }
        Properties p = new Properties();
        p.setProperty("salt", Long.toString(salt));
        balances.forEach((id, cents) -> p.setProperty("balance." + id, Long.toString(cents)));
        supplies.forEach((market, s) -> p.setProperty("supply." + market, s.amount + "@" + s.time));
        Files.createDirectories(file.getParent());
        Path temp = file.resolveSibling(file.getFileName() + ".tmp");
        try (OutputStream out = Files.newOutputStream(temp)) {
            p.store(out, "Better Minecraft Mod economy. Money is in cents.");
        }
        Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
        dirty = false;
    }
}
