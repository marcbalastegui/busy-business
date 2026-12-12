package io.github.marcbalastegui.busybusiness;

import io.github.marcbalastegui.busybusiness.block.StoreroomBlockEntity;
import io.github.marcbalastegui.busybusiness.core.econ.Money;
import io.github.marcbalastegui.busybusiness.world.ShopService;
import io.github.marcbalastegui.busybusiness.world.ShopWorld;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.UUID;

/**
 * Checks the shop inside a real (headless) world: Claude cannot play, so this runs on the game test server.
 * Only loaded in development, never in a player's game.
 */
@GameTestHolder(BusyBusiness.MOD_ID)
@PrefixGameTestTemplate(false)
public final class ShopGameTests {
    private ShopGameTests() {}

    @GameTest(template = "floor")
    public static void villagersBuyBreadFromTheStoreroom(GameTestHelper helper) {
        var level = helper.getLevel();
        helper.setBlock(4, 1, 4, Blocks.BELL);
        for (int i = 0; i < 6; i++) helper.spawn(EntityType.VILLAGER, 5 + i % 3, 1, 6 + i / 3);
        BlockPos counter = helper.absolutePos(new BlockPos(1, 1, 1));
        helper.setBlock(1, 1, 1, ModContent.COUNTER.get());
        helper.setBlock(2, 1, 1, ModContent.STOREROOM.get());
        StoreroomBlockEntity room = helper.getBlockEntity(new BlockPos(2, 1, 1));
        room.setItem(0, new ItemStack(Items.BREAD, 40));

        ShopService.registerCounter(level, counter, new UUID(1, 2), "Tester", null);
        helper.assertTrue(ShopService.startShop(level, counter, "food"), "the shop should open");
        ShopWorld.ShopEntry shop = ShopWorld.get(level).shops().get(counter);
        helper.assertTrue(shop.bell != null, "the shop should join the bell's village");
        helper.assertTrue(ShopWorld.get(level).villages().get(shop.bell).village.villagers().size() == 6,
                "the village should count the 6 villagers");
        shop.shop.setPrice("minecraft:bread", Money.emeralds(0.5));

        for (int day = 0; day < 10 && shop.shop.till() == 0; day++) ShopService.liveOneDayEverywhere(level);
        helper.assertTrue(shop.shop.till() > 0, "somebody should have bought bread in 10 days");
        int inRoom = room.getItem(0).getCount();
        helper.assertTrue(inRoom == shop.shop.stockOf("minecraft:bread"),
                "the storeroom (" + inRoom + ") should hold what the books say (" + shop.shop.stockOf("minecraft:bread") + ")");
        helper.assertTrue(inRoom < 40, "sold bread should leave the storeroom");
        helper.assertTrue(shop.lastPage != null && !shop.lastPage.lines().isEmpty(), "the counter should have a page");
        ShopWorld.get(level).save(new CompoundTag(), level.registryAccess());
        helper.succeed();
    }
}
