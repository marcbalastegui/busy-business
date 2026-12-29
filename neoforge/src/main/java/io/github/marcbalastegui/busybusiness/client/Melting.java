package io.github.marcbalastegui.busybusiness.client;

import io.github.marcbalastegui.busybusiness.mixin.PostChainAccessor;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import org.joml.Matrix4f;

/**
 * How the world itself looks with {@link Visions} (Marc, 29 Dec: more than things that appear, the very way of seeing). What
 * people tell of it: surfaces breathe and flow, their drawing is repeated in mirrors, colours come alive and run, there are
 * lattices, cobwebs, spirals and tunnels, halos, and a wake behind what moves. It is drawn on the walls and the ground,
 * not on the screen. All of it is slow, with nothing that flashes; how strong, as Minecraft's distortion effects are set.
 */
public final class Melting {
    private Melting() {}

    private static final Sight WORLD = new Sight("visions"), TRAILS = new Sight("trails");
    /** After so many blocks the drawings start again. */
    private static final double AGAIN = 960;
    private static float trip, before;
    private static long lastFrame;

    /** Each tick: how far on it has to be, from 0 to 1. It gets there little by little. */
    static void tick(float wanted, boolean atOnce) {
        before = trip;
        trip = trip < wanted ? Math.min(wanted, trip + 0.008f) : Math.max(wanted, trip - (atOnce ? 0.06f : 0.015f));
        if (trip == 0) TRAILS.forget();
    }

    static void clear() { trip = before = 0; }

    static float trip() { return trip; }

    static boolean isBroken() { return WORLD.isBroken(); }

    private static float strength(float partial) {
        return Mth.lerp(partial, before, trip) * (0.4f + 0.6f * Minecraft.getInstance().options.screenEffectScale().get().floatValue());
    }

    private static float clock() { return Util.getMillis() % 3_600_000 / 1000f; }

    /** The world, before one's own hand is drawn: then it is still known how far away everything is. */
    public static void world(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_LEVEL || trip <= 0) return;
        float now = strength(event.getPartialTick().getGameTimeDeltaPartialTick(false));
        Matrix4f ahead = new Matrix4f(event.getProjectionMatrix()).mul(event.getModelViewMatrix()), back = new Matrix4f(ahead).invert();
        Vec3 eye = event.getCamera().getPosition();
        WORLD.draw(chain -> {
            for (var pass : ((PostChainAccessor) chain).busybusiness$passes()) {
                var effect = pass.getEffect();
                effect.safeGetUniform("Ahead").set(ahead);
                effect.safeGetUniform("Back").set(back);
                effect.safeGetUniform("Eye").set((float) Mth.positiveModulo(eye.x, AGAIN), (float) eye.y, (float) Mth.positiveModulo(eye.z, AGAIN));
                effect.safeGetUniform("Clock").set(clock());
                effect.safeGetUniform("Trip").set(now);
            }
        });
    }

    /** The wake of what moves, over everything but the screen's own things. */
    public static void trails(RenderGuiEvent.Pre event) {
        if (trip <= 0) return;
        float now = strength(event.getPartialTick().getGameTimeDeltaPartialTick(false));
        long at = Util.getMillis();
        float since = Math.min(0.1f, (at - lastFrame) / 1000f);
        lastFrame = at;
        TRAILS.draw(chain -> {
            chain.setUniform("Keep", Math.min(0.95f, TRAILS.keep(0.02f + 0.11f * now)));
            chain.setUniform("Pull", 0.03f * now * since);
            chain.setUniform("Split", 0.007f * now);
        });
    }

    /** One sways a little, and things come and go. */
    public static void angles(ViewportEvent.ComputeCameraAngles event) {
        if (trip <= 0) return;
        event.setRoll(event.getRoll() + 5 * strength((float) event.getPartialTick()) * Mth.sin(clock() * 0.55f));
    }

    public static void fov(ViewportEvent.ComputeFov event) {
        if (trip <= 0) return;
        event.setFOV(event.getFOV() * (1 + 0.13 * strength((float) event.getPartialTick()) * Mth.sin(clock() * 0.8f)));
    }
}
