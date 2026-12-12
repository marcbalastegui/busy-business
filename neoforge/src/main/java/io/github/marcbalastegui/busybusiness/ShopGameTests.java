package io.github.marcbalastegui.busybusiness;

import io.github.marcbalastegui.busybusiness.block.StoreroomBlockEntity;
import io.github.marcbalastegui.busybusiness.core.econ.Money;
import io.github.marcbalastegui.busybusiness.world.AgencyService;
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

        UUID owner = new UUID(1, 2);
        ShopService.registerCounter(level, counter, owner, "Tester", null);
        ShopWorld world = ShopWorld.get(level);
        ShopWorld.ShopEntry shop = world.shops().get(counter);
        helper.assertTrue(shop.bell != null && shop.shop == null, "without a company the counter should wait");

        helper.assertTrue(!AgencyService.register(level, clerk, owner, "AB", "food").ok(), "too short a name");
        AgencyService.Result r = AgencyService.register(level, clerk, owner, "Panadería Sol", "food");
        helper.assertTrue(r.ok(), "the company should register: " + r.message().getString());
        helper.assertTrue(!AgencyService.register(level, clerk, new UUID(3, 4), "panadería sol", "food").ok(),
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
        helper.assertTrue(saved.getCompound("registry").getList("names", 8).size() == 1, "the name is saved");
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
