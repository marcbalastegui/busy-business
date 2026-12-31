package io.github.marcbalastegui.busybusiness.core.company;

import io.github.marcbalastegui.busybusiness.core.bank.Bank;
import io.github.marcbalastegui.busybusiness.core.bank.BankTuning;
import io.github.marcbalastegui.busybusiness.core.bank.Bill;
import io.github.marcbalastegui.busybusiness.core.bank.DefaulterRegistry;
import io.github.marcbalastegui.busybusiness.core.bank.Location;
import io.github.marcbalastegui.busybusiness.core.econ.Catalog;
import io.github.marcbalastegui.busybusiness.core.econ.DefaultCatalog;
import io.github.marcbalastegui.busybusiness.core.econ.Money;
import io.github.marcbalastegui.busybusiness.core.econ.Tuning;
import io.github.marcbalastegui.busybusiness.core.land.LandTuning;
import io.github.marcbalastegui.busybusiness.core.land.Plot;
import io.github.marcbalastegui.busybusiness.core.land.TownHall;
import io.github.marcbalastegui.busybusiness.core.shop.Shop;
import io.github.marcbalastegui.busybusiness.core.sim.BankScenario;
import io.github.marcbalastegui.busybusiness.core.staff.Role;
import io.github.marcbalastegui.busybusiness.core.staff.Staff;
import io.github.marcbalastegui.busybusiness.core.staff.StaffTuning;
import io.github.marcbalastegui.busybusiness.core.supply.SupplyTuning;
import io.github.marcbalastegui.busybusiness.core.supply.Suppliers;
import io.github.marcbalastegui.busybusiness.core.village.Village;
import io.github.marcbalastegui.busybusiness.core.village.Villager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The agency (DESIGN.md 3 and 4.4). */
class AgencyTest {
    private static final String BREAD = "minecraft:bread";
    private final Catalog catalog = DefaultCatalog.create();
    private final Tuning tuning = Tuning.defaults();
    private final CompanyTuning ct = CompanyTuning.defaults();

    private Village village;
    private Bank bank;
    private TownHall townHall;
    private Suppliers suppliers;
    private Staff staff;
    private CompanyRegistry registry;
    private UUID clerk, farmer, nitwit;
    private final UUID player = UUID.randomUUID();
    private final List<AgencyNotice> notices = new ArrayList<>();

    @BeforeEach
    void setUp() {
        village = new Village("Aldea", catalog, tuning);
        clerk = add("minecraft:nitwit");
        nitwit = add("minecraft:nitwit");
        farmer = add("minecraft:farmer");
        for (int i = 0; i < 13; i++) add("minecraft:librarian");
        var defaulters = new DefaulterRegistry(BankTuning.defaults().registerBlocksPerDay());
        bank = new Bank(UUID.randomUUID(), "Bank", new Location(0, 0), BankTuning.defaults(), defaulters);
        townHall = new TownHall(UUID.randomUUID(), village, bank, defaulters, new Location(0, 0), LandTuning.defaults());
        suppliers = new Suppliers(village, catalog, bank, defaulters, new Location(0, 0), SupplyTuning.defaults());
        staff = new Staff(village, bank, StaffTuning.defaults());
        registry = new CompanyRegistry();
    }

    private UUID add(String profession) {
        UUID id = UUID.randomUUID();
        village.addVillager(new Villager(id, catalog.profession(profession).orElseThrow(), 0));
        return id;
    }

    private Agency agency(Agency.Kind kind) {
        return new Agency(kind, clerk, village, catalog, bank, townHall, suppliers, staff, registry, ct);
    }

    private void morning(Agency agency, int day) {
        bank.startDay(day);
        notices.addAll(agency.morning(day));
        townHall.morning(day);
    }

    private long balance(Company c) {
        return bank.account(c.id()).orElseThrow().balance();
    }

    private Company withAccount(Agency agency, long money) {
        Company c = agency.register(player, "Panadería", DefaultCatalog.FOOD, 0);
        bank.openAccount(c.id());
        bank.deposit(c.id(), 0, money);
        return c;
    }

    // ---- registering

    @Test
    void namesAreUniqueInTheWorldAndOneCompanyPerPlayerAndVillage() {
        Agency agency = agency(Agency.Kind.AGENCY);
        assertThrows(IllegalArgumentException.class, () -> agency.register(player, "AB", DefaultCatalog.FOOD, 0));
        assertThrows(IllegalArgumentException.class,
                () -> agency.register(player, "x".repeat(33), DefaultCatalog.FOOD, 0));
        assertThrows(IllegalArgumentException.class, () -> agency.register(player, "Taller", "furniture", 0));
        agency.register(player, "Panadería Sol", DefaultCatalog.FOOD, 0);
        assertThrows(IllegalArgumentException.class,
                () -> agency.register(UUID.randomUUID(), "  panadería sol ", DefaultCatalog.FOOD, 0));
        assertThrows(IllegalArgumentException.class, () -> agency.register(player, "Otra", DefaultCatalog.FOOD, 0));
    }

    @Test
    void theGrantComesOutOfTheTreasuryOncePerPlayerAndVillage() {
        assertEquals(tuning.treasuryReserve(), village.treasury(), "a village starts with its reserve");
        Agency agency = agency(Agency.Kind.AGENCY);
        Company c = agency.register(player, "Panadería", DefaultCatalog.FOOD, 0);
        assertEquals(ct.grant(), c.grant());
        assertEquals(tuning.treasuryReserve() - ct.grant(), village.treasury());

        // Another village, poorer: the grant is what its treasury has.
        Village poor = new Village("Pobre", catalog, tuning);
        poor.takeFromTreasury(poor.treasury() - Money.emeralds(5));
        var hall = new TownHall(UUID.randomUUID(), poor, bank, new DefaulterRegistry(300), new Location(0, 0),
                LandTuning.defaults());
        var other = new Agency(Agency.Kind.TOWN_HALL, null, poor, catalog, bank, hall, null, null, registry, ct);
        assertEquals(Money.emeralds(5), other.register(player, "Panadería Dos", DefaultCatalog.FOOD, 0).grant());
    }

    @Test
    void theGrantIsPaidInOnceTheCompanyHasAnAccount() {
        Agency agency = agency(Agency.Kind.AGENCY);
        Company c = agency.register(player, "Panadería", DefaultCatalog.FOOD, 0);
        agency.morning(1);
        assertEquals(Company.GrantStatus.AWAITING_ACCOUNT, c.grantStatus());
        bank.openAccount(c.id());
        agency.morning(2);
        assertEquals(Company.GrantStatus.RUNNING, c.grantStatus());
        assertEquals(ct.grant(), balance(c));
    }

    @Test
    void aShopOpenMostOfTheMonthKeepsTheGrantAndOneThatClosesGivesItBack() {
        var kept = new BankScenario("kept").agency(Agency.Kind.AGENCY).run(catalog, tuning, BankTuning.defaults());
        assertEquals(Company.GrantStatus.KEPT, kept.company().grantStatus());
        assertEquals(0, kept.grantReturned());

        var closed = new BankScenario("closed").agency(Agency.Kind.AGENCY).closesOnDay(15)
                .run(catalog, tuning, BankTuning.defaults());
        assertEquals(Company.GrantStatus.TO_RETURN, closed.company().grantStatus());
        assertTrue(closed.company().openDays() < ct.grantOpenDays());
        assertEquals(ct.grant(), closed.grantReturned());
    }

    // ---- licences

    @Test
    void theLicenceFeeIsWeeklyAndGoesToTheTreasury() {
        Agency agency = agency(Agency.Kind.AGENCY);
        Company c = withAccount(agency, Money.emeralds(10));
        long treasury = village.treasury();
        for (int d = 1; d <= 8; d++) morning(agency, d);
        assertEquals(Money.emeralds(10) + ct.grant() - ct.licenceWeeklyFee(), balance(c));
        assertEquals(treasury + ct.licenceWeeklyFee(), village.treasury());
    }

    @Test
    void anUnpaidLicenceSuspendsTheSectorUntilTheDebtIsPaid() {
        Agency agency = agency(Agency.Kind.AGENCY);
        Company c = agency.register(player, "Panadería", DefaultCatalog.FOOD, 0);
        bank.openAccount(c.id());
        Shop shop = new Shop("bakery", DefaultCatalog.FOOD);
        agency.registerShop(c, shop);
        agency.morning(0); // the grant arrives...
        bank.withdraw(c.id(), 0, balance(c)); // ...and goes
        for (int d = 1; d <= 20; d++) morning(agency, d);
        assertTrue(c.licences().get(DefaultCatalog.FOOD).isSuspended());
        assertFalse(shop.covers(DefaultCatalog.FOOD));
        assertTrue(townHall.owes(c.id()));

        bank.deposit(c.id(), 20, Money.emeralds(10));
        Bill failed = c.licences().get(DefaultCatalog.FOOD).bills().stream()
                .filter(b -> b.status() == Bill.Status.FAILED).findFirst().orElseThrow();
        assertTrue(bank.payFailedBill(failed, 20));
        morning(agency, 21);
        assertFalse(c.licences().get(DefaultCatalog.FOOD).isSuspended());
        assertTrue(shop.covers(DefaultCatalog.FOOD));
    }

    @Test
    void aSuspendedShopSellsNothingOfThatSector() {
        Agency agency = agency(Agency.Kind.AGENCY);
        Company c = agency.register(player, "Panadería", DefaultCatalog.FOOD, 0);
        Shop shop = new Shop("bakery", DefaultCatalog.FOOD);
        village.addShop(shop);
        agency.registerShop(c, shop);
        shop.setPrice(BREAD, Money.emeralds(0.5));
        shop.stock(BREAD, 100);
        shop.setSectors(java.util.Set.of()); // as if the licence were suspended
        village.simulateDay(new java.util.Random(1));
        assertEquals(0, shop.today().totalUnitsSold());
    }

    @Test
    void aNewSectorCostsAFeeAndLetsTheShopSellAndBuyIt() {
        Agency agency = agency(Agency.Kind.AGENCY);
        Company c = withAccount(agency, Money.emeralds(50));
        Shop shop = new Shop("bakery", DefaultCatalog.FOOD);
        agency.registerShop(c, shop);
        UUID smith = add("minecraft:toolsmith");
        assertThrows(IllegalArgumentException.class,
                () -> suppliers.sign(c.id(), shop, smith, "minecraft:iron_hoe", 0.25, 4, 0));
        long treasury = village.treasury();
        agency.addSector(c, DefaultCatalog.TOOLS, 0);
        assertEquals(Money.emeralds(50) - ct.newSectorFee(), balance(c));
        assertEquals(treasury + ct.newSectorFee(), village.treasury());
        assertTrue(shop.covers(DefaultCatalog.TOOLS));
        suppliers.sign(c.id(), shop, smith, "minecraft:iron_hoe", 0.25, 4, 0);
        assertThrows(IllegalArgumentException.class, () -> agency.addSector(c, DefaultCatalog.TOOLS, 0));
    }

    @Test
    void theLicenceToBuyAtTheFisheriesCostsLikeASectorAndSellsNothingByItself() {
        Agency agency = agency(Agency.Kind.AGENCY);
        Company c = withAccount(agency, Money.emeralds(50));
        long before = balance(c);
        assertFalse(c.buysAtFisheries());
        agency.addSector(c, DefaultCatalog.FISHERY, 0);
        assertTrue(c.buysAtFisheries());
        assertEquals(before - ct.newSectorFee(), balance(c));
        assertTrue(DefaultCatalog.create().goods().stream().noneMatch(g -> g.sector().equals(DefaultCatalog.FISHERY)));
    }

    // ---- papers

    @Test
    void atTheAgencyPapersAreDoneAtOnceAndTheClerkEarnsTheCommission() {
        Agency agency = agency(Agency.Kind.AGENCY);
        Company c = withAccount(agency, Money.emeralds(50));
        long clerkPurse = village.villager(clerk).orElseThrow().purse();
        Paper stall = agency.rentStall(c, 0);
        assertEquals(Paper.Status.DONE, stall.status());
        assertTrue(Agency.plotOf(stall).orElseThrow().kind() == Plot.Kind.STALL);
        assertEquals(Money.emeralds(50) - ct.stallCommission(), balance(c));
        long net = ct.stallCommission() - Math.round(ct.stallCommission() * tuning.taxRate());
        assertEquals(clerkPurse + net, village.villager(clerk).orElseThrow().purse());

        Shop shop = new Shop("bakery", DefaultCatalog.FOOD);
        agency.registerShop(c, shop);
        Paper contract = agency.signContract(c, shop, farmer, BREAD, 2, 4, 0);
        assertEquals(Paper.Status.DONE, contract.status());
        assertEquals(Math.round(2 * 7 * suppliers.wholesalePrice(BREAD) * ct.contractCommissionRate()),
                contract.commission());
        Paper hire = agency.hire(c, nitwit, Role.ACCOUNTANT, null, Money.emeralds(0.3), 0);
        assertEquals(Paper.Status.DONE, hire.status());
        assertEquals(ct.hireCommission(), hire.commission());
    }

    @Test
    void theTownHallTakesTwoDaysChargesMoreAndKeepsTheCommission() {
        Agency hall = agency(Agency.Kind.TOWN_HALL);
        Company c = withAccount(hall, Money.emeralds(50));
        Paper stall = hall.rentStall(c, 0);
        assertEquals(Paper.Status.PENDING, stall.status());
        morning(hall, 1);
        assertEquals(Paper.Status.PENDING, stall.status());
        long treasury = village.treasury();
        morning(hall, 2);
        assertEquals(Paper.Status.DONE, stall.status());
        assertEquals(Math.round(ct.stallCommission() * ct.townHallCommission()), stall.commission());
        assertEquals(treasury + stall.commission(), village.treasury());
        assertEquals(2, Agency.plotOf(stall).orElseThrow().heldSince());
    }

    @Test
    void aPaperThatCannotBePaidFailsAndCostsNothing() {
        Agency agency = agency(Agency.Kind.AGENCY);
        Company c = agency.register(player, "Panadería", DefaultCatalog.FOOD, 0);
        bank.openAccount(c.id());
        Paper plot = agency.buyPlot(c, 10, 10, 17, 17, 0);
        assertEquals(Paper.Status.FAILED, plot.status());
        assertEquals(0, plot.commission());
        assertTrue(townHall.heldBy(c.id()).isEmpty());
    }

    @Test
    void withoutALetterTheBankLendsHalfForTheFirstWeeks() {
        Agency agency = agency(Agency.Kind.AGENCY);
        Company withLetter = withAccount(agency, Money.emeralds(1));
        assertTrue(withLetter.hasLetter());
        long normal = bank.offer(withLetter.id(), 16, null, 0).orElseThrow().maxAmount();

        Agency hall = agency(Agency.Kind.TOWN_HALL);
        Company stranger = hall.register(UUID.randomUUID(), "Forastera", DefaultCatalog.FOOD, 0);
        bank.openAccount(stranger.id());
        assertFalse(stranger.hasLetter());
        assertEquals(normal / 2, bank.offer(stranger.id(), 16, null, 0).orElseThrow().maxAmount());
        assertEquals(normal, bank.offer(stranger.id(), 16, null, ct.strangerWeeks() * 7).orElseThrow().maxAmount());
    }

    // ---- checklist

    @Test
    void theChecklistTicksItselfAsThingsGetDone() {
        Agency agency = agency(Agency.Kind.AGENCY);
        Company c = agency.register(player, "Panadería", DefaultCatalog.FOOD, 0);
        assertEquals(List.of(true, false, false, false, false, false, false), ticks(agency, c));
        bank.openAccount(c.id());
        agency.morning(1); // grant in
        Plot stall = Agency.plotOf(agency.rentStall(c, 1)).orElseThrow();
        assertEquals(List.of(true, true, true, false, false, false, false), ticks(agency, c));
        Shop shop = new Shop("bakery", DefaultCatalog.FOOD);
        agency.registerShop(c, shop);
        townHall.placeShop(c.id(), shop, stall);
        shop.setPrice(BREAD, Money.emeralds(0.5));
        agency.signContract(c, shop, farmer, BREAD, 2, 4, 1);
        agency.hire(c, nitwit, Role.ACCOUNTANT, null, Money.emeralds(0.3), 1);
        assertEquals(List.of(true, true, true, true, true, true, true), ticks(agency, c));
        assertTrue(agency.checklist(c).get(6).optional());
    }

    private static List<Boolean> ticks(Agency agency, Company c) {
        return agency.checklist(c).stream().map(ChecklistStep::done).toList();
    }

    @Test
    void aHiringPaperWaitingAtTheTownHallSurvivesSavingTheWorld() {
        Agency hall = new Agency(Agency.Kind.TOWN_HALL, null, village, catalog, bank, townHall, suppliers, staff,
                registry, ct);
        Company c = withAccount(hall, Money.emeralds(50));
        hall.hire(c, nitwit, io.github.marcbalastegui.busybusiness.core.staff.Role.ACCOUNTANT, null,
                StaffTuning.defaults().accountantWage(), 0);
        var companies = hall.snapshot();
        var pending = hall.pendingSnapshot();
        Agency again = new Agency(Agency.Kind.TOWN_HALL, null, village, catalog, bank, townHall, suppliers, staff,
                new CompanyRegistry(), ct);
        companies.forEach(cs -> again.restore(cs, id -> null));
        again.restorePending(pending, id -> null);
        for (int d = 1; d <= ct.townHallDelayDays(); d++) morning(again, d);
        assertEquals(1, staff.activeEmployees(c.id()).size(), "the town hall finished the paper after loading");
    }

    @Test
    void aContractWaitingAtTheTownHallKeepsItsWeeklyAmountWhenSaved() {
        Agency hall = new Agency(Agency.Kind.TOWN_HALL, null, village, catalog, bank, townHall, suppliers, staff,
                registry, ct);
        Company c = withAccount(hall, Money.emeralds(50));
        Shop shop = new Shop("shop", DefaultCatalog.FOOD);
        hall.signContract(c, shop, farmer, BREAD, 32 / 7.0, 1, 0);
        var companies = hall.snapshot();
        var pending = hall.pendingSnapshot();
        Agency again = new Agency(Agency.Kind.TOWN_HALL, null, village, catalog, bank, townHall, suppliers, staff,
                new CompanyRegistry(), ct);
        companies.forEach(cs -> again.restore(cs, id -> null));
        again.restorePending(pending, id -> shop);
        for (int d = 1; d <= ct.townHallDelayDays(); d++) morning(again, d);
        assertEquals(1, suppliers.contracts().size());
        assertEquals(32, suppliers.contracts().get(0).dailyUnits() * 7, 1e-9, "32 a week, not 31.99");
    }
}
