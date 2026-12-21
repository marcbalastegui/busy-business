package io.github.marcbalastegui.busybusiness.core.village;

import io.github.marcbalastegui.busybusiness.core.save.DiaryState;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

/**
 * What a villager does with their money while a player follows them with the magnifier (DESIGN.md 5): from the moment
 * they are marked until that day is closed. Every cent that enters or leaves the purse is written down, so the purse
 * at the end is the one at the start plus the entries.
 */
public final class Diary {
    /** The time of what is settled when the day closes, not at any hour. */
    public static final int NIGHT = -1;

    /** What happened. The first ones move money; the last ones are visits to a shop that came to nothing. */
    public enum Kind {
        /** What their trade earns them a day. */
        TRADE,
        /** Their wage, from a company they work for. */
        WAGE,
        /** Paid for what they supply under a contract. */
        DELIVERY,
        /** Paid for paperwork (the clerk's commission). */
        FEE,
        BOUGHT,
        /** Spent on things that are not a need. */
        EXTRAS,
        TOO_DEAR, SOLD_OUT, CLOSED, DISTRUST, NO_MONEY;

        /** Whether they went to a shop and left without buying. */
        public boolean leftEmpty() { return ordinal() >= TOO_DEAR.ordinal(); }
    }

    /**
     * @param time  minutes since midnight, or {@link #NIGHT}
     * @param good  the good bought or wanted, or null
     * @param units units bought
     * @param shop  the shop, or null
     * @param cents what entered (after tax) or left (negative) the purse
     */
    public record Entry(int time, Kind kind, String good, int units, UUID shop, long cents) {}

    private final UUID follower;
    private final UUID villager;
    private final int day;
    private final int start;
    private final long purse;
    private boolean closed;
    private final List<Entry> entries = new ArrayList<>();

    Diary(UUID follower, UUID villager, int day, int start, long purse) {
        this.follower = follower;
        this.villager = villager;
        this.day = day;
        this.start = start;
        this.purse = purse;
    }

    /** The player who reads it. */
    public UUID follower() { return follower; }
    public UUID villager() { return villager; }
    /** The village's day it tells. */
    public int day() { return day; }
    /** When the player marked them, in minutes since midnight. */
    public int start() { return start; }
    /** Their purse then. */
    public long purse() { return purse; }
    /** Their purse after the last entry. */
    public long purseNow() { return purse + entries.stream().mapToLong(Entry::cents).sum(); }
    /** Whether the day is over: nothing more will be written. */
    public boolean closed() { return closed; }
    public List<Entry> entries() { return Collections.unmodifiableList(entries); }

    void add(Entry e) { if (!closed) entries.add(e); }
    void close() { closed = true; }

    public DiaryState snapshot() {
        return new DiaryState(follower, villager, day, start, purse, closed, List.copyOf(entries));
    }

    static Diary restore(DiaryState s) {
        Diary d = new Diary(s.follower(), s.villager(), s.day(), s.start(), s.purse());
        d.entries.addAll(s.entries());
        d.closed = s.closed();
        return d;
    }
}
