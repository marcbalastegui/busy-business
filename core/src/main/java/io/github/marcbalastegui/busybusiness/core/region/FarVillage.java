package io.github.marcbalastegui.busybusiness.core.region;

import io.github.marcbalastegui.busybusiness.core.econ.Catalog;
import io.github.marcbalastegui.busybusiness.core.econ.Money;
import io.github.marcbalastegui.busybusiness.core.econ.Tuning;
import io.github.marcbalastegui.busybusiness.core.life.LifeEvent;
import io.github.marcbalastegui.busybusiness.core.life.LifeTuning;
import io.github.marcbalastegui.busybusiness.core.life.VillageLife;
import io.github.marcbalastegui.busybusiness.core.save.LifeState;
import io.github.marcbalastegui.busybusiness.core.save.VillageState;
import io.github.marcbalastegui.busybusiness.core.sim.LifeScenario;
import io.github.marcbalastegui.busybusiness.core.village.Village;
import io.github.marcbalastegui.busybusiness.core.village.Villager;

import java.util.Random;
import java.util.TreeMap;
import java.util.UUID;

/**
 * A village known only by hearsay (DESIGN.md 6, "Entre aldeas"): the player has not been there, but it is in the
 * region, so it lives in summary (the core alone, without the world) and trades, takes people in and sends them.
 * When the player reaches it, the real village takes its name and what was on the way to it.
 */
public final class FarVillage {
    public record State(String id, String name, int x, int z, String culture, long seed, int calendarOffset,
                        VillageState village, LifeState life) {}

    private final String id;
    private final String name;
    private final int x;
    private final int z;
    private final String culture;
    private final long seed;
    private final int calendarOffset;
    private final Village village;
    private final VillageLife life;

    private FarVillage(String id, String name, int x, int z, String culture, long seed, int calendarOffset,
                       Village village, VillageLife life) {
        this.id = id;
        this.name = name;
        this.x = x;
        this.z = z;
        this.culture = culture;
        this.seed = seed;
        this.calendarOffset = calendarOffset;
        this.village = village;
        this.life = life;
        life.setCalendarOffset(calendarOffset);
        life.setMarketSeed(seed);
        life.setBeds(village.villagers().size() + 3);
    }

    /**
     * A village heard of on world day {@code date}: grown-ups with the usual trades, a farmer for every six.
     *
     * @param adults how many grown-ups live there
     */
    public static FarVillage heardOf(String id, String name, int x, int z, String culture, int adults, long seed,
                                     int date, Catalog catalog, Tuning tuning, LifeTuning lifeTuning) {
        Random random = new Random(seed);
        Village v = new Village(name, catalog, tuning);
        new TreeMap<>(LifeScenario.villageOf(adults)).forEach((trade, n) -> {
            for (int i = 0; i < n; i++) {
                v.addVillager(new Villager(new UUID(random.nextLong(), random.nextLong()),
                        catalog.profession(trade).orElseThrow(), Money.emeralds(5), random));
            }
        });
        VillageLife life = new VillageLife(v, catalog, lifeTuning, culture, null, (who, good) -> 0);
        return new FarVillage(id, name, x, z, culture, seed, date - 1, v, life);
    }

    public String id() { return id; }
    public String name() { return name; }
    public int x() { return x; }
    public int z() { return z; }
    public String culture() { return culture; }
    public VillageLife life() { return life; }
    public Village village() { return village; }

    /** The calendar date of the last day it lived. */
    public int date() { return life.calendarDay(village.day()); }

    /** Lives its days up to the calendar date {@code date}, through the region; at most {@code max} at a time. */
    public void liveUntil(Region region, int date, int max) {
        for (int n = 0; n < max && date() < date; n++) {
            int day = village.day() + 1;
            Random random = new Random(seed ^ day * 7919L);
            region.beforeMorning(id, day).forEach(e -> settle(e, random));
            life.morning(day, random);
            var report = village.simulateDay(random);
            for (LifeEvent e : life.evening(day, report, false, random)) settle(e, random);
            region.afterEvening(id, day);
        }
    }

    /** Who grows up or comes to live there takes a trade: farming if there are few farmers. */
    private void settle(LifeEvent e, Random random) {
        if (e.kind() != LifeEvent.Kind.GREW_UP && e.kind() != LifeEvent.Kind.CAME_TO_LIVE) return;
        long farmers = village.villagers().stream().filter(v -> v.profession().id().equals("minecraft:farmer")).count();
        String[] others = {"fisherman", "librarian", "cleric", "mason", "fletcher", "shepherd", "none"};
        village.changeTrade(e.who(), "minecraft:" + (farmers * 6 < village.villagers().size() ? "farmer"
                : others[random.nextInt(others.length)]));
    }

    public State snapshot() {
        return new State(id, name, x, z, culture, seed, calendarOffset, village.snapshot(), life.snapshot());
    }

    public static FarVillage restore(State s, Catalog catalog, Tuning tuning, LifeTuning lifeTuning) {
        Village v = Village.restore(s.village(), catalog, tuning);
        VillageLife life = new VillageLife(v, catalog, lifeTuning, s.culture(), null, (who, good) -> 0);
        life.restore(s.life());
        return new FarVillage(s.id(), s.name(), s.x(), s.z(), s.culture(), s.seed(), s.calendarOffset(), v, life);
    }
}
