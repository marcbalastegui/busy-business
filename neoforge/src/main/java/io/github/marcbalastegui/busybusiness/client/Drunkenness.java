package io.github.marcbalastegui.busybusiness.client;

import io.github.marcbalastegui.busybusiness.ModContent;
import io.github.marcbalastegui.busybusiness.network.LidsPayload;
import io.github.marcbalastegui.busybusiness.network.TumblePayload;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.Input;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Pose;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;

/**
 * Drunk, as the player feels it (DESIGN.md 6, paso 8; Marc, 21 Dec): the picture lags behind and is seen double, most
 * of all when the head turns; the camera sways; and the legs answer late and go off to one side. More, the drunker. And
 * (Marc, 28 Dec) running takes a while to get going, the eyelids weigh, and one ends up on the ground ({@code world.Tumbles}).
 */
public final class Drunkenness {
    private Drunkenness() {}

    private static final Sight SIGHT = new Sight("drunk");
    /** Where the legs are really going. */
    private static float forward, left;
    /** Ticks wanting to go forwards. */
    private static int going;

    /** Ticks left on the ground, and getting up; how far down, 0 to 1. */
    private static int down, rising;
    private static float flat, flatBefore;
    private static int side = 1;
    private static final int RISE = 24;

    /** The eyelids: ticks until they open, and how closed they are, 0 to 1. When they fall, the server says. */
    private static int lids;
    private static float closed, closedBefore, close;

    /** 0 sober, 1 to 4 drunk. */
    private static int level() {
        var player = Minecraft.getInstance().player;
        var drunk = player == null ? null : player.getEffect(ModContent.DRUNK);
        return drunk == null ? 0 : Math.min(4, drunk.getAmplifier() + 1);
    }

    /** As the player has set Minecraft's distortion effects, but never nothing. */
    private static float strength() {
        return 0.35f + 0.65f * Minecraft.getInstance().options.screenEffectScale().get().floatValue();
    }

    /** From the server: down for so many ticks; with none, on their feet again. */
    public static void tumble(TumblePayload p) {
        var player = Minecraft.getInstance().player;
        if (player == null) return;
        if (p.ticks() > 0) {
            down = p.ticks();
            side = player.getRandom().nextBoolean() ? 1 : -1;
            player.setSprinting(false);
            player.setForcedPose(Pose.SWIMMING);
        } else if (down > 0 || player.getForcedPose() != null) up(player);
    }

    /** From the server: they weigh. */
    public static void lids(LidsPayload p) {
        lids = p.ticks();
        close = p.closed() / 100f;
    }

    private static void up(LocalPlayer player) {
        down = 0;
        rising = RISE;
        player.setForcedPose(null);
    }

    public static void tick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.isPaused()) return;
        if (mc.player == null) {
            down = rising = lids = going = 0;
            flat = flatBefore = closed = closedBefore = 0;
            return;
        }
        // The server says when; this is only in case it never does.
        if (down > 0 && --down == 0) up(mc.player);
        if (rising > 0) rising--;
        flatBefore = flat;
        flat = down > 0 ? Math.min(1, flat + 0.2f) : Math.max(0, flat - 1f / RISE);
        closedBefore = closed;
        if (lids > 0) lids--;
        // They fall slowly and open with a start.
        float want = lids > 0 ? close : 0;
        closed += (want - closed) * (want > closed ? 0.1f : 0.3f);
    }

    public static void angles(ViewportEvent.ComputeCameraAngles event) {
        if (flat > 0 || flatBefore > 0) {
            float f = Mth.lerp((float) event.getPartialTick(), flatBefore, flat);
            f = f * f * (3 - 2 * f);
            event.setRoll(event.getRoll() + side * 62 * f * strength());
        }
        int drunk = level();
        if (drunk == 0) return;
        double t = (Minecraft.getInstance().player.tickCount + event.getPartialTick()) / 20.0;
        float sway = (1.5f + drunk * 1.8f) * strength();
        event.setRoll(event.getRoll() + (float) Math.sin(t * 1.3) * sway);
        event.setYaw(event.getYaw() + (float) Math.sin(t * 0.7) * sway * 0.6f);
        event.setPitch(event.getPitch() + (float) Math.cos(t * 0.9) * sway * 0.3f);
    }

    // ---------------------------------------------------------------- the legs

    /** Each tick, what the keys say becomes what the legs do: late, veering off, and on a little after letting go. */
    public static void walk(MovementInputUpdateEvent event) {
        int drunk = level();
        Input in = event.getInput();
        if (down > 0) {
            in.forwardImpulse = in.leftImpulse = 0;
            in.jumping = in.up = in.down = in.left = in.right = false;
            forward = left = going = 0;
            return;
        }
        if (rising > 0) {
            in.forwardImpulse *= 0.25f;
            in.leftImpulse *= 0.25f;
            in.jumping = false;
        }
        if (drunk == 0) {
            forward = left = going = 0;
            return;
        }
        going = in.forwardImpulse > 0 ? going + 1 : 0;
        double t = event.getEntity().tickCount / 20.0;
        // Two slow waves that never quite meet: a pull to one side for a second or two, then to the other.
        double wave = 0.65 * Math.sin(t * 1.1) + 0.45 * Math.sin(t * 2.3 + 1.7);
        double turn = Math.toRadians(16 + 12 * drunk) * wave;
        float f = in.forwardImpulse, l = in.leftImpulse;
        float size = Mth.sqrt(f * f + l * l);
        float wantF = (float) (f * Math.cos(turn) - l * Math.sin(turn));
        float wantL = (float) (f * Math.sin(turn) + l * Math.cos(turn));
        // Trying to walk straight, they are also carried sideways; standing still, only a little.
        wantL += (float) (wave * (size > 0.01f ? 0.10 : 0.03) * drunk);
        float answers = Math.max(0.06f, 0.24f - 0.045f * drunk);
        forward += (wantF - forward) * answers;
        left += (wantL - left) * answers;
        // Minecraft does not start a run under 0.8: at first, however much they want to, they only walk.
        in.forwardImpulse = Mth.clamp(forward, -1, going < 15 + 15 * drunk ? 0.79f : 1);
        in.leftImpulse = Mth.clamp(left, -1, 1);
    }

    // ---------------------------------------------------------------- the eyes

    /** Over the world and under the screen's own things. */
    public static void eyes(RenderGuiEvent.Pre event) {
        see();
        lids(event.getGuiGraphics(), Mth.lerp(event.getPartialTick().getGameTimeDeltaPartialTick(false), closedBefore, closed));
    }

    /** Asleep, nothing is seen, the chat neither (Marc, 29 Dec): the rest of the screen goes dark too. */
    public static void asleep(RenderGuiEvent.Post event) {
        dark(event.getGuiGraphics(), Mth.lerp(event.getPartialTick().getGameTimeDeltaPartialTick(false), closedBefore, closed));
    }

    /** An open chat is a screen, drawn after the rest. Not the pause. */
    public static void asleepOver(ScreenEvent.Render.Post event) {
        if (!event.getScreen().isPauseScreen()) dark(event.getGuiGraphics(), closed);
    }

    private static void dark(GuiGraphics g, float closed) {
        int a = darkness(closed);
        if (a <= 0) return;
        g.flush();
        g.fill(RenderType.guiOverlay(), 0, 0, g.guiWidth(), g.guiHeight(), a << 24);
        g.flush();
    }

    /** 0 to 255. Heavy eyelids never get this far: only those of whoever sleeps. */
    private static int darkness(float closed) { return (int) (255 * Mth.clamp((closed - 0.93f) / 0.05f, 0, 1)); }

    private static void see() {
        int drunk = level();
        if (drunk == 0) {
            SIGHT.forget();
            return;
        }
        double t = Util.getMillis() / 1000.0;
        // The trail stays the same time whatever the frame rate.
        float lag = (0.10f + 0.07f * drunk) * strength();
        float apart = (float) ((0.0015 + 0.0022 * drunk) * strength() * (0.7 + 0.3 * Math.sin(t * 0.8)));
        draw(lag, apart);
    }

    /** A slit is always left to see through, unless they are asleep. */
    private static void lids(GuiGraphics g, float closed) {
        if (closed < 0.01f) return;
        int w = g.guiWidth(), h = g.guiHeight(), step = 4;
        if (closed > 0.93f) g.fill(0, 0, w, h, darkness(closed) << 24);
        for (int x = 0; x < w; x += step) {
            float c = (x + step / 2f) / w * 2 - 1;
            // Curved, as seen from inside: they meet first at the corners.
            int cover = Math.round(h * 0.5f * closed * (0.86f + 0.24f * c * c)), soft = Math.round(h * 0.09f * Math.min(1, closed * 3));
            g.fill(x, 0, x + step, cover - soft, 0xFF000000);
            g.fillGradient(x, Math.max(0, cover - soft), x + step, cover + soft, 0xFF000000, 0);
            g.fill(x, h - cover + soft, x + step, h, 0xFF000000);
            g.fillGradient(x, h - cover - soft, x + step, Math.min(h, h - cover + soft), 0, 0xFF000000);
        }
    }

    /** Draws the picture before over this one. Returns whether it could. */
    static boolean draw(float lag, float apart) {
        return SIGHT.draw(chain -> {
            chain.setUniform("Keep", Math.min(0.96f, SIGHT.keep(lag)));
            chain.setUniform("Apart", apart);
        });
    }

    /** For the scenes of development. */
    static String report() {
        var p = Minecraft.getInstance().player;
        return String.format(java.util.Locale.ROOT, "Drunk: %d, down %d, rising %d, flat %.2f, lids %.2f, going %d, running %b, pose %s, at %.1f %.1f", level(), down, rising, flat, closed, going,
                p.isSprinting(), p.getPose(), p.getX(), p.getZ());
    }
}
