package io.github.marcbalastegui.busybusiness.core.village;

import io.github.marcbalastegui.busybusiness.core.econ.Catalog;
import io.github.marcbalastegui.busybusiness.core.econ.DefaultCatalog;
import io.github.marcbalastegui.busybusiness.core.econ.Money;
import io.github.marcbalastegui.busybusiness.core.econ.Tuning;
import io.github.marcbalastegui.busybusiness.core.shop.Shop;
import io.github.marcbalastegui.busybusiness.core.shop.ShopDayLedger;
import io.github.marcbalastegui.busybusiness.core.sim.Scenario;
import io.github.marcbalastegui.busybusiness.core.sim.Simulator;
import org.junit.jupiter.api.Test;

import java.util.Random;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Reputation and villager spending (DESIGN.md 4.2b). */
class ReputationAndSpendingTest {
    private final Catalog catalog = DefaultCatalog.create();
    private final Tuning tuning = Tuning.defaults();
    private static final String BREAD = Village.FOOD;

    // ---- Helpers: a tiny village with nitwits (they only need bread) ----

    private Village village(int nitwits, long purse) {
        Village village = new Village("test", catalog, tuning);
        var nitwit = catalog.profession("minecraft:nitwit").orElseThrow();
        for (int i = 0; i < nitwits; i++) {
            // No random pantry: everyone starts with half of their target, so they all want bread on day 1.
            village.addVillager(new Villager(new UUID(0, i), nitwit, purse));
        }
        return village;
    }

    private Shop bakery(String name, double priceFactor, int stock) {
        Shop shop = new Shop(name, DefaultCatalog.FOOD);
        shop.setPrice(BREAD, Math.round(catalog.good(BREAD).baseValue() * priceFactor));
        shop.stock(BREAD, stock);
        return shop;
    }

    // ---- The two goals ----

    @Test
    void abusingThePriceNeverBeatsAFairPrice() {
        double bestFair = Double.NEGATIVE_INFINITY;
        double bestAbove = Double.NEGATIVE_INFINITY;
        for (var row : Simulator.priceSweep(catalog, tuning)) {
            if (row.priceFactor() <= tuning.fairPriceRatio()) bestFair = Math.max(bestFair, row.profit());
            else bestAbove = Math.max(bestAbove, row.profit());
        }
        assertTrue(bestAbove < bestFair, "above fair " + bestAbove + " should be below fair " + bestFair);
    }

    @Test
    void villagerPurseLevelsOffInsteadOfGrowing() {
        for (Scenario s : Simulator.standardScenarios()) {
            var r = s.days(60).run(catalog, tuning);
            double day30 = r.days().get(29).averagePurse();
            double later = r.averagePurse(31, 60);
            assertTrue(Math.abs(later - day30) <= day30 * 0.10,
                    r.name() + ": day 30 " + day30 + ", days 31-60 " + later);
            // Before this change purses reached 25 to 40 emeralds in 30 days.
            assertTrue(r.last().averagePurse() < Money.emeralds(20), r.name() + " purse " + r.last().averagePurse());
        }
    }

    // ---- Customers on the page ----

    @Test
    void eachVillagerWhoComesByCountsOnceAsACustomer() {
        Village village = village(5, Money.emeralds(10));
        Shop shop = bakery("bakery", 1.0, 50);
        village.addShop(shop);
        village.simulateDay(new Random(1));
        assertEquals(5, shop.today().customers(), "the five nitwits came for bread");
        ShopDayLedger page = new ShopDayLedger();
        UUID one = new UUID(0, 1);
        page.recordCustomer(one);
        page.recordCustomer(one);
        page.recordCustomer(new UUID(0, 2));
        assertEquals(2, page.customers(), "a villager asking twice is one customer");
    }

    // ---- Reputation rules ----

    @Test
    void overchargedCustomerThinksWorseOfTheShop() {
        Village village = village(1, Money.emeralds(10));
        Shop dear = bakery("dear", 2.0, 50);
        village.addShop(dear);
        Villager v = village.villagers().get(0);
        // Make the price acceptable (hungry), so they buy and judge the deal.
        for (int i = 0; i < 5; i++) v.consumeDay(BREAD);
        village.simulateDay(new Random(1));
        assertTrue(dear.closeDay().totalUnitsSold() > 0, "should have bought");
        assertTrue(v.opinionOf(dear.id()) < 0, "opinion " + v.opinionOf(dear.id()));
    }

    @Test
    void fairPriceImprovesOpinion() {
        Village village = village(1, Money.emeralds(10));
        Shop fair = bakery("fair", 1.0, 50);
        village.addShop(fair);
        village.simulateDay(new Random(1));
        assertTrue(village.villagers().get(0).opinionOf(fair.id()) > 0);
    }

    @Test
    void boycottingVillagerDoesNotBuyEvenWhenHungry() {
        Village village = village(1, Money.emeralds(10));
        Shop shop = bakery("shop", 1.0, 50);
        village.addShop(shop);
        Villager v = village.villagers().get(0);
        v.setOpinion(shop.id(), -90);
        for (int i = 0; i < 5; i++) v.consumeDay(BREAD);
        village.simulateDay(new Random(1));
        ShopDayLedger page = shop.closeDay();
        assertEquals(0, page.totalUnitsSold());
        assertTrue(page.missedCount(BREAD, ShopDayLedger.Missed.DISTRUST) > 0);
    }

    @Test
    void distrustfulVillagerGoesToTheOtherShop() {
        Village village = village(1, Money.emeralds(10));
        Shop cheapButDistrusted = bakery("cheap", 1.0, 50);
        Shop other = bakery("other", 1.2, 50);
        village.addShop(cheapButDistrusted);
        village.addShop(other);
        village.villagers().get(0).setOpinion(cheapButDistrusted.id(), -40);
        village.simulateDay(new Random(1));
        assertEquals(0, cheapButDistrusted.closeDay().totalUnitsSold());
        assertTrue(other.closeDay().totalUnitsSold() > 0);
    }

    @Test
    void regularCustomerAcceptsASlightlyHigherPrice() {
        // Just above what a stranger accepts without hurry, but within the regulars' extra margin.
        long base = catalog.good(BREAD).baseValue();
        double factor = tuning.normalTolerance() * 1.05;

        Village strangers = village(1, Money.emeralds(10));
        Shop a = bakery("a", factor, 50);
        strangers.addShop(a);
        strangers.simulateDay(new Random(1));

        Village regulars = village(1, Money.emeralds(10));
        Shop b = bakery("b", factor, 50);
        regulars.addShop(b);
        regulars.villagers().get(0).setOpinion(b.id(), 50);
        regulars.simulateDay(new Random(1));

        assertTrue(Math.round(base * factor) > Math.round(base * tuning.normalTolerance()));
        assertEquals(0, a.closeDay().totalUnitsSold());
        assertTrue(b.closeDay().totalUnitsSold() > 0);
    }

    @Test
    void opinionsFadeWithTime() {
        Village village = village(1, Money.emeralds(10));
        Shop shop = bakery("shop", 1.0, 0); // sold out: the bakery itself is not what we measure here
        Shop unrelated = new Shop("unrelated", DefaultCatalog.TOOLS);
        village.addShop(shop);
        village.addShop(unrelated);
        Villager v = village.villagers().get(0);
        v.setOpinion(unrelated.id(), -50);
        for (int d = 0; d < 20; d++) village.simulateDay(new Random(d));
        double now = v.opinionOf(unrelated.id());
        assertTrue(now > -50 && now < 0, "opinion " + now);
    }

    @Test
    void holidaysDoNotHurtReputation() {
        var r = new Scenario("holidays").closedOnDay(d -> d >= 10 && d <= 16).run(catalog, tuning);
        double before = r.days().get(8).reputation(); // end of day 9
        double after = r.days().get(15).reputation(); // end of day 16
        assertTrue(after >= before, "before " + before + ", after " + after);
    }

    // ---- Spending ----

    @Test
    void villagersPayTaxIntoTheTreasury() {
        Village village = village(4, 0);
        village.simulateDay(new Random(1));
        assertTrue(village.treasury() > 0);
    }

    @Test
    void treasurySpendsAboveItsReserve() {
        Village village = village(16, 0);
        for (int d = 0; d < 200; d++) village.simulateDay(new Random(d));
        assertEquals(tuning.treasuryReserve(), village.treasury());
        assertTrue(village.publicWorksSpent() > 0);
    }

    @Test
    void richVillagersSpendTheirSavingsAboveTheCushion() {
        Village village = village(1, Money.emeralds(100));
        village.simulateDay(new Random(1));
        Villager v = village.villagers().get(0);
        assertTrue(v.purse() < Money.emeralds(100));
        assertTrue(village.luxurySpent() > 0);
        assertTrue(v.purse() > v.cushion(tuning.cushionDays()));
    }

    @Test
    void poorVillagersDoNotSpendOnLuxuries() {
        Village village = village(1, 0);
        village.simulateDay(new Random(1));
        assertEquals(0, village.luxurySpent());
    }
}
