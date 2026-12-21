package io.github.marcbalastegui.busybusiness.core.life;

/**
 * What a pillager raid does to a village (DESIGN.md 6, "Entre aldeas", point 7): they take from the storerooms and
 * the treasury, and the village is afraid for some days (it spends less and saves more). Defending it is much fame.
 *
 * @param stolenRepelled  part of every storeroom taken when the raid is repelled
 * @param stolenLost      ...and when it is not
 * @param treasuryLost    part of the treasury taken when it is not repelled
 * @param fearRepelled    days of fear after a raid repelled
 * @param fearLost        ...and after one lost
 * @param fearThrift      what is spent on extras while afraid, over the usual
 * @param heroFame        fame with everyone for each player who fought for the village and won
 * @param assaultEvery    days between assaults, on average, for a village with golems and a modest treasury
 *                        (assaults: a band of pillagers with no omen and no waves, Marc 17 Dec)
 * @param assaultUnguarded how much more often they come to a village with no golems
 * @param assaultRich     ...and to a rich one
 * @param richTreasury    from what treasury a village is rich, in cents
 * @param assaultRepelled part of every storeroom taken by an assault repelled
 * @param assaultLost     ...and by one that is not
 * @param assaultFear     days of fear after an assault lost (one, if repelled)
 */
public record RaidTuning(double stolenRepelled, double stolenLost, double treasuryLost, int fearRepelled, int fearLost,
                         double fearThrift, double heroFame, int assaultEvery, double assaultUnguarded,
                         double assaultRich, long richTreasury, double assaultRepelled, double assaultLost,
                         int assaultFear) {
    public static RaidTuning defaults() {
        return new RaidTuning(0.15, 0.5, 0.5, 3, 10, 0.2, 20,
                28, 2, 1.5, 5000, 0.05, 0.25, 3);
    }
}
