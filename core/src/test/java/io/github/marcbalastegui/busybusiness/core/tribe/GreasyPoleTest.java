package io.github.marcbalastegui.busybusiness.core.tribe;

import io.github.marcbalastegui.busybusiness.core.sim.PoleScenario;
import io.github.marcbalastegui.busybusiness.core.sim.PoleScenario.Player;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GreasyPoleTest {
    private static final UUID ANNA = new UUID(1, 1), BERNAT = new UUID(2, 2);
    private final PoleTuning tuning = PoleTuning.defaults();
    private final Random random = new Random(1);

    private GreasyPole pole() {
        GreasyPole p = new GreasyPole(tuning);
        p.nextDay();
        return p;
    }

    private GreasyPole onTheDayOfTheFeast() {
        GreasyPole p = pole();
        while (!p.isFeast()) p.nextDay();
        return p;
    }

    private Climb up(Climb c) {
        while (!c.isOver()) c.tick(true, random);
        return c;
    }

    /** Whoever never lets go of the pole but to let the hands rest, and always feels them go. */
    private Climb well(Climb c) {
        Climber.Hands hands = new Climber(0.05, 0, 0.35, 0.8).hands();
        while (!c.isOver()) c.tick(hands.pull(c, random), random);
        return c;
    }

    @Test
    void pullingGoesUpAndTiresAndHoldingOnRests() {
        Climb c = pole().climb(ANNA, false, random).orElseThrow();
        for (int i = 0; i < 20; i++) assertEquals(Climb.Now.PULLING, c.tick(true, random));
        double height = c.height(), grip = c.grip();
        assertEquals(tuning.climbs(), height, 1e-9);
        assertEquals(1 - tuning.pulling(), grip, 1e-9);
        for (int i = 0; i < 10; i++) assertEquals(Climb.Now.HOLDING, c.tick(false, random));
        assertTrue(c.grip() > grip && c.height() < height && c.best() == height);
    }

    @Test
    void whoNeverRestsComesAllTheWayDown() {
        for (int i = 0; i < 100; i++) {
            Climb c = up(pole().climb(ANNA, false, random).orElseThrow());
            assertTrue(c.now() == Climb.Now.FELL && c.height() == 0 && c.best() > 0 && c.best() < tuning.height());
            assertEquals(Climb.Now.FELL, c.tick(true, random), "and that is all");
        }
    }

    @Test
    void whoHoldsOnWhenWarnedDoesNotSlip() {
        int warned = 0;
        for (int i = 0; i < 50; i++) {
            Climb c = pole().climb(ANNA, false, random).orElseThrow();
            while (!c.isOver() && c.seconds() < 20) {
                boolean now = c.isWarned();
                if (now) warned++;
                assertTrue(c.tick(!now && c.grip() > 0.3, random) != Climb.Now.SLIPPING);
            }
        }
        assertTrue(warned > 100);
        // And who does not, does.
        Climb c = pole().climb(ANNA, false, random).orElseThrow();
        while (!c.isWarned()) c.tick(true, random);
        double grip = c.grip();
        while (c.now() == Climb.Now.PULLING || c.now() == Climb.Now.HOLDING) c.tick(true, random);
        assertTrue(c.now() == Climb.Now.SLIPPING && c.grip() < grip - tuning.shaken());
    }

    @Test
    void nobodyStaysUpThereForEver() {
        Climb c = pole().climb(ANNA, false, random).orElseThrow();
        for (int i = 0; i < 60; i++) c.tick(true, random);
        while (!c.isOver() && c.seconds() < 200) c.tick(false, random);
        assertEquals(Climb.Now.FELL, c.now());
    }

    @Test
    void soManyTriesADayAndLessGreaseEachTime() {
        GreasyPole p = pole();
        double grease = p.grease();
        for (int i = tuning.tries(); i > 0; i--) {
            assertEquals(i, p.triesLeft(ANNA));
            Climb c = p.climb(ANNA, false, random).orElseThrow();
            assertThrows(IllegalArgumentException.class, () -> p.finish(c, false), "still up there");
            p.finish(up(c), true);
            assertTrue(p.grease() < grease);
            grease = p.grease();
        }
        assertTrue(p.climb(ANNA, false, random).isEmpty());
        assertEquals(tuning.tries(), p.triesLeft(BERNAT));
        for (int i = 0; i < 50; i++) p.finish(well(new Climb(tuning, BERNAT, p.grease(), false, random)), true);
        assertEquals(tuning.driest(), p.grease(), 1e-9);
        p.nextDay();
        assertTrue(p.grease() == 1 && p.triesLeft(ANNA) == tuning.tries());
    }

    @Test
    void theBananaGoesUpByItselfButItIsCheating() {
        GreasyPole p = pole();
        Climb hidden = p.climb(ANNA, true, random).orElseThrow();
        while (!hidden.isOver()) hidden.tick(false, random);
        var o = p.finish(hidden, false);
        assertTrue(o.top() && !o.caught() && o.trust() == 0 && p.grease() == 1, "nobody saw it");
        var seen = p.finish(up(p.climb(ANNA, true, random).orElseThrow()), true);
        assertTrue(!seen.top() && seen.caught() && seen.trust() == tuning.caught());
        assertTrue(p.isBanned(ANNA) && p.climb(ANNA, false, random).isEmpty() && !p.signUp(ANNA) && !p.isBanned(BERNAT));
        for (int i = 0; i <= tuning.banned(); i++) p.nextDay();
        assertEquals(tuning.tries(), p.triesLeft(ANNA));
    }

    @Test
    void theFeastEndsWhenSomebodyGetsThere() {
        assertThrows(IllegalStateException.class, () -> pole().feast(List.of(BERNAT), random));
        GreasyPole p = onTheDayOfTheFeast();
        assertTrue(p.climb(ANNA, false, random).isEmpty(), "today the pole is for the feast");
        assertTrue(p.signUp(ANNA) && !p.signUp(ANNA));
        GreasyPole.Feast f = p.feast(List.of(BERNAT), random);
        assertTrue(f.turns().size() == 2 && f.turns().containsAll(List.of(ANNA, BERNAT)) && p.signed().isEmpty());
        // Nobody gets there: so many turns each, one after the other.
        UUID first = f.next().orElseThrow();
        assertEquals(0, f.finish(up(f.climb(false, random)), true).trust());
        assertFalse(f.next().orElseThrow().equals(first));
        // With the banana, and nobody looking: that is winning too.
        UUID second = f.next().orElseThrow();
        var o = f.finish(up(f.climb(true, random)), false);
        assertTrue(o.top() && o.trust() == tuning.won());
        assertEquals(second, f.winner().orElseThrow());
        assertTrue(f.next().isEmpty());
    }

    @Test
    void whoIsCaughtInTheFeastIsOutAndItEndsWithNobody() {
        GreasyPole p = onTheDayOfTheFeast();
        p.signUp(ANNA);
        GreasyPole.Feast f = p.feast(List.of(BERNAT), random);
        int annas = 0, bernats = 0;
        while (f.next().isPresent()) {
            boolean anna = f.next().get().equals(ANNA);
            if (anna) annas++;
            else bernats++;
            f.finish(up(f.climb(anna, random)), true);
        }
        assertTrue(annas == 1 && bernats == tuning.rounds() && f.winner().isEmpty());
        assertTrue(p.isBanned(ANNA));
        assertTrue(onTheDayOfTheFeast().feast(List.of(), random).next().isEmpty(), "nobody came");
    }

    @Test
    void itIsSavedWhole() {
        GreasyPole p = pole();
        p.finish(up(p.climb(ANNA, false, random).orElseThrow()), true);
        p.finish(up(p.climb(BERNAT, true, random).orElseThrow()), true);
        p.signUp(ANNA);
        assertEquals(p.snapshot(), GreasyPole.restore(tuning, p.snapshot()).snapshot());
        assertTrue(GreasyPole.prize().keySet().stream().noneMatch(g -> g.contains("emerald")));
    }

    /** Whoever gets there, and has the trust, is of the village. */
    @Test
    void theTrialOpensTheDoorToTheCompanions() {
        GreasyPole p = pole();
        Companions band = new Companions(CompanionTuning.defaults(), random);
        boolean there = false;
        for (int day = 0; day < 20 && !there; day++, p.nextDay()) {
            while (!there && p.triesLeft(ANNA) > 0) there = p.finish(well(p.climb(ANNA, false, random).orElseThrow()), true).top();
        }
        assertTrue(there && band.reachedTheTop(ANNA, 60) && band.isKin(ANNA));
    }

    // ---------------------------------------------------------------- as in Simulator pole

    @Test
    void hardForWhoeverStartsButNotForEver() {
        List<PoleScenario.Result> all = new ArrayList<>();
        for (Player who : List.of(Player.MASHES, Player.NOVICE, Player.USUAL, Player.EXPERT)) all.add(PoleScenario.run(tuning, who, 600));
        assertEquals(0, all.get(0).first(), "pulling and nothing else does not do");
        var novice = all.get(1);
        assertTrue(novice.first() > 0.03 && novice.first() < 0.25 && novice.days() < 7, novice.toString());
        assertTrue(novice.third() > novice.first(), "with less grease it is easier");
        assertTrue(all.get(2).first() > 2 * novice.first() && all.get(3).first() > all.get(2).first(), all.toString());
        assertTrue(all.get(3).feasts() < 0.65, "the neighbours win too: " + all.get(3));
    }

    @Test
    void thereIsOneFeastADayAndItIsRemembered() {
        GreasyPole p = pole();
        while (!p.isFeast()) p.nextDay();
        assertFalse(p.isFeastHeld());
        p.feast(List.of(ANNA), random);
        GreasyPole back = GreasyPole.restore(tuning, p.snapshot());
        assertTrue(back.isFeastHeld());
        assertThrows(IllegalStateException.class, () -> back.feast(List.of(ANNA), random));
        back.nextDay();
        while (!back.isFeast()) back.nextDay();
        assertFalse(back.isFeastHeld());
    }

    @Test
    void whoLetsGoHasFallenButNotFromTheTop() {
        GreasyPole p = pole();
        Climb c = p.climb(ANNA, false, random).orElseThrow();
        for (int i = 0; i < 20; i++) c.tick(true, random);
        double best = c.best();
        assertEquals(Climb.Now.FELL, c.letGo());
        assertEquals(best, p.finish(c, true).best());
        Climb top = up(p.climb(BERNAT, true, random).orElseThrow());
        assertEquals(Climb.Now.TOP, top.letGo());
    }
}
