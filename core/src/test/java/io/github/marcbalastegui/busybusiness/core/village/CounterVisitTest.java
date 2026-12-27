package io.github.marcbalastegui.busybusiness.core.village;

import io.github.marcbalastegui.busybusiness.core.econ.Catalog;
import io.github.marcbalastegui.busybusiness.core.econ.DefaultCatalog;
import io.github.marcbalastegui.busybusiness.core.econ.Money;
import io.github.marcbalastegui.busybusiness.core.econ.Tuning;
import io.github.marcbalastegui.busybusiness.core.shop.Shop;
import org.junit.jupiter.api.Test;

import java.util.Random;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Buying at the counter while the player is there (DESIGN.md 4.3, the hybrid purchases). */
class CounterVisitTest {
    private final Catalog catalog = DefaultCatalog.create();
    private final Tuning tuning = Tuning.defaults();
    private static final String BREAD = Village.FOOD;

    private Village village(int nitwits) {
        Village village = new Village("test", catalog, tuning);
        var nitwit = catalog.profession("minecraft:nitwit").orElseThrow();
        for (int i = 0; i < nitwits; i++) village.addVillager(new Villager(new UUID(0, i), nitwit, Money.emeralds(10)));
        return village;
    }

    private Shop bakery(double priceFactor, int stock) {
        Shop shop = new Shop("bakery", DefaultCatalog.FOOD);
        shop.setPrice(BREAD, Math.round(catalog.good(BREAD).baseValue() * priceFactor));
        shop.stock(BREAD, stock);
        shop.setStaffed(true); // open all day, so the day's shopping finds it open too
        return shop;
    }

    @Test
    void aCustomerAtTheCounterBuysThereAndThen() {
        Village village = village(1);
        Shop shop = bakery(1.0, 50);
        village.addShop(shop);
        UUID id = new UUID(0, 0);
        long purse = village.villager(id).orElseThrow().purse();
        assertTrue(village.wantsFrom(id, shop), "a nitwit wants bread");

        Village.CounterVisit visit = village.visitCounter(id, shop, new Random(1));
        assertTrue(visit.boughtSomething(), "bought bread");
        int units = visit.bought().get(BREAD);
        assertEquals(50 - units, shop.stockOf(BREAD), "out of the storeroom");
        assertEquals(units * shop.offer(BREAD).orElseThrow(), shop.till(), "into the till");
        assertEquals(purse - shop.till(), village.villager(id).orElseThrow().purse(), "out of the purse");
        assertEquals(1, shop.today().customers(), "on the day's page");
        assertFalse(village.wantsFrom(id, shop), "already been today");
    }

    @Test
    void whoLeavesEmptyHandedSaysWhy() {
        for (boolean dear : new boolean[] {false, true}) {
            Village village = village(1);
            Shop shop = bakery(dear ? 3.0 : 1.0, dear ? 50 : 0);
            village.addShop(shop);
            Village.CounterVisit visit = village.visitCounter(new UUID(0, 0), shop, new Random(1));
            assertTrue(visit.disappointed() && !visit.boughtSomething());
            assertEquals(dear ? Diary.Kind.TOO_DEAR : Diary.Kind.SOLD_OUT, visit.why());
            assertEquals(BREAD, visit.what());
        }
    }

    @Test
    void withTheNewsOfAStormTheyComeBackForAnUmbrella() {
        String umbrella = io.github.marcbalastegui.busybusiness.core.econ.DefaultCatalog.UMBRELLA;
        Village village = village(12);
        Shop shop = bakery(1.0, 500);
        shop.setSectors(java.util.Set.of("food", "tools"));
        shop.stock(umbrella, 20);
        village.addShop(shop);
        for (int i = 0; i < 12; i++) village.visitCounter(new UUID(0, i), shop, new Random(i));
        village.setWeather(io.github.marcbalastegui.busybusiness.core.town.Storms.Weather.WARNED);
        shop.setPrice(umbrella, io.github.marcbalastegui.busybusiness.core.econ.Money.emeralds(2));
        for (int i = 0; i < 12; i++) if (village.wantsFrom(new UUID(0, i), shop)) village.visitCounter(new UUID(0, i), shop, new Random(i));
        assertTrue(shop.stockOf(umbrella) < 20, "sold to those who had been already");
    }

    @Test
    void theDayBeforeAStormTheyTakeMoreAtTheCounter() {
        int[] units = new int[2];
        for (int k = 0; k < 2; k++) {
            Village village = village(1);
            Shop shop = bakery(0.5, 50);
            village.addShop(shop);
            if (k == 1) village.setWeather(io.github.marcbalastegui.busybusiness.core.town.Storms.Weather.WARNED);
            units[k] = village.visitCounter(new UUID(0, 0), shop, new Random(1)).bought().getOrDefault(BREAD, 0);
        }
        assertTrue(units[1] > units[0], units[1] + " and " + units[0]);
    }

    @Test
    void whatAVillagerLacksIsWhatTheyWouldBuy() {
        Village village = village(1);
        village.addVillager(new Villager(new UUID(0, 9), catalog.profession("minecraft:farmer").orElseThrow(), 100));
        UUID id = new UUID(0, 0);
        assertEquals(java.util.List.of(BREAD), village.lacks(id), "an empty pantry");
        assertFalse(village.lacks(new UUID(0, 9)).contains(BREAD), "a farmer makes their own");
        Shop shop = bakery(1.0, 50);
        village.addShop(shop);
        village.visitCounter(id, shop, new Random(1));
        assertTrue(village.lacks(id).isEmpty(), "bought: nothing missing");
        assertTrue(village.lacks(new UUID(7, 7)).isEmpty(), "nobody by that name");
    }

    @Test
    void whatWasBoughtAtTheCounterIsNotBoughtAgainThatDay() {
        // Two identical villages: in one the customers buy at the counter first, in the other only the day runs.
        Village counter = village(4);
        Village day = village(4);
        Shop a = bakery(1.0, 100);
        Shop b = bakery(1.0, 100);
        counter.addShop(a);
        day.addShop(b);
        for (int i = 0; i < 4; i++) counter.visitCounter(new UUID(0, i), a, new Random(i));
        counter.simulateDay(new Random(7));
        day.simulateDay(new Random(7));
        assertEquals(b.stockOf(BREAD), a.stockOf(BREAD), "the same bread is sold, at the counter or not");
        assertEquals(b.till(), a.till(), "and the same money comes in");
        assertEquals(b.today().customers(), a.today().customers(), "each customer counts once");
    }

    @Test
    void aShopVisitedAtTheCounterIsNotVisitedAgainThatDay() {
        Village village = village(1);
        Shop shop = bakery(3.0, 50); // far too dear: the customer leaves without buying
        village.addShop(shop);
        UUID id = new UUID(0, 0);
        double before = village.villager(id).orElseThrow().opinionOf(shop.id());
        Village.CounterVisit visit = village.visitCounter(id, shop, new Random(1));
        assertFalse(visit.boughtSomething());
        assertTrue(visit.disappointed(), "too dear");
        double after = village.villager(id).orElseThrow().opinionOf(shop.id());
        assertTrue(after < before, "the opinion drops once");
        village.simulateDay(new Random(2));
        assertEquals(1, shop.today().customers(), "the evening does not bring them back");
        assertEquals(50, shop.stockOf(BREAD), "nothing sold");
    }

    @Test
    void aShopOutsideTheirNeedsIsNotWanted() {
        Village village = village(1);
        Shop tools = new Shop("forge", DefaultCatalog.TOOLS);
        tools.setStaffed(true);
        village.addShop(tools);
        assertFalse(village.wantsFrom(new UUID(0, 0), tools), "a nitwit needs no tools");
    }
}
