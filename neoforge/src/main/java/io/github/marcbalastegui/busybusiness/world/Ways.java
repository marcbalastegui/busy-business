package io.github.marcbalastegui.busybusiness.world;

import io.github.marcbalastegui.busybusiness.core.land.Plot;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * Where the villagers do not go through though there is room (Marc, 26 Dec): behind the counter of a stall that
 * somebody keeps, for the seller does not step aside, and over the bar and the tables of the tavern, which are only a
 * block high and the path finder took for a step. The path finder asks here ({@code mixin.VillagerStepsMixin}).
 */
public final class Ways {
    private Ways() {}

    private static final Map<ResourceKey<Level>, Set<BlockPos>> STALLS = new HashMap<>(), FURNITURE = new HashMap<>();

    public enum Way { OPEN, DEAR, SHUT }

    /** Once a second. */
    static void tick(ServerLevel level, ShopWorld world) {
        Set<BlockPos> stalls = new HashSet<>(), furniture = new HashSet<>();
        for (ShopWorld.VillageEntry v : world.villages.values()) {
            if (v.life == null || !level.isLoaded(v.bell)) continue;
            if (v.market != null) stalls(v, stalls);
            furniture.addAll(Town.benchTops(level, v)); // they walked over the benches of the fire, and stayed up there (Marc, 1 Jan)
            if (v.town.hasTavern()) furniture(level, v.town.tavernBox(), v.town.barSpot().getY(), furniture);
            if (v.town.grocery != null) furniture(level, Premises.box(v.town.grocery, true), v.town.grocery.origin().getY(), furniture);
            if (v.town.eatery != null) furniture(level, Premises.box(v.town.eatery, false), v.town.eatery.origin().getY(), furniture);
            for (var s : v.life.stores().all()) {
                if (Premises.has(v, s)) Premises.standOf(v, s).ifPresent(x -> x.counter().forEach(c -> stalls.add(c.relative(x.front().getOpposite()))));
            }
        }
        STALLS.put(level.dimension(), stalls);
        FURNITURE.put(level.dimension(), furniture);
    }

    /** Four times a second: whoever is behind a counter that is not theirs is on the way out at once. */
    static void steer(ServerLevel level) {
        if (level.getGameTime() % 5 != 0) return;
        Set<BlockPos> stalls = STALLS.getOrDefault(level.dimension(), Set.of()), furniture = FURNITURE.getOrDefault(level.dimension(), Set.of());
        for (BlockPos p : stalls) if (level.isLoaded(p)) comeOut(level, p, stalls, furniture);
    }

    /** Whoever was already behind the counter when somebody came to keep the stall: nobody goes in any more, and they leave. */
    private static void comeOut(ServerLevel level, BlockPos p, Set<BlockPos> stalls, Set<BlockPos> furniture) {
        for (Villager mc : level.getEntitiesOfClass(Villager.class, new net.minecraft.world.phys.AABB(p), x -> x.blockPosition().equals(p)
                && !x.isPassenger() && !x.isNoAi() && !x.isSleeping())) {
            if (Neighbours.hasStall(mc.getUUID()) || StaffService.hasTag(mc)) continue;
            BlockPos out = outside(level, p, stalls, furniture);
            if (out == null) continue;
            // What they were at sets its own target too, and after a way that failed they wait: so they are set walking here as well.
            mc.getBrain().eraseMemory(net.minecraft.world.entity.ai.memory.MemoryModuleType.CANT_REACH_WALK_TARGET_SINCE);
            mc.getBrain().setMemory(net.minecraft.world.entity.ai.memory.MemoryModuleType.WALK_TARGET,
                    new net.minecraft.world.entity.ai.memory.WalkTarget(out, 0.5f, 0));
            if (!out.equals(mc.getNavigation().getTargetPos())) mc.getNavigation().moveTo(out.getX() + 0.5, out.getY(), out.getZ() + 0.5, 0.5);
        }
    }

    /** The nearest place, a step at a time from there, that is neither behind a counter nor on the furniture. */
    private static BlockPos outside(ServerLevel level, BlockPos from, Set<BlockPos> stalls, Set<BlockPos> furniture) {
        var next = new java.util.ArrayDeque<BlockPos>(java.util.List.of(from));
        Set<BlockPos> seen = new HashSet<>(next);
        while (!next.isEmpty() && seen.size() < 60) {
            BlockPos at = next.poll();
            if (!stalls.contains(at) && !furniture.contains(at)) return at;
            for (Direction d : Direction.Plane.HORIZONTAL) {
                BlockPos p = level.isLoaded(at.relative(d)) ? CustomerVisits.standable(level, at.relative(d)) : null;
                // Not over the counter.
                if (p != null && p.getY() <= at.getY() && !furniture.contains(p) && seen.add(p)) next.add(p);
            }
        }
        return null;
    }

    /** For the game tests: the places behind a counter that somebody keeps. */
    public static Set<BlockPos> behindCounters(ServerLevel level) { return STALLS.getOrDefault(level.dimension(), Set.of()); }

    /** The blocks between the counter and the back of the stalls that are taken. */
    private static void stalls(ShopWorld.VillageEntry v, Set<BlockPos> out) {
        Market.Site m = v.market;
        for (int i = 0; i < m.stalls(); i++) {
            if (!m.vendors.containsKey(i) && Market.plot(v, i).map(Plot::holder).isEmpty()) continue;
            Direction front = m.aisle(i), along = front.getClockWise();
            for (int side = -1; side <= 1; side++) {
                BlockPos p = m.stall(i).relative(along, side);
                out.add(p);
                // Against the wall of the mod's own market there is a second row; on a square, that is the street.
                if (m.designId == null) out.add(p.relative(front.getOpposite()));
            }
        }
    }

    /** The top of what stands on the floor of the tavern or of a shop, stools too: not of the stairs that go up to the rooms. */
    private static void furniture(ServerLevel level, BoundingBox b, int floor, Set<BlockPos> out) {
        for (BlockPos p : BlockPos.betweenClosed(b.minX(), floor, b.minZ(), b.maxX(), floor, b.maxZ())) {
            if (!level.isLoaded(p)) continue;
            var s = level.getBlockState(p);
            boolean up = s.is(BlockTags.STAIRS) && level.getBlockState(p.relative(s.getValue(net.minecraft.world.level.block.StairBlock.FACING)).above()).is(BlockTags.STAIRS);
            if (!up && !s.is(BlockTags.DOORS) && s.getCollisionShape(level, p).max(Direction.Axis.Y) > 0.5) out.add(p.above());
        }
    }

    /** For the game tests: who stands where they should not. */
    public static java.util.List<String> trespassers(ServerLevel level) {
        java.util.List<String> out = new java.util.ArrayList<>();
        for (Set<BlockPos> places : java.util.List.of(STALLS.getOrDefault(level.dimension(), Set.of()), FURNITURE.getOrDefault(level.dimension(), Set.of()))) {
            for (BlockPos p : places) {
                for (Villager mc : level.getEntitiesOfClass(Villager.class, new net.minecraft.world.phys.AABB(p), x -> x.blockPosition().equals(p) && !x.isPassenger())) {
                    if (!Neighbours.hasStall(mc.getUUID()) && !StaffService.hasTag(mc)) out.add(p.toShortString() + " " + mc.getVillagerData().getProfession()
                            + (TavernLife.isHere(mc.getUUID()) ? " tavern" : "") + (Diners.isHere(mc.getUUID()) ? " diner" : "") + (CustomerVisits.isCustomer(mc.getUUID()) ? " customer" : "") + (mc.onGround() ? "" : " in the air"));
                }
            }
        }
        return out;
    }

    /** Whether he would be up on the bar or a table. */
    static boolean isFurniture(ServerLevel level, BlockPos p) { return FURNITURE.getOrDefault(level.dimension(), Set.of()).contains(p); }

    /** What the path finder makes of this place for them. */
    public static Way at(net.minecraft.world.entity.Mob who, int x, int y, int z) {
        BlockPos p = new BlockPos(x, y, z);
        if (FURNITURE.getOrDefault(who.level().dimension(), Set.of()).contains(p)) return Way.SHUT;
        Set<BlockPos> stalls = STALLS.getOrDefault(who.level().dimension(), Set.of());
        if (!(who instanceof Villager mc) || !stalls.contains(p)) return Way.OPEN;
        // Who sells goes in, and past the others if there is no other way; and whoever is in may come out.
        if (Neighbours.hasStall(mc.getUUID()) || StaffService.hasTag(mc)) return Neighbours.isKeptSpot(mc.getUUID(), p) ? Way.DEAR : Way.OPEN;
        return stalls.contains(mc.blockPosition()) ? Neighbours.isKeptSpot(mc.getUUID(), p) ? Way.DEAR : Way.OPEN : Way.SHUT;
    }
}
