package io.github.marcbalastegui.busybusiness.core.tribe;

import io.github.marcbalastegui.busybusiness.core.sim.TribeScenario;
import io.github.marcbalastegui.busybusiness.core.sim.TribeScenario.Outside;
import io.github.marcbalastegui.busybusiness.core.sim.TribeScenario.Way;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TribeTradeTest {
    private static final UUID ANNA = new UUID(1, 1), BERNAT = new UUID(2, 2);
    private static final String IRON = "minecraft:iron_ingot", BREAD = "minecraft:bread", COCOA = "minecraft:cocoa_beans";
    private static final int YEAR = 364;
    private final TribeTuning tuning = TribeTuning.defaults();

    private TribeTrade tribe() { return new TribeTrade(tuning, Wish.defaults(), Ware.defaults()); }

    private static Deal dealFor(TribeTrade t, UUID player, String good, int units, String ware) {
        return t.offer(player, good, units).stream().filter(d -> d.ware().equals(ware)).findFirst().orElseThrow();
    }

    /** As much trust as there can be. */
    private static void makeFriends(TribeTrade t, UUID player) {
        for (int i = 0; i < 60; i++) {
            t.befriend(player, 100);
            t.nextDay();
        }
        assertTrue(t.trust(player) > 99);
    }

    @Test
    void theyShowWhatTheyWouldGiveAndNothingMovesUntilItIsTaken() {
        TribeTrade t = tribe();
        var before = t.snapshot();
        List<Deal> deals = t.offer(ANNA, IRON, 3);
        assertEquals(Ware.defaults().size(), deals.size(), "one for each thing they have");
        assertEquals(before, t.snapshot());
        Deal cocoa = dealFor(t, ANNA, IRON, 3, COCOA);
        assertEquals(8, cocoa.gives(), "3 of iron at 1.1, in cocoa at 0.4");
        int stock = t.stock(COCOA);
        assertTrue(t.accept(ANNA, cocoa));
        assertEquals(stock - 8, t.stock(COCOA));
    }

    @Test
    void noEmeraldsAndNothingTheyDoNotWant() {
        TribeTrade t = tribe();
        assertTrue(t.offer(ANNA, "minecraft:emerald", 64).isEmpty());
        assertTrue(t.offer(ANNA, "minecraft:cobblestone", 64).isEmpty());
        assertTrue(t.offer(ANNA, IRON, 0).isEmpty());
        assertTrue(t.wares().stream().noneMatch(w -> w.good().contains("emerald")));
        assertTrue(t.wishes().stream().noneMatch(w -> w.good().contains("emerald")));
    }

    @Test
    void theyNeverTakeBackWhatTheyGive() {
        TribeTrade t = tribe();
        for (Ware w : t.wares()) assertTrue(t.offer(ANNA, w.good(), 64).isEmpty(), w.good());
        assertThrows(IllegalArgumentException.class, () -> new TribeTrade(tuning, List.of(new Wish(COCOA, 40, 5)), Ware.defaults()));
    }

    @Test
    void theyKeepOnlyWhatTheDealNeeds() {
        TribeTrade t = tribe();
        // All there is of the ointment is worth less than all this iron.
        Deal d = dealFor(t, ANNA, IRON, 9, Ware.defaults().get(5).good());
        assertEquals(4, d.gives());
        assertEquals(3, d.takes(), "4 at 0.7 are 2.8, and 3 of iron at 1.1 are 3.3");
        assertTrue(t.accept(ANNA, d));
    }

    @Test
    void theyTireOfBeingBroughtAlwaysTheSame() {
        TribeTrade t = tribe();
        int first = dealFor(t, ANNA, BREAD, 10, COCOA).gives();
        assertEquals(0, t.tired(BREAD));
        assertTrue(t.accept(ANNA, dealFor(t, ANNA, BREAD, 10, COCOA)));
        assertTrue(t.accept(ANNA, dealFor(t, ANNA, BREAD, 5, "minecraft:melon_slice")));
        assertTrue(t.tired(BREAD) > 0);
        for (int i = 0; i < 5 && !t.offer(ANNA, BREAD, 64).isEmpty(); i++) {
            var deals = t.offer(ANNA, BREAD, 64);
            assertTrue(t.accept(ANNA, deals.get(deals.size() - 1)));
        }
        assertTrue(t.tired(IRON) == 0 && !t.offer(ANNA, IRON, 3).isEmpty(), "only of that");
        for (int i = 0; i < 21; i++) t.nextDay();
        assertEquals(0, t.tired(BREAD), "and it goes with time");
        assertTrue(dealFor(t, ANNA, BREAD, 10, COCOA).gives() >= first);
    }

    @Test
    void sickOfItTheyWantNotOneMore() {
        List<Ware> plenty = List.of(new Ware(COCOA, 40, 10_000));
        TribeTrade t = new TribeTrade(tuning, Wish.defaults(), plenty);
        Deal all = dealFor(t, ANNA, IRON, 1000, COCOA);
        assertEquals(10, all.takes(), "twice what they use in a week");
        assertTrue(t.accept(ANNA, all));
        assertEquals(1, t.tired(IRON));
        assertTrue(t.offer(ANNA, IRON, 1000).isEmpty());
    }

    @Test
    void theyHaveOnlySoMuchAndMakeItLittleByLittle() {
        TribeTrade t = tribe();
        Ware cocoa = Ware.defaults().get(0);
        assertEquals(cocoa.aWeek(), t.stock(COCOA));
        assertTrue(t.accept(ANNA, dealFor(t, ANNA, IRON, 9, COCOA)));
        assertEquals(0, t.stock(COCOA));
        assertTrue(t.offer(ANNA, BREAD, 9).stream().noneMatch(d -> d.ware().equals(COCOA)), "nor for anything else");
        for (int i = 0; i < 7; i++) t.nextDay();
        assertEquals(cocoa.aWeek(), t.stock(COCOA));
        for (int i = 0; i < 100; i++) t.nextDay();
        assertEquals((int) (cocoa.aWeek() * tuning.storeWeeks()), t.stock(COCOA), "past that they make no more");
    }

    @Test
    void withTrustTheyGiveMoreAndItIsOfEachOne() {
        TribeTrade t = tribe();
        int stranger = dealFor(t, ANNA, IRON, 3, COCOA).gives();
        makeFriends(t, ANNA);
        assertEquals(tuning.friend(), t.rate(ANNA), 0.01);
        assertEquals(tuning.stranger(), t.rate(BERNAT));
        assertTrue(dealFor(t, ANNA, IRON, 3, COCOA).gives() > stranger);
        assertEquals(stranger, dealFor(t, BERNAT, IRON, 3, COCOA).gives());
    }

    @Test
    void trustComesWithTheDaysAndGoesWithThem() {
        TribeTrade t = tribe();
        assertTrue(t.accept(ANNA, dealFor(t, ANNA, IRON, 5, COCOA)));
        assertEquals(0, t.trust(ANNA), "from tomorrow");
        t.nextDay();
        double after = t.trust(ANNA);
        assertTrue(after > 0);
        t.befriend(ANNA, 1000);
        t.nextDay();
        assertEquals(after + tuning.trustADay() - tuning.forgets(), t.trust(ANNA), 1e-9, "not in one go");
        t.nextDay();
        assertEquals(after + tuning.trustADay() - 2 * tuning.forgets(), t.trust(ANNA), 1e-9);
        t.befriend(ANNA, -1000);
        t.nextDay();
        assertEquals(0, t.trust(ANNA), "never less than nothing");
    }

    @Test
    void aDealThatNoLongerStandsIsNotDone() {
        TribeTrade t = tribe();
        Deal annas = dealFor(t, ANNA, IRON, 5, COCOA), bernats = dealFor(t, BERNAT, BREAD, 10, COCOA);
        assertTrue(t.accept(ANNA, annas));
        var before = t.snapshot();
        assertFalse(t.accept(BERNAT, bernats), "Anna was quicker");
        assertFalse(t.accept(BERNAT, new Deal(BREAD, 1, COCOA, 14)), "one of their own making");
        assertEquals(before, t.snapshot());
    }

    /** Bringing things one by one never gets more than all at once. */
    @Test
    void thereIsNothingToGainInSplittingADeal() {
        for (Wish w : Wish.defaults()) {
            for (Ware ware : Ware.defaults()) {
                for (int units = 1; units <= 2 * w.aWeek(); units++) {
                    int whole = tribe().offer(ANNA, w.good(), units).stream().filter(d -> d.ware().equals(ware.good())).mapToInt(Deal::gives).sum();
                    TribeTrade t = tribe();
                    int left = units, bit = 0;
                    for (int n = 1; n <= left; n++) {
                        var d = t.offer(ANNA, w.good(), n).stream().filter(x -> x.ware().equals(ware.good())).findFirst();
                        if (d.isEmpty()) continue;
                        assertTrue(t.accept(ANNA, d.get()));
                        left -= d.get().takes();
                        bit += d.get().gives();
                        n = 0;
                    }
                    assertTrue(bit <= whole, units + " " + w.good() + " for " + ware.good() + ": " + bit + " in bits, " + whole + " whole");
                }
            }
        }
    }

    /** Whatever is done there, every deal shown can be taken, and they never give what they have not made. */
    @Test
    void atRandomNothingComesFromNowhere() {
        Random random = new Random(9);
        TribeTrade t = tribe();
        Map<String, Integer> given = new HashMap<>();
        UUID[] players = {ANNA, BERNAT};
        for (int day = 1; day <= 200; day++) {
            t.nextDay();
            for (int i = 0; i < 5; i++) {
                UUID who = players[random.nextInt(2)];
                Wish w = Wish.defaults().get(random.nextInt(Wish.defaults().size()));
                List<Deal> deals = t.offer(who, w.good(), 1 + random.nextInt(40));
                if (deals.isEmpty()) continue;
                Deal d = deals.get(random.nextInt(deals.size()));
                assertTrue(t.accept(who, d), "shown and not kept: " + d);
                given.merge(d.ware(), d.gives(), Integer::sum);
            }
            for (Ware w : Ware.defaults()) {
                assertTrue(t.stock(w.good()) >= 0);
                assertTrue(given.getOrDefault(w.good(), 0) <= w.aWeek() * (1 + day / 7.0) + 1e-6, w.good());
            }
        }
    }

    @Test
    void itIsSavedWholeAndOutlivesAChangeOfLists() {
        TribeTrade t = tribe();
        makeFriends(t, ANNA);
        t.accept(ANNA, dealFor(t, ANNA, IRON, 7, COCOA));
        t.befriend(BERNAT, 3);
        var saved = t.snapshot();
        assertEquals(saved, TribeTrade.restore(tuning, Wish.defaults(), Ware.defaults(), saved).snapshot());
        TribeTrade other = TribeTrade.restore(tuning, List.of(new Wish(BREAD, 50, 10)),
                List.of(Ware.defaults().get(0), new Ware("minecraft:honeycomb", 30, 4)), saved);
        other.nextDay();
        assertEquals(1, other.tired(IRON), "they no longer want it");
        assertTrue(other.stock("minecraft:honeycomb") >= 4 && other.stock("minecraft:feather") == 0);
    }

    // ---------------------------------------------------------------- a year of it, as in Simulator tribe

    @Test
    void aYearOfItIsWorthTheTripAndLessThanABakery() {
        TribeScenario.Result r = TribeScenario.best(tuning, Way.VARIED, Outside.NORMAL, 1, YEAR);
        assertTrue(r.profit() > 300 && r.profit() < 900, "a week: " + r.profit() / 100);
        assertTrue(TribeScenario.best(tuning, Way.VARIED, Outside.NORMAL, 3, YEAR).profit() > 0, "from far away too");
        for (Way way : Way.values()) assertTrue(TribeScenario.best(tuning, way, Outside.NORMAL, 1, YEAR).profit() < 900, way.name());
        assertTrue(TribeScenario.best(tuning, Way.ONE_THING, Outside.NORMAL, 1, YEAR).profit() < r.profit() / 2, "they tire of it");
        // Not even with everything made by one's own hands, for nothing.
        assertTrue(TribeScenario.best(tuning, Way.VARIED, new Outside(0, 1), 1, YEAR).profit() < 1900);
    }

    /** What the barter reckons with is what things are worth outside; the salt is not in the game yet. */
    @Test
    void worthTheSameAsOutside() {
        var catalog = io.github.marcbalastegui.busybusiness.core.econ.DefaultCatalog.create();
        for (Ware w : Ware.defaults()) assertEquals(catalog.good(w.good()).baseValue(), w.worth(), w.good());
        for (Wish w : Wish.defaults()) if (!w.good().equals(Wish.SALT)) assertEquals(catalog.good(w.good()).baseValue(), w.worth(), w.good());
    }

    @Test
    void soldToVillagersItPaysAndLessThanABakery() {
        double small = TribeScenario.bestShop(tuning, 8, 1, YEAR, 2).profit(), usual = TribeScenario.bestShop(tuning, 16, 1, YEAR, 2).profit();
        assertTrue(usual > 300 && usual < 900, "a week: " + usual / 100);
        assertTrue(small < usual, "few people buy little: " + small / 100);
    }

    @Test
    void goingRoundAndRoundDoesNotGrow() {
        for (Way way : Way.values()) {
            TribeScenario.Result r = TribeScenario.best(tuning, way, Outside.NORMAL, 1, 2 * YEAR);
            assertEquals(0, r.back(), way + ": they took something of theirs back");
            double[] q = r.quarters();
            assertTrue(q[3] < q[2] * 1.05 + 50, way + ": " + q[2] + " and then " + q[3]);
            assertTrue(q[3] < 900, way + ", at the end: " + q[3]);
        }
    }
}
