package io.github.marcbalastegui.busybusiness.core.crime;

import io.github.marcbalastegui.busybusiness.core.econ.Money;

/**
 * The figures of crime and punishment (DESIGN.md 6, "Delitos"). Those decided by Marc on 17 Dec are marked; the rest
 * are proposals of Claude, to balance in the simulator.
 *
 * @param witnessOpinion   what a witness thinks worse of the player (Marc: -10); the rest hear it as a rumour
 * @param sightDay         blocks at which a witness sees by day (Marc: 16)
 * @param sightDark        and at night or in poor light (Marc: 8)
 * @param fineBase         the fine (Marc: 5 emeralds) ...
 * @param fineTimesStolen  ... plus this many times what was stolen (Marc: twice)
 * @param bail             to get out of the cells at once (Marc: 20 emeralds)
 * @param jailSeconds      or this long inside, in real seconds (Marc: 3 minutes)
 * @param wantedFactor     who escapes owes the fine this many times to stop being wanted (Marc: double)
 * @param cheatShare       share of producers who keep part of what they should deliver
 * @param cheatKeep        and what part (Marc: 20 %)
 * @param thiefShare       share of villagers who steal by character
 * @param hungerToSteal    days of hunger after which anybody may steal
 * @param hungryChance     chance a night that a hungry villager steals
 * @param thiefChance      chance a night that a thief by character steals
 * @param tillShare        part of a till a thief takes ...
 * @param tillCap          ... and at most this much
 * @param goodsCap         units of goods a thief carries off at most
 * @param caughtChance     chance that a villager's theft is seen (in the core: the layer has no eyes on them yet)
 * @param jailDays         days a villager who cannot pay spends in the cells, without working
 */
public record CrimeTuning(double witnessOpinion, int sightDay, int sightDark, long fineBase, double fineTimesStolen,
                          long bail, int jailSeconds, double wantedFactor,
                          double cheatShare, double cheatKeep,
                          double thiefShare, int hungerToSteal, double hungryChance, double thiefChance,
                          double tillShare, long tillCap, int goodsCap, double caughtChance, int jailDays) {

    public static CrimeTuning defaults() {
        return new CrimeTuning(-10, 16, 8, Money.emeralds(5), 2, Money.emeralds(20), 180, 2,
                0.15, 0.2,
                0.05, 2, 0.25, 0.08,
                0.3, Money.emeralds(10), 6, 0.3, 1);
    }

    /** The same, with no villager stealing (to compare in the simulator). */
    public CrimeTuning withoutThieves() {
        return new CrimeTuning(witnessOpinion, sightDay, sightDark, fineBase, fineTimesStolen, bail, jailSeconds,
                wantedFactor, cheatShare, cheatKeep, 0, hungerToSteal, 0, 0, tillShare, tillCap, goodsCap, caughtChance,
                jailDays);
    }

    /** What a player or a villager is fined for this much stolen (in cents; 0 for what is not a theft). */
    public long fine(long stolen) {
        return fineBase + Math.round(Math.max(0, stolen) * fineTimesStolen);
    }
}
