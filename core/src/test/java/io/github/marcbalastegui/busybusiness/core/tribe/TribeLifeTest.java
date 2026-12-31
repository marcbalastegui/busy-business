package io.github.marcbalastegui.busybusiness.core.tribe;

import io.github.marcbalastegui.busybusiness.core.econ.Catalog;
import io.github.marcbalastegui.busybusiness.core.econ.DefaultCatalog;
import io.github.marcbalastegui.busybusiness.core.econ.Money;
import io.github.marcbalastegui.busybusiness.core.econ.Tuning;
import io.github.marcbalastegui.busybusiness.core.life.LifeEvent;
import io.github.marcbalastegui.busybusiness.core.life.LifeTuning;
import io.github.marcbalastegui.busybusiness.core.life.VillageLife;
import io.github.marcbalastegui.busybusiness.core.sim.LifeScenario;
import io.github.marcbalastegui.busybusiness.core.village.Village;
import io.github.marcbalastegui.busybusiness.core.village.Villager;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** How the village of the trees lives with no stores (Marc, 27 Dec). */
class TribeLifeTest {
    private final Catalog catalog = DefaultCatalog.create();
    private final List<LifeEvent> events = new ArrayList<>();
    private Random random;
    private Village village;
    private VillageLife life;
    private int day, hungry;

    private void tribe(int adults, long seed) {
        random = new Random(seed);
        day = 0;
        events.clear();
        village = new Village("tribe", catalog, Tuning.defaults());
        LifeScenario.villageOf(adults).forEach((trade, n) -> {
            for (int i = 0; i < n; i++) {
                village.addVillager(new Villager(new UUID(random.nextLong(), random.nextLong()), catalog.profession(trade).orElseThrow(),
                        Money.emeralds(5), random));
            }
        });
        life = new VillageLife(village, catalog, LifeTuning.defaults(), VillageLife.TRIBE, null, (id, good) -> 0);
        life.setBeds(adults + 4);
    }

    /** Lives so many days, and says how many went to bed hungry, added up. */
    private int live(int days) {
        hungry = 0;
        for (int i = 0; i < days; i++) {
            day++;
            events.addAll(life.morning(day, random));
            var report = village.simulateDay(random);
            hungry += report.hungry();
            events.addAll(life.evening(day, report, true, random));
        }
        return hungry;
    }

    @Test
    void nobodyGoesHungryAndThereIsNoStoreNorMayor() {
        for (long seed = 1; seed <= 5; seed++) {
            tribe(16, seed);
            assertEquals(0, live(364), "hungry, seed " + seed);
            assertTrue(life.stores().all().isEmpty(), "a store");
            assertTrue(life.government().mayor() == null && !life.government().campaignOpen(), "a mayor");
            assertTrue(village.villagers().size() >= 10, "only " + village.villagers().size() + " left, seed " + seed);
            assertTrue(events.stream().noneMatch(e -> e.kind() == LifeEvent.Kind.DIED || e.kind() == LifeEvent.Kind.STORE_OPENED), "seed " + seed);
        }
    }

    @Test
    void aWeekWithoutRainIsLivedOnWhatWasKeptAndBreadBroughtFromOutsideHelps() {
        tribe(16, 3);
        live(30);
        life.setHarvest(0);
        assertEquals(0, live(6), "they had a week of it, give or take a crumb");
        int adults = village.villagers().size();
        assertTrue(live(4) > 0, "and no more");
        double before = village.villagers().stream().mapToDouble(v -> v.atHome(Village.FOOD)).sum();
        life.shareOut(3 * adults);
        assertEquals(before + 3 * adults, village.villagers().stream().mapToDouble(v -> v.atHome(Village.FOOD)).sum(), 1e-6);
        assertEquals(0, live(1), "a meal for everybody");
    }

    @Test
    void itIsStillATribeAfterSaving() {
        tribe(12, 4);
        live(20);
        VillageLife again = new VillageLife(village, catalog, LifeTuning.defaults(), life.snapshot().culture(), null, (id, good) -> 0);
        again.restore(life.snapshot());
        life = again;
        life.setBeds(16);
        assertTrue(life.isTribe());
        assertEquals(0, live(60));
        assertTrue(life.stores().all().isEmpty());
    }
}
