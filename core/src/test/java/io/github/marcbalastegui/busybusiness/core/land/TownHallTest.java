package io.github.marcbalastegui.busybusiness.core.land;

import io.github.marcbalastegui.busybusiness.core.bank.Bank;
import io.github.marcbalastegui.busybusiness.core.bank.BankTuning;
import io.github.marcbalastegui.busybusiness.core.bank.DefaulterRegistry;
import io.github.marcbalastegui.busybusiness.core.bank.Loan;
import io.github.marcbalastegui.busybusiness.core.bank.Location;
import io.github.marcbalastegui.busybusiness.core.econ.Catalog;
import io.github.marcbalastegui.busybusiness.core.econ.DefaultCatalog;
import io.github.marcbalastegui.busybusiness.core.econ.Money;
import io.github.marcbalastegui.busybusiness.core.econ.Tuning;
import io.github.marcbalastegui.busybusiness.core.shop.Shop;
import io.github.marcbalastegui.busybusiness.core.sim.BankScenario;
import io.github.marcbalastegui.busybusiness.core.village.Village;
import io.github.marcbalastegui.busybusiness.core.village.Villager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Land and the town hall (DESIGN.md 4.6 and 4.7). */
class TownHallTest {
    private final Catalog catalog = DefaultCatalog.create();
    private final Tuning tuning = Tuning.defaults();
    private final LandTuning land = LandTuning.defaults();

    private Village village;
    private Bank bank;
    private DefaulterRegistry registry;
    private TownHall townHall;
    private final UUID company = UUID.randomUUID();
    private final List<TownHallNotice> notices = new ArrayList<>();

    @BeforeEach
    void setUp() {
        village = villageOf(16);
        registry = new DefaulterRegistry(BankTuning.defaults().registerBlocksPerDay());
        bank = new Bank(UUID.randomUUID(), "Bank", new Location(0, 0), BankTuning.defaults(), registry);
        bank.openAccount(company);
        townHall = new TownHall(UUID.randomUUID(), village, bank, registry, new Location(0, 0), land);
    }

    private Village villageOf(int people) {
        Village v = new Village("test", catalog, tuning);
        for (int i = 0; i < people; i++) {
            v.addVillager(new Villager(UUID.randomUUID(), catalog.profession("minecraft:nitwit").orElseThrow(), 0));
        }
        return v;
    }

    private void morning(int day) {
        bank.startDay(day);
        notices.addAll(townHall.morning(day));
    }

    private long balance() {
        return bank.account(company).orElseThrow().balance();
    }

    private boolean noticed(TownHallNotice.Kind kind) {
        return notices.stream().anyMatch(n -> n.kind() == kind);
    }

    // ---- stalls where the counter stands (the game), and saving the land

    @Test
    void aStallGoesWhereTheCounterIsInTheCentreOnFreeLandAndWhileThereIsRoom() {
        townHall.useStallsWhereWanted();
        assertTrue(townHall.stalls().isEmpty(), "no fixed row of stalls in the game");
        bank.deposit(company, 0, Money.emeralds(200));
        assertEquals(2, townHall.stallCount(), "16 villagers: 2 stalls");
        assertThrows(IllegalArgumentException.class, () -> townHall.rentStallAt(company, 40, 40, 42, 42, 1),
                "not in the centre");
        Plot a = townHall.rentStallAt(company, 5, 5, 7, 7, 1);
        assertEquals(Plot.Kind.STALL, a.kind());
        assertEquals(5, a.x1());
        assertThrows(IllegalArgumentException.class, () -> townHall.rentStallAt(company, 6, 6, 8, 8, 1),
                "it would sit on the first stall");
        assertThrows(IllegalArgumentException.class, () -> townHall.buy(company, 0, 0, 5, 5, 1),
                "nor can a plot be bought over it");
        townHall.rentStallAt(company, -9, -9, -7, -7, 1);
        assertEquals(0, townHall.freeStalls());
        assertThrows(IllegalArgumentException.class, () -> townHall.rentStallAt(company, 10, -9, 12, -7, 1),
                "no free stall left");
        townHall.buy(company, 10, 10, 15, 15, 1); // a stall nobody rents does not block buying land
    }

    @Test
    void aVillageWithAMarketRentsItsStallsAndNoOthers() {
        townHall.useStallsWhereWanted();
        bank.deposit(company, 0, Money.emeralds(200));
        Plot first = townHall.addMarketStall(40, 40, 42, 42); // further than the centre reaches
        townHall.addMarketStall(44, 40, 46, 42);
        assertEquals(2, townHall.stallCount());
        assertEquals(2, townHall.freeStalls());
        assertThrows(IllegalArgumentException.class, () -> townHall.rentStallAt(company, 5, 5, 7, 7, 1),
                "stalls are in the market now");
        assertSame(first, townHall.rentStallAt(company, 40, 40, 42, 42, 1));
        assertEquals(1, townHall.freeStalls());
        assertThrows(IllegalArgumentException.class, () -> townHall.rentStallAt(company, 40, 40, 42, 42, 1),
                "somebody has it");
        var shop = new io.github.marcbalastegui.busybusiness.core.shop.Shop("Tienda", DefaultCatalog.FOOD);
        townHall.placeShop(company, shop, first);
        assertEquals(Zone.CENTRE, townHall.zoneOf(first), "everybody goes to the market");
        assertThrows(IllegalArgumentException.class, () -> townHall.buy(company, 44, 40, 49, 45, 1),
                "a free stall is not land for sale");
        var back = new TownHall(townHall.id(), village, bank, registry, new Location(0, 0), land);
        back.useStallsWhereWanted();
        back.restore(townHall.snapshot(), id -> id.equals(shop.id()) ? shop : null);
        assertEquals(townHall.snapshot(), back.snapshot());
        assertEquals(1, back.freeStalls(), "the market is still there after a save");
        townHall.evict(first, 3);
        assertEquals(2, townHall.freeStalls(), "a stall given up is free again");
    }

    @Test
    void theLandSurvivesASaveWithItsBillsAndShops() {
        townHall.useStallsWhereWanted();
        bank.deposit(company, 0, Money.emeralds(200));
        var shop = new io.github.marcbalastegui.busybusiness.core.shop.Shop("Tienda", DefaultCatalog.FOOD);
        Plot stall = townHall.rentStallAt(company, 5, 5, 7, 7, 1);
        townHall.placeShop(company, shop, stall);
        townHall.buy(company, 10, 10, 15, 15, 1);
        for (int day = 2; day <= 15; day++) morning(day);

        var back = new TownHall(townHall.id(), village, bank, registry, new Location(0, 0), land);
        back.useStallsWhereWanted();
        back.restore(townHall.snapshot(), id -> id.equals(shop.id()) ? shop : null);
        assertEquals(townHall.snapshot(), back.snapshot());
        long treasury = village.treasury();
        for (int day = 16; day <= 22; day++) {
            bank.startDay(day);
            back.morning(day);
        }
        assertTrue(village.treasury() > treasury, "the restored town hall goes on billing rent and tax");
        assertEquals(shop, back.heldBy(company).stream().filter(p -> p.kind() == Plot.Kind.STALL)
                .findFirst().orElseThrow().shop());
    }

    // ---- prices and zones

    @Test
    void landIsDearerNearTheSquareAndInBiggerVillages() {
        assertEquals(Zone.CENTRE, townHall.zoneOf(10, 10));
        assertEquals(Zone.QUARTER, townHall.zoneOf(40, 0));
        assertEquals(Zone.OUTSKIRTS, townHall.zoneOf(80, 80));
        assertEquals(Money.emeralds(96), townHall.price(10, 10, 17, 17));
        assertEquals(Money.emeralds(57.6), townHall.price(40, 0, 47, 7));
        assertEquals(Money.emeralds(28.8), townHall.price(80, 80, 87, 87));

        Village big = villageOf(48);
        var bigHall = new TownHall(UUID.randomUUID(), big, bank, registry, new Location(0, 0), land);
        assertEquals(Money.emeralds(288), bigHall.price(10, 10, 17, 17));
        Village tiny = villageOf(2);
        var tinyHall = new TownHall(UUID.randomUUID(), tiny, bank, registry, new Location(0, 0), land);
        assertEquals(Money.emeralds(48), tinyHall.price(10, 10, 17, 17), "never below half price");
    }

    @Test
    void theSquareHasAStallForEveryEightVillagersAndAtLeastTwo() {
        assertEquals(2, townHall.stalls().size());
        assertEquals(6, new TownHall(UUID.randomUUID(), villageOf(48), bank, registry, new Location(0, 0), land)
                .stalls().size());
    }

    // ---- buying

    @Test
    void buyingPaysTheTreasuryAndShopsFarAwaySeeFewerCustomers() {
        bank.deposit(company, 0, Money.emeralds(50));
        long treasury = village.treasury();
        Plot plot = townHall.buy(company, 80, 80, 87, 87, 0);
        assertEquals(Money.emeralds(50 - 28.8), balance());
        assertEquals(treasury + Money.emeralds(28.8), village.treasury());
        Shop shop = new Shop("bakery", DefaultCatalog.FOOD);
        townHall.placeShop(company, shop, plot);
        assertEquals(0.5, shop.reach());
        assertTrue(shop.hasPremises());
    }

    @Test
    void plotsHaveASizeAndCannotCoverOtherLandOrHouses() {
        bank.deposit(company, 0, Money.emeralds(500));
        assertThrows(IllegalArgumentException.class, () -> townHall.buy(company, 10, 10, 13, 20, 0), "4 wide");
        assertThrows(IllegalArgumentException.class, () -> townHall.buy(company, 10, 10, 26, 20, 0), "17 long");
        townHall.buy(company, 10, 10, 17, 17, 0);
        assertThrows(IllegalArgumentException.class, () -> townHall.buy(company, 15, 15, 22, 22, 0));
        townHall.addBuilding(30, 30, 34, 34);
        assertThrows(IllegalArgumentException.class, () -> townHall.buy(company, 28, 28, 35, 35, 0));
        Plot stall = townHall.stalls().get(0);
        assertThrows(IllegalArgumentException.class,
                () -> townHall.buy(company, stall.x1(), stall.z1(), stall.x1() + 5, stall.z1() + 5, 0));
    }

    @Test
    void youCannotBuyWhatYouCannotPay() {
        bank.deposit(company, 0, Money.emeralds(10));
        assertThrows(IllegalArgumentException.class, () -> townHall.buy(company, 10, 10, 17, 17, 0));
        assertEquals(Money.emeralds(10), balance());
    }

    @Test
    void theTownHallBuysBackAtThreeQuartersAndTheShopCloses() {
        bank.deposit(company, 0, Money.emeralds(200));
        Plot plot = townHall.buy(company, 10, 10, 17, 17, 0);
        Shop shop = new Shop("bakery", DefaultCatalog.FOOD);
        townHall.placeShop(company, shop, plot);
        long got = townHall.sellBack(company, plot, 0);
        assertEquals(Money.emeralds(72), got);
        assertEquals(Money.emeralds(176), balance());
        assertFalse(shop.hasPremises());
        assertNull(plot.holder());
        // Land the town hall took back is for sale again.
        townHall.buy(company, 10, 10, 17, 17, 1);
    }

    // ---- rent and tax

    @Test
    void stallRentAndLandTaxAreBilledWeeklyAndGoToTheTreasury() {
        bank.deposit(company, 0, Money.emeralds(200));
        townHall.rentStall(company, 0).orElseThrow();
        townHall.buy(company, 10, 10, 17, 17, 0);
        long treasury = village.treasury();
        for (int d = 1; d <= 8; d++) morning(d);
        assertEquals(Money.emeralds(200 - 96 - 5) - Math.round(Money.emeralds(96) * 0.01), balance());
        assertEquals(treasury + Money.emeralds(5) + Math.round(Money.emeralds(96) * 0.01), village.treasury());
    }

    @Test
    void whenAllStallsAreTakenThereIsNone() {
        UUID other = UUID.randomUUID();
        bank.openAccount(other);
        assertTrue(townHall.rentStall(company, 0).isPresent());
        assertTrue(townHall.rentStall(other, 0).isPresent());
        assertTrue(townHall.rentStall(UUID.randomUUID(), 0).isEmpty());
    }

    @Test
    void leavingAStallKeepsItToTheEndOfThePaidWeek() {
        bank.deposit(company, 0, Money.emeralds(100));
        Plot stall = townHall.rentStall(company, 0).orElseThrow();
        for (int d = 1; d <= 3; d++) morning(d);
        townHall.leaveStall(stall, 3);
        for (int d = 4; d <= 6; d++) morning(d);
        assertEquals(company, stall.holder());
        morning(7);
        assertNull(stall.holder());
        assertTrue(noticed(TownHallNotice.Kind.STALL_LEFT));
        morning(8);
        assertEquals(Money.emeralds(95), balance(), "one week of rent and no more");
    }

    // ---- not paying

    @Test
    void aStallIsLostAtTheFirstFailedRent() {
        Plot stall = townHall.rentStall(company, 0).orElseThrow();
        Shop shop = new Shop("bakery", DefaultCatalog.FOOD);
        townHall.placeShop(company, shop, stall);
        for (int d = 1; d <= 20; d++) morning(d);
        assertTrue(noticed(TownHallNotice.Kind.STALL_LOST));
        assertNull(stall.holder());
        assertFalse(shop.hasPremises());
        assertFalse(registry.isListedBy(company, townHall.source()), "losing the stall is the whole punishment");
    }

    @Test
    void unpaidLandTaxGoesWarningRegisterAndThenTheTownHallTakesThePlot() {
        bank.deposit(company, 0, Money.emeralds(96));
        Plot plot = townHall.buy(company, 10, 10, 17, 17, 0);
        Shop shop = new Shop("bakery", DefaultCatalog.FOOD);
        townHall.placeShop(company, shop, plot);
        int warned = -1, registered = -1, reclaimed = -1;
        for (int d = 1; d <= 60 && reclaimed < 0; d++) {
            morning(d);
            for (TownHallNotice n : notices) {
                if (n.kind() == TownHallNotice.Kind.TAX_WARNING && warned < 0) warned = d;
                if (n.kind() == TownHallNotice.Kind.REGISTERED && registered < 0) registered = d;
                if (n.kind() == TownHallNotice.Kind.RECLAIMED && reclaimed < 0) reclaimed = d;
            }
        }
        assertTrue(warned > 0 && registered > warned && reclaimed > registered,
                warned + " " + registered + " " + reclaimed);
        assertTrue(registry.isListedBy(company, townHall.source()));
        assertNull(plot.holder());
        assertFalse(shop.hasPremises());
        // Once the land is gone there is nothing left to owe: the register clears two weeks later.
        for (int d = reclaimed + 1; d <= reclaimed + 15; d++) morning(d);
        assertFalse(registry.isListedBy(company, townHall.source()));
    }

    @Test
    void whileOwingTheTownHallYouCannotBuyOrRent() {
        bank.deposit(company, 0, Money.emeralds(96));
        townHall.buy(company, 10, 10, 17, 17, 0);
        for (int d = 1; d <= 16; d++) morning(d);
        assertTrue(townHall.owes(company));
        bank.deposit(company, 16, Money.emeralds(100));
        assertThrows(IllegalArgumentException.class, () -> townHall.buy(company, 30, 30, 37, 37, 16));
        assertThrows(IllegalArgumentException.class, () -> townHall.rentStall(company, 16));
    }

    // ---- mortgage

    @Test
    void aPlotBacksAMortgageAndCannotBeSoldWhileItDoes() {
        bank.deposit(company, 0, Money.emeralds(100));
        Plot plot = townHall.buy(company, 10, 10, 17, 17, 0);
        var collateral = townHall.collateral(plot);
        assertEquals(Money.emeralds(96), collateral.value());
        var offer = bank.offer(company, 16, collateral, 0).orElseThrow();
        assertEquals(Math.round(Money.emeralds(96) * 0.6), offer.maxAmount());
        bank.takeLoan(company, offer.maxAmount(), 26, 16, collateral, 0);
        assertThrows(IllegalArgumentException.class, () -> townHall.sellBack(company, plot, 0));
        assertThrows(IllegalArgumentException.class,
                () -> townHall.collateral(townHall.rentStall(company, 0).orElseThrow()));
    }

    @Test
    void whenTheBankSeizesAMortgageThePlotGoesBackToTheTownHall() {
        bank.deposit(company, 0, Money.emeralds(96));
        Plot plot = townHall.buy(company, 10, 10, 17, 17, 0);
        Shop shop = new Shop("bakery", DefaultCatalog.FOOD);
        townHall.placeShop(company, shop, plot);
        var collateral = townHall.collateral(plot);
        Loan loan = bank.takeLoan(company, Money.emeralds(10), 26, 16, collateral, 0);
        bank.withdraw(company, 0, balance()); // spends it all: installments will fail
        for (int d = 1; d <= 60 && loan.status() == Loan.Status.ACTIVE; d++) {
            for (var n : bank.startDay(d)) {
                if (n.kind() == io.github.marcbalastegui.busybusiness.core.bank.Notice.Kind.SEIZURE) {
                    townHall.onSeizure(loan, d, notices);
                }
            }
            notices.addAll(townHall.morning(d));
        }
        assertEquals(Loan.Status.SEIZED, loan.status());
        assertTrue(noticed(TownHallNotice.Kind.SEIZED_BY_BANK));
        assertNull(plot.holder());
        assertFalse(shop.hasPremises());
    }

    // ---- the bakery

    @Test
    void theScenarioBakeryPaysItsRentToTheTreasury() {
        var r = new BankScenario("stall").run(catalog, tuning, BankTuning.defaults());
        assertFalse(r.lostPremises());
        assertTrue(r.landCosts() >= Money.emeralds(5 * 8), "8 weeks of rent in 60 days");
        assertTrue(r.treasuryIn() >= r.landCosts());
    }

    @Test
    void aPlayerWhoStopsPayingLosesTheirPlot() {
        var r = new BankScenario("defaulter").days(120).premises(BankScenario.Premises.OUTSKIRTS)
                .playerTakesEverythingFrom(30).run(catalog, tuning, BankTuning.defaults());
        assertTrue(r.lostPremises());
    }

    @Test
    void atTheStartTheCentreIsOutOfReachButAStallLeadsThere() {
        assertThrows(IllegalArgumentException.class, () -> new BankScenario("day 0").premises(BankScenario.Premises.CENTRE)
                .run(catalog, tuning, BankTuning.defaults()), "the grant and the first loan do not cover 96");
        var stall = new BankScenario("stall").days(180).run(catalog, tuning, BankTuning.defaults());
        var grow = new BankScenario("grow").days(180).buyCentreWhenAffordable(Money.emeralds(30))
                .run(catalog, tuning, BankTuning.defaults());
        assertTrue(grow.boughtDay() > 0);
        assertFalse(grow.lostPremises(), "moving out of the stall does not close the shop");
        long buyBack = Math.round(grow.landPrice() * land.buyBackRate());
        assertTrue(grow.finalBalance() + buyBack > stall.finalBalance(),
                "even valued at what the town hall would pay, buying beats renting");
    }

    @Test
    void movingAShopToItsNewPlotKeepsItOpenWhenTheStallIsLeft() {
        bank.deposit(company, 0, Money.emeralds(200));
        Plot stall = townHall.rentStall(company, 0).orElseThrow();
        Shop shop = new Shop("bakery", DefaultCatalog.FOOD);
        townHall.placeShop(company, shop, stall);
        Plot plot = townHall.buy(company, 10, 10, 17, 17, 3);
        townHall.placeShop(company, shop, plot);
        townHall.leaveStall(stall, 3);
        for (int d = 1; d <= 8; d++) morning(d);
        assertNull(stall.holder());
        assertTrue(shop.hasPremises());
        assertEquals(1.0, shop.reach());
    }
}
