package io.github.marcbalastegui.busybusiness.core.life;

import io.github.marcbalastegui.busybusiness.core.econ.Catalog;
import io.github.marcbalastegui.busybusiness.core.econ.DefaultCatalog;
import io.github.marcbalastegui.busybusiness.core.econ.Money;
import io.github.marcbalastegui.busybusiness.core.econ.Tuning;
import io.github.marcbalastegui.busybusiness.core.life.Government.Law;
import io.github.marcbalastegui.busybusiness.core.save.LifeState;
import io.github.marcbalastegui.busybusiness.core.shop.Shop;
import io.github.marcbalastegui.busybusiness.core.sim.LifeScenario;
import io.github.marcbalastegui.busybusiness.core.town.Calendar;
import io.github.marcbalastegui.busybusiness.core.town.Chronicle;
import io.github.marcbalastegui.busybusiness.core.village.Village;
import io.github.marcbalastegui.busybusiness.core.village.Villager;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Random;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/** Elections and laws (DESIGN.md 6, "Elecciones y leyes"). */
class GovernmentTest {
    private final Catalog catalog = DefaultCatalog.create();
    private final Random random = new Random(11);
    private final UUID player = new UUID(7, 7);
    private Village village;
    private VillageLife life;
    private Government gov;
    private int day;

    private void village(int adults) {
        village = new Village("test", catalog, Tuning.defaults());
        LifeScenario.villageOf(adults).forEach((trade, n) -> {
            for (int i = 0; i < n; i++) {
                village.addVillager(new Villager(new UUID(random.nextLong(), random.nextLong()),
                        catalog.profession(trade).orElseThrow(), Money.emeralds(5), random));
            }
        });
        life = new VillageLife(village, catalog, LifeTuning.defaults(), Names.PLAINS, null, (id, good) -> 0);
        life.setBeds(adults + 4);
        life.setMarketSeed(7);
        life.setPeopleChange(false);
        gov = life.government();
    }

    private void live(int days) {
        for (int i = 0; i < days; i++) {
            day++;
            life.morning(day, random);
            life.evening(day, village.simulateDay(random), false, random);
        }
    }

    private void liveUntilCampaign() {
        live(1);
        while (!gov.campaignOpen()) live(1);
    }

    private void liveUntilVoted() {
        while (gov.campaignOpen()) live(1);
    }

    private List<UUID> adults() {
        return life.people().stream().filter(p -> !p.isChild()).map(Person::id).toList();
    }

    private void honour() {
        for (UUID a : adults()) life.standing().touch(player, a, 30);
        life.standing().askForLetter(day, player);
        for (UUID a : adults()) life.standing().touch(player, a, 30);
        life.standing().askForLetter(day, player);
        assertEquals(Standing.Level.HONOURED, life.standing().level(player));
    }

    @Test
    void threeDaysBeforeTheEndOfTheSeasonTheCandidatesArePostedAndOnItsLastDayTheVillageVotes() {
        village(12);
        live(1);
        UUID mayor = adults().get(0);
        gov.foundMayor(mayor);
        liveUntilCampaign();
        assertEquals(Calendar.SEASON - 3, Calendar.dayOfSeason(life.calendarDay(day)));
        assertEquals(3, gov.candidates().size(), "the mayor and two neighbours");
        assertEquals(mayor, gov.candidates().get(0).id());
        gov.candidates().forEach(c -> assertTrue(Law.fit(c.laws())));
        liveUntilVoted();
        assertEquals(Calendar.SEASON, Calendar.dayOfSeason(life.calendarDay(day)));
        Government.Result r = gov.lastResult().orElseThrow();
        assertEquals(adults().size(), r.votes().stream().mapToInt(Integer::intValue).sum(), "every grown-up votes once");
        assertEquals(r.elected().id(), gov.mayor());
        assertEquals(Set(r.elected().laws()), gov.laws());
        assertEquals(1, life.chronicle().entries().stream().filter(e -> e.kind() == Chronicle.Kind.ELECTED).count());
        if (!r.elected().id().equals(mayor)) {
            assertEquals(List.of(new Government.Change(mayor, r.elected().id())), gov.takeChanges());
        }
    }

    private static java.util.Set<Law> Set(List<Law> laws) { return java.util.Set.copyOf(laws); }

    @Test
    void aPlayerOfHonourStandsWinsAndGovernsWithTheOldMayorAsClerk() {
        village(12);
        live(1);
        UUID mayor = adults().get(0);
        gov.foundMayor(mayor);
        assertFalse(gov.signUp(player, List.of(Law.TAX_LOW)), "a stranger cannot stand");
        honour();
        assertFalse(gov.signUp(player, List.of(Law.TAX_LOW, Law.TAX_HIGH)), "laws against each other");
        assertTrue(gov.signUp(player, List.of(Law.POOR_RELIEF, Law.TAX_LOW)));
        liveUntilCampaign();
        assertTrue(gov.candidates().stream().anyMatch(c -> c.id().equals(player)));
        assertTrue(gov.vote(player, player));
        liveUntilVoted();
        assertTrue(gov.isPlayerMayor());
        assertEquals(player, gov.mayor());
        assertEquals(mayor, gov.atTheDesk(), "the old mayor does the papers");
        assertTrue(gov.has(Law.POOR_RELIEF) && gov.has(Law.TAX_LOW));
        assertEquals(0.5, village.taxFactor());
        // At the desk: laws and works, all in the chronicle, never into their pocket.
        assertTrue(gov.setLaws(day, player, List.of(Law.TAX_HIGH)));
        assertEquals(1.5, village.taxFactor());
        assertFalse(gov.setLaws(day, adults().get(1), List.of(Law.TAX_LOW)), "only the mayor");
        village.addToTreasury(Money.emeralds(30));
        long before = village.treasury();
        assertEquals(Money.emeralds(10), gov.orderWorks(day, player, Money.emeralds(10)));
        assertEquals(before - Money.emeralds(10), village.treasury());
        assertTrue(life.chronicle().entries().stream().anyMatch(e -> e.kind() == Chronicle.Kind.LAWS_CHANGED));
        assertTrue(life.chronicle().entries().stream().anyMatch(e -> e.kind() == Chronicle.Kind.WORKS_ORDERED));
        // Caught in a crime: the village votes again.
        life.justice().report(day, player, io.github.marcbalastegui.busybusiness.core.crime.Crime.THEFT, 0,
                List.of(adults().get(1)), false);
        assertTrue(gov.campaignOpen() && gov.isEarly());
    }

    @Test
    void aVoteBoughtCountsButOnlyForACandidate() {
        village(12);
        live(1);
        gov.foundMayor(adults().get(0));
        UUID voter = adults().get(3);
        assertFalse(gov.bribe(player, voter), "no campaign");
        honour();
        gov.signUp(player, List.of());
        liveUntilCampaign();
        Person p = life.person(voter).orElseThrow();
        Government.Candidate me = gov.candidates().stream().filter(c -> c.id().equals(player)).findFirst().orElseThrow();
        double before = gov.score(p, me);
        assertTrue(gov.bribe(player, voter));
        assertEquals(before + gov.tuning().bribe(), gov.score(p, me), 1e-9);
    }

    @Test
    void aHungryVillageVotesEarly() {
        village(12);
        live(1);
        gov.foundMayor(adults().get(0));
        life.setHarvest(0);
        life.setRoads(0);
        for (Shop s : village.shops()) s.setClosedForHolidays(true);
        int start = day;
        while (!gov.campaignOpen() && day < start + 20) live(1);
        assertTrue(gov.campaignOpen());
        assertTrue(gov.isEarly() || Calendar.dayOfSeason(life.calendarDay(day)) == Calendar.SEASON - 3);
    }

    @Test
    void theLawsChangeTheDay() {
        village(12);
        live(2);
        // The price cap brings dear food down to 1.2 times its fair price.
        Shop shop = village.shops().stream().filter(s -> catalog.foods().stream().anyMatch(f -> s.sells(f.id())))
                .findFirst().orElseThrow();
        String food = catalog.foods().stream().map(f -> f.id()).filter(shop::sells).findFirst().orElseThrow();
        shop.setPrice(food, village.fairPrice(food) * 5);
        village.capFoodPrices(1.2);
        assertEquals(Math.round(village.fairPrice(food) * 1.2), shop.prices().get(food));
        // Help for the poor: the treasury buys a hungry villager a meal.
        village.addToTreasury(Money.emeralds(10));
        Villager v = village.villagers().get(0);
        double home = v.atHome(Village.FOOD);
        long treasury = village.treasury();
        assertTrue(village.relieve(v.id()));
        assertTrue(v.atHome(Village.FOOD) > home && village.treasury() < treasury);
        // Holidays: none at all, or one more each week.
        life.government().restore(new Government.GovState(null, false, null, List.of(Law.FEWER_HOLIDAYS), null, null,
                -1, false, null, null, null, 0, null));
        assertTrue(java.util.stream.IntStream.range(0, Calendar.YEAR).noneMatch(life::isHoliday));
        Government again = new VillageLife(village, catalog, LifeTuning.defaults(), Names.PLAINS, null, (id, g) -> 0).government();
        assertNotNull(again);
    }

    @Test
    void itIsSavedWithTheVillage() {
        village(12);
        live(1);
        gov.foundMayor(adults().get(0));
        honour();
        gov.signUp(player, List.of(Law.CURFEW));
        liveUntilCampaign();
        gov.vote(player, player);
        LifeState s = life.snapshot();
        VillageLife back = new VillageLife(village, catalog, LifeTuning.defaults(), Names.PLAINS, null, (id, g) -> 0);
        back.restore(s);
        Government g = back.government();
        assertEquals(gov.mayor(), g.mayor());
        assertEquals(gov.candidates(), g.candidates());
        assertEquals(gov.voteDate(), g.voteDate());
        assertEquals(java.util.Optional.of(player), g.votedFor(player));
        assertEquals(gov.signedUp(player), g.signedUp(player));
    }
}
