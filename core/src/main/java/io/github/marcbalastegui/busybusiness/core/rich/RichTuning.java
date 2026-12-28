package io.github.marcbalastegui.busybusiness.core.rich;

import io.github.marcbalastegui.busybusiness.core.econ.Money;

/**
 * Knobs of the rich village (DESIGN.md 6, "La aldea rica"). That the premium comes from the simulator and never goes
 * over a half is Marc's (28 Dec); THE REST ARE PLACEHOLDERS, balanced with {@code Simulator rich}.
 *
 * @param premium      what they pay for something fine, over its value
 * @param spendsADay   what the whole village has for fine things each day...
 * @param purseDays    ...and it saves up to so many days of it: past that, nobody buys
 * @param boredFloor   what they pay for a thing they are sick of, over its value
 * @param gateFame    below this fame the butler deals with the player at the gate: no premium and no commissions
 * @param commissionEvery days from one commission to the next, about
 * @param commissionBonus what a commission pays over its value, instead of the premium
 * @param leastDays    days to do it, at least; {@code mostDays} at most
 * @param worthLeast   what a commission is worth, before the bonus, at least; {@code worthMost} at most
 * @param open         days a commission is on offer before it goes to somebody else
 * @param done         fame when it is delivered in time; {@code failed} when it is not
 */
public record RichTuning(double premium, long spendsADay, int purseDays, double boredFloor, double gateFame,
                         double commissionEvery, double commissionBonus, int leastDays, int mostDays,
                         long worthLeast, long worthMost, int open, double done, double failed) {
    /** Marc, 28 Dec: whatever the simulator says, no more than this. */
    public static final double MOST_PREMIUM = 0.5;

    public RichTuning {
        if (premium < 0 || premium > MOST_PREMIUM) throw new IllegalArgumentException("premium: " + premium);
        if (leastDays < 1 || mostDays < leastDays) throw new IllegalArgumentException("days: " + leastDays + " to " + mostDays);
    }

    public static RichTuning defaults() {
        return new RichTuning(0.4, Money.emeralds(12), 7, 0.6, 10,
                5, 0.6, 3, 6, Money.emeralds(12), Money.emeralds(30), 3, 8, -12);
    }

    public RichTuning withPremium(double p) {
        return new RichTuning(p, spendsADay, purseDays, boredFloor, gateFame, commissionEvery, commissionBonus, leastDays, mostDays,
                worthLeast, worthMost, open, done, failed);
    }

    public RichTuning withSpendsADay(long cents) {
        return new RichTuning(premium, cents, purseDays, boredFloor, gateFame, commissionEvery, commissionBonus, leastDays, mostDays,
                worthLeast, worthMost, open, done, failed);
    }
}
