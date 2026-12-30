package io.github.marcbalastegui.busybusiness.core.rich;

import io.github.marcbalastegui.busybusiness.core.sim.AuctionScenario;
import io.github.marcbalastegui.busybusiness.core.sim.AuctionScenario.Way;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.Random;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AuctionTest {
    private static final UUID ANNA = new UUID(1, 1), BERNAT = new UUID(2, 2);
    private static final long PLENTY = 1_000_000;
    private final AuctionTuning tuning = AuctionTuning.defaults();
    private final Piece disc = Piece.defaults().get(4);

    private AuctionHouse house(long seed) { return new AuctionHouse(tuning, Piece.defaults(), new Random(seed)); }

    /** Nobody is ever found out, or everybody is. */
    private AuctionTuning risk(double risk) {
        return new AuctionTuning(tuning.every(), tuning.lords(), tuning.lots(), tuning.lordSpends(), tuning.lordSaves(), 1, tuning.longing(), tuning.spread(),
                tuning.opens(), tuning.step(), tuning.heat(), tuning.heats(), tuning.fee(), tuning.share(), tuning.retainer(), tuning.copyCost(), tuning.stay(),
                tuning.distracted(), Map.of(Trick.FALSE_BID, risk, Trick.FORGERY, risk, Trick.SCENE, risk), 0, tuning.forgets(), tuning.banned(),
                tuning.caught(), tuning.talked());
    }

    private static void letThemBid(Bidding b, Random random) { while (b.next(random).isPresent()) { } }

    @Test
    void onceAWeekWithNewPieces() {
        AuctionHouse h = house(1);
        Random random = new Random(1);
        var first = h.lots();
        assertEquals(tuning.lots(), first.size());
        for (int i = 1; i <= tuning.every(); i++) {
            assertFalse(h.isToday());
            h.nextDay(random);
        }
        assertTrue(h.isToday() && h.daysToNext() == 0);
        assertEquals(first, h.lots(), "those that could be seen all week");
        h.nextDay(random);
        assertTrue(!h.isToday() && h.lots().size() == tuning.lots() && first.stream().noneMatch(h.lots()::contains));
    }

    @Test
    void whoeverBidsMostTakesItAndNobodyBidsOverThemself() {
        AuctionHouse h = house(2);
        Random random = new Random(2);
        Lot lot = h.lots().get(0);
        Bidding b = h.open(lot, random);
        assertTrue(b.bid(ANNA, PLENTY));
        assertEquals(tuning.opensAt(lot.piece()), b.price());
        assertEquals(0, b.asks() % 100, "in whole emeralds");
        assertFalse(b.bid(ANNA, PLENTY), "over themself");
        assertFalse(b.bid(BERNAT, b.price()), "without the money");
        do letThemBid(b, random); while (b.bid(ANNA, PLENTY));
        assertEquals(ANNA, b.leader().orElseThrow());
        var o = h.close(b, null, null, random);
        assertTrue(o.buyer().equals(ANNA) && o.price() == b.price() && o.toSeller() == 0 && o.toScammer() == 0);
        assertThrows(IllegalArgumentException.class, () -> h.close(b, null, null, random), "once");
    }

    @Test
    void theLordsPayFromWhatTheyHaveSetAside() {
        Random random = new Random(3);
        for (int seed = 0; seed < 60; seed++) {
            AuctionHouse h = house(seed);
            Lot lot = h.consign(ANNA, disc, 0, false, random).orElseThrow();
            var before = h.lords();
            Bidding b = h.open(lot, random);
            assertFalse(b.bid(ANNA, PLENTY), "nobody bids for their own");
            letThemBid(b, random);
            var o = h.close(b, null, null, random);
            if (o.buyer() == null) continue;
            assertEquals(before.get(o.buyer()) - o.price(), h.lords().get(o.buyer()));
            assertTrue(h.lords().get(o.buyer()) >= 0);
            assertEquals(Math.round(o.price() * (1 - tuning.fee())), o.toSeller());
        }
    }

    @Test
    void onePieceEachAndItCanBeTakenBack() {
        AuctionHouse h = house(4);
        Random random = new Random(4);
        assertTrue(h.consign(ANNA, disc, 0, false, random).isPresent());
        assertTrue(h.consign(ANNA, disc, 0, false, random).isEmpty());
        assertTrue(h.consign(BERNAT, disc, 0, false, random).isPresent());
        assertTrue(h.withdraw(ANNA) && !h.withdraw(ANNA));
        // For less than they ask, it goes back.
        Lot dear = h.consign(ANNA, disc, disc.value() * 10, false, random).orElseThrow();
        Bidding b = h.open(dear, random);
        letThemBid(b, random);
        var o = h.close(b, null, null, random);
        assertTrue(o.buyer() == null && o.toSeller() == 0 && !o.caught());
    }

    @Test
    void theFalseBidMakesItDearerOrGivesItBack() {
        AuctionHouse h = new AuctionHouse(risk(0), Piece.defaults(), new Random(5));
        int dearer = 0, back = 0;
        for (int seed = 0; seed < 300; seed++) {
            Random random = new Random(seed);
            AuctionHouse x = AuctionHouse.restore(risk(0), Piece.defaults(), h.snapshot());
            Lot lot = x.consign(ANNA, disc, 0, false, random).orElseThrow();
            Bidding b = x.open(lot, Trick.FALSE_BID, Math.round(disc.value() * 1.5), random);
            letThemBid(b, random);
            var o = x.close(b, Trick.FALSE_BID, ANNA, random);
            assertTrue(o.toScammer() > 0, "he is paid all the same");
            if (o.buyer() == null) back++;
            else if (b.falseFrom() >= 0) {
                assertTrue(o.price() > b.falseFrom());
                dearer++;
            }
        }
        assertTrue(dearer > 20 && back > 20, dearer + " dearer, " + back + " given back");
    }

    @Test
    void withASceneHardlyAnybodyBids() {
        long quiet = 0, scene = 0;
        for (int seed = 0; seed < 200; seed++) {
            for (Trick t : new Trick[] {null, Trick.SCENE}) {
                Random random = new Random(seed);
                AuctionHouse h = new AuctionHouse(risk(0), Piece.defaults(), random);
                Lot lot = h.consign(BERNAT, disc, 0, false, random).orElseThrow();
                Bidding b = h.open(lot, t, 0, random);
                do letThemBid(b, random); while (b.bid(ANNA, PLENTY));
                if (t == null) quiet += b.price();
                else scene += b.price();
            }
        }
        assertTrue(scene < 0.7 * quiet, scene + " against " + quiet);
    }

    @Test
    void whoeverIsCaughtIsOutForSomeWeeks() {
        Random random = new Random(6);
        AuctionHouse h = new AuctionHouse(risk(1), Piece.defaults(), random);
        Lot copy = h.consign(ANNA, disc, 0, true, random).orElseThrow();
        Bidding b = h.open(copy, random);
        letThemBid(b, random);
        var before = h.lords();
        var o = h.close(b, null, null, random);
        assertTrue(o.caught() && o.buyer() == null && o.toSeller() == 0 && o.fame() < 0);
        assertEquals(before, h.lords(), "nobody pays for a copy they have found out");
        assertTrue(h.isBanned(ANNA) && !h.isBanned(BERNAT));
        assertTrue(h.consign(ANNA, disc, 0, false, random).isEmpty());
        for (int i = 0; i <= tuning.banned() * tuning.every(); i++) h.nextDay(random);
        assertFalse(h.isBanned(ANNA));
    }

    @Test
    void theyGrowSuspiciousQuickerThanTheyForget() {
        Random random = new Random(7);
        AuctionHouse h = house(7);
        double before = h.risk(ANNA, Trick.SCENE);
        h.close(h.open(h.lots().get(0), Trick.SCENE, 0, random), Trick.SCENE, ANNA, random);
        double after = h.risk(ANNA, Trick.SCENE);
        assertEquals(tuning.suspicion(), after - before, 1e-9);
        assertEquals(before, h.risk(BERNAT, Trick.SCENE), "of the others, nothing");
        for (int i = 0; i <= tuning.every(); i++) h.nextDay(random);
        assertTrue(h.risk(ANNA, Trick.SCENE) < after && h.risk(ANNA, Trick.SCENE) > before);
    }

    @Test
    void itIsSavedWhole() {
        Random random = new Random(8);
        AuctionHouse h = house(8);
        h.close(h.open(h.lots().get(0), Trick.SCENE, 0, random), Trick.SCENE, ANNA, random);
        h.consign(BERNAT, disc, 5, true, random);
        for (int i = 0; i < 10; i++) h.nextDay(random);
        assertEquals(h.snapshot(), AuctionHouse.restore(tuning, Piece.defaults(), h.snapshot()).snapshot());
    }

    /** A little something each week; more with a trick now and then; and less for whoever lives on them. */
    @Test
    void aTrickNowAndThenPaysAndLivingOnThemDoesNot() {
        double honest = AuctionScenario.average(tuning, Way.SELLS, 1, 52, 150).profit() / 100;
        assertTrue(honest > 1.5 && honest < 9, "less than a bakery at the price of the exchange: " + honest);
        for (Way way : new Way[] {Way.FALSE_BID, Way.FORGERY, Way.SCENE}) {
            double often = AuctionScenario.average(tuning, way, 1, 52, 150).profit() / 100;
            double seldom = AuctionScenario.average(tuning, way, 6, 52, 150).profit() / 100;
            assertTrue(seldom > honest, way + " now and then: " + seldom + ", honest " + honest);
            assertTrue(often < honest, way + " always: " + often + ", honest " + honest);
        }
    }
}
