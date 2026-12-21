package io.github.marcbalastegui.busybusiness.core.life;

import io.github.marcbalastegui.busybusiness.core.econ.Catalog;
import io.github.marcbalastegui.busybusiness.core.econ.DefaultCatalog;
import io.github.marcbalastegui.busybusiness.core.econ.Money;
import io.github.marcbalastegui.busybusiness.core.econ.Tuning;
import io.github.marcbalastegui.busybusiness.core.sim.LifeScenario;
import io.github.marcbalastegui.busybusiness.core.village.Village;
import io.github.marcbalastegui.busybusiness.core.village.Villager;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/** A village that lives on its own (DESIGN.md 6). */
class VillageLifeTest {
    private final Catalog catalog = DefaultCatalog.create();
    private final LifeTuning tuning = LifeTuning.defaults();
    private final Random random = new Random(5);
    private final List<LifeEvent> events = new ArrayList<>();
    private Village village;
    private VillageLife life;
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
    }

    private VillageLife life(Village v) {
        return new VillageLife(v, catalog, tuning, Names.PLAINS, null, (id, good) -> 0);
    }

    private void live(int days, boolean playerNear) {
        for (int i = 0; i < days; i++) {
            day++;
            events.addAll(life.morning(day, random));
            events.addAll(life.evening(day, village.simulateDay(random), playerNear, random));
        }
    }

    private long count(LifeEvent.Kind kind) { return events.stream().filter(e -> e.kind() == kind).count(); }

    private void famine() {
        life.setHarvest(0);
        life.setRoads(0);
    }

    @Test
    void everybodyHasANameAndTheStoresDependOnTheSize() {
        for (int[] c : new int[][]{{7, 1}, {12, 2}, {28, 3}}) {
            day = 0;
            village(c[0]);
            live(1, false);
            assertEquals(c[1], life.stores().all().size(), c[0] + " adults");
            assertEquals(c[0], life.people().size());
            assertEquals(c[0], new HashSet<>(life.people().stream().map(Person::given).toList()).size());
            for (LocalStore s : life.stores().all()) {
                Villager keeper = village.villager(s.keeper()).orElseThrow();
                assertTrue(keeper.worksFullTime());
                assertNotEquals(VillageLife.FARMER, keeper.profession().id());
            }
        }
    }

    @Test
    void aVillageWhosePeopleDoNotChangeKeepsThemAllEvenInAFamine() {
        village(12);
        life.setPeopleChange(false);
        famine();
        var before = village.villagers().stream().map(v -> v.id() + v.profession().id()).sorted().toList();
        live(400, true);
        assertEquals(before, village.villagers().stream().map(v -> v.id() + v.profession().id()).sorted().toList());
        assertEquals(12, life.people().size());
    }

    @Test
    void aBabyWhoWasAlreadyThereGetsANameAndAFamily() {
        village(12);
        life.morning(1, random);
        java.util.UUID baby = java.util.UUID.randomUUID();
        Person child = life.takeInChild(baby, random).orElseThrow();
        assertTrue(child.isChild());
        assertFalse(child.name().isBlank());
        assertTrue(life.people().stream().anyMatch(p -> child.isChildOf(p.id()) && p.surname().equals(child.surname())));
        assertTrue(life.takeInChild(baby, random).isEmpty(), "only once");
    }

    @Test
    void theStoresOpenOnceADay() {
        village(12);
        life.morning(1, random);
        LocalStore s = life.stores().all().get(0);
        int stock = s.shop().storedGoods().stream().mapToInt(s.shop()::stockOf).sum();
        long till = s.shop().till();
        assertTrue(stock > 0, "with goods from the first morning");
        assertTrue(life.morning(1, random).isEmpty());
        assertEquals(till, s.shop().till());
        assertEquals(stock, s.shop().storedGoods().stream().mapToInt(s.shop()::stockOf).sum());
    }

    @Test
    void aVillageWithoutAPlayerFeedsItself() {
        village(12);
        live(200, false);
        assertTrue(village.villagers().size() >= 12);
        assertEquals(0, count(LifeEvent.Kind.DIED) + count(LifeEvent.Kind.STORE_BROKE));
        // Only the young leave, for a bed of their own.
        var born = events.stream().filter(e -> e.kind() == LifeEvent.Kind.BORN).map(LifeEvent::who).toList();
        assertTrue(events.stream().filter(e -> e.kind() == LifeEvent.Kind.LEFT).allMatch(e -> born.contains(e.who())));
        assertTrue(born.size() >= 1);
    }

    @Test
    void farFromThePlayerNobodyDiesAndAHandfulHoldsOut() {
        village(12);
        live(5, false);
        famine();
        live(60, false);
        assertEquals(0, count(LifeEvent.Kind.DIED));
        assertTrue(count(LifeEvent.Kind.LEFT) > 0);
        assertTrue(village.villagers().size() >= tuning.holdOut());
        // Still time to save them when the player arrives.
        assertTrue(life.people().stream().allMatch(p -> p.hunger() <= tuning.leaveAt()));
    }

    @Test
    void withThePlayerThereAVillageCanDieButNotAtOnce() {
        village(12);
        live(5, false);
        famine();
        live(tuning.dieAt() - 1, true);
        assertEquals(0, count(LifeEvent.Kind.DIED));
        live(40, true);
        assertTrue(count(LifeEvent.Kind.DIED) > 0);
        assertEquals(0, village.villagers().size());
    }

    @Test
    void itComesBackAfterADrought() {
        village(12);
        live(20, false);
        famine();
        live(40, false);
        int after = village.villagers().size();
        life.setHarvest(1);
        life.setRoads(1);
        live(250, false);
        assertTrue(village.villagers().size() > after, after + " and then " + village.villagers().size());
        assertTrue(village.shops().stream().anyMatch(s -> s.covers(DefaultCatalog.FOOD)));
    }

    @Test
    void thePartnerInheritsTheStoreAndWithoutFamilyItIsSold() {
        village(12);
        live(10, false);
        LocalStore food = life.stores().all().get(0);
        Person keeper = life.person(food.keeper()).orElseThrow();
        Person heir = life.people().stream().filter(p -> life.stores().of(p.id()).isEmpty()).findFirst().orElseThrow();
        if (keeper.partner != null) life.person(keeper.partner).orElseThrow().partner = null;
        if (heir.partner != null) life.person(heir.partner).orElseThrow().partner = null;
        keeper.partner = heir.id();
        heir.partner = keeper.id();

        village.removeVillager(keeper.id()); // a zombie, say
        live(1, false);
        assertEquals(heir.id(), food.keeper());
        assertEquals(1, count(LifeEvent.Kind.STORE_INHERITED));

        village.removeVillager(heir.id());
        live(1, false);
        assertTrue(food.isForSale());
        assertFalse(food.shop().isOpenForBusiness());
        live(tuning.auctionDays(), false);
        assertEquals(1, count(LifeEvent.Kind.STORE_SOLD));
        assertTrue(village.villager(food.keeper()).isPresent());
        assertTrue(food.shop().isOpenForBusiness());
    }

    @Test
    void childrenTakeASurnameFromTheirParentsAndGrowUp() {
        village(12);
        live(150, false);
        LifeEvent grown = events.stream().filter(e -> e.kind() == LifeEvent.Kind.GREW_UP).findFirst().orElseThrow();
        Person child = life.person(grown.who()).orElseThrow();
        assertTrue(village.villager(child.id()).isPresent());
        assertTrue(List.of(child.parentA, child.parentB).stream()
                .anyMatch(p -> life.person(p).map(x -> x.surname().equals(child.surname())).orElse(false)));
    }

    @Test
    void theyAgeOnlyWithThePlayerAroundAndTheYoungTakeOver() {
        village(12);
        live(400, false);
        assertEquals(0, count(LifeEvent.Kind.DIED_OF_OLD_AGE));
        live(1200, true);
        assertTrue(count(LifeEvent.Kind.DIED_OF_OLD_AGE) >= 12);
        assertTrue(village.villagers().size() >= 8, "left: " + village.villagers().size());
        assertTrue(life.people().stream().allMatch(p -> p.age() < tuning.maxLifespan()));
    }

    @Test
    void thoseWhoKeepTheOfficesNeitherAgeNorLeaveNorDie() {
        village(12);
        UUID clerk = village.villagers().get(0).id();
        life.setSteady(clerk::equals);
        live(5, false);
        famine();
        live(60, true);
        assertTrue(count(LifeEvent.Kind.DIED) > 0);
        assertTrue(village.villager(clerk).isPresent());
        assertTrue(events.stream().noneMatch(e -> clerk.equals(e.who()) && (e.kind() == LifeEvent.Kind.LEFT
                || e.kind() == LifeEvent.Kind.DIED || e.kind() == LifeEvent.Kind.DIED_OF_OLD_AGE)));
        int age = life.person(clerk).orElseThrow().age();
        life.setHarvest(1);
        life.setRoads(1);
        live(400, true);
        assertEquals(age, life.person(clerk).orElseThrow().age());
    }

    @Test
    void aChildLostInTheWorldIsLetGoOf() {
        village(12);
        for (int i = 0; i < 300 && life.children() == 0; i++) live(1, false);
        Person child = life.people().stream().filter(Person::isChild).findFirst().orElseThrow();
        assertTrue(child.childDaysLeft() > 0);
        life.forgetChild(child.id());
        assertTrue(life.person(child.id()).isEmpty());
        UUID adult = village.villagers().get(0).id();
        life.forgetChild(adult); // only children: a grown-up goes with the count
        assertTrue(life.person(adult).isPresent());
    }

    @Test
    void childrenSleepWithTheirParentsAndLeaveIfThereIsNoBedWhenTheyGrowUp() {
        village(12);
        life.setBeds(9); // as in most Minecraft villages: more people than beds
        live(150, false);
        assertTrue(count(LifeEvent.Kind.BORN) > 0);
        assertTrue(count(LifeEvent.Kind.GREW_UP) > 0);
        assertTrue(life.sleepers() <= 12, "no more grown-ups than there were: " + life.sleepers());
        assertEquals(0, count(LifeEvent.Kind.EXODUS));
    }

    @Test
    void whoGrowsUpStaysIfThereIsABed() {
        village(12);
        life.setBeds(30);
        live(150, false);
        assertTrue(life.sleepers() > 12);
    }

    @Test
    void savedAndLoadedItGoesOnTheSame() {
        village(18);
        live(40, false);
        Village copy = Village.restore(village.snapshot(), catalog, Tuning.defaults());
        VillageLife copyLife = life(copy);
        copyLife.setBeds(22);
        copyLife.restore(life.snapshot());
        assertEquals(life.snapshot(), copyLife.snapshot());
        Random a = new Random(9), b = new Random(9);
        for (int d = day + 1; d <= day + 30; d++) {
            life.morning(d, a);
            copyLife.morning(d, b);
            life.evening(d, village.simulateDay(a), false, a);
            copyLife.evening(d, copy.simulateDay(b), false, b);
        }
        assertEquals(village.snapshot(), copy.snapshot());
        assertEquals(life.snapshot(), copyLife.snapshot());
    }
}
