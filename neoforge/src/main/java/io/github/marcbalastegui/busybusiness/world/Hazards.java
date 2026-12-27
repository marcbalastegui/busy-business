package io.github.marcbalastegui.busybusiness.world;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.WalkTarget;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Lava in the open, in the village (Marc, 25 Dec): whoever sees it near runs from it, the bell rings and the players
 * about are told. The lava under a roof, that of the forge, is where it should be. {@link Firefighters} put it out.
 */
public final class Hazards {
    private Hazards() {}

    /** They see it from this near and run this far; for how long at most; and how long before the same one runs again. */
    private static final int SEES = 6, RUNS = 16, FLIGHT = 20 * 8, CALM = 20 * 25;
    /** The bell does not ring for it more often than this. */
    private static final int RING_AGAIN = 20 * 90;

    private record Flight(ServerLevel level, BlockPos to, long until) {}

    private static final Map<UUID, Flight> FLEEING = new HashMap<>();
    private static final Map<UUID, Long> CALMS = new HashMap<>();
    private static final Map<BlockPos, Long> RANG = new HashMap<>();

    public static boolean isFleeing(UUID id) { return FLEEING.containsKey(id); }

    /** Once a second. */
    static void tick(ServerLevel level, ShopWorld world) {
        long now = level.getGameTime();
        CALMS.values().removeIf(t -> now >= t || t > now + CALM + FLIGHT);
        for (ShopWorld.VillageEntry v : world.villages.values()) {
            if (v.life == null || !level.isLoaded(v.bell)) continue;
            for (Villager mc : level.getEntitiesOfClass(Villager.class, new AABB(v.bell).inflate(ShopService.radius(v), 48, ShopService.radius(v)))) {
                if ((now / 20 + mc.getId()) % 2 != 0 || !mc.isAlive() || mc.isNoAi() || Windkeepers.is(mc) || mc.isPassenger() && !TavernLife.isHere(mc.getUUID()) && !OfficeLife.isIn(mc.getUUID()) || FLEEING.containsKey(mc.getUUID())
                        || CALMS.containsKey(mc.getUUID())) continue;
                BlockPos lava = lavaBy(level, v, mc.blockPosition());
                if (lava != null) flee(level, v, mc, lava);
            }
        }
    }

    /** The nearest lava under the open sky that is not the forge's, or that runs about a house; or null. */
    static BlockPos lavaBy(ServerLevel level, ShopWorld.VillageEntry v, BlockPos at) {
        BlockPos best = null;
        for (BlockPos p : BlockPos.betweenClosed(at.offset(-SEES, -3, -SEES), at.offset(SEES, 2, SEES))) {
            if (!level.isLoaded(p) || !level.getFluidState(p).is(FluidTags.LAVA) || Firefighters.isHearth(level, v, p)
                    || !level.canSeeSky(p.above()) && !Firefighters.loose(level, v, p)) continue;
            if (best == null || p.distSqr(at) < best.distSqr(at)) best = p.immutable();
        }
        return best;
    }

    private static void flee(ServerLevel level, ShopWorld.VillageEntry v, Villager mc, BlockPos lava) {
        double away = Math.atan2(mc.getZ() - lava.getZ() - 0.5, mc.getX() - lava.getX() - 0.5);
        BlockPos to = null;
        for (int i = 0; i < 9 && to == null; i++) { // straight away from it, or as near to that as can be
            double a = away + (i % 2 == 0 ? 1 : -1) * ((i + 1) / 2) * Math.PI / 8;
            BlockPos p = mc.blockPosition().offset((int) (Math.cos(a) * RUNS), 0, (int) (Math.sin(a) * RUNS));
            if (!level.isLoaded(p)) continue;
            p = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, p);
            if (Math.abs(p.getY() - mc.getY()) > 6 || !level.getFluidState(p.below()).isEmpty() || CustomerVisits.standable(level, p) == null
                    || lavaBy(level, v, p) != null) continue;
            var path = mc.getNavigation().createPath(p, 1);
            if (path != null && path.canReach()) to = p;
        }
        long now = level.getGameTime();
        if (to == null) { // nowhere to go from here: looked at again in a while
            CALMS.put(mc.getUUID(), now + 60);
            return;
        }
        if (mc.isSleeping()) mc.stopSleeping();
        Town.getUp(mc);
        Gestures.stop(level, mc);
        FLEEING.put(mc.getUUID(), new Flight(level, to, now + FLIGHT));
        level.playSound(null, mc.blockPosition(), SoundEvents.VILLAGER_HURT, SoundSource.NEUTRAL, 0.8f, mc.getVoicePitch());
        alarm(level, v, "busybusiness.hazard.lava");
    }

    /** The bell rings and the players about are told, if they have not been a moment ago. */
    static void alarm(ServerLevel level, ShopWorld.VillageEntry v, String text) {
        long now = level.getGameTime();
        Long rang = RANG.get(v.bell);
        if (rang != null && now >= rang && now - rang < RING_AGAIN) return;
        RANG.put(v.bell, now);
        for (int i = 0; i < 4; i++) {
            Ambience.later(level, 1 + i * 12, () -> level.playSound(null, v.bell, SoundEvents.BELL_BLOCK, SoundSource.BLOCKS, 2f, 1f));
        }
        for (ServerPlayer p : level.players()) {
            if (p.blockPosition().closerThan(v.bell, ShopService.radius(v) + 32)) {
                p.displayClientMessage(Component.translatable(text), true);
            }
        }
    }

    /** Every tick: they run. */
    static void steer(ServerLevel level) {
        if (FLEEING.isEmpty()) return;
        long now = level.getGameTime();
        FLEEING.entrySet().removeIf(e -> {
            Flight f = e.getValue();
            if (f.level != level) return f.level.getServer() != level.getServer();
            if (!(level.getEntity(e.getKey()) instanceof Villager mc) || !mc.isAlive()) return true;
            if (now >= f.until || mc.blockPosition().closerThan(f.to, 2)) {
                CALMS.put(e.getKey(), now + CALM);
                CustomerVisits.release(mc);
                return true;
            }
            var target = mc.getBrain().getMemory(MemoryModuleType.WALK_TARGET);
            if (target.isEmpty() || !target.get().getTarget().currentBlockPosition().equals(f.to)) {
                mc.getBrain().setMemory(MemoryModuleType.WALK_TARGET, new WalkTarget(f.to, 0.85f, 1));
            }
            Lives.openDoors(level, mc);
            return false;
        });
    }
}
