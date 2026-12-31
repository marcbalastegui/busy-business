package io.github.marcbalastegui.busybusiness.client;

import io.github.marcbalastegui.busybusiness.ModContent;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.resources.sounds.TickableSoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.neoforged.neoforge.client.event.CalculatePlayerTurnEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.client.event.sound.PlaySoundEvent;

/**
 * A steady hand, as the player feels it (Marc, 29 Dec): the pulse of a surgeon. The picture does not sway when walking nor
 * jump when hurt, and all is sharp; whoever keeps still concentrates, and what they look at comes closer while the
 * rest goes soft, dark and quiet, with a slow heart. In the last ten seconds the first twitches come, and then the
 * bill: hands that shake, and the aim with them. Crouching, they shake less.
 */
public final class SteadyHand {
    private SteadyHand() {}

    /** Ticks to come in, to concentrate, of the twitches at the end, and of the shaking dying away. */
    private static final float COMES_IN = 30, CONCENTRATES = 35, TWITCHES = 20 * 10, CALMS = 20 * 8;
    /** Ticks still before starting to concentrate; and what is still, in degrees and blocks a tick. */
    private static final int STILL = 12;
    private static final float TURN = 1.2f, STEP = 0.03f;
    /** How far the aim goes with the shaking at its worst, in degrees. */
    private static final float AIM = 0.9f;

    private static final Sight SIGHT = new Sight("steady");

    /** 0 to 1: how steady, how concentrated, how much the hands shake. */
    private static float amount, amountBefore, focus, focusBefore, shake, shakeBefore;
    private static float beat, beatBefore, yaw, pitch;
    private static int still, toBeat;
    /** Where the shaking has the aim now, in degrees. */
    private static float aimRight, aimDown;

    private static float strength() { return 0.35f + 0.65f * Minecraft.getInstance().options.screenEffectScale().get().floatValue(); }

    /** Neither walking nor a blow moves the picture. Asked by the mixin of the game's renderer. */
    public static boolean isFirm() { return amount > 0.5f && shake < 0.3f; }

    public static void tick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || mc.level == null) {
            amount = amountBefore = focus = focusBefore = shake = shakeBefore = beat = beatBefore = aimRight = aimDown = 0;
            still = toBeat = 0;
            return;
        }
        if (mc.isPaused()) return;
        MobEffectInstance steady = player.isAlive() ? player.getEffect(ModContent.STEADY_HAND) : null;
        MobEffectInstance tremor = player.isAlive() && steady == null ? player.getEffect(ModContent.TREMOR) : null;
        amountBefore = amount;
        focusBefore = focus;
        shakeBefore = shake;
        beatBefore = beat;
        amount = Mth.approach(amount, steady == null ? 0 : 1, 1 / COMES_IN);
        float left = steady == null || steady.isInfiniteDuration() ? 1 : Math.min(1, steady.getDuration() / TWITCHES);
        // A twitch now and then, each time closer to the next.
        float twitch = steady != null && left < 1 && Mth.sin(steady.getDuration() * (0.10f + 0.12f * (1 - left))) > 0.82f ? 0.25f + 0.3f * (1 - left) : 0;
        float to = tremor == null ? twitch : tremor.isInfiniteDuration() ? 1 : Math.min(1, tremor.getDuration() / CALMS);
        if (player.isCrouching()) to *= 0.45f;
        shake = Mth.approach(shake, to, 0.12f);

        float turned = Math.abs(Mth.wrapDegrees(player.getYRot() - yaw)) + Math.abs(player.getXRot() - pitch);
        yaw = player.getYRot();
        pitch = player.getXRot();
        double moved = Math.max(Math.abs(player.getX() - player.xo), Math.abs(player.getZ() - player.zo));
        still = turned < TURN && moved < STEP && shake < 0.05f ? still + 1 : 0;
        focus = still > STILL && steady != null ? Math.min(1, focus + 1 / CONCENTRATES) : Math.max(0, focus - 0.09f);

        beat *= 0.8f;
        if (amount < 0.05f && shake < 0.3f) return;
        if (--toBeat <= 0) {
            boolean calm = steady != null;
            toBeat = calm ? Math.round(Mth.lerp(focus, 27, 34)) : 10; // some 40 a minute; shaking, 120
            beat = 1;
            near(mc, SoundEvents.WARDEN_HEARTBEAT, calm ? 0.12f + 0.4f * focus * amount : 0.5f * shake, calm ? 0.75f : 1.2f);
            if (calm && focus > 0.9f && toBeat % 2 == 0) near(mc, SoundEvents.PLAYER_BREATH, 0.1f, 0.5f);
        }
    }

    private static void near(Minecraft mc, SoundEvent sound, float volume, float pitch) {
        mc.getSoundManager().play(new SimpleSoundInstance(sound.getLocation(), SoundSource.PLAYERS, volume, pitch, SoundInstance.createUnseededRandom(),
                false, 0, SoundInstance.Attenuation.NONE, 0, 0, 0, true));
    }

    // ---------------------------------------------------------------- the hands

    /** Two tremors of different speed that never quite agree, and comes in waves; from -1 to 1. */
    private static float wave(double t, double phase) {
        double swell = 0.62 + 0.38 * Math.sin(t * 2.3 + phase);
        return (float) ((0.6 * Math.sin(t * 57 + phase) + 0.4 * Math.sin(t * 83 + 2.1 * phase)) * swell);
    }

    private static double now() { return Util.getMillis() % 1_000_000 / 1000.0; }

    /** The aim itself goes with the hands, always round the same place: it does not wander off. */
    public static void aim(RenderFrameEvent.Pre event) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || mc.isPaused() || shake <= 0 && aimRight == 0 && aimDown == 0) return;
        float a = mc.screen == null ? AIM * shake * strength() : 0;
        float right = a * wave(now(), 0.4), down = a * 0.8f * wave(now(), 3.7);
        // In the game's units, of 0.15 degrees; before counting what the player turns, so it does not break a concentration.
        player.turn((right - aimRight) / 0.15, (down - aimDown) / 0.15);
        yaw += right - aimRight;
        pitch += down - aimDown;
        aimRight = right;
        aimDown = down;
    }

    public static void hand(RenderHandEvent event) {
        if (shake <= 0) return;
        float s = Mth.lerp(event.getPartialTick(), shakeBefore, shake);
        double t = now(), side = event.getHand().ordinal() * 1.9;
        var pose = event.getPoseStack();
        pose.translate(0.022f * s * wave(t, 1.1 + side), 0.026f * s * wave(t, 2.6 + side), 0);
        pose.mulPose(com.mojang.math.Axis.ZP.rotationDegrees(2.2f * s * wave(t, 5.2 + side)));
    }

    /** All a little slower: the hand turns less with the same movement, and even less concentrated. */
    public static void turn(CalculatePlayerTurnEvent event) {
        if (amount > 0) event.setMouseSensitivity(event.getMouseSensitivity() * (1 - 0.1 * amount - 0.2 * focus));
    }

    // ---------------------------------------------------------------- the ears

    /** The rain, the caves and the music go away; what is near stays, clean. */
    public static void onSound(PlaySoundEvent event) {
        SoundInstance sound = event.getSound();
        // One that changes by itself is not to be wrapped: it would stop changing.
        if (sound == null || amount < 0.2f || sound instanceof TickableSoundInstance) return;
        float times = switch (sound.getSource()) {
            case WEATHER, AMBIENT, MUSIC -> 0.3f;
            case PLAYERS -> sound.getLocation().getPath().endsWith(".step") ? 0.35f : 1;
            default -> 1;
        };
        if (times < 1) event.setSound(new Euphoria.Louder(sound, Mth.lerp(amount, 1, times)));
    }

    // ---------------------------------------------------------------- the eyes

    public static void fov(ViewportEvent.ComputeFov event) {
        if (amount <= 0) return;
        float p = (float) event.getPartialTick();
        float f = Mth.lerp(p, focusBefore, focus);
        event.setFOV(event.getFOV() * (1 - (0.04 * Mth.lerp(p, amountBefore, amount) + 0.2 * f * f * (3 - 2 * f)) * strength()));
    }

    public static void eyes(RenderGuiEvent.Pre event) {
        if (amount <= 0 && shake <= 0) return;
        float p = event.getPartialTick().getGameTimeDeltaPartialTick(false), s = strength();
        float a = Mth.lerp(p, amountBefore, amount), f = Mth.lerp(p, focusBefore, focus), q = Mth.lerp(p, shakeBefore, shake);
        float heart = Mth.lerp(p, beatBefore, beat);
        SIGHT.draw(chain -> {
            chain.setUniform("Sharp", a * s);
            chain.setUniform("Focus", f * a * s);
            chain.setUniform("Heart", heart);
            chain.setUniform("Shake", q * s);
            chain.setUniform("ShakeX", 0.004f * q * s * wave(now(), 0.4));
            chain.setUniform("ShakeY", 0.004f * q * s * wave(now(), 3.7));
        });
    }

    /** For the scenes of development. */
    static String report() {
        return String.format(java.util.Locale.ROOT, "Steady hand: amount %.2f, focus %.2f, shake %.2f, aim %.2f %.2f, broken %s", amount, focus, shake,
                aimRight, aimDown, SIGHT.isBroken());
    }
}
