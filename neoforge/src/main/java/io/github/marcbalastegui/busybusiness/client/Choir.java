package io.github.marcbalastegui.busybusiness.client;

import io.github.marcbalastegui.busybusiness.ModContent;
import io.github.marcbalastegui.busybusiness.network.ChoirPayload;
import io.github.marcbalastegui.busybusiness.world.Temple;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundSource;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/**
 * The choir of the temple, on the player's side: one whole piece from the altar, a rest, and again. A sound sent by the
 * server would go on to its end in the street, so it is this side that fades it out when the player leaves. If they
 * come back before it is gone, it goes on where it was.
 */
public final class Choir {
    private Choir() {}

    /** Ticks without news from the server to know that the player has left: a bit more than one round of news. */
    private static final int LEFT_AFTER = Temple.EVERY + 20;
    /** Ticks to come in and to die away. */
    private static final int FADE = 40;
    /** The silence between one piece and the next, in ticks. Short, for today's loose notes: longer with a real piece. */
    private static final int REST_MIN = 80, REST_MAX = 160;

    private static BlockPos altar;
    private static int sinceNews;
    private static int rest;
    private static Song song;

    public static void show(ChoirPayload p) {
        // Straight from one temple to another: the first piece dies away on its own.
        if (song != null && !song.from.equals(p.altar())) song = null;
        altar = p.altar();
        sinceNews = 0;
    }

    public static void tick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            altar = null;
            song = null;
            return;
        }
        if (altar == null || mc.isPaused()) return;
        if (++sinceNews > LEFT_AFTER) {
            altar = null;
            rest = 0;
            return;
        }
        if (song != null) {
            if (mc.getSoundManager().isActive(song)) return;
            song = null;
            rest = REST_MIN + mc.level.random.nextInt(REST_MAX - REST_MIN + 1);
        }
        if (rest-- > 0) return;
        rest = 0;
        song = new Song(altar);
        mc.getSoundManager().play(song);
    }

    private static final class Song extends AbstractTickableSoundInstance {
        private final BlockPos from;

        private Song(BlockPos from) {
            super(ModContent.CHOIR.get(), SoundSource.AMBIENT, SoundInstance.createUnseededRandom());
            this.from = from;
            x = from.getX() + 0.5;
            y = from.getY() + 1.5;
            z = from.getZ() + 0.5;
            volume = 0;
        }

        /** It comes in from nothing. */
        @Override
        public boolean canStartSilent() { return true; }

        @Override
        public void tick() {
            if (from.equals(altar)) {
                volume = Math.min(1, volume + 1f / FADE);
                return;
            }
            volume -= 1f / FADE;
            if (volume > 0) return;
            volume = 0;
            if (song == this) song = null;
            stop();
        }
    }
}
