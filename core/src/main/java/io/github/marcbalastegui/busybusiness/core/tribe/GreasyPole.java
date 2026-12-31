package io.github.marcbalastegui.busybusiness.core.tribe;

import io.github.marcbalastegui.busybusiness.core.econ.DefaultCatalog;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.random.RandomGenerator;

/**
 * The greasy pole of the tribe (Marc, 28 Dec): a very tall trunk, and something on top. Whoever has the trust of the
 * chief climbs it to become one of the village ({@link Companions#reachedTheTop}); and every so often there is a feast,
 * with a prize, against the neighbours. Each one who climbs takes some of the grease away: the last ones have it easier.
 */
public final class GreasyPole {
    /**
     * How a climb ended.
     *
     * @param top    they got there, and it counts
     * @param best   the highest they were, in blocks
     * @param caught they were seen cheating: it does not count
     * @param trust  what it does to their trust, for {@link TribeTrade#befriend}
     */
    public record Outcome(UUID who, boolean top, double best, boolean caught, double trust) {}

    /** What is saved: a climb, or a feast, that is not over is not. */
    public record State(int day, double grease, Map<UUID, Integer> tries, Map<UUID, Integer> bannedUntil, Set<UUID> signed, int held) {}

    private final PoleTuning tuning;
    private final Map<UUID, Integer> tries = new HashMap<>();
    private final Map<UUID, Integer> bannedUntil = new HashMap<>();
    private final Set<UUID> signed = new LinkedHashSet<>();
    private int day;
    /** The day of the last feast there has been. */
    private int held;
    private double grease = 1;

    public GreasyPole(PoleTuning tuning) { this.tuning = tuning; }

    public int day() { return day; }
    /** From 1, that of the morning, down. */
    public double grease() { return grease; }
    public int triesLeft(UUID who) { return isBanned(who) ? 0 : Math.max(0, tuning.tries() - tries.getOrDefault(who, 0)); }
    public boolean isBanned(UUID who) { return bannedUntil.getOrDefault(who, -1) >= day; }
    public boolean isFeast() { return day > 0 && day % tuning.every() == 0; }
    /** Whether that of today has been already. */
    public boolean isFeastHeld() { return day > 0 && held == day; }
    public int daysToFeast() { return Math.floorMod(-day, tuning.every()); }

    /** They go up, on any day but that of the feast. Empty if they have had their tries for today. */
    public Optional<Climb> climb(UUID who, boolean banana, RandomGenerator random) {
        if (isFeast() || triesLeft(who) == 0) return Optional.empty();
        tries.merge(who, 1, Integer::sum);
        return Optional.of(new Climb(tuning, who, grease, banana, random));
    }

    /**
     * They are on the ground again, or on top.
     *
     * @param seen whether somebody of the village was looking
     */
    public Outcome finish(Climb c, boolean seen) {
        if (!c.isOver()) throw new IllegalArgumentException("still up there");
        // The banana leaves the grease where it was: nobody has touched the pole.
        if (!c.isCheating()) grease = Math.max(tuning.driest(), grease - tuning.wipes() * c.best() / tuning.height());
        boolean caught = c.isCheating() && seen;
        if (caught) {
            bannedUntil.put(c.who(), day + tuning.banned());
            signed.remove(c.who());
        }
        return new Outcome(c.who(), c.now() == Climb.Now.TOP && !caught, c.best(), caught, caught ? tuning.caught() : 0);
    }

    // ---------------------------------------------------------------- the feast

    /** A player puts their name down for the next feast, or for that of today. */
    public boolean signUp(UUID player) { return !isBanned(player) && signed.add(player); }
    public boolean withdraw(UUID player) { return signed.remove(player); }
    public Set<UUID> signed() { return Set.copyOf(signed); }

    /** The feast begins: the turns are drawn between the neighbours who climb and the players who have put their names down. */
    public Feast feast(List<UUID> neighbours, RandomGenerator random) {
        if (!isFeast()) throw new IllegalStateException("in " + daysToFeast() + " days");
        if (isFeastHeld()) throw new IllegalStateException("there has been one today");
        held = day;
        List<UUID> turns = new ArrayList<>(neighbours);
        turns.addAll(signed);
        signed.clear();
        Collections.shuffle(turns, new Random(random.nextLong()));
        return new Feast(turns);
    }

    /** One after the other, until somebody gets there. */
    public final class Feast {
        private final List<UUID> turns;
        private final Set<UUID> out = new LinkedHashSet<>();
        private int turn;
        private UUID winner;

        private Feast(List<UUID> turns) { this.turns = List.copyOf(turns); }

        /** The order that has been drawn. */
        public List<UUID> turns() { return turns; }
        public Optional<UUID> winner() { return Optional.ofNullable(winner); }

        /** Whose turn it is; empty when it is over. */
        public Optional<UUID> next() {
            while (winner == null && turn < turns.size() * tuning.rounds()) {
                UUID who = turns.get(turn % turns.size());
                if (!out.contains(who)) return Optional.of(who);
                turn++;
            }
            return Optional.empty();
        }

        public Climb climb(boolean banana, RandomGenerator random) {
            return new Climb(tuning, next().orElseThrow(), grease, banana, random);
        }

        /** As {@link GreasyPole#finish}: whoever gets there wins, and whoever is seen cheating is out. */
        public Outcome finish(Climb c, boolean seen) {
            if (!next().filter(c.who()::equals).isPresent()) throw new IllegalArgumentException("it is not their turn");
            Outcome o = GreasyPole.this.finish(c, seen);
            turn++;
            if (o.caught()) out.add(c.who());
            if (!o.top()) return o;
            winner = c.who();
            return new Outcome(o.who(), true, o.best(), false, tuning.won());
        }

        /** Whoever has gone: their turns are skipped. */
        public void leave(UUID who) { out.add(who); }
    }

    /** What there is on top on the day of the feast, of what the tribe has: no emeralds here either. A PROPOSAL. */
    public static Map<String, Integer> prize() {
        return Map.of(DefaultCatalog.COCOA, 8,
                DefaultCatalog.OINTMENT, 2);
    }

    // ---------------------------------------------------------------- each day

    /** A new day: grease again, and tries for everybody. */
    public void nextDay() {
        day++;
        grease = 1;
        tries.clear();
        bannedUntil.values().removeIf(until -> until < day);
    }

    // ---------------------------------------------------------------- saving

    public State snapshot() { return new State(day, grease, Map.copyOf(tries), Map.copyOf(bannedUntil), Set.copyOf(signed), held); }

    public static GreasyPole restore(PoleTuning tuning, State s) {
        GreasyPole p = new GreasyPole(tuning);
        p.day = s.day();
        p.grease = s.grease();
        p.held = s.held();
        p.tries.putAll(s.tries());
        p.bannedUntil.putAll(s.bannedUntil());
        p.signed.addAll(s.signed());
        return p;
    }
}
