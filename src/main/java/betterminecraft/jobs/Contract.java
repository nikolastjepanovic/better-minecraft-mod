package betterminecraft.jobs;

/** A job somebody has taken. */
public final class Contract {
    public final Job job;
    public final int amount;
    public final long fee;
    public final long pay;
    /** When the time is up. */
    public final long deadline;
    /** Where it was taken. */
    final String dimension;
    final int x;
    final int z;

    /** The player's statistics when the job was taken. */
    long base;
    long ruleBase;
    long deathBase;
    /** What no statistic counts. */
    long count;
    /** Where a parcel goes. */
    int toX;
    int toZ;
    long bought;
    /** As of the last look, for the windows. */
    long progress;

    Contract(Offer offer, long deadline, String dimension, int x, int z) {
        this(offer.job, offer.amount, offer.fee, offer.pay, deadline, dimension, x, z);
        bought = offer.bought;
    }

    Contract(Job job, int amount, long fee, long pay, long deadline, String dimension, int x, int z) {
        this.job = job;
        this.amount = amount;
        this.fee = fee;
        this.pay = pay;
        this.deadline = deadline;
        this.dimension = dimension;
        this.x = x;
        this.z = z;
    }

    public long progress() {
        return Math.max(0, Math.min(amount, progress));
    }

    public int destinationX() {
        return toX;
    }

    public int destinationZ() {
        return toZ;
    }

    /** Goods the player must have to hand them in: more than asked for, if some were bought in the shop. */
    public int needed() {
        return amount + Offer.boughtGoods(job, bought);
    }

    boolean isFar(String where, double atX, double atZ, int blocks) {
        return !where.equals(dimension) || Math.hypot(atX - x, atZ - z) >= blocks;
    }
}
