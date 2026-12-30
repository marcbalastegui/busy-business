package io.github.marcbalastegui.busybusiness.core.saloon;

import java.util.UUID;

/** What gives a neighbour away when they bluff. Each has theirs for life, so it is learnt by playing with the same ones. */
public enum Tell {
    /** Looks at the door; scratches the back of the head; takes a sip; drums on the table with the fingers. */
    DOOR, SCRATCH, SIP, DRUM;

    public static Tell of(UUID who) {
        long mixed = (who.getMostSignificantBits() ^ who.getLeastSignificantBits()) * 0x9E3779B97F4A7C15L;
        return values()[(int) (mixed >>> 62)];
    }
}
