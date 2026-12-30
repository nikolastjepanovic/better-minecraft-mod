package betterminecraft.power;

/** The sizes of batteries that one carries. */
public enum Portable {
    SMALL("portable_battery", "Portable Battery", Machine.PORTABLE_CAPACITY, 1500),
    LARGE("large_portable_battery", "Large Portable Battery", 50_000, 5000),
    HUGE("huge_portable_battery", "Huge Portable Battery", 250_000, 15000);

    public final String id;
    public final String title;
    public final int capacity;
    public final long cents;

    Portable(String id, String title, int capacity, long dollars) {
        this.id = id;
        this.title = title;
        this.capacity = capacity;
        this.cents = dollars * 100;
    }
}
