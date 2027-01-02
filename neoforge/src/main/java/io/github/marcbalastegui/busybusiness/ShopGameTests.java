package io.github.marcbalastegui.busybusiness;

import java.util.List;
import io.github.marcbalastegui.busybusiness.block.StoreroomBlockEntity;
import io.github.marcbalastegui.busybusiness.core.econ.Money;
import io.github.marcbalastegui.busybusiness.core.land.Plot;
import io.github.marcbalastegui.busybusiness.core.staff.Employee;
import io.github.marcbalastegui.busybusiness.core.staff.Role;
import io.github.marcbalastegui.busybusiness.world.AgencyService;
import io.github.marcbalastegui.busybusiness.world.BankService;
import io.github.marcbalastegui.busybusiness.world.ProducerBuildings;
import io.github.marcbalastegui.busybusiness.world.ShopService;
import io.github.marcbalastegui.busybusiness.world.ShopWorld;
import io.github.marcbalastegui.busybusiness.world.StaffService;
import io.github.marcbalastegui.busybusiness.world.SupplyService;
import io.github.marcbalastegui.busybusiness.world.TownHallService;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.PoiTypeTags;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Checks the shop, the agency, the bank and the town hall inside a real (headless) world, so
 * this runs on the game test server. Only loaded in development, never in a player's game.
 */
@GameTestHolder(BusyBusiness.MOD_ID)
@PrefixGameTestTemplate(false)
public final class ShopGameTests {
    private ShopGameTests() {}

    static {
        // NeoForge loads this class in any development game too (runClient), only to list the tests: the switches
        // below are for the test server alone, or Marc's own test world would run without region, crimes or assaults.
        if (net.neoforged.neoforge.gametest.GameTestHooks.isGametestServer()) {
            // The test villages are a few hundred blocks apart: as a region they would trade with each other.
            io.github.marcbalastegui.busybusiness.world.Regions.enabled = false;
            io.github.marcbalastegui.busybusiness.world.Assaults.automatic = false;
            // What the test players do must not land them in the cells; the crime test calls the justice itself.
            io.github.marcbalastegui.busybusiness.world.Crimes.automatic = false;
            io.github.marcbalastegui.busybusiness.world.Traditions.automatic = false; // only in the test of the feast
        }
    }

    /**
     * The test world is kept between runs: the village around this bell starts clean, and a bell is put there.
     */
    /**
     * Development only: {@code -Dbusybusiness.tests} leaves only some of the tests, those whose name matches it, or one
     * part of so many ("2/4"). The data packs are read after the tests are known and before the server takes them.
     */
    static void choose(net.neoforged.neoforge.event.AddReloadListenerEvent event) {
        String which = System.getProperty("busybusiness.tests");
        var all = net.minecraft.gametest.framework.GameTestRegistry.getAllTestFunctions();
        if (which.matches("\\d+/\\d+")) {
            int part = Integer.parseInt(which.split("/")[0]) - 1, of = Integer.parseInt(which.split("/")[1]);
            List<String> names = all.stream().map(t -> t.testName()).sorted().toList();
            all.removeIf(t -> names.indexOf(t.testName()) % of != part);
        } else {
            all.removeIf(t -> !t.testName().substring(t.testName().lastIndexOf('.') + 1).matches("(?i)" + which));
        }
    }

    private static void freshVillage(GameTestHelper helper, int x, int z) {
        // Players of earlier tests stay in the world, and one nearby would be watching this shop.
        helper.getLevel().players().forEach(p -> p.setPos(0.5, p.getY(), 0.5));
        ShopWorld.get(helper.getLevel()).forgetVillage(helper.absolutePos(new BlockPos(x, 1, z)));
        helper.setBlock(x, 1, z, Blocks.BELL);
        io.github.marcbalastegui.busybusiness.world.Market.automatic = false; // only where a test asks for one
        io.github.marcbalastegui.busybusiness.world.Neighbours.automatic = false;
        io.github.marcbalastegui.busybusiness.world.Neighbours.peopleChange = false; // only where a test asks for it
        // The test villages are a few hundred blocks apart: as neighbours they would trade with each other.
        io.github.marcbalastegui.busybusiness.world.Regions.enabled = false;
        io.github.marcbalastegui.busybusiness.world.Bells.enabled = false; // they are side by side
    }

    private static Villager villager(GameTestHelper helper, int x, int z, VillagerProfession profession) {
        Villager v = helper.spawn(EntityType.VILLAGER, x, 1, z);
        if (profession != null) v.setVillagerData(v.getVillagerData().setProfession(profession));
        return v;
    }

    /** Company names are unique in the world, which is kept between runs: one name per run. */
    static String name(String base) {
        return base + " " + Long.toString(System.nanoTime() % 1_000_000_000L, 36);
    }

    private static ShopWorld.VillageEntry villageOf(ShopWorld world, ServerPlayer player) {
        return world.villages().values().stream().filter(e -> e.agency != null
                && e.agency.companyOf(player.getUUID()).isPresent()).findFirst().orElseThrow();
    }

    @GameTest(template = "floor", batch = "busybusiness_1")
    public static void aCompanyOnAStallSellsBread(GameTestHelper helper) {
        var level = helper.getLevel();
        freshVillage(helper, 4, 4);
        for (int i = 0; i < 6; i++) villager(helper, 5 + i % 3, 6 + i / 3, null);
        Villager clerk = villager(helper, 7, 2, ModContent.CLERK.get());
        Villager banker = villager(helper, 1, 7, ModContent.BANKER.get());
        Villager mayor = villager(helper, 3, 7, ModContent.MAYOR.get());
        ServerPlayer player = helper.makeMockServerPlayerInLevel();

        BlockPos counter = helper.absolutePos(new BlockPos(1, 1, 1));
        helper.setBlock(1, 1, 1, ModContent.COUNTER.get());
        helper.setBlock(2, 1, 1, ModContent.STOREROOM.get());
        StoreroomBlockEntity room = helper.getBlockEntity(new BlockPos(2, 1, 1));
        room.setItem(0, new ItemStack(Items.BREAD, 40));
        ShopService.registerCounter(level, counter, player.getUUID(), "Tester", null);
        ShopWorld world = ShopWorld.get(level);
        ShopWorld.ShopEntry shop = world.shops().get(counter);
        helper.assertTrue(shop.bell != null && shop.shop == null, "without a company the counter should wait");

        String name = name("Sol");
        helper.assertTrue(!AgencyService.register(level, clerk, player.getUUID(), "AB", "food").ok(), "too short");
        AgencyService.Result r = AgencyService.register(level, clerk, player.getUUID(), name, "food");
        helper.assertTrue(r.ok(), "the company should register: " + r.message().getString());
        helper.assertTrue(!AgencyService.register(level, clerk, new java.util.UUID(3, 4), name.toUpperCase(), "food").ok(),
                "names are unique");
        helper.assertTrue(shop.shop != null && shop.shop.covers("food"), "the counter joins the company");
        helper.assertTrue(!shop.shop.hasPremises(), "but off its land it does not sell");
        helper.assertTrue(!AgencyService.addSector(level, clerk, player.getUUID(), "tools").ok(), "no account yet");
        var village = world.villages().get(shop.bell);
        helper.assertTrue(village.village.villagers().size() == 9, "6 villagers, clerk, banker, mayor: "
                + village.village.villagers().size());

        helper.assertTrue(BankService.openAccount(level, banker, player).ok(), "account");
        TownHallService.Result stall = TownHallService.rentStall(level, mayor, player, counter);
        helper.assertTrue(stall.ok(), "a stall at the counter: " + stall.message().getString());
        helper.assertTrue(shop.shop.hasPremises(), "on its stall the shop opens");

        shop.shop.setPrice("minecraft:bread", Money.emeralds(0.5));
        for (int day = 0; day < 10 && shop.shop.till() == 0; day++) ShopService.liveOneDayEverywhere(level);
        helper.assertTrue(shop.shop.till() > 0, "somebody should have bought bread in 10 days");
        int inRoom = room.getItem(0).getCount();
        helper.assertTrue(inRoom == shop.shop.stockOf("minecraft:bread"),
                "the storeroom (" + inRoom + ") should hold what the books say (" + shop.shop.stockOf("minecraft:bread") + ")");
        helper.assertTrue(shop.lastPage != null && !shop.lastPage.lines().isEmpty(), "the counter should have a page");
        helper.succeed();
    }

    @GameTest(template = "floor", batch = "busybusiness_2")
    public static void theBankOpensAnAccountTakesMoneyLendsAndSavesIt(GameTestHelper helper) {
        var level = helper.getLevel();
        freshVillage(helper, 4, 4);
        for (int i = 0; i < 8; i++) helper.spawn(EntityType.VILLAGER, 5 + i % 3, 1, 6 + i / 3);
        Villager clerk = helper.spawn(EntityType.VILLAGER, 7, 1, 2);
        clerk.setVillagerData(clerk.getVillagerData().setProfession(ModContent.CLERK.get()));
        Villager banker = helper.spawn(EntityType.VILLAGER, 1, 1, 7);
        banker.setVillagerData(banker.getVillagerData().setProfession(ModContent.BANKER.get()));
        var player = helper.makeMockServerPlayerInLevel();

        String name = "Banca " + Long.toString(System.nanoTime() % 1_000_000_000L, 36);
        helper.assertTrue(!BankService.openAccount(level, banker, player).ok(), "no account without a company");
        helper.assertTrue(AgencyService.register(level, clerk, player.getUUID(), name, "food").ok(), "registered");
        ShopWorld world = ShopWorld.get(level);
        var v = world.villages().values().stream().filter(e -> e.agency != null
                && e.agency.companyOf(player.getUUID()).isPresent()).findFirst().orElseThrow();
        var company = v.agency.companyOf(player.getUUID()).orElseThrow();
        long treasury = v.village.treasury();
        player.getInventory().add(ModContent.INTRODUCTION_LETTER.get().forCompany(company.id(), name, t -> {}));

        helper.assertTrue(BankService.openAccount(level, banker, player).ok(), "the account opens");
        helper.assertTrue(player.getInventory().countItem(ModContent.INTRODUCTION_LETTER.get()) == 0, "letter handed over");
        helper.assertTrue(player.getInventory().countItem(ModContent.BANKBOOK.get()) == 1, "a bankbook was given");
        var account = v.bank.account(company.id()).orElseThrow();
        helper.assertTrue(account.balance() == company.grant() && company.grant() > 0, "the grant is paid in");

        player.getInventory().add(new ItemStack(Items.EMERALD, 5));
        helper.assertTrue(BankService.deposit(level, banker, player, 10).ok(), "deposit");
        helper.assertTrue(player.getInventory().countItem(Items.EMERALD) == 0, "all 5 emeralds went in");
        helper.assertTrue(BankService.withdraw(level, banker, player, 3).ok(), "withdraw");
        helper.assertTrue(player.getInventory().countItem(Items.EMERALD) == 3, "3 emeralds came out");
        helper.assertTrue(!BankService.withdraw(level, banker, player, 1000).ok(), "no overdraft");
        helper.assertTrue(BankService.loan(level, banker, player, Money.emeralds(10), 4, "").ok(), "a loan with the letter");
        helper.assertTrue(AgencyService.addSector(level, clerk, player.getUUID(), "tools").ok(), "a sector, now paid");
        helper.assertTrue(v.village.treasury() == treasury + io.github.marcbalastegui.busybusiness.core.company.CompanyTuning.defaults().newSectorFee(), "the sector fee goes to the treasury");
        long before = account.balance();
        helper.assertTrue(before == company.grant() + Money.emeralds(5 - 3 + 10) - Money.emeralds(15),
                "balance after all that: " + Money.format(before));

        ShopService.liveDays(level, world, v, 8, 0.0);
        helper.assertTrue(account.isConsistent(), "the passbook adds up");
        helper.assertTrue(account.passbook().stream().anyMatch(e -> e.concept().key().equals("bank.entry.installment")),
                "the first installment was charged");

        var saved = world.save(new CompoundTag(), level.registryAccess());
        ShopWorld back = ShopWorld.load(saved);
        var vBack = back.villages().get(v.bell);
        helper.assertTrue(vBack.bank.snapshot().equals(v.bank.snapshot()), "the bank survives a save");
        helper.assertTrue(vBack.townHall.snapshot().equals(v.townHall.snapshot()), "the town hall too");
        helper.assertTrue(vBack.agency.snapshot().equals(v.agency.snapshot()), "and the companies with their bills");
        helper.succeed();
    }


    @GameTest(template = "floor", batch = "busybusiness_3")
    public static void landIsBoughtBetweenBoundaryStonesAndBacksAMortgage(GameTestHelper helper) {
        var level = helper.getLevel();
        freshVillage(helper, 8, 8);
        for (int i = 0; i < 8; i++) villager(helper, 6 + i % 3, 5 + i / 3, null);
        Villager clerk = villager(helper, 8, 1, ModContent.CLERK.get());
        Villager banker = villager(helper, 7, 1, ModContent.BANKER.get());
        Villager mayor = villager(helper, 6, 1, ModContent.MAYOR.get());
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        helper.assertTrue(AgencyService.register(level, clerk, player.getUUID(), name("Tierras"), "food").ok(), "company");
        helper.assertTrue(BankService.openAccount(level, banker, player).ok(), "account");
        player.getInventory().add(new ItemStack(Items.EMERALD, 30));
        helper.assertTrue(BankService.deposit(level, banker, player, 30).ok(), "money in");

        for (int[] c : new int[][]{{0, 0}, {4, 0}, {0, 4}, {4, 4}}) {
            helper.setBlock(c[0], 1, c[1], ModContent.BOUNDARY_STONE.get());
            TownHallService.stonePlaced(level, helper.absolutePos(new BlockPos(c[0], 1, c[1])), player.getUUID());
        }
        BlockPos a = helper.absolutePos(new BlockPos(0, 1, 0));
        BlockPos b = helper.absolutePos(new BlockPos(4, 1, 4));
        int x1 = Math.min(a.getX(), b.getX()), z1 = Math.min(a.getZ(), b.getZ());
        int x2 = Math.max(a.getX(), b.getX()), z2 = Math.max(a.getZ(), b.getZ());
        TownHallService.Result bought = TownHallService.buy(level, mayor, player, x1, z1, x2, z2);
        helper.assertTrue(bought.ok(), "the land between the stones: " + bought.message().getString());

        ShopWorld world = ShopWorld.get(level);
        var v = villageOf(world, player);
        var company = v.agency.companyOf(player.getUUID()).orElseThrow();
        Plot plot = v.townHall.heldBy(company.id()).stream().filter(p -> p.kind() == Plot.Kind.PLOT).findFirst()
                .orElseThrow();
        helper.assertTrue(plot.width() == 5 && plot.depth() == 5, "5x5");
        helper.assertTrue(!TownHallService.buy(level, mayor, player, x1, z1, x2, z2).ok(), "not twice");

        BlockPos counter = helper.absolutePos(new BlockPos(2, 1, 2));
        helper.setBlock(2, 1, 2, ModContent.COUNTER.get());
        ShopService.registerCounter(level, counter, player.getUUID(), "Tester", null);
        var shop = world.shops().get(counter).shop;
        helper.assertTrue(shop != null && shop.hasPremises() && plot.shop() == shop, "the counter stands on the plot");

        var loan = BankService.loan(level, banker, player, Money.emeralds(5), 10, plot.id());
        helper.assertTrue(loan.ok(), "a mortgage on the plot: " + loan.message().getString());
        helper.assertTrue(v.bank.isPledged(plot.id()), "the plot backs it");
        helper.assertTrue(!TownHallService.sellBack(level, mayor, player, plot.id()).ok(), "pledged land is not sold");

        ShopWorld back = ShopWorld.load(world.save(new CompoundTag(), level.registryAccess()));
        var vBack = back.villages().get(v.bell);
        helper.assertTrue(vBack.townHall.snapshot().equals(v.townHall.snapshot()), "the land survives a save");
        helper.assertTrue(vBack.townHall.heldBy(company.id()).stream().anyMatch(p -> p.shop() != null),
                "with its shop on it");
        helper.succeed();
    }

    @GameTest(template = "floor", batch = "busybusiness_4")
    public static void withoutAClerkTheTownHallDoesThePapersSlowly(GameTestHelper helper) {
        var level = helper.getLevel();
        freshVillage(helper, 4, 4);
        for (int i = 0; i < 6; i++) villager(helper, 5 + i % 3, 6 + i / 3, null);
        Villager banker = villager(helper, 1, 7, ModContent.BANKER.get());
        Villager mayor = villager(helper, 3, 7, ModContent.MAYOR.get());
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        helper.assertTrue(AgencyService.register(level, mayor, player.getUUID(), name("Ayto"), "food").ok(),
                "the mayor registers companies where there is no clerk");
        ShopWorld world = ShopWorld.get(level);
        var v = villageOf(world, player);
        helper.assertTrue(!v.agency.companyOf(player.getUUID()).orElseThrow().hasLetter(), "no letter from the town hall");
        helper.assertTrue(BankService.openAccount(level, banker, player).ok(), "account");

        BlockPos counter = helper.absolutePos(new BlockPos(1, 1, 1));
        helper.setBlock(1, 1, 1, ModContent.COUNTER.get());
        ShopService.registerCounter(level, counter, player.getUUID(), "Tester", null);
        var shop = world.shops().get(counter).shop;
        TownHallService.Result r = TownHallService.rentStall(level, mayor, player, counter);
        helper.assertTrue(r.ok() && !shop.hasPremises(), "the stall is on its way: " + r.message().getString());

        ShopWorld back = ShopWorld.load(world.save(new CompoundTag(), level.registryAccess()));
        helper.assertTrue(back.villages().get(v.bell).agency.pendingSnapshot().equals(v.agency.pendingSnapshot()),
                "the paper on its way survives a save");

        ShopService.liveDays(level, world, v, 3, 0.0);
        helper.assertTrue(shop.hasPremises(), "two days later the stall is up");
        helper.succeed();
    }

    @GameTest(template = "floor", batch = "busybusiness_5")
    public static void aFarmerDeliversBreadToTheStoreroomEveryMorning(GameTestHelper helper) {
        var level = helper.getLevel();
        freshVillage(helper, 4, 4);
        for (int i = 0; i < 4; i++) villager(helper, 5 + i % 3, 6 + i / 3, null);
        Villager farmer = villager(helper, 7, 7, VillagerProfession.FARMER);
        Villager clerk = villager(helper, 7, 2, ModContent.CLERK.get());
        Villager banker = villager(helper, 1, 7, ModContent.BANKER.get());
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        BlockPos counter = helper.absolutePos(new BlockPos(1, 1, 1));
        helper.setBlock(1, 1, 1, ModContent.COUNTER.get());
        helper.setBlock(2, 1, 1, ModContent.STOREROOM.get());
        StoreroomBlockEntity room = helper.getBlockEntity(new BlockPos(2, 1, 1));
        ShopService.registerCounter(level, counter, player.getUUID(), "Tester", null);
        helper.assertTrue(AgencyService.register(level, clerk, player.getUUID(), name("Horno"), "food").ok(), "company");
        helper.assertTrue(BankService.openAccount(level, banker, player).ok(), "account");
        player.getInventory().add(new ItemStack(Items.EMERALD, 30));
        helper.assertTrue(BankService.deposit(level, banker, player, 30).ok(), "money in");

        ShopWorld world = ShopWorld.get(level);
        var v = villageOf(world, player);
        v.suppliers.setReliability(farmer.getUUID(), 1.0);
        // An honest one: some producers, by their id, keep a part of what they deliver.
        v.suppliers.setCrime(new io.github.marcbalastegui.busybusiness.core.crime.CrimeTuning(-10, 16, 8, 500, 2, 2000, 180, 2,
                0, 0, 0, 2, 0, 0, 0.3, 1000, 6, 0.3, 1));
        helper.assertTrue(!SupplyService.sign(level, clerk, player, farmer.getUUID(), "minecraft:bread", counter, 50, 1)
                .ok(), "a farmer cannot promise 50 loaves a day");
        var signed = SupplyService.sign(level, clerk, player, farmer.getUUID(), "minecraft:bread", counter, 3, 2);
        helper.assertTrue(signed.ok(), "3 loaves a day for 2 weeks: " + signed.message().getString());
        helper.assertTrue(player.getInventory().items.stream().anyMatch(st -> st.is(ModContent.SUPPLY_CONTRACT.get())),
                "the player gets the paper copy");
        var contract = v.suppliers.contracts().stream().filter(c -> c.producer().equals(farmer.getUUID()))
                .findFirst().orElseThrow();

        ShopService.liveDays(level, world, v, 2, 0.0); // signed today: the first loaves come tomorrow
        helper.assertTrue(room.getItem(0).is(Items.BREAD) && room.getItem(0).getCount() == 3,
                "3 loaves in the storeroom, not " + room.getItem(0));
        helper.assertTrue(!world.shops().get(counter).supplyNotes.isEmpty(), "the counter tells what came");

        for (int i = 0; i < room.getContainerSize(); i++) room.setItem(i, new ItemStack(Items.DIRT, 64));
        int before = contract.delivered();
        ShopService.liveDays(level, world, v, 1, 0.0);
        helper.assertTrue(contract.delivered() == before, "a full storeroom takes nothing in");

        ShopWorld back = ShopWorld.load(world.save(new CompoundTag(), level.registryAccess()));
        helper.assertTrue(back.villages().get(v.bell).suppliers.snapshot().equals(v.suppliers.snapshot()),
                "the contracts survive a save");
        helper.assertTrue(SupplyService.giveNotice(level, clerk, player, contract.id().toString()).ok(), "notice");
        helper.assertTrue(contract.noticeGiven(), "with notice");
        helper.succeed();
    }

    /**
     * A company with an account and a counter on a rented stall, selling bread at 0.5: the setting of the staff
     * tests. Returns the counter's position.
     */
    private static BlockPos breadShopOnAStall(GameTestHelper helper, ServerPlayer player, Villager clerk,
                                              Villager banker, Villager mayor, String company) {
        var level = helper.getLevel();
        BlockPos counter = helper.absolutePos(new BlockPos(1, 1, 1));
        helper.setBlock(1, 1, 1, ModContent.COUNTER.get());
        helper.setBlock(2, 1, 1, ModContent.STOREROOM.get());
        StoreroomBlockEntity room = helper.getBlockEntity(new BlockPos(2, 1, 1));
        room.setItem(0, new ItemStack(Items.BREAD, 64));
        ShopService.registerCounter(level, counter, player.getUUID(), "Tester", null);
        helper.assertTrue(AgencyService.register(level, clerk, player.getUUID(), name(company), "food").ok(), "company");
        helper.assertTrue(BankService.openAccount(level, banker, player).ok(), "account");
        TownHallService.Result stall = TownHallService.rentStall(level, mayor, player, counter);
        helper.assertTrue(stall.ok(), "a stall at the counter: " + stall.message().getString());
        ShopWorld.get(level).shops().get(counter).shop.setPrice("minecraft:bread", Money.emeralds(0.5));
        return counter;
    }

    private static Employee onlyEmployee(ShopWorld.VillageEntry v, java.util.UUID company, Role role) {
        return v.staff.activeEmployees(company).stream().filter(e -> e.role() == role).findFirst().orElseThrow();
    }

    @GameTest(template = "floor", batch = "busybusiness_7")
    public static void aShopAssistantSellsWhileThePlayerIsAwayAndCanBeFired(GameTestHelper helper) {
        var level = helper.getLevel();
        freshVillage(helper, 4, 4);
        for (int i = 0; i < 6; i++) villager(helper, 5 + i % 3, 6 + i / 3, null);
        Villager worker = villager(helper, 8, 8, null);
        Villager clerk = villager(helper, 7, 2, ModContent.CLERK.get());
        Villager banker = villager(helper, 1, 7, ModContent.BANKER.get());
        Villager mayor = villager(helper, 3, 7, ModContent.MAYOR.get());
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        BlockPos counter = breadShopOnAStall(helper, player, clerk, banker, mayor, "Mostrador");
        ShopWorld world = ShopWorld.get(level);
        var v = villageOf(world, player);
        var company = v.agency.companyOf(player.getUUID()).orElseThrow();
        var shop = world.shops().get(counter).shop;

        ShopService.liveDays(level, world, v, 3, 0.0);
        helper.assertTrue(shop.till() == 0, "nobody at the counter, nothing sold");

        helper.assertTrue(v.staff.hirable().contains(worker.getUUID()), "a villager without a trade can be hired");
        helper.assertTrue(!StaffService.hire(level, clerk, player, "shop_assistant", clerk.getUUID().toString(), counter)
                .ok(), "the clerk has a trade");
        long before = v.bank.account(company.id()).orElseThrow().balance();
        var hired = StaffService.hire(level, clerk, player, "shop_assistant", worker.getUUID().toString(), counter);
        helper.assertTrue(hired.ok(), "hired: " + hired.message().getString());
        helper.assertTrue(v.bank.account(company.id()).orElseThrow().balance()
                == before - io.github.marcbalastegui.busybusiness.core.company.CompanyTuning.defaults().hireCommission(),
                "the clerk's commission is paid");
        helper.assertTrue(shop.isStaffed(), "the shop has an assistant");
        helper.assertTrue(!v.staff.hirable().contains(worker.getUUID()), "one job each");
        helper.assertTrue(!StaffService.hire(level, clerk, player, "shop_assistant",
                v.staff.hirable().get(0).toString(), counter).ok(), "one assistant per shop");

        ShopService.liveDays(level, world, v, 5, 0.0);
        helper.assertTrue(shop.till() > 0, "with an assistant the shop sells while the player is away");
        Employee assistant = onlyEmployee(v, company.id(), Role.SHOP_ASSISTANT);
        helper.assertTrue(assistant.accrued() > 0, "the assistant is owed the days worked");

        helper.assertTrue(StaffService.fire(level, clerk, player, assistant.id().toString()).ok(), "fired");
        helper.assertTrue(!assistant.isActive() && !shop.isStaffed(), "the job is over");
        helper.assertTrue(!assistant.bills().isEmpty(), "what was worked is billed");
        helper.assertTrue(v.staff.hirable().contains(worker.getUUID()), "the villager is free again");
        long till = shop.till();
        ShopService.liveDays(level, world, v, 2, 0.0);
        helper.assertTrue(shop.till() == till, "without the assistant nothing is sold again");
        helper.succeed();
    }

    @GameTest(template = "floor", batch = "busybusiness_8")
    public static void aCollectorTakesTheTillToTheBankersDesk(GameTestHelper helper) {
        var level = helper.getLevel();
        freshVillage(helper, 4, 4);
        for (int i = 0; i < 6; i++) villager(helper, 5 + i % 3, 6 + i / 3, null);
        Villager worker = villager(helper, 8, 8, null);
        Villager clerk = villager(helper, 7, 2, ModContent.CLERK.get());
        Villager banker = villager(helper, 1, 7, ModContent.BANKER.get());
        Villager mayor = villager(helper, 3, 7, ModContent.MAYOR.get());
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        BlockPos counter = breadShopOnAStall(helper, player, clerk, banker, mayor, "Caja");
        ShopWorld world = ShopWorld.get(level);
        var v = villageOf(world, player);
        var company = v.agency.companyOf(player.getUUID()).orElseThrow();
        var shop = world.shops().get(counter).shop;

        var hired = StaffService.hire(level, clerk, player, "collector", worker.getUUID().toString(), counter);
        helper.assertTrue(hired.ok(), "hired: " + hired.message().getString());
        Employee collector = onlyEmployee(v, company.id(), Role.COLLECTOR);
        helper.assertTrue(StaffService.interval(level, clerk, player, collector.id().toString(), 1).ok(), "every day");

        ShopService.liveDays(level, world, v, 4, 1.0);
        helper.assertTrue(shop.till() > 0, "the shop sold");
        helper.assertTrue(collector.trips() == 0, "without a banker's desk the collector does not go");

        helper.setBlock(1, 1, 8, ModContent.BANK_DESK.get());
        long till = shop.till();
        long balance = v.bank.account(company.id()).orElseThrow().balance();
        ShopService.liveDays(level, world, v, 1, 0.0);
        helper.assertTrue(collector.trips() == 1, "with the desk the collector goes: " + collector.trips());
        helper.assertTrue(shop.till() == 0, "the till is empty");
        helper.assertTrue(v.bank.account(company.id()).orElseThrow().passbook().stream()
                .anyMatch(e -> e.day() == ShopService.today(v) - 1 && e.amount() == till),
                "the till (" + Money.format(till) + ") went into the account (balance was " + Money.format(balance) + ")");
        helper.succeed();
    }

    @GameTest(template = "floor", batch = "busybusiness_9")
    public static void anUnpaidAccountantLeavesAndTheBookIsSaved(GameTestHelper helper) {
        var level = helper.getLevel();
        freshVillage(helper, 4, 4);
        for (int i = 0; i < 6; i++) villager(helper, 5 + i % 3, 6 + i / 3, null);
        Villager worker = villager(helper, 8, 8, null);
        Villager clerk = villager(helper, 7, 2, ModContent.CLERK.get());
        Villager banker = villager(helper, 1, 7, ModContent.BANKER.get());
        Villager mayor = villager(helper, 3, 7, ModContent.MAYOR.get());
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        breadShopOnAStall(helper, player, clerk, banker, mayor, "Libro");
        ShopWorld world = ShopWorld.get(level);
        var v = villageOf(world, player);
        var company = v.agency.companyOf(player.getUUID()).orElseThrow();

        helper.assertTrue(StaffService.hire(level, clerk, player, "accountant", worker.getUUID().toString(), null).ok(),
                "an accountant");
        Employee accountant = onlyEmployee(v, company.id(), Role.ACCOUNTANT);
        ShopService.liveDays(level, world, v, 2, 1.0);
        var book = world.books().get(company.id());
        helper.assertTrue(book != null && book.pages().size() == 2, "a page each dusk");
        helper.assertTrue(book.hasAccountant() && book.pages().get(0).detailed(), "with the accountant, full pages");

        // Everything out of the bank: the wage bill cannot be paid.
        int whole = (int) (v.bank.account(company.id()).orElseThrow().balance() / Money.emeralds(1));
        helper.assertTrue(BankService.withdraw(level, banker, player, whole).ok(), "money out");
        ShopService.liveDays(level, world, v, 20, 0.0);
        helper.assertTrue(!accountant.isActive(), "the accountant walked out unpaid");
        helper.assertTrue(!book.hasAccountant(), "and the book is short again");
        helper.assertTrue(book.pages().stream().flatMap(p -> p.notices().stream())
                .anyMatch(n -> n.key().equals("book.notice.staff.quit_unpaid")), "the book tells why: "
                + book.pages().stream().map(p -> p.day() + ":" + p.notices().stream().map(n -> n.key()).toList()).toList());
        helper.assertTrue(!book.summaries().isEmpty(), "a weekly summary");
        helper.assertTrue(v.staff.hirable().contains(worker.getUUID()), "the villager is free again");

        ShopWorld back = ShopWorld.load(world.save(new CompoundTag(), level.registryAccess()));
        helper.assertTrue(back.books().get(company.id()).snapshot().equals(book.snapshot()), "the book survives a save");
        helper.assertTrue(back.villages().get(v.bell).staff.snapshot().equals(v.staff.snapshot()),
                "and the staff too");
        helper.succeed();
    }

    private static long passbookEntries(ShopWorld.VillageEntry v, java.util.UUID company, String key) {
        return v.bank.account(company).orElseThrow().passbook().stream().filter(e -> e.concept().key().equals(key))
                .count();
    }

    @GameTest(template = "floor", batch = "busybusiness_10")
    public static void aLongTripLivesEveryMissedDay(GameTestHelper helper) {
        var level = helper.getLevel();
        freshVillage(helper, 4, 4);
        for (int i = 0; i < 6; i++) villager(helper, 5 + i % 3, 6 + i / 3, null);
        Villager worker = villager(helper, 8, 8, null);
        Villager clerk = villager(helper, 7, 2, ModContent.CLERK.get());
        Villager banker = villager(helper, 1, 7, ModContent.BANKER.get());
        Villager mayor = villager(helper, 3, 7, ModContent.MAYOR.get());
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        BlockPos counter = breadShopOnAStall(helper, player, clerk, banker, mayor, "Viaje");
        player.getInventory().add(new ItemStack(Items.EMERALD, 40));
        helper.assertTrue(BankService.deposit(level, banker, player, 40).ok(), "money in");
        helper.assertTrue(StaffService.hire(level, clerk, player, "shop_assistant", worker.getUUID().toString(), counter)
                .ok(), "an assistant");
        ShopWorld world = ShopWorld.get(level);
        var v = villageOf(world, player);
        var company = v.agency.companyOf(player.getUUID()).orElseThrow();

        long today = 1030; // the game test server keeps the clock at day 0: made-up days
        v.lastDay = today - 30; // the player was away for 30 days
        int dayBefore = v.village.day();
        int lived = 0;
        for (int n; (n = ShopService.catchUp(level, world, v, today)) > 0; ) {
            helper.assertTrue(n <= ShopService.CATCH_UP_BATCH_DAYS, "in batches");
            lived += n;
        }
        helper.assertTrue(lived == 30 && v.village.day() == dayBefore + 30, "all 30 days lived, not " + lived);
        helper.assertTrue(v.lastDay == today, "and the village is up to date");
        helper.assertTrue(passbookEntries(v, company.id(), "land.entry.rent") >= 4,
                "four weeks of rent were charged, not " + passbookEntries(v, company.id(), "land.entry.rent"));
        helper.assertTrue(world.shops().get(counter).shop.till() > 0, "and the assistant sold all along");
        helper.succeed();
    }

    @GameTest(template = "floor", batch = "busybusiness_11")
    public static void aVillageWithAnAccountButNoCounterLivesItsDays(GameTestHelper helper) {
        var level = helper.getLevel();
        freshVillage(helper, 4, 4);
        for (int i = 0; i < 6; i++) villager(helper, 5 + i % 3, 6 + i / 3, null);
        Villager clerk = villager(helper, 7, 2, ModContent.CLERK.get());
        Villager banker = villager(helper, 1, 7, ModContent.BANKER.get());
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        helper.assertTrue(AgencyService.register(level, clerk, player.getUUID(), name("Cuenta"), "food").ok(), "company");
        helper.assertTrue(BankService.openAccount(level, banker, player).ok(), "account");
        ShopWorld world = ShopWorld.get(level);
        var v = villageOf(world, player);
        var company = v.agency.companyOf(player.getUUID()).orElseThrow();
        helper.assertTrue(world.shops().values().stream().noneMatch(s -> v.bell.equals(s.bell)), "no counter here");

        long today = 1010; // made-up days (the test server's clock stays at day 0)
        v.lastDay = today - 10; // the licence is billed on day 7 and charged the next
        helper.assertTrue(ShopService.catchUp(level, world, v, today) == 10, "the bell is in view: the days are lived");
        helper.assertTrue(passbookEntries(v, company.id(), "company.entry.licence") >= 1, "the licence was charged: "
                + v.bank.account(company.id()).orElseThrow().passbook().stream()
                .map(e -> e.day() + " " + e.concept().key()).toList() + ", village day " + v.village.day());
        helper.succeed();
    }

    @GameTest(template = "floor", batch = "busybusiness_12")
    public static void aShopFarAwayCatchesUpItsStoreroom(GameTestHelper helper) {
        var level = helper.getLevel();
        freshVillage(helper, 4, 4);
        for (int i = 0; i < 6; i++) villager(helper, 5 + i % 3, 6 + i / 3, null);
        Villager worker = villager(helper, 8, 8, null);
        Villager farmer = villager(helper, 7, 7, VillagerProfession.FARMER);
        Villager clerk = villager(helper, 7, 2, ModContent.CLERK.get());
        Villager banker = villager(helper, 1, 7, ModContent.BANKER.get());
        Villager mayor = villager(helper, 3, 7, ModContent.MAYOR.get());
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        BlockPos counter = breadShopOnAStall(helper, player, clerk, banker, mayor, "Lejos");
        StoreroomBlockEntity room = helper.getBlockEntity(new BlockPos(2, 1, 1));
        room.setItem(0, new ItemStack(Items.BREAD, 20));
        room.setItem(5, new ItemStack(Items.DIRT, 64)); // not a good: it keeps its slot
        player.getInventory().add(new ItemStack(Items.EMERALD, 30));
        helper.assertTrue(BankService.deposit(level, banker, player, 30).ok(), "money in");
        helper.assertTrue(StaffService.hire(level, clerk, player, "shop_assistant", worker.getUUID().toString(), counter)
                .ok(), "an assistant");
        ShopWorld world = ShopWorld.get(level);
        var v = villageOf(world, player);
        v.suppliers.setReliability(farmer.getUUID(), 1.0);
        helper.assertTrue(SupplyService.sign(level, clerk, player, farmer.getUUID(), "minecraft:bread", counter, 3, 2)
                .ok(), "3 loaves a day");
        var contract = v.suppliers.contracts().stream().filter(c -> c.producer().equals(farmer.getUUID()))
                .findFirst().orElseThrow();
        ShopWorld.ShopEntry entry = world.shops().get(counter);
        ShopService.liveDays(level, world, v, 1, 0.0); // seen once: the room is measured
        helper.assertTrue(entry.roomSlots == room.getContainerSize() && entry.junkSlots == 1, "the room is measured");

        try {
            ShopService.loadedCheck = (l, p) -> !p.equals(counter) && l.isLoaded(p);
            int delivered = contract.delivered();
            int physical = countBread(room);
            ShopService.liveDays(level, world, v, 4, 0.0);
            helper.assertTrue(contract.delivered() > delivered, "far away, the farmer still delivers");
            helper.assertTrue(countBread(room) == physical, "the storeroom is not touched while far away");
            helper.assertTrue(entry.storeroomsBehind, "it is behind its books");
        } finally {
            ShopService.loadedCheck = net.minecraft.server.level.ServerLevel::isLoaded;
        }
        int books = entry.shop.stockOf("minecraft:bread");
        ShopService.liveDays(level, world, v, 0, 0.0); // the counter comes back into view
        helper.assertTrue(countBread(room) == books, "back in view, the storeroom holds what the books say: "
                + countBread(room) + " instead of " + books);
        helper.assertTrue(entry.shop.stockOf("minecraft:bread") == books, "and what was sold does not come back");
        helper.assertTrue(!entry.storeroomsBehind, "up to date");
        helper.assertTrue(room.getItem(5).is(Items.DIRT), "other things stay");
        helper.succeed();
    }

    @GameTest(template = "floor", batch = "busybusiness_15")
    public static void boundaryStonesShowWhetherTheLandCanBeBought(GameTestHelper helper) {
        var level = helper.getLevel();
        freshVillage(helper, 8, 8);
        Villager clerk = villager(helper, 8, 6, ModContent.CLERK.get());
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        helper.assertTrue(AgencyService.register(level, clerk, player.getUUID(), name("Mojones"), "food").ok(), "company");
        // A 5x5 that can be bought and a 3x3 that is too small.
        for (int[] c : new int[][]{{0, 0}, {4, 0}, {0, 4}, {4, 4}, {6, 0}, {8, 0}, {6, 2}, {8, 2}}) {
            helper.setBlock(c[0], 1, c[1], ModContent.BOUNDARY_STONE.get());
            TownHallService.stonePlaced(level, helper.absolutePos(new BlockPos(c[0], 1, c[1])), player.getUUID());
        }
        BlockPos near = helper.absolutePos(new BlockPos(4, 1, 4));
        var marks = io.github.marcbalastegui.busybusiness.world.StoneMarks.marks(level, player.getUUID(), near);
        helper.assertTrue(marks.size() == 2, "two rectangles: " + marks.size());
        var big = marks.stream().filter(m -> m.rect()[2] - m.rect()[0] == 4).findFirst().orElseThrow();
        var small = marks.stream().filter(m -> m.rect()[2] - m.rect()[0] == 2).findFirst().orElseThrow();
        helper.assertTrue(big.ok(), "the 5x5 is green: " + big.why());
        helper.assertTrue("size".equals(small.why()), "the 3x3 is red for its size: " + small.why());

        // A workstation inside turns it red and is pointed at.
        helper.setBlock(2, 1, 2, Blocks.COMPOSTER);
        big = io.github.marcbalastegui.busybusiness.world.StoneMarks.marks(level, player.getUUID(), near).stream()
                .filter(m -> m.rect()[2] - m.rect()[0] == 4).findFirst().orElseThrow();
        helper.assertTrue("houses".equals(big.why()), "red with a composter inside: " + big.why());
        helper.assertTrue(big.obstacles().contains(helper.absolutePos(new BlockPos(2, 1, 2))), "the composter is marked");
        helper.setBlock(2, 1, 2, Blocks.AIR);
        helper.succeed();
    }

    /** A village of this type, worked out (not placed) around a chunk far from the tests. */
    private static net.minecraft.world.level.levelgen.structure.StructureStart village(
            net.minecraft.server.level.ServerLevel level,
            net.minecraft.resources.ResourceKey<net.minecraft.world.level.levelgen.structure.Structure> type,
            net.minecraft.world.level.ChunkPos chunk) {
        var structure = level.registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.STRUCTURE)
                .getOrThrow(type);
        var generator = level.getChunkSource().getGenerator();
        return structure.generate(level.registryAccess(), generator, generator.getBiomeSource(),
                level.getChunkSource().randomState(), level.getStructureManager(), level.getSeed(), chunk, 0, level,
                biome -> true);
    }

    private static java.util.List<net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece> offices(
            net.minecraft.world.level.levelgen.structure.StructureStart start) {
        return start.getPieces().stream()
                .filter(p -> p instanceof net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece pe
                        && io.github.marcbalastegui.busybusiness.world.OfficeBuilding.isOffice(pe.getElement()))
                .map(p -> (net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece) p).toList();
    }

    /** The producers' buildings of a village, by type. */
    private static java.util.Map<String, net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece> producers(
            net.minecraft.world.level.levelgen.structure.StructureStart start, GameTestHelper helper) {
        java.util.Map<String, net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece> out =
                new java.util.TreeMap<>();
        for (var p : start.getPieces()) {
            if (!(p instanceof net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece pe)) continue;
            String type = ProducerBuildings.typeOf(pe.getElement());
            if (type != null) helper.assertTrue(out.put(type, pe) == null, "never two of the same producer: " + type);
        }
        return out;
    }

    @GameTest(template = "floor", batch = "busybusiness_13")
    public static void everyVillageHasOneOffice(GameTestHelper helper) {
        var level = helper.getLevel();
        var types = java.util.List.of(net.minecraft.world.level.levelgen.structure.BuiltinStructures.VILLAGE_PLAINS,
                net.minecraft.world.level.levelgen.structure.BuiltinStructures.VILLAGE_DESERT,
                net.minecraft.world.level.levelgen.structure.BuiltinStructures.VILLAGE_SAVANNA,
                net.minecraft.world.level.levelgen.structure.BuiltinStructures.VILLAGE_TAIGA,
                net.minecraft.world.level.levelgen.structure.BuiltinStructures.VILLAGE_SNOWY);
        int villages = 0;
        int withOffice = 0;
        int withProducer = 0;
        int big = 0;
        java.util.Set<String> kinds = new java.util.TreeSet<>();
        int abandoned = 0;
        StringBuilder missing = new StringBuilder();
        for (int t = 0; t < types.size(); t++) {
            for (int i = 0; i < 20; i++) {
                var chunk = new net.minecraft.world.level.ChunkPos(3000 + i * 23, 3000 + t * 37);
                var start = village(level, types.get(t), chunk);
                if (!start.isValid()) continue;
                int n = offices(start).size();
                helper.assertTrue(n <= 1, "never two offices: " + n + " in " + types.get(t).location() + " " + chunk);
                // Abandoned (zombie) villages have their own houses and no office: nobody works there.
                boolean zombie = start.getPieces().stream().anyMatch(p -> p instanceof
                        net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece pe
                        && pe.getElement().toString().contains("/zombie/"));
                if (zombie) {
                    abandoned++;
                    helper.assertTrue(n == 0, "no office in an abandoned village");
                    helper.assertTrue(producers(start, helper).isEmpty(), "no producers in an abandoned village");
                    continue;
                }
                villages++;
                var made = producers(start, helper).keySet();
                helper.assertTrue(made.size() <= 2, "two producers at most: " + made);
                int people = ProducerBuildings.adults(start.getPieces());
                helper.assertTrue(made.isEmpty() || people >= 12, "only big villages have producers: " + people);
                if (!made.isEmpty()) withProducer++;
                if (people >= 12) big++;
                kinds.addAll(made);
                if (n == 1) withOffice++;
                else missing.append(' ').append(types.get(t).location().getPath()).append(chunk);
            }
        }
        helper.assertTrue(villages + abandoned >= 90, "the villages were worked out: " + (villages + abandoned));
        helper.assertTrue(withOffice == villages,
                withOffice + " of " + villages + " villages have an office; without:" + missing);
        helper.assertTrue(withProducer >= villages / 10 && withProducer * 5 <= villages * 3,
                withProducer + " of " + villages + " villages have a producer");
        helper.assertTrue(withProducer * 3 >= big * 2,
                "most big villages have a producer: " + withProducer + " of " + big);
        helper.assertTrue(kinds.size() == 4, "the four producers come up: " + kinds);
        helper.succeed();
    }

    @GameTest(template = "floor", batch = "busybusiness_14")
    public static void theOfficeComesWithItsDesksAndVillagers(GameTestHelper helper) {
        var level = helper.getLevel();
        var start = village(level, net.minecraft.world.level.levelgen.structure.BuiltinStructures.VILLAGE_PLAINS,
                new net.minecraft.world.level.ChunkPos(4000, 4000));
        var office = offices(start);
        helper.assertTrue(office.size() == 1, "a village with its office");
        var box = office.get(0).getBoundingBox();
        var generator = level.getChunkSource().getGenerator();
        net.minecraft.world.level.ChunkPos.rangeClosed(
                new net.minecraft.world.level.ChunkPos(box.minX() >> 4, box.minZ() >> 4),
                new net.minecraft.world.level.ChunkPos(box.maxX() >> 4, box.maxZ() >> 4)).forEach(cp -> {
            level.getChunk(cp.x, cp.z); // loads (or makes) the chunk
            start.placeInChunk(level, level.structureManager(), generator, level.getRandom(),
                    new net.minecraft.world.level.levelgen.structure.BoundingBox(cp.getMinBlockX(),
                            level.getMinBuildHeight(), cp.getMinBlockZ(), cp.getMaxBlockX(), level.getMaxBuildHeight(),
                            cp.getMaxBlockZ()), cp);
        });
        java.util.Set<Block> found = new java.util.HashSet<>();
        BlockPos.betweenClosedStream(box).forEach(p -> found.add(level.getBlockState(p).getBlock()));
        for (Block desk : new Block[]{ModContent.AGENCY_DESK.get(), ModContent.BANK_DESK.get(),
                ModContent.TOWN_HALL_DESK.get()}) {
            helper.assertTrue(found.contains(desk), "the office has the " + desk);
        }
        var inside = level.getEntitiesOfClass(Villager.class, net.minecraft.world.phys.AABB.of(box).inflate(1));
        java.util.Set<VillagerProfession> trades = new java.util.HashSet<>();
        inside.forEach(v -> trades.add(v.getVillagerData().getProfession()));
        helper.assertTrue(trades.containsAll(java.util.List.of(ModContent.CLERK.get(), ModContent.BANKER.get(),
                ModContent.MAYOR.get())), "a clerk, a banker and a mayor inside: " + trades);
        inside.forEach(v -> v.discard()); // the test world is kept: no villagers left behind
        helper.succeed();
    }

    /** Every block of a producer's building is where its plan says, and none would fall or come loose when touched. */
    private static void planAgainstWorld(GameTestHelper helper, String type, BlockPos origin,
                                         net.minecraft.world.level.block.Rotation rotation) {
        var level = helper.getLevel();
        var template = level.getStructureManager().getOrCreate(net.minecraft.resources.ResourceLocation
                .fromNamespaceAndPath(BusyBusiness.MOD_ID, "village/" + type));
        var turned = new net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings()
                .setRotation(rotation);
        BlockPos corner = origin.below("quarry".equals(type) ? 2 : 0);
        java.util.List<String> wrong = new java.util.ArrayList<>();
        int planned = 0;
        for (Block b : net.minecraft.core.registries.BuiltInRegistries.BLOCK) {
            if (b == Blocks.JIGSAW) continue;
            for (var info : template.filterBlocks(corner, turned, b, true)) {
                planned++;
                var there = level.getBlockState(info.pos());
                if (there != info.state()) wrong.add(info.pos().subtract(corner).toShortString() + " " + there + " not " + info.state());
                else if (!there.isAir() && Block.updateFromNeighbourShapes(there, level, info.pos()) != there) {
                    wrong.add(info.pos().subtract(corner).toShortString() + " loose: " + there + " -> "
                            + Block.updateFromNeighbourShapes(there, level, info.pos()));
                }
                if (PoiTypes.forState(there).filter(x -> x.is(PoiTypeTags.ACQUIRABLE_JOB_SITE)).isPresent()
                        && !(there.getBlock() instanceof io.github.marcbalastegui.busybusiness.block.StationBlock)) {
                    wrong.add("another trade's work block: " + there);
                }
            }
        }
        helper.assertTrue(planned > 600, "the plan was read: " + planned);
        helper.assertTrue(wrong.isEmpty(), type + ", " + wrong.size() + " wrong: " + wrong);
    }

    /**
     * Builds a producer as the world would, with the rest of its village around it: every block is where the plan
     * says, nothing would fall or come loose when touched, its people are inside, and the village's books open the
     * company and save it.
     */
    private static void producerComesWithItsPeople(GameTestHelper helper, String type, int people) {
        var level = helper.getLevel();
        net.minecraft.world.level.levelgen.structure.StructureStart start = null;
        net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece piece = null;
        for (int i = 0; i < 400 && piece == null; i++) {
            start = village(level, net.minecraft.world.level.levelgen.structure.BuiltinStructures.VILLAGE_SNOWY,
                    new net.minecraft.world.level.ChunkPos(5000 + i * 23, 5000));
            if (start.isValid()) piece = producers(start, helper).get(type);
        }
        helper.assertTrue(piece != null, "a village with a " + type);
        var box = piece.getBoundingBox();
        var generator = level.getChunkSource().getGenerator();
        var village = start;
        var around = net.minecraft.world.phys.AABB.of(box).inflate(40);
        net.minecraft.world.level.ChunkPos.rangeClosed(
                new net.minecraft.world.level.ChunkPos(box.minX() >> 4, box.minZ() >> 4),
                new net.minecraft.world.level.ChunkPos(box.maxX() >> 4, box.maxZ() >> 4)).forEach(cp -> {
            level.getChunk(cp.x, cp.z);
            level.getEntitiesOfClass(Villager.class, around).forEach(v -> v.discard()); // of an earlier run
        });
        net.minecraft.world.level.ChunkPos.rangeClosed(
                new net.minecraft.world.level.ChunkPos(box.minX() >> 4, box.minZ() >> 4),
                new net.minecraft.world.level.ChunkPos(box.maxX() >> 4, box.maxZ() >> 4)).forEach(cp ->
            village.placeInChunk(level, level.structureManager(), generator, level.getRandom(),
                    new net.minecraft.world.level.levelgen.structure.BoundingBox(cp.getMinBlockX(),
                            level.getMinBuildHeight(), cp.getMinBlockZ(), cp.getMaxBlockX(), level.getMaxBuildHeight(),
                            cp.getMaxBlockZ()), cp));

        planAgainstWorld(helper, type, piece.getPosition(), piece.getRotation());

        // Its people, with the trade for good.
        String trade = BusyBusiness.CATALOG.producerType(type).orElseThrow().professionId();
        var workers = level.getEntitiesOfClass(Villager.class, net.minecraft.world.phys.AABB.of(box)).stream()
                .filter(v -> net.minecraft.core.registries.BuiltInRegistries.VILLAGER_PROFESSION.getKey(
                        v.getVillagerData().getProfession()).toString().equals(trade)).toList();
        helper.assertTrue(workers.size() == people, people + " workers inside: " + workers.size());
        helper.assertTrue(workers.stream().allMatch(v -> v.getVillagerXp() > 0), "their trade stays");

        // The village is written down with the world, read back and still knows its producer.
        var context = net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext.fromLevel(level);
        var read = net.minecraft.world.level.levelgen.structure.StructureStart.loadStaticStart(context,
                start.createTag(context, start.getChunkPos()), level.getSeed());
        helper.assertTrue(read != null && producers(read, helper).containsKey(type), "the building is saved as what it is");

        // With the bell of that village in view, the books open the company.
        BlockPos bell = new BlockPos(box.minX(), box.maxY() + 3, box.minZ());
        ShopWorld world = ShopWorld.get(level);
        world.forgetVillage(bell);
        level.setBlockAndUpdate(bell, Blocks.BELL.defaultBlockState());
        level.getChunk(start.getChunkPos().x, start.getChunkPos().z).setStartForStructure(start.getStructure(), read);
        level.getChunk(bell).addReferenceForStructure(start.getStructure(), start.getChunkPos().toLong());
        Villager clerk = EntityType.VILLAGER.create(level);
        clerk.setVillagerData(clerk.getVillagerData().setProfession(ModContent.CLERK.get()));
        clerk.moveTo(bell.getX() + 0.5, bell.getY() + 1, bell.getZ() + 0.5);
        level.addFreshEntity(clerk);
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        var signed = AgencyService.register(level, clerk, player.getUUID(), name("Vecina"), "food");
        helper.assertTrue(signed.ok(), "company: " + signed);
        var v = world.villages().get(bell);
        helper.assertTrue(v != null, "the village of that bell");
        helper.assertTrue(v.producers.companies().isEmpty(), "not known before the first dawn");
        ShopService.liveDays(level, world, v, 1, null);
        var company = v.producers.ofType(type).orElse(null);
        helper.assertTrue(company != null, "the company is open");
        helper.assertTrue(v.producers.workers(company).size() == people, "with its workers in the books");
        String good = company.type().outputs().get(0).goodId();
        helper.assertTrue(v.suppliers.freeCapacity(company.id(), good) > 0, "it has " + good + " to sell");
        ShopService.liveDays(level, world, v, 2, null);
        helper.assertTrue(v.producers.ofType(type).orElseThrow() == company, "opened only once");
        ShopWorld back = ShopWorld.load(world.save(new CompoundTag(), level.registryAccess()));
        var again = back.villages().get(bell).producers.ofType(type).orElseThrow();
        helper.assertTrue(again.id().equals(company.id()) && again.nameIndex() == company.nameIndex(), "saved with the world");

        level.getEntitiesOfClass(Villager.class, around).forEach(x -> x.discard());
        world.forgetVillage(bell);
        helper.succeed();
    }

    @GameTest(template = "floor", batch = "busybusiness_19")
    public static void theFarmComesWithItsPeople(GameTestHelper helper) {
        producerComesWithItsPeople(helper, "farm", 3);
    }

    @GameTest(template = "floor", batch = "busybusiness_20")
    public static void theBakeryComesWithItsPeople(GameTestHelper helper) {
        producerComesWithItsPeople(helper, "bakery", 2);
    }

    @GameTest(template = "floor", batch = "busybusiness_21")
    public static void theQuarryComesWithItsPeople(GameTestHelper helper) {
        producerComesWithItsPeople(helper, "quarry", 3);
    }

    @GameTest(template = "floor", batch = "busybusiness_22")
    public static void theForgeComesWithItsPeople(GameTestHelper helper) {
        producerComesWithItsPeople(helper, "forge", 3);
    }

    @GameTest(template = "floor", batch = "busybusiness_23")
    public static void aProducerCompanySellsThroughTheAgency(GameTestHelper helper) {
        var level = helper.getLevel();
        freshVillage(helper, 4, 4);
        for (int i = 0; i < 3; i++) villager(helper, 5 + i, 6, ModContent.BAKER.get());
        Villager farmer = villager(helper, 7, 7, VillagerProfession.FARMER);
        Villager clerk = villager(helper, 7, 2, ModContent.CLERK.get());
        Villager banker = villager(helper, 1, 7, ModContent.BANKER.get());
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        BlockPos counter = helper.absolutePos(new BlockPos(1, 1, 1));
        helper.setBlock(1, 1, 1, ModContent.COUNTER.get());
        helper.setBlock(2, 1, 1, ModContent.STOREROOM.get());
        StoreroomBlockEntity room = helper.getBlockEntity(new BlockPos(2, 1, 1));
        ShopService.registerCounter(level, counter, player.getUUID(), "Tester", null);
        helper.assertTrue(AgencyService.register(level, clerk, player.getUUID(), name("Tahona"), "food").ok(), "company");
        helper.assertTrue(BankService.openAccount(level, banker, player).ok(), "account");
        player.getInventory().add(new ItemStack(Items.EMERALD, 30));
        helper.assertTrue(BankService.deposit(level, banker, player, 30).ok(), "money in");
        ShopWorld world = ShopWorld.get(level);
        var v = villageOf(world, player);
        var bakery = v.producers.open(java.util.UUID.randomUUID(), "bakery", 2, v.village.day());
        v.suppliers.setReliability(bakery.id(), 1.0);

        // The contact book: the company first, with its minimum and its discounts; then the farmer.
        var page = SupplyService.page(level, clerk, player);
        helper.assertTrue(page.contacts().size() == 2, "the bakery and the farmer: " + page.contacts());
        var contact = page.contacts().get(0);
        helper.assertTrue(contact.who().company().equals("bakery") && contact.id().equals(bakery.id().toString()),
                "the bakery first: " + contact);
        var bread = contact.offers().get(0);
        helper.assertTrue(bread.minWeekly() == 16 && bread.lot() == 8 && bread.tiers().size() == 3, "its terms: " + bread);
        helper.assertTrue(Math.abs(bread.rate(32) - 0.05) < 1e-9 && bread.rate(31) == 0, "cheaper from 32 a week");
        var alone = page.contacts().get(1);
        helper.assertTrue(alone.id().equals(farmer.getUUID().toString()) && alone.offers().get(0).minWeekly() == 0,
                "the farmer has no minimum: " + alone);
        helper.assertTrue(Math.abs(contact.commission() - 3 * alone.commission()) < 1e-9, "the company's papers cost more");
        var buf = new net.minecraft.network.RegistryFriendlyByteBuf(io.netty.buffer.Unpooled.buffer(), level.registryAccess());
        io.github.marcbalastegui.busybusiness.network.SupplyPayload.CODEC.encode(buf, page);
        helper.assertTrue(io.github.marcbalastegui.busybusiness.network.SupplyPayload.CODEC.decode(buf).equals(page),
                "the page reaches the player whole");

        var little = SupplyService.sign(level, clerk, player, bakery.id(), "minecraft:bread", counter, 8 / 7.0, 2);
        helper.assertTrue(!little.ok() && little.message().toString().contains("supply.error.minimum"),
                "8 a week is under the minimum: " + little.message());
        var signed = SupplyService.sign(level, clerk, player, bakery.id(), "minecraft:bread", counter, 32 / 7.0, 2);
        helper.assertTrue(signed.ok(), "32 loaves a week: " + signed.message().getString());
        helper.assertTrue(player.getInventory().items.stream().filter(st -> st.is(ModContent.SUPPLY_CONTRACT.get()))
                .map(io.github.marcbalastegui.busybusiness.item.PaperItem::data)
                .anyMatch(t -> t.getString("weekly").equals("32") && t.getString("producer").equals("bakery")
                        && t.getString("trade").equals("busybusiness.producer.bakery.name.2")), "the paper copy names it");
        var mine = SupplyService.page(level, clerk, player).contracts();
        helper.assertTrue(mine.size() == 1 && mine.get(0).weekly().equals("32")
                && mine.get(0).who().company().equals("bakery"), "among the contracts: " + mine);

        ShopService.liveDays(level, world, v, 3, 0.0); // a breakdown would take three days to come
        var contract = v.suppliers.contracts().get(0);
        helper.assertTrue(contract.delivered() == 9, "two mornings of 4.57 loaves: " + contract.delivered());
        helper.assertTrue(countBread(room) == 9, "in the storeroom: " + countBread(room));
        ShopWorld back = ShopWorld.load(world.save(new CompoundTag(), level.registryAccess()));
        var again = back.villages().get(v.bell);
        helper.assertTrue(again.suppliers.snapshot().equals(v.suppliers.snapshot())
                && again.producers.company(contract.producer()).isPresent(), "saved with the world");
        helper.succeed();
    }

    /**
     * A village on open ground that grows past twenty: the town hall founds a producer by itself, in a free place.
     * Then the rest by command, none on top of what was there: a house, a company's land, marked land, a cellar.
     */
    @GameTest(template = "floor", batch = "busybusiness_24", timeoutTicks = 400)
    public static void theTownHallFoundsProducersOnFreeGround(GameTestHelper helper) {
        var level = helper.getLevel();
        int reach = 70, cx = 8000, cz = 8000;
        for (int x = (cx - reach) >> 4; x <= (cx + reach) >> 4; x++) {
            for (int z = (cz - reach) >> 4; z <= (cz + reach) >> 4; z++) level.getChunk(x, z);
        }
        int ground = level.getMinBuildHeight() + 4; // the test world is flat: bedrock, two of dirt, grass
        // The world is kept between runs: back to a meadow, with more earth under it than a flat world has.
        var meadow = new net.minecraft.world.phys.AABB(cx - reach, ground - 4, cz - reach, cx + reach, ground + 30, cz + reach);
        level.getEntitiesOfClass(net.minecraft.world.entity.Entity.class, meadow, e -> !(e instanceof ServerPlayer)).forEach(e -> e.discard());
        int top = ground + 6;
        for (BlockPos p : BlockPos.betweenClosed(cx - 56, ground, cz - 56, cx + 56, top + 16, cz + 56)) {
            var want = (p.getY() < top ? p.getY() == top - 1 ? Blocks.GRASS_BLOCK : Blocks.DIRT : Blocks.AIR).defaultBlockState();
            if (level.getBlockState(p) != want) level.setBlock(p, want, 2 | 16);
        }
        BlockPos bell = new BlockPos(cx, top, cz);
        ShopWorld world = ShopWorld.get(level);
        world.forgetVillage(bell);
        level.setBlockAndUpdate(bell, Blocks.BELL.defaultBlockState());
        // Some slope, to be levelled; grass and flowers, to be cleared.
        for (int x = -50; x <= 50; x++) {
            level.setBlock(new BlockPos(cx + x, top, cz + 14), Blocks.GRASS_BLOCK.defaultBlockState(), 2 | 16);
            level.setBlock(new BlockPos(cx + x, top, cz - 14), Blocks.POPPY.defaultBlockState(), 2 | 16);
        }
        // A player's hut to the east and a cellar (dug under untouched grass) to the west.
        for (int z = -30; z <= 30; z += 3) level.setBlock(new BlockPos(cx + 14, top, cz + z), Blocks.OAK_PLANKS.defaultBlockState(), 2);
        for (int z = -30; z <= 30; z += 3) level.setBlock(new BlockPos(cx - 14, top - 3, cz + z), Blocks.AIR.defaultBlockState(), 2);

        // Wild trees all over the north side, but for a log cabin with a roof of leaves somebody put there.
        for (int x = -48; x <= 48; x += 6) {
            for (int up = 0; up < 5; up++) level.setBlock(new BlockPos(cx + x, top + up, cz - 20), Blocks.OAK_LOG.defaultBlockState(), 2 | 16);
            boolean cabin = x == 0;
            for (BlockPos p : BlockPos.betweenClosed(cx + x - 1, top + 5, cz - 21, cx + x + 1, top + 5, cz - 19)) {
                level.setBlock(p, Blocks.OAK_LEAVES.defaultBlockState().setValue(net.minecraft.world.level.block.LeavesBlock.PERSISTENT, cabin), 2 | 16);
            }
        }

        java.util.List<Villager> people = new java.util.ArrayList<>();
        for (int i = 0; i < 21; i++) {
            Villager v = EntityType.VILLAGER.create(level);
            if (i == 0) v.setVillagerData(v.getVillagerData().setProfession(ModContent.CLERK.get()));
            if (i > 0 && i <= 10) v.setVillagerData(v.getVillagerData().setProfession(VillagerProfession.NITWIT));
            v.moveTo(cx - 3 + i % 7, top, cz - 3 + i / 7);
            level.addFreshEntity(v);
            people.add(v);
        }
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        helper.assertTrue(AgencyService.register(level, people.get(0), player.getUUID(), name("Crece"), "food").ok(), "company");
        var v = world.villages().get(bell);
        // Two more of the company's plots: the nearest free ground to the south.
        v.townHall.rentStallAt(v.agency.companyOf(player.getUUID()).orElseThrow().id(), cx - 2, cz + 10, cx + 2, cz + 12, 1);

        ShopService.liveDays(level, world, v, 1, null);
        helper.assertTrue(v.producers.companies().size() == 1 && v.founded.size() == 1,
                "one founded at the first dawn: " + v.founded + ", " + v.village.villagers().size() + " villagers");
        var company = v.producers.companies().get(0);
        helper.assertTrue(!company.type().id().equals("bakery"), "not a bakery without wheat");
        var workers = v.producers.workers(company);
        helper.assertTrue(workers.size() == 4, "four of the ten jobless: " + workers.size());
        for (var w : workers) {
            var mc = (Villager) level.getEntity(w.id());
            helper.assertTrue(net.minecraft.core.registries.BuiltInRegistries.VILLAGER_PROFESSION.getKey(
                    mc.getVillagerData().getProfession()).toString().equals(company.type().professionId())
                    && mc.getVillagerXp() > 0, "in their new trade in the game too");
        }
        ShopService.liveDays(level, world, v, 3, null);
        helper.assertTrue(v.founded.size() == 1, "not another so soon: " + v.founded.keySet());

        for (var t : BusyBusiness.CATALOG.producerTypes()) {
            if (v.founded.containsKey(t.id())) continue;
            helper.assertTrue(io.github.marcbalastegui.busybusiness.world.ProducerBuildings.foundNow(level, v, t.id())
                    .isPresent(), "room for a " + t.id() + " too");
        }
        java.util.List<net.minecraft.world.level.levelgen.structure.BoundingBox> boxes = new java.util.ArrayList<>();
        v.founded.forEach((type, place) -> {
            planAgainstWorld(helper, type, place.origin(), place.rotation());
            var template = level.getStructureManager().getOrCreate(net.minecraft.resources.ResourceLocation
                    .fromNamespaceAndPath(BusyBusiness.MOD_ID, "village/" + type));
            var box = template.getBoundingBox(new net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings()
                    .setRotation(place.rotation()), place.origin());
            helper.assertTrue(boxes.stream().noneMatch(b -> b.intersects(box)), type + " on top of another");
            boxes.add(box);
            helper.assertTrue(!v.townHall.landTaken(box.minX(), box.minZ(), box.maxX(), box.maxZ()), type + " on a company's land");
            // The front looks at the bell: the entrance is nearer to it than the back.
            BlockPos front = place.origin().offset(new BlockPos(5, 0, 0).rotate(place.rotation()));
            BlockPos back = place.origin().offset(new BlockPos(5, 0, 10).rotate(place.rotation()));
            helper.assertTrue(front.distSqr(bell) < back.distSqr(bell), type + " turns its back on the square");
        });
        for (int z = -30; z <= 30; z += 3) {
            helper.assertTrue(level.getBlockState(new BlockPos(cx + 14, top, cz + z)).is(Blocks.OAK_PLANKS), "the hut still stands");
            int at = z;
            helper.assertTrue(boxes.stream().noneMatch(b -> b.intersects(cx - 14, cz + at, cx - 14, cz + at)), "nothing over the cellar");
        }
        for (int up = 0; up < 5; up++) {
            helper.assertTrue(level.getBlockState(new BlockPos(cx, top + up, cz - 20)).is(Blocks.OAK_LOG), "the cabin still stands");
        }
        ShopWorld back = ShopWorld.load(world.save(new CompoundTag(), level.registryAccess()));
        helper.assertTrue(back.villages().get(bell).founded.equals(v.founded), "saved with the world");

        level.getEntitiesOfClass(Villager.class, meadow).forEach(x -> x.discard());
        world.forgetVillage(bell);
        helper.succeed();
    }

    /** Solid ground at the height of the villages', with a fence nobody can see. */
    private static void levelFloor(GameTestHelper helper) {
        // The floor hangs over the void: a barrier round its edge keeps the villagers from walking off it.
        var bounds = helper.getBounds();
        int sx = (int) bounds.getXsize(), sz = (int) bounds.getZsize();
        for (int x = 0; x < sx; x++) {
            for (int z = 0; z < sz; z++) {
                if (x > 0 && z > 0 && x < sx - 1 && z < sz - 1) continue;
                helper.setBlock(x, 1, z, Blocks.BARRIER);
                helper.setBlock(x, 2, z, Blocks.BARRIER);
            }
        }
        // The test floor is a block below where the counter goes: level the ground, as in a village.
        for (int x = 1; x < sx - 1; x++) {
            for (int z = 1; z < sz - 1; z++) {
                if (helper.getBlockState(new BlockPos(x, 0, z)).isAir()) helper.setBlock(x, 0, z, Blocks.STONE);
            }
        }
    }

    /** An assistant beside a barrel (the fisherman's job block) keeps to the counter, and looks for work once let go. */
    @GameTest(template = "floor", batch = "busybusiness_31", timeoutTicks = 1200)
    public static void anAssistantDoesNotTakeTheJobNextToThem(GameTestHelper helper) {
        var level = helper.getLevel();
        level.setDayTime(2000); // while they gather, from 9000 to 11000, nobody goes for a job
        freshVillage(helper, 4, 4);
        levelFloor(helper);
        Villager worker = villager(helper, 5, 5, null);
        Villager clerk = villager(helper, 7, 2, ModContent.CLERK.get());
        Villager banker = villager(helper, 1, 7, ModContent.BANKER.get());
        Villager mayor = villager(helper, 3, 7, ModContent.MAYOR.get());
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        BlockPos counter = breadShopOnAStall(helper, player, clerk, banker, mayor, "Barril");
        // Having traded once, they keep their trade without a desk: only the assistant could want the barrel.
        for (Villager x : java.util.List.of(clerk, banker, mayor)) {
            x.setVillagerXp(1);
            x.refreshBrain(level); // it was put together before they got their trade
        }
        level.getServer().setDifficulty(net.minecraft.world.Difficulty.PEACEFUL, true); // a frightened villager looks for no job
        player.getInventory().add(new ItemStack(Items.EMERALD, 30));
        helper.assertTrue(BankService.deposit(level, banker, player, 30).ok(), "money in");
        helper.assertTrue(StaffService.hire(level, clerk, player, "shop_assistant", worker.getUUID().toString(), counter)
                .ok(), "an assistant");
        helper.setBlock(6, 1, 5, Blocks.BARREL);
        int[] changes = {0, 0};
        helper.onEachTick(() -> {
            // The first moments do not count: until the first check of the second they may still take it.
            if (changes[1]++ > 40 && changes[1] < 500 && worker.getVillagerData().getProfession() != VillagerProfession.NONE) changes[0]++;
        });
        helper.runAfterDelay(500, () -> {
            helper.assertTrue(changes[0] == 0, "the assistant was a fisherman for " + changes[0] + " ticks");
            var v = villageOf(ShopWorld.get(level), player);
            var id = v.staff.employees().get(0).id();
            helper.assertTrue(StaffService.fire(level, clerk, player, id.toString()).ok(), "let go");
            helper.succeedWhen(() -> helper.assertTrue(worker.getVillagerData().getProfession() == VillagerProfession.FISHERMAN,
                    "once let go, they take the job"));
        });
    }

    /** A wide flat meadow with nobody on it and a bell in the middle. */
    static BlockPos meadow(net.minecraft.server.level.ServerLevel level, int cx, int cz) {
        int reach = 70;
        for (int x = (cx - reach) >> 4; x <= (cx + reach) >> 4; x++) {
            for (int z = (cz - reach) >> 4; z <= (cz + reach) >> 4; z++) level.getChunk(x, z);
        }
        int ground = level.getMinBuildHeight() + 4, top = ground + 6;
        level.getEntitiesOfClass(net.minecraft.world.entity.Entity.class, around(new BlockPos(cx, top, cz)),
                e -> !(e instanceof ServerPlayer)).forEach(e -> e.discard());
        for (BlockPos p : BlockPos.betweenClosed(cx - 56, ground, cz - 56, cx + 56, top + 12, cz + 56)) {
            var want = (p.getY() < top ? p.getY() == top - 1 ? Blocks.GRASS_BLOCK : Blocks.DIRT : Blocks.AIR).defaultBlockState();
            if (level.getBlockState(p) != want) level.setBlock(p, want, 2 | 16);
        }
        BlockPos bell = new BlockPos(cx, top, cz);
        io.github.marcbalastegui.busybusiness.world.Travellers.automatic = false;
        io.github.marcbalastegui.busybusiness.world.Caravans.automatic = false;
        io.github.marcbalastegui.busybusiness.world.Children.automatic = false;
        ShopWorld.get(level).forgetVillage(bell);
        ShopWorld.get(level).stormDay = -1; // one that failed in the middle of a storm left it on
        level.setBlockAndUpdate(bell, Blocks.BELL.defaultBlockState());
        return bell;
    }

    private static net.minecraft.world.phys.AABB around(BlockPos bell) {
        return new net.minecraft.world.phys.AABB(bell).inflate(70, 20, 70);
    }

    /**
     * A village that lives on its own: its people have names, a keeper stands in a stall of the market with the goods
     * on the counter, a neighbour buys there and so does the player, and all of it is saved.
     */
    @GameTest(template = "floor", batch = "busybusiness_30", timeoutTicks = 1600)
    public static void aNeighbourKeepsAStoreInTheMarket(GameTestHelper helper) {
        var level = helper.getLevel();
        BlockPos bell = meadow(level, 9400, 8000);
        level.getServer().setDifficulty(net.minecraft.world.Difficulty.PEACEFUL, true);
        for (int x = -5; x <= 5; x++) {
            for (int z = -5; z <= 5; z++) level.setChunkForced((bell.getX() >> 4) + x, (bell.getZ() >> 4) + z, true);
        }
        io.github.marcbalastegui.busybusiness.world.Market.automatic = false;
        io.github.marcbalastegui.busybusiness.world.Neighbours.automatic = false;
        io.github.marcbalastegui.busybusiness.world.Neighbours.peopleChange = false; // the same nine, weeks later
        level.setDayTime(Math.floorDiv(level.getDayTime(), 24000L) * 24000L + 1500);
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.setPos(bell.getX() + 0.5, bell.getY(), bell.getZ() + 3.5);
        VillagerProfession[] trades = {ModContent.MAYOR.get(), VillagerProfession.FARMER, VillagerProfession.FARMER,
                VillagerProfession.LIBRARIAN};
        for (int i = 0; i < 9; i++) {
            Villager x = EntityType.VILLAGER.create(level);
            x.setVillagerData(x.getVillagerData().setProfession(i < trades.length ? trades[i] : VillagerProfession.NITWIT));
            x.moveTo(bell.getX() - 2 + i % 5, bell.getY(), bell.getZ() - 3 + i / 5);
            level.addFreshEntity(x);
        }
        ShopWorld world = ShopWorld.get(level);
        var trade = new Object() { int step; };
        helper.succeedWhen(() -> {
            if (trade.step == 0) {
                level.getEntitiesOfClass(Villager.class, around(bell)).stream().findFirst().ifPresent(x ->
                        io.github.marcbalastegui.busybusiness.world.Analyst.follow(player, x.getUUID()));
                var v = world.villages().get(bell);
                helper.assertTrue(v != null && v.village.villagers().size() == 9, "the village is known");
                io.github.marcbalastegui.busybusiness.world.Market.build(level, v).orElseThrow();
                io.github.marcbalastegui.busybusiness.world.Neighbours.start(level, v);
                helper.assertTrue(v.life.people().size() == 9 && v.life.stores().all().size() == 1, "nine people, a store");
                io.github.marcbalastegui.busybusiness.world.CustomerVisits.arrivalChance = 1;
                trade.step = 1;
            }
            var v = world.villages().get(bell);
            var store = v.life.stores().all().get(0);
            Villager keeper = (Villager) level.getEntity(store.keeper());
            if (trade.step == 1) {
                var person = v.life.person(store.keeper()).orElseThrow();
                helper.assertTrue(keeper.getVillagerData().getProfession() == VillagerProfession.NITWIT, "who earns least keeps it");
                helper.assertTrue(keeper.getCustomName() != null && keeper.getCustomName().getString().equals(person.name())
                        && !keeper.isCustomNameVisible(), "a name seen only up close");
                helper.assertTrue(v.townHall.freeStalls() == 3, "it takes a stall: " + v.townHall.freeStalls());
                BlockPos counter = v.market.counter(0, 1);
                helper.assertTrue(level.getBlockState(counter).is(ModContent.STALL_TABLE.get())
                        && level.getBlockState(counter).getValue(io.github.marcbalastegui.busybusiness.block.StallTableBlock.FACING)
                        == v.market.aisle(0), "with its table, the skirt to the aisle");
                helper.assertTrue(keeper.blockPosition().equals(v.market.stall(0)), "the keeper goes there, now at "
                        + keeper.blockPosition().toShortString());
                helper.assertTrue(io.github.marcbalastegui.busybusiness.world.Neighbours.onCounter(store.id()) > 0, "goods in sight");
                helper.assertTrue(store.shop().today().totalUnitsSold() > 0, "a neighbour buys there");
                trade.step = 2;
            }
            // The player buys, taking the whole lot at once.
            var lots = io.github.marcbalastegui.busybusiness.world.StoreTrade.lots(store);
            helper.assertTrue(!lots.isEmpty(), "something left for the player");
            var lot = lots.get(0);
            int stock = store.shop().stockOf(lot.good());
            long till = store.shop().till();
            var use = new net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.EntityInteract(player,
                    net.minecraft.world.InteractionHand.MAIN_HAND, keeper);
            player.setPos(keeper.getX(), keeper.getY(), keeper.getZ() + 2);
            io.github.marcbalastegui.busybusiness.world.Neighbours.onEntityInteract(use);
            helper.assertTrue(use.isCanceled() && player.containerMenu instanceof net.minecraft.world.inventory.MerchantMenu,
                    "the store opens");
            var menu = (net.minecraft.world.inventory.MerchantMenu) player.containerMenu;
            menu.setSelectionHint(0);
            menu.getSlot(0).set(new ItemStack(Items.EMERALD, lot.emeralds()));
            menu.quickMoveStack(player, 2);
            var good = net.minecraft.core.registries.BuiltInRegistries.ITEM.get(net.minecraft.resources.ResourceLocation.parse(lot.good()));
            helper.assertTrue(player.getInventory().countItem(good) == lot.units(), "the player has it");
            helper.assertTrue(store.shop().stockOf(lot.good()) == stock - lot.units(), "the store no longer does");
            helper.assertTrue(store.shop().till() == till + lot.emeralds() * 100L, "and the emeralds are in the till");
            player.closeContainer();
            var standing = v.life.standing();
            helper.assertTrue(standing.opinion(player.getUUID(), store.keeper()) > 0, "the keeper thinks well of a customer");

            // An errand (DESIGN.md 6): talking to the keeper crouched shows it, and again takes it.
            store.shop().addToTill(io.github.marcbalastegui.busybusiness.core.econ.Money.emeralds(50));
            player.setShiftKeyDown(true);
            for (int i = 0; i < 2; i++) {
                io.github.marcbalastegui.busybusiness.world.Reputation.onEntityInteract(
                        new net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.EntityInteract(player,
                                net.minecraft.world.InteractionHand.MAIN_HAND, keeper));
            }
            var errand = standing.errandOf(player.getUUID());
            helper.assertTrue(errand.isPresent(), "the player has taken the keeper's errand");
            int emeralds = player.getInventory().countItem(Items.EMERALD);
            Villager to = keeper;
            if (errand.get().kind() == io.github.marcbalastegui.busybusiness.core.life.Standing.ErrandKind.BRING) {
                var wanted = net.minecraft.core.registries.BuiltInRegistries.ITEM.get(
                        net.minecraft.resources.ResourceLocation.parse(errand.get().good()));
                player.getInventory().add(new ItemStack(wanted, errand.get().units()));
            } else {
                helper.assertTrue(player.getInventory().countItem(ModContent.PARCEL.get()) == 1, "with the parcel");
                for (int i = 0; i < player.getInventory().items.size(); i++) {
                    if (player.getInventory().items.get(i).is(ModContent.PARCEL.get())) player.getInventory().selected = i;
                }
                to = (Villager) level.getEntity(errand.get().recipient());
                helper.assertTrue(to != null, "whoever the parcel is for is in the village");
                player.setShiftKeyDown(false);
            }
            io.github.marcbalastegui.busybusiness.world.Reputation.onEntityInteract(
                    new net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.EntityInteract(player,
                            net.minecraft.world.InteractionHand.MAIN_HAND, to));
            player.setShiftKeyDown(false);
            helper.assertTrue(standing.errandOf(player.getUUID()).isEmpty(), "the errand is done");
            helper.assertTrue(player.getInventory().countItem(Items.EMERALD) == emeralds + errand.get().pay() / 100,
                    "and paid in emeralds");
            helper.assertTrue(standing.opinion(player.getUUID(), store.keeper()) > 10, "the keeper thinks better of them");

            ShopWorld back = ShopWorld.load(world.save(new CompoundTag(), level.registryAccess()));
            var again = back.villages().get(bell);
            helper.assertTrue(again.life.snapshot().equals(v.life.snapshot()), "people and stores are saved");
            helper.assertTrue(again.townHall.freeStalls() == 3 && again.townHall.stallOf(store.id()).isPresent(), "and the stall");
            for (int d = 0; d < 20; d++) ShopService.liveDays(level, world, v, 1, 0.0);
            helper.assertTrue(v.village.villagers().size() == 9 && v.townHall.stallOf(store.id()).isPresent()
                    && v.bank.bills().stream().noneMatch(b -> b.payer().equals(store.id())), "weeks later it goes on, without bank bills");
            keeper.kill();
            ShopService.liveDays(level, world, v, 1, 0.0);
            helper.assertTrue(v.life.people().size() == 8 && !keeper.getUUID().equals(store.keeper()), "when the keeper dies, it passes on");

            io.github.marcbalastegui.busybusiness.world.CustomerVisits.arrivalChance = 0.08;
            level.getEntitiesOfClass(Villager.class, around(bell)).forEach(x -> x.discard());
            world.forgetVillage(bell);
            for (int x = -5; x <= 5; x++) {
                for (int z = -5; z <= 5; z++) level.setChunkForced((bell.getX() >> 4) + x, (bell.getZ() >> 4) + z, false);
            }
        });
    }

    /**
     * People come and go in the world as the core decides (DESIGN.md 6, 16 Dec): a baby is born when the core says so,
     * small for the days it counts, Minecraft's own breeding is off, the dead are gone at once and whoever leaves walks
     * out of the village; what is pending is saved.
     */
    @GameTest(template = "floor", batch = "busybusiness_32", timeoutTicks = 2400)
    public static void peopleAreBornLeaveAndDieInTheWorld(GameTestHelper helper) {
        var level = helper.getLevel();
        BlockPos bell = meadow(level, 9400, 8800);
        level.getServer().setDifficulty(net.minecraft.world.Difficulty.PEACEFUL, true);
        for (int x = -5; x <= 5; x++) {
            for (int z = -5; z <= 5; z++) level.setChunkForced((bell.getX() >> 4) + x, (bell.getZ() >> 4) + z, true);
        }
        io.github.marcbalastegui.busybusiness.world.Market.automatic = false;
        io.github.marcbalastegui.busybusiness.world.Neighbours.automatic = false;
        io.github.marcbalastegui.busybusiness.world.Neighbours.peopleChange = true;
        level.setDayTime(Math.floorDiv(level.getDayTime(), 24000L) * 24000L + 1500);
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.setPos(bell.getX() + 0.5, bell.getY(), bell.getZ() + 3.5);
        // Beds for the children to come (only the head counts as a bed).
        for (int i = 0; i < 16; i++) {
            level.setBlockAndUpdate(bell.offset(-8 + i, 0, 8), Blocks.RED_BED.defaultBlockState()
                    .setValue(net.minecraft.world.level.block.BedBlock.PART, net.minecraft.world.level.block.state.properties.BedPart.HEAD));
        }
        VillagerProfession[] trades = {VillagerProfession.FARMER, VillagerProfession.FARMER, VillagerProfession.FARMER,
                VillagerProfession.LIBRARIAN, VillagerProfession.CLERIC};
        for (int i = 0; i < 9; i++) {
            Villager x = EntityType.VILLAGER.create(level);
            x.setVillagerData(x.getVillagerData().setProfession(i < trades.length ? trades[i] : VillagerProfession.NITWIT));
            x.moveTo(bell.getX() - 2 + i % 5, bell.getY(), bell.getZ() - 3 + i / 5);
            level.addFreshEntity(x);
        }
        ShopWorld world = ShopWorld.get(level);
        var t = new Object() {
            int step;
            java.util.UUID child, dead, leaver;
        };
        helper.succeedWhen(() -> {
            if (t.step == 0) {
                level.getEntitiesOfClass(Villager.class, around(bell)).stream().findFirst().ifPresent(x ->
                        io.github.marcbalastegui.busybusiness.world.Analyst.follow(player, x.getUUID()));
            }
            var v = world.villages().get(bell);
            if (t.step == 0) {
                helper.assertTrue(v != null && v.village.villagers().size() == 9, "the village is known");
                io.github.marcbalastegui.busybusiness.world.Neighbours.start(level, v);
                helper.assertTrue(v.life.people().size() == 9, "nine people");
                Villager bred = EntityType.VILLAGER.create(level);
                bred.setAge(-24000);
                bred.moveTo(bell.getX() + 1.5, bell.getY(), bell.getZ() + 1.5);
                level.addFreshEntity(bred);
                helper.assertTrue(!bred.isAddedToLevel(), "Minecraft's breeding is off in a living village");
                for (int d = 0; d < 250 && v.life.children() == 0; d++) ShopService.liveDays(level, world, v, 1, 0.0);
                var child = v.life.people().stream().filter(io.github.marcbalastegui.busybusiness.core.life.Person::isChild)
                        .findFirst();
                helper.assertTrue(child.isPresent(), "a child is born");
                t.child = child.get().id();
                t.step = 1;
            }
            if (t.step == 1) {
                var p = v.life.person(t.child).orElseThrow();
                helper.assertTrue(level.getEntity(t.child) instanceof Villager b && b.isBaby()
                        && b.getAge() <= -(p.childDaysLeft() - 1) * 24000, "the baby is in the world, as small as its days");
                // Somebody dies and somebody leaves, as the core would say.
                var adults = level.getEntitiesOfClass(Villager.class, around(bell), x -> !x.isBaby() && x.isAlive()
                        && v.life.person(x.getUUID()).isPresent());
                helper.assertTrue(adults.size() >= 2, "two grown-ups");
                t.dead = adults.get(0).getUUID();
                t.leaver = adults.get(1).getUUID();
                adults.get(1).moveTo(bell.getX() + 0.5, bell.getY(), bell.getZ() + 6.5);
                int today = ShopService.today(v);
                io.github.marcbalastegui.busybusiness.world.Lives.record(v, java.util.List.of(
                        new io.github.marcbalastegui.busybusiness.core.life.LifeEvent(today,
                                io.github.marcbalastegui.busybusiness.core.life.LifeEvent.Kind.DIED_OF_OLD_AGE, t.dead, "", null, null),
                        new io.github.marcbalastegui.busybusiness.core.life.LifeEvent(today,
                                io.github.marcbalastegui.busybusiness.core.life.LifeEvent.Kind.LEFT, t.leaver, "", null, null)), today);
                ShopWorld back = ShopWorld.load(world.save(new CompoundTag(), level.registryAccess()));
                helper.assertTrue(back.villages().get(bell).moves.equals(v.moves), "what is pending is saved");
                t.step = 2;
            }
            if (t.step == 2) {
                helper.assertTrue(level.getEntity(t.dead) == null, "the dead are gone");
                helper.assertTrue(io.github.marcbalastegui.busybusiness.world.Lives.walking(t.leaver), "the other walks off");
                level.getEntity(t.leaver).moveTo(bell.getX() + 80.5, bell.getY(), bell.getZ() + 0.5);
                t.step = 3;
            }
            helper.assertTrue(level.getEntity(t.leaver) == null && !v.moves.containsKey(t.leaver), "and is gone too, once far");

            io.github.marcbalastegui.busybusiness.world.Neighbours.peopleChange = false;
            level.getEntitiesOfClass(Villager.class, around(bell)).forEach(x -> x.discard());
            world.forgetVillage(bell);
            for (int x = -5; x <= 5; x++) {
                for (int z = -5; z <= 5; z++) level.setChunkForced((bell.getX() >> 4) + x, (bell.getZ() >> 4) + z, false);
            }
        });
    }

    /** A market on open ground: a stall is rented without a counter, gets its awning, sells, and the market grows. */
    @GameTest(template = "floor", batch = "busybusiness_29", timeoutTicks = 400)
    public static void aStallOfTheMarketIsRentedAndTheMarketGrows(GameTestHelper helper) {
        var level = helper.getLevel();
        int cx = 9000, cz = 8000;
        BlockPos bell = meadow(level, cx, cz);
        int top = bell.getY();
        var meadow = around(bell);
        ShopWorld world = ShopWorld.get(level);
        VillagerProfession[] trades = {ModContent.CLERK.get(), ModContent.BANKER.get(), ModContent.MAYOR.get()};
        java.util.List<Villager> people = new java.util.ArrayList<>();
        for (int i = 0; i < 18; i++) {
            Villager x = EntityType.VILLAGER.create(level);
            x.setVillagerData(x.getVillagerData().setProfession(i < 3 ? trades[i] : VillagerProfession.NITWIT));
            x.moveTo(cx - 2 + i % 5, top, cz - 2 + i / 5);
            if (i < 8) level.addFreshEntity(x);
            people.add(x);
        }
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        helper.assertTrue(AgencyService.register(level, people.get(0), player.getUUID(), name("Parada"), "food").ok(), "company");
        BankService.openAccount(level, people.get(1), player);
        player.getInventory().add(new net.minecraft.world.item.ItemStack(Items.EMERALD, 64));
        BankService.deposit(level, people.get(1), player, 64);
        var v = world.villages().get(bell);
        var site = io.github.marcbalastegui.busybusiness.world.Market.build(level, v).orElseThrow();
        helper.assertTrue(site.pairs() == 2 && v.townHall.freeStalls() == 4, "four stalls for a small village");
        BlockPos stall = site.stall(0), awning = stall.above(4);
        helper.assertTrue(level.getBlockState(awning).isAir(), "bare timber while nobody has it");
        var elsewhere = TownHallService.rentStall(level, people.get(2), player, bell.offset(3, 0, 0));
        helper.assertTrue(!elsewhere.ok(), "only the market's stalls");
        var rented = TownHallService.rentStall(level, people.get(2), player, stall);
        helper.assertTrue(rented.ok() && v.townHall.freeStalls() == 3, "rented without a counter: " + rented.message().getString());
        helper.assertTrue(level.getBlockState(awning).is(net.minecraft.tags.BlockTags.WOOL), "its awning goes up");
        level.setBlockAndUpdate(stall, ModContent.COUNTER.get().defaultBlockState());
        ShopService.registerCounter(level, stall, player.getUUID(), "Probe", null);
        ShopService.liveDays(level, world, v, 1, 0.0);
        helper.assertTrue(world.shops().get(stall).shop != null && world.shops().get(stall).shop.hasPremises(),
                "a counter in the stall has its premises");
        for (int i = 8; i < 18; i++) level.addFreshEntity(people.get(i));
        ShopService.liveDays(level, world, v, 1, 0.0);
        helper.assertTrue(site.pairs() == 3 && v.townHall.stallCount() == 6, "eighteen villagers: two more stalls, " + site.pairs());
        ShopWorld back = ShopWorld.load(world.save(new CompoundTag(), level.registryAccess()));
        var again = back.villages().get(bell);
        helper.assertTrue(again.market.pairs() == 3 && again.market.origin.equals(site.origin)
                && again.market.rotation == site.rotation && again.townHall.freeStalls() == 5, "saved with the world");
        v.townHall.evict(v.townHall.marketStalls().get(0), 3);
        ShopService.liveDays(level, world, v, 1, 0.0);
        helper.assertTrue(level.getBlockState(awning).isAir(), "given up, the awning comes down");
        helper.assertTrue(level.getBlockState(stall).is(ModContent.COUNTER.get()), "but what the player put there stays");
        level.getEntitiesOfClass(Villager.class, meadow).forEach(x -> x.discard());
        world.forgetVillage(bell);
        helper.succeed();
    }

    /**
     * The villages laid out in blocks that come with the world (DESIGN.md 6, "Aldeas propias"): every layout is whole and
     * can be walked on a slope, one is laid out on level ground, and none on a mountainside.
     */
    @GameTest(template = "floor", batch = "busybusiness_town_layouts", timeoutTicks = 200)
    public static void townsAreLaidOutOnTheGroundThereIs(GameTestHelper helper) {
        var faults = io.github.marcbalastegui.busybusiness.world.TownStructure.faults(
                (x, z) -> 80 + Math.floorDiv(x - 1000, 12) + (int) (4 * Math.sin(z / 23.0)), 62);
        helper.assertTrue(faults.isEmpty(), "Layouts that are wrong: " + faults.stream().limit(5).toList());
        // Its edges go down to the country little by little: no wall of earth all round.
        var steps = io.github.marcbalastegui.busybusiness.world.TownStructure.steps(
                (x, z) -> 80 + Math.floorDiv(x, 12) + (int) (4 * Math.sin(z / 23.0)));
        helper.assertTrue(steps.isEmpty(), steps.size() + " steps at the edge: " + steps.stream().limit(5).toList());
        var steep = io.github.marcbalastegui.busybusiness.world.TownStructure.faults((x, z) -> 80 + x - 1000, 62);
        helper.assertTrue(steep.stream().allMatch(f -> f.contains("no place")) && !steep.isEmpty(), "A village on a mountainside: " + steep.size());
        var materials = io.github.marcbalastegui.busybusiness.world.TownPalette.faults(helper.getLevel());
        helper.assertTrue(materials.isEmpty(), materials.size() + " wrong materials: " + materials.stream().limit(5).toList());
        var town = net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.STRUCTURE,
                net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(BusyBusiness.MOD_ID, "town"));
        var start = village(helper.getLevel(), town, new net.minecraft.world.level.ChunkPos(900, 900));
        helper.assertTrue(start.isValid() && start.getPieces().size() > 12, "No village on level ground");
        for (var p : start.getPieces()) helper.assertTrue(p.getBoundingBox().getYSpan() > 5, "A block without its template");
        // What is heard of the villages of the region is so, before anybody goes there.
        var said = io.github.marcbalastegui.busybusiness.world.FarVillages.townFaults(helper.getLevel(), new BlockPos(14400, -60, 14400), 700);
        helper.assertTrue(said.size() == 1 && !said.get(0).equals("0"), "Heard of, and what is wrong with it: " + said);
        helper.succeed();
    }

    /**
     * A village laid out in blocks (DESIGN.md 6, "Aldeas propias"): it takes the buildings its plan names, however they
     * are turned, puts up none of its own, and reaches as far as the plan says. All of it is saved.
     */
    @GameTest(template = "floor", batch = "busybusiness_planned_town", timeoutTicks = 600)
    public static void aPlannedVillageTakesItsBuildings(GameTestHelper helper) {
        var level = helper.getLevel();
        BlockPos bell = meadow(level, 12600, 8000);
        for (int x = -7; x <= 7; x++) {
            for (int z = -7; z <= 7; z++) level.setChunkForced((bell.getX() >> 4) + x, (bell.getZ() >> 4) + z, true);
        }
        io.github.marcbalastegui.busybusiness.world.Market.automatic = false;
        io.github.marcbalastegui.busybusiness.world.Neighbours.automatic = false;
        io.github.marcbalastegui.busybusiness.world.Neighbours.peopleChange = false;
        // The work blocks of a run before this one may still be written down as somebody's.
        for (BlockPos p : BlockPos.betweenClosed(bell.offset(-100, 0, -100), bell.offset(100, 0, 100))) {
            if (level.getBlockState(p).getBlock() instanceof io.github.marcbalastegui.busybusiness.block.StationBlock) level.removeBlock(p, false);
        }
        StringBuilder pieces = new StringBuilder();
        Object[][] where = {{"town_hall", 40, 0, 2}, {"police_station", 0, 40, 1}, {"temple", -40, -40, 0}, {"churchyard", -40, -40, 0},
                {"tavern", 0, -20, 3}, {"creepy_house", -20, 40, 3}, {"square", -10, -10, 0}, {"market", -10, -10, 1},
                {"farm", 60, -60, 1}, {"bakery", 60, -30, 2}, {"quarry", 60, 60, 0}, {"forge", 60, 30, 3}};
        for (Object[] w : where) {
            pieces.append(pieces.isEmpty() ? "" : ",").append(String.format("{\"design\":\"busybusiness:%s\",\"at\":[%d,%d,%d],\"turn\":%d}",
                    w[0], bell.getX() + (int) w[1], bell.getY(), bell.getZ() + (int) w[2], (int) w[3]));
        }
        int hx = bell.getX() + 30, hz = bell.getZ() + 30;
        var plan = io.github.marcbalastegui.busybusiness.world.TownPlan.parse(String.format(
                "{\"bell\":[%d,%d,%d],\"radius\":100,\"pieces\":[%s],\"houses\":[[%d,%d,%d,%d,%d,%d]],\"land\":[[%d,%d,%d,%d]]}",
                bell.getX(), bell.getY(), bell.getZ(), pieces, hx, bell.getY(), hz, hx + 5, bell.getY() + 5, hz + 5,
                bell.getX() - 60, bell.getZ() - 60, bell.getX() + 60, bell.getZ() + 60));
        ShopWorld world = ShopWorld.get(level);
        world.plans.removeIf(p -> true);
        world.plans.add(plan);
        level.getEntitiesOfClass(net.minecraft.world.entity.Mob.class, around(bell).inflate(40)).forEach(x -> x.discard());
        java.util.Set<net.minecraft.world.entity.Entity> ours = new java.util.HashSet<>();
        int[] off = {3, -4, 90}; // the last one lives past the reach of the villages of the game
        for (int d : off) {
            Villager x = EntityType.VILLAGER.create(level);
            x.setNoAi(true);
            x.moveTo(bell.getX() + d + 0.5, bell.getY(), bell.getZ() + 4.5);
            level.addFreshEntity(x);
            ours.add(x);
        }
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.setPos(bell.getX() + 0.5, bell.getY(), bell.getZ() + 3.5);
        var step = new Object() { int n; };
        helper.succeedWhen(() -> {
            if (step.n == 0) {
                // Those a run cut short left behind come in later, with their chunks.
                level.getEntitiesOfClass(net.minecraft.world.entity.Mob.class, around(bell).inflate(100), x -> !ours.contains(x)).forEach(x -> x.discard());
                helper.assertTrue(level.getEntitiesOfClass(Villager.class, around(bell).inflate(40)).size() == 3, "three neighbours");
                // Known from its outskirts, further than the bell of a village of the game is looked for.
                player.setPos(bell.getX() + 88.5, bell.getY(), bell.getZ() + 0.5);
                io.github.marcbalastegui.busybusiness.world.Analyst.follow(player, java.util.UUID.randomUUID());
                var v = world.villages().get(bell);
                helper.assertTrue(v != null, "the village is known by the bell of its plan");
                io.github.marcbalastegui.busybusiness.world.Neighbours.start(level, v);
                step.n = 1;
            }
            var v = world.villages().get(bell);
            helper.assertTrue(ShopService.radius(v) == 100 && (step.n > 1 || v.village.villagers().size() == 3), "it reaches a hundred blocks: "
                    + ShopService.radius(v) + ", " + v.village.villagers().size());
            BlockPos desk = io.github.marcbalastegui.busybusiness.world.Town.desk(v).orElseThrow();
            helper.assertTrue(level.getBlockState(desk).is(ModContent.TOWN_HALL_DESK.get()), "the mayor's desk, in the hall there was");
            helper.assertTrue(io.github.marcbalastegui.busybusiness.world.Town.settle(level, v), "a mayor comes to it");
            BlockPos bed = io.github.marcbalastegui.busybusiness.world.Town.mayorBed(v).orElseThrow();
            helper.assertTrue(level.getBlockState(bed).is(net.minecraft.tags.BlockTags.BEDS), "with a bed upstairs");
            helper.assertTrue(level.getBlockState(io.github.marcbalastegui.busybusiness.world.Town.board(v).orElseThrow())
                    .is(ModContent.ELECTION_BOARD.get()), "the election board");
            helper.assertTrue(level.getBlockState(v.town.evidenceChest()).is(ModContent.EVIDENCE_CHEST.get()), "the evidence chest");
            helper.assertTrue(level.getBlockEntity(v.town.bailSign()) instanceof net.minecraft.world.level.block.entity.SignBlockEntity s
                    && !s.getFrontText().getMessage(0, false).getString().isEmpty(), "the bail sign, written");
            var in = net.minecraft.world.phys.Vec3.atBottomCenterOf(v.town.cellInside());
            helper.assertTrue(v.town.inCell(in) && !v.town.inCell(net.minecraft.world.phys.Vec3.atBottomCenterOf(v.town.cellOutside())), "in and out of the cell");
            helper.assertTrue(level.getBlockState(v.town.cellDoor()).is(ModContent.CELL_DOOR.get())
                    && level.getBlockState(v.town.cellDoor().above()).is(ModContent.CELL_DOOR.get()), "the cell's door, whole");
            level.removeBlock(v.town.cellInside().below(), false);
            level.removeBlock(v.town.cellDoor(), false);
            io.github.marcbalastegui.busybusiness.world.Town.mendCell(level, v);
            helper.assertTrue(!level.getBlockState(v.town.cellInside().below()).isAir()
                    && level.getBlockState(v.town.cellDoor()).is(ModContent.CELL_DOOR.get())
                    && level.getBlockState(v.town.cellDoor().above()).is(ModContent.CELL_DOOR.get()), "mended");
            helper.assertTrue(v.town.hasTemple() && v.town.hasTavern() && v.town.templeInside().isInside(v.town.priestSpot())
                    && v.town.isBuilding(v.town.beermanSpot()), "the temple and the tavern");
            var creepy = level.getBlockStates(new net.minecraft.world.phys.AABB(bell.offset(-20, 0, 40)).inflate(20, 8, 20)).toList();
            helper.assertTrue(creepy.stream().filter(b -> b.is(ModContent.REINFORCED_DOOR.get())).count() == 2
                    && creepy.stream().filter(b -> b.is(Blocks.LADDER)).count() == 4
                    && creepy.stream().filter(b -> b.is(Blocks.BROWN_CARPET)).count() == 6, "the creepy man's door, and the way down under the carpet");
            helper.assertTrue(io.github.marcbalastegui.busybusiness.world.Town.fire(v).isPresent(), "the fire of the square");
            // The stalls of its square are the market: bare while nobody has them, with their roof and their name after.
            var market = v.market;
            helper.assertTrue(market != null && market.stalls() == 7 && v.townHall.stallCount() == 7, "the seven stalls of the square");
            if (step.n == 1) {
                for (int i = 0; i < 7; i++) {
                    BlockPos front = market.counter(i, 1);
                    helper.assertTrue(front.equals(market.stall(i).relative(market.aisle(i))), "the counter, towards the customers");
                    for (int j = 0; j < i; j++) helper.assertTrue(market.stall(i).distManhattan(market.stall(j)) >= 4, "each on its own ground");
                }
                var free = v.townHall.marketStalls().stream().filter(p -> p.holder() == null).findFirst().orElseThrow();
                int n = v.townHall.marketStalls().indexOf(free);
                helper.assertTrue(level.getBlockState(market.stall(n).above(3)).isAir()
                        && level.getBlockState(market.counter(n, 1)).is(net.minecraft.tags.BlockTags.STANDING_SIGNS), "to let: bare, with its sign");
                var store = new java.util.UUID(3, 5);
                var had = new java.util.ArrayList<>(v.townHall.marketStalls().stream().map(p -> p.holder()).filter(java.util.Objects::nonNull).toList());
                had.add(store);
                v.townHall.seatNeighbours(had, 0);
                io.github.marcbalastegui.busybusiness.world.Market.dressNow(level, v);
                helper.assertTrue(level.getBlockState(market.stall(n).above(3)).is(net.minecraft.tags.BlockTags.WOOL)
                        && level.getBlockState(market.counter(n, 1)).isAir(), "rented: its roof goes up and the sign goes");
                java.util.function.Supplier<java.util.List<BlockPos>> fallen = () -> level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
                        new net.minecraft.world.phys.AABB(market.stall(n)).inflate(4), x -> x.getItem().is(Items.LANTERN)).stream().map(x -> x.blockPosition()).toList();
                var before = fallen.get();
                had.remove(store);
                v.townHall.seatNeighbours(had, 0);
                io.github.marcbalastegui.busybusiness.world.Market.dressNow(level, v);
                helper.assertTrue(level.getBlockState(market.stall(n).above(3)).isAir(), "given up: bare again");
                helper.assertTrue(fallen.get().size() == before.size(), "and its lamp is not left on the ground: " + before + " " + fallen.get() + " by " + market.stall(n));
                // Its producers open in the buildings there are, once there is who works in them.
                helper.assertTrue(v.founded.isEmpty(), "three neighbours are too few for a producer");
                for (int i = 0; i < 27; i++) {
                    Villager x = EntityType.VILLAGER.create(level);
                    x.setNoAi(true);
                    x.moveTo(bell.getX() - 13 + i + 0.5, bell.getY(), bell.getZ() + 6.5);
                    level.addFreshEntity(x);
                }
                step.n = 2;
            }
            if (step.n == 2) {
                helper.assertTrue(level.getEntitiesOfClass(Villager.class, around(bell).inflate(40)).size() >= 28, "the rest arrive");
                ShopService.liveDays(level, world, v, 1, null);
                helper.assertTrue(v.founded.size() == 4 && v.producers.companies().size() == 4, "the four of them, at once: " + v.founded.keySet());
                for (String type : v.founded.keySet()) {
                    var place = v.founded.get(type);
                    var station = net.minecraft.core.registries.BuiltInRegistries.BLOCK.get(net.minecraft.resources.ResourceLocation
                            .fromNamespaceAndPath(BusyBusiness.MOD_ID, type + "_station"));
                    helper.assertTrue(level.getBlockStates(new net.minecraft.world.phys.AABB(place.origin()).inflate(44, 3, 44))
                            .filter(b -> b.is(station)).count() == 4, "four work blocks in the " + type);
                    helper.assertTrue(!v.producers.workers(v.producers.ofType(type).orElseThrow()).isEmpty(), "somebody works in the " + type);
                }
                step.n = 3;
            }
            for (var c : v.producers.companies()) {
                for (var w : v.producers.workers(c)) {
                    helper.assertTrue(level.getEntity(w.id()) instanceof Villager x && x.getBrain().hasMemoryValue(
                            net.minecraft.world.entity.ai.memory.MemoryModuleType.JOB_SITE), "each at a work block of the " + c.type().id());
                }
            }
            helper.assertTrue(io.github.marcbalastegui.busybusiness.world.Town.build(level, v).isEmpty(), "nothing else goes up");
            var again = ShopWorld.load(world.save(new CompoundTag(), level.registryAccess())).villages().get(bell);
            helper.assertTrue(ShopService.radius(again) == 100 && again.founded.equals(v.founded) && again.market.stalls() == 7
                    && again.market.stall(6).equals(market.stall(6)) && again.town.cellDoor().equals(v.town.cellDoor())
                    && again.town.priestSpot().equals(v.town.priestSpot())
                    && io.github.marcbalastegui.busybusiness.world.Town.desk(again).equals(java.util.Optional.of(desk)), "saved with the world");
            level.getEntitiesOfClass(Villager.class, around(bell).inflate(40)).forEach(x -> x.discard());
            world.plans.remove(plan);
            world.forgetVillage(bell);
            for (int x = -7; x <= 7; x++) {
                for (int z = -7; z <= 7; z++) level.setChunkForced((bell.getX() >> 4) + x, (bell.getZ() >> 4) + z, false);
            }
        });
    }

    /**
     * The village's own town hall (DESIGN.md 6): it goes up near the bell with the campfire and, off the square, the
     * cemetery; the mayor moves to its desk, its lectern gives the chronicle once, and all of it is saved.
     */
    @GameTest(template = "floor", batch = "busybusiness_town", timeoutTicks = 600)
    public static void aVillageRaisesItsTownHallAndTheMayorMovesIn(GameTestHelper helper) {
        var level = helper.getLevel();
        BlockPos bell = meadow(level, 9800, 8000);
        for (int x = -5; x <= 5; x++) {
            for (int z = -5; z <= 5; z++) level.setChunkForced((bell.getX() >> 4) + x, (bell.getZ() >> 4) + z, true);
        }
        io.github.marcbalastegui.busybusiness.world.Market.automatic = false;
        io.github.marcbalastegui.busybusiness.world.Neighbours.automatic = false;
        io.github.marcbalastegui.busybusiness.world.Neighbours.peopleChange = false;
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.setPos(bell.getX() + 0.5, bell.getY(), bell.getZ() + 3.5); // a village is known once somebody is there
        Villager mayor = null;
        java.util.Set<Villager> ours = new java.util.HashSet<>();
        for (int i = 0; i < 6; i++) {
            Villager x = EntityType.VILLAGER.create(level);
            x.setVillagerData(x.getVillagerData().setProfession(i == 0 ? ModContent.MAYOR.get() : VillagerProfession.NITWIT));
            x.moveTo(bell.getX() - 2 + i, bell.getY(), bell.getZ() - 3);
            x.setVillagerXp(1); // or the game takes the mayor's trade away before there is a desk
            level.addFreshEntity(x);
            ours.add(x);
            if (i == 0) mayor = x;
        }
        Villager theMayor = mayor;
        ShopWorld world = ShopWorld.get(level);
        var step = new Object() { int n; net.minecraft.world.entity.Entity seat; };
        long began = level.getGameTime();
        helper.succeedWhen(() -> {
            if (step.n == 0) {
                // Those a run cut short left behind come in a moment later, with their chunks; one of them is a mayor.
                level.getEntitiesOfClass(Villager.class, around(bell), x -> !ours.contains(x)).forEach(x -> x.discard());
                helper.assertTrue(level.getGameTime() > began + 20, "nobody of another run is left");
            }
            if (step.n == 0) io.github.marcbalastegui.busybusiness.world.Analyst.follow(player, theMayor.getUUID());
            var v = world.villages().get(bell);
            helper.assertTrue(v != null, "the village is known");
            if (step.n == 0) {
                io.github.marcbalastegui.busybusiness.world.Neighbours.start(level, v);
                var built = io.github.marcbalastegui.busybusiness.world.Town.build(level, v);
                helper.assertTrue(built.containsAll(java.util.List.of("hall", "fire", "cemetery")), "all of it goes up: " + built);
                BlockPos desk = io.github.marcbalastegui.busybusiness.world.Town.desk(v).orElseThrow();
                helper.assertTrue(level.getBlockState(desk).is(ModContent.TOWN_HALL_DESK.get()), "the mayor's desk");
                helper.assertTrue(level.getBlockState(io.github.marcbalastegui.busybusiness.world.Town.fire(v).orElseThrow())
                        .is(Blocks.CAMPFIRE), "the campfire by the bell");
                step.n = 1;
            }
            BlockPos desk = io.github.marcbalastegui.busybusiness.world.Town.desk(v).orElseThrow();
            helper.assertTrue(io.github.marcbalastegui.busybusiness.world.Town.settle(level, v), "the mayor moves in");
            var site = theMayor.getBrain().getMemory(net.minecraft.world.entity.ai.memory.MemoryModuleType.JOB_SITE);
            helper.assertTrue(site.isPresent() && site.get().pos().equals(desk), "to the town hall's desk: " + site + " " + desk + " " + theMayor.position() + " " + theMayor.getVillagerData().getProfession());
            BlockPos bed = io.github.marcbalastegui.busybusiness.world.Town.mayorBed(v).orElseThrow();
            helper.assertTrue(level.getBlockState(bed).is(net.minecraft.tags.BlockTags.BEDS), "the mayor's bed");
            var home = theMayor.getBrain().getMemory(net.minecraft.world.entity.ai.memory.MemoryModuleType.HOME);
            helper.assertTrue(home.isPresent() && home.get().pos().equals(bed), "the mayor sleeps in the town hall");
            helper.assertTrue(io.github.marcbalastegui.busybusiness.world.Town.benchLogs(level, v) >= 3, "benches by the fire");
            // A neighbour sits on a bench, and getting up leaves no seat behind (nor hangs the game).
            if (step.n == 1) {
                Villager sitter = level.getEntitiesOfClass(Villager.class, around(bell), x -> x != theMayor).get(0);
                helper.assertTrue(io.github.marcbalastegui.busybusiness.world.Town.trySit(level, v, sitter)
                        && sitter.isPassenger() && io.github.marcbalastegui.busybusiness.world.Town.seatsIn(level, bell) == 1, "seated by the fire");
                step.seat = sitter.getVehicle();
                sitter.stopRiding();
                helper.assertTrue(!sitter.isPassenger(), "up again");
                step.n = 2;
            }
            helper.assertTrue(step.seat.isRemoved(), "the seat is gone"); // that one: the mayor may be sitting at the desk by now
            helper.assertTrue(io.github.marcbalastegui.busybusiness.world.Town.giveChronicle(level, player, v), "the chronicle");
            helper.assertTrue(!io.github.marcbalastegui.busybusiness.world.Town.giveChronicle(level, player, v), "only once");
            var book = player.getInventory().items.stream()
                    .filter(io.github.marcbalastegui.busybusiness.world.Town::isChronicle).findFirst().orElseThrow();
            helper.assertTrue(!book.get(net.minecraft.core.component.DataComponents.WRITTEN_BOOK_CONTENT).pages().isEmpty(),
                    "it has its first page");
            ShopWorld back = ShopWorld.load(world.save(new CompoundTag(), level.registryAccess()));
            var again = back.villages().get(bell);
            helper.assertTrue(io.github.marcbalastegui.busybusiness.world.Town.desk(again).equals(java.util.Optional.of(desk))
                    && again.town.hasHall(), "saved with the world");
            level.getEntitiesOfClass(Villager.class, around(bell)).forEach(x -> x.discard());
            world.forgetVillage(bell);
            for (int x = -5; x <= 5; x++) {
                for (int z = -5; z <= 5; z++) level.setChunkForced((bell.getX() >> 4) + x, (bell.getZ() >> 4) + z, false);
            }
        });
    }

    /**
     * The neighbours answer back (Marc, 18 Dec): who has the log broken from under them gets up and stays up, thinking
     * worse of who did it; and who tries a locked door at night is called out to twice, and reported the third time.
     */
    @GameTest(template = "floor", batch = "busybusiness_answer_back", timeoutTicks = 2400)
    public static void neighboursMindTheirBenchesAndTheirDoors(GameTestHelper helper) {
        var level = helper.getLevel();
        level.setDayTime(6000);
        BlockPos bell = meadow(level, 12600, 8600);
        for (int x = -5; x <= 5; x++) {
            for (int z = -5; z <= 5; z++) level.setChunkForced((bell.getX() >> 4) + x, (bell.getZ() >> 4) + z, true);
        }
        io.github.marcbalastegui.busybusiness.world.Market.automatic = false;
        io.github.marcbalastegui.busybusiness.world.Neighbours.automatic = false;
        io.github.marcbalastegui.busybusiness.world.Neighbours.peopleChange = false;
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        player.getInventory().clearContent();
        player.setPos(bell.getX() + 0.5, bell.getY(), bell.getZ() + 3.5);
        Villager mayor = null;
        for (int i = 0; i < 4; i++) {
            Villager x = EntityType.VILLAGER.create(level);
            x.setVillagerData(x.getVillagerData().setProfession(i == 0 ? ModContent.MAYOR.get() : VillagerProfession.NITWIT));
            x.moveTo(bell.getX() - 2 + i, bell.getY(), bell.getZ() - 3);
            level.addFreshEntity(x);
            if (i == 0) mayor = x;
        }
        Villager theMayor = mayor;
        ShopWorld world = ShopWorld.get(level);
        var step = new Object() { int n, tries; long at, next; double opinion; Villager sitter; BlockPos top; };
        helper.onEachTick(() -> {
            if (step.n == 0) io.github.marcbalastegui.busybusiness.world.Analyst.follow(player, theMayor.getUUID());
            var v = world.villages().get(bell);
            if (v == null) return;
            long now = level.getGameTime();
            if (step.n == 0) {
                io.github.marcbalastegui.busybusiness.world.Neighbours.start(level, v);
                io.github.marcbalastegui.busybusiness.world.Town.build(level, v);
                BlockPos fire = io.github.marcbalastegui.busybusiness.world.Town.fire(v).orElseThrow();
                player.teleportTo(fire.getX() + 4.5, fire.getY(), fire.getZ() + 4.5);
                level.setDayTime(6000);
                step.at = now;
                step.n = 1;
            } else if (step.n == 1) {
                if (now < step.at + 60) return; // the benches are put after the fire
                if (level.getDayTime() < 12000) level.setDayTime(12050);
                if (level.getDayTime() > 13000) level.setDayTime(12050); // they take their time to get there
                step.sitter = level.getEntitiesOfClass(Villager.class, around(bell), Villager::isPassenger).stream().findFirst().orElse(null);
                if (step.sitter == null) return;
                step.opinion = v.life.standing().opinion(player.getUUID(), step.sitter.getUUID());
                var seat = step.sitter.getVehicle();
                BlockPos log = BlockPos.containing(seat.getX(), seat.getY() - 0.5, seat.getZ());
                helper.assertTrue(level.getBlockState(log).is(net.minecraft.tags.BlockTags.LOGS), "sitting on a log");
                io.github.marcbalastegui.busybusiness.world.Town.onBreak(new net.neoforged.neoforge.event.level.BlockEvent.BreakEvent(level, log, level.getBlockState(log), player));
                level.removeBlock(log, false);
                step.at = now;
                step.n = 2;
            } else if (step.n == 2 && now > step.at + 60) {
                helper.assertTrue(!step.sitter.isPassenger(), "up, and not down again");
                helper.assertTrue(v.life.standing().opinion(player.getUUID(), step.sitter.getUUID()) < step.opinion, "and cross");
                // Left standing on a bench, he gets down by himself (Marc, 1 Jan).
                BlockPos fire = io.github.marcbalastegui.busybusiness.world.Town.fire(v).orElseThrow();
                step.top = BlockPos.betweenClosedStream(fire.offset(-3, 0, -3), fire.offset(3, 0, 3)).filter(p -> level.getBlockState(p).is(net.minecraft.tags.BlockTags.LOGS)
                        && level.getEntitiesOfClass(Villager.class, new net.minecraft.world.phys.AABB(p).inflate(0.5, 1, 0.5)).isEmpty()).findFirst().orElseThrow().immutable().above();
                level.setDayTime(8000);
                theMayor.stopRiding();
                theMayor.moveTo(step.top.getX() + 0.5, step.top.getY(), step.top.getZ() + 0.5);
                step.at = now;
                step.n = 20;
            } else if (step.n == 20 && now > step.at + 100) {
                helper.assertTrue(!theMayor.blockPosition().equals(step.top), "down from the bench: " + theMayor.position());
                level.setDayTime(14000);
                step.at = now;
                step.n = 3;
            } else if (step.n == 3 && now > step.at + 30) {
                // Twenty tries at a door, the last of which brings the golem, though they are asleep.
                BlockPos door = step.sitter.blockPosition();
                player.teleportTo(door.getX() + 1.5, door.getY(), door.getZ());
                if (now < step.next) return;
                step.next = now + 6;
                boolean wanted = v.life.justice().isWanted(player.getUUID());
                helper.assertTrue(!wanted, "nobody calls the golem before the twentieth try: " + step.tries);
                io.github.marcbalastegui.busybusiness.world.Keys.tried(level, player, v, door);
                io.github.marcbalastegui.busybusiness.world.Keys.tried(level, player, v, door); // two clicks at once are one try
                if (++step.tries == io.github.marcbalastegui.busybusiness.world.Keys.TOO_MANY) step.n = 6;
            }
        });
        helper.succeedWhen(() -> {
            var v = world.villages().get(bell);
            helper.assertTrue(step.n == 6, "not there yet: " + step.n + " " + level.getDayTime() + " fire " + io.github.marcbalastegui.busybusiness.world.Town.fire(v)
                    + " benches " + io.github.marcbalastegui.busybusiness.world.Town.benchLogs(level, v) + " " + level.getEntitiesOfClass(Villager.class, around(bell)).stream().map(x -> x.blockPosition().toShortString() + x.isPassenger() + x.isSleeping()).toList());
            helper.assertTrue(v.life.justice().isWanted(player.getUUID()), "the twentieth try brings the golem");
            io.github.marcbalastegui.busybusiness.world.Crimes.pardon(player);
            level.getEntitiesOfClass(Villager.class, around(bell)).forEach(x -> x.discard());
            level.getEntitiesOfClass(net.minecraft.world.entity.animal.IronGolem.class, around(bell)).forEach(x -> x.discard());
            world.crimes.remove(player.getUUID());
            world.forgetVillage(bell);
            for (int x = -5; x <= 5; x++) {
                for (int z = -5; z <= 5; z++) level.setChunkForced((bell.getX() >> 4) + x, (bell.getZ() >> 4) + z, false);
            }
        });
    }

    /**
     * The arrest on foot (Marc, 18 Dec): a golem comes, takes hold of the wanted, carries them to the cells and puts
     * them in. Crouching does not help; to die or to go to creative ends it, and nothing in the cell breaks fast.
     */
    @GameTest(template = "floor", batch = "busybusiness_custody", timeoutTicks = 2400)
    public static void aGolemCarriesTheWantedToTheCells(GameTestHelper helper) {
        var level = helper.getLevel();
        level.setDayTime(6000);
        BlockPos bell = meadow(level, 11800, 8600);
        for (int x = -5; x <= 5; x++) {
            for (int z = -5; z <= 5; z++) level.setChunkForced((bell.getX() >> 4) + x, (bell.getZ() >> 4) + z, true);
        }
        io.github.marcbalastegui.busybusiness.world.Market.automatic = false;
        io.github.marcbalastegui.busybusiness.world.Neighbours.automatic = false;
        io.github.marcbalastegui.busybusiness.world.Neighbours.peopleChange = false;
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        player.getInventory().clearContent();
        player.setPos(bell.getX() + 0.5, bell.getY(), bell.getZ() + 3.5);
        Villager mayor = EntityType.VILLAGER.create(level), witness = EntityType.VILLAGER.create(level);
        mayor.setVillagerData(mayor.getVillagerData().setProfession(ModContent.MAYOR.get()));
        witness.setVillagerData(witness.getVillagerData().setProfession(VillagerProfession.NITWIT));
        for (Villager x : List.of(mayor, witness)) {
            x.moveTo(bell.getX() + (x == mayor ? -2 : 2), bell.getY(), bell.getZ() - 2);
            x.setNoAi(true);
            level.addFreshEntity(x);
        }
        ShopWorld world = ShopWorld.get(level);
        var step = new Object() { int n, carried, crouched, landed; float health; net.minecraft.world.phys.Vec3 from; net.minecraft.world.entity.animal.IronGolem golem; };
        helper.onEachTick(() -> {
            if (step.n == 0) io.github.marcbalastegui.busybusiness.world.Analyst.follow(player, mayor.getUUID());
            var v = world.villages().get(bell);
            if (v == null || step.n > 1) return;
            if (step.n == 0) {
                io.github.marcbalastegui.busybusiness.world.Neighbours.start(level, v);
                io.github.marcbalastegui.busybusiness.world.Town.build(level, v);
                BlockPos cell = v.town.cellOutside();
                // Far from the cells, on the other side of the bell.
                int dx = cell.getX() > bell.getX() ? -20 : 20, dz = cell.getZ() > bell.getZ() ? -20 : 20;
                BlockPos at = level.getHeightmapPos(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                        bell.offset(dx, 0, dz));
                player.teleportTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
                witness.teleportTo(at.getX() + 3, at.getY(), at.getZ());
                step.golem = EntityType.IRON_GOLEM.create(level);
                step.golem.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 8.5);
                level.addFreshEntity(step.golem);
                io.github.marcbalastegui.busybusiness.world.Crimes.report(level, player, v, io.github.marcbalastegui.busybusiness.core.crime.Crime.THEFT, 0);
                helper.assertTrue(!io.github.marcbalastegui.busybusiness.world.Crimes.isJailed(level, player), "nobody is whisked away");
                step.n = 1;
                return;
            }
            io.github.marcbalastegui.busybusiness.world.Crimes.tick(level, player);
            if (io.github.marcbalastegui.busybusiness.world.Custody.carrier(player).isPresent()) {
                if (step.carried++ == 0) step.from = player.position();
                if (step.carried == 20) {
                    var golem = io.github.marcbalastegui.busybusiness.world.Custody.carrier(player).get();
                    helper.assertTrue(golem.getOfferFlowerTick() > 0, "with the arm out");
                    helper.assertTrue(player.getY() < golem.getEyeY() - 0.5
                            && player.position().distanceTo(golem.position()) > 0.8, "held in front, not on its head: "
                            + player.position().subtract(golem.position()));
                    player.setShiftKeyDown(true);
                    player.stopRiding();
                    player.setShiftKeyDown(false);
                    helper.assertTrue(io.github.marcbalastegui.busybusiness.world.Custody.carrier(player).isPresent(), "crouching does not help");
                }
            }
            if (io.github.marcbalastegui.busybusiness.world.Crimes.isJailed(level, player)) {
                if (step.landed++ == 0) {
                    step.health = player.getHealth();
                    helper.assertTrue(level.getBlockState(v.town.cellDoor()).getValue(net.minecraft.world.level.block.DoorBlock.OPEN), "thrown in through the open door");
                    helper.assertTrue(step.golem.position().distanceTo(net.minecraft.world.phys.Vec3.atBottomCenterOf(v.town.cellDoor())) < 4, "by the golem, at the door");
                }
                if (step.landed > 30) {
                    helper.assertTrue(!level.getBlockState(v.town.cellDoor()).getValue(net.minecraft.world.level.block.DoorBlock.OPEN), "the door shuts behind them");
                    helper.assertTrue(step.health - player.getHealth() == 1f, "half a heart: " + step.health + " -> " + player.getHealth());
                    step.n = 2;
                }
            }
        });
        helper.succeedWhen(() -> {
            var v = world.villages().get(bell);
            helper.assertTrue(step.n == 2, "not in the cells yet: " + step.n + ", carried " + step.carried + " at " + player.position());
            helper.assertTrue(step.carried > 60 && step.carried < 1100 && v.town.inCell(player.position())
                    && !player.isPassenger(), "carried there on foot: " + step.carried + " ticks");
            // The wall is as hard as the bars, and soft again outside.
            BlockPos wall = v.town.cellInside().below();
            var stone = level.getBlockState(wall);
            var bars = ModContent.REINFORCED_BARS.get().defaultBlockState();
            player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(Items.DIAMOND_PICKAXE));
            float in = stone.getDestroyProgress(player, level, wall), barred = bars.getDestroyProgress(player, level, wall);
            helper.assertTrue(in > 0 && in <= barred * 1.01f, "the stone gives no faster than the bars: " + in + " / " + barred);
            // Creative: out, and nothing owed.
            player.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
            io.github.marcbalastegui.busybusiness.world.Crimes.tick(level, player);
            helper.assertTrue(!io.github.marcbalastegui.busybusiness.world.Crimes.isJailed(level, player) && !v.life.justice().isWanted(player.getUUID()), "creative: no cells");
            player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
            helper.assertTrue(stone.getDestroyProgress(player, level, wall) > barred * 5, "outside the cells, plain stone");
            // Dying settles it.
            v.life.justice().charge(player.getUUID(), 500);
            io.github.marcbalastegui.busybusiness.world.Crimes.died(level, player);
            helper.assertTrue(!v.life.justice().isWanted(player.getUUID()) && !world.crimes.containsKey(player.getUUID()), "dead: square");
            // A world with the runaway debt of 18 Dec is put right.
            var r = new io.github.marcbalastegui.busybusiness.world.Crimes.Record();
            r.bell = bell;
            r.jailed = true;
            r.ticksLeft = 3000;
            r.fine = 7_372_800;
            world.crimes.put(player.getUUID(), r);
            long real = v.village.treasury();
            v.village.addToTreasury(2 * r.fine);
            player.tickCount = 20;
            io.github.marcbalastegui.busybusiness.world.Crimes.tick(level, player);
            helper.assertTrue(!io.github.marcbalastegui.busybusiness.world.Crimes.isJailed(level, player) && !v.life.justice().isWanted(player.getUUID())
                    && v.village.treasury() == real, "the runaway debt is forgiven: " + v.village.treasury() + " / " + real);
            level.getEntitiesOfClass(net.minecraft.world.entity.animal.IronGolem.class, around(bell)).forEach(x -> x.discard());
            level.getEntitiesOfClass(Villager.class, around(bell)).forEach(x -> x.discard());
            world.crimes.remove(player.getUUID());
            world.forgetVillage(bell);
            for (int x = -5; x <= 5; x++) {
                for (int z = -5; z <= 5; z++) level.setChunkForced((bell.getX() >> 4) + x, (bell.getZ() >> 4) + z, false);
            }
        });
    }

    /**
     * Crimes (DESIGN.md 6, "Delitos"): seen stealing with no money to pay the fine, the player goes to the cells and
     * pays the bail; a grave crime empties their pockets, breaking out makes them wanted, and paying the mayor twice
     * the fine gives their things back.
     */
    @GameTest(template = "floor", batch = "busybusiness_crime", timeoutTicks = 600)
    public static void aThiefGoesToTheCellsAndPaysTheirWayOut(GameTestHelper helper) {
        var level = helper.getLevel();
        level.setDayTime(6000);
        BlockPos bell = meadow(level, 9800, 8600);
        for (int x = -5; x <= 5; x++) {
            for (int z = -5; z <= 5; z++) level.setChunkForced((bell.getX() >> 4) + x, (bell.getZ() >> 4) + z, true);
        }
        io.github.marcbalastegui.busybusiness.world.Market.automatic = false;
        io.github.marcbalastegui.busybusiness.world.Neighbours.automatic = false;
        io.github.marcbalastegui.busybusiness.world.Neighbours.peopleChange = false;
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        player.getInventory().clearContent();
        player.setPos(bell.getX() + 0.5, bell.getY(), bell.getZ() + 3.5);
        Villager mayor = null, witness = null;
        for (int i = 0; i < 4; i++) {
            Villager x = EntityType.VILLAGER.create(level);
            x.setVillagerData(x.getVillagerData().setProfession(i == 0 ? ModContent.MAYOR.get() : VillagerProfession.NITWIT));
            x.moveTo(bell.getX() - 2 + i, bell.getY(), bell.getZ() - 3);
            x.setNoAi(true);
            level.addFreshEntity(x);
            if (i == 0) mayor = x;
            if (i == 1) witness = x;
        }
        Villager theMayor = mayor, theWitness = witness;
        ShopWorld world = ShopWorld.get(level);
        var step = new Object() { int n; };
        helper.succeedWhen(() -> {
            if (step.n == 0) io.github.marcbalastegui.busybusiness.world.Analyst.follow(player, theMayor.getUUID());
            var v = world.villages().get(bell);
            helper.assertTrue(v != null, "the village is known");
            if (step.n == 0) {
                io.github.marcbalastegui.busybusiness.world.Neighbours.start(level, v);
                var built = io.github.marcbalastegui.busybusiness.world.Town.build(level, v);
                helper.assertTrue(built.contains("cell"), "the cells go up with the town hall: " + built);
                step.n = 1;
            }
            // Seen stealing, with nothing to pay with: the cells.
            theWitness.teleportTo(player.getX() + 2, player.getY(), player.getZ());
            var first = io.github.marcbalastegui.busybusiness.world.Crimes.report(level, player, v,
                    io.github.marcbalastegui.busybusiness.core.crime.Crime.THEFT, 0);
            helper.assertTrue(first.outcome() == io.github.marcbalastegui.busybusiness.core.crime.Justice.Outcome.FINE,
                    "the first time is a fine: " + first);
            helper.assertTrue(v.life.justice().isWanted(player.getUUID()) && !io.github.marcbalastegui.busybusiness.world.Crimes.isJailed(level, player)
                    && player.blockPosition().closerThan(bell, 12), "unpaid: a golem has to come for them");
            // Whatever was broken in the cell is mended before anybody is put in.
            level.setBlockAndUpdate(v.town.cellInside().below(), Blocks.AIR.defaultBlockState());
            io.github.marcbalastegui.busybusiness.world.Crimes.lockUp(level, player, v);
            helper.assertTrue(io.github.marcbalastegui.busybusiness.world.Crimes.isJailed(level, player) && v.town.inCell(player.position())
                    && !v.life.justice().isWanted(player.getUUID())
                    && !level.getBlockState(v.town.cellInside().below()).isAir(), "the cells, mended");
            // The bail, with emeralds in the pocket.
            player.getInventory().add(new ItemStack(Items.EMERALD, 20));
            helper.assertTrue(io.github.marcbalastegui.busybusiness.world.Crimes.useBailSign(level, player), "bail paid");
            helper.assertTrue(!io.github.marcbalastegui.busybusiness.world.Crimes.isJailed(level, player)
                    && player.getInventory().countItem(Items.EMERALD) == 0, "out, twenty emeralds poorer");
            // Grave: the pockets are emptied, and the cells keep them.
            player.getInventory().add(new ItemStack(Items.DIAMOND, 3));
            player.getInventory().add(new ItemStack(ModContent.LINED_SASH.get()));
            player.getInventory().add(new ItemStack(ModContent.LINED_SASH.get()));
            theWitness.teleportTo(player.getX() + 2, player.getY(), player.getZ());
            var grave = io.github.marcbalastegui.busybusiness.world.Crimes.report(level, player, v,
                    io.github.marcbalastegui.busybusiness.core.crime.Crime.GRAVE, 0);
            helper.assertTrue(io.github.marcbalastegui.busybusiness.world.Crimes.payMayor(level, player, v) && v.life.justice().isWanted(player.getUUID()),
                    "grave: nobody takes their money");
            io.github.marcbalastegui.busybusiness.world.Crimes.lockUp(level, player, v);
            helper.assertTrue(grave.confiscate() && player.getInventory().countItem(Items.DIAMOND) == 0
                    && io.github.marcbalastegui.busybusiness.world.Crimes.isJailed(level, player), "grave: cells, pockets emptied");
            helper.assertTrue(player.getInventory().countItem(ModContent.LINED_SASH.get()) == 1, "but one lined sash");
            ShopWorld back = ShopWorld.load(world.save(new CompoundTag(), level.registryAccess()));
            helper.assertTrue(back.crimes.get(player.getUUID()).jailed && !back.crimes.get(player.getUUID()).items.isEmpty(),
                    "saved with the world");
            // Out through the bars: wanted.
            BlockPos out = v.town.cellOutside();
            player.teleportTo(out.getX() + 0.5, out.getY(), out.getZ() - 3.5);
            io.github.marcbalastegui.busybusiness.world.Crimes.checkPrisoner(level, player);
            helper.assertTrue(v.life.justice().isWanted(player.getUUID()), "escaped and wanted");
            // Caught and out again, over and over: the debt stays, and the treasury gets nothing.
            long first2 = v.life.justice().owed(player.getUUID()).orElseThrow(), chestful = v.village.treasury();
            for (int i = 0; i < 5; i++) {
                io.github.marcbalastegui.busybusiness.world.Crimes.lockUp(level, player, v);
                player.teleportTo(out.getX() + 0.5, out.getY(), out.getZ() - 3.5);
                io.github.marcbalastegui.busybusiness.world.Crimes.checkPrisoner(level, player);
            }
            helper.assertTrue(v.life.justice().owed(player.getUUID()).orElseThrow() == first2
                    && v.village.treasury() == chestful, "the debt does not grow: " + first2);
            ItemStack pass = new ItemStack(ModContent.FAKE_PASS.get());
            helper.assertTrue(io.github.marcbalastegui.busybusiness.world.Contraband.usePass(player, pass)
                    && pass.isEmpty() && io.github.marcbalastegui.busybusiness.world.Contraband.hasPass(player), "a fake pass");
            long owed = v.life.justice().owed(player.getUUID()).orElseThrow();
            player.getInventory().add(new ItemStack(Items.EMERALD,
                    (int) (owed / io.github.marcbalastegui.busybusiness.core.econ.Money.SCALE)));
            // The golems are on them: they pay one, who takes it to the mayor.
            var golem = EntityType.IRON_GOLEM.create(level);
            golem.moveTo(player.getX() + 2, player.getY(), player.getZ());
            golem.setNoAi(true);
            level.addFreshEntity(golem);
            helper.assertTrue(io.github.marcbalastegui.busybusiness.world.Crimes.payGolem(level, player, golem), "paid a golem");
            golem.discard();
            helper.assertTrue(!v.life.justice().isWanted(player.getUUID())
                    && player.getInventory().countItem(Items.DIAMOND) == 0, "no longer wanted");
            // What was taken waits in the evidence chest of the town hall.
            BlockPos chest = v.town.evidenceChest();
            level.setBlockAndUpdate(chest, ModContent.EVIDENCE_CHEST.get().defaultBlockState());
            helper.assertTrue(io.github.marcbalastegui.busybusiness.world.Crimes.openEvidence(level, player, chest)
                    && player.getInventory().countItem(Items.DIAMOND) == 3
                    && player.getInventory().countItem(ModContent.LINED_SASH.get()) == 2, "the diamonds back from the chest");
            level.getEntitiesOfClass(Villager.class, around(bell)).forEach(x -> x.discard());
            world.crimes.remove(player.getUUID());
            world.forgetVillage(bell);
            for (int x = -5; x <= 5; x++) {
                for (int z = -5; z <= 5; z++) level.setChunkForced((bell.getX() >> 4) + x, (bell.getZ() >> 4) + z, false);
            }
        });
    }

    /**
     * Elections (DESIGN.md 6, "Elecciones y leyes"): the village knows its mayor, the board goes up by the town hall,
     * a neighbour of honour stands, votes at the board and wins; the old mayor stays at the desk as their clerk, and
     * the player sets the laws there.
     */
    @GameTest(template = "floor", batch = "busybusiness_gov", timeoutTicks = 600)
    public static void aNeighbourOfHonourIsElectedAndGovernsFromTheDesk(GameTestHelper helper) {
        var level = helper.getLevel();
        level.setDayTime(6000);
        BlockPos bell = meadow(level, 11200, 8600);
        for (int x = -5; x <= 5; x++) {
            for (int z = -5; z <= 5; z++) level.setChunkForced((bell.getX() >> 4) + x, (bell.getZ() >> 4) + z, true);
        }
        io.github.marcbalastegui.busybusiness.world.Market.automatic = false;
        io.github.marcbalastegui.busybusiness.world.Neighbours.automatic = false;
        io.github.marcbalastegui.busybusiness.world.Neighbours.peopleChange = false;
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        player.setPos(bell.getX() + 0.5, bell.getY(), bell.getZ() + 3.5);
        Villager mayor = null;
        for (int i = 0; i < 5; i++) {
            Villager x = EntityType.VILLAGER.create(level);
            x.setVillagerData(x.getVillagerData().setProfession(i == 0 ? ModContent.MAYOR.get() : VillagerProfession.NITWIT));
            x.moveTo(bell.getX() - 2 + i, bell.getY(), bell.getZ() - 3);
            x.setNoAi(true);
            level.addFreshEntity(x);
            if (i == 0) mayor = x;
        }
        Villager theMayor = mayor;
        ShopWorld world = ShopWorld.get(level);
        var step = new Object() { int n; };
        helper.succeedWhen(() -> {
            if (step.n == 0) io.github.marcbalastegui.busybusiness.world.Analyst.follow(player, theMayor.getUUID());
            var v = world.villages().get(bell);
            helper.assertTrue(v != null, "the village is known");
            if (step.n == 0) {
                io.github.marcbalastegui.busybusiness.world.Neighbours.start(level, v);
                io.github.marcbalastegui.busybusiness.world.Town.build(level, v);
                io.github.marcbalastegui.busybusiness.world.Town.settle(level, v);
                step.n = 1;
            }
            var gov = v.life.government();
            io.github.marcbalastegui.busybusiness.world.Elections.reconcile(level, v);
            helper.assertTrue(theMayor.getUUID().equals(gov.mayor()), "the village knows its mayor");
            BlockPos board = io.github.marcbalastegui.busybusiness.world.Town.board(v).orElseThrow();
            helper.assertTrue(level.getBlockState(board).is(ModContent.ELECTION_BOARD.get()), "the board by the town hall");
            // A neighbour of honour.
            var standing = v.life.standing();
            for (int round = 0; round < 2; round++) {
                for (var p : v.life.people()) standing.touch(player.getUUID(), p.id(), 60);
                standing.askForLetter(ShopService.today(v), player.getUUID());
            }
            helper.assertTrue(gov.signUp(player.getUUID(), java.util.List.of(
                    io.github.marcbalastegui.busybusiness.core.life.Government.Law.TAX_LOW)), "they stand");
            gov.callEarly(ShopService.today(v));
            int me = -1;
            for (int i = 0; i < gov.candidates().size(); i++) if (gov.candidates().get(i).id().equals(player.getUUID())) me = i;
            helper.assertTrue(me >= 0, "on the board: " + gov.candidates());
            player.teleportTo(board.getX() + 0.5, board.getY(), board.getZ() - 1.5);
            io.github.marcbalastegui.busybusiness.world.Elections.act(player, new io.github.marcbalastegui.busybusiness.network.GovActionPayload(
                    io.github.marcbalastegui.busybusiness.network.GovActionPayload.Action.VOTE, false, board.asLong(), Integer.toString(me)));
            helper.assertTrue(gov.votedFor(player.getUUID()).map(player.getUUID()::equals).orElse(false), "voted at the board");
            ShopService.liveDays(level, world, v, 4, 0.0);
            helper.assertTrue(gov.isPlayerMayor() && player.getUUID().equals(gov.mayor()), "elected: " + gov.lastResult());
            helper.assertTrue(theMayor.getUUID().equals(gov.atTheDesk()), "the old mayor is the clerk");
            io.github.marcbalastegui.busybusiness.world.Elections.reconcile(level, v);
            helper.assertTrue(io.github.marcbalastegui.busybusiness.world.TownHallService.isMayor(theMayor), "and keeps the desk");
            helper.assertTrue(Math.abs(v.village.taxFactor() - 0.5) < 1e-9, "low taxes in force");
            player.teleportTo(theMayor.getX() + 1, theMayor.getY(), theMayor.getZ());
            io.github.marcbalastegui.busybusiness.world.Elections.act(player, new io.github.marcbalastegui.busybusiness.network.GovActionPayload(
                    io.github.marcbalastegui.busybusiness.network.GovActionPayload.Action.SET_LAWS, true, theMayor.getId(), "CURFEW,TAX_HIGH"));
            helper.assertTrue(gov.has(io.github.marcbalastegui.busybusiness.core.life.Government.Law.CURFEW)
                    && Math.abs(v.village.taxFactor() - 1.5) < 1e-9, "the laws set at the desk");
            ShopWorld back = ShopWorld.load(world.save(new CompoundTag(), level.registryAccess()));
            helper.assertTrue(player.getUUID().equals(back.villages().get(bell).life.government().mayor()), "saved with the world");
            level.getEntitiesOfClass(Villager.class, around(bell)).forEach(x -> x.discard());
            world.forgetVillage(bell);
            for (int x = -5; x <= 5; x++) {
                for (int z = -5; z <= 5; z++) level.setChunkForced((bell.getX() >> 4) + x, (bell.getZ() >> 4) + z, false);
            }
        });
    }

    /**
     * Between villages (DESIGN.md 6, "Entre aldeas"): when a village empties, its people leave in a column (bundles
     * in their hands, a loaded mule), and the ones the neighbour village has room for are on their way there.
     */
    /**
     * The tavern (DESIGN.md 6, paso 8): a town raises one; the beerman sells beer, three beers make the player drunk,
     * an arm wrestle won pays twice the bet, and for a round he vouches for the player at an exclusive estate.
     */
    @GameTest(template = "floor", batch = "busybusiness_tavern", timeoutTicks = 400)
    public static void aTownRaisesATavernAndTheBeermanServesChallengesAndVouches(GameTestHelper helper) {
        var level = helper.getLevel();
        level.setDayTime(6000);
        BlockPos bell = meadow(level, 23600, 12600);
        for (int x = -4; x <= 4; x++) {
            for (int z = -4; z <= 4; z++) level.setChunkForced((bell.getX() >> 4) + x, (bell.getZ() >> 4) + z, true);
        }
        io.github.marcbalastegui.busybusiness.world.Market.automatic = false;
        io.github.marcbalastegui.busybusiness.world.Neighbours.automatic = false;
        List<Villager> people = new java.util.ArrayList<>();
        for (int i = 0; i < 17; i++) {
            Villager x = EntityType.VILLAGER.create(level);
            x.setVillagerData(x.getVillagerData().setProfession(i == 0 ? ModContent.MAYOR.get() : VillagerProfession.NITWIT));
            x.moveTo(bell.getX() - 8 + i, bell.getY(), bell.getZ() - 3);
            x.setNoAi(true);
            level.addFreshEntity(x);
            people.add(x);
        }
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.setPos(bell.getX() + 0.5, bell.getY(), bell.getZ() + 3.5);
        ShopWorld world = ShopWorld.get(level);
        var step = new Object() { int n; io.github.marcbalastegui.busybusiness.core.region.Estate estate; };
        helper.succeedWhen(() -> {
            var v = world.villages().get(bell);
            if (v == null) io.github.marcbalastegui.busybusiness.world.Analyst.follow(player, people.get(0).getUUID());
            helper.assertTrue(v != null, "the village is known");
            if (step.n == 0) {
                io.github.marcbalastegui.busybusiness.world.Neighbours.start(level, v);
                var built = io.github.marcbalastegui.busybusiness.world.Town.build(level, v);
                helper.assertTrue(built.contains("hall") && built.contains("fire"), "the town hall and the fire go up: " + built);
                var beerman = io.github.marcbalastegui.busybusiness.world.Tavern.stand(level, v);
                player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
                player.getInventory().clearContent();
                player.getInventory().add(new net.minecraft.world.item.ItemStack(Items.EMERALD, 20));
                player.teleportTo(beerman.getX() + 1, beerman.getY(), beerman.getZ());
                // An exclusive estate a little way off.
                step.estate = io.github.marcbalastegui.busybusiness.core.region.Estate.restore(
                        io.github.marcbalastegui.busybusiness.core.region.Estate.Tuning.defaults(),
                        new io.github.marcbalastegui.busybusiness.core.region.Estate.State("test-exclusive", "Viñahonda", "X",
                                "GARDEN", bell.getX() + 400, bell.getZ(), 3, 30, 0, 0, false, null, 0, 0,
                                List.of(), java.util.Map.of(), true, List.of()));
                world.estates.put("test-exclusive", new io.github.marcbalastegui.busybusiness.world.Estates.Entry(step.estate, null, true));
                long b = bell.asLong();
                var T = new Object() {
                    int act(String what) { return io.github.marcbalastegui.busybusiness.world.Tavern.act(player, b, what); }
                };
                helper.assertTrue(T.act("beer") == 1 && T.act("beer") == 1 && T.act("beer") == 1, "three beers");
                for (int i = 0; i < 3; i++) io.github.marcbalastegui.busybusiness.world.Drinks.drank(player);
                helper.assertTrue(player.hasEffect(ModContent.DRUNK), "drunk after three");
                helper.assertTrue(!step.estate.knows(player.getUUID()), "the estate does not know them");
                helper.assertTrue(T.act("contact") == 1, "a round for a contact");
                helper.assertTrue(step.estate.knows(player.getUUID()), "now it does");
                int paid = player.getInventory().countItem(Items.EMERALD);
                helper.assertTrue(T.act("contact") == 1 && player.getInventory().countItem(Items.EMERALD) == paid, "told again for nothing until it is found");
                int[][] winds = {{0, -9}, {9, -9}, {9, 0}, {9, 9}, {0, 9}, {-9, 9}, {-9, 0}, {-9, -9}};
                for (int i = 0; i < 8; i++) helper.assertTrue(io.github.marcbalastegui.busybusiness.world.Tavern.towards(winds[i][0], winds[i][1]) == i, "which way: " + i);
                io.github.marcbalastegui.busybusiness.world.Tavern.armForTest(player, b, true);
                step.n = 1;
                return;
            }
            // The arm wrestle ends on the next tick: won, twice the bet back (20 - 3 beers - 1 round = 16, + 4).
            helper.assertTrue(player.getInventory().countItem(Items.EMERALD) == 20,
                    "the arm wrestle paid: " + player.getInventory().countItem(Items.EMERALD));
            world.estates.remove("test-exclusive");
            people.forEach(net.minecraft.world.entity.Entity::discard);
            io.github.marcbalastegui.busybusiness.world.Tavern.beermanOf(level, v).ifPresent(net.minecraft.world.entity.Entity::discard);
        });
    }

    /**
     * Whoever hits the beerman (Marc, 28 Dec): if he misses, he goes after them out of the tavern; if not, they wake up
     * beside their bed, or in the street without one, with all they had. And he goes back to his bar, one and the same.
     */
    @GameTest(template = "floor", batch = "busybusiness_brawl", timeoutTicks = 3000)
    public static void whoeverHitsTheBeermanGetsABottle(GameTestHelper helper) {
        var level = helper.getLevel();
        level.setDayTime(6000);
        BlockPos bell = meadow(level, 72600, 12600);
        for (int x = -5; x <= 5; x++) {
            for (int z = -5; z <= 5; z++) level.setChunkForced((bell.getX() >> 4) + x, (bell.getZ() >> 4) + z, true);
        }
        io.github.marcbalastegui.busybusiness.world.Market.automatic = false;
        io.github.marcbalastegui.busybusiness.world.Neighbours.automatic = false;
        io.github.marcbalastegui.busybusiness.world.Neighbours.peopleChange = false;
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.setPos(bell.getX() + 0.5, bell.getY(), bell.getZ() + 3.5);
        List<Villager> people = new java.util.ArrayList<>();
        for (int i = 0; i < 20; i++) {
            Villager x = EntityType.VILLAGER.create(level);
            x.setVillagerData(x.getVillagerData().setProfession(i == 0 ? ModContent.MAYOR.get() : VillagerProfession.NITWIT));
            x.moveTo(bell.getX() - 8 + i * 0.8, bell.getY(), bell.getZ() - 3);
            level.addFreshEntity(x);
            people.add(x);
        }
        ShopWorld world = ShopWorld.get(level);
        BlockPos bed = bell.offset(6, 0, 12);
        var step = new Object() { int n; long at; Villager him; };
        helper.onEachTick(() -> {
            if (step.n == 0) io.github.marcbalastegui.busybusiness.world.Analyst.follow(player, people.get(0).getUUID());
            var v = world.villages().get(bell);
            if (v == null) return;
            long now = level.getGameTime();
            var bar = step.n == 0 ? null : net.minecraft.world.phys.Vec3.atBottomCenterOf(v.town.barSpot());
            var guest = step.n == 0 ? null : net.minecraft.world.phys.Vec3.atBottomCenterOf(v.town.barSpot().relative(v.town.barLooks(), 2));
            if (step.n == 0) {
                io.github.marcbalastegui.busybusiness.world.Neighbours.start(level, v);
                var built = io.github.marcbalastegui.busybusiness.world.Town.build(level, v);
                helper.assertTrue(built.contains("hall") && built.contains("fire"), "the town hall and the fire go up: " + built);
                step.him = io.github.marcbalastegui.busybusiness.world.Tavern.stand(level, v);
                player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
                player.getInventory().clearContent();
                player.getInventory().add(new net.minecraft.world.item.ItemStack(Items.EMERALD, 20));
                var front = net.minecraft.world.phys.Vec3.atBottomCenterOf(v.town.barSpot().relative(v.town.barLooks(), 2));
                player.teleportTo(front.x, front.y, front.z);
                io.github.marcbalastegui.busybusiness.world.Brawl.lands = 0;
                step.at = now;
                step.n = 1;
                return;
            }
            Villager him = step.him;
            helper.assertTrue(him.isAlive(), "he is there: step " + step.n);
            helper.assertTrue(now < step.at + 900, "step " + step.n + ": he " + him.position() + ", they " + player.position() + ", after them " + io.github.marcbalastegui.busybusiness.world.Brawl.isOn(bell));
            switch (step.n) {
                case 1 -> { // over the bar, and he misses
                    if (now < step.at + 60) return;
                    player.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
                    player.attack(him);
                    helper.assertTrue(!io.github.marcbalastegui.busybusiness.world.Brawl.isOn(bell), "not to who plays in creative");
                    player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
                    io.github.marcbalastegui.busybusiness.world.Brawl.lands = 1; // it would land, but he is behind the bar
                    player.attack(him);
                    helper.assertTrue(io.github.marcbalastegui.busybusiness.world.Brawl.isOn(bell) && him.getMainHandItem().is(Items.GLASS_BOTTLE), "he takes a bottle");
                    helper.assertTrue(io.github.marcbalastegui.busybusiness.world.Tavern.act(player, bell.asLong(), "beer") == 0, "and serves nothing");
                    step.at = now;
                    step.n = 2;
                }
                case 2 -> {
                    if (now < step.at + 20) return;
                    io.github.marcbalastegui.busybusiness.world.Brawl.lands = 0;
                    helper.assertTrue(io.github.marcbalastegui.busybusiness.world.Brawl.isOn(bell) && !io.github.marcbalastegui.busybusiness.world.Brawl.isOut(player.getUUID()), "he has missed");
                    player.teleportTo(bell.getX() + 0.5, bell.getY(), bell.getZ() + 4.5);
                    step.n = 3;
                }
                case 3 -> { // out of the tavern after them
                    if (him.distanceTo(player) > 2.5) return;
                    helper.assertTrue(!v.town.isTavern(him.blockPosition()), "in the street");
                    long beermen = java.util.stream.StreamSupport.stream(level.getAllEntities().spliterator(), false).filter(x -> x.isAlive()
                            && x.getPersistentData().contains(io.github.marcbalastegui.busybusiness.world.Tavern.BEERMAN) && x.getPersistentData().getLong(io.github.marcbalastegui.busybusiness.world.Tavern.BEERMAN) == bell.asLong()).count();
                    helper.assertTrue(beermen == 1, "one beerman: " + beermen);
                    var foot = Blocks.RED_BED.defaultBlockState();
                    level.setBlockAndUpdate(bed, foot);
                    level.setBlockAndUpdate(bed.relative(foot.getValue(net.minecraft.world.level.block.BedBlock.FACING)),
                            foot.setValue(net.minecraft.world.level.block.BedBlock.PART, net.minecraft.world.level.block.state.properties.BedPart.HEAD));
                    player.setRespawnPosition(level.dimension(), bed, 0, false, false);
                    io.github.marcbalastegui.busybusiness.world.Brawl.lands = 1;
                    step.at = now;
                    step.n = 4;
                }
                case 4 -> {
                    if (!io.github.marcbalastegui.busybusiness.world.Brawl.isOut(player.getUUID())) return;
                    helper.assertTrue(him.position().subtract(player.position()).horizontalDistance() < 1.4, "right beside them: " + him.position().subtract(player.position()));
                    helper.assertTrue(!io.github.marcbalastegui.busybusiness.world.Brawl.isOn(bell) && him.getMainHandItem().isEmpty(), "the bottle is in pieces");
                    player.hurt(level.damageSources().generic(), 5);
                    step.at = now;
                    step.n = 5;
                }
                case 5 -> {
                    if (io.github.marcbalastegui.busybusiness.world.Brawl.isOut(player.getUUID())) return;
                    helper.assertTrue(player.blockPosition().closerThan(bed, 3), "beside their bed: " + player.position());
                    helper.assertTrue(player.isAlive() && player.getHealth() == player.getMaxHealth(), "unhurt: " + player.getHealth());
                    helper.assertTrue(player.getInventory().countItem(Items.EMERALD) == 20, "with all they had");
                    step.at = now;
                    step.n = 6;
                }
                case 6 -> { // back at his bar, and as if nothing had happened
                    if (!him.position().closerThan(bar, 0.2)) return;
                    player.setRespawnPosition(level.dimension(), null, 0, false, false);
                    player.teleportTo(guest.x, guest.y, guest.z);
                    helper.assertTrue(io.github.marcbalastegui.busybusiness.world.Tavern.act(player, bell.asLong(), "beer") == 1, "he serves again");
                    io.github.marcbalastegui.busybusiness.world.Brawl.lands = 0;
                    player.attack(him);
                    helper.assertTrue(io.github.marcbalastegui.busybusiness.world.Brawl.isOn(bell), "at him again");
                    step.at = now;
                    step.n = 7;
                }
                case 7 -> { // they get away
                    if (now < step.at + 20) return;
                    player.teleportTo(v.town.beermanSpot().getX() + 45, bell.getY(), v.town.beermanSpot().getZ());
                    if (now < step.at + 25) return;
                    helper.assertTrue(!io.github.marcbalastegui.busybusiness.world.Brawl.isOn(bell), "he gives up");
                    if (!him.position().closerThan(bar, 0.2)) return;
                    player.teleportTo(guest.x, guest.y, guest.z);
                    io.github.marcbalastegui.busybusiness.world.Brawl.lands = 1;
                    player.attack(him);
                    step.at = now;
                    step.n = 8;
                }
                case 8 -> { // and without a bed
                    if (io.github.marcbalastegui.busybusiness.world.Brawl.isOn(bell) || io.github.marcbalastegui.busybusiness.world.Brawl.isOut(player.getUUID())) return;
                    helper.assertTrue(!v.town.isTavern(player.blockPosition()) && player.blockPosition().closerThan(v.town.tavernDoor(), 9), "in the street: " + player.position());
                    io.github.marcbalastegui.busybusiness.world.Brawl.lands = 0.6;
                    people.forEach(net.minecraft.world.entity.Entity::discard);
                    him.discard();
                    world.forgetVillage(bell);
                    for (int x = -5; x <= 5; x++) {
                        for (int z = -5; z <= 5; z++) level.setChunkForced((bell.getX() >> 4) + x, (bell.getZ() >> 4) + z, false);
                    }
                    step.n = 9;
                    helper.succeed();
                }
                default -> { }
            }
        });
    }

    /**
     * The living tavern (DESIGN.md 6, "VIDA"): the regulars walk in and sit on the stools, the minstrel sings; the dice
     * are seen on the table before what they come to is told, and the darts score where they land.
     */
    @GameTest(template = "floor", batch = "busybusiness_tavern_life", timeoutTicks = 4500)
    public static void theTavernFillsAtDuskAndItsGamesAreSeen(GameTestHelper helper) {
        var level = helper.getLevel();
        level.setDayTime(6000);
        BlockPos bell = meadow(level, 55600, 12600);
        for (int x = -5; x <= 5; x++) {
            for (int z = -5; z <= 5; z++) level.setChunkForced((bell.getX() >> 4) + x, (bell.getZ() >> 4) + z, true);
        }
        io.github.marcbalastegui.busybusiness.world.Market.automatic = false;
        io.github.marcbalastegui.busybusiness.world.Neighbours.automatic = false;
        io.github.marcbalastegui.busybusiness.world.Neighbours.peopleChange = false;
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.setPos(bell.getX() + 0.5, bell.getY(), bell.getZ() + 3.5);
        List<Villager> people = new java.util.ArrayList<>();
        for (int i = 0; i < 20; i++) {
            Villager x = EntityType.VILLAGER.create(level);
            x.setVillagerData(x.getVillagerData().setProfession(i == 0 ? ModContent.MAYOR.get() : VillagerProfession.NITWIT));
            x.moveTo(bell.getX() - 8 + i * 0.8, bell.getY(), bell.getZ() - 3);
            level.addFreshEntity(x);
            people.add(x);
        }
        ShopWorld world = ShopWorld.get(level);
        var step = new Object() { int n, had; long at; };
        helper.onEachTick(() -> {
            if (step.n == 0) io.github.marcbalastegui.busybusiness.world.Analyst.follow(player, people.get(0).getUUID());
            var v = world.villages().get(bell);
            if (v == null) return;
            long now = level.getGameTime();
            java.util.function.Supplier<Villager> him = () -> io.github.marcbalastegui.busybusiness.world.Tavern.beermanOf(level, v).orElseThrow();
            if (step.n == 0) {
                io.github.marcbalastegui.busybusiness.world.Neighbours.start(level, v);
                var built = io.github.marcbalastegui.busybusiness.world.Town.build(level, v);
                helper.assertTrue(built.contains("hall") && built.contains("fire"), "the town hall and the fire go up: " + built);
                io.github.marcbalastegui.busybusiness.world.Tavern.stand(level, v);
                BlockPos in = v.town.beermanSpot();
                player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
                player.getInventory().clearContent();
                player.getInventory().add(new net.minecraft.world.item.ItemStack(Items.EMERALD, 20));
                player.teleportTo(in.getX() + 0.5, in.getY(), in.getZ() + 0.5);
                level.setDayTime(11000);
                helper.assertTrue(io.github.marcbalastegui.busybusiness.world.TavernLife.force(level, v), "it opens");
                step.n = 1;
            } else if (step.n == 1) {
                if (level.getDayTime() > 11500) level.setDayTime(11000); // still light: nobody goes to bed
                if (io.github.marcbalastegui.busybusiness.world.TavernLife.inside(bell) < 2
                        || !io.github.marcbalastegui.busybusiness.world.TavernLife.isSinging(bell)) return;
                helper.assertTrue(people.stream().filter(x -> x.isPassenger() && v.town.isBuilding(x.blockPosition())).count() >= 2, "on their stools");
                if (people.stream().noneMatch(x -> io.github.marcbalastegui.busybusiness.world.Barkeep.served(level, x.getUUID()))) return; // he brings them a mug
                helper.assertTrue(level.getBlockState(v.town.dartboard()).is(Blocks.TARGET), "the board");
                helper.assertTrue(io.github.marcbalastegui.busybusiness.world.Tavern.act(player, bell.asLong(), "dice") == 1, "dice");
                helper.assertTrue(io.github.marcbalastegui.busybusiness.world.Tavern.act(player, bell.asLong(), "dice") == 0, "one game at a time");
                step.at = now;
                step.n = 2;
            } else if (step.n == 2) {
                if (step.had == 0) { // he comes to his table first
                    var shown = level.getEntitiesOfClass(net.minecraft.world.entity.Display.class, new net.minecraft.world.phys.AABB(v.town.beermanSpot()).inflate(5));
                    helper.assertTrue(now < step.at + 300, "four dice, each with its pips: " + shown.size() + ", " + him.get().position());
                    if (shown.size() < 8) return;
                    helper.assertTrue(him.get().position().closerThan(net.minecraft.world.phys.Vec3.atBottomCenterOf(v.town.beermanSpot()), 1.2), "at his table: " + him.get().position());
                    helper.assertTrue(player.getInventory().countItem(Items.EMERALD) == 19, "nothing told yet");
                    step.had = 1;
                    step.at = now;
                }
                if (now < step.at + 60) return;
                int left = player.getInventory().countItem(Items.EMERALD);
                helper.assertTrue(left >= 19 && left <= 21, "the dice are paid: " + left);
                step.had = left;
                helper.assertTrue(io.github.marcbalastegui.busybusiness.world.Tavern.act(player, bell.asLong(), "darts") == 1, "darts");
                // From across the room, looking at the board.
                var board = net.minecraft.world.phys.Vec3.atCenterOf(v.town.dartboard());
                var from = board;
                for (var d : net.minecraft.core.Direction.Plane.HORIZONTAL) {
                    BlockPos p = v.town.dartboard().relative(d, 4).below();
                    if (v.town.isBuilding(p) && level.getBlockState(p).isAir()) from = net.minecraft.world.phys.Vec3.atBottomCenterOf(p);
                }
                player.teleportTo(from.x, from.y, from.z);
                player.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, board);
                step.at = now;
                step.n = 3;
            } else if (step.n == 3) {
                if (now % 20 == 0) io.github.marcbalastegui.busybusiness.world.TavernGames.throwDart(player); // a click a second
                player.swinging = now % 20 == 10; // and with the left hand, nothing
                if (now < step.at + 120) helper.assertTrue(him.get().getOffhandItem().is(Items.ARROW), "his mug is put away: " + (now - step.at));
                if (now > step.at + 40) helper.assertTrue(io.github.marcbalastegui.busybusiness.world.Gestures.of(him.get()).filter(g -> g == io.github.marcbalastegui.busybusiness.world.Gesture.DRINK).isEmpty() || him.get().getOffhandItem().isEmpty(), "he does not drink while he plays");
                if (now < step.at + 60) return;
                int left = player.getInventory().countItem(Items.EMERALD);
                boolean back = him.get().position().closerThan(net.minecraft.world.phys.Vec3.atBottomCenterOf(v.town.barSpot()), 0.2);
                helper.assertTrue(now < step.at + 700, "the darts end, and he goes back: " + left + " of " + step.had + ", " + him.get().position());
                if (now < step.at + 250 || !back) return;
                helper.assertTrue(left >= step.had - 1 && left <= step.had + 1, "the darts are paid: " + left + " of " + step.had);
                helper.assertTrue(him.get().getOffhandItem().isEmpty() && him.get().getMainHandItem().isEmpty(), "his mug again");
                helper.assertTrue(people.stream().allMatch(x -> !x.isAlive() || x.getHealth() == x.getMaxHealth()), "nobody sits in the way of the darts");
                step.had = left;
                helper.assertTrue(io.github.marcbalastegui.busybusiness.world.Tavern.act(player, bell.asLong(), "arm") == 1, "arm wrestling");
                step.at = now;
                step.n = 4;
            } else if (step.n == 4) {
                // Both sit, and the player pushes at every beat that is not a feint: they win, twice the bet.
                var bout = io.github.marcbalastegui.busybusiness.world.ArmWrestle.bout(player);
                int left = player.getInventory().countItem(Items.EMERALD);
                if (bout != null) {
                    helper.assertTrue(player.isPassenger() && him.get().isPassenger() && player.distanceTo(him.get()) < 2, "face to face");
                    if (now == bout.at() && bout.seen(now) != io.github.marcbalastegui.busybusiness.world.ArmWrestle.Beat.FEINT) {
                        io.github.marcbalastegui.busybusiness.world.ArmWrestle.push(player);
                    }
                    step.at = now;
                    return;
                }
                boolean back = him.get().position().closerThan(net.minecraft.world.phys.Vec3.atBottomCenterOf(v.town.barSpot()), 0.2);
                helper.assertTrue(now < step.at + 260, "the bout is over and he goes back: " + left + " of " + step.had + ", " + him.get().position());
                if (left < step.had || !back) return;
                helper.assertTrue(left == step.had + 2, "won: " + left + " of " + step.had);
                player.stopRiding(); // they stay seated until they get up: other tests count the seats
                // Lava runs about the tavern: he does not sit it out.
                player.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
                level.setBlockAndUpdate(v.town.minstrelSpot(), Blocks.LAVA.defaultBlockState());
                step.at = now;
                step.n = 5;
            } else if (step.n == 5) {
                helper.assertTrue(now < step.at + 500, "he runs out: " + io.github.marcbalastegui.busybusiness.world.Barkeep.isOut(bell) + ", " + him.get().position());
                if (!io.github.marcbalastegui.busybusiness.world.Barkeep.isOut(bell) || v.town.isBuilding(him.get().blockPosition())) return;
                step.at = now;
                step.n = 6;
            } else if (step.n == 6) {
                // The firefighter goes in and puts it out.
                helper.assertTrue(now < step.at + 1000, "it is put out and he goes back: " + io.github.marcbalastegui.busybusiness.world.Firefighters.report(level, v) + ", " + him.get().position());
                if (io.github.marcbalastegui.busybusiness.world.Barkeep.isOut(bell)) return;
                helper.assertTrue(io.github.marcbalastegui.busybusiness.world.Firefighters.thrownIndoors(bell) > 0, "from inside, and not from the door");
                if (!him.get().position().closerThan(net.minecraft.world.phys.Vec3.atBottomCenterOf(v.town.barSpot()), 0.2)) return;
                level.getEntitiesOfClass(net.minecraft.world.entity.animal.IronGolem.class, around(bell)).forEach(net.minecraft.world.entity.Entity::discard);
                people.forEach(net.minecraft.world.entity.Entity::discard);
                him.get().discard();
                world.forgetVillage(bell);
                for (int x = -5; x <= 5; x++) {
                    for (int z = -5; z <= 5; z++) level.setChunkForced((bell.getX() >> 4) + x, (bell.getZ() >> 4) + z, false);
                }
                step.n = 7;
                helper.succeed();
            }
        });
    }

    /** Arm wrestling: whoever keeps time and sees the feints beats him; whoever hammers the key, or sleeps, loses. */
    @GameTest(template = "floor")
    public static void inArmWrestlingTheTimingWinsAndNotTheHaste(GameTestHelper helper) {
        var random = net.minecraft.util.RandomSource.create(7);
        int[] won = new int[5];
        for (int how = 0; how < 5; how++) {
            for (int i = 0; i < 200; i++) {
                var bout = new io.github.marcbalastegui.busybusiness.world.ArmWrestle.Bout(random, 0);
                long now = 0;
                boolean ahead = how != 4;
                for (; bout.end() == io.github.marcbalastegui.busybusiness.world.ArmWrestle.End.NONE && now < 4000; now++) {
                    boolean feint = bout.seen(now) == io.github.marcbalastegui.busybusiness.world.ArmWrestle.Beat.FEINT;
                    if (how == 0 && now == bout.at() && !feint || how == 1 && now == bout.at() || how == 2 && now % 3 == 0
                            || how == 4 && now == bout.at() && !feint && !(ahead |= bout.lean() > 0.4)) bout.press(now);
                    bout.tick(now, 0);
                }
                helper.assertTrue(now < 1200, "it ends within a minute");
                if (bout.end() == io.github.marcbalastegui.busybusiness.world.ArmWrestle.End.WON && ahead) won[how]++;
            }
        }
        helper.assertTrue(won[0] == 200 && won[2] == 0 && won[3] == 0 && won[4] == 0, "in time, feints too, hammering, asleep, asleep once ahead: " + java.util.Arrays.toString(won));
        helper.succeed();
    }

    /** A dart pricks whoever gets in its way, but for who threw it, and nobody dies of one; what it was for scores nothing. */
    @GameTest(template = "floor", batch = "busybusiness_dart_pricks", timeoutTicks = 200)
    public static void aDartPricksWhoeverGetsInItsWay(GameTestHelper helper) {
        var level = helper.getLevel();
        BlockPos at = helper.absolutePos(new BlockPos(1, 2, 1));
        java.util.function.IntFunction<Villager> stand = i -> {
            Villager x = EntityType.VILLAGER.create(level);
            x.moveTo(at.getX() + 0.5 + i, at.getY(), at.getZ() + 0.5);
            x.setNoAi(true);
            x.setNoGravity(true);
            level.addFreshEntity(x);
            return x;
        };
        Villager thrower = stand.apply(0), hit = stand.apply(4), weak = stand.apply(-4);
        weak.setHealth(2);
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        player.teleportTo(at.getX() + 0.5, at.getY(), at.getZ() + 4.5);
        float[] least = {20};
        helper.onEachTick(() -> least[0] = Math.min(least[0], player.getHealth()));
        var told = new java.util.ArrayList<Integer>();
        var from = thrower.getEyePosition();
        helper.runAfterDelay(5, () -> {
            for (Villager x : List.of(hit, weak)) io.github.marcbalastegui.busybusiness.world.TavernGames.flyForTest(level, thrower, from, x.getEyePosition(), at.above(40), told::add);
        });
        // Whoever has just come into the world cannot be hurt for three seconds.
        helper.runAfterDelay(80, () -> io.github.marcbalastegui.busybusiness.world.TavernGames.flyForTest(level, thrower, from, player.getEyePosition(), at.above(40), told::add));
        helper.succeedWhen(() -> {
            helper.assertTrue(told.equals(List.of(0, 0, 0)), "all hit somebody: " + told);
            helper.assertTrue(hit.getHealth() == hit.getMaxHealth() - io.github.marcbalastegui.busybusiness.world.DartEntity.HURTS, "pricked: " + hit.getHealth());
            helper.assertTrue(least[0] == 20 - io.github.marcbalastegui.busybusiness.world.DartEntity.HURTS, "the player too: " + least[0]);
            helper.assertTrue(thrower.getHealth() == thrower.getMaxHealth(), "not who threw it");
            helper.assertTrue(weak.isAlive() && weak.getHealth() == 2, "nobody dies of a dart: " + weak.getHealth());
            List.of(thrower, hit, weak).forEach(net.minecraft.world.entity.Entity::discard);
        });
    }

    /** What a dart is worth: ten in the middle, one at the corner. */
    @GameTest(template = "floor")
    public static void aDartIsWorthMoreTheNearerTheMiddle(GameTestHelper helper) {
        int middle = io.github.marcbalastegui.busybusiness.world.TavernGames.points(0), out = io.github.marcbalastegui.busybusiness.world.TavernGames.points(0.7);
        helper.assertTrue(middle == 10 && out == 1 && io.github.marcbalastegui.busybusiness.world.TavernGames.points(0.25) < 10, middle + " " + out);
        helper.succeed();
    }

    /**
     * The dealer (DESIGN.md 6, paso 8): he is no neighbour, sells for good emeralds only, and runs from a golem. What
     * he sells is taken from whoever is seen with it; a lockpick opens a door; who is put to sleep sees nothing.
     */
    @GameTest(template = "floor", batch = "busybusiness_dealer", timeoutTicks = 600)
    public static void theDealerSellsAtNightAndRunsFromTheGolems(GameTestHelper helper) {
        var level = helper.getLevel();
        level.setDayTime(18000);
        BlockPos bell = meadow(level, 27600, 12600);
        for (int x = -4; x <= 4; x++) {
            for (int z = -4; z <= 4; z++) level.setChunkForced((bell.getX() >> 4) + x, (bell.getZ() >> 4) + z, true);
        }
        io.github.marcbalastegui.busybusiness.world.Market.automatic = false;
        io.github.marcbalastegui.busybusiness.world.Neighbours.automatic = false;
        io.github.marcbalastegui.busybusiness.world.Neighbours.peopleChange = false;
        List<Villager> people = new java.util.ArrayList<>();
        for (int i = 0; i < 6; i++) {
            Villager x = EntityType.VILLAGER.create(level);
            x.setVillagerData(x.getVillagerData().setProfession(i == 0 ? ModContent.MAYOR.get() : VillagerProfession.NITWIT));
            x.moveTo(bell.getX() - 2 + i, bell.getY(), bell.getZ() - 1);
            x.setNoAi(true);
            level.addFreshEntity(x);
            people.add(x);
        }
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        player.setPos(bell.getX() + 0.5, bell.getY(), bell.getZ() + 3.5);
        ShopWorld world = ShopWorld.get(level);
        var step = new Object() { int n; String why; };
        helper.succeedWhen(() -> {
            if (step.n == 0) io.github.marcbalastegui.busybusiness.world.Analyst.follow(player, people.get(0).getUUID());
            var v = world.villages().get(bell);
            helper.assertTrue(v != null, "the village is known");
            long b = bell.asLong();
            if (step.n == 0) {
                io.github.marcbalastegui.busybusiness.world.Neighbours.start(level, v);
                io.github.marcbalastegui.busybusiness.world.Town.build(level, v);
                step.n = 2; // what follows is tried once: a failure is not to be hidden by the next try
                try {
                helper.assertTrue(io.github.marcbalastegui.busybusiness.world.Dealer.bring(level, v).isPresent(), "he finds a corner");
                var him = io.github.marcbalastegui.busybusiness.world.Dealer.dealerOf(level, v).orElseThrow();
                helper.assertTrue(!io.github.marcbalastegui.busybusiness.world.ShopService.villagersInView(level, bell).containsKey(him.getUUID()),
                        "he is not one of the village");
                player.teleportTo(him.getX() + 1, him.getY(), him.getZ());
                var good = io.github.marcbalastegui.busybusiness.world.Dealer.stock(b, level.getDayTime() / 24000L).get(0);
                player.getInventory().clearContent();
                player.getInventory().add(new ItemStack(ModContent.FAKE_EMERALD.get(), 64));
                helper.assertTrue(io.github.marcbalastegui.busybusiness.world.Dealer.buy(player, b, good) == 0, "he knows his fakes");
                player.getInventory().clearContent();
                player.getInventory().add(new ItemStack(Items.EMERALD, good.price));
                helper.assertTrue(io.github.marcbalastegui.busybusiness.world.Dealer.buy(player, b, good) == 1
                        && player.getInventory().countItem(Items.EMERALD) == 0, "sold");
                helper.assertTrue(player.getInventory().items.stream()
                        .anyMatch(io.github.marcbalastegui.busybusiness.world.Contraband::isIllegal), "and in the pocket");

                // A locked door of the town hall.
                BlockPos desk = io.github.marcbalastegui.busybusiness.world.Town.desk(v).orElseThrow();
                BlockPos door = BlockPos.betweenClosedStream(desk.offset(-12, -1, -12), desk.offset(12, 2, 12))
                        .filter(p -> level.getBlockState(p).getBlock() instanceof net.minecraft.world.level.block.DoorBlock)
                        .map(BlockPos::immutable).findFirst().orElseThrow();
                ItemStack picks = new ItemStack(ModContent.LOCKPICK.get(), 2);
                helper.assertTrue(io.github.marcbalastegui.busybusiness.world.Contraband.pick(level, player, picks, door, 0.99, 0)
                        && picks.getCount() == 1
                        && !level.getBlockState(door).getValue(net.minecraft.world.level.block.DoorBlock.OPEN), "failed and broke: " + picks);
                player.addEffect(new net.minecraft.world.effect.MobEffectInstance(ModContent.STEADY_HAND, 200));
                helper.assertTrue(io.github.marcbalastegui.busybusiness.world.Contraband.pick(level, player, picks, door, 0, 0)
                        && picks.getCount() == 1
                        && level.getBlockState(door).getValue(net.minecraft.world.level.block.DoorBlock.OPEN), "open, with a steady hand");

                // A witness asleep sees nothing; awake, everything illegal is taken away.
                Villager witness = people.get(1);
                witness.teleportTo(player.getX(), player.getY(), player.getZ());
                io.github.marcbalastegui.busybusiness.world.Contraband.sleep(level, witness);
                io.github.marcbalastegui.busybusiness.world.Crimes.report(level, player, v,
                        io.github.marcbalastegui.busybusiness.core.crime.Crime.CONTRABAND, 0);
                helper.assertTrue(v.life.justice().offences(player.getUUID()) == 0, "asleep, nobody saw it");
                people.get(2).teleportTo(player.getX(), player.getY(), player.getZ());
                io.github.marcbalastegui.busybusiness.world.Crimes.report(level, player, v,
                        io.github.marcbalastegui.busybusiness.core.crime.Crime.CONTRABAND, 0);
                helper.assertTrue(v.life.justice().offences(player.getUUID()) == 1, "seen");
                helper.assertTrue(player.getInventory().items.stream()
                        .noneMatch(io.github.marcbalastegui.busybusiness.world.Contraband::isIllegal), "taken away");

                var golem = EntityType.IRON_GOLEM.create(level);
                // Where he can see him: the corner may have a wall on any side.
                for (var d : net.minecraft.core.Direction.Plane.HORIZONTAL) {
                    golem.moveTo(him.getX() + 3 * d.getStepX(), him.getY(), him.getZ() + 3 * d.getStepZ());
                    if (golem.hasLineOfSight(him) && level.noCollision(golem)) break;
                }
                level.addFreshEntity(golem);
                step.n = 1;
                } catch (net.minecraft.gametest.framework.GameTestAssertException e) {
                    step.why = e.getMessage();
                }
            }
            helper.assertTrue(step.n == 1, "before: " + step.why);
            helper.assertTrue(io.github.marcbalastegui.busybusiness.world.Dealer.dealerOf(level, v).isEmpty(), "he ran, and is gone");
            level.getEntitiesOfClass(net.minecraft.world.entity.animal.IronGolem.class, around(bell)).forEach(x -> x.discard());
            people.forEach(net.minecraft.world.entity.Entity::discard);
            world.crimes.remove(player.getUUID());
            world.forgetVillage(bell);
            for (int x = -4; x <= 4; x++) {
                for (int z = -4; z <= 4; z++) level.setChunkForced((bell.getX() >> 4) + x, (bell.getZ() >> 4) + z, false);
            }
        });
    }

    /**
     * The summer feast (DESIGN.md 6, paso 8): the village has two traditions; the player wins the horse race and is
     * paid; in the evening the devout pray; at night there is a bonfire, a dance and music, nobody sleeps, and at
     * midnight all of it is taken away.
     */
    @GameTest(template = "floor", batch = "busybusiness_feast", timeoutTicks = 2400)
    public static void theVillageHoldsItsFeastAndItsRace(GameTestHelper helper) {
        var level = helper.getLevel();
        final long day = level.getDayTime() / 24000L * 24000L;
        level.setDayTime(day + 4000);
        BlockPos bell = meadow(level, 39600, 12600);
        for (int x = -4; x <= 4; x++) {
            for (int z = -4; z <= 4; z++) level.setChunkForced((bell.getX() >> 4) + x, (bell.getZ() >> 4) + z, true);
        }
        io.github.marcbalastegui.busybusiness.world.Market.automatic = false;
        io.github.marcbalastegui.busybusiness.world.Neighbours.automatic = false;
        io.github.marcbalastegui.busybusiness.world.Neighbours.peopleChange = false;
        List<Villager> people = new java.util.ArrayList<>();
        for (int i = 0; i < 16; i++) {
            Villager x = EntityType.VILLAGER.create(level);
            x.setVillagerData(x.getVillagerData().setProfession(i == 0 ? ModContent.MAYOR.get()
                    : i < 9 ? VillagerProfession.FARMER : VillagerProfession.NITWIT));
            x.moveTo(bell.getX() - 8 + i, bell.getY(), bell.getZ() - 1);
            level.addFreshEntity(x);
            people.add(x);
        }
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        player.setPos(bell.getX() + 0.5, bell.getY(), bell.getZ() + 3.5);
        ShopWorld world = ShopWorld.get(level);
        var step = new Object() { int n; String why = "not begun"; net.minecraft.world.entity.animal.horse.Horse horse; double lap = 0.9; int watching; };
        helper.onEachTick(() -> {
            try {
                var v = world.villages().get(bell);
                switch (step.n) {
                    case 0 -> {
                        io.github.marcbalastegui.busybusiness.world.Analyst.follow(player, people.get(0).getUUID());
                        v = world.villages().get(bell);
                        io.github.marcbalastegui.busybusiness.world.Traditions.automatic = true;
                        io.github.marcbalastegui.busybusiness.world.Neighbours.start(level, v);
                        io.github.marcbalastegui.busybusiness.world.Traditions.automatic = false;
                        helper.assertTrue(v.life.traditions().size() == 2, "two traditions: " + v.life.traditions());
                        helper.assertTrue(io.github.marcbalastegui.busybusiness.world.Traditions.all().size() == 6, "six in the datapack");
                        helper.assertTrue(io.github.marcbalastegui.busybusiness.world.Traditions.all().containsAll(
                                io.github.marcbalastegui.busybusiness.core.town.Tradition.defaults()), "the same as in the core: "
                                + io.github.marcbalastegui.busybusiness.world.Traditions.all());
                        io.github.marcbalastegui.busybusiness.world.Town.build(level, v);
                        helper.assertTrue(io.github.marcbalastegui.busybusiness.world.Town.fire(v).isPresent(), "a fire");
                        helper.assertTrue(io.github.marcbalastegui.busybusiness.world.HorseRace.force(level, v), "room for the track");
                        helper.assertTrue(key(io.github.marcbalastegui.busybusiness.world.HorseRace.signUp(level, v, player)).endsWith("no_horse"), "on foot");
                        var at = io.github.marcbalastegui.busybusiness.world.HorseRace.spot(v, 1, step.lap);
                        step.horse = EntityType.HORSE.create(level);
                        step.horse.setNoAi(true);
                        step.horse.setTamed(true);
                        step.horse.moveTo(at.x, at.y, at.z);
                        level.addFreshEntity(step.horse);
                        player.setPos(at);
                        helper.assertTrue(player.startRiding(step.horse, true), "riding");
                        var said = key(io.github.marcbalastegui.busybusiness.world.HorseRace.signUp(level, v, player));
                        helper.assertTrue(said.endsWith("signed"), "signed up: " + said);
                        step.why = "waiting for the start";
                        step.n = 1;
                    }
                    case 1 -> {
                        step.watching = Math.max(step.watching, io.github.marcbalastegui.busybusiness.world.HorseRace.watching(v));
                        if (io.github.marcbalastegui.busybusiness.world.HorseRace.clock(level, v) <= 0) return;
                        helper.assertTrue(step.watching > 0, "somebody in the stands");
                        helper.assertTrue(!level.getEntitiesOfClass(Villager.class, around(bell), x -> x.getPersistentData()
                                .contains(io.github.marcbalastegui.busybusiness.world.HorseRace.JUDGE)).isEmpty(), "the judge");
                        step.why = "running";
                        step.n = 2;
                    }
                    case 2 -> {
                        if (io.github.marcbalastegui.busybusiness.world.HorseRace.isRunning(v)) {
                            step.lap += 0.012;
                            var at = io.github.marcbalastegui.busybusiness.world.HorseRace.spot(v, 2, step.lap);
                            step.horse.setPos(at);
                            player.setPos(at);
                            step.why = "running: " + java.util.Arrays.toString(io.github.marcbalastegui.busybusiness.world.HorseRace.laps(v));
                            helper.assertTrue(step.lap < 4.5, "never gets there: " + step.why);
                            return;
                        }
                        var won = v.life.chronicle().entries().stream().filter(e -> e.kind() == io.github.marcbalastegui.busybusiness.core.town.Chronicle.Kind.PLAYER_RACE_WON).toList();
                        helper.assertTrue(won.size() == 1, "the player wins: " + v.life.chronicle().entries());
                        helper.assertTrue(player.getInventory().countItem(Items.EMERALD) > 0, "paid");
                        helper.assertTrue(v.life.standing().fame(player.getUUID()) > 0, "and better thought of");
                        helper.assertTrue(key(io.github.marcbalastegui.busybusiness.world.HorseRace.signUp(level, v, player)).endsWith("once"), "once a feast");
                        helper.assertTrue(people.stream().noneMatch(x -> x.isPassenger() || !x.isAlive()), "the riders got off");
                        helper.assertTrue(level.getEntitiesOfClass(net.minecraft.world.entity.animal.horse.Horse.class, around(bell)).size() == 1, "only the player's horse is left");
                        player.stopRiding();
                        step.horse.discard();
                        player.setPos(bell.getX() + 0.5, bell.getY(), bell.getZ() + 3.5);
                        // The same traditions, with prayer.
                        v.life.setTraditions(v.life.traditions().stream().map(t -> new io.github.marcbalastegui.busybusiness.core.town.Tradition(
                                t.id(), null, 1, 1, 1, 1, 1, 0, true)).toList(), 0);
                        level.setDayTime(day + 11050);
                        step.why = "praying";
                        step.n = 3;
                    }
                    case 3 -> {
                        if (level.getDayTime() < day + 11055) return;
                        helper.assertTrue(io.github.marcbalastegui.busybusiness.world.Temple.praying(v) > 5, "the devout pray");
                        io.github.marcbalastegui.busybusiness.world.Feasts.force(level, v);
                        level.setDayTime(day + 12600);
                        step.why = "the feast";
                        step.n = 4;
                    }
                    case 4 -> {
                        if (level.getDayTime() < day + 12900) return;
                        int[] party = io.github.marcbalastegui.busybusiness.world.Feasts.partyOf(v);
                        helper.assertTrue(party[0] > 3 && party[1] == 2, "dancers and minstrels: " + java.util.Arrays.toString(party));
                        helper.assertTrue(io.github.marcbalastegui.busybusiness.world.Feasts.blocksPut(v) == 10, "four fires and a stage: "
                                + io.github.marcbalastegui.busybusiness.world.Feasts.blocksPut(v));
                        double near = io.github.marcbalastegui.busybusiness.world.Feasts.nearestDancer(level, v);
                        helper.assertTrue(near > 2 && near < 8, "they dance round the fire: " + near);
                        for (int far : new int[] {20, 60}) {
                            var sleep = new net.neoforged.neoforge.event.entity.player.CanPlayerSleepEvent(player, bell.offset(far, 0, 0), null);
                            net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(sleep);
                            helper.assertTrue((sleep.getProblem() != null) == (far == 20), "no sleeping within the music: " + far);
                        }
                        ShopWorld back = ShopWorld.load(world.save(new CompoundTag(), level.registryAccess()));
                        var b = back.villages().get(bell);
                        helper.assertTrue(io.github.marcbalastegui.busybusiness.world.Feasts.blocksPut(b) == 10, "noted for after loading");
                        helper.assertTrue(b.life.traditions().stream().map(t -> t.id()).sorted().toList().equals(
                                v.life.traditions().stream().map(t -> t.id()).sorted().toList()), "the traditions are kept");
                        level.setDayTime(day + 18000);
                        step.why = "midnight";
                        step.n = 5;
                    }
                    case 5 -> {
                        if (level.getDayTime() < day + 18005) return;
                        helper.assertTrue(io.github.marcbalastegui.busybusiness.world.Feasts.partyOf(v)[0] == -1
                                && io.github.marcbalastegui.busybusiness.world.Feasts.blocksPut(v) == 0, "it is over");
                        BlockPos fire = io.github.marcbalastegui.busybusiness.world.Town.fire(v).orElseThrow();
                        helper.assertTrue(level.getBlockState(fire).is(Blocks.CAMPFIRE) && level.getBlockState(fire.north()).isAir(), "the fire is as before");
                        helper.assertTrue(level.getEntitiesOfClass(Villager.class, around(bell), x -> x.getPersistentData()
                                .contains(io.github.marcbalastegui.busybusiness.world.Feasts.MINSTREL)).isEmpty(), "the minstrels have gone");
                        people.forEach(x -> x.discard());
                        for (int x = -4; x <= 4; x++) {
                            for (int z = -4; z <= 4; z++) level.setChunkForced((bell.getX() >> 4) + x, (bell.getZ() >> 4) + z, false);
                        }
                        world.forgetVillage(bell);
                        step.n = 6;
                        helper.succeed();
                    }
                    default -> { }
                }
            } catch (RuntimeException e) {
                step.n = 99;
                helper.fail(step.why + ": " + e);
            }
        });
    }

    private static String key(net.minecraft.network.chat.Component text) {
        return text.getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents t ? t.getKey() : text.getString();
    }

    /**
     * The vagrant of the woods (DESIGN.md 6, paso 8): on their straw by a fire; after a meal they follow the player on
     * foot, and in a village they are one of its vagrants, with that meal counted.
     */
    @GameTest(template = "floor", batch = "busybusiness_woods", timeoutTicks = 1200)
    public static void aVagrantOfTheWoodsFollowsToTheVillage(GameTestHelper helper) {
        var level = helper.getLevel();
        level.setDayTime(1000);
        BlockPos bell = meadow(level, 47600, 12600);
        for (int x = -4; x <= 12; x++) {
            for (int z = -4; z <= 4; z++) level.setChunkForced((bell.getX() >> 4) + x, (bell.getZ() >> 4) + z, true);
        }
        io.github.marcbalastegui.busybusiness.world.Market.automatic = false;
        io.github.marcbalastegui.busybusiness.world.Neighbours.automatic = false;
        List<Villager> people = new java.util.ArrayList<>();
        for (int i = 0; i < 6; i++) {
            Villager x = EntityType.VILLAGER.create(level);
            x.setVillagerData(x.getVillagerData().setProfession(i == 0 ? ModContent.MAYOR.get() : VillagerProfession.FARMER));
            x.moveTo(bell.getX() - 3 + i, bell.getY(), bell.getZ() - 1);
            x.setNoAi(true);
            level.addFreshEntity(x);
            people.add(x);
        }
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        player.setPos(bell.getX() + 0.5, bell.getY(), bell.getZ() + 3.5);
        ShopWorld world = ShopWorld.get(level);
        var step = new Object() { int n; int wait; String why = "start"; io.github.marcbalastegui.busybusiness.world.Woods.Wild w; net.minecraft.world.phys.Vec3 from; };
        helper.onEachTick(() -> {
            if (step.n == 99) return;
            try {
                player.setOnGround(true);
                if (step.wait++ == 1150) {
                    var e = step.w == null ? null : level.getEntity(java.util.UUID.fromString(step.w.id));
                    helper.fail("too long: they are at " + (e == null ? null : e.position()) + ", the player at " + player.position());
                }
                switch (step.n) {
                    case 0 -> {
                        step.why = "the village";
                        io.github.marcbalastegui.busybusiness.world.Analyst.follow(player, people.get(0).getUUID());
                        if (world.villages().get(bell) == null) return;
                        io.github.marcbalastegui.busybusiness.world.Neighbours.start(level, world.villages().get(bell));
                        // Past the meadow, on the lower ground.
                        BlockPos out = level.getHeightmapPos(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, bell.offset(100, 0, 0));
                        player.teleportTo(out.getX() + 0.5, out.getY(), out.getZ() + 0.5);
                        step.w = io.github.marcbalastegui.busybusiness.world.Woods.camp(level, world, player, false, false).orElseThrow();
                        step.why = "on the straw";
                        step.n = 1;
                    }
                    case 1 -> {
                        var e = level.getEntity(java.util.UUID.fromString(step.w.id));
                        if (e == null) return;
                        BlockPos at = BlockPos.of(step.w.at);
                        helper.assertTrue(level.getBlockState(at).is(ModContent.STRAW_BED.get()) && step.w.fire != 0
                                && level.getBlockState(BlockPos.of(step.w.fire)).is(Blocks.CAMPFIRE), "straw and a fire");
                        player.teleportTo(e.getX() + 2, at.getY(), e.getZ());
                        helper.assertTrue(io.github.marcbalastegui.busybusiness.world.Vagabonds.house(player, step.w.id) == 0, "not without a meal");
                        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(Items.BREAD, 2));
                        for (int i = 0; i < 2; i++) io.github.marcbalastegui.busybusiness.world.Woods.talk(level, player, e);
                        helper.assertTrue(step.w.meals == 1 && player.getMainHandItem().getCount() == 1, "one meal a day");
                        helper.assertTrue(io.github.marcbalastegui.busybusiness.world.Vagabonds.house(player, step.w.id) == 1, "they come");
                        helper.assertTrue(level.getBlockState(at).isAir(), "the straw is picked up");
                        var back = ShopWorld.load(world.save(new CompoundTag(), level.registryAccess()));
                        helper.assertTrue(player.getUUID().toString().equals(back.odd.woods.get(step.w.id).follows), "kept in the save");
                        step.from = e.position();
                        player.teleportTo(e.getX() + 14, e.getY(), e.getZ());
                        step.why = "walking";
                        step.n = 2;
                    }
                    case 2 -> {
                        var e = level.getEntity(java.util.UUID.fromString(step.w.id));
                        if (e == null || e.position().distanceTo(step.from) < 5) return;
                        player.teleportTo(e.getX() + 35, e.getY(), e.getZ());
                        step.why = "catching up";
                        step.n = 3;
                    }
                    case 3 -> {
                        var e = level.getEntity(java.util.UUID.fromString(step.w.id));
                        if (e == null || e.distanceTo(player) > 12) return;
                        // The camp may be far: by stages, or they lose the player and stay there.
                        if (player.getX() > bell.getX() + 110) {
                            BlockPos on = level.getHeightmapPos(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, BlockPos.containing(player.getX() - 30, 0, bell.getZ()));
                            player.teleportTo(on.getX() + 0.5, on.getY(), on.getZ() + 0.5);
                            return;
                        }
                        player.teleportTo(bell.getX() + 10.5, bell.getY(), bell.getZ() + 0.5);
                        step.why = "one of the village";
                        step.n = 4;
                    }
                    case 4 -> {
                        var v = world.villages().get(bell);
                        var id = java.util.UUID.fromString(step.w.id);
                        var x = v.life.vagrants().get(id);
                        if (x.isEmpty()) return;
                        helper.assertTrue(world.odd.woods.isEmpty() && x.get().meals() == 1, "with the meal counted");
                        helper.assertTrue(!v.life.vagrants().feed(v.life.today(), id), "fed today already");
                        // Somewhere to lie down may take a moment.
                        if (!world.odd.mats.containsKey(step.w.id) || level.getEntity(id) == null) return;
                        helper.assertTrue(!io.github.marcbalastegui.busybusiness.world.ShopService.villagersInView(level, bell).containsKey(id), "no neighbour yet");

                        // Nobody feeds the surly one, who takes it at night.
                        BlockPos out = level.getHeightmapPos(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, bell.offset(100, 0, 0));
                        player.teleportTo(out.getX() + 0.5, out.getY(), out.getZ() + 0.5);
                        level.setDayTime(18000);
                        step.w = io.github.marcbalastegui.busybusiness.world.Woods.camp(level, world, player, true, false).orElseThrow();
                        BlockPos at = BlockPos.of(step.w.at);
                        player.teleportTo(at.getX() + 2.5, at.getY(), at.getZ() + 0.5);
                        step.why = "the surly one";
                        step.n = 5;
                    }
                    case 5 -> {
                        if (player.getMainHandItem().is(Items.BREAD)) return;
                        helper.assertTrue(step.w.lastTook >= 0, "took the bread");
                        step.w.until = -1; // and one day they are gone
                        step.why = "gone";
                        step.n = 6;
                    }
                    case 6 -> {
                        if (!world.odd.woods.isEmpty()) return;
                        helper.assertTrue(level.getBlockState(BlockPos.of(step.w.at)).isAir(), "with their straw");
                        step.n = 99;
                        people.forEach(x -> x.discard());
                        for (int x = -4; x <= 12; x++) {
                            for (int z = -4; z <= 4; z++) level.setChunkForced((bell.getX() >> 4) + x, (bell.getZ() >> 4) + z, false);
                        }
                        world.forgetVillage(bell);
                        world.odd.mats.clear(); // the one who came: the world is kept between runs
                        helper.succeed();
                    }
                    default -> { }
                }
            } catch (RuntimeException e) {
                step.n = 99;
                helper.fail(step.why + ": " + e);
            }
        });
    }

    /** The backpack (DESIGN.md 6, paso 8): holds two rows, hides nothing, and fits in no sash or backpack. */
    @GameTest(template = "floor")
    public static void theBackpackHoldsAndHidesNothing(GameTestHelper helper) {
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        var inv = player.getInventory();
        inv.clearContent();
        int size = io.github.marcbalastegui.busybusiness.item.BackpackItem.SIZE;
        player.setItemSlot(net.minecraft.world.entity.EquipmentSlot.CHEST, new ItemStack(ModContent.BACKPACK.get()));
        inv.setItem(9, new ItemStack(Items.BREAD, 64));
        inv.setItem(10, new ItemStack(ModContent.LOCKPICK.get(), 3));
        inv.setItem(11, new ItemStack(ModContent.BACKPACK.get()));
        inv.setItem(12, new ItemStack(Items.SHULKER_BOX));
        io.github.marcbalastegui.busybusiness.item.BackpackItem.openCarried(player);
        var menu = player.containerMenu;
        helper.assertTrue(menu != player.inventoryMenu && menu.slots.size() == size + 36 && menu.stillValid(player), "open on the back");
        for (int i = 0; i < 4; i++) menu.clicked(size + i, 0, net.minecraft.world.inventory.ClickType.QUICK_MOVE, player);
        helper.assertTrue(inv.getItem(9).isEmpty() && inv.getItem(10).isEmpty(), "in they go");
        helper.assertTrue(!inv.getItem(11).isEmpty() && !inv.getItem(12).isEmpty(), "but no backpack or shulker box");
        player.closeContainer();

        // Taken off and held, it has the same inside, and cannot be moved while it is open.
        ItemStack pack = player.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.CHEST);
        player.setItemSlot(net.minecraft.world.entity.EquipmentSlot.CHEST, ItemStack.EMPTY);
        inv.setItem(11, ItemStack.EMPTY);
        inv.setItem(0, pack);
        io.github.marcbalastegui.busybusiness.item.BackpackItem.openCarried(player);
        menu = player.containerMenu;
        helper.assertTrue(menu.slots.get(0).getItem().is(Items.BREAD) && menu.slots.get(0).getItem().getCount() == 64, "the bread is there");
        menu.clicked(size + 27, 0, net.minecraft.world.inventory.ClickType.PICKUP, player);
        menu.clicked(1, 0, net.minecraft.world.inventory.ClickType.SWAP, player);
        helper.assertTrue(inv.getItem(0) == pack && menu.getCarried().isEmpty(), "it stays where it is");
        player.closeContainer();

        // Not in the sash, or all it holds would be safe in the cells.
        inv.setItem(1, new ItemStack(ModContent.LINED_SASH.get()));
        inv.selected = 1;
        inv.getItem(1).use(player.level(), player, net.minecraft.world.InteractionHand.MAIN_HAND);
        menu = player.containerMenu;
        menu.clicked(3 + 27, 0, net.minecraft.world.inventory.ClickType.QUICK_MOVE, player);
        helper.assertTrue(inv.getItem(0) == pack && menu != player.inventoryMenu, "not in the sash");
        player.closeContainer();

        // Searched like any pocket.
        helper.assertTrue(io.github.marcbalastegui.busybusiness.world.Contraband.seize(player), "the lockpicks are found");
        var left = pack.getOrDefault(net.minecraft.core.component.DataComponents.CONTAINER,
                net.minecraft.world.item.component.ItemContainerContents.EMPTY).nonEmptyStream().toList();
        helper.assertTrue(left.size() == 1 && left.get(0).is(Items.BREAD), "and only them: " + left);
        helper.succeed();
    }

    /**
     * The odd characters (DESIGN.md 6, paso 8): the fake seal makes another store pay; a neighbour who loses
     * everything sleeps on straw, and fed and given a bed is one again; the gibberish man's errands come true; the
     * creepy man sees whoever breaks in, and his cellar can be reached.
     */
    @GameTest(template = "floor", batch = "busybusiness_odd", timeoutTicks = 900)
    public static void theOddCharactersLiveInTheVillage(GameTestHelper helper) {
        var level = helper.getLevel();
        var before = level.getDifficulty();
        level.getServer().setDifficulty(net.minecraft.world.Difficulty.NORMAL, true); // in peaceful there are no pillagers
        level.setDayTime(18000);
        BlockPos bell = meadow(level, 31600, 12600);
        for (int x = -4; x <= 4; x++) {
            for (int z = -4; z <= 4; z++) level.setChunkForced((bell.getX() >> 4) + x, (bell.getZ() >> 4) + z, true);
        }
        io.github.marcbalastegui.busybusiness.world.Market.automatic = false;
        io.github.marcbalastegui.busybusiness.world.Neighbours.automatic = false;
        List<Villager> people = new java.util.ArrayList<>();
        for (int i = 0; i < 14; i++) {
            Villager x = EntityType.VILLAGER.create(level);
            // Nobody surly, which goes by their id: some neighbour without a family has to take help below.
            while (io.github.marcbalastegui.busybusiness.core.life.Vagrants.surly(x.getUUID())) x.setUUID(java.util.UUID.randomUUID());
            x.setVillagerData(x.getVillagerData().setProfession(i == 0 ? ModContent.MAYOR.get()
                    : i < 9 ? VillagerProfession.FARMER : VillagerProfession.NITWIT));
            x.moveTo(bell.getX() - 6 + i, bell.getY(), bell.getZ() - 1);
            x.setNoAi(true);
            level.addFreshEntity(x);
            people.add(x);
        }
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        player.setPos(bell.getX() + 0.5, bell.getY(), bell.getZ() + 3.5);
        ShopWorld world = ShopWorld.get(level);
        var step = new Object() { int n; String why; java.util.UUID who; };
        helper.succeedWhen(() -> {
            if (step.why != null) throw new net.minecraft.gametest.framework.GameTestAssertException(step.why);
            if (step.n == 0) io.github.marcbalastegui.busybusiness.world.Analyst.follow(player, people.get(0).getUUID());
            var v = world.villages().get(bell);
            helper.assertTrue(v != null, "the village is known");
            try {
                if (step.n == 0) {
                    step.n = 1;
                    io.github.marcbalastegui.busybusiness.world.Neighbours.start(level, v);
                    // The seal.
                    var bread = BusyBusiness.CATALOG.goods().stream().filter(g -> people.stream()
                            .anyMatch(p -> io.github.marcbalastegui.busybusiness.world.Forgery.daily(v, p.getUUID(), g) > 0)
                            && v.life.stores().all().stream().anyMatch(s -> !s.isForSale() && s.shop().covers(g.sector())))
                            .findFirst().orElseThrow();
                    var store = v.life.stores().all().stream().filter(s -> !s.isForSale() && s.shop().covers(bread.sector()))
                            .findFirst().orElseThrow();
                    Villager maker = people.stream().filter(p -> io.github.marcbalastegui.busybusiness.world.Forgery
                            .daily(v, p.getUUID(), bread) > 0).findFirst().orElseThrow();
                    player.teleportTo(maker.getX(), maker.getY(), maker.getZ() + 1);
                    player.getInventory().clearContent();
                    player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(ModContent.FAKE_SEAL.get()));
                    helper.assertTrue(io.github.marcbalastegui.busybusiness.world.Forgery.sign(player, maker.getUUID().toString(),
                            store.id().toString(), bread.id()) == 1, "signed");
                    helper.assertTrue(v.life.justice().forged().size() == 1 && player.getMainHandItem().isEmpty(), "the seal is spent");

                    // Somebody loses everything.
                    step.who = io.github.marcbalastegui.busybusiness.world.Vagabonds.make(level, v, false).orElseThrow();
                    throw new net.minecraft.gametest.framework.GameTestAssertException("next step");
                }
                if (step.n == 1) {
                    var e = level.getEntity(step.who);
                    if (e == null || !e.getPersistentData().contains("busybusiness:odd")) {
                        helper.assertTrue(false, "the vagrant is not on the straw yet");
                    }
                    step.n = 2;
                    helper.assertTrue(level.getBlockState(BlockPos.of(world.odd.mats.get(step.who.toString())))
                            .is(ModContent.STRAW_BED.get()), "with a straw bed");
                    helper.assertTrue(((Villager) e).isSleeping(), "asleep on it at night");
                    helper.assertTrue(!io.github.marcbalastegui.busybusiness.world.ShopService.villagersInView(level, bell).containsKey(step.who), "and no neighbour");
                    int today = v.life.today();
                    for (int i = 0; i < 3; i++) helper.assertTrue(v.life.vagrants().feed(today + i, step.who), "fed");
                    v.life.setBeds(60);
                    player.teleportTo(e.getX(), e.getY(), e.getZ() + 1);
                    helper.assertTrue(io.github.marcbalastegui.busybusiness.world.Vagabonds.house(player, step.who.toString()) == 1, "housed");
                    var again = level.getEntity(step.who);
                    helper.assertTrue(again instanceof Villager && !again.getPersistentData().contains("busybusiness:odd")
                            && v.life.person(step.who).isPresent(), "a neighbour again: " + again);
                    helper.assertTrue(world.odd.mats.isEmpty(), "the straw is picked up");

                    // The gibberish man: the bell, and the buried chest.
                    io.github.marcbalastegui.busybusiness.world.Gibberish.give(level, world, v, player, io.github.marcbalastegui.busybusiness.world.Gibberish.Errand.BELL);
                    for (int i = 0; i < 3; i++) io.github.marcbalastegui.busybusiness.world.Gibberish.ring(level, player, bell);
                    helper.assertTrue(world.odd.missions.isEmpty(), "rung three times: done");
                    BlockPos chest = io.github.marcbalastegui.busybusiness.world.Gibberish.chest(level, world, v).orElseThrow();
                    helper.assertTrue(level.getBlockState(chest).is(Blocks.CHEST)
                            && level.getBlockState(chest.above()).isSolid() && level.getBlockState(chest.above(2)).isSolid(),
                            "buried: " + level.getBlockState(chest) + " under " + level.getBlockState(chest.above()));
                    io.github.marcbalastegui.busybusiness.world.Gibberish.give(level, world, v, player, io.github.marcbalastegui.busybusiness.world.Gibberish.Errand.DIG);
                    io.github.marcbalastegui.busybusiness.world.Gibberish.found(level, player, chest);
                    helper.assertTrue(world.odd.missions.isEmpty() && world.odd.chests.isEmpty(), "dug up");
                    helper.assertTrue(io.github.marcbalastegui.busybusiness.world.Gibberish.call(level, v, player, 100).isPresent(), "he calls");

                    // The creepy man, with his cells.
                    var door = io.github.marcbalastegui.busybusiness.world.CreepyMan.build(level, v);
                    helper.assertTrue(door.isPresent(), "his house goes up");
                    helper.assertTrue(level.getBlockState(door.get()).is(ModContent.REINFORCED_DOOR.get()), "with its door");
                    helper.assertTrue(level.getBlockState(door.get().above()).is(ModContent.REINFORCED_DOOR.get()), "both halves");
                    helper.assertTrue(!io.github.marcbalastegui.busybusiness.world.Keys.mayOpen(level, player, v, door.get()), "locked");
                    for (int y = -5; y <= -2; y++) {
                        helper.assertTrue(level.getBlockState(io.github.marcbalastegui.busybusiness.world.CreepyMan.spot(v, 5, y, 5)).is(Blocks.LADDER), "a ladder down " + y);
                    }
                    helper.assertTrue(level.getBlockState(io.github.marcbalastegui.busybusiness.world.CreepyMan.spot(v, 5, -1, 5)).is(Blocks.DARK_OAK_TRAPDOOR), "a trapdoor");
                    helper.assertTrue(level.getBlockState(io.github.marcbalastegui.busybusiness.world.CreepyMan.spot(v, 5, 0, 5)).is(Blocks.BROWN_CARPET), "under a carpet");
                    level.setDayTime(30000); // by day he looks out
                    BlockPos in = io.github.marcbalastegui.busybusiness.world.CreepyMan.spot(v, 4, 0, 2);
                    player.teleportTo(in.getX() + 0.5, in.getY(), in.getZ() + 0.5);
                    step.why = null;
                    throw new net.minecraft.gametest.framework.GameTestAssertException("next step");
                }
            } catch (net.minecraft.gametest.framework.GameTestAssertException ex) {
                if (step.n == 2 && !"next step".equals(ex.getMessage())) step.why = ex.getMessage(); // what is tried once is not hidden by the next try
                throw ex;
            } catch (RuntimeException ex) {
                step.why = ex.toString() + " at " + ex.getStackTrace()[0];
                throw ex;
            }
            BlockPos cell = io.github.marcbalastegui.busybusiness.world.CreepyMan.spot(v, 1, -5, 3);
            var him = level.getEntitiesOfClass(Villager.class, new net.minecraft.world.phys.AABB(cell).inflate(8),
                    x -> "creepy".equals(x.getPersistentData().getString("busybusiness:odd")));
            helper.assertTrue(him.size() == 1 && !him.get(0).isSleeping(), "he looks out of the window: " + him);
            var kept = level.getEntitiesOfClass(net.minecraft.world.entity.monster.Pillager.class, new net.minecraft.world.phys.AABB(cell).inflate(6), x -> true);
            helper.assertTrue(kept.size() == io.github.marcbalastegui.busybusiness.world.CreepyMan.CELLS && kept.stream().anyMatch(x -> x.blockPosition().equals(cell)), "one in each cell: " + kept);

            // All of it is saved and read back.
            var saved = ShopWorld.load(world.save(new net.minecraft.nbt.CompoundTag(), level.registryAccess()));
            helper.assertTrue(saved.odd.houses.size() == world.odd.houses.size()
                    && saved.villages().get(bell).town.isCreepy(cell)
                    && saved.villages().get(bell).life.justice().forged().size() == 1, "saved");
            him.get(0).discard();
            kept.forEach(net.minecraft.world.entity.Entity::discard);
            level.getServer().setDifficulty(before, true);
            people.forEach(net.minecraft.world.entity.Entity::discard);
            world.odd = new io.github.marcbalastegui.busybusiness.world.Oddfolk.State();
            world.crimes.remove(player.getUUID());
            world.forgetVillage(bell);
            for (int x = -4; x <= 4; x++) {
                for (int z = -4; z <= 4; z++) level.setChunkForced((bell.getX() >> 4) + x, (bell.getZ() >> 4) + z, false);
            }
        });
    }

    /**
     * The creepy man (Marc, 31 Dec): he comes out for a band of pillagers with an axe in each hand and goes back when they are
     * dead; whoever gets into his house he goes for; and once he is dead, those in his cells can be let go.
     */
    @GameTest(template = "floor", batch = "busybusiness_creepy", timeoutTicks = 5000)
    public static void theCreepyManGoesForPillagersAndForWhoeverGetsIntoHisHouse(GameTestHelper helper) {
        var level = helper.getLevel();
        var before = level.getDifficulty();
        level.getServer().setDifficulty(net.minecraft.world.Difficulty.NORMAL, true); // in peaceful there are no pillagers
        level.setDayTime(3000);
        BlockPos bell = meadow(level, 43600, 12600);
        for (int x = -4; x <= 4; x++) {
            for (int z = -4; z <= 4; z++) level.setChunkForced((bell.getX() >> 4) + x, (bell.getZ() >> 4) + z, true);
        }
        io.github.marcbalastegui.busybusiness.world.Market.automatic = false;
        io.github.marcbalastegui.busybusiness.world.Neighbours.automatic = false;
        List<Villager> people = new java.util.ArrayList<>();
        for (int i = 0; i < 6; i++) {
            Villager x = EntityType.VILLAGER.create(level);
            x.setVillagerData(x.getVillagerData().setProfession(i == 0 ? ModContent.MAYOR.get() : VillagerProfession.FARMER));
            x.moveTo(bell.getX() - 3 + i, bell.getY(), bell.getZ() - 1);
            x.setNoAi(true);
            x.setInvulnerable(true);
            level.addFreshEntity(x);
            people.add(x);
        }
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        player.setPos(bell.getX() + 0.5, bell.getY(), bell.getZ() + 3.5);
        ShopWorld world = ShopWorld.get(level);
        var step = new Object() { int n; List<net.minecraft.world.entity.monster.AbstractIllager> band; java.util.UUID him; boolean opened, through; net.minecraft.world.entity.monster.Pillager egg; };
        helper.succeedWhen(() -> {
            var v = world.villages().get(bell);
            if (v == null) io.github.marcbalastegui.busybusiness.world.Analyst.follow(player, people.get(0).getUUID());
            helper.assertTrue(v != null, "the village is known");
            if (step.n == 0) {
                io.github.marcbalastegui.busybusiness.world.Neighbours.start(level, v);
                helper.assertTrue(io.github.marcbalastegui.busybusiness.world.CreepyMan.build(level, v).isPresent(), "his house");
                step.n = 1;
            }
            BlockPos cell = io.github.marcbalastegui.busybusiness.world.CreepyMan.spot(v, 1, -5, 3), window = io.github.marcbalastegui.busybusiness.world.CreepyMan.spot(v, 5, 0, 1);
            var house = world.odd.houses.get(String.valueOf(bell.asLong()));
            Villager him = step.him != null && level.getEntity(step.him) instanceof Villager x ? x : null;
            if (step.n == 1) {
                var there = level.getEntitiesOfClass(Villager.class, new net.minecraft.world.phys.AABB(window).inflate(4),
                        x -> "creepy".equals(x.getPersistentData().getString("busybusiness:odd")));
                helper.assertTrue(there.size() == 1, "he is at his window");
                step.him = there.get(0).getUUID();
                there.get(0).hurt(level.damageSources().generic(), 5);
                helper.assertTrue(there.get(0).getHealth() == there.get(0).getMaxHealth(), "nothing hurts him in there but a player");
                step.band = io.github.marcbalastegui.busybusiness.world.Assaults.start(level, v, 1);
                // In a house with its door shut: he has to open it, axes and all (Marc, 31 Dec).
                for (int x = 4; x <= 8; x++) for (int z = 4; z <= 8; z++) for (int y = 0; y <= 3; y++) {
                    boolean wall = x == 4 || x == 8 || z == 4 || z == 8 || y == 3;
                    level.setBlockAndUpdate(bell.offset(x, y, z), (wall ? Blocks.OAK_PLANKS : Blocks.AIR).defaultBlockState());
                }
                var door = Blocks.OAK_DOOR.defaultBlockState().setValue(net.minecraft.world.level.block.DoorBlock.FACING, net.minecraft.core.Direction.SOUTH);
                level.setBlock(bell.offset(6, 0, 4), door, 18);
                level.setBlock(bell.offset(6, 1, 4), door.setValue(net.minecraft.world.level.block.DoorBlock.HALF, net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER), 18);
                step.band.forEach(g -> {
                    g.setNoAi(true);
                    g.moveTo(bell.getX() + 6.5, bell.getY(), bell.getZ() + 7.5);
                });
                // And one on a roof, with no way up: he does not stay under it for ever (Marc, 1 Jan).
                for (BlockPos p : BlockPos.betweenClosed(bell.offset(-10, 9, 6), bell.offset(-8, 9, 8))) level.setBlockAndUpdate(p, Blocks.OAK_PLANKS.defaultBlockState());
                step.band.get(0).moveTo(bell.getX() - 8.5, bell.getY() + 10, bell.getZ() + 7.5);
                step.n = 2;
            }
            if (step.n == 2) {
                if (him != null && him.blockPosition().distManhattan(window) > 0 && !him.isNoAi()) {
                    helper.assertTrue(him.getMainHandItem().is(Items.IRON_AXE) && him.getOffhandItem().is(Items.IRON_AXE), "an axe in each hand");
                    step.n = 3;
                }
                helper.assertTrue(step.n == 3, "he comes out: " + him);
            }
            if (step.n == 3) {
                if (level.getBlockState(bell.offset(6, 0, 4)).getValue(net.minecraft.world.level.block.DoorBlock.OPEN)) step.opened = true;
                helper.assertTrue(him != null && him.isAlive(), "he fell");
                him.setHealth(him.getMaxHealth()); // what is tried here is not who wins
                helper.assertTrue(step.band.stream().noneMatch(g -> g.isAlive()), "he kills them all: "
                        + step.band.stream().map(g -> g.getHealth() + " at " + g.blockPosition().toShortString()).toList() + ", he at " + him.blockPosition().toShortString());
                helper.assertTrue(step.band.stream().allMatch(g -> g.getLastDamageSource() == null || g.getLastDamageSource().getEntity() == him), "and it is him");
                step.n = 4;
            }
            if (step.n == 4) {
                BlockPos own = io.github.marcbalastegui.busybusiness.world.CreepyMan.spot(v, 2, 0, 0);
                if (level.getBlockState(own).getValue(net.minecraft.world.level.block.DoorBlock.OPEN)) {
                    step.through = true;
                    helper.assertTrue(him.getMainHandItem().isEmpty() && him.getOffhandItem().isEmpty(), "the axes are out of sight");
                }
                helper.assertTrue(step.through, "he goes in by his door");
                helper.assertTrue(him.blockPosition().equals(window) && him.getMainHandItem().isEmpty() && him.isNoAi(), "and he goes home: " + him.blockPosition());
                helper.assertTrue(step.opened, "he opens the door himself, and is not pushed through it");
                helper.assertTrue(!level.getBlockState(bell.offset(6, 0, 4)).getValue(net.minecraft.world.level.block.DoorBlock.OPEN), "and shuts the door behind him");
                // One that nobody sent, as out of an egg: he comes out for it too, and goes back (Marc, 1 Jan).
                if (step.egg == null) {
                    step.egg = EntityType.PILLAGER.create(level);
                    step.egg.moveTo(bell.getX() - 4.5, bell.getY(), bell.getZ() - 5.5);
                    step.egg.setNoAi(true);
                    level.addFreshEntity(step.egg);
                }
                helper.assertTrue(!step.egg.isAlive(), "he goes for one of an egg");
                if (step.egg.getLastDamageSource() != null && step.egg.getLastDamageSource().getEntity() != him) throw new IllegalStateException("it was not him");
                io.github.marcbalastegui.busybusiness.world.Crimes.automatic = true;
                BlockPos in = io.github.marcbalastegui.busybusiness.world.CreepyMan.spot(v, 2, 0, 3);
                player.teleportTo(in.getX() + 0.5, in.getY(), in.getZ() + 0.5);
                step.n = 5;
            }
            if (step.n == 5) {
                player.setHealth(20);
                helper.assertTrue(him.isAggressive() && him.distanceTo(player) < 3 && !him.getMainHandItem().isEmpty(), "he goes for the player: he at " + him.blockPosition() + " asleep " + him.isSleeping() + ", they at " + player.blockPosition() + " " + player.gameMode.getGameModeForPlayer());
                // Down the ladder, and he follows.
                BlockPos down = io.github.marcbalastegui.busybusiness.world.CreepyMan.spot(v, 3, -5, 3);
                player.teleportTo(down.getX() + 0.5, down.getY(), down.getZ() + 0.5);
                step.n = 6;
            }
            if (step.n == 6) {
                player.setHealth(20);
                helper.assertTrue(him.getY() < window.getY() - 3 && him.distanceTo(player) < 4, "down to the cellar after him: " + him.blockPosition());
                him.hurt(level.damageSources().playerAttack(player), 1000);
                helper.assertTrue(house.solved && !him.isAlive(), "he dies");
                helper.assertTrue(io.github.marcbalastegui.busybusiness.world.Keys.mayOpen(level, player, v, io.github.marcbalastegui.busybusiness.world.CreepyMan.spot(v, 2, 0, 0)), "and his door is nobody's");
                for (int left = 2; left >= 0; left--) {
                    var kept = level.getEntitiesOfClass(net.minecraft.world.entity.monster.Pillager.class, new net.minecraft.world.phys.AABB(cell).inflate(5),
                            x -> "captive".equals(x.getPersistentData().getString("busybusiness:odd")));
                    helper.assertTrue(kept.size() == left + 1, "in the cells: " + kept.size());
                    io.github.marcbalastegui.busybusiness.world.Oddfolk.onEntityInteract(new net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.EntityInteract(
                            player, net.minecraft.world.InteractionHand.MAIN_HAND, kept.get(left / 2)));
                    helper.assertTrue(house.captives == left, "one less: " + house.captives);
                }
                player.teleportTo(bell.getX() + 0.5, bell.getY(), bell.getZ() + 3.5);
                io.github.marcbalastegui.busybusiness.world.Crimes.automatic = false;
                helper.assertTrue(house.gratefulUntil >= ShopService.today(v) + 3 * io.github.marcbalastegui.busybusiness.world.CreepyMan.GRATEFUL_DAYS, "and the pillagers will not forget it");
                step.n = 7;
                helper.assertTrue(false, "a moment for them to run");
            }
            var running = level.getEntitiesOfClass(net.minecraft.world.entity.monster.Pillager.class, new net.minecraft.world.phys.AABB(bell).inflate(80),
                    x -> x.getPersistentData().contains("busybusiness:odd"));
            helper.assertTrue(running.isEmpty(), "they are gone: " + running.stream().map(x -> x.blockPosition().toShortString()).toList());
            helper.assertTrue(level.getEntitiesOfClass(Villager.class, new net.minecraft.world.phys.AABB(window).inflate(6),
                    x -> x.isAlive() && "creepy".equals(x.getPersistentData().getString("busybusiness:odd"))).isEmpty(), "and he does not come back");
            var saved = ShopWorld.load(world.save(new net.minecraft.nbt.CompoundTag(), level.registryAccess())).odd.houses.get(String.valueOf(bell.asLong()));
            helper.assertTrue(saved.solved && saved.captives == 0 && saved.cells, "saved");
            level.getServer().setDifficulty(before, true);
            people.forEach(net.minecraft.world.entity.Entity::discard);
            world.odd = new io.github.marcbalastegui.busybusiness.world.Oddfolk.State();
            world.crimes.remove(player.getUUID());
            world.forgetVillage(bell);
            for (int x = -4; x <= 4; x++) {
                for (int z = -4; z <= 4; z++) level.setChunkForced((bell.getX() >> 4) + x, (bell.getZ() >> 4) + z, false);
            }
        });
    }

    /**
     * The fisheries (Marc, 31 Dec): one goes up on the shore with its people, its master sells only to who has the licence, and
     * the muleteer comes to the village with the load the afternoon before; robbed, he drops it and runs.
     */
    @GameTest(template = "floor", batch = "busybusiness_fishery", timeoutTicks = 1600)
    public static void theFisherySellsWithALicenceAndItsMuleteerCanBeRobbed(GameTestHelper helper) {
        var level = helper.getLevel();
        level.setDayTime(3000);
        BlockPos bell = meadow(level, 43600, 14600);
        for (int x = -5; x <= 5; x++) {
            for (int z = -5; z <= 5; z++) level.setChunkForced((bell.getX() >> 4) + x, (bell.getZ() >> 4) + z, true);
        }
        for (BlockPos p : BlockPos.betweenClosed(bell.offset(-28, -4, 32), bell.offset(28, -1, 55))) {
            level.setBlock(p, (p.getY() == bell.getY() - 1 ? Blocks.AIR : Blocks.WATER).defaultBlockState(), 2 | 16);
        }
        io.github.marcbalastegui.busybusiness.world.Market.automatic = false;
        io.github.marcbalastegui.busybusiness.world.Neighbours.automatic = false;
        List<Villager> people = new java.util.ArrayList<>();
        for (int i = 0; i < 7; i++) {
            Villager x = EntityType.VILLAGER.create(level);
            x.setVillagerData(x.getVillagerData().setProfession(i == 0 ? ModContent.CLERK.get() : i == 1 ? ModContent.BANKER.get() : VillagerProfession.FARMER));
            x.moveTo(bell.getX() - 3 + i, bell.getY(), bell.getZ() - 4);
            x.setNoAi(true);
            level.addFreshEntity(x);
            people.add(x);
        }
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        player.setPos(bell.getX() + 0.5, bell.getY(), bell.getZ() - 1.5);
        ShopWorld world = ShopWorld.get(level);
        String fresh = "minecraft:cod";
        var step = new Object() { int n, fish, had; boolean unhurt; io.github.marcbalastegui.busybusiness.world.Fisheries.Entry e; };
        helper.succeedWhen(() -> {
            var v = world.villages().get(bell);
            if (v == null) io.github.marcbalastegui.busybusiness.world.Analyst.follow(player, people.get(0).getUUID());
            helper.assertTrue(v != null, "the village is known");
            if (step.n == 0) {
                io.github.marcbalastegui.busybusiness.world.Neighbours.start(level, v);
                step.e = io.github.marcbalastegui.busybusiness.world.Fisheries.found(level, world, bell.offset(0, 0, 28), io.github.marcbalastegui.busybusiness.core.region.Fishery.Size.LARGE);
                helper.assertTrue(io.github.marcbalastegui.busybusiness.world.Fisheries.build(level, world, step.e, bell.getY() - 1), "it finds the shore");
                step.e.fishery.liveUntil(world.region, BusyBusiness.CATALOG, step.e.fishery.date() + 8);
                io.github.marcbalastegui.busybusiness.world.Fisheries.stand(level, step.e);
                io.github.marcbalastegui.busybusiness.world.Fisheries.stand(level, step.e); // and nobody twice
                var there = level.getEntitiesOfClass(Villager.class, new net.minecraft.world.phys.AABB(step.e.origin).inflate(30),
                        x -> "fishery".equals(x.getPersistentData().getString("busybusiness:odd")));
                helper.assertTrue(there.size() == 1 + step.e.fishery.hands(), "the master and his people: " + there.size());
                helper.assertTrue(level.getBlockState(step.e.at(15, -1, 6)).is(Blocks.SPRUCE_PLANKS), "the jetty");
                player.getInventory().add(new ItemStack(Items.EMERALD, 64));
                player.setPos(step.e.at(3, 0, 0).getX() + 0.5, bell.getY(), step.e.at(3, 0, 0).getZ() + 0.5);
                int stock = step.e.fishery.stock(fresh);
                helper.assertTrue(stock >= 16, "fish in the casks: " + stock);
                helper.assertTrue(io.github.marcbalastegui.busybusiness.world.Fisheries.buy(player, step.e.fishery.id(), fresh, 16) == 0, "not without a licence");
                var reg = AgencyService.register(level, people.get(0), player.getUUID(), name("Mar"), "food");
                helper.assertTrue(reg.ok(), reg.message().getString());
                helper.assertTrue(io.github.marcbalastegui.busybusiness.world.Fisheries.buy(player, step.e.fishery.id(), fresh, 16) == 0, "a company is not enough");
                helper.assertTrue(BankService.openAccount(level, people.get(1), player).ok(), "account");
                var add = AgencyService.addSector(level, people.get(0), player.getUUID(), "fishery");
                helper.assertTrue(add.ok(), add.message().getString());
                int had = player.getInventory().countItem(Items.EMERALD);
                helper.assertTrue(io.github.marcbalastegui.busybusiness.world.Fisheries.buy(player, step.e.fishery.id(), fresh, 16) == 1, "now he sells");
                helper.assertTrue(io.github.marcbalastegui.busybusiness.world.Fisheries.buy(player, step.e.fishery.id(), fresh, 7) == 0, "not any number typed by hand");
                int paid = had - player.getInventory().countItem(Items.EMERALD);
                helper.assertTrue(player.getInventory().countItem(Items.COD) == 16 && step.e.fishery.stock(fresh) == stock - 16, "the fish changes hands");
                helper.assertTrue(paid > 0 && paid < 16 * 0.4, "cheaper than in the shops: " + paid);
                // Stealing (Marc, 1 Jan): behind everybody's back it costs nothing; before their eyes it is a crime, and he sells no more.
                String salt = io.github.marcbalastegui.busybusiness.core.econ.DefaultCatalog.SALT_FISH;
                int salted = step.e.fishery.stock(salt), rich = player.getInventory().countItem(Items.EMERALD);
                BlockPos hidden = step.e.at(15, 0, -11), other = step.e.at(14, 0, -11);
                io.github.marcbalastegui.busybusiness.world.Crimes.automatic = true;
                there.forEach(x -> x.moveTo(x.getX(), x.getY() + 60, x.getZ()));
                player.setPos(step.e.at(15, 0, -10).getX() + 0.5, bell.getY(), step.e.at(15, 0, -10).getZ() + 0.5);
                helper.assertTrue(io.github.marcbalastegui.busybusiness.world.Fisheries.steal(player, hidden) == 4, "an armful");
                helper.assertTrue(io.github.marcbalastegui.busybusiness.world.Fisheries.steal(player, hidden) == 0, "not before the lid is down");
                helper.assertTrue(player.getInventory().countItem(ModContent.SALT_COD.get()) == 4 && step.e.fishery.stock(salt) == salted - 4, "out of what they have");
                helper.assertTrue(player.getInventory().countItem(Items.EMERALD) == rich && !world.crimes.containsKey(player.getUUID()), "nobody saw it");
                helper.assertTrue(io.github.marcbalastegui.busybusiness.world.Fisheries.buy(player, step.e.fishery.id(), fresh, 16) == 1, "and he still sells");
                rich = player.getInventory().countItem(Items.EMERALD);
                there.get(0).moveTo(player.getX() + 1.5, player.getY(), player.getZ());
                helper.assertTrue(io.github.marcbalastegui.busybusiness.world.Fisheries.steal(player, other) == 4, "another");
                io.github.marcbalastegui.busybusiness.world.Crimes.automatic = false;
                helper.assertTrue(player.getInventory().countItem(Items.EMERALD) < rich || world.crimes.containsKey(player.getUUID()), "seen: fined, or wanted");
                helper.assertTrue(io.github.marcbalastegui.busybusiness.world.Fisheries.buy(player, step.e.fishery.id(), fresh, 16) == 0, "nothing for thieves");
                there.forEach(net.minecraft.world.entity.Entity::discard);
                player.getInventory().add(new ItemStack(Items.EMERALD, 64));
                player.setPos(bell.getX() + 0.5, bell.getY(), bell.getZ() - 1.5);
                world.region.join(String.valueOf(bell.asLong()), "Puerto", bell.getX(), bell.getZ(), v.life); // the tests have the region off
                world.region.sendFish(String.valueOf(bell.asLong()), new io.github.marcbalastegui.busybusiness.core.region.Region.FishLoad(
                        world.dateOf(level.getDayTime() / 24000L) + 1, step.e.fishery.id(), 12, 40));
                level.setDayTime(level.getDayTime() / 24000 * 24000 + 7000);
                step.n = 1;
            }
            var men = level.getEntitiesOfClass(Villager.class, new net.minecraft.world.phys.AABB(bell).inflate(80),
                    x -> x.isAlive() && "muleteer".equals(x.getPersistentData().getString("busybusiness:odd")));
            if (step.n == 1) {
                helper.assertTrue(men.size() == 1, "he comes down the road: " + men.size());
                helper.assertTrue(men.get(0).blockPosition().closerThan(bell, 10) && men.get(0).isNoAi(), "as far as the square: " + men.get(0).blockPosition().toShortString());
                var mules = level.getEntitiesOfClass(net.minecraft.world.entity.animal.horse.Mule.class, new net.minecraft.world.phys.AABB(men.get(0).blockPosition()).inflate(8));
                helper.assertTrue(mules.size() == 1 && mules.get(0).hasChest(), "with his mule: " + mules.size() + ", he at " + men.get(0).blockPosition().toShortString() + ", mules " + level.getEntitiesOfClass(net.minecraft.world.entity.animal.horse.Mule.class, new net.minecraft.world.phys.AABB(bell).inflate(80)).stream().map(m -> m.blockPosition().toShortString()).toList());
                io.github.marcbalastegui.busybusiness.world.Crimes.automatic = true;
                step.had = player.getInventory().countItem(Items.EMERALD);
                mules.get(0).hurt(level.damageSources().playerAttack(player), 4);
                men.get(0).hurt(level.damageSources().playerAttack(player), 4); // twice is no more fish
                io.github.marcbalastegui.busybusiness.world.Crimes.automatic = false;
                step.unhurt = (men.get(0).getHealth() == men.get(0).getMaxHealth());
                step.fish = level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new net.minecraft.world.phys.AABB(bell).inflate(20)).stream()
                        .filter(x -> x.getItem().is(Items.COD) || x.getItem().is(ModContent.SALT_COD.get())).mapToInt(x -> x.getItem().getCount()).sum();
                step.n = 2;
            }
            helper.assertTrue(step.unhurt, "he is not hurt");
            helper.assertTrue(step.fish == 52, "all he carried: " + step.fish);
            helper.assertTrue(world.region.fishComing(String.valueOf(bell.asLong())).isEmpty(), "and none is left for the shops");
            helper.assertTrue(step.e.fishery.nextTrip() >= step.e.fishery.date() + 7, "they do not come for a while");
            helper.assertTrue(player.getInventory().countItem(Items.EMERALD) < step.had || world.crimes.containsKey(player.getUUID()), "it is a crime: fined on the spot, or wanted");
            helper.assertTrue(men.isEmpty(), "he runs off and does not come back: " + men.size());
            var saved = ShopWorld.load(world.save(new net.minecraft.nbt.CompoundTag(), level.registryAccess())).fisheries.get(step.e.fishery.id());
            helper.assertTrue(saved.origin.equals(step.e.origin) && saved.sea == step.e.sea && saved.fishery.snapshot().equals(step.e.fishery.snapshot()), "saved");
            level.getEntitiesOfClass(net.minecraft.world.entity.Entity.class, new net.minecraft.world.phys.AABB(bell).inflate(80), x -> !(x instanceof ServerPlayer)).forEach(net.minecraft.world.entity.Entity::discard);
            world.fisheries.remove(step.e.fishery.id());
            world.region.forget(String.valueOf(bell.asLong()));
            world.crimes.remove(player.getUUID());
            world.forgetVillage(bell);
            for (int x = -5; x <= 5; x++) {
                for (int z = -5; z <= 5; z++) level.setChunkForced((bell.getX() >> 4) + x, (bell.getZ() >> 4) + z, false);
            }
        });
    }

    /** Marc, 1 Jan: the lumps of sand of the worst storms. They hurt but do not kill, most go by, and a wall stops them. */
    @GameTest(template = "floor", batch = "busybusiness_gust", timeoutTicks = 600)
    public static void aGustOfSandHurtsGoesByOrBreaksOnAWall(GameTestHelper helper) {
        var level = helper.getLevel();
        BlockPos at = meadow(level, 47600, 14600);
        for (int x = -3; x <= 3; x++) for (int z = -3; z <= 3; z++) level.setChunkForced((at.getX() >> 4) + x, (at.getZ() >> 4) + z, true);
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        var step = new Object() { int n; io.github.marcbalastegui.busybusiness.world.SandGust gust; };
        helper.succeedWhen(() -> {
            if (step.gust != null) helper.assertTrue(step.gust.isRemoved(), "on its way");
            player.invulnerableTime = 0;
            switch (step.n) {
                case 0 -> { // it goes by
                    player.setPos(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
                    player.setHealth(20);
                    step.gust = io.github.marcbalastegui.busybusiness.world.SandGust.at(level, player, 1.8);
                }
                case 1 -> {
                    if (player.getHealth() != 20) throw new IllegalStateException("one that goes by hurts");
                    step.gust = io.github.marcbalastegui.busybusiness.world.SandGust.at(level, player, 0);
                }
                case 2 -> {
                    if (player.getHealth() != 18) throw new IllegalStateException("a heart: " + player.getHealth());
                    player.setHealth(1.5f);
                    step.gust = io.github.marcbalastegui.busybusiness.world.SandGust.at(level, player, 0);
                }
                case 3 -> {
                    if (player.getHealth() != 1) throw new IllegalStateException("it never kills: " + player.getHealth());
                    player.setHealth(20);
                    for (int i = -4; i <= 4; i++) for (int y = -1; y <= 4; y++) for (int w = 0; w < 2; w++) {
                        level.setBlockAndUpdate(BlockPos.containing(at.getX() + 0.5 - 0.8 * (4 + w) - 0.6 * i, at.getY() + y, at.getZ() + 0.5 - 0.6 * (4 + w) + 0.8 * i), Blocks.SANDSTONE.defaultBlockState());
                    }
                    step.gust = io.github.marcbalastegui.busybusiness.world.SandGust.at(level, player, 0);
                }
                default -> {
                    if (player.getHealth() != 20) throw new IllegalStateException("through the wall");
                    for (int x = -3; x <= 3; x++) for (int z = -3; z <= 3; z++) level.setChunkForced((at.getX() >> 4) + x, (at.getZ() >> 4) + z, false);
                    return;
                }
            }
            step.n++;
            helper.fail("the next one");
        });
    }

    /** Marc, 1 Jan: the fishermen stood like statues. They take the catch to the casks, which open, and go back to their place. */
    @GameTest(template = "floor", batch = "busybusiness_fishermen", timeoutTicks = 6000)
    public static void theFishermenTakeTheFishToTheCasksAndGoBack(GameTestHelper helper) {
        var level = helper.getLevel();
        BlockPos bell = meadow(level, 46600, 14600);
        for (int x = -4; x <= 4; x++) for (int z = -1; z <= 5; z++) level.setChunkForced((bell.getX() >> 4) + x, (bell.getZ() >> 4) + z, true);
        for (BlockPos p : BlockPos.betweenClosed(bell.offset(-28, -4, 32), bell.offset(28, -1, 55))) {
            level.setBlock(p, (p.getY() == bell.getY() - 1 ? Blocks.AIR : Blocks.WATER).defaultBlockState(), 2 | 16);
        }
        ShopWorld world = ShopWorld.get(level);
        var e = io.github.marcbalastegui.busybusiness.world.Fisheries.found(level, world, bell.offset(0, 0, 28), io.github.marcbalastegui.busybusiness.core.region.Fishery.Size.LARGE);
        helper.assertTrue(io.github.marcbalastegui.busybusiness.world.Fisheries.build(level, world, e, bell.getY() - 1), "it finds the shore");
        io.github.marcbalastegui.busybusiness.world.Fisheries.stand(level, e);
        java.util.Map<java.util.UUID, BlockPos> spots = new java.util.HashMap<>();
        java.util.Set<java.util.UUID> went = new java.util.HashSet<>(), back = new java.util.HashSet<>();
        boolean[] open = {false};
        // What they are seen to do, and how long the master goes about and talks; to nobody, never.
        java.util.Set<io.github.marcbalastegui.busybusiness.world.Gesture> seen = java.util.EnumSet.noneOf(io.github.marcbalastegui.busybusiness.world.Gesture.class);
        java.util.Set<BlockPos> walked = new java.util.HashSet<>();
        int[] talks = {0, 0};
        helper.onEachTick(() -> {
            if (spots.isEmpty()) for (Villager x : fishermen(level, e)) spots.put(x.getUUID(), x.blockPosition());
            for (Villager x : fishermen(level, e)) {
                BlockPos spot = spots.get(x.getUUID());
                var does = io.github.marcbalastegui.busybusiness.world.Gestures.of(x);
                does.ifPresent(seen::add);
                if (x.getPersistentData().getBoolean("busybusiness:odd_master")) {
                    walked.add(x.blockPosition());
                    if (does.filter(g -> g == io.github.marcbalastegui.busybusiness.world.Gesture.TALK).isPresent()) {
                        talks[0]++;
                        if (fishermen(level, e).stream().noneMatch(y -> y != x && y.distanceTo(x) < 7)) talks[1]++;
                    }
                    continue;
                }
                if (spot == null) continue;
                if (!x.blockPosition().closerThan(spot, 3)) went.add(x.getUUID());
                else if (went.contains(x.getUUID()) && x.isNoAi() && x.blockPosition().equals(spot)) back.add(x.getUUID());
            }
            for (int a = 14; a <= 16; a++) open[0] |= level.getBlockState(e.at(a, 0, -11)).getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.OPEN);
            if (level.getGameTime() % 100 == 0) io.github.marcbalastegui.busybusiness.world.Fisheries.stand(level, e); // nobody is taken away on the road
        });
        helper.succeedWhen(() -> {
            helper.assertTrue(spots.size() == 1 + e.fishery.hands() && fishermen(level, e).size() == spots.size(), "all there: " + fishermen(level, e).size() + " of " + spots.size());
            helper.assertTrue(went.size() >= 8 && back.size() >= 8, "they go and come back: " + went.size() + ", " + back.size());
            helper.assertTrue(open[0], "a cask is opened");
            for (var g : new io.github.marcbalastegui.busybusiness.world.Gesture[] {io.github.marcbalastegui.busybusiness.world.Gesture.CAST, io.github.marcbalastegui.busybusiness.world.Gesture.FISH,
                    io.github.marcbalastegui.busybusiness.world.Gesture.REEL, io.github.marcbalastegui.busybusiness.world.Gesture.STOW,
                    io.github.marcbalastegui.busybusiness.world.Gesture.EMPTY, io.github.marcbalastegui.busybusiness.world.Gesture.CARRY}) helper.assertTrue(seen.contains(g), "nobody does " + g);
            helper.assertTrue(walked.size() > 15 && talks[0] > 0, "the master goes about and talks: " + walked.size() + ", " + talks[0]);
            helper.assertTrue(fishermen(level, e).stream().allMatch(x -> x.getVillagerData().getProfession() == net.minecraft.world.entity.npc.VillagerProfession.FISHERMAN), "all keep their clothes");
            helper.assertTrue(talks[1] == 0, "he never talks to nobody: " + talks[1]);
            fishermen(level, e).forEach(net.minecraft.world.entity.Entity::discard);
            world.fisheries.remove(e.fishery.id());
            for (int x = -4; x <= 4; x++) for (int z = -1; z <= 5; z++) level.setChunkForced((bell.getX() >> 4) + x, (bell.getZ() >> 4) + z, false);
        });
    }

    private static List<Villager> fishermen(net.minecraft.server.level.ServerLevel level, io.github.marcbalastegui.busybusiness.world.Fisheries.Entry e) {
        return level.getEntitiesOfClass(Villager.class, new net.minecraft.world.phys.AABB(e.origin).inflate(50), x -> x.isAlive() && "fishery".equals(x.getPersistentData().getString("busybusiness:odd")));
    }

    /** The nomad camps near the player and, being a friend, sets off towards a place. */
    @GameTest(template = "floor", batch = "busybusiness_nomad", timeoutTicks = 900)
    public static void theNomadLeadsAFriendOnFoot(GameTestHelper helper) {
        var level = helper.getLevel();
        level.setDayTime(1000);
        BlockPos centre = meadow(level, 35600, 12600);
        for (int x = -5; x <= 5; x++) {
            for (int z = -5; z <= 5; z++) level.setChunkForced((centre.getX() >> 4) + x, (centre.getZ() >> 4) + z, true);
        }
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.setPos(centre.getX() + 0.5, centre.getY(), centre.getZ() + 0.5);
        ShopWorld world = ShopWorld.get(level);
        var step = new Object() { int n; BlockPos from; };
        helper.succeedWhen(() -> {
            if (step.n == 0) {
                step.from = io.github.marcbalastegui.busybusiness.world.Nomads.camp(level, world, player).orElse(null);
                helper.assertTrue(step.from != null, "he finds where to camp");
                step.n = 1;
            }
            var n = world.odd.nomad;
            helper.assertTrue(n != null, "he is here");
            if (step.n == 1) {
                helper.assertTrue(n.roll != 0 && n.fire != 0, "camped: " + n.roll + " " + n.fire);
                player.teleportTo(step.from.getX(), step.from.getY(), step.from.getZ());
                helper.assertTrue(io.github.marcbalastegui.busybusiness.world.Nomads.go(player, "village") == 0, "not for a stranger");
                world.odd.friends.put(player.getUUID().toString(), io.github.marcbalastegui.busybusiness.world.Nomads.FRIEND);
                n.leads = player.getUUID().toString();
                n.toX = step.from.getX() + 45;
                n.toZ = step.from.getZ();
                n.what = "ruin";
                n.place = "";
                step.n = 2;
            }
            if (n.leads != null) { // the player keeps up with him
                BlockPos at = BlockPos.of(n.at);
                player.teleportTo(at.getX(), at.getY(), at.getZ());
            }
            helper.assertTrue(n.leads == null, "on the way, at " + BlockPos.of(n.at).toShortString());
            helper.assertTrue(BlockPos.of(n.at).getX() > step.from.getX() + 8, "he walked");
            helper.assertTrue(player.getInventory().countItem(ModContent.BEDROLL_ITEM.get()) == 1, "and gave his roll");
            level.getEntitiesOfClass(Villager.class, new net.minecraft.world.phys.AABB(centre).inflate(120),
                    x -> x.getPersistentData().contains("busybusiness:odd")).forEach(net.minecraft.world.entity.Entity::discard);
            world.odd = new io.github.marcbalastegui.busybusiness.world.Oddfolk.State();
            for (int x = -5; x <= 5; x++) {
                for (int z = -5; z <= 5; z++) level.setChunkForced((centre.getX() >> 4) + x, (centre.getZ() >> 4) + z, false);
            }
        });
    }

    /**
     * The temple (DESIGN.md 6, paso 8): a town of sixteen grown-ups raises one with the town hall; the priest stands
     * before the altar and marries the player to a villager who thinks very well of them.
     */
    @GameTest(template = "floor", batch = "busybusiness_temple", timeoutTicks = 400)
    public static void aTownRaisesATempleAndThePriestMarriesThePlayer(GameTestHelper helper) {
        var level = helper.getLevel();
        level.setDayTime(6000);
        BlockPos bell = meadow(level, -19600, -8600);
        for (int x = -4; x <= 4; x++) {
            for (int z = -4; z <= 4; z++) level.setChunkForced((bell.getX() >> 4) + x, (bell.getZ() >> 4) + z, true);
        }
        io.github.marcbalastegui.busybusiness.world.Market.automatic = false;
        io.github.marcbalastegui.busybusiness.world.Neighbours.automatic = false;
        List<Villager> people = new java.util.ArrayList<>();
        for (int i = 0; i < 17; i++) {
            Villager x = EntityType.VILLAGER.create(level);
            x.setVillagerData(x.getVillagerData().setProfession(i == 0 ? ModContent.MAYOR.get() : VillagerProfession.NITWIT));
            x.moveTo(bell.getX() - 8 + i, bell.getY(), bell.getZ() - 3);
            x.setNoAi(true);
            level.addFreshEntity(x);
            people.add(x);
        }
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.setPos(bell.getX() + 0.5, bell.getY(), bell.getZ() + 3.5);
        player.getInventory().add(new net.minecraft.world.item.ItemStack(Items.EMERALD, 10));
        ShopWorld world = ShopWorld.get(level);
        var step = new Object() { int n; int wed; java.util.UUID bride; };
        helper.succeedWhen(() -> {
            var v = world.villages().get(bell);
            if (v == null) io.github.marcbalastegui.busybusiness.world.Analyst.follow(player, people.get(0).getUUID());
            helper.assertTrue(v != null, "the village is known");
            if (step.n == 0) {
                io.github.marcbalastegui.busybusiness.world.Neighbours.start(level, v);
                step.n = 1;
            }
            helper.assertTrue(v.life.size() != io.github.marcbalastegui.busybusiness.core.life.VillageLife.Size.VILLAGE,
                    "a town: " + v.life.adults());
            if (step.n == 1) {
                var built = io.github.marcbalastegui.busybusiness.world.Town.build(level, v);
                helper.assertTrue(built.contains("temple"), "the temple goes up: " + built);
                step.n = 2;
            }
            var priest = io.github.marcbalastegui.busybusiness.world.Temple.priestOf(level, v)
                    .orElseGet(() -> io.github.marcbalastegui.busybusiness.world.Temple.stand(level, v));
            helper.assertTrue(level.getBlockState(v.town.priestSpot().relative(net.minecraft.core.Direction.UP, 0)).isAir(),
                    "room for him");
            if (step.n == 2) {
                v.life.people().forEach(p -> v.life.standing().touch(player.getUUID(), p.id(), 80));
                var suitors = v.life.suitors(player.getUUID());
                helper.assertTrue(!suitors.isEmpty(), "someone would marry them");
                player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
                player.teleportTo(priest.getX() + 1, priest.getY(), priest.getZ());
                step.bride = suitors.get(0);
                step.wed = io.github.marcbalastegui.busybusiness.world.Temple.wed(player, bell.asLong(), step.bride);
                step.n = 3;
            }
            helper.assertTrue(step.wed == 1, "married");
            helper.assertTrue(io.github.marcbalastegui.busybusiness.world.Temple.listeners(level, v).contains(player),
                    "whoever is at the altar hears the choir");
            player.teleportTo(bell.getX() + 0.5, bell.getY(), bell.getZ() + 3.5);
            helper.assertTrue(!io.github.marcbalastegui.busybusiness.world.Temple.listeners(level, v).contains(player),
                    "and out by the bell they do not");
            helper.assertTrue(v.life.spouseOf(player.getUUID()).orElseThrow().equals(step.bride), "to them");
            helper.assertTrue(player.getInventory().countItem(Items.EMERALD) == 5,
                    "five emeralds to the temple: " + player.getInventory().countItem(Items.EMERALD));
            people.forEach(net.minecraft.world.entity.Entity::discard);
            priest.discard();
        });
    }

    /**
     * What the priest does with the village (DESIGN.md 6, "VIDA"): a sermon to those in the pews; whoever died last night
     * has no stone until they are buried, with the neighbours behind the coffin; and a procession to the fire.
     */
    @GameTest(template = "floor", batch = "busybusiness_rites", timeoutTicks = 9000)
    public static void thePriestPreachesBuriesTheDeadAndLeadsTheProcession(GameTestHelper helper) {
        var level = helper.getLevel();
        level.setDayTime(8500);
        BlockPos bell = meadow(level, 61600, 12600);
        for (int x = -5; x <= 5; x++) {
            for (int z = -5; z <= 5; z++) level.setChunkForced((bell.getX() >> 4) + x, (bell.getZ() >> 4) + z, true);
        }
        io.github.marcbalastegui.busybusiness.world.Market.automatic = false;
        io.github.marcbalastegui.busybusiness.world.Neighbours.automatic = false;
        io.github.marcbalastegui.busybusiness.world.Neighbours.peopleChange = false;
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.setPos(bell.getX() + 0.5, bell.getY(), bell.getZ() + 3.5);
        List<Villager> people = new java.util.ArrayList<>();
        for (int i = 0; i < 20; i++) {
            Villager x = EntityType.VILLAGER.create(level);
            x.setVillagerData(x.getVillagerData().setProfession(i == 0 ? ModContent.MAYOR.get() : VillagerProfession.NITWIT));
            x.moveTo(bell.getX() - 8 + i * 0.8, bell.getY(), bell.getZ() - 3);
            level.addFreshEntity(x);
            people.add(x);
        }
        ShopWorld world = ShopWorld.get(level);
        var step = new Object() { final java.util.Set<java.util.UUID> guests = new java.util.HashSet<>(); int n, most, came, steps, same; boolean carried, up; double near = 9, far; net.minecraft.world.phys.Vec3 altar; };
        helper.onEachTick(() -> {
            if (step.n == 0) io.github.marcbalastegui.busybusiness.world.Analyst.follow(player, people.get(0).getUUID());
            var v = world.villages().get(bell);
            if (v == null) return;
            var stage = io.github.marcbalastegui.busybusiness.world.Rites.stage(bell).orElse(null);
            var kind = io.github.marcbalastegui.busybusiness.world.Rites.now(bell).orElse(null);
            java.util.function.Supplier<Villager> him = () -> io.github.marcbalastegui.busybusiness.world.Temple.priestOf(level, v).orElseThrow();
            var in = io.github.marcbalastegui.busybusiness.world.Rites.people(bell);
            long praying = people.stream().filter(x -> in.contains(x.getUUID()) && io.github.marcbalastegui.busybusiness.world.Gestures.of(x)
                    .filter(g -> g == io.github.marcbalastegui.busybusiness.world.Gesture.PRAY).isPresent()).count();
            step.most = Math.max(step.most, (int) praying);
            if (step.n == 0) {
                io.github.marcbalastegui.busybusiness.world.Neighbours.start(level, v);
                var built = io.github.marcbalastegui.busybusiness.world.Town.build(level, v);
                helper.assertTrue(built.contains("temple") && built.contains("cemetery"), "the temple and the cemetery go up: " + built);
                io.github.marcbalastegui.busybusiness.world.Temple.stand(level, v);
                step.altar = net.minecraft.world.phys.Vec3.atBottomCenterOf(v.town.priestSpot());
                step.n = -1;
            } else if (step.n == -1) { // once those there are known
                if (level.getGameTime() % 20 == 0 && io.github.marcbalastegui.busybusiness.world.Rites.force(level, v, io.github.marcbalastegui.busybusiness.world.Rites.Kind.SERMON)) step.n = 1;
            } else if (step.n == 1) {
                if (level.getDayTime() > 11000) level.setDayTime(8500);
                if (kind != null) return;
                helper.assertTrue(step.most >= 6, "they pray in the pews: " + step.most);
                helper.assertTrue(people.stream().noneMatch(Villager::isNoAi), "and go about their own again");
                // Somebody dies in the night.
                var one = v.life.people().stream().filter(p -> !p.isChild()).findFirst().orElseThrow();
                level.setDayTime(3000);
                try {
                    var graves = v.life.getClass().getDeclaredField("graves");
                    graves.setAccessible(true);
                    int today = v.life.calendarDay(io.github.marcbalastegui.busybusiness.world.ShopService.today(v));
                    @SuppressWarnings("unchecked") var list = (List<io.github.marcbalastegui.busybusiness.core.town.Grave>) graves.get(v.life);
                    io.github.marcbalastegui.busybusiness.world.Town.graves(level, v);
                    // Whoever is killed has a grave too, but no burial before the next morning.
                    var victim = people.stream().filter(x -> x.getVillagerData().getProfession() == VillagerProfession.NITWIT && !x.getUUID().equals(one.id())
                            && v.life.person(x.getUUID()).isPresent()).findFirst().orElseThrow();
                    victim.kill();
                    helper.assertTrue(list.size() == 1 && list.get(0).killed() && list.get(0).who().equals(victim.getUUID()), "a grave for the killed: " + list);
                    helper.assertTrue(level.getBlockState(io.github.marcbalastegui.busybusiness.world.Town.graves(level, v).stone()).isAir(), "with no stone yet");
                    list.clear();
                    list.add(new io.github.marcbalastegui.busybusiness.core.town.Grave(java.util.UUID.randomUUID(), "Old " + one.surname(), today - 90, today - 1, "minecraft:mason", true));
                } catch (ReflectiveOperationException e) {
                    throw new IllegalStateException(e);
                }
                var plot = io.github.marcbalastegui.busybusiness.world.Town.graves(level, v);
                helper.assertTrue(level.getBlockState(plot.stone()).isAir(), "no stone before the burial");
                step.most = 0;
                step.n = 2;
            } else if (step.n == 2) { // it begins by itself
                if (level.getDayTime() < 3100) return;
                helper.assertTrue(kind == io.github.marcbalastegui.busybusiness.world.Rites.Kind.BURIAL, "the burial begins");
                step.n = 3;
            } else if (step.n == 3) {
                step.guests.addAll(in);
                var plot = io.github.marcbalastegui.busybusiness.world.Town.graves(level, v);
                if (stage == io.github.marcbalastegui.busybusiness.world.Rites.Stage.WALK) {
                    step.carried |= !level.getEntitiesOfClass(net.minecraft.world.entity.Display.class, new net.minecraft.world.phys.AABB(him.get().blockPosition()).inflate(6),
                            x -> him.get().position().distanceTo(step.altar) > 12 && x.getY() > him.get().getY() + 0.5).isEmpty();
                    helper.assertTrue(level.getBlockState(plot.stone()).isAir(), "no stone on the way");
                    // Once it is up there is one at each end of it all the way, and it is never left behind.
                    var up = level.getEntitiesOfClass(net.minecraft.world.entity.Display.class, new net.minecraft.world.phys.AABB(him.get().blockPosition()).inflate(16),
                            x -> x.getPersistentData().contains(BusyBusiness.MOD_ID + ":coffin")).stream().findFirst().orElse(null);
                    if (in.size() > 1 && level.getEntity(in.get(0)) instanceof Villager a && level.getEntity(in.get(1)) instanceof Villager b && up != null
                            && (step.up || up.getY() > Math.min(a.getY(), b.getY()) + 0.5)) {
                        step.up = true;
                        if (++step.steps > 20) {
                            var one = a.position().subtract(up.position()).multiply(1, 0, 1);
                            var two = b.position().subtract(up.position()).multiply(1, 0, 1);
                            step.near = Math.min(step.near, Math.min(one.length(), two.length()));
                            step.far = Math.max(step.far, Math.max(one.length(), two.length()));
                            if (one.dot(two) > 0) step.same++;
                        }
                    }
                }
                if (stage == io.github.marcbalastegui.busybusiness.world.Rites.Stage.RITE) {
                    helper.assertTrue(him.get().blockPosition().closerThan(plot.stone(), 4), "by the grave: " + him.get().blockPosition() + " " + plot);
                    helper.assertTrue(people.stream().filter(x -> in.contains(x.getUUID())).noneMatch(x -> x.isInWall()), "nobody inside the stone");
                }
                if (kind != null) return;
                helper.assertTrue(step.carried, "the coffin was carried");
                BusyBusiness.LOGGER.info("The coffin: {} ticks up, its bearers from {} to {} from its middle, {} at the same end", step.steps, step.near, step.far, step.same);
                helper.assertTrue(step.steps > 100 && step.same == 0 && step.near > 1 && step.far < 2.2, "one at each end: " + step.steps + " ticks, " + step.near + " to " + step.far + ", " + step.same + " at the same end");
                helper.assertTrue(step.most >= 6, "they pray by the grave: " + step.most);
                helper.assertTrue(level.getBlockState(plot.stone()).is(Blocks.MOSSY_STONE_BRICKS), "the stone is there: " + level.getBlockState(plot.stone()));
                helper.assertTrue(level.getBlockState(plot.gate()).getOptionalValue(net.minecraft.world.level.block.FenceGateBlock.OPEN).orElse(true) == false, "and the gate shut");
                helper.assertTrue(him.get().isNoAi() && him.get().position().closerThan(step.altar, 0.1), "he is back at the altar");
                // Nobody who was there laughs or dances that day; the family not the next one either; whoever did not go, does.
                var name = v.life.graves().get(0).name();
                java.util.function.Predicate<Villager> laughs = x -> {
                    io.github.marcbalastegui.busybusiness.world.Gestures.play(level, x, io.github.marcbalastegui.busybusiness.world.Gesture.WAVE);
                    io.github.marcbalastegui.busybusiness.world.Gestures.play(level, x, io.github.marcbalastegui.busybusiness.world.Gesture.LAUGH);
                    return io.github.marcbalastegui.busybusiness.world.Gestures.of(x).orElse(null) == io.github.marcbalastegui.busybusiness.world.Gesture.LAUGH;
                };
                java.util.function.Predicate<Villager> family = x -> v.life.person(x.getUUID()).filter(p -> name.endsWith(" " + p.surname())).isPresent();
                var awake = people.stream().filter(x -> x.isAlive() && !x.isSleeping()).toList();
                helper.assertTrue(step.guests.size() >= 6, "who was there: " + step.guests.size());
                helper.assertTrue(awake.stream().anyMatch(family), "some family");
                for (Villager x : awake) {
                    helper.assertTrue(laughs.test(x) != (step.guests.contains(x.getUUID()) || family.test(x)), "who laughs after a burial: there " + step.guests.contains(x.getUUID()) + ", family " + family.test(x));
                }
                level.setDayTime(24000 + 5000);
                for (Villager x : awake) helper.assertTrue(laughs.test(x) != family.test(x), "the next day: family " + family.test(x));
                level.setDayTime(48000 + 5000);
                for (Villager x : awake) helper.assertTrue(laughs.test(x), "and then it is over");
                step.most = 0;
                level.setDayTime(8590);
                io.github.marcbalastegui.busybusiness.world.Feasts.force(level, v);
                step.n = 4;
            } else if (step.n == 4) { // by itself too, the day of the feast
                if (step.most == 0 && kind == null && level.getDayTime() < 9000) return; // there are not always two free at once
                helper.assertTrue(step.most > 0 || kind == io.github.marcbalastegui.busybusiness.world.Rites.Kind.PROCESSION, "the procession begins");
                BlockPos fire = io.github.marcbalastegui.busybusiness.world.Town.fire(v).orElseThrow();
                if (stage == io.github.marcbalastegui.busybusiness.world.Rites.Stage.RITE) {
                    helper.assertTrue(him.get().blockPosition().closerThan(fire, 8), "to the fire: " + him.get().blockPosition());
                    step.came = Math.max(step.came, in.size());
                    if (praying > 0) helper.assertTrue(people.stream().filter(x -> in.contains(x.getUUID()) && io.github.marcbalastegui.busybusiness.world.Gestures.of(x)
                                    .filter(g -> g == io.github.marcbalastegui.busybusiness.world.Gesture.PRAY).isPresent())
                            .noneMatch(x -> level.getBlockState(x.getOnPos()).is(net.minecraft.tags.BlockTags.LOGS) && x.onGround()), "nobody prays up on the benches");
                }
                if (kind != null) return;
                helper.assertTrue(step.most >= 2 && step.most * 2 >= step.came, "they pray round it: " + step.most + " of " + step.came);
                helper.assertTrue(level.getEntitiesOfClass(Villager.class, around(bell), x -> x.getPersistentData()
                        .contains(io.github.marcbalastegui.busybusiness.world.Temple.PRIEST)).size() == 1, "one priest");
                people.forEach(net.minecraft.world.entity.Entity::discard);
                him.get().discard();
                helper.succeed();
            }
        });
    }

    /**
     * The minstrels' parade (DESIGN.md 6, "VIDA"): the evening of the feast they come from outside and go through the
     * village with neighbours and children behind, dance round the fire, and get up on the stage when the feast begins.
     */
    @GameTest(template = "floor", batch = "busybusiness_parade", timeoutTicks = 6000)
    public static void theMinstrelsGoThroughTheVillageWithPeopleBehindAndPlayAtTheFeast(GameTestHelper helper) {
        var level = helper.getLevel();
        level.setDayTime(9300);
        BlockPos bell = meadow(level, 103600, 12600);
        for (int x = -5; x <= 5; x++) {
            for (int z = -5; z <= 5; z++) level.setChunkForced((bell.getX() >> 4) + x, (bell.getZ() >> 4) + z, true);
        }
        io.github.marcbalastegui.busybusiness.world.Market.automatic = false;
        io.github.marcbalastegui.busybusiness.world.Neighbours.automatic = false;
        io.github.marcbalastegui.busybusiness.world.Neighbours.peopleChange = false;
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.setPos(bell.getX() + 0.5, bell.getY(), bell.getZ() + 3.5);
        List<Villager> people = new java.util.ArrayList<>();
        for (int i = 0; i < 20; i++) {
            Villager x = EntityType.VILLAGER.create(level);
            x.setVillagerData(x.getVillagerData().setProfession(i == 0 ? ModContent.MAYOR.get() : VillagerProfession.NITWIT));
            if (i > 14) x.setBaby(true);
            x.moveTo(bell.getX() - 8 + i * 0.8, bell.getY(), bell.getZ() - 3);
            level.addFreshEntity(x);
            people.add(x);
        }
        ShopWorld world = ShopWorld.get(level);
        var step = new Object() { int n, most, young, dancing; double off, spread; long since; };
        helper.onEachTick(() -> {
            if (step.n == 0) io.github.marcbalastegui.busybusiness.world.Analyst.follow(player, people.get(0).getUUID());
            var v = world.villages().get(bell);
            if (v == null) return;
            var stage = io.github.marcbalastegui.busybusiness.world.Parade.stage(bell).orElse(null);
            var in = io.github.marcbalastegui.busybusiness.world.Parade.people(bell);
            var two = level.getEntitiesOfClass(Villager.class, around(bell), x -> x.getPersistentData()
                    .contains(io.github.marcbalastegui.busybusiness.world.Feasts.MINSTREL));
            if (step.n == 0) {
                io.github.marcbalastegui.busybusiness.world.Neighbours.start(level, v);
                var built = io.github.marcbalastegui.busybusiness.world.Town.build(level, v);
                helper.assertTrue(built.contains("hall") && built.contains("fire"), "the town hall and the fire go up: " + built);
                step.n = 1;
            } else if (step.n == 1) { // once those there are known, by itself
                if (level.getDayTime() < 9400) return;
                helper.assertTrue(stage == null, "not yet");
                io.github.marcbalastegui.busybusiness.world.Feasts.force(level, v);
                level.setDayTime(10600);
                step.n = 2;
                step.since = level.getGameTime();
            } else if (step.n == 2) {
                BlockPos fire = io.github.marcbalastegui.busybusiness.world.Town.fire(v).orElseThrow();
                if (stage == null) {
                    helper.assertTrue(level.getGameTime() - step.since < 100, "the parade begins");
                    return;
                }
                helper.assertTrue(two.size() == 2, "two minstrels: " + two.size());
                step.off = Math.max(step.off, Math.sqrt(two.get(0).blockPosition().distSqr(fire)));
                step.most = Math.max(step.most, in.size());
                step.young = Math.max(step.young, (int) people.stream().filter(x -> x.isBaby() && in.contains(x.getUUID())).count());
                if (stage != io.github.marcbalastegui.busybusiness.world.Parade.Stage.DANCE) return;
                helper.assertTrue(step.off > 20, "they came from outside: " + step.off);
                helper.assertTrue(step.most >= 6 && step.young >= 1, "people behind them: " + step.most + ", children " + step.young);
                helper.assertTrue(two.stream().allMatch(x -> x.blockPosition().closerThan(fire, 14)), "they are by the fire");
                step.n = 3;
                step.since = level.getGameTime();
            } else if (step.n == 3) {
                BlockPos fire = io.github.marcbalastegui.busybusiness.world.Town.fire(v).orElseThrow();
                step.dancing = Math.max(step.dancing, (int) people.stream().filter(x -> in.contains(x.getUUID()) && x.blockPosition().closerThan(fire, 9)
                        && io.github.marcbalastegui.busybusiness.world.Gestures.of(x).filter(g -> g == io.github.marcbalastegui.busybusiness.world.Gesture.DANCE).isPresent()).count());
                if (level.getGameTime() - step.since < 300) return;
                helper.assertTrue(step.dancing >= 6, "they dance round the fire: " + step.dancing);
                level.setDayTime(11990);
                step.n = 4;
                step.since = level.getGameTime();
            } else if (step.n == 4) {
                if (level.getDayTime() < 12010) return;
                helper.assertTrue(stage == null && in.isEmpty(), "the feast takes over: " + stage);
                helper.assertTrue(two.size() == 2, "the same two and no more: " + two.size());
                if (!two.stream().allMatch(Villager::isNoAi)) {
                    helper.assertTrue(level.getDayTime() < 12400, "they get up on the stage");
                    return;
                }
                var party = io.github.marcbalastegui.busybusiness.world.Feasts.partyOf(v);
                helper.assertTrue(party[0] > 2 && party[1] == 2, "and the feast goes on: " + java.util.Arrays.toString(party));
                helper.assertTrue(two.stream().allMatch(x -> !level.getBlockState(x.blockPosition().below()).isAir() && !x.isInWall()), "on the boards");
                level.setDayTime(18000);
                step.n = 5;
            } else if (step.n == 5) {
                if (level.getDayTime() < 18005) return;
                helper.assertTrue(two.isEmpty(), "they have gone");
                people.forEach(net.minecraft.world.entity.Entity::discard);
                helper.succeed();
            }
        });
    }

    /**
     * The travellers (DESIGN.md 6, "VIDA"): they come from out of sight, sit at the tavern, tell true things of the village
     * they come from, sleep there (on straw where there are no beds) and leave in the morning with their cart.
     */
    @GameTest(template = "floor", batch = "busybusiness_travellers", timeoutTicks = 9000)
    public static void travellersSupAndSleepAtTheTavernAndGoOnInTheMorning(GameTestHelper helper) {
        var level = helper.getLevel();
        level.setDayTime(9500);
        BlockPos bell = meadow(level, 82600, 12600);
        for (int x = -6; x <= 6; x++) {
            for (int z = -6; z <= 6; z++) level.setChunkForced((bell.getX() >> 4) + x, (bell.getZ() >> 4) + z, true);
        }
        io.github.marcbalastegui.busybusiness.world.Market.automatic = false;
        io.github.marcbalastegui.busybusiness.world.Neighbours.automatic = false;
        io.github.marcbalastegui.busybusiness.world.Neighbours.peopleChange = false;
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.setPos(bell.getX() + 0.5, bell.getY(), bell.getZ() + 3.5);
        List<Villager> people = new java.util.ArrayList<>();
        for (int i = 0; i < 20; i++) {
            Villager x = EntityType.VILLAGER.create(level);
            x.setVillagerData(x.getVillagerData().setProfession(i == 0 ? ModContent.MAYOR.get() : VillagerProfession.NITWIT));
            x.moveTo(bell.getX() - 8 + i * 0.8, bell.getY(), bell.getZ() - 3);
            level.addFreshEntity(x);
            people.add(x);
        }
        ShopWorld world = ShopWorld.get(level);
        var far = io.github.marcbalastegui.busybusiness.core.region.FarVillage.heardOf("test-road", "Valdeprueba", bell.getX() + 500, bell.getZ(),
                "desert", 9, 77, 0, BusyBusiness.CATALOG, BusyBusiness.TUNING, io.github.marcbalastegui.busybusiness.core.life.LifeTuning.defaults());
        far.life().chronicle().write(0, io.github.marcbalastegui.busybusiness.core.town.Chronicle.Kind.THIEF_CAUGHT, java.util.UUID.randomUUID(), "Ana", "Blas", "");
        var step = new Object() { int n; boolean cart; BlockPos straw; };
        helper.onEachTick(() -> {
            if (step.n == 0) io.github.marcbalastegui.busybusiness.world.Analyst.follow(player, people.get(0).getUUID());
            var v = world.villages().get(bell);
            if (v == null) return;
            var stages = io.github.marcbalastegui.busybusiness.world.Travellers.stages(bell);
            List<Villager> them = io.github.marcbalastegui.busybusiness.world.Travellers.people(bell).stream().map(level::getEntity).filter(x -> x instanceof Villager).map(x -> (Villager) x).toList();
            switch (step.n) {
                case 0 -> {
                    io.github.marcbalastegui.busybusiness.world.Neighbours.start(level, v);
                    var built = io.github.marcbalastegui.busybusiness.world.Town.build(level, v);
                    helper.assertTrue(built.contains("hall") && built.contains("fire"), "the town hall and the fire go up: " + built);
                    world.region.join(String.valueOf(bell.asLong()), "Prueba", bell.getX(), bell.getZ(), v.life); // regions are off in the tests
                    world.region.join(far.id(), far.name(), far.x(), far.z(), far.life());
                    step.n = 1;
                }
                case 1 -> { // once those there are known
                    level.setDayTime(9500);
                    if (level.getGameTime() % 20 == 0 && io.github.marcbalastegui.busybusiness.world.Travellers.force(level, v, step.cart)) step.n = 2;
                }
                case 2 -> {
                    helper.assertTrue(!stages.isEmpty(), "they find a way in");
                    if (stages.contains(io.github.marcbalastegui.busybusiness.world.Travellers.Stage.SCOUTING)) return;
                    helper.assertTrue(them.stream().allMatch(x -> x.distanceTo(player) > 20), "they come from out of sight");
                    helper.assertTrue(io.github.marcbalastegui.busybusiness.world.Travellers.hasCart(bell) == step.cart, "with a cart: " + step.cart);
                    helper.assertTrue(io.github.marcbalastegui.busybusiness.world.Travellers.lines(bell) >= 6, "they have something to tell: " + io.github.marcbalastegui.busybusiness.world.Travellers.lines(bell));
                    step.n = 3;
                }
                case 3 -> {
                    helper.assertTrue(!stages.isEmpty(), "nobody is lost on the way");
                    if (!stages.stream().allMatch(x -> x == io.github.marcbalastegui.busybusiness.world.Travellers.Stage.EVENING) || !them.stream().allMatch(net.minecraft.world.entity.Entity::isPassenger)) return;
                    helper.assertTrue(them.stream().allMatch(x -> x.blockPosition().closerThan(v.town.tavernDoor(), 9)), "they sit at the tavern");
                    helper.assertTrue(io.github.marcbalastegui.busybusiness.world.Travellers.talk(level, player, them.get(0)), "they talk");
                    helper.assertTrue(them.stream().noneMatch(x -> v.village.villager(x.getUUID()).isPresent()), "they are not neighbours");
                    level.setDayTime(17900);
                    step.n = 4;
                }
                case 4 -> {
                    helper.assertTrue(!stages.isEmpty(), "nobody is lost in the night");
                    if (!stages.stream().allMatch(x -> x == io.github.marcbalastegui.busybusiness.world.Travellers.Stage.ASLEEP)) return;
                    helper.assertTrue(them.stream().allMatch(net.minecraft.world.entity.LivingEntity::isSleeping), "asleep");
                    step.straw = them.get(0).getSleepingPos().orElseThrow();
                    helper.assertTrue(level.getBlockState(step.straw).is(ModContent.STRAW_BED.get()), "on straw: " + level.getBlockState(step.straw));
                    if (level.getDayTime() < 18000) return; // it stays while they sleep
                    level.setDayTime(24000 + 850);
                    step.n = 5;
                }
                case 5 -> {
                    if (!stages.isEmpty()) {
                        if (level.getDayTime() > 24000 + 900) helper.assertTrue(stages.stream().allMatch(x -> x == io.github.marcbalastegui.busybusiness.world.Travellers.Stage.LEAVING), "they set out: " + stages);
                        return;
                    }
                    helper.assertTrue(level.getBlockState(step.straw).isAir(), "the straw is taken away");
                    helper.assertTrue(level.getEntitiesOfClass(net.minecraft.world.entity.animal.horse.Mule.class, around(bell)).isEmpty(), "and the mule is gone");
                    if (!step.cart) {
                        step.cart = true;
                        step.n = 1;
                        return;
                    }
                    world.region.forget("test-road");
                    world.region.forget(String.valueOf(bell.asLong()));
                    people.forEach(net.minecraft.world.entity.Entity::discard);
                    io.github.marcbalastegui.busybusiness.world.Tavern.beermanOf(level, v).ifPresent(net.minecraft.world.entity.Entity::discard);
                    helper.succeed();
                }
                default -> { }
            }
        });
    }

    /** The children (DESIGN.md 6, "VIDA"): they play tag, and whoever is touched is it; and they go after a player with the letter only. */
    @GameTest(template = "floor", batch = "busybusiness_children", timeoutTicks = 4000)
    public static void childrenPlayTagAndFollowWhoeverIsFamous(GameTestHelper helper) {
        var level = helper.getLevel();
        level.setDayTime(3000);
        BlockPos bell = meadow(level, 103600, 12600);
        for (int x = -4; x <= 4; x++) {
            for (int z = -4; z <= 4; z++) level.setChunkForced((bell.getX() >> 4) + x, (bell.getZ() >> 4) + z, true);
        }
        io.github.marcbalastegui.busybusiness.world.Market.automatic = false;
        io.github.marcbalastegui.busybusiness.world.Neighbours.automatic = false;
        io.github.marcbalastegui.busybusiness.world.Neighbours.peopleChange = false;
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.setPos(bell.getX() + 0.5, bell.getY(), bell.getZ() + 8.5);
        List<Villager> people = new java.util.ArrayList<>();
        for (int i = 0; i < 12; i++) {
            Villager x = EntityType.VILLAGER.create(level);
            boolean baby = i >= 8;
            if (baby) x.setBaby(true);
            else x.setVillagerData(x.getVillagerData().setProfession(i == 0 ? ModContent.MAYOR.get() : VillagerProfession.NITWIT));
            x.moveTo(bell.getX() - 6 + i, bell.getY(), bell.getZ() + (baby ? 5 : -5));
            level.addFreshEntity(x);
            people.add(x);
        }
        ShopWorld world = ShopWorld.get(level);
        var step = new Object() { int n; long since; java.util.Set<java.util.UUID> its = new java.util.HashSet<>(); };
        helper.onEachTick(() -> {
            // They are not found until their chunks are up, a moment later on a busy computer.
            if (step.n == 0 && level.getEntitiesOfClass(Villager.class, around(bell)).size() < people.size()) return;
            if (step.n == 0 && !level.isPositionEntityTicking(bell.south(9))) return; // where the other two come: the next chunk
            if (step.n == 0) io.github.marcbalastegui.busybusiness.world.Analyst.follow(player, people.get(0).getUUID());
            var v = world.villages().get(bell);
            if (v == null) return;
            long now = level.getGameTime();
            switch (step.n) {
                case 0 -> {
                    io.github.marcbalastegui.busybusiness.world.Neighbours.start(level, v);
                    io.github.marcbalastegui.busybusiness.world.Neighbours.look(level, v);
                    helper.assertTrue(v.life.children() == 4, "four children: " + v.life.children());
                    helper.assertTrue(io.github.marcbalastegui.busybusiness.world.Lives.bringChildren(level, v, bell.south(9), 2) == 2
                            && v.life.children() == 6, "and two more brought: " + v.life.children());
                    step.n = 1;
                }
                case 1 -> {
                    if (level.getGameTime() % 20 != 0 || !io.github.marcbalastegui.busybusiness.world.Children.play(level, v, player.position())) return;
                    step.n = 2;
                }
                case 2 -> {
                    var them = io.github.marcbalastegui.busybusiness.world.Children.playing(bell);
                    helper.assertTrue(them.size() == 6, "they all play: " + them.size());
                    helper.assertTrue(them.stream().allMatch(x -> level.getEntity(x) instanceof Villager c && c.isBaby()), "and only children");
                    step.its.add(them.get(0));
                    if (io.github.marcbalastegui.busybusiness.world.Children.touches(bell) < 5 || step.its.size() < 3) return;
                    // To a stranger they pay no heed.
                    io.github.marcbalastegui.busybusiness.world.Children.automatic = true;
                    step.since = now;
                    step.n = 3;
                }
                case 3 -> {
                    helper.assertTrue(io.github.marcbalastegui.busybusiness.world.Children.behind(player.getUUID()).isEmpty(), "nobody follows a stranger");
                    if (now < step.since + 60) return;
                    io.github.marcbalastegui.busybusiness.world.Children.automatic = false;
                    helper.assertTrue(io.github.marcbalastegui.busybusiness.world.Children.follow(level, v, player), "sent, they do");
                    helper.assertTrue(io.github.marcbalastegui.busybusiness.world.Children.playing(bell).isEmpty(), "and leave the game");
                    v.life.standing().grant(io.github.marcbalastegui.busybusiness.world.ShopService.today(v), player.getUUID(), io.github.marcbalastegui.busybusiness.core.life.Standing.Level.NEIGHBOUR);
                    // Not so far that whoever was playing at the other end loses sight of them.
                    player.setPos(bell.getX() + 9.5, bell.getY(), bell.getZ() + 8.5);
                    step.since = now;
                    step.n = 4;
                }
                case 4 -> {
                    var them = io.github.marcbalastegui.busybusiness.world.Children.behind(player.getUUID());
                    helper.assertTrue(them.size() == 4, "all four: " + them.size());
                    if (!them.stream().allMatch(x -> level.getEntity(x).distanceTo(player) < 10)) return;
                    if (level.getEntity(them.get(0)).distanceTo(player) >= 4) return; // the first, right behind
                    level.setDayTime(12500);
                    people.forEach(net.minecraft.world.entity.Entity::discard);
                    step.n = 5;
                }
                default -> {
                    if (io.github.marcbalastegui.busybusiness.world.Children.behind(player.getUUID()).isEmpty()) helper.succeed();
                }
            }
        });
    }

    /**
     * An assault (Marc, 17 Dec): a band of three to five pillagers walks in from one side of the village; killed to the
     * last, the assault is repelled, and whoever killed them is named in the chronicle.
     */
    @GameTest(template = "floor", batch = "busybusiness_assaults", timeoutTicks = 400)
    public static void aBandOfPillagersComesFromOneSideAndKillingThemAllRepelsTheAssault(GameTestHelper helper) {
        var level = helper.getLevel();
        level.setDayTime(6000);
        BlockPos bell = meadow(level, 19600, -8600);
        for (int x = -5; x <= 5; x++) {
            for (int z = -5; z <= 5; z++) level.setChunkForced((bell.getX() >> 4) + x, (bell.getZ() >> 4) + z, true);
        }
        io.github.marcbalastegui.busybusiness.world.Market.automatic = false;
        io.github.marcbalastegui.busybusiness.world.Neighbours.automatic = false;
        List<Villager> people = new java.util.ArrayList<>();
        for (int i = 0; i < 4; i++) {
            Villager x = EntityType.VILLAGER.create(level);
            x.setVillagerData(x.getVillagerData().setProfession(VillagerProfession.NITWIT));
            x.moveTo(bell.getX() - 2 + i, bell.getY(), bell.getZ() - 3);
            x.setNoAi(true);
            level.addFreshEntity(x);
            people.add(x);
        }
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.setPos(bell.getX() + 0.5, bell.getY(), bell.getZ() + 3.5);
        ShopWorld world = ShopWorld.get(level);
        var step = new Object() { boolean started; };
        helper.succeedWhen(() -> {
            var v = world.villages().get(bell);
            if (v == null) io.github.marcbalastegui.busybusiness.world.Analyst.follow(player, people.get(0).getUUID());
            helper.assertTrue(v != null, "the village is known");
            if (!step.started) {
                step.started = true;
                io.github.marcbalastegui.busybusiness.world.Neighbours.start(level, v);
                int today = io.github.marcbalastegui.busybusiness.world.ShopService.today(v);
                v.life.planAssaultFor(today, 1);
                var band = io.github.marcbalastegui.busybusiness.world.Assaults.start(level, v, 1);
                helper.assertTrue(band.size() >= 3 && band.size() <= 5, "three to five: " + band.size());
                helper.assertTrue(band.stream().allMatch(g -> g.getX() > bell.getX() + 30), "all from the east");
                for (var g : band) g.hurt(level.damageSources().playerAttack(player), 1000f);
            }
            helper.assertTrue(io.github.marcbalastegui.busybusiness.world.Assaults.band(level, v).isEmpty(), "all dead");
            var r = io.github.marcbalastegui.busybusiness.world.Assaults.end(level, world, v,
                    io.github.marcbalastegui.busybusiness.core.life.VillageLife.RaidOutcome.REPELLED, java.util.Set.of(player.getUUID()));
            helper.assertTrue(!r.occupied() && v.life.assaultPlanned().isEmpty(), "over, and nothing more planned");
            helper.assertTrue(v.life.chronicle().entries().stream().anyMatch(e ->
                    e.kind() == io.github.marcbalastegui.busybusiness.core.town.Chronicle.Kind.ASSAULT_REPELLED), "the chronicle says so");
            people.forEach(net.minecraft.world.entity.Entity::discard);
        });
    }

    /**
     * The commander golem (DESIGN.md 6, "Entre aldeas"): he stands at the cells' door, the wanted pay him and not the
     * mayor; killed, the cells stay empty for five days. The good pillager: killed, his house is marked TRAITOR.
     */
    @GameTest(template = "floor", batch = "busybusiness_guardians", timeoutTicks = 400)
    public static void theCommanderGuardsTheCellsAndTheGoodPillagersHouseIsMarkedWhenHeDies(GameTestHelper helper) {
        var level = helper.getLevel();
        level.setDayTime(6000);
        BlockPos bell = meadow(level, -19600, 8600);
        for (int x = -4; x <= 4; x++) {
            for (int z = -4; z <= 4; z++) level.setChunkForced((bell.getX() >> 4) + x, (bell.getZ() >> 4) + z, true);
        }
        io.github.marcbalastegui.busybusiness.world.Market.automatic = false;
        io.github.marcbalastegui.busybusiness.world.Neighbours.automatic = false;
        List<Villager> people = new java.util.ArrayList<>();
        for (int i = 0; i < 4; i++) {
            Villager x = EntityType.VILLAGER.create(level);
            x.setVillagerData(x.getVillagerData().setProfession(i == 0 ? ModContent.MAYOR.get() : VillagerProfession.NITWIT));
            x.moveTo(bell.getX() - 2 + i, bell.getY(), bell.getZ() - 3);
            x.setNoAi(true);
            level.addFreshEntity(x);
            people.add(x);
        }
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.setPos(bell.getX() + 0.5, bell.getY(), bell.getZ() + 3.5);
        ShopWorld world = ShopWorld.get(level);
        var step = new Object() { int n; };
        helper.succeedWhen(() -> {
            var v = world.villages().get(bell);
            if (v == null) io.github.marcbalastegui.busybusiness.world.Analyst.follow(player, people.get(0).getUUID());
            helper.assertTrue(v != null, "the village is known");
            if (step.n == 0) {
                io.github.marcbalastegui.busybusiness.world.Neighbours.start(level, v);
                var built = io.github.marcbalastegui.busybusiness.world.Town.build(level, v);
                helper.assertTrue(built.contains("cell"), "the cells: " + built);
                step.n = 1;
            }
            if (step.n == 1) {
                io.github.marcbalastegui.busybusiness.world.Guardians.watch(level, world, v);
                var commander = io.github.marcbalastegui.busybusiness.world.Guardians.commanderOf(level, v);
                helper.assertTrue(commander.isPresent(), "the commander stands at the cells");
                helper.assertTrue(commander.get().blockPosition().closerThan(v.town.cellOutside(), 4), "at the door");
                // Another one, as worlds from before may have: only one stays.
                var twin = EntityType.IRON_GOLEM.create(level);
                twin.moveTo(bell.getX() + 0.5, bell.getY() + 1, bell.getZ() + 6.5);
                twin.getPersistentData().putLong(io.github.marcbalastegui.busybusiness.world.Guardians.COMMANDER, bell.asLong());
                level.addFreshEntity(twin);
                io.github.marcbalastegui.busybusiness.world.Guardians.watch(level, world, v);
                helper.assertTrue(twin.isRemoved() && commander.get().isAlive(), "one commander, not two");
                // He is killed: the cells stay empty, and no other comes the same day.
                commander.get().hurt(level.damageSources().playerAttack(player), 1000f);
                step.n = 2;
            }
            if (step.n == 2) {
                helper.assertTrue(v.commanderBack == io.github.marcbalastegui.busybusiness.world.ShopService.today(v)
                        + io.github.marcbalastegui.busybusiness.world.Guardians.EMPTY_DAYS, "five days without him");
                io.github.marcbalastegui.busybusiness.world.Guardians.watch(level, world, v);
                helper.assertTrue(io.github.marcbalastegui.busybusiness.world.Guardians.commanderOf(level, v).isEmpty(),
                        "no new commander yet");
                var him = io.github.marcbalastegui.busybusiness.world.Guardians.comeToLive(level, world, v);
                helper.assertTrue(him.isPresent() && !v.goodPillager.isEmpty(), "the good pillager comes");
                him.get().setNoAi(true);
                him.get().hurt(level.damageSources().generic(), 1000f);
                step.n = 3;
            }
            helper.assertTrue("dead".equals(v.goodPillager), "he is dead");
            helper.assertTrue(v.life.chronicle().entries().stream().anyMatch(e ->
                    e.kind() == io.github.marcbalastegui.busybusiness.core.town.Chronicle.Kind.TRAITOR_MARKED), "the chronicle says so");
            people.forEach(net.minecraft.world.entity.Entity::discard);
        });
    }

    /**
     * A big raid lost (DESIGN.md 6, "Entre aldeas"): the pillagers keep the village, standing guard round the bell with
     * their captain's banner, and its stores do not open; killing the last guard sets it free.
     */
    @GameTest(template = "floor", batch = "busybusiness_raids", timeoutTicks = 400)
    public static void theVillageOfABigRaidLostIsHeldByPillagersUntilThePlayerKillsThemAll(GameTestHelper helper) {
        var level = helper.getLevel();
        level.setDayTime(6000);
        BlockPos bell = meadow(level, 19600, 8600);
        for (int x = -4; x <= 4; x++) {
            for (int z = -4; z <= 4; z++) level.setChunkForced((bell.getX() >> 4) + x, (bell.getZ() >> 4) + z, true);
        }
        io.github.marcbalastegui.busybusiness.world.Market.automatic = false;
        io.github.marcbalastegui.busybusiness.world.Neighbours.automatic = false;
        List<Villager> people = new java.util.ArrayList<>();
        for (int i = 0; i < 8; i++) {
            Villager x = EntityType.VILLAGER.create(level);
            x.setVillagerData(x.getVillagerData().setProfession(VillagerProfession.NITWIT));
            x.moveTo(bell.getX() - 4 + i, bell.getY(), bell.getZ() - 3);
            level.addFreshEntity(x);
            people.add(x);
        }
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.setPos(bell.getX() + 0.5, bell.getY(), bell.getZ() + 3.5);
        ShopWorld world = ShopWorld.get(level);
        var step = new Object() { boolean started; net.minecraft.world.entity.animal.IronGolem golem; net.minecraft.world.phys.Vec3 from; };
        helper.succeedWhen(() -> {
            var v = world.villages().get(bell);
            if (v == null) io.github.marcbalastegui.busybusiness.world.Analyst.follow(player, people.get(0).getUUID());
            helper.assertTrue(v != null, "the village is known");
            if (!step.started) {
                step.started = true;
                io.github.marcbalastegui.busybusiness.world.Neighbours.start(level, v);
                var r = io.github.marcbalastegui.busybusiness.world.Pillagers.after(level, world, v,
                        io.github.marcbalastegui.busybusiness.core.life.VillageLife.RaidOutcome.LOST, true, java.util.Set.of());
                helper.assertTrue(r.occupied(), "a big raid lost: the pillagers keep it");
            }
            var guards = io.github.marcbalastegui.busybusiness.world.Pillagers.guards(level, v);
            helper.assertTrue(step.golem != null || guards.size() == io.github.marcbalastegui.busybusiness.world.Pillagers.BIG_GUARD, "the guards round the bell: " + guards.size());
            helper.assertTrue(step.golem != null || guards.stream().anyMatch(g -> g.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.HEAD)
                    .is(Items.WHITE_BANNER)), "the captain with the banner");
            helper.assertTrue(v.life.chronicle().entries().stream().anyMatch(e ->
                    e.kind() == io.github.marcbalastegui.busybusiness.core.town.Chronicle.Kind.OCCUPIED), "the chronicle says so");
            if (step.golem == null) {
                step.golem = EntityType.IRON_GOLEM.create(level);
                step.golem.moveTo(bell.getX() + 10.5, level.getHeightmapPos(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, bell.offset(10, 0, 0)).getY(), bell.getZ() + 0.5);
                level.addFreshEntity(step.golem);
                step.from = step.golem.position();
            }
            helper.assertTrue(guards.size() < io.github.marcbalastegui.busybusiness.world.Pillagers.BIG_GUARD || guards.stream().anyMatch(g -> g.getLastHurtByMob() == step.golem), "the golem goes for them: at "
                    + step.golem.position() + " from " + step.from + ", after " + step.golem.getTarget() + ", health " + step.golem.getHealth());
            step.golem.discard();
            // The player kills them all: the village is free.
            for (var g : guards) g.hurt(level.damageSources().playerAttack(player), 1000f);
            helper.assertTrue(!v.life.occupied(), "free again, with " + guards.stream().filter(g -> g.isAlive()).count() + " left");
            helper.assertTrue(v.life.chronicle().entries().stream().anyMatch(e ->
                    e.kind() == io.github.marcbalastegui.busybusiness.core.town.Chronicle.Kind.LIBERATED), "and the chronicle says who");
            people.forEach(net.minecraft.world.entity.Entity::discard);
        });
    }

    /**
     * A real raid, won by the player (Marc's test, 21 Dec): it is written once in the chronicle, with their name, and
     * it gives them fame. It was written again each second of Minecraft's celebration, and nobody got the credit.
     */
    @GameTest(template = "floor", batch = "busybusiness_real_raid", timeoutTicks = 6000)
    public static void aRaidWonIsWrittenOnceWithWhoWonIt(GameTestHelper helper) {
        var level = helper.getLevel();
        level.setDayTime(3000);
        BlockPos bell = meadow(level, 23600, 8600);
        for (int x = -6; x <= 6; x++) {
            for (int z = -6; z <= 6; z++) level.setChunkForced((bell.getX() >> 4) + x, (bell.getZ() >> 4) + z, true);
        }
        io.github.marcbalastegui.busybusiness.world.Market.automatic = false;
        io.github.marcbalastegui.busybusiness.world.Neighbours.automatic = false;
        var before = level.getDifficulty();
        level.getServer().setDifficulty(net.minecraft.world.Difficulty.EASY, true);
        List<Villager> people = new java.util.ArrayList<>();
        for (int i = 0; i < 8; i++) {
            Villager x = EntityType.VILLAGER.create(level);
            x.moveTo(bell.getX() - 4 + i, bell.getY(), bell.getZ() - 3);
            x.setInvulnerable(true);
            level.addFreshEntity(x);
            people.add(x);
        }
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.setPos(bell.getX() + 0.5, bell.getY() + 1, bell.getZ() + 3.5);
        player.setInvulnerable(true);
        ShopWorld world = ShopWorld.get(level);
        var step = new Object() { int n; net.minecraft.world.entity.raid.Raid raid; long won; };
        helper.succeedWhen(() -> {
            var v = world.villages().get(bell);
            if (v == null) io.github.marcbalastegui.busybusiness.world.Analyst.follow(player, people.get(0).getUUID());
            helper.assertTrue(v != null, "the village is known");
            if (step.n == 0) {
                io.github.marcbalastegui.busybusiness.world.Neighbours.start(level, v);
                step.n = 1;
            }
            if (step.n == 1) {
                helper.assertTrue(level.isVillage(bell), "Minecraft sees a village");
                player.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.RAID_OMEN, 600));
                step.raid = level.getRaids().createOrExtendRaid(player, bell);
                helper.assertTrue(step.raid != null, "a raid");
                step.n = 2;
            }
            if (!step.raid.isOver()) {
                for (var r : List.copyOf(step.raid.getAllRaiders())) r.hurt(level.damageSources().playerAttack(player), 1000f);
                helper.assertTrue(false, "still fighting, wave " + step.raid.getGroupsSpawned() + ", stopped " + step.raid.isStopped());
            }
            if (step.won == 0) step.won = level.getGameTime();
            helper.assertTrue(level.getGameTime() > step.won + 120, "a while of celebration");
            var written = v.life.chronicle().entries().stream().filter(e ->
                    e.kind() == io.github.marcbalastegui.busybusiness.core.town.Chronicle.Kind.RAID_REPELLED).toList();
            helper.assertTrue(written.size() == 1, "once in the chronicle: " + written.size());
            helper.assertTrue(written.get(0).toString().contains(player.getUUID().toString()), "with who won it: " + written);
            helper.assertTrue(v.life.standing().fame(player.getUUID()) >= 15, "and fame: " + v.life.standing().fame(player.getUUID()));
            people.forEach(net.minecraft.world.entity.Entity::discard);
            level.getServer().setDifficulty(before, true);
            for (int x = -6; x <= 6; x++) {
                for (int z = -6; z <= 6; z++) level.setChunkForced((bell.getX() >> 4) + x, (bell.getZ() >> 4) + z, false);
            }
        });
    }

    /** At night a child walks to the bed of their parent and lies down there; both up, the child has a mind again. */
    @GameTest(template = "floor", batch = "busybusiness_bedtime", timeoutTicks = 1200)
    public static void aChildSleepsInTheirParentsBed(GameTestHelper helper) {
        var level = helper.getLevel();
        BlockPos bell = meadow(level, 31600, 8600);
        for (int x = -5; x <= 5; x++) {
            for (int z = -5; z <= 5; z++) level.setChunkForced((bell.getX() >> 4) + x, (bell.getZ() >> 4) + z, true);
        }
        io.github.marcbalastegui.busybusiness.world.Market.automatic = false;
        io.github.marcbalastegui.busybusiness.world.Neighbours.automatic = false;
        level.setDayTime(18000);
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.setPos(bell.getX() + 0.5, bell.getY(), bell.getZ() + 3.5);
        BlockPos head = bell.offset(10, 0, 6);
        var bed = Blocks.RED_BED.defaultBlockState().setValue(net.minecraft.world.level.block.BedBlock.FACING, net.minecraft.core.Direction.EAST);
        level.setBlock(head.west(), bed, 2 | 16);
        level.setBlock(head, bed.setValue(net.minecraft.world.level.block.BedBlock.PART,
                net.minecraft.world.level.block.state.properties.BedPart.HEAD), 2 | 16);
        List<Villager> people = new java.util.ArrayList<>();
        for (int i = 0; i < 2; i++) {
            Villager x = EntityType.VILLAGER.create(level);
            x.setVillagerData(x.getVillagerData().setProfession(VillagerProfession.NITWIT));
            if (i == 1) x.setAge(-24000);
            x.moveTo(bell.getX() + 1.5, bell.getY(), bell.getZ() + 6.5);
            level.addFreshEntity(x);
            people.add(x);
        }
        Villager parent = people.get(0), child = people.get(1);
        ShopWorld world = ShopWorld.get(level);
        var step = new Object() { int n; };
        helper.succeedWhen(() -> {
            var v = world.villages().get(bell);
            if (v == null) io.github.marcbalastegui.busybusiness.world.Analyst.follow(player, parent.getUUID());
            helper.assertTrue(v != null, "the village is known");
            if (step.n == 0) {
                io.github.marcbalastegui.busybusiness.world.Neighbours.start(level, v);
                if (v.life.person(child.getUUID()).isEmpty()) v.life.takeInChild(child.getUUID(), new java.util.Random(1));
                helper.assertTrue(v.life.person(child.getUUID()).filter(p -> p.isChildOf(parent.getUUID())).isPresent(), "their child");
                parent.setNoAi(true);
                parent.startSleeping(head);
                step.n = 1;
            }
            if (step.n == 1) {
                helper.assertTrue(child.getSleepingPos().filter(head::equals).isPresent(), "in bed with them, not at " + child.position());
                helper.assertTrue(child.isNoAi() && parent.isSleeping(), "both asleep");
                parent.stopSleeping();
                step.n = 2;
            }
            helper.assertTrue(!child.isSleeping() && !child.isNoAi(), "up when their parent is");
            people.forEach(net.minecraft.world.entity.Entity::discard);
            level.setDayTime(6000);
            for (int x = -5; x <= 5; x++) {
                for (int z = -5; z <= 5; z++) level.setChunkForced((bell.getX() >> 4) + x, (bell.getZ() >> 4) + z, false);
            }
        });
    }

    /** On broken ground, with no level place anywhere near, the estate is built all the same (Marc's test, 21 Dec). */
    @GameTest(template = "floor", batch = "busybusiness_estate_hills", timeoutTicks = 200)
    public static void anEstateIsBuiltOnBrokenGroundToo(GameTestHelper helper) {
        var level = helper.getLevel();
        BlockPos centre = meadow(level, 27600, 8600);
        level.setBlockAndUpdate(centre, Blocks.AIR.defaultBlockState());
        for (int dx = -48; dx <= 64; dx += 8) {
            for (int dz = -48; dz <= 56; dz++) {
                BlockPos top = level.getHeightmapPos(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, centre.offset(dx, 0, dz));
                for (int up = 0; up < 3; up++) level.setBlock(top.above(up), Blocks.DIRT.defaultBlockState(), 2);
            }
        }
        ShopWorld world = ShopWorld.get(level);
        var estate = io.github.marcbalastegui.busybusiness.core.region.Estate.found(
                io.github.marcbalastegui.busybusiness.world.Estates.TUNING, "estate:hills",
                io.github.marcbalastegui.busybusiness.core.region.Estate.Kind.WHEAT, centre.getX(), centre.getZ(),
                "plains", 7, (int) (level.getDayTime() / 24000L));
        var entry = new io.github.marcbalastegui.busybusiness.world.Estates.Entry(estate, null, false);
        helper.assertTrue(io.github.marcbalastegui.busybusiness.world.Estates.build(level, world, entry) && entry.origin != null, "built");
        BlockPos g = entry.origin;
        for (int dx = 0; dx <= 8; dx++) {
            if (dx != 4) helper.assertTrue(level.getBlockState(g.offset(dx, 0, 4)).is(Blocks.WHEAT), "a level field at " + dx);
        }
        helper.assertTrue(level.getBlockState(g.offset(13, 0, 0)).isAir() && level.getBlockState(g.offset(13, -1, -1)).isSolid(), "a way in");
        helper.succeed();
    }

    /**
     * An estate in the country (DESIGN.md 6, "Entre aldeas"): built on level ground with its fenced field, water and
     * shed; the foreman at the door sells a lot from the barn for emeralds; and it is saved with the world.
     */
    @GameTest(template = "floor", batch = "busybusiness_estates", timeoutTicks = 200)
    public static void anEstateIsBuiltWithItsFieldAndShedAndTheForemanSellsFromTheBarn(GameTestHelper helper) {
        var level = helper.getLevel();
        BlockPos centre = meadow(level, 17600, 8600);
        level.setBlockAndUpdate(centre, Blocks.AIR.defaultBlockState());
        ShopWorld world = ShopWorld.get(level);
        var estate = io.github.marcbalastegui.busybusiness.core.region.Estate.found(
                io.github.marcbalastegui.busybusiness.world.Estates.TUNING, "estate:test",
                io.github.marcbalastegui.busybusiness.core.region.Estate.Kind.WHEAT, centre.getX(), centre.getZ(),
                "plains", 7, (int) (level.getDayTime() / 24000L));
        var entry = new io.github.marcbalastegui.busybusiness.world.Estates.Entry(estate, null, false);
        world.estates.put(estate.id(), entry);
        helper.assertTrue(io.github.marcbalastegui.busybusiness.world.Estates.build(level, world, entry), "level ground for it");
        BlockPos g = entry.origin;
        helper.assertTrue(level.getBlockState(g.offset(0, -1, 0)).is(Blocks.FARMLAND), "the field");
        helper.assertTrue(level.getBlockState(g.offset(0, 0, 0)).is(Blocks.WHEAT), "with wheat");
        helper.assertTrue(level.getBlockState(g.offset(4, -1, 4)).is(Blocks.WATER), "and water in the middle");
        helper.assertTrue(level.getBlockState(g.offset(-1, 0, 4)).is(Blocks.OAK_FENCE), "the fence");
        helper.assertTrue(level.getBlockState(g.offset(9, 0, 4)).is(Blocks.OAK_FENCE_GATE), "with a gate");
        helper.assertTrue(level.getBlockState(g.offset(11, 0, 0)).is(Blocks.OAK_LOG), "the shed");
        helper.assertTrue(level.getBlockState(g.offset(13, 0, 0)).isAir(), "with its door open");
        io.github.marcbalastegui.busybusiness.world.Estates.stand(level, entry);
        List<Villager> people = level.getEntitiesOfClass(Villager.class, new net.minecraft.world.phys.AABB(g).inflate(24),
                v -> v.getPersistentData().contains(io.github.marcbalastegui.busybusiness.world.Estates.TAG));
        helper.assertTrue(people.size() == 1 + Math.min(3, estate.hands()), "the foreman and the hands: " + people.size());
        helper.assertTrue(people.stream().filter(v -> v.getPersistentData()
                .getBoolean(io.github.marcbalastegui.busybusiness.world.Estates.TAG + "_foreman")).count() == 1, "one foreman");
        // Buying a lot from the barn.
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.setPos(g.getX() + 13.5, g.getY(), g.getZ() - 2.5);
        player.getInventory().add(new ItemStack(Items.EMERALD, 64));
        // A few days of harvest first, with no village to send it to.
        estate.liveUntil(world.region, BusyBusiness.CATALOG, estate.date() + 4, new java.util.Random(1));
        int stock = estate.stock();
        boolean enough = stock >= io.github.marcbalastegui.busybusiness.world.Estates.LOT;
        helper.assertTrue(enough, "the barn fills: " + stock);
        int done = io.github.marcbalastegui.busybusiness.world.Estates.act(player, estate.id(), "buy");
        if (enough) {
            helper.assertTrue(done == 1, "they sell a lot");
            helper.assertTrue(player.getInventory().countItem(Items.WHEAT) == io.github.marcbalastegui.busybusiness.world.Estates.LOT,
                    "the wheat is the player's");
            helper.assertTrue(player.getInventory().countItem(Items.EMERALD) < 64, "paid in emeralds");
            helper.assertTrue(estate.stock() == stock - io.github.marcbalastegui.busybusiness.world.Estates.LOT, "out of the barn");
        } else {
            helper.assertTrue(done == 0, "not with so little in the barn");
        }
        ShopWorld back = ShopWorld.load(world.save(new CompoundTag(), level.registryAccess()));
        helper.assertTrue(back.estates.get(estate.id()).origin.equals(g), "the estate is saved, with where it stands");
        helper.assertTrue(back.estates.get(estate.id()).estate.stock() == estate.stock(), "and its barn");
        people.forEach(net.minecraft.world.entity.Entity::discard);
        world.estates.remove(estate.id());
        helper.succeed();
    }

    /**
     * Hikers camp in the wild (DESIGN.md 6, "Entre aldeas"): a tent and a fire with two or three of them around it;
     * offered bread, they buy some for emeralds; and the one looking for a home goes to the village the player says.
     */
    @GameTest(template = "floor", batch = "busybusiness_hikers", timeoutTicks = 200)
    public static void hikersCampBuyFoodAndOneGoesToLiveInTheVillageThePlayerSays(GameTestHelper helper) {
        var level = helper.getLevel();
        BlockPos centre = meadow(level, 15600, 8600);
        level.setBlockAndUpdate(centre, Blocks.AIR.defaultBlockState());
        ShopWorld world = ShopWorld.get(level);
        var far = io.github.marcbalastegui.busybusiness.core.region.FarVillage.heardOf("far:test", "Fuenteclara",
                centre.getX() + 900, centre.getZ(), "plains", 10, 3, 1, BusyBusiness.CATALOG, BusyBusiness.TUNING,
                io.github.marcbalastegui.busybusiness.core.life.LifeTuning.defaults());
        world.region.join(far.id(), far.name(), far.x(), far.z(), far.life());
        // The first spot where one of them looks for a home (whether one does is chance, as in the game).
        io.github.marcbalastegui.busybusiness.world.Hikers.Entry camp = null;
        for (int i = 0; i < 12 && camp == null; i++) {
            var e = io.github.marcbalastegui.busybusiness.world.Hikers.pitch(level, world, centre.offset(-40 + i * 7, 0, -20 + i % 3 * 20));
            if (e.camp.settler().isPresent()) camp = e;
        }
        helper.assertTrue(camp != null, "a camp with someone looking for a home");
        var c = camp;
        helper.assertTrue(level.getBlockState(c.fire).is(Blocks.CAMPFIRE), "the fire");
        helper.assertTrue(level.getBlockState(c.fire.east(4).above()).is(Blocks.WHITE_WOOL), "the tent");
        List<net.minecraft.world.entity.npc.WanderingTrader> hikers = level.getEntitiesOfClass(
                net.minecraft.world.entity.npc.WanderingTrader.class, new net.minecraft.world.phys.AABB(c.fire).inflate(4),
                w -> w.getPersistentData().hasUUID(io.github.marcbalastegui.busybusiness.world.Hikers.TAG));
        helper.assertTrue(hikers.size() == c.camp.people().size(), "they stand round the fire: " + hikers.size());
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.setPos(c.fire.getX() + 0.5, c.fire.getY(), c.fire.getZ() + 2.5);
        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(Items.BREAD, 32));
        player.interactOn(hikers.get(0), net.minecraft.world.InteractionHand.MAIN_HAND);
        int bread = player.getMainHandItem().getCount();
        int emeralds = player.getInventory().countItem(Items.EMERALD);
        helper.assertTrue(bread < 32 && bread > 0, "they buy some bread, not all: " + bread + " left");
        helper.assertTrue(emeralds > 0, "and pay in emeralds");
        // The one looking for a home goes to Fuenteclara.
        var who = c.camp.settler().orElseThrow();
        helper.assertTrue(io.github.marcbalastegui.busybusiness.world.Hikers.recommend(player, c.camp.id(), "far:test") == 1,
                "they take the advice");
        helper.assertTrue(world.region.coming("far:test") == 1, "on their way to Fuenteclara");
        helper.assertTrue(c.camp.settler().isEmpty() && !c.camp.atCamp().contains(who), "they left the camp");
        // The camps are saved with the world.
        ShopWorld back = ShopWorld.load(world.save(new CompoundTag(), level.registryAccess()));
        helper.assertTrue(back.camps.size() == world.camps.size(), "the camps are saved");
        helper.assertTrue(back.camps.get(c.camp.id()).camp.settler().isEmpty(), "with who left");
        level.getEntitiesOfClass(net.minecraft.world.entity.npc.WanderingTrader.class, new net.minecraft.world.phys.AABB(centre).inflate(80),
                w -> w.getPersistentData().hasUUID(io.github.marcbalastegui.busybusiness.world.Hikers.TAG)).forEach(net.minecraft.world.entity.Entity::discard);
        world.camps.clear();
        world.region.forget("far:test");
        helper.succeed();
    }

    @GameTest(template = "floor", batch = "busybusiness_region", timeoutTicks = 600)
    public static void aVillageThatEmptiesLeavesInAColumnTowardsItsNeighbour(GameTestHelper helper) {
        var level = helper.getLevel();
        level.setDayTime(6000);
        BlockPos a = meadow(level, 12600, 8600), b = meadow(level, 13000, 8600);
        for (BlockPos bell : List.of(a, b)) {
            for (int x = -5; x <= 5; x++) {
                for (int z = -5; z <= 5; z++) level.setChunkForced((bell.getX() >> 4) + x, (bell.getZ() >> 4) + z, true);
            }
        }
        io.github.marcbalastegui.busybusiness.world.Market.automatic = false;
        io.github.marcbalastegui.busybusiness.world.Neighbours.automatic = false;
        List<Villager> people = new java.util.ArrayList<>(), others = new java.util.ArrayList<>();
        for (BlockPos bell : List.of(a, b)) {
            for (int i = 0; i < (bell == a ? 10 : 4); i++) {
                Villager x = EntityType.VILLAGER.create(level);
                x.setVillagerData(x.getVillagerData().setProfession(VillagerProfession.NITWIT));
                x.moveTo(bell.getX() - 4 + i, bell.getY(), bell.getZ() - 3);
                level.addFreshEntity(x);
                (bell == a ? people : others).add(x);
            }
        }
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.setPos(a.getX() + 0.5, a.getY(), a.getZ() + 3.5);
        ShopWorld world = ShopWorld.get(level);
        var step = new Object() { int n; int left; };
        helper.succeedWhen(() -> {
            var va = world.villages().get(a);
            var vb = world.villages().get(b);
            // Following a villager of each, one after the other, wakes both villages.
            if (step.n == 0) {
                BlockPos at = va == null ? a : b;
                player.teleportTo(at.getX() + 0.5, at.getY(), at.getZ() + 3.5);
                io.github.marcbalastegui.busybusiness.world.Analyst.follow(player,
                        (va == null ? people : others).get(0).getUUID());
            }
            helper.assertTrue(va != null && vb != null, "both villages are known");
            if (step.n == 0) {
                // Only for this moment: other tests must not find their villages neighbours, nor people moving.
                io.github.marcbalastegui.busybusiness.world.Regions.enabled = true;
                io.github.marcbalastegui.busybusiness.world.Neighbours.start(level, va);
                io.github.marcbalastegui.busybusiness.world.Neighbours.start(level, vb);
                io.github.marcbalastegui.busybusiness.world.Regions.enabled = false;
                helper.assertTrue(va.lookedAround && vb.lookedAround, "they looked around");
                world.far.values().forEach(f -> helper.assertTrue(!f.name().isEmpty(), "a far village has a name"));
                helper.assertTrue(world.region.neighbours(Long.toString(a.asLong())).stream()
                        .anyMatch(m -> m.id().equals(Long.toString(b.asLong()))), "400 blocks: neighbours");
                // Minecraft puts none of its own any more: none is heard of that will not be there.
                helper.assertTrue(world.far.keySet().stream().allMatch(id -> id.startsWith("far:town:")), "only our own: " + world.far.keySet());
                vb.life.setBeds(30);
                va.life.setPeopleChange(true);
                step.left = io.github.marcbalastegui.busybusiness.world.Regions.exodus(level, va, "HUNGER");
                va.life.setPeopleChange(false);
                helper.assertTrue(step.left >= 5, "most of them go: " + step.left);
                step.n = 1;
            }
            // To the neighbour with room and the most food: the real one or one heard of.
            int coming = world.region.members().stream().mapToInt(m -> world.region.coming(m.id())).sum();
            helper.assertTrue(coming > 0, "some are on their way to a neighbour");
            var walking = people.stream().filter(x -> io.github.marcbalastegui.busybusiness.world.Lives.walking(x.getUUID())).toList();
            helper.assertTrue(walking.size() >= 5, "the column forms: " + walking.size() + " of " + step.left
                    + " (" + va.life.people().size() + " stay)");
            helper.assertTrue(walking.stream().allMatch(x -> io.github.marcbalastegui.busybusiness.world.Lives.hasPack(x)),
                    "packs on their backs");
            ShopWorld back = ShopWorld.load(world.save(new CompoundTag(), level.registryAccess()));
            helper.assertTrue(world.region.members().stream().mapToInt(m -> back.region.coming(m.id())).sum() == coming,
                    "the road is saved");
            helper.assertTrue(back.far.size() == world.far.size(), "and the far villages");
            new java.util.ArrayList<>(world.far.keySet()).forEach(id -> { world.region.forget(id); world.far.remove(id); });
            for (BlockPos bell : List.of(a, b)) {
                level.getEntitiesOfClass(net.minecraft.world.entity.Mob.class, around(bell)).forEach(x -> x.discard());
                world.forgetVillage(bell);
                for (int x = -5; x <= 5; x++) {
                    for (int z = -5; z <= 5; z++) level.setChunkForced((bell.getX() >> 4) + x, (bell.getZ() >> 4) + z, false);
                }
            }
        });
    }

    /**
     * Marc's tests of 18 Dec: a village with two bells is one village and keeps its people's names; a baby who was
     * there has a name; a dead clerk is replaced at dawn; and who leaves gets to the other village on foot, pack and all.
     */
    @GameTest(template = "floor", batch = "busybusiness_road", timeoutTicks = 6000)
    public static void whoLeavesWalksAllTheWayToTheOtherVillage(GameTestHelper helper) {
        var level = helper.getLevel();
        level.setDayTime(14000); // at night, when they were in bed
        BlockPos a = meadow(level, 14600, 8600), b = meadow(level, 14700, 8600); // one meadow: the land between them is level
        for (int x = -4; x <= 13; x++) {
            for (int z = -4; z <= 4; z++) level.setChunkForced((a.getX() >> 4) + x, (a.getZ() >> 4) + z, true);
        }
        io.github.marcbalastegui.busybusiness.world.Market.automatic = false;
        io.github.marcbalastegui.busybusiness.world.Neighbours.automatic = false;
        List<Villager> people = new java.util.ArrayList<>(), others = new java.util.ArrayList<>();
        for (BlockPos bell : List.of(a, b)) {
            for (int i = 0; i < (bell == a ? 8 : 3); i++) {
                Villager x = EntityType.VILLAGER.create(level);
                x.setVillagerData(x.getVillagerData().setProfession(VillagerProfession.NITWIT));
                x.moveTo(bell.getX() - 4 + i, bell.getY(), bell.getZ() - 3);
                level.addFreshEntity(x);
                (bell == a ? people : others).add(x);
            }
        }
        Villager baby = EntityType.VILLAGER.create(level);
        baby.setBaby(true);
        baby.moveTo(b.getX() + 2, b.getY(), b.getZ() + 2);
        level.addFreshEntity(baby); // there before the village comes to life
        BlockPos desk = b.offset(6, 0, 6);
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        ShopWorld world = ShopWorld.get(level);
        var step = new Object() { int n, stopped; List<Villager> walkers = List.of(); Villager first; net.minecraft.world.phys.Vec3 last; double back; };
        helper.onEachTick(() -> {
            var va = world.villages().get(a);
            var vb = world.villages().get(b);
            if (step.n == 0) {
                BlockPos at = va == null ? a : b;
                player.teleportTo(at.getX() + 0.5, at.getY(), at.getZ() + 3.5);
                io.github.marcbalastegui.busybusiness.world.Analyst.follow(player, (va == null ? people : others).get(0).getUUID());
                if (va == null || vb == null || helper.getTick() < 80) return; // the land around takes a while to load
                io.github.marcbalastegui.busybusiness.world.Regions.enabled = true;
                io.github.marcbalastegui.busybusiness.world.Neighbours.start(level, va);
                io.github.marcbalastegui.busybusiness.world.Neighbours.start(level, vb);
                io.github.marcbalastegui.busybusiness.world.Regions.enabled = false;
                new java.util.ArrayList<>(world.far.keySet()).forEach(id -> { world.region.forget(id); world.far.remove(id); });
                if (!level.getBlockState(desk).is(ModContent.AGENCY_DESK.get())) level.setBlockAndUpdate(desk, ModContent.AGENCY_DESK.get().defaultBlockState());
                // At dawn, once all the land round the bell is there, a clerk comes to the empty desk; and only one.
                if (level.getEntitiesOfClass(Villager.class, new net.minecraft.world.phys.AABB(desk).inflate(4)).stream()
                        .noneMatch(x -> x.getVillagerData().getProfession() == ModContent.CLERK.get())) {
                    io.github.marcbalastegui.busybusiness.world.Offices.fill(level, vb);
                    return;
                }
                helper.assertTrue(io.github.marcbalastegui.busybusiness.world.Offices.fill(level, vb) == 0, "and only one");
                // One bed and some sleep: the one who leaves gets up.
                vb.life.setBeds(40);
                va.life.setPeopleChange(true);
                int left = io.github.marcbalastegui.busybusiness.world.Regions.exodus(level, va, "HUNGER");
                va.life.setPeopleChange(false);
                helper.assertTrue(left >= 4, "most go: " + left);
                step.n = 1;
                return;
            }
            if (step.n == 1) {
                step.walkers = people.stream().filter(x -> io.github.marcbalastegui.busybusiness.world.Lives.walking(x.getUUID())).toList();
                if (step.walkers.size() < 4) return;
                step.first = step.walkers.stream().min(java.util.Comparator.comparingDouble(x -> x.distanceToSqr(b.getX(), b.getY(), b.getZ()))).get();
                step.last = step.first.position();
                step.n = 2;
            }
            if (step.n != 2) return;
            // The player goes with them, and the packs never come off on the road.
            player.teleportTo(step.first.getX(), step.first.getY(), step.first.getZ() + 4);
            for (Villager x : step.walkers) {
                if (io.github.marcbalastegui.busybusiness.world.Lives.walking(x.getUUID())) {
                    helper.assertTrue(io.github.marcbalastegui.busybusiness.world.Lives.hasPack(x), "a pack on the back at " + x.position());
                }
            }
            step.back += Math.max(0, step.last.x - step.first.getX());
            step.last = step.first.position();
        });
        helper.succeedWhen(() -> {
            var va = world.villages().get(a);
            var vb = world.villages().get(b);
            helper.assertTrue(step.n == 2, "not on the road yet: " + step.n + ", walking " + step.walkers.size());
            for (Villager x : step.walkers) {
                helper.assertTrue(x.isAlive(), "nobody vanishes: " + x.position().subtract(b.getX(), b.getY(), b.getZ()));
                helper.assertTrue(vb.life.person(x.getUUID()).isPresent()
                                && x.position().closerThan(net.minecraft.world.phys.Vec3.atCenterOf(b), 30)
                                && !io.github.marcbalastegui.busybusiness.world.Lives.walking(x.getUUID()),
                        "still to get there: " + step.walkers.stream().map(y -> (int) (y.getX() - b.getX()) + "/" + (int) (y.getZ() - b.getZ())).toList());
                helper.assertTrue(!io.github.marcbalastegui.busybusiness.world.Lives.hasPack(x), "the pack off at home");
                helper.assertTrue(va.life.person(x.getUUID()).isEmpty(), "and no longer of the other village");
            }
            helper.assertTrue(step.back < 12, "straight on, without turning back: " + step.back);
            io.github.marcbalastegui.busybusiness.world.Neighbours.look(level, vb);
            helper.assertTrue(baby.hasCustomName() && vb.life.person(baby.getUUID()).filter(p -> p.isChild()).isPresent(), "the baby has a name");
            // Two bells of one village: one stays, with everybody, each with the name they had there.
            player.getInventory().clearContent();
            String name = vb.life.person(others.get(0).getUUID()).orElseThrow().name();
            int all = va.life.people().size() + vb.life.people().size();
            io.github.marcbalastegui.busybusiness.world.Bells.join(level, world, vb, va);
            helper.assertTrue(world.villages().get(a) == null && vb.life.people().size() == all, "all in one: " + vb.life.people().size() + " of " + all);
            helper.assertTrue(vb.life.person(others.get(0).getUUID()).orElseThrow().name().equals(name), "with the same name");
            level.getEntitiesOfClass(net.minecraft.world.entity.Mob.class, around(a)).forEach(x -> x.discard());
            level.getEntitiesOfClass(net.minecraft.world.entity.Mob.class, around(b)).forEach(x -> x.discard());
            level.removeBlock(desk, false);
            world.forgetVillage(a);
            world.forgetVillage(b);
            for (int x = -4; x <= 13; x++) {
                for (int z = -4; z <= 4; z++) level.setChunkForced((a.getX() >> 4) + x, (a.getZ() >> 4) + z, false);
            }
        });
    }

    /**
     * Who stands by the fire lets those who pass go by (Marc's test, 20 Dec: they were a wall and the rest got stuck).
     */
    @GameTest(template = "floor", batch = "busybusiness_make_way", timeoutTicks = 2400)
    public static void whoStandsByTheFireLetsOthersPass(GameTestHelper helper) {
        var level = helper.getLevel();
        level.setDayTime(6000);
        BlockPos bell = meadow(level, 51600, 12600);
        for (int x = -5; x <= 5; x++) {
            for (int z = -5; z <= 5; z++) level.setChunkForced((bell.getX() >> 4) + x, (bell.getZ() >> 4) + z, true);
        }
        io.github.marcbalastegui.busybusiness.world.Market.automatic = false;
        io.github.marcbalastegui.busybusiness.world.Neighbours.automatic = false;
        io.github.marcbalastegui.busybusiness.world.Neighbours.peopleChange = false;
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.setPos(bell.getX() + 0.5, bell.getY(), bell.getZ() + 3.5);
        // More neighbours than places on the benches: some stand.
        List<Villager> people = new java.util.ArrayList<>();
        for (int i = 0; i < 16; i++) {
            Villager x = EntityType.VILLAGER.create(level);
            x.setVillagerData(x.getVillagerData().setProfession(i == 0 ? ModContent.MAYOR.get() : VillagerProfession.NITWIT));
            x.moveTo(bell.getX() - 8 + i, bell.getY(), bell.getZ() - 3);
            level.addFreshEntity(x);
            people.add(x);
        }
        ShopWorld world = ShopWorld.get(level);
        var step = new Object() { int n; long at; Villager stander, passer; BlockPos from, to; };
        helper.onEachTick(() -> {
            if (step.n == 0) io.github.marcbalastegui.busybusiness.world.Analyst.follow(player, people.get(0).getUUID());
            var v = world.villages().get(bell);
            if (v == null) return;
            long now = level.getGameTime();
            if (step.n == 0) {
                io.github.marcbalastegui.busybusiness.world.Neighbours.start(level, v);
                io.github.marcbalastegui.busybusiness.world.Town.build(level, v);
                BlockPos fire = io.github.marcbalastegui.busybusiness.world.Town.fire(v).orElseThrow();
                player.teleportTo(fire.getX() + 6.5, fire.getY(), fire.getZ() + 6.5);
                step.at = now;
                step.n = 1;
            } else if (step.n == 1) {
                if (now < step.at + 120) return;
                if (level.getDayTime() < 12000) {
                    // As in a real village, the corner is narrow: one block wide, between a wall and the bench.
                    BlockPos fire = io.github.marcbalastegui.busybusiness.world.Town.fire(v).orElseThrow();
                    for (BlockPos w : List.of(fire.offset(2, 0, 3), fire.offset(3, 0, 3), fire.offset(2, 0, 4), fire.offset(3, 0, 4))) {
                        level.setBlockAndUpdate(w, Blocks.COBBLESTONE_WALL.defaultBlockState());
                        level.setBlockAndUpdate(w.above(), Blocks.COBBLESTONE_WALL.defaultBlockState());
                    }
                }
                if (level.getDayTime() < 12000 || level.getDayTime() > 13000) level.setDayTime(12050);
                if (now < step.at + 520) return; // they get to their places
                BlockPos fire = io.github.marcbalastegui.busybusiness.world.Town.fire(v).orElseThrow();
                var seated = io.github.marcbalastegui.busybusiness.world.Town.seated(bell);
                // The corners are the only ways in between the benches, and somebody stands in each.
                step.stander = people.stream().filter(x -> seated.contains(x.getUUID()) && !x.isPassenger()
                        && x.blockPosition().closerThan(fire, 4)).findFirst().orElse(null);
                helper.assertTrue(step.stander != null, "somebody stands by the fire: " + people.stream()
                        .filter(x -> seated.contains(x.getUUID()) && !x.isPassenger()).map(x -> x.blockPosition().subtract(fire).toShortString()).toList());
                // Somebody who was not at the gathering crosses it, corner to corner.
                step.from = fire.offset(6, 0, 2);
                step.to = fire.offset(-1, 0, -1); // inside the ring: the only ways in are the corners
                step.passer = EntityType.VILLAGER.create(level);
                step.passer.setVillagerData(step.passer.getVillagerData().setProfession(VillagerProfession.NITWIT));
                step.passer.moveTo(step.from.getX() + 0.5, step.from.getY(), step.from.getZ() + 0.5);
                level.addFreshEntity(step.passer);
                step.at = now;
                step.n = 2;
            } else if (step.n == 2) {
                if (level.getDayTime() > 13000) level.setDayTime(12050);
                step.passer.getBrain().setMemory(net.minecraft.world.entity.ai.memory.MemoryModuleType.WALK_TARGET,
                        new net.minecraft.world.entity.ai.memory.WalkTarget(step.to, 0.6f, 0));
                if (step.passer.position().closerThan(net.minecraft.world.phys.Vec3.atBottomCenterOf(step.to), 1.2)) step.n = 3;
                helper.assertTrue(now < step.at + 400, "the one passing gets stuck at " + step.passer.blockPosition().toShortString()
                        + ", from " + step.from.toShortString() + " to " + step.to.toShortString() + ", the one standing at "
                        + step.stander.blockPosition().toShortString());
            }
        });
        helper.succeedWhen(() -> {
            helper.assertTrue(step.n == 3, "not through yet: " + step.n);
            helper.assertTrue(io.github.marcbalastegui.busybusiness.world.Town.seated(bell).contains(step.stander.getUUID()),
                    "and the one who stepped aside is still at the gathering");
            level.getEntitiesOfClass(Villager.class, around(bell)).forEach(x -> x.discard());
            world.forgetVillage(bell);
            for (int x = -5; x <= 5; x++) {
                for (int z = -5; z <= 5; z++) level.setChunkForced((bell.getX() >> 4) + x, (bell.getZ() >> 4) + z, false);
            }
        });
    }

    private static int countBread(StoreroomBlockEntity room) {
        int n = 0;
        for (int i = 0; i < room.getContainerSize(); i++) {
            if (room.getItem(i).is(Items.BREAD)) n += room.getItem(i).getCount();
        }
        return n;
    }

    @GameTest(template = "floor", batch = "busybusiness_16", timeoutTicks = 900)
    public static void customersQueueAtAnOpenCounterAndBuyThere(GameTestHelper helper) {
        var level = helper.getLevel();
        level.setDayTime(1000); // morning: the shop is open
        freshVillage(helper, 4, 4);
        levelFloor(helper);
        for (int i = 0; i < 4; i++) villager(helper, 6 + i % 2, 6 + i / 2, null);
        Villager clerk = villager(helper, 7, 2, ModContent.CLERK.get());
        Villager banker = villager(helper, 5, 4, ModContent.BANKER.get());
        Villager mayor = villager(helper, 5, 6, ModContent.MAYOR.get());
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        BlockPos counter = breadShopOnAStall(helper, player, clerk, banker, mayor, "Cola");
        // The counter faces into the test area, so the queue has room in front of it.
        helper.setBlock(1, 1, 1, ModContent.COUNTER.get().defaultBlockState()
                .setValue(io.github.marcbalastegui.busybusiness.block.ShopPartBlock.FACING, net.minecraft.core.Direction.SOUTH));
        // A stall stone stands in front of the counter: clear the queue's way.
        for (int z = 2; z <= 4; z++) helper.setBlock(1, 1, z, Blocks.AIR);
        // The store of an earlier test stays open close by, and its customer would stand in a place of this queue.
        ShopWorld.get(level).shops().values().forEach(e -> e.shop.setStaffed(false));
        ShopWorld.get(level).shops().get(counter).shop.setStaffed(true); // open all day, owner or not
        // Everybody with nothing at home: what villagers start with is random, and those who lack nothing do not come.
        var village = villageOf(ShopWorld.get(level), player).village;
        for (var x : java.util.List.copyOf(village.villagers())) {
            village.removeVillager(x.id());
            village.addVillager(new io.github.marcbalastegui.busybusiness.core.village.Villager(x.id(), x.profession(),
                    Money.emeralds(5)));
        }
        var near = helper.absoluteVec(new net.minecraft.world.phys.Vec3(4, 1, 0.5)); // someone watching the shop
        player.moveTo(near.x, near.y, near.z);
        helper.assertTrue(level.getEntitiesOfClass(Villager.class, new net.minecraft.world.phys.AABB(counter).inflate(20)).size() >= 7,
                "the villagers are there at the start");
        var queue = io.github.marcbalastegui.busybusiness.world.CustomerVisits.queue(level, counter);
        helper.assertTrue(queue.size() == 3, "three places in the queue in front of the counter: " + queue);
        io.github.marcbalastegui.busybusiness.world.CustomerVisits.arrivalChance = 1.0;
        BlockPos first = queue.get(0);
        var shop = ShopWorld.get(level).shops().get(counter).shop;
        StoreroomBlockEntity room = helper.getBlockEntity(new BlockPos(2, 1, 1));
        boolean[] queued = {false};
        helper.succeedWhen(() -> {
            if (!queued[0]) {
            boolean there = !level.getEntitiesOfClass(Villager.class, new net.minecraft.world.phys.AABB(first)).isEmpty();
            helper.assertTrue(there, "a customer stands at the counter; visitors "
                    + io.github.marcbalastegui.busybusiness.world.CustomerVisits.visitorsAt(counter));
            helper.assertTrue(io.github.marcbalastegui.busybusiness.world.CustomerVisits.visitorsAt(counter) >= 2,
                    "more customers queue behind");
                queued[0] = true;
            }
            // The first one buys for real (DESIGN.md 4.3): money in the till, bread out of the storeroom block.
            helper.assertTrue(shop.till() > 0, "a sale at the counter");
            helper.assertTrue(room.countItem(Items.BREAD) == shop.stockOf("minecraft:bread")
                    && room.countItem(Items.BREAD) < 64, "the bread left the storeroom: " + room.countItem(Items.BREAD));
            helper.assertTrue(shop.today().customers() >= 1, "on the day's page");
            io.github.marcbalastegui.busybusiness.world.CustomerVisits.arrivalChance = 0.08;
        });
    }

    @GameTest(template = "floor", batch = "busybusiness_17")
    public static void aNewClerkCanBeTalkedTo(GameTestHelper helper) {
        var level = helper.getLevel();
        freshVillage(helper, 4, 4);
        Villager clerk = villager(helper, 7, 2, ModContent.CLERK.get());
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        // Before anyone registers, the village has no agency yet: talking to the clerk must not fail.
        helper.assertTrue(io.github.marcbalastegui.busybusiness.world.AgencyService.guideIfMissing(level, clerk, player)
                .getString().isEmpty(), "no guide for someone without a company");
        helper.assertTrue(player.getInventory().countItem(ModContent.GUIDE_BOOK.get()) == 0, "and none given");
        helper.succeed();
    }

    @GameTest(template = "floor", batch = "busybusiness_18", timeoutTicks = 1600)
    public static void theCarterBringsTheDeliveryWhenSomeoneIsWatching(GameTestHelper helper) {
        carterDelivers(helper, "", false);
    }

    @GameTest(template = "floor", batch = "busybusiness_25", timeoutTicks = 1600)
    public static void aProducersCartComesWithTwoMules(GameTestHelper helper) {
        carterDelivers(helper, "bakery", false);
    }

    /** The mules shod by the farrier go faster, and neither they nor the cart are left behind. */
    @GameTest(template = "floor", batch = "busybusiness_shod_mules", timeoutTicks = 1600)
    public static void theCartWithShodMulesGoesFaster(GameTestHelper helper) {
        carterDelivers(helper, "bakery", true);
    }

    /** With an assistant behind the counter, the carter gives the goods to them and does not go to the storeroom (Marc, 28 Dec). */
    @GameTest(template = "floor", batch = "busybusiness_carter_assistant", timeoutTicks = 1600)
    public static void theCarterGivesItToTheAssistant(GameTestHelper helper) {
        var level = helper.getLevel();
        level.setDayTime(2000);
        freshVillage(helper, 4, 4);
        levelFloor(helper);
        Villager worker = villager(helper, 5, 5, null);
        Villager clerk = villager(helper, 7, 2, ModContent.CLERK.get());
        Villager banker = villager(helper, 5, 7, ModContent.BANKER.get());
        Villager mayor = villager(helper, 7, 7, ModContent.MAYOR.get());
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        BlockPos counter = breadShopOnAStall(helper, player, clerk, banker, mayor, "Entrega");
        var near = helper.absoluteVec(new net.minecraft.world.phys.Vec3(4, 1, 0.5));
        player.moveTo(near.x, near.y, near.z);
        // The customers come from the south; the assistant's place is at the edge of the floor.
        level.setBlockAndUpdate(counter, level.getBlockState(counter).setValue(io.github.marcbalastegui.busybusiness.block.ShopPartBlock.FACING, helper.getTestRotation().rotate(net.minecraft.core.Direction.SOUTH)));
        helper.setBlock(1, 0, 0, Blocks.STONE);
        helper.setBlock(1, 1, 0, Blocks.AIR);
        helper.setBlock(1, 2, 0, Blocks.AIR);
        for (BlockPos p : java.util.List.of(new BlockPos(3, 1, 1), new BlockPos(2, 1, 2), new BlockPos(1, 1, 2), new BlockPos(3, 1, 2))) helper.setBlock(p, Blocks.AIR);
        player.getInventory().add(new ItemStack(Items.EMERALD, 30));
        helper.assertTrue(BankService.deposit(level, banker, player, 30).ok(), "money in");
        helper.assertTrue(StaffService.hire(level, clerk, player, "shop_assistant", worker.getUUID().toString(), counter).ok(), "an assistant");
        worker.moveTo(helper.absoluteVec(new net.minecraft.world.phys.Vec3(1.5, 1, 0.5)));
        var entry = ShopWorld.get(level).shops().get(counter);
        io.github.marcbalastegui.busybusiness.world.Carters.startDistances = new int[] {5};
        var step = new Object() { boolean sent, toThem, unloaded, toTheRoom; };
        helper.onEachTick(() -> {
            if (!step.sent && StaffService.postOf(worker).filter(p -> p.equals(worker.blockPosition())).isPresent()) {
                entry.shop.stock("minecraft:bread", 10);
                entry.onCart.put("minecraft:bread", 10);
                step.sent = true;
            }
            String phase = io.github.marcbalastegui.busybusiness.world.Carters.phase(counter);
            if (phase == null) return;
            boolean them = io.github.marcbalastegui.busybusiness.world.Carters.goesToSomebody(counter);
            if (them) step.toThem = true;
            else step.toTheRoom = true;
            if (phase.equals("UNLOADING")) step.unloaded = true;
        });
        helper.succeedWhen(() -> {
            helper.assertTrue(step.sent, "the assistant is at the counter");
            helper.assertTrue(step.toThem && step.unloaded && !step.toTheRoom, "to the assistant " + step.toThem + ", unloaded " + step.unloaded + ", to the storeroom " + step.toTheRoom
                    + "; " + io.github.marcbalastegui.busybusiness.world.Carters.lastProblem);
            helper.assertTrue(entry.onCart.isEmpty() && !io.github.marcbalastegui.busybusiness.world.Carters.onTheWay(counter), "and he has gone");
            helper.assertTrue(io.github.marcbalastegui.busybusiness.world.Carters.furthest < 1.8, "from " + io.github.marcbalastegui.busybusiness.world.Carters.furthest + " blocks");
            io.github.marcbalastegui.busybusiness.world.Carters.startDistances = new int[] {18, 12, 8, 5};
        });
    }

    /** A delivery from a carter with his mule or, from a producer company, with its cart and two mules. */
    private static void carterDelivers(GameTestHelper helper, String company, boolean shod) {
        var level = helper.getLevel();
        level.setDayTime(1000);
        freshVillage(helper, 4, 4);
        var bounds = helper.getBounds();
        int sx = (int) bounds.getXsize(), sz = (int) bounds.getZsize();
        for (int x = 0; x < sx; x++) {
            for (int z = 0; z < sz; z++) {
                boolean edge = x == 0 || z == 0 || x == sx - 1 || z == sz - 1;
                if (edge) {
                    helper.setBlock(x, 1, z, Blocks.BARRIER);
                    helper.setBlock(x, 2, z, Blocks.BARRIER);
                    helper.setBlock(x, 3, z, Blocks.BARRIER);
                } else if (helper.getBlockState(new BlockPos(x, 0, z)).isAir()) {
                    helper.setBlock(x, 0, z, Blocks.STONE);
                }
            }
        }
        Villager clerk = villager(helper, 7, 2, ModContent.CLERK.get());
        Villager banker = villager(helper, 5, 4, ModContent.BANKER.get());
        Villager mayor = villager(helper, 5, 6, ModContent.MAYOR.get());
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        BlockPos counter = breadShopOnAStall(helper, player, clerk, banker, mayor, "Carro");
        var near = helper.absoluteVec(new net.minecraft.world.phys.Vec3(4, 1, 0.5));
        player.moveTo(near.x, near.y, near.z);
        // The stall's boundary stones stand round the storeroom: clear a way to it.
        for (BlockPos p : java.util.List.of(new BlockPos(3, 1, 1), new BlockPos(2, 1, 2), new BlockPos(3, 1, 2))) {
            helper.setBlock(p, Blocks.AIR);
        }
        var entry = ShopWorld.get(level).shops().get(counter);
        StoreroomBlockEntity room = helper.getBlockEntity(new BlockPos(2, 1, 1));
        // Yesterday's 5 loaves in the storeroom (the books know them: dawn reads it), and this morning's delivery,
        // with someone watching, the shop's but still on the mule.
        room.setItem(0, new ItemStack(Items.BREAD, 5));
        int before = 5;
        entry.shop.remove("minecraft:bread", entry.shop.stockOf("minecraft:bread"));
        entry.shop.stock("minecraft:bread", 5);
        entry.shop.closeDay();
        entry.shop.stock("minecraft:bread", 10);
        entry.onCart.put("minecraft:bread", 10);
        entry.cartCompany = company;
        if (shod) io.github.marcbalastegui.busybusiness.world.Farrier.shoeMules(level, ShopWorld.get(level), entry.bell, entry.owner);
        double[] speed = {0};
        java.util.Set<String> trips = new java.util.TreeSet<>();
        io.github.marcbalastegui.busybusiness.world.Carters.startDistances = new int[] {5}; // the floor is 9 by 9
        boolean[] seen = {false, false};
        java.util.List<String> phases = new java.util.ArrayList<>();
        helper.onEachTick(() -> {
            if (io.github.marcbalastegui.busybusiness.world.Carters.onTheWay(counter)) seen[0] = true;
            String phase = io.github.marcbalastegui.busybusiness.world.Carters.phase(counter);
            if (phase != null && !phases.contains(phase)) phases.add(phase);
            if ("UNLOADING".equals(phase)) seen[1] = true;
            if (phase != null && !phase.equals("SCOUTING")) {
                trips.add(io.github.marcbalastegui.busybusiness.world.Carters.describe(counter));
                speed[0] = Math.max(speed[0], io.github.marcbalastegui.busybusiness.world.Carters.pace(counter));
            }
        });
        helper.succeedWhen(() -> {
            helper.assertTrue(seen[0], "a carter set off: "
                    + io.github.marcbalastegui.busybusiness.world.Carters.lastProblem + "; bounds " + sx + "x" + sz);
            helper.assertTrue(seen[1], "he walked up to the storeroom and unloaded there: " + phases + " "
                    + io.github.marcbalastegui.busybusiness.world.Carters.lastProblem);
            helper.assertTrue(io.github.marcbalastegui.busybusiness.world.Carters.furthest < 1.8, "no further than a block from it: " + io.github.marcbalastegui.busybusiness.world.Carters.furthest);
            helper.assertTrue(entry.onCart.isEmpty(), "the mule is unloaded");
            helper.assertTrue(room.countItem(Items.BREAD) == before + 10,
                    "the bread is in the storeroom: " + room.countItem(Items.BREAD));
            helper.assertTrue(!io.github.marcbalastegui.busybusiness.world.Carters.onTheWay(counter), "and he has gone");
            helper.assertTrue(Math.abs(speed[0] - (shod ? 0.78 : 0.6)) < 0.001, "how fast he goes: " + speed[0]);
            helper.assertTrue(trips.stream().allMatch(t -> t.startsWith(company.isEmpty() ? "1 mules, no cart"
                    : "2 mules, cart ")), "with what he should: " + trips);
            for (String t : trips) {
                if (company.isEmpty()) continue;
                double behind = Double.parseDouble(t.substring("2 mules, cart ".length(), t.indexOf(" behind")));
                int mule = Integer.parseInt(t.replaceAll(".*furthest mule (\\d+),.*", "$1"));
                helper.assertTrue(mule <= 8, "the mules keep up with the carter: " + trips);
                helper.assertTrue(behind < 3.5, "the cart keeps up with the mules: " + trips);
            }
            var left = level.getEntitiesOfClass(net.minecraft.world.entity.Entity.class,
                    new net.minecraft.world.phys.AABB(counter).inflate(40), e -> e instanceof net.minecraft.world.entity.Display.BlockDisplay
                            || e instanceof net.minecraft.world.entity.animal.horse.Mule);
            helper.assertTrue(left.isEmpty(), "nothing left behind: " + left);
            // The new bread is not topped up onto yesterday's: each day's bread in its own stack, oldest first.
            java.util.List<Integer> stacks = new java.util.ArrayList<>();
            for (int i = 0; i < room.getContainerSize(); i++) {
                if (room.getItem(i).is(Items.BREAD)) stacks.add(room.getItem(i).getCount());
            }
            helper.assertTrue(stacks.equals(java.util.List.of(5, 10)), "yesterday's and today's apart: " + stacks);
            io.github.marcbalastegui.busybusiness.world.Carters.startDistances = new int[] {18, 12, 8, 5};
        });
    }

    @GameTest(template = "floor", batch = "busybusiness_6")
    public static void theDesksAreJobSites(GameTestHelper helper) {
        Block[] desks = {ModContent.AGENCY_DESK.get(), ModContent.BANK_DESK.get(), ModContent.TOWN_HALL_DESK.get(),
                ModContent.FARM_STATION.get(), ModContent.BAKERY_STATION.get(), ModContent.QUARRY_STATION.get(),
                ModContent.FORGE_STATION.get()};
        VillagerProfession[] trades = {ModContent.CLERK.get(), ModContent.BANKER.get(), ModContent.MAYOR.get(),
                ModContent.FARM_HAND.get(), ModContent.BAKER.get(), ModContent.QUARRYMAN.get(), ModContent.FOUNDRY_HAND.get()};
        for (int i = 0; i < desks.length; i++) {
            var poi = PoiTypes.forState(desks[i].defaultBlockState());
            helper.assertTrue(poi.isPresent(), desks[i] + " should be a point of interest");
            helper.assertTrue(poi.get().is(PoiTypeTags.ACQUIRABLE_JOB_SITE), "jobless villagers should take " + desks[i]);
            helper.assertTrue(trades[i].heldJobSite().test(poi.get()), "it is the " + trades[i] + "'s job site");
        }
        helper.succeed();
    }

    @GameTest(template = "floor", batch = "busybusiness_26")
    public static void theKioskSellsTheMagnifier(GameTestHelper helper) {
        var level = helper.getLevel();
        Villager old = villager(helper, 4, 4, ModContent.PEDDLER.get());
        var offers = old.getOffers();
        helper.assertTrue(offers.size() == 1, "one thing for sale: " + offers.size());
        var offer = offers.get(0);
        helper.assertTrue(offer.getResult().is(ModContent.MAGNIFIER.get()), "the magnifier");
        for (int i = 0; i < 50; i++) offer.increaseUses();
        offer.updateDemand();
        helper.assertTrue(!offer.isOutOfStock() && offer.getCostA().is(Items.EMERALD) && offer.getCostA().getCount() == 5,
                "always for 5 emeralds: " + offer.getCostA());
        // On market day the exclusive one too, for emeralds and a normal magnifier; the next day it is put away.
        io.github.marcbalastegui.busybusiness.world.Vendors.sellsExclusive(old, true);
        io.github.marcbalastegui.busybusiness.world.Vendors.sellsExclusive(old, true);
        helper.assertTrue(offers.size() == 2 && offers.get(1).getResult().is(ModContent.EXCLUSIVE_MAGNIFIER.get())
                && offers.get(1).getCostB().is(ModContent.MAGNIFIER.get()), "the exclusive one on market day, once");
        // Fake emeralds pass, if there are enough.
        var exclusive = offers.get(1);
        ItemStack normal = new ItemStack(ModContent.MAGNIFIER.get());
        int cost = exclusive.getCostA().getCount();
        helper.assertTrue(!exclusive.satisfiedBy(new ItemStack(ModContent.FAKE_EMERALD.get(), cost - 1), normal), "too few");
        ItemStack fakes = new ItemStack(ModContent.FAKE_EMERALD.get(), cost + 1);
        helper.assertTrue(exclusive.take(fakes, normal) && fakes.getCount() == 1 && normal.isEmpty(), "paid with fakes");
        io.github.marcbalastegui.busybusiness.world.Vendors.sellsExclusive(old, false);
        helper.assertTrue(offers.size() == 1, "and not the day after");

        // Some villages have it, and never two.
        int villages = 0;
        int with = 0;
        for (int i = 0; i < 60; i++) {
            var start = village(level, net.minecraft.world.level.levelgen.structure.BuiltinStructures.VILLAGE_PLAINS,
                    new net.minecraft.world.level.ChunkPos(5000 + i * 23, 5000));
            if (offices(start).isEmpty()) continue;
            villages++;
            long n = start.getPieces().stream().filter(p -> p instanceof
                    net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece pe
                    && io.github.marcbalastegui.busybusiness.world.Kiosk.isKiosk(pe.getElement())).count();
            helper.assertTrue(n <= 1, "never two kiosks");
            with += (int) n;
        }
        helper.assertTrue(with * 6 >= villages && with * 2 <= villages, "some villages have a kiosk: " + with + " of " + villages);
        helper.succeed();
    }

    /** What the player sees through the magnifier looking at this spot: the cards as plain text, small ones left out. */
    private static String through(ServerPlayer player, net.minecraft.world.phys.Vec3 at) {
        player.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, at);
        StringBuilder out = new StringBuilder();
        var page = new io.github.marcbalastegui.busybusiness.network.MagnifierPayload(
                io.github.marcbalastegui.busybusiness.world.Magnifier.cards(player));
        var buf = new net.minecraft.network.RegistryFriendlyByteBuf(io.netty.buffer.Unpooled.buffer(),
                player.level().registryAccess());
        io.github.marcbalastegui.busybusiness.network.MagnifierPayload.CODEC.encode(buf, page);
        if (!io.github.marcbalastegui.busybusiness.network.MagnifierPayload.CODEC.decode(buf).equals(page)) {
            return "the cards do not reach the player whole: " + page;
        }
        for (var c : page.cards()) {
            if (c.small()) continue;
            for (var r : c.rows()) {
                out.append('[').append(r.icon()).append(r.items()).append(' ');
                if (r.text().getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents t) {
                    out.append(t.getKey().replace("busybusiness.magnifier.", ""))
                            .append(java.util.Arrays.toString(t.getArgs()));
                } else {
                    out.append(r.text().getString());
                }
                out.append(']');
            }
        }
        return out.toString();
    }

    @GameTest(template = "floor", batch = "busybusiness_27")
    public static void theMagnifierShowsWhatIsHidden(GameTestHelper helper) {
        var level = helper.getLevel();
        freshVillage(helper, 4, 4);
        Villager farmer = villager(helper, 6, 3, VillagerProfession.FARMER);
        Villager clerk = villager(helper, 7, 2, ModContent.CLERK.get());
        Villager banker = villager(helper, 5, 5, ModContent.BANKER.get());
        Villager mayor = villager(helper, 5, 6, ModContent.MAYOR.get());
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        BlockPos counter = breadShopOnAStall(helper, player, clerk, banker, mayor, "Lupa");
        for (BlockPos p : BlockPos.betweenClosed(1, 1, 2, 2, 1, 3)) { // stall stones stand in the way
            helper.setBlock(p.immutable(), Blocks.AIR);
        }
        player.setPos(net.minecraft.world.phys.Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(1, 1, 3))));
        ShopWorld world = ShopWorld.get(level);
        var v = villageOf(world, player);
        var shop = world.shops().get(counter).shop;

        String seen = through(player, farmer.getEyePosition());
        helper.assertTrue(seen.contains("[purse[minecraft:emerald] 5.00]"), "the farmer's purse: " + seen);
        helper.assertTrue(seen.contains("[needs") && seen.contains("opinion.unknown"), "needs and opinion: " + seen);
        helper.assertTrue(seen.contains("[[minecraft:bread] makes"), "what they make: " + seen);

        seen = through(player, net.minecraft.world.phys.Vec3.atCenterOf(counter));
        helper.assertTrue(seen.contains("sold[0]") && seen.contains("customers[0]") && seen.contains("presence[")
                && seen.contains("reach[") && seen.contains("reputation[0]"), "the counter: " + seen);
        BlockPos room = helper.absolutePos(new BlockPos(2, 1, 1));
        seen = through(player, net.minecraft.world.phys.Vec3.atCenterOf(room));
        helper.assertTrue(seen.contains("fresh[64]") && seen.contains("no_delivery"), "64 loaves just put in: " + seen);

        player.getInventory().add(new ItemStack(Items.EMERALD, 30));
        helper.assertTrue(BankService.deposit(level, banker, player, 30).ok(), "money in");
        helper.assertTrue(SupplyService.sign(level, clerk, player, farmer.getUUID(), "minecraft:bread", counter, 3, 2)
                .ok(), "a contract");
        seen = through(player, farmer.getEyePosition());
        helper.assertTrue(seen.contains("contract[3]"), "the farmer brings 3 a day: " + seen);
        ShopService.liveDays(level, world, v, 1, 0.0);
        seen = through(player, net.minecraft.world.phys.Vec3.atCenterOf(room));
        helper.assertTrue(seen.contains("[cart[minecraft:bread] in_hours["), "more bread at dawn: " + seen);
        int stock = shop.stockOf("minecraft:bread");
        for (int i = 0; i < 9 && !seen.contains("today["); i++) {
            ShopService.liveDays(level, world, v, 1, 0.0);
            seen = through(player, net.minecraft.world.phys.Vec3.atCenterOf(room));
        }
        helper.assertTrue(stock > 0 && seen.contains("today["), "the old bread goes off tonight: " + seen);

        var link = io.github.marcbalastegui.busybusiness.world.Magnifier.link(player, room);
        helper.assertTrue(link != null && link.counter().equals(counter) && link.storerooms().equals(java.util.List.of(room)),
                "the line from the storeroom: " + link);
        helper.assertTrue(link.equals(io.github.marcbalastegui.busybusiness.world.Magnifier.link(player, counter)),
                "and from the counter, the same");

        // Somebody else sees the shop's reputation, but not its figures nor its storeroom.
        ServerPlayer other = helper.makeMockServerPlayerInLevel();
        other.setPos(player.position());
        player.setPos(player.position().add(5, 0, 3)); // out of the way
        helper.assertTrue(!other.getUUID().equals(world.shops().get(counter).owner), "two different players");
        seen = through(other, net.minecraft.world.phys.Vec3.atCenterOf(counter));
        helper.assertTrue(seen.contains("reputation[") && !seen.contains("sold["), "another player: " + seen);
        helper.assertTrue(through(other, net.minecraft.world.phys.Vec3.atCenterOf(room)).isEmpty(), "nothing inside");
        helper.succeed();
    }

    /** Whether a message reaches the player as it was sent. */
    private static <T> boolean arrives(ServerPlayer player,
                                       net.minecraft.network.codec.StreamCodec<net.minecraft.network.RegistryFriendlyByteBuf, T> codec, T sent) {
        var buf = new net.minecraft.network.RegistryFriendlyByteBuf(io.netty.buffer.Unpooled.buffer(),
                player.level().registryAccess());
        codec.encode(buf, sent);
        return codec.decode(buf).equals(sent) && buf.readableBytes() == 0;
    }

    @GameTest(template = "floor", batch = "busybusiness_28")
    public static void theMagnifierSumsUpTheVillageAndFollowsAVillager(GameTestHelper helper) {
        var level = helper.getLevel();
        freshVillage(helper, 4, 4);
        Villager smith = villager(helper, 6, 3, VillagerProfession.TOOLSMITH);
        Villager clerk = villager(helper, 7, 2, ModContent.CLERK.get());
        Villager banker = villager(helper, 5, 5, ModContent.BANKER.get());
        Villager mayor = villager(helper, 5, 6, ModContent.MAYOR.get());
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        BlockPos counter = breadShopOnAStall(helper, player, clerk, banker, mayor, "Resumen");
        player.setPos(net.minecraft.world.phys.Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(3, 1, 3))));
        ShopWorld world = ShopWorld.get(level);
        var v = villageOf(world, player);
        var shop = world.shops().get(counter).shop;

        var page = io.github.marcbalastegui.busybusiness.world.Analyst.overview(player).orElseThrow();
        helper.assertTrue(arrives(player, io.github.marcbalastegui.busybusiness.network.OverviewPayload.CODEC, page), "the village reaches the player whole");
        helper.assertTrue(page.villagers() == v.village.villagers().size() && page.villagers() >= 4
                && page.treasury() == v.village.treasury() && page.average() > 0, "its money: " + page);
        helper.assertTrue(page.prices().size() == BusyBusiness.CATALOG.goods().size(), "every price");
        helper.assertTrue(page.land().stream().anyMatch(l -> l.mine()), "the player's stall on the map");
        helper.assertTrue(page.spare().stream().anyMatch(a -> a.good().equals("minecraft:bread")), "64 loaves are too many: " + page.spare());
        helper.assertTrue(page.diary().getString().isEmpty(), "nobody followed yet");

        helper.assertTrue(!io.github.marcbalastegui.busybusiness.world.Analyst.follow(player, java.util.UUID.randomUUID()), "nobody by that name");
        helper.assertTrue(io.github.marcbalastegui.busybusiness.world.Analyst.follow(player, smith.getUUID()), "following the smith");
        var diary = io.github.marcbalastegui.busybusiness.world.Analyst.diary(player).orElseThrow();
        helper.assertTrue(!diary.closed() && diary.lines().isEmpty() && diary.purse() == diary.now(), "nothing yet: " + diary);

        // A very dear loaf: the smith leaves without it, and the diary says so. A fair one another day is bought.
        shop.setPrice("minecraft:bread", 9000);
        shop.setStaffed(true);
        ShopService.liveDays(level, world, v, 1, 1.0);
        diary = io.github.marcbalastegui.busybusiness.world.Analyst.diary(player).orElseThrow();
        helper.assertTrue(diary.closed() && diary.now() == v.village.villager(smith.getUUID()).orElseThrow().purse(),
                "the whole day, to the cent: " + diary);
        helper.assertTrue(diary.lines().stream().anyMatch(l -> l.cents() > 0) && diary.purchases() == 0, "earned, not bought: " + diary);
        helper.assertTrue(arrives(player, io.github.marcbalastegui.busybusiness.network.DiaryPayload.CODEC, diary), "the diary reaches the player whole");

        shop.setPrice("minecraft:bread", 50);
        helper.assertTrue(io.github.marcbalastegui.busybusiness.world.Analyst.follow(player, smith.getUUID()), "again");
        for (int i = 0; i < 5; i++) ShopService.liveDays(level, world, v, 1, 1.0);
        ShopWorld back = ShopWorld.load(world.save(new CompoundTag(), level.registryAccess()));
        helper.assertTrue(back.villages().get(v.bell).village.diary(player.getUUID()).orElseThrow().entries()
                .equals(v.village.diary(player.getUUID()).orElseThrow().entries()), "saved with the world");
        helper.assertTrue(back.villages().get(v.bell).village.lonja().yesterday().equals(v.village.lonja().yesterday()),
                "and yesterday's prices");

        // Crouching and using the magnifier marks the clerk instead of opening the agency.
        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(ModContent.MAGNIFIER.get()));
        player.setShiftKeyDown(true);
        var use = new net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.EntityInteract(player,
                net.minecraft.world.InteractionHand.MAIN_HAND, clerk);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(use);
        helper.assertTrue(use.isCanceled() && v.village.diary(player.getUUID()).orElseThrow().villager().equals(clerk.getUUID()),
                "following the clerk");
        helper.succeed();
    }

    @GameTest(template = "floor", batch = "busybusiness_gestures", timeoutTicks = 200)
    public static void aNeighbourWavesToWhoTheyLikeAndNotToAStranger(GameTestHelper helper) {
        var level = helper.getLevel();
        level.setDayTime(3000);
        BlockPos bell = meadow(level, 51600, 16600);
        for (int x = -1; x <= 1; x++) {
            for (int z = -1; z <= 1; z++) level.setChunkForced((bell.getX() >> 4) + x, (bell.getZ() >> 4) + z, true);
        }
        io.github.marcbalastegui.busybusiness.world.Market.automatic = false;
        io.github.marcbalastegui.busybusiness.world.Neighbours.automatic = false;
        io.github.marcbalastegui.busybusiness.world.Neighbours.peopleChange = false;
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.setPos(bell.getX() + 0.5, bell.getY(), bell.getZ() + 3.5);
        // They stand still, both at the same distance and in full view.
        Villager friend = EntityType.VILLAGER.create(level), other = EntityType.VILLAGER.create(level);
        int side = -2;
        for (Villager x : List.of(friend, other)) {
            x.setNoAi(true);
            x.moveTo(bell.getX() + 0.5 + side, bell.getY(), bell.getZ() + 6.5);
            level.addFreshEntity(x);
            side = 2;
        }
        var world = ShopWorld.get(level);
        var sent = new io.github.marcbalastegui.busybusiness.network.GesturePayload(friend.getId(),
                io.github.marcbalastegui.busybusiness.world.Gesture.HOLD, 77, Items.BREAD);
        helper.assertTrue(arrives(player, io.github.marcbalastegui.busybusiness.network.GesturePayload.CODEC, sent), "it reaches the player whole");
        var step = new Object() { boolean met; };
        helper.succeedWhen(() -> {
            if (!step.met) {
                io.github.marcbalastegui.busybusiness.world.Analyst.follow(player, friend.getUUID());
                var v = world.villages().get(bell);
                helper.assertTrue(v != null, "the village is known");
                io.github.marcbalastegui.busybusiness.world.Neighbours.start(level, v);
                helper.assertTrue(v.life.person(friend.getUUID()).isPresent(), "the friend lives there");
                v.life.standing().touch(player.getUUID(), friend.getUUID(), 40);
                step.met = true;
            }
            helper.assertTrue(io.github.marcbalastegui.busybusiness.world.Gestures.of(friend).orElse(null)
                    == io.github.marcbalastegui.busybusiness.world.Gesture.WAVE, "the friend waves");
            helper.assertTrue(io.github.marcbalastegui.busybusiness.world.Gestures.of(other).isEmpty(), "the other does not");
        });
    }

    @GameTest(template = "floor", batch = "busybusiness_errands", timeoutTicks = 1200)
    public static void aNeighbourVisitsAnotherAndBothGoBackToTheirOwn(GameTestHelper helper) {
        var level = helper.getLevel();
        level.setDayTime(3000);
        BlockPos bell = meadow(level, 51600, 20600);
        for (int x = -2; x <= 2; x++) {
            for (int z = -2; z <= 2; z++) level.setChunkForced((bell.getX() >> 4) + x, (bell.getZ() >> 4) + z, true);
        }
        io.github.marcbalastegui.busybusiness.world.Market.automatic = false;
        io.github.marcbalastegui.busybusiness.world.Neighbours.automatic = false;
        io.github.marcbalastegui.busybusiness.world.Neighbours.peopleChange = false;
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.setPos(bell.getX() + 0.5, bell.getY(), bell.getZ() + 3.5);
        Villager walks = EntityType.VILLAGER.create(level), waits = EntityType.VILLAGER.create(level);
        walks.moveTo(bell.getX() - 11.5, bell.getY(), bell.getZ() + 6.5);
        waits.moveTo(bell.getX() + 8.5, bell.getY(), bell.getZ() + 6.5);
        for (Villager x : List.of(walks, waits)) {
            x.setVillagerData(x.getVillagerData().setProfession(VillagerProfession.NITWIT));
            level.addFreshEntity(x);
        }
        var visits = io.github.marcbalastegui.busybusiness.world.Rounds.Kind.VISIT;
        int before = io.github.marcbalastegui.busybusiness.world.Rounds.count(visits)[0];
        var step = new Object() { boolean sent; };
        helper.succeedWhen(() -> {
            if (!step.sent) {
                io.github.marcbalastegui.busybusiness.world.Analyst.follow(player, walks.getUUID());
                var v = ShopWorld.get(level).villages().get(bell);
                helper.assertTrue(v != null, "the village is known");
                io.github.marcbalastegui.busybusiness.world.Neighbours.start(level, v);
                io.github.marcbalastegui.busybusiness.world.Rounds.visit(level, v, walks, waits);
                step.sent = true;
            }
            helper.assertTrue(io.github.marcbalastegui.busybusiness.world.Rounds.count(visits)[0] == before + 1, "the visit ends well");
            helper.assertTrue(walks.distanceTo(waits) < 6, "they met");
            helper.assertTrue(!io.github.marcbalastegui.busybusiness.world.Rounds.isBusy(walks.getUUID())
                    && !io.github.marcbalastegui.busybusiness.world.Rounds.isBusy(waits.getUUID()), "and are free again");
        });
    }

    @GameTest(template = "floor", batch = "busybusiness_ambience", timeoutTicks = 600)
    public static void theSquareMurmursTheBellTellsTheHourAndNobodyHides(GameTestHelper helper) {
        var level = helper.getLevel();
        level.setDayTime(5900);
        BlockPos bell = meadow(level, 52600, 20600);
        for (int x = -2; x <= 2; x++) {
            for (int z = -2; z <= 2; z++) level.setChunkForced((bell.getX() >> 4) + x, (bell.getZ() >> 4) + z, true);
        }
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.setPos(bell.getX() + 0.5, bell.getY(), bell.getZ() + 6.5);
        List<Villager> people = new java.util.ArrayList<>();
        for (int i = 0; i < 6; i++) {
            Villager x = EntityType.VILLAGER.create(level);
            x.setVillagerData(x.getVillagerData().setProfession(VillagerProfession.NITWIT));
            if (i > 3) x.setAge(-24000);
            x.setNoAi(true); // they stay together
            x.moveTo(bell.getX() + 2.5 + i % 2, bell.getY(), bell.getZ() + 2.5 + i / 2);
            level.addFreshEntity(x);
            people.add(x);
        }
        var kinds = io.github.marcbalastegui.busybusiness.world.Ambience.Kind.values();
        var before = new java.util.EnumMap<io.github.marcbalastegui.busybusiness.world.Ambience.Kind, Integer>(
                io.github.marcbalastegui.busybusiness.world.Ambience.Kind.class);
        for (var k : kinds) before.put(k, io.github.marcbalastegui.busybusiness.world.Ambience.count(k));
        var step = new Object() { boolean known; };
        helper.succeedWhen(() -> {
            if (!step.known) {
                io.github.marcbalastegui.busybusiness.world.Analyst.follow(player, people.get(0).getUUID());
                var v = ShopWorld.get(level).villages().get(bell);
                helper.assertTrue(v != null, "the village is known");
                io.github.marcbalastegui.busybusiness.world.Neighbours.start(level, v);
                step.known = true;
                level.setDayTime(5985);
            }
            for (var k : List.of(io.github.marcbalastegui.busybusiness.world.Ambience.Kind.MURMUR,
                    io.github.marcbalastegui.busybusiness.world.Ambience.Kind.CHILDREN,
                    io.github.marcbalastegui.busybusiness.world.Ambience.Kind.BELL)) {
                helper.assertTrue(io.github.marcbalastegui.busybusiness.world.Ambience.count(k) > before.get(k), k + " is heard");
            }
            helper.assertTrue(people.stream().noneMatch(x -> x.getBrain().hasMemoryValue(
                    net.minecraft.world.entity.ai.memory.MemoryModuleType.HEARD_BELL_TIME)), "the hour is not an alarm");
        });
    }

    @GameTest(template = "floor", batch = "busybusiness_voices")
    public static void aSmithSpeaksLowerThanABakerAndEachAlwaysTheSame(GameTestHelper helper) {
        var level = helper.getLevel();
        Villager smith = EntityType.VILLAGER.create(level), baker = EntityType.VILLAGER.create(level);
        smith.setVillagerData(smith.getVillagerData().setProfession(VillagerProfession.ARMORER));
        baker.setVillagerData(baker.getVillagerData().setProfession(ModContent.BAKER.get()));
        smith.setPos(helper.absoluteVec(new net.minecraft.world.phys.Vec3(1.3, 2, 1.4)));
        level.addFreshEntity(smith);
        float low = io.github.marcbalastegui.busybusiness.world.Ambience.voice(smith);
        helper.assertTrue(low < io.github.marcbalastegui.busybusiness.world.Ambience.voice(baker), "each trade its voice");
        var said = net.minecraft.core.registries.BuiltInRegistries.SOUND_EVENT.wrapAsHolder(
                net.minecraft.sounds.SoundEvents.VILLAGER_AMBIENT);
        var own = net.neoforged.neoforge.event.EventHooks.onPlaySoundAtPosition(level, smith.getX(), smith.getY(), smith.getZ(),
                said, net.minecraft.sounds.SoundSource.NEUTRAL, 1, 1);
        helper.assertTrue(Math.abs(own.getNewPitch() - low) < 1e-4, "what they say comes out in it");
        var scene = net.neoforged.neoforge.event.EventHooks.onPlaySoundAtPosition(level, smith.getX(), smith.getY() + 0.5, smith.getZ(),
                said, net.minecraft.sounds.SoundSource.NEUTRAL, 1, 0.5f);
        helper.assertTrue(scene.getNewPitch() == 0.5f, "a scene keeps the voice it chose");
        smith.discard();
        helper.succeed();
    }

    /** Saved sitting and not let back in, as the beerman is: their seat counted them for ever, and nobody sat there again. */
    @GameTest(template = "floor", batch = "busybusiness_ghost_seat", timeoutTicks = 100)
    public static void aSeatIsFreeAgainWhenWhoSatThereDoesNotComeBack(GameTestHelper helper) {
        var level = helper.getLevel();
        BlockPos at = helper.absolutePos(new BlockPos(1, 2, 1));
        var seat = new net.minecraft.world.entity.decoration.ArmorStand(level, at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
        seat.setNoGravity(true);
        seat.addTag(io.github.marcbalastegui.busybusiness.world.Town.SEAT);
        level.addFreshEntity(seat);
        Villager gone = EntityType.VILLAGER.create(level); // never in the world
        gone.setPos(seat.position());
        gone.startRiding(seat, true);
        helper.assertTrue(seat.isVehicle(), "somebody on it");
        helper.succeedWhen(() -> helper.assertTrue(seat.isRemoved(), "the seat of who is not there goes"));
    }

    /** Between two banks too high to climb a villager would stay in the river until they drown: they are helped out. */
    @GameTest(template = "floor", batch = "busybusiness_river", timeoutTicks = 200)
    public static void whoFallsInTheRiverIsHelpedOut(GameTestHelper helper) {
        var level = helper.getLevel();
        BlockPos bell = meadow(level, 64600, 12600);
        level.setChunkForced((bell.getX() + 9) >> 4, bell.getZ() >> 4, true);
        for (BlockPos p : BlockPos.betweenClosed(bell.offset(9, -5, -4), bell.offset(10, -1, 4))) {
            level.setBlockAndUpdate(p, (p.getY() < bell.getY() - 2 ? Blocks.WATER : Blocks.AIR).defaultBlockState());
        }
        Villager mc = EntityType.VILLAGER.create(level);
        mc.setNoAi(true);
        mc.moveTo(bell.getX() + 9.5, bell.getY() - 3.5, bell.getZ() + 0.5);
        level.addFreshEntity(mc);
        helper.succeedWhen(() -> {
            helper.assertTrue(mc.isInWater(), "in the river");
            for (int i = 1; i < io.github.marcbalastegui.busybusiness.world.Rescue.PATIENCE; i++) {
                helper.assertFalse(io.github.marcbalastegui.busybusiness.world.Rescue.mind(level, mc, bell), "not at once");
            }
            helper.assertTrue(io.github.marcbalastegui.busybusiness.world.Rescue.mind(level, mc, bell), "helped out");
            helper.assertTrue(mc.getY() >= bell.getY() && mc.getX() < bell.getX() + 9, "on the bank, on the side of the bell: " + mc.position());
            helper.assertTrue(mc.getPathfindingMalus(net.minecraft.world.level.pathfinder.PathType.WATER) > 8, "and not back through the water");
            mc.discard();
            level.setChunkForced((bell.getX() + 9) >> 4, bell.getZ() >> 4, false);
        });
    }

    /** Whoever comes to a stall walks up to it and stands there: nothing throws them back from the counter (Marc, 25 Dec). */
    @GameTest(template = "floor", batch = "busybusiness_calm_customers", timeoutTicks = 1600)
    public static void customersStandStillAtAStall(GameTestHelper helper) {
        var level = helper.getLevel();
        BlockPos bell = meadow(level, 68600, 12600);
        for (int x = -4; x <= 4; x++) {
            for (int z = -4; z <= 4; z++) level.setChunkForced((bell.getX() >> 4) + x, (bell.getZ() >> 4) + z, true);
        }
        io.github.marcbalastegui.busybusiness.world.Market.automatic = false;
        io.github.marcbalastegui.busybusiness.world.Neighbours.automatic = false;
        io.github.marcbalastegui.busybusiness.world.Neighbours.peopleChange = false;
        level.setDayTime(Math.floorDiv(level.getDayTime(), 24000L) * 24000L + 1500);
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.setPos(bell.getX() + 0.5, bell.getY(), bell.getZ() + 3.5);
        List<Villager> people = new java.util.ArrayList<>();
        for (int i = 0; i < 24; i++) {
            Villager x = EntityType.VILLAGER.create(level);
            x.setVillagerData(x.getVillagerData().setProfession(i == 0 ? ModContent.MAYOR.get() : VillagerProfession.NITWIT));
            x.moveTo(bell.getX() - 6 + i % 12, bell.getY(), bell.getZ() - 5 - i / 12);
            level.addFreshEntity(x);
            people.add(x);
        }
        ShopWorld world = ShopWorld.get(level);
        java.util.Map<java.util.UUID, net.minecraft.world.phys.Vec3> before = new java.util.HashMap<>();
        var step = new Object() { int n, ticks, thrown, turns, round, still; String where = ""; };
        java.util.Map<java.util.UUID, Double> way = new java.util.HashMap<>();
        java.util.Set<java.util.UUID> settling = new java.util.HashSet<>();
        helper.onEachTick(() -> {
            if (step.n == 0) io.github.marcbalastegui.busybusiness.world.Analyst.follow(player, people.get(0).getUUID());
            var v = world.villages().get(bell);
            if (v == null || v.village.villagers().size() < 24) return;
            if (step.n == 0) {
                io.github.marcbalastegui.busybusiness.world.Market.build(level, v).orElseThrow();
                io.github.marcbalastegui.busybusiness.world.Neighbours.start(level, v);
                io.github.marcbalastegui.busybusiness.world.CustomerVisits.arrivalChance = 1;
                step.n = 1;
            }
            var store = v.life.stores().all().get(0);
            BlockPos counter = v.market.counter(0, 1);
            var out = net.minecraft.world.phys.Vec3.atLowerCornerOf(v.market.aisle(0).getNormal());
            for (Villager x : people) {
                var was = before.put(x.getUUID(), x.position());
                var from = x.position().subtract(net.minecraft.world.phys.Vec3.atBottomCenterOf(counter));
                if (was == null || !io.github.marcbalastegui.busybusiness.world.CustomerVisits.isWaiting(x.getUUID())
                        || from.horizontalDistance() > 1.9 || from.dot(out) < 0.5 || Math.abs(from.y) > 0.5) {
                    way.remove(x.getUUID());
                    continue;
                }
                double moved = x.position().subtract(was).dot(out);
                if (moved > 0.2) { // further in a tick than anybody walks: they were thrown back
                    step.thrown++;
                    step.where = x.position() + " from " + was;
                }
                boolean settled = io.github.marcbalastegui.busybusiness.world.CustomerVisits.standsFirm(x.getUUID());
                boolean already = settled ? !settling.add(x.getUUID()) : false;
                if (!settled) settling.remove(x.getUUID());
                if (Math.abs(moved) > 0.02) {
                    Double last = way.put(x.getUUID(), moved);
                    if (last != null && last * moved < 0) {
                        // Out and in again to go round somebody is one thing; in their place, another.
                        if (already) step.turns++;
                        else step.round++;
                    }
                } else if (x.position().closerThan(was, 0.001)) step.still++;
            }
            if (++step.ticks > 900 && store.shop().today().totalUnitsSold() >= 3 && step.still > 400) step.n = 2;
        });
        helper.succeedWhen(() -> {
            helper.assertTrue(step.n == 2, "not all have bought yet: still for " + step.still + ", thrown " + step.thrown + ", turns " + step.turns);
            BusyBusiness.LOGGER.info("Customers at the stall: thrown back {}, to and fro {}, round the others {}, still {} ticks", step.thrown, step.turns, step.round, step.still);
            io.github.marcbalastegui.busybusiness.world.CustomerVisits.arrivalChance = 0.08;
            people.forEach(net.minecraft.world.entity.Entity::discard);
            world.forgetVillage(bell);
            for (int x = -4; x <= 4; x++) {
                for (int z = -4; z <= 4; z++) level.setChunkForced((bell.getX() >> 4) + x, (bell.getZ() >> 4) + z, false);
            }
            if (step.thrown > 0) helper.fail("thrown back from the counter " + step.thrown + " times, " + step.where);
            if (step.round > 12) helper.fail("round the others " + step.round + " times");
            if (step.turns > 3) helper.fail("to and fro before the counter " + step.turns + " times");
        });
    }

    /** Sets up a village of so many people on a meadow at this hour, all in chunks that tick; the first is the mayor. */
    static List<Villager> hamlet(GameTestHelper helper, BlockPos bell, int people, int hour) {
        var level = helper.getLevel();
        for (int x = -4; x <= 4; x++) {
            for (int z = -4; z <= 4; z++) level.setChunkForced((bell.getX() >> 4) + x, (bell.getZ() >> 4) + z, true);
        }
        io.github.marcbalastegui.busybusiness.world.Market.automatic = false;
        io.github.marcbalastegui.busybusiness.world.Neighbours.automatic = false;
        io.github.marcbalastegui.busybusiness.world.Neighbours.peopleChange = false;
        level.setDayTime(Math.floorDiv(level.getDayTime(), 24000L) * 24000L + hour);
        // The world of the tests is kept: a run cut short leaves its people here.
        level.getEntitiesOfClass(Villager.class, around(bell)).forEach(net.minecraft.world.entity.Entity::discard);
        List<Villager> out = new java.util.ArrayList<>();
        for (int i = 0; i < people; i++) {
            Villager x = EntityType.VILLAGER.create(level);
            x.setVillagerData(x.getVillagerData().setProfession(i == 0 ? ModContent.MAYOR.get() : VillagerProfession.NITWIT));
            x.moveTo(bell.getX() - 6 + i % 12 + 0.5, bell.getY(), bell.getZ() - 5 - i / 12 + 0.5);
            level.addFreshEntity(x);
            out.add(x);
        }
        return out;
    }

    static void raze(GameTestHelper helper, BlockPos bell) {
        var level = helper.getLevel();
        level.getEntitiesOfClass(Villager.class, around(bell)).forEach(net.minecraft.world.entity.Entity::discard);
        ShopWorld.get(level).forgetVillage(bell);
        for (int x = -4; x <= 4; x++) {
            for (int z = -4; z <= 4; z++) level.setChunkForced((bell.getX() >> 4) + x, (bell.getZ() >> 4) + z, false);
        }
    }

    /** From the plants of a balcony they cannot get over its fence and fall to the street (Marc, 25 Dec). */
    @GameTest(template = "floor", batch = "busybusiness_balcony", timeoutTicks = 200)
    public static void nobodyClimbsOverTheFenceOfABalcony(GameTestHelper helper) {
        var level = helper.getLevel();
        BlockPos bell = meadow(level, 72600, 12600);
        level.setChunkForced(bell.getX() >> 4, bell.getZ() >> 4, true);
        BlockPos floor = bell.offset(2, 5, 2); // a floor five up, 5 by 5, with a planter, its hedge and the fence round it
        for (int x = 0; x < 5; x++) {
            for (int z = 0; z < 5; z++) {
                level.setBlockAndUpdate(floor.offset(x, 0, z), Blocks.STONE.defaultBlockState());
                if (x % 4 != 0 && z % 4 != 0) continue;
                level.setBlockAndUpdate(floor.offset(x, 1, z), Blocks.BRICKS.defaultBlockState());
                level.setBlockAndUpdate(floor.offset(x, 2, z), Blocks.OAK_FENCE.defaultBlockState());
            }
        }
        level.setBlockAndUpdate(floor.offset(3, 1, 2), Blocks.GRASS_BLOCK.defaultBlockState());
        level.setBlockAndUpdate(floor.offset(3, 2, 2), Blocks.FLOWERING_AZALEA_LEAVES.defaultBlockState()
                .setValue(net.minecraft.world.level.block.LeavesBlock.PERSISTENT, true));
        level.setBlockAndUpdate(floor.offset(3, 1, 3), Blocks.GRASS_BLOCK.defaultBlockState());
        Villager mc = EntityType.VILLAGER.create(level);
        mc.moveTo(floor.getX() + 1.5, floor.getY() + 1, floor.getZ() + 1.5);
        level.addFreshEntity(mc);
        helper.succeedWhen(() -> {
            helper.assertTrue(mc.onGround(), "standing");
            var up = mc.getNavigation().createPath(floor.offset(3, 2, 3), 0);
            helper.assertTrue(up != null && up.canReach(), "onto the planter they may go");
            var over = mc.getNavigation().createPath(floor.offset(4, 3, 2), 0);
            helper.assertTrue(over == null || !over.canReach(), "but not onto the fence: " + over);
            mc.discard();
            for (BlockPos p : BlockPos.betweenClosed(floor, floor.offset(4, 3, 4))) level.setBlock(p, Blocks.AIR.defaultBlockState(), 2 | 16);
            level.setChunkForced(bell.getX() >> 4, bell.getZ() >> 4, false);
        });
    }

    /** The hammer is for whoever stands before the anvil: not on top of it, nor behind a wall's height, nor in the air. */
    @GameTest(template = "floor", batch = "busybusiness_bench", timeoutTicks = 200)
    public static void whoHammersStandsBeforeTheBench(GameTestHelper helper) {
        helper.setBlock(4, 1, 4, Blocks.BLAST_FURNACE);
        BlockPos bench = helper.absolutePos(new BlockPos(4, 1, 4));
        Villager on = helper.spawn(EntityType.VILLAGER, 4, 2, 4), by = helper.spawn(EntityType.VILLAGER, 5, 1, 4), far = helper.spawn(EntityType.VILLAGER, 7, 1, 4);
        for (Villager x : List.of(on, by, far)) x.setVillagerData(x.getVillagerData().setProfession(VillagerProfession.ARMORER));
        on.moveTo(bench.getX() + 0.5, bench.getY() + 1, bench.getZ() + 0.5);
        by.moveTo(bench.getX() + 1.5, bench.getY(), bench.getZ() + 0.5);
        far.moveTo(bench.getX() + 3.5, bench.getY(), bench.getZ() + 0.5);
        var step = new Object() { boolean seen; };
        helper.onEachTick(() -> {
            if (step.seen || !on.onGround() || !by.onGround() || !far.onGround()) return;
            step.seen = true;
            helper.assertTrue(io.github.marcbalastegui.busybusiness.world.Gestures.isBefore(by, bench), "before it, they hammer: " + by.position());
            helper.assertFalse(io.github.marcbalastegui.busybusiness.world.Gestures.isBefore(on, bench), "not on top of it");
            helper.assertFalse(io.github.marcbalastegui.busybusiness.world.Gestures.isBefore(far, bench), "nor from afar");
        });
        helper.succeedWhen(() -> helper.assertTrue(step.seen, "all three on their feet"));
    }

    /** On market day people go from stall to stall, and there are many of them at once (Marc, 25 Dec). */
    @GameTest(template = "floor", batch = "busybusiness_market_day", timeoutTicks = 2400)
    public static void onMarketDayTheMarketIsFull(GameTestHelper helper) {
        var level = helper.getLevel();
        BlockPos bell = meadow(level, 76600, 12600);
        List<Villager> people = hamlet(helper, bell, 24, 1500);
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.setPos(bell.getX() + 0.5, bell.getY(), bell.getZ() + 3.5);
        ShopWorld world = ShopWorld.get(level);
        var step = new Object() { int n, most, about; long at; };
        helper.onEachTick(() -> {
            if (step.n == 0) io.github.marcbalastegui.busybusiness.world.Analyst.follow(player, people.get(0).getUUID());
            var v = world.villages().get(bell);
            if (v == null || v.village.villagers().size() < 24) return;
            if (step.n == 0) {
                io.github.marcbalastegui.busybusiness.world.Market.build(level, v).orElseThrow();
                io.github.marcbalastegui.busybusiness.world.Neighbours.start(level, v);
                io.github.marcbalastegui.busybusiness.world.Vendors.walking = false;
                step.n = 1;
            } else if (step.n == 1) {
                for (int d = 0; d < 8 && !v.life.isMarketDay(ShopService.today(v)); d++) {
                    level.setDayTime(level.getDayTime() + 24000L); // the calendar goes by the world's days
                    ShopService.liveDays(level, world, v, 1, 0.0);
                }
                helper.assertTrue(v.life.isMarketDay(ShopService.today(v)), "it is market day; sellers from outside: " + v.life.stores().vendors().size());
                step.at = level.getGameTime();
                step.n = 2;
            } else {
                step.about = (int) people.stream().filter(x -> java.util.stream.IntStream.range(0, v.market.stalls())
                        .anyMatch(i -> v.market.counter(i, 1).closerToCenterThan(x.position(), 3.2))).count();
                step.most = Math.max(step.most, step.about);
            }
        });
        helper.succeedWhen(() -> {
            var v = world.villages().get(bell);
            helper.assertTrue(step.n == 2 && step.most >= 7, "the most at the stalls at once: " + step.most + ", now " + step.about + ", out "
                    + (v == null ? -1 : io.github.marcbalastegui.busybusiness.world.Rounds.outNow(level, v)));
            BusyBusiness.LOGGER.info("Market day: {} at the stalls at once, after {} ticks; {} sellers from outside", step.most,
                    level.getGameTime() - step.at, v.life.stores().vendors().size());
            io.github.marcbalastegui.busybusiness.world.Vendors.walking = true;
            raze(helper, bell);
        });
    }

    /** A neighbour buys from the dealer, takes it there and then, and ends on the ground until they come round (Marc, 25 Dec). */
    @GameTest(template = "floor", batch = "busybusiness_dealer_customers", timeoutTicks = 2400)
    public static void aNeighbourBuysFromTheDealerAndEndsOnTheGround(GameTestHelper helper) {
        var level = helper.getLevel();
        BlockPos bell = meadow(level, 80600, 12600);
        for (BlockPos p : BlockPos.betweenClosed(bell.offset(14, 0, 14), bell.offset(16, 3, 14))) level.setBlockAndUpdate(p, Blocks.STONE.defaultBlockState());
        List<Villager> people = hamlet(helper, bell, 6, 6000);
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.setPos(bell.getX() + 0.5, bell.getY(), bell.getZ() + 3.5);
        ShopWorld world = ShopWorld.get(level);
        var step = new Object() { int n; Villager who; };
        helper.onEachTick(() -> {
            if (step.n == 0) io.github.marcbalastegui.busybusiness.world.Analyst.follow(player, people.get(0).getUUID());
            var v = world.villages().get(bell);
            if (v == null || v.village.villagers().size() < 6) return;
            if (step.n == 0) {
                io.github.marcbalastegui.busybusiness.world.Neighbours.start(level, v);
                helper.assertTrue(io.github.marcbalastegui.busybusiness.world.Dealer.bring(level, v).isPresent(), "he finds a corner");
                io.github.marcbalastegui.busybusiness.world.Dealer.comes = 1;
                io.github.marcbalastegui.busybusiness.world.Dealer.always = io.github.marcbalastegui.busybusiness.world.Dealer.Effect.DOWN;
                step.n = 1;
            } else if (step.n == 1) {
                step.who = people.stream().filter(x -> io.github.marcbalastegui.busybusiness.world.Dealer.isDown(x.getUUID())).findFirst().orElse(null);
                if (step.who != null) step.n = 2;
            } else if (step.n == 2 && step.who.getDeltaMovement().horizontalDistance() < 0.001) {
                var how = io.github.marcbalastegui.busybusiness.world.Gestures.of(step.who).orElse(null);
                if (how != io.github.marcbalastegui.busybusiness.world.Gesture.LIE && how != io.github.marcbalastegui.busybusiness.world.Gesture.SLUMP) return;
                io.github.marcbalastegui.busybusiness.world.Dealer.comes = 0;
                step.who.hurt(level.damageSources().generic(), 0.5f);
                step.n = 3;
            } else if (step.n == 3 && !io.github.marcbalastegui.busybusiness.world.Dealer.isDown(step.who.getUUID())) step.n = 4;
        });
        helper.succeedWhen(() -> {
            helper.assertTrue(step.n == 4, "bought, down, and up again when hit: got to " + step.n);
            io.github.marcbalastegui.busybusiness.world.Dealer.comes = 0.06;
            io.github.marcbalastegui.busybusiness.world.Dealer.always = null;
            for (BlockPos p : BlockPos.betweenClosed(bell.offset(14, 0, 14), bell.offset(16, 3, 14))) level.setBlockAndUpdate(p, Blocks.AIR.defaultBlockState());
            raze(helper, bell);
        });
    }

    /** Lava opens in the village: whoever is by it runs, and nobody is burnt (Marc, 25 Dec). */
    @GameTest(template = "floor", batch = "busybusiness_lava", timeoutTicks = 900)
    public static void neighboursRunFromTheLava(GameTestHelper helper) {
        var level = helper.getLevel();
        BlockPos bell = meadow(level, 84600, 12600);
        List<Villager> people = hamlet(helper, bell, 4, 6000);
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.setPos(bell.getX() + 0.5, bell.getY(), bell.getZ() + 3.5);
        ShopWorld world = ShopWorld.get(level);
        var step = new Object() { int n; Villager who; BlockPos lava; double most; };
        helper.onEachTick(() -> {
            if (step.n == 0) io.github.marcbalastegui.busybusiness.world.Analyst.follow(player, people.get(0).getUUID());
            var v = world.villages().get(bell);
            if (v == null || v.village.villagers().size() < 4) return;
            if (step.n == 0) {
                io.github.marcbalastegui.busybusiness.world.Neighbours.start(level, v);
                step.who = people.get(1);
                step.lava = step.who.blockPosition().offset(3, -1, 0);
                level.setBlock(step.lava, Blocks.LAVA.defaultBlockState(), 2 | 16);
                step.n = 1;
            } else if (step.n == 1 && io.github.marcbalastegui.busybusiness.world.Hazards.isFleeing(step.who.getUUID())) step.n = 2;
            if (step.n == 2) step.most = Math.max(step.most, Math.sqrt(step.lava.distToCenterSqr(step.who.position())));
        });
        helper.succeedWhen(() -> {
            helper.assertTrue(step.n == 2 && step.most > 9, "away from the lava: " + step.n + ", " + step.most);
            helper.assertTrue(people.stream().allMatch(x -> x.isAlive() && x.getHealth() == x.getMaxHealth()), "nobody is burnt");
            level.setBlock(step.lava, Blocks.GRASS_BLOCK.defaultBlockState(), 2 | 16);
            raze(helper, bell);
        });
    }

    /** Minecraft's own villages do not grow any more: only ours (Marc, 25 Dec). */
    @GameTest(template = "floor", batch = "busybusiness_only_ours")
    public static void onlyOurVillagesGrow(GameTestHelper helper) {
        var sets = helper.getLevel().registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.STRUCTURE_SET);
        helper.assertTrue(sets.getOrThrow(net.minecraft.world.level.levelgen.structure.BuiltinStructureSets.VILLAGES).structures().isEmpty(), "no villages of Minecraft's");
        var ours = sets.get(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(BusyBusiness.MOD_ID, "town"));
        helper.assertTrue(ours != null && ours.structures().size() == 1, "but ours do");
        helper.succeed();
    }

    /** The clerk spends the working day inside: at the desk, on a chair, about the room (Marc, 25 Dec). */
    @GameTest(template = "floor", batch = "busybusiness_office_life", timeoutTicks = 2400)
    public static void theClerkSpendsTheDayInTheOffice(GameTestHelper helper) {
        var level = helper.getLevel();
        BlockPos bell = meadow(level, 88600, 12600);
        List<Villager> people = hamlet(helper, bell, 4, 1000);
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.setPos(bell.getX() + 0.5, bell.getY(), bell.getZ() + 3.5);
        ShopWorld world = ShopWorld.get(level);
        // A room of 7 by 5 with a doorway, a desk and two chairs.
        BlockPos o = bell.offset(6, 0, 4);
        for (int x = 0; x < 9; x++) {
            for (int z = 0; z < 7; z++) {
                boolean wall = x == 0 || x == 8 || z == 0 || z == 6;
                for (int y = 0; y < 3; y++) if (wall) level.setBlockAndUpdate(o.offset(x, y, z), Blocks.STONE.defaultBlockState());
                level.setBlockAndUpdate(o.offset(x, 3, z), Blocks.STONE.defaultBlockState());
            }
        }
        level.setBlockAndUpdate(o.offset(4, 0, 0), Blocks.OAK_DOOR.defaultBlockState());
        level.setBlockAndUpdate(o.offset(4, 1, 0), Blocks.OAK_DOOR.defaultBlockState().setValue(net.minecraft.world.level.block.DoorBlock.HALF,
                net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER));
        BlockPos desk = o.offset(4, 0, 3);
        level.setBlockAndUpdate(desk, ModContent.AGENCY_DESK.get().defaultBlockState());
        for (int x : new int[] {1, 7}) level.setBlockAndUpdate(o.offset(x, 0, 3), Blocks.OAK_STAIRS.defaultBlockState()
                .setValue(net.minecraft.world.level.block.StairBlock.FACING, x == 1 ? net.minecraft.core.Direction.WEST : net.minecraft.core.Direction.EAST));
        Villager clerk = people.get(1);
        clerk.setVillagerData(clerk.getVillagerData().setProfession(ModContent.CLERK.get()));
        clerk.setVillagerXp(1);
        clerk.refreshBrain(level);
        clerk.moveTo(o.getX() + 4.5, o.getY(), o.getZ() + 1.5);
        var step = new Object() { int n, in, all, sat; };
        helper.onEachTick(() -> {
            if (step.n == 0) io.github.marcbalastegui.busybusiness.world.Analyst.follow(player, people.get(0).getUUID());
            var v = world.villages().get(bell);
            if (v == null || v.village.villagers().size() < 4) return;
            if (step.n == 0) {
                io.github.marcbalastegui.busybusiness.world.Neighbours.start(level, v);
                clerk.getBrain().setMemory(net.minecraft.world.entity.ai.memory.MemoryModuleType.JOB_SITE,
                        net.minecraft.core.GlobalPos.of(level.dimension(), desk));
                io.github.marcbalastegui.busybusiness.world.OfficeLife.hurry = 8;
                step.n = 1;
                return;
            }
            // Until the game has taken note of the desk, it takes it for gone.
            if (step.all < 200 && !clerk.getBrain().hasMemoryValue(net.minecraft.world.entity.ai.memory.MemoryModuleType.JOB_SITE)) {
                clerk.getBrain().setMemory(net.minecraft.world.entity.ai.memory.MemoryModuleType.JOB_SITE, net.minecraft.core.GlobalPos.of(level.dimension(), desk));
            }
            step.all++;
            BlockPos p = clerk.blockPosition().subtract(o);
            if (p.getX() > 0 && p.getX() < 8 && p.getZ() > 0 && p.getZ() < 6) step.in++;
            if (clerk.isPassenger()) step.sat++;
        });
        helper.succeedWhen(() -> {
            helper.assertTrue(step.all > 1200 && step.sat > 40, "sat " + step.sat + " of " + step.all + ", inside " + step.in + ", at " + clerk.blockPosition().subtract(o)
                    + ", stays " + io.github.marcbalastegui.busybusiness.world.OfficeLife.isIn(clerk.getUUID()) + ", site " + clerk.getBrain().getMemory(net.minecraft.world.entity.ai.memory.MemoryModuleType.JOB_SITE)
                    + ", hour " + level.getDayTime() % 24000 + ", " + clerk.getVillagerData().getProfession());
            helper.assertTrue(step.in > step.all * 0.9, "inside " + step.in + " of " + step.all);
            io.github.marcbalastegui.busybusiness.world.OfficeLife.hurry = 1;
            for (BlockPos p : BlockPos.betweenClosed(o, o.offset(8, 3, 6))) level.setBlock(p, Blocks.AIR.defaultBlockState(), 2 | 16);
            raze(helper, bell);
        });
    }

    /**
     * The villages of the desert are its own and no two alike (Marc, 27 Dec): some have a souk, some a lake, some both; and
     * what one does not have, it says so, so that it is not put up later. Elsewhere there is none of theirs.
     */
    @GameTest(template = "floor", batch = "busybusiness_desert_layouts", timeoutTicks = 200)
    public static void theDesertHasVillagesOfItsOwn(GameTestHelper helper) {
        var own = io.github.marcbalastegui.busybusiness.world.TownStructure.layouts("desert");
        helper.assertTrue(own.size() >= 6 && own.stream().allMatch(n -> n.startsWith("desert_")), "of the desert: " + own);
        for (String other : List.of("plains", "savanna", "taiga", "snowy")) {
            var there = io.github.marcbalastegui.busybusiness.world.TownStructure.layouts(other);
            helper.assertTrue(there.size() >= 28 && there.stream().noneMatch(own::contains), other + ": " + there);
        }
        int souks = 0;
        for (String name : own) {
            var kinds = io.github.marcbalastegui.busybusiness.world.TownStructure.kinds(name);
            for (String k : List.of("hall", "cell", "cemetery", "square", "farm", "bakery", "forge", "quarry")) {
                helper.assertTrue(kinds.getKey().contains(k), name + " has no " + k);
            }
            for (String k : List.of("market", "temple", "tavern")) {
                helper.assertTrue(kinds.getKey().contains(k) != kinds.getValue().contains(k), name + " does not say whether it has a " + k);
            }
            if (kinds.getKey().contains("market")) souks++;
        }
        helper.assertTrue(souks > 0 && souks < own.size(), souks + " souks in " + own.size());
        helper.succeed();
    }

    /** Where somebody can walk from here, up stairs and through doors, no further than this. */
    static java.util.Set<BlockPos> walked(net.minecraft.server.level.ServerLevel level, BlockPos from, int reach) {
        java.util.Set<BlockPos> seen = new java.util.HashSet<>(List.of(from));
        var next = new java.util.ArrayDeque<BlockPos>(List.of(from));
        java.util.function.ToDoubleFunction<BlockPos> tall = p -> {
            var s = level.getBlockState(p);
            if (s.getBlock() instanceof net.minecraft.world.level.block.DoorBlock) return 0;
            if (!s.getFluidState().isEmpty()) return 2;
            var shape = s.getCollisionShape(level, p);
            return shape.isEmpty() ? 0 : shape.max(net.minecraft.core.Direction.Axis.Y);
        };
        java.util.function.Predicate<BlockPos> stands = p -> tall.applyAsDouble(p) <= 0.6 && tall.applyAsDouble(p.above()) == 0
                && (tall.applyAsDouble(p) >= 0.4 || tall.applyAsDouble(p.below()) > 0.6 && tall.applyAsDouble(p.below()) <= 1);
        while (!next.isEmpty()) {
            BlockPos p = next.poll();
            for (net.minecraft.core.Direction d : net.minecraft.core.Direction.Plane.HORIZONTAL) {
                for (int up = 1; up >= -2; up--) {
                    BlockPos q = p.relative(d).above(up);
                    if (seen.contains(q) || !q.closerThan(from, reach) || !stands.test(q)) continue;
                    if (up == 1 && tall.applyAsDouble(p.above(2)) > 0 || up < 0 && tall.applyAsDouble(p.relative(d).above(1)) > 0) continue;
                    seen.add(q);
                    next.add(q);
                }
            }
        }
        return seen;
    }

    private static void desertVillage(GameTestHelper helper, String name, int chunk) { ownVillage(helper, name, "desert", chunk); }

    private static void ownVillage(GameTestHelper helper, String name, String culture, int chunk) {
        var level = helper.getLevel();
        var at = new net.minecraft.world.level.ChunkPos(chunk, 1800);
        var middle = at.getMiddleBlockPosition(level.getMinBuildHeight() + 10);
        var chunks = net.minecraft.world.level.ChunkPos.rangeClosed(at, 9).toList();
        chunks.forEach(cp -> level.setChunkForced(cp.x, cp.z, true));
        ShopWorld world = ShopWorld.get(level);
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        long from = Math.floorDiv(level.getDayTime(), 24000L) * 24000L + 24000 + 3000, began = level.getGameTime();
        var step = new Object() { int n; BlockPos bell; ShopWorld.VillageEntry v; long worn; boolean seen; Smithy smithy; };
        var kinds = io.github.marcbalastegui.busybusiness.world.TownStructure.kinds(name);
        helper.onEachTick(() -> {
            long t = level.getGameTime() - began;
            level.setDayTime(from + t + step.worn);
            if (step.n == 0 && t > 60) {
                level.getEntitiesOfClass(net.minecraft.world.entity.Entity.class, new net.minecraft.world.phys.AABB(middle).inflate(150, 60, 150),
                        e -> !(e instanceof ServerPlayer)).forEach(net.minecraft.world.entity.Entity::discard);
                world.villages().keySet().stream().filter(b -> b.closerThan(middle, 200)).toList().forEach(world::forgetVillage);
                step.bell = io.github.marcbalastegui.busybusiness.world.TownStructure.layOut(level, name, culture, chunk / 40 % 4, middle);
                step.n = 1;
            } else if (step.n == 1 && t > 120) {
                player.setPos(step.bell.getX() + 0.5, step.bell.getY(), step.bell.getZ() + 3.5);
                io.github.marcbalastegui.busybusiness.world.Analyst.follow(player, java.util.UUID.randomUUID());
                step.v = world.villages().get(step.bell);
                if (step.v == null) return;
                io.github.marcbalastegui.busybusiness.world.Neighbours.start(level, step.v);
                step.n = 2;
            }
        });
        helper.succeedWhen(() -> {
            helper.assertTrue(step.n == 2 && level.getGameTime() - began > 400, name + " is not a village yet: " + step.n + ", bell " + step.bell);
            if (!step.seen) {
                var wrong = io.github.marcbalastegui.busybusiness.world.Town.outOfReach(level, step.v, walked(level, step.bell.offset(0, -1, 3), 140));
                helper.assertTrue(wrong.isEmpty(), name + ", " + wrong.size() + " out of reach: " + wrong.stream().limit(12).toList());
                for (String k : List.of("market", "temple", "tavern")) {
                    boolean has = k.equals("market") ? step.v.market != null : k.equals("temple") ? step.v.town.hasTemple() : step.v.town.hasTavern();
                    helper.assertTrue(has == kinds.getKey().contains(k), name + ", " + k + ": " + has);
                }
                var shut = io.github.marcbalastegui.busybusiness.world.Keys.shutByDay(level, player, step.v, 100);
                helper.assertTrue(shut.isEmpty(), name + ", public doors shut by day: " + shut);
                int people = level.getEntitiesOfClass(Villager.class, new net.minecraft.world.phys.AABB(step.bell).inflate(110, 40, 110)).size();
                helper.assertTrue(people > 25, name + ": " + people + " people");
                for (BlockPos p : BlockPos.betweenClosed(step.bell.offset(-60, -3, -60), step.bell.offset(60, 12, 60))) {
                    var s = level.getBlockState(p);
                    helper.assertTrue(!s.is(Blocks.CLAY) && !s.is(Blocks.GREEN_CONCRETE) && !s.is(Blocks.OAK_PLANKS), name + ": " + s + " at " + p.subtract(step.bell));
                }
            }
            step.seen = true;
            if (culture.equals("west")) {
                if (step.smithy == null) step.smithy = new Smithy(helper, name, step.v, player);
                try {
                    step.smithy.check();
                } finally {
                    step.worn = step.smithy.worn;
                }
            }
            level.getEntitiesOfClass(net.minecraft.world.entity.Entity.class, new net.minecraft.world.phys.AABB(middle).inflate(150, 60, 150),
                    e -> !(e instanceof ServerPlayer)).forEach(net.minecraft.world.entity.Entity::discard);
            world.forgetVillage(step.bell);
            chunks.forEach(cp -> level.setChunkForced(cp.x, cp.z, false));
        });
    }

    /** The farrier of the west, step by step: he shoes the horse left at the front, goes back, the shoes wear out; and the mules. */
    private static final class Smithy {
        private static final net.minecraft.core.Holder<net.minecraft.world.entity.ai.attributes.Attribute> SPEED = net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED;
        final GameTestHelper helper;
        final String name;
        final ShopWorld.VillageEntry v;
        final ServerPlayer player;
        final net.minecraft.world.entity.animal.horse.Horse horse;
        final double usual;
        int n;
        long worn;

        Smithy(GameTestHelper helper, String name, ShopWorld.VillageEntry v, ServerPlayer player) {
            this.helper = helper;
            this.name = name;
            this.v = v;
            this.player = player;
            helper.assertTrue(v.town.hasStable(), name + " has no stable");
            var level = helper.getLevel();
            BlockPos door = io.github.marcbalastegui.busybusiness.world.Farrier.door(v);
            player.setPos(door.getX() + 0.5, door.getY(), door.getZ() + 0.5);
            horse = net.minecraft.world.entity.EntityType.HORSE.create(level);
            horse.moveTo(net.minecraft.world.phys.Vec3.atBottomCenterOf(door));
            horse.setPersistenceRequired();
            level.addFreshEntity(horse);
            usual = horse.getAttributeValue(SPEED);
            player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
            player.getInventory().add(new ItemStack(Items.EMERALD, 20));
        }

        double share() { return horse.getAttributeValue(SPEED) / usual; }

        int emeralds() { return player.getInventory().countItem(Items.EMERALD); }

        void check() {
            var level = helper.getLevel();
            ShopWorld world = ShopWorld.get(level);
            long bell = v.bell.asLong();
            var him = io.github.marcbalastegui.busybusiness.world.Farrier.him(level, v).orElse(null);
            helper.assertTrue(him != null, name + ": no farrier at " + io.github.marcbalastegui.busybusiness.world.Farrier.where(v));
            BlockPos spot = io.github.marcbalastegui.busybusiness.world.Farrier.where(v).orElseThrow();
            if (n == 0) {
                boolean anvil = net.minecraft.core.Direction.Plane.HORIZONTAL.stream().anyMatch(d -> level.getBlockState(spot.relative(d)).is(Blocks.ANVIL));
                helper.assertTrue(anvil, name + ": no anvil by " + spot);
                player.setPos(him.getX(), him.getY(), him.getZ());
                helper.assertTrue(io.github.marcbalastegui.busybusiness.world.Farrier.horse(player, bell) == 0 && emeralds() == 20, "a horse that is nobody's is not shod");
                horse.tameWithName(player);
                n = 1;
            }
            if (n == 1) {
                helper.assertTrue(io.github.marcbalastegui.busybusiness.world.Farrier.horse(player, bell) == 1, name + ": he does not set to it, the horse at " + horse.blockPosition() + " tame " + horse.isTamed() + ", he at " + him.blockPosition() + "; way " + io.github.marcbalastegui.busybusiness.world.Farrier.reaches(level, him, horse));
                helper.assertTrue(emeralds() == 20 - io.github.marcbalastegui.busybusiness.world.Farrier.HORSE_PRICE, "it is paid for: " + emeralds());
                helper.assertTrue(io.github.marcbalastegui.busybusiness.world.Farrier.horse(player, bell) == 0, "one at a time");
                n = 2;
            }
            if (n == 2) {
                helper.assertTrue(io.github.marcbalastegui.busybusiness.world.Farrier.left(level, horse) > 0 && !io.github.marcbalastegui.busybusiness.world.Farrier.isAtWork(v.bell), name + ": he is at " + him.blockPosition() + ", the horse at " + horse.blockPosition());
                helper.assertTrue(Math.abs(share() - 1.4) < 0.001, "how much faster: " + share());
                helper.assertTrue(him.blockPosition().equals(spot), "he goes back to the anvil: " + him.blockPosition());
                helper.assertTrue(io.github.marcbalastegui.busybusiness.world.Farrier.horse(player, bell) == 0 && emeralds() == 20 - io.github.marcbalastegui.busybusiness.world.Farrier.HORSE_PRICE, "not twice");
                helper.assertTrue(io.github.marcbalastegui.busybusiness.world.Farrier.mules(player, bell) == 0, "with no shop here there are no mules");
                BlockPos counter = spot.above(40);
                ShopService.registerCounter(level, counter, player.getUUID(), "Tester", null);
                var shop = world.shops().get(counter);
                shop.bell = v.bell;
                shop.shop = new io.github.marcbalastegui.busybusiness.core.shop.Shop("Smithy", "food");
                int go = io.github.marcbalastegui.busybusiness.world.Farrier.mules(player, bell);
                world.shops().remove(counter);
                helper.assertTrue(go == 1 && emeralds() == 20 - io.github.marcbalastegui.busybusiness.world.Farrier.HORSE_PRICE - io.github.marcbalastegui.busybusiness.world.Farrier.MULES_PRICE, "the mules are paid for: " + go + ", " + emeralds());
                n = 3;
            }
            if (n == 3) {
                helper.assertTrue(io.github.marcbalastegui.busybusiness.world.Farrier.pace(level, world, v.bell, player.getUUID()) > 1.29 && !io.github.marcbalastegui.busybusiness.world.Farrier.isAtWork(v.bell), "the mules are shod");
                helper.assertTrue(io.github.marcbalastegui.busybusiness.world.Farrier.pace(level, world, v.bell, java.util.UUID.randomUUID()) == 1, "only those of whoever paid");
                worn = 24000L * 3;
                n = 4;
            }
            helper.assertTrue(io.github.marcbalastegui.busybusiness.world.Farrier.left(level, horse) == 0 && Math.abs(share() - 1) < 0.001, "the shoes wear out: " + io.github.marcbalastegui.busybusiness.world.Farrier.left(level, horse) + ", " + share());
        }
    }

    /** One of each of them is a whole village: every place can be walked to, every bed, stall and desk (Marc, 27 Dec). */
    @GameTest(template = "floor", batch = "busybusiness_desert_souk", timeoutTicks = 1200)
    public static void theVillageOfTheSouk(GameTestHelper helper) { desertVillage(helper, "desert_souk", 1800); }

    @GameTest(template = "floor", batch = "busybusiness_desert_oasis", timeoutTicks = 1200)
    public static void theVillageOfTheOasis(GameTestHelper helper) { desertVillage(helper, "desert_oasis", 1840); }

    @GameTest(template = "floor", batch = "busybusiness_desert_both", timeoutTicks = 1200)
    public static void theVillageOfTheSoukAndTheOasis(GameTestHelper helper) { desertVillage(helper, "desert_both", 1880); }

    @GameTest(template = "floor", batch = "busybusiness_desert_pool", timeoutTicks = 1200)
    public static void theVillageOfTheOasisWithNoTemple(GameTestHelper helper) { desertVillage(helper, "desert_pool", 1920); }

    @GameTest(template = "floor", batch = "busybusiness_desert_well", timeoutTicks = 1200)
    public static void theVillageOfTheWell(GameTestHelper helper) { desertVillage(helper, "desert_well", 1960); }

    @GameTest(template = "floor", batch = "busybusiness_desert_road", timeoutTicks = 1200)
    public static void theVillageOfTheRoad(GameTestHelper helper) { desertVillage(helper, "desert_road", 2000); }

    /** The west is a street with a saloon, whatever else it goes without; and nobody else has its villages (Marc, 27 Dec). */
    @GameTest(template = "floor", batch = "busybusiness_west_layouts", timeoutTicks = 200)
    public static void theWestHasVillagesOfItsOwn(GameTestHelper helper) {
        var own = io.github.marcbalastegui.busybusiness.world.TownStructure.layouts("west");
        helper.assertTrue(own.size() >= 4 && own.stream().allMatch(n -> n.startsWith("west_")), "of the west: " + own);
        for (String name : own) {
            var kinds = io.github.marcbalastegui.busybusiness.world.TownStructure.kinds(name);
            for (String k : List.of("hall", "cell", "cemetery", "square", "farm", "bakery", "forge", "quarry", "tavern")) {
                helper.assertTrue(kinds.getKey().contains(k), name + " has no " + k);
            }
            for (String k : List.of("market", "temple")) {
                helper.assertTrue(kinds.getKey().contains(k) != kinds.getValue().contains(k), name + " does not say whether it has a " + k);
            }
        }
        helper.succeed();
    }

    @GameTest(template = "floor", batch = "busybusiness_west_main", timeoutTicks = 1200)
    public static void theWestWithEverything(GameTestHelper helper) { ownVillage(helper, "west_main", "west", 2040); }

    @GameTest(template = "floor", batch = "busybusiness_west_cattle", timeoutTicks = 1200)
    public static void theWestOfTheCattle(GameTestHelper helper) { ownVillage(helper, "west_cattle", "west", 2080); }

    @GameTest(template = "floor", batch = "busybusiness_west_camp", timeoutTicks = 1200)
    public static void theWestWithNoChurch(GameTestHelper helper) { ownVillage(helper, "west_camp", "west", 2120); }

    @GameTest(template = "floor", batch = "busybusiness_west_stop", timeoutTicks = 1200)
    public static void theWestOfTheStop(GameTestHelper helper) { ownVillage(helper, "west_stop", "west", 2160); }

    /** The rich village is an estate with a palace, a theatre and four big shops: no market (Marc, 28 Dec), and nothing is made in it. */
    @GameTest(template = "floor", batch = "busybusiness_rich_layouts", timeoutTicks = 200)
    public static void theRichVillageHasNoMarketButBigShops(GameTestHelper helper) {
        var own = io.github.marcbalastegui.busybusiness.world.TownStructure.layouts("rich");
        helper.assertTrue(!own.isEmpty() && own.stream().allMatch(n -> n.startsWith("rich_")), "of the rich: " + own);
        for (String name : own) {
            var kinds = io.github.marcbalastegui.busybusiness.world.TownStructure.kinds(name);
            for (String k : List.of("hall", "cell", "cemetery", "square", "theatre", "pastry", "bookshop", "gallery", "draper")) {
                helper.assertTrue(kinds.getKey().contains(k), name + " has no " + k);
            }
            for (String k : List.of("market", "producers")) helper.assertTrue(kinds.getValue().contains(k), name + " may still get a " + k);
        }
        for (var p : io.github.marcbalastegui.busybusiness.core.rich.Piece.defaults()) {
            helper.assertTrue(net.minecraft.core.registries.BuiltInRegistries.ITEM.containsKey(net.minecraft.resources.ResourceLocation.parse(p.good())), "there is no " + p.good());
        }
        helper.succeed();
    }

    @GameTest(template = "floor", batch = "busybusiness_rich_avenue", timeoutTicks = 1200)
    public static void theRichVillageOfTheAvenue(GameTestHelper helper) { ownVillage(helper, "rich_avenue", "rich", 2200); }

    /**
     * The auction, at the theatre of a rich village laid out for it: the lords sit down, the player buys with the hand up
     * from a stall, sells with a false bid, is found out with a copy, and everybody gets up again.
     */
    @GameTest(template = "floor", batch = "busybusiness_rich_auction", timeoutTicks = 24000)
    public static void theAuctionAtTheTheatre(GameTestHelper helper) {
        var level = helper.getLevel();
        var at = new net.minecraft.world.level.ChunkPos(2240, 1800);
        var middle = at.getMiddleBlockPosition(level.getMinBuildHeight() + 10);
        var chunks = net.minecraft.world.level.ChunkPos.rangeClosed(at, 9).toList();
        chunks.forEach(cp -> level.setChunkForced(cp.x, cp.z, true));
        ShopWorld world = ShopWorld.get(level);
        ServerPlayer player = helper.makeMockServerPlayerInLevel(), other = helper.makeMockServerPlayerInLevel();
        other.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        long from = Math.floorDiv(level.getDayTime(), 24000L) * 24000L + 24000 + 3000, began = level.getGameTime();
        var usual = io.github.marcbalastegui.busybusiness.core.rich.AuctionTuning.defaults();
        var disc = net.minecraft.world.item.Items.MUSIC_DISC_WAIT;
        java.util.function.DoubleFunction<io.github.marcbalastegui.busybusiness.core.rich.AuctionTuning> risk = r -> new io.github.marcbalastegui.busybusiness.core.rich.AuctionTuning(
                usual.every(), usual.lords(), usual.lots(), usual.lordSpends(), usual.lordSaves(), 1, usual.longing(), usual.spread(), usual.opens(), usual.step(), usual.heat(),
                usual.heats(), usual.fee(), usual.share(), usual.retainer(), usual.copyCost(), usual.stay(), usual.distracted(),
                java.util.Map.of(io.github.marcbalastegui.busybusiness.core.rich.Trick.FALSE_BID, r, io.github.marcbalastegui.busybusiness.core.rich.Trick.FORGERY, r,
                        io.github.marcbalastegui.busybusiness.core.rich.Trick.SCENE, r), 0, usual.forgets(), usual.banned(), usual.caught(), usual.talked());
        io.github.marcbalastegui.busybusiness.world.Auctions.tuning = risk.apply(0);
        var step = new Object() { int n, seated, called, lords, hands; long since; BlockPos bell; ShopWorld.VillageEntry v; };
        java.util.function.IntSupplier purse = () -> player.getInventory().countItem(net.minecraft.world.item.Items.EMERALD);
        java.util.function.Consumer<String> stand = who -> {
            BlockPos p = io.github.marcbalastegui.busybusiness.world.Auctions.place(level, step.v, who);
            player.stopRiding();
            player.setPos(p.getX() + 0.5, p.getY(), p.getZ() + 0.5);
        };
        java.util.function.BiConsumer<Integer, Integer> bag = (emeralds, discs) -> {
            player.getInventory().clearContent();
            player.getInventory().selected = 0;
            if (discs > 0) player.getInventory().setItem(0, new ItemStack(disc, discs));
            for (int i = 0; i < emeralds; i += 64) player.getInventory().add(new ItemStack(net.minecraft.world.item.Items.EMERALD, Math.min(64, emeralds - i)));
        };
        Runnable sit = () -> {
            stand.accept("stall");
            BlockPos stall = io.github.marcbalastegui.busybusiness.world.Auctions.place(level, step.v, "stall");
            var click = new net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.RightClickBlock(player, net.minecraft.world.InteractionHand.MAIN_HAND, stall,
                    new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atCenterOf(stall), net.minecraft.core.Direction.UP, stall, false));
            io.github.marcbalastegui.busybusiness.world.Auctions.onUseBlock(click);
            helper.assertTrue(player.isPassenger(), "sitting in a stall");
        };
        helper.onEachTick(() -> {
            long t = level.getGameTime() - began;
            level.setDayTime(from + Math.min(t, 3000));
            if (step.n == 0 && t > 60) {
                step.bell = io.github.marcbalastegui.busybusiness.world.TownStructure.layOut(level, "rich_avenue", "rich", 0, middle);
                step.n = 1;
            } else if (step.n == 1 && t > 120) {
                player.setPos(step.bell.getX() + 0.5, step.bell.getY(), step.bell.getZ() + 3.5);
                io.github.marcbalastegui.busybusiness.world.Analyst.follow(player, java.util.UUID.randomUUID());
                step.v = world.villages().get(step.bell);
                if (step.v == null) return;
                io.github.marcbalastegui.busybusiness.world.Neighbours.start(level, step.v);
                step.n = 2;
                step.since = t;
            } else if (step.n == 2 && t > step.since + 300) {
                // Something to buy.
                bag.accept(640, 0);
                stand.accept("auctioneer");
                if (!io.github.marcbalastegui.busybusiness.world.Auctions.force(level, step.v)) return;
                step.called = io.github.marcbalastegui.busybusiness.world.Auctions.called(step.bell);
                sit.run();
                step.n = 3;
            } else if (step.n == 3 || step.n == 5) {
                step.seated = Math.max(step.seated, io.github.marcbalastegui.busybusiness.world.Auctions.seated(level, step.bell));
                var now = io.github.marcbalastegui.busybusiness.world.Auctions.now(step.bell);
                player.swinging = false;
                if (now.isPresent() && now.get().leader().isPresent() && !now.get().leader().get().equals(player.getUUID())) step.lords++;
                if (step.n == 3 && now.isPresent() && !now.get().leader().filter(player.getUUID()::equals).isPresent() && t % 12 == 0) {
                    player.swing(net.minecraft.world.InteractionHand.MAIN_HAND);
                    step.hands++;
                }
                if (io.github.marcbalastegui.busybusiness.world.Auctions.isOn(step.bell)) return;
                player.stopRiding();
                if (step.n == 3) {
                    int things = player.getInventory().items.stream().filter(x -> !x.isEmpty() && !x.is(net.minecraft.world.item.Items.EMERALD)).mapToInt(ItemStack::getCount).sum();
                    helper.assertTrue(things == usual.lots(), "one of each piece bought: " + things + ", hands " + step.hands);
                    helper.assertTrue(purse.getAsInt() < 640 && step.lords > 0, "paid " + (640 - purse.getAsInt()) + ", the lords bid too: " + step.lords);
                    helper.assertTrue(step.seated >= 12 && step.seated >= step.called - 1, "in the stalls: " + step.seated + " of " + step.called); // those with a bedroom upstairs too
                    // Something to sell, with a false bid.
                    bag.accept(0, 2);
                    stand.accept("auctioneer");
                } else {
                    // Sold, and he has his part; or back in the bag, and he is owed it.
                    boolean back = player.getInventory().countItem(disc) == 2;
                    helper.assertTrue(back ? purse.getAsInt() == 0 : purse.getAsInt() >= 8, "back " + back + ", paid " + purse.getAsInt());
                    bag.accept(64, 0);
                    stand.accept("scammer");
                    io.github.marcbalastegui.busybusiness.world.Auctions.choose(player, "pay", 0);
                }
                step.n++;
                step.since = t;
            } else if (step.n == 4 && t > step.since + 30) {
                helper.assertTrue(io.github.marcbalastegui.busybusiness.world.Auctions.choose(player, "sell", 0), "left with the auctioneer");
                helper.assertTrue(!io.github.marcbalastegui.busybusiness.world.Auctions.choose(player, "sell", 0) && player.getInventory().countItem(disc) == 1, "one at a time");
                stand.accept("scammer");
                helper.assertTrue(io.github.marcbalastegui.busybusiness.world.Auctions.choose(player, "false_bid", 120), "arranged");
                helper.assertTrue(!io.github.marcbalastegui.busybusiness.world.Auctions.choose(player, "scene", 1), "one trick each time");
                var before = io.github.marcbalastegui.busybusiness.world.Auctions.house(level, step.v).snapshot();
                io.github.marcbalastegui.busybusiness.world.Auctions.reload(level);
                helper.assertTrue(before.equals(io.github.marcbalastegui.busybusiness.world.Auctions.house(level, step.v).snapshot()), "saved whole");
                helper.assertTrue(io.github.marcbalastegui.busybusiness.world.Auctions.force(level, step.v), "again");
                step.n = 5;
            } else if (step.n == 6 && t > step.since + 30) {
                // Now they find out everything.
                io.github.marcbalastegui.busybusiness.world.Auctions.tuning = risk.apply(1);
                io.github.marcbalastegui.busybusiness.world.Auctions.reload(level);
                int had = purse.getAsInt();
                helper.assertTrue(io.github.marcbalastegui.busybusiness.world.Auctions.choose(player, "forgery", 1) && purse.getAsInt() < had, "a copy, paid beforehand");
                // Another one has something of theirs waiting, and makes a scene for a piece that goes up before it.
                var rich = io.github.marcbalastegui.busybusiness.world.Auctions.house(level, step.v);
                while (rich.lots().stream().allMatch(l -> l.seller() != null)) rich.nextDay(new java.util.Random(1));
                BlockPos desk = io.github.marcbalastegui.busybusiness.world.Auctions.place(level, step.v, "auctioneer");
                other.setPos(desk.getX() + 0.5, desk.getY(), desk.getZ() + 0.5);
                other.getInventory().setItem(0, new ItemStack(disc));
                helper.assertTrue(io.github.marcbalastegui.busybusiness.world.Auctions.choose(other, "sell", 0) && other.getInventory().countItem(disc) == 0, "theirs is left too");
                BlockPos corner = io.github.marcbalastegui.busybusiness.world.Auctions.place(level, step.v, "scammer");
                other.setPos(corner.getX() + 0.5, corner.getY(), corner.getZ() + 0.5);
                helper.assertTrue(io.github.marcbalastegui.busybusiness.world.Auctions.choose(other, "scene", 1), "a scene");
                step.hands = 0;
                helper.assertTrue(io.github.marcbalastegui.busybusiness.world.Auctions.force(level, step.v), "the third");
                sit.run();
                step.n = 7;
            } else if (step.n == 7 && !io.github.marcbalastegui.busybusiness.world.Auctions.isOn(step.bell)) {
                step.n = 8;
                step.since = t;
            }
        });
        helper.succeedWhen(() -> {
            helper.assertTrue(step.n == 8 && level.getGameTime() - began > step.since + 40, "at " + step.n + ", seated " + step.seated + ", hands " + step.hands);
            var house = io.github.marcbalastegui.busybusiness.world.Auctions.house(level, step.v);
            helper.assertTrue(house.isBanned(player.getUUID()) && step.v.life.standing().fame(player.getUUID()) < 0, "caught: out, and talked about");
            helper.assertTrue(house.isBanned(other.getUUID()) && house.lots().stream().noneMatch(l -> other.getUUID().equals(l.seller())), "the other too");
            helper.assertTrue(other.getInventory().countItem(disc) == 1, "but with what was theirs: " + other.getInventory().countItem(disc));
            player.stopRiding();
            helper.assertTrue(level.getEntitiesOfClass(Villager.class, new net.minecraft.world.phys.AABB(step.bell).inflate(110, 40, 110), Villager::isPassenger).size() < 12, "the lords are up again");
            helper.assertTrue(level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new net.minecraft.world.phys.AABB(step.bell).inflate(110, 40, 110),
                    x -> x.isNoGravity()).isEmpty(), "nothing left on show");
            io.github.marcbalastegui.busybusiness.world.Auctions.tuning = usual;
            io.github.marcbalastegui.busybusiness.world.Auctions.reload(level);
            level.getEntitiesOfClass(net.minecraft.world.entity.Entity.class, new net.minecraft.world.phys.AABB(middle).inflate(150, 60, 150),
                    e -> !(e instanceof ServerPlayer)).forEach(net.minecraft.world.entity.Entity::discard);
            world.forgetVillage(step.bell);
            chunks.forEach(cp -> level.setChunkForced(cp.x, cp.z, false));
        });
    }

    /** Taking a stall down leaves no lamp lying about (Marc, 25 Dec); and no tree of the street stands before the temple. */
    @GameTest(template = "floor", batch = "busybusiness_lamps", timeoutTicks = 200)
    public static void noTreeStandsBeforeTheTemple(GameTestHelper helper) {
        var gone = io.github.marcbalastegui.busybusiness.world.TownStructure.treesNotPlanted();
        helper.assertTrue(gone.values().stream().allMatch(n -> n < 6) && gone.getOrDefault("plan0/0", 0) > 0, "trees left out in each: " + gone);
        helper.succeed();
    }

    /**
     * The firefighter golem (Marc, 25 Dec): one in a small village; it puts out the lava and the fire that are loose,
     * also on a roof, unhurt, and goes back. The hearth and the campfire it leaves. It is no police, and another
     * comes the day after it is killed.
     */
    @GameTest(template = "floor", batch = "busybusiness_firefighter", timeoutTicks = 2400)
    public static void theFirefighterPutsOutWhatIsLoose(GameTestHelper helper) {
        var level = helper.getLevel();
        BlockPos bell = meadow(level, 92600, 12600);
        List<Villager> people = hamlet(helper, bell, 4, 6000);
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.setPos(bell.getX() + 0.5, bell.getY(), bell.getZ() + 3.5);
        ShopWorld world = ShopWorld.get(level);
        BlockPos lava = bell.offset(18, 0, 2), wood = bell.offset(-16, 0, -14), roof = bell.offset(2, 6, 20), hearth = bell.offset(12, 0, -16), camp = bell.offset(15, 0, -16);
        var step = new Object() { int n; long at; net.minecraft.world.entity.animal.IronGolem golem; };
        helper.succeedWhen(() -> {
            if (step.n == 0) io.github.marcbalastegui.busybusiness.world.Analyst.follow(player, people.get(0).getUUID());
            var v = world.villages().get(bell);
            helper.assertTrue(v != null && v.village.villagers().size() >= 4, "the village is known");
            var all = io.github.marcbalastegui.busybusiness.world.Firefighters.of(level, v);
            if (step.n == 0) {
                io.github.marcbalastegui.busybusiness.world.Neighbours.start(level, v);
                step.n = 1;
            }
            if (step.n == 1) {
                helper.assertTrue(all.size() == 1, "one comes: " + all.size());
                step.golem = all.get(0);
                people.forEach(net.minecraft.world.entity.Entity::discard); // out of the fire
                level.setBlockAndUpdate(lava, Blocks.LAVA.defaultBlockState());
                for (int x = 0; x < 4; x++) {
                    level.setBlockAndUpdate(wood.offset(x, 0, 0), Blocks.OAK_PLANKS.defaultBlockState());
                    level.setBlockAndUpdate(wood.offset(x, 1, 0), Blocks.FIRE.defaultBlockState());
                }
                level.setBlockAndUpdate(roof, Blocks.OAK_PLANKS.defaultBlockState());
                level.setBlockAndUpdate(roof.above(), Blocks.FIRE.defaultBlockState());
                level.setBlockAndUpdate(hearth, Blocks.NETHERRACK.defaultBlockState());
                level.setBlockAndUpdate(hearth.above(), Blocks.FIRE.defaultBlockState());
                level.setBlockAndUpdate(camp, Blocks.CAMPFIRE.defaultBlockState());
                step.n = 2;
                step.at = level.getGameTime();
            }
            if (step.n == 2) {
                helper.assertTrue(level.getGameTime() > step.at + 100, "it looks about");
                for (BlockPos p : BlockPos.betweenClosed(bell.offset(-24, -1, -24), bell.offset(24, 12, 24))) {
                    var s = level.getBlockState(p);
                    helper.assertTrue(s.getFluidState().isEmpty(), "lava left at " + p.subtract(bell) + ", it is at " + step.golem.blockPosition().subtract(bell));
                    helper.assertTrue(!s.is(Blocks.FIRE) || p.equals(hearth.above()), "fire left at " + p.subtract(bell) + ", it is at " + step.golem.blockPosition().subtract(bell));
                }
                BusyBusiness.LOGGER.info("The firefighter was done after {} ticks", level.getGameTime() - step.at);
                helper.assertTrue(level.getBlockState(hearth.above()).is(Blocks.FIRE), "the hearth goes on burning");
                helper.assertTrue(level.getBlockState(camp).getValue(net.minecraft.world.level.block.CampfireBlock.LIT), "and the campfire");
                helper.assertTrue(step.golem.isAlive() && step.golem.getHealth() == step.golem.getMaxHealth(), "it is not burnt");
                step.golem.setTarget(player);
                helper.assertTrue(step.golem.getTarget() == null, "it goes for nobody");
                step.n = 3;
            }
            if (step.n == 3) {
                helper.assertTrue(step.golem.blockPosition().closerThan(bell, 20), "back to its place");
                step.golem.hurt(level.damageSources().genericKill(), 10000);
                io.github.marcbalastegui.busybusiness.world.Firefighters.keep(level, world, v);
                helper.assertTrue(io.github.marcbalastegui.busybusiness.world.Firefighters.of(level, v).isEmpty(), "none that day");
                v.firefighterBack = 0;
                io.github.marcbalastegui.busybusiness.world.Firefighters.keep(level, world, v);
                step.n = 4;
            }
            helper.assertTrue(io.github.marcbalastegui.busybusiness.world.Firefighters.of(level, v).size() == 1, "and another afterwards");
            for (BlockPos p : List.of(wood, wood.offset(1, 0, 0), wood.offset(2, 0, 0), wood.offset(3, 0, 0), roof, hearth.above(), hearth, camp)) level.removeBlock(p, false);
            level.getEntitiesOfClass(net.minecraft.world.entity.animal.IronGolem.class, around(bell)).forEach(net.minecraft.world.entity.Entity::discard);
            raze(helper, bell);
        });
    }

    /** What is loose and what is not: lava on somebody's plot is theirs; on a free one, or in the street, it is not. */
    @GameTest(template = "floor", batch = "busybusiness_firefighter_plots", timeoutTicks = 600)
    public static void theFirefighterLeavesThePlotsAlone(GameTestHelper helper) {
        var level = helper.getLevel();
        BlockPos bell = meadow(level, 96600, 12600);
        List<Villager> people = hamlet(helper, bell, 4, 6000);
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.setPos(bell.getX() + 0.5, bell.getY(), bell.getZ() + 3.5);
        ShopWorld world = ShopWorld.get(level);
        BlockPos mine = bell.offset(20, 0, 20), street = bell.offset(-18, 0, 20), far = bell.offset(56, 0, 0), deep = bell.offset(5, 30, 5),
                forge = bell.offset(-40, 0, -40), pool = forge.offset(21, 0, 21);
        world.plans.add(io.github.marcbalastegui.busybusiness.world.TownPlan.parse(String.format(
                "{\"bell\":[%d,%d,%d],\"radius\":100,\"pieces\":[{\"design\":\"busybusiness:forge\",\"at\":[%d,%d,%d],\"turn\":0}]}",
                bell.getX(), bell.getY(), bell.getZ(), forge.getX(), forge.getY(), forge.getZ())));
        helper.succeedWhen(() -> {
            io.github.marcbalastegui.busybusiness.world.Analyst.follow(player, people.get(0).getUUID());
            var v = world.villages().get(bell);
            helper.assertTrue(v != null && v.village.villagers().size() >= 4, "the village is known");
            var s = v.townHall.snapshot();
            var plots = new java.util.ArrayList<>(s.plots());
            plots.add(new io.github.marcbalastegui.busybusiness.core.save.TownHallState.PlotState("plot:test", "PLOT", mine.getX() - 3, mine.getZ() - 3,
                    mine.getX() + 3, mine.getZ() + 3, player.getUUID(), 0, 0, -1, 0, null, false, List.of()));
            v.townHall.restore(new io.github.marcbalastegui.busybusiness.core.save.TownHallState(s.otherBills(), s.collectedBills(), s.listed(), plots), id -> null);
            List<BlockPos> all5 = List.of(mine, street, far, deep, pool);
            for (BlockPos p : all5) level.setBlock(p, Blocks.LAVA.defaultBlockState(), 2 | 16);
            boolean away = io.github.marcbalastegui.busybusiness.world.Firefighters.loose(level, v, far) || io.github.marcbalastegui.busybusiness.world.Firefighters.loose(level, v, deep),
                    smithy = io.github.marcbalastegui.busybusiness.world.Firefighters.loose(level, v, pool);
            level.setBlock(pool, Blocks.LAVA.defaultBlockState().setValue(net.minecraft.world.level.block.LiquidBlock.LEVEL, 3), 2 | 16);
            boolean spilt = io.github.marcbalastegui.busybusiness.world.Firefighters.loose(level, v, pool);
            boolean hers = io.github.marcbalastegui.busybusiness.world.Firefighters.loose(level, v, mine),
                    all = io.github.marcbalastegui.busybusiness.world.Firefighters.loose(level, v, street);
            for (BlockPos p : all5) level.setBlock(p, Blocks.AIR.defaultBlockState(), 2 | 16);
            helper.assertTrue(!away, "neither that out of the village nor that far above or below it");
            helper.assertTrue(!smithy && spilt, "the forge's is where it should be, until it runs: " + smithy + ", " + spilt);
            helper.assertTrue(!hers, "on their plot it is theirs");
            helper.assertTrue(all, "in the street it is not");
            world.plans.removeIf(p -> p.bell().equals(bell));
            raze(helper, bell);
        });
    }

    /**
     * A flood (Marc, 25 Dec): cried the day before, with rain from dawn; at midday the water stands in the streets, and
     * part of what the shop has as low as that rots, not what is a block higher. It is gone the day after, and nothing
     * it covered has changed. With a porter paid, nothing is lost.
     */
    @GameTest(template = "floor", batch = "busybusiness_flood", timeoutTicks = 2400)
    public static void theFloodSpoilsWhatIsOnTheFloor(GameTestHelper helper) {
        var level = helper.getLevel();
        BlockPos bell = meadow(level, 108600, 12600);
        List<Villager> people = hamlet(helper, bell, 9, 2000);
        people.get(1).setVillagerData(people.get(1).getVillagerData().setProfession(ModContent.CLERK.get()));
        people.get(2).setVillagerData(people.get(2).getVillagerData().setProfession(ModContent.BANKER.get()));
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.setPos(bell.getX() + 0.5, bell.getY(), bell.getZ() + 4.5);
        BlockPos counter = bell.offset(9, 0, 9), low = counter.east(), high = low.above(), street = bell.offset(-9, 0, 12), step = bell.offset(-9, 0, 15);
        level.setBlockAndUpdate(counter, ModContent.COUNTER.get().defaultBlockState());
        for (BlockPos p : List.of(low, high)) {
            level.setBlockAndUpdate(p, ModContent.STOREROOM.get().defaultBlockState());
            ((StoreroomBlockEntity) level.getBlockEntity(p)).setItem(0, new ItemStack(Items.BREAD, 64));
        }
        level.setBlockAndUpdate(step, Blocks.STONE.defaultBlockState());
        ShopService.registerCounter(level, counter, player.getUUID(), "Tester", null);
        ShopWorld world = ShopWorld.get(level);
        long first = level.getDayTime() / 24000L + 1;
        var step2 = new Object() { int n; long at; int lowBefore, highBefore; };
        java.util.function.ToIntFunction<BlockPos> in = p -> countBread((StoreroomBlockEntity) level.getBlockEntity(p));
        java.util.function.BooleanSupplier waited = () -> level.getGameTime() > step2.at + 45;
        helper.succeedWhen(() -> {
            var v = world.villages().get(bell);
            var shop = world.shops().get(counter);
            if (step2.n == 0) {
                helper.assertTrue(AgencyService.register(level, people.get(1), player.getUUID(), name("Riada"), "food").ok(), "company");
                v = world.villages().get(bell);
                io.github.marcbalastegui.busybusiness.world.Analyst.follow(player, people.get(0).getUUID());
                io.github.marcbalastegui.busybusiness.world.Neighbours.start(level, v);
                io.github.marcbalastegui.busybusiness.world.Downpours.force(level, (int) first, true);
                step2.n = 1;
            }
            if (step2.n == 1) {
                helper.assertTrue(v.village.weather() == io.github.marcbalastegui.busybusiness.core.town.Storms.Weather.WARNED, "it is known the day before");
                helper.assertTrue(shop.lowShare == 0.5, "half of the bread is on the floor: " + shop.lowShare);
                var crier = io.github.marcbalastegui.busybusiness.world.Downpours.crierOf(level, bell);
                helper.assertTrue(crier.isPresent() && bell.closerToCenterThan(crier.get().position(), 5), "a neighbour cries it by the bell");
                level.setDayTime(first * 24000L + 1000);
                step2.at = level.getGameTime();
                step2.n = 2;
            }
            if (step2.n == 2) {
                helper.assertTrue(waited.getAsBoolean() && level.getLevelData().isRaining(), "it rains");
                helper.assertTrue(shop.soakedDay != world.asDate(first) && in.applyAsInt(high) > 64 && in.applyAsInt(low) == 0,
                        "nothing spoilt yet, and what fits is kept off the floor: " + in.applyAsInt(low) + ", " + in.applyAsInt(high));
                for (BlockPos p : List.of(low, high)) {
                    var room = (StoreroomBlockEntity) level.getBlockEntity(p);
                    for (int i = 0; i < room.getContainerSize(); i++) room.setItem(i, i == 0 ? new ItemStack(Items.BREAD, 64) : ItemStack.EMPTY);
                }
                step2.lowBefore = step2.highBefore = 64;
                level.setDayTime(first * 24000L + 7700);
                step2.at = level.getGameTime();
                step2.n = 3;
            }
            if (step2.n == 3) {
                helper.assertTrue(waited.getAsBoolean() && shop.soakedDay == world.asDate(first), "the water gets to the shop");
                int lost = step2.lowBefore - in.applyAsInt(low);
                helper.assertTrue(lost >= 20 && lost <= 26 && in.applyAsInt(high) == step2.highBefore, "a third of the lower one: " + lost + ", " + in.applyAsInt(high));
                io.github.marcbalastegui.busybusiness.world.Downpours.sweepAll(level, v);
                helper.assertTrue(level.getBlockState(street).is(ModContent.FLOOD.get()) && level.getBlockState(street)
                        .getValue(io.github.marcbalastegui.busybusiness.block.FloodBlock.DEPTH) == 3, "water in the street: " + level.getBlockState(street));
                helper.assertTrue(level.getBlockState(step).is(Blocks.STONE) && level.getBlockState(step.above()).isAir(), "and none on the step");
                people.get(4).teleportTo(street.getX() + 0.5, street.getY(), street.getZ() + 0.5);
                var path = people.get(4).getNavigation().createPath(street.offset(-6, 0, 0), 0);
                helper.assertTrue(path != null && path.canReach(), "they walk through it");
                level.setDayTime((first + 1) * 24000L + 7600);
                step2.at = level.getGameTime();
                step2.n = 4;
            }
            if (step2.n == 4) {
                helper.assertTrue(waited.getAsBoolean() && !level.getLevelData().isRaining(), "the rain is over");
                io.github.marcbalastegui.busybusiness.world.Downpours.sweepAll(level, v);
                for (BlockPos p : BlockPos.betweenClosed(bell.offset(-56, 0, -56), bell.offset(56, 1, 56))) {
                    helper.assertTrue(!level.getBlockState(p).is(ModContent.FLOOD.get()), "water left at " + p.subtract(bell));
                }
                helper.assertTrue(level.getBlockState(street.below()).is(Blocks.GRASS_BLOCK), "the ground as it was");
                helper.assertTrue(v.life.chronicle().entries().stream().anyMatch(e -> e.kind() == io.github.marcbalastegui.busybusiness.core.town.Chronicle.Kind.FLOOD), "in the chronicle");
                // Another, with a porter.
                level.setDayTime((first + 4) * 24000L + 2000);
                io.github.marcbalastegui.busybusiness.world.Downpours.force(level, (int) first + 5, true);
                player.getInventory().add(new ItemStack(Items.EMERALD, 5));
                step2.at = level.getGameTime();
                step2.n = 5;
            }
            if (step2.n == 5) {
                helper.assertTrue(waited.getAsBoolean(), "a moment");
                long till = shop.shop.till();
                helper.assertTrue(io.github.marcbalastegui.busybusiness.world.Downpours.hire(player, counter), "a porter is paid");
                helper.assertTrue(shop.shop.till() == till - Money.emeralds(3) || player.getInventory().countItem(Items.EMERALD) == 2, "three emeralds");
                helper.assertTrue(!io.github.marcbalastegui.busybusiness.world.Downpours.hire(player, counter), "only once");
                level.setDayTime((first + 5) * 24000L + 1000);
                step2.at = level.getGameTime();
                step2.n = 6;
            }
            if (step2.n == 6) {
                helper.assertTrue(waited.getAsBoolean(), "a moment");
                ((StoreroomBlockEntity) level.getBlockEntity(low)).setItem(1, new ItemStack(Items.BREAD, 64));
                step2.lowBefore = in.applyAsInt(low);
                level.setDayTime((first + 5) * 24000L + 7700);
                step2.at = level.getGameTime();
                step2.n = 7;
            }
            helper.assertTrue(waited.getAsBoolean() && shop.soakedDay == world.asDate(first + 5) && in.applyAsInt(low) == step2.lowBefore, "nothing is lost: " + in.applyAsInt(low) + " of " + step2.lowBefore);
            world.stormDay = -1;
            level.setWeatherParameters(24000, 0, false, false);
            for (BlockPos p : BlockPos.betweenClosed(bell.offset(-60, 0, -60), bell.offset(60, 1, 60))) {
                if (level.getBlockState(p).is(ModContent.FLOOD.get())) level.setBlock(p, Blocks.AIR.defaultBlockState(), 2 | 16);
            }
            raze(helper, bell);
        });
    }

    /**
     * The worst flood (Marc, 27 Dec): it covers a whole block and more, flowers and all; everybody runs home, umbrella or
     * not, nobody opens, the wind takes leaves off the trees, and when it has gone all of it is back as it was.
     */
    @GameTest(template = "floor", batch = "busybusiness_flood_worst", timeoutTicks = 4000)
    public static void theWorstFloodBreaksThingsAndTheyMendThem(GameTestHelper helper) {
        var level = helper.getLevel();
        BlockPos bell = meadow(level, 116600, 12600);
        List<Villager> people = hamlet(helper, bell, 5, 3000);
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.setPos(bell.getX() + 0.5, bell.getY(), bell.getZ() + 4.5);
        ShopWorld world = ShopWorld.get(level);
        Villager out = people.get(1);
        BlockPos bed = bell.offset(14, 0, 0), flower = bell.offset(-9, 0, 12);
        for (BlockPos p : BlockPos.betweenClosed(bed.offset(-2, 3, -2), bed.offset(2, 3, 2))) level.setBlockAndUpdate(p, Blocks.OAK_PLANKS.defaultBlockState());
        var state = Blocks.WHITE_BED.defaultBlockState().setValue(net.minecraft.world.level.block.BedBlock.FACING, net.minecraft.core.Direction.EAST);
        level.setBlock(bed, state.setValue(net.minecraft.world.level.block.BedBlock.PART, net.minecraft.world.level.block.state.properties.BedPart.FOOT), 2 | 16);
        level.setBlock(bed.east(), state.setValue(net.minecraft.world.level.block.BedBlock.PART, net.minecraft.world.level.block.state.properties.BedPart.HEAD), 2 | 16);
        level.setBlockAndUpdate(flower, Blocks.POPPY.defaultBlockState());
        BlockPos from = bell.offset(-24, 4, -24), to = bell.offset(-8, 4, -8);
        var leaves = Blocks.OAK_LEAVES.defaultBlockState().setValue(net.minecraft.world.level.block.LeavesBlock.PERSISTENT, true);
        for (BlockPos p : BlockPos.betweenClosed(from, to)) level.setBlock(p, leaves, 2 | 16);
        long day = level.getDayTime() / 24000L;
        var step = new Object() { int n; long at; };
        helper.succeedWhen(() -> {
            if (step.n == 0) io.github.marcbalastegui.busybusiness.world.Analyst.follow(player, people.get(0).getUUID());
            var v = world.villages().get(bell);
            helper.assertTrue(v != null && v.village.villagers().size() >= 5, "the village is known");
            if (step.n == 0) {
                step.at = level.getGameTime();
                io.github.marcbalastegui.busybusiness.world.Neighbours.start(level, v);
                v.village.carryHome(out.getUUID(), "busybusiness:umbrella", 1);
                io.github.marcbalastegui.busybusiness.world.Downpours.force(level, (int) day, 3);
                level.setDayTime(day * 24000L + 7800);
                step.n = 1;
            }
            if (step.n == 1) {
                out.getBrain().setMemory(net.minecraft.world.entity.ai.memory.MemoryModuleType.HOME, net.minecraft.core.GlobalPos.of(level.dimension(), bed.east()));
                helper.assertTrue(io.github.marcbalastegui.busybusiness.world.Downpours.keepsHome(level, v), "everybody at home");
                helper.assertTrue(!level.canSeeSky(out.blockPosition().above()), "though they have an umbrella: " + out.blockPosition().subtract(bell));
                // On their own feet, and not put there once they were lost: the water used to take them out of the village.
                if (step.at > 0) {
                    long took = level.getGameTime() - step.at;
                    BusyBusiness.LOGGER.info("The worst flood: home after {} ticks", took);
                    if (took > 640) helper.fail("the water takes them away: " + took);
                    step.at = 0;
                }
                io.github.marcbalastegui.busybusiness.world.Downpours.sweepAll(level, v);
                var depth = io.github.marcbalastegui.busybusiness.block.FloodBlock.DEPTH;
                helper.assertTrue(level.getBlockState(flower).is(ModContent.FLOOD.get()) && level.getBlockState(flower).getValue(depth) == 4, "a whole block over the flower: " + level.getBlockState(flower));
                helper.assertTrue(level.getBlockState(flower.above()).is(ModContent.FLOOD.get()) && level.getBlockState(flower.above()).getValue(depth) == 3, "and more on top: " + level.getBlockState(flower.above()));
                helper.assertTrue(io.github.marcbalastegui.busybusiness.world.Wreckage.missing(v) >= 3, "the wind breaks things: " + io.github.marcbalastegui.busybusiness.world.Wreckage.missing(v));
                level.setDayTime((day + 1) * 24000L + 7600);
                step.n = 2;
            }
            if (step.n == 2) {
                helper.assertTrue(!io.github.marcbalastegui.busybusiness.world.Downpours.keepsHome(level, v) && !level.getLevelData().isRaining(), "it is over");
                step.n = 3;
            }
            int missing = io.github.marcbalastegui.busybusiness.world.Wreckage.missing(v);
            helper.assertTrue(missing == 0, "still to be put back: " + missing);
            io.github.marcbalastegui.busybusiness.world.Downpours.sweepAll(level, v);
            helper.assertTrue(level.getBlockState(flower).is(Blocks.POPPY) && level.getBlockState(flower.above()).isAir(), "the flower as it was: " + level.getBlockState(flower));
            for (BlockPos p : BlockPos.betweenClosed(from, to)) helper.assertTrue(level.getBlockState(p).is(Blocks.OAK_LEAVES), "the leaves as they were: " + p.subtract(bell));
            world.stormDay = -1;
            level.setWeatherParameters(24000, 0, false, false);
            for (BlockPos p : BlockPos.betweenClosed(from, to)) level.setBlock(p, Blocks.AIR.defaultBlockState(), 2 | 16);
            for (BlockPos p : BlockPos.betweenClosed(bed.offset(-2, 0, -2), bed.offset(2, 3, 2))) level.setBlock(p, Blocks.AIR.defaultBlockState(), 2 | 16);
            level.setBlock(flower, Blocks.AIR.defaultBlockState(), 2 | 16);
            raze(helper, bell);
        });
    }

    /**
     * The flood is water like any other (Marc, 27 Dec: slabs and steps were dry, one could neither swim nor drown in it, and
     * it hardly pushed): it fills slabs, steps, fences, the price board and the holes of the street, carries along whoever is
     * in it and drowns whoever it covers. It runs nowhere, and leaves everything as it was.
     */
    @GameTest(template = "floor", batch = "busybusiness_flood_water", timeoutTicks = 2000)
    public static void theFloodIsWaterLikeAnyOther(GameTestHelper helper) {
        var level = helper.getLevel();
        BlockPos bell = meadow(level, 124600, 12600);
        List<Villager> people = hamlet(helper, bell, 5, 3000);
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.setPos(bell.getX() + 0.5, bell.getY(), bell.getZ() + 4.5);
        ShopWorld world = ShopWorld.get(level);
        BlockPos o = bell.offset(-14, 0, 10);
        java.util.Map<BlockPos, net.minecraft.world.level.block.state.BlockState> put = new java.util.LinkedHashMap<>();
        BlockPos slab = o, stairs = o.offset(2, 0, 0), second = o.offset(3, 1, 0), fence = o.offset(5, 0, 0), board = o.offset(7, 0, 0), low = o.offset(9, -1, 0), hole = o.offset(11, -1, 0),
                torch = o.offset(13, 0, 0), broken = o.offset(15, 0, 0);
        put.put(slab, Blocks.SMOOTH_SANDSTONE_SLAB.defaultBlockState());
        put.put(stairs, Blocks.SANDSTONE_STAIRS.defaultBlockState());
        put.put(second.below(), Blocks.SANDSTONE.defaultBlockState());
        put.put(second, Blocks.SANDSTONE_STAIRS.defaultBlockState());
        put.put(fence, Blocks.OAK_FENCE.defaultBlockState());
        put.put(board, ModContent.PRICE_BOARD.get().defaultBlockState());
        put.put(low, Blocks.SMOOTH_SANDSTONE_SLAB.defaultBlockState());
        put.put(hole, Blocks.AIR.defaultBlockState());
        put.put(torch, Blocks.TORCH.defaultBlockState());
        put.put(broken, Blocks.OAK_SLAB.defaultBlockState());
        BlockPos covered = o.offset(1, -1, 4);
        put.put(covered, Blocks.AIR.defaultBlockState());
        // A lane a step lower than the rest, too wide to be a hole.
        for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++) put.put(bell.offset(-20 + x, -1, -24 + z), Blocks.AIR.defaultBlockState());
        BlockPos lane = bell.offset(-12, -1, -16);
        put.put(covered.above(4), Blocks.OAK_PLANKS.defaultBlockState());
        BlockPos post = o.offset(3, 0, 4);
        for (int i = 0; i < 3; i++) put.put(post.above(i), Blocks.OAK_FENCE.defaultBlockState());
        put.put(post.above(3), Blocks.LANTERN.defaultBlockState());
        put.put(o.offset(17, 0, 0), Blocks.CAMPFIRE.defaultBlockState());
        put.forEach((p, s) -> level.setBlock(p, s, 2 | 16));
        var step = new Object() { int n; long at; net.minecraft.world.entity.animal.Cat sinks, swims; net.minecraft.world.phys.Vec3 from; };
        java.util.function.Predicate<BlockPos> wet = p -> level.getFluidState(p).is(net.minecraft.tags.FluidTags.WATER);
        long day = level.getDayTime() / 24000L;
        helper.succeedWhen(() -> {
            if (step.n == 0) io.github.marcbalastegui.busybusiness.world.Analyst.follow(player, people.get(0).getUUID());
            var v = world.villages().get(bell);
            helper.assertTrue(v != null && v.village.villagers().size() >= 5, "the village is known");
            if (step.n == 0) {
                io.github.marcbalastegui.busybusiness.world.Neighbours.start(level, v);
                io.github.marcbalastegui.busybusiness.world.Downpours.force(level, (int) day, 2);
                level.setDayTime(day * 24000L + 7800);
                step.at = level.getGameTime();
                step.n = 1;
            }
            if (step.n == 1) {
                helper.assertTrue(level.getGameTime() > step.at + 45, "a moment");
                io.github.marcbalastegui.busybusiness.world.Downpours.sweepAll(level, v);
                for (BlockPos p : List.of(slab, stairs, fence, board, low, low.above(), covered, covered.above(), lane, lane.above(), post, hole, hole.above(), torch, broken)) helper.assertTrue(wet.test(p), "up to the waist, dry at " + p.subtract(o) + " " + level.getBlockState(p));
                helper.assertTrue(!wet.test(second) && !wet.test(slab.above()), "and no higher");
                io.github.marcbalastegui.busybusiness.world.Downpours.force(level, (int) day, 3);
                step.at = level.getGameTime();
                step.n = 2;
            }
            if (step.n == 2) {
                helper.assertTrue(level.getGameTime() > step.at + 45, "a moment");
                io.github.marcbalastegui.busybusiness.world.Downpours.sweepAll(level, v);
                for (BlockPos p : put.keySet()) helper.assertTrue(wet.test(p) || p.equals(second.below()) || p.equals(covered.above(4)) || p.getX() == post.getX() && p.getZ() == post.getZ() && p.getY() > post.getY() + 1, "the worst, dry at " + p.subtract(o) + " " + level.getBlockState(p));
                for (BlockPos p : List.of(slab, fence, board, low.above(), hole.above(), torch)) helper.assertTrue(wet.test(p.above()), "over their heads, dry over " + p.subtract(o) + " " + level.getBlockState(p.above()));
                // Water that would run if it could, and a slab broken with the flood in it.
                level.updateNeighborsAt(slab, Blocks.STONE);
                level.scheduleTick(slab, net.minecraft.world.level.material.Fluids.WATER, 1);
                level.destroyBlock(broken, false);
                step.sinks = net.minecraft.world.entity.EntityType.CAT.create(level);
                step.swims = net.minecraft.world.entity.EntityType.CAT.create(level);
                step.sinks.moveTo(bell.getX() - 20.5, bell.getY(), bell.getZ() - 20.5);
                step.swims.moveTo(bell.getX() - 20.5, bell.getY(), bell.getZ() - 14.5);
                level.addFreshEntity(step.sinks);
                level.addFreshEntity(step.swims);
                step.sinks.removeFreeWill();
                step.sinks.setAirSupply(20);
                step.from = step.sinks.position();
                step.at = level.getGameTime();
                step.n = 3;
            }
            if (step.n == 3) {
                step.swims.setHealth(step.swims.getMaxHealth());
                helper.assertTrue(!step.sinks.isAlive(), "it drowns: air " + step.sinks.getAirSupply() + ", health " + step.sinks.getHealth() + ", in water " + step.sinks.isInWater());
                double far = step.sinks.position().subtract(step.from).horizontalDistance(), ticks = level.getGameTime() - step.at;
                BusyBusiness.LOGGER.info("The flood: a cat drowned after {} ticks, carried {} blocks; the other has {} air", ticks, far, step.swims.getAirSupply());
                helper.assertTrue(far > 5, "and is carried along: " + far + " in " + ticks);
                helper.assertTrue(step.swims.getAirSupply() > 200, "who can swim keeps its head out: " + step.swims.getAirSupply());
                step.swims.discard();
                level.setDayTime((day + 1) * 24000L + 7600);
                step.at = level.getGameTime();
                step.n = 4;
            }
            helper.assertTrue(level.getGameTime() > step.at + 45, "a moment");
            io.github.marcbalastegui.busybusiness.world.Downpours.sweepAll(level, v);
            for (BlockPos p : BlockPos.betweenClosed(bell.offset(-56, -1, -56), bell.offset(56, 2, 56))) helper.assertTrue(level.getFluidState(p).isEmpty() && !level.getBlockState(p).is(ModContent.FLOOD.get()), "water left at " + p.subtract(o) + " " + level.getBlockState(p));
            put.forEach((p, s) -> helper.assertTrue(level.getBlockState(p) == (p.equals(broken) ? Blocks.AIR.defaultBlockState() : s), "as it was: " + level.getBlockState(p) + " for " + s));
            world.stormDay = -1;
            level.setWeatherParameters(24000, 0, false, false);
            put.keySet().forEach(p -> level.setBlock(p, (p.getY() < bell.getY() ? Blocks.GRASS_BLOCK : Blocks.AIR).defaultBlockState(), 2 | 16));
            raze(helper, bell);
        });
    }

    /** The clock set back to the first day, as {@code /time set noon} does, does not bring back a storm that is over (Marc, 28 Dec). */
    @GameTest(template = "floor", batch = "busybusiness_storm_over", timeoutTicks = 400)
    public static void aStormThatIsOverDoesNotComeBack(GameTestHelper helper) {
        var level = helper.getLevel();
        ShopWorld world = ShopWorld.get(level);
        long day = level.getDayTime() / 24000L;
        java.util.function.IntSupplier about = () -> io.github.marcbalastegui.busybusiness.world.Downpours.about(level, world, io.github.marcbalastegui.busybusiness.world.Downpours.today(level))
                .filter(s -> s.day() == world.stormDay).isPresent() ? 1 : 0;
        level.setDayTime(day * 24000L + 4900);
        io.github.marcbalastegui.busybusiness.world.Downpours.force(level, (int) day, 2);
        helper.assertTrue(about.getAsInt() == 1 && io.github.marcbalastegui.busybusiness.world.Downpours.isPouring(level), "it pours");
        for (int i = 0; i < 5; i++) {
            level.setDayTime(level.getDayTime() + 24000L);
            helper.assertTrue(!io.github.marcbalastegui.busybusiness.world.Downpours.isPouring(level), "it is over the day after");
            level.setDayTime(day * 24000L + 6000);
            helper.assertTrue(!io.github.marcbalastegui.busybusiness.world.Downpours.isPouring(level), "it came back, time " + (i + 1));
        }
        helper.assertTrue(about.getAsInt() == 0, "and it is not about any more");
        helper.assertTrue(world.dateOf(level.getDayTime() / 24000L) == world.stormDay + 5, "the days have gone by for the far villages too");
        ShopWorld again = ShopWorld.load(world.save(new net.minecraft.nbt.CompoundTag(), level.registryAccess()));
        helper.assertTrue(io.github.marcbalastegui.busybusiness.world.Downpours.about(level, again, io.github.marcbalastegui.busybusiness.world.Downpours.today(level, again)).filter(s -> s.day() == again.stormDay).isEmpty(), "nor after saving and loading");
        // Another asked for now does come.
        io.github.marcbalastegui.busybusiness.world.Downpours.force(level, (int) day, 2);
        helper.assertTrue(io.github.marcbalastegui.busybusiness.world.Downpours.isPouring(level), "a new one comes");
        world.stormDay = -1;
        level.setWeatherParameters(24000, 0, false, false);
        helper.succeed();
    }

    /**
     * The golems wait for a flood to pass in their refuge (Marc, 27 Dec), over the water; the firefighters stay out (Marc,
     * 28 Dec) and get out of it the neighbours, to their homes, and the animals, to the refuge. When it is over they all come out.
     */
    @GameTest(template = "floor", batch = "busybusiness_flood_refuge", timeoutTicks = 5000)
    public static void theGolemsTakeRefugeFromTheFlood(GameTestHelper helper) {
        var level = helper.getLevel();
        BlockPos bell = meadow(level, 128600, 12600);
        List<Villager> people = hamlet(helper, bell, 5, 2000);
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.setPos(bell.getX() + 0.5, bell.getY(), bell.getZ() + 4.5);
        ShopWorld world = ShopWorld.get(level);
        BlockPos bed = bell.offset(-22, 0, 22);
        for (BlockPos p : BlockPos.betweenClosed(bed.offset(-2, 3, -2), bed.offset(2, 3, 2))) level.setBlockAndUpdate(p, Blocks.OAK_PLANKS.defaultBlockState());
        var state = Blocks.WHITE_BED.defaultBlockState().setValue(net.minecraft.world.level.block.BedBlock.FACING, net.minecraft.core.Direction.EAST);
        level.setBlock(bed, state.setValue(net.minecraft.world.level.block.BedBlock.PART, net.minecraft.world.level.block.state.properties.BedPart.FOOT), 2 | 16);
        level.setBlock(bed.east(), state.setValue(net.minecraft.world.level.block.BedBlock.PART, net.minecraft.world.level.block.state.properties.BedPart.HEAD), 2 | 16);
        long day = level.getDayTime() / 24000L;
        Villager caught = people.get(1);
        var step = new Object() { int n; long at; net.minecraft.world.entity.animal.Sheep sheep; net.minecraft.world.entity.animal.IronGolem fire; net.minecraft.world.phys.Vec3 stood; double walked; List<net.minecraft.world.entity.animal.IronGolem> golems = new java.util.ArrayList<>(); java.util.Set<BlockPos> ponds = new java.util.HashSet<>(); };
        helper.succeedWhen(() -> {
            if (step.n == 0) io.github.marcbalastegui.busybusiness.world.Analyst.follow(player, people.get(0).getUUID());
            var v = world.villages().get(bell);
            helper.assertTrue(v != null && v.village.villagers().size() >= 5, "the village is known");
            java.util.function.Supplier<String> how = () -> io.github.marcbalastegui.busybusiness.world.Refuge.report(level, v);
            if (step.n == 0) {
                // It is known who is there after a few seconds: only then the firefighter comes.
                io.github.marcbalastegui.busybusiness.world.Firefighters.keep(level, world, v);
                helper.assertTrue(io.github.marcbalastegui.busybusiness.world.Firefighters.of(level, v).size() == 1, "a firefighter");
                io.github.marcbalastegui.busybusiness.world.Neighbours.start(level, v);
                var built = io.github.marcbalastegui.busybusiness.world.Premises.buildAll(level, v);
                // The hospital's garden has its own water, which is there before the flood and after it.
                for (BlockPos p : BlockPos.betweenClosed(bell.offset(-56, -1, -56), bell.offset(56, 3, 56))) if (!level.getFluidState(p).isEmpty()) step.ponds.add(p.immutable());
                BlockPos door = io.github.marcbalastegui.busybusiness.world.Refuge.door(v);
                if (door == null || door.getY() != bell.getY() + 2) helper.fail("a refuge, over the worst water: " + door + " " + built);
                for (int i = 0; i < 3; i++) {
                    var g = EntityType.IRON_GOLEM.create(level);
                    g.moveTo(bell.getX() + 4.5 - 4 * i, bell.getY(), bell.getZ() + 6.5);
                    level.addFreshEntity(g);
                    step.golems.add(g);
                }
                step.fire = io.github.marcbalastegui.busybusiness.world.Firefighters.of(level, v).get(0);
                io.github.marcbalastegui.busybusiness.world.Downpours.force(level, (int) day, 3);
                level.setDayTime(day * 24000L + 2600);
                step.at = level.getGameTime();
                step.n = 1;
            }
            if (step.n == 1) {
                helper.assertTrue(step.golems.stream().allMatch(g -> io.github.marcbalastegui.busybusiness.world.Refuge.isInside(v, g.position())), "they go in before the water comes: " + how.get());
                helper.assertTrue(level.getGameTime() > step.at + 300 && !io.github.marcbalastegui.busybusiness.world.Refuge.isInside(v, step.fire.position()), "but not the firefighter: " + how.get());
                BusyBusiness.LOGGER.info("The refuge: all in after {} ticks, {}", level.getGameTime() - step.at, how.get());
                level.setDayTime(day * 24000L + 7800);
                step.at = level.getGameTime();
                step.n = 2;
            }
            if (step.n == 2) {
                helper.assertTrue(level.getGameTime() > step.at + 45, "a moment");
                io.github.marcbalastegui.busybusiness.world.Downpours.sweepAll(level, v);
                helper.assertTrue(level.getFluidState(io.github.marcbalastegui.busybusiness.world.Refuge.door(v)).isEmpty(), "dry at the top of the steps");
                step.golems.forEach(g -> helper.assertTrue(!g.isInWater(), "and dry inside"));
                caught.moveTo(bell.getX() + 24.5, bell.getY(), bell.getZ() - 23.5);
                caught.getBrain().setMemory(net.minecraft.world.entity.ai.memory.MemoryModuleType.HOME, net.minecraft.core.GlobalPos.of(level.dimension(), bed.east()));
                step.at = level.getGameTime();
                step.n = 3;
            }
            if (step.n == 3) {
                caught.getBrain().setMemory(net.minecraft.world.entity.ai.memory.MemoryModuleType.HOME, net.minecraft.core.GlobalPos.of(level.dimension(), bed.east()));
                caught.setAirSupply(caught.getMaxAirSupply());
                helper.assertTrue(!level.canSeeSky(caught.blockPosition().above()) && !caught.isPassenger() && caught.blockPosition().closerThan(bed, 5), "the neighbour is brought home: " + how.get());
                // The neighbours go first: the sheep, when they are all in.
                if (step.sheep == null) {
                    helper.assertTrue(people.stream().noneMatch(p -> p.isPassenger() || p.isInWater() && level.canSeeSky(p.blockPosition().above())), "all of them: " + how.get());
                    step.sheep = EntityType.SHEEP.create(level);
                    step.sheep.moveTo(bell.getX() - 44.5, bell.getY(), bell.getZ() - 30.5);
                    level.addFreshEntity(step.sheep);
                }
                // There is one firefighter, and neighbours go first: if it had its arms full while the sheep went by, the sheep comes down again.
                if (!step.sheep.isPassenger() && !step.sheep.blockPosition().atY(0).closerThan(bell.atY(0), 62)) step.sheep.moveTo(bell.getX() - 44.5, bell.getY(), bell.getZ() - 30.5);
                // Or if it swam under some roof and is dry there: nobody has to go for it.
                else if (!step.sheep.isPassenger() && !step.sheep.isInWater() && !level.canSeeSky(step.sheep.blockPosition().above())
                        && !io.github.marcbalastegui.busybusiness.world.Refuge.isInside(v, step.sheep.position())) step.sheep.moveTo(bell.getX() - 44.5, bell.getY(), bell.getZ() - 30.5);
                step.sheep.setHealth(step.sheep.getMaxHealth());
                helper.assertTrue(!step.sheep.isPassenger() && io.github.marcbalastegui.busybusiness.world.Refuge.isInside(v, step.sheep.position()), "and the sheep to the refuge: " + step.sheep.blockPosition().subtract(bell) + " wet " + step.sheep.isInWater() + " on " + level.getBlockState(step.sheep.blockPosition().below()) + " sky " + level.canSeeSky(step.sheep.blockPosition().above()) + ", " + (level.getGameTime() - step.at) + " ticks, " + how.get());
                helper.assertTrue(io.github.marcbalastegui.busybusiness.world.Refuge.rescued(bell) >= 1, "in its arms");
                // And out again, up and down the streets.
                if (step.stood != null) step.walked += step.fire.position().subtract(step.stood).horizontalDistance();
                step.stood = step.fire.position();
                helper.assertTrue(step.walked > 12 && !io.github.marcbalastegui.busybusiness.world.Refuge.isInside(v, step.fire.position()), "and it goes on looking: " + step.walked + ", " + how.get());
                BusyBusiness.LOGGER.info("The refuge: all safe after {} ticks, {}", level.getGameTime() - step.at, how.get());
                level.setDayTime((day + 1) * 24000L + 7600);
                step.at = level.getGameTime();
                step.n = 4;
            }
            helper.assertTrue(!step.fire.isVehicle() && how.get().contains("shut false") && !how.get().contains("sheltering"), "over: " + how.get());
            helper.assertTrue(!step.sheep.hasRestriction(), "and the sheep goes where it likes");
            helper.assertTrue(level.getGameTime() > step.at + 45, "a moment");
            io.github.marcbalastegui.busybusiness.world.Downpours.sweepAll(level, v);
            for (BlockPos p : BlockPos.betweenClosed(bell.offset(-56, -1, -56), bell.offset(56, 3, 56))) helper.assertTrue(level.getFluidState(p).isEmpty() != step.ponds.contains(p) && !level.getBlockState(p).is(ModContent.FLOOD.get()), "water left, or a pond gone, at " + p.subtract(bell) + " " + level.getBlockState(p));
            world.stormDay = -1;
            level.setWeatherParameters(24000, 0, false, false);
            step.golems.forEach(net.minecraft.world.entity.Entity::discard);
            step.fire.discard();
            step.sheep.discard();
            raze(helper, bell);
        });
    }

    /**
     * A storm asked for by command comes even where it never rains, and the shopkeeper's umbrellas sell once they have a
     * price (Marc, 27 Dec: in a dry village the command did nothing).
     */
    @GameTest(template = "floor", batch = "busybusiness_storm_dry", timeoutTicks = 2400)
    public static void theyBuyUmbrellasEvenWhereItNeverRains(GameTestHelper helper) { stormGoods(helper, 120600, "savanna", ModContent.UMBRELLA.get(), "busybusiness:umbrella"); }

    /** In the desert it is scarves they buy, and the food under the open sky spoils while what has a roof over it does not (Marc, 27 Dec). */
    @GameTest(template = "floor", batch = "busybusiness_storm_scarves", timeoutTicks = 2400)
    public static void theyBuyScarvesInTheDesert(GameTestHelper helper) { stormGoods(helper, 126600, "desert", ModContent.SCARF.get(), "busybusiness:scarf"); }

    private static void stormGoods(GameTestHelper helper, int far, String biome, net.minecraft.world.item.Item cover, String good) {
        var level = helper.getLevel();
        BlockPos bell = meadow(level, far, 12600);
        List<Villager> people = hamlet(helper, bell, 12, 2000);
        level.getServer().getCommands().performPrefixedCommand(level.getServer().createCommandSourceStack().withLevel(level).withPosition(bell.getCenter()), "fillbiome ~-4 ~-4 ~-4 ~4 ~4 ~4 minecraft:" + biome);
        helper.assertTrue(!level.getBiome(bell).value().hasPrecipitation(), "a dry place");
        people.get(1).setVillagerData(people.get(1).getVillagerData().setProfession(ModContent.CLERK.get()));
        people.get(2).setVillagerData(people.get(2).getVillagerData().setProfession(ModContent.BANKER.get()));
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        BlockPos counter = bell.offset(6, 0, 6);
        player.setPos(counter.getX() + 0.5, counter.getY(), counter.getZ() + 2.5);
        level.setBlockAndUpdate(counter, ModContent.COUNTER.get().defaultBlockState().setValue(io.github.marcbalastegui.busybusiness.block.ShopPartBlock.FACING, net.minecraft.core.Direction.NORTH));
        level.setBlockAndUpdate(counter.south(), ModContent.STOREROOM.get().defaultBlockState());
        ((StoreroomBlockEntity) level.getBlockEntity(counter.south())).setItem(0, new ItemStack(cover, 16));
        ShopService.registerCounter(level, counter, player.getUUID(), "Tester", null);
        ShopWorld world = ShopWorld.get(level);
        // The rain is everybody's: a village another test left where it does rain would bring it here.
        var others = world.villages().keySet().stream().filter(b -> !b.equals(bell)).toList();
        if (!others.isEmpty()) BusyBusiness.LOGGER.info("Left by other tests: {}", others);
        others.forEach(world::forgetVillage);
        var step = new Object() { int n; };
        helper.succeedWhen(() -> {
            var v = world.villages().get(bell);
            var shop = world.shops().get(counter);
            if (step.n == 0) {
                helper.assertTrue(AgencyService.register(level, people.get(1), player.getUUID(), name("Seco"), "tools").ok(), "company");
                helper.assertTrue(BankService.openAccount(level, people.get(2), player).ok(), "account");
                var stall = TownHallService.rentStall(level, people.get(0), player, counter);
                helper.assertTrue(stall.ok(), "a stall: " + stall.message().getString());
                v = world.villages().get(bell);
                io.github.marcbalastegui.busybusiness.world.Analyst.follow(player, people.get(0).getUUID());
                io.github.marcbalastegui.busybusiness.world.Neighbours.start(level, v);
                step.n = 1;
            }
            if (step.n == 1) {
                helper.assertTrue(shop.shop != null && shop.shop.hasPremises(), "the shop is on its land");
                shop.shop.setStaffed(true);
                io.github.marcbalastegui.busybusiness.world.Downpours.force(level, (int) (level.getDayTime() / 24000L) + 1, 2);
                step.n = 2;
            }
            helper.assertTrue(step.n > 3 || v.village.weather() == io.github.marcbalastegui.busybusiness.core.town.Storms.Weather.WARNED, "they have heard of it");
            if (step.n == 2) {
                shop.shop.setPrice(good, Money.emeralds(2));
                io.github.marcbalastegui.busybusiness.world.CustomerVisits.arrivalChance = 1;
                step.n = 3;
            }
            var room = (StoreroomBlockEntity) level.getBlockEntity(counter.south());
            helper.assertTrue(room.countItem(cover) < 16 && (step.n > 3 || shop.shop.till() > 0), "somebody buys one: " + io.github.marcbalastegui.busybusiness.world.CustomerVisits.visitorsAt(counter) + " at the counter");
            if (biome.equals("desert")) {
                int day = (int) (level.getDayTime() / 24000L);
                if (step.n == 3) {
                    // Bread under the sky, and a storm that is already in the streets.
                    room.setItem(5, new ItemStack(net.minecraft.world.item.Items.BREAD, 40));
                    level.setBlockAndUpdate(counter.south().above(3), Blocks.OAK_PLANKS.defaultBlockState());
                    v.village.carryHome(people.get(4).getUUID(), good, 1);
                    io.github.marcbalastegui.busybusiness.world.Downpours.force(level, day, 1);
                    level.setDayTime(day * 24000L + 7700);
                    step.n = 4;
                    helper.fail("the haze");
                }
                if (step.n == 4) {
                    Villager with = people.get(4);
                    with.teleportTo(bell.getX() + 2.5, bell.getY(), bell.getZ() + 2.5);
                    helper.assertTrue(with.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.CHEST).is(ModContent.SCARF.get()) && with.getMainHandItem().isEmpty(), "the scarf is on: " + with.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.CHEST));
                    helper.assertTrue(!io.github.marcbalastegui.busybusiness.world.Downpours.keepsHome(level, v) && io.github.marcbalastegui.busybusiness.world.Sandstorms.blows(level, v) == 1 && !level.getLevelData().isRaining(), "a haze shuts nothing, and it does not rain: at home " + io.github.marcbalastegui.busybusiness.world.Downpours.keepsHome(level, v) + ", blows " + io.github.marcbalastegui.busybusiness.world.Sandstorms.blows(level, v) + ", rain " + level.getLevelData().isRaining() + ", hour " + level.getDayTime());
                    helper.assertTrue(room.countItem(net.minecraft.world.item.Items.BREAD) == 40, "a haze spoils nothing");
                    io.github.marcbalastegui.busybusiness.world.Downpours.force(level, day, 3);
                    step.n = 5;
                    helper.fail("the storm");
                }
                if (step.n == 5) {
                    helper.assertTrue(shop.soakedDay == world.asDate(day), "the storm is in the shop");
                    helper.assertTrue(room.countItem(net.minecraft.world.item.Items.BREAD) == 40, "under a roof nothing spoils: " + room.countItem(net.minecraft.world.item.Items.BREAD));
                    level.setBlockAndUpdate(counter.south().above(3), Blocks.AIR.defaultBlockState());
                    shop.soakedDay = -1;
                    step.n = 6;
                    helper.fail("the roof is off");
                }
                int bread = room.countItem(net.minecraft.world.item.Items.BREAD);
                helper.assertTrue(bread < 25 && bread > 8, "under the sky the sand gets in: " + bread);
                helper.assertTrue(room.countItem(cover) > 0, "and does nothing to the scarves");
                level.setBlockAndUpdate(counter.south().above(3), Blocks.AIR.defaultBlockState());
                io.github.marcbalastegui.busybusiness.world.Sandstorms.clear(level, v);
            }
            io.github.marcbalastegui.busybusiness.world.CustomerVisits.arrivalChance = 0.08;
            world.stormDay = -1;
            raze(helper, bell);
        });
    }

    /**
     * The worst sandstorm in a village with a souk (Marc, 27 Dec): it has windkeepers and no firefighters; they put out a fire,
     * blow the horn, take in the awnings and put up windbreaks; the sand piles up, they bring home whoever is lost and undo a
     * whirlwind; and when it is over nothing is left of it and all the awnings hang where they did.
     */
    @GameTest(template = "floor", batch = "busybusiness_sandstorm", timeoutTicks = 22000)
    public static void theWorstSandstormAndTheWindkeepers(GameTestHelper helper) {
        var level = helper.getLevel();
        var at = new net.minecraft.world.level.ChunkPos(2040, 1800);
        var middle = at.getMiddleBlockPosition(level.getMinBuildHeight() + 10);
        var chunks = net.minecraft.world.level.ChunkPos.rangeClosed(at, 9).toList();
        chunks.forEach(cp -> level.setChunkForced(cp.x, cp.z, true));
        ShopWorld world = ShopWorld.get(level);
        // The rain is everybody's: a village another test left where it does rain would bring it here.
        world.villages().keySet().stream().toList().forEach(world::forgetVillage);
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        long began = level.getGameTime();
        int day = (int) (level.getDayTime() / 24000L) + 2;
        var step = new Object() { int n; BlockPos bell, fire; ShopWorld.VillageEntry v; java.util.Map<BlockPos, net.minecraft.world.level.block.state.BlockState> awnings = new java.util.HashMap<>(); int guided; long since; String why = "still at it"; Villager one; double behind; int led, indoors, broom; boolean rounds, held; String fishery; };
        java.util.function.BiConsumer<Integer, String> next = (n, what) -> {
            BusyBusiness.LOGGER.info("Sandstorm: {} after {} ticks; {}", what, level.getGameTime() - step.since, step.v == null ? "" : io.github.marcbalastegui.busybusiness.world.Downpours.report(level, step.v));
            step.since = level.getGameTime();
            step.n = n;
            helper.fail(what);
        };
        helper.succeedWhen(() -> {
            long t = level.getGameTime() - began;
            if (step.n == 0) {
                step.since = level.getGameTime();
                helper.assertTrue(t > 60, "the land");
                level.setDayTime((day - 1) * 24000L + 500);
                level.getEntitiesOfClass(net.minecraft.world.entity.Entity.class, new net.minecraft.world.phys.AABB(middle).inflate(150, 60, 150),
                        x -> !(x instanceof ServerPlayer)).forEach(net.minecraft.world.entity.Entity::discard);
                step.bell = io.github.marcbalastegui.busybusiness.world.TownStructure.layOut(level, "desert_souk", "desert", 0, middle);
                next.accept(1, "laid out");
            }
            if (step.n == 1) {
                helper.assertTrue(t > 140, "its people");
                player.setPos(step.bell.getX() + 0.5, step.bell.getY(), step.bell.getZ() + 3.5);
                io.github.marcbalastegui.busybusiness.world.Analyst.follow(player, java.util.UUID.randomUUID());
                step.v = world.villages().get(step.bell);
                helper.assertTrue(step.v != null, "the village is known");
                io.github.marcbalastegui.busybusiness.world.Neighbours.start(level, step.v);
                for (BlockPos p : BlockPos.betweenClosed(step.bell.offset(-70, -4, -70), step.bell.offset(70, 14, 70))) {
                    if (level.getBlockState(p).is(ModContent.AWNING.get())) step.awnings.put(p.immutable(), level.getBlockState(p));
                }
                helper.assertTrue(step.awnings.size() > 20, "awnings: " + step.awnings.size());
                next.accept(2, "a village with " + step.awnings.size() + " of awning");
            }
            var v = step.v;
            var keepers = io.github.marcbalastegui.busybusiness.world.Windkeepers.of(level, v);
            helper.assertTrue(keepers.size() >= 2 && keepers.size() <= 4, "windkeepers: " + keepers.size());
            helper.assertTrue(io.github.marcbalastegui.busybusiness.world.Firefighters.of(level, v).isEmpty(), "and no firefighters");
            helper.assertTrue(keepers.stream().noneMatch(k -> v.village.villager(k.getUUID()).isPresent()), "who are nobody's neighbours");
            if (step.n == 2) {
                // They go about the village, and have a bed of their own that they go to late.
                BlockPos post = io.github.marcbalastegui.busybusiness.world.Windkeepers.post(v);
                step.rounds |= keepers.stream().anyMatch(k -> !k.blockPosition().closerThan(post, 18));
                helper.assertTrue(step.rounds, "they stand still: " + io.github.marcbalastegui.busybusiness.world.Downpours.report(level, v));
                helper.assertTrue(keepers.stream().allMatch(k -> io.github.marcbalastegui.busybusiness.world.Windkeepers.bedOf(k).isPresent()), "no bed: " + keepers.stream().map(k -> k.tickCount).toList());
                helper.assertTrue(keepers.stream().map(k -> io.github.marcbalastegui.busybusiness.world.Windkeepers.bedOf(k).get()).distinct().count() == keepers.size(), "each their own");
                if (level.getDayTime() % 24000L < 14000) {
                    level.setDayTime((day - 2) * 24000L + 15600);
                    next.accept(2, "about the village; now it is late");
                }
                helper.assertTrue(keepers.stream().allMatch(Villager::isSleeping), "still up: " + io.github.marcbalastegui.busybusiness.world.Downpours.report(level, v));
                level.setDayTime((day - 1) * 24000L + 600);
                step.fire = level.getHeightmapPos(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, step.bell.offset(5, 0, 5));
                level.setBlock(step.fire, Blocks.FIRE.defaultBlockState(), 2 | 16);
                next.accept(3, "fire at " + step.fire);
            }
            if (step.n == 3) {
                helper.assertTrue(!level.getBlockState(step.fire).is(Blocks.FIRE), "still burning");
                io.github.marcbalastegui.busybusiness.world.Downpours.force(level, day, 3);
                level.setDayTime((day - 1) * 24000L + 5100);
                next.accept(4, "it is out");
            }
            if (step.n == 4) {
                helper.assertTrue(io.github.marcbalastegui.busybusiness.world.Windkeepers.done(step.bell, "HORN") > 0, "the horn: " + io.github.marcbalastegui.busybusiness.world.Downpours.report(level, v));
                helper.assertTrue(step.awnings.keySet().stream().noneMatch(p -> level.getBlockState(p).is(ModContent.AWNING.get())), "the awnings are in: " + io.github.marcbalastegui.busybusiness.world.Downpours.report(level, v));
                helper.assertTrue(step.awnings.keySet().stream().noneMatch(p -> level.getBlockState(p.below()).is(Blocks.LANTERN) && level.getBlockState(p.below()).getValue(net.minecraft.world.level.block.LanternBlock.HANGING)), "no lantern in the air");
                helper.assertTrue(io.github.marcbalastegui.busybusiness.world.Windkeepers.done(step.bell, "SCREEN") > 0, "the windbreaks: " + io.github.marcbalastegui.busybusiness.world.Downpours.report(level, v));
                level.setDayTime(day * 24000L + 7700);
                next.accept(5, "all is ready");
            }
            if (step.n == 5) {
                io.github.marcbalastegui.busybusiness.world.Sandstorms.sweepAll(level, v);
                int deepest = 0;
                for (BlockPos p : BlockPos.betweenClosed(step.bell.offset(-30, -2, -30), step.bell.offset(30, 1, 30))) {
                    var s = level.getBlockState(p);
                    if (!s.is(ModContent.DRIFT.get())) continue;
                    deepest = Math.max(deepest, s.getValue(io.github.marcbalastegui.busybusiness.block.DriftBlock.LAYERS));
                    helper.assertTrue(!level.getBlockState(p.below()).isAir(), "sand on nothing: " + p);
                }
                if ((level.getGameTime() - step.since) % 100 == 50) {
                    BusyBusiness.LOGGER.info("Sandstorm: waiting with {} of sand, at home {}, rain {}; {}", deepest, io.github.marcbalastegui.busybusiness.world.Downpours.keepsHome(level, v),
                            level.getLevelData().isRaining(), io.github.marcbalastegui.busybusiness.world.Downpours.report(level, v));
                }
                helper.assertTrue(deepest == 7, "nearly a block of sand: " + deepest);
                helper.assertTrue(io.github.marcbalastegui.busybusiness.world.Downpours.keepsHome(level, v) && !level.getLevelData().isRaining(), "all at home, and no rain");
                helper.assertTrue(io.github.marcbalastegui.busybusiness.world.BeermanHome.bed(level, v) != null, "no bed for the beerman");
                helper.assertTrue(io.github.marcbalastegui.busybusiness.world.BeermanHome.isHome(step.bell), "the beerman is not at home: " + io.github.marcbalastegui.busybusiness.world.Tavern.beermanOf(level, v).map(x -> x.blockPosition().subtract(step.bell).toShortString()));
                Villager one = level.getEntitiesOfClass(Villager.class, new net.minecraft.world.phys.AABB(step.bell).inflate(60, 12, 60),
                        x -> v.life.person(x.getUUID()).isPresent() && io.github.marcbalastegui.busybusiness.world.Downpours.isBusy(x.getUUID()) && level.canSeeSky(x.blockPosition().above())).stream().findFirst().orElse(null);
                helper.assertTrue(one != null, "somebody out in it");
                step.guided = io.github.marcbalastegui.busybusiness.world.Sandstorms.guidedAt(step.bell);
                step.one = one;
                io.github.marcbalastegui.busybusiness.world.Sandstorms.lose(level, v, one);
                // In a hole two deep, which they cannot get out of alone: the windkeeper has to take them by the hand.
                BlockPos hole = one.blockPosition();
                level.setBlockAndUpdate(hole.below(3), Blocks.SANDSTONE.defaultBlockState());
                for (int i = 2; i >= 0; i--) level.setBlock(hole.below(i), Blocks.AIR.defaultBlockState(), 2 | 16);
                one.moveTo(net.minecraft.world.phys.Vec3.atBottomCenterOf(hole.below(2)));
                next.accept(6, "somebody is lost");
            }
            if (step.n == 6) {
                helper.assertTrue(io.github.marcbalastegui.busybusiness.world.Sandstorms.guidedAt(step.bell) > step.guided, "nobody finds them: " + io.github.marcbalastegui.busybusiness.world.Downpours.report(level, v));
                next.accept(10, "found");
            }
            if (step.n == 10) {
                step.held |= io.github.marcbalastegui.busybusiness.world.Windkeepers.isHeld(step.one.getUUID());
                if (io.github.marcbalastegui.busybusiness.world.Windkeepers.isLed(step.one.getUUID()) && ++step.led > 60 && level.canSeeSky(step.one.blockPosition().above())) {
                    step.behind = Math.max(step.behind, keepers.stream().mapToDouble(k -> k.distanceTo(step.one)).min().orElse(99));
                }
                helper.assertTrue(!level.canSeeSky(step.one.blockPosition().above()), "not home yet: " + step.one.blockPosition().subtract(step.bell) + " " + io.github.marcbalastegui.busybusiness.world.Downpours.report(level, v));
                helper.assertTrue(step.led > 0 && !io.github.marcbalastegui.busybusiness.world.Windkeepers.isLed(step.one.getUUID()), "under a roof, but not home yet: " + step.led);
                BusyBusiness.LOGGER.info("Sandstorm: home behind the lantern after {}, never further than {}", step.led, step.behind);
                if (!step.held) throw new IllegalStateException("out of the hole without a hand");
                if (step.behind >= 14) throw new IllegalStateException("they do not follow: " + step.behind);
                // The muleteer happens to come in the middle of it: he is to end up in the church with the rest, and stay there.
                level.setDayTime(day * 24000L + 7700);
                var fishery = io.github.marcbalastegui.busybusiness.world.Fisheries.found(level, world, step.bell.offset(300, 0, 0), io.github.marcbalastegui.busybusiness.core.region.Fishery.Size.LARGE);
                world.region.join(String.valueOf(step.bell.asLong()), "Souk", step.bell.getX(), step.bell.getZ(), v.life);
                world.region.sendFish(String.valueOf(step.bell.asLong()), new io.github.marcbalastegui.busybusiness.core.region.Region.FishLoad(world.dateOf(day) + 1, fishery.fishery.id(), 12, 40));
                step.fishery = fishery.fishery.id();
                next.accept(11, "the muleteer");
            }
            if (step.n == 11) {
                if (level.getDayTime() % 24000 > 12000) level.setDayTime(day * 24000L + 7700);
                var men = level.getEntitiesOfClass(Villager.class, new net.minecraft.world.phys.AABB(step.bell).inflate(90), x -> x.isAlive() && "muleteer".equals(x.getPersistentData().getString("busybusiness:odd")));
                helper.assertTrue(men.size() == 1, "muleteers: " + men.size());
                Villager man = men.get(0);
                boolean in = !level.canSeeSky(man.blockPosition().above()) && io.github.marcbalastegui.busybusiness.world.Downpours.isBusy(man.getUUID()) && !man.isNoAi()
                        && v.town.pews().stream().anyMatch(p -> p.closerToCenterThan(man.position(), 4));
                step.indoors = in ? step.indoors + 1 : 0;
                helper.assertTrue(step.indoors > 300, "the muleteer does not stay in the church: " + man.blockPosition().subtract(step.bell) + ", " + step.indoors + " " + io.github.marcbalastegui.busybusiness.world.Downpours.report(level, v));
                world.fisheries.remove(step.fishery);
                world.region.forget(String.valueOf(step.bell.asLong()));
                level.setDayTime(day * 24000L + 9000);
                var from = step.bell.getCenter().subtract(0.8 * 34, 0, 0.6 * 34);
                io.github.marcbalastegui.busybusiness.world.Sandstorms.whirl(level, v, from);
                next.accept(7, "a whirlwind");
            }
            if (step.n == 7) {
                if (io.github.marcbalastegui.busybusiness.world.Sandstorms.undoneAt(step.bell) == 0 && io.github.marcbalastegui.busybusiness.world.Sandstorms.whirls(level, v).isEmpty()) {
                    io.github.marcbalastegui.busybusiness.world.Sandstorms.whirl(level, v, step.bell.getCenter().subtract(0.8 * 40, 0, 0.6 * 40));
                }
                helper.assertTrue(io.github.marcbalastegui.busybusiness.world.Sandstorms.undoneAt(step.bell) > 0, "it goes on: " + io.github.marcbalastegui.busybusiness.world.Downpours.report(level, v));
                level.setDayTime((day + 1) * 24000L + 500);
                next.accept(8, "undone");
            }
            helper.assertTrue(level.getGameTime() % 40 == 0, step.why); // looking is slow
            int sand = 0;
            for (BlockPos p : BlockPos.betweenClosed(step.bell.offset(-75, -5, -75), step.bell.offset(75, 14, 75))) {
                var s = level.getBlockState(p);
                if (s.is(ModContent.DRIFT.get()) || s.is(ModContent.WINDBREAK.get()) || s.is(ModContent.WIND_STAKE.get())) sand++;
            }
            if (sand > 0 && level.getGameTime() % 400 == 0) BusyBusiness.LOGGER.info("Sandstorm: {} left after {}; {}", sand, level.getGameTime() - step.since, io.github.marcbalastegui.busybusiness.world.Downpours.report(level, v));
            if (step.n == 8) step.broom = Math.max(step.broom, io.github.marcbalastegui.busybusiness.world.Sweepers.most(step.bell));
            if (step.n == 8 && io.github.marcbalastegui.busybusiness.world.Sweepers.isOn(level, v)) helper.fail("they are all sweeping: " + step.broom + ", " + sand + " left");
            if (step.n == 8 && step.broom < 6) throw new IllegalStateException("few with a broom: " + step.broom);
            if (step.n == 8 && sand < 5000 && io.github.marcbalastegui.busybusiness.world.Wreckage.missing(v) == 0) {
                // They go on till the afternoon; whatever is left by the next one goes by itself.
                level.setDayTime(day * 24000L + 38100);
                next.accept(9, "well on its way");
            }
            // Nobody mends in the evening: if the wind broke much, they go on for another morning.
            if (step.n == 8 && level.getDayTime() % 24000 > 12000) level.setDayTime((day + 1) * 24000L + 500);
            step.why = "sand " + sand + ", missing " + io.github.marcbalastegui.busybusiness.world.Wreckage.missing(v) + ", awnings " + step.awnings.entrySet().stream().filter(x -> level.getBlockState(x.getKey()) != x.getValue()).map(x -> x.getKey().subtract(step.bell) + " " + level.getBlockState(x.getKey())).toList()
                    + ", dressed otherwise " + level.getEntitiesOfClass(Villager.class, new net.minecraft.world.phys.AABB(step.bell).inflate(40, 12, 40), x -> v.life.person(x.getUUID()).isPresent() && x.getVillagerData().getType() != net.minecraft.world.entity.npc.VillagerType.DESERT).size();
            helper.assertTrue(sand == 0, "still to be cleared: " + sand);
            helper.assertTrue(io.github.marcbalastegui.busybusiness.world.Windkeepers.done(step.bell, "SHOVEL") > 5 && io.github.marcbalastegui.busybusiness.world.Windkeepers.done(step.bell, "RAISE") > 0, "they did it");
            helper.assertTrue(level.getEntitiesOfClass(Villager.class, new net.minecraft.world.phys.AABB(step.bell).inflate(40, 12, 40), x -> v.life.person(x.getUUID()).isPresent())
                    .stream().allMatch(x -> x.getVillagerData().getType() == net.minecraft.world.entity.npc.VillagerType.DESERT), "dressed as people of the desert");
            helper.assertTrue(io.github.marcbalastegui.busybusiness.world.Wreckage.missing(v) == 0, "still to be put back: " + io.github.marcbalastegui.busybusiness.world.Wreckage.missing(v));
            // A stall of the market that has lost its seller since has a beam and no awning: that is not the storm's doing.
            java.util.function.Predicate<BlockPos> stall = p -> v.market != null && java.util.stream.IntStream.range(0, v.market.stalls()).anyMatch(i -> v.market.stall(i).atY(0).distSqr(p.atY(0)) <= 18);
            var wrong = step.awnings.entrySet().stream().filter(x -> level.getBlockState(x.getKey()) != x.getValue() && !stall.test(x.getKey())).map(x -> x.getKey().subtract(step.bell)).toList();
            long hang = step.awnings.entrySet().stream().filter(x -> level.getBlockState(x.getKey()) == x.getValue()).count();
            helper.assertTrue(hang > step.awnings.size() * 3 / 4, "awnings that hang again: " + hang + " of " + step.awnings.size());
            helper.assertTrue(wrong.isEmpty(), "awnings that are not as they were: " + wrong);
            BusyBusiness.LOGGER.info("Sandstorm: all as it was after {} ticks; {}", level.getGameTime() - step.since, io.github.marcbalastegui.busybusiness.world.Downpours.report(level, v));
            world.stormDay = -1;
            level.getEntitiesOfClass(net.minecraft.world.entity.Entity.class, new net.minecraft.world.phys.AABB(middle).inflate(150, 60, 150),
                    x -> !(x instanceof ServerPlayer)).forEach(net.minecraft.world.entity.Entity::discard);
            world.forgetVillage(step.bell);
            chunks.forEach(cp -> level.setChunkForced(cp.x, cp.z, false));
        });
    }

    /** The barrels of the shops are only for show: nobody takes a trade from one (Marc, 27 Dec). */
    @GameTest(template = "floor")
    public static void aBarrelOfTheShopsGivesNobodyATrade(GameTestHelper helper) {
        for (var s : ModContent.CASK.get().getStateDefinition().getPossibleStates()) {
            helper.assertTrue(net.minecraft.world.entity.ai.village.poi.PoiTypes.forState(s).isEmpty(), "no work block: " + s);
        }
        helper.succeed();
    }

    /** In the rain whoever has an umbrella puts it up, and who has none goes home. */
    @GameTest(template = "floor", batch = "busybusiness_umbrellas", timeoutTicks = 1600)
    public static void theyRunFromTheRainOrPutUpAnUmbrella(GameTestHelper helper) {
        var level = helper.getLevel();
        BlockPos bell = meadow(level, 112600, 12600);
        List<Villager> people = hamlet(helper, bell, 5, 3000);
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.setPos(bell.getX() + 0.5, bell.getY(), bell.getZ() + 4.5);
        ShopWorld world = ShopWorld.get(level);
        Villager dry = people.get(1), wet = people.get(2);
        // A roof with a bed under it.
        BlockPos bed = bell.offset(14, 0, 0);
        for (BlockPos p : BlockPos.betweenClosed(bed.offset(-2, 3, -2), bed.offset(2, 3, 2))) level.setBlockAndUpdate(p, Blocks.OAK_PLANKS.defaultBlockState());
        var state = Blocks.WHITE_BED.defaultBlockState().setValue(net.minecraft.world.level.block.BedBlock.FACING, net.minecraft.core.Direction.EAST);
        level.setBlock(bed, state.setValue(net.minecraft.world.level.block.BedBlock.PART, net.minecraft.world.level.block.state.properties.BedPart.FOOT), 2 | 16);
        level.setBlock(bed.east(), state.setValue(net.minecraft.world.level.block.BedBlock.PART, net.minecraft.world.level.block.state.properties.BedPart.HEAD), 2 | 16);
        var step = new Object() { int n; boolean up; };
        helper.succeedWhen(() -> {
            if (step.n == 0) io.github.marcbalastegui.busybusiness.world.Analyst.follow(player, people.get(0).getUUID());
            var v = world.villages().get(bell);
            helper.assertTrue(v != null && v.village.villagers().size() >= 5, "the village is known");
            if (step.n == 0) {
                io.github.marcbalastegui.busybusiness.world.Neighbours.start(level, v);
                v.village.carryHome(dry.getUUID(), "busybusiness:umbrella", 1);
                io.github.marcbalastegui.busybusiness.world.Downpours.force(level, (int) (level.getDayTime() / 24000L), false);
                step.n = 1;
            }
            wet.getBrain().setMemory(net.minecraft.world.entity.ai.memory.MemoryModuleType.HOME, net.minecraft.core.GlobalPos.of(level.dimension(), bed.east()));
            if (dry.getMainHandItem().is(ModContent.UMBRELLA.get())) step.up = true;
            helper.assertTrue(step.up, "one puts up the umbrella");
            if (step.n < 3) helper.assertTrue(wet.getMainHandItem().isEmpty() && !level.canSeeSky(wet.blockPosition().above()), "the other is under a roof: " + wet.blockPosition().subtract(bell));
            helper.assertTrue(BlockPos.betweenClosedStream(bell.offset(-20, 0, -20), bell.offset(20, 0, 20)).noneMatch(p -> level.getBlockState(p).is(ModContent.FLOOD.get())), "only rain: no water in the streets");
            if (step.n == 1) {
                level.setDayTime((level.getDayTime() / 24000L + 1) * 24000L + 1000);
                step.n = 2;
            }
            if (step.n == 2) {
                helper.assertTrue(dry.getMainHandItem().isEmpty() && !level.getLevelData().isRaining(), "and it is put away when it stops");
                world.stormDay = -1;
                level.setWeatherParameters(0, 6000, true, false); // the game's own rain
                if (!v.village.hasUmbrella(dry.getUUID())) v.village.carryHome(dry.getUUID(), "busybusiness:umbrella", 1); // the wind may have had it
                wet.teleportTo(bell.getX() - 6.5, bell.getY(), bell.getZ() + 0.5);
                step.n = 3;
            }
            if (step.n == 3) {
                if (!level.canSeeSky(dry.blockPosition().above())) dry.teleportTo(bell.getX() - 6.5, bell.getY(), bell.getZ() - 4.5); // under the roof there is no rain
                helper.assertTrue(dry.getMainHandItem().is(ModContent.UMBRELLA.get()), "in any other rain too: " + dry.blockPosition().subtract(bell) + " " + dry.getMainHandItem() + " raining " + level.isRainingAt(dry.blockPosition().above()));
                helper.assertTrue(!io.github.marcbalastegui.busybusiness.world.Downpours.isBusy(wet.getUUID()), "but nobody runs from it");
                level.setWeatherParameters(24000, 0, false, false);
                step.n = 4;
            }
            helper.assertTrue(dry.getMainHandItem().isEmpty(), "and away again");
            world.stormDay = -1;
            for (BlockPos p : BlockPos.betweenClosed(bed.offset(-2, 0, -2), bed.offset(2, 3, 2))) level.setBlock(p, Blocks.AIR.defaultBlockState(), 2 | 16);
            raze(helper, bell);
        });
    }

    /** What the dealer sells does not do the same to everybody, and always the same to each. */
    @GameTest(template = "floor", batch = "busybusiness_dealer_effects")
    public static void notEverybodyTakesASubstanceTheSame(GameTestHelper helper) {
        var random = new java.util.Random(3);
        for (int g = 0; g < 3; g++) {
            var good = io.github.marcbalastegui.busybusiness.world.Dealer.Good.values()[g];
            var many = new java.util.EnumMap<io.github.marcbalastegui.busybusiness.world.Dealer.Effect, Integer>(io.github.marcbalastegui.busybusiness.world.Dealer.Effect.class);
            for (int i = 0; i < 1000; i++) {
                var id = new java.util.UUID(random.nextLong(), random.nextLong());
                var effect = io.github.marcbalastegui.busybusiness.world.Dealer.effectOf(id, good);
                helper.assertTrue(effect == io.github.marcbalastegui.busybusiness.world.Dealer.effectOf(id, good), "the same each time");
                many.merge(effect, 1, Integer::sum);
            }
            helper.assertTrue(many.size() == 5, good + ", each way: " + many);
            helper.assertTrue(many.get(io.github.marcbalastegui.busybusiness.world.Dealer.Effect.DOWN) < 350, good + ", only some end on the ground: " + many);
        }
        helper.succeed();
    }

    /** With the sun the dealer makes off, though he was brought by command, and a golem goes for him; who bought comes round. */
    @GameTest(template = "floor", batch = "busybusiness_dealer_dawn", timeoutTicks = 2400)
    public static void theDealerMakesOffWithTheSun(GameTestHelper helper) {
        var level = helper.getLevel();
        BlockPos bell = meadow(level, 92600, 12600);
        for (BlockPos p : BlockPos.betweenClosed(bell.offset(14, 0, 14), bell.offset(16, 3, 14))) level.setBlockAndUpdate(p, Blocks.STONE.defaultBlockState());
        List<Villager> people = hamlet(helper, bell, 6, 15000);
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.setPos(bell.getX() + 0.5, bell.getY(), bell.getZ() + 3.5);
        ShopWorld world = ShopWorld.get(level);
        var step = new Object() { int n; long at; boolean hunted; java.util.UUID him; };
        helper.onEachTick(() -> {
            if (step.n == 0) io.github.marcbalastegui.busybusiness.world.Analyst.follow(player, people.get(0).getUUID());
            var v = world.villages().get(bell);
            if (v == null || v.village.villagers().size() < 6) return;
            if (step.n == 0) {
                io.github.marcbalastegui.busybusiness.world.Neighbours.start(level, v);
                helper.assertTrue(io.github.marcbalastegui.busybusiness.world.Dealer.bring(level, v).isPresent(), "he finds a corner");
                step.him = io.github.marcbalastegui.busybusiness.world.Dealer.dealerOf(level, v).orElseThrow().getUUID();
                io.github.marcbalastegui.busybusiness.world.Dealer.comes = 1;
                io.github.marcbalastegui.busybusiness.world.Dealer.always = io.github.marcbalastegui.busybusiness.world.Dealer.Effect.DOWN;
                var golem = EntityType.IRON_GOLEM.create(level);
                golem.moveTo(bell.getX() - 22, bell.getY(), bell.getZ() - 22);
                level.addFreshEntity(golem);
                step.n = 1;
            } else if (step.n == 1 && people.stream().anyMatch(x -> io.github.marcbalastegui.busybusiness.world.Dealer.isDown(x.getUUID()))) {
                level.setDayTime(Math.floorDiv(level.getDayTime(), 24000L) * 24000L + 25000);
                step.at = level.getGameTime();
                step.n = 2;
            } else if (step.n == 2) step.hunted |= io.github.marcbalastegui.busybusiness.world.Dealer.isHunted(step.him);
        });
        helper.succeedWhen(() -> {
            helper.assertTrue(step.n == 2, "somebody buys from him");
            helper.assertTrue(people.stream().noneMatch(x -> io.github.marcbalastegui.busybusiness.world.Dealer.isDown(x.getUUID())), "by day nobody lies in the street");
            helper.assertTrue(step.hunted, "a golem goes for him");
            helper.assertTrue(level.getEntity(step.him) == null, "and he is gone");
            helper.assertTrue(level.getGameTime() - step.at < 700, "soon: " + (level.getGameTime() - step.at));
            io.github.marcbalastegui.busybusiness.world.Dealer.comes = 0.06;
            io.github.marcbalastegui.busybusiness.world.Dealer.always = null;
            level.getEntitiesOfClass(net.minecraft.world.entity.animal.IronGolem.class, around(bell)).forEach(net.minecraft.world.entity.Entity::discard);
            for (BlockPos p : BlockPos.betweenClosed(bell.offset(14, 0, 14), bell.offset(16, 3, 14))) level.setBlockAndUpdate(p, Blocks.AIR.defaultBlockState());
            raze(helper, bell);
        });
    }

    /** What they buy goes into the chest of the house, which gets one if it has none, and it is seen to open. */
    @GameTest(template = "floor", batch = "busybusiness_house_chest", timeoutTicks = 1200)
    public static void whatTheyBuyIsPutAwayInAChest(GameTestHelper helper) {
        var level = helper.getLevel();
        BlockPos bell = meadow(level, 96600, 12600);
        List<Villager> people = hamlet(helper, bell, 4, 2000);
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.setPos(bell.getX() + 0.5, bell.getY(), bell.getZ() + 3.5);
        ShopWorld world = ShopWorld.get(level);
        // A room of 5 by 5 with a doorway and a bed.
        BlockPos o = bell.offset(8, 0, 4), bed = o.offset(1, 0, 1);
        for (BlockPos p : BlockPos.betweenClosed(o, o.offset(6, 3, 6))) {
            int x = p.getX() - o.getX(), y = p.getY() - o.getY(), z = p.getZ() - o.getZ();
            if (y == 3 || (x % 6 == 0 || z % 6 == 0) && !(x == 0 && z == 3 && y < 2)) level.setBlockAndUpdate(p, Blocks.STONE.defaultBlockState());
        }
        var part = net.minecraft.world.level.block.BedBlock.PART;
        var facing = net.minecraft.world.level.block.BedBlock.FACING;
        level.setBlock(bed, Blocks.RED_BED.defaultBlockState().setValue(part, net.minecraft.world.level.block.state.properties.BedPart.HEAD)
                .setValue(facing, net.minecraft.core.Direction.NORTH), 2 | 16);
        level.setBlock(bed.south(), Blocks.RED_BED.defaultBlockState().setValue(facing, net.minecraft.core.Direction.NORTH), 2 | 16);
        var step = new Object() { int n; };
        helper.onEachTick(() -> {
            if (step.n == 0) io.github.marcbalastegui.busybusiness.world.Analyst.follow(player, people.get(0).getUUID());
            var v = world.villages().get(bell);
            if (v == null || v.village.villagers().size() < 4) return;
            if (step.n == 0) {
                io.github.marcbalastegui.busybusiness.world.Neighbours.start(level, v);
                v.town.addHouse(o, o.offset(6, 3, 6));
                Villager who = people.get(1);
                who.getBrain().setMemory(net.minecraft.world.entity.ai.memory.MemoryModuleType.HOME, net.minecraft.core.GlobalPos.of(level.dimension(), bed));
                io.github.marcbalastegui.busybusiness.world.Rounds.takeHome(level, bell, who, Items.CARROT);
                step.n = 1;
            }
        });
        helper.succeedWhen(() -> {
            helper.assertTrue(step.n == 1, "the village is known");
            BlockPos chest = io.github.marcbalastegui.busybusiness.world.HouseChests.find(level, bed);
            helper.assertTrue(chest != null, "the house has a chest");
            helper.assertTrue(io.github.marcbalastegui.busybusiness.world.HouseChests.count(level, chest, Items.CARROT) == 1, "with the carrot in it: " + people.get(1).position() + ", the chest at " + chest);
            helper.assertTrue(io.github.marcbalastegui.busybusiness.world.Rounds.count(io.github.marcbalastegui.busybusiness.world.Rounds.Kind.HOME)[0] > 0, "and shut");
            for (BlockPos p : BlockPos.betweenClosed(o, o.offset(6, 3, 6))) level.setBlock(p, Blocks.AIR.defaultBlockState(), 2 | 16);
            level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, around(bell)).forEach(net.minecraft.world.entity.Entity::discard);
            raze(helper, bell);
        });
    }

    /** Two who come face to face go round each other, and round whoever stands in the way. */
    @GameTest(template = "floor", batch = "busybusiness_elbows", timeoutTicks = 700)
    public static void theyDoNotWalkThroughEachOther(GameTestHelper helper) {
        var level = helper.getLevel();
        BlockPos bell = meadow(level, 100600, 12600);
        List<Villager> people = hamlet(helper, bell, 5, 6000);
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.setPos(bell.getX() + 0.5, bell.getY(), bell.getZ() + 8.5);
        // Two and two face to face in the same line, and one who does not move in the middle of another.
        BlockPos west = bell.offset(-10, 0, 12), east = bell.offset(10, 0, 12);
        BlockPos[] from = {west, east, west.north(8), bell.offset(0, 0, 4)}, to = {east, west, east.north(8), null};
        for (int i = 0; i < 4; i++) {
            people.get(i).moveTo(from[i].getX() + 0.5, from[i].getY(), from[i].getZ() + 0.5);
            people.get(i).removeFreeWill();
        }
        people.get(3).setNoAi(true);
        people.get(4).discard();
        var step = new Object() { double nearest = 9, coming = 9, standing = 9; };
        helper.onEachTick(() -> {
            for (int i = 0; i < 3; i++) {
                Villager x = people.get(i);
                if (x.getNavigation().isDone() && !x.position().closerThan(net.minecraft.world.phys.Vec3.atBottomCenterOf(to[i]), 1.5)) x.getNavigation().moveTo(to[i].getX() + 0.5, to[i].getY(), to[i].getZ() + 0.5, 0.5);
            }
            step.coming = Math.min(step.coming, people.get(0).distanceTo(people.get(1)));
            step.standing = Math.min(step.standing, people.get(2).distanceTo(people.get(3)));
            step.nearest = Math.min(step.coming, step.standing);
        });
        helper.succeedWhen(() -> {
            for (int i = 0; i < 3; i++) helper.assertTrue(people.get(i).position().closerThan(net.minecraft.world.phys.Vec3.atBottomCenterOf(to[i]), 1.6), i + " got there: " + people.get(i).position());
            BusyBusiness.LOGGER.info("Past each other: {} from who comes, {} from who stands", step.coming, step.standing);
            helper.assertTrue(step.nearest > 0.5 && step.coming < 3 && step.standing < 3, "past each other and not through: " + step.coming + " from who comes, " + step.standing + " from who stands");
            raze(helper, bell);
        });
    }

    /** They work at their block from the floor beside it: they neither climb on it nor stay on top of it. */
    @GameTest(template = "floor", batch = "busybusiness_beside_the_bench", timeoutTicks = 900)
    public static void nobodyStandsOnTheirWorkBlock(GameTestHelper helper) {
        var level = helper.getLevel();
        BlockPos bell = meadow(level, 104600, 12600);
        List<Villager> people = hamlet(helper, bell, 1, 6000);
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.setPos(bell.getX() + 0.5, bell.getY(), bell.getZ() + 8.5);
        BlockPos bench = bell.offset(6, 0, 6);
        level.setBlockAndUpdate(bench, Blocks.SMITHING_TABLE.defaultBlockState());
        Villager who = people.get(0);
        who.moveTo(bench.getX() + 5.5, bench.getY(), bench.getZ() + 5.5); // from the corner, that was the way up
        var memory = net.minecraft.world.entity.ai.memory.MemoryModuleType.WALK_TARGET;
        var step = new Object() { int n, up; long at; };
        helper.onEachTick(() -> {
            boolean on = io.github.marcbalastegui.busybusiness.world.Elbows.isOnBench(level, who);
            if (step.n == 0) {
                if (on) step.up++;
                if (who.getBrain().getMemory(memory).isEmpty()) who.getBrain().setMemory(memory, new net.minecraft.world.entity.ai.memory.WalkTarget(bench, 0.5f, 1));
                if (!io.github.marcbalastegui.busybusiness.world.Gestures.isBefore(who, bench)) return;
                who.moveTo(bench.getX() + 0.5, bench.getY() + 1, bench.getZ() + 0.5); // and if they are on it, they get down
                step.at = level.getGameTime();
                step.n = 1;
            } else if (step.n == 1 && level.getGameTime() > step.at + 5 && !on && who.onGround() && who.getY() < bench.getY() + 0.5) step.n = 2;
        });
        helper.succeedWhen(() -> {
            helper.assertTrue(step.n == 2, "beside it, and down from it: got to " + step.n + ", " + who.position() + " of " + bench);
            helper.assertTrue(step.up == 0, "never on top on the way: " + step.up);
            level.setBlockAndUpdate(bench, Blocks.AIR.defaultBlockState());
            raze(helper, bell);
        });
    }

    /** One of the villages of the world, whole, on level ground and with its people; loaded. Its bell comes a second later. */
    private static net.minecraft.world.level.levelgen.structure.StructureStart wholeTown(net.minecraft.server.level.ServerLevel level, net.minecraft.world.level.ChunkPos at) {
        var town = net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.STRUCTURE,
                net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(BusyBusiness.MOD_ID, "town"));
        var start = village(level, town, at);
        var chunks = net.minecraft.world.level.ChunkPos.rangeClosed(at, 9).toList();
        chunks.forEach(cp -> level.getChunk(cp.x, cp.z));
        chunks.forEach(cp -> start.placeInChunk(level, level.structureManager(), level.getChunkSource().getGenerator(), level.getRandom(),
                new net.minecraft.world.level.levelgen.structure.BoundingBox(cp.getMinBlockX(), level.getMinBuildHeight(), cp.getMinBlockZ(),
                        cp.getMaxBlockX(), level.getMaxBuildHeight(), cp.getMaxBlockZ()), cp));
        return start;
    }

    /**
     * A whole village on a working day (Marc, 26 Dec): the people of the producers are in their buildings; what is taken
     * from the stalls is brought again by the carriers; whoever takes the shopping home gets to the chest, up the stairs
     * and all; nobody goes behind a counter; and the beerman goes round his bar.
     */
    @GameTest(template = "floor", batch = "busybusiness_town_at_work", timeoutTicks = 9000)
    public static void aWholeTownAtWork(GameTestHelper helper) {
        var level = helper.getLevel();
        var at = new net.minecraft.world.level.ChunkPos(1500, 1500);
        var middle = at.getMiddleBlockPosition(level.getMinBuildHeight() + 10);
        var chunks = net.minecraft.world.level.ChunkPos.rangeClosed(at, 9).toList();
        chunks.forEach(cp -> level.setChunkForced(cp.x, cp.z, true));
        ShopWorld world = ShopWorld.get(level);
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        long from = Math.floorDiv(level.getDayTime(), 24000L) * 24000L + 24000 + 1000, began = level.getGameTime();
        int sent = 16;
        var step = new Object() { int n; long since, out = -1; boolean visiting; ShopWorld.VillageEntry v; Villager inside; BlockPos stall; int longest; java.util.Map<String, Integer> ticks = new java.util.HashMap<>(); int homes, lost, most, calls, whistles; int[] sacks, office = new int[3]; String said; BlockPos lava; java.util.Set<String> behind = new java.util.TreeSet<>(); };
        helper.onEachTick(() -> {
            long t = level.getGameTime() - began;
            // The second day: on the first one the stores have filled their shelves before anybody was there.
            level.setDayTime(t < 600 ? from + Math.max(0, t - 200) : from + 24000 - 900 + t - 600);
            // Long enough: each sits or stands for up to a minute and a half, and there are only three of them.
            if (step.n == 2 && t > 2000 || step.n == 3) {
                int[] now = io.github.marcbalastegui.busybusiness.world.OfficeLife.count(level, step.v);
                for (int i = 0; i < 3; i++) step.office[i] += now[i];
            }
            if (step.n == 0 && t > 60) { // those of an earlier run are there by now, and go
                level.getEntitiesOfClass(net.minecraft.world.entity.Entity.class, new net.minecraft.world.phys.AABB(middle).inflate(150, 60, 150),
                        e -> !(e instanceof ServerPlayer)).forEach(net.minecraft.world.entity.Entity::discard);
                world.villages().keySet().stream().filter(b -> b.closerThan(middle, 200)).toList().forEach(world::forgetVillage);
                wholeTown(level, at);
                // From here on: where the producers are by the square, one is heard before the player goes to see them.
                step.whistles = io.github.marcbalastegui.busybusiness.world.Ambience.count(io.github.marcbalastegui.busybusiness.world.Ambience.Kind.WHISTLE);
                step.n = 1;
            } else if (step.n == 1 && t > 120) {
                var bell = io.github.marcbalastegui.busybusiness.world.TownStructure.bellNear(level, middle);
                if (bell == null) return;
                player.setPos(bell.getX() + 0.5, bell.getY(), bell.getZ() + 3.5);
                io.github.marcbalastegui.busybusiness.world.Analyst.follow(player, java.util.UUID.randomUUID());
                step.v = world.villages().get(bell);
                if (step.v == null) return;
                io.github.marcbalastegui.busybusiness.world.Neighbours.start(level, step.v);
                step.n = 2;
            } else if (step.n == 2 && t > 3180 && step.inside == null) {
                // One who was behind a counter when the seller came: they are to leave.
                BlockPos stall = io.github.marcbalastegui.busybusiness.world.Ways.behindCounters(level).stream().filter(p -> level.getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class,
                        new net.minecraft.world.phys.AABB(p)).isEmpty() && level.getBlockState(p).isAir()).findFirst().orElse(null);
                step.inside = level.getEntitiesOfClass(Villager.class, new net.minecraft.world.phys.AABB(step.v.bell).inflate(90, 40, 90),
                        x -> io.github.marcbalastegui.busybusiness.world.Rounds.isFree(step.v, x) && !io.github.marcbalastegui.busybusiness.world.Workers.isOnShift(x.getUUID())).stream().findFirst().orElse(null);
                // With a seller or a customer at every one of them, there is none to try for now.
                if (t < 4200 && (stall == null || step.inside == null)) {
                    step.inside = null;
                    return;
                }
                helper.assertTrue(stall != null && step.inside != null, "a kept stall and somebody free: " + stall + ", " + step.inside + " of " + io.github.marcbalastegui.busybusiness.world.Ways.behindCounters(level).size());
                step.inside.moveTo(stall.getX() + 0.5, stall.getY(), stall.getZ() + 0.5);
                step.stall = stall;
                step.since = t;
            } else if (step.n == 2 && step.inside != null && t > step.since + 120) {
                if (step.inside.blockPosition().equals(step.stall)) step.behind.add("still there after 6 seconds " + step.stall.toShortString());
                for (var s : step.v.life.stores().all()) for (String good : List.copyOf(s.shop().storedGoods())) s.shop().sell(good, s.shop().stockOf(good));
                var done = io.github.marcbalastegui.busybusiness.world.Rounds.count(io.github.marcbalastegui.busybusiness.world.Rounds.Kind.HOME);
                step.homes = done[0];
                step.lost = done[1];
                step.sacks = io.github.marcbalastegui.busybusiness.world.Rounds.count(io.github.marcbalastegui.busybusiness.world.Rounds.Kind.SACK);
                int k = 0;
                for (Villager mc : level.getEntitiesOfClass(Villager.class, new net.minecraft.world.phys.AABB(step.v.bell).inflate(90, 40, 90))) {
                    if (k == sent || io.github.marcbalastegui.busybusiness.world.Workers.isOnShift(mc.getUUID())
                            || !io.github.marcbalastegui.busybusiness.world.Rounds.isFree(step.v, mc)) continue;
                    if (io.github.marcbalastegui.busybusiness.world.Rounds.takeHome(level, step.v.bell, mc, net.minecraft.world.item.Items.CARROT)) k++;
                }
                helper.assertTrue(k == sent, "Only " + k + " with a home");
                io.github.marcbalastegui.busybusiness.world.Vendors.sendOff(level, step.v);
                step.since = t;
                step.n = 3;
            } else if (step.n == 3) {
                // A corner cut on the way is nothing: who stays a second is.
                var there = io.github.marcbalastegui.busybusiness.world.Ways.trespassers(level);
                step.ticks.keySet().retainAll(there);
                for (String who : there) if (step.ticks.merge(who, 1, Integer::sum) > 20) step.behind.add(who);
                step.longest = Math.max(step.longest, step.ticks.values().stream().mapToInt(x -> x).max().orElse(0));
                if (step.out < 0 && io.github.marcbalastegui.busybusiness.world.Vendors.notOut(level, step.v).isEmpty()) step.out = t - step.since;
                // At the end the player goes to see one of the producers, where they call to each other.
                if (t - step.since > 1650 && !step.visiting) {
                    io.github.marcbalastegui.busybusiness.world.Workers.crews(level).stream().filter(c -> c.size() > 1).findFirst().ifPresent(c -> {
                        player.setPos(c.get(0).position().add(1, 0, 0));
                        step.visiting = true;
                        step.calls = io.github.marcbalastegui.busybusiness.world.Ambience.count(io.github.marcbalastegui.busybusiness.world.Ambience.Kind.CALL);
                        io.github.marcbalastegui.busybusiness.world.Ambience.callsAlways = true;
                    });
                }
                // What is brought is sold again: what counts is that it came.
                step.most = Math.max(step.most, step.v.life.stores().all().stream().mapToInt(s -> s.shop().storedGoods().stream().mapToInt(s.shop()::stockOf).sum()).sum());
            }
        });
        helper.succeedWhen(() -> {
            helper.assertTrue(step.said == null || step.said.isEmpty(), step.said);
            if (step.n == 4) {
                // It is out of their hands: lava upstairs in a house. The firefighters go in, up the stairs, and put it out.
                if (step.lava == null) {
                    step.lava = level.getEntitiesOfClass(Villager.class, new net.minecraft.world.phys.AABB(step.v.bell).inflate(60, 40, 60)).stream()
                            .flatMap(mc -> mc.getBrain().getMemory(net.minecraft.world.entity.ai.memory.MemoryModuleType.HOME).stream()).map(net.minecraft.core.GlobalPos::pos)
                            .filter(b -> b.getY() > step.v.bell.getY() + 2 && b.getY() < step.v.bell.getY() + 6)
                            .map(b -> io.github.marcbalastegui.busybusiness.world.HouseChests.floor(level, b)).filter(java.util.Objects::nonNull).findFirst().orElse(null);
                    helper.assertTrue(step.lava != null, "a bedroom upstairs");
                    level.setBlockAndUpdate(step.lava, Blocks.LAVA.defaultBlockState());
                    step.since = level.getGameTime();
                }
                long took = level.getGameTime() - step.since;
                String how = io.github.marcbalastegui.busybusiness.world.Firefighters.report(level, step.v);
                boolean out = took > 200 && how.startsWith("burning 0 ") && level.getFluidState(step.lava).isEmpty();
                if (took > 2400) step.said = "still burning upstairs at " + step.lava.toShortString() + " " + level.getFluidState(step.lava)
                        + (io.github.marcbalastegui.busybusiness.world.Firefighters.loose(level, step.v, step.lava) ? " loose" : " not loose") + ": " + how;
                helper.assertTrue(out, "burning upstairs: " + how);
                int inside = io.github.marcbalastegui.busybusiness.world.Firefighters.thrownIndoors(step.v.bell);
                if (inside == 0) step.said = "the lava upstairs was not put out from inside the house";
                io.github.marcbalastegui.busybusiness.BusyBusiness.LOGGER.info("The lava upstairs was out after {} ticks, {} buckets thrown indoors", took, inside);
                helper.assertTrue(inside > 0, "from inside the house");
                chunks.forEach(cp -> level.setChunkForced(cp.x, cp.z, false));
                return;
            }
            helper.assertTrue(step.n == 3 && level.getGameTime() - began - step.since > 1800, "not yet");
            var faults = new java.util.ArrayList<String>();
            int[] people = io.github.marcbalastegui.busybusiness.world.Workers.count(level, step.v);
            if (people[0] < 10 || people[1] < people[0] - step.v.producers.companies().size()) faults.add("at work " + java.util.Arrays.toString(people));
            int stock = step.v.life.stores().all().stream().mapToInt(s -> s.shop().storedGoods().stream().mapToInt(s.shop()::stockOf).sum()).sum();
            int[] sacks = io.github.marcbalastegui.busybusiness.world.Rounds.count(io.github.marcbalastegui.busybusiness.world.Rounds.Kind.SACK);
            // Some before they were emptied: by then the producers may have nothing left for the day. How many depends on the run:
            // seven to twelve in all, and now and then fewer. Few got there is a fault; that there was little to bring is not.
            if (step.sacks[0] < 1 || sacks[0] < 4 || sacks[1] - step.sacks[1] > sacks[0] - step.sacks[0]) faults.add("few sacks brought to the stalls, " + step.sacks[0] + "; and afterwards " + (sacks[0] - step.sacks[0]) + " sacks got there and " + (sacks[1] - step.sacks[1]) + " did not");
            if (io.github.marcbalastegui.busybusiness.world.Rounds.leftNothing() > 0) faults.add("sacks that left nothing on sale: " + io.github.marcbalastegui.busybusiness.world.Rounds.leftNothing());
            var homes = io.github.marcbalastegui.busybusiness.world.Rounds.count(io.github.marcbalastegui.busybusiness.world.Rounds.Kind.HOME);
            // Now and then two meet in a doorway and one of them leaves it for later.
            if (homes[0] - step.homes < sent * 3 / 4) faults.add("with the shopping at home " + (homes[0] - step.homes) + ", lost " + (homes[1] - step.lost));
            if (!step.behind.isEmpty()) faults.add("behind a counter or on the tables " + step.behind);
            if (io.github.marcbalastegui.busybusiness.world.Rounds.furthestSack() > 1) faults.add("a sack handed over from " + io.github.marcbalastegui.busybusiness.world.Rounds.furthestSack() + " blocks");
            var crews = io.github.marcbalastegui.busybusiness.world.Workers.crews(level);
            if (crews.stream().noneMatch(c -> c.size() > 1)) faults.add("nobody at work together " + crews.size());
            int calls = io.github.marcbalastegui.busybusiness.world.Ambience.count(io.github.marcbalastegui.busybusiness.world.Ambience.Kind.CALL) - step.calls;
            io.github.marcbalastegui.busybusiness.world.Ambience.callsAlways = false;
            if (!step.visiting || calls == 0) faults.add("nobody calls out at the producers");
            // One whistle to the carrier, and no more for a good while.
            crews.stream().filter(c -> c.size() > 1).findFirst().ifPresent(c -> {
                player.setPos(c.get(0).position().add(1, 0, 0));
                for (int i = 0; i < 50; i++) io.github.marcbalastegui.busybusiness.world.Ambience.whistle(level, step.v.bell, c.get(i % c.size()));
            });
            int whistles = io.github.marcbalastegui.busybusiness.world.Ambience.count(io.github.marcbalastegui.busybusiness.world.Ambience.Kind.WHISTLE) - step.whistles;
            BusyBusiness.LOGGER.info("Whistles to a carrier: {}", whistles);
            if (step.visiting && (whistles < 1 || whistles > 4)) faults.add("whistles: " + whistles);
            player.setPos(step.v.bell.getX() + 0.5, step.v.bell.getY(), step.v.bell.getZ() + 3.5);
            var shut = io.github.marcbalastegui.busybusiness.world.Vendors.shutIn(level, step.v);
            // The clerk, the banker and the mayor are where they can be found, and sit a good part of the time (four fifths, on average).
            if (step.office[0] == 0 || step.office[1] < step.office[0] * 0.9 || step.office[2] < step.office[0] * 0.3) faults.add("in the office " + java.util.Arrays.toString(step.office));
            var notOut = io.github.marcbalastegui.busybusiness.world.Vendors.notOut(level, step.v);
            if (!notOut.isEmpty()) faults.add("sellers still in the village " + notOut);
            if (!shut.isEmpty()) faults.add("no way out of the village from the stalls " + shut);
            String beerman = io.github.marcbalastegui.busybusiness.world.TavernGames.fault(level, step.v);
            if (beerman != null) faults.add(beerman);
            io.github.marcbalastegui.busybusiness.BusyBusiness.LOGGER.info("The village at work: {} of {} in their place, {} on sale and {} at most, {} sacks brought (and {} earlier) and {} given up, {} home, the sellers out after {}, calls {}, behind a counter {} ticks at most, in the office {}, faults {}, sacks by size " + io.github.marcbalastegui.busybusiness.world.Rounds.carried(), people[1], people[0], stock, step.most,
                    sacks[0] - step.sacks[0], step.sacks[0], sacks[1] - step.sacks[1], homes[0] - step.homes, step.out, calls, step.longest, java.util.Arrays.toString(step.office), faults);
            step.n = 4;
            step.said = String.join("; ", faults);
            helper.fail(faults.isEmpty() ? "and the fire" : step.said);
        });
    }

    /**
     * The people of the producers at their chores in a whole town (Marc, 29 Dec): the round of each of the four, two at the same
     * thing, the cart loaded sack by sack, noon sitting down, and a breakdown with the ovens out.
     */
    @GameTest(template = "floor", batch = "busybusiness_chores", timeoutTicks = 9000)
    public static void theProducersPeopleGoRoundTheirChores(GameTestHelper helper) {
        var level = helper.getLevel();
        var at = new net.minecraft.world.level.ChunkPos(1700, 1500);
        var middle = at.getMiddleBlockPosition(level.getMinBuildHeight() + 10);
        var chunks = net.minecraft.world.level.ChunkPos.rangeClosed(at, 9).toList();
        chunks.forEach(cp -> level.setChunkForced(cp.x, cp.z, true));
        ShopWorld world = ShopWorld.get(level);
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        long day = Math.floorDiv(level.getDayTime(), 24000L) * 24000L + 24000, began = level.getGameTime();
        var done = io.github.marcbalastegui.busybusiness.world.Workers.done();
        var step = new Object() { int n, loaded, seated, lit; long since; ShopWorld.VillageEntry v; };
        java.util.function.IntSupplier fires = () -> {
            int lit = 0;
            for (BlockPos p : BlockPos.betweenClosed(step.v.bell.offset(-90, -8, -90), step.v.bell.offset(90, 12, 90))) {
                var s = level.getBlockState(p);
                if ((s.is(Blocks.SMOKER) || s.is(Blocks.BLAST_FURNACE)) && s.getValue(net.minecraft.world.level.block.AbstractFurnaceBlock.LIT)) lit++;
            }
            return lit;
        };
        helper.onEachTick(() -> {
            long t = level.getGameTime() - began, here = level.getGameTime() - step.since;
            if (step.n < 3) level.setDayTime(day + 1000 + Math.min(t, 4700)); // the morning
            else level.setDayTime(day + (step.n == 3 ? 5800 + Math.min(here, 900) : 7000 + Math.min(here, 3000)));
            if (step.n == 0 && t > 60) {
                wholeTown(level, at);
                step.n = 1;
            } else if (step.n == 1 && t > 120) {
                var bell = io.github.marcbalastegui.busybusiness.world.TownStructure.bellNear(level, middle);
                if (bell == null) return;
                player.setPos(bell.getX() + 0.5, bell.getY(), bell.getZ() + 3.5);
                io.github.marcbalastegui.busybusiness.world.Analyst.follow(player, java.util.UUID.randomUUID());
                step.v = world.villages().get(bell);
                if (step.v == null) return;
                io.github.marcbalastegui.busybusiness.world.Neighbours.start(level, step.v);
                done.clear();
                step.since = level.getGameTime();
                step.n = 2;
            } else if (step.n == 2 && here == 2400) {
                for (String type : List.of("forge", "farm")) {
                    var c = step.v.producers.ofType(type);
                    if (c.isEmpty()) continue;
                    var one = step.v.producers.workers(c.get()).stream().map(w -> level.getEntity(w.id())).filter(java.util.Objects::nonNull).findFirst();
                    one.ifPresent(e -> io.github.marcbalastegui.busybusiness.world.Workers.load(level, step.v.bell, type, e.position(), 3, () -> step.loaded++));
                }
            } else if (step.n == 2 && here == 4300) {
                step.lit = fires.getAsInt();
                step.since = level.getGameTime();
                step.n = 3;
            } else if (step.n == 3) {
                step.seated = Math.max(step.seated, io.github.marcbalastegui.busybusiness.world.Workers.seated(level));
                if (here < 900) return;
                step.v.producers.companies().forEach(c -> step.v.producers.breakDown(c, true));
                step.since = level.getGameTime();
                step.n = 4;
            }
        });
        helper.succeedWhen(() -> {
            helper.assertTrue(step.n == 4 && level.getGameTime() - step.since > 1500, "not yet: " + step.n + " " + done);
            BusyBusiness.LOGGER.info("The chores: {}; {} sacks on the carts, {} seated at noon, {} ovens lit and {} in the breakdown", done, step.loaded, step.seated, step.lit, fires.getAsInt());
            var missing = new java.util.ArrayList<String>();
            for (var e : java.util.Map.of("forge", "coal iron anvil cool store", "bakery", "flour knead bake bread store", "quarry", "pick cut chisel stack", "farm", "fill water reap bale store").entrySet()) {
                for (String x : (e.getValue() + " eats").split(" ")) if (!done.containsKey(e.getKey() + " " + x)) missing.add(e.getKey() + " " + x);
                if (!done.containsKey(e.getKey() + " mends")) missing.add(e.getKey() + " mends");
            }
            helper.assertTrue(missing.isEmpty(), "never done: " + missing + " of " + done);
            helper.assertTrue(done.keySet().stream().anyMatch(x -> x.endsWith("helps")) && done.keySet().stream().anyMatch(x -> x.endsWith("hand to hand")), "together: " + done);
            helper.assertTrue(done.keySet().stream().anyMatch(x -> x.endsWith("looks on")), "round what has broken: " + done);
            helper.assertTrue(step.loaded == 6, "sacks on the carts: " + step.loaded);
            helper.assertTrue(step.seated >= 10, "sitting at noon: " + step.seated);
            helper.assertTrue(io.github.marcbalastegui.busybusiness.world.Workers.seated(level) == 0, "and up again");
            helper.assertTrue(done.entrySet().stream().filter(e -> e.getKey().endsWith(" eats")).allMatch(e -> e.getValue() <= 8), "once each: " + done);
            helper.assertTrue(step.lit > 5 && fires.getAsInt() == 0, "the ovens: " + step.lit + ", and in the breakdown " + fires.getAsInt());
            chunks.forEach(cp -> level.setChunkForced(cp.x, cp.z, false));
        });
    }

    /**
     * The grocery and the eating house in a whole town (Marc, 26 Dec): both find room by a street, the grocer sells
     * behind the counter to people who walk in, and people order, pay, sit down and eat; and the world remembers them.
     */
    @GameTest(template = "floor", batch = "busybusiness_premises", timeoutTicks = 14000)
    public static void theGroceryAndTheEatingHouse(GameTestHelper helper) {
        var level = helper.getLevel();
        var at = new net.minecraft.world.level.ChunkPos(1500, 1560);
        var middle = at.getMiddleBlockPosition(level.getMinBuildHeight() + 10);
        var chunks = net.minecraft.world.level.ChunkPos.rangeClosed(at, 9).toList();
        chunks.forEach(cp -> level.setChunkForced(cp.x, cp.z, true));
        ShopWorld world = ShopWorld.get(level);
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        long from = Math.floorDiv(level.getDayTime(), 24000L) * 24000L + 24000, began = level.getGameTime();
        var step = new Object() { int n, seated, bought; ShopWorld.VillageEntry v; BlockPos grocery, eatery; java.util.Set<String> behind = new java.util.TreeSet<>(); java.util.Map<String, Integer> since = new java.util.HashMap<>(); };
        helper.onEachTick(() -> {
            long t = level.getGameTime() - began;
            level.setDayTime(from + 4600 + Math.min(t / 2, 3300)); // lunch lasts for both, however long the grocer takes to sell
            if (step.n == 0 && t > 60) {
                level.getEntitiesOfClass(net.minecraft.world.entity.Entity.class, new net.minecraft.world.phys.AABB(middle).inflate(150, 60, 150),
                        e -> !(e instanceof ServerPlayer)).forEach(net.minecraft.world.entity.Entity::discard);
                world.villages().keySet().stream().filter(b -> b.closerThan(middle, 200)).toList().forEach(world::forgetVillage);
                wholeTown(level, at);
                step.n = 1;
            } else if (step.n == 1 && t > 120) {
                var bell = io.github.marcbalastegui.busybusiness.world.TownStructure.bellNear(level, middle);
                if (bell == null) return;
                player.setPos(bell.getX() + 0.5, bell.getY(), bell.getZ() + 3.5);
                io.github.marcbalastegui.busybusiness.world.Analyst.follow(player, java.util.UUID.randomUUID());
                step.v = world.villages().get(bell);
                if (step.v == null) return;
                io.github.marcbalastegui.busybusiness.world.Neighbours.start(level, step.v);
                step.n = 2;
            } else if (step.n == 2 && t > 300) {
                // Under the flat world there is only bedrock, and nobody builds on that.
                int floor = level.getMinBuildHeight();
                for (BlockPos p : BlockPos.betweenClosed(step.v.bell.getX() - 75, floor, step.v.bell.getZ() - 75, step.v.bell.getX() + 75, floor, step.v.bell.getZ() + 75))
                    level.setBlock(p, Blocks.DIRT.defaultBlockState(), 2 | 16);
                // Nobody at the desks, as in a village just found: they come as soon as it can be seen.
                level.getEntitiesOfClass(Villager.class, new net.minecraft.world.phys.AABB(step.v.bell).inflate(100, 40, 100), x -> x.getVillagerData().getProfession() == ModContent.CLERK.get()
                        || x.getVillagerData().getProfession() == ModContent.BANKER.get()).forEach(net.minecraft.world.entity.Entity::discard);
                io.github.marcbalastegui.busybusiness.world.Offices.expect(step.v);
                io.github.marcbalastegui.busybusiness.world.Offices.tend(level, step.v);
                helper.assertTrue(level.getEntitiesOfClass(Villager.class, new net.minecraft.world.phys.AABB(step.v.bell).inflate(100, 40, 100), x -> x.getVillagerData().getProfession() == ModContent.CLERK.get()
                        || x.getVillagerData().getProfession() == ModContent.BANKER.get()).size() == 2, "a clerk and a banker at once");
                io.github.marcbalastegui.busybusiness.world.Premises.buildAll(level, step.v);
                step.grocery = io.github.marcbalastegui.busybusiness.world.Premises.door(step.v, true);
                step.eatery = io.github.marcbalastegui.busybusiness.world.Premises.door(step.v, false);
                step.n = 3;
            } else if (step.n >= 3 && step.grocery != null && step.eatery != null) {
                BlockPos by = step.n == 3 ? step.grocery : step.eatery;
                player.setPos(by.getX() + 0.5, by.getY() + 6, by.getZ() + 0.5);
                // Over the edge of a stool on their way is nothing: who stays there is.
                var now = io.github.marcbalastegui.busybusiness.world.Ways.trespassers(level);
                step.since.keySet().retainAll(now);
                for (String who : now) if (step.since.merge(who, 1, Integer::sum) > 60) step.behind.add(who);
                step.seated = Math.max(step.seated, io.github.marcbalastegui.busybusiness.world.Diners.seated(step.v.bell));
                if (step.n == 3) {
                    step.bought = step.v.life.stores().all().stream().filter(s -> !s.isEatery()).findFirst().orElseThrow().shop().today().customers();
                    if (step.bought >= 5 && !level.getEntitiesOfClass(net.minecraft.world.entity.Display.ItemDisplay.class,
                            new net.minecraft.world.phys.AABB(step.grocery).inflate(12, 4, 12)).isEmpty()) step.n = 4;
                }
            }
        });
        helper.succeedWhen(() -> {
            helper.assertTrue(step.n >= 3, "a town");
            helper.assertTrue(step.grocery != null, "room for the grocery");
            helper.assertTrue(step.eatery != null, "room for the eating house");
            var cook = step.v.life.stores().eatery();
            helper.assertTrue(cook.isPresent(), "somebody opens the eating house");
            helper.assertTrue(step.behind.isEmpty(), "behind a counter or on the tables " + step.behind);
            helper.assertTrue(step.n == 4, "customers at the grocery with goods on its counter: " + step.bought);
            helper.assertTrue(io.github.marcbalastegui.busybusiness.world.Diners.eaten() >= 3 && step.seated >= 2, "meals eaten to the end " + io.github.marcbalastegui.busybusiness.world.Diners.eaten()
                    + " " + io.github.marcbalastegui.busybusiness.world.Diners.report(level, step.v) + ", at a table at once " + step.seated + ", ordered " + cook.get().shop().today().customers());
            var again = ShopWorld.load(world.save(new net.minecraft.nbt.CompoundTag(), level.registryAccess())).villages().get(step.v.bell);
            helper.assertTrue(step.grocery.equals(io.github.marcbalastegui.busybusiness.world.Premises.door(again, true)) && step.eatery.equals(io.github.marcbalastegui.busybusiness.world.Premises.door(again, false))
                    && again.life.stores().eatery().isPresent(), "the world remembers them");
            helper.assertTrue(io.github.marcbalastegui.busybusiness.world.Premises.use(level, step.eatery, player) && !io.github.marcbalastegui.busybusiness.world.Premises.use(level, step.v.bell, player), "their blocks are the neighbours'");
            io.github.marcbalastegui.busybusiness.BusyBusiness.LOGGER.info("Premises: grocery {} eatery {} bell {}, bought {}, eaten {}, seated {}, after {}", step.grocery, step.eatery, step.v.bell,
                    step.bought, io.github.marcbalastegui.busybusiness.world.Diners.eaten(), step.seated, level.getGameTime() - began);
            chunks.forEach(cp -> level.setChunkForced(cp.x, cp.z, false));
        });
    }

    /** A street that goes up a step under the leaves of a tree, where there is no room to jump: they go up beside it, all of them. */
    @GameTest(template = "floor", batch = "busybusiness_step_under_leaves", timeoutTicks = 700)
    public static void nobodyIsStuckAtAStepUnderLeaves(GameTestHelper helper) {
        var level = helper.getLevel();
        BlockPos bell = meadow(level, 109200, 12600);
        List<Villager> people = hamlet(helper, bell, 5, 6000);
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.setPos(bell.getX() + 0.5, bell.getY(), bell.getZ() + 12.5);
        BlockPos middle = bell.offset(0, 0, 6);
        List<BlockPos> put = new java.util.ArrayList<>();
        for (int x = 1; x <= 7; x++) for (int z = -5; z <= 5; z++) put.add(middle.offset(x, 0, z));
        put.forEach(p -> level.setBlockAndUpdate(p, Blocks.GRASS_BLOCK.defaultBlockState()));
        for (int z = -1; z <= 1; z++) {
            BlockPos p = middle.offset(0, 2, z);
            level.setBlockAndUpdate(p, Blocks.OAK_LEAVES.defaultBlockState().setValue(net.minecraft.world.level.block.LeavesBlock.PERSISTENT, true));
            put.add(p);
        }
        for (int i = 0; i < 5; i++) {
            people.get(i).removeFreeWill();
            people.get(i).moveTo(middle.getX() - 3.5, middle.getY(), middle.getZ() - 1.5 + i);
        }
        java.util.Set<Villager> up = new java.util.HashSet<>();
        helper.onEachTick(() -> {
            for (int i = 0; i < 5; i++) {
                Villager mc = people.get(i);
                BlockPos to = middle.offset(5, 1, i - 2);
                if (mc.position().closerThan(net.minecraft.world.phys.Vec3.atBottomCenterOf(to), 1.6)) up.add(mc);
                else if (mc.getNavigation().isDone()) mc.getNavigation().moveTo(to.getX() + 0.5, to.getY(), to.getZ() + 0.5, 0.5);
            }
        });
        helper.succeedWhen(() -> {
            helper.assertTrue(up.size() == 5, "up the step: " + up.size() + " of 5");
            put.forEach(p -> level.setBlockAndUpdate(p, Blocks.AIR.defaultBlockState()));
            raze(helper, bell);
        });
    }

    /** With a stall's counter in between they go round it, and do not jump at it. */
    @GameTest(template = "floor", batch = "busybusiness_round_the_counter", timeoutTicks = 700)
    public static void nobodyJumpsAtACounter(GameTestHelper helper) {
        var level = helper.getLevel();
        BlockPos bell = meadow(level, 108600, 12600);
        List<Villager> people = hamlet(helper, bell, 1, 6000);
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.setPos(bell.getX() + 0.5, bell.getY(), bell.getZ() + 8.5);
        BlockPos from = bell.offset(-4, 0, 6), to = bell.offset(4, 0, 6);
        for (int i = -2; i <= 2; i++) level.setBlockAndUpdate(bell.offset(0, 0, 6 + i), ModContent.STALL_TABLE.get().defaultBlockState());
        Villager who = people.get(0);
        who.removeFreeWill();
        who.moveTo(from.getX() + 0.5, from.getY(), from.getZ() + 0.5);
        var step = new Object() { int jumps; };
        helper.onEachTick(() -> {
            if (who.getY() > from.getY() + 0.3) step.jumps++;
            if (who.getNavigation().isDone()) who.getNavigation().moveTo(to.getX() + 0.5, to.getY(), to.getZ() + 0.5, 0.5);
        });
        helper.succeedWhen(() -> {
            helper.assertTrue(who.position().closerThan(net.minecraft.world.phys.Vec3.atBottomCenterOf(to), 1.6), "round it: " + who.position());
            helper.assertTrue(step.jumps == 0, "without a jump: " + step.jumps);
            for (int i = -2; i <= 2; i++) level.setBlockAndUpdate(bell.offset(0, 0, 6 + i), Blocks.AIR.defaultBlockState());
            raze(helper, bell);
        });
    }

    // ---------------------------------------------------------------- the three effects

    /** Drunk (Marc, 28 Dec): down on the ground for a moment and up again; not sober, nor riding, and once at a time. */
    @GameTest(template = "floor", batch = "busybusiness_tumbles", timeoutTicks = 200)
    public static void theDrunkFallDownAndGetUp(GameTestHelper helper) {
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        var at = helper.absolutePos(new BlockPos(1, 2, 1));
        player.setPos(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
        player.setOnGround(true);
        for (int i = 0; i < 60; i++) player.jumpFromGround();
        for (int drunk = 1; drunk <= 4; drunk++) {
            int wrong = 0;
            for (int i = 0; i < 50; i++) if (io.github.marcbalastegui.busybusiness.world.Tumbles.goesWrong(player, drunk)) wrong++;
            helper.assertTrue(wrong == 10 * drunk, "of 50 jumps, drunk " + drunk + ", " + wrong + " end badly");
        }
        var step = new Object() { int n, since; };
        helper.onEachTick(() -> {
            boolean down = io.github.marcbalastegui.busybusiness.world.Tumbles.isDown(player);
            step.since++;
            if (step.n == 0) {
                helper.assertTrue(!down, "sober, nobody falls for jumping");
                if (step.since < 10) return;
                player.addEffect(new net.minecraft.world.effect.MobEffectInstance(ModContent.DRUNK, 2000, 3));
                for (int i = 0; i < 60; i++) player.jumpFromGround();
                player.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);
                player.setOnGround(true);
                step.n = 1;
                step.since = 0;
            } else if (step.n == 1 && down) {
                helper.assertTrue(player.getForcedPose() == net.minecraft.world.entity.Pose.SWIMMING, "flat, where all can see it");
                helper.assertTrue(!io.github.marcbalastegui.busybusiness.world.Tumbles.down(player, 20), "already down");
                step.n = 2;
                step.since = 0;
            } else if (step.n == 2 && !down) {
                helper.assertTrue(player.getForcedPose() == null, "on their feet");
                helper.assertTrue(Math.abs(step.since - io.github.marcbalastegui.busybusiness.world.Tumbles.DOWN) <= 2, "after a couple of seconds: " + step.since);
                step.n = 3;
            }
        });
        helper.succeedWhen(() -> helper.assertTrue(step.n == 3, "step " + step.n));
    }

    /** Asleep on their feet (Marc, 28 Dec): by their own bed, with what they carried and a hangover; without a bed, nothing. */
    @GameTest(template = "floor", batch = "busybusiness_carried_to_bed", timeoutTicks = 200)
    public static void whoeverPassesOutWakesByTheirBed(GameTestHelper helper) {
        var level = helper.getLevel();
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        BlockPos bell = meadow(level, 110600, 12600), bed = bell.offset(20, 0, 0);
        player.setPos(bell.getX() + 0.5, bell.getY(), bell.getZ() + 0.5);
        player.getInventory().clearContent();
        player.getInventory().add(new ItemStack(Items.EMERALD, 7));
        player.addEffect(new net.minecraft.world.effect.MobEffectInstance(ModContent.DRUNK, 2000, 3));
        helper.assertTrue(!io.github.marcbalastegui.busybusiness.world.Tumbles.fallAsleep(player), "without a bed they do not sleep");
        var foot = Blocks.RED_BED.defaultBlockState().setValue(net.minecraft.world.level.block.BedBlock.FACING, net.minecraft.core.Direction.NORTH);
        level.setBlock(bed, foot, 18);
        level.setBlock(bed.north(), foot.setValue(net.minecraft.world.level.block.BedBlock.PART, net.minecraft.world.level.block.state.properties.BedPart.HEAD), 18);
        player.setRespawnPosition(level.dimension(), bed.north(), 0, false, false);
        helper.assertTrue(io.github.marcbalastegui.busybusiness.world.Tumbles.fallAsleep(player), "with one they do");
        helper.succeedWhen(() -> {
            helper.assertTrue(player.blockPosition().closerThan(bed, 4), "by the bed: " + player.blockPosition() + ", bed " + bed);
            helper.assertTrue(!player.hasEffect(ModContent.DRUNK) && player.hasEffect(ModContent.HANGOVER), "they have slept it off");
            helper.assertTrue(io.github.marcbalastegui.busybusiness.world.Drinks.lately(player) == 0, "nothing drunk counts any more");
            helper.assertTrue(player.getInventory().countItem(Items.EMERALD) == 7, "with all they carried");
            helper.assertTrue(!io.github.marcbalastegui.busybusiness.world.Tumbles.isDown(player), "and on their feet");
            level.setBlock(bed, Blocks.AIR.defaultBlockState(), 18);
            level.setBlock(bed.north(), Blocks.AIR.defaultBlockState(), 18);
        });
    }

    /** A steady hand (Marc, 29 Dec): the lockpick holds and arrows go where one looks; then the hands shake, and it is worse than without it. */
    @GameTest(template = "floor", batch = "busybusiness_steady_hand", timeoutTicks = 100)
    public static void aSteadyHandAndTheShakingAfterIt(GameTestHelper helper) {
        var level = helper.getLevel();
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        BlockPos at = meadow(level, 111400, 12600);
        player.setPos(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
        for (BlockPos p : BlockPos.betweenClosed(at.offset(-20, 0, 45), at.offset(20, 11, 45))) level.setBlock(p, Blocks.BRICKS.defaultBlockState(), 18);
        double usual = io.github.marcbalastegui.busybusiness.world.Contraband.breaks(player), opens = io.github.marcbalastegui.busybusiness.world.Contraband.opens(player);
        double before = worstShot(level, player);
        helper.assertTrue(before > 1, "with any hand, arrows fall short of the cross: " + before);
        var steady = new net.minecraft.world.effect.MobEffectInstance(ModContent.STEADY_HAND, 200);
        player.addEffect(steady);
        helper.assertTrue(io.github.marcbalastegui.busybusiness.world.Contraband.breaks(player) == 0, "it does not break");
        double after = worstShot(level, player);
        BusyBusiness.LOGGER.info("Worst shot at 45 blocks: {} with any hand, {} with a steady one", before, after);
        helper.assertTrue(after < 0.15, "on the cross: " + after);
        player.removeEffect(ModContent.STEADY_HAND);
        io.github.marcbalastegui.busybusiness.world.Contraband.onExpired(new net.neoforged.neoforge.event.entity.living.MobEffectEvent.Expired(player, steady));
        helper.succeedWhen(() -> {
            helper.assertTrue(player.hasEffect(ModContent.TREMOR) && !player.hasEffect(net.minecraft.world.effect.MobEffects.CONFUSION), "the hands shake, and no nausea");
            helper.assertTrue(io.github.marcbalastegui.busybusiness.world.Contraband.breaks(player) > usual
                    && io.github.marcbalastegui.busybusiness.world.Contraband.opens(player) < opens, "worse with the lock");
        });
    }

    /** How far from the cross the worst of some arrows ends, in blocks, on a wall 45 blocks away: strong and weak shots, high and low. */
    private static double worstShot(net.minecraft.server.level.ServerLevel level, ServerPlayer player) {
        double worst = 0;
        for (int i = 0; i < 24; i++) {
            player.setYRot(-6 + i % 5 * 3);
            player.setYHeadRot(player.getYRot());
            player.setXRot(1 - i % 7);
            var arrow = new net.minecraft.world.entity.projectile.Arrow(level, player, new ItemStack(Items.ARROW), new ItemStack(Items.BOW));
            arrow.shootFromRotation(player, player.getXRot(), player.getYRot(), 0, i % 3 == 0 ? 2.2f : 3, 1);
            var cross = player.pick(120, 1, false).getLocation();
            level.addFreshEntity(arrow);
            for (int t = 0; t < 80 && arrow.getDeltaMovement().length() > 0.1; t++) arrow.tick();
            worst = Math.max(worst, arrow.position().distanceTo(cross));
            arrow.discard();
        }
        return worst;
    }
}
