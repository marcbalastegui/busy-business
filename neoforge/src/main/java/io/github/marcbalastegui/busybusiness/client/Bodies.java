package io.github.marcbalastegui.busybusiness.client;

import net.minecraft.world.entity.npc.Villager;

import java.util.UUID;

/**
 * How the villagers are built (Marc, 26 Dec): some fat, some short, some tall. As with {@link SkinTones}, each has always the
 * same body, from who they are, so nothing is saved nor sent; and it is only how they are drawn: they all still take up
 * the same and go through the same doors. Each has a model of its own, and {@link Tailor} cuts the skin and the clothes to
 * it, so that no pixel is stretched. The trunk is one box, as in any creature of Minecraft: the fat are wide, and nothing is
 * stuck on them (Marc, 31 Dec). The figures are a proposal.
 */
public enum Bodies {
    //     of 100 taller width depth leg arm fat
    USUAL( 30,    0,     8,    6,    4,  4,  false),
    FAT(   14,    0,     13,   10,   5,  5,  true),
    SHORT( 16,    -4,    9,    6,    4,  4,  false),
    TALL(  15,    3,     7,    5,    3,  3,  false),
    BROAD( 11,    1,     11,   7,    5,  5,  false),
    ROUND( 14,    -4,    11,   9,    5,  4,  true),
    /** The teenagers, all of them, until they have grown into the one that is theirs. */
    TEEN(  0,     -5,    7,    5,    3,  3,  false);

    private final int share;
    /**
     * How many pixels taller, all of them in the legs and the coat. Nobody is made bigger or smaller as a whole: every pixel
     * in the game is of one size (Marc, 31 Dec).
     */
    final int taller;
    /** In pixels: the trunk, across and from front to back, and how thick each leg and each arm is. */
    final int width, depth, leg, arm;
    final boolean fat;

    Bodies(int share, int taller, int width, int depth, int leg, int arm, boolean fat) {
        this.share = share;
        this.taller = taller;
        this.width = width;
        this.depth = depth;
        this.leg = leg;
        this.arm = arm;
        this.fat = fat;
    }

    /**
     * How far down the trunk is moved, in pixels. The coat is half a pixel bigger all round, and on those wider than the head
     * it stood up on each side of the face (Marc, 26 Dec).
     */
    float down() { return width > 9 ? 0.51f : 0; }

    /** Where the arms come out, in pixels from the middle. */
    float shoulder() { return width / 2f + 1; }

    /** How far the coat comes out at the belt, in pixels from the middle. */
    float front() { return depth / 2f + 0.5f; }

    /** How far forward the folded arms are of those of a villager of Minecraft. */
    float forth() { return (depth - 6) / 2f; }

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
