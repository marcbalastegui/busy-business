package io.github.marcbalastegui.busybusiness.core.town;

import io.github.marcbalastegui.busybusiness.core.econ.Money;

/**
 * Knobs of the village's own town hall (DESIGN.md 6, "El ayuntamiento propio"). The 15 % discount is Marc's
 * (provisional); THE REST ARE CLAUDE'S PLACEHOLDERS, to be balanced with the simulator.
 *
 * <p>Market day:
 * @param marketDiscount  keepers lower their prices this much (never below their least margin)...
 * @param marketStock     ...and stock this many times what they usually do
 * @param stockUp         neighbours fill their larders this many times as much as on other days
 * @param visitorsPerAdult people who come from nearby villages, per adult of this one (at least one)
 * @param visitorPurse    what each of them brings to spend
 * @param vendors         sellers from outside, at most (the Minecraft layer lowers it to the free stalls)
 *
 * <p>The campfire:
 * @param campfire        what each grown-up by the fire thinks better of a player who comes, once a night...
 * @param campfireCap     ...up to this: beyond, only what the player does counts
 *
 * <p>The holidays, the chronicle and the hard times:
 * @param holidayDay      the day of each season that is a holiday
 * @param feastTreats     on it, the great feast, they spend this many times as much on extras...
 * @param feastFire       ...and a player by the fire counts this many times as much
 * @param hardTimes       share of the villagers without food from which the chronicle notes hard times...
 * @param hardTimesOver   ...and below which it notes they are over
 * @param chronicleSize   entries the chronicle keeps; the oldest go, except the first
 */
public record TownTuning(double marketDiscount, double marketStock, double stockUp, double visitorsPerAdult,
                         long visitorPurse, int vendors,
                         double campfire, double campfireCap,
                         int holidayDay, double feastTreats, double feastFire, double hardTimes, double hardTimesOver, int chronicleSize) {

    public static TownTuning defaults() {
        return new TownTuning(0.15, 1.5, 1.5, 0.25, Money.emeralds(3), 2,
                1, 30,
                14, 2, 3, 0.34, 0.1, 400);
    }
}
