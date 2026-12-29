package io.github.marcbalastegui.busybusiness.core.tribe;

/**
 * Knobs of the barter of the tribe. That there are no emeralds in it is Marc's (T2), and that trust takes the place of
 * papers is in the design; THE FIGURES ARE PLACEHOLDERS, balanced with {@code Simulator tribe}.
 *
 * @param stranger   what they give for what they get, in worth, to somebody they do not know...
 * @param friend     ...and to somebody they trust fully; in between, in proportion
 * @param boredFloor what a thing they are sick of counts for, over its worth, just before they want no more of it
 * @param storeWeeks they keep up to so many weeks of what they make: past that, they make no more
 * @param trustEach  trust, from 0 to 100, for each emerald's worth the player brings...
 * @param trustADay  ...up to so much a day: it is not bought in one go
 * @param forgets    trust that goes each day
 */
public record TribeTuning(double stranger, double friend, double boredFloor, double storeWeeks, double trustEach, double trustADay, double forgets) {
    /** Trust goes from 0 to this. */
    public static final double FULL_TRUST = 100;

    public TribeTuning {
        if (stranger <= 0 || friend < stranger) throw new IllegalArgumentException("stranger " + stranger + ", friend " + friend);
        if (boredFloor < 0 || boredFloor > 1) throw new IllegalArgumentException("boredFloor: " + boredFloor);
        if (storeWeeks <= 0) throw new IllegalArgumentException("storeWeeks: " + storeWeeks);
        if (trustEach < 0 || trustADay < 0 || forgets < 0) throw new IllegalArgumentException("trust: " + trustEach + ", " + trustADay + ", " + forgets);
    }

    public static TribeTuning defaults() { return new TribeTuning(1.1, 1.5, 0.5, 1.5, 0.8, 8, 0.25); }

    public TribeTuning withFriend(double f) { return new TribeTuning(Math.min(stranger, f), f, boredFloor, storeWeeks, trustEach, trustADay, forgets); }
}
