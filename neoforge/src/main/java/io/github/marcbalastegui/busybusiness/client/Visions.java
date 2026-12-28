package io.github.marcbalastegui.busybusiness.client;

import com.mojang.blaze3d.platform.NativeImage;
import io.github.marcbalastegui.busybusiness.BusyBusiness;
import io.github.marcbalastegui.busybusiness.ModContent;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Going mad (Marc, 28 Dec): with visions, first there are odd things, then bad ones, and in the end one is out of one's
 * mind, until the time is up or one goes through the door. All of it is only on this player's side: the server and the
 * others know nothing. How the world looks meanwhile is in {@link Melting}; what appears is in {@link Apparitions}; what happens to those who are there, in {@link Neighbours}.
 * The figures are a proposal.
 */
public final class Visions {
    private Visions() {}

    enum Phase { NONE, ODD, BAD, MAD }

    /** How long a whole dose lasts; whoever has less left is already further on. */
    private static final int DOSE = 20 * 120;
    /** The parts of it at which it gets bad, and mad. */
    private static final float BAD_FROM = 0.3f, MAD_FROM = 0.62f;
    /** In the madness: the ticks until the people of the sky, one's double and the door. */
    private static final int SKY = 30, DOUBLE = 90, DOOR = 400;
    private static final int WHITE = 50, BLACK = 14;

    private static ClientLevel world;
    private static Phase phase = Phase.NONE;
    private static int total, last, inPhase, nextOdd, nextBad;
    /** They have gone through the door: nothing else until another dose. */
    private static boolean calm;
    private static int white, black;
    private static final List<Integer> ODD = new ArrayList<>(), BAD = new ArrayList<>();
    private static ResourceLocation purple;

    // Steps behind one's own.
    private static int following, stepIn = -1;
    private static double walked;
    private static Vec3 before = Vec3.ZERO, way = Vec3.ZERO;

    static Phase phase() { return phase; }

    static boolean is(Entity e) { return Apparitions.is(e); }

    /** From 0 to 1, how far on it is. */
    private static float progress() { return total == 0 ? 0 : Mth.clamp(1 - last / (float) total, 0, 1); }

    public static void tick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (mc.level != world) { // another world: the old one took them with it
            Apparitions.forget();
            Melting.clear();
            world = mc.level;
            stop();
        }
        if (mc.level == null || player == null || mc.isPaused()) return;
        if (white > 0) white--;
        if (black > 0) black--;
        Melting.tick(phase == Phase.NONE ? 0 : 0.25f + 0.75f * Mth.clamp(progress() / 0.7f, 0, 1), calm);
        var effect = player.getEffect(ModContent.VISIONS);
        if (effect == null || !player.isAlive()) {
            if (phase != Phase.NONE || calm) {
                Apparitions.end();
                stop();
            }
            return;
        }
        int left = effect.isInfiniteDuration() ? Math.max(1, last - 1) : effect.getDuration();
        if (total == 0) total = Math.max(left, DOSE);
        else if (left > last + 5) { // another dose
            total += left - last;
            calm = false;
        }
        last = left;
        if (calm) return;
        Phase now = progress() < BAD_FROM ? Phase.ODD : progress() < MAD_FROM ? Phase.BAD : Phase.MAD;
        if (now != phase) {
            phase = now;
            inPhase = 0;
            nextOdd = 80;
            nextBad = 160;
            if (phase != Phase.ODD) player.playSound(SoundEvents.AMBIENT_CAVE.value(), 0.7f, 0.6f);
        }
        inPhase++;
        steps(player);
        if (phase != Phase.MAD && --nextOdd <= 0) {
            odd(player);
            nextOdd = (phase == Phase.ODD ? 110 : 220) + player.getRandom().nextInt(90);
        }
        if (phase == Phase.BAD) {
            if (inPhase % 60 == 20) Apparitions.crowd(player);
            if (--nextBad <= 0) nextBad = bad(player) ? 130 + player.getRandom().nextInt(60) : 20;
        }
        if (phase == Phase.MAD) {
            if (inPhase == SKY || inPhase > SKY && inPhase % 500 == 0) Apparitions.sky(player);
            // Whichever finds no room for itself now tries again a little later.
            if (inPhase >= DOUBLE && inPhase % 20 == 0 && inPhase < DOOR) Apparitions.twin(player);
            if (inPhase >= DOOR && inPhase % 20 == 0) Apparitions.door(player);
        }
        Apparitions.tick(player);
        Neighbours.tick(world, player);
    }

    private static void stop() {
        phase = Phase.NONE;
        total = last = inPhase = following = 0;
        stepIn = -1;
        calm = false;
        Neighbours.clear();
    }

    /** Through the door: everything stops. */
    static void through(LocalPlayer player) {
        Apparitions.end();
        phase = Phase.NONE;
        Neighbours.clear();
        calm = true;
        following = 0;
        white = WHITE;
        player.playSound(SoundEvents.WOODEN_DOOR_CLOSE, 1, 0.8f);
        player.playSound(SoundEvents.AMETHYST_BLOCK_CHIME, 1.5f, 0.6f);
    }

    /** Everything goes black for a moment. */
    static void blink() { black = BLACK; }

    /** The next of a pack of cards, shuffled again when it is over: nothing comes twice in a row for long. */
    private static int draw(List<Integer> deck, int cards) {
        if (deck.isEmpty()) {
            for (int i = 0; i < cards; i++) deck.add(i);
            Collections.shuffle(deck);
        }
        return deck.remove(deck.size() - 1);
    }

    // ---------------------------------------------------------------- odd things

    private static void odd(LocalPlayer player) {
        double back = Math.toRadians(player.getYRot() - 90);
        switch (draw(ODD, 3)) {
            case 0 -> { // somebody calls from behind
                Vec3 at = player.getEyePosition().add(Math.cos(back) * 3, 0, Math.sin(back) * 3);
                sound(at, SoundEvents.VILLAGER_AMBIENT, 0.8f, 0.85f + 0.2f * player.getRandom().nextFloat());
            }
            case 1 -> following = 20 * 14;
            default -> { // the bell, on its own, far away
                double a = player.getRandom().nextDouble() * Math.PI * 2;
                sound(player.position().add(Math.cos(a) * 20, 4, Math.sin(a) * 20), SoundEvents.BELL_BLOCK, 2, 0.75f);
            }
        }
    }

    /** Somebody walks behind, and stops when one stops: one step too late. */
    private static void steps(LocalPlayer player) {
        Vec3 moved = player.position().subtract(before).multiply(1, 0, 1);
        before = player.position();
        if (stepIn >= 0 && stepIn-- == 0) {
            Vec3 at = player.position().subtract(way.scale(2.5));
            sound(at, player.level().getBlockState(player.getOnPos()).getSoundType(player.level(), player.getOnPos(), player).getStepSound(), 0.5f, 0.8f);
        }
        if (following <= 0) return;
        following--;
        double d = moved.length();
        if (d > 2 || !player.onGround()) return;
        if (d < 0.02) {
            if (walked > 0 && stepIn < 0) stepIn = 8;
            walked = 0;
            return;
        }
        way = moved.scale(1 / d);
        walked += d;
        if (walked > 1.8) {
            walked = 0.01;
            stepIn = 4;
        }
    }

    private static boolean bad(LocalPlayer player) {
        return switch (draw(BAD, 3)) {
            case 0 -> Apparitions.stare(player);
            case 1 -> Apparitions.march(player);
            default -> Apparitions.cow(player);
        };
    }

    static void sound(Vec3 at, SoundEvent what, float volume, float pitch) {
        world.playLocalSound(at.x, at.y, at.z, what, SoundSource.NEUTRAL, volume, pitch, false);
    }

    // ---------------------------------------------------------------- what is seen over it all

    /** The purple: next to nothing at first, and more and more; a good deal more where the shader cannot be had. */
    static void veil(GuiGraphics g, double seconds, float strength, float partial) {
        int all = g.guiWidth(), high = g.guiHeight();
        if (phase != Phase.NONE) {
            float p = progress();
            int alpha = (int) ((8 + 95 * Math.pow(p, 1.3) + (3 + 22 * p) * Math.sin(seconds * (0.9 + p))) * strength * (Melting.isBroken() ? 1 : 0.3));
            if (alpha > 0) g.fill(0, 0, all, high, alpha << 24 | 0x7A2FC0);
        }
        if (black > 0) g.fill(0, 0, all, high, (int) (255 * Mth.clamp((black - partial) / 6, 0, 1)) << 24);
        if (white > 0) g.fill(0, 0, all, high, (int) (255 * Mth.clamp((white - partial) / 40, 0, 1)) << 24 | 0xFFFFFF);
    }

    static String report() {
        return "Visions: %s, %.2f, for %d, trip %.2f, calm %s, white %d, black %d, %s, %s".formatted(phase, progress(), inPhase, Melting.trip(), calm, white, black,
                Apparitions.report(), Neighbours.report());
    }

    /** Minecraft's own villager, in purple: made from whatever texture the player has. */
    static ResourceLocation purple() {
        if (purple != null) return purple;
        Minecraft mc = Minecraft.getInstance();
        ResourceLocation plain = ResourceLocation.withDefaultNamespace("textures/entity/villager/villager.png");
        try (var in = mc.getResourceManager().open(plain)) {
            NativeImage image = NativeImage.read(in);
            for (int x = 0; x < image.getWidth(); x++) {
                for (int y = 0; y < image.getHeight(); y++) {
                    int c = image.getPixelRGBA(x, y); // alpha, blue, green, red
                    int light = ((c & 255) * 3 + (c >> 8 & 255) * 5 + (c >> 16 & 255) * 2) / 10;
                    int r = Math.min(255, 30 + light * 9 / 10), g = light * 35 / 100, b = Math.min(255, 60 + light * 12 / 10);
                    image.setPixelRGBA(x, y, c & 0xFF000000 | b << 16 | g << 8 | r);
                }
            }
            purple = mc.getTextureManager().register(BusyBusiness.MOD_ID + "_vision", new DynamicTexture(image));
        } catch (java.io.IOException e) {
            purple = plain;
        }
        return purple;
    }
}
