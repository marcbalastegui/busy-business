package io.github.marcbalastegui.busybusiness.world;

import io.github.marcbalastegui.busybusiness.ModContent;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.phys.AABB;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * The clerk, the mayor and the banker spend the day in their office (Marc, 25 Dec: it was nearly always empty): at the
 * desk, sitting, or walking about the building. At noon they go out for a while. The figures are a proposal.
 */
public final class OfficeLife {
    private OfficeLife() {}

    private static final int OPENS = 500, NOON = 6000, BACK = 7000, SHUTS = 11500;
    /** How far from the desk is still the office, and how many places of it are looked at. */
    private static final int REACH = 10, MOST = 160;
    private static final int TOO_LONG = 20 * 20;
    private static final double SITS = 0.35, STROLLS = 0.3;
    /** For the game tests: they change what they do this many times sooner. */
    public static int hurry = 1;

    private static final class Stay {
        final ServerLevel level;
        final BlockPos desk;
        BlockPos spot, look;
        /** The way they look sitting; null if they stand. */
        Direction seat;
        long since, until;

        Stay(ServerLevel level, BlockPos desk) {
            this.level = level;
            this.desk = desk;
        }
    }

    private record Seat(BlockPos at, Direction looks) {}

    private static final Map<UUID, Stay> STAYS = new HashMap<>();

    /** Whether they are in the office now, or on their way in. */
    public static boolean isIn(UUID id) { return STAYS.containsKey(id); }

    /** Going to another place of the office: whatever their hands were at waits. */
    static boolean isGoing(UUID id) {
        Stay s = STAYS.get(id);
        return s != null && s.until == 0;
    }

    private static boolean isOpen(ServerLevel level) {
        long t = Math.floorMod(level.getDayTime(), 24000L);
        return t >= OPENS && t < NOON || t >= BACK && t < SHUTS;
    }

    /** Once a second. */
    static void tick(ServerLevel level, ShopWorld world) {
        if (!isOpen(level)) return;
        for (ShopWorld.VillageEntry v : world.villages.values()) {
            if (v.life == null || !level.isLoaded(v.bell) || Pillagers.occupied(v)) continue;
            int r = ShopService.radius(v);
            for (Villager mc : level.getEntitiesOfClass(Villager.class, new AABB(v.bell).inflate(r, 48, r), x -> isOfficial(x.getVillagerData().getProfession()))) {
                if (STAYS.containsKey(mc.getUUID()) || mc.isBaby() || mc.isNoAi() || Rounds.isBusy(mc.getUUID()) || !Rounds.canGoOn(v, mc)) continue;
                GlobalPos site = mc.getBrain().getMemory(MemoryModuleType.JOB_SITE).orElse(null);
                if (site == null || site.dimension() != level.dimension() || !level.isLoaded(site.pos())) continue;
                Stay s = new Stay(level, site.pos());
                if (next(s, mc)) STAYS.put(mc.getUUID(), s);
            }
        }
    }

    private static boolean isOfficial(VillagerProfession t) {
        return t == ModContent.CLERK.get() || t == ModContent.BANKER.get() || t == ModContent.MAYOR.get();
    }

    /** What they do now. False if there is nowhere to be. */
    private static boolean next(Stay s, Villager mc) {
        ServerLevel level = s.level;
        List<BlockPos> room = room(level, s.desk);
        if (room.isEmpty()) return false;
        double dice = level.random.nextDouble();
        s.seat = null;
        s.since = level.getGameTime();
        s.until = 0;
        List<Seat> seats = dice < SITS ? seats(level, room) : List.of();
        if (!seats.isEmpty()) {
            Seat seat = seats.get(level.random.nextInt(seats.size()));
            s.spot = seat.at;
            s.seat = seat.looks;
            s.look = seat.at.relative(seat.looks).above();
        } else if (dice < SITS + STROLLS) {
            s.spot = room.get(level.random.nextInt(room.size()));
            s.look = s.spot.relative(Direction.Plane.HORIZONTAL.getRandomDirection(level.random)).above();
        } else {
            s.spot = room.get(0); // the first one found is by the desk
            s.look = s.desk;
        }
        return true;
    }

    /** The floor of the building round the desk, without going out by a door: the nearest first. */
    static List<BlockPos> room(ServerLevel level, BlockPos desk) {
        List<BlockPos> out = new ArrayList<>();
        Set<BlockPos> seen = new HashSet<>();
        ArrayDeque<BlockPos> next = new ArrayDeque<>();
        for (Direction d : Direction.Plane.HORIZONTAL) next.add(desk.relative(d));
        while (!next.isEmpty() && out.size() < MOST) {
            BlockPos p = next.poll();
            if (!seen.add(p) || p.distSqr(desk) > REACH * REACH || !level.isLoaded(p) || level.getBlockState(p).getBlock() instanceof DoorBlock
                    || !p.equals(CustomerVisits.standable(level, p)) || level.canSeeSky(p.above())) continue;
            out.add(p);
            for (Direction d : Direction.Plane.HORIZONTAL) next.add(p.relative(d));
        }
        return out;
    }

    /** The chairs by that floor: a stair with nothing over it that leads nowhere. */
    private static List<Seat> seats(ServerLevel level, List<BlockPos> room) {
        List<Seat> out = new ArrayList<>();
        Set<BlockPos> seen = new HashSet<>();
        for (BlockPos p : room) {
            for (Direction d : Direction.Plane.HORIZONTAL) {
                BlockPos at = p.relative(d);
                BlockState s = level.getBlockState(at);
                if (!(s.getBlock() instanceof StairBlock) || s.getValue(StairBlock.HALF) != Half.BOTTOM || !seen.add(at)) continue;
                Direction back = s.getValue(StairBlock.FACING);
                BlockPos up = at.relative(back).above();
                if (!level.getBlockState(at.above()).getCollisionShape(level, at.above()).isEmpty() || level.getBlockState(up).getBlock() instanceof StairBlock
                        || up.equals(CustomerVisits.standable(level, up)) && !level.getBlockState(up.below()).isAir() && level.getBlockState(up.below()).isCollisionShapeFullBlock(level, up.below())
                        || Town.isTaken(level, at)) continue;
                out.add(new Seat(at, back.getOpposite()));
            }
        }
        return out;
    }

    /** Every tick. */
    static void steer(ServerLevel level, ShopWorld world) {
        if (STAYS.isEmpty()) return;
        boolean open = isOpen(level);
        for (var e : List.copyOf(STAYS.entrySet())) {
            Stay s = e.getValue();
            if (s.level != level) {
                if (s.level.getServer() != level.getServer()) STAYS.remove(e.getKey());
                continue;
            }
            Villager mc = level.getEntity(e.getKey()) instanceof Villager x && x.isAlive() ? x : null;
            if (mc == null || !open || !goesOn(level, world, s, mc)) {
                STAYS.remove(e.getKey());
                if (mc == null) continue;
                Town.getUp(mc);
                CustomerVisits.release(mc);
            }
        }
    }

    private static boolean goesOn(ServerLevel level, ShopWorld world, Stay s, Villager mc) {
        UUID id = mc.getUUID();
        ShopWorld.VillageEntry v = world.villages.values().stream().filter(x -> x.life != null && x.life.person(id).isPresent()).findFirst().orElse(null);
        if (v == null || !isOfficial(mc.getVillagerData().getProfession()) || mc.isNoAi() || mc.isSleeping() || Gestures.isScared(mc) || mc.hurtTime > 0
                || Rounds.isBusy(id) || Town.isGathered(v, id) || CustomerVisits.isCustomer(id) || HorseRace.isWatching(id) || v.moves.containsKey(id)) return false;
        long now = level.getGameTime();
        if (mc.isPassenger()) {
            if (s.seat == null) return false; // somebody else has sat them down
            if (now < s.until || mc.isTrading()) return true;
            Town.getUp(mc);
            return next(s, mc);
        }
        if (s.until > 0 && now >= s.until && !mc.isTrading()) return next(s, mc);
        if (s.until == 0 && now - s.since > TOO_LONG) return next(s, mc); // they do not get there
        if (s.seat != null) {
            if (s.until > 0) return next(s, mc); // the chair is gone
            if (!mc.position().closerThan(s.spot.getCenter(), 1.5)) {
                Rounds.walk(mc, s.spot, 1);
                return true;
            }
            if (!Town.sit(level, mc, s.spot, s.seat, 0.5, 0.1)) return next(s, mc);
            CustomerVisits.stay(mc);
            s.until = now + (20 * 40 + level.random.nextInt(20 * 50)) / hurry;
            return true;
        }
        CustomerVisits.hold(mc, s.spot, s.look);
        if (s.until == 0 && mc.position().closerThan(net.minecraft.world.phys.Vec3.atBottomCenterOf(s.spot), 0.95)) {
            s.until = now + (s.look.equals(s.desk) ? 20 * 30 + level.random.nextInt(20 * 40) : 20 * 5 + level.random.nextInt(20 * 10)) / hurry;
        }
        return true;
    }
}
