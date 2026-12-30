package io.github.marcbalastegui.busybusiness;

import io.github.marcbalastegui.busybusiness.world.Analyst;
import io.github.marcbalastegui.busybusiness.world.Doorways;
import io.github.marcbalastegui.busybusiness.world.Firefighters;
import io.github.marcbalastegui.busybusiness.world.Guardians;
import io.github.marcbalastegui.busybusiness.world.Neighbours;
import io.github.marcbalastegui.busybusiness.world.ShopWorld;
import io.github.marcbalastegui.busybusiness.world.TownStructure;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.WalkTarget;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.ai.village.poi.PoiRecord;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** What was found by leaving whole villages to live for days: nobody shut in, everybody asleep at night, no crowd of golems. */
@GameTestHolder(BusyBusiness.MOD_ID)
@PrefixGameTestTemplate(false)
public final class VillageGameTests {
    private VillageGameTests() {}

    private static BlockPos layOut(ServerLevel level, String layout, ChunkPos at) {
        BlockPos middle = at.getMiddleBlockPosition(level.getMinBuildHeight() + 10);
        String culture = layout.startsWith("desert_") ? "desert" : layout.startsWith("west_") ? "west" : "plains";
        return TownStructure.layOut(level, layout, culture, 0, middle);
    }

    /** From every bed of every layout one gets to the street, and from there to the bell: two houses back to back shut an alley. */
    @GameTest(template = "floor", batch = "busybusiness_village_streets", timeoutTicks = 4000)
    public static void everyBedHasAWayToTheBell(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        List<String> layouts = TownStructure.layouts(null), wrong = new ArrayList<>();
        int[] n = {0};
        helper.onEachTick(() -> {
            if (n[0] >= layouts.size()) {
                helper.assertTrue(wrong.isEmpty(), "shut in: " + wrong);
                helper.succeed();
                return;
            }
            String layout = layouts.get(n[0]);
            BlockPos bell = layOut(level, layout, new ChunkPos(2600 + 40 * n[0]++, 1900));
            helper.assertTrue(bell != null, layout + " is laid out");
            List<BlockPos> beds = level.getPoiManager().getInRange(h -> h.is(PoiTypes.HOME), bell, 110, PoiManager.Occupancy.ANY).map(PoiRecord::getPos).toList();
            helper.assertTrue(beds.size() > 20, layout + " has beds: " + beds.size());
            for (BlockPos b : Doorways.shutIn(level, bell, beds, 118)) wrong.add(layout + " " + b.subtract(bell).toShortString());
        });
    }

    /** A door two blocks high with a carpet right behind it: a villager goes in. */
    @GameTest(template = "floor", batch = "busybusiness_village_lintel", timeoutTicks = 400)
    public static void aCarpetBehindTheDoorStopsNobody(GameTestHelper helper) {
        for (int x = 0; x <= 8; x++) for (int z = 0; z <= 8; z++) helper.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
        for (int x = 0; x <= 8; x++) for (int y = 2; y <= 5; y++) helper.setBlock(new BlockPos(x, y, 4), Blocks.STONE_BRICKS);
        var door = Blocks.OAK_DOOR.defaultBlockState().setValue(DoorBlock.FACING, Direction.SOUTH);
        helper.setBlock(new BlockPos(4, 2, 4), door);
        helper.setBlock(new BlockPos(4, 3, 4), door.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER));
        for (int z = 5; z <= 6; z++) helper.setBlock(new BlockPos(4, 2, z), Blocks.GREEN_CARPET);
        Villager mc = helper.spawn(EntityType.VILLAGER, new BlockPos(4, 2, 2));
        BlockPos in = helper.absolutePos(new BlockPos(4, 2, 7));
        helper.onEachTick(() -> mc.getBrain().setMemory(MemoryModuleType.WALK_TARGET, new WalkTarget(in, 0.6f, 0)));
        helper.succeedWhen(() -> helper.assertTrue(mc.position().closerThan(in.getBottomCenter(), 1.2), "in: " + helper.relativeVec(mc.position())));
    }

    /**
     * A night in a village: all who have a bed sleep in it, the teenagers too; and Minecraft's own golems do not come
     * over the number the village keeps, though one that somebody brings stays.
     */
    @GameTest(template = "floor", batch = "busybusiness_village_night", timeoutTicks = 9000)
    public static void theWholeVillageSleepsAndKeepsItsGolems(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ChunkPos at = new ChunkPos(2440, 1900);
        BlockPos middle = at.getMiddleBlockPosition(level.getMinBuildHeight() + 10);
        List<ChunkPos> chunks = ChunkPos.rangeClosed(at, 8).toList();
        chunks.forEach(c -> level.setChunkForced(c.x, c.z, true));
        ShopWorld world = ShopWorld.get(level);
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.setInvulnerable(true);
        level.setDayTime(Math.floorDiv(level.getDayTime(), 24000L) * 24000L + 24000 + 8000);
        var step = new Object() { int t, n; BlockPos bell; ShopWorld.VillageEntry v; };
        helper.onEachTick(() -> {
            step.t++;
            if (step.t == 60) {
                level.getEntitiesOfClass(Entity.class, new AABB(middle).inflate(150, 60, 150), e -> !(e instanceof ServerPlayer)).forEach(Entity::discard);
                step.bell = layOut(level, "west_main", at);
                player.setPos(step.bell.getX() + 0.5, step.bell.getY() + 20, step.bell.getZ() + 0.5);
                player.setNoGravity(true);
            }
            if (step.t < 130) return;
            if (step.n == 0) {
                Analyst.follow(player, UUID.randomUUID());
                step.v = world.villages().get(step.bell);
                if (step.v == null) return;
                Neighbours.start(level, step.v);
                if (step.t < 600) return;
                AABB box = new AABB(step.bell).inflate(60, 20, 60);
                for (int i = 0; i < 20 && golems(level, box) < step.v.village.villagers().size() / 8; i++) bring(level, step.bell.offset(4, 0, 4), MobSpawnType.COMMAND);
                int had = golems(level, box);
                bring(level, step.bell.offset(4, 0, 4), MobSpawnType.MOB_SUMMONED);
                helper.assertTrue(golems(level, box) == had, "no golem over the village's number");
                bring(level, step.bell.offset(4, 0, 4), MobSpawnType.COMMAND);
                helper.assertTrue(golems(level, box) == had + 1, "but whoever brings one keeps it");
                level.setDayTime(Math.floorDiv(level.getDayTime(), 24000L) * 24000L + 12500);
                step.n = 1;
            }
            long hour = level.getDayTime() % 24000;
            if (step.n == 1 && hour >= 18500 && hour % 20 == 0) {
                List<String> up = new ArrayList<>();
                int beds = 0;
                for (var p : step.v.life.people()) {
                    if (p.isChild() || !(level.getEntity(p.id()) instanceof Villager mc) || !mc.getBrain().hasMemoryValue(MemoryModuleType.HOME)) continue;
                    beds++;
                    if (!mc.isSleeping()) up.add(p.name() + (step.v.life.isTeen(p) ? " (teenager)" : "") + " " + mc.blockPosition().subtract(step.bell).toShortString());
                }
                helper.assertTrue(beds > 10, "people with a bed: " + beds);
                if (up.size() > 2 && hour < 20000) return; // somebody may come home late
                helper.assertTrue(up.size() <= 2, "awake: " + up);
                chunks.forEach(c -> level.setChunkForced(c.x, c.z, false));
                step.n = 2;
                helper.succeed();
            }
        });
    }

    private static void bring(ServerLevel level, BlockPos near, MobSpawnType how) {
        BlockPos at = Guardians.roomForAGolem(level, near);
        if (at != null) EntityType.IRON_GOLEM.spawn(level, at, how);
    }

    private static int golems(ServerLevel level, AABB box) {
        return level.getEntitiesOfClass(IronGolem.class, box, g -> g.isAlive() && !Firefighters.is(g) && !g.getPersistentData().contains(Guardians.COMMANDER)).size();
    }
}
