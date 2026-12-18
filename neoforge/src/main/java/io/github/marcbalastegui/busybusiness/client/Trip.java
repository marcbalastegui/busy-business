package io.github.marcbalastegui.busybusiness.client;

import io.github.marcbalastegui.busybusiness.ModContent;
import io.github.marcbalastegui.busybusiness.network.SeenPayload;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ViewportEvent;

import java.util.List;

/**
 * What the dealer's substances do to the eyes (DESIGN.md 6, paso 8). Visions: everything purple. Euphoria (Marc):
 * colours, everything bigger, and as if one were about to fall all the time. Paranoia: marks of having been seen that
 * are not true. How strong, as the player has set Minecraft's distortion effects.
 */
public final class Trip {
    private Trip() {}

    /** Game time of the next false mark. */
    private static long nextFright = -1;

    private static float strength() { return Minecraft.getInstance().options.screenEffectScale().get().floatValue(); }

    private static double seconds(double partial) { return (Minecraft.getInstance().player.tickCount + partial) / 20.0; }

    private static boolean euphoric() {
        var player = Minecraft.getInstance().player;
        return player != null && player.hasEffect(ModContent.EUPHORIA);
    }

    public static void angles(ViewportEvent.ComputeCameraAngles event) {
        if (!euphoric()) return;
        double t = seconds(event.getPartialTick());
        float s = strength();
        // A slow lean that goes a little further than it should, and comes back.
        event.setRoll(event.getRoll() + (float) (Math.sin(t * 0.8) * 7 + Math.sin(t * 2.3) * 2) * s);
        event.setPitch(event.getPitch() + (float) (Math.sin(t * 0.55) * 4) * s);
    }

    public static void fov(ViewportEvent.ComputeFov event) {
        if (!euphoric()) return;
        double t = seconds(event.getPartialTick());
        event.setFOV(event.getFOV() * (1 - (0.2 + 0.08 * Math.sin(t * 1.1)) * strength()));
    }

    public static void render(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) return;
        double t = seconds(delta.getGameTimeDeltaPartialTick(false));
        // Never clear altogether: what one takes has to be noticed even with the effects off.
        float s = 0.4f + 0.6f * strength();
        if (mc.player.hasEffect(ModContent.VISIONS)) {
            int alpha = (int) ((70 + 25 * Math.sin(t * 0.9)) * s);
            g.fill(0, 0, g.guiWidth(), g.guiHeight(), alpha << 24 | 0x7A2FC0);
        }
        if (euphoric()) {
            int alpha = (int) (60 * s);
            g.fillGradient(0, 0, g.guiWidth(), g.guiHeight(), alpha << 24 | hue(t * 0.07), alpha << 24 | hue(t * 0.07 + 0.4));
        }
        if (!mc.player.hasEffect(ModContent.PARANOIA)) {
            nextFright = -1;
            return;
        }
        long now = mc.level.getGameTime();
        var random = mc.player.getRandom();
        if (nextFright < 0 || nextFright > now + 400) nextFright = now + 60 + random.nextInt(100);
        if (now < nextFright) return;
        nextFright = now + 120 + random.nextInt(160);
        double angle = random.nextDouble() * Math.PI * 2;
        Vec3 from = mc.player.getEyePosition().add(Math.cos(angle) * 10, 0, Math.sin(angle) * 10);
        CrimeMark.seen(new SeenPayload(List.of(from)));
    }

    private static int hue(double h) { return Mth.hsvToRgb((float) Mth.frac(h), 0.9f, 1f) & 0xFFFFFF; }
}
