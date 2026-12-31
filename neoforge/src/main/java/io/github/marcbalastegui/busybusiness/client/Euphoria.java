package io.github.marcbalastegui.busybusiness.client;

import io.github.marcbalastegui.busybusiness.ModContent;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.Input;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.client.sounds.WeighedSoundEvents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.client.event.sound.PlaySoundEvent;

/**
 * Euphoria, as the player feels it (DESIGN.md 6, paso 8; Marc, 28 Dec): always about to fall. The body goes over, to
 * a side or forwards, faster and faster, and drags the legs along; the opposite key holds it, and if not it rights itself with a jerk
 * at the last moment. All is heard louder and with an echo ({@link Echo}), the picture swells with the heart, colours
 * run, and now and then there is a second of falling without moving. In the last ten seconds everything goes out.
 * All of it on this player's side.
 */
public final class Euphoria {
    private Euphoria() {}

    /** Ticks to come in, to reach the top, and of the fall at the end. */
    private static final float COMES_IN = 60, TOP = 20 * 30, DOWN = 20 * 10;
    /** How far the head goes before the jerk, in degrees. */
    private static final float FALL_AT = 34;
    /** Ticks standing straight between one loss of balance and the next: with them, one every seven or eight seconds. */
    private static final int REST_MIN = 55, REST_MAX = 130;
    /** Ticks of a false fall, and between one and the next. */
    private static final int VOID = 24, VOID_MIN = 20 * 15, VOID_MAX = 20 * 20;

    private static final Sight SIGHT = new Sight("euphoria");
    private static final RandomSource RANDOM = RandomSource.create();

    /** 0 to 1: how much of it there is, how long it has been going up, and how far it has died away. */
    private static float amount, heat, down;
    /** Which way this fall goes, of length 1: to the right, and forwards. */
    private static float toRight = 1, ahead;
    /** Degrees that way; less than 0, the opposite. */
    private static float lean, leanBefore, speed;
    private static boolean righting;
    private static int side = 1, rest;
    /** Which way the player pushes: to the right, and forwards. */
    private static float pushRight, pushAhead;
    private static int falling, nextFall = -1;
    private static float open, openBefore, beat, beatBefore;
    private static int toBeat, toBreath;
    private static Wind wind;

    /** As the player has set Minecraft's distortion effects, but never nothing. */
    private static float strength() { return 0.35f + 0.65f * Minecraft.getInstance().options.screenEffectScale().get().floatValue(); }

    private static boolean feels() { return amount > 0.001f && Minecraft.getInstance().player != null; }

    public static void tick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || mc.level == null) {
            if (amount > 0) reset();
            Echo.hear(0, 0, 1);
            return;
        }
        if (mc.isPaused()) return;
        var effect = player.isAlive() ? player.getEffect(ModContent.EUPHORIA) : null;
        amount = Mth.approach(amount, effect == null ? 0 : 1, effect == null ? 1 / 20f : 1 / COMES_IN);
        if (effect != null) {
            heat = Math.min(1, heat + 1 / TOP);
            down = effect.isInfiniteDuration() ? 0 : Mth.clamp(1 - effect.getDuration() / DOWN, 0, 1);
        }
        if (amount <= 0) {
            if (heat > 0) reset();
            Echo.hear(0.6f * Melting.trip(), 0, 1); // with visions, everything sounds far away too
            return;
        }
        float alive = amount * (1 - down);
        balance(alive);
        fall(mc, alive);
        body(mc);
        Echo.hear(amount * (0.55f + 0.45f * heat) * (1 - 0.6f * down), amount * down, 1 + 0.4f * alive - 0.25f * amount * down);
    }

    private static void reset() {
        amount = heat = down = lean = leanBefore = speed = pushRight = pushAhead = open = openBefore = beat = beatBefore = 0;
        righting = false;
        falling = rest = toBeat = toBreath = 0;
        side = 1;
        choose();
        nextFall = -1;
        wind = null;
        SIGHT.forget();
    }

    // ---------------------------------------------------------------- the balance

    /** Like a stick on end: the further it leans, the faster it goes. */
    private static void balance(float alive) {
        leanBefore = lean;
        if (righting) {
            lean *= 0.55f;
            if (Math.abs(lean) > 1) return;
            righting = false;
            lean = speed = 0; // straight, or what is left of this side would pull it back here
            rest = REST_MIN + RANDOM.nextInt(REST_MAX - REST_MIN + 1);
            side = 1;
            choose();
            return;
        }
        if (rest > 0) {
            rest--;
            lean *= 0.8f;
            return;
        }
        speed += (side * 0.018f + lean * 0.0052f) * (0.6f + 0.4f * heat) * alive;
        float push = pushRight * toRight + pushAhead * ahead;
        // Pushing the other way holds it, and even brings it back, if not too late; the same way, it goes a little faster.
        speed += push * (push * lean < 0 ? 0.14f : 0.03f);
        speed *= 0.97f;
        lean += speed;
        if (lean * side < 0) side = -side; // held for too long, it goes over to the other side
        if (Math.abs(lean) >= FALL_AT || alive < 0.02f) righting = true;
    }

    /** The next fall: forwards, to a side or between both, and seldom the same twice running. */
    private static void choose() {
        boolean wasAhead = ahead == 1;
        int which = RANDOM.nextInt(10);
        float right = RANDOM.nextBoolean() ? 1 : -1;
        if (which < (wasAhead ? 2 : 6)) {
            toRight = 0;
            ahead = 1;
        } else if (which < 8) {
            toRight = right;
            ahead = 0;
        } else {
            toRight = right * Mth.SQRT_OF_TWO / 2;
            ahead = Mth.SQRT_OF_TWO / 2;
        }
    }

    /** The legs go where the body is falling. Not with a screen open, nor riding. */
    public static void walk(MovementInputUpdateEvent event) {
        Input in = event.getInput();
        pushRight = feels() ? -Mth.clamp(in.leftImpulse, -1, 1) : 0;
        pushAhead = feels() ? Mth.clamp(in.forwardImpulse, -1, 1) : 0;
        if (!feels() || righting || Minecraft.getInstance().screen != null || event.getEntity().isPassenger()) return;
        float pull = Mth.clamp(lean / FALL_AT, -1, 1) * 0.75f * strength();
        if (in.shiftKeyDown) pull *= 0.3f;
        in.leftImpulse = Mth.clamp(in.leftImpulse - pull * toRight, -1, 1);
        in.forwardImpulse = Mth.clamp(in.forwardImpulse + pull * ahead, -1, 1);
    }

    // ---------------------------------------------------------------- the false fall, the heart and the breath

    private static void fall(Minecraft mc, float alive) {
        openBefore = open;
        if (nextFall < 0) nextFall = VOID_MIN + RANDOM.nextInt(VOID_MAX - VOID_MIN + 1);
        if (falling > 0) falling--;
        else if (nextFall-- == 0 && alive > 0.5f) {
            falling = VOID;
            wind = new Wind();
            mc.getSoundManager().play(wind);
        }
        open += ((falling > 0 ? alive : 0) - open) * (falling > 0 ? 0.22f : 0.4f);
    }

    private static void body(Minecraft mc) {
        beatBefore = beat;
        beat *= 0.78f;
        if (--toBeat <= 0) {
            // From some 70 to 130 a minute as it goes up; slower and slower at the end.
            toBeat = Math.round(Mth.lerp(down, Mth.lerp(heat, 17, 9), 26));
            beat = 1;
            near(mc, SoundEvents.WARDEN_HEARTBEAT, (0.35f + 0.45f * heat) * amount, 1.1f);
        }
        if (--toBreath <= 0) {
            toBreath = Math.round(Mth.lerp(heat, 70, 42)) + RANDOM.nextInt(8);
            near(mc, SoundEvents.PLAYER_BREATH, 0.22f * amount, 0.62f + 0.1f * RANDOM.nextFloat());
        }
    }

    /** Inside the player's own head. */
    private static void near(Minecraft mc, SoundEvent sound, float volume, float pitch) {
        mc.getSoundManager().play(new SimpleSoundInstance(sound.getLocation(), SoundSource.PLAYERS, volume, pitch, SoundInstance.createUnseededRandom(),
                false, 0, SoundInstance.Attenuation.NONE, 0, 0, 0, true));
    }

    /** The air in the ears of a false fall. */
    private static final class Wind extends AbstractTickableSoundInstance {
        private Wind() {
            super(SoundEvents.ELYTRA_FLYING, SoundSource.PLAYERS, SoundInstance.createUnseededRandom());
            relative = true;
            attenuation = Attenuation.NONE;
            volume = 0;
            pitch = 1.3f;
        }

        @Override
        public boolean canStartSilent() { return true; }

        @Override
        public void tick() {
            volume = wind == this ? open * 0.9f : 0;
            if (wind != this || falling == 0 && open < 0.03f) stop();
        }
    }

    /** One's own steps, as if they were in one's ears. */
    public static void onSound(PlaySoundEvent event) {
        SoundInstance sound = event.getSound();
        LocalPlayer player = Minecraft.getInstance().player;
        if (sound == null || !feels() || player == null || sound.getSource() != SoundSource.PLAYERS || !sound.getLocation().getPath().endsWith(".step")) return;
        if (player.distanceToSqr(sound.getX(), sound.getY(), sound.getZ()) < 1) event.setSound(new Louder(sound, 1 + 3 * amount));
    }

    /** The same sound, so many times as loud. */
    record Louder(SoundInstance of, float times) implements SoundInstance {
        @Override public ResourceLocation getLocation() { return of.getLocation(); }
        @Override public WeighedSoundEvents resolve(SoundManager manager) { return of.resolve(manager); }
        @Override public net.minecraft.client.resources.sounds.Sound getSound() { return of.getSound(); }
        @Override public SoundSource getSource() { return of.getSource(); }
        @Override public boolean isLooping() { return of.isLooping(); }
        @Override public boolean isRelative() { return of.isRelative(); }
        @Override public int getDelay() { return of.getDelay(); }
        @Override public float getVolume() { return of.getVolume() * times; }
        @Override public float getPitch() { return of.getPitch(); }
        @Override public double getX() { return of.getX(); }
        @Override public double getY() { return of.getY(); }
        @Override public double getZ() { return of.getZ(); }
        @Override public Attenuation getAttenuation() { return of.getAttenuation(); }
    }

    // ---------------------------------------------------------------- the eyes

    public static void angles(ViewportEvent.ComputeCameraAngles event) {
        if (!feels()) return;
        float p = (float) event.getPartialTick(), s = strength();
        float now = Mth.lerp(p, leanBefore, lean);
        event.setRoll(event.getRoll() + now * toRight * s);
        // Forwards, the ground comes up; never so far that the world turns over.
        float down = Math.abs(now * toRight) * 0.22f + now * ahead * 1.15f + Mth.lerp(p, openBefore, open) * 9;
        event.setPitch(Mth.clamp(event.getPitch() + down * s, -90, 90));
    }

    /** Everything a little bigger, and wide open in a false fall. */
    public static void fov(ViewportEvent.ComputeFov event) {
        if (!feels()) return;
        float p = (float) event.getPartialTick();
        event.setFOV(event.getFOV() * (1 + (0.42 * Mth.lerp(p, openBefore, open) - 0.12 * amount * (1 - down)) * strength()));
    }

    /** Over the world and under the screen's own things. */
    public static void eyes(RenderGuiEvent.Pre event) {
        if (feels()) draw(event.getPartialTick().getGameTimeDeltaPartialTick(false));
    }

    private static boolean draw(float partial) {
        float s = strength() * amount, up = (0.45f + 0.55f * heat) * (1 - down);
        float heart = Mth.lerp(partial, beatBefore, beat), gap = Mth.lerp(partial, openBefore, open);
        float time = Util.getMillis() % 1_000_000 / 1000f;
        return SIGHT.draw(chain -> {
            chain.setUniform("Time", time);
            chain.setUniform("Keep", Math.min(0.94f, SIGHT.keep(0.05f + 0.13f * s * up)));
            chain.setUniform("Wave", 0.0035f * s * up);
            chain.setUniform("Swell", 0.055f * s * up * heart);
            chain.setUniform("Split", (0.007f * up * (1 + 0.5f * heart) + 0.012f * gap) * s);
            chain.setUniform("Grey", amount * down);
        });
    }

    /** Where the shader cannot be had, a veil of colours. */
    static void veil(GuiGraphics g, double t, float s) {
        if (!feels() || !SIGHT.isBroken()) return;
        int alpha = (int) (60 * s * amount * (1 - down));
        g.fillGradient(0, 0, g.guiWidth(), g.guiHeight(), alpha << 24 | hue(t * 0.07), alpha << 24 | hue(t * 0.07 + 0.4));
    }

    private static int hue(double h) { return Mth.hsvToRgb((float) Mth.frac(h), 0.9f, 1f) & 0xFFFFFF; }

    /** For the scenes of development. */
    static String report() {
        return String.format(java.util.Locale.ROOT, "Euphoria: amount %.2f, heat %.2f, down %.2f, lean %.1f (right %.1f, ahead %.1f), speed %.2f, open %.2f, next fall %d", amount, heat, down, lean, toRight, ahead, speed,
                open, nextFall);
    }
}
