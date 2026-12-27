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
 * desk, sitting, and now and then walking about the building. They do not go out until it shuts: a player who does not
 * find them cannot start a business (Marc, 26 Dec). The figures are a proposal.
 */
public final class OfficeLife {
    private OfficeLife() {}

    private static final int OPENS = 500, SHUTS = 11500;
    /** How far from the desk is still the office, and how many places of it are looked at. */
    private static final int REACH = 10, MOST = 160;
    private static final int TOO_LONG = 20 * 20;
    private static final double SITS = 0.75, STROLLS = 0.1;
    /** Without getting any nearer to the office in this long, they are put there. */
    private static final int LOST = 20 * 45;
    /** For the game tests: they change what they do this many times sooner. */
    public static int hurry = 1;

    private static final class Stay {
        final ServerLevel level;
        final BlockPos bell, desk;
        BlockPos spot, look;
        /** The way they look sitting; null if they stand. */
        Direction seat;
        long since, until;
        /** On the way in: the nearest they have got to the desk, and since when. */
        double nearest = Double.MAX_VALUE;
        long nearer;

        Stay(ServerLevel level, BlockPos bell, BlockPos desk) {
            this.level = level;
            this.bell = bell;
            this.desk = desk;
        }
    }

    private record Seat(BlockPos at, Direction looks) {}

    private static final Map<UUID, Stay> STAYS = new HashMap<>();

    /** Whether they are in the office now, or on their way in. */
    public static boolean isIn(UUID id) { return STAYS.containsKey(id); }

    /** For the game tests: how many officials the village has, how many are within reach of their desk, and how many sit. */
    public static int[] count(ServerLevel level, ShopWorld.VillageEntry v) {
        int[] n = new int[3];
        int r = ShopService.radius(v);
        for (Villager mc : level.getEntitiesOfClass(Villager.class, new AABB(v.bell).inflate(r, 48, r), x -> isOfficial(x.getVillagerData().getProfession()))) {
            Stay s = STAYS.get(mc.getUUID());
            n[0]++;
            if (s != null && s.desk.closerThan(mc.blockPosition(), REACH + 1)) n[1]++;
            if (s != null && mc.isPassenger()) n[2]++;
        }
        return n;
    }

    /** Going to another place of the office: whatever their hands were at waits. */
    static boolean isGoing(UUID id) {
        Stay s = STAYS.get(id);
        return s != null && s.until == 0;
    }

    private static boolean isOpen(ServerLevel level) {
        long t = Math.floorMod(level.getDayTime(), 24000L);
        return t >= OPENS && t < SHUTS;
    }

    /** Once a second. */
    static void tick(ServerLevel level, ShopWorld world) {
        if (!isOpen(level)) return;
        for (ShopWorld.VillageEntry v : world.villages.values()) {
            if (v.life == null || !level.isLoaded(v.bell) || Pillagers.occupied(v)) continue;
            int r = ShopService.radius(v);
            for (Villager mc : level.getEntitiesOfClass(Villager.class, new AABB(v.bell).inflate(r, 48, r), x -> isOfficial(x.getVillagerData().getProfession()))) {
                if (STAYS.containsKey(mc.getUUID()) || mc.isBaby() || mc.isNoAi() || Rounds.isBusy(mc.getUUID()) || !Rounds.canGoOn(v, mc)) continue;
                BlockPos desk = desk(level, v, mc);
                if (desk == null || !level.isLoaded(desk)) continue;
                Stay s = new Stay(level, v.bell, desk);
                if (next(s, mc)) STAYS.put(mc.getUUID(), s);
            }
        }
    }

    /**
     * Their desk. The game makes them forget it if it looks before it has taken note of it, the day the village is made,
     * and leaves it taken: they had no office any more, and walked about all day. They have it back.
     */
    private static BlockPos desk(ServerLevel level, ShopWorld.VillageEntry v, Villager mc) {
        var brain = mc.getBrain();
        GlobalPos site = brain.getMemory(MemoryModuleType.JOB_SITE).orElse(null);
        if (site != null) return site.dimension() == level.dimension() ? site.pos() : null;
        VillagerProfession trade = mc.getVillagerData().getProfession();
        var poi = level.getPoiManager();
        int r = ShopService.radius(v);
        List<BlockPos> theirs = level.getEntitiesOfClass(Villager.class, new AABB(v.bell).inflate(r, 48, r), x -> x != mc && x.getVillagerData().getProfession() == trade).stream()
                .flatMap(x -> x.getBrain().getMemory(MemoryModuleType.JOB_SITE).stream()).map(GlobalPos::pos).toList();
        BlockPos desk = poi.findClosest(trade.heldJobSite(), p -> !theirs.contains(p), v.bell, r, net.minecraft.world.entity.ai.village.poi.PoiManager.Occupancy.ANY).orElse(null);
        if (desk == null) return null;
        if (poi.getFreeTickets(desk) == 0) poi.release(desk);
        poi.take(trade.heldJobSite(), (h, p) -> p.equals(desk), desk, 1);
        brain.setMemory(MemoryModuleType.JOB_SITE, GlobalPos.of(level.dimension(), desk));
        brain.eraseMemory(MemoryModuleType.POTENTIAL_JOB_SITE);
        return desk;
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
            // Theirs is the one at the desk; the others are for who comes to see them.
            Seat seat = seats.stream().min(java.util.Comparator.comparingDouble(x -> x.at.distSqr(s.desk))).orElseThrow();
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
                    || !p.equals(CustomerVisits.standable(level, p)) || !isRoofed(level, p)) continue;
            out.add(p);
            for (Direction d : Direction.Plane.HORIZONTAL) next.add(p.relative(d));
        }
        return out;
    }

    /** Whether there is anything over it. Not by the light, that takes its time to know of a new roof: they stayed out of the office. */
    private static boolean isRoofed(ServerLevel level, BlockPos p) {
        return level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, p.getX(), p.getZ()) > p.getY() + 1;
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
        ShopWorld.VillageEntry v = world.villages.get(s.bell); // whoever has just come is not in its books yet
        if (v == null || v.life == null || !isOfficial(mc.getVillagerData().getProfession()) || mc.isNoAi() || mc.isSleeping() || Gestures.isScared(mc) || mc.hurtTime > 0
                || Rounds.isBusy(id) || Town.isGathered(v, id) || CustomerVisits.isCustomer(id) || HorseRace.isWatching(id) || v.moves.containsKey(id)) return false;
        long now = level.getGameTime();
        double left = Math.sqrt(s.desk.distSqr(mc.blockPosition()));
        if (left < s.nearest - 1 || left <= REACH || mc.isTrading()) {
            s.nearest = left;
            s.nearer = now;
        } else if (now - s.nearer > LOST) {
            List<BlockPos> room = room(level, s.desk);
            if (!room.isEmpty()) mc.moveTo(room.get(0).getX() + 0.5, room.get(0).getY(), room.get(0).getZ() + 0.5);
            mc.getNavigation().stop();
            s.nearer = now;
        }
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
