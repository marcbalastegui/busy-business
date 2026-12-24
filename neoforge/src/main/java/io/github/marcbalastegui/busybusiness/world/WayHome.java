package io.github.marcbalastegui.busybusiness.world;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.schedule.Activity;
import net.minecraft.world.phys.AABB;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Getting to work and to bed in a village laid out in blocks (DESIGN.md 6, "Aldeas propias"): the game looks for a bed
 * only so near and for the way only so far, and out of a closed courtyard it may not find it.
 */
final class WayHome {
    private WayHome() {}

    /** The nearest somebody has got to where they are going, and since when. */
    private record Seen(double nearest, long since) {}

    private static final Map<MemoryModuleType<GlobalPos>, Map<UUID, Seen>> ON_THE_WAY = new HashMap<>();
    /**
     * Who has not got any nearer in this long appears there, as the keepers of the stalls do. Less than the minute
     * after which the game takes the work block or the bed away from who cannot reach it.
     */
    private static final int LOST_TICKS = 45 * 20;
    /** This near to the bed, one lies down. */
    private static final double BY_THE_BED = 2;

    /** Who is not getting any nearer to the place of this memory at the hour of going there is brought to it. */
    static void bring(ServerLevel level, Villager mc, MemoryModuleType<GlobalPos> where, Activity hour, double near) {
        Map<UUID, Seen> way = ON_THE_WAY.computeIfAbsent(where, m -> new HashMap<>());
        BlockPos to = mc.getBrain().getMemory(where).filter(g -> g.dimension() == level.dimension()).map(GlobalPos::pos).orElse(null);
        if (to == null) return; // just taken away: they get another, and the count goes on
        if (mc.isSleeping() || mc.isPassenger() || to.closerThan(mc.blockPosition(), near) || !mc.getBrain().isActive(hour)
                || Rounds.isBusy(mc.getUUID())) { // out on an errand, not lost
            way.remove(mc.getUUID());
            return;
        }
        long now = level.getGameTime();
        Seen seen = way.get(mc.getUUID());
        double left = Math.sqrt(to.distSqr(mc.blockPosition()));
        if (seen == null || now < seen.since || left < seen.nearest - 2) { // going round and round does not count
            way.put(mc.getUUID(), new Seen(left, now));
        } else if (now - seen.since > LOST_TICKS && level.isLoaded(to)) {
            BlockPos stand = null;
            for (Direction d : Direction.Plane.HORIZONTAL) {
                if (stand == null) stand = CustomerVisits.standable(level, to.relative(d));
            }
            if (stand != null) mc.moveTo(stand.getX() + 0.5, stand.getY(), stand.getZ() + 0.5);
            else if (where == MemoryModuleType.HOME) mc.moveTo(to.getX() + 0.5, to.getY() + 0.6, to.getZ() + 0.5); // hemmed in: onto the bed
            mc.getNavigation().stop();
            way.remove(mc.getUUID());
        }
    }

    /** In the evening and at night: a bed for who has none, the nearest free one in a house, and to it. */
    static void tick(ServerLevel level, ShopWorld world) {
        if (world.plans == null || level.getGameTime() % 100 != 0) return;
        for (TownPlan plan : world.plans) {
            ShopWorld.VillageEntry v = world.villages.get(plan.bell());
            if (v == null || v.life == null || !level.isLoaded(v.bell)) continue;
            for (Villager mc : level.getEntitiesOfClass(Villager.class, new AABB(v.bell).inflate(ShopService.radius(v)))) {
                if (mc.isBaby() || v.moves.containsKey(mc.getUUID()) || Town.isGathered(v, mc.getUUID())
                        || !mc.getBrain().isActive(Activity.REST)) continue;
                // The priest, the beerman...: they are not neighbours, and keep no bed.
                if (!mc.getBrain().hasMemoryValue(MemoryModuleType.HOME) && v.village.villager(mc.getUUID()).isPresent()) bed(level, v, mc);
                bring(level, mc, MemoryModuleType.HOME, Activity.REST, BY_THE_BED);
            }
        }
    }

    private static void bed(ServerLevel level, ShopWorld.VillageEntry v, Villager mc) {
        PoiManager poi = level.getPoiManager();
        poi.findAllClosestFirstWithType(h -> h.is(PoiTypes.HOME), v.town::isHouse, mc.blockPosition(), 2 * ShopService.radius(v),
                PoiManager.Occupancy.HAS_SPACE).findFirst().ifPresent(b -> {
            poi.take(h -> h.is(PoiTypes.HOME), (h, at) -> at.equals(b.getSecond()), b.getSecond(), 1);
            mc.getBrain().setMemory(MemoryModuleType.HOME, GlobalPos.of(level.dimension(), b.getSecond()));
        });
    }
}
