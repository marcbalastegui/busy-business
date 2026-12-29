package io.github.marcbalastegui.busybusiness.core.tribe;

/**
 * Knobs of the greasy pole. The pole with a prize on top, and that the magic banana climbs it but is cheating, are in
 * the design, approved by Marc. HOW IT IS CLIMBED, AND THE FIGURES, ARE PROPOSALS, balanced with {@code Simulator pole}.
 * What is by the second is for a pole full of grease.
 *
 * @param height   in blocks
 * @param climbs   blocks a second, pulling
 * @param pulling  grip that goes each second while pulling, from 0 to 1; {@code clinging}, what comes back while holding on
 * @param tires    how much less grip there can be, for each second up there
 * @param sags     blocks a second one slides down while holding on
 * @param slipFrom seconds from one slip to the next, at least; {@code slipTo} at most
 * @param warning  seconds the hands are felt to go before each slip: who is holding on by then does not slip
 * @param slide    blocks one slides down in a slip, and {@code shaken} the grip it costs
 * @param slides   blocks a second, sliding
 * @param wipes    grease who gets to the top takes away with them, and in proportion who does not
 * @param driest   the least grease there is; each morning it is all there again
 * @param tries    a day for each one
 * @param banned   days who is caught cheating may not climb
 * @param caught   trust when caught; {@code won}, when they win the feast
 * @param every    days from one feast to the next
 * @param rounds   turns each one has in the feast, if nobody gets there
 */
public record PoleTuning(double height, double climbs, double pulling, double clinging, double tires, double sags, double slipFrom, double slipTo,
                         double warning, double slide, double shaken, double slides, double wipes, double driest, int tries,
                         int banned, double caught, double won, int every, int rounds) {
    public PoleTuning {
        if (height <= 0 || climbs <= 0 || slides <= 0 || pulling <= 0) throw new IllegalArgumentException("a pole nobody climbs");
        if (warning <= 0 || slipFrom <= warning || slipTo < slipFrom) throw new IllegalArgumentException("slips: " + slipFrom + " to " + slipTo + ", " + warning);
        if (driest <= 0 || driest > 1) throw new IllegalArgumentException("driest: " + driest);
        if (tries < 1 || every < 1 || rounds < 1) throw new IllegalArgumentException("tries " + tries + ", every " + every + ", rounds " + rounds);
    }

    public static PoleTuning defaults() {
        return new PoleTuning(18, 1.1, 0.24, 0.35, 0.026, 0.25, 2, 3.5, 0.7, 3, 0.3, 6, 0.12, 0.4, 3, 7, -15, 6, 28, 2);
    }
}
