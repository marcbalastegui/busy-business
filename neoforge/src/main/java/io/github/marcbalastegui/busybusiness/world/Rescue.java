package io.github.marcbalastegui.busybusiness.world;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.phys.AABB;

/**
 * A neighbour who falls into the river between two banks too high for them cannot get out: villagers do not climb. They
 * would spend their days there and drown in the end. So they go a long way round rather than through water, and after a
 * while in it they are helped out to the bank.
 */
public final class Rescue {
    private Rescue() {}

    /** Seconds in the water before somebody helps; whoever swims across is out before. */
    public static final int PATIENCE = 8;
    private static final int REACH = 8, UP = 7;
    /** What a step through water costs them, in blocks: Minecraft's is 8, and the short way was always the river. */
    private static final float DETOUR = 40;

    /** How many seconds in a row each has been in the water. */
    private static final Map<UUID, Integer> WET = new HashMap<>();

    /** Once a second. */
    static void tick(ServerLevel level, ShopWorld world) {
        for (ShopWorld.VillageEntry v : world.villages.values()) {
            if (v.life == null || !level.isLoaded(v.bell)) continue;
            for (Villager mc : level.getEntitiesOfClass(Villager.class, new AABB(v.bell).inflate(ShopService.radius(v)))) {
                if (v.life.person(mc.getUUID()).isPresent()) mind(level, mc, v.bell);
            }
        }
    }

    /** Counts one more second in the water, and helps them out when it is time. Public for the tests. */
    public static boolean mind(ServerLevel level, Villager mc, BlockPos bell) {
        // Bobbing up and down they are out of it now and then.
        boolean wet = mc.isInWater() || !mc.onGround() && level.getFluidState(mc.blockPosition().below()).is(FluidTags.WATER);
        if (!wet || !mc.isAlive() || mc.isPassenger()) {
            WET.remove(mc.getUUID());
            // With a flood in the streets there is no way round it.
            mc.setPathfindingMalus(PathType.WATER, Downpours.holds(level, bell) ? 0 : DETOUR);
            return false;
        }
        if (Downpours.holds(level, bell)) {
            mc.setPathfindingMalus(PathType.WATER, 0);
            return false;
        }
        mc.setPathfindingMalus(PathType.WATER, 0); // already in it: any way out will do
        if (WET.merge(mc.getUUID(), 1, Integer::sum) < PATIENCE) return false;
        BlockPos out = bank(level, mc.blockPosition(), bell);
        if (out == null) return false;
        WET.remove(mc.getUUID());
        mc.getNavigation().stop();
        mc.setAirSupply(mc.getMaxAirSupply());
        mc.setPathfindingMalus(PathType.WATER, DETOUR); // now, or the way they choose next is the river again
        mc.teleportTo(out.getX() + 0.5, out.getY(), out.getZ() + 0.5);
        level.playSound(null, out, SoundEvents.PLAYER_SPLASH, SoundSource.NEUTRAL, 0.5f, 1.2f);
        return true;
    }

    /** Dry ground in the open, near the water and on the side of the bell. Null if there is none. */
    private static BlockPos bank(ServerLevel level, BlockPos at, BlockPos bell) {
        BlockPos best = null;
        double least = Double.MAX_VALUE;
        for (BlockPos p : BlockPos.betweenClosed(at.offset(-REACH, 0, -REACH), at.offset(REACH, UP, REACH))) {
            double far = Math.sqrt(p.distSqr(at)) + Math.sqrt(p.distSqr(bell));
            if (far >= least || !level.isLoaded(p) || !level.canSeeSky(p)) continue;
            if (!level.getBlockState(p).getCollisionShape(level, p).isEmpty() || !level.getBlockState(p.above()).getCollisionShape(level, p.above()).isEmpty()
                    || !level.getFluidState(p).isEmpty() || !level.getBlockState(p.below()).isCollisionShapeFullBlock(level, p.below())
                    || overWater(level, p)) continue;
            best = p.immutable();
            least = far;
        }
        return best;
    }

    /** Whether one step from here ends in the water again. */
    private static boolean overWater(ServerLevel level, BlockPos p) {
        for (var side : net.minecraft.core.Direction.Plane.HORIZONTAL) {
            BlockPos q = p.relative(side);
            for (int i = 0; i < 6 && level.getBlockState(q).getCollisionShape(level, q).isEmpty(); i++, q = q.below()) {
                if (level.getFluidState(q).is(FluidTags.WATER)) return true;
            }
        }
        return false;
    }
}
