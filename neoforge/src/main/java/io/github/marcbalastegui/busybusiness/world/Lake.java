package io.github.marcbalastegui.busybusiness.world;

import it.unimi.dsi.fastutil.ints.IntArrayList;
import net.minecraft.core.BlockPos;

import java.util.Arrays;

/**
 * How high the water of a flood may stand in each column round a village (Marc, 27 Dec: there was water on one terrace and
 * none on the next, and it ended a few steps away). It is one level sheet, that of the streets, over everything lower; only
 * towards its edge, and where the land falls away and it runs off, does it slope down, a third of a block each block.
 * Heights of the water are in thirds of a block. The figures are a proposal.
 */
final class Lake {
    /** How far from the bell it gets, more or less: the edge is no straight line. */
    static final int REACH = 112;
    private static final int WAVY = 8, DEEP = 64;
    private static final int UNKNOWN = Integer.MIN_VALUE, FREE = Integer.MAX_VALUE;

    final int date, street, low;
    private final int x0, z0, side;
    private final BlockPos bell;
    private final int[] ground, top;
    private boolean stale = true;

    /** @param low how much lower than the street the ground may be and still be covered */
    Lake(BlockPos bell, int date, int street, int low) {
        this.bell = bell;
        this.date = date;
        this.street = street;
        this.low = low;
        int r = REACH + WAVY + 2;
        x0 = bell.getX() - r;
        z0 = bell.getZ() - r;
        side = 2 * r + 1;
        ground = new int[side * side];
        top = new int[side * side];
        Arrays.fill(ground, UNKNOWN);
    }

    private int at(int x, int z) { return x < x0 || z < z0 || x >= x0 + side || z >= z0 + side ? -1 : (z - z0) * side + x - x0; }

    /** Where one stands in this column now. */
    void note(int x, int z, int y) {
        int i = at(x, z);
        if (i < 0 || ground[i] == y) return;
        ground[i] = y;
        stale = true;
    }

    /** Where one stands in this column, as last seen; or null. */
    Integer ground(int x, int z) {
        int i = at(x, z);
        return i < 0 || ground[i] == UNKNOWN ? null : ground[i];
    }

    boolean isInside(int x, int z) {
        double dx = x - bell.getX(), dz = z - bell.getZ();
        double edge = REACH + 4 * Math.sin(x * 0.11) + 4 * Math.cos(z * 0.09);
        return dx * dx + dz * dz < edge * edge;
    }

    /** The most the water may come to here, in thirds; the ground itself where there can be none. */
    int top(int x, int z) {
        solve();
        int i = at(x, z);
        return i < 0 ? Integer.MIN_VALUE : top[i];
    }

    /** From where it runs off, up and inwards. */
    private void solve() {
        if (!stale) return;
        stale = false;
        int lowest = (street - DEEP) * 3, most = street * 3 + 6;
        IntArrayList[] at = new IntArrayList[most - lowest + 1];
        Arrays.fill(top, FREE);
        for (int z = 0, i = 0; z < side; z++) {
            for (int x = 0; x < side; x++, i++) {
                int g = ground[i];
                if (g == UNKNOWN || g > street + 1 || isInside(x0 + x, z0 + z) && !isValley(x, z)) continue;
                top[i] = Math.max(g * 3, lowest);
                push(at, top[i] - lowest, i);
            }
        }
        int[] ways = {1, -1, side, -side};
        for (int h = 0; h < at.length; h++) {
            for (int k = 0; at[h] != null && k < at[h].size(); k++) {
                int i = at[h].getInt(k), x = i % side;
                if (top[i] != h + lowest) continue;
                for (int way : ways) {
                    int j = i + way;
                    if (j < 0 || j >= top.length || way == 1 && x == side - 1 || way == -1 && x == 0) continue;
                    int g = ground[j];
                    if (g == UNKNOWN || g > street + 1) continue;
                    int up = Math.max(top[i] + 1, g * 3 + 1);
                    if (up >= top[j] || up > most) continue;
                    top[j] = up;
                    push(at, up - lowest, j);
                }
            }
        }
    }

    private static void push(IntArrayList[] at, int h, int i) {
        if (at[h] == null) at[h] = new IntArrayList();
        at[h].add(i);
    }

    /** Whether the land is too low here to fill, and it is no mere shaft. */
    private boolean isValley(int x, int z) {
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if (x + dx < 0 || z + dz < 0 || x + dx >= side || z + dz >= side) continue;
                int g = ground[(z + dz) * side + x + dx];
                if (g != UNKNOWN && g >= street - low) return false;
            }
        }
        return true;
    }
}
