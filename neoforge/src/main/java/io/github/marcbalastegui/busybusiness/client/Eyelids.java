package io.github.marcbalastegui.busybusiness.client;

import io.github.marcbalastegui.busybusiness.network.KnockedOutPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;

/**
 * Knocked out by the beerman (Marc, 28 Dec): the eyes close on the tavern, and open, blinking once, beside the bed.
 * Meanwhile neither the legs nor the hands answer. Counted here and not in the world's time, which another dimension changes.
 */
public final class Eyelids {
    private Eyelids() {}

    /** How long they take to open, in ticks, with the blink in between. */
    private static final int OPENS = 40;

    private static int shut, out, ticks = -1;

    public static void show(KnockedOutPayload p) {
        shut = Math.max(1, p.shut());
        out = p.out();
        ticks = 0;
    }

    public static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.getConnection() == null) ticks = -1;
        if (ticks < 0 || mc.isPaused()) return;
        if (++ticks > out + OPENS) ticks = -1;
    }

    /** 0 open, 1 shut. */
    private static float closed(float t) {
        if (t < shut) {
            // They fall, fight it once, and fall for good.
            float x = t / shut * 1.25f;
            return x < 0.5f ? 1.4f * x : x < 0.7f ? 0.7f - 1.5f * (x - 0.5f) : Math.min(1, 0.4f + 1.1f * (x - 0.7f) / 0.5f);
        }
        if (t < out) return 1;
        float x = (t - out) / OPENS;
        return x < 0.3f ? 1 - x : x < 0.45f ? Math.min(1, 0.7f + 2 * (x - 0.3f)) : Mth.clamp(1 - (x - 0.45f) / 0.5f, 0, 1);
    }

    private static boolean isOut() { return ticks >= 0 && ticks < out; }

    public static void render(RenderGuiEvent.Post event) { draw(event.getGuiGraphics(), event.getPartialTick().getGameTimeDeltaPartialTick(true)); }

    /** An open chat is a screen, and is drawn after the rest: it was seen through the lids (Marc, 29 Dec). Not the pause. */
    public static void renderOver(ScreenEvent.Render.Post event) {
        if (!event.getScreen().isPauseScreen()) draw(event.getGuiGraphics(), 0);
    }

    /** Over everything on the screen, however near each thing says it is: that is what the overlay's kind of drawing is for. */
    private static void draw(GuiGraphics g, float part) {
        if (ticks < 0) return;
        int w = g.guiWidth(), h = g.guiHeight();
        float c = closed(ticks + part);
        int lid = Math.round(c * h / 2f), soft = Math.max(8, h / 10);
        if (lid <= 0) return;
        var over = RenderType.guiOverlay();
        g.flush();
        if (c >= 0.999f) g.fill(over, 0, 0, w, h, 0xFF000000);
        else {
            g.fill(over, 0, 0, w, lid, 0xFF000000);
            g.fill(over, 0, h - lid, w, h, 0xFF000000);
            g.fillGradient(over, 0, lid, w, lid + soft, 0xFF000000, 0, 0);
            g.fillGradient(over, 0, h - lid - soft, w, h - lid, 0, 0xFF000000, 0);
        }
        g.flush();
    }

    public static void walk(MovementInputUpdateEvent event) {
        if (!isOut()) return;
        var in = event.getInput();
        in.forwardImpulse = in.leftImpulse = 0;
        in.jumping = in.shiftKeyDown = false;
    }

    public static void onClick(InputEvent.InteractionKeyMappingTriggered event) {
        if (!isOut()) return;
        event.setCanceled(true);
        event.setSwingHand(false);
    }
}
