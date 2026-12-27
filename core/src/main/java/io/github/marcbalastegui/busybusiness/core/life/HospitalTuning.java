package io.github.marcbalastegui.busybusiness.core.life;

import io.github.marcbalastegui.busybusiness.core.econ.Money;

/**
 * Knobs of the hospital (Marc, 27 Dec). ALL PLACEHOLDERS, balanced with the simulator so that hunger is still to be feared.
 *
 * @param beds          beds of the ward
 * @param perNurse      patients the nurse can look after...
 * @param perDoctor     ...and the doctor, who has other things to do
 * @param hungryBeds    of those, the most given to the hungry: a hospital is no kitchen
 * @param admitAt       days of hunger from which they are taken in...
 * @param dischargeAt   ...and with which they go home
 * @param woundedWork   share of their work done by somebody wounded
 * @param restHeals     days of a wound that go by in one at home...
 * @param bedHeals      ...and in a bed of the hospital...
 * @param remedyHeals   ...and how many more with a bandage or some ointment
 * @param homeVisits    wounded without a bed there whom the doctor sees at home each day
 * @param garden        bundles of herbs a day from its garden
 * @param makes         remedies the apothecary can prepare in a day
 * @param adultsPerConsult one consultation a day for so many grown-ups: each takes some syrup or ointment, and paper
 * @param wage          what the treasury pays each of its people a day, on top of what any villager gets by with
 * @param keep          the treasury is never left with less than this
 * @param dearest       it buys at most at this many times the fair price
 * @param larder        meals it likes to have in store
 * @param contractDays  days a supply contract lasts
 * @param contractPrice what a contract pays, over the fair price: less than at the counter, but it is sold for sure
 * @param missesToBreak days without what was agreed until the contract is over
 * @param fameSupplied  what the village thinks better of the supplier, each day something is delivered
 * @param fameBroken    ...and worse, when the contract is broken
 * @param remedyDays    days a remedy lasts in a home
 * @param remedyPurse   nobody buys remedies with less than this in their purse
 */
public record HospitalTuning(int beds, int perNurse, int perDoctor, int hungryBeds, int admitAt, int dischargeAt,
                             double woundedWork, int restHeals, int bedHeals, int remedyHeals, int homeVisits,
                             int garden, int makes, int adultsPerConsult, long wage, long keep, double dearest, int larder,
                             int contractDays, double contractPrice, int missesToBreak, double fameSupplied, double fameBroken,
                             int remedyDays, long remedyPurse) {

    public static HospitalTuning defaults() {
        return new HospitalTuning(10, 6, 4, 4, 4, 1,
                0.5, 1, 2, 1, 3,
                1, 3, 12, Money.emeralds(0.4), Money.emeralds(20), 1.25, 20,
                14, 0.9, 3, 0.4, 5,
                20, Money.emeralds(4));
    }
}
