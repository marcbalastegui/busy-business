package io.github.marcbalastegui.busybusiness.core.land;

/** How far from the village square a piece of land stands (DESIGN.md 4.7). */
public enum Zone {
    CENTRE, QUARTER, OUTSKIRTS;

    /** Translation key fragment ("land.zone." + key). */
    public String key() { return name().toLowerCase(java.util.Locale.ROOT); }
}
