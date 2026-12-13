package io.github.marcbalastegui.busybusiness.core;

import io.github.marcbalastegui.busybusiness.core.econ.Catalog;
import io.github.marcbalastegui.busybusiness.core.econ.DefaultCatalog;
import io.github.marcbalastegui.busybusiness.core.econ.Good;
import io.github.marcbalastegui.busybusiness.core.econ.Money;
import io.github.marcbalastegui.busybusiness.core.econ.Need;
import io.github.marcbalastegui.busybusiness.core.econ.Profession;
import io.github.marcbalastegui.busybusiness.core.econ.Tuning;
import io.github.marcbalastegui.busybusiness.core.sim.Scenario;
import io.github.marcbalastegui.busybusiness.core.sim.Simulator;
import io.github.marcbalastegui.busybusiness.core.shop.Shop;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EconomyTest {
    private final Catalog catalog = DefaultCatalog.create();
    private final Tuning tuning = Tuning.defaults();
    private static final String BREAD = Scenario.BREAD;

    @Test
    void sameSeedGivesSameResult() {
        var a = new Scenario("a").seed(7).run(catalog, tuning);
        var b = new Scenario("b").seed(7).run(catalog, tuning);
        assertEquals(a.days(), b.days());
    }

    @Test
    void villagersNeverEndUpWithNegativePurse() {
        for (Scenario s : Simulator.standardScenarios()) {
            for (var day : s.run(catalog, tuning).days()) {
                assertTrue(day.averagePurse() >= 0, "negative purse in " + s);
            }
        }
    }

    @Test
    void overpricedShopSellsFewerUnits() {
        var fair = new Scenario("fair").run(catalog, tuning);
        var dear = new Scenario("dear").priceFactor(2.5).run(catalog, tuning);
        assertTrue(dear.totalSold() < fair.totalSold(),
                "dear " + dear.totalSold() + " should be below fair " + fair.totalSold());
    }

    @Test
    void floodingTheMarketDoesNotSellMore() {
        // Saturation: villagers only buy what they use, so ten times the stock does not mean ten times the sales.
        var normal = new Scenario("normal").run(catalog, tuning);
        var flood = new Scenario("flood").dailyDelivery(200).run(catalog, tuning);
        assertTrue(flood.totalSold() <= normal.totalSold() * 1.1,
                "flood " + flood.totalSold() + " vs normal " + normal.totalSold());
    }

    @Test
    void lonjaGoesUpWhenNobodySellsBread() {
        var none = new Scenario("none").noShop().run(catalog, tuning);
        assertTrue(none.last().lonjaPrice() > catalog.good(BREAD).baseValue());
    }

    @Test
    void lonjaGoesDownWhenBreadPilesUp() {
        var flood = new Scenario("flood").dailyDelivery(200).run(catalog, tuning);
        assertTrue(flood.last().lonjaPrice() < catalog.good(BREAD).baseValue());
    }

    @Test
    void hungryVillagersStillBuyWhenItIsDear() {
        var dear = new Scenario("dear").priceFactor(2.5).run(catalog, tuning);
        assertTrue(dear.totalSold() > 0);
    }

    @Test
    void closedShopSellsNothingOnHolidays() {
        var holidays = new Scenario("holidays").closedOnDay(d -> d >= 10 && d <= 16).run(catalog, tuning);
        for (var day : holidays.days()) {
            if (day.day() >= 10 && day.day() <= 16) assertEquals(0, day.sold());
        }
    }

    @Test
    void shopNeverSellsMoreThanItHas() {
        Shop shop = new Shop("test", DefaultCatalog.FOOD);
        shop.setPrice(BREAD, Money.emeralds(1));
        shop.stock(BREAD, 3);
        assertEquals(3, shop.sell(BREAD, 10));
        assertEquals(0, shop.stockOf(BREAD));
        assertEquals(Money.emeralds(3), shop.till());
        assertTrue(shop.offer(BREAD).isEmpty());
        assertEquals(Money.emeralds(3), shop.emptyTill());
        assertEquals(0, shop.till());
    }

    @Test
    void closedShopOffersNothing() {
        Shop shop = new Shop("test", DefaultCatalog.FOOD);
        shop.setPrice(BREAD, Money.emeralds(1));
        shop.stock(BREAD, 5);
        shop.setClosedForHolidays(true);
        assertFalse(shop.offer(BREAD).isPresent());
        assertEquals(0, shop.sell(BREAD, 1));
    }

    @Test
    void breadGoesBadAfterItsShelfLifeAndOldestIsSoldFirst() {
        Shop shop = new Shop("test", DefaultCatalog.FOOD);
        shop.setPrice(BREAD, Money.emeralds(1));
        shop.stock(BREAD, 5);                      // day 0
        for (int d = 0; d < 2; d++) {
            shop.discardExpired(catalog::shelfLife);
            shop.closeDay();
        }
        shop.stock(BREAD, 3);                      // day 2
        assertEquals(2, shop.sell(BREAD, 2));      // from the day-0 batch
        shop.discardExpired(catalog::shelfLife);
        shop.closeDay();
        shop.discardExpired(catalog::shelfLife);   // night of day 3: the day-0 bread is 4 days old
        assertEquals(3, shop.today().spoiledCount(BREAD));
        assertEquals(3, shop.stockOf(BREAD));
    }

    @Test
    void batchesTellHowManyDaysTheyCanStillBeSold() {
        Shop shop = new Shop("test", DefaultCatalog.FOOD);
        shop.stock(BREAD, 5);                      // day 0: bread keeps 4 days, sold today and the next 3
        shop.closeDay();
        shop.stock(BREAD, 2);                      // day 1
        var batches = shop.batchesOf(BREAD, catalog.shelfLife(BREAD));
        assertEquals(2, batches.size());
        assertEquals(new Shop.BatchView(5, 2), batches.get(0), "oldest first");
        assertEquals(new Shop.BatchView(2, 3), batches.get(1));
        shop.closeDay();
        shop.closeDay();
        assertEquals(0, shop.batchesOf(BREAD, catalog.shelfLife(BREAD)).get(0).daysLeft(), "goes bad tonight");
        assertEquals(-1, shop.batchesOf(BREAD, 0).get(0).daysLeft(), "never goes bad");
    }

    @Test
    void goodsWithoutShelfLifeNeverGoBad() {
        Shop shop = new Shop("tools", DefaultCatalog.TOOLS);
        shop.stock("minecraft:iron_hoe", 2);
        for (int d = 0; d < 100; d++) {
            shop.discardExpired(catalog::shelfLife);
            shop.closeDay();
        }
        assertEquals(2, shop.stockOf("minecraft:iron_hoe"));
    }

    @Test
    void farmersEatTheirOwnBreadWithoutAShop() {
        var none = new Scenario("none").noShop().run(catalog, tuning);
        // 11 of the 16 villagers are not farmers: only they go hungry.
        assertEquals(11, none.last().hungry());
    }

    @Test
    void professionWithUnknownGoodIsRejected() {
        Catalog c = new Catalog().addGood(new Good("minecraft:bread", "food", 50));
        assertThrows(IllegalArgumentException.class, () -> c.addProfession(
                new Profession("x", 100, List.of(new Need("minecraft:cake", 1, 1, 1)))));
    }
}
