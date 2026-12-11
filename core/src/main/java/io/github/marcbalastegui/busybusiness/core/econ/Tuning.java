package io.github.marcbalastegui.busybusiness.core.econ;

/**
 * Behaviour knobs for the economy. ALL PLACEHOLDERS, to be balanced with the simulator.
 *
 * @param normalTolerance   a villager accepts up to referencePrice * this when not in a hurry
 * @param urgentTolerance   ...and up to this when they have (almost) none left at home
 * @param overpricedDays    when paying above reference, buy only this many days' worth
 * @param incomeSpread      daily income varies +/- this fraction
 * @param lonjaSmoothing    how fast the reference price moves towards its target each day (0..1)
 * @param lonjaMinFactor    reference price never goes below baseValue * this
 * @param lonjaMaxFactor    ...nor above baseValue * this
 * @param hungerTolerancePerDay  each day without food raises the food tolerance by this fraction
 * @param hungerToleranceCap     ...up to this multiple of the anchor price
 */
public record Tuning(
        double normalTolerance,
        double urgentTolerance,
        int overpricedDays,
        double incomeSpread,
        double lonjaSmoothing,
        double lonjaMinFactor,
        double lonjaMaxFactor,
        double hungerTolerancePerDay,
        double hungerToleranceCap) {

    public static Tuning defaults() {
        return new Tuning(1.25, 1.75, 2, 0.2, 0.15, 0.5, 2.5, 0.5, 4.0);
    }
}
