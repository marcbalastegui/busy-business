package io.github.marcbalastegui.busybusiness.world;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.Container;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.BarrelBlock;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;

/**
 * The chest of a house: what the neighbours buy is put away in it, and it is seen to open. A house of the village
 * without one gets it the first time, in a corner near the bed. The things are really there (to take them is to steal),
 * a few of each at most: the rest is eaten or used. The figures are a proposal.
 */
public final class HouseChests {
    private HouseChests() {}

    /** How far from the bed one is looked for, or put; and how many of one thing are kept in it. */
    private static final int NEAR = 6, KEPT = 8;

    /** The chest or barrel of whoever sleeps here, put there if there is none and there is room; or null. */
    static BlockPos of(ServerLevel level, ShopWorld.VillageEntry v, BlockPos bed) {
        if (!level.isLoaded(bed) || !Crimes.isHouse(level, v, bed)) return null; // the bed of a player's own house
        BlockPos best = null, corner = null;
        java.util.Set<BlockPos> room = room(level, bed);
        for (BlockPos p : BlockPos.betweenClosed(bed.offset(-NEAR, -1, -NEAR), bed.offset(NEAR, 1, NEAR))) {
            if (!level.isLoaded(p) || !Crimes.isHouse(level, v, p)) continue;
            BlockState s = level.getBlockState(p);
            boolean chest = s.is(Blocks.CHEST) || s.is(Blocks.BARREL);
            if (chest && opens(level, p, s) && room.contains(standBefore(level, p)) && inside(level, bed, p)
                    && (best == null || p.distSqr(bed) < best.distSqr(bed))) best = p.immutable();
            if (!chest && (corner == null || p.distSqr(bed) < corner.distSqr(bed)) && isCorner(level, p) && inside(level, bed, p)
                    && room.contains(p.relative(front(level, p)))) corner = p.immutable();
        }
        if (best != null || corner == null) return best;
        level.setBlock(corner, Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, front(level, corner)), Block.UPDATE_ALL);
        return corner;
    }

    /**
     * The floor that can be walked to from beside the bed, near it and on its storey. What is seen from the bed was not
     * enough: there were chests at the other side of a banister, and whoever came with the shopping stood in the
     * stairwell with it in their hand (Marc, 26 Dec).
     */
    static java.util.Set<BlockPos> room(ServerLevel level, BlockPos bed) {
        java.util.Set<BlockPos> out = new java.util.HashSet<>();
        java.util.ArrayDeque<BlockPos> next = new java.util.ArrayDeque<>();
        java.util.List<BlockPos> ends = new java.util.ArrayList<>(java.util.List.of(bed));
        BlockState s = level.getBlockState(bed);
        if (isBed(level, bed)) ends.add(bed.relative(BedBlock.getConnectedDirection(s)));
        for (BlockPos end : ends) for (Direction d : Direction.Plane.HORIZONTAL) next.add(end.relative(d));
        while (!next.isEmpty()) {
            BlockPos p = next.poll();
            if (Math.abs(p.getX() - bed.getX()) > NEAR + 1 || Math.abs(p.getZ() - bed.getZ()) > NEAR + 1
                    || level.getBlockState(p).getBlock() instanceof DoorBlock || !isFree(level, p) || !isFloor(level, p.below()) || !out.add(p)) continue;
            for (Direction d : Direction.Plane.HORIZONTAL) next.add(p.relative(d));
        }
        return out;
    }

    /** A block of the floor of this bedroom, for the game tests; or null. */
    public static BlockPos floor(ServerLevel level, BlockPos bed) {
        return room(level, bed).stream().max(java.util.Comparator.comparingDouble(p -> p.distSqr(bed))).orElse(null);
    }

    /** Not a banister, nor the steps down. */
    private static boolean isFloor(ServerLevel level, BlockPos p) {
        BlockState s = level.getBlockState(p);
        return !s.is(BlockTags.STAIRS) && s.isFaceSturdy(level, p, Direction.UP);
    }

    /** In the same room as the bed: nothing solid between them. */
    private static boolean inside(ServerLevel level, BlockPos bed, BlockPos p) {
        var from = bed.getCenter().add(0, 0.6, 0);
        var hit = level.clip(new net.minecraft.world.level.ClipContext(from, p.getCenter(), net.minecraft.world.level.ClipContext.Block.VISUAL,
                net.minecraft.world.level.ClipContext.Fluid.NONE, net.minecraft.world.phys.shapes.CollisionContext.empty()));
        return hit.getType() == net.minecraft.world.phys.HitResult.Type.MISS || hit.getBlockPos().equals(p);
    }

    private static boolean opens(ServerLevel level, BlockPos p, BlockState s) {
        return s.is(Blocks.BARREL) || !level.getBlockState(p.above()).isRedstoneConductor(level, p.above());
    }

    /** Free floor against a wall, where nothing is shut in by it. */
    private static boolean isCorner(ServerLevel level, BlockPos p) {
        if (!level.getBlockState(p).isAir() || !level.getBlockState(p.above()).isAir()
                || !level.getBlockState(p.below()).isFaceSturdy(level, p.below(), Direction.UP)) return false;
        int walls = 0, open = 0;
        for (Direction d : Direction.Plane.HORIZONTAL) {
            BlockPos q = p.relative(d);
            BlockState s = level.getBlockState(q);
            if (s.getBlock() instanceof DoorBlock || level.getBlockState(q.below()).is(BlockTags.STAIRS) || s.is(BlockTags.CLIMBABLE)) return false;
            if (s.isFaceSturdy(level, q, d.getOpposite())) walls++;
        }
        // Round it: if the free blocks are all in one stretch, whoever goes from one to another does not need this one.
        boolean before = isFree(level, p.offset(-1, 0, 0));
        int[][] ring = {{-1, -1}, {0, -1}, {1, -1}, {1, 0}, {1, 1}, {0, 1}, {-1, 1}, {-1, 0}};
        int stretches = 0;
        for (int[] r : ring) {
            boolean free = isFree(level, p.offset(r[0], 0, r[1]));
            if (free && !before) stretches++;
            if (free) open++;
            before = free;
        }
        return walls >= 1 && open >= 2 && open < 8 && stretches == 1 && standBefore(level, p) != null;
    }

    private static boolean isFree(ServerLevel level, BlockPos p) { return p.equals(CustomerVisits.standable(level, p)) && !isBed(level, p); }

    private static boolean isBed(ServerLevel level, BlockPos p) { return level.getBlockState(p).getBlock() instanceof BedBlock; }

    /** Where to stand to open it: on the side it opens to, if it can be. */
    static BlockPos standBefore(ServerLevel level, BlockPos chest) {
        BlockState s = level.getBlockState(chest);
        if (s.hasProperty(ChestBlock.FACING) && isFree(level, chest.relative(s.getValue(ChestBlock.FACING)))) return chest.relative(s.getValue(ChestBlock.FACING));
        for (Direction d : Direction.Plane.HORIZONTAL) if (isFree(level, chest.relative(d))) return chest.relative(d);
        return null;
    }

    /** It opens to the side with most room before it. */
    private static Direction front(ServerLevel level, BlockPos p) {
        Direction best = Direction.NORTH;
        int most = -1;
        for (Direction d : Direction.Plane.HORIZONTAL) {
            int room = 0;
            while (room < 4 && isFree(level, p.relative(d, room + 1))) room++;
            if (room > most) {
                most = room;
                best = d;
            }
        }
        return best;
    }

    static void open(ServerLevel level, BlockPos p, boolean open) {
        BlockState s = level.getBlockState(p);
        if (s.is(Blocks.CHEST)) {
            level.blockEvent(p, s.getBlock(), 1, open ? 1 : 0);
            if (s.getValue(ChestBlock.TYPE) != ChestType.SINGLE) level.blockEvent(p.relative(ChestBlock.getConnectedDirection(s)), s.getBlock(), 1, open ? 1 : 0);
            level.playSound(null, p, open ? SoundEvents.CHEST_OPEN : SoundEvents.CHEST_CLOSE, SoundSource.BLOCKS, 0.5f, 0.9f + level.random.nextFloat() * 0.1f);
        } else if (s.is(Blocks.BARREL)) {
            level.setBlock(p, s.setValue(BarrelBlock.OPEN, open), Block.UPDATE_ALL);
            level.playSound(null, p, open ? SoundEvents.BARREL_OPEN : SoundEvents.BARREL_CLOSE, SoundSource.BLOCKS, 0.5f, 0.9f + level.random.nextFloat() * 0.1f);
        }
    }

    /** Puts one away, if there is not enough of it already. */
    static void put(ServerLevel level, Villager mc, BlockPos p, Item what) {
        if (!(level.getBlockEntity(p) instanceof Container c)) return;
        if (c.countItem(what) < KEPT) net.minecraft.world.level.block.entity.HopperBlockEntity.addItem(null, c, new ItemStack(what), null);
        level.playSound(null, mc.blockPosition(), SoundEvents.ITEM_PICKUP, SoundSource.NEUTRAL, 0.3f, 0.7f);
    }

    /** How many of this there are in it, for the game tests. */
    public static int count(ServerLevel level, BlockPos p, Item what) { return level.getBlockEntity(p) instanceof Container c ? c.countItem(what) : 0; }

    /** The chest near this bed as it is now, for the game tests. */
    public static BlockPos find(ServerLevel level, BlockPos bed) {
        for (BlockPos p : BlockPos.betweenClosed(bed.offset(-NEAR, -1, -NEAR), bed.offset(NEAR, 1, NEAR))) {
            if (level.getBlockState(p).is(Blocks.CHEST) || level.getBlockState(p).is(Blocks.BARREL)) return p.immutable();
        }
        return null;
    }
}
