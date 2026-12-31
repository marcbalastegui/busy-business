package io.github.marcbalastegui.busybusiness.world;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.level.Level;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.LeavesBlock;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Home by the street door (Marc, 26 Dec). The path finder only looks so far, and when it does not find the end it goes
 * to the nearest place to it as the crow flies: for a bed upstairs in a house of several storeys that was the back of
 * the house, and there they stayed, with the shopping in their hand. In the villages laid out in blocks whoever is
 * going into a house from outside goes to its street door first. The figures are a proposal.
 */
public final class Doorways {
    private Doorways() {}

    /** Blocks of a house that are looked at, and of what is before a door to know whether it is the street. */
    private static final int MOST = 1500, BEFORE = 40;
    /** How long it is remembered: the houses do not change much. */
    private static final int REMEMBER = 20 * 60;
    /** This near to a place inside, but outside: against its wall. */
    private static final int WALL = 8;

    /** The floor that is walked inside, and where one stands before its street door; null if there is none, and then the ladder down, if any. */
    private record House(long at, Set<BlockPos> inside, BlockPos street, boolean building, Ladder ladder) {}

    /** The highest block of a ladder that goes down from a floor, and the place on that floor beside it. */
    record Ladder(BlockPos top, BlockPos beside) {}

    private static final Map<ResourceKey<Level>, Map<BlockPos, House>> KNOWN = new HashMap<>();

    /** Where to go first to get there: before the street door, for who is not in that house; or null. */
    public static BlockPos first(ServerLevel level, net.minecraft.world.entity.Mob who, BlockPos to) {
        House h = house(level, to);
        // The villagers have their own ways in the other buildings; but not from against the wall, on the wrong side of
        // it: that near, the doctor stood for a whole morning behind the hospital.
        if (who instanceof AbstractVillager && h != null && h.building
                && !(to.closerThan(who.blockPosition(), WALL) && !level.canSeeSky(to) && isOutside(level, to, who.blockPosition()))) return null;
        BlockPos at = who.blockPosition();
        if (h == null || h.street == null || h.street.distManhattan(at) <= 1 || h.inside.contains(at) || h.inside.contains(at.below())
                || h.inside.contains(at.above())) return null;
        return h.street;
    }

    /** From so many blocks up, one goes down to the street door of the house first. */
    private static final int UPSTAIRS = 3;
    /** How far from its bell a village goes. */
    private static final int VILLAGE = 110;
    /** The houses by the floor inside them, so as not to look at one again from each step of its stairs. */
    private static final Map<ResourceKey<Level>, Map<BlockPos, House>> FLOORS = new HashMap<>();

    /**
     * Out of a house by its street door too: from an upper floor, the way to a far place ended on the balcony nearest to
     * it, and there they stood. Before the door, for who is upstairs in a house and going down out of it; or null.
     */
    public static BlockPos out(ServerLevel level, net.minecraft.world.entity.npc.Villager who, BlockPos to) {
        BlockPos at = who.blockPosition();
        Ladder only = ladder(level, who); // from a roof garden, wherever they go; upstairs in another house too
        if (only != null) return floorOf(level, at).inside.contains(to) ? null : only.beside;
        if (at.getY() - to.getY() < UPSTAIRS || !who.onGround()
                || ShopWorld.get(level).villages.values().stream().noneMatch(v -> v.town.isHouse(at) || v.town.isHouse(at.below(2)))) return null;
        House h = floorOf(level, at);
        return h.street == null || h.inside.contains(to) || h.street.getY() >= at.getY() - 1 ? null : h.street;
    }

    private static House floorOf(ServerLevel level, BlockPos at) {
        Map<BlockPos, House> floors = FLOORS.computeIfAbsent(level.dimension(), k -> new HashMap<>());
        long now = level.getGameTime();
        House h = floors.get(at);
        if (h == null || now < h.at || now - h.at >= REMEMBER) {
            if (floors.size() > 40_000) floors.clear();
            h = look(level, at, now, false);
            for (BlockPos p : h.inside) floors.put(p, h);
        }
        return h;
    }

    /** Above the streets of a village. Not only in what it knows for a house: some have a part, or a roof, that is nobody's. */
    private static boolean isAbove(ServerLevel level, BlockPos at) {
        return ShopWorld.get(level).villages.values().stream().anyMatch(v -> at.getY() - v.bell.getY() >= UPSTAIRS
                && Math.max(Math.abs(at.getX() - v.bell.getX()), Math.abs(at.getZ() - v.bell.getZ())) <= VILLAGE);
    }

    /** The only way down for who is on a floor that no stairs go down from; null anywhere else. */
    static Ladder ladder(ServerLevel level, net.minecraft.world.entity.npc.Villager who) {
        BlockPos at = who.blockPosition();
        if (!who.onGround() || !isAbove(level, at)) return null;
        House h = floorOf(level, at);
        return h.street == null ? h.ladder : null;
    }

    /** Before the street door of the floor that this ladder goes down to, or its foot if there is none. */
    static BlockPos under(ServerLevel level, Ladder ladder) {
        BlockPos foot = ladder.top;
        while (level.getBlockState(foot.below()).is(Blocks.LADDER)) foot = foot.below();
        House h = floorOf(level, foot);
        return h.street == null ? foot : h.street;
    }

    /** For the game tests: whether they are on a roof that only a ladder goes down from, and the floor there beside this ladder. */
    public static boolean isOnRoof(ServerLevel level, net.minecraft.world.entity.npc.Villager who) { return ladder(level, who) != null; }

    public static java.util.Optional<BlockPos> roofBeside(ServerLevel level, BlockPos top) {
        for (Direction d : Direction.Plane.HORIZONTAL) {
            BlockPos at = top.above().relative(d);
            if (!isAbove(level, at) || !at.equals(CustomerVisits.standable(level, at))) continue;
            House h = floorOf(level, at);
            if (h.street == null && h.ladder != null) return java.util.Optional.of(at);
        }
        return java.util.Optional.empty();
    }

    private static Ladder ladder(ServerLevel level, Set<BlockPos> inside) {
        if (inside.size() >= MOST) return null; // not all of it was looked at
        for (BlockPos p : inside) {
            for (Direction d : Direction.Plane.HORIZONTAL) {
                BlockPos top = p.relative(d).below();
                if (level.getBlockState(top).is(Blocks.LADDER) && level.getBlockState(top.below()).is(Blocks.LADDER)
                        && level.getBlockState(top.above()).getCollisionShape(level, top.above()).max(Direction.Axis.Y) <= 0.2) return new Ladder(top, p);
            }
        }
        return null;
    }

    /** Before the street door of the house of this block, or null. */
    static BlockPos street(ServerLevel level, BlockPos to) {
        House h = house(level, to);
        return h == null ? null : h.street;
    }

    private static House house(ServerLevel level, BlockPos to) {
        Map<BlockPos, House> known = KNOWN.computeIfAbsent(level.dimension(), k -> new HashMap<>());
        long now = level.getGameTime();
        House h = known.get(to);
        if (h != null && now >= h.at && now - h.at < REMEMBER) return h;
        if (known.size() > 2000) known.clear();
        var villages = ShopWorld.get(level).villages.values();
        boolean ours = villages.stream().anyMatch(v -> v.town.isHouse(to)), building = !ours && villages.stream().anyMatch(v -> v.town.isBuilding(to));
        h = ours || building ? look(level, to, now, building) : new House(now, Set.of(), null, false, null);
        known.put(to.immutable(), h);
        return h;
    }

    private static House look(ServerLevel level, BlockPos to, long now, boolean building) {
        Set<BlockPos> inside = new HashSet<>();
        ArrayDeque<BlockPos> next = new ArrayDeque<>();
        next.add(to);
        var s = level.getBlockState(to);
        if (s.getBlock() instanceof BedBlock) next.add(to.relative(BedBlock.getConnectedDirection(s)));
        BlockPos street = null;
        while (!next.isEmpty() && inside.size() < MOST) {
            BlockPos p = next.poll();
            if (!inside.add(p)) continue;
            for (Direction d : Direction.Plane.HORIZONTAL) {
                BlockPos q = step(level, p, d);
                if (q == null || inside.contains(q)) continue;
                // The other leaf of a double door is not the street yet: sent there, they went to the top of it, upstairs.
                if (level.getBlockState(p).getBlock() instanceof DoorBlock && !(level.getBlockState(q).getBlock() instanceof DoorBlock) && isOutside(level, p, q)) {
                    if (street == null || q.getY() < street.getY()) street = q; // the others are of the balconies
                    continue;
                }
                next.add(q);
            }
        }
        return new House(now, inside, street, building, street == null ? ladder(level, inside) : null);
    }

    /** All that can be walked to from there, this near to it, whatever may be spilt on it. */
    static Set<BlockPos> floor(ServerLevel level, BlockPos from, BlockPos near, int most) {
        Set<BlockPos> out = new HashSet<>();
        ArrayDeque<BlockPos> next = new ArrayDeque<>(List.of(from));
        while (!next.isEmpty() && out.size() < MOST) {
            BlockPos p = next.poll();
            if (!p.closerThan(near, most) || Ways.isFurniture(level, p) || !out.add(p)) continue;
            for (Direction d : Direction.Plane.HORIZONTAL) {
                BlockPos q = step(level, p, d);
                if (q != null) next.add(q);
            }
        }
        return out;
    }

    /** Where one gets to with a step that way: on the level, a block up or a block down, through the doors; or null. */
    private static BlockPos step(ServerLevel level, BlockPos p, Direction d) {
        BlockPos q = p.relative(d);
        var in = level.getBlockState(q);
        if (in.getBlock() instanceof DoorBlock) return in.getValue(DoorBlock.HALF) == net.minecraft.world.level.block.state.properties.DoubleBlockHalf.LOWER ? q : null;
        if (in.getBlock() instanceof BedBlock) return null;
        q = CustomerVisits.standable(level, q);
        if (q == null) return null;
        var under = level.getBlockState(q.below());
        if (under.is(BlockTags.FENCES) || under.is(BlockTags.WALLS) || under.is(BlockTags.FENCE_GATES) || under.getBlock() instanceof LeavesBlock) return null;
        // Room for the head on the way up, and on the way down.
        BlockPos high = q.getY() > p.getY() ? p.above(2) : q.getY() < p.getY() ? q.above(2) : null;
        return high == null || level.getBlockState(high).getCollisionShape(level, high).isEmpty() ? q : null;
    }

    /** Whether from there one gets under the sky in a few steps, without going back through the door nor another. */
    private static boolean isOutside(ServerLevel level, BlockPos door, BlockPos from) {
        Set<BlockPos> seen = new HashSet<>(List.of(door));
        ArrayDeque<BlockPos> next = new ArrayDeque<>(List.of(from));
        while (!next.isEmpty() && seen.size() < BEFORE) {
            BlockPos p = next.poll();
            if (!seen.add(p)) continue;
            if (level.canSeeSky(p)) return true;
            for (Direction d : Direction.Plane.HORIZONTAL) {
                BlockPos q = step(level, p, d);
                if (q != null && !(level.getBlockState(q).getBlock() instanceof DoorBlock)) next.add(q);
            }
        }
        return false;
    }

    /** For the game tests: of these beds, those whose house has no street door, or one from which the village is not reached. */
    public static List<BlockPos> shutIn(ServerLevel level, BlockPos bell, List<BlockPos> beds, int reach) {
        Set<BlockPos> town = new HashSet<>();
        ArrayDeque<BlockPos> next = new ArrayDeque<>();
        for (BlockPos p : BlockPos.betweenClosed(bell.offset(-8, -1, -8), bell.offset(8, -1, 8))) {
            if (level.canSeeSky(p) && p.equals(CustomerVisits.standable(level, p))) next.add(p.immutable());
        }
        while (!next.isEmpty()) {
            BlockPos p = next.poll();
            if (!town.add(p)) continue;
            for (Direction d : Direction.Plane.HORIZONTAL) {
                BlockPos q = step(level, p, d);
                if (q != null && Math.max(Math.abs(q.getX() - bell.getX()), Math.abs(q.getZ() - bell.getZ())) <= reach) next.add(q.immutable());
            }
        }
        return beds.stream().filter(b -> {
            House h = look(level, b, 0, false);
            if (!isShut(h, town)) return false;
            // Tucked in at the end of a row, with no floor of its own: they get in over the bed beside it.
            return h.inside.size() > 2 || h.inside.stream().flatMap(p -> Direction.Plane.HORIZONTAL.stream().map(p::relative))
                    .filter(p -> !h.inside.contains(p) && level.getBlockState(p).getBlock() instanceof BedBlock).allMatch(p -> isShut(look(level, p, 0, false), town));
        }).toList();
    }

    /** A stable is open at the front, and has no door. */
    private static boolean isShut(House h, Set<BlockPos> town) {
        return h.street == null ? h.inside.stream().noneMatch(town::contains) : !town.contains(h.street);
    }
}
