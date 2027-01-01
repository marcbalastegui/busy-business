package io.github.marcbalastegui.busybusiness.world;

/**
 * What a villager can do with their arms (DESIGN.md 6, "VIDA"). Only for the eyes: nothing in the village depends on it.
 */
public enum Gesture {
    WAVE(40), POINT(50), LAUGH(50), SHRUG(30), DRINK(60), SWEEP(120), HAMMER(96), PRAY(100), DANCE(100), CARRY(100),
    WORK(100), TALK(60), GIVE(40), HOLD(100),
    TOAST(56), THROW(26), LUTE(100), ARM(100),
    /** On the ground: on their back, and face down. */
    LIE(100), SLUMP(100),
    /** Carrying something with somebody, and walking backwards. */
    BEAR(100),
    /** From the dish to the mouth. */
    EAT(60),
    /** The beerman: a bottle comes down on somebody; and he cleans one with the cloth from his neck. */
    SMASH(32), WIPE(140),
    /** Both fists in the dough; and the long shovel, or the tongs, into the oven and out. */
    KNEAD(100), PEEL(80),
    /** What gives them away at cards: a hand to the back of the head, and the fingers on the table. */
    SCRATCH(40), DRUM(40),
    /** The farrier, on one knee at a hoof. */
    SHOE(64),
    /** Up a pole, hand over hand. */
    CLIMB(60),
    /** The rod out over the water. */
    FISH(100),
    /** The rest of a fisherman's work: throws the line, pulls in what bit, puts it in the sack by him, and empties that in a cask. */
    CAST(Angling.CAST), REEL(Angling.REEL), STOW(Angling.STOW), EMPTY(Angling.EMPTY),
    /** Out in a storm: an arm over the eyes and the other before them, feeling the way. */
    COVER(40),
    /** Pulling somebody along by the hand, the lantern in the other. */
    TOW(40);

    /** How long it lasts when nobody says otherwise, in ticks. */
    public final int ticks;

    Gesture(int ticks) { this.ticks = ticks; }

    public String id() { return name().toLowerCase(java.util.Locale.ROOT); }
}
