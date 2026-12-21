package io.github.marcbalastegui.busybusiness.core.supply;

import io.github.marcbalastegui.busybusiness.core.bank.Bank;
import io.github.marcbalastegui.busybusiness.core.bank.BankTuning;
import io.github.marcbalastegui.busybusiness.core.bank.Bill;
import io.github.marcbalastegui.busybusiness.core.bank.CreditRating;
import io.github.marcbalastegui.busybusiness.core.bank.DefaulterRegistry;
import io.github.marcbalastegui.busybusiness.core.bank.Location;
import io.github.marcbalastegui.busybusiness.core.econ.Catalog;
import io.github.marcbalastegui.busybusiness.core.econ.DefaultCatalog;
import io.github.marcbalastegui.busybusiness.core.econ.Money;
import io.github.marcbalastegui.busybusiness.core.econ.Tuning;
import io.github.marcbalastegui.busybusiness.core.shop.Shop;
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

/** Village producers as suppliers (DESIGN.md 4.8). */
class SuppliersTest {
    private static final String BREAD = "minecraft:bread";
    private final Catalog catalog = DefaultCatalog.create();
    private final Tuning tuning = Tuning.defaults();
    private final SupplyTuning supplyTuning = SupplyTuning.defaults();
    private final UUID company = new UUID(1, 1);
    private final UUID farmer = new UUID(2, 1);
    private final UUID toolsmith = new UUID(2, 2);

    private Village village;
    private DefaulterRegistry registry;
    private Bank bank;
    private Suppliers suppliers;
    private Shop bakery;

    @BeforeEach
    void setUp() {
        village = new Village("test", catalog, tuning);
        village.addVillager(new Villager(farmer, catalog.profession("minecraft:farmer").orElseThrow(), 0));
        village.addVillager(new Villager(toolsmith, catalog.profession("minecraft:toolsmith").orElseThrow(), 0));
        BankTuning bankTuning = BankTuning.defaults();
        registry = new DefaulterRegistry(bankTuning.registerBlocksPerDay());
        bank = new Bank(new UUID(9, 9), "Bank", new Location(0, 0), bankTuning, registry);
        bank.openAccount(company);
        suppliers = new Suppliers(village, catalog, bank, registry, new Location(0, 0), supplyTuning);
        suppliers.setReliability(farmer, 1.0);
        bakery = new Shop("bakery", DefaultCatalog.FOOD);
        bakery.setPrice(BREAD, Money.emeralds(0.5));
    }

    /** Dawn at the bank, then the suppliers' morning. Returns the suppliers' notices. */
    private List<SupplyNotice> runDays(int from, int to) {
        List<SupplyNotice> all = new ArrayList<>();
        Random random = new Random(1);
        for (int d = from; d <= to; d++) {
            bank.startDay(d);
            all.addAll(suppliers.morning(d, random));
        }
        return all;
    }

    private long balance() {
        return bank.account(company).orElseThrow().balance();
    }

    // ---- signing

    @Test
    void cannotPromiseMoreThanTheProducerMakes() {
        // Makes 8 a day and eats 1 himself.
        assertEquals(7, suppliers.freeCapacity(farmer, BREAD), 1e-9);
        suppliers.sign(company, bakery, farmer, BREAD, 5, 2, 0);
        assertEquals(2, suppliers.freeCapacity(farmer, BREAD), 1e-9);
        assertThrows(IllegalArgumentException.class, () -> suppliers.sign(company, bakery, farmer, BREAD, 3, 2, 0));
    }

    @Test
    void cannotBuyOutsideTheShopsSector() {
        Shop toolShop = new Shop("tools", DefaultCatalog.TOOLS);
        assertThrows(IllegalArgumentException.class, () -> suppliers.sign(company, toolShop, farmer, BREAD, 1, 1, 0));
    }

    @Test
    void producersAreFoundByWhatTheyMake() {
        assertEquals(List.of(farmer), suppliers.producersOf(BREAD));
    }

    // ---- delivery and billing

    @Test
    void deliversEveryMorningAndBillsWeeklyAtMarketPrice() {
        bank.deposit(company, 0, Money.emeralds(100));
        SupplyContract c = suppliers.sign(company, bakery, farmer, BREAD, 5, 2, 0);
        long price = suppliers.wholesalePrice(BREAD);
        long anchor = Math.max(village.lonja().price(BREAD), catalog.good(BREAD).baseValue());
        assertEquals(Math.round(anchor * supplyTuning.wholesaleFactor()), price);

        runDays(1, 7);
        assertEquals(35, bakery.stockOf(BREAD));
        assertEquals(1, c.bills().size());
        assertEquals(35 * price, c.bills().get(0).amount());
        assertEquals(8, c.bills().get(0).dueDay());
    }

    @Test
    void producerGetsThePaymentMinusTax() {
        bank.deposit(company, 0, Money.emeralds(100));
        suppliers.sign(company, bakery, farmer, BREAD, 5, 1, 0);
        runDays(1, 9);
        long paid = 35 * suppliers.wholesalePrice(BREAD);
        Villager v = village.villager(farmer).orElseThrow();
        assertEquals(paid - Math.round(paid * tuning.taxRate()), v.purse());
        assertEquals(Money.emeralds(100) - paid, balance());
    }

    @Test
    void contractEndsAfterItsTerm() {
        bank.deposit(company, 0, Money.emeralds(100));
        SupplyContract c = suppliers.sign(company, bakery, farmer, BREAD, 2, 1, 0);
        runDays(1, 10);
        assertEquals(SupplyContract.Status.ENDED, c.status());
        assertEquals(14, c.delivered());
        assertEquals(7, suppliers.freeCapacity(farmer, BREAD), 1e-9);
    }

    @Test
    void noticeEndsTheContractEarly() {
        bank.deposit(company, 0, Money.emeralds(100));
        SupplyContract c = suppliers.sign(company, bakery, farmer, BREAD, 2, 4, 0);
        runDays(1, 3);
        suppliers.giveNotice(c, 3);
        runDays(4, 12);
        assertEquals(SupplyContract.Status.ENDED, c.status());
        assertEquals(3 + supplyTuning.noticeDays(), c.endDay());
        assertEquals(2 * c.endDay(), c.delivered());
    }

    @Test
    void missedDeliveriesAreCompensated() {
        bank.deposit(company, 0, Money.emeralds(100));
        suppliers.setReliability(farmer, 0.0); // never delivers
        SupplyContract c = suppliers.sign(company, bakery, farmer, BREAD, 4, 1, 0);
        List<SupplyNotice> notices = runDays(1, 7);
        assertEquals(0, bakery.stockOf(BREAD));
        assertEquals(28, c.missed());
        assertTrue(notices.stream().anyMatch(n -> n.kind() == SupplyNotice.Kind.DELIVERY_MISSED));
        assertTrue(c.bills().isEmpty(), "nothing delivered, nothing billed");
    }

    @Test
    void indemnityIsTakenOffTheBill() {
        bank.deposit(company, 0, Money.emeralds(100));
        SupplyContract c = suppliers.sign(company, bakery, farmer, BREAD, 4, 1, 0);
        Random random = new Random(1);
        long price = suppliers.wholesalePrice(BREAD);
        for (int d = 1; d <= 7; d++) {
            suppliers.setReliability(farmer, d <= 5 ? 1.0 : 0.0); // delivers 5 days, misses 2
            bank.startDay(d);
            suppliers.morning(d, random);
        }
        long expected = 20 * price - Math.round(4 * price * supplyTuning.indemnityRate()) * 2;
        assertEquals(expected, c.bills().get(0).amount());
    }

    @Test
    void halfAHoeADayMeansOneHoeEveryTwoDays() {
        bank.deposit(company, 0, Money.emeralds(100));
        suppliers.setReliability(toolsmith, 1.0);
        Shop toolShop = new Shop("tools", DefaultCatalog.TOOLS);
        SupplyContract c = suppliers.sign(company, toolShop, toolsmith, "minecraft:iron_hoe", 0.5, 1, 0);
        assertEquals(0, suppliers.freeCapacity(toolsmith, "minecraft:iron_hoe"), 1e-9);
        runDays(1, 1);
        assertEquals(0, toolShop.stockOf("minecraft:iron_hoe"));
        runDays(2, 2);
        assertEquals(1, toolShop.stockOf("minecraft:iron_hoe"));
        runDays(3, 7);
        assertEquals(3, c.delivered()); // days 2, 4 and 6
    }

    @Test
    void tooSmallAQuantityIsRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> suppliers.sign(company, bakery, farmer, BREAD, 0.05, 1, 0));
    }

    // ---- not paying

    @Test
    void unpaidBillStopsDeliveriesUntilPaid() {
        SupplyContract c = suppliers.sign(company, bakery, farmer, BREAD, 5, 4, 0);
        List<SupplyNotice> notices = runDays(1, 8); // bill due on day 8, no money
        assertEquals(SupplyContract.Status.SUSPENDED, c.status());
        assertTrue(notices.stream().anyMatch(n -> n.kind() == SupplyNotice.Kind.SUSPENDED));
        int stock = bakery.stockOf(BREAD);
        runDays(9, 9);
        assertEquals(stock, bakery.stockOf(BREAD), "no delivery while suspended");

        bank.deposit(company, 9, Money.emeralds(100));
        List<SupplyNotice> later = runDays(10, 11);
        assertTrue(later.stream().anyMatch(n -> n.kind() == SupplyNotice.Kind.RESUMED));
        assertEquals(SupplyContract.Status.ACTIVE, c.status());
        assertTrue(bakery.stockOf(BREAD) > stock);
    }

    @Test
    void failedBillRescindsAndRegistersTheBuyer() {
        SupplyContract c = suppliers.sign(company, bakery, farmer, BREAD, 5, 4, 0);
        BankTuning bankTuning = BankTuning.defaults();
        List<SupplyNotice> notices = runDays(1, 8 + bankTuning.billRetryDays());
        assertEquals(SupplyContract.Status.RESCINDED_UNPAID, c.status());
        assertTrue(notices.stream().anyMatch(n -> n.kind() == SupplyNotice.Kind.RESCINDED_UNPAID));
        assertTrue(registry.isListedBy(company, Suppliers.source(farmer)));
        assertTrue(suppliers.owes(company, farmer));
        assertThrows(IllegalArgumentException.class, () -> suppliers.sign(company, bakery, farmer, BREAD, 1, 1, 20));

        // The bank hears about it and stops lending without collateral.
        int day = 8 + bankTuning.billRetryDays() + 1;
        assertEquals(CreditRating.DEFAULTER, bank.rating(company, day));
        assertTrue(bank.offer(company, 16, null, day).isEmpty());
    }

    @Test
    void payingTheDebtClearsTheRegisterLater() {
        suppliers.sign(company, bakery, farmer, BREAD, 5, 4, 0);
        int failDay = 8 + BankTuning.defaults().billRetryDays();
        runDays(1, failDay);
        Bill failed = bank.bills().stream().filter(b -> b.status() == Bill.Status.FAILED).findFirst().orElseThrow();
        bank.deposit(company, failDay, Money.emeralds(100));
        assertTrue(bank.payFailedBill(failed, failDay));
        assertFalse(suppliers.owes(company, farmer));

        List<SupplyNotice> notices = runDays(failDay + 1, failDay + 1 + supplyTuning.registerClearDays());
        assertTrue(notices.stream().anyMatch(n -> n.kind() == SupplyNotice.Kind.REGISTER_CLEARED));
        assertFalse(registry.isListedBy(company, Suppliers.source(farmer)));
        assertTrue(village.villager(farmer).orElseThrow().purse() > 0, "the farmer got paid in the end");
    }

    // ---- in the game (13 Dec): storeroom full, producer gone, saving

    @Test
    void whatDoesNotFitInTheStoreroomIsNeitherDeliveredNorCharged() {
        bank.deposit(company, 0, Money.emeralds(100));
        suppliers.sign(company, bakery, farmer, BREAD, 5, 1, 0);
        suppliers.setDock((contract, units) -> 3); // room for 3 a day
        List<SupplyNotice> n = runDays(1, 7);
        assertEquals(21, bakery.stockOf(BREAD));
        assertEquals(7, n.stream().filter(x -> x.kind() == SupplyNotice.Kind.NO_ROOM).count());
        assertEquals(21 * suppliers.wholesalePrice(BREAD),
                n.stream().filter(x -> x.kind() == SupplyNotice.Kind.BILLED).mapToLong(SupplyNotice::amount).sum());
    }

    @Test
    void aProducerWhoIsGoneEndsTheContractWithoutCost() {
        bank.deposit(company, 0, Money.emeralds(100));
        SupplyContract c = suppliers.sign(company, bakery, farmer, BREAD, 2, 4, 0);
        runDays(1, 3);
        village.removeVillager(farmer);
        List<SupplyNotice> n = runDays(4, 4);
        assertEquals(SupplyContract.Status.ENDED, c.status());
        assertTrue(n.stream().anyMatch(x -> x.kind() == SupplyNotice.Kind.PRODUCER_GONE));
        // The three days delivered are billed, and the money goes to the treasury: the farmer is gone.
        assertEquals(1, c.bills().size());
        assertEquals(6 * suppliers.wholesalePrice(BREAD), c.bills().get(0).amountDue());
        long treasury = village.treasury();
        runDays(5, 6);
        assertEquals(Bill.Status.PAID, c.bills().get(0).status());
        assertEquals(treasury + 6 * suppliers.wholesalePrice(BREAD), village.treasury());
        assertEquals(6, bakery.stockOf(BREAD));
    }

    @Test
    void aFarmerWhoChangesTradeStopsSupplyingBread() {
        bank.deposit(company, 0, Money.emeralds(100));
        SupplyContract c = suppliers.sign(company, bakery, farmer, BREAD, 2, 4, 0);
        village.removeVillager(farmer);
        village.addVillager(new Villager(farmer, catalog.profession("minecraft:toolsmith").orElseThrow(), 0));
        runDays(1, 1);
        assertEquals(SupplyContract.Status.ENDED, c.status());
        assertEquals(0, bakery.stockOf(BREAD));
    }

    @Test
    void contractsSurviveASaveAndGoOnTheSame() {
        bank.deposit(company, 0, Money.emeralds(100));
        bakery.setSectors(java.util.Set.of(DefaultCatalog.FOOD, DefaultCatalog.TOOLS));
        SupplyContract c = suppliers.sign(company, bakery, toolsmith, "minecraft:iron_hoe", 0.5, 3, 0);
        suppliers.setReliability(toolsmith, 1.0);
        runDays(1, 9);

        Bank bank2 = new Bank(new UUID(9, 9), "Bank", new Location(0, 0), BankTuning.defaults(), registry);
        bank2.restore(bank.snapshot());
        Suppliers back = new Suppliers(village, catalog, bank2, registry, new Location(0, 0), supplyTuning);
        back.restore(suppliers.snapshot(), id -> id.equals(bakery.id()) ? bakery : null);
        assertEquals(suppliers.snapshot(), back.snapshot());
        assertEquals(1.0, back.reliability(toolsmith), 1e-9);

        Random r1 = new Random(5), r2 = new Random(5);
        for (int d = 10; d <= 21; d++) {
            bank.startDay(d);
            bank2.startDay(d);
            suppliers.morning(d, r1);
            back.morning(d, r2);
        }
        SupplyContract c2 = back.contract(c.id()).orElseThrow();
        assertEquals(c.delivered(), c2.delivered());
        assertEquals(c.status(), c2.status());
        assertEquals(c.bills().size(), c2.bills().size());
    }
}
