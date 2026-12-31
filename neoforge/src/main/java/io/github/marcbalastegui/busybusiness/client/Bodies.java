package io.github.marcbalastegui.busybusiness.client;

import net.minecraft.world.entity.npc.Villager;

import java.util.UUID;

/**
 * How the villagers are built (Marc, 26 Dec): some fat, some short, some tall. As with {@link SkinTones}, each has always the
 * same body, from who they are, so nothing is saved nor sent; and it is only how they are drawn: they all still take up
 * the same and go through the same doors. Each has a model of its own, and {@link Tailor} cuts the skin and the clothes to
 * it, so that no pixel is stretched. The figures are a proposal.
 */
public enum Bodies {
    //     of 100 size   width depth leg arm  belly                        chest
    USUAL( 30,    1,     8,    6,    4,  4,   new int[0][],                false),
    FAT(   14,    1,     12,   8,    5,  5,   new int[][]{{10, 5, 9}, {8, 7, 6}}, false),
    SHORT( 16,    0.86f, 9,    6,    4,  4,   new int[0][],                false),
    TALL(  15,    1.08f, 7,    5,    3,  3,   new int[0][],                false),
    BROAD( 11,    1.04f, 11,   7,    5,  5,   new int[][]{{9, 2, 4}},      true),
    ROUND( 14,    0.87f, 11,   8,    5,  4,   new int[][]{{9, 5, 8}, {7, 6, 5}}, false),
    /** The teenagers, all of them, until they have grown into the one that is theirs. */
    TEEN(  0,     0.8f,  7,    5,    3,  3,   new int[0][],                false);

    private final int share;
    /** The whole of them, from the feet. */
    final float size;
    /** In pixels: the trunk, across and from front to back, and how thick each leg and each arm is. */
    final int width, depth, leg, arm;
    /** What sticks out in front, a pixel each over the one before: how wide, from what height down, and how high. */
    final int[][] front;
    /** Whether that is a chest and not a belly. */
    final boolean chest;

    Bodies(int share, float size, int width, int depth, int leg, int arm, int[][] front, boolean chest) {
        this.share = share;
        this.size = size;
        this.width = width;
        this.depth = depth;
        this.leg = leg;
        this.arm = arm;
        this.front = front;
        this.chest = chest;
    }

    boolean hasBelly() { return front.length > 0 && !chest; }

    /**
     * How many rows the shoulders come below the neck. Straight across, those wider than the head had a corner standing up
     * on each side of the face (Marc, 26 Dec).
     */
    int slope() { return width > 9 ? 2 : 0; }

    /** Where the arms come out, in pixels from the middle. */
    float shoulder() { return width / 2f + 1; }

    /** How far the coat comes out at the belt, in pixels from the middle. */
    float front() { return depth / 2f + 0.5f + (hasBelly() ? front.length + 0.4f : 0); }

    /** How far forward the folded arms are of those of a villager of Minecraft. */
    float forth() { return (depth - 6) / 2f + (front.length > 0 ? 1 : 0); }

    /** Children are all alike until they grow; and the good pillager is not a villager to look at. */
    static Bodies of(Villager villager) {
        return villager.isBaby() || GuardianRenderers.own(villager) != null ? USUAL
                : ElderLayer.isTeen(villager.getId()) ? TEEN : of(villager.getUUID());
    }

    static Bodies of(UUID who) {
        long mixed = (who.getMostSignificantBits() ^ who.getLeastSignificantBits()) * 0xC2B2AE3D27D4EB4FL;
        int n = (int) Long.remainderUnsigned(mixed >>> 24, 100);
        for (Bodies b : values()) if ((n -= b.share) < 0) return b;
        return USUAL;
    }
}
