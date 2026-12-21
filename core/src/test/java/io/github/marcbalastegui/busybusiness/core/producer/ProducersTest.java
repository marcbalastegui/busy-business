package io.github.marcbalastegui.busybusiness.core.producer;

import io.github.marcbalastegui.busybusiness.core.bank.Bank;
import io.github.marcbalastegui.busybusiness.core.bank.BankTuning;
import io.github.marcbalastegui.busybusiness.core.bank.DefaulterRegistry;
import io.github.marcbalastegui.busybusiness.core.bank.Location;
import io.github.marcbalastegui.busybusiness.core.econ.Catalog;
import io.github.marcbalastegui.busybusiness.core.econ.DefaultCatalog;
import io.github.marcbalastegui.busybusiness.core.econ.Money;
import io.github.marcbalastegui.busybusiness.core.econ.Tuning;
import io.github.marcbalastegui.busybusiness.core.shop.Shop;
import io.github.marcbalastegui.busybusiness.core.supply.SupplyContract;
import io.github.marcbalastegui.busybusiness.core.supply.SupplyNotice;
import io.github.marcbalastegui.busybusiness.core.supply.SupplyTuning;
import io.github.marcbalastegui.busybusiness.core.supply.Suppliers;
import io.github.marcbalastegui.busybusiness.core.village.Village;
import io.github.marcbalastegui.busybusiness.core.village.Villager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Producer companies: founding, what they make, contracts, breakdowns and money (DESIGN.md 5). */
class ProducersTest {
    private static final String BREAD = "minecraft:bread";
    private static final String WHEAT = "minecraft:wheat";
    private static final String CARROT = "minecraft:carrot";
    private static final String STONE = "minecraft:cobblestone";

    private final Catalog catalog = DefaultCatalog.create();
    private final UUID buyer = new UUID(1, 1);
    private Village village;
    private Bank bank;
    private Suppliers suppliers;
    private Producers producers;
    private Shop shop;

    @BeforeEach
    void setUp() {
        start(0);
    }

    /** A village of 24 jobless villagers with empty purses, with this chance of breakdowns and no random failures. */
    private void start(double breakdownChance) {
        ProducerTuning d = ProducerTuning.defaults();
        start(new ProducerTuning(d.minWorkers(), d.maxWorkers(), d.bigVillage(), 1, breakdownChance,
                d.breakdownNotice(), d.breakdownDays(), d.outsideInput(), d.discounts(), d.minWeeklyLots(),
                d.commissionFactor(), d.closeAfterEmptyDays(), d.foundingWait()));
    }

    private void start(ProducerTuning tuning) {
        village = new Village("test", catalog, Tuning.defaults());
        for (int i = 0; i < 24; i++) {
            village.addVillager(new Villager(new UUID(2, i), catalog.profession(Village.JOBLESS).orElseThrow(), 0));
        }
        DefaulterRegistry registry = new DefaulterRegistry(BankTuning.defaults().registerBlocksPerDay());
        bank = new Bank(new UUID(9, 9), "Bank", new Location(0, 0), BankTuning.defaults(), registry);
        bank.openAccount(buyer);
        suppliers = new Suppliers(village, catalog, bank, registry, new Location(0, 0), SupplyTuning.defaults());
        producers = new Producers(village, catalog, tuning);
        suppliers.setProducers(producers);
        shop = new Shop("shop", DefaultCatalog.FOOD);
        shop.setSectors(java.util.Set.of(DefaultCatalog.FOOD, DefaultCatalog.MATERIALS, DefaultCatalog.TOOLS));
    }

    private ProducerCompany found(String type) {
        return producers.found(type, 0, new Random(type.hashCode()));
    }

    private SupplyContract sign(ProducerCompany c, String good, double daily) {
        return suppliers.sign(buyer, shop, c.id(), good, daily, 8, 0);
    }

    private List<SupplyNotice> mornings(int from, int to) {
        List<SupplyNotice> all = new ArrayList<>();
        Random random = new Random(1);
        for (int d = from; d <= to; d++) {
            bank.startDay(d);
            all.addAll(suppliers.morning(d, random));
        }
        return all;
    }

    private static long count(List<SupplyNotice> notices, SupplyNotice.Kind kind) {
        return notices.stream().filter(n -> n.kind() == kind).count();
    }

    // ---- holidays

    @Test
    void onAHolidayNobodyDeliversAndNobodyOwesForIt() {
        ProducerCompany farm = found("farm");
        String good = farm.type().outputs().get(0).goodId();
        sign(farm, good, suppliers.minDailyUnits(farm.id(), good));
        producers.setHoliday(d -> d == 3);
        suppliers.setHoliday(d -> d == 3);
        List<SupplyNotice> notices = mornings(1, 5);
        assertEquals(4, count(notices, SupplyNotice.Kind.DELIVERED));
        assertEquals(0, count(notices, SupplyNotice.Kind.DELIVERY_MISSED) + count(notices, SupplyNotice.Kind.DELIVERY_SHORT));
    }

    // ---- founding

    @Test
    void aBigVillageFoundsOneOfEachWithItsJoblessVillagers() {
        assertTrue(producers.canFound("farm"));
        ProducerCompany farm = found("farm");
        assertEquals(4, producers.workers(farm).size());
        assertFalse(producers.canFound("farm"), "only one of each kind");
        assertTrue(producers.canFound("bakery"));
        assertEquals(24, village.villagers().size());
    }

    @Test
    void aSmallVillageOrOneWithoutJoblessCannot() {
        for (int i = 19; i < 24; i++) village.removeVillager(new UUID(2, i));
        assertFalse(producers.canFound("farm"), "19 villagers are too few");
        start(0);
        for (int i = 0; i < 23; i++) village.changeTrade(new UUID(2, i), "minecraft:shepherd");
        assertFalse(producers.canFound("farm"), "only one jobless villager");
    }

    @Test
    void theTownHallFoundsOneAtATimeAsTheVillageGrows() {
        Random random = new Random(3);
        for (int i = 19; i < 24; i++) village.removeVillager(new UUID(2, i));
        assertTrue(producers.nextToFound(30, List.of(), id -> true, random).isEmpty(), "still small");
        start(0);
        assertTrue(producers.nextToFound(30, List.of(), id -> id.getLeastSignificantBits() == 1, random).isEmpty(),
                "only one who can work");
        for (int i = 0; i < 40; i++) {
            assertFalse(producers.nextToFound(30, List.of(), id -> true, random).orElseThrow().equals("bakery"),
                    "no bakery without a farm");
        }
        assertEquals("farm", producers.nextToFound(30, List.of("quarry", "forge"), id -> true, random).orElseThrow(),
                "not one whose building stands already");
        ProducerCompany farm = producers.found("farm", 30, id -> id.getLeastSignificantBits() >= 20, random);
        assertTrue(producers.workers(farm).stream().allMatch(v -> v.id().getLeastSignificantBits() >= 20));
        assertEquals(2, producers.workers(farm).size(), "it leaves two for others to hire");
        int wait = producers.tuning().foundingWait();
        assertTrue(producers.nextToFound(30 + wait - 1, List.of(), id -> true, random).isEmpty(), "too soon for another");
        assertEquals("bakery", producers.nextToFound(30 + wait, List.of("quarry", "forge"), id -> true, random)
                .orElseThrow(), "now there is wheat");
    }

    // ---- what they make

    @Test
    void theBakeryDependsOnTheFarmsWheat() {
        ProducerCompany bakery = found("bakery");
        assertEquals(12, producers.capacity(bakery, BREAD), 1e-9, "without a farm, only 30 % of 40");
        ProducerCompany farm = found("farm");
        assertEquals(64 / 3.0 + 12, producers.capacity(bakery, BREAD), 1e-9);
        sign(farm, WHEAT, 34);
        assertEquals(30 / 3.0 + 12, producers.capacity(bakery, BREAD), 1e-9, "wheat sold to others is not baked");
    }

    @Test
    void theFarmKeepsTheWheatItsBakeryHasPromisedAsBread() {
        ProducerCompany farm = found("farm");
        ProducerCompany bakery = found("bakery");
        sign(bakery, BREAD, 22); // 12 with wheat from outside, 10 with 30 of the farm's
        assertEquals(34, suppliers.freeCapacity(farm.id(), WHEAT), 1e-9);
    }

    @Test
    void theBakeryPaysTheFarmForItsWheat() {
        ProducerCompany farm = found("farm");
        ProducerCompany bakery = found("bakery");
        bank.deposit(buyer, 0, Money.emeralds(500));
        sign(bakery, BREAD, 10);
        mornings(1, 1);
        assertEquals(30 * 6, bakery.owed(), "3 wheat per loaf at 60 % of 0.10");
        mornings(2, 8);
        long farmPurse = village.villager(producers.workers(farm).get(0).id()).orElseThrow().purse();
        long bakerPurse = village.villager(producers.workers(bakery).get(0).id()).orElseThrow().purse();
        assertTrue(farmPurse > 0, "the farm gets paid for the wheat");
        assertTrue(bakerPurse > 0, "and the bakers share the rest");
        assertEquals(30 * 6, bakery.owed(), "only the eighth day is still owed");
    }

    // ---- contracts

    @Test
    void buyingMoreIsCheaper() {
        ProducerCompany farm = found("farm");
        bank.deposit(buyer, 0, Money.emeralds(500));
        long unit = suppliers.wholesalePrice(CARROT);
        SupplyContract few = sign(farm, CARROT, 3);  // 21 a week: 2.6 lots
        SupplyContract many = sign(farm, CARROT, 12); // 84 a week: 10.5 lots
        mornings(1, 7);
        assertEquals(21 * unit, few.bills().get(0).amount());
        assertEquals(Math.round(84 * unit * 0.90), many.bills().get(0).amount());
        assertEquals(0.10, suppliers.discount(farm.id(), CARROT, 12), 1e-9);
    }

    @Test
    void whatItOffersIsWhatIsFreePlusWhatItHasPromised() {
        ProducerCompany farm = found("farm");
        double all = suppliers.offeredCapacity(farm.id(), CARROT);
        assertEquals(suppliers.freeCapacity(farm.id(), CARROT), all, 1e-9);
        sign(farm, CARROT, 12);
        assertEquals(all, suppliers.offeredCapacity(farm.id(), CARROT), 1e-9);
        assertEquals(all - 12, suppliers.freeCapacity(farm.id(), CARROT), 1e-9);
    }

    @Test
    void theDiscountGoesByWhatIsReallyBought() {
        ProducerCompany farm = found("farm");
        bank.deposit(buyer, 0, Money.emeralds(500));
        SupplyContract c = sign(farm, CARROT, 12);
        suppliers.setDock((contract, units) -> 3); // a tiny storeroom
        mornings(1, 7);
        assertEquals(21 * suppliers.wholesalePrice(CARROT), c.bills().get(0).amount(), "21 units earn no discount");
    }

    @Test
    void thereIsAWeeklyMinimumAndItIsPaidEvenIfItDoesNotFit() {
        ProducerCompany farm = found("farm");
        assertThrows(IllegalArgumentException.class, () -> sign(farm, CARROT, 2));
        bank.deposit(buyer, 0, Money.emeralds(500));
        SupplyContract c = sign(farm, CARROT, 3);
        suppliers.setDock((contract, units) -> 1);
        List<SupplyNotice> notices = mornings(1, 7);
        assertEquals(7, c.delivered());
        assertEquals(16 * suppliers.wholesalePrice(CARROT), c.bills().get(0).amount(), "7 delivered, 16 charged");
        assertEquals(1, count(notices, SupplyNotice.Kind.MINIMUM_CHARGED));
    }

    @Test
    void theMinimumIsNotChargedWhenTheCompanyFails() {
        start(1.0); // announced on day 1, stopped on days 4 to 6
        ProducerCompany farm = found("farm");
        bank.deposit(buyer, 0, Money.emeralds(500));
        SupplyContract c = sign(farm, CARROT, 16 / 7.0);
        List<SupplyNotice> notices = mornings(1, 7);
        assertEquals(0, count(notices, SupplyNotice.Kind.MINIMUM_CHARGED));
        assertTrue(c.bills().get(0).amount() < c.delivered() * suppliers.wholesalePrice(CARROT), "with indemnity");
    }

    // ---- breakdowns

    @Test
    void breakdownsAreAnnouncedThreeDaysAheadAndLastThree() {
        start(1.0);
        ProducerCompany farm = found("farm");
        bank.deposit(buyer, 0, Money.emeralds(500));
        sign(farm, CARROT, 4);
        List<SupplyNotice> notices = mornings(1, 7);
        assertEquals(List.of(1), days(notices, SupplyNotice.Kind.BREAKDOWN_AHEAD));
        assertEquals(List.of(4), days(notices, SupplyNotice.Kind.BREAKDOWN));
        assertEquals(List.of(4, 5, 6), days(notices, SupplyNotice.Kind.DELIVERY_MISSED));
        assertEquals(List.of(7), days(notices, SupplyNotice.Kind.BREAKDOWN_OVER));
        assertEquals(List.of(1, 2, 3, 7), days(notices, SupplyNotice.Kind.DELIVERED));
    }

    private static List<Integer> days(List<SupplyNotice> notices, SupplyNotice.Kind kind) {
        return notices.stream().filter(n -> n.kind() == kind).map(SupplyNotice::day).toList();
    }

    @Test
    void withFewerWorkersItDeliversItsShareAndIndemnifiesTheRest() {
        ProducerCompany farm = found("farm");
        bank.deposit(buyer, 0, Money.emeralds(500));
        SupplyContract c = sign(farm, CARROT, 24);
        village.removeVillager(producers.workers(farm).get(0).id());
        village.removeVillager(producers.workers(farm).get(0).id());
        List<SupplyNotice> notices = mornings(1, 1);
        assertEquals(12, c.delivered());
        assertEquals(12, c.missed(), 1e-9);
        assertEquals(1, count(notices, SupplyNotice.Kind.DELIVERY_SHORT));
    }

    @Test
    void aCompanyWithoutWorkersClosesAndItsContractsEnd() {
        ProducerCompany farm = found("farm");
        SupplyContract c = sign(farm, CARROT, 4);
        List.copyOf(producers.workers(farm)).forEach(w -> village.removeVillager(w.id()));
        mornings(1, 6);
        assertTrue(c.isRunning());
        List<SupplyNotice> notices = mornings(7, 7);
        assertEquals(SupplyContract.Status.ENDED, c.status());
        assertEquals(1, count(notices, SupplyNotice.Kind.PRODUCER_GONE));
        assertTrue(producers.companies().isEmpty());
    }

    // ---- public works

    @Test
    void theTownHallBuysTheQuarrysSpareStone() {
        ProducerCompany quarry = found("quarry");
        village.addToTreasury(Money.emeralds(10));
        mornings(1, 1);
        long before = village.publicWorksSpent();
        village.simulateDay(new Random(1));
        long unit = suppliers.wholesalePrice(STONE);
        assertEquals(4 * 32 * unit, producers.worksSales(), "all it makes: there is money for more");
        assertTrue(village.publicWorksSpent() - before >= Money.emeralds(10), "the rest is spent as before");
        long worker = producers.workers(quarry).get(0).purse();
        long other = village.villagers().stream().filter(v -> v.profession().id().equals(Village.JOBLESS))
                .mapToLong(Villager::purse).max().orElse(0);
        assertTrue(worker > other, "the quarrymen earn from it");
    }

    // ---- saving

    @Test
    void companiesSurviveSaving() {
        start(1.0);
        ProducerCompany farm = found("farm");
        ProducerCompany bakery = found("bakery");
        bank.deposit(buyer, 0, Money.emeralds(500));
        SupplyContract c = sign(bakery, BREAD, 10);
        mornings(1, 3);
        var saved = producers.snapshot();
        var savedSupply = suppliers.snapshot();

        Producers again = new Producers(village, catalog, producers.tuning());
        again.restore(saved);
        assertEquals(saved, again.snapshot());
        suppliers.setProducers(again);
        suppliers.restore(savedSupply, id -> shop);
        assertEquals(savedSupply, suppliers.snapshot());
        assertEquals(4, again.company(farm.id()).orElseThrow().breakdownStart());
        assertEquals(bakery.owed(), again.company(bakery.id()).orElseThrow().owed());
        assertTrue(suppliers.contract(c.id()).orElseThrow().isRunning());
        assertEquals(1, count(mornings(4, 4), SupplyNotice.Kind.BREAKDOWN), "the breakdown comes as announced");
    }
}
