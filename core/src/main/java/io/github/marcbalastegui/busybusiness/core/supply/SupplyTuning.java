package io.github.marcbalastegui.busybusiness.core.supply;

/**
 * Supplier knobs. ALL PLACEHOLDERS, to be balanced with the simulator (DESIGN.md 4.8).
 *
 * @param wholesaleFactor   suppliers charge max(lonja, base value) * this (the market price for a business)
 * @param minReliability    each producer is born with a reliability between this...
 * @param maxReliability    ...and this (chance of delivering on any given day)
 * @param indemnityRate     a missed delivery is compensated with this share of its value
 * @param noticeDays        days of notice when the buyer ends a contract early
 * @param billingDays       a bill is issued every this many days
 * @param registerClearDays days after paying the debt until the producer takes the buyer off the register
 */
public record SupplyTuning(
        double wholesaleFactor,
        double minReliability,
        double maxReliability,
        double indemnityRate,
        int noticeDays,
        int billingDays,
        int registerClearDays) {

    public static SupplyTuning defaults() {
        return new SupplyTuning(0.60, 0.85, 0.99, 0.50, 7, 7, 14);
    }
}
