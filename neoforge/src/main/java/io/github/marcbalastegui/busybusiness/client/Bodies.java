package io.github.marcbalastegui.busybusiness.client;

import net.minecraft.world.entity.npc.Villager;

import java.util.UUID;

/**
 * How the villagers are built (Marc, 26 Dec): some fat, some short, some tall. As with {@link SkinTones}, each has always the
 * same body, from who they are, so nothing is saved nor sent; and it is only how they are drawn: they all still take up
 * the same and go through the same doors. The figures are a proposal.
 */
public enum Bodies {
    //       of 100  size   width  depth  head   legs   belly
    USUAL(   30,     1,     1,     1,     1,     1,     0),
    FAT(     14,     1,     1.34f, 1.3f,  1.04f, 1.2f,  1.3f),
    SHORT(   16,     0.86f, 1,     1,     1.07f, 1,     0),
    TALL(    15,     1.07f, 0.86f, 0.86f, 0.94f, 0.88f, 0),
    BROAD(   11,     1.05f, 1.22f, 1.1f,  0.97f, 1.1f,  0),
    ROUND(   14,     0.87f, 1.26f, 1.24f, 1.1f,  1.16f, 1.2f),
    /** The teenagers, all of them, until they have grown into the one that is theirs. */
    TEEN(    0,      0.8f,  0.84f, 0.84f, 1.08f, 0.88f, 0);

    private final int share;
    /** The whole of them, from the feet; and of that, their body and arms, their head and their legs. */
    final float size, width, depth, head, legs;
    /** How much the belly sticks out, or 0 without one. */
    final float belly;

    Bodies(int share, float size, float width, float depth, float head, float legs, float belly) {
        this.share = share;
        this.size = size;
        this.width = width;
        this.depth = depth;
        this.head = head;
        this.legs = legs;
        this.belly = belly;
    }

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
