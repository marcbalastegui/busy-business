package io.github.marcbalastegui.busybusiness.core.tribe;

import java.util.UUID;

/**
 * One of the tribe who may go with a friend of theirs. Spears, and small ones on top of others who throw stones, are
 * Marc's (28 Dec).
 *
 * @param mate     of a pair, the other one; null for a lancer, and for who has lost theirs
 * @param restedOn the first day they can go out again
 */
public record Warrior(UUID id, Kind kind, UUID mate, int restedOn) {
    /** With a spear; who carries a small one; and the small one, who throws stones from up there, or on foot when alone. */
    public enum Kind { LANCER, BEARER, THROWER }

    Warrior alone() { return new Warrior(id, kind, null, restedOn); }

    Warrior with(UUID other) { return new Warrior(id, kind, other, restedOn); }

    Warrior restingUntil(int day) { return new Warrior(id, kind, mate, day); }
}
