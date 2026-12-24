package betterminecraft.inventory;

/** Measures of the panel with the {@link ExtraSlots}, beside the window. */
public final class ExtraPanel {
    public static final int SLOT = 18;
    /** Around the slots. */
    public static final int EDGE = 7;
    /** Between the window and the panel. */
    public static final int GAP = 2;
    /** What the panel needs besides its columns. */
    public static final int BORDER = GAP + 2 * EDGE;
    public static final int HEIGHT = 2 * EDGE + ExtraSlots.ROWS * SLOT;

    private ExtraPanel() {
    }

    public static int width(int columns) {
        return columns == 0 ? 0 : 2 * EDGE + columns * SLOT;
    }
}
