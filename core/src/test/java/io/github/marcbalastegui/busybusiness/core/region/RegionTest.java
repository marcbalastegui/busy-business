package io.github.marcbalastegui.busybusiness.core.region;

import io.github.marcbalastegui.busybusiness.core.econ.Catalog;
import io.github.marcbalastegui.busybusiness.core.econ.DefaultCatalog;
import io.github.marcbalastegui.busybusiness.core.econ.Money;
import io.github.marcbalastegui.busybusiness.core.econ.Tuning;
import io.github.marcbalastegui.busybusiness.core.life.LifeEvent;
import io.github.marcbalastegui.busybusiness.core.life.LifeTuning;
import io.github.marcbalastegui.busybusiness.core.life.Names;
import io.github.marcbalastegui.busybusiness.core.life.Person;
import io.github.marcbalastegui.busybusiness.core.life.VillageLife;
import io.github.marcbalastegui.busybusiness.core.sim.LifeScenario;
import io.github.marcbalastegui.busybusiness.core.town.Chronicle;
import io.github.marcbalastegui.busybusiness.core.village.Village;
import io.github.marcbalastegui.busybusiness.core.village.Villager;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/** Between villages (DESIGN.md 6, "Entre aldeas"). */
class RegionTest {
    private final Catalog catalog = DefaultCatalog.create();
    private final Random random = new Random(5);
    private final UUID player = new UUID(3, 3);
    private final Region region = new Region(RegionTuning.defaults());
    private final List<String> ids = new ArrayList<>();
    private final List<Village> villages = new ArrayList<>();
    private final List<VillageLife> lives = new ArrayList<>();
    private final List<LifeEvent> events = new ArrayList<>();
    private int day;

    private int town(int adults, int x, int spareBeds) {
        Village v = new Village("v" + ids.size(), catalog, Tuning.defaults());
        LifeScenario.villageOf(adults).forEach((trade, n) -> {
            for (int i = 0; i < n; i++) {
                v.addVillager(new Villager(new UUID(random.nextLong(), random.nextLong()),
                        catalog.profession(trade).orElseThrow(), Money.emeralds(5), random));
            }
        });
        VillageLife life = new VillageLife(v, catalog, LifeTuning.defaults(), Names.PLAINS, null, (id, good) -> 0);
        life.setBeds(adults + spareBeds);
        life.setMarketSeed(7);
        String id = "v" + ids.size();
        region.join(id, "Aldea " + ids.size(), x, 0, life);
        ids.add(id);
        villages.add(v);
        lives.add(life);
        return ids.size() - 1;
    }

    private void live(int days) {
        for (int n = 0; n < days; n++) {
            day++;
            for (int i = 0; i < ids.size(); i++) {
                events.addAll(region.beforeMorning(ids.get(i), day));
                lives.get(i).morning(day, random);
                lives.get(i).evening(day, villages.get(i).simulateDay(random), false, random);
                region.afterEvening(ids.get(i), day);
            }
        }
    }

    private long count(VillageLife life, Chronicle.Kind kind) {
        return life.chronicle().entries().stream().filter(e -> e.kind() == kind).count();
    }

    @Test
    void neighboursAreTheNearestWithinReachAndAtMostFour() {
        int a = town(8, 0, 4);
        town(8, 1400, 4);
        town(8, 1600, 4); // too far
        for (int i = 0; i < 4; i++) town(8, -100 - i * 100, 4);
        List<String> near = region.neighbours(ids.get(a)).stream().map(Region.Member::id).toList();
        assertEquals(4, near.size());
        assertFalse(near.contains("v1"), "the four nearest, not the one at 1,400");
        assertFalse(near.contains("v2"));
        assertTrue(region.neighbours("v2").stream().anyMatch(m -> m.id().equals("v1")), "1,400 and 1,600 are 200 apart");
    }

    @Test
    void whenAVillageEmptiesItsPeopleGoToTheNeighbourWithRoomAndArriveDaysLater() {
        int from = town(12, 0, 2);
        int to = town(10, 1000, 12);
        live(1);
        Person someone = lives.get(from).people().stream().filter(p -> !p.isChild()).findFirst().orElseThrow();
        List<LifeEvent> out = lives.get(from).exodus(day, "RAID");
        assertEquals(LifeEvent.Kind.EXODUS, out.get(0).kind(), "the column first");
        long left = out.stream().filter(e -> e.kind() == LifeEvent.Kind.LEFT).count();
        assertEquals(12 - LifeTuning.defaults().holdOut(), left, "all but the ones who hold out");
        assertEquals(LifeTuning.defaults().holdOut(), villages.get(from).villagers().size());
        assertEquals(1, count(lives.get(from), Chronicle.Kind.EXODUS));
        long moved = count(lives.get(from), Chronicle.Kind.MOVED_OUT);
        assertTrue(moved > 0, "some go to the neighbour");
        assertEquals(moved + count(lives.get(from), Chronicle.Kind.LEFT), left, "the rest are lost on the road");
        int before = villages.get(to).villagers().size();
        live(1);
        assertEquals(before, villages.get(to).villagers().size(), "1,000 blocks: two days on the road");
        live(1);
        assertEquals(before + moved, villages.get(to).villagers().size(), "they arrive");
        assertEquals(moved, count(lives.get(to), Chronicle.Kind.MOVED_IN));
        assertTrue(lives.get(to).chronicle().entries().stream()
                .anyMatch(e -> e.kind() == Chronicle.Kind.MOVED_IN && e.other().equals("Aldea 0")), "from where");
        assertTrue(events.stream().anyMatch(e -> e.kind() == LifeEvent.Kind.CAME_TO_LIVE), "the layer brings them");
        boolean someoneCame = lives.get(to).person(someone.id()).isPresent();
        if (someoneCame) {
            assertEquals(someone.name(), lives.get(to).person(someone.id()).orElseThrow().name(), "the same person, same name");
        }
    }

    @Test
    void whatAVillageHasLeftOverItsNeighbourBuysAndPaysFor() {
        int rich = town(20, 0, 4);
        int poor = town(8, 600, 4);
        live(3);
        assertTrue(lives.get(rich).foodLeft() > 0, "the farmers make more than the stores here take");
        lives.get(poor).setHarvest(0);
        long purses = villages.get(rich).villagers().stream().mapToLong(Villager::purse).sum();
        live(10);
        assertTrue(region.traded() > 0, "the poor village bought the rich one's food");
        // The money reached the rich village's makers (their purses also move with their own trade).
        assertTrue(villages.get(rich).villagers().stream().mapToLong(Villager::purse).sum() > purses - Money.emeralds(50));
    }

    @Test
    void whatThePlayerDoesIsToldHalvedInTheNeighbourVillageAndAGraveCrimeWhole() {
        int a = town(10, 0, 4);
        int b = town(10, 500, 4);
        live(1);
        for (Person p : lives.get(a).people()) lives.get(a).standing().touch(player, p.id(), 0);
        live(1);
        for (Person p : lives.get(a).people()) if (!p.isChild()) lives.get(a).standing().touch(player, p.id(), 20);
        live(1);
        assertEquals(0, lives.get(b).standing().fame(player), 1e-9, "not yet: a day on the road");
        live(1);
        assertEquals(10, lives.get(b).standing().fame(player), 0.5, "half of it");
        // Heard there, not done there: it does not come back to the first village.
        double here = lives.get(a).standing().fame(player);
        live(3);
        assertEquals(here, lives.get(a).standing().fame(player), 1.0);
        lives.get(a).justice().report(day, player, io.github.marcbalastegui.busybusiness.core.crime.Crime.GRAVE, 0,
                List.of(lives.get(a).people().iterator().next().id()), false);
        double before = lives.get(b).standing().fame(player);
        live(2);
        assertTrue(lives.get(b).standing().fame(player) <= before - 9.9,
                "the grave crime arrives whole: " + before + " -> " + lives.get(b).standing().fame(player));
    }

    @Test
    void aThirdLeavingInAWeekEmptiesTheVillage() {
        int a = town(12, 0, 2);
        town(10, 800, 20);
        live(1);
        lives.get(a).setHarvest(0);
        lives.get(a).setRoads(0);
        boolean exodus = false;
        for (int i = 0; i < 80 && !exodus; i++) {
            live(1);
            exodus = count(lives.get(a), Chronicle.Kind.EXODUS) > 0;
        }
        assertTrue(exodus, "hunger without help: the whole village goes; left " + count(lives.get(a), Chronicle.Kind.LEFT)
                + "+" + count(lives.get(a), Chronicle.Kind.MOVED_OUT) + ", now " + villages.get(a).villagers().size());
        int stay = villages.get(a).villagers().size();
        assertTrue(stay >= LifeTuning.defaults().holdOut() && stay <= LifeTuning.defaults().holdOut() + 1,
                "a handful holds out (a couple stays together): " + stay);
    }

    @Test
    void aVillageHeardOfLivesInSummaryTakesPeopleInAndPassesThemOnWhenItTurnsOutReal() {
        int from = town(12, 0, 2);
        FarVillage far = FarVillage.heardOf("far:1", "Fuenteclara", 900, 0, Names.PLAINS, 10, 99, 1, catalog,
                Tuning.defaults(), LifeTuning.defaults());
        region.join(far.id(), far.name(), far.x(), far.z(), far.life());
        live(1);
        far.liveUntil(region, 1, 10);
        assertEquals(1, far.date());
        lives.get(from).exodus(day, "HUNGER");
        assertTrue(region.coming("far:1") > 0, "the far village takes people in too");
        // Saved and back, it goes on where it was.
        FarVillage back = FarVillage.restore(far.snapshot(), catalog, Tuning.defaults(), LifeTuning.defaults());
        assertEquals(far.village().villagers().size(), back.village().villagers().size());
        assertEquals(far.date(), back.date());
        int coming = region.coming("far:1");
        far.liveUntil(region, 3, 10);
        assertEquals(3, far.date());
        assertTrue(far.village().villagers().size() > 10, "they arrived after two days on the road");
        // The player reaches it: the real village there takes what was still on its way.
        int real = town(10, 905, 12);
        lives.get(from).exodus(day + 30, "HUNGER");
        region.adopt("far:1", ids.get(real));
        assertTrue(region.member("far:1").isEmpty());
    }

    /** The mod's own villages are of eighty grown-ups or more. */
    @Test
    void aBigTownHeardOfHoldsOnItsOwn() {
        for (long seed = 1; seed <= 3; seed++) {
            FarVillage far = FarVillage.heardOf("far:town:" + seed, "Villagrande", 5000, 5000, Names.PLAINS, 90, seed, 1, catalog,
                    Tuning.defaults(), LifeTuning.defaults());
            region.join(far.id(), far.name(), far.x(), far.z(), far.life());
            far.liveUntil(region, 120, 200);
            assertEquals(120, far.date());
            int left = far.village().villagers().size();
            System.out.println("big town " + seed + ": " + left + ", hard times " + far.life().hardTimes());
            assertTrue(left >= 60, "a big town does not empty by itself: " + left);
            region.forget(far.id());
        }
    }

    @Test
    void aKeeperSendsSomeParcelsToANeighbourVillagePaidByTheDaysOnTheRoad() {
        int a = town(12, 0, 2), b = town(10, 1000, 2);
        live(40);
        var standing = lives.get(a).standing();
        var store = lives.get(a).stores().all().stream().filter(s -> !s.isForSale()).findFirst()
                .orElseThrow(() -> new AssertionError("no store after 40 days"));
        store.shop().addToTill(io.github.marcbalastegui.busybusiness.core.econ.Money.emeralds(100));
        java.util.Optional<io.github.marcbalastegui.busybusiness.core.life.Standing.Errand> abroad = java.util.Optional.empty();
        int d = day;
        for (; d < day + 60; d++) {
            abroad = standing.offerOf(d, store.id()).filter(e -> e.place() != null);
            if (abroad.isPresent()) break;
        }
        assertTrue(abroad.isPresent(), "a parcel for the neighbour village");
        var e = abroad.get();
        assertEquals("Aldea " + b, e.place());
        assertTrue(lives.get(b).person(e.recipient()).isPresent(), "for somebody who lives there");
        assertEquals(io.github.marcbalastegui.busybusiness.core.econ.Money.emeralds(3), e.pay(), "2 days on the road, and one");
        assertTrue(standing.take(d, player, e.id()));
        assertEquals(d + 1 + 4, standing.errandOf(player).orElseThrow().dueDay(), "there and back");
    }

    @Test
    void hikersTellTheNewsBuyFoodAndOneGoesToLiveWhereThePlayerSays() {
        int a = town(12, 0, 4), b = town(10, 1000, 4);
        live(3);
        Camp camp = Camp.pitch(Camp.Tuning.defaults(), "camp:1", 500, 300, Names.PLAINS, 5, new Random(11));
        assertTrue(camp.people().size() >= 2 && camp.people().size() <= 3);
        // News: both villages, nearest first, with the days on the road.
        var news = camp.news(region);
        assertEquals(2, news.size());
        assertEquals(2, news.get(0).days(), "about 580 blocks: two days");
        // They buy what they want, at more than its value, while they can pay.
        double wants = camp.wants(5);
        assertTrue(wants > 0, "they want food for their days here");
        long before = camp.purse();
        int taken = camp.buy(5, 64, Money.emeralds(0.5), 2.5);
        assertTrue(taken > 0 && taken < 64, "some, not all: " + taken);
        assertEquals(before - taken * camp.price(Money.emeralds(0.5)), camp.purse());
        assertEquals(0, camp.buy(5, 64, Money.emeralds(0.5), 2.5), "no more than they want");
        // The one looking for a home goes where the player says.
        Camp settling = null;
        for (int seed = 0; settling == null; seed++) {
            Camp c = Camp.pitch(Camp.Tuning.defaults(), "camp:" + seed, 500, 300, Names.PLAINS, 5, new Random(seed));
            if (c.settler().isPresent()) settling = c;
        }
        var who = settling.settler().orElseThrow();
        assertEquals(java.util.Optional.of(2), settling.recommend(region, ids.get(b), 5, LifeTuning.defaults(), random));
        assertTrue(settling.settler().isEmpty() && !settling.atCamp().contains(who), "they went");
        assertEquals(1, region.coming(ids.get(b)));
        live(10);
        assertTrue(lives.get(b).person(who.id()).isPresent(), who.name() + " lives in the village now");
        // Saved and back.
        Camp back = Camp.restore(Camp.Tuning.defaults(), settling.snapshot());
        assertEquals(settling.atCamp().size(), back.atCamp().size());
        assertTrue(back.settler().isEmpty());
        assertTrue(lives.get(a).people().size() > 0);
    }

    @Test
    void anEstateSendsItsHarvestToTheNearestVillagesIsPaidAndServesThePlayer() {
        int a = town(12, 0, 2), b = town(10, 1000, 2);
        Estate estate = Estate.found(Estate.Tuning.defaults(), "estate:1", Estate.Kind.WHEAT, 300, 0, Names.PLAINS, 4, 0);
        assertTrue(estate.hands() >= 2 && estate.hands() <= 4);
        for (int n = 0; n < 30; n++) {
            live(1);
            estate.liveUntil(region, catalog, lives.get(a).calendarDay(day), random);
        }
        assertTrue(estate.till() > Money.emeralds(20) - 30 * estate.hands() * Estate.Tuning.defaults().wage(),
                "the villages paid for some of it: " + Money.format(estate.till()));
        assertTrue(estate.stock() > 0 && estate.stock() <= Estate.Tuning.defaults().maxStock());
        // The player: in bulk, a weekly delivery, and the estate itself when it is for sale.
        int before = estate.stock();
        assertTrue(estate.sell(64, estate.bulkPrice(catalog, 64)));
        assertEquals(before - 64, estate.stock());
        assertTrue(!estate.sell(100000, 0), "not more than there is");
        UUID shop = UUID.randomUUID();
        estate.sign(player, shop, 32, 2, Money.emeralds(10));
        int date = estate.date();
        var first = estate.liveUntil(region, catalog, date + 7, random);
        assertEquals(1, first.size());
        assertEquals(32, first.get(0).units());
        assertEquals(shop, first.get(0).contract().shop());
        estate.liveUntil(region, catalog, date + 14, random);
        assertTrue(estate.contracts().isEmpty(), "two weeks and it is done");
        Estate forSale = null;
        for (long seed = 0; forSale == null; seed++) {
            Estate e = Estate.found(Estate.Tuning.defaults(), "estate:" + seed, Estate.Kind.CATTLE, 300, 0, Names.PLAINS, seed, 0);
            if (e.forSale()) forSale = e;
        }
        assertTrue(forSale.buy(player));
        assertEquals(java.util.Optional.of(player), forSale.playerOwner());
        forSale.liveUntil(region, catalog, 60, random);
        Estate back = Estate.restore(Estate.Tuning.defaults(), forSale.snapshot());
        assertEquals(forSale.earned(), back.earned());
        assertEquals(forSale.date(), back.date());
        assertTrue(lives.get(b).people().size() > 0);
    }

    private static final String FRESH = DefaultCatalog.FRESH_FISH, SALT = DefaultCatalog.SALT_FISH;

    private Fishery fishery(Fishery.Size size, int x) {
        return Fishery.found(Fishery.Tuning.defaults(), "fishery:" + x, size, x, 0, Names.PLAINS, 4, 0);
    }

    private int fishIn(int town) {
        return villages.get(town).shops().stream().mapToInt(s -> s.stockOf(FRESH) + s.stockOf(SALT)).sum();
    }

    @Test
    void theMuleteerTakesFreshFishOneDayAwayAndOnlySaltedFurtherAndSellsToTheShops() {
        int near = town(12, 0, 2), far = town(12, 1400, 2);
        Fishery f = fishery(Fishery.Size.LARGE, -300);
        live(1);
        f.liveUntil(region, catalog, lives.get(near).calendarDay(day));
        Region.FishLoad a = region.fishComing(ids.get(near)).get(0), b = region.fishComing(ids.get(far)).get(0);
        assertTrue(a.fresh() > 0 && a.salted() > 0);
        assertEquals(0, b.fresh(), "1,700 blocks are four days: it would not keep");
        assertTrue(b.salted() > 0);
        assertEquals(a.date() + 3, b.date());
        assertTrue(f.nextTrip() >= f.date() + 8, "there and back");
        int before = f.stock(SALT);
        live(1);
        assertTrue(fishIn(near) > 0, "the shops have it");
        assertEquals(0, fishIn(far));
        List<Region.FishSale> sales = region.takeFishSales(f.id());
        assertEquals(1, sales.size());
        assertTrue(sales.get(0).cents() > 0 && sales.get(0).saltedLeft() <= a.salted());
        live(3);
        assertTrue(fishIn(far) > 0);
        assertTrue(before >= 0);
    }

    @Test
    void theFisheryIsPaidSaltsWhatIsLeftAndKeepsItsPeople() {
        int a = town(20, 0, 2);
        town(14, 700, 2);
        Fishery f = fishery(Fishery.Size.SMALL, 200);
        for (int n = 0; n < 60; n++) {
            live(1);
            f.liveUntil(region, catalog, lives.get(a).calendarDay(day));
            assertTrue(f.stock(SALT) <= Fishery.Size.SMALL.room && f.stock(FRESH) >= 0);
        }
        assertEquals(3, f.hands(), "what it sells pays them: " + Money.format(f.till()));
        // With nobody to sell to, they go one by one, but for the last.
        Fishery alone = fishery(Fishery.Size.LARGE, 90000);
        alone.liveUntil(region, catalog, 200);
        assertEquals(1, alone.hands());
        assertEquals(Fishery.Size.LARGE.room, alone.stock(SALT));
    }

    @Test
    void whatIsStolenFromTheCasksIsNotThereAndNobodyPaysForIt() {
        Fishery f = fishery(Fishery.Size.SMALL, 300);
        int had = f.stock(SALT);
        long till = f.till();
        assertEquals(4, f.steal(4));
        assertEquals(had - 4, f.stock(SALT));
        assertEquals(had - 4, f.steal(1000));
        assertEquals(0, f.steal(4));
        assertEquals(till, f.till());
    }

    @Test
    void thePlayerBuysAtTheFisheryCheaperThanTheShopsAndMayRobTheMuleteer() {
        int a = town(12, 0, 2);
        Fishery f = fishery(Fishery.Size.LARGE, 300);
        live(1);
        f.liveUntil(region, catalog, lives.get(a).calendarDay(day));
        assertEquals(Math.round(FishCart.price(catalog, SALT) * 0.75 * 100), f.price(catalog, SALT, 100), 100, "a quarter less");
        int had = f.stock(SALT);
        long till = f.till();
        assertTrue(f.sell(SALT, 10, f.price(catalog, SALT, 10)));
        assertEquals(had - 10, f.stock(SALT));
        assertEquals(till + f.price(catalog, SALT, 10), f.till());
        assertFalse(f.sell(SALT, 100000, 0));
        assertFalse(f.sell("minecraft:bread", 1, 0));
        Region.FishLoad load = region.robMuleteer(f.id(), ids.get(a)).orElseThrow();
        f.robbed();
        assertTrue(load.salted() > 0);
        assertTrue(region.robMuleteer(f.id(), ids.get(a)).isEmpty(), "once");
        int robbedOn = f.date();
        for (int n = 0; n < 6; n++) {
            live(1);
            f.liveUntil(region, catalog, robbedOn + n + 1);
            assertEquals(0, fishIn(a), "no fish these days");
            assertFalse(region.expectsFish(ids.get(a)));
        }
        f.liveUntil(region, catalog, robbedOn + 7);
        assertTrue(region.expectsFish(ids.get(a)));
    }

    @Test
    void aMuleteerInTheVillageAndHisLoadAreSavedAndNothingIsLostNorMadeUp() {
        int a = town(12, 0, 2);
        live(1);
        int date = lives.get(a).calendarDay(day);
        region.sendFish(ids.get(a), new Region.FishLoad(date + 1, "fishery:x", 5, 60));
        region.sendFish(ids.get(a), new Region.FishLoad(date + 1, "fishery:y", 0, 90));
        day++;
        region.beforeMorning(ids.get(a), day);
        lives.get(a).morning(day, random);
        FishCart cart = region.fishCart(ids.get(a)).orElseThrow();
        assertTrue(cart.cents() > 0);
        // The game is left in the middle of the day.
        Region back = new Region(RegionTuning.defaults());
        back.join(ids.get(a), "Aldea", 0, 0, lives.get(a));
        back.restore(region.snapshot());
        lives.get(a).evening(day, villages.get(a).simulateDay(random), false, random);
        back.afterEvening(ids.get(a), day);
        var x = back.takeFishSales("fishery:x");
        var y = back.takeFishSales("fishery:y");
        assertEquals(cart.cents(), x.get(0).cents() + y.get(0).cents());
        assertEquals(cart.left(SALT), x.get(0).saltedLeft() + y.get(0).saltedLeft());
        assertTrue(x.get(0).saltedLeft() <= 60 && y.get(0).saltedLeft() <= 90);
        assertTrue(back.takeFishSales("fishery:x").isEmpty());
        // A game from before the fish.
        Region old = new Region(RegionTuning.defaults());
        old.restore(new Region.RegionState(null, null, null, null, null, null, null, null));
        assertFalse(old.expectsFish(ids.get(a)));
        Fishery f = fishery(Fishery.Size.SMALL, 300);
        assertEquals(f.snapshot(), Fishery.restore(Fishery.Tuning.defaults(), f.snapshot()).snapshot());
    }

    @Test
    void robbedInTheVillageAMuleteerLosesOnlyHisPartOfWhatIsLeft() {
        int a = town(12, 0, 2);
        live(1);
        int date = lives.get(a).calendarDay(day);
        region.sendFish(ids.get(a), new Region.FishLoad(date + 1, "fishery:x", 0, 200));
        region.sendFish(ids.get(a), new Region.FishLoad(date + 1, "fishery:y", 0, 200));
        day++;
        region.beforeMorning(ids.get(a), day);
        lives.get(a).morning(day, random);
        assertEquals(java.util.Set.of("fishery:x", "fishery:y"), java.util.Set.copyOf(region.muleteersIn(ids.get(a))));
        FishCart cart = region.fishCart(ids.get(a)).orElseThrow();
        int left = cart.left(SALT);
        long cents = cart.cents();
        assertTrue(left > 0);
        var took = region.robInVillage("fishery:x", ids.get(a)).orElseThrow();
        assertEquals(left / 2.0, took.salted(), 1);
        assertEquals(left - took.salted(), cart.left(SALT));
        assertEquals(cents, cart.cents(), "the money is not on the mule");
        assertTrue(region.robInVillage("fishery:z", ids.get(a)).isEmpty());
    }

    @Test
    void aVillageThatIsForgottenSendsTheMuleteerHome() {
        int a = town(8, 0, 2);
        region.sendFish(ids.get(a), new Region.FishLoad(5, "fishery:x", 3, 20));
        region.forget(ids.get(a));
        assertEquals(List.of(new Region.FishSale(ids.get(a), 20, 0)), region.takeFishSales("fishery:x"));
    }

    @Test
    void freshFishGoesBadInTwoDaysAndTheSaltedKeeps() {
        var shop = new io.github.marcbalastegui.busybusiness.core.shop.Shop(UUID.randomUUID(), "", DefaultCatalog.FOOD);
        shop.stock(FRESH, 5);
        shop.stock(SALT, 5);
        for (int i = 0; i < 4; i++) {
            shop.closeDay();
            shop.discardExpired(catalog::shelfLife);
        }
        assertEquals(0, shop.stockOf(FRESH));
        assertEquals(5, shop.stockOf(SALT));
    }

    @Test
    void whatIsOnTheRoadIsSaved() {
        int from = town(12, 0, 2);
        town(10, 1400, 12);
        live(1);
        lives.get(from).exodus(day, "HUNGER");
        Region.RegionState saved = region.snapshot();
        Region back = new Region(RegionTuning.defaults());
        back.restore(saved);
        assertEquals(region.coming("v1"), back.coming("v1"));
        assertTrue(back.coming("v1") > 0);
    }
}
