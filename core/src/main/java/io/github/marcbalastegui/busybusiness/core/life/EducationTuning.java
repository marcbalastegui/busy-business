package io.github.marcbalastegui.busybusiness.core.life;

import io.github.marcbalastegui.busybusiness.core.econ.Money;

/**
 * Knobs of the school and the library (Marc, 31 Dec). ALL PLACEHOLDERS, balanced with the simulator so that the fields are
 * still worked and nobody gets an estate without half a life of saving.
 *
 * @param seats        children the teacher can have in class
 * @param lessons      mornings at school a child needs, of the {@link LifeTuning#childDays()} they are one
 * @param wage         what the teacher gets a day, on top of what any villager gets by with
 * @param keep         the treasury is never left with less than this to pay for it
 * @param chairs       grown-ups the library has room for each evening
 * @param fee          what an evening there costs
 * @param catchUp      evenings for somebody who never went to school to learn what is taught there...
 * @param evenings     ...and, after that, for what only the library teaches
 * @param fundMost     the fees pay the teacher; what there is over this goes to the treasury
 * @param changeChance chance a day that the village lets somebody who knows enough change to a better trade
 * @param perTrade     one place in each of the better trades for so many grown-ups, at least one
 * @param perFarmer    nobody leaves the fields with fewer farmers than one for so many grown-ups
 * @param putAside     share of what they have to spare that somebody with studies puts aside each day for an estate...
 * @param enough       ...until they have this
 * @param donorFame    the most the village thinks better of a player for what they give; half of it with {@code donorHalf}
 */
public record EducationTuning(int seats, int lessons, long wage, long keep, int chairs, long fee, int catchUp, int evenings,
                              long fundMost, double changeChance, int perTrade, int perFarmer, double putAside, long enough,
                              double donorFame, long donorHalf) {
    public static EducationTuning defaults() {
        return new EducationTuning(12, 8, Money.emeralds(1), Money.emeralds(20), 3, Money.emeralds(0.5), 16, 40,
                Money.emeralds(20), 0.1, 10, 6, 0.08, Money.emeralds(260), 15, Money.emeralds(50));
    }

    /** As it would be if nothing kept the farmers in the fields. */
    public EducationTuning freeFields() {
        return new EducationTuning(seats, lessons, wage, keep, chairs, fee, catchUp, evenings, fundMost, changeChance, perTrade,
                Integer.MAX_VALUE, putAside, enough, donorFame, donorHalf);
    }
}
