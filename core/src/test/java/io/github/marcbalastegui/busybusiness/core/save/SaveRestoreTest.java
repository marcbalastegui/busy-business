package io.github.marcbalastegui.busybusiness.core.save;

import io.github.marcbalastegui.busybusiness.core.econ.Catalog;
import io.github.marcbalastegui.busybusiness.core.econ.DefaultCatalog;
import io.github.marcbalastegui.busybusiness.core.econ.Money;
import io.github.marcbalastegui.busybusiness.core.econ.Tuning;
import io.github.marcbalastegui.busybusiness.core.shop.Shop;
import io.github.marcbalastegui.busybusiness.core.village.Village;
import io.github.marcbalastegui.busybusiness.core.village.Villager;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Random;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Saving and loading the game must not change what happens next. */
class SaveRestoreTest {
    private static final String BREAD = "minecraft:bread";
    private final Catalog catalog = DefaultCatalog.create();
    private final Tuning tuning = Tuning.defaults();

    private Village village(Random random) {
        Village v = new Village("Aldea", catalog, tuning);
        String[] trades = {"minecraft:farmer", "minecraft:librarian", "minecraft:nitwit", "minecraft:toolsmith"};
        for (int i = 0; i < 12; i++) {
            v.addVillager(new Villager(new UUID(random.nextLong(), random.nextLong()),
                    catalog.profession(trades[i % trades.length]).orElseThrow(), Money.emeralds(5), random));
        }
        return v;
    }

    private static void days(Village v, Shop shop, Random random, int n) {
        for (int d = 0; d < n; d++) {
            shop.stock(BREAD, 6);
            v.simulateDay(random);
            shop.closeDay();
        }
    }

    @Test
    void aSavedVillageAndShopCarryOnExactlyAsIfNothingHappened() {
        Random r = new Random(3);
        Village original = village(r);
        Shop shop = new Shop("Panadería", DefaultCatalog.FOOD);
        shop.setPrice(BREAD, Money.emeralds(0.6));
        shop.setPlayerPresence(0.7);
        original.addShop(shop);
        days(original, shop, r, 10);

        Village copy = Village.restore(original.snapshot(), catalog, tuning);
        Shop shopCopy = Shop.restore(shop.snapshot());
        shopCopy.setPlayerPresence(0.7); // measured by the game each day, not saved
        copy.addShop(shopCopy);

        days(original, shop, new Random(9), 10);
        days(copy, shopCopy, new Random(9), 10);
        assertEquals(original.snapshot(), copy.snapshot());
        assertEquals(shop.snapshot(), shopCopy.snapshot());
        assertTrue(shop.till() > 0);
    }

    @Test
    void aVillagerWhoTookATradeKeepsPurseAndOpinionsButOnlyTheNeedsOfTheNewTrade() {
        Village v = village(new Random(1));
        Villager before = v.villagers().get(2); // a nitwit
        VillagerState saved = before.snapshot();
        Villager after = Villager.restore(saved, catalog.profession("minecraft:librarian").orElseThrow());
        assertEquals(before.purse(), after.purse());
        assertEquals(before.atHome(BREAD), after.atHome(BREAD));
        assertTrue(after.atHome("minecraft:paper") > 0);
    }

    @Test
    void anUnknownTradeComesBackJobless() {
        Village v = village(new Random(1));
        VillageState s = v.snapshot();
        var odd = s.villagers().get(0);
        var changed = new java.util.ArrayList<>(s.villagers());
        changed.set(0, new VillagerState(odd.id(), "othermod:alchemist", odd.purse(), odd.pantry(), odd.opinions(),
                0, null, false));
        Village back = Village.restore(new VillageState(s.name(), s.day(), s.treasury(), s.publicWorksSpent(),
                s.luxurySpent(), s.lonja(), changed), catalog, tuning);
        assertEquals(Village.JOBLESS, back.villagers().get(0).profession().id());
    }

    @Test
    void companiesAndTheirNamesSurviveASave() {
        Village v = village(new Random(2));
        var defaulters = new io.github.marcbalastegui.busybusiness.core.bank.DefaulterRegistry(300);
        var bank = new io.github.marcbalastegui.busybusiness.core.bank.Bank(UUID.randomUUID(), "Banco",
                new io.github.marcbalastegui.busybusiness.core.bank.Location(0, 0),
                io.github.marcbalastegui.busybusiness.core.bank.BankTuning.defaults(), defaulters);
        var hall = new io.github.marcbalastegui.busybusiness.core.land.TownHall(UUID.randomUUID(), v, bank, defaulters,
                new io.github.marcbalastegui.busybusiness.core.bank.Location(0, 0),
                io.github.marcbalastegui.busybusiness.core.land.LandTuning.defaults());
        var registry = new io.github.marcbalastegui.busybusiness.core.company.CompanyRegistry();
        var ct = io.github.marcbalastegui.busybusiness.core.company.CompanyTuning.defaults();
        UUID clerk = v.villagers().get(0).id();
        var agency = new io.github.marcbalastegui.busybusiness.core.company.Agency(
                io.github.marcbalastegui.busybusiness.core.company.Agency.Kind.AGENCY, clerk, v, catalog, bank, hall,
                null, null, registry, ct);
        UUID player = UUID.randomUUID();
        Shop shop = new Shop("Tienda", DefaultCatalog.FOOD);
        var company = agency.register(player, "Panadería Sol", DefaultCatalog.FOOD, 3);
        agency.registerShop(company, shop);

        var registryBack = io.github.marcbalastegui.busybusiness.core.company.CompanyRegistry.restore(registry.snapshot());
        var agencyBack = new io.github.marcbalastegui.busybusiness.core.company.Agency(
                io.github.marcbalastegui.busybusiness.core.company.Agency.Kind.AGENCY, clerk, v, catalog, bank, hall,
                null, null, registryBack, ct);
        Shop shopBack = Shop.restore(shop.snapshot());
        agency.snapshot().forEach(s -> agencyBack.restore(s, id -> id.equals(shopBack.id()) ? shopBack : null));
        assertEquals(agency.snapshot(), agencyBack.snapshot());
        assertTrue(agencyBack.companyOf(player).isPresent());
        assertTrue(shopBack.covers(DefaultCatalog.FOOD));
        assertTrue(registryBack.nameTaken("panadería sol"));
        org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
                () -> agencyBack.register(player, "Otra", DefaultCatalog.FOOD, 4));
    }

    /** A bank, town hall and agency with one company, its account, a loan and its licence fees. */
    private record Town(Village v, io.github.marcbalastegui.busybusiness.core.bank.DefaulterRegistry defaulters,
                        io.github.marcbalastegui.busybusiness.core.bank.Bank bank,
                        io.github.marcbalastegui.busybusiness.core.land.TownHall hall,
                        io.github.marcbalastegui.busybusiness.core.company.CompanyRegistry registry,
                        io.github.marcbalastegui.busybusiness.core.company.Agency agency) {}

    private Town town(Village v, UUID bankId, UUID clerk) {
        var defaulters = new io.github.marcbalastegui.busybusiness.core.bank.DefaulterRegistry(300);
        var bank = new io.github.marcbalastegui.busybusiness.core.bank.Bank(bankId, "Banco",
                new io.github.marcbalastegui.busybusiness.core.bank.Location(0, 0),
                io.github.marcbalastegui.busybusiness.core.bank.BankTuning.defaults(), defaulters);
        var hall = new io.github.marcbalastegui.busybusiness.core.land.TownHall(bankId, v, bank, defaulters,
                new io.github.marcbalastegui.busybusiness.core.bank.Location(0, 0),
                io.github.marcbalastegui.busybusiness.core.land.LandTuning.defaults());
        var registry = new io.github.marcbalastegui.busybusiness.core.company.CompanyRegistry();
        var agency = new io.github.marcbalastegui.busybusiness.core.company.Agency(
                io.github.marcbalastegui.busybusiness.core.company.Agency.Kind.AGENCY, clerk, v, catalog, bank, hall,
                null, null, registry, io.github.marcbalastegui.busybusiness.core.company.CompanyTuning.defaults());
        return new Town(v, defaulters, bank, hall, registry, agency);
    }

    private static io.github.marcbalastegui.busybusiness.core.save.BankState withoutIds(
            io.github.marcbalastegui.busybusiness.core.save.BankState s) {
        return new io.github.marcbalastegui.busybusiness.core.save.BankState(s.accounts(),
                s.bills().stream().map(b -> new io.github.marcbalastegui.busybusiness.core.save.BankState.BillState(
                        null, b.sequence(), b.payer(), b.payee(), b.concept(), b.amount(), b.dueDay(), b.kind(),
                        b.loanId(), b.lateFee(), b.status(), b.paidDay())).toList(),
                s.loans().stream().map(l -> new io.github.marcbalastegui.busybusiness.core.save.BankState.LoanState(
                        l.id(), l.borrower(), l.principal(), l.rate(), l.weeks(), l.collateralId(),
                        l.collateralValue(), l.startDay(), l.status(), l.warned(), l.downgraded(), l.closedDay(),
                        List.of())).toList(),
                s.histories(), s.listed(), s.strangers(), s.nextSequence());
    }

    private static void dawn(Town t, int day) {
        t.bank().startDay(day);
        t.agency().morning(day);
        t.hall().morning(day);
    }

    @Test
    void theBankAndItsBillsSurviveASaveAndGoOnTheSame() {
        UUID bankId = UUID.randomUUID();
        Village v = village(new Random(5));
        UUID clerk = v.villagers().get(0).id();
        Town t = town(v, bankId, clerk);
        UUID player = UUID.randomUUID();
        var company = t.agency().register(player, "Panadería Sol", DefaultCatalog.FOOD, 1);
        t.bank().openAccount(company.id());
        t.agency().accountOpened(company, 1);
        assertEquals(io.github.marcbalastegui.busybusiness.core.company.Company.GrantStatus.RUNNING,
                company.grantStatus(), "the grant is paid in when the account opens");
        t.bank().deposit(company.id(), 1, Money.emeralds(3));
        t.bank().takeLoan(company.id(), Money.emeralds(10), 4, 16, null, 1);
        // Spend most of it, so some bills will go unpaid and get late fees.
        t.bank().withdraw(company.id(), 2, t.bank().account(company.id()).orElseThrow().balance() - Money.emeralds(4));
        for (int day = 2; day <= 12; day++) dawn(t, day);

        // A second world loaded from what the first saved.
        Village v2 = Village.restore(v.snapshot(), catalog, tuning);
        Town u = town(v2, bankId, clerk);
        u.defaulters().restore(t.defaulters().snapshot());
        u.bank().restore(t.bank().snapshot());
        u.hall().restore(t.hall().snapshot(), id -> null);
        var registryBack = io.github.marcbalastegui.busybusiness.core.company.CompanyRegistry.restore(t.registry().snapshot());
        u = new Town(v2, u.defaulters(), u.bank(), u.hall(), registryBack,
                new io.github.marcbalastegui.busybusiness.core.company.Agency(
                        io.github.marcbalastegui.busybusiness.core.company.Agency.Kind.AGENCY, clerk, v2, catalog,
                        u.bank(), u.hall(), null, null, registryBack,
                        io.github.marcbalastegui.busybusiness.core.company.CompanyTuning.defaults()));
        Town back = u;
        t.agency().snapshot().forEach(c -> back.agency().restore(c, id -> null));
        assertEquals(t.bank().snapshot(), back.bank().snapshot());
        assertEquals(t.hall().snapshot(), back.hall().snapshot());
        assertEquals(t.agency().snapshot(), back.agency().snapshot());

        for (int day = 13; day <= 40; day++) {
            dawn(t, day);
            dawn(back, day);
        }
        // Bills made after loading get new random ids in each world: compare everything else.
        assertEquals(withoutIds(t.bank().snapshot()), withoutIds(back.bank().snapshot()), "both go on the same");
        assertEquals(t.agency().snapshot().get(0).grantStatus(), back.agency().snapshot().get(0).grantStatus());
        assertEquals(t.agency().snapshot().get(0).licences().get(0).suspended(),
                back.agency().snapshot().get(0).licences().get(0).suspended());
        assertEquals(t.v().treasury(), back.v().treasury(), "licence fees reach the treasury in both");
        assertTrue(t.bank().account(company.id()).orElseThrow().isConsistent());
        assertTrue(t.bank().loans().get(0).status() != io.github.marcbalastegui.busybusiness.core.bank.Loan.Status.ACTIVE,
                "the loan ended one way or another: " + t.bank().loans().get(0).status());
    }

    @Test
    void goodsTakenOutLeaveNewestFirstAndTheTillPaysOutWhatItHas() {
        Shop shop = new Shop("Panadería", DefaultCatalog.FOOD);
        shop.stock(BREAD, 5);
        shop.closeDay();
        shop.stock(BREAD, 3);
        assertEquals(3, shop.remove(BREAD, 3));
        shop.closeDay();
        shop.closeDay();
        shop.closeDay();
        shop.discardExpired(catalog::shelfLife);
        assertEquals(0, shop.stockOf(BREAD), "the 5 old loaves went bad: the 3 new ones had been taken out");
        assertFalse(shop.takeFromTill(1));
    }
}
