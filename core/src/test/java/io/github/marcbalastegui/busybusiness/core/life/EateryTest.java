package io.github.marcbalastegui.busybusiness.core.life;

import io.github.marcbalastegui.busybusiness.core.econ.Catalog;
import io.github.marcbalastegui.busybusiness.core.econ.DefaultCatalog;
import io.github.marcbalastegui.busybusiness.core.econ.Money;
import io.github.marcbalastegui.busybusiness.core.econ.Tuning;
import io.github.marcbalastegui.busybusiness.core.sim.LifeScenario;
import io.github.marcbalastegui.busybusiness.core.village.Village;
import io.github.marcbalastegui.busybusiness.core.village.Villager;
import org.junit.jupiter.api.Test;

import java.util.Random;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/** The village's eating house (Marc, 26 Dec). */
class EateryTest {
    private final Catalog catalog = DefaultCatalog.create();
    private Random random;
    private Village village;
    private VillageLife life;

    private void village(int adults, long seed) {
        random = new Random(seed);
        village = new Village("test", catalog, Tuning.defaults());
        LifeScenario.villageOf(adults).forEach((trade, n) -> {
            for (int i = 0; i < n; i++) {
                village.addVillager(new Villager(new UUID(random.nextLong(), random.nextLong()),
                        catalog.profession(trade).orElseThrow(), Money.emeralds(5), random));
            }
        });
        life = life(village);
        life.setBeds(adults + 4);
        life.setPeopleChange(false);
    }

    private VillageLife life(Village v) {
        return new VillageLife(v, catalog, LifeTuning.defaults(), Names.PLAINS, null, (id, good) -> 0);
    }

    private double meals(LocalStore s) {
        return catalog.foods().stream().mapToDouble(f -> s.shop().stockOf(f.id()) * f.meals()).sum();
    }

    @Test
    void aVillageBigEnoughHasOneAndOnlyOne() {
        village(Stores.EATERY_FROM - 1, 1);
        life.morning(1, random);
        assertTrue(life.openEatery(1, true, random).isEmpty(), "too small");
        village(24, 1);
        life.morning(1, random);
        int stores = life.stores().all().size();
        LocalStore s = life.openEatery(1, true, random).orElseThrow();
        assertTrue(s.isEatery());
        assertEquals(stores + 1, life.stores().all().size());
        assertTrue(village.villager(s.keeper()).orElseThrow().worksFullTime());
        assertTrue(meals(s) >= life.stores().diners(), "something to cook: " + meals(s));
        assertTrue(life.openEatery(1, true, random).isEmpty(), "one is enough");
    }

    @Test
    void whoeverEatsTherePaysAndHasEaten() {
        village(24, 2);
        life.morning(1, random);
        LocalStore food = life.stores().all().get(0);
        long before = food.shop().till();
        double there = meals(food);
        LocalStore s = life.openEatery(1, true, random).orElseThrow();
        assertTrue(food.shop().till() > before && meals(food) < there, "the cook buys at the store");
        Villager v = village.villagers().stream().filter(x -> x.employer() == null).findFirst().orElseThrow();
        long purse = v.purse(), till = s.shop().till();
        double home = v.atHome(Village.FOOD), stock = meals(s);
        Stores.Dish d = life.stores().eat(s, v.id(), 720).orElseThrow();
        assertTrue(d.cents() > 0);
        assertEquals(purse - d.cents(), v.purse());
        assertEquals(till + d.cents(), s.shop().till());
        assertEquals(home + 1, v.atHome(Village.FOOD), 1e-9);
        assertEquals(stock - 1, meals(s), 1e-9);
        assertTrue(life.stores().eat(s, v.id(), 900).isEmpty(), "once a day");
        assertTrue(life.stores().eat(s, s.keeper(), 900).isEmpty(), "the cook eats in the kitchen");
        life.evening(1, village.simulateDay(random), false, random);
    }

    @Test
    void itLastsAndNobodyGoesHungryForIt() {
        for (int adults : new int[] {12, 24, 45}) {
            int with = 0, without = 0, open = 0, ate = 0;
            for (long seed = 1; seed <= 8; seed++) {
                for (boolean eatery : new boolean[] {false, true}) {
                    village(adults, seed);
                    int hungry = 0;
                    for (int day = 1; day <= 120; day++) {
                        life.morning(day, random);
                        if (eatery) life.openEatery(day, day == 1, random);
                        var report = village.simulateDay(random);
                        if (eatery) life.stores().eatery().ifPresent(s -> assertTrue(s.shop().till() >= 0));
                        hungry += report.hungry();
                        life.evening(day, report, false, random);
                        if (eatery && life.stores().eatery().isPresent()) open++;
                    }
                    if (eatery) with += hungry;
                    else without += hungry;
                }
            }
            assertTrue(with <= without + 960 * 0.02 * adults, adults + " adults: " + with + " hungry, " + without + " without it");
            assertTrue(open >= 960 * 0.8, adults + " adults: open only " + open + " days of 960");
        }
    }

    @Test
    void itIsStillThereWhenTheWorldIsOpenedAgain() {
        village(24, 3);
        life.morning(1, random);
        LocalStore s = life.openEatery(1, true, random).orElseThrow();
        var saved = life.snapshot();
        VillageLife again = life(Village.restore(village.snapshot(), catalog, Tuning.defaults()));
        again.restore(saved);
        LocalStore t = again.stores().eatery().orElseThrow();
        assertEquals(s.id(), t.id());
        assertEquals(s.keeper(), t.keeper());
        assertEquals(meals(s), meals(t), 1e-9);
        assertEquals(s.shop().prices(), t.shop().prices());
    }
}
