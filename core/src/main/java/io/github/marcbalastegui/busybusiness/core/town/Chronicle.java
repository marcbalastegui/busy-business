package io.github.marcbalastegui.busybusiness.core.town;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

/**
 * The village chronicle (DESIGN.md 6, Marc 17 Dec): a book the mayor gives, written up to date each time it is
 * opened. It keeps the names as they were, since people may be gone when somebody reads it.
 */
public final class Chronicle {
    public enum Kind {
        /** The chronicle starts: the first day the village lived with the mod. */
        FOUNDED,
        /** A season starts; {@code extra} is the season and the year, "SPRING:2". */
        SEASON,
        /** The village's great feast of the season ({@code extra}: "culture.season"), and who won its horse race. */
        FEAST, RACE_WON, PLAYER_RACE_WON,
        BORN, GREW_UP, COUPLE, CAME_TO_LIVE, LEFT, DIED, DIED_OF_OLD_AGE,
        /** Killed by a monster, a raid, a player or an accident. */
        KILLED,
        /** Somebody sleeps rough now, or has a home again; and somebody written off here turns out to be alive. */
        HOMELESS, HOUSED, RETURNED,
        STORE_OPENED, STORE_BROKE, STORE_INHERITED, STORE_FOR_SALE, STORE_SOLD, STORE_GONE,
        HARD_TIMES, HARD_TIMES_OVER,
        /** A neighbour with savings buys an estate ({@code extra}: its name). */
        BOUGHT_LAND,
        /** Somebody moved to another village ({@code other}), or came from one. */
        MOVED_OUT, MOVED_IN,
        /** A pillager raid: repelled ({@code other}: who fought for the village), or lost. */
        RAID_REPELLED, RAID_LOST,
        /** The pillagers keep the village, and it is set free again. */
        OCCUPIED, LIBERATED,
        /** A band of pillagers, with no omen: repelled ({@code other}: who fought), or not. */
        ASSAULT_REPELLED, ASSAULT_LOST,
        /** The village grows into a town or a city, or shrinks back; {@code extra} is the new size. */
        GREW, SHRANK,
        /** A player marries a villager in the temple: {@code who} is the player, {@code name} the villager. */
        PLAYER_WEDDING,
        /** The commander golem is killed, and a new one comes. */
        COMMANDER_FELL, COMMANDER_NEW,
        /** The good pillager comes to live ({@code name}), and is killed in a raid: his house is marked. */
        GOOD_PILLAGER_CAME, TRAITOR_MARKED,
        /** A day of very heavy rain, and one that flooded the streets. */
        STORM, FLOOD,
        /** And in the desert, one of sand. */
        SANDSTORM,
        /** The village empties; {@code extra} is the cause and how many left, "HUNGER:12". */
        EXODUS,
        /** A player: {@code who} is them and {@code name} is empty, for the Minecraft layer to fill in. */
        PLAYER_NEIGHBOUR, PLAYER_HONOURED, PLAYER_OPENED_SHOP,
        /** The player went to the cells, or broke out of them. */
        PLAYER_JAILED, PLAYER_ESCAPED,
        /** A villager was caught stealing; {@code other} is the store or shop. */
        THIEF_CAUGHT,
        /**
         * Elections (DESIGN.md 6): the candidates are posted ({@code other}: their names, "" for a player), early or
         * not; somebody is elected ({@code extra}: "votes/total|LAW,LAW"); a player mayor changes the laws
         * ({@code extra}: "LAW,LAW") or orders public works ({@code extra}: cents).
         */
        CAMPAIGN, SNAP_ELECTION, ELECTED, LAWS_CHANGED, WORKS_ORDERED
    }

    /**
     * @param other  the name of the other person (partner, parent, who they inherit from), or ""
     * @param extra  anything else the line needs, or ""
     */
    public record Entry(int day, Kind kind, UUID who, String name, String other, String extra) {}

    private final List<Entry> entries = new ArrayList<>();
    private final int size;

    public Chronicle(int size) { this.size = Math.max(2, size); }

    public List<Entry> entries() { return Collections.unmodifiableList(entries); }

    /** What was written on this day. */
    public List<Entry> of(int day) { return entries.stream().filter(e -> e.day() == day).toList(); }

    public void write(int day, Kind kind, UUID who, String name, String other, String extra) {
        entries.add(new Entry(day, kind, who, name == null ? "" : name, other == null ? "" : other,
                extra == null ? "" : extra));
        // The first line, how it began, always stays.
        while (entries.size() > size) entries.remove(1);
    }

    /** A player did something worth writing down. */
    public void player(int day, Kind kind, UUID player) { write(day, kind, player, "", "", ""); }

    public void restore(List<Entry> saved) {
        entries.clear();
        if (saved != null) entries.addAll(saved);
    }
}
