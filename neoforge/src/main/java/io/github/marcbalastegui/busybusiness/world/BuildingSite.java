package io.github.marcbalastegui.busybusiness.world;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * Looks for free ground in a village for a new building (DESIGN.md 5: the town hall founds producers as the village
 * grows), and prepares it. It is careful, because a player may have built anywhere: only untouched ground counts
 * (nothing on it but plants and wild trees, nothing dug under it), off the village's houses and streets and off any land that is
 * somebody's or marked with boundary stones.
 */
final class BuildingSite {
    /** Nothing further than this from the bell, on either axis: well inside the village. */
    private static final int REACH = 48;
    /** The square stays clear: this many blocks between the bell and the building. */
    private static final int OFF_THE_BELL = 7;
    /** Free ground kept round the building. */
    private static final int MARGIN = 1;
    /** The ground may be this much higher or lower than the bell's. */
    private static final int SLOPE = 8;
    /** Untouched ground there has to be under the surface. */
    private static final int DEPTH = 4;

    /** For what may stand further off, but by a street: how far, how many steps at most from its door, and what a place without one costs. */
    private static final int FAR_REACH = 72, NO_STREET = 30;
    static final int TO_THE_STREET = 4;

    /** A column that will not do. */
    private static final int NO = Integer.MIN_VALUE;

    /** Where the building goes: its corner with the lowest coordinates, at the first block over the ground. */
    record Site(BlockPos corner, Rotation rotation, int width, int depth) {}

    private BuildingSite() {}

    /**
     * The free site nearest to the bell, with the front towards it.
     *
     * @param width  blocks along the front
     * @param depth  blocks from the street to the back
     * @param height blocks over the ground
     * @param taken  ground nobody can build on
     */
    static Optional<Site> find(ServerLevel level, BlockPos bell, int width, int depth, int height,
                               List<BoundingBox> taken) {
        return find(level, bell, REACH, width, depth, height, -1, NO, taken);
    }

    /**
     * The same for a shop: further off too, and rather with its door on a street than nearer to the bell.
     *
     * @param door where along the front the door is
     */
    static Optional<Site> byTheStreet(ServerLevel level, BlockPos bell, int width, int depth, int height, int door, List<BoundingBox> taken) {
        return byTheStreet(level, bell, width, depth, height, door, NO, taken);
    }

    /** @param lowest the ground is to be no lower than this */
    static Optional<Site> byTheStreet(ServerLevel level, BlockPos bell, int width, int depth, int height, int door, int lowest, List<BoundingBox> taken) {
        return find(level, bell, FAR_REACH, width, depth, height, door, lowest, taken);
    }

    /** The first block over the ground, or over whatever there is. */
    static BlockPos surface(ServerLevel level, BlockPos at) { return level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, at); }

    /** Whether one walks on something laid there: no ground as it was, no field, and nothing over it. */
    static boolean isStreet(ServerLevel level, BlockPos over) {
        BlockState s = level.getBlockState(over.below());
        return !s.isAir() && s.getFluidState().isEmpty() && !natural(s) && !isLog(s) && !s.is(Blocks.FARMLAND) && !s.is(BlockTags.LEAVES)
                && s.getCollisionShape(level, over.below()).max(net.minecraft.core.Direction.Axis.Y) > 0.9 && level.getBlockState(over).getCollisionShape(level, over).isEmpty();
    }

    /** Whether a few steps from the door of a building here there is a street, at about its height. */
    private static boolean onAStreet(ServerLevel level, Site s, int door) {
        int x = s.corner.getX(), z = s.corner.getZ(), w = s.width, d = s.depth;
        for (int k = 1; k <= TO_THE_STREET; k++) {
            BlockPos at = switch (s.rotation) {
                case NONE -> new BlockPos(x + door, 0, z - k);
                case CLOCKWISE_90 -> new BlockPos(x + w - 1 + k, 0, z + door);
                case CLOCKWISE_180 -> new BlockPos(x + w - 1 - door, 0, z + d - 1 + k);
                case COUNTERCLOCKWISE_90 -> new BlockPos(x - k, 0, z + d - 1 - door);
            };
            if (!level.hasChunk(at.getX() >> 4, at.getZ() >> 4)) return false;
            at = surface(level, at);
            if (Math.abs(at.getY() - s.corner.getY()) > 1) return false;
            if (isStreet(level, at)) return true;
        }
        return false;
    }

    private static Optional<Site> find(ServerLevel level, BlockPos bell, int reach, int width, int depth, int height, int door,
                                       int lowest, List<BoundingBox> taken) {
        int side = 2 * reach + 1;
        int x0 = bell.getX() - reach, z0 = bell.getZ() - reach;
        int[][] ground = new int[side][side];
        boolean[][] trunk = new boolean[side][side];
        for (int[] row : ground) Arrays.fill(row, NO);
        for (int i = 0; i < side; i++) {
            for (int j = 0; j < side; j++) {
                int x = x0 + i, z = z0 + j;
                if (taken.stream().anyMatch(b -> b.intersects(x, z, x, z))) continue;
                ground[i][j] = freeGround(level, x, z, bell.getY(), height);
                trunk[i][j] = ground[i][j] != NO && isLog(level.getBlockState(new BlockPos(x, ground[i][j], z)));
            }
        }
        record Candidate(Site site, double distance) {}
        List<Candidate> found = new ArrayList<>();
        int margin = door < 0 ? MARGIN : 0; // between two streets there is just the room, and the eaves are already some
        for (Rotation rotation : Rotation.values()) {
            boolean across = rotation == Rotation.NONE || rotation == Rotation.CLOCKWISE_180;
            int w = across ? width : depth, d = across ? depth : width;
            for (int i = margin; i + w + margin <= side; i++) {
                for (int j = margin; j + d + margin <= side; j++) {
                    double dx = reach - (i + (w - 1) / 2.0), dz = reach - (j + (d - 1) / 2.0);
                    boolean towards = facing(dx, dz) == rotation;
                    if (!towards && door < 0) continue;
                    if (Math.abs(dx) < w / 2.0 + OFF_THE_BELL && Math.abs(dz) < d / 2.0 + OFF_THE_BELL) continue;
                    int y = level(ground, trunk, i, j, w, d, margin);
                    if (y == NO || y < lowest) continue;
                    Site site = new Site(new BlockPos(x0 + i, y, z0 + j), rotation, w, d);
                    if (door < 0) found.add(new Candidate(site, dx * dx + dz * dz));
                    else if (onAStreet(level, site, door)) found.add(new Candidate(site, Math.sqrt(dx * dx + dz * dz)));
                    else if (towards) found.add(new Candidate(site, Math.sqrt(dx * dx + dz * dz) + NO_STREET));
                }
            }
        }
        // Nobody inside when the walls go up: the animals of a meadow only move the building to the next place.
        return found.stream().sorted(Comparator.comparingDouble(Candidate::distance)).map(Candidate::site)
                .filter(s -> level.getEntitiesOfClass(LivingEntity.class, new AABB(s.corner.getX() - 1,
                        s.corner.getY() - DEPTH, s.corner.getZ() - 1, s.corner.getX() + s.width + 1,
                        s.corner.getY() + height, s.corner.getZ() + s.depth + 1)).isEmpty())
                .findFirst();
    }

    /** Whether this very piece of ground is free and level enough to build at its height (a building that grows). */
    static boolean fits(ServerLevel level, Site s, int height, List<BoundingBox> taken) {
        for (int x = s.corner.getX(); x < s.corner.getX() + s.width; x++) {
            for (int z = s.corner.getZ(); z < s.corner.getZ() + s.depth; z++) {
                int cx = x, cz = z;
                if (taken.stream().anyMatch(b -> b.intersects(cx, cz, cx, cz))) return false;
                int y = freeGround(level, x, z, s.corner.getY(), height);
                if (y == NO || y > s.corner.getY() + 1 || y < s.corner.getY() - 2) return false;
            }
        }
        return level.getEntitiesOfClass(LivingEntity.class, new AABB(s.corner.getX() - 1, s.corner.getY() - DEPTH,
                s.corner.getZ() - 1, s.corner.getX() + s.width + 1, s.corner.getY() + height,
                s.corner.getZ() + s.depth + 1)).isEmpty();
    }

    /** The turn that puts the front (north in the templates) towards the bell, which is this way. */
    private static Rotation facing(double dx, double dz) {
        if (Math.abs(dx) > Math.abs(dz)) return dx > 0 ? Rotation.CLOCKWISE_90 : Rotation.COUNTERCLOCKWISE_90;
        return dz > 0 ? Rotation.CLOCKWISE_180 : Rotation.NONE;
    }

    /**
     * The height at which a building fits on this ground and its margin, or NO: at most one to dig, two to fill.
     * Trees are felled inside, but not round it, where one could stand before the door.
     */
    private static int level(int[][] ground, boolean[][] trunk, int i0, int j0, int w, int d, int margin) {
        int min = Integer.MAX_VALUE, max = Integer.MIN_VALUE;
        for (int i = i0 - margin; i < i0 + w + margin; i++) {
            for (int j = j0 - margin; j < j0 + d + margin; j++) {
                int h = ground[i][j];
                if (h == NO) return NO;
                if (trunk[i][j] && (i < i0 || j < j0 || i >= i0 + w || j >= j0 + d)) return NO;
                min = Math.min(min, h);
                max = Math.max(max, h);
                if (max - min > 3) return NO;
            }
        }
        return max - min >= 2 ? max - 1 : max;
    }

    /** The first block over the ground here, or NO if it is not untouched ground. */
    private static int freeGround(ServerLevel level, int x, int z, int bellY, int height) {
        if (!level.hasChunk(x >> 4, z >> 4)) return NO;
        int y = groundUnderTrees(level, x, z);
        if (y == NO || Math.abs(y - bellY) > SLOPE) return NO;
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos(x, y, z);
        for (int i = 1; i <= DEPTH; i++) {
            if (!natural(level.getBlockState(p.setY(y - i)))) return NO;
        }
        for (int i = 0; i <= height; i++) {
            BlockState s = level.getBlockState(p.setY(y + i));
            if (!inTheWay(s) && !isLog(s)) return NO; // the logs here are a tree's: groundUnderTrees has seen to that
        }
        return y;
    }

    /**
     * The first block over the ground, through any wild tree: logs with leaves that grew there right over them. The
     * leaves a player puts stay for ever, and Minecraft marks them; so a log cabin is never taken for a tree.
     */
    private static int groundUnderTrees(ServerLevel level, int x, int z) {
        int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos(x, y - 1, z);
        if (!isLog(level.getBlockState(p))) return y;
        if (!isWildLeaf(level.getBlockState(p.setY(y)))) return NO;
        while (y > level.getMinBuildHeight()) {
            BlockState s = level.getBlockState(p.setY(y - 1));
            if (!isLog(s) && !inTheWay(s)) break;
            y--;
        }
        return y;
    }

    private static boolean isLog(BlockState s) { return s.is(BlockTags.OVERWORLD_NATURAL_LOGS); }

    static boolean isWildLeaf(BlockState s) {
        return s.is(BlockTags.LEAVES) && s.hasProperty(LeavesBlock.PERSISTENT) && !s.getValue(LeavesBlock.PERSISTENT);
    }

    private static boolean natural(BlockState s) {
        return s.is(BlockTags.DIRT) || s.is(BlockTags.SAND) || s.is(BlockTags.BASE_STONE_OVERWORLD)
                || s.is(BlockTags.TERRACOTTA) || s.is(Blocks.GRAVEL) || s.is(Blocks.CLAY) || s.is(Blocks.SANDSTONE)
                || s.is(Blocks.RED_SANDSTONE) || s.is(Blocks.SNOW_BLOCK) || s.is(BlockTags.OVERWORLD_CARVER_REPLACEABLES)
                && s.getFluidState().isEmpty() && !s.is(BlockTags.WOOL);
    }

    /** Nothing, or plants, wild leaves and snow the builders clear away. */
    private static boolean inTheWay(BlockState s) {
        return s.isAir() || isWildLeaf(s) || s.getFluidState().isEmpty()
                && (s.canBeReplaced() || s.is(BlockTags.SMALL_FLOWERS) || s.is(BlockTags.TALL_FLOWERS));
    }

    /** Levels the ground: what sticks out is cleared, and the hollows are filled with what is on top of them. */
    static void prepare(ServerLevel level, Site s, int height) {
        clear(level, s, height);
    }

    /** Whoever the new building caught inside a wall or a floor is put outside: they would suffocate. */
    static void freeTrapped(ServerLevel level, BoundingBox building) {
        AABB area = AABB.of(building).inflate(1, 4, 1);
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, area, x -> !x.isSpectator())) {
            if (level.noCollision(e, e.getBoundingBox().deflate(0.05))) continue;
            for (BlockPos p : BlockPos.withinManhattan(e.blockPosition(), 16, 5, 16)) {
                if (building.isInside(p.getX(), building.minY(), p.getZ())) continue;
                BlockPos stand = CustomerVisits.standable(level, p);
                if (stand == null || !level.noCollision(e.getType().getSpawnAABB(stand.getX() + 0.5, stand.getY(), stand.getZ() + 0.5))) continue;
                e.teleportTo(stand.getX() + 0.5, stand.getY(), stand.getZ() + 0.5);
                break;
            }
        }
    }

    private static void clear(ServerLevel level, Site s, int height) {
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int x = s.corner.getX(); x < s.corner.getX() + s.width; x++) {
            for (int z = s.corner.getZ(); z < s.corner.getZ() + s.depth; z++) {
                int y = groundUnderTrees(level, x, z);
                BlockState top = level.getBlockState(p.set(x, y - 1, z));
                for (int up = s.corner.getY() + height; up >= Math.min(y, s.corner.getY()); up--) {
                    BlockState there = level.getBlockState(p.set(x, up, z));
                    if (there.isAir()) continue;
                    // What is left of a felled tree outside has to know, for its leaves to wither.
                    boolean tree = isLog(there) || isWildLeaf(there);
                    level.setBlock(p, Blocks.AIR.defaultBlockState(), tree ? Block.UPDATE_ALL
                            : Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
                }
                for (int up = y; up < s.corner.getY(); up++) {
                    level.setBlock(p.set(x, up, z), top, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
                }
            }
        }
    }
}
