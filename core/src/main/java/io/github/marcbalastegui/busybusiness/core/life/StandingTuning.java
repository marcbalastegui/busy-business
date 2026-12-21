package io.github.marcbalastegui.busybusiness.core.life;

import io.github.marcbalastegui.busybusiness.core.econ.Money;

/**
 * Knobs of the player as a neighbour (DESIGN.md 6, "El jugador como vecino"). ALL PLACEHOLDERS (proposals of
 * 17 Dec), to be balanced with the simulator.
 *
 * @param forget         share of each opinion forgotten a day, towards 0
 * @param neighbourAt    fame from which the mayor gives the letter of a neighbour...
 * @param honouredAt     ...and that of an honoured neighbour
 * @param keepShare      the letter is taken back below this share of the fame it needed
 * @param errandDays     days to do an errand
 * @param errandMarkup   goods brought are paid at the fair price times this, in whole emeralds
 * @param errandWorth    what the goods of an errand are worth at most, at the fair price
 * @param deliveryTip    what carrying a parcel is paid (whole emeralds: that is how the player is paid)
 * @param errandDone     opinion of the keeper when an errand is done...
 * @param errandFailed   ...and when it is not, in time
 * @param parcelReceived opinion of whoever receives a parcel
 * @param purchase       opinion of a keeper each time the player buys from them
 * @param tellEach       neighbours each one who knows something tells a night
 * @param heard          share of the change of who saw it that reaches who hears it
 * @param hearsayCap     what is heard takes an opinion this far at most, either way: beyond, only dealing with the player
 * @param rumourDays     days a rumour goes round
 * @param shopShare      each night a customer thinks of the player this share of what they think of the player's
 *                       shop; as much as {@code forget}, so that in the long run both are the same
 */
public record StandingTuning(double forget, double neighbourAt, double honouredAt, double keepShare,
                             int errandDays, double errandMarkup, long errandWorth, long deliveryTip,
                             double errandDone, double errandFailed, double parcelReceived, double purchase,
                             int tellEach, double heard, double hearsayCap, int rumourDays, double shopShare) {

    public static StandingTuning defaults() {
        return new StandingTuning(0.01, 20, 50, 0.5,
                2, 1.25, Money.emeralds(4), Money.emeralds(1),
                10, -10, 5, 1,
                2, 0.25, 25, 7, 0.01);
    }
}
