package io.github.marcbalastegui.busybusiness.client;

import io.github.marcbalastegui.busybusiness.ModContent;
import net.minecraft.client.Minecraft;
import net.neoforged.neoforge.client.event.ViewportEvent;

/** The camera sways while the player is drunk, more the drunker (DESIGN.md 6, paso 8). */
public final class DrunkCamera {
    private DrunkCamera() {}

    public static void angles(ViewportEvent.ComputeCameraAngles event) {
        var player = Minecraft.getInstance().player;
        if (player == null) return;
        var drunk = player.getEffect(ModContent.DRUNK);
        if (drunk == null) return;
        double t = (player.tickCount + event.getPartialTick()) / 20.0;
        float strength = 3f + drunk.getAmplifier() * 2.5f;
        event.setRoll(event.getRoll() + (float) Math.sin(t * 1.3) * strength);
        event.setYaw(event.getYaw() + (float) Math.sin(t * 0.7) * strength * 0.6f);
        event.setPitch(event.getPitch() + (float) Math.cos(t * 0.9) * strength * 0.3f);
    }
}
