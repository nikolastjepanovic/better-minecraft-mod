package betterminecraft.vehicle;

import betterminecraft.power.PowerItems;
import net.minecraft.server.level.ServerPlayer;

/** What the helicopter and the boat have in common: a battery. */
public interface ElectricVehicle {
    enum Kind {
        HELICOPTER("helicopter", 200_000, 60, 350_000_00L),
        BOAT("electric_boat", 40_000, 10, 25_000_00L);

        public final String id;
        public final int capacity;
        /** Energy per second, at work. */
        public final int use;
        public final long cents;

        Kind(String id, int capacity, int use, long cents) {
            this.id = id;
            this.capacity = capacity;
            this.use = use;
            this.cents = cents;
        }

        public int minutes(long energy) {
            return (int) (energy / use / 60);
        }
    }

    Kind kind();

    /** Known on both sides. */
    int energy();

    void setEnergy(int energy);

    /** Empties the portable batteries of a player into the vehicle. */
    default void refill(ServerPlayer player) {
        setEnergy(energy() + (int) PowerItems.takePortable(player, kind().capacity - energy()));
    }

    /** Once a second, while somebody drives. */
    default void consume(ServerPlayer driver, int amount) {
        setEnergy(Math.max(0, energy() - amount));
        if (energy() < kind().use) {
            refill(driver);
        }
    }
}
