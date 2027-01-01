package io.github.marcbalastegui.busybusiness.world;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Set;

/**
 * How the caravaneer finds the way when it is he who leads (Marc, 1 Jan): a stretch at a time, over the land that is
 * loaded, towards a place far away. Round the cliffs, the fences and the water if it is not much longer, and wide enough
 * for a camel. Minecraft's own path finder gives up long before such distances.
 */
final class Guide {
    private Guide() {}

    /** A step of it in blocks, how far it looks, how many steps it gives at a time, and how many places it tries at most. */
    private static final int STEP = 2, AHEAD = 56, GIVES = 20, TRIES = 2500;
    /** What things cost, in blocks of level ground: water, something beside them, where they have been, a drop, a cliff. */
    private static final double WATER = 6, TIGHT = 4, AGAIN = 10, DROP = 4, CLIFF = 50;
    private static final int TALLEST = 10, NOWHERE = Integer.MIN_VALUE;

    private record Node(int x, int y, int z, double cost, double sum, Node from) {
        long key() { return BlockPos.asLong(x, 0, z); }
    }

    /** The next steps from here, without the first; empty if there is no way on, or the land is not loaded yet. */
    static List<Vec3> ahead(ServerLevel level, Vec3 from, int toX, int toZ, List<Vec3> trail) {
        Set<Long> been = new HashSet<>();
        for (int i = 0; i < trail.size() - 10; i++) been.add(around(trail.get(i).x, trail.get(i).z));
        BlockPos at = BlockPos.containing(from.x, from.y + 0.1, from.z);
        PriorityQueue<Node> open = new PriorityQueue<>(Comparator.comparingDouble(Node::sum));
        Map<Long, Double> best = new HashMap<>();
        Set<Long> shut = new HashSet<>();
        Node start = new Node(at.getX(), at.getY(), at.getZ(), 0, left(at.getX(), at.getZ(), toX, toZ), null), nearest = null;
        open.add(start);
        while (!open.isEmpty() && shut.size() < TRIES) {
            Node n = open.poll();
            if (!shut.add(n.key())) continue;
            double gone = Math.hypot(n.x - start.x, n.z - start.z), left = left(n.x, n.z, toX, toZ);
            if (gone >= AHEAD || left < STEP * 2) return steps(n);
            if (gone >= 8 && (nearest == null || left < left(nearest.x, nearest.z, toX, toZ))) nearest = n;
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    if (dx == 0 && dz == 0) continue;
                    int x = n.x + dx * STEP, z = n.z + dz * STEP;
                    if (shut.contains(BlockPos.asLong(x, 0, z)) || !level.hasChunk(x >> 4, z >> 4)) continue;
                    int half = floor(level, n.x + dx, n.y, n.z + dz);
                    int y = half == NOWHERE ? NOWHERE : floor(level, x, half, z);
                    if (y == NOWHERE) continue;
                    double cost = n.cost + STEP * Math.hypot(dx, dz) + climb(half - n.y) + climb(y - half);
                    if (level.getFluidState(new BlockPos(x, y - 1, z)).is(FluidTags.WATER)) cost += WATER;
                    if (isTight(level, x, y, z)) cost += TIGHT;
                    if (been.contains(around(x, z))) cost += AGAIN;
                    long key = BlockPos.asLong(x, 0, z);
                    if (cost >= best.getOrDefault(key, Double.MAX_VALUE)) continue;
                    best.put(key, cost);
                    open.add(new Node(x, y, z, cost, cost + left(x, z, toX, toZ), n));
                }
            }
        }
        return nearest == null ? List.of() : steps(nearest);
    }

    private static double left(int x, int z, int toX, int toZ) { return Math.hypot(toX - x, toZ - z); }

    private static long around(double x, double z) { return BlockPos.asLong((int) Math.floor(x / 4), 0, (int) Math.floor(z / 4)); }

    private static double climb(int dy) { return dy > 1 || dy < -3 ? CLIFF + 8 * Math.abs(dy) : dy < -1 ? DROP : Math.abs(dy); }

    private static List<Vec3> steps(Node last) {
        LinkedList<Vec3> out = new LinkedList<>();
        for (Node n = last; n.from != null; n = n.from) out.addFirst(new Vec3(n.x + 0.5, n.y, n.z + 0.5));
        return new ArrayList<>(out.subList(0, Math.min(GIVES, out.size())));
    }

    /** Where they would stand in this column coming from this height: a step up, three down, or else on top of the cliff. */
    private static int floor(ServerLevel level, int x, int y, int z) {
        for (int up = 1; up >= -3; up--) if (stands(level, x, y + up, z)) return y + up;
        int top = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
        return Math.abs(top - y) <= TALLEST && stands(level, x, top, z) ? top : NOWHERE;
    }

    private static boolean stands(ServerLevel level, int x, int y, int z) {
        BlockPos p = new BlockPos(x, y, z), under = p.below();
        BlockState ground = level.getBlockState(under);
        if (ground.getFluidState().is(FluidTags.LAVA) || ground.is(Blocks.MAGMA_BLOCK) || ground.is(Blocks.CACTUS) || ground.is(Blocks.POWDER_SNOW)) return false;
        if (!ground.getFluidState().is(FluidTags.WATER)) {
            var shape = ground.getCollisionShape(level, under);
            double top = shape.isEmpty() ? 0 : shape.max(net.minecraft.core.Direction.Axis.Y);
            if (top < 0.5 || top > 1) return false; // nothing to stand on, or a fence
        }
        for (int i = 0; i < 3; i++) {
            BlockPos q = p.above(i);
            BlockState s = level.getBlockState(q);
            if (!s.getFluidState().isEmpty() || s.is(Blocks.FIRE)) return false;
            var shape = s.getCollisionShape(level, q);
            if (!shape.isEmpty() && (i > 0 || shape.max(net.minecraft.core.Direction.Axis.Y) > 0.5)) return false;
        }
        return true;
    }

    /** Something beside them, at the height of the load. */
    private static boolean isTight(ServerLevel level, int x, int y, int z) {
        for (var d : net.minecraft.core.Direction.Plane.HORIZONTAL) {
            BlockPos p = new BlockPos(x + d.getStepX(), y + 1, z + d.getStepZ());
            if (!level.getBlockState(p).getCollisionShape(level, p).isEmpty() || level.getFluidState(p.below(2)).is(FluidTags.LAVA)) return true;
        }
        return false;
    }
}
