package io.github.marcbalastegui.busybusiness.core.tribe;

import io.github.marcbalastegui.busybusiness.core.sim.CompanionScenario;
import io.github.marcbalastegui.busybusiness.core.sim.CompanionScenario.Way;
import io.github.marcbalastegui.busybusiness.core.tribe.Companions.Event;
import io.github.marcbalastegui.busybusiness.core.tribe.Companions.Refusal;
import io.github.marcbalastegui.busybusiness.core.tribe.Companions.Target;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Random;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CompanionsTest {
    private static final UUID ANNA = new UUID(1, 1), BERNAT = new UUID(2, 2), ZOMBIE = new UUID(3, 3);
    private static final double FRIEND = 80;
    private static final Companions.Larder PLENTY = (p, meals) -> meals, NOTHING = (p, meals) -> 0;
    private final CompanionTuning tuning = CompanionTuning.defaults();
    private final Random random = new Random(1);

    /** Anna and Bernat are of the village. */
    private Companions band() {
        Companions c = new Companions(tuning, random);
        assertTrue(c.reachedTheTop(ANNA, FRIEND) && c.reachedTheTop(BERNAT, FRIEND));
        return c;
    }

    private List<Event> days(Companions c, int n) {
        List<Event> all = new java.util.ArrayList<>();
        for (int i = 0; i < n; i++) all.addAll(c.nextDay(PLENTY, random));
        return all;
    }

    private static Warrior warrior(Companions c, UUID id) { return c.warriors().stream().filter(w -> w.id().equals(id)).findFirst().orElseThrow(); }

    @Test
    void onlyWithWhoIsOfTheVillage() {
        Companions c = new Companions(tuning, random);
        assertEquals(Refusal.NOT_OF_THE_VILLAGE, c.wouldCome(ANNA, 100, 1, 0));
        assertFalse(c.mayTry(ANNA, tuning.trialTrust() - 1) || c.reachedTheTop(ANNA, tuning.trialTrust() - 1), "the chief does not let them yet");
        assertTrue(c.reachedTheTop(ANNA, tuning.trialTrust()));
        assertFalse(c.reachedTheTop(ANNA, 100), "once is enough");
        assertEquals(Refusal.NONE, c.wouldCome(ANNA, tuning.callTrust(), 1, 0));
        assertEquals(Refusal.LITTLE_TRUST, c.wouldCome(ANNA, tuning.callTrust() - 1, 1, 0));
        assertTrue(c.isKin(ANNA), "of the village all the same");
    }

    @Test
    void upToFourAndEachOfAPairCounts() {
        Companions c = band();
        assertEquals(Refusal.TOO_MANY, c.wouldCome(ANNA, FRIEND, 3, 1));
        assertThrows(IllegalArgumentException.class, () -> c.wouldCome(ANNA, FRIEND, 0, 0));
        Party p = c.call(ANNA, FRIEND, 2, 1).orElseThrow();
        assertEquals(4, p.warriors().size());
        assertEquals(Party.Order.FOLLOW, p.order());
        Warrior bearer = p.warriors().stream().map(id -> warrior(c, id)).filter(w -> w.kind() == Warrior.Kind.BEARER).findFirst().orElseThrow();
        assertTrue(p.warriors().contains(bearer.mate()) && warrior(c, bearer.mate()).kind() == Warrior.Kind.THROWER);
        assertEquals(Refusal.ALREADY_OUT, c.wouldCome(ANNA, FRIEND, 1, 0));
        assertEquals(Refusal.TIRED, c.wouldCome(BERNAT, FRIEND, 3, 0), "two lancers are left");
        assertTrue(c.call(BERNAT, FRIEND, 2, 1).orElseThrow().warriors().stream().noneMatch(p.warriors()::contains));
    }

    @Test
    void theyDoAsTheyAreToldButNotAgainstNeighbours() {
        Companions c = band();
        assertFalse(c.order(ANNA, Party.Order.WAIT), "nobody is with her");
        c.call(ANNA, FRIEND, 1, 0);
        assertTrue(c.order(ANNA, Party.Order.WAIT));
        assertEquals(Party.Order.WAIT, c.party(ANNA).orElseThrow().order());
        for (Target t : List.of(Target.VILLAGER, Target.GOLEM, Target.PLAYER, Target.TRIBE)) assertFalse(c.attack(ANNA, ZOMBIE, t), t.name());
        assertEquals(Party.Order.WAIT, c.party(ANNA).orElseThrow().order(), "as if nothing had been said");
        assertTrue(c.attack(ANNA, ZOMBIE, Target.MONSTER));
        assertEquals(ZOMBIE, c.party(ANNA).orElseThrow().target());
        c.targetGone(BERNAT);
        assertEquals(Party.Order.ATTACK, c.party(ANNA).orElseThrow().order());
        c.targetGone(ZOMBIE);
        assertEquals(Party.Order.FOLLOW, c.party(ANNA).orElseThrow().order());
        assertThrows(IllegalArgumentException.class, () -> c.order(ANNA, Party.Order.ATTACK));
    }

    @Test
    void aDayAtHomeForEachDayOut() {
        for (int out = 1; out <= 4; out++) {
            Companions c = band();
            var who = c.call(ANNA, FRIEND, 1, 0).orElseThrow().warriors();
            days(c, out - 1);
            assertEquals(who, c.home(ANNA));
            assertTrue(c.home(ANNA).isEmpty() && c.party(ANNA).isEmpty());
            for (int i = 0; i < out; i++) {
                days(c, 1);
                assertEquals(Refusal.TIRED, c.wouldCome(ANNA, FRIEND, 1, 0), out + " out, " + (i + 1) + " at home: nor the others");
                assertEquals(tuning.lancers() - 1, c.lancersReady());
            }
            assertEquals(Refusal.NONE, c.wouldCome(BERNAT, FRIEND, 1, 0), "with somebody else, yes");
            days(c, 1);
            assertEquals(Refusal.NONE, c.wouldCome(ANNA, FRIEND, 1, 0));
            assertEquals(tuning.lancers(), c.lancersReady());
        }
    }

    @Test
    void theyEatOfWhatOneCarriesOrGoHome() {
        Companions c = band();
        c.call(ANNA, FRIEND, 2, 1);
        double[] asked = {0};
        assertTrue(c.nextDay((p, meals) -> asked[0] = meals, random).isEmpty());
        assertEquals(4 * tuning.mealsADay(), asked[0]);
        List<Event> first = c.nextDay(NOTHING, random);
        assertTrue(first.size() == 1 && first.get(0).kind() == Event.Kind.HUNGRY && first.get(0).trust() == tuning.hungry());
        assertTrue(c.nextDay(PLENTY, random).isEmpty());
        assertEquals(0, c.party(ANNA).orElseThrow().hungry(), "fed again, forgotten");
        c.nextDay(NOTHING, random);
        List<Event> last = c.nextDay((p, meals) -> meals - 1, random);
        assertTrue(last.get(0).kind() == Event.Kind.WENT_HOME_HUNGRY && last.get(0).trust() < 0 && last.get(0).player().equals(ANNA));
        assertTrue(c.party(ANNA).isEmpty() && c.wouldCome(ANNA, FRIEND, 1, 0) == Refusal.TIRED);
    }

    @Test
    void ifWhoCarriesFallsTheSmallOneGoesOnOnFoot() {
        Companions c = band();
        Party p = c.call(ANNA, FRIEND, 0, 1).orElseThrow();
        Warrior bearer = warrior(c, p.warriors().get(0));
        Event e = c.died(bearer.id()).orElseThrow();
        assertTrue(e.kind() == Event.Kind.DIED && e.player().equals(ANNA) && e.trust() == tuning.death());
        assertEquals(List.of(bearer.mate()), c.party(ANNA).orElseThrow().warriors());
        assertEquals(null, warrior(c, bearer.mate()).mate());
        assertTrue(c.died(bearer.id()).isEmpty(), "once");
        c.died(bearer.mate());
        assertTrue(c.party(ANNA).isEmpty(), "nobody is left");
    }

    @Test
    void theVillageMournsAndSomebodyTakesTheirPlace() {
        Companions c = band();
        int all = c.warriors().size();
        Warrior bearer = c.warriors().stream().filter(w -> w.kind() == Warrior.Kind.BEARER).findFirst().orElseThrow();
        Event e = c.died(bearer.id()).orElseThrow();
        assertTrue(e.player() == null && e.trust() == 0, "at home, it is nobody's fault");
        for (int i = 0; i <= tuning.mourning(); i++) {
            assertTrue(c.isMourning());
            assertEquals(Refusal.MOURNING, c.wouldCome(BERNAT, FRIEND, 1, 0));
            days(c, 1);
        }
        assertEquals(Refusal.NONE, c.wouldCome(BERNAT, FRIEND, 1, 0));
        assertTrue(c.warriors().size() == all - 1 && c.pairsReady() == tuning.pairs() - 1);
        List<Event> later = days(c, tuning.newOne());
        assertTrue(later.size() == 1 && later.get(0).kind() == Event.Kind.NEW_WARRIOR);
        assertTrue(c.warriors().size() == all && c.pairsReady() == tuning.pairs(), "and the small one has somebody to carry them");
    }

    /** Whatever happens, nobody is in two places, pairs are of two, and it is saved whole. */
    @Test
    void atRandomEverythingAddsUp() {
        for (int seed = 0; seed < 20; seed++) {
            Random r = new Random(seed);
            Companions c = band();
            UUID[] players = {ANNA, BERNAT};
            for (int i = 0; i < 400; i++) {
                UUID who = players[r.nextInt(2)];
                switch (r.nextInt(5)) {
                    case 0 -> {
                        int lancers = r.nextInt(3), pairs = r.nextInt(3);
                        if (lancers + pairs == 0) break;
                        boolean yes = c.wouldCome(who, FRIEND, lancers, pairs) == Refusal.NONE;
                        assertEquals(yes, c.call(who, FRIEND, lancers, pairs).isPresent());
                    }
                    case 1 -> c.home(who);
                    case 2 -> { if (r.nextInt(4) == 0 && !c.warriors().isEmpty()) c.died(c.warriors().get(r.nextInt(c.warriors().size())).id()); }
                    default -> c.nextDay(r.nextInt(4) == 0 ? NOTHING : PLENTY, r);
                }
                var out = java.util.stream.Stream.of(players).flatMap(p -> c.party(p).stream()).flatMap(p -> p.warriors().stream()).toList();
                assertEquals(out.size(), out.stream().distinct().count());
                assertTrue(c.warriors().stream().map(Warrior::id).toList().containsAll(out));
                assertTrue(c.warriors().size() <= tuning.lancers() + 2 * tuning.pairs());
                for (Warrior w : c.warriors()) if (w.mate() != null) assertEquals(w.id(), warrior(c, w.mate()).mate());
                assertEquals(c.snapshot(), Companions.restore(tuning, c.snapshot()).snapshot());
            }
        }
    }

    // ---------------------------------------------------------------- a year of it, as in Simulator companions

    @Test
    void whoLooksAfterThemHasThemAndWhoDoesNotDoesNot() {
        var careful = CompanionScenario.average(tuning, Way.WEEKEND, 0.01, true, 364, 40);
        assertTrue(careful.days() > 2.5 && careful.trust() > 75, careful.toString());
        assertTrue(CompanionScenario.average(tuning, Way.ALWAYS, 0, false, 364, 5).days() < 4, "never always");
        assertTrue(CompanionScenario.average(tuning, Way.WEEKEND, 0.1, true, 364, 40).days() < careful.days() / 2, "sent to die");
        assertTrue(CompanionScenario.average(tuning, Way.STARVES, 0, true, 364, 5).days() < careful.days() / 2, "not fed");
    }
}
