package io.github.marcbalastegui.busybusiness.core.life;

/**
 * The figures of elections and laws (DESIGN.md 6, "Elecciones y leyes", proposals of Claude approved by Marc on
 * 17 Dec; the figures are provisional).
 *
 * @param campaignDays    days the candidates are posted before the vote (the vote is the last day of each season)
 * @param candidates      neighbours who stand, besides the mayor and any player
 * @param hated           a mayor whose people think worse of them than this on average does not stand again
 * @param recallShare     share of the village going hungry that, held {@code recallDays} days, calls an early vote
 * @param recallDays      see above
 * @param familyVote      how much more a villager likes a candidate of their own family
 * @param bribe           how much more a villager likes the player who paid them for their vote
 * @param taxHigh         the village tax under "high taxes"
 * @param taxLow          the village tax under "low taxes"
 * @param foodCap         under "price cap", no food dearer than this times its fair price
 * @param curfewThieves   villager thieves go out this much less under the curfew
 * @param licences        rent and licences cost this much more for who is not a neighbour, under "dear licences"
 * @param approvalHunger  how much worse a hungry villager thinks of the mayor each day
 * @param approvalFed     how much better a fed villager thinks of the mayor each day
 * @param approvalLaws    how much of what a law does to them a villager puts on the mayor each day
 */
public record GovTuning(int campaignDays, int candidates, double hated, double recallShare, int recallDays,
                        double familyVote, double bribe, double taxHigh, double taxLow, double foodCap,
                        double curfewThieves, double licences, double approvalHunger, double approvalFed,
                        double approvalLaws) {

    public static GovTuning defaults() {
        return new GovTuning(3, 2, -10, 1 / 3.0, 4, 20, 30, 1.5, 0.5, 1.2, 0.5, 2, 1, 0.1, 0.02);
    }
}
