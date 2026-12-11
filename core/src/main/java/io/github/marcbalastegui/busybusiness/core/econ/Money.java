package io.github.marcbalastegui.busybusiness.core.econ;

/**
 * Money is stored as a whole number of hundredths of an emerald ("cents").
 * Using long integers avoids rounding drift in long simulations.
 * PROVISIONAL: how fractions of an emerald are shown in game is not decided yet.
 */
public final class Money {
    public static final long SCALE = 100;

    private Money() {}

    public static long emeralds(double emeralds) {
        return Math.round(emeralds * SCALE);
    }

    public static String format(long cents) {
        return String.format(java.util.Locale.ROOT, "%.2f", cents / (double) SCALE);
    }
}
