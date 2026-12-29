package betterminecraft.economy;

import betterminecraft.SaveFile;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Random;
import java.util.UUID;

/**
 * The stock exchange of one world. Contains no Minecraft classes.
 *
 * <p>Prices are a random walk: at every moment the average of everything that can happen next is the price of now, so no
 * pattern in the past says anything about the future, and no way of trading earns money on average. What does pay is
 * owning shares, a little: about 0.15% on a Minecraft day, against a fee of 1% for every purchase and sale. That holds
 * for bankruptcies too, because the owners get what a share is still worth at that moment.
 */
public final class Exchange {
    /** Prices change this often, in ticks. */
    public static final int STEP = 1000;
    public static final int STEPS_PER_DAY = (int) (Economy.DAY / STEP);
    /** Ten Minecraft days. */
    public static final int KEPT = 10 * STEPS_PER_DAY;
    public static final double FEE = 0.01;
    /** Shares of one company that somebody can buy. */
    public static final int MOST_SHARES = 10_000;

    /** What all companies earn on a day, on average. */
    static final double GROWTH = 0.0015;
    /** The share of it that they pay out from time to time. */
    static final double DIVIDEND = 0.005;
    static final int DIVIDEND_DAYS = 5;
    /** What moves all companies together, on a day. */
    static final double MARKET = 0.02;
    /** News about a company come once in this many days, on average. */
    static final int NEWS_DAYS = 6;
    /** A company is bankrupt below this share of the price at which it started. */
    static final double RUIN = 0.04;
    /** From this multiple of the first price on, every share becomes four. */
    static final double SPLIT_AT = 12;
    static final int SPLIT = 4;
    static final int DAYS_CLOSED = 2;

    /** The companies. All of them are made up. */
    public enum Company {
        DEEPSLATE("Deepslate Mining", "DPS", "deepslate_diamond_ore", 120, 0.035, 1.2, "Digs for ores deep below the ground",
            "found a huge vein of diamonds", "had to close a mine that ran into lava"),
        CARROT("Golden Carrot Farms", "GCF", "golden_carrot", 45, 0.025, 0.6, "Feeds half of all villages",
            "reports the best harvest in years", "lost its fields to a swarm of rabbits"),
        REDSTONE("Redstone Dynamics", "RSD", "redstone", 210, 0.06, 1.6, "Builds machines and robots",
            "presented a machine that sorts everything", "has to take back thousands of faulty repeaters"),
        ENDER("Ender Logistics", "END", "ender_pearl", 340, 0.045, 1.3, "Delivers parcels through the End",
            "now delivers in a single second", "lost a shipment in the void"),
        NETHER("Nether Energy", "NTH", "blaze_rod", 85, 0.04, 1.0, "Sells heat from the Nether",
            "opened a power plant on a lava sea", "had a fire in its largest fortress"),
        BANK("Villager Bank", "VBK", "emerald", 150, 0.018, 0.9, "Lends money to villagers, and to you",
            "earned more from loans than ever", "lent too much to a village that is gone"),
        GOLEM("Iron Golem Security", "IGS", "iron_block", 70, 0.03, 0.7, "Protects villages at night",
            "will guard every village in the plains", "is blamed for a raid that got through"),
        CREEPER("Creeper Chemicals", "CRP", "gunpowder", 12, 0.09, 1.4, "Works on gunpowder that is safe. A gamble",
            "says that its powder is finally safe", "blew up its own laboratory"),
        OCEAN("Ocean Harvest", "OCN", "cod", 30, 0.028, 0.5, "Fishes in warm and cold seas",
            "found new fishing grounds", "caught mostly old boots this week");

        public final String title;
        public final String sign;
        /** The id of an item that stands for it, without the "minecraft:" namespace. */
        public final String icon;
        /** In cents. */
        public final long start;
        /** What moves this company alone, on a day. */
        final double swing;
        /** How much it follows the market. */
        final double beta;
        public final String about;
        final String good;
        final String bad;

        /** How likely it is to lose nearly everything, in words. */
        public String risk() {
            double all = Math.sqrt(square(swing) + square(beta * MARKET));
            return all < 0.031 ? "low" : all < 0.048 ? "medium" : all < 0.08 ? "high" : "very high";
        }

        Company(String title, String sign, String icon, int dollars, double swing, double beta, String about, String good, String bad) {
            this.title = title;
            this.sign = sign;
            this.icon = icon;
            this.start = dollars * 100L;
            this.swing = swing;
            this.beta = beta;
            this.about = about;
            this.good = good;
            this.bad = bad;
        }
    }

    /** Something that happened to a company. */
    public static final class News {
        public final Company company;
        public final String text;
        public final boolean good;
        /** The time of the world, in ticks. */
        public final long time;

        News(Company company, String text, boolean good, long time) {
            this.company = company;
            this.text = text;
            this.good = good;
            this.time = time;
        }
    }

    private static final class Stock {
        /** In cents, with fractions. */
        double price;
        /** Whole cents after every step, oldest first. */
        final Deque<Integer> past = new ArrayDeque<>();
        /** 1 usually, more for a while after news. */
        double unrest = 1;
        /** Steps until a new company takes the place of a bankrupt one. */
        int closed;
    }

    /** Shares of one company that belong to one player. */
    private static final class Holding {
        int shares;
        /** What they cost, with fees. */
        long paid;
        /** What they have paid out since. */
        long dividends;
    }

    private static final int NEWS_KEPT = 9;

    private final Path file;
    private final Map<Company, Stock> stocks = new EnumMap<>(Company.class);
    private final Map<UUID, Map<Company, Holding>> holdings = new HashMap<>();
    private final Deque<News> news = new ArrayDeque<>();
    private long seed = new Random().nextLong();
    /** The last step that was calculated. */
    private long step = -1;
    private boolean dirty;

    public Exchange(Path file) throws IOException {
        this(file, new Random().nextLong());
    }

    Exchange(Path file, long seed) throws IOException {
        this.file = file;
        this.seed = seed;
        for (Company company : Company.values()) {
            Stock stock = new Stock();
            stock.price = company.start;
            stocks.put(company, stock);
        }
        if (file != null && Files.exists(file)) {
            load();
        }
    }

    // --- prices

    /** Of one share, in cents. 0 while the company is bankrupt. */
    public long price(Company company) {
        Stock stock = stocks.get(company);
        return stock.closed > 0 ? 0 : Math.round(stock.price);
    }

    public boolean isOpen(Company company) {
        return stocks.get(company).closed == 0;
    }

    /** Whether half of the price of now would already be too little to go on. */
    public boolean isInDanger(Company company) {
        return isOpen(company) && stocks.get(company).price < 2 * RUIN * company.start;
    }

    /** The prices of the last days, oldest first. */
    public List<Integer> past(Company company) {
        return new ArrayList<>(stocks.get(company).past);
    }

    /** The change over so many steps, such as 0.05 for 5% more. */
    public double change(Company company, int steps) {
        List<Integer> past = past(company);
        if (past.isEmpty() || !isOpen(company)) {
            return 0;
        }
        int before = past.get(Math.max(0, past.size() - 1 - steps));
        return before == 0 ? 0 : price(company) / (double) before - 1;
    }

    /** Newest first. */
    public List<News> news() {
        List<News> newest = new ArrayList<>(news);
        Collections.reverse(newest);
        return newest;
    }

    /** Ticks until prices change again. */
    public long untilNext(long now) {
        return STEP - Math.floorMod(now, (long) STEP);
    }

    /** Lets prices change if it is time. Returns what the owners of shares should hear about. */
    public List<Economy.Notice> tick(long now, Economy economy) {
        List<Economy.Notice> notices = new ArrayList<>();
        long current = Math.floorDiv(now, (long) STEP);
        if (step < 0) { // a new world gets a past, so that there is something to see
            step = current - KEPT;
            while (step < current) {
                next(null, new ArrayList<>());
            }
            news.clear();
        }
        // After a jump in time, the days between are left out. They would only be noise.
        step = Math.max(step, current - KEPT);
        while (step < current) {
            next(economy, notices);
        }
        return notices;
    }

    private void next(Economy economy, List<Economy.Notice> notices) {
        step++;
        dirty = true;
        Random random = new Random(mix(seed + step * 0x9E3779B97F4A7C15L));
        double hour = Math.sqrt(1.0 / STEPS_PER_DAY);
        double market = random.nextGaussian() * MARKET * hour;
        for (Company company : Company.values()) {
            Stock stock = stocks.get(company);
            double alone = random.nextGaussian();
            boolean isNews = random.nextInt(NEWS_DAYS * STEPS_PER_DAY) == 0;
            double luck = random.nextDouble();
            double up = 0.06 + 0.8 * random.nextDouble() * company.swing * 5;
            double down = 0.06 + 0.6 * random.nextDouble() * company.swing * 5;
            if (stock.closed > 0) {
                if (--stock.closed == 0) {
                    stock.price = company.start;
                    stock.past.clear();
                    stock.unrest = 1;
                    tell(new News(company, "is back with new shares at " + Money.format(company.start), true, step * STEP), null, notices);
                }
                remember(stock);
                continue;
            }
            double swing = company.swing * stock.unrest * hour;
            double variance = square(swing) + square(company.beta * MARKET * hour);
            // Subtracting half of the variance makes the average of all possible prices the price of now
            stock.price *= Math.exp(company.beta * market + swing * alone - variance / 2 + GROWTH / STEPS_PER_DAY);
            stock.unrest = 1 + (stock.unrest - 1) * 0.94;
            if (isNews) {
                // The better the good news would be, the less likely they are: the average stays the same
                boolean good = luck < down / (up + down);
                stock.price *= good ? 1 + up : 1 - down;
                stock.unrest = 2.2;
                tell(new News(company, good ? company.good : company.bad, good, step * STEP), good ? up : -down, notices);
            }
            if (stock.price < company.start * RUIN) {
                long rest = Math.round(stock.price);
                stock.price = 0;
                stock.closed = DAYS_CLOSED * STEPS_PER_DAY;
                tell(new News(company, "is bankrupt. Its owners got the last " + Money.format(rest) + " for each share", false, step * STEP), null, notices);
                holdings.forEach((player, own) -> {
                    Holding lost = own.remove(company);
                    if (lost != null && economy != null) {
                        economy.earn(player, rest * lost.shares, "What was left of " + company.title, company.icon);
                    }
                });
            } else if (stock.price > company.start * SPLIT_AT) {
                split(company, stock, notices);
            }
            remember(stock);
        }
        if (economy != null && step % (DIVIDEND_DAYS * STEPS_PER_DAY) == 0) {
            payDividends(economy, notices);
        }
    }

    /** Turns similar numbers into very different ones. */
    private static long mix(long x) {
        x = (x ^ x >>> 30) * 0xBF58476D1CE4E5B9L;
        x = (x ^ x >>> 27) * 0x94D049BB133111EBL;
        return x ^ x >>> 31;
    }

    private static double square(double x) {
        return x * x;
    }

    private static void remember(Stock stock) {
        stock.past.add((int) Math.min(Integer.MAX_VALUE, Math.round(stock.price)));
        if (stock.past.size() > KEPT) {
            stock.past.remove();
        }
    }

    private void split(Company company, Stock stock, List<Economy.Notice> notices) {
        tell(new News(company, "makes " + SPLIT + " shares out of every one", true, step * STEP), null, notices);
        stock.price /= SPLIT;
        List<Integer> before = new ArrayList<>(stock.past);
        stock.past.clear();
        before.forEach(price -> stock.past.add(price / SPLIT));
        holdings.values().stream().filter(own -> own.containsKey(company)).forEach(own -> own.get(company).shares *= SPLIT);
    }

    /** @param change of the price, or null if that is not the point */
    private void tell(News item, Double change, List<Economy.Notice> notices) {
        news.add(item);
        if (news.size() > NEWS_KEPT) {
            news.remove();
        }
        holdings.forEach((player, own) -> {
            if (own.containsKey(item.company)) {
                notices.add(new Economy.Notice(player, item.company.title + " " + item.text
                    + (change == null ? "" : String.format(java.util.Locale.ROOT, ". Its shares: %+.0f%%", change * 100)), item.good));
            }
        });
    }

    /** What is paid out is no longer in the company, so the price falls by the same amount. */
    private void payDividends(Economy economy, List<Economy.Notice> notices) {
        holdings.forEach((player, own) -> {
            long sum = 0;
            for (Map.Entry<Company, Holding> e : own.entrySet()) {
                long part = (long) (price(e.getKey()) * DIVIDEND) * e.getValue().shares;
                e.getValue().dividends += part;
                sum += part;
            }
            if (sum > 0) {
                economy.earn(player, sum, "Dividends for your shares", "gold_nugget");
                notices.add(new Economy.Notice(player, "Your shares paid " + Money.format(sum) + " in dividends", true));
            }
        });
        for (Company company : Company.values()) {
            stocks.get(company).price -= (long) (price(company) * DIVIDEND);
        }
    }

    // --- trading

    public int shares(UUID player, Company company) {
        Holding own = holdings.getOrDefault(player, Collections.emptyMap()).get(company);
        return own == null ? 0 : own.shares;
    }

    /** What the shares of one company cost the player, with fees. */
    public long paid(UUID player, Company company) {
        Holding own = holdings.getOrDefault(player, Collections.emptyMap()).get(company);
        return own == null ? 0 : own.paid;
    }

    /** What the shares that the player has of one company have paid out so far. */
    public long dividends(UUID player, Company company) {
        Holding own = holdings.getOrDefault(player, Collections.emptyMap()).get(company);
        return own == null ? 0 : own.dividends;
    }

    /** What selling would bring now. */
    public long value(UUID player, Company company) {
        return proceeds(company, shares(player, company));
    }

    public long value(UUID player) {
        long sum = 0;
        for (Company company : Company.values()) {
            sum += value(player, company);
        }
        return sum;
    }

    public long cost(Company company, int count) {
        return (long) Math.ceil(price(company) * (double) count * (1 + FEE));
    }

    public long proceeds(Company company, int count) {
        return (long) (price(company) * (double) count * (1 - FEE));
    }

    /** How many shares the player can still buy, with this much money. */
    public int affordable(UUID player, Company company, long cents) {
        if (!isOpen(company)) {
            return 0;
        }
        long count = Math.min((long) (cents / (price(company) * (1 + FEE))), MOST_SHARES - shares(player, company));
        while (count > 0 && cost(company, (int) count) > cents) {
            count--;
        }
        return (int) Math.max(0, count);
    }

    /** Returns false and changes nothing if that is not possible. */
    public boolean buy(Economy economy, UUID player, Company company, int count) {
        if (count <= 0 || count > affordable(player, company, economy.balance(player))) {
            return false;
        }
        long cost = cost(company, count);
        if (!economy.pay(player, cost, count, "Bought # x " + company.title, company.icon)) {
            return false;
        }
        Holding own = holdings.computeIfAbsent(player, p -> new EnumMap<>(Company.class)).computeIfAbsent(company, c -> new Holding());
        own.shares += count;
        own.paid += cost;
        dirty = true;
        return true;
    }

    /** @return what the bank kept, as with every sale, or -1 if the player does not have that many */
    public long sell(Economy economy, UUID player, Company company, int count) {
        if (count <= 0 || count > shares(player, company) || !isOpen(company)) {
            return -1;
        }
        Holding own = holdings.get(player).get(company);
        long part = own.paid * count / own.shares;
        own.dividends -= own.dividends * count / own.shares;
        own.shares -= count;
        own.paid -= part;
        if (own.shares == 0) {
            holdings.get(player).remove(company);
        }
        dirty = true;
        return economy.earn(player, proceeds(company, count), "Sold " + count + " x " + company.title, company.icon);
    }

    // --- storage

    private void load() throws IOException {
        Properties p = SaveFile.read(file);
        try {
            SaveFile.require(!p.isEmpty(), "nothing");
            seed = Long.parseLong(p.getProperty("seed"));
            step = Long.parseLong(p.getProperty("step"));
            for (Company company : Company.values()) {
                String text = p.getProperty("stock." + company.name());
                if (text != null) {
                    String[] parts = text.split("@", -1);
                    Stock stock = stocks.get(company);
                    stock.price = Double.parseDouble(parts[0]);
                    stock.unrest = Double.parseDouble(parts[1]);
                    stock.closed = Integer.parseInt(parts[2]);
                    SaveFile.require((stock.closed > 0 || stock.price > 0) && stock.price <= 2.0 * SPLIT_AT * company.start && stock.closed >= 0
                        && stock.unrest >= 0 && stock.unrest <= 10, text);
                    for (String price : parts[3].split(" ")) {
                        if (!price.isEmpty()) {
                            stock.past.add(Integer.parseInt(price));
                        }
                    }
                }
            }
            for (int i = 0; p.containsKey("news." + i); i++) {
                String[] parts = p.getProperty("news." + i).split("@", 4);
                news.add(new News(Company.valueOf(parts[0]), parts[3], Boolean.parseBoolean(parts[2]), Long.parseLong(parts[1])));
            }
            for (String key : p.stringPropertyNames()) {
                if (key.startsWith("shares.")) {
                    String[] name = key.split("\\.");
                    String[] parts = p.getProperty(key).split("@");
                    Holding own = new Holding();
                    own.shares = Integer.parseInt(parts[0]);
                    own.paid = Long.parseLong(parts[1]);
                    SaveFile.require(own.shares > 0, p.getProperty(key));
                    own.dividends = parts.length > 2 ? Long.parseLong(parts[2]) : 0; // not counted in version 1.13
                    holdings.computeIfAbsent(UUID.fromString(name[1]), id -> new EnumMap<>(Company.class)).put(Company.valueOf(name[2]), own);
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
        p.setProperty("seed", Long.toString(seed));
        p.setProperty("step", Long.toString(step));
        stocks.forEach((company, stock) -> {
            StringBuilder past = new StringBuilder();
            stock.past.forEach(price -> past.append(past.length() == 0 ? "" : " ").append(price));
            p.setProperty("stock." + company.name(), stock.price + "@" + stock.unrest + "@" + stock.closed + "@" + past);
        });
        int i = 0;
        for (News item : news) {
            p.setProperty("news." + i++, item.company.name() + "@" + item.time + "@" + item.good + "@" + item.text);
        }
        holdings.forEach((player, all) -> all.forEach((company, own) ->
            p.setProperty("shares." + player + "." + company.name(), own.shares + "@" + own.paid + "@" + own.dividends)));
        SaveFile.write(file, p, "Better Minecraft Mod stock exchange. Money is in cents.");
        dirty = false;
    }
}
