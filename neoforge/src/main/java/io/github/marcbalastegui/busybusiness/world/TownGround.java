package io.github.marcbalastegui.busybusiness.world;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.IntBinaryOperator;

/**
 * A {@link TownLayout} standing somewhere in the world, turned, with the height of each of its blocks: every block is
 * level, at the height of its own ground, and the streets between them climb one step at a time.
 *
 * @param culture the kind of village it is by its biome, which says what it is built with ({@link TownPalette}); null if none
 * @param x      where the middle of the square is
 * @param z      the same
 * @param levels the height of the first air over the ground, block by block
 */
record TownGround(ResourceLocation id, TownLayout layout, String culture, int turn, int x, int z, int[] levels, List<Rect> rects) {
    private static final int PAVEMENT = 3;

    /** The ground of a block: its corner, its size, and how much pavement it has round it. */
    record Rect(int x, int z, int w, int d, int pad) {
        /** Blocks from here to its pavement, in a straight line on each axis; 0 or less inside. */
        int dx(int px) { return Math.max(x - pad - px, px - (x + w - 1 + pad)); }
        int dz(int pz) { return Math.max(z - pad - pz, pz - (z + d - 1 + pad)); }
        /** How many steps on foot. */
        int walk(int px, int pz) { return Math.max(0, dx(px)) + Math.max(0, dz(pz)); }
        /** Blocks outside its walls: 0 or less inside. */
        int outside(int px, int pz) { return Math.max(dx(px), dz(pz)) + pad; }
        /** Steps of street between the pavements of the two: how much one can stand over the other. */
        int apart(Rect o) {
            int gx = Math.max(x - o.x - o.w, o.x - x - w), gz = Math.max(z - o.z - o.d, o.z - z - d);
            return Math.max(0, Math.max(gx, gz) - pad - o.pad);
        }
    }

    /** The layout here, turned; its heights are still to be found. Null if a block of it is not known. */
    static TownGround at(ResourceLocation id, String culture, int turn, int x, int z) {
        TownLayout l = TownLayout.of(id);
        if (l == null || l.blocks().isEmpty()) return null;
        List<Rect> rects = new ArrayList<>();
        for (TownLayout.Spot s : l.blocks()) {
            TownLayout.Blk b = TownLayout.blk(s.name());
            if (b == null) return null;
            int w = b.width(s.turn()), d = b.depth(s.turn()), rx = s.x(), rz = s.z();
            for (int i = 0; i < turn; i++) { // a quarter turn takes x, z to -z, x
                int nx = -(rz + d - 1), nw = d;
                rz = rx;
                rx = nx;
                d = w;
                w = nw;
            }
            rects.add(new Rect(x + rx, z + rz, w, d, s.name().equals("fields") ? 0 : PAVEMENT));
        }
        return new TownGround(id, l, culture, turn, x, z, new int[rects.size()], List.copyOf(rects));
    }

    /** What the street map has here. */
    char cell(int px, int pz) {
        int a = px - x, b = pz - z;
        for (int i = 0; i < turn; i++) { // back a quarter turn
            int na = b;
            b = -a;
            a = na;
        }
        return layout.cell(a, b);
    }

    TownPalette palette() { return TownPalette.of(culture); }

    int blockTurn(int i) { return (layout.blocks().get(i).turn() + turn) & 3; }

    /** Blocks from here to the nearest wall; 0 or less inside a block. */
    int outside(int px, int pz) {
        int best = Integer.MAX_VALUE;
        for (Rect r : rects) best = Math.min(best, r.outside(px, pz));
        return best;
    }

    /**
     * The first air over the ground here: a block's own height in it and on its pavement, and between two of them,
     * half way between the highest and the lowest one can get to climbing a step at a time. So it never jumps two.
     */
    int height(int px, int pz) {
        int hi = Integer.MAX_VALUE, lo = Integer.MIN_VALUE;
        for (int i = 0; i < levels.length; i++) {
            int walk = rects.get(i).walk(px, pz);
            hi = Math.min(hi, levels[i] + walk);
            lo = Math.max(lo, levels[i] - walk);
        }
        return Math.floorDiv(hi + lo, 2);
    }

    /** How the ground here suits it: how much has to be dug or filled, on average; or infinite if it is no place for it. */
    double settle(IntBinaryOperator ground, int sea, double roughness) {
        int n = levels.length, wet = 0, all = 0, most = 0;
        double work = 0;
        int[][] samples = new int[n][];
        for (int i = 0; i < n; i++) {
            Rect r = rects.get(i);
            List<Integer> hs = new ArrayList<>();
            for (int a = Math.floorDiv(r.x + 7, 8) * 8; a < r.x + r.w; a += 8) {
                for (int b = Math.floorDiv(r.z + 7, 8) * 8; b < r.z + r.d; b += 8) hs.add(ground.applyAsInt(a, b));
            }
            if (hs.isEmpty()) hs.add(ground.applyAsInt(r.x + r.w / 2, r.z + r.d / 2));
            samples[i] = hs.stream().mapToInt(Integer::intValue).sorted().toArray();
            levels[i] = Math.max(sea + 1, samples[i][samples[i].length / 2]);
        }
        boolean moved = true;
        for (int t = 0; moved && t < 200; t++) { // neighbours too far apart meet half way
            moved = false;
            for (int i = 0; i < n; i++) {
                for (int j = 0; j < n; j++) {
                    int over = levels[i] - levels[j] - rects.get(i).apart(rects.get(j));
                    if (over <= 0) continue;
                    levels[i] -= over / 2;
                    levels[j] += over - over / 2;
                    moved = true;
                }
            }
        }
        if (moved) return Double.POSITIVE_INFINITY;
        for (int i = 0; i < n; i++) {
            for (int h : samples[i]) {
                all++;
                if (h <= sea) wet++;
                int off = Math.abs(h - levels[i]);
                work += off;
                most = Math.max(most, off);
            }
        }
        work /= all;
        return work > roughness || most > 4 * roughness || wet > all / 16 ? Double.POSITIVE_INFINITY : work;
    }

    /** Where a corner of a block's own frame ends up. */
    Town.Place place(int i, String design) {
        Rect r = rects.get(i);
        int q = blockTurn(i);
        return new Town.Place(new BlockPos(q == 1 || q == 2 ? r.x + r.w - 1 : r.x, levels[i], q == 2 || q == 3 ? r.z + r.d - 1 : r.z),
                net.minecraft.world.level.block.Rotation.values()[q], design);
    }

    /** What the village has to know of itself, or null if it has no bell. */
    TownPlan plan() {
        TownPlan out = new TownPlan();
        out.radius = layout.radius();
        out.culture = culture;
        out.pieces = new ArrayList<>();
        out.houses = new ArrayList<>();
        out.land = new ArrayList<>();
        for (int i = 0; i < levels.length; i++) {
            TownLayout.Blk b = TownLayout.blk(layout.blocks().get(i).name());
            Town.Place p = place(i, null);
            if (b.bell() != null) out.bell = ints(p.at(b.bell()[0], b.bell()[1], b.bell()[2]));
            for (String design : b.designs()) {
                TownPlan.Piece piece = new TownPlan.Piece();
                piece.design = design;
                piece.at = ints(p.origin());
                piece.turn = p.rotation().ordinal();
                out.pieces.add(piece);
            }
            for (int[] h : b.houses()) {
                int[] from = ints(p.at(h[0], h[1], h[2])), to = Arrays.copyOf(from, 6);
                System.arraycopy(ints(p.at(h[3], h[4], h[5])), 0, to, 3, 3);
                out.houses.add(to);
            }
            Rect r = rects.get(i);
            out.land.add(new int[]{r.x - PAVEMENT, r.z - PAVEMENT, r.x + r.w - 1 + PAVEMENT, r.z + r.d - 1 + PAVEMENT});
        }
        return out.bell == null ? null : out;
    }

    private static int[] ints(BlockPos p) { return new int[]{p.getX(), p.getY(), p.getZ()}; }
}
