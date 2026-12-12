package io.github.marcbalastegui.busybusiness.core.save;

import io.github.marcbalastegui.busybusiness.core.econ.Catalog;
import io.github.marcbalastegui.busybusiness.core.econ.DefaultCatalog;
import io.github.marcbalastegui.busybusiness.core.econ.Money;
import io.github.marcbalastegui.busybusiness.core.econ.Tuning;
import io.github.marcbalastegui.busybusiness.core.shop.Shop;
import io.github.marcbalastegui.busybusiness.core.village.Village;
import io.github.marcbalastegui.busybusiness.core.village.Villager;
import org.junit.jupiter.api.Test;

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
