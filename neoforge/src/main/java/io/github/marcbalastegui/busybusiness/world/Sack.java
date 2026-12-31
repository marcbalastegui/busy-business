package io.github.marcbalastegui.busybusiness.world;

/**
 * How big a sack somebody carries, by how much is in it (Marc, 31 Dec). Each is drawn
 * with a model and a drawing of its own, never one of them made bigger. Only for the eyes.
 */
public enum Sack {
    SMALL, USUAL, LARGE;

    /** Units up to which a sack is small, and from which it is large (a proposal). */
    private static final int FEW = 4, MANY = 10;

    static Sack of(int units) { return units <= FEW ? SMALL : units < MANY ? USUAL : LARGE; }
}
