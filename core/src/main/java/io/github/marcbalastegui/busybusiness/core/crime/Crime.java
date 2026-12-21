package io.github.marcbalastegui.busybusiness.core.crime;

/**
 * What a player (or a villager) can be caught doing (DESIGN.md 6, "Delitos", decided by Marc on 17 Dec).
 * The Minecraft layer decides what counts as each one; the core decides what follows.
 */
public enum Crime {
    /** Taking something out of a chest or barrel of a house of the village, or of another shop's storeroom. */
    THEFT(false),
    /** Breaking blocks of a building made with the village. */
    BREAK_IN(false),
    /** Going through the door of somebody else's house at night. */
    TRESPASS(false),
    /** Hurting a villager. */
    ASSAULT(false),
    /** Hurting a child or killing somebody: straight to the cells, and the pockets are emptied. */
    GRAVE(true),
    /** Out in the street at night under the curfew (DESIGN.md 6, "Elecciones y leyes"): a small fine, never the cells. */
    CURFEW(false),
    /** Paying a villager for their vote. */
    BRIBERY(false),
    /** Buying, using or being caught with something illegal (DESIGN.md 6, paso 8): it is taken away too. */
    CONTRABAND(false);

    private final boolean grave;

    Crime(boolean grave) { this.grave = grave; }

    public boolean isGrave() { return grave; }

    /** A small fine, a little less liked, and it does not count towards the cells. */
    public boolean isMinor() { return this == CURFEW; }
}
