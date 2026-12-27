package io.github.marcbalastegui.busybusiness.core.town;

import io.github.marcbalastegui.busybusiness.core.econ.DefaultCatalog;
import io.github.marcbalastegui.busybusiness.core.econ.Money;
import io.github.marcbalastegui.busybusiness.core.econ.Tuning;
import io.github.marcbalastegui.busybusiness.core.shop.Shop;
import io.github.marcbalastegui.busybusiness.core.village.Village;
import io.github.marcbalastegui.busybusiness.core.village.Villager;
import org.junit.jupiter.api.Test;

import java.util.Random;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class StormsTest {
    private static final String BREAD = "minecraft:bread", UMBRELLA = DefaultCatalog.UMBRELLA;

    @Test
    void oneStormASeasonAtMostAndNotOnTheHoliday() {
        int storms = 0, floods = 0, seasons = 0;
        int[] levels = new int[4];
        for (long seed = 0; seed < 200; seed++) {
            for (int s = 0; s < 8; s++, seasons++) {
                int first = s * Calendar.SEASON;
                var storm = Storms.ofSeason(seed, first);
                assertEquals(storm, Storms.ofSeason(seed, first + 27), "the same whatever the day it is asked");
                if (storm.isEmpty()) continue;
                storms++;
                if (storm.get().flood()) floods++;
                levels[storm.get().level()]++;
                int day = Calendar.dayOfSeason(storm.get().day());
                assertEquals(s, storm.get().day() / Calendar.SEASON);
                assertTrue(day >= 9 && day <= 26, "day " + day);
                assertFalse(Calendar.isHoliday(storm.get().day(), TownTuning.defaults()));
            }
        }
        assertEquals(0.575, storms / (double) seasons, 0.05);
        assertEquals(0.4, floods / (double) storms, 0.06);
        assertEquals(storms - floods, levels[0], "level 0 is only rain");
        assertEquals(0.4, levels[1] / (double) floods, 0.08);
        assertEquals(0.4, levels[2] / (double) floods, 0.08);
        assertEquals(0.2, levels[3] / (double) floods, 0.08);
        assertTrue(Storms.spoilt(0) == 0 && Storms.spoilt(1) < Storms.spoilt(2) && Storms.spoilt(2) < Storms.spoilt(3));
    }

    private static Village village(Shop shop, int people) {
        Village v = new Village("Test", DefaultCatalog.create(), Tuning.defaults());
        for (int i = 0; i < people; i++) {
            v.addVillager(new Villager(new UUID(7, i), DefaultCatalog.create().profession("minecraft:nitwit").orElseThrow(), Money.emeralds(20)));
        }
        shop.setSectors(java.util.Set.of(DefaultCatalog.FOOD, DefaultCatalog.TOOLS, DefaultCatalog.MATERIALS));
        shop.setStaffed(true);
        v.addShop(shop);
        return v;
    }

    @Test
    void umbrellasSellTheDayBeforeAndNotInFairWeather() {
        Shop shop = new Shop("Shop", DefaultCatalog.TOOLS);
        Village v = village(shop, 60);
        shop.stock(UMBRELLA, 100);
        shop.stock(BREAD, 2000);
        shop.setPrice(UMBRELLA, Money.emeralds(2));
        shop.setPrice(BREAD, Money.emeralds(0.5));
        v.simulateDay(new Random(1));
        assertEquals(100, shop.stockOf(UMBRELLA), "nobody wants one in fair weather");
        v.setWeather(Storms.Weather.WARNED);
        v.simulateDay(new Random(2));
        int sold = 100 - shop.stockOf(UMBRELLA);
        assertTrue(sold >= 20 && sold <= 40, "half of them: " + sold);
        assertEquals(sold, v.villagers().stream().filter(x -> v.hasUmbrella(x.id())).count());
        // They keep it when the game is saved, whatever their trade.
        Village again = Village.restore(v.snapshot(), DefaultCatalog.create(), Tuning.defaults());
        assertEquals(sold, again.villagers().stream().filter(x -> again.hasUmbrella(x.id())).count());
        v.setWeather(Storms.Weather.STORM);
        v.simulateDay(new Random(3));
        long left = v.villagers().stream().filter(x -> v.hasUmbrella(x.id())).count();
        assertTrue(left < sold && left > sold / 3, "the wind took some: " + left + " of " + sold);
        v.setWeather(Storms.Weather.FAIR);
        assertTrue(v.villagers().stream().noneMatch(x -> v.lacks(x.id()).contains(UMBRELLA)), "and nobody thinks of it any more");
    }

    @Test
    void inTheDesertItIsScarvesTheyWant() {
        Shop shop = new Shop("Shop", DefaultCatalog.TOOLS);
        Village v = village(shop, 60);
        shop.stock(UMBRELLA, 100);
        shop.stock(DefaultCatalog.SCARF, 100);
        shop.stock(BREAD, 2000);
        shop.setPrice(UMBRELLA, Money.emeralds(2));
        shop.setPrice(DefaultCatalog.SCARF, Money.emeralds(1.5));
        shop.setPrice(BREAD, Money.emeralds(0.5));
        v.setDry(true);
        v.setWeather(Storms.Weather.WARNED);
        v.simulateDay(new Random(2));
        int sold = 100 - shop.stockOf(DefaultCatalog.SCARF);
        assertTrue(sold >= 20 && sold <= 40, "half of them: " + sold);
        assertEquals(100, shop.stockOf(UMBRELLA), "and nobody an umbrella");
        assertEquals(sold, v.villagers().stream().filter(x -> v.hasCover(x.id())).count());
        Village again = Village.restore(v.snapshot(), DefaultCatalog.create(), Tuning.defaults());
        again.setDry(true);
        assertEquals(sold, again.villagers().stream().filter(x -> again.hasCover(x.id())).count(), "kept when the game is saved");
    }

    @Test
    void aStormEmptiesTheShop() {
        int[] sold = new int[2];
        for (int k = 0; k < 2; k++) {
            Shop shop = new Shop("Shop", DefaultCatalog.FOOD);
            Village v = village(shop, 100);
            shop.stock(BREAD, 5000);
            shop.setPrice(BREAD, Money.emeralds(0.5));
            v.simulateDay(new Random(1));
            v.simulateDay(new Random(2));
            int before = shop.stockOf(BREAD);
            v.setWeather(k == 0 ? Storms.Weather.FAIR : Storms.Weather.STORM);
            v.simulateDay(new Random(3));
            sold[k] = before - shop.stockOf(BREAD);
        }
        assertTrue(sold[1] < sold[0] * 0.75, sold[1] + " in the storm, " + sold[0] + " without it");
    }

    @Test
    void whatTheWaterSpoilsGoesInTheBook() {
        Shop shop = new Shop("Shop", DefaultCatalog.FOOD);
        shop.stock(BREAD, 40);
        assertEquals(14, shop.spoil(BREAD, 14));
        assertEquals(26, shop.stockOf(BREAD));
        assertEquals(14, shop.today().spoiledCount(BREAD));
        assertTrue(Storms.spoils(BREAD));
        assertFalse(Storms.spoils("minecraft:iron_ingot"));
    }
}
