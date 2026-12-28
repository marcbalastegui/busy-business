package io.github.marcbalastegui.busybusiness.core.rich;

import io.github.marcbalastegui.busybusiness.core.econ.Money;
import io.github.marcbalastegui.busybusiness.core.sim.RichScenario;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RichTownTest {
    private static final String CAKE = "minecraft:cake";
    private static final UUID ANNA = new UUID(1, 1), BERNAT = new UUID(2, 2);
    private static final double KNOWN = 40;
    private final RichTuning tuning = RichTuning.defaults();

    private RichTown town() { return new RichTown(tuning, Luxury.defaults()); }

    private static Luxury luxury(String good) {
        return Luxury.defaults().stream().filter(l -> l.good().equals(good)).findFirst().orElseThrow();
    }

    @Test
    void theyPayMoreButOnlyToWhomTheyKnowAndNeverOverAHalf() {
        long value = luxury(CAKE).value();
        assertEquals(value, town().quote(CAKE, 0), "at the gate, what it is worth");
        assertEquals(Math.round(value * (1 + tuning.premium())), town().quote(CAKE, KNOWN));
        assertEquals(0, town().quote("minecraft:bread", KNOWN), "no plain bread");
        assertThrows(IllegalArgumentException.class, () -> tuning.withPremium(0.51));
    }

    @Test
    void theyTireOfTheSameThingAndForgetIt() {
        RichTown t = new RichTown(tuning.withSpendsADay(Money.emeralds(100)), Luxury.defaults());
        long first = t.quote(CAKE, KNOWN);
        RichTown.Sale s = t.sell(CAKE, 100, KNOWN, 0);
        assertEquals(2 * luxury(CAKE).aWeek(), s.units(), "twice what they enjoy and not one more");
        assertTrue(s.paid() < s.units() * first, "the last ones, cheaper");
        assertEquals(0, t.quote(CAKE, KNOWN));
        assertEquals(luxury("minecraft:book").value() * 7 / 5, t.quote("minecraft:book", KNOWN), 1, "of the rest, not yet");
        Random random = new Random(1);
        for (int i = 0; i < 14; i++) t.nextDay(random);
        assertEquals(first, t.quote(CAKE, KNOWN));
    }

    @Test
    void theVillageHasOnlySoMuchToSpend() {
        RichTown t = town();
        long before = t.purse(), paid = 0;
        for (int round = 0; round < 3; round++) for (Luxury l : Luxury.defaults()) paid += t.sell(l.good(), 100, KNOWN, 0).paid();
        assertTrue(paid <= before && t.purse() == before - paid);
        t.nextDay(new Random(1));
        assertEquals(before - paid + tuning.spendsADay(), t.purse());
    }

    private static Commission offered(RichTown t, Random random) {
        for (int i = 0; i < 200; i++) {
            t.nextDay(random);
            var free = t.commissions().stream().filter(c -> c.player() == null).findFirst();
            if (free.isPresent()) return free.get();
        }
        throw new AssertionError("no commissions");
    }

    @Test
    void aCommissionIsPaidWhenAllOfItComesInTime() {
        RichTown t = town();
        Commission c = offered(t, new Random(3));
        assertTrue(t.take(c.id(), ANNA, 0, 0).isEmpty(), "not to a stranger");
        Commission taken = t.take(c.id(), ANNA, KNOWN, 4).orElseThrow();
        assertEquals(t.day() + c.days() + 4, taken.due(), "with the days on the road");
        assertTrue(t.take(c.id(), BERNAT, KNOWN, 0).isEmpty(), "it has been taken");
        Map<String, Integer> few = new HashMap<>(c.wants());
        few.merge(c.wants().keySet().iterator().next(), -1, Integer::sum);
        assertTrue(t.deliver(c.id(), ANNA, few).isEmpty(), "not a part");
        assertTrue(t.deliver(c.id(), BERNAT, c.wants()).isEmpty(), "not somebody else");
        var o = t.deliver(c.id(), ANNA, c.wants()).orElseThrow();
        long value = c.wants().entrySet().stream().mapToLong(w -> w.getValue() * luxury(w.getKey()).value()).sum();
        assertTrue(o.done() && o.fame() > 0 && c.pay() > value * (1 + tuning.premium()), "better paid than in the shops");
        assertTrue(t.deliver(c.id(), ANNA, c.wants()).isEmpty(), "once");
    }

    @Test
    void aLateCommissionIsLostWithFame() {
        RichTown t = town();
        Random random = new Random(3);
        Commission c = offered(t, random);
        int due = t.take(c.id(), ANNA, KNOWN, 0).orElseThrow().due();
        while (t.day() < due) assertTrue(t.nextDay(random).isEmpty(), "still in time");
        var failed = t.nextDay(random);
        assertTrue(failed.size() == 1 && !failed.get(0).done() && failed.get(0).fame() < 0);
        assertTrue(t.commissions().stream().noneMatch(x -> x.id().equals(c.id())));
    }

    @Test
    void itIsSavedWhole() {
        RichTown t = town();
        Random random = new Random(5);
        Commission c = offered(t, random);
        t.take(c.id(), ANNA, KNOWN, 2);
        t.sell(CAKE, 10, KNOWN, 0);
        RichTown back = RichTown.restore(tuning, Luxury.defaults(), t.snapshot());
        assertEquals(t.snapshot(), back.snapshot());
        assertEquals(t.quote(CAKE, KNOWN), back.quote(CAKE, KNOWN));
        // Something a datapack took away does not break it.
        assertEquals(0, RichTown.restore(tuning, List.of(luxury("minecraft:book")), t.snapshot()).quote(CAKE, KNOWN));
    }

    /** It is worth the trip, with a bit of everything, and does not leave every other business behind. */
    @Test
    void itPaysAsMuchAsAGoodShopAndNotMuchMore() {
        double shop = 2.7; // a bakery at 1.25, in the price sweep of the simulator
        double varied = RichScenario.average(tuning, RichScenario.Way.VARIED, 1, 365, 20).profit() / 100;
        double both = RichScenario.average(tuning, RichScenario.Way.BOTH, 1, 365, 20).profit() / 100;
        double same = RichScenario.average(tuning, RichScenario.Way.ONE_THING, 1, 365, 20).profit() / 100;
        assertTrue(varied > 0.8 * shop && varied < 1.6 * shop, "a bit of everything: " + varied);
        assertTrue(both > varied && both < 2.5 * shop, "with commissions: " + both);
        assertTrue(same < varied / 2, "always the same: " + same);
    }
}
