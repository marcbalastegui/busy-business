package io.github.marcbalastegui.busybusiness.core.village;

import java.util.Map;

/**
 * What happened in a village on one day.
 *
 * @param day           day number
 * @param wanted        units villagers wanted, per good
 * @param bought        units villagers actually bought, per good
 * @param unserved      units nobody could sell them (no shop, sold out or too expensive), per good
 * @param averagePurse  average villager purse at the end of the day, in cents
 * @param hungry        villagers who had no bread at home today
 */
public record VillageDayReport(
        int day,
        Map<String, Double> wanted,
        Map<String, Integer> bought,
        Map<String, Double> unserved,
        long averagePurse,
        int hungry) {
}
