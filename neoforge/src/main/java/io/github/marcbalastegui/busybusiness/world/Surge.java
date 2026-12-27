package io.github.marcbalastegui.busybusiness.world;

import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * The waves of a flood (Marc, 27 Dec): one after the other they cross the village the way the wind blows. They follow from the
 * time and the place alone, so what the player sees rise ({@code client.StormSky}) is what pushes whoever stands in it.
 */
public final class Surge {
    private Surge() {}

    /** The way of the wind, and of the waves. */
    public static final double WIND_X = 0.8, WIND_Z = 0.6;
    /** Blocks from one wave to the next, and ticks each takes to be where the last one was. */
    private static final double APART = 24, EVERY = 76;
    /** How high each level's are, in blocks; how hard the current pulls all the time, and a wave as it goes by. */
    private static final double[] HIGH = {0, 0.1, 0.75, 1.5}, CURRENT = {0, 0, 0.007, 0.014}, PUSH = {0, 0, 0.05, 0.1};

    /** The level of the waves now, as each side knows it: 0, none. */
    private static int server;
    public static int client;

    static void set(int level) { server = level; }

    /** How much of the wave is here now, 0 to 1: long and low between them, and steep as they come. */
    public static double crest(double x, double z, double time) {
        double turns = (x * WIND_X + z * WIND_Z) / APART - time / EVERY;
        double wave = Math.max(0, Math.sin(turns * Math.PI * 2));
        // One in three is bigger, and none is a straight line from end to end.
        double big = 0.8 + 0.2 * Math.cos(turns * Math.PI * 2 / 3), bend = 0.85 + 0.15 * Math.sin((x * WIND_Z - z * WIND_X) * 0.35);
        return wave * wave * wave * wave * big * bend;
    }

    /** How far over still water it is here now, in blocks. */
    public static double height(double x, double z, double time, int level) {
        double ripple = 0.018 * (Math.sin(x * 1.7 + time * 0.13) + Math.sin(z * 2.1 - time * 0.11) + 2);
        return HIGH[Mth.clamp(level, 0, 3)] * crest(x, z, time) + ripple;
    }

    /** Whoever and whatever is in the water is carried along. On the side that moves them. */
    public static void push(Level level, BlockPos at, Entity e) {
        int n = level.isClientSide ? client : server;
        if (n < 2 || n > 3 || !e.isControlledByLocalInstance() || !at.equals(e.blockPosition())) return;
        if (e instanceof Player p && (p.isSpectator() || p.getAbilities().flying) || Downpours.isHomeward(e.getUUID())) return;
        if (e instanceof IronGolem g && Refuge.isHomeward(g)) return;
        // The game slows down whatever is in water by a fifth each tick: this much each tick ends up as five times as fast.
        double much = (CURRENT[n] + PUSH[n] * crest(e.getX(), e.getZ(), level.getGameTime())) * (e instanceof IronGolem || e instanceof AbstractVillager ? 0.35 : 1);
        Vec3 d = e.getDeltaMovement();
        e.setDeltaMovement(d.x + WIND_X * much, d.y, d.z + WIND_Z * much);
    }
}
