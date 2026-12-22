package betterminecraft.economy;

import java.util.Locale;

public final class Money {
    private Money() {
    }

    /** Formats cents as "$1,234.50". */
    public static String format(long cents) {
        return String.format(Locale.ROOT, "%s$%,d.%02d", cents < 0 ? "-" : "", Math.abs(cents / 100), Math.abs(cents % 100));
    }
}
