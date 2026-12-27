package io.github.marcbalastegui.busybusiness.core.town;

import java.util.Optional;
import java.util.Set;

/**
 * The storms of the region (Marc, 25 Dec): at most one a season, the same day for every village of a world. Some bring
 * only heavy rain; others flood the low streets for a day. They follow from the world seed and the date, so there is
 * nothing to save, and the day before it can be told. EVERY NUMBER HERE IS A PROPOSAL.
 */
public final class Storms {
    private Storms() {}

    /**
     * @param day   the date it rains (the water stays until the middle of the next)
     * @param level 0 only rain; the floods, from 1 (it covers the feet) and 2 (to the waist) to 3 (Marc, 27 Dec: over
     *              the doorsteps, with waves, lightning and roofs torn off)
     */
    public record Storm(int day, int level) {
        public boolean flood() { return level > 0; }
    }

    /** What a day is like, for those who live it. */
    public enum Weather {
        FAIR,
        /** Tomorrow it comes: they fill the larder and look for an umbrella. */
        WARNED,
        STORM,
        /** The day after: roofs to mend. */
        AFTER
    }

    /** Chance of a storm in each season, out of 100: spring, summer, autumn, winter; and of it being a flood. */
    private static final int[] CHANCE = {70, 30, 80, 50};
    private static final int FLOOD_CHANCE = 40;
    /** Of the floods, those of the first level and of the second, out of 100; the rest are the worst. */
    private static final int FIRST_LEVEL = 40, SECOND_LEVEL = 40;
    /** Days of the season on which it may come: not in the first ones of a new world, nor running into the next season. */
    private static final int FIRST = 9, LAST = 25;

    /** Share of the stock that rots, of what was at the height of the street, with each level; and in the neighbours' stores. */
    private static final double[] SPOILT = {0, 0.2, 0.35, 0.6}, SPOILT_IN_STORES = {0, 0.08, 0.15, 0.3};

    public static double spoilt(int level) { return SPOILT[level]; }

    public static double spoiltInStores(int level) { return SPOILT_IN_STORES[level]; }


    /** Goods the water does nothing to. */
    private static final Set<String> WATERPROOF = Set.of("busybusiness:umbrella", "busybusiness:scarf", "minecraft:cobblestone", "minecraft:coal",
            "minecraft:iron_ingot", "minecraft:iron_hoe", "minecraft:shears", "minecraft:flint", "minecraft:glass_bottle");

    public static boolean spoils(String good) { return !WATERPROOF.contains(good); }

    /** The storm of the season this date is in, if it has one. */
    public static Optional<Storm> ofSeason(long seed, int day) {
        int season = Math.floorDiv(day, Calendar.SEASON);
        java.util.Random random = new java.util.Random(seed * 0x9E3779B97F4A7C15L + season * 0x2545F4914F6CDD1DL);
        random.nextInt(); // the first of neighbouring seeds are alike
        boolean comes = random.nextInt(100) < CHANCE[Calendar.season(day).ordinal()], flood = random.nextInt(100) < FLOOD_CHANCE;
        int on = FIRST + random.nextInt(LAST - FIRST + 1);
        // Not on the holiday, nor on its eve.
        int holiday = TownTuning.defaults().holidayDay();
        if (on == holiday || on == holiday - 1) on = holiday + 1;
        int dice = random.nextInt(100), level = !flood ? 0 : dice < FIRST_LEVEL ? 1 : dice < FIRST_LEVEL + SECOND_LEVEL ? 2 : 3;
        return comes ? Optional.of(new Storm(season * Calendar.SEASON + on - 1, level)) : Optional.empty();
    }

    /** What this date is like with that storm about. */
    public static Weather weather(Storm storm, int day) {
        return day == storm.day() - 1 ? Weather.WARNED : day == storm.day() ? Weather.STORM
                : day == storm.day() + 1 ? Weather.AFTER : Weather.FAIR;
    }
}
