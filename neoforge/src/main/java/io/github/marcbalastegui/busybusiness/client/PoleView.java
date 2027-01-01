package io.github.marcbalastegui.busybusiness.client;

import io.github.marcbalastegui.busybusiness.core.tribe.Climb;
import io.github.marcbalastegui.busybusiness.core.tribe.PoleTuning;
import io.github.marcbalastegui.busybusiness.world.PoleGrip;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;

/**
 * The greasy pole as it is seen ({@link PoleGrip}): how whoever climbs it moves, and for the player who does, what grip
 * they have left, how high they are, and the moment their hands begin to go.
 */
public final class PoleView {
    private PoleView() {}

    private static final int EDGE = 0xE02E1D10, WOOD = 0xE06B4A2B, GOLD = 0xFFFFC83D, SPENT = 0xFF3A2A1C, PALE = 0xFFF2E3BD, RED = 0xFFFF6B52;
    /** Below this, better to rest. */
    private static final float LOW = 0.2f;
    private static final double HIGH = PoleTuning.defaults().height();

    /** The turn of the right arm, the left one, the right leg and the left one, about X. */
    public static float[] limbs(Entity who, float part) {
        Climb.Now now = who.getVehicle() instanceof PoleGrip g ? g.now() : Climb.Now.HOLDING;
        float t = who.tickCount + part;
        float[] to = limbs(now, t), last = LIMBS.get(who);
        // From pulling to holding and to slipping in a few ticks: they jumped from one to the other (Marc, 1 Jan).
        if (last != null && t >= last[4] && t - last[4] < 20) {
            float k = 1 - (float) Math.exp(-(t - last[4]) * 0.5f);
            for (int i = 0; i < 4; i++) to[i] = Mth.lerp(k, last[i], to[i]);
        }
        LIMBS.put(who, new float[] {to[0], to[1], to[2], to[3], t});
        return to;
    }

    /** How those of each climber were, and when. */
    private static final java.util.Map<Entity, float[]> LIMBS = new java.util.WeakHashMap<>();

    private static float[] limbs(Climb.Now now, float t) {
        return switch (now) {
            // Hand over hand, and the knees behind.
            case PULLING -> {
                float s = Mth.sin(t * 0.45f);
                yield new float[] {-2.35f - 0.45f * s, -2.35f + 0.45f * s, -0.55f + 0.35f * s, -0.55f - 0.35f * s};
            }
            case HOLDING -> {
                float s = 0.04f * Mth.sin(t * 0.25f);
                yield new float[] {-2.0f + s, -1.8f - s, -0.75f, -0.55f};
            }
            case SLIPPING, FELL -> {
                float s = 0.12f * Mth.sin(t * 1.1f);
                yield new float[] {-2.8f + s, -2.8f - s, -0.3f - s, -0.3f + s};
            }
            // One hand on it and the other in the air.
            case TOP -> new float[] {-3.0f + 0.25f * Mth.sin(t * 0.6f), -2.2f, -0.7f, -0.5f};
        };
    }

    public static void render(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui || !(mc.player.getVehicle() instanceof PoleGrip grip)) return;
        int half = 80, x = g.guiWidth() / 2, y = g.guiHeight() - 88; // over what the game says of getting off
        Climb.Now now = grip.now();
        boolean warned = grip.isWarned(), low = grip.grip() < LOW;
        // It shakes with the hands.
        if (warned) x += (mc.player.tickCount & 1) == 0 ? 1 : -1;
        g.fill(x - half - 2, y - 6, x + half + 2, y + 6, warned ? RED : EDGE);
        g.fill(x - half, y - 4, x + half, y + 4, WOOD);
        // What is tired for good, in this climb.
        g.fill(x - half + Math.round(2 * half * Mth.clamp(grip.mostGrip(), 0, 1)), y - 4, x + half, y + 4, SPENT);
        g.fill(x - half, y - 4, x - half + Math.round(2 * half * Mth.clamp(grip.grip(), 0, 1)), y + 4, low ? RED : GOLD);
        Component key = mc.options.keyUp.getTranslatedKeyMessage();
        Component say = now == Climb.Now.TOP ? Component.translatable("busybusiness.pole.arrived")
                : now == Climb.Now.SLIPPING ? Component.translatable("busybusiness.pole.slips")
                : warned ? Component.translatable("busybusiness.pole.warned", key)
                : low ? Component.translatable("busybusiness.pole.tired", key)
                : Component.translatable("busybusiness.pole.pull", key);
        g.drawCenteredString(mc.font, say, g.guiWidth() / 2, y - 32, warned || now == Climb.Now.SLIPPING ? RED : PALE);
        g.drawCenteredString(mc.font, Component.translatable("busybusiness.pole.height", (int) grip.height(), (int) HIGH), g.guiWidth() / 2, y - 18, PALE);
    }
}
