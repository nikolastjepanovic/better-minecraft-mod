package betterminecraft.simulation;

/** Somebody who trades and plays in their own way. A new one is made for every world. */
public interface Strategy {
    /** Called again and again until the time is over. Has to let some time pass, or it waits a day. */
    void play(SimWorld world);

    /** Called every 50 seconds, right after the prices of the shares changed, also while the player does something else. */
    default void step(SimWorld world) {
    }
}
