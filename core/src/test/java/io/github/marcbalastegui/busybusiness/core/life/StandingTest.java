package io.github.marcbalastegui.busybusiness.core.life;

import io.github.marcbalastegui.busybusiness.core.econ.Catalog;
import io.github.marcbalastegui.busybusiness.core.econ.DefaultCatalog;
import io.github.marcbalastegui.busybusiness.core.econ.Money;
import io.github.marcbalastegui.busybusiness.core.econ.Tuning;
import io.github.marcbalastegui.busybusiness.core.sim.LifeScenario;
import io.github.marcbalastegui.busybusiness.core.village.Village;
import io.github.marcbalastegui.busybusiness.core.village.Villager;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;
import java.util.Random;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/** The player as a neighbour (DESIGN.md 6): fame, the letter, errands and rumours. */
class StandingTest {
    private final Catalog catalog = DefaultCatalog.create();
    private final StandingTuning tuning = StandingTuning.defaults();
    private final Random random = new Random(11);
    private final UUID player = new UUID(1, 1);
    private Village village;
    private VillageLife life;
    private Standing standing;
    private int day;

    private void village(int adults) {
        village = new Village("test", catalog, Tuning.defaults());
        LifeScenario.villageOf(adults).forEach((trade, n) -> {
            for (int i = 0; i < n; i++) {
                village.addVillager(new Villager(new UUID(random.nextLong(), random.nextLong()),
                        catalog.profession(trade).orElseThrow(), Money.emeralds(5), random));
            }
        });
        life = life(village);
        life.setBeds(adults + 4);
        life.setPeopleChange(false);
        standing = life.standing();
        live(1);
    }

    private VillageLife life(Village v) {
        return new VillageLife(v, catalog, LifeTuning.defaults(), Names.PLAINS, null, (id, good) -> 0);
    }

    private void live(int days) {
        for (int i = 0; i < days; i++) {
            day++;
            life.morning(day, random);
            life.evening(day, village.simulateDay(random), true, random);
        }
    }

    private List<UUID> adults() { return life.people().stream().filter(p -> !p.isChild()).map(Person::id).toList(); }

    private LocalStore aStore() { return life.stores().all().get(0); }

    @Test
    void aStrangerNobodyKnowsHasNoFame() {
        village(12);
        assertEquals(0, standing.fame(player));
        assertEquals(Standing.Level.STRANGER, standing.level(player));
        assertTrue(standing.askForLetter(day, player).isEmpty());
    }

    @Test
    void theFameIsWhatTheGrownUpsThinkOnAverage() {
        village(10);
        List<UUID> adults = adults();
        standing.touch(player, adults.get(0), 50);
        standing.touch(player, adults.get(1), -10);
        assertEquals(40.0 / adults.size(), standing.fame(player), 1e-9);
        standing.touch(player, adults.get(0), 500);
        assertEquals(100, standing.opinion(player, adults.get(0)));
    }

    @Test
    void withFameEnoughTheMayorGivesTheLetterAndTakesItBackIfItFalls() {
        village(10);
        for (UUID a : adults()) standing.touch(player, a, 30);
        assertEquals(Optional.of(Standing.Level.NEIGHBOUR), standing.askForLetter(day, player));
        assertTrue(standing.askForLetter(day, player).isEmpty(), "30 is not enough to be honoured");
        for (UUID a : adults()) standing.touch(player, a, 30);
        assertEquals(Optional.of(Standing.Level.HONOURED), standing.askForLetter(day, player));
        for (UUID a : adults()) standing.touch(player, a, -45);
        live(1);
        assertEquals(Standing.Level.NEIGHBOUR, standing.level(player), "below 25 the honour goes");
        for (UUID a : adults()) standing.touch(player, a, -10);
        live(1);
        assertEquals(Standing.Level.STRANGER, standing.level(player), "and below 10, the letter");
        assertTrue(standing.takeNotes().stream().filter(n -> n.kind() == Standing.Note.Kind.LETTER_TAKEN_BACK).count() >= 2);
    }

    @Test
    void whoHadLandBeforeStaysANeighbour() {
        village(10);
        standing.hadLandBefore(player);
        assertEquals(Standing.Level.NEIGHBOUR, standing.level(player));
        for (UUID a : adults()) standing.touch(player, a, -50);
        live(1);
        assertEquals(Standing.Level.NEIGHBOUR, standing.level(player));
    }

    @Test
    void opinionsFadeSlowly() {
        village(10);
        UUID a = adults().get(0);
        standing.touch(player, a, 50);
        live(10);
        assertEquals(50 * Math.pow(1 - tuning.forget(), 10), standing.opinion(player, a), 0.5);
    }

    @Test
    void whatSomebodySawGoesRoundTheVillageAndThenStops() {
        village(16);
        UUID witness = adults().get(0);
        standing.deed(day, player, List.of(witness), 20);
        assertEquals(20, standing.opinion(player, witness));
        live(1);
        long heard = adults().stream().filter(a -> standing.opinion(player, a) > 0).count();
        assertEquals(1 + tuning.tellEach(), heard, "the witness tells two the first night");
        live(3);
        long later = adults().stream().filter(a -> standing.opinion(player, a) > 0).count();
        assertTrue(later > heard, "and those tell others: " + later);
        for (UUID a : adults()) {
            if (!a.equals(witness)) assertTrue(standing.opinion(player, a) <= 10.01, "who hears it feels half");
        }
        live(tuning.rumourDays());
        double before = standing.fame(player);
        live(1);
        assertTrue(standing.fame(player) <= before, "a rumour a week old goes no further");
    }

    @Test
    void whatIsHeardGoesNoFurtherThanTheCap() {
        village(12);
        UUID witness = adults().get(0);
        for (int i = 0; i < 10; i++) {
            standing.deed(day, player, List.of(witness), 60);
            live(1);
        }
        assertEquals(100, standing.opinion(player, witness), 5);
        for (UUID a : adults()) {
            if (!a.equals(witness)) assertTrue(standing.opinion(player, a) <= tuning.hearsayCap() + 1e-9, "heard, not seen");
        }
        assertTrue(standing.fame(player) > 20, "but all of them have heard");
    }

    @Test
    void aFairShopMakesItsOwnerWellThoughtOf() {
        village(12);
        UUID shop = new UUID(3, 3);
        UUID customer = village.villagers().get(0).id();
        village.villagers().get(0).setOpinion(shop, 40);
        standing.shopKept(player, shop);
        assertEquals(40 * tuning.shopShare(), standing.opinion(player, customer), 1e-9);
        assertEquals(0, standing.opinion(player, village.villagers().get(1).id()), "who never went there");
        // Kept up night after night, against what is forgotten, it settles at what they think of the shop.
        double x = 0;
        for (int i = 0; i < 2000; i++) x = (x + 40 * tuning.shopShare()) * (1 - tuning.forget());
        assertEquals(40, x, 1);
    }

    @Test
    void errandsArePaidInWholeEmeralds() {
        village(12);
        // Goods brought are paid in whole emeralds (a parcel, with a tip).
        Standing.Errand e = standing.offerOf(day, aStore().id()).orElseThrow();
        for (int i = 0; i < 30 && e.kind() != Standing.ErrandKind.BRING; i++) {
            live(1);
            e = standing.offerOf(day, aStore().id()).orElseThrow();
        }
        assertEquals(Standing.ErrandKind.BRING, e.kind());
        assertEquals(0, e.pay() % Money.SCALE);
        assertTrue(e.pay() > 0);
    }

    @Test
    void aKeeperOffersTheSameErrandUntilItIsTaken() {
        village(12);
        LocalStore s = aStore();
        Optional<Standing.Errand> e = standing.offerOf(day, s.id());
        assertTrue(e.isPresent());
        assertSame(e.get(), standing.offerOf(day, s.id()).orElseThrow());
        assertEquals(s.keeper(), e.get().keeper());
        if (e.get().kind() == Standing.ErrandKind.BRING) {
            assertTrue(s.shop().sells(e.get().good()));
            assertTrue(e.get().units() > 0);
        } else {
            assertNotEquals(s.keeper(), e.get().recipient());
        }
    }

    @Test
    void anErrandDonePaysAndTheKeeperThinksBetterOfThePlayer() {
        village(12);
        LocalStore s = aStore();
        Standing.Errand e = standing.offerOf(day, s.id()).orElseThrow();
        long till = s.shop().till();
        assertTrue(standing.take(day, player, e.id()));
        assertFalse(standing.take(day, player, e.id()), "one at a time");
        assertTrue(standing.offerOf(day, s.id()).isEmpty(), "nothing more while it is under way");
        int stock = e.good() == null ? 0 : s.shop().stockOf(e.good());
        long paid = standing.done(day, player).orElseThrow();
        assertEquals(e.pay(), paid);
        assertEquals(till - paid, s.shop().till());
        if (e.good() != null) assertEquals(stock + e.units(), s.shop().stockOf(e.good()));
        assertEquals(tuning.errandDone(), standing.opinion(player, s.keeper()));
        if (e.recipient() != null) assertEquals(tuning.parcelReceived(), standing.opinion(player, e.recipient()));
        assertTrue(standing.errandOf(player).isEmpty());
    }

    /** Marc's first test (17 Dec): the same errand again for the same person, paid 0. */
    @Test
    void anErrandDoneIsNotOfferedAgainAndIsPaidEvenIfTheTillEmptiesMeanwhile() {
        village(12);
        LocalStore s = aStore();
        Standing.Errand e = standing.offerOf(day, s.id()).orElseThrow();
        assertTrue(standing.take(day, player, e.id()));
        s.shop().takeFromTill(s.shop().till()); // the keeper spends all that was left
        assertEquals(e.pay(), standing.done(day, player).orElseThrow(), "what was set aside is paid");
        s.shop().addToTill(Money.emeralds(100));
        java.util.Set<java.util.UUID> seen = new java.util.HashSet<>(java.util.Set.of(e.id()));
        for (int i = 1; i < Standing.ERRANDS_A_DAY; i++) {
            Standing.Errand more = standing.offerOf(day, s.id()).orElseThrow();
            assertTrue(seen.add(more.id()), "another one, not the same again");
            assertTrue(more.pay() >= Money.emeralds(1) && more.pay() % Money.SCALE == 0, "paid in whole emeralds");
            assertTrue(standing.take(day, player, more.id()));
            assertEquals(more.pay(), standing.done(day, player).orElseThrow());
        }
        assertTrue(standing.offerOf(day, s.id()).isEmpty(), "enough for today");
        live(1);
        s.shop().addToTill(Money.emeralds(50));
        Standing.Errand next = standing.offerOf(day, s.id()).orElseThrow();
        assertNotEquals(e.id(), next.id(), "a new day, a new errand");
    }

    @Test
    void anErrandGivenUpGivesTheMoneyBackToTheTill() {
        village(12);
        LocalStore s = aStore();
        Standing.Errand e = standing.offerOf(day, s.id()).orElseThrow();
        long till = s.shop().till();
        standing.take(day, player, e.id());
        assertEquals(till - e.pay(), s.shop().till());
        standing.giveUp(day, player);
        assertEquals(till, s.shop().till());
    }

    @Test
    void anErrandNotDoneInTimeAnnoysTheKeeper() {
        village(12);
        LocalStore s = aStore();
        Standing.Errand e = standing.offerOf(day + 1, s.id()).orElseThrow();
        live(1);
        assertTrue(standing.take(day, player, e.id()));
        live(tuning.errandDays() - 1);
        assertEquals(tuning.errandFailed(), standing.opinion(player, s.keeper()), 0.5);
        assertTrue(standing.errandOf(player).isEmpty());
        assertTrue(standing.takeNotes().stream().anyMatch(n -> n.kind() == Standing.Note.Kind.ERRAND_FAILED));
    }

    @Test
    void aLetterGrantedIsNotTakenBackThatNight() {
        village(12);
        standing.grant(day, player, Standing.Level.HONOURED);
        assertEquals(Standing.Level.HONOURED, standing.level(player));
        assertTrue(standing.fame(player) >= tuning.honouredAt());
        live(3);
        assertEquals(Standing.Level.HONOURED, standing.level(player));
    }

    @Test
    void savedAndLoadedItIsTheSame() {
        village(12);
        standing.deed(day, player, adults().subList(0, 2), 15);
        standing.askForLetter(day, player);
        standing.hadLandBefore(new UUID(2, 2));
        Standing.Errand e = standing.offerOf(day, aStore().id()).orElseThrow();
        standing.take(day, player, e.id());
        Village copy = Village.restore(village.snapshot(), catalog, Tuning.defaults());
        VillageLife copyLife = life(copy);
        copyLife.restore(life.snapshot());
        assertEquals(life.snapshot(), copyLife.snapshot());
        assertEquals(e.id(), copyLife.standing().errandOf(player).orElseThrow().id());
    }
}
