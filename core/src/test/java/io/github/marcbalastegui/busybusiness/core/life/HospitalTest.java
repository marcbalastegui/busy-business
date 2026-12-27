package io.github.marcbalastegui.busybusiness.core.life;

import io.github.marcbalastegui.busybusiness.core.econ.Catalog;
import io.github.marcbalastegui.busybusiness.core.econ.DefaultCatalog;
import io.github.marcbalastegui.busybusiness.core.econ.Money;
import io.github.marcbalastegui.busybusiness.core.econ.Tuning;
import io.github.marcbalastegui.busybusiness.core.save.LifeState;
import io.github.marcbalastegui.busybusiness.core.shop.Shop;
import io.github.marcbalastegui.busybusiness.core.sim.LifeScenario;
import io.github.marcbalastegui.busybusiness.core.village.Village;
import io.github.marcbalastegui.busybusiness.core.village.Villager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Random;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/** The hospital (Marc, 27 Dec): the wounded, the hungry and who supplies it. */
class HospitalTest {
    private final Catalog catalog = DefaultCatalog.create();
    private final Random random = new Random(5);
    private final UUID player = new UUID(1, 1);
    private Village village;
    private VillageLife life;
    private int day;

    @BeforeEach
    void town() {
        village = new Village("test", catalog, Tuning.defaults());
        LifeScenario.villageOf(20).forEach((trade, n) -> {
            for (int i = 0; i < n; i++) {
                village.addVillager(new Villager(new UUID(random.nextLong(), random.nextLong()), catalog.profession(trade).orElseThrow(), Money.emeralds(5), random));
            }
        });
        life = life(village);
        life.setBeds(30);
        live(1);
    }

    private VillageLife life(Village v) {
        VillageLife l = new VillageLife(v, catalog, LifeTuning.defaults(), Names.PLAINS, null, (id, good) -> 0);
        l.setPeopleChange(false);
        return l;
    }

    private void live(int days) {
        for (int i = 0; i < days; i++) {
            day++;
            life.morning(day, random);
            life.evening(day, village.simulateDay(random), false, random);
        }
    }

    private void open(String... staff) {
        life.hospital().open();
        for (String trade : staff) {
            village.villagers().stream().filter(v -> v.employer() == null && !life.hospital().isStaff(v.id()) && !v.profession().id().equals("minecraft:farmer"))
                    .findFirst().ifPresent(v -> village.changeTrade(v.id(), trade));
        }
    }

    /** Somebody with a trade that is not in the hospital. */
    private Person somebody() {
        return life.people().stream().filter(p -> !p.isChild() && !life.hospital().isStaff(p.id()) && !p.isWounded()
                && village.villager(p.id()).filter(v -> v.employer() == null).isPresent()).findFirst().orElseThrow();
    }

    private Shop shop(String sector) {
        Shop s = new Shop("mine", sector);
        s.setStaffed(true);
        village.addShop(s);
        return s;
    }

    @Test
    void theWoundedWorkLessAndHealAtHome() {
        Person p = somebody();
        double before = life.workOf(village.villager(p.id()).orElseThrow());
        life.wound(p.id(), 4);
        life.wound(p.id(), 2); // a lesser one changes nothing
        assertEquals(4, p.woundDays());
        assertEquals(before * 0.5, life.workOf(village.villager(p.id()).orElseThrow()), 1e-9);
        assertFalse(life.hospital().isPatient(p.id()), "there is no hospital");
        live(3);
        assertTrue(p.isWounded());
        live(1);
        assertFalse(p.isWounded());
    }

    @Test
    void inTheHospitalTheyHealInHalfTheTimeAndGoHome() {
        open(Hospital.NURSE);
        Person p = somebody();
        life.wound(p.id(), 8);
        assertTrue(life.hospital().isPatient(p.id()), "at once, if there is a bed");
        live(4);
        assertFalse(p.isWounded());
        assertFalse(life.hospital().isPatient(p.id()));
    }

    @Test
    void withoutAnybodyToLookAfterThemThereAreNoBeds() {
        open();
        assertEquals(0, life.hospital().beds());
        Person p = somebody();
        life.wound(p.id(), 8);
        live(1);
        assertFalse(life.hospital().isPatient(p.id()));
        open(Hospital.NURSE, Hospital.DOCTOR);
        assertEquals(10, life.hospital().beds());
    }

    @Test
    void aRemedyAtHomeHelpsAndIsUsedUp() {
        Person p = somebody();
        village.carryHome(p.id(), DefaultCatalog.BANDAGE, 1);
        life.wound(p.id(), 4);
        live(1);
        assertEquals(2, p.woundDays());
        assertEquals(0, village.villager(p.id()).orElseThrow().atHome(DefaultCatalog.BANDAGE));
    }

    @Test
    void itGivesNoFoodThatNobodySold() {
        open(Hospital.NURSE, Hospital.DOCTOR);
        life.setHarvest(0);
        life.setRoads(0);
        live(60); // nobody leaves or dies in this one
        int given = life.hospital().mealsGiven();
        live(30);
        assertEquals(given, life.hospital().mealsGiven(), "with the shops empty, the larder is too");
        assertTrue(village.treasury() >= life.hospital().tuning().keep());
        assertTrue(life.people().stream().filter(Person::isIll).count() > 5, "hunger is still hunger");
    }

    @Test
    void aSteadyCustomerPaysEachDayWhatWasAgreed() {
        open(Hospital.NURSE, Hospital.DOCTOR, Hospital.APOTHECARY);
        Shop mine = shop(DefaultCatalog.REMEDIES);
        var offers = life.hospital().offers(mine);
        assertEquals(List.of(DefaultCatalog.BANDAGE, DefaultCatalog.SYRUP, DefaultCatalog.OINTMENT), offers.stream().map(Hospital.Offer::good).toList());
        mine.stock(DefaultCatalog.BANDAGE, 20); // not on the price board: it is agreed apart
        long price = offers.get(0).price(), treasury = village.treasury();
        var c = life.hospital().sign(day, player, mine, DefaultCatalog.BANDAGE).orElseThrow();
        assertTrue(life.hospital().sign(day, player, mine, DefaultCatalog.BANDAGE).isEmpty(), "one for each thing");
        double fame = life.standing().fame(player);
        live(1);
        assertEquals(2 * price, mine.till());
        assertEquals(18, mine.stockOf(DefaultCatalog.BANDAGE));
        assertTrue(life.standing().fame(player) > fame);
        assertTrue(life.hospital().takeNotices().stream().anyMatch(n -> n.kind() == Hospital.Notice.Kind.DELIVERED && n.units() == 2 && n.cents() == 2 * price));
        live(13);
        assertEquals(c.lastDay(), day);
        assertTrue(life.hospital().contracts().isEmpty(), "it ended");
        // It never takes more than it is short of.
        assertTrue(mine.stockOf(DefaultCatalog.BANDAGE) > 5);
    }

    @Test
    void whoeverDoesNotBringWhatTheySignedLosesTheContractAndSomeName() {
        open(Hospital.NURSE);
        Shop mine = shop(DefaultCatalog.REMEDIES);
        life.hospital().sign(day, player, mine, DefaultCatalog.SYRUP);
        live(2);
        assertEquals(1, life.hospital().contracts().size());
        live(1);
        assertTrue(life.hospital().contracts().isEmpty());
        assertTrue(life.standing().fame(player) < 0);
        assertTrue(life.hospital().takeNotices().stream().anyMatch(n -> n.kind() == Hospital.Notice.Kind.BROKEN));
    }

    @Test
    void itCollectsFromTheStoreroomWhileTheShopIsOnHolidayButNotWithoutPremises() {
        open(Hospital.NURSE);
        Shop mine = shop(DefaultCatalog.REMEDIES);
        mine.stock(DefaultCatalog.BANDAGE, 20);
        life.hospital().sign(day, player, mine, DefaultCatalog.BANDAGE);
        mine.setClosedForHolidays(true);
        live(1);
        assertEquals(18, mine.stockOf(DefaultCatalog.BANDAGE));
        mine.setPremises(false);
        live(1);
        assertEquals(18, mine.stockOf(DefaultCatalog.BANDAGE));
        assertEquals(1, life.hospital().contracts().get(0).misses());
    }

    @Test
    void theApothecaryMakesRemediesOfWhatTheHospitalBuys() {
        open(Hospital.APOTHECARY);
        Shop mine = shop(DefaultCatalog.MATERIALS);
        mine.stock("minecraft:white_wool", 5);
        mine.setPrice("minecraft:white_wool", catalog.good("minecraft:white_wool").baseValue());
        live(3);
        assertTrue(life.hospital().stockOf(DefaultCatalog.BANDAGE) >= 2);
        assertTrue(life.hospital().stockOf(DefaultCatalog.OINTMENT) >= 1, "from the garden alone");
        assertTrue(mine.till() > 0);
    }

    @Test
    void theHomesBuyRemediesOnlyWhereSomebodySellsThem() {
        live(5);
        assertTrue(village.villagers().stream().allMatch(v -> village.lacks(v.id()).stream().noneMatch(g -> catalog.good(g).sector().equals(DefaultCatalog.REMEDIES))));
        Shop mine = shop(DefaultCatalog.REMEDIES);
        mine.stock(DefaultCatalog.OINTMENT, 40);
        mine.setPrice(DefaultCatalog.OINTMENT, catalog.good(DefaultCatalog.OINTMENT).baseValue());
        live(2);
        int first = 40 - mine.stockOf(DefaultCatalog.OINTMENT);
        assertTrue(first > 5, "one for each home that can afford it: " + first);
        live(20);
        assertTrue(40 - mine.stockOf(DefaultCatalog.OINTMENT) > first, "they use them up");
    }

    @Test
    void itIsSavedAndAWorldFromBeforeHasNone() {
        open(Hospital.NURSE, Hospital.APOTHECARY);
        Shop mine = shop(DefaultCatalog.REMEDIES);
        life.hospital().sign(day, player, mine, DefaultCatalog.SYRUP);
        Person p = somebody();
        life.wound(p.id(), 8);
        live(1);
        LifeState s = life.snapshot();
        VillageLife again = life(village);
        again.restore(s);
        assertEquals(s.hospital(), again.snapshot().hospital());
        assertTrue(again.hospital().isOpen() && again.hospital().isPatient(p.id()));
        assertEquals(p.woundDays(), again.person(p.id()).orElseThrow().woundDays());
        assertEquals(1, again.hospital().contracts().get(0).misses());

        VillageLife old = life(village);
        old.restore(new LifeState(s.culture(), s.started(), s.lastMorning(), s.emptyFields(), s.people(), s.stores(), s.underWay(), s.gaps(),
                s.standing(), s.marketWeekday(), s.hardTimes(), s.graves(), s.chronicle(), s.calendarOffset(), s.justice(), s.government(),
                s.fearUntil(), s.occupied(), s.assaultDay(), s.assaultFrom(), s.size(), s.spouses(), s.vagrants(), s.traditions(), null));
        assertFalse(old.hospital().isOpen());
    }
}
