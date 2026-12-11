package io.github.marcbalastegui.busybusiness.core.econ;

/**
 * Behaviour knobs for the economy. ALL PLACEHOLDERS, to be balanced with the simulator.
 *
 * <p>Prices and tolerance:
 * @param normalTolerance   a villager accepts up to referencePrice * this when not in a hurry
 * @param urgentTolerance   ...and up to this when they have (almost) none left at home
 * @param overpricedDays    when paying above reference, buy only this many days' worth
 * @param incomeSpread      daily income varies +/- this fraction
 * @param lonjaSmoothing    how fast the reference price moves towards its target each day (0..1)
 * @param lonjaMinFactor    reference price never goes below baseValue * this
 * @param lonjaMaxFactor    ...nor above baseValue * this
 * @param hungerTolerancePerDay  each day without food raises the food tolerance by this fraction
 * @param hungerToleranceCap     ...up to this multiple of the anchor price
 *
 * <p>Villager spending (DESIGN.md 4.2b):
 * @param taxRate           share of each day's income paid to the village treasury
 * @param treasuryReserve   the treasury keeps up to this (cents); the rest goes on public works
 * @param cushionDays       villagers like to keep this many days of their income as savings
 * @param luxuryRate        each day they spend this share of whatever is above the cushion
 *
 * <p>Reputation: each villager's opinion of each shop, from -100 to +100 (DESIGN.md 4.2b):
 * @param fairPriceRatio    paying up to fairPrice * this counts as a fair deal (same as normalTolerance:
 *                          what a villager accepts without being in a hurry)
 * @param dearPriceRatio    above fair and up to this is "dear"; above it is abuse
 * @param fairDealOpinion   opinion change for a fair purchase
 * @param dearDealOpinion   ...for a dear purchase
 * @param abusiveDealOpinion ...for an abusive purchase
 * @param hungryDealOpinion extra change when a hungry villager had to pay above fair
 * @param tooExpensiveOpinion change when the villager walks out because of the price
 * @param outOfStockOpinion change when the shop lists the good but has none
 * @param opinionForgetting each day opinions move this share back towards 0
 * @param wordOfMouth       each day opinions move this share towards the village average
 * @param regularOpinion    at or above this, the villager is a regular customer
 * @param regularTolerance  regulars accept prices this much higher (1.10 = +10%)
 * @param distrustOpinion   at or below this, they go to another shop if there is one
 * @param boycottOpinion    at or below this, they do not buy there at all, even hungry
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
        double hungerToleranceCap,
        double taxRate,
        long treasuryReserve,
        double cushionDays,
        double luxuryRate,
        double fairPriceRatio,
        double dearPriceRatio,
        double fairDealOpinion,
        double dearDealOpinion,
        double abusiveDealOpinion,
        double hungryDealOpinion,
        double tooExpensiveOpinion,
        double outOfStockOpinion,
        double opinionForgetting,
        double wordOfMouth,
        double regularOpinion,
        double regularTolerance,
        double distrustOpinion,
        double boycottOpinion) {

    public static Tuning defaults() {
        return new Tuning(1.25, 1.75, 2, 0.2, 0.15, 0.5, 2.5, 0.5, 4.0,
                0.10, Money.emeralds(50), 7, 0.15,
                1.25, 1.50, 2, -3, -10, -5, -3, -1, 0.03, 0.05, 30, 1.10, -30, -60);
    }
}
