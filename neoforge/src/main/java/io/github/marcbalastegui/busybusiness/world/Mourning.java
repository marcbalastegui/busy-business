package io.github.marcbalastegui.busybusiness.world;

import io.github.marcbalastegui.busybusiness.BusyBusiness;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.npc.Villager;

/**
 * Nobody laughs a minute after a burial (Marc, 28 Dec): whoever was at it neither laughs nor dances for the rest of the
 * day, and those of the dead's name not the day after either. How long is a proposal. It is kept with the villager, so
 * that it outlives the game being closed.
 */
public final class Mourning {
    private Mourning() {}

    /** Dawns until it is over. */
    static final int GUEST = 1, FAMILY = 2;

    /** The first day they are themselves again. */
    private static final String UNTIL = BusyBusiness.MOD_ID + ":mourns_until";

    private static long today(Villager mc) { return Math.floorDiv(mc.level().getDayTime(), 24000L); }

    static void begin(ServerLevel level, Villager mc, int dawns) {
        long until = today(mc) + dawns;
        if (isMourning(mc) && mc.getPersistentData().getLong(UNTIL) >= until) return;
        mc.getPersistentData().putLong(UNTIL, until);
        if (Gestures.of(mc).filter(Mourning::isMerry).isPresent()) Gestures.stop(level, mc);
    }

    public static boolean isMourning(Villager mc) {
        if (!mc.getPersistentData().contains(UNTIL)) return false;
        long left = mc.getPersistentData().getLong(UNTIL) - today(mc);
        // Over; or somebody has put the clock back, and it would last for ever.
        if (left > 0 && left <= FAMILY) return true;
        mc.getPersistentData().remove(UNTIL);
        return false;
    }

    static boolean isMerry(Gesture gesture) { return gesture == Gesture.LAUGH || gesture == Gesture.DANCE; }
}
