package io.github.marcbalastegui.busybusiness.core.staff;

import io.github.marcbalastegui.busybusiness.core.bank.Bank;
import io.github.marcbalastegui.busybusiness.core.bank.BankTuning;
import io.github.marcbalastegui.busybusiness.core.bank.DefaulterRegistry;
import io.github.marcbalastegui.busybusiness.core.bank.Location;
import io.github.marcbalastegui.busybusiness.core.cashbook.CashBook;
import io.github.marcbalastegui.busybusiness.core.econ.Catalog;
import io.github.marcbalastegui.busybusiness.core.econ.DefaultCatalog;
import io.github.marcbalastegui.busybusiness.core.econ.Money;
import io.github.marcbalastegui.busybusiness.core.econ.Tuning;
import io.github.marcbalastegui.busybusiness.core.shop.Shop;
import io.github.marcbalastegui.busybusiness.core.shop.ShopDayLedger;
import io.github.marcbalastegui.busybusiness.core.sim.BankScenario;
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

/** Employees (DESIGN.md 4.10). */
class StaffTest {
    private static final String BREAD = "minecraft:bread";
    private final Catalog catalog = DefaultCatalog.create();
    private final Tuning tuning = Tuning.defaults();
    private final StaffTuning staffTuning = StaffTuning.defaults();

    private Village village;
    private Bank bank;
    private Staff staff;
    private Shop shop;
    private final UUID company = UUID.randomUUID();
    private UUID nitwit, nitwit2, nitwit3, farmer;
    private final List<StaffNotice> notices = new ArrayList<>();

    @BeforeEach
    void setUp() {
        village = new Village("test", catalog, tuning);
        nitwit = add("minecraft:nitwit");
        nitwit2 = add("minecraft:none");
        nitwit3 = add("minecraft:nitwit");
        farmer = add("minecraft:farmer");
        var registry = new DefaulterRegistry(BankTuning.defaults().registerBlocksPerDay());
        bank = new Bank(UUID.randomUUID(), "Bank", new Location(0, 0), BankTuning.defaults(), registry);
        bank.openAccount(company);
        staff = new Staff(village, bank, staffTuning);
        shop = new Shop("bakery", DefaultCatalog.FOOD);
        staff.registerShop(company, shop, new Location(0, 0));
    }

    private UUID add(String profession) {
        UUID id = UUID.randomUUID();
        village.addVillager(new Villager(id, catalog.profession(profession).orElseThrow(), 0));
        return id;
    }

    /** One morning of the staff and the bank, in the order the game runs them. */
    private void morning(int day) {
        notices.addAll(staff.collectorRounds(day, new Random(day)));
        bank.startDay(day);
        notices.addAll(staff.settle(day));
    }

    private long purse(UUID id) {
        return village.villager(id).orElseThrow().purse();
    }

    // ---- hiring

    @Test
    void onlyVillagersWithoutATradeCanBeHired() {
        assertEquals(List.of(nitwit, nitwit2, nitwit3), staff.hirable());
        assertThrows(IllegalArgumentException.class,
                () -> staff.hire(company, farmer, Role.ACCOUNTANT, null, Money.emeralds(1), 0));
        staff.hire(company, nitwit, Role.ACCOUNTANT, null, staffTuning.accountantWage(), 0);
        assertEquals(List.of(nitwit2, nitwit3), staff.hirable());
    }

    @Test
    void fullTimeTheWageIsAtLeastWhatTheyEarnedPartTimeItCanBeLess() {
        assertThrows(IllegalArgumentException.class,
                () -> staff.hire(company, nitwit, Role.SHOP_ASSISTANT, shop, Money.emeralds(0.5), 0));
        staff.hire(company, nitwit, Role.ACCOUNTANT, null, Money.emeralds(0.3), 0);
    }

    @Test
    void oneAssistantPerShopAndOneCollectorAndAccountantPerCompany() {
        staff.hire(company, nitwit, Role.SHOP_ASSISTANT, shop, staffTuning.assistantWage(), 0);
        assertThrows(IllegalArgumentException.class,
                () -> staff.hire(company, nitwit2, Role.SHOP_ASSISTANT, shop, staffTuning.assistantWage(), 0));
        staff.hire(company, nitwit2, Role.COLLECTOR, null, staffTuning.collectorWagePerTrip(), 0);
        assertThrows(IllegalArgumentException.class,
                () -> staff.hire(company, nitwit3, Role.COLLECTOR, null, staffTuning.collectorWagePerTrip(), 0));
        Shop other = new Shop("not ours", DefaultCatalog.FOOD);
        assertThrows(IllegalArgumentException.class,
                () -> staff.hire(company, nitwit3, Role.SHOP_ASSISTANT, other, staffTuning.assistantWage(), 0));
    }

    @Test
    void anAssistantMindsTheCounterAndAnAccountantKeepsTheBookInFull() {
        CashBook book = new CashBook(company, 1);
        staff.registerBook(book);
        assertEquals(1.0, shop.attendance());
        shop.setPlayerPresence(0);
        assertEquals(0.0, shop.attendance());
        staff.hire(company, nitwit, Role.SHOP_ASSISTANT, shop, staffTuning.assistantWage(), 0);
        staff.hire(company, nitwit2, Role.ACCOUNTANT, null, staffTuning.accountantWage(), 0);
        assertEquals(1.0, shop.attendance());
        assertTrue(book.hasAccountant());
    }

    // ---- wages

    @Test
    void aFullTimeEmployeeLivesOnTheirWageNotOnTheirTrade() {
        staff.hire(company, nitwit, Role.SHOP_ASSISTANT, shop, staffTuning.assistantWage(), 0);
        staff.hire(company, nitwit2, Role.ACCOUNTANT, null, staffTuning.accountantWage(), 0);
        village.simulateDay(new Random(1));
        assertEquals(0, purse(nitwit), "the assistant's pay comes from the company, not from their odd jobs");
        assertTrue(purse(nitwit2) > 0, "part time, the accountant keeps their odd jobs");
        assertTrue(purse(nitwit3) > 0);
    }

    @Test
    void wagesAreBilledWeeklyAndGoToTheEmployeeMinusTheVillageTax() {
        bank.deposit(company, 0, Money.emeralds(100));
        Employee e = staff.hire(company, nitwit, Role.ACCOUNTANT, null, Money.emeralds(0.3), 0);
        for (int d = 1; d <= 7; d++) morning(d);
        assertEquals(1, e.bills().size());
        assertEquals(Money.emeralds(2.1), e.bills().get(0).amount());
        assertEquals(0, purse(nitwit));
        morning(8);
        assertEquals(Money.emeralds(2.1) - Math.round(Money.emeralds(2.1) * tuning.taxRate()), purse(nitwit));
        assertEquals(Money.emeralds(100) - Money.emeralds(2.1), bank.account(company).orElseThrow().balance());
    }

    @Test
    void anEmployeeWhoseWageFailsWalksOut() {
        Employee e = staff.hire(company, nitwit, Role.SHOP_ASSISTANT, shop, staffTuning.assistantWage(), 0);
        for (int d = 1; d <= 20; d++) morning(d);
        assertFalse(e.isActive());
        assertTrue(notices.stream().anyMatch(n -> n.kind() == StaffNotice.Kind.QUIT_UNPAID));
        assertFalse(shop.isStaffed());
        assertEquals(null, village.villager(nitwit).orElseThrow().employer());
        assertTrue(staff.hirable().contains(nitwit));
    }

    @Test
    void firingBillsWhatTheyHaveEarnedAndTheyGoBackToTheirTrade() {
        bank.deposit(company, 0, Money.emeralds(10));
        Employee e = staff.hire(company, nitwit, Role.SHOP_ASSISTANT, shop, staffTuning.assistantWage(), 0);
        for (int d = 1; d <= 3; d++) morning(d);
        staff.fire(e, 3);
        assertFalse(shop.isStaffed());
        assertEquals(Money.emeralds(1.8), e.bills().get(0).amount());
        assertEquals(4, e.bills().get(0).dueDay());
        morning(4);
        assertTrue(purse(nitwit) > 0);
        assertFalse(village.villager(nitwit).orElseThrow().worksFullTime());
    }

    // ---- the collector

    private void sellBread(long cents) {
        shop.setPrice(BREAD, cents);
        shop.stock(BREAD, 1);
        shop.sell(BREAD, 1);
    }

    @Test
    void theCollectorCarriesTheTillEveryFewDaysAndIsPaidPerTrip() {
        Employee c = staff.hire(company, nitwit, Role.COLLECTOR, null, staffTuning.collectorWagePerTrip(), 0);
        staff.setCollectorInterval(c, 3);
        sellBread(Money.emeralds(4));
        morning(1);
        morning(2);
        assertEquals(0, bank.account(company).orElseThrow().balance());
        morning(3);
        assertEquals(Money.emeralds(4), bank.account(company).orElseThrow().balance());
        assertEquals(0, shop.till());
        assertEquals(1, c.trips());
        // Nothing in the till on the next turn: no trip and no pay.
        for (int d = 4; d <= 6; d++) morning(d);
        assertEquals(1, c.trips());
        assertThrows(IllegalArgumentException.class, () -> staff.setCollectorInterval(c, 8));
    }

    @Test
    void robberiesGetLikelierWithDistanceUpToACap() {
        assertEquals(0, staff.robberyChance(100));
        assertEquals(0.02, staff.robberyChance(200), 1e-9);
        assertEquals(0.10, staff.robberyChance(600), 1e-9);
        assertEquals(0.15, staff.robberyChance(5000), 1e-9);
    }

    @Test
    void aRobbedBagNeverReachesTheBank() {
        Shop far = new Shop("far bakery", DefaultCatalog.FOOD);
        UUID other = UUID.randomUUID();
        bank.openAccount(other);
        staff.registerShop(other, far, new Location(100_000, 0));
        Employee c = staff.hire(other, nitwit, Role.COLLECTOR, null, staffTuning.collectorWagePerTrip(), 0);
        staff.setCollectorInterval(c, 1);
        int robbed = 0;
        Random random = new Random(7);
        for (int d = 1; d <= 200; d++) {
            far.setPrice(BREAD, Money.emeralds(1));
            far.stock(BREAD, 1);
            far.sell(BREAD, 1);
            List<StaffNotice> today = staff.collectorRounds(d, random);
            robbed += (int) today.stream().filter(n -> n.kind() == StaffNotice.Kind.ROBBED).count();
        }
        assertTrue(robbed > 10 && robbed < 50, "about 15% of 200 trips, was " + robbed);
        assertEquals(Money.emeralds(200 - robbed), bank.account(other).orElseThrow().balance());
    }

    // ---- the bakery with the player away

    private BankScenario.Result run(BankScenario s) {
        return s.run(catalog, tuning, BankTuning.defaults());
    }

    @Test
    void anUnattendedShopSellsNothingAndCustomersFindItClosed() {
        var r = run(new BankScenario("away").days(14).playerPresence(0).playerDepositsEvery(0));
        assertEquals(0, r.totalSold());
        assertTrue(r.book().pages().stream().flatMap(p -> p.shops().stream()).flatMap(s -> s.unmet().stream())
                .anyMatch(u -> u.reason() == ShopDayLedger.Missed.CLOSED));
    }

    @Test
    void halfADayAtTheCounterSellsLessThanAWholeDay() {
        int half = run(new BankScenario("half").playerPresence(0.5)).totalSold();
        int whole = run(new BankScenario("whole")).totalSold();
        assertTrue(half > 0 && half < whole, half + " vs " + whole);
    }

    @Test
    void anAssistantAloneSellsButTheMoneyNeverReachesTheBank() {
        var r = run(new BankScenario("assistant").playerPresence(0).playerDepositsEvery(0).withAssistant());
        assertTrue(r.totalSold() > 0);
        assertTrue(r.tillLeft() > 0);
        assertTrue(r.failedBills() > 0);
    }

    @Test
    void withTheThreeTheBakeryRunsWithoutThePlayer() {
        var r = run(new BankScenario("staff").playerPresence(0).playerDepositsEvery(0)
                .withAssistant().withCollector(3).withAccountant());
        var reference = run(new BankScenario("reference"));
        assertEquals(0, r.failedBills());
        assertFalse(r.seized());
        assertTrue(r.wagesPaid() > 0);
        assertTrue(r.finalBalance() > 0 && r.finalBalance() < reference.finalBalance());
        assertTrue(r.book().pages().stream().allMatch(p -> p.detailed()));
        assertTrue(r.book().pages().stream().anyMatch(p -> p.expenses().stream()
                .anyMatch(l -> l.concept().key().equals("staff.entry.wage"))));
    }

    @Test
    void aFarBankCostsRobberies() {
        var near = run(new BankScenario("near").playerPresence(0).playerDepositsEvery(0)
                .withAssistant().withCollector(3).withAccountant());
        var far = run(new BankScenario("far").playerPresence(0).playerDepositsEvery(0)
                .withAssistant().withCollector(3).withAccountant().bankDistance(600));
        assertEquals(0, near.robberies());
        assertTrue(far.robberies() > 0);
        assertTrue(far.finalBalance() < near.finalBalance());
    }

    // ---- in the game (13 Dec)

    @Test
    void savingAndRestoringKeepsEveryEmployeeAndTheirWages() {
        Employee a = staff.hire(company, nitwit, Role.SHOP_ASSISTANT, shop, staffTuning.assistantWage(), 0);
        Employee c = staff.hire(company, nitwit2, Role.COLLECTOR, null, staffTuning.collectorWagePerTrip(), 0);
        staff.setCollectorInterval(c, 5);
        for (int d = 1; d <= 8; d++) morning(d);
        var saved = staff.snapshot();
        Shop again = Shop.restore(shop.snapshot());
        again.setStaffed(false);
        Staff restored = new Staff(village, bank, staffTuning);
        restored.restore(saved, id -> id.equals(shop.id()) ? again : null);
        assertEquals(2, restored.activeEmployees(company).size());
        Employee ra = restored.employee(a.id()).orElseThrow();
        assertEquals(a.accrued(), ra.accrued());
        assertEquals(a.bills().size(), ra.bills().size());
        assertEquals(5, restored.employee(c.id()).orElseThrow().intervalDays());
        assertTrue(again.isStaffed(), "the restored assistant minds the restored shop");
        // Bills already handed to the employee are not paid to them twice.
        long before = purse(nitwit);
        restored.settle(9);
        assertEquals(before, purse(nitwit));
    }

    @Test
    void anEmployeeWhoseVillagerIsGoneLosesTheJobAndTheWageGoesToTheTreasury() {
        staff.hire(company, nitwit, Role.ACCOUNTANT, null, staffTuning.accountantWage(), 0);
        bank.deposit(company, 0, Money.emeralds(50));
        morning(1);
        morning(2);
        village.removeVillager(nitwit);
        List<StaffNotice> gone = staff.villagersGone(2);
        assertEquals(StaffNotice.Kind.GONE, gone.get(0).kind());
        assertTrue(staff.activeEmployees(company).isEmpty());
        long treasury = village.treasury();
        morning(3);
        assertTrue(village.treasury() > treasury, "what was earned is paid, into the treasury");
    }

    @Test
    void anAssistantWhoseShopClosesLosesTheJob() {
        staff.hire(company, nitwit, Role.SHOP_ASSISTANT, shop, staffTuning.assistantWage(), 0);
        List<StaffNotice> n = staff.setShops(java.util.Map.of(company, java.util.Map.of()), 1);
        assertEquals(StaffNotice.Kind.SHOP_CLOSED, n.get(0).kind());
        assertFalse(shop.isStaffed());
        assertTrue(staff.hirable().contains(nitwit));
    }

    @Test
    void aBookRegisteredLaterKnowsThereIsAnAccountant() {
        staff.hire(company, nitwit, Role.ACCOUNTANT, null, staffTuning.accountantWage(), 0);
        CashBook book = new CashBook(company, 1);
        staff.registerBook(book);
        assertTrue(book.hasAccountant());
    }
}
