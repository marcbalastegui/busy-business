package io.github.marcbalastegui.busybusiness.core.caravan;

import io.github.marcbalastegui.busybusiness.core.econ.Money;

import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.Optional;
import java.util.Random;

/**
 * The caravan of the desert (Marc, 30 Dec): by night, some loaded camels follow the player to another village, and they
 * are paid for the bales that get there. Here, the load, the pay and where it goes; the walking is the world's.
 * Money in the minor unit of {@link Money}.
 */
public final class Caravan {
    /**
     * @param camels     how many there are
     * @param each       the bales on each
     * @param perBale    paid for each bale that gets there
     * @param whole      and this besides if none is missing
     * @param late       the share of it that is paid if they are not there by dawn
     * @param nearest    how far the other village has to be at least, in blocks
     * @param furthest   and at most
     * @param everyDays  one in so many days, in each village
     * @param strays     how much further from the place than they have been they get, before the caravaneer complains
     * @param led        the share of it that is paid if it is the caravaneer who leads, and the player rides (Marc, 1 Jan)
     */
    public record Tuning(int camels, int each, long perBale, long whole, double late, int nearest, int furthest, int everyDays, double strays, double led) {
        public static Tuning defaults() { return new Tuning(3, 4, Money.emeralds(1), Money.emeralds(3), 0.5, 300, 1200, 3, 40, 0.5); }
    }

    /** A place it may go to. */
    public record Place(String name, int x, int z) {
        double from(int fx, int fz) { return Math.hypot(x - fx, z - fz); }
    }

    private Caravan() {}

    /** Whether there is one this day, in the village of this seed: not the same day in all of them. */
    public static boolean comesOn(int day, long village, Tuning t) {
        return Math.floorMod(day + new Random(village * 31 + 17).nextInt(t.everyDays()), t.everyDays()) == 0;
    }

    /** The nearest place that is neither too near nor too far. */
    public static Optional<Place> where(int x, int z, Collection<Place> places, Tuning t) {
        return places.stream().filter(p -> p.from(x, z) >= t.nearest() && p.from(x, z) <= t.furthest()).min(Comparator.comparingDouble(p -> p.from(x, z)));
    }

    public static int[] load(Tuning t) {
        int[] out = new int[t.camels()];
        Arrays.fill(out, t.each());
        return out;
    }

    public static int left(int[] load) { return Arrays.stream(load).sum(); }

    /** A bale falls off this camel. False if it carries none. */
    public static boolean drop(int[] load, int camel) {
        if (load[camel] <= 0) return false;
        load[camel]--;
        return true;
    }

    /** And back onto this one, or the first with room. Which one, or -1 if there is no room at all. */
    public static int putBack(int[] load, int camel, Tuning t) {
        if (load[camel] >= t.each()) {
            camel = -1;
            for (int i = 0; i < load.length && camel < 0; i++) if (load[i] < t.each()) camel = i;
        }
        if (camel >= 0) load[camel]++;
        return camel;
    }

    /** What the player gets, there or at dawn on the way; less if they were led. */
    public static long pay(int bales, boolean there, boolean led, Tuning t) { return led ? (long) Math.floor(pay(bales, there, t) * t.led()) : pay(bales, there, t); }

    public static long pay(int bales, boolean there, Tuning t) {
        long all = bales * t.perBale();
        return there ? all + (bales >= t.camels() * t.each() ? t.whole() : 0) : (long) Math.floor(all * t.late());
    }

    /** At what share of the way the bandits are waiting: in the middle, never at the gates of a village. */
    public static double ambush(Random random) { return 0.35 + random.nextDouble() * 0.3; }
}
