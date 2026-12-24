package betterminecraft.jobs;

import betterminecraft.economy.Price;
import betterminecraft.economy.PriceTable;
import java.util.Random;

/** A job with its size, pay and entry fee for one player on one day. */
public final class Offer {
    private static final long MINUTE = 1200;

    /** Cents a minute for each level. A good trader earns about $150 a minute. */
    static final long[] PAY = {150_00, 190_00, 240_00, 320_00};
    /** Percent of the pay that is asked for as an entry fee. */
    static final int[] FEE = {8, 12, 15, 20};
    /** New players have $100, and must be able to start. */
    static final long HIGHEST_EASY_FEE = 100_00;

    /**
     * Share of the shop price that is paid for goods. It is far more than a sale pays, but even with the highest bonus
     * less than the goods cost in the shop, or what they can be made of. Buying them for a job is always a loss.
     */
    static final double SUPPLY_SHARE = 0.6;
    /** What a supply job of each level should pay, in cents. */
    private static final long[] SUPPLY_PAY = {900_00, 1800_00, 3500_00, 7000_00};
    private static final int[] SUPPLY_MINUTES = {40, 50, 70, 100};

    private static final double[] SIZES = {0.75, 1, 1, 1.25, 1.5};
    private static final int[] ROUND = {1, 2, 3, 4, 5, 6, 8, 10, 12, 15, 16, 18, 20, 24, 28, 32, 36, 40, 48, 56, 64, 80, 96, 112, 128, 160, 192, 224,
        256, 320, 384, 448, 512, 576};

    public final Job job;
    public final int amount;
    public final long fee;
    /** On top of the fee, which is given back. */
    public final long pay;
    /** What the player's statistics said when the offer was made. */
    final long base;
    /** Cents spent in the shop on the market of the goods since the offer was made. */
    long bought;
    boolean taken;

    Offer(Job job, int amount, long fee, long pay, long base) {
        this.job = job;
        this.amount = amount;
        this.fee = fee;
        this.pay = pay;
        this.base = base;
    }

    static Offer make(Job job, Random random, long base) {
        return make(job, SIZES[random.nextInt(SIZES.length)], base);
    }

    static Offer make(Job job, double size, long base) {
        int amount = job.amount;
        long pay;
        if (job.goal == Job.Goal.SUPPLY) {
            long price = price(job).buyCents;
            amount = Math.min(amount, round(SUPPLY_PAY[job.level - 1] * size / (SUPPLY_SHARE * price)));
            pay = (long) (amount * price * SUPPLY_SHARE);
            pay -= pay >= 100_00 ? pay % 1_00 : 0;
        } else {
            if (job.goal == Job.Goal.DISTANCE || job.goal == Job.Goal.DELIVER) {
                amount = (int) (Math.round(amount * size / 50) * 50);
            } else if (amount >= 4 && job.goal != Job.Goal.STAT) {
                amount = round(amount * size);
            }
            pay = Math.round(job.minutes * PAY[job.level - 1] * (amount / (double) job.amount) / 10_00) * 10_00;
        }
        long fee = Math.max(1_00, Math.round(pay * FEE[job.level - 1] / 100.0 / 5_00) * 5_00);
        return new Offer(job, amount, job.level == 1 ? Math.min(fee, HIGHEST_EASY_FEE) : fee, pay, base);
    }

    private static int round(double amount) {
        int best = 1;
        for (int number : ROUND) {
            if (Math.abs(number - amount) < Math.abs(best - amount)) {
                best = number;
            }
        }
        return best;
    }

    static Price price(Job job) {
        return PriceTable.get("minecraft:" + job.target);
    }

    /** Ticks to finish the job. Time only passes while the world is open. */
    public long time() {
        if (job.goal == Job.Goal.SUPPLY) {
            return SUPPLY_MINUTES[job.level - 1] * MINUTE;
        }
        double minutes = job.minutes * Math.max(1, amount / (double) job.amount);
        if (job.rule == Job.Rule.SWIFT) {
            return (long) (Math.max(5, minutes * 1.5) * MINUTE);
        }
        return (long) (Math.max(20, minutes * (job.type == Job.Type.EXPLORING ? 4 : 3)) * MINUTE);
    }

    public boolean isTaken() {
        return taken;
    }

    /** Goods from the shop that do not count, because they were bought after the offer was made. */
    public int boughtGoods() {
        return boughtGoods(job, bought);
    }

    static int boughtGoods(Job job, long bought) {
        long price = job.goal == Job.Goal.SUPPLY ? price(job).buyCents : 1;
        return job.goal == Job.Goal.SUPPLY ? (int) Math.min(1000, (bought + price - 1) / price) : 0;
    }
}
