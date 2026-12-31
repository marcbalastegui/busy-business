package io.github.marcbalastegui.busybusiness;

import io.github.marcbalastegui.busybusiness.world.Analyst;
import io.github.marcbalastegui.busybusiness.world.Doorways;
import io.github.marcbalastegui.busybusiness.world.Firefighters;
import io.github.marcbalastegui.busybusiness.world.Guardians;
import io.github.marcbalastegui.busybusiness.world.Neighbours;
import io.github.marcbalastegui.busybusiness.world.ShopWorld;
import io.github.marcbalastegui.busybusiness.world.Town;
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
        String culture = layout.startsWith("desert_") ? "desert" : layout.startsWith("west_") ? "west"
                : layout.startsWith("rich_") ? "rich" : layout.startsWith("tribe_") ? "tribe" : "plains";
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
            helper.assertTrue(beds.size() >= 20, layout + " has beds: " + beds.size());
            for (BlockPos b : Doorways.shutIn(level, bell, beds, 118)) wrong.add(layout + " " + b.subtract(bell).toShortString());
        });
    }

    /**
     * The squares, ramblas, avenues, temples and town halls of the common villages (Marc, 30 Dec: every village was the
     * same one): each is taken as its own by the village, with all that is used in it within reach on foot, and there are
     * neighbours living there.
     */
    @GameTest(template = "floor", batch = "busybusiness_varied_a", timeoutTicks = 9000)
    public static void noTwoVillagesAreAlikeA(GameTestHelper helper) { varied(helper, 0); }

    @GameTest(template = "floor", batch = "busybusiness_varied_b", timeoutTicks = 9000)
    public static void noTwoVillagesAreAlikeB(GameTestHelper helper) { varied(helper, 1); }

    @GameTest(template = "floor", batch = "busybusiness_varied_c", timeoutTicks = 9000)
    public static void noTwoVillagesAreAlikeC(GameTestHelper helper) { varied(helper, 2); }

    @GameTest(template = "floor", batch = "busybusiness_varied_d", timeoutTicks = 9000)
    public static void noTwoVillagesAreAlikeD(GameTestHelper helper) { varied(helper, 3); }

    private static final int VARIED_PARTS = 4;

    private static void varied(GameTestHelper helper, int part) {
        ServerLevel level = helper.getLevel();
        List<String> all = TownStructure.layouts("plains"), mine = new ArrayList<>(), wrong = new ArrayList<>();
        helper.assertTrue(all.size() >= 28, "only " + all.size() + " layouts");
        for (int i = part; i < all.size(); i += VARIED_PARTS) mine.add(all.get(i));
        ShopWorld world = ShopWorld.get(level);
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.setInvulnerable(true);
        long day = Math.floorDiv(level.getDayTime(), 24000L) * 24000L + 24000 + 3000;
        var step = new Object() { int n = -1, t; BlockPos bell; List<ChunkPos> chunks = List.of(); };
        helper.onEachTick(() -> {
            level.setDayTime(day + step.t);
            if (step.n >= 0 && ++step.t < 40) return;
            if (step.n >= 0 && step.t == 40) {
                step.bell = layOut(level, mine.get(step.n), new ChunkPos(2600 + 40 * step.n, 2100 + 60 * part));
                if (step.bell == null) wrong.add(mine.get(step.n) + " is not laid out");
                return;
            }
            if (step.n >= 0 && step.bell != null) {
                if (step.t == 100) {
                    player.setPos(step.bell.getX() + 0.5, step.bell.getY(), step.bell.getZ() + 2.5);
                    Analyst.follow(player, UUID.randomUUID());
                    if (world.villages().get(step.bell) != null) Neighbours.start(level, world.villages().get(step.bell));
                }
                if (step.t < 400) return;
                look(level, world.villages().get(step.bell), mine.get(step.n), wrong);
                level.getEntitiesOfClass(Entity.class, new AABB(step.bell).inflate(150, 60, 150), e -> !(e instanceof ServerPlayer)).forEach(Entity::discard);
                world.forgetVillage(step.bell);
            }
            step.chunks.forEach(c -> level.setChunkForced(c.x, c.z, false));
            if (++step.n >= mine.size()) {
                helper.assertTrue(wrong.isEmpty(), wrong.size() + " wrong: " + wrong);
                helper.succeed();
                return;
            }
            step.t = 0;
            step.bell = null;
            step.chunks = ChunkPos.rangeClosed(new ChunkPos(2600 + 40 * step.n, 2100 + 60 * part), 8).toList();
            step.chunks.forEach(c -> level.setChunkForced(c.x, c.z, true));
        });
    }

    private static void look(ServerLevel level, ShopWorld.VillageEntry v, String name, List<String> wrong) {
        if (v == null) {
            wrong.add(name + " is no village");
            return;
        }
        Town.outOfReach(level, v, walked(level, v.bell, 140)).forEach(w -> wrong.add(name + ": " + w));
        var kinds = TownStructure.kinds(name);
        for (String k : List.of("hall", "cell", "cemetery", "square", "farm", "bakery", "forge", "quarry", "tavern", "market", "temple")) {
            boolean spared = kinds.getValue().contains(k) || k.equals("cemetery") && kinds.getValue().contains("temple");
            if (kinds.getKey().contains(k) == spared) wrong.add(name + ": " + k + (spared ? " it is said not to have" : " is not there"));
        }
        if (kinds.getKey().contains("temple") != v.town.hasTemple()) wrong.add(name + " has not taken its temple");
        int people = level.getEntitiesOfClass(Villager.class, new AABB(v.bell).inflate(110, 40, 110)).size();
        if (people < 25) wrong.add(name + ": " + people + " people");
    }

    /** All the places one can walk to from the pavement round this one. */
    private static java.util.Set<BlockPos> walked(ServerLevel level, BlockPos bell, int reach) {
        BlockPos from = BlockPos.betweenClosedStream(bell.offset(-3, -2, -3), bell.offset(3, 1, 3)).map(BlockPos::immutable)
                .filter(p -> stands(level, p)).min(java.util.Comparator.comparingDouble(p -> p.distSqr(bell))).orElse(bell);
        java.util.Set<BlockPos> seen = new java.util.HashSet<>(List.of(from));
        var next = new java.util.ArrayDeque<BlockPos>(List.of(from));
        while (!next.isEmpty()) {
            BlockPos p = next.poll();
            for (Direction d : Direction.Plane.HORIZONTAL) {
                for (int up = 1; up >= -2; up--) {
                    BlockPos q = p.relative(d).above(up);
                    if (seen.contains(q) || !q.closerThan(from, reach) || !stands(level, q)) continue;
                    if (up == 1 && tall(level, p.above(2)) > 0 || up < 0 && tall(level, p.relative(d).above(1)) > 0) continue;
                    seen.add(q);
                    next.add(q);
                }
            }
        }
        return seen;
    }

    private static boolean stands(ServerLevel level, BlockPos p) {
        double here = tall(level, p), under = tall(level, p.below());
        return here <= 0.6 && tall(level, p.above()) == 0 && (here >= 0.4 || under > 0.6 && under <= 1);
    }

    private static double tall(ServerLevel level, BlockPos p) {
        var s = level.getBlockState(p);
        if (s.getBlock() instanceof DoorBlock) return 0;
        if (!s.getFluidState().isEmpty()) return 2;
        var shape = s.getCollisionShape(level, p);
        return shape.isEmpty() ? 0 : shape.max(Direction.Axis.Y);
    }

    /**
     * From the roof gardens, which only a ladder goes down from, everybody comes down: at once if they have somewhere to
     * go, after a while if not; and nobody is taken up again by brushing against the ladder.
     */
    @GameTest(template = "floor", batch = "busybusiness_village_roofs", timeoutTicks = 4000)
    public static void nobodySpendsTheDayOnARoof(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ChunkPos at = new ChunkPos(2600, 1960);
        List<ChunkPos> chunks = ChunkPos.rangeClosed(at, 8).toList();
        chunks.forEach(c -> level.setChunkForced(c.x, c.z, true));
        BlockPos bell = layOut(level, "theatre_corner", at);
        helper.assertTrue(bell != null, "it is laid out");
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.setInvulnerable(true);
        long day = Math.floorDiv(level.getDayTime(), 24000L) * 24000L + 24000 + 2000;
        List<BlockPos> roofs = new ArrayList<>();
        java.util.Map<Villager, int[]> people = new java.util.LinkedHashMap<>(); // their roof; when they were down; how many times up again
        int[] t = {0};
        helper.onEachTick(() -> {
            level.setDayTime(day + ++t[0]);
            ShopWorld.VillageEntry v = ShopWorld.get(level).villages().get(bell);
            if (t[0] == 60) {
                player.setPos(bell.getX() + 0.5, bell.getY(), bell.getZ() + 2.5);
                Analyst.follow(player, UUID.randomUUID());
            }
            if (t[0] > 60 && t[0] < 400 && v != null && v.life == null) Neighbours.start(level, v);
            if (t[0] == 400) {
                helper.assertTrue(v != null && v.life != null, "the village lives");
                for (BlockPos p : BlockPos.betweenClosed(bell.offset(-100, 3, -100), bell.offset(100, 24, 100))) {
                    if (level.getBlockState(p).is(Blocks.LADDER) && level.isEmptyBlock(p.above())) Doorways.roofBeside(level, p.immutable()).ifPresent(roofs::add);
                }
                helper.assertTrue(roofs.size() >= 2, "roofs with a ladder: " + roofs.size());
                for (Villager x : level.getEntitiesOfClass(Villager.class, new AABB(bell).inflate(110, 40, 110),
                        x -> x.getVillagerData().getProfession() == net.minecraft.world.entity.npc.VillagerProfession.NONE && !x.isPassenger() && !x.isNoAi() && !x.isSleeping())) {
                    if (people.size() >= 3 * roofs.size()) break;
                    BlockPos roof = roofs.get(people.size() % roofs.size());
                    x.getNavigation().stop();
                    x.setPos(roof.getX() + 0.5, roof.getY(), roof.getZ() + 0.5);
                    people.put(x, new int[] {roof.getY(), 0, 0});
                }
                helper.assertTrue(people.size() >= 4, "people to put there: " + people.size());
            }
            if (t[0] <= 400) return;
            people.forEach((x, y) -> {
                if (y[1] == 0 && x.onGround() && x.getY() < y[0] - 2) y[1] = t[0];
                else if (y[1] > 0 && x.onGround() && Doorways.isOnRoof(level, x)) y[2]++;
            });
            if (t[0] < 2400) return;
            var up = people.entrySet().stream().filter(e -> e.getValue()[1] == 0 || e.getValue()[2] > 0)
                    .map(e -> e.getKey().blockPosition().subtract(bell).toShortString() + (e.getValue()[1] == 0 ? " never came down" : " went up again")).toList();
            chunks.forEach(c -> level.setChunkForced(c.x, c.z, false));
            helper.assertTrue(up.isEmpty(), up.size() + " of " + people.size() + ": " + up);
            helper.succeed();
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
