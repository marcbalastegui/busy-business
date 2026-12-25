package io.github.marcbalastegui.busybusiness.core.crime;

import io.github.marcbalastegui.busybusiness.core.bank.Bank;
import io.github.marcbalastegui.busybusiness.core.bank.BankTuning;
import io.github.marcbalastegui.busybusiness.core.bank.DefaulterRegistry;
import io.github.marcbalastegui.busybusiness.core.bank.Location;
import io.github.marcbalastegui.busybusiness.core.econ.Catalog;
import io.github.marcbalastegui.busybusiness.core.econ.DefaultCatalog;
import io.github.marcbalastegui.busybusiness.core.econ.Money;
import io.github.marcbalastegui.busybusiness.core.econ.Tuning;
import io.github.marcbalastegui.busybusiness.core.life.LifeTuning;
import io.github.marcbalastegui.busybusiness.core.life.Names;
import io.github.marcbalastegui.busybusiness.core.life.Person;
import io.github.marcbalastegui.busybusiness.core.life.VillageLife;
import io.github.marcbalastegui.busybusiness.core.save.LifeState;
import io.github.marcbalastegui.busybusiness.core.shop.Shop;
import io.github.marcbalastegui.busybusiness.core.sim.LifeScenario;
import io.github.marcbalastegui.busybusiness.core.supply.SupplyContract;
import io.github.marcbalastegui.busybusiness.core.supply.SupplyNotice;
import io.github.marcbalastegui.busybusiness.core.supply.SupplyTuning;
import io.github.marcbalastegui.busybusiness.core.supply.Suppliers;
import io.github.marcbalastegui.busybusiness.core.town.Chronicle;
import io.github.marcbalastegui.busybusiness.core.village.Village;
import io.github.marcbalastegui.busybusiness.core.village.Villager;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Random;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/** Crime and punishment (DESIGN.md 6, "Delitos", decided by Marc on 17 Dec). */
class CrimeTest {
    private final Catalog catalog = DefaultCatalog.create();
    private final CrimeTuning crime = CrimeTuning.defaults();
    private final Random random = new Random(11);
    private final UUID player = new UUID(7, 7);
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
        life = new VillageLife(village, catalog, LifeTuning.defaults(), Names.PLAINS, null, (id, good) -> 0);
        life.setBeds(adults + 4);
        live(1);
    }

    private void live(int days) {
        for (int i = 0; i < days; i++) {
            day++;
            life.morning(day, random);
            life.evening(day, village.simulateDay(random), false, random);
        }
    }

    private List<UUID> adults(int n) {
        return life.people().stream().filter(p -> !p.isChild()).map(Person::id).limit(n).toList();
    }

    // ---------------------------------------------------------------- players

    @Test
    void whatNobodySeesDidNotHappen() {
        village(8);
        Justice.Verdict v = life.justice().report(day, player, Crime.THEFT, Money.emeralds(3), List.of(), false);
        assertEquals(Justice.Outcome.UNSEEN, v.outcome());
        assertEquals(0, life.justice().offences(player));
        assertEquals(0, life.standing().fame(player), 1e-9);
    }

    @Test
    void fakeEmeraldsAreFoundOutDaysLaterAndOwed() {
        village(8);
        UUID keeper = adults(1).get(0);
        life.justice().passFakes(day, player, keeper, null, 4, 2);
        assertFalse(life.justice().isWanted(player), "not yet");
        live(1);
        assertFalse(life.justice().isWanted(player), "nor the next day");
        live(2);
        assertTrue(life.justice().isWanted(player), "found out");
        assertEquals(crime.fine(Money.emeralds(4)), life.justice().owed(player).orElseThrow().longValue());
        assertTrue(life.standing().opinion(player, keeper) < 0, "who was paid thinks worse of them");
        assertEquals(1, life.justice().takeFound().size());
        assertEquals(0, life.justice().takeFound().size(), "told only once");
        long owed = life.justice().owed(player).orElseThrow();
        live(3);
        assertEquals(owed, life.justice().owed(player).orElseThrow().longValue(), "and only charged once");
    }

    @Test
    void aFakeSealMakesAnotherStorePayUntilItIsFoundOut() {
        village(12);
        live(1);
        var store = life.stores().all().stream().filter(s -> !s.isForSale()).findFirst().orElseThrow();
        UUID maker = adults(12).stream().filter(id -> !id.equals(store.keeper())).findFirst().orElseThrow();
        store.shop().addToTill(Money.emeralds(50));
        Justice j = life.justice();
        j.forge(day, player, store.keeper(), store.id(), maker, "minecraft:bread", 4, 3);
        assertEquals(4, j.pledged(maker, "minecraft:bread"), 1e-9);
        live(2);
        assertFalse(j.isWanted(player), "not found out yet");
        Justice.Forged f = j.forged().get(0);
        assertTrue(f.waiting() > 0 && f.paid() > 0, "the store paid for " + f);
        assertEquals(f.waiting(), j.takeForged(f, 99));
        assertEquals(0, j.forged().get(0).waiting(), "taken once");
        live(3);
        assertTrue(j.forged().isEmpty(), "found out");
        Justice.Forged end = j.takeFoundForged().get(0);
        assertEquals(crime.fine(end.paid()), j.owed(player).orElseThrow().longValue());
        assertTrue(life.standing().opinion(player, store.keeper()) < 0);
        assertEquals(0, j.pledged(maker, "minecraft:bread"), 1e-9);
    }

    @Test
    void beingSeenWithSomethingIllegalIsFinedAsStealing() {
        village(8);
        Justice.Verdict v = life.justice().report(day, player, Crime.CONTRABAND, 0, adults(1), false);
        assertEquals(Justice.Outcome.FINE, v.outcome());
        assertEquals(Money.emeralds(5), v.fine());
        assertFalse(Crime.CONTRABAND.isMinor());
    }

    @Test
    void theFirstTimeIsAFineOfFiveEmeraldsAndTwiceWhatWasStolen() {
        village(8);
        UUID witness = adults(1).get(0);
        Justice.Verdict v = life.justice().report(day, player, Crime.THEFT, Money.emeralds(3), List.of(witness), false);
        assertEquals(Justice.Outcome.FINE, v.outcome());
        assertEquals(Money.emeralds(5 + 2 * 3), v.fine());
        assertFalse(v.confiscate());
        assertEquals(-10, life.standing().opinion(player, witness), 1e-9, "the witness thinks worse of them");
        long before = village.treasury();
        life.justice().finePaid(v.fine());
        assertEquals(before + v.fine(), village.treasury(), "the fine goes to the treasury");
    }

    @Test
    void againOrGraveIsTheCellsAndAGraveOneEmptiesThePockets() {
        village(8);
        Justice j = life.justice();
        assertEquals(Justice.Outcome.FINE, j.report(day, player, Crime.ASSAULT, 0, List.of(), true).outcome(),
                "a golem is a witness too");
        Justice.Verdict again = j.report(day, player, Crime.TRESPASS, 0, List.of(), true);
        assertEquals(Justice.Outcome.JAIL, again.outcome());
        assertFalse(again.confiscate());
        UUID other = new UUID(8, 8);
        Justice.Verdict grave = j.report(day, other, Crime.GRAVE, 0, adults(1), false);
        assertEquals(Justice.Outcome.JAIL, grave.outcome(), "grave the first time");
        assertTrue(grave.confiscate());
        assertEquals(Money.emeralds(20), j.bail());
        assertTrue(life.chronicle().entries().stream().anyMatch(e -> e.kind() == Chronicle.Kind.PLAYER_JAILED));
    }

    @Test
    void eachBlowIsFinedAndTheFifthIsTheCellsPayOrNot() {
        village(8);
        Justice j = life.justice();
        for (int round = 0; round < 2; round++) {
            for (int i = 1; i <= 4; i++) {
                Justice.Verdict v = j.report(day, player, Crime.ASSAULT, 0, adults(1), false);
                assertEquals(Justice.Outcome.FINE, v.outcome(), "blow " + i);
                assertFalse(v.firm());
                j.restore(j.snapshot()); // the count is saved
            }
            Justice.Verdict fifth = j.report(day, player, Crime.ASSAULT, 0, adults(1), false);
            assertEquals(Justice.Outcome.JAIL, fifth.outcome());
            assertTrue(fifth.firm(), "no money mends it");
            assertFalse(fifth.confiscate(), "but their pockets are not emptied");
        }
    }

    @Test
    void whoEscapesIsWantedUntilTheyPayTheFineTwice() {
        village(8);
        Justice j = life.justice();
        j.escaped(day, player, Money.emeralds(9));
        assertTrue(j.isWanted(player));
        assertEquals(Money.emeralds(18), j.owed(player).orElseThrow());
        long before = village.treasury();
        j.settled(player);
        assertFalse(j.isWanted(player));
        assertEquals(before + Money.emeralds(18), village.treasury());
    }

    @Test
    void theDebtNeverGrowsWithoutEndAndTheCellsPayNobody() {
        village(8);
        Justice j = life.justice();
        long before = village.treasury();
        long fine = Money.emeralds(9);
        j.charge(player, fine);
        assertEquals(fine, j.owed(player).orElseThrow(), "charged once, not doubled");
        assertEquals(fine, j.dropped(player));
        for (int i = 0; i < 20; i++) {
            j.escaped(day, player, fine);
            assertEquals(2 * fine, j.owed(player).orElseThrow(), "the same however many times they escape");
            j.dropped(player);
        }
        assertEquals(before, village.treasury(), "nobody paid");
        j.escaped(day, player, Money.emeralds(1_000_000));
        assertEquals(Justice.MOST_OWED, j.owed(player).orElseThrow());
        j.pardon(player);
        assertFalse(j.isWanted(player));
    }

    // ---------------------------------------------------------------- villager thieves

    @Test
    void aFewStealByCharacter() {
        village(8);
        long thieves = 0;
        Random r = new Random(3);
        for (int i = 0; i < 10_000; i++) {
            if (life.justice().thiefByCharacter(new UUID(r.nextLong(), r.nextLong()))) thieves++;
        }
        assertEquals(500, thieves, 120, "about 5 %: " + thieves);
    }

    @Test
    void thievesStealAndTheMagnifierGivesItBack() {
        village(12);
        // A thief by character comes to live here, and a player's shop has bread and money.
        UUID thief = null;
        for (long i = 1; thief == null; i++) if (life.justice().thiefByCharacter(new UUID(4, i))) thief = new UUID(4, i);
        village.addVillager(new Villager(thief, catalog.profession("minecraft:farmer").orElseThrow(), Money.emeralds(5)));
        Shop mine = new Shop(new UUID(5, 5), "Mine", DefaultCatalog.FOOD);
        mine.stock("minecraft:bread", 500);
        mine.setPrice("minecraft:bread", Money.emeralds(50)); // nobody can buy it
        mine.addToTill(Money.emeralds(30));
        village.addShop(mine);
        int stolenAt = -1;
        for (int i = 0; i < 400 && stolenAt < 0; i++) {
            live(1);
            if (!life.justice().theftsFrom(mine.id(), 0).isEmpty()) stolenAt = day;
        }
        assertTrue(stolenAt > 0, "somebody stole from the shop");
        Justice.Theft t = life.justice().theftsFrom(mine.id(), 0).get(0);
        if (!t.caught()) {
            assertTrue(life.justice().isThief(t.thief()), "the magnifier marks the thief");
            int breadBefore = mine.stockOf("minecraft:bread");
            long tillBefore = mine.till();
            List<Justice.Theft> back = life.justice().catchThief(day, t.thief());
            assertFalse(back.isEmpty());
            assertFalse(life.justice().isThief(t.thief()), "caught");
            assertTrue(mine.stockOf("minecraft:bread") > breadBefore || mine.till() > tillBefore,
                    "what was taken goes back");
        }
        assertTrue(life.chronicle().entries().stream().anyMatch(e -> e.kind() == Chronicle.Kind.THIEF_CAUGHT));
    }

    @Test
    void justiceIsSavedWithTheVillage() {
        village(8);
        life.justice().report(day, player, Crime.THEFT, 0, adults(1), false);
        life.justice().escaped(day, player, Money.emeralds(5));
        LifeState saved = life.snapshot();
        VillageLife again = new VillageLife(village, catalog, LifeTuning.defaults(), Names.PLAINS, null, (id, good) -> 0);
        again.restore(saved);
        assertEquals(1, again.justice().offences(player));
        assertTrue(again.justice().isWanted(player));
    }

    // ---------------------------------------------------------------- cheating producers

    @Test
    void aCheatKeepsAFifthAndTheMagnifierBreaksTheContract() {
        Village v = new Village("test", catalog, Tuning.defaults());
        BankTuning bankTuning = BankTuning.defaults();
        DefaulterRegistry registry = new DefaulterRegistry(bankTuning.registerBlocksPerDay());
        Bank bank = new Bank(new UUID(9, 9), "Bank", new Location(0, 0), bankTuning, registry);
        UUID buyer = new UUID(1, 1);
        bank.openAccount(buyer);
        bank.deposit(buyer, 0, Money.emeralds(500));
        Suppliers suppliers = new Suppliers(v, catalog, bank, registry, new Location(0, 0), SupplyTuning.defaults());
        UUID cheat = null;
        for (long i = 1; cheat == null; i++) {
            if (suppliers.cheats(new UUID(3, i))) cheat = new UUID(3, i);
        }
        v.addVillager(new Villager(cheat, catalog.profession("minecraft:farmer").orElseThrow(), 0));
        suppliers.setReliability(cheat, 1.0);
        Shop bakery = new Shop("bakery", DefaultCatalog.FOOD);
        bakery.setPrice("minecraft:bread", Money.emeralds(0.5));
        SupplyContract c = suppliers.sign(buyer, bakery, cheat, "minecraft:bread", 5, 4, 0);
        Random r = new Random(1);
        for (int d = 1; d <= 10; d++) {
            bank.startDay(d);
            suppliers.morning(d, r);
        }
        int arrived = bakery.stockOf("minecraft:bread");
        assertTrue(c.delivered() > arrived, "the note says more than came: " + c.delivered() + " vs " + arrived);
        assertEquals(0.8, arrived / (double) c.delivered(), 0.12);
        assertTrue(suppliers.isCheating(cheat));
        long overbilled = suppliers.overbilled(c.id());
        assertTrue(overbilled > 0);
        long before = bank.account(buyer).orElseThrow().balance();
        List<SupplyNotice> caught = suppliers.catchCheat(cheat, 11);
        assertEquals(1, caught.size());
        assertEquals(SupplyNotice.Kind.CHEAT_CAUGHT, caught.get(0).kind());
        assertEquals(before + overbilled, bank.account(buyer).orElseThrow().balance(), "charged too much, given back");
        assertFalse(c.isRunning(), "the contract ends");
        assertFalse(suppliers.cheats(cheat), "caught, they do not try it again");
        assertTrue(suppliers.catchCheat(cheat, 12).isEmpty());
    }

    @Test
    void companiesAndMostVillagersDoNotCheat() {
        Village v = new Village("test", catalog, Tuning.defaults());
        BankTuning bankTuning = BankTuning.defaults();
        DefaulterRegistry registry = new DefaulterRegistry(bankTuning.registerBlocksPerDay());
        Bank bank = new Bank(new UUID(9, 9), "Bank", new Location(0, 0), bankTuning, registry);
        Suppliers suppliers = new Suppliers(v, catalog, bank, registry, new Location(0, 0), SupplyTuning.defaults());
        Random r = new Random(4);
        long cheats = 0;
        for (int i = 0; i < 10_000; i++) if (suppliers.cheats(new UUID(r.nextLong(), r.nextLong()))) cheats++;
        assertEquals(1500, cheats, 200, "about 15 %: " + cheats);
    }
}
