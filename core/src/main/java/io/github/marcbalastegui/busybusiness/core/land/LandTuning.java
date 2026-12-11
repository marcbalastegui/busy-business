package io.github.marcbalastegui.busybusiness.core.land;

import io.github.marcbalastegui.busybusiness.core.econ.Money;

/**
 * Land and town hall figures (DESIGN.md 4.6 and 4.7). ALL PROVISIONAL.
 *
 * @param centreRadius          up to this distance from the square (blocks), the centre
 * @param quarterRadius         up to this distance, the quarter; beyond, the outskirts
 * @param centrePrice           price per block of land in the centre, in cents
 * @param quarterPrice          price per block in the quarter
 * @param outskirtsPrice        price per block in the outskirts
 * @param centreReach           share of customers who pass by a shop in the centre
 * @param quarterReach          ... in the quarter
 * @param outskirtsReach        ... in the outskirts
 * @param referenceVillagers    village size at which prices are as above; they scale with villagers / this
 * @param minSizeFactor         lowest price multiplier for a small village
 * @param maxSizeFactor         highest price multiplier for a big village
 * @param minSide               shortest side of a plot, in blocks
 * @param maxSide               longest side of a plot
 * @param villagersPerStall     one stall in the square for every this many villagers
 * @param minStalls             at least this many stalls
 * @param stallSide             a stall is a square of this side
 * @param stallRent             weekly rent of a stall, in cents
 * @param weeklyTaxRate         land tax per week, as a share of the purchase price
 * @param buyBackRate           the town hall buys land back at this share of today's price
 * @param billingDays           rent and tax are billed every this many days
 * @param warnAt                failed tax bills on a plot before a warning
 * @param registerAt            ... before the town hall puts the owner on the defaulters' register
 * @param reclaimAt             ... before the town hall takes the plot back
 * @param registerClearDays     days after settling before coming off the register
 */
public record LandTuning(int centreRadius, int quarterRadius, long centrePrice, long quarterPrice, long outskirtsPrice,
                         double centreReach, double quarterReach, double outskirtsReach, int referenceVillagers,
                         double minSizeFactor, double maxSizeFactor, int minSide, int maxSide, int villagersPerStall,
                         int minStalls, int stallSide, long stallRent, double weeklyTaxRate, double buyBackRate,
                         int billingDays, int warnAt, int registerAt, int reclaimAt, int registerClearDays) {

    public static LandTuning defaults() {
        // Prices tripled on 11 Dec (Marc): at 0.50 a block, buying on day 0 beat renting a stall by far.
        return new LandTuning(24, 64, Money.emeralds(1.5), Money.emeralds(0.9), Money.emeralds(0.45),
                1.0, 0.8, 0.5, 16, 0.5, 3.0, 5, 16, 8, 2, 3, Money.emeralds(5), 0.01, 0.75,
                7, 1, 2, 3, 14);
    }

    public long pricePerBlock(Zone zone) {
        return switch (zone) {
            case CENTRE -> centrePrice;
            case QUARTER -> quarterPrice;
            case OUTSKIRTS -> outskirtsPrice;
        };
    }

    public double reach(Zone zone) {
        return switch (zone) {
            case CENTRE -> centreReach;
            case QUARTER -> quarterReach;
            case OUTSKIRTS -> outskirtsReach;
        };
    }
}
