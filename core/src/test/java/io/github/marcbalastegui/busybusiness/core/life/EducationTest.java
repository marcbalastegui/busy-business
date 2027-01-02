package io.github.marcbalastegui.busybusiness.core.life;

import io.github.marcbalastegui.busybusiness.core.econ.Catalog;
import io.github.marcbalastegui.busybusiness.core.econ.DefaultCatalog;
import io.github.marcbalastegui.busybusiness.core.econ.Money;
import io.github.marcbalastegui.busybusiness.core.econ.Tuning;
import io.github.marcbalastegui.busybusiness.core.region.Estate;
import io.github.marcbalastegui.busybusiness.core.region.Landowners;
import io.github.marcbalastegui.busybusiness.core.region.Region;
import io.github.marcbalastegui.busybusiness.core.region.RegionTuning;
import io.github.marcbalastegui.busybusiness.core.save.LifeState;
import io.github.marcbalastegui.busybusiness.core.village.Village;
import io.github.marcbalastegui.busybusiness.core.village.Villager;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Random;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/** School, library, savings and land (Marc, 31 Dec), and the rich village (2 Jan). */
class EducationTest {
    private final Catalog catalog = DefaultCatalog.create();
    private final Random random = new Random(7);
    private final Village village = new Village("Prueba", catalog, Tuning.defaults());
    private VillageLife life = new VillageLife(village, catalog, LifeTuning.defaults(), Names.PLAINS, null, (id, good) -> 0);

    private UUID add(String trade, double purse) {
        UUID id = new UUID(random.nextLong(), random.nextLong());
        village.addVillager(new Villager(id, catalog.profession(trade).orElseThrow(), Money.emeralds(purse)));
        return id;
    }

    private void farmers(int n) { for (int i = 0; i < n; i++) add("minecraft:farmer", 20); }

    private void live(int from, int to) {
        for (int d = from; d <= to; d++) {
            life.morning(d, random);
            var report = village.simulateDay(random);
            life.evening(d, report, false, random);
        }
    }

    private Person person(UUID id) { return life.person(id).orElseThrow(); }

    @Test
    void aTradeTellsWhatItsPeopleStudied() {
        UUID farmer = add("minecraft:farmer", 5), mason = add("minecraft:mason", 5), cleric = add("minecraft:cleric", 5);
        life.morning(1, random);
        assertEquals(Education.Level.NONE, person(farmer).studies());
        assertEquals(Education.Level.SCHOOL, person(mason).studies());
        assertEquals(Education.Level.LIBRARY, person(cleric).studies());
    }

    @Test
    void childrenLearnAtSchoolOnlyWithATeacherWhoIsPaid() {
        farmers(8);
        life.morning(1, random);
        UUID child = new UUID(1, 1);
        life.takeInChild(child, random);
        life.education().openSchool();
        life.education().evening(true, random);
        assertTrue(life.education().inClass().isEmpty(), "no teacher, no class");
        add(Education.TEACHER, 5);
        long treasury = village.treasury();
        for (int i = 0; i < 7; i++) life.education().evening(true, random);
        assertEquals(Education.Level.NONE, person(child).studies());
        assertTrue(village.treasury() < treasury, "the town hall pays");
        life.education().evening(false, random);
        assertEquals(Education.Level.NONE, person(child).studies(), "no class on a holiday");
        life.education().evening(true, random);
        assertEquals(Education.Level.SCHOOL, person(child).studies());
        village.takeFromTreasury(village.treasury());
        UUID second = new UUID(1, 2);
        life.takeInChild(second, random);
        life.education().evening(true, random);
        assertTrue(life.education().inClass().isEmpty(), "nothing to pay with");
        life.education().donate(new UUID(2, 2), Money.emeralds(5));
        life.education().evening(true, random);
        assertEquals(1, life.education().inClass().size(), "what was given pays it");
        assertEquals(Money.emeralds(4), life.education().fund());
    }

    @Test
    void givingIsNoticedLessAndLess() {
        farmers(4);
        life.morning(1, random);
        UUID player = new UUID(3, 3);
        life.education().donate(player, Money.emeralds(50));
        double first = life.standing().fame(player);
        life.education().donate(player, Money.emeralds(50));
        double second = life.standing().fame(player) - first;
        assertTrue(first > 0 && second > 0 && second < first, first + " and " + second);
    }

    @Test
    void theLibraryIsPaidForAndLeadsToABetterTrade() {
        for (int i = 0; i < 9; i++) add("minecraft:farmer", 0); // with nothing for the library: the places are the shepherd's
        add("minecraft:librarian", 5);
        life.morning(1, random);
        UUID shepherd = add("minecraft:shepherd", 60); // the stores have their keepers already: those do not change trade
        life.morning(2, random);
        life.education().openLibrary();
        for (int i = 0; i < 400 && person(shepherd).studies() != Education.Level.LIBRARY; i++) {
            village.pocket(shepherd, Money.emeralds(0.5));
            life.education().evening(true, random);
        }
        assertEquals(Education.Level.LIBRARY, person(shepherd).studies());
        for (int i = 0; i < 300 && Education.asks(village.villager(shepherd).orElseThrow().profession().id()) != Education.Level.LIBRARY; i++) life.education().evening(true, random);
        assertEquals(Education.Level.LIBRARY, Education.asks(village.villager(shepherd).orElseThrow().profession().id()), "to what pays best");
    }

    @Test
    void whoFoundsTheLibraryGetsHalfOfItsFees() {
        for (int i = 0; i < 4; i++) add("minecraft:farmer", 20);
        add("minecraft:librarian", 5);
        life.morning(1, random);
        UUID player = new UUID(6, 6);
        assertTrue(life.education().foundLibrary(player));
        assertFalse(life.education().foundLibrary(new UUID(7, 7)), "there is one already");
        life.education().evening(true, random);
        int readers = life.education().reading().size();
        assertTrue(readers > 0);
        long fees = readers * life.education().tuning().fee();
        assertEquals(fees / 2, life.education().earned());
        assertEquals(fees / 2, life.education().fund());
        assertEquals(fees / 2, life.education().collectEarnings());
        assertEquals(0, life.education().earned());
        assertEquals(player, life.education().founder().orElseThrow());
    }

    @Test
    void theFieldsAreNotLeftEmpty() {
        farmers(3);
        for (int i = 0; i < 15; i++) add("minecraft:mason", 10);
        add("minecraft:librarian", 5);
        life.morning(1, random);
        life.people().forEach(p -> p.studies = Education.Level.LIBRARY);
        life.education().openLibrary();
        for (int i = 0; i < 500; i++) life.education().evening(true, random);
        assertEquals(3, village.villagers().stream().filter(v -> v.profession().id().equals("minecraft:farmer")).count());
    }

    @Test
    void aNeighbourWithSavingsBuysTheEstateAfterThePlayerHadTimeAndItGoesToTheirs() {
        farmers(4);
        UUID cleric = add("minecraft:cleric", 10), other = add("minecraft:mason", 10);
        life.morning(1, random);
        life.education().openLibrary();
        person(cleric).savings = Money.emeralds(300);
        person(cleric).partner = other;
        person(other).partner = cleric;
        Region region = new Region(RegionTuning.defaults());
        region.join("v", "Aldea", 0, 0, life);
        Estate sale = forSale(), rest = forSale();
        int since = sale.forSaleSince();
        Landowners.day(region, List.of(sale, rest), since + Landowners.FIRST_REFUSAL - 1);
        assertTrue(sale.neighbour().isEmpty(), "the player goes first");
        Landowners.day(region, List.of(sale, rest), since + Landowners.FIRST_REFUSAL);
        assertEquals(cleric, sale.neighbour().orElseThrow());
        assertEquals(person(cleric).name(), sale.owner());
        assertEquals(Money.emeralds(300) - sale.price(), person(cleric).savings());
        assertFalse(sale.buy(new UUID(9, 9)), "it is not for sale any more");
        assertTrue(rest.neighbour().isEmpty(), "half of them at most");
        Landowners.day(region, List.of(sale, rest), since + 40); // and it is known who comes after
        Estate back = Estate.restore(Estate.Tuning.defaults(), sale.snapshot());
        assertEquals(back.snapshot(), sale.snapshot());
        village.removeVillager(cleric);
        live(2, 2);
        Landowners.day(region, List.of(sale, rest), since + 41);
        assertEquals(other, sale.neighbour().orElseThrow());
        village.removeVillager(other);
        live(3, 3);
        Landowners.day(region, List.of(sale, rest), since + 42);
        assertTrue(sale.forSale() && sale.neighbour().isEmpty(), "nobody left");
    }

    private Estate forSale() {
        for (int seed = 0; ; seed++) {
            Estate e = Estate.found(Estate.Tuning.defaults(), "e" + seed, Estate.Kind.CATTLE, 100, 0, Names.PLAINS, seed, 0);
            if (e.forSale()) return e;
        }
    }

    @Test
    void itIsSavedAndAWorldFromBeforeStartsWithWhatEachTradeAsks() {
        farmers(4);
        UUID cleric = add("minecraft:cleric", 30);
        life.morning(1, random);
        life.education().openSchool();
        life.education().openLibrary();
        life.education().donate(new UUID(4, 4), Money.emeralds(7));
        person(cleric).savings = 1234;
        LifeState s = life.snapshot();
        VillageLife back = new VillageLife(Village.restore(village.snapshot(), catalog, Tuning.defaults()), catalog, LifeTuning.defaults(), Names.PLAINS, null, (id, good) -> 0);
        back.restore(s);
        assertEquals(s, back.snapshot());
        assertEquals(1234, back.person(cleric).orElseThrow().savings());
        var old = s.people().stream().map(p -> new LifeState.PersonState(p.id(), p.given(), p.surname(), p.parentA(), p.parentB(), p.partner(),
                p.childDays(), p.age(), p.lifespan(), p.hunger(), p.calmDays(), p.ill(), p.wounded())).toList();
        VillageLife before = new VillageLife(Village.restore(village.snapshot(), catalog, Tuning.defaults()), catalog, LifeTuning.defaults(), Names.PLAINS, null, (id, good) -> 0);
        before.restore(new LifeState(s.culture(), s.started(), s.lastMorning(), s.emptyFields(), old, s.stores(), s.underWay(), s.gaps(), s.standing(),
                s.marketWeekday(), s.hardTimes(), s.graves(), s.chronicle(), s.calendarOffset(), s.justice(), s.government(), s.fearUntil(), s.occupied(),
                s.assaultDay(), s.assaultFrom(), s.size(), s.spouses(), s.vagrants(), s.traditions(), s.hospital()));
        assertFalse(before.education().hasSchool());
        assertEquals(Education.Level.LIBRARY, before.person(cleric).orElseThrow().studies());
    }

    @Test
    void inARichVillageMostOwnAndNobodyFarms() {
        life = new VillageLife(village, catalog, LifeTuning.defaults(), "rich", null, (id, good) -> 0);
        life.setGentry(true);
        life.setBeds(26);
        farmers(5);
        for (String t : List.of("leatherworker", "shepherd", "fisherman", "butcher", "mason", "none")) for (int i = 0; i < 3; i++) add("minecraft:" + t, 5);
        int hungry = 0;
        for (int d = 1; d <= 365; d++) {
            life.morning(d, random);
            hungry += village.simulateDay(random).hungry();
            life.evening(d, new io.github.marcbalastegui.busybusiness.core.village.VillageDayReport(d, java.util.Map.of(), java.util.Map.of(), java.util.Map.of(), 0, 0), true, random);
        }
        life.morning(366, random);
        assertTrue(village.villagers().size() >= 15, "it does not empty: " + village.villagers().size());
        assertTrue(village.villagers().stream().allMatch(v -> VillageLife.suitsGentry(v.profession().id())), "no humble trades");
        long owners = village.villagers().stream().filter(v -> v.profession().id().equals(DefaultCatalog.PROPRIETOR)).count();
        assertTrue(owners * 2 > village.villagers().size(), "most of them own: " + owners);
        assertTrue(hungry < 365, "and they eat: " + hungry);
        for (String s : DefaultCatalog.SERVANTS) assertTrue(village.villagers().stream().anyMatch(v -> v.profession().id().equals(s)), "somebody serves: " + s);
    }
}
