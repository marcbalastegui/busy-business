package io.github.marcbalastegui.busybusiness;

import io.github.marcbalastegui.busybusiness.block.StoreroomBlockEntity;
import io.github.marcbalastegui.busybusiness.core.econ.Money;
import io.github.marcbalastegui.busybusiness.world.AgencyService;
import io.github.marcbalastegui.busybusiness.world.BankService;
import io.github.marcbalastegui.busybusiness.world.ShopService;
import io.github.marcbalastegui.busybusiness.world.ShopWorld;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.tags.PoiTypeTags;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.UUID;

/**
 * Checks the shop and the agency inside a real (headless) world: Claude cannot play, so this runs on the game
 * test server. Only loaded in development, never in a player's game.
 */
@GameTestHolder(BusyBusiness.MOD_ID)
@PrefixGameTestTemplate(false)
public final class ShopGameTests {
    private ShopGameTests() {}

    @GameTest(template = "floor")
    public static void aCompanyRegisteredWithTheClerkSellsBread(GameTestHelper helper) {
        var level = helper.getLevel();
        helper.setBlock(4, 1, 4, Blocks.BELL);
        for (int i = 0; i < 6; i++) helper.spawn(EntityType.VILLAGER, 5 + i % 3, 1, 6 + i / 3);
        helper.setBlock(7, 1, 1, ModContent.AGENCY_DESK.get());
        Villager clerk = helper.spawn(EntityType.VILLAGER, 7, 1, 2);
        clerk.setVillagerData(clerk.getVillagerData().setProfession(ModContent.CLERK.get()));

        BlockPos counter = helper.absolutePos(new BlockPos(1, 1, 1));
        helper.setBlock(1, 1, 1, ModContent.COUNTER.get());
        helper.setBlock(2, 1, 1, ModContent.STOREROOM.get());
        StoreroomBlockEntity room = helper.getBlockEntity(new BlockPos(2, 1, 1));
        room.setItem(0, new ItemStack(Items.BREAD, 40));

        UUID owner = UUID.randomUUID();
        ShopService.registerCounter(level, counter, owner, "Tester", null);
        ShopWorld world = ShopWorld.get(level);
        ShopWorld.ShopEntry shop = world.shops().get(counter);
        helper.assertTrue(shop.bell != null && shop.shop == null, "without a company the counter should wait");

        helper.assertTrue(!AgencyService.register(level, clerk, owner, "AB", "food").ok(), "too short a name");
        // The test world is kept between runs, and company names are unique in the world: one name per run.
        String name = "Sol " + Long.toString(System.nanoTime() % 1_000_000_000L, 36);
        AgencyService.Result r = AgencyService.register(level, clerk, owner, name, "food");
        helper.assertTrue(r.ok(), "the company should register: " + r.message().getString());
        helper.assertTrue(!AgencyService.register(level, clerk, new UUID(3, 4), name.toUpperCase(), "food").ok(),
                "names are unique");
        helper.assertTrue(shop.shop != null && shop.shop.covers("food"), "the counter should open for the company");
        var village = world.villages().get(shop.bell).village;
        helper.assertTrue(village.villagers().size() == 7, "6 villagers and the clerk: " + village.villagers().size());
        helper.assertTrue(village.treasury() == 30_00, "the grant leaves the treasury");
        helper.assertTrue(!AgencyService.addSector(level, clerk, owner, "tools").ok(), "no bank account yet");

        shop.shop.setPrice("minecraft:bread", Money.emeralds(0.5));
        for (int day = 0; day < 10 && shop.shop.till() == 0; day++) ShopService.liveOneDayEverywhere(level);
        helper.assertTrue(shop.shop.till() > 0, "somebody should have bought bread in 10 days");
        int inRoom = room.getItem(0).getCount();
        helper.assertTrue(inRoom == shop.shop.stockOf("minecraft:bread"),
                "the storeroom (" + inRoom + ") should hold what the books say (" + shop.shop.stockOf("minecraft:bread") + ")");
        helper.assertTrue(shop.lastPage != null && !shop.lastPage.lines().isEmpty(), "the counter should have a page");

        CompoundTag saved = world.save(new CompoundTag(), level.registryAccess());
        helper.assertTrue(saved.getCompound("registry").getList("names", 8).size() >= 1, "the name is saved");
        helper.succeed();
    }

    @GameTest(template = "floor")
    public static void theBankOpensAnAccountTakesMoneyLendsAndSavesIt(GameTestHelper helper) {
        var level = helper.getLevel();
        helper.setBlock(4, 1, 4, Blocks.BELL);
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
        helper.assertTrue(BankService.loan(level, banker, player, Money.emeralds(10), 4).ok(), "a loan with the letter");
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

    @GameTest(template = "floor")
    public static void theAgencyDeskIsAJobSite(GameTestHelper helper) {
        var desk = PoiTypes.forState(ModContent.AGENCY_DESK.get().defaultBlockState());
        helper.assertTrue(desk.isPresent(), "the desk should be a point of interest");
        helper.assertTrue(desk.get().is(PoiTypeTags.ACQUIRABLE_JOB_SITE), "jobless villagers should be able to take it");
        helper.assertTrue(ModContent.CLERK.get().heldJobSite().test(desk.get()), "it is the clerk's job site");
        helper.succeed();
    }
}
