package io.github.marcbalastegui.busybusiness.core.sim;

import io.github.marcbalastegui.busybusiness.core.rich.AuctionHouse;
import io.github.marcbalastegui.busybusiness.core.rich.AuctionTuning;
import io.github.marcbalastegui.busybusiness.core.rich.Bidding;
import io.github.marcbalastegui.busybusiness.core.rich.Lot;
import io.github.marcbalastegui.busybusiness.core.rich.Piece;
import io.github.marcbalastegui.busybusiness.core.rich.Trick;

import java.util.Comparator;
import java.util.List;
import java.util.Random;
import java.util.UUID;

/**
 * A player who goes to every auction of the rich village: is it worth it, and is it worth cheating? One trick now and
 * then should be; living on them should not.
 */
public final class AuctionScenario {
    /** What the player does there. */
    public enum Way {
        SELLS("Vende una pieza cada semana", null), RESELLS("Compra barato y lo revende", null),
        FALSE_BID("Puja falsa", Trick.FALSE_BID), FORGERY("Falsificaciones", Trick.FORGERY), SCENE("Distracción y revender", Trick.SCENE);

        final String label;
        final Trick trick;

        Way(String label, Trick trick) {
            this.label = label;
            this.trick = trick;
        }
    }

    /**
     * @param profit a week, in cents
     * @param caught times in all, and {@code out} auctions missed for it
     * @param paid   what a piece of the player's was sold for, over its value, on average
     * @param fame   lost in all
     */
    public record Result(double profit, double caught, double out, double paid, double fame) {}

    /** What a piece costs outside, over its value: found or bought far away. */
    private static final double COST = 0.9;
    private static final UUID PLAYER = new UUID(1, 1);

    private AuctionScenario() {}

    /**
     * @param every   one trick each so many auctions; the rest, as if there were no scammer
     * @param falseTo how far the false bids go, over the value
     */
    public static Result run(AuctionTuning tuning, Way way, int every, double falseTo, int weeks, long seed) {
        Random random = new Random(seed);
        List<Piece> pieces = Piece.defaults();
        AuctionHouse house = new AuctionHouse(tuning, pieces, random);
        long money = 0, sold = 0, worth = 0;
        int caught = 0, out = 0, week = 0;
        double fame = 0;
        Piece owned = null; // bought here, to be sold again
        while (week < weeks) {
            house.nextDay(random);
            if (!house.isToday()) continue;
            week++;
            if (house.isBanned(PLAYER)) {
                out++;
                continue;
            }
            Trick trick = way.trick != null && week % every == 0 ? way.trick : null;
            if (trick != null) fame += tuning.talked();
            // Something to sell: what they bought here before, or something from outside.
            boolean again = owned != null || way == Way.RESELLS;
            Piece mine = again ? owned : pieces.get(random.nextInt(pieces.size()));
            boolean copy = trick == Trick.FORGERY;
            if (mine != null) {
                house.consign(PLAYER, mine, Math.round(mine.value() * (copy ? tuning.opens() : COST)), copy, random).orElseThrow();
                if (!again) money -= copy ? house.copyCost(mine) : Math.round(mine.value() * COST);
            }
            Lot wanted = way != Way.RESELLS && trick != Trick.SCENE ? null
                    : house.lots().stream().filter(l -> l.seller() == null).max(Comparator.comparingLong(l -> l.piece().value())).orElse(null);
            for (Lot lot : house.lots()) {
                boolean own = PLAYER.equals(lot.seller());
                Trick here = own && trick == Trick.FALSE_BID || lot == wanted && trick == Trick.SCENE ? trick : null;
                Bidding b = house.open(lot, here, Math.round(lot.piece().value() * falseTo), random);
                while (true) {
                    if (b.next(random).isPresent()) continue;
                    // Up to where it can still be sold again and leave something.
                    if (lot != wanted || b.asks() > lot.piece().value() * (way == Way.RESELLS ? 1.05 : 0.95) || !b.bid(PLAYER, Long.MAX_VALUE)) break;
                }
                AuctionHouse.Outcome o = house.close(b, here, here == null ? null : PLAYER, random);
                money -= o.toScammer();
                fame += o.fame();
                if (o.caught()) caught++;
                if (PLAYER.equals(o.buyer())) {
                    money -= o.price();
                    owned = lot.piece();
                }
                if (!own) continue;
                if (o.buyer() != null) {
                    money += o.toSeller();
                    sold += o.price();
                    worth += lot.piece().value();
                    if (again && owned == mine) owned = null;
                } else if (!lot.copy() && !again) money += Math.round(lot.piece().value() * COST); // still theirs
                if (o.caught()) break;
            }
            house.withdraw(PLAYER);
        }
        return new Result((double) money / weeks, caught, out, worth == 0 ? 0 : (double) sold / worth, fame);
    }

    /** On average over so many seeds, of who has found out how far the false bids should go. */
    public static Result average(AuctionTuning tuning, Way way, int every, int weeks, int seeds) {
        if (way != Way.FALSE_BID) return average(tuning, way, every, 1, weeks, seeds);
        Result best = null;
        for (double to = 1.2; to < 1.75; to += 0.1) {
            Result r = average(tuning, way, every, to, weeks, seeds);
            if (best == null || r.profit() > best.profit()) best = r;
        }
        return best;
    }

    private static Result average(AuctionTuning tuning, Way way, int every, double falseTo, int weeks, int seeds) {
        double p = 0, c = 0, o = 0, s = 0, f = 0;
        for (int i = 1; i <= seeds; i++) {
            Result r = run(tuning, way, every, falseTo, weeks, i);
            p += r.profit();
            c += r.caught();
            o += r.out();
            s += r.paid();
            f += r.fame();
        }
        return new Result(p / seeds, c / seeds, o / seeds, s / seeds, f / seeds);
    }

    static void print() {
        AuctionTuning tuning = AuctionTuning.defaults();
        System.out.println("\n== LA SUBASTA DE LA ALDEA RICA: 52 semanas, media de 150 semillas ==");
        System.out.println("Para comparar: una panadería gana entre 9 y 19 esmeraldas a la semana, y una tienda en la rica, algo más.");
        System.out.printf("%n%-32s %8s %12s %9s %9s %11s %8s%n", "", "timo", "gana/semana", "pillado", "expulsado", "se vende a", "fama");
        for (Way way : Way.values()) {
            for (int every : way.trick == null ? new int[] {1} : new int[] {1, 2, 4, 6, 8, 12}) {
                Result r = average(tuning, way, every, 52, 150);
                System.out.printf("%-32s %8s %12.2f %9.2f %9.1f %10.0f%% %8.0f%n", way.label, way.trick == null ? "nunca" : "cada " + every,
                        r.profit() / 100, r.caught(), r.out(), r.paid() * 100, r.fame());
            }
        }
    }
}
