package io.github.marcbalastegui.busybusiness.core.save;

import io.github.marcbalastegui.busybusiness.core.town.Chronicle;
import io.github.marcbalastegui.busybusiness.core.town.Grave;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The people of a village and the stores they run, to save and load (DESIGN.md 6). Market day, graves and chronicle
 * came with the town hall, with how far the village's days are from the world's: a world from before has them null,
 * and the village starts them afresh.
 */
public record LifeState(String culture, boolean started, int lastMorning, int emptyFields, List<PersonState> people, List<StoreState> stores,
                        Map<String, Double> underWay, Map<Integer, Integer> gaps, StandingState standing,
                        Integer marketWeekday, boolean hardTimes, List<Grave> graves, List<Chronicle.Entry> chronicle,
                        Integer calendarOffset,
                        io.github.marcbalastegui.busybusiness.core.crime.Justice.JusticeState justice,
                        io.github.marcbalastegui.busybusiness.core.life.Government.GovState government,
                        Integer fearUntil, Boolean occupied, Integer assaultDay, Integer assaultFrom,
                        String size, Map<String, String> spouses,
                        List<io.github.marcbalastegui.busybusiness.core.life.Vagrants.Vagrant> vagrants,
                        List<String> traditions, HospitalState hospital) {

    /** Parents and partner are null when there are none. */
    public record PersonState(UUID id, String given, String surname, UUID parentA, UUID parentB, UUID partner,
                              int childDays, int age, int lifespan, int hunger, int calmDays, boolean ill, Integer wounded) {}

    /** @param keeper null while it is for sale */
    public record StoreState(ShopState shop, int openedDay, UUID keeper, double markup, int badDays, int unpaidWeeks,
                             int auctionEnds, Map<String, Long> costs) {}
}
