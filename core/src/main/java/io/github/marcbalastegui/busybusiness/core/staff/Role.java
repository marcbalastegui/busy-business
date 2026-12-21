package io.github.marcbalastegui.busybusiness.core.staff;

/** The simple employees of phase 1 (DESIGN.md 4.10). */
public enum Role {
    /** Minds the counter when the player is away. Full time: one per shop. */
    SHOP_ASSISTANT(true, false),
    /** Carries the tills to the bank every few days. Part time, paid per trip: one per company. */
    COLLECTOR(false, true),
    /** Keeps the cash book in full. Part time (comes at dusk): one per company. */
    ACCOUNTANT(false, false);

    private final boolean fullTime;
    private final boolean paidPerTrip;

    Role(boolean fullTime, boolean paidPerTrip) {
        this.fullTime = fullTime;
        this.paidPerTrip = paidPerTrip;
    }

    /** Full time: the wage replaces what the villager earned from their trade. */
    public boolean fullTime() { return fullTime; }
    public boolean paidPerTrip() { return paidPerTrip; }
    /** Translation key fragment ("staff.role." + key). */
    public String key() { return name().toLowerCase(java.util.Locale.ROOT); }
}
