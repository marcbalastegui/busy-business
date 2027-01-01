package io.github.marcbalastegui.busybusiness.world;

/** When each thing happens in what the fishermen do, in ticks from the start of the gesture: the server and the drawing go by the same. */
public final class Angling {
    private Angling() {}

    /** The cast: the rod is back, the float leaves it, and it falls in the water. */
    public static final int BACK = 12, RELEASE = 15, LANDS = 30, CAST = 34;
    /** The bite: the pull begins, the fish leaves the water, and it is in the hand. */
    public static final int STRIKE = 10, OUT = 38, HAND = 50, REEL = 64;
    /** Bent over the sack: the fish goes in. */
    public static final int PUTS = 15, STOW = 30;
    /** Over the cask: the sack is off the shoulder, mouth down; the first fish falls, and another every so often; and it is empty. */
    public static final int TIPS = 16, FALLS = 22, EACH = 9, FISH = 4, EMPTIED = 60, EMPTY = 76;
    /** How long the salt is rubbed in. */
    public static final int SALT = 130;
}
