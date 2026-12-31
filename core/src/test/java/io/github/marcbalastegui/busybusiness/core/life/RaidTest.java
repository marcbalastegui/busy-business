package io.github.marcbalastegui.busybusiness.core.life;

import io.github.marcbalastegui.busybusiness.core.econ.Catalog;
import io.github.marcbalastegui.busybusiness.core.econ.DefaultCatalog;
import io.github.marcbalastegui.busybusiness.core.econ.Money;
import io.github.marcbalastegui.busybusiness.core.econ.Tuning;
import io.github.marcbalastegui.busybusiness.core.region.Region;
import io.github.marcbalastegui.busybusiness.core.region.RegionTuning;
import io.github.marcbalastegui.busybusiness.core.sim.LifeScenario;
import io.github.marcbalastegui.busybusiness.core.town.Chronicle;
import io.github.marcbalastegui.busybusiness.core.village.Village;
import io.github.marcbalastegui.busybusiness.core.village.Villager;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Random;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Pillager raids (DESIGN.md 6, "Entre aldeas", point 7): what they take, the fear, the heroes and the occupation. */
class RaidTest {
    private final Catalog catalog = DefaultCatalog.create();
    private final Random random = new Random(9);
    private final UUID player = new UUID(4, 4);
    private Village village;
    private VillageLife life;
    private int day;

    private void village(int adults) {
        village = new Village("Aldea", catalog, Tuning.defaults());
        LifeScenario.villageOf(adults).forEach((trade, n) -> {
            for (int i = 0; i < n; i++) {
                village.addVillager(new Villager(new UUID(random.nextLong(), random.nextLong()),
                        catalog.profession(trade).orElseThrow(), Money.emeralds(5), random));
            }
        });
        life = new VillageLife(village, catalog, LifeTuning.defaults(), Names.PLAINS, null, (id, good) -> 0);
        life.setBeds(adults + 2);
        life.setMarketSeed(3);
    }

    private void live(int days) {
        for (int n = 0; n < days; n++) {
            day++;
            life.morning(day, random);
            var report = village.simulateDay(random);
            life.evening(day, report, false, random);
        }
    }

    private int stock() {
        return life.stores().all().stream().mapToInt(s -> s.shop().storedGoods().stream()
                .mapToInt(g -> s.shop().stockOf(g)).sum()).sum();
    }

    @Test
    void aRaidRepelledTakesALittleScaresTheVillageAndHonoursTheHeroes() {
        village(14);
        live(30);
        int before = stock();
        assertTrue(before > 0, "the stores have stock");
        double fame = life.standing().fame(player);
        var r = life.raid(day, VillageLife.RaidOutcome.REPELLED, true, List.of(player));
        assertFalse(r.occupied(), "repelled: nobody keeps it");
        assertTrue(r.stolen() > 0 && r.stolen() < before / 2, "a little taken: " + r.stolen() + " of " + before);
        assertEquals(0, r.treasury());
        assertTrue(life.afraid(day + 3) && !life.afraid(day + 4), "afraid for three days");
        assertTrue(life.standing().fame(player) > fame + 10, "the hero is honoured");
        assertTrue(life.chronicle().entries().stream().anyMatch(e -> e.kind() == Chronicle.Kind.RAID_REPELLED));
    }

    @Test
    void aBigRaidLostKeepsTheVillageForThePillagersUntilThePlayerSetsItFree() {
        village(14);
        live(30);
        int before = stock();
        long treasury = village.treasury();
        var r = life.raid(day, VillageLife.RaidOutcome.LOST, true, List.of());
        assertTrue(r.occupied(), "the pillagers keep it");
        assertTrue(r.stolen() >= before / 3, "half the storerooms taken: " + r.stolen() + " of " + before);
        assertEquals(Math.round(treasury * 0.5), r.treasury());
        assertTrue(life.occupied());
        // Out of the region: no neighbour counts it.
        Region region = new Region(RegionTuning.defaults());
        region.join("a", "A", 0, 0, life);
        Village other = new Village("B", catalog, Tuning.defaults());
        VillageLife b = new VillageLife(other, catalog, LifeTuning.defaults(), Names.PLAINS, null, (id, good) -> 0);
        region.join("b", "B", 500, 0, b);
        assertTrue(region.neighbours("b").isEmpty(), "an occupied village is nobody's neighbour");
        // Saved and back, still occupied.
        VillageLife again = new VillageLife(village, catalog, LifeTuning.defaults(), Names.PLAINS, null, (id, good) -> 0);
        again.restore(life.snapshot());
        assertTrue(again.occupied() && again.afraid(day + 10));
        life.liberate(day + 1, player);
        assertFalse(life.occupied());
        assertEquals(1, region.neighbours("b").size(), "free again, it is a neighbour again");
        assertTrue(life.chronicle().entries().stream().anyMatch(e -> e.kind() == Chronicle.Kind.LIBERATED));
    }

    @Test
    void aSmallRaidLostEmptiesTheVillage() {
        village(14);
        live(10);
        int adults = village.villagers().size();
        var r = life.raid(day, VillageLife.RaidOutcome.LOST, false, List.of());
        assertFalse(r.occupied());
        assertTrue(r.events().stream().filter(e -> e.kind() == LifeEvent.Kind.LEFT).count() >= adults / 2,
                "most leave: " + r.events().size() + " of " + adults);
        assertTrue(life.chronicle().entries().stream().anyMatch(e -> e.kind() == Chronicle.Kind.EXODUS));
    }

    @Test
    void aBandOfPillagersIsKnownTheDayBeforeAndTakesLessThanARaid() {
        village(14);
        live(30);
        int before = stock();
        long treasury = village.treasury();
        // Without golems they come twice as often (and more if the treasury is rich).
        int planned = 0;
        Random dice = new Random(5);
        for (int d = 0; d < 2800; d++) {
            if (life.planAssault(d, false, false, dice).isPresent()) {
                planned++;
                life.assault(d, VillageLife.RaidOutcome.REPELLED, List.of()); // clears the plan
            }
        }
        assertTrue(planned > 150 && planned < 400, "about one in 10 to 14 days without golems: " + planned);
        int grateful = 0;
        for (int d = 0; d < 2800; d++) {
            if (life.planAssault(d, false, true, dice).isPresent()) {
                grateful++;
                life.assault(d, VillageLife.RaidOutcome.REPELLED, List.of());
            }
        }
        assertTrue(grateful > 0 && grateful < planned / 2, "seldom, while they are grateful: " + grateful + " of " + planned);
        var a = life.planAssault(day, true, false, new Random(1)).isPresent() ? life.assaultPlanned() : life.planAssaultFor(day + 1, 2);
        assertEquals(day + 1, a.orElseThrow().day(), "known the day before");
        assertTrue(life.planAssault(day, true, false, new Random(1)).isEmpty(), "one band at a time");
        VillageLife again = new VillageLife(village, catalog, LifeTuning.defaults(), Names.PLAINS, null, (id, good) -> 0);
        again.restore(life.snapshot());
        assertEquals(a, again.assaultPlanned(), "saved");
        int now = stock();
        var r = life.assault(day + 1, VillageLife.RaidOutcome.LOST, List.of());
        assertTrue(r.stolen() > 0 && r.stolen() <= now / 3, "a part taken: " + r.stolen() + " of " + now);
        assertEquals(treasury, village.treasury(), "not the treasury");
        assertFalse(life.occupied(), "never the village");
        assertTrue(life.assaultPlanned().isEmpty());
        assertTrue(life.chronicle().entries().stream().anyMatch(e -> e.kind() == Chronicle.Kind.ASSAULT_LOST));
        assertTrue(before > 0);
    }

    @Test
    void aVillageOfSixteenIsATownAndTheChronicleSaysWhenItGrows() {
        assertEquals(VillageLife.Size.VILLAGE, VillageLife.Size.of(15));
        assertEquals(VillageLife.Size.TOWN, VillageLife.Size.of(16));
        assertEquals(VillageLife.Size.CITY, VillageLife.Size.of(40));
        village(14);
        live(2);
        assertEquals(VillageLife.Size.VILLAGE, life.size());
        for (int i = 0; i < 3; i++) {
            village.addVillager(new Villager(new UUID(77, i), catalog.profession(LifeScenario.villageOf(1).keySet().iterator().next()).orElseThrow(), Money.emeralds(5), random));
        }
        life.setBeds(30);
        live(2);
        assertEquals(VillageLife.Size.TOWN, life.size(), "a town now: " + life.adults());
        assertTrue(life.chronicle().entries().stream().anyMatch(e -> e.kind() == Chronicle.Kind.GREW && e.extra().equals("TOWN")));
        VillageLife again = new VillageLife(village, catalog, LifeTuning.defaults(), Names.PLAINS, null, (id, good) -> 0);
        again.restore(life.snapshot());
        assertEquals(VillageLife.Size.TOWN, again.size());
    }

    @Test
    void thePlayerMarriesAVillagerWhoThinksVeryWellOfThem() {
        village(14);
        live(5);
        assertTrue(life.suitors(player).isEmpty(), "nobody knows them yet");
        UUID single = life.people().stream().filter(p -> !p.isChild() && p.partner() == null)
                .map(Person::id).filter(id -> village.villager(id).isPresent()).findFirst().orElseThrow();
        life.standing().touch(player, single, 80);
        assertEquals(List.of(single), life.suitors(player));
        assertTrue(life.marry(day, player, single));
        assertEquals(single, life.spouseOf(player).orElseThrow());
        assertTrue(life.suitors(player).isEmpty(), "one is enough");
        assertTrue(life.chronicle().entries().stream().anyMatch(e -> e.kind() == Chronicle.Kind.PLAYER_WEDDING));
        live(60);
        assertTrue(life.people().stream().filter(p -> p.id().equals(single)).allMatch(p -> p.partner() == null),
                "nobody else takes them");
        VillageLife again = new VillageLife(village, catalog, LifeTuning.defaults(), Names.PLAINS, null, (id, good) -> 0);
        again.restore(life.snapshot());
        assertEquals(single, again.spouseOf(player).orElseThrow());
    }
}
