package io.github.marcbalastegui.busybusiness.world;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.PoiTypeTags;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.WalkTarget;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * The villagers do not walk into each other: whoever has somebody in the way goes round them, each to their right if
 * both come, and nobody is left standing inside another. Nor do they stand on a work block: it is worked at from the
 * floor beside it. Only near the players, where it is seen. The figures are a proposal.
 */
public final class Elbows {
    private Elbows() {}

    /** How near a player this is looked after; how far ahead they look, and how much room to each side they want. */
    private static final double AROUND = 40, AHEAD = 1.9, ROOM = 0.7;
    /** Nearer than this, one is inside the other. */
    public static final double TOUCH = 0.55;
    private static final double ASIDE = 0.05, APART = 0.06;

    /** Every tick. */
    static void steer(ServerLevel level) {
        if (level.players().isEmpty()) return;
        Set<Villager> seen = new LinkedHashSet<>();
        for (var p : level.players()) {
            seen.addAll(level.getEntitiesOfClass(Villager.class, p.getBoundingBox().inflate(AROUND, 16, AROUND),
                    x -> x.isAlive() && !x.isSleeping() && !x.isPassenger()));
        }
        List<Villager> all = new ArrayList<>(seen);
        // Whoever comes to a stall with a sack or to buy, from wherever they come: stuck out there, they never arrived (Marc, 26 Dec).
        java.util.function.Consumer<Villager> also = x -> { if (x.isAlive() && !x.isSleeping() && !x.isPassenger()) seen.add(x); };
        Rounds.onTheWay(level, also);
        CustomerVisits.onTheWay(level, also);
        for (Villager a : seen) {
            offTheFire(level, a);
            unstick(level, a);
            standsStill(level, a, 1);
        }
        // Farther away nobody is seen pushing, but whoever got stuck there would be found still standing there.
        if (level.getGameTime() % SELDOM == 0) {
            for (ShopWorld.VillageEntry v : ShopWorld.get(level).villages.values()) {
                if (v.life == null || !level.isLoaded(v.bell)) continue;
                for (Villager a : level.getEntitiesOfClass(Villager.class, new net.minecraft.world.phys.AABB(v.bell).inflate(FAR, 40, FAR),
                        x -> x.isAlive() && !x.isSleeping() && !x.isPassenger() && !seen.contains(x))) {
                    standsStill(level, a, SELDOM);
                }
            }
        }
        if (level.getGameTime() % 100 == 0) forget(level.getGameTime());
        for (Villager a : all) {
            if (!yields(a)) continue;
            Vec3 way = heading(a);
            Villager inTheWay = null;
            double nearest = AHEAD;
            for (Villager b : all) {
                if (a == b || Math.abs(a.getY() - b.getY()) > 1.2) continue;
                double dx = b.getX() - a.getX(), dz = b.getZ() - a.getZ();
                if (Math.abs(dx) > AHEAD || Math.abs(dz) > AHEAD) continue;
                double far = Math.hypot(dx, dz);
                if (way != null && far < 1.1 && dx * way.x + dz * way.z > 0 && CustomerVisits.standsFirm(b.getUUID())) facesFirm(level, a, b);
                if (far < TOUCH) apart(a, b, dx, dz, far);
                if (way == null || far >= nearest || dx * way.x + dz * way.z <= 0 || Math.abs(dx * way.z - dz * way.x) > ROOM) continue;
                Vec3 theirs = heading(b);
                if (theirs != null && theirs.dot(way) > 0.5) continue; // the same way: one behind the other
                nearest = far;
                inTheWay = b;
            }
            if (inTheWay != null) {
                skipTheirPlace(a, inTheWay, nearest);
                goRound(level, a, way, inTheWay, nearest);
            }
        }
        if (level.getGameTime() % 20 == 0) for (Villager a : all) getDown(level, a);
        if (level.getGameTime() % LADDERS_EVERY == 0) {
            for (ShopWorld.VillageEntry v : ShopWorld.get(level).villages.values()) {
                if (v.life == null || !level.isLoaded(v.bell)) continue;
                for (Villager a : level.getEntitiesOfClass(Villager.class, new net.minecraft.world.phys.AABB(v.bell).inflate(FAR, 40, FAR),
                        x -> x.isAlive() && !x.isSleeping() && !x.isPassenger() && !x.isNoAi())) downTheLadder(level, a);
            }
        }
    }

    private static final double HOT = 0.95, AWAY = 0.09;

    /** Nobody walks over a lit campfire, and whoever is pushed against one gets off it (Marc, 27 Dec: one stood burning in the fire of the square). */
    private static void offTheFire(ServerLevel level, Villager mc) {
        if (Windkeepers.is(mc)) return; // they put them out
        if (mc.getPathfindingMalus(PathType.DAMAGE_FIRE) >= 0) mc.setPathfindingMalus(PathType.DAMAGE_FIRE, -1);
        BlockPos at = BlockPos.containing(mc.getX(), mc.getY() + 0.1, mc.getZ());
        for (BlockPos p : BlockPos.betweenClosed(at.offset(-1, -1, -1), at.offset(1, 0, 1))) {
            if (!CampfireBlock.isLitCampfire(level.getBlockState(p))) continue;
            Vec3 out = mc.position().subtract(Vec3.atBottomCenterOf(p)).multiply(1, 0, 1);
            double far = out.length();
            if (far >= HOT) continue;
            Vec3 way = far > 0.05 ? out.scale(1 / far) : new Vec3(Math.cos(mc.getId()), 0, Math.sin(mc.getId()));
            mc.setDeltaMovement(mc.getDeltaMovement().add(way.scale(AWAY)));
            return;
        }
    }

    /** Whether they may be moved a little: not whoever keeps to a place, nor who is in a procession. */
    private static boolean yields(Villager mc) {
        return !mc.isNoAi() && !CustomerVisits.standsFirm(mc.getUUID()) && !Parade.isIn(mc.getUUID()) && !Rites.isIn(mc.getUUID());
    }

    /** Which way they walk now, or null if they stand. */
    private static Vec3 heading(Villager mc) {
        var path = mc.getNavigation().getPath();
        if (path == null || path.isDone()) return null;
        Vec3 to = path.getNextEntityPos(mc).subtract(mc.position()).multiply(1, 0, 1);
        return to.lengthSqr() < 0.01 ? null : to.normalize();
    }

    /** A step out of the other; each does their part. */
    private static void apart(Villager a, Villager b, double dx, double dz, double far) {
        double angle = a.getId() * 2.4;
        double x = far < 0.02 ? Math.cos(angle) : -dx / far, z = far < 0.02 ? Math.sin(angle) : -dz / far;
        a.setDeltaMovement(a.getDeltaMovement().add(x * APART, 0, z * APART));
    }

    /**
     * A step of the way is only done once one is on it: with somebody standing there, one had to rub against them. On to
     * the step after it, if it is in the same line and on the same floor. Not for customers: a queue has its own order.
     */
    private static void skipTheirPlace(Villager a, Villager b, double far) {
        var path = a.getNavigation().getPath();
        if (far > 1.4 || heading(b) != null || CustomerVisits.isWaiting(a.getUUID()) || path == null || path.getNextNodeIndex() + 1 >= path.getNodeCount()) return;
        BlockPos at = path.getNextNodePos(), then = path.getNodePos(path.getNextNodeIndex() + 1);
        if (!at.equals(b.blockPosition()) || then.getY() != at.getY() || a.getBlockY() != at.getY()) return;
        Vec3 on = Vec3.atBottomCenterOf(then).subtract(a.position()).multiply(1, 0, 1).normalize();
        Vec3 now = Vec3.atBottomCenterOf(at).subtract(a.position()).multiply(1, 0, 1).normalize();
        if (on.dot(now) > 0.7) path.advance();
    }

    private static void goRound(ServerLevel level, Villager a, Vec3 way, Villager b, double far) {
        Vec3 right = new Vec3(-way.z, 0, way.x);
        // Of somebody who stands, by the side they are nearer to; of somebody who comes, always by the right.
        double side = heading(b) != null || (a.position().subtract(b.position())).dot(right) >= 0 ? 1 : -1;
        if (!isClear(level, a, right.scale(side))) side = -side;
        if (!isClear(level, a, right.scale(side))) return; // a doorway: they squeeze past
        double push = ASIDE * (1.3 - far / AHEAD * 0.6);
        a.setDeltaMovement(a.getDeltaMovement().add(right.x * side * push, 0, right.z * side * push));
    }

    /** Whether there is floor to step on to that side, neither up nor down. */
    private static boolean isClear(ServerLevel level, Villager a, Vec3 side) {
        BlockPos at = BlockPos.containing(a.position().add(side.scale(0.8)).add(0, 0.1, 0));
        return at.equals(a.blockPosition()) || at.equals(CustomerVisits.standable(level, at));
    }

    // ---------------------------------------------------------------- jumping at the same spot

    /** Jumps at one spot: at the third they take the step before again; at the fifth, that step is no way for a while. */
    private static final int AGAIN = 3, GIVE_UP = 5, AVOID = 1200;
    private static final Map<UUID, Hops> HOPS = new HashMap<>();
    private static final Map<UUID, Map<BlockPos, Long>> NO_WAY = new HashMap<>();

    private static final class Hops {
        Vec3 at;
        int n;
        long last;
    }

    /** Whether this villager could not get up there a moment ago, or there is a customer in it: the path finder leaves it out. */
    public static boolean isNoWay(net.minecraft.world.entity.Mob mc, int x, int y, int z) {
        if (CustomerVisits.isTaken(mc.getUUID(), x, y, z)) return true;
        var mine = NO_WAY.get(mc.getUUID());
        if (mine == null) return false;
        Long until = mine.get(new BlockPos(x, y, z));
        return until != null && until > mc.level().getGameTime();
    }

    /** Whoever jumps and jumps without getting anywhere, because the path goes up something they cannot climb. */
    private static void unstick(ServerLevel level, Villager mc) {
        var path = mc.getNavigation().getPath();
        if (mc.onGround() || path == null || path.isDone() || mc.getY() - mc.yOld < 0.3 || mc.onClimbable()) return;
        long now = level.getGameTime();
        Hops h = HOPS.computeIfAbsent(mc.getUUID(), k -> new Hops());
        if (now - h.last < 3) return; // the same jump
        boolean same = h.at != null && now - h.last < 60 && h.at.subtract(mc.position()).horizontalDistance() < 0.8 && Math.abs(h.at.y - mc.getY()) < 0.8;
        h.n = same ? h.n + 1 : 1;
        if (!same) h.at = mc.position();
        h.last = now;
        int next = path.getNextNodeIndex();
        if (h.n == AGAIN && next > 0) path.setNextNodeIndex(next - 1);
        else if (h.n >= GIVE_UP) {
            NO_WAY.computeIfAbsent(mc.getUUID(), k -> new HashMap<>()).put(path.getNodePos(next), now + AVOID);
            mc.getNavigation().stop();
            HOPS.remove(mc.getUUID());
        }
    }

    /** On their way and not getting on, whatever it is that stops them: that step is no way for a while, longer for some than for others. */
    private static final int NO_FARTHER = 80;
    /** For those who are far from the players: every how many ticks, and how far from the bell. */
    private static final int SELDOM = 4, FAR = 110;
    /** Held up so many times in the same place, they are helped over the step. */
    private static final int HELP = 2;
    private static final Map<UUID, Hops> STILL = new HashMap<>(), HELD_UP = new HashMap<>();

    static void standsStill(ServerLevel level, net.minecraft.world.entity.Mob mc) { standsStill(level, mc, 1); }

    private static void standsStill(ServerLevel level, net.minecraft.world.entity.Mob mc, int ticks) {
        var path = mc.getNavigation().getPath();
        if (path == null || path.isDone() || mc.isNoAi()) {
            STILL.remove(mc.getUUID());
            return;
        }
        long now = level.getGameTime();
        Hops h = STILL.computeIfAbsent(mc.getUUID(), k -> new Hops());
        // Far away nobody counts their jumps: jumping at the same spot is not getting on either.
        boolean moved = h.at != null && (ticks == 1 ? h.at.distanceTo(mc.position()) > 0.6
                : h.at.subtract(mc.position()).horizontalDistance() > 0.6 || Math.abs(h.at.y - mc.getY()) > 1.3);
        if (h.at == null || now - h.last > 5 || moved) {
            h.at = mc.position();
            h.n = 0;
        }
        h.last = now;
        if ((h.n += ticks) < NO_FARTHER) return;
        STILL.remove(mc.getUUID());
        Hops held = HELD_UP.computeIfAbsent(mc.getUUID(), k -> new Hops());
        held.n = held.at != null && now - held.last < AVOID && held.at.distanceTo(mc.position()) < 0.8 ? held.n + 1 : 1;
        held.at = mc.position();
        held.last = now;
        if (held.n >= HELP && mc instanceof Villager && helpOver(level, mc, path)) {
            HELD_UP.remove(mc.getUUID());
            return;
        }
        NO_WAY.computeIfAbsent(mc.getUUID(), k -> new HashMap<>()).put(path.getNextNodePos(), now + 60 + Math.floorMod(mc.getUUID().hashCode(), 4) * 60L);
        mc.getNavigation().stop();
    }

    /**
     * On to the next step of their way, a block at most, when they cannot take it themselves: from a seat under an awning
     * that is too low to stand up there, or from a bench with somebody still sitting where the way begins.
     */
    private static boolean helpOver(ServerLevel level, net.minecraft.world.entity.Mob mc, net.minecraft.world.level.pathfinder.Path path) {
        for (int i = path.getNextNodeIndex(); i < path.getNodeCount(); i++) {
            Vec3 to = path.getEntityPosAtNode(mc, i), by = to.subtract(mc.position());
            if (by.horizontalDistance() > 1.6 || Math.abs(by.y) > 1.2) return false;
            if (by.horizontalDistance() < 0.6 || !level.noCollision(mc, mc.getBoundingBox().move(by))) continue;
            if (!level.getEntitiesOfClass(Villager.class, mc.getBoundingBox().move(by), x -> x != mc).isEmpty()) continue;
            mc.setPos(to);
            path.setNextNodeIndex(i);
            return true;
        }
        return false;
    }

    /** Against somebody who does not step aside for this long, their place is no way for a while. */
    private static final int FIRM = 30, ROUND_THEM = 200;
    private static final Map<UUID, Hops> AGAINST = new HashMap<>();

    private static void facesFirm(ServerLevel level, Villager a, Villager b) {
        long now = level.getGameTime();
        Hops h = AGAINST.computeIfAbsent(a.getUUID(), k -> new Hops());
        if (h.at == null || now - h.last > 5 || h.at.distanceTo(a.position()) > 0.5) {
            h.at = a.position();
            h.n = 0;
        }
        if (h.last != now) h.n++;
        h.last = now;
        if (h.n < FIRM) return;
        AGAINST.remove(a.getUUID());
        NO_WAY.computeIfAbsent(a.getUUID(), k -> new HashMap<>()).put(b.blockPosition(), now + ROUND_THEM);
        a.getNavigation().stop();
    }

    private static void forget(long now) {
        AGAINST.values().removeIf(h -> now - h.last > 200 || now < h.last);
        HOPS.values().removeIf(h -> now - h.last > 200 || now < h.last);
        STILL.values().removeIf(h -> now - h.last > 200 || now < h.last);
        HELD_UP.values().removeIf(h -> now - h.last > AVOID || now < h.last);
        UP_THERE.values().removeIf(h -> now - h.last > AVOID || now < h.last);
        ON_ROOF.values().removeIf(since -> now < since || now - since > 20 * 60 * 20);
        NO_WAY.values().forEach(m -> m.values().removeIf(until -> until < now || until > now + AVOID));
        NO_WAY.values().removeIf(Map::isEmpty);
    }

    // ---------------------------------------------------------------- down the ladders

    /** How often it is looked at; how many times in a row without moving; how near the ladder has to be. */
    private static final int LADDERS_EVERY = 40, WAITS = 4, LADDER = 5;
    private static final Map<UUID, Hops> UP_THERE = new HashMap<>();
    /** On a roof garden, with nothing to do there, they stay this long (a proposal); and since when each is on one. */
    private static final int STROLL = 20 * 60;
    private static final Map<UUID, Long> ON_ROOF = new HashMap<>();

    /**
     * Against a ladder they go up without meaning to, and Minecraft finds them no way down one. Whoever has somewhere to
     * go down there, no way, and a ladder near on that floor, walks to it and lets themselves down.
     */
    private static void downTheLadder(ServerLevel level, Villager mc) {
        var path = mc.getNavigation().getPath();
        BlockPos to = mc.getBrain().getMemory(MemoryModuleType.WALK_TARGET).map(w -> w.getTarget().currentBlockPosition()).orElse(null);
        long now = level.getGameTime();
        Doorways.Ladder only = Doorways.ladder(level, mc);
        if (only != null) {
            offTheRoof(level, mc, only, to, now);
            return;
        }
        if (mc.onGround()) ON_ROOF.remove(mc.getUUID());
        Hops h = UP_THERE.get(mc.getUUID());
        if (to == null || path != null && !path.isDone() || !mc.onGround() || mc.getY() - to.getY() < 3) {
            if (h != null && now - h.last > LADDERS_EVERY * 5) UP_THERE.remove(mc.getUUID());
            return;
        }
        if (h == null) UP_THERE.put(mc.getUUID(), h = new Hops());
        h.n = h.at != null && h.at.distanceTo(mc.position()) < 1 ? h.n + 1 : 1;
        h.at = mc.position();
        h.last = now;
        if (h.n < WAITS) return;
        BlockPos at = mc.blockPosition(), top = null;
        for (BlockPos p : BlockPos.betweenClosed(at.offset(-LADDER, -1, -LADDER), at.offset(LADDER, -1, LADDER))) {
            if (level.getBlockState(p).is(net.minecraft.world.level.block.Blocks.LADDER) && level.getBlockState(p.below()).is(net.minecraft.world.level.block.Blocks.LADDER)
                    && level.getBlockState(p.above()).getCollisionShape(level, p.above()).max(Direction.Axis.Y) <= 0.2
                    && (top == null || p.distSqr(at) < top.distSqr(at))) top = p.immutable();
        }
        if (top == null) return;
        if (Math.hypot(top.getX() + 0.5 - mc.getX(), top.getZ() + 0.5 - mc.getZ()) > 1.6) {
            h.n = WAITS - 1; // there, and looked at again
            mc.getNavigation().moveTo(top.getX() + 0.5, at.getY(), top.getZ() + 0.5, 0.5);
            return;
        }
        UP_THERE.remove(mc.getUUID());
        mc.setPos(top.getX() + 0.5, top.getY() + 0.5, top.getZ() + 0.5); // and down they slide
    }

    /**
     * On a roof that only a ladder goes down from, those without a trade spent the whole day, and went to bed late. The
     * path finder takes whoever is going somewhere below to the ladder ({@link Doorways#out}); the others go down to the
     * street after a while.
     */
    private static void offTheRoof(ServerLevel level, Villager mc, Doorways.Ladder ladder, BlockPos to, long now) {
        long since = ON_ROOF.merge(mc.getUUID(), now, (was, x) -> was > now ? now : was);
        if (to == null || Doorways.out(level, mc, to) == null) {
            if (now - since < STROLL) return;
            mc.getBrain().setMemory(MemoryModuleType.WALK_TARGET, new WalkTarget(Doorways.under(level, ladder), 0.5f, 1));
        }
        BlockPos top = ladder.top();
        if (Math.hypot(top.getX() + 0.5 - mc.getX(), top.getZ() + 0.5 - mc.getZ()) > 1.6) return;
        ON_ROOF.remove(mc.getUUID());
        mc.getNavigation().stop(); // the way they had was to the ladder
        mc.setPos(top.getX() + 0.5, top.getY() + 0.5, top.getZ() + 0.5);
    }

    // ---------------------------------------------------------------- off the work blocks

    /** Whether one can stand on this block, and works at it. */
    public static boolean isBench(ServerLevel level, BlockPos pos) {
        BlockState s = level.getBlockState(pos);
        return !s.isAir() && !s.getCollisionShape(level, pos).isEmpty()
                && PoiTypes.forState(s).filter(t -> t.is(PoiTypeTags.ACQUIRABLE_JOB_SITE)).isPresent();
    }

    /**
     * Where to stand to work at what is there, if that is a work block or the top of one: the path finder takes a solid
     * block for the place on top of it, and up they went. Null if it is neither, or has no floor beside it.
     */
    public static BlockPos floorBeside(ServerLevel level, BlockPos to, Vec3 from) {
        BlockPos bench = isBench(level, to) ? to : isBench(level, to.below()) ? to.below() : null;
        if (bench == null) return null;
        BlockPos best = null;
        for (Direction d : Direction.Plane.HORIZONTAL) {
            BlockPos p = CustomerVisits.standable(level, bench.relative(d));
            if (p == null || p.getY() > bench.getY() || isBench(level, p) || isBench(level, p.below())) continue;
            if (best == null || p.distToCenterSqr(from) < best.distToCenterSqr(from)) best = p;
        }
        return best;
    }

    /** Whether they are on top of a work block. */
    public static boolean isOnBench(ServerLevel level, AbstractVillager mc) {
        BlockPos under = BlockPos.containing(mc.getX(), mc.getY() - 0.1, mc.getZ());
        return mc.onGround() && isBench(level, under);
    }

    private static void getDown(ServerLevel level, Villager mc) {
        if (mc.isNoAi() || mc.isPassenger() || mc.isSleeping() || !isOnBench(level, mc) && !Ways.isFurniture(level, mc.blockPosition())) return;
        BlockPos floor = floorBeside(level, BlockPos.containing(mc.getX(), mc.getY() - 0.1, mc.getZ()), mc.position());
        // Off a bench, a table or a bar there is no work block to stand by: to the floor nearest to it.
        for (Direction d : Direction.Plane.HORIZONTAL) {
            if (floor != null) break;
            BlockPos p = CustomerVisits.standable(level, mc.blockPosition().below().relative(d));
            if (p != null && p.getY() < mc.getY() - 0.4 && !Ways.isFurniture(level, p)) floor = p;
        }
        if (floor == null) return;
        mc.getBrain().setMemory(MemoryModuleType.WALK_TARGET, new WalkTarget(floor, 0.5f, 0));
    }
}
