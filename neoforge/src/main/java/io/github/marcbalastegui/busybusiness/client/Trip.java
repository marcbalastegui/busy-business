package io.github.marcbalastegui.busybusiness.client;

import io.github.marcbalastegui.busybusiness.ModContent;
import io.github.marcbalastegui.busybusiness.network.SeenPayload;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * What the dealer's substances do to the eyes (DESIGN.md 6, paso 8). Visions: everything purple. Paranoia: marks of
 * having been seen that are not true. How strong, as the player has set Minecraft's distortion effects. Euphoria, which
 * is a good deal more, is in {@link Euphoria}.
 */
public final class Trip {
    private Trip() {}

    /** Game time of the next false mark. */
    private static long nextFright = -1;

    private static float strength() { return Minecraft.getInstance().options.screenEffectScale().get().floatValue(); }

    private static double seconds(double partial) { return (Minecraft.getInstance().player.tickCount + partial) / 20.0; }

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
        Euphoria.veil(g, t, s);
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
}
