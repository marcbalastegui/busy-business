package io.github.marcbalastegui.busybusiness.core.village;

import io.github.marcbalastegui.busybusiness.core.econ.Catalog;
import io.github.marcbalastegui.busybusiness.core.econ.DefaultCatalog;
import io.github.marcbalastegui.busybusiness.core.econ.Money;
import io.github.marcbalastegui.busybusiness.core.econ.Tuning;
import io.github.marcbalastegui.busybusiness.core.shop.Shop;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** What villagers buy only when it is on sale and they have money to spare: what comes from the tribe. */
class TreatTest {
    private final Catalog catalog = DefaultCatalog.create();
    private final Village village = new Village("Aldea", catalog, Tuning.defaults());
    private final Shop shop = new Shop("Cosas de la tribu", DefaultCatalog.FOOD);
    private int people;

    private Villager add(String trade, double emeralds) {
        Villager v = new Villager(new UUID(1, ++people), catalog.profession("minecraft:" + trade).orElseThrow(), Money.emeralds(emeralds));
        village.addVillager(v);
        return v;
    }

    private void sell(String good, int units) {
        shop.setSectors(Set.of(DefaultCatalog.FOOD, DefaultCatalog.MATERIALS));
        shop.setPrice(good, catalog.good(good).baseValue());
        shop.stock(good, units);
        if (village.shops().isEmpty()) village.addShop(shop);
    }

    @Test
    void nobodyAsksForWhatNobodySells() {
        Villager rich = add("fletcher", 50);
        for (String good : List.of(DefaultCatalog.COCOA, DefaultCatalog.MELON, DefaultCatalog.FEATHER)) {
            assertFalse(village.lacks(rich.id()).contains(good));
            assertFalse(village.shortages().containsKey(good));
        }
        sell(DefaultCatalog.COCOA, 5);
        assertTrue(village.lacks(rich.id()).contains(DefaultCatalog.COCOA));
        assertFalse(village.lacks(rich.id()).contains(DefaultCatalog.MELON));
    }

    @Test
    void onlyWhoHasMoneyToSpareBuysThem() {
        Villager rich = add("nitwit", 50), poor = add("nitwit", 0.2);
        sell(DefaultCatalog.COCOA, 20);
        village.simulateDay(new Random(1));
        assertTrue(rich.atHome(DefaultCatalog.COCOA) > 0);
        assertEquals(0, poor.atHome(DefaultCatalog.COCOA));
    }

    @Test
    void eachTradeItsOwn() {
        Villager fletcher = add("fletcher", 50), shepherd = add("shepherd", 50), mason = add("mason", 50);
        sell(DefaultCatalog.FEATHER, 20);
        sell(DefaultCatalog.RED_DYE, 20);
        village.simulateDay(new Random(2));
        assertTrue(fletcher.atHome(DefaultCatalog.FEATHER) > 0 && fletcher.atHome(DefaultCatalog.RED_DYE) == 0);
        assertTrue(shepherd.atHome(DefaultCatalog.RED_DYE) > 0 && shepherd.atHome(DefaultCatalog.FEATHER) == 0);
        assertTrue(mason.atHome(DefaultCatalog.FEATHER) == 0 && mason.atHome(DefaultCatalog.RED_DYE) == 0);
    }

    @Test
    void theyUseThemUpAndBuyAgain() {
        add("nitwit", 50);
        sell(DefaultCatalog.COCOA, 50);
        Random random = new Random(3);
        village.simulateDay(random);
        int first = 50 - shop.stockOf(DefaultCatalog.COCOA);
        assertTrue(first > 0);
        for (int i = 0; i < 40; i++) village.simulateDay(random);
        assertTrue(50 - shop.stockOf(DefaultCatalog.COCOA) > 2 * first);
    }

    @Test
    void runningOutOfThemDoesTheShopNoHarm() {
        Villager only = add("farmer", 50); // grows their own food: nothing else to complain about here
        only.setOpinion(shop.id(), 50);
        shop.setPrice(DefaultCatalog.COCOA, 40);
        sell(DefaultCatalog.COCOA, 0);
        village.simulateDay(new Random(4));
        assertEquals(0, shop.closeDay().missedCount(DefaultCatalog.COCOA, io.github.marcbalastegui.busybusiness.core.shop.ShopDayLedger.Missed.OUT_OF_STOCK));
    }

    @Test
    void whatTheyHaveAtHomeIsSaved() {
        Villager v = add("nitwit", 50);
        sell(DefaultCatalog.COCOA, 20);
        village.simulateDay(new Random(5));
        double cocoa = v.atHome(DefaultCatalog.COCOA);
        assertTrue(cocoa > 0);
        assertEquals(cocoa, Villager.restore(v.snapshot(), v.profession()).atHome(DefaultCatalog.COCOA));
    }

    /** With a shop full of treats, the village eats as well as without it. */
    @Test
    void nobodyGoesHungryForATreat() {
        for (int i = 0; i < 12; i++) add(i % 3 == 0 ? "librarian" : "nitwit", 5);
        sell(Village.FOOD, 0);
        sell(DefaultCatalog.COCOA, 0);
        sell(DefaultCatalog.MELON, 0);
        Random random = new Random(6);
        int hungry = 0;
        for (int i = 0; i < 100; i++) {
            for (String good : shop.prices().keySet()) shop.stock(good, Math.max(0, 60 - shop.stockOf(good)));
            hungry += village.simulateDay(random).hungry();
        }
        assertEquals(0, hungry);
    }
}
