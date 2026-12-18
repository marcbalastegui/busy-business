package io.github.marcbalastegui.busybusiness.core.town;

/**
 * The village calendar (DESIGN.md 6, "El ayuntamiento propio", decided by Marc on 17 Dec): weeks of 7 days and a
 * year of 4 seasons of 28 days, 112 days in all. Day 0 is the first day of the first spring; the days of the world
 * are used as they are, so every village of a world is on the same date.
 */
public final class Calendar {
    public static final int WEEK = 7;
    public static final int SEASON = 28;
    public static final int YEAR = 4 * SEASON;

    public enum Season { SPRING, SUMMER, AUTUMN, WINTER }

    private Calendar() {}

    /** 0..6. */
    public static int weekday(int day) { return Math.floorMod(day, WEEK); }

    public static Season season(int day) { return Season.values()[Math.floorMod(day, YEAR) / SEASON]; }

    /** 1..28. */
    public static int dayOfSeason(int day) { return Math.floorMod(day, SEASON) + 1; }

    /** 1 for the first year; 0 or less for days before the world began (somebody born before the player came). */
    public static int year(int day) { return Math.floorDiv(day, YEAR) + 1; }

    /** The first day of a season. */
    public static boolean seasonStarts(int day) { return dayOfSeason(day) == 1; }

    /** The holiday of each season, on this day of it (one a season, the same in every village; Marc, 17 Dec). */
    public static boolean isHoliday(int day, TownTuning tuning) { return dayOfSeason(day) == tuning.holidayDay(); }

    /** The name of a village's great feast that season, as in the translation keys: "desert.summer". */
    public static String feast(String culture, int day) {
        return culture + "." + season(day).name().toLowerCase(java.util.Locale.ROOT);
    }

    /**
     * The weekday of a village's market, from a number of its own (in the game, the world seed and where its bell
     * is): each village has its own (Marc, 17 Dec), and it never changes.
     */
    public static int marketWeekday(long seed) {
        long h = seed * 0x9E3779B97F4A7C15L;
        return (int) Math.floorMod(h ^ (h >>> 29), WEEK);
    }
}
