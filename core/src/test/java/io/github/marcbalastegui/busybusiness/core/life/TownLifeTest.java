package io.github.marcbalastegui.busybusiness.core.life;

import io.github.marcbalastegui.busybusiness.core.econ.Catalog;
import io.github.marcbalastegui.busybusiness.core.econ.DefaultCatalog;
import io.github.marcbalastegui.busybusiness.core.econ.Money;
import io.github.marcbalastegui.busybusiness.core.econ.Tuning;
import io.github.marcbalastegui.busybusiness.core.save.LifeState;
import io.github.marcbalastegui.busybusiness.core.shop.Shop;
import io.github.marcbalastegui.busybusiness.core.sim.LifeScenario;
import io.github.marcbalastegui.busybusiness.core.town.Calendar;
import io.github.marcbalastegui.busybusiness.core.town.Chronicle;
import io.github.marcbalastegui.busybusiness.core.town.Grave;
import io.github.marcbalastegui.busybusiness.core.town.TownTuning;
import io.github.marcbalastegui.busybusiness.core.village.Village;
import io.github.marcbalastegui.busybusiness.core.village.Villager;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.stream.IntStream;

import io.github.marcbalastegui.busybusiness.core.producer.ProducerTuning;
import io.github.marcbalastegui.busybusiness.core.producer.Producers;

import static org.junit.jupiter.api.Assertions.*;

/** The village's own town hall (DESIGN.md 6, "El ayuntamiento propio"): calendar, market, campfire, cemetery, chronicle. */
class TownLifeTest {
    private final Catalog catalog = DefaultCatalog.create();
    private final LifeTuning tuning = LifeTuning.defaults();
    private final TownTuning town = TownTuning.defaults();
    private final Random random = new Random(5);
    private final List<LifeEvent> events = new ArrayList<>();
    private Village village;
    private VillageLife life;
    private int day;

    private void village(int adults) {
        village = new Village("test", catalog, Tuning.defaults());
        LifeScenario.villageOf(adults).forEach((trade, n) -> {
            for (int i = 0; i < n; i++) {
                village.addVillager(new Villager(new UUID(random.nextLong(), random.nextLong()),
                        catalog.profession(trade).orElseThrow(), Money.emeralds(5), random));
            }
        });
        life = new VillageLife(village, catalog, tuning, Names.PLAINS, null, (id, good) -> 0);
        life.setBeds(adults + 4);
        life.setMarketSeed(7);
    }

    private void live(int days, boolean playerNear) {
        for (int i = 0; i < days; i++) {
            day++;
            events.addAll(life.morning(day, random));
            events.addAll(life.evening(day, village.simulateDay(random), playerNear, random));
        }
    }

    /** Lives up to the day before the next market. */
    private void liveToEveOfMarket() {
        live(1, false);
        while (!life.isMarketDay(day + 1)) live(1, false);
    }

    private long chronicled(Chronicle.Kind kind) {
        return life.chronicle().entries().stream().filter(e -> e.kind() == kind).count();
    }

    // ---------------------------------------------------------------- the calendar

    @Test
    void weeksOfSevenAndAYearOfFourSeasonsOfTwentyEight() {
        assertEquals(0, Calendar.weekday(0));
        assertEquals(6, Calendar.weekday(13));
        assertEquals(Calendar.Season.SPRING, Calendar.season(0));
        assertEquals(Calendar.Season.SUMMER, Calendar.season(28));
        assertEquals(Calendar.Season.WINTER, Calendar.season(111));
        assertEquals(Calendar.Season.SPRING, Calendar.season(112));
        assertEquals(1, Calendar.year(111));
        assertEquals(2, Calendar.year(112));
        assertEquals(28, Calendar.dayOfSeason(27));
        assertEquals(0, Calendar.year(-1), "somebody born before the world began");
        assertEquals(4, IntStream.range(0, Calendar.YEAR).filter(d -> Calendar.isHoliday(d, town)).count(),
                "one holiday a season");
    }

    @Test
    void eachVillageHasItsOwnMarketDayAndItNeverChanges() {
        Set<Integer> days = new HashSet<>();
        for (long seed = 0; seed < 50; seed++) {
            int w = Calendar.marketWeekday(seed);
            assertTrue(w >= 0 && w < 7);
            assertEquals(w, Calendar.marketWeekday(seed));
            days.add(w);
        }
        assertEquals(7, days.size(), "with enough villages, every day of the week has a market somewhere");
    }

    @Test
    void theCalendarGoesByTheWorldNotByTheVillage() {
        village(12);
        life.setCalendarOffset(100); // the village started living on day 100 of the world
        live(30, false);
        assertEquals(101, life.chronicle().entries().get(0).day(), "founded on the world's day");
        assertEquals(Calendar.isHoliday(130, town), life.isHoliday(30));
        assertEquals(Calendar.weekday(130) == life.marketWeekday(), life.isMarketDay(30));
        // Day 112 of the world is the first of the second spring: the village's day 12.
        assertTrue(life.chronicle().entries().stream().anyMatch(e -> e.kind() == Chronicle.Kind.SEASON
                && e.day() == 112 && e.extra().equals("SPRING:2")));
    }

    // ---------------------------------------------------------------- market day

    @Test
    void onMarketDayKeepersSellForLessAndHaveMore() {
        village(12);
        liveToEveOfMarket();
        LocalStore food = life.stores().all().get(0);
        Map<String, Long> before = Map.copyOf(food.shop().prices());
        day++;
        life.morning(day, random);
        boolean cheaper = before.entrySet().stream()
                .anyMatch(e -> food.shop().prices().getOrDefault(e.getKey(), Long.MAX_VALUE) < e.getValue());
        assertTrue(cheaper, before + " then " + food.shop().prices());
        life.evening(day, village.simulateDay(random), false, random);
    }

    @Test
    void onMarketDayPeopleComeFromOtherVillagesAndSellersFromOutsideGoHomeAtNight() {
        village(12);
        liveToEveOfMarket();
        long spent = village.visitorsSpent();
        day++;
        life.morning(day, random);
        List<Shop> vendors = List.copyOf(life.stores().vendors());
        for (Shop v : vendors) {
            assertTrue(village.shops().contains(v));
            for (String good : v.storedGoods()) {
                assertTrue(village.villagers().stream().noneMatch(x -> catalog.production(x.profession().id(), good) > 0),
                        good + " is made in the village");
            }
        }
        life.evening(day, village.simulateDay(random), false, random);
        assertTrue(village.visitorsSpent() > spent, "visitors spent their money here");
        assertTrue(life.stores().vendors().isEmpty());
        assertTrue(vendors.stream().noneMatch(village.shops()::contains));
        // The next day is an ordinary one again.
        long after = village.visitorsSpent();
        live(1, false);
        assertEquals(after, village.visitorsSpent());
    }

    @Test
    void aVillageWithMarketsStillLivesOnItsOwn() {
        village(12);
        live(200, false);
        assertTrue(village.villagers().size() >= 12);
        // Only the young leave, for a bed of their own.
        var born = events.stream().filter(e -> e.kind() == LifeEvent.Kind.BORN).map(LifeEvent::who).toList();
        assertEquals(0, events.stream().filter(e -> e.kind() == LifeEvent.Kind.LEFT && !born.contains(e.who())
                || e.kind() == LifeEvent.Kind.STORE_BROKE).count());
    }

    // ---------------------------------------------------------------- the campfire

    @Test
    void sittingByTheFireMakesThePlayerKnownButOnlySoFar() {
        village(10);
        live(1, false);
        UUID player = new UUID(7, 7);
        List<UUID> present = village.villagers().stream().map(Villager::id).limit(5).toList();
        assertTrue(life.campfire(day, player, present));
        assertFalse(life.campfire(day, player, present), "once a night");
        assertEquals(town.campfire(), life.standing().opinion(player, present.get(0)), 1e-9);
        for (int night = 1; night <= 100; night++) life.campfire(day + night, player, present);
        assertEquals(town.campfireCap(), life.standing().opinion(player, present.get(0)), 1e-9);
        UUID away = village.villagers().get(9).id();
        assertEquals(0, life.standing().opinion(player, away), 1e-9, "only who was there");
    }

    // ---------------------------------------------------------------- traditions and feasts

    @Test
    void eachVillageHasTwoTraditionsThatGoTogether() {
        Set<String> seen = new HashSet<>();
        for (long seed = 0; seed < 300; seed++) {
            var two = io.github.marcbalastegui.busybusiness.core.town.Tradition.draw(
                    io.github.marcbalastegui.busybusiness.core.town.Tradition.defaults(), seed);
            assertEquals(2, two.size());
            assertNotEquals(two.get(0).id(), two.get(1).opposite());
            assertNotEquals(two.get(1).id(), two.get(0).opposite());
            two.forEach(t -> seen.add(t.id()));
        }
        assertEquals(6, seen.size(), "all of them turn up");
    }

    @Test
    void theTraditionsAreKeptWhenSavedEvenIfOthersAppear() {
        village(12);
        var known = new ArrayList<>(io.github.marcbalastegui.busybusiness.core.town.Tradition.defaults());
        life.setTraditions(known, 3);
        var mine = life.traditions().stream().map(t -> t.id()).sorted().toList();
        VillageLife back = new VillageLife(village, catalog, tuning, Names.PLAINS, null, (id, good) -> 0);
        back.restore(life.snapshot());
        known.add(0, new io.github.marcbalastegui.busybusiness.core.town.Tradition("a_new_one", null, 1, 1, 1, 1, 1, 0, false));
        back.setTraditions(known, 999);
        assertEquals(mine, back.traditions().stream().map(t -> t.id()).sorted().toList());
    }

    @Test
    void aWaryVillageTakesLongerToLikeAStranger() {
        village(12);
        live(1, false);
        UUID player = new UUID(1, 1), a = village.villagers().get(0).id();
        life.setTraditions(List.of(new io.github.marcbalastegui.busybusiness.core.town.Tradition(
                "wary", null, 1, 1, 1, 0.6, 1, 0, false)), 0);
        life.standing().touch(player, a, 10);
        assertEquals(6, life.standing().opinion(player, a), 1e-9);
        life.standing().touch(player, a, -10);
        assertEquals(-4, life.standing().opinion(player, a), 1e-9, "what is bad counts whole");
    }

    @Test
    void theGreatFeastIsOnceASeasonAndCountsMoreByTheFire() {
        village(12);
        live(13, false);
        int feast = IntStream.range(0, 60).filter(life::isFeast).findFirst().orElseThrow();
        assertEquals(13, feast, "the 14th day of the season");
        assertEquals(1, chronicled(Chronicle.Kind.FEAST));
        assertEquals("plains.spring", life.feastName(feast));
        assertTrue(life.isFeast(feast + Calendar.SEASON));
        UUID player = new UUID(2, 2), a = village.villagers().get(0).id();
        assertTrue(life.feastNight(feast, player, List.of(a)));
        assertEquals(town.campfire() * town.feastFire(), life.standing().opinion(player, a), 1e-9);
        assertFalse(life.campfire(feast, player, List.of(a)), "once a night");
    }

    // ---------------------------------------------------------------- the sack in the middle of the day

    @Test
    void aSackFillsAStoreThatWasEmptiedAsFarAsTheMakerHasSomeLeft() {
        village(24);
        live(3, false);
        while (life.isHoliday(day + 1)) live(1, false);
        day++;
        life.morning(day, random);
        LocalStore store = life.stores().all().stream().filter(s -> s.sector().equals(DefaultCatalog.FOOD)).findFirst().orElseThrow();
        UUID farmer = village.villagers().stream().filter(v -> v.profession().id().equals("minecraft:farmer")
                && life.stores().leftToday(v.id(), "minecraft:bread") > 0).findFirst().orElseThrow().id();
        for (var g : catalog.foods()) store.shop().sell(g.id(), store.shop().stockOf(g.id()));
        int left = life.stores().leftToday(farmer, "minecraft:bread");
        long till = store.shop().till(), purse = village.villager(farmer).orElseThrow().purse();
        assertTrue(life.stores().isShort(store, farmer) && life.stores().canRestock(store, farmer));
        assertEquals(2, life.stores().sackful(store, farmer, 2), "no more than fits in the sack");
        int brought = life.stores().restock(store, farmer, 2);
        assertEquals(Math.min(2, left), brought, "no more than fits in the sack");
        assertEquals(brought, store.shop().stockOf("minecraft:bread"));
        assertTrue(store.shop().sells("minecraft:bread"), "with its price");
        assertTrue(store.shop().till() < till && village.villager(farmer).orElseThrow().purse() > purse, "and paid for");
        assertEquals(left - brought, life.stores().leftToday(farmer, "minecraft:bread"));
        while (life.stores().restock(store, farmer, 16) > 0) { }
        assertTrue(store.shop().stockOf("minecraft:bread") <= left, "never more than was made");
        assertFalse(life.stores().canRestock(store, farmer), "nothing left, or nothing missing");
        assertEquals(0, life.stores().sackful(store, farmer, 16), "and an empty sack");
    }

    @Test
    void whatHasRunOutIsBroughtEvenWithPlentyOfTheRest() {
        village(24);
        live(3, false);
        while (life.isHoliday(day + 1)) live(1, false);
        day++;
        life.morning(day, random);
        LocalStore store = life.stores().all().stream().filter(s -> s.sector().equals(DefaultCatalog.FOOD) && s.shop().stockOf("minecraft:bread") > 0).findFirst().orElseThrow();
        UUID farmer = village.villagers().stream().filter(v -> life.stores().leftToday(v.id(), "minecraft:bread") > 0).findFirst().orElseThrow().id();
        store.shop().stock("minecraft:carrot", 500); // it wants for no food
        store.shop().sell("minecraft:bread", store.shop().stockOf("minecraft:bread"));
        assertTrue(life.stores().canRestock(store, farmer));
        assertTrue(life.stores().restock(store, farmer, 16) > 0);
        assertTrue(store.shop().stockOf("minecraft:bread") > 0 && store.shop().sells("minecraft:bread"), "bread again");
        // With nothing left to them that day they make one batch more, and only one.
        life.stores().underWay.put(farmer + "|minecraft:bread", 0.0);
        life.stores().underWay.remove(farmer + "|minecraft:bread|" + store.id());
        int extra = 0;
        for (int i = 0; i < 3; i++) {
            store.shop().sell("minecraft:bread", store.shop().stockOf("minecraft:bread"));
            extra += life.stores().restock(store, farmer, 16);
        }
        assertEquals(8, extra);
    }

    /** Marc, 26 Dec: whatever a player buys up comes back the same day, at every stall, if anybody here makes it. */
    @Test
    void everythingBoughtUpComesBackTheSameDay() {
        onSaleWithProducers(true, true);
        Producers makers = companies;
        List<String> gone = new ArrayList<>();
        for (LocalStore s : life.stores().all()) for (String g : List.copyOf(s.shop().storedGoods())) {
            if (s.shop().stockOf(g) == 0 || s.isEatery() || makers.companies().stream().noneMatch(c -> c.type().output(g).isPresent())) continue;
            s.shop().sell(g, s.shop().stockOf(g));
            gone.add(g);
            for (var c : makers.companies()) while (life.stores().canRestock(s, c.id())) life.stores().restock(s, c.id(), 16);
            assertTrue(s.shop().stockOf(g) > 0, g + " again, with " + s.shop().till() + " in the till; gone before " + gone);
        }
        assertTrue(gone.size() > 3, "goods " + gone);
    }

    private Producers companies;

    /** A morning in a village with its producers, and how much there is on sale and in the tills then. */
    private long[] onSaleWithProducers(boolean byCarrier, boolean theRestToo) {
        random.setSeed(11);
        day = 0;
        village(40);
        for (int i = 0; i < 20; i++) {
            village.addVillager(new Villager(new UUID(random.nextLong(), random.nextLong()), catalog.profession(Village.JOBLESS).orElseThrow(), Money.emeralds(5), random));
        }
        Producers producers = new Producers(village, catalog, ProducerTuning.defaults());
        for (var type : catalog.producerTypes()) producers.found(type.id(), 0, random);
        companies = producers;
        life = new VillageLife(village, catalog, tuning, Names.PLAINS, producers, (id, good) -> 0);
        life.setBeds(64);
        life.setMarketSeed(7);
        live(3, false);
        while (life.isHoliday(day + 1)) live(1, false);
        life.stores().setByCarrier(byCarrier);
        life.morning(++day, random);
        assertEquals(byCarrier, life.stores().isWaiting());
        if (theRestToo) life.stores().bringTheRest();
        long left = producers.companies().stream().flatMap(c -> c.type().outputs().stream().map(o -> life.stores().leftToday(c.id(), o.goodId())))
                .mapToLong(n -> n).sum();
        return new long[] {life.stores().all().stream().mapToLong(s -> s.shop().storedGoods().stream().mapToInt(s.shop()::stockOf).sum()).sum(),
                life.stores().all().stream().mapToLong(s -> s.shop().till()).sum(), left};
    }

    @Test
    void halfOfWhatTheProducersSellComesDuringTheDayAndItAllAddsUpTheSame() {
        long[] atOnce = onSaleWithProducers(false, false), atDawn = onSaleWithProducers(true, false), atNight = onSaleWithProducers(true, true);
        assertTrue(atDawn[0] < atOnce[0] && atDawn[1] > atOnce[1] && atDawn[2] > atOnce[2], "part of it is still to be brought, and to be paid");
        for (int i = 0; i < 3; i++) assertEquals(atOnce[i], atNight[i], 1 + atOnce[i] * 0.01, "and with the rest it is as if it had all come at dawn: " + java.util.Arrays.toString(atOnce)
                + " " + java.util.Arrays.toString(atNight));
    }

    // ---------------------------------------------------------------- holidays

    @Test
    void onAHolidayTheTradesRestButTheFieldsGiveFood() {
        village(12);
        while (!life.isHoliday(day + 1)) live(1, false);
        Villager smith = village.villagers().stream()
                .filter(v -> v.profession().id().equals("minecraft:toolsmith")).findFirst().orElseThrow();
        Villager farmer = village.villagers().stream()
                .filter(v -> v.profession().id().equals("minecraft:farmer")).findFirst().orElseThrow();
        day++;
        life.morning(day, random);
        assertEquals(0, life.stores().underWay.getOrDefault(smith.id() + "|minecraft:iron_hoe", 0.0), 1e-9,
                "the toolsmith makes nothing today");
        assertTrue(life.stores().underWay.keySet().stream().anyMatch(k -> k.startsWith(farmer.id().toString())),
                "the farmer's fields do");
        life.evening(day, village.simulateDay(random), false, random);
    }

    // ---------------------------------------------------------------- cemetery and chronicle

    @Test
    void whoIsKilledGetsAGraveToo() {
        village(12);
        live(5, false);
        Person p = life.people().stream().filter(x -> !x.isChild()).findFirst().orElseThrow();
        life.killed(5, p.id());
        life.killed(5, p.id());
        village.removeVillager(p.id());
        live(1, false);
        assertTrue(life.person(p.id()).isEmpty());
        assertEquals(1, life.graves().size());
        Grave g = life.graves().get(0);
        assertEquals(p.name(), g.name());
        assertTrue(g.killed());
        assertFalse(g.old());
        assertTrue(g.trade().startsWith("minecraft:"));
        assertTrue(g.born() < g.died());
        assertEquals(1, chronicled(Chronicle.Kind.KILLED));
        assertEquals(0, chronicled(Chronicle.Kind.DIED));
    }

    @Test
    void whoDiesGetsAGraveWithTheirNameDatesAndTrade() {
        village(12);
        live(5, false);
        life.setHarvest(0);
        life.setRoads(0);
        live(60, true);
        long died = events.stream().filter(e -> e.kind() == LifeEvent.Kind.DIED).count();
        assertTrue(died > 0);
        assertEquals(died, life.graves().size());
        Grave g = life.graves().get(0);
        LifeEvent first = events.stream().filter(e -> e.kind() == LifeEvent.Kind.DIED).findFirst().orElseThrow();
        assertEquals(first.who(), g.who());
        assertEquals(first.name(), g.name());
        assertEquals(first.day(), g.died());
        assertTrue(g.born() < g.died());
        assertTrue(g.trade().startsWith("minecraft:"));
        assertFalse(g.old());
        assertEquals(died, chronicled(Chronicle.Kind.DIED));
        assertTrue(chronicled(Chronicle.Kind.HARD_TIMES) >= 1);
    }

    @Test
    void theChronicleBeginsWithTheFoundingAndNotesTheSeasonsAndTheFamilies() {
        village(12);
        live(120, false);
        List<Chronicle.Entry> book = life.chronicle().entries();
        assertEquals(Chronicle.Kind.FOUNDED, book.get(0).kind());
        assertEquals(1, book.get(0).day());
        assertEquals(4, chronicled(Chronicle.Kind.SEASON), "days 28, 56, 84 and 112");
        assertTrue(book.stream().anyMatch(e -> e.kind() == Chronicle.Kind.SEASON && e.extra().equals("SPRING:2")));
        assertEquals(events.stream().filter(e -> e.kind() == LifeEvent.Kind.BORN).count(), chronicled(Chronicle.Kind.BORN));
        assertEquals(0, chronicled(Chronicle.Kind.HARD_TIMES), "a village that lives well has no hard times");
        assertFalse(life.news(day).stream().anyMatch(e -> e.day() < day - 1));
    }

    @Test
    void theLetterOfANeighbourGoesInTheChronicle() {
        village(10);
        live(1, false);
        UUID player = new UUID(7, 7);
        for (Villager v : village.villagers()) life.standing().touch(player, v.id(), 30);
        assertTrue(life.standing().askForLetter(day, player).isPresent());
        Chronicle.Entry last = life.chronicle().entries().get(life.chronicle().entries().size() - 1);
        assertEquals(Chronicle.Kind.PLAYER_NEIGHBOUR, last.kind());
        assertEquals(player, last.who());
    }

    @Test
    void theChronicleKeepsItsFirstLineWhenItIsFull() {
        Chronicle c = new Chronicle(3);
        for (int d = 0; d < 10; d++) c.write(d, d == 0 ? Chronicle.Kind.FOUNDED : Chronicle.Kind.BORN, null, "x" + d, "", "");
        assertEquals(3, c.entries().size());
        assertEquals(Chronicle.Kind.FOUNDED, c.entries().get(0).kind());
        assertEquals("x9", c.entries().get(2).name());
    }

    // ---------------------------------------------------------------- saving

    @Test
    void graveChronicleAndMarketDayAreSaved() {
        village(12);
        live(5, false);
        life.setHarvest(0);
        life.setRoads(0);
        live(40, true);
        LifeState saved = life.snapshot();
        VillageLife again = new VillageLife(village, catalog, tuning, Names.PLAINS, null, (id, good) -> 0);
        again.restore(saved);
        assertEquals(life.graves(), again.graves());
        assertEquals(life.chronicle().entries(), again.chronicle().entries());
        assertEquals(life.marketWeekday(), again.marketWeekday());
        assertEquals(saved, again.snapshot());
    }

    private Vagrants.Vagrant fallen(boolean surly) {
        for (Person p : java.util.List.copyOf(life.people())) {
            if (p.isChild() || life.stores().of(p.id()).isPresent()) continue;
            Vagrants.Vagrant v = life.fall(life.today(), p.id(), Vagrants.Cause.BROKE);
            if (v.surly() == surly) return v;
            life.vagrants().remove(v.id());
        }
        return null;
    }

    @Test
    void aVagrantFedOnThreeDaysAndGivenABedIsANeighbourAgain() {
        village(30);
        live(2, false);
        Vagrants.Vagrant v = fallen(false);
        assertTrue(life.person(v.id()).isEmpty() && village.villager(v.id()).isEmpty(), "no neighbour any more");
        assertTrue(life.chronicle().entries().stream().anyMatch(e -> e.kind() == Chronicle.Kind.HOMELESS));
        int day = life.today();
        life.setBeds(100);
        assertTrue(life.vagrants().feed(day, v.id()));
        org.junit.jupiter.api.Assertions.assertFalse(life.vagrants().feed(day, v.id()), "one meal a day counts");
        org.junit.jupiter.api.Assertions.assertFalse(life.house(day, v.id()), "they do not trust the player yet");
        life.vagrants().feed(day + 1, v.id());
        life.vagrants().feed(day + 2, v.id());
        life.setBeds(0);
        org.junit.jupiter.api.Assertions.assertFalse(life.house(day, v.id()), "no bed for them");
        assertEquals(life.snapshot().vagrants(), life.vagrants().all());
        life.setBeds(100);
        assertTrue(life.house(day + 2, v.id()));
        assertEquals(v.name(), life.person(v.id()).orElseThrow().name());
        assertEquals(v.purse(), village.villager(v.id()).orElseThrow().purse(), "with what they had left");
    }

    @Test
    void aSurlyVagrantTakesNoHelpAndStealsFood() {
        village(40);
        live(2, false);
        Vagrants.Vagrant v = fallen(true);
        org.junit.jupiter.api.Assertions.assertNotNull(v, "one in four is surly");
        org.junit.jupiter.api.Assertions.assertFalse(life.vagrants().feed(life.today(), v.id()));
        live(18, false);
        assertTrue(life.justice().isThief(v.id()), "stole food in two weeks");
        life.justice().catchThief(life.today(), v.id());
        assertTrue(life.chronicle().entries().stream()
                .anyMatch(e -> e.kind() == Chronicle.Kind.THIEF_CAUGHT && e.name().equals(v.name())));
    }

    @Test
    void whoTheChronicleWroteOffCanComeBack() {
        village(12);
        live(2, false);
        assertTrue(life.writtenOff().isEmpty());
        life.chronicle().write(3, Chronicle.Kind.LEFT, new java.util.UUID(1, 2), "Alba Trigal", "", "");
        assertEquals("Alba Trigal", life.writtenOff().orElseThrow());
        java.util.UUID id = life.comesBack(4, "Alba Trigal", new java.util.Random(1));
        assertEquals("Alba Trigal", life.person(id).orElseThrow().name());
        assertTrue(life.writtenOff().isEmpty(), "told once");
    }

    @Test
    void aWorldFromBeforeTheTownHallStartsItsChronicleWhenLoaded() {
        village(12);
        live(3, false);
        LifeState s = life.snapshot();
        LifeState old = new LifeState(s.culture(), s.started(), s.lastMorning(), s.emptyFields(), s.people(), s.stores(),
                s.underWay(), s.gaps(), s.standing(), null, false, null, null, null, null, null, null, null, null, null, null, null, null, null, null);
        VillageLife again = new VillageLife(village, catalog, tuning, Names.PLAINS, null, (id, good) -> 0);
        again.restore(old);
        assertTrue(again.graves().isEmpty());
        assertEquals(Chronicle.Kind.FOUNDED, again.chronicle().entries().get(0).kind());
        assertTrue(again.marketWeekday() >= 0 && again.marketWeekday() < 7);
    }
}
