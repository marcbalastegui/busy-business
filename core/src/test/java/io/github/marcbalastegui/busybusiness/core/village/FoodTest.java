package io.github.marcbalastegui.busybusiness.core.village;

import io.github.marcbalastegui.busybusiness.core.econ.Catalog;
import io.github.marcbalastegui.busybusiness.core.econ.DefaultCatalog;
import io.github.marcbalastegui.busybusiness.core.econ.Tuning;
import io.github.marcbalastegui.busybusiness.core.shop.Shop;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Random;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Bread, carrots and potatoes compete for the same meals (DESIGN.md 5). */
class FoodTest {
    private static final String BREAD = "minecraft:bread";
    private static final String CARROT = "minecraft:carrot";
    private static final String POTATO = "minecraft:potato";

    private final Catalog catalog = DefaultCatalog.create();
    private Village village;
    private Shop shop;

    @BeforeEach
    void setUp() {
        village = new Village("test", catalog, Tuning.defaults());
        for (int i = 0; i < 20; i++) {
            village.addVillager(new Villager(new UUID(2, i), catalog.profession(Village.JOBLESS).orElseThrow(), 5_00));
        }
        shop = new Shop("shop", DefaultCatalog.FOOD);
        village.addShop(shop);
    }

    private void sell(String good, long price, int units) {
        shop.setPrice(good, price);
        shop.stock(good, units);
    }

    @Test
    void theyBuyTheCheapestPerMeal() {
        sell(BREAD, 50, 500);
        sell(CARROT, 20, 500); // 0.40 a meal
        var report = village.simulateDay(new Random(1));
        assertTrue(report.bought().getOrDefault(CARROT, 0) > 0);
        assertEquals(0, report.bought().getOrDefault(BREAD, 0));
    }

    @Test
    void atTheSameCostEachFancyDiffers() {
        sell(BREAD, 50, 500);
        sell(CARROT, 25, 500);
        sell(POTATO, 25, 500);
        var report = village.simulateDay(new Random(1));
        for (String food : new String[]{BREAD, CARROT, POTATO}) {
            assertTrue(report.bought().getOrDefault(food, 0) > 0, food);
        }
    }

    @Test
    void twoCarrotsMakeAMealAndNobodyGoesHungryOnThem() {
        sell(CARROT, 25, 5000);
        int bought = 0;
        for (int d = 0; d < 30; d++) {
            var report = village.simulateDay(new Random(d));
            assertEquals(0, report.hungry());
            if (d >= 10) bought += report.bought().getOrDefault(CARROT, 0);
        }
        assertEquals(20 * 2 * 20, bought, "20 villagers, 2 carrots a day, 20 days");
    }

    @Test
    void aDearLoafDoesNotStopThemFromBuyingCarrots() {
        sell(BREAD, 500, 500);
        sell(CARROT, 25, 500);
        var report = village.simulateDay(new Random(1));
        assertTrue(report.bought().getOrDefault(CARROT, 0) > 0);
        assertTrue(village.reputationOf(shop.id()) > 0);
    }

    @Test
    void whoMakesFoodEatsTheirOwn() {
        sell(BREAD, 50, 500);
        sell(CARROT, 25, 500);
        for (String trade : new String[]{"busybusiness:farm_hand", "busybusiness:baker", "minecraft:farmer"}) {
            UUID id = village.villagers().get(0).id();
            village.changeTrade(id, trade);
            assertTrue(!village.wantsFrom(id, shop), trade);
        }
    }
}
