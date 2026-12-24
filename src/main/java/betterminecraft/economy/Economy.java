package betterminecraft.economy;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

/**
 * Balances and loans of one world. Contains no Minecraft classes, so it is the same in every version.
 *
 * <p>Prices never change, however much is sold: the shop pays {@link #SELL_RATIO} of the buy price, and more for the
 * three goods that are in demand that day.
 */
public final class Economy {
    public static final long STARTING_BALANCE = 100_00;
    public static final long DAY = 24000;
    public static final int DEMANDS_PER_DAY = 3;

    // tools/generate_prices.py checks for profit loops with these two values. Change them together.
    static final double SELL_RATIO = 0.35;
    static final double DEMAND_BONUS = 1.5;

    /** What a new customer can borrow. Loans that are repaid on time raise it, up to {@link #HIGHEST_LIMIT}. */
    public static final long FIRST_LIMIT = 10_000_00;
    public static final long HIGHEST_LIMIT = 100_000_00;
    /** A loan is repaid in equal parts. The player chooses how many, and how many Minecraft days apart. */
    public static final List<Integer> INSTALLMENTS = Collections.unmodifiableList(Arrays.asList(3, 5, 7, 10));
    public static final int USUAL_INSTALLMENTS = 5;
    public static final List<Integer> INTERVALS = Collections.unmodifiableList(Arrays.asList(1, 3, 7));
    public static final int USUAL_INTERVAL = 3;
    /** What a loan costs: this share of it, and a little more for every day it runs. */
    static final double LOAN_COST = 0.02;
    static final double LOAN_COST_PER_DAY = 0.005;
    /** Added to the whole debt on every day on which an installment cannot be paid. */
    static final double INTEREST = 0.10;
    /** Interest stops here, so that a forgotten loan stays a number one can read. */
    static final long HIGHEST_DEBT = 1_000_000_00;
    /** Ticks before an installment at which a player without enough money is warned. */
    static final long WARNING = 6000;

    /** Half of the pay for a job is held back until payday, which is the same for everyone. */
    public static final long WEEK = 7 * DAY;
    /** A weekly loan never wants its first installment sooner than this. */
    private static final long GRACE = 2 * DAY;
    /** Finished jobs in a week, and the bonus in percent for them. */
    private static final int[][] BONUS = {{15, 30}, {10, 20}, {6, 10}, {3, 5}};
    /** Good workers can borrow more: this much for each level of every finished job. */
    static final long LIMIT_PER_LEVEL = 1_000_00;
    public static final long HIGHEST_JOB_LIMIT = 400_000_00;
    public static final int JOBS_FOR_LIMIT = 10;
    public static final int SUCCESS_FOR_LIMIT = 80;
    /** The success rate looks at this many jobs, so that a bad start can be made good. */
    private static final int REMEMBERED_JOBS = 50;

    private final Path file;
    private final Map<UUID, Loan> loans = new HashMap<>();
    private final Map<UUID, Long> limits = new HashMap<>();
    private final Set<UUID> hiddenTimers = new HashSet<>();
    private final Map<UUID, Work> work = new HashMap<>();
    private long lastCollection = -1;
    /** The week whose payday was last. */
    private long week = -1;
    private final Map<UUID, Long> balances = new HashMap<>();
    private final History history = new History();
    private long salt = new Random().nextLong();
    private boolean dirty;

    private static final class Loan {
        long debt;
        /** What the debt may still be until the next installment. Anything above it is overdue. */
        long planned;
        long installment;
        long due;
        /** Installments that were paid when they were due. They raise the limit in the end. */
        long onTime;
        boolean wasLate;
        /** Days between two installments. */
        int every = 1;
        /** The part of every installment that is the price of the loan. */
        long interest;
        /** Installments that are not due yet. */
        int left;
        Mercy mercy = Mercy.NONE;
    }

    /** Whoever dies can put off one installment of each loan. */
    private enum Mercy { NONE, OFFERED, USED }

    /** What somebody has earned with jobs. */
    private static final class Work {
        /** Pay that is held back until payday, and the jobs it comes from. */
        long held;
        int jobs;
        /** The levels of all finished jobs, added up. */
        long levels;
        int finished;
        /** The last jobs, oldest first: + for finished and - for failed. */
        String record = "";

        void remember(char result) {
            record += result;
            record = record.substring(Math.max(0, record.length() - REMEMBERED_JOBS));
        }
    }

    /** Something the bank tells a player. */
    public static final class Notice {
        public final UUID player;
        public final String text;
        public final boolean good;

        Notice(UUID player, String text, boolean good) {
            this.player = player;
            this.text = text;
            this.good = good;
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

    /** Every change of money needs a reason, see {@link History#add}. */
    private void add(UUID player, long cents, int count, String reason, String icon) {
        if (cents != 0) {
            balances.put(player, balance(player) + cents);
            history.add(player, cents, balance(player), System.currentTimeMillis(), count, reason, icon);
            dirty = true;
        }
    }

    public History history() {
        return history;
    }

    /** "clay_ball" becomes "Clay Ball". */
    private static String title(String item) {
        StringBuilder title = new StringBuilder();
        for (String word : item.split("_")) {
            title.append(title.length() == 0 ? "" : " ").append(word.substring(0, 1).toUpperCase(Locale.ROOT)).append(word.substring(1));
        }
        return title.toString();
    }

    // --- loans

    public long debt(UUID player) {
        Loan loan = loans.get(player);
        return loan == null ? 0 : loan.debt;
    }

    /** The largest loan the player can get when there is no debt. */
    public long limit(UUID player) {
        return limits.getOrDefault(player, FIRST_LIMIT) + jobLimit(player);
    }

    /** The part of the limit that comes from finished jobs. It shrinks when the player fails too many. */
    public long jobLimit(UUID player) {
        Work done = work.get(player);
        int success = success(player);
        if (done == null || done.finished < JOBS_FOR_LIMIT || success < SUCCESS_FOR_LIMIT) {
            return 0;
        }
        long limit = done.levels * LIMIT_PER_LEVEL * (success - 60) / 40; // half at 80%, all of it at 100%
        return Math.min(HIGHEST_JOB_LIMIT, limit - limit % 100_00);
    }

    /** What the player can borrow now: one loan at a time. */
    public long credit(UUID player) {
        return loans.containsKey(player) ? 0 : limit(player);
    }

    /** Debt from missed installments. While there is any, half of every sale goes to the bank. */
    public long overdue(UUID player) {
        Loan loan = loans.get(player);
        return loan == null ? 0 : Math.max(0, loan.debt - loan.planned);
    }

    /** How many installments ahead the next one is that still needs money. Usually 0; more if the player has paid ahead. */
    private static int paidAhead(Loan loan) {
        int days = 0;
        while (loan.debt <= loan.planned - (days + 1) * loan.installment) {
            days++;
        }
        return days;
    }

    /** What the bank will take at the next installment that is not paid yet, together with everything overdue. */
    public long nextPayment(UUID player) {
        Loan loan = loans.get(player);
        return loan == null ? 0 : Math.min(payoff(loan), loan.debt - Math.max(0, loan.planned - (paidAhead(loan) + 1) * loan.installment));
    }

    /** What it takes to be free of debt today. Installments that have not started yet cost nothing. */
    public long payoff(UUID player) {
        Loan loan = loans.get(player);
        return loan == null ? 0 : payoff(loan);
    }

    private static long payoff(Loan loan) {
        return Math.max(0, loan.debt - loan.interest * Math.max(0, loan.left - 1));
    }

    /** What a loan costs on top of what is borrowed. */
    public static long cost(long cents, int installments, int every) {
        return Math.round(cents * (LOAN_COST + LOAN_COST_PER_DAY * installments * every));
    }

    /** Days between two installments of the player's loan. */
    public int interval(UUID player) {
        Loan loan = loans.get(player);
        return loan == null ? USUAL_INTERVAL : loan.every;
    }

    /** Tells the bank that somebody died, and has perhaps lost everything the loan was spent on. */
    public void died(UUID player) {
        Loan loan = loans.get(player);
        if (loan != null && loan.mercy == Mercy.NONE) {
            loan.mercy = Mercy.OFFERED;
            dirty = true;
        }
    }

    public boolean canPostpone(UUID player) {
        Loan loan = loans.get(player);
        return loan != null && loan.mercy == Mercy.OFFERED;
    }

    /** Moves all installments back by one interval, once per loan and only after a death. */
    public boolean postpone(UUID player) {
        if (!canPostpone(player)) {
            return false;
        }
        Loan loan = loans.get(player);
        loan.due += loan.every * DAY;
        loan.mercy = Mercy.USED;
        dirty = true;
        return true;
    }

    /** Whether the player wants to see the countdown to the next installment all the time. */
    public boolean isTimerShown(UUID player) {
        return !hiddenTimers.contains(player);
    }

    public void switchTimer(UUID player) {
        if (!hiddenTimers.remove(player)) {
            hiddenTimers.add(player);
        }
        dirty = true;
    }

    /** Ticks until the next installment that is not paid yet. */
    public long untilPayment(UUID player, long now) {
        Loan loan = loans.get(player);
        return loan == null ? DAY : Math.max(0, loan.due + paidAhead(loan) * loan.every * DAY - now);
    }

    /** What has to be paid each time for a loan. */
    public static long installment(long cents, int installments, int every) {
        return (cents + cost(cents, installments, every) + installments - 1) / installments;
    }

    /** Returns false and changes nothing if the bank does not lend this much. */
    public boolean borrow(UUID player, long cents, int installments, int every, long now) {
        if (!INSTALLMENTS.contains(installments) || !INTERVALS.contains(every) || cents <= 0 || cents > credit(player)) {
            return false;
        }
        Loan loan = new Loan();
        loan.debt = cents + cost(cents, installments, every);
        loan.planned = loan.debt;
        loan.installment = installment(cents, installments, every);
        loan.interest = cost(cents, installments, every) / installments;
        loan.left = installments;
        loan.every = every;
        loan.due = now + every * DAY;
        if (every * DAY == WEEK) { // right after payday
            loan.due = now + untilPayday(now) + (untilPayday(now) < GRACE ? WEEK : 0);
        }
        loans.put(player, loan);
        add(player, cents, 0, "Borrowed from the bank", "emerald");
        return true;
    }

    /** Pays back up to {@code cents}, limited by the debt and the balance. Returns what was paid. */
    public long repay(UUID player, long cents) {
        return repay(player, cents, "Repaid the loan");
    }

    private long repay(UUID player, long cents, String reason) {
        long payoff = payoff(player);
        long paid = Math.max(0, Math.min(cents, Math.min(payoff, balance(player))));
        if (paid > 0) {
            add(player, -paid, 0, reason, "paper");
            reduceDebt(player, paid == payoff ? debt(player) : paid);
        }
        return paid;
    }

    private void reduceDebt(UUID player, long cents) {
        Loan loan = loans.get(player);
        loan.debt -= cents;
        if (payoff(loan) <= 0) {
            loans.remove(player);
            raiseLimit(player, loan);
        }
        dirty = true;
    }

    /** Only installments that fell due count, so borrowing and repaying at once does not raise the limit. */
    private void raiseLimit(UUID player, Loan loan) {
        if (!loan.wasLate) {
            long raised = limits.getOrDefault(player, FIRST_LIMIT) + loan.onTime / 2;
            limits.put(player, Math.min(HIGHEST_LIMIT, raised - raised % 100_00));
        }
    }

    /** Takes the installments that are due, or adds interest where the money is missing. Call it every tick. */
    public List<Notice> collect(long now) {
        List<Notice> notices = new ArrayList<>();
        if (now == lastCollection) {
            return notices; // the time can be frozen
        }
        lastCollection = now;
        payWages(now, notices); // first, so that they can cover the installments
        for (UUID player : new ArrayList<>(loans.keySet())) {
            while (loans.containsKey(player) && loans.get(player).due <= now) {
                collect(player, notices);
            }
            if (untilPayment(player, now) == WARNING && nextPayment(player) > funds(player, now)) {
                notices.add(new Notice(player, "The bank wants " + Money.format(nextPayment(player)) + " in 5 minutes, and you have only "
                    + Money.format(balance(player)), false));
            }
        }
        return notices;
    }

    private void collect(UUID player, List<Notice> notices) {
        Loan loan = loans.get(player);
        long wanted = Math.max(0, loan.debt - Math.max(0, loan.planned - loan.installment));
        loan.planned = Math.max(0, loan.planned - loan.installment);
        loan.due += loan.every * DAY;
        loan.left--;
        dirty = true;
        wanted = Math.min(wanted, payoff(loan));
        if (balance(player) >= wanted) {
            loan.onTime += loan.installment - loan.interest;
            repay(player, wanted, "Loan installment");
            if (!loans.containsKey(player)) {
                notices.add(new Notice(player, "The last installment of " + Money.format(wanted) + " is paid. You can now borrow "
                    + Money.format(limit(player)), true));
            } else if (wanted > 0) {
                notices.add(new Notice(player, "Paid the loan installment of " + Money.format(wanted) + ". You still owe "
                    + Money.format(loan.debt), true));
            }
            return;
        }
        repay(player, wanted, "Part of a loan installment, all you had");
        long interest = Math.max(0, Math.min((long) Math.ceil(loan.debt * INTEREST), HIGHEST_DEBT - loan.debt));
        loan.debt += interest;
        loan.wasLate = true;
        notices.add(new Notice(player, "You could not pay the installment of " + Money.format(wanted) + ". The bank added "
            + Money.format(interest) + " interest. You owe " + Money.format(loan.debt) + ", and half of every sale goes to the bank", false));
    }

    // --- jobs

    /** Ticks until everyone gets their wages. */
    public static long untilPayday(long now) {
        return WEEK - Math.floorMod(now, WEEK);
    }

    /** What is held back for the player until payday, without the bonus. */
    public long wages(UUID player) {
        Work done = work.get(player);
        return done == null ? 0 : done.held;
    }

    /** Jobs finished since the last payday. */
    public int jobsThisWeek(UUID player) {
        Work done = work.get(player);
        return done == null ? 0 : done.jobs;
    }

    public int jobsFinished(UUID player) {
        Work done = work.get(player);
        return done == null ? 0 : done.finished;
    }

    /** Percent of the last jobs that were finished. */
    public int success(UUID player) {
        Work done = work.get(player);
        if (done == null || done.record.isEmpty()) {
            return 100;
        }
        return (int) (100 * done.record.chars().filter(c -> c == '+').count() / done.record.length());
    }

    /** Percent added to the wages for this many jobs in a week. */
    public static int bonus(int jobs) {
        for (int[] step : BONUS) {
            if (jobs >= step[0]) {
                return step[1];
            }
        }
        return 0;
    }

    /** How many jobs the next higher bonus takes, or 0 if there is none. */
    public static int jobsForNextBonus(int jobs) {
        int next = 0;
        for (int[] step : BONUS) {
            next = jobs < step[0] ? step[0] : next;
        }
        return next;
    }

    /** The balance when the next installment is due, if nothing is earned or spent until then. */
    public long funds(UUID player, long now) {
        long wages = wages(player);
        boolean paidBefore = untilPayday(now) <= untilPayment(player, now);
        return balance(player) + (paidBefore ? wages + wages * bonus(jobsThisWeek(player)) / 100 : 0);
    }

    /**
     * Gives back the entry fee and pays half of the money. The other half comes on payday.
     *
     * @return what the bank kept, as with a sale
     */
    public long finishJob(UUID player, long fee, long pay, int level, String title) {
        Work done = work.computeIfAbsent(player, p -> new Work());
        done.held += pay / 2;
        done.jobs++;
        done.finished++;
        done.levels += level;
        done.remember('+');
        add(player, fee, 0, "Entry fee back: " + title, "writable_book");
        add(player, pay - pay / 2, 0, "Job done, half of the pay: " + title, "writable_book");
        return share(player, pay - pay / 2);
    }

    /** The entry fee is gone already. */
    public void failJob(UUID player) {
        work.computeIfAbsent(player, p -> new Work()).remember('-');
        dirty = true;
    }

    /** Gives up to half of what the player just got to the bank while a loan is overdue. Returns what the bank kept. */
    private long share(UUID player, long cents) {
        long kept = Math.min(cents / 2, overdue(player));
        if (kept > 0) {
            reduceDebt(player, kept);
            add(player, -kept, 0, "Half goes to the bank, the loan is overdue", "paper");
        }
        return kept;
    }

    private void payWages(long now, List<Notice> notices) {
        long current = now / WEEK;
        if (current == week) {
            return;
        }
        boolean first = week < 0;
        week = current;
        dirty = true;
        if (first) {
            return;
        }
        work.forEach((player, done) -> {
            if (done.held > 0) {
                int percent = bonus(done.jobs);
                long pay = done.held + done.held * percent / 100;
                add(player, pay, 0, "Payday for " + done.jobs + (done.jobs == 1 ? " job" : " jobs"), "clock");
                long kept = share(player, pay);
                notices.add(new Notice(player, "Payday! You get " + Money.format(pay) + " for " + done.jobs + (done.jobs == 1 ? " job" : " jobs")
                    + (percent > 0 ? ", with a bonus of " + percent + "%" : "") + (kept > 0 ? ". " + Money.format(kept) + " of it went to the bank" : ""), true));
            }
            done.held = 0;
            done.jobs = 0;
        });
    }

    // --- buying

    /** Takes the money for {@code count} items. Returns false and changes nothing if the player cannot afford them. */
    public boolean buy(UUID player, Price price, int count) {
        return price.buyable && count > 0 && pay(player, price.buyCents * count, count, "Bought # x " + title(price.item), price.item);
    }

    /** Takes a positive amount of money. Returns false and changes nothing if the player does not have it. */
    public boolean pay(UUID player, long cents, String reason, String icon) {
        return pay(player, cents, 0, reason, icon);
    }

    /** @param reason what the money is for, with # in the place of {@code count} if that is not 0 */
    public boolean pay(UUID player, long cents, int count, String reason, String icon) {
        if (cents <= 0 || balance(player) < cents) {
            return false;
        }
        add(player, -cents, count, reason, icon);
        return true;
    }

    // --- selling

    public Quote quote(long now) {
        return new Quote(now);
    }

    /** Adds up a sale. Nothing changes until {@link #accept}. */
    public final class Quote {
        private final long now;
        /** Number and cents by item. */
        private final Map<String, long[]> sold = new LinkedHashMap<>();
        private long total;

        private Quote(long now) {
            this.now = now;
        }

        /**
         * @param condition remaining durability from 0 to 1; 1 for anything that is not damaged
         * @return what this batch pays, in cents
         */
        public long add(Price price, int count, double condition) {
            double each = price.buyCents * condition * SELL_RATIO * (isDemanded(price.market, now) ? DEMAND_BONUS : 1);
            long cents = (long) (each * count + 1e-6);
            total += cents;
            long[] sum = sold.computeIfAbsent(price.item, item -> new long[2]);
            sum[0] += count;
            sum[1] += cents;
            return cents;
        }

        public long total() {
            return total;
        }

        /**
         * Pays the player.
         *
         * @return what the bank kept, which is up to half while the player is behind with a loan
         */
        public long accept(UUID player) {
            sold.forEach((item, sum) -> Economy.this.add(player, sum[1], (int) sum[0], "Sold # x " + title(item), item));
            return settle(player);
        }

        /** The same with one reason for everything together. */
        public long accept(UUID player, String reason, String icon) {
            Economy.this.add(player, total, 0, reason, icon);
            return settle(player);
        }

        private long settle(UUID player) {
            sold.clear();
            long kept = share(player, total);
            total = 0;
            return kept;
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
                } else if (key.startsWith("loan.")) {
                    String[] parts = value.split("@");
                    Loan loan = new Loan();
                    loan.debt = Long.parseLong(parts[0]);
                    loan.planned = Long.parseLong(parts[1]);
                    loan.installment = Long.parseLong(parts[2]);
                    loan.due = Long.parseLong(parts[3]);
                    loan.onTime = Long.parseLong(parts[4]);
                    loan.wasLate = Boolean.parseBoolean(parts[5]);
                    if (parts.length > 6) { // before 1.9.0, loans were daily and free
                        loan.every = Integer.parseInt(parts[6]);
                        loan.interest = Long.parseLong(parts[7]);
                        loan.left = Integer.parseInt(parts[8]);
                        loan.mercy = Mercy.valueOf(parts[9]);
                    }
                    loans.put(UUID.fromString(key.substring("loan.".length())), loan);
                } else if (key.equals("week")) {
                    week = Long.parseLong(value);
                } else if (key.startsWith("work.")) {
                    String[] parts = value.split("@", -1);
                    Work done = new Work();
                    done.held = Long.parseLong(parts[0]);
                    done.jobs = Integer.parseInt(parts[1]);
                    done.levels = Long.parseLong(parts[2]);
                    done.finished = Integer.parseInt(parts[3]);
                    done.record = parts[4];
                    work.put(UUID.fromString(key.substring("work.".length())), done);
                } else if (key.startsWith("history.")) {
                    history.read(UUID.fromString(key.substring("history.".length())), value);
                } else if (key.startsWith("hidden-timer.")) {
                    hiddenTimers.add(UUID.fromString(key.substring("hidden-timer.".length())));
                } else if (key.startsWith("limit.")) {
                    limits.put(UUID.fromString(key.substring("limit.".length())), Long.parseLong(value));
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
        loans.forEach((id, loan) -> p.setProperty("loan." + id, loan.debt + "@" + loan.planned + "@" + loan.installment
            + "@" + loan.due + "@" + loan.onTime + "@" + loan.wasLate + "@" + loan.every + "@" + loan.interest + "@" + loan.left
            + "@" + loan.mercy));
        p.setProperty("week", Long.toString(week));
        work.forEach((id, done) -> p.setProperty("work." + id, done.held + "@" + done.jobs + "@" + done.levels + "@" + done.finished
            + "@" + done.record));
        history.write().forEach((id, text) -> p.setProperty("history." + id, text));
        hiddenTimers.forEach(id -> p.setProperty("hidden-timer." + id, "true"));
        limits.forEach((id, cents) -> p.setProperty("limit." + id, Long.toString(cents)));
        Files.createDirectories(file.getParent());
        Path temp = file.resolveSibling(file.getFileName() + ".tmp");
        try (OutputStream out = Files.newOutputStream(temp)) {
            p.store(out, "Better Minecraft Mod economy. Money is in cents.");
        }
        Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
        dirty = false;
    }
}
