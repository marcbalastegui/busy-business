package io.github.marcbalastegui.busybusiness.world;

import io.github.marcbalastegui.busybusiness.ModContent;
import io.github.marcbalastegui.busybusiness.block.DriftBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * The morning after a bad sandstorm (Marc, 1 Jan: they sold with half a block of sand on the counter): nobody opens and nobody
 * goes to work, all the neighbours are out with a broom, and the sand goes down layer by layer. With the streets clean, or at
 * {@link #UNTIL} at the latest, the day goes on; what is left is for the windkeepers, who shovel as they did. The figures are a proposal.
 */
public final class Sweepers {
    private Sweepers() {}

    /** Ticks since the dawn of that morning. */
    private static final int FROM = 100, UNTIL = 7000;
    /** With so few heaps left in the streets they open. */
    private static final int CLEAN = 40;
    private static final int STROKE = 30, LAYERS = 2, WIDE = 2, REACH = 3, APART = 4;
    private static final int STUCK = 200, AGAIN = 2400;

    private static final class Job {
        final ServerLevel level;
        final BlockPos bell, at;
        int walking, sweeping;

        Job(ServerLevel level, BlockPos bell, BlockPos at) {
            this.level = level;
            this.bell = bell;
            this.at = at;
        }
    }

    private static final Map<UUID, Job> JOBS = new HashMap<>();
    /** By the bell: the storm they have already swept up after; where nobody gets to, until when; and how many were at it at once at most. */
    private static final Map<BlockPos, Integer> DONE = new HashMap<>(), MOST = new HashMap<>();
    private static final Map<BlockPos, Long> REFUSED = new HashMap<>();

    static boolean isBusy(UUID id) { return JOBS.containsKey(id); }

    /** For the tests. */
    public static int most(BlockPos bell) { return MOST.getOrDefault(bell, 0); }

    /** Whether the village is at it now: everything is shut. */
    public static boolean isOn(ServerLevel level, ShopWorld.VillageEntry v) {
        if (v == null || !Sandstorms.is(v) || v.life.occupied()) return false;
        return Downpours.now(level).filter(s -> Sandstorms.level(s.storm()) >= 2 && s.since() >= Sandstorms.ENDS && s.since() < Sandstorms.ENDS + UNTIL
                && DONE.getOrDefault(v.bell, Integer.MIN_VALUE) != s.storm().day()).isPresent();
    }

    private static List<BlockPos> heaps(ServerLevel level, ShopWorld.VillageEntry v) {
        int street = Downpours.street(level, v);
        return Windkeepers.sand(level, v).stream().filter(p -> p.getY() <= street + 2 && level.getBlockState(p).is(ModContent.DRIFT.get())).toList();
    }

    /** Once a second. */
    static void tick(ServerLevel level, ShopWorld world) {
        if (level.dimension() != Level.OVERWORLD) return;
        long now = level.getGameTime();
        REFUSED.values().removeIf(until -> until < now || until > now + AGAIN);
        for (ShopWorld.VillageEntry v : world.villages.values()) {
            if (!level.isLoaded(v.bell) || !isOn(level, v)) continue;
            var storm = Downpours.now(level).orElseThrow();
            if (storm.since() < Sandstorms.ENDS + FROM || !Oddfolk.playerNear(level, v.bell, ShopService.radius(v) + 32)) continue;
            List<BlockPos> heaps = heaps(level, v).stream().filter(p -> !REFUSED.containsKey(p)).toList();
            if (heaps.size() < CLEAN) {
                DONE.put(v.bell, storm.storm().day());
                continue;
            }
            Set<BlockPos> taken = new HashSet<>();
            JOBS.values().stream().filter(j -> j.bell.equals(v.bell)).forEach(j -> taken.add(j.at));
            for (Villager mc : level.getEntitiesOfClass(Villager.class, new AABB(v.bell).inflate(ShopService.radius(v) + 8, 24, ShopService.radius(v) + 8))) {
                if (JOBS.containsKey(mc.getUUID()) || !can(v, mc)) continue;
                BlockPos at = heaps.stream().filter(p -> taken.stream().noneMatch(q -> q.closerThan(p, APART))).min(Comparator.comparingDouble(p -> p.distSqr(mc.blockPosition()))).orElse(null);
                if (at == null) break;
                Rounds.dropAll(mc);
                taken.add(at);
                JOBS.put(mc.getUUID(), new Job(level, v.bell, at));
            }
            MOST.merge(v.bell, (int) JOBS.values().stream().filter(j -> j.bell.equals(v.bell) && j.sweeping > 0).count(), Math::max);
        }
    }

    /** All the grown neighbours, whatever their trade. */
    private static boolean can(ShopWorld.VillageEntry v, Villager mc) {
        return !mc.isBaby() && !mc.isNoAi() && !StaffService.hasTag(mc) && !Windkeepers.is(mc) && Rounds.canGoOn(v, mc)
                && v.life.person(mc.getUUID()).filter(p -> !p.isChild()).isPresent();
    }

    /** Every tick. */
    static void steer(ServerLevel level, ShopWorld world) {
        if (JOBS.isEmpty()) return;
        JOBS.entrySet().removeIf(e -> {
            Job j = e.getValue();
            if (j.level != level) return j.level.getServer() != level.getServer();
            ShopWorld.VillageEntry v = world.villages.get(j.bell);
            if (!(level.getEntity(e.getKey()) instanceof Villager mc)) return true;
            if (!isOn(level, v) || !can(v, mc)) {
                if (j.sweeping > 0) Gestures.stop(level, mc);
                return true;
            }
            if (j.sweeping == 0 && (Math.hypot(j.at.getX() + 0.5 - mc.getX(), j.at.getZ() + 0.5 - mc.getZ()) > REACH || Math.abs(j.at.getY() - mc.getY()) > 2)) {
                if (++j.walking > STUCK) {
                    REFUSED.put(j.at, level.getGameTime() + AGAIN);
                    return true;
                }
                Rounds.walk(mc, j.at, 1);
                Lives.openDoors(level, mc);
                return false;
            }
            CustomerVisits.stay(mc);
            CustomerVisits.look(mc, j.at);
            Gestures.hold(level, mc, Gesture.SWEEP);
            if (++j.sweeping % STROKE != 0 || sweep(level, j.at)) return false;
            Gestures.stop(level, mc);
            return true;
        });
    }

    /** A few layers off all there is round here; whether some is left. */
    private static boolean sweep(ServerLevel level, BlockPos at) {
        boolean left = false;
        int dust = 0;
        for (BlockPos p : BlockPos.betweenClosed(at.offset(-WIDE, -1, -WIDE), at.offset(WIDE, 2, WIDE))) {
            BlockState s = level.getBlockState(p);
            if (!s.is(ModContent.DRIFT.get())) continue;
            int layers = s.getValue(DriftBlock.LAYERS) - LAYERS;
            if (layers <= 0) Sandstorms.remove(level, p);
            else {
                level.setBlock(p, s.setValue(DriftBlock.LAYERS, layers), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
                left = true;
            }
            if (dust++ % 3 == 0) level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.SAND.defaultBlockState()), p.getX() + 0.5, p.getY() + 0.2, p.getZ() + 0.5, 3, 0.3, 0.1, 0.3, 0.05);
        }
        return left;
    }
}
