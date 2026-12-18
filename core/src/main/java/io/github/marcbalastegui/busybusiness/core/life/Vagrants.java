package io.github.marcbalastegui.busybusiness.core.life;

import io.github.marcbalastegui.busybusiness.core.save.LifeState;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.random.RandomGenerator;

/**
 * The vagrants of a village (DESIGN.md 6, paso 8): neighbours who lived alone and went broke or lost their bed. Fed
 * on a few different days they trust the player, and with a bed for them they are neighbours again. A surly one
 * takes no help and steals food at night. The numbers are proposals of Claude.
 */
public final class Vagrants {
    public enum Cause { BROKE, NO_BED }

    /** Vagrants at once in a village; one more in a town, two in a city. */
    static final int MOST = 1;
    static final double BROKE_CHANCE = 0.5, BEDLESS_CHANCE = 0.1;
    static final int BEDLESS_NIGHTS = 5;
    /** Meals, each on its own day, until they trust the player. */
    public static final int MEALS = 3;
    /** Days without a meal from anybody after which they move on. */
    static final int PATIENCE = 20;
    static final double SURLY_SHARE = 0.25, STEALS = 0.3;

    /** @param lastFed the day of their last meal from a player, or the day they fell if none */
    public record Vagrant(LifeState.PersonState person, long purse, Cause cause, int since, int meals, int lastFed) {
        public UUID id() { return person.id(); }
        public String name() { return person.given() + " " + person.surname(); }
        /** One in four takes no help (fixed for each). */
        public boolean surly() { return Vagrants.surly(person.id()); }
        public boolean trusts() { return !surly() && meals >= MEALS; }
    }

    /** Whether this one would take no help. */
    public static boolean surly(UUID id) {
        long h = id.getMostSignificantBits() * 31 ^ id.getLeastSignificantBits() * 0x9E3779B97F4A7C15L;
        return Math.floorMod(h >>> 7, 1000) < SURLY_SHARE * 1000;
    }

    private final List<Vagrant> all = new ArrayList<>();
    private final Map<UUID, Integer> bedless = new HashMap<>();

    public List<Vagrant> all() { return List.copyOf(all); }

    public Optional<Vagrant> get(UUID id) { return all.stream().filter(v -> v.id().equals(id)).findFirst(); }

    Vagrant add(LifeState.PersonState person, long purse, Cause cause, int day) {
        Vagrant v = new Vagrant(person, purse, cause, day, 0, day);
        bedless.remove(person.id());
        all.add(v);
        return v;
    }

    Vagrant takeIn(LifeState.PersonState person, int meals, int day, boolean fedToday) {
        Vagrant v = new Vagrant(person, 0, Cause.NO_BED, day, Math.min(MEALS, meals), fedToday ? day : day - 1);
        all.add(v);
        return v;
    }

    /** They are no longer here (housed, or they left). */
    public void remove(UUID id) { all.removeIf(v -> v.id().equals(id)); }

    /** A meal from a player; false if surly or already fed that day. */
    public boolean feed(int day, UUID id) {
        Vagrant v = get(id).orElse(null);
        if (v == null || v.surly() || v.meals() > 0 && v.lastFed() >= day) return false;
        all.set(all.indexOf(v), new Vagrant(v.person(), v.purse(), v.cause(), v.since(), v.meals() + 1, day));
        return true;
    }

    void bed(UUID id, boolean has) {
        if (has) bedless.remove(id);
        else bedless.merge(id, 1, Integer::sum);
    }

    int nightsWithoutBed(UUID id) { return bedless.getOrDefault(id, 0); }

    /** The surly ones go for food; those nobody feeds move on. */
    void night(int day, Consumer<UUID> steal, RandomGenerator random) {
        for (Vagrant v : List.copyOf(all)) {
            if (v.surly() && random.nextDouble() < STEALS) steal.accept(v.id());
            if (day - v.lastFed() > PATIENCE) all.remove(v);
        }
    }

    void restore(List<Vagrant> saved) {
        all.clear();
        all.addAll(saved);
    }
}
