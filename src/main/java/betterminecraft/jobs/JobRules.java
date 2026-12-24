package betterminecraft.jobs;

/** How far a rule may be bent before it is broken. */
final class JobRules {
    static final int JUMPS = 30;
    /** Blocks of sprinting that are forgiven. */
    static final int SPRINT = 40;
    /** Blocks of swimming that are forgiven. */
    static final int SWIM = 15;
    /** Half seconds of flying that are forgiven. */
    static final int FLIGHT = 6;

    private JobRules() {
    }
}
