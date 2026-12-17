package io.github.marcbalastegui.busybusiness.core.region;

/**
 * Knobs of the region (DESIGN.md 6, "Entre aldeas"). Distances and the number of neighbours are Marc's (17 Dec); the
 * rest are Claude's PLACEHOLDERS, to be balanced with the simulator.
 *
 * @param neighbourBlocks two villages are neighbours within this distance (Marc: 1,500)
 * @param maxNeighbours   at most this many neighbours each, the nearest (Marc: 4)
 * @param farShare        share of the usual food from far away that still comes to a village with neighbours
 * @param surplusShare    share of the food a village has left over that its neighbours can buy
 * @param rumourShare     share of a change in the player's fame that reaches the neighbours (Marc: half)
 * @param rumourMin       smaller changes wait until they add up to this
 * @param blocksPerDay    how far travellers, carts and news go in a day
 */
public record RegionTuning(double neighbourBlocks, int maxNeighbours, double farShare, double surplusShare,
                           double rumourShare, double rumourMin, double blocksPerDay) {
    public static RegionTuning defaults() { return new RegionTuning(1500, 4, 0.75, 1.0, 0.5, 0.5, 500); }
}
