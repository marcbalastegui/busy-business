package io.github.marcbalastegui.busybusiness.world;

import io.github.marcbalastegui.busybusiness.core.producer.ProducerCompany;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;

/**
 * The people of the producers (Marc, 26 Dec): while the shops are open they stay in their building, most of the time at
 * their work block and now and then somewhere else in it. One of them, always the same, is the carrier: only that one
 * goes out, with the sack ({@link Rounds}). On a holiday nobody works. Nothing is saved. The figures are a proposal.
 */
public final class Workers {
    private Workers() {}

    private static final int OPENS = 1000, CLOSES = 11000;
    /** How often it is looked up where the buildings are, and how many places of one are looked at. */
    private static final int LOOK_AGAIN = 200, MOST = 300;
    private static final double AT_THE_BENCH = 0.75;
    /** Without getting there in this long, somewhere else; and outside, without getting nearer, they are put there. */
    private static final int TOO_LONG = 20 * 20, LOST = 20 * 45;

    private static final class Shift {
        final ServerLevel level;
        final BlockPos bell;
        final UUID company;
        BoundingBox building;
        boolean carrier;
        String type;
        BlockPos spot, look;
        /** Since when they go there, and until when they stay; 0 on the way. */
        long since, until;
        double nearest = Double.MAX_VALUE;
        long nearer;
        /** Whether they are being kept now, and not about something else. */
        boolean kept;

        Shift(ServerLevel level, BlockPos bell, UUID company) {
            this.level = level;
            this.bell = bell;
            this.company = company;
        }
    }

    private record Buildings(ServerLevel level, long at, Map<String, BoundingBox> boxes) {}

    private static final Map<UUID, Shift> SHIFTS = new HashMap<>();
    private static final Map<BlockPos, Buildings> BUILDINGS = new HashMap<>();

    /** Whether they are at work today at this hour: nobody calls them away for a walk or a purchase. */
    public static boolean isOnShift(UUID id) { return SHIFTS.containsKey(id) || Infirmary.isBusy(id); }

    /** In the books of a producer and at an hour of work, be their building there to be seen or not: they buy nothing then (Marc, 26 Dec). */
    static boolean isWorkingDay(ServerLevel level, ShopWorld.VillageEntry v, UUID id) {
        long time = Math.floorMod(level.getDayTime(), 24000L);
        return isOnShift(id) || v != null && time >= OPENS && time < CLOSES && !v.producers.isHoliday()
                && v.producers.companies().stream().anyMatch(c -> v.producers.workers(c).stream().anyMatch(w -> w.id().equals(id)));
    }

    /** Whether they are kept in their building now. */
    static boolean isKept(UUID id) {
        Shift s = SHIFTS.get(id);
        return s != null && s.kept;
    }

    /** Going to another place of it: whatever their hands were at waits. */
    static boolean isGoing(UUID id) {
        Shift s = SHIFTS.get(id);
        return s != null && s.kept && s.until == 0;
    }

    /** The one of this company who takes the sack: the first in its books, as long as they work there. */
    public static boolean isCarrier(ShopWorld.VillageEntry v, UUID id) {
        return v.producers.companies().stream().anyMatch(c -> v.producers.workers(c).stream().findFirst().filter(w -> w.id().equals(id)).isPresent());
    }

    /** The carriers who are in their building with nothing on their hands, and the company of each. */
    static Map<Villager, UUID> readyCarriers(ServerLevel level, ShopWorld.VillageEntry v) {
        Map<Villager, UUID> out = new HashMap<>();
        SHIFTS.forEach((id, s) -> {
            if (s.level == level && s.carrier && s.kept && s.bell.equals(v.bell) && level.getEntity(id) instanceof Villager mc
                    && s.building.isInside(mc.blockPosition())) out.put(mc, s.company);
        });
        return out;
    }

    /** How many of this village are on their shift, and how many of those in their building. For the tests and the debug command. */
    public static int[] count(ServerLevel level, ShopWorld.VillageEntry v) {
        int[] n = new int[2];
        SHIFTS.forEach((id, s) -> {
            if (s.level != level || !s.bell.equals(v.bell) || level.getEntity(id) == null) return;
            n[0]++;
            if (s.building.isInside(level.getEntity(id).blockPosition())) n[1]++;
        });
        return n;
    }

    /** Those at work now in the same building, for each building: they can call to each other ({@link Ambience}). */
    public static java.util.Collection<List<Villager>> crews(ServerLevel level) {
        Map<UUID, List<Villager>> out = new HashMap<>();
        SHIFTS.forEach((id, s) -> {
            if (s.level == level && s.kept && level.getEntity(id) instanceof Villager mc && s.building.isInside(mc.blockPosition()))
                out.computeIfAbsent(s.company, k -> new ArrayList<>()).add(mc);
        });
        return out.values();
    }

    /** Those at work in this carrier's building besides them: one of these can call them ({@link Ambience#whistle}). */
    static List<Villager> mates(ServerLevel level, Villager carrier) {
        return crews(level).stream().filter(c -> c.contains(carrier)).findFirst().map(c -> c.stream().filter(mc -> mc != carrier).toList()).orElse(List.of());
    }

    /** The buildings with somebody at work in them now, and what is made in each. */
    static Map<BoundingBox, String> going(ServerLevel level) {
        Map<BoundingBox, String> out = new HashMap<>();
        SHIFTS.forEach((id, s) -> {
            if (s.level == level && s.kept && level.getEntity(id) instanceof Villager mc && s.building.isInside(mc.blockPosition())) out.put(s.building, s.type);
        });
        return out;
    }

    // ---------------------------------------------------------------- who is on

    /** Once a second. */
    static void tick(ServerLevel level, ShopWorld world) {
        long time = Math.floorMod(level.getDayTime(), 24000L);
        Set<UUID> on = new HashSet<>();
        if (time >= OPENS && time < CLOSES) {
            for (ShopWorld.VillageEntry v : world.villages.values()) {
                if (v.life == null || !level.isLoaded(v.bell) || v.producers.companies().isEmpty() || v.producers.isHoliday() || Pillagers.occupied(v) || Downpours.keepsHome(level, v)) continue;
                Map<String, BoundingBox> boxes = buildings(level, v);
                for (ProducerCompany c : v.producers.companies()) {
                    BoundingBox box = boxes.get(c.type().id());
                    if (box == null || !level.isLoaded(box.getCenter())) continue;
                    boolean first = true;
                    for (var w : v.producers.workers(c)) {
                        boolean carrier = first;
                        first = false;
                        if (!(level.getEntity(w.id()) instanceof Villager mc) || !mc.isAlive() || mc.isBaby() || mc.isNoAi()) continue;
                        Shift s = SHIFTS.compute(w.id(), (id, old) -> old != null && old.level == level && old.company.equals(c.id()) ? old : new Shift(level, v.bell, c.id()));
                        s.building = box;
                        s.carrier = carrier;
                        s.type = c.type().id();
                        on.add(w.id());
                    }
                }
            }
        }
        SHIFTS.entrySet().removeIf(e -> {
            Shift s = e.getValue();
            if (s.level != level) return s.level.getServer() != level.getServer();
            if (on.contains(e.getKey())) return false;
            if (s.kept && level.getEntity(e.getKey()) instanceof Villager mc) CustomerVisits.release(mc);
            return true;
        });
    }

    private static Map<String, BoundingBox> buildings(ServerLevel level, ShopWorld.VillageEntry v) {
        Buildings known = BUILDINGS.get(v.bell);
        long now = level.getGameTime();
        if (known != null && known.level == level && now >= known.at && now - known.at < LOOK_AGAIN) return known.boxes;
        Map<String, BoundingBox> boxes = new TreeMap<>();
        ProducerBuildings.placesOf(level, v).forEach((type, p) -> boxes.put(type, ProducerBuildings.box(p, type)));
        BUILDINGS.values().removeIf(b -> b.level.getServer() != level.getServer());
        BUILDINGS.put(v.bell, new Buildings(level, now, boxes));
        return boxes;
    }

    // ---------------------------------------------------------------- at work

    /** Every tick. */
    static void steer(ServerLevel level, ShopWorld world) {
        SHIFTS.forEach((id, s) -> {
            if (s.level != level || !(level.getEntity(id) instanceof Villager mc)) return;
            ShopWorld.VillageEntry v = world.villages.get(s.bell);
            boolean keeps = v != null && v.life != null && !Rounds.isBusy(id) && !Gestures.isScared(mc) && mc.hurtTime == 0 && Rounds.canGoOn(v, mc);
            if (keeps) keep(level, s, mc);
            else if (s.kept) {
                s.kept = false;
                s.spot = null;
                if (!mc.isTrading()) CustomerVisits.release(mc);
            }
        });
    }

    private static void keep(ServerLevel level, Shift s, Villager mc) {
        long now = level.getGameTime();
        if (!s.kept) {
            s.kept = true;
            s.nearest = Double.MAX_VALUE;
            s.nearer = now;
        }
        boolean inside = s.building.isInside(mc.blockPosition());
        if (s.spot == null || s.until > 0 && now >= s.until || inside && s.until == 0 && now - s.since > TOO_LONG) next(level, s, mc);
        if (s.spot == null) return;
        if (s.until > 0) {
            CustomerVisits.hold(mc, s.spot, s.look);
            return;
        }
        if (mc.position().closerThan(Vec3.atBottomCenterOf(s.spot), 0.95)) {
            s.until = now + (level.getBlockState(s.look).getBlock() instanceof io.github.marcbalastegui.busybusiness.block.StationBlock
                    ? 20 * 40 + level.random.nextInt(20 * 50) : 20 * 5 + level.random.nextInt(20 * 10));
            return;
        }
        if (!inside) {
            s.since = now;
            double left = Math.sqrt(s.spot.distToCenterSqr(mc.position()));
            if (left < s.nearest - 2) {
                s.nearest = left;
                s.nearer = now;
            } else if (now - s.nearer > LOST) { // as the keepers of the stalls
                mc.moveTo(Vec3.atBottomCenterOf(s.spot));
                mc.getNavigation().stop();
                s.nearest = Double.MAX_VALUE;
                s.nearer = now;
                return;
            }
        }
        // A long way is not one they cannot get to the end of: the game would take their work block from them for it.
        mc.getBrain().eraseMemory(MemoryModuleType.CANT_REACH_WALK_TARGET_SINCE);
        Lives.openDoors(level, mc);
        CustomerVisits.hold(mc, s.spot, s.look);
    }

    /** Where they are now: at their work block, or somewhere else in the building. */
    private static void next(ServerLevel level, Shift s, Villager mc) {
        s.since = level.getGameTime();
        s.until = 0;
        s.spot = null;
        BlockPos bench = bench(level, s, mc);
        BlockPos before = bench == null ? null : beside(level, s, mc, bench);
        if (before != null && (!s.building.isInside(mc.blockPosition()) || level.random.nextDouble() < AT_THE_BENCH)) {
            s.spot = before;
            s.look = bench;
            return;
        }
        List<BlockPos> floor = floor(level, s.building, before != null ? before : mc.blockPosition());
        floor.removeIf(p -> isTaken(level, s, mc, p));
        if (floor.isEmpty()) {
            s.spot = before; // may be none: then they are left to the game's own routine until there is
            s.look = bench;
            return;
        }
        s.spot = floor.get(level.random.nextInt(floor.size()));
        s.look = s.spot.relative(Direction.Plane.HORIZONTAL.getRandomDirection(level.random)).above();
    }

    /** Their own work block or, if they have none here, the nearest in the building. */
    private static BlockPos bench(ServerLevel level, Shift s, Villager mc) {
        BlockPos own = mc.getBrain().getMemory(MemoryModuleType.JOB_SITE).filter(g -> g.dimension() == level.dimension()).map(GlobalPos::pos).orElse(null);
        if (own != null && s.building.isInside(own)) return own;
        BlockPos middle = s.building.getCenter();
        int reach = Math.max(s.building.getXSpan(), s.building.getZSpan());
        return level.getPoiManager().findAll(mc.getVillagerData().getProfession().heldJobSite(), s.building::isInside, middle, reach, PoiManager.Occupancy.ANY)
                .min(java.util.Comparator.comparingDouble(p -> p.distToCenterSqr(mc.position()))).orElse(null);
    }

    private static BlockPos beside(ServerLevel level, Shift s, Villager mc, BlockPos bench) {
        BlockPos best = null;
        for (Direction d : Direction.Plane.HORIZONTAL) {
            BlockPos p = CustomerVisits.standable(level, bench.relative(d));
            if (p == null || !s.building.isInside(p) || p.getY() > bench.getY() || Elbows.isBench(level, p.below()) || isTaken(level, s, mc, p)) continue;
            if (best == null || p.distToCenterSqr(mc.position()) < best.distToCenterSqr(mc.position())) best = p;
        }
        return best;
    }

    private static boolean isTaken(ServerLevel level, Shift mine, Villager mc, BlockPos p) {
        for (Shift s : SHIFTS.values()) if (s != mine && s.level == level && p.equals(s.spot)) return true;
        return false;
    }

    /** The floor and the ground of the building that can be walked to from there, a step up or down at most. */
    private static List<BlockPos> floor(ServerLevel level, BoundingBox building, BlockPos from) {
        List<BlockPos> out = new ArrayList<>();
        Set<BlockPos> seen = new HashSet<>();
        ArrayDeque<BlockPos> next = new ArrayDeque<>(List.of(from));
        while (!next.isEmpty() && seen.size() < MOST) {
            BlockPos p = CustomerVisits.standable(level, next.poll());
            if (p == null || !building.isInside(p) || !seen.add(p)) continue;
            var in = level.getBlockState(p);
            var under = level.getBlockState(p.below());
            if (!in.getFluidState().isEmpty() || !under.getFluidState().isEmpty()) continue;
            // Not up on the furniture, nor in a doorway.
            if (p.getY() <= from.getY() && !(in.getBlock() instanceof DoorBlock) && !Elbows.isBench(level, p.below())) out.add(p);
            for (Direction d : Direction.Plane.HORIZONTAL) next.add(p.relative(d));
        }
        return out;
    }
}
