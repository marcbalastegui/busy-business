package io.github.marcbalastegui.busybusiness.core.rich;

import io.github.marcbalastegui.busybusiness.core.econ.Money;

import java.util.Map;

/**
 * Knobs of the auction of the rich village and of its scammer. That there is one a week, that the lords get carried
 * away, the three tricks and that they are caught the more the oftener they are used is in the design; THE FIGURES
 * ARE PLACEHOLDERS, balanced with {@code Simulator auction}.
 *
 * @param every       days from one auction to the next
 * @param lords       how many bid
 * @param lots        pieces the house puts up each time
 * @param lordSpends  what each lord sets aside for it from one to the next...
 * @param lordSaves   ...and for how many of them they save up
 * @param interested  how many of the lords want a piece, of each one
 * @param longing     what one who wants it would pay, over its value, half of the times at least
 * @param spread      how far from that they go: the deviation of its logarithm
 * @param opens       where the bidding starts, over the value
 * @param step        each bid over the one before
 * @param heat        what a lord goes up each time they are outbid, over the value; {@code heats} times at most
 * @param fee         what the house keeps of what a player sells
 * @param share       what the scammer keeps of what he makes one win
 * @param retainer    what he takes, over the value, when he does not
 * @param copyCost    what a copy costs to make, over the value of the piece
 * @param stay        lords who go on bidding through the scene, and {@code distracted} what they would pay then, over what they would have
 * @param risks       how likely each trick is to be found out with nobody suspicious
 * @param suspicion   how suspicious they grow with each trick, from 0 to 1; as much as it is, is added to the risk
 * @param forgets     how much of it goes from one auction to the next
 * @param banned      auctions one is out of when caught
 * @param caught      fame when caught; {@code talked} just for being seen with him
 */
public record AuctionTuning(int every, int lords, int lots, long lordSpends, int lordSaves, double interested, double longing, double spread,
                            double opens, double step, double heat, int heats, double fee, double share, double retainer,
                            double copyCost, int stay, double distracted, Map<Trick, Double> risks, double suspicion, double forgets,
                            int banned, double caught, double talked) {
    public AuctionTuning {
        if (every < 1 || lords < 2 || lots < 0) throw new IllegalArgumentException("every " + every + ", lords " + lords + ", lots " + lots);
        if (step <= 0 || opens <= 0) throw new IllegalArgumentException("a bidding that never ends");
        risks = Map.copyOf(risks);
        if (risks.size() != Trick.values().length) throw new IllegalArgumentException("risks: " + risks);
    }

    /** Where the bidding for a piece starts when whoever sells it asks for nothing else, in cents. */
    public long opensAt(Piece piece) { return Bidding.whole(Math.round(piece.value() * opens)); }

    public static AuctionTuning defaults() {
        return new AuctionTuning(7, 8, 3, Money.emeralds(12), 4, 0.5, 1.2, 0.27, 0.6, 0.05, 0.04, 3, 0.1, 0.25, 0.03,
                0.3, 1, 0.65, Map.of(Trick.FALSE_BID, 0.05, Trick.FORGERY, 0.12, Trick.SCENE, 0.08), 0.2, 0.05, 6, -15, -1);
    }

    public AuctionTuning withSuspicion(double each, double forgotten) {
        return new AuctionTuning(every, lords, lots, lordSpends, lordSaves, interested, longing, spread, opens, step, heat, heats, fee, share, retainer,
                copyCost, stay, distracted, risks, each, forgotten, banned, caught, talked);
    }
}
