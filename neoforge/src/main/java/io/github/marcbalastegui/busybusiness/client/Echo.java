package io.github.marcbalastegui.busybusiness.client;

import com.mojang.blaze3d.audio.Channel;
import com.mojang.logging.LogUtils;
import io.github.marcbalastegui.busybusiness.mixin.ChannelAccessor;
import io.github.marcbalastegui.busybusiness.mixin.SoundEngineAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.sounds.SoundEngine;
import net.minecraft.sounds.SoundSource;
import net.neoforged.neoforge.client.event.sound.PlaySoundSourceEvent;
import net.neoforged.neoforge.client.event.sound.PlayStreamingSourceEvent;
import net.neoforged.neoforge.client.event.sound.SoundEngineLoadEvent;
import org.lwjgl.openal.AL10;

import java.util.List;
import java.util.stream.Stream;

/** Everything that is heard, as from inside a {@link Cave}: louder, with an echo, or far away and dull. */
public final class Echo {
    private Echo() {}

    private static volatile SoundEngine engine;

    // Only from the thread of the sounds.
    private static Cave cave;
    private static boolean cannot;
    private static float wet, deaf;

    /** Whether it has been asked for: with it off, nothing is touched. */
    private static volatile boolean on;

    /** The engine has started, or started again with another device: what was made for the one before went with it. */
    public static void onLoad(SoundEngineLoadEvent event) {
        engine = event.getEngine();
        channels(all -> {
            cave = null;
            cannot = false;
        });
    }

    /** Each tick. {@code loud}: 1 as always. With nothing asked, all goes back to how it was. */
    static void hear(float wetness, float deafness, float loud) {
        boolean want = wetness > 0.001f || deafness > 0.001f || Math.abs(loud - 1) > 0.001f;
        if (!want && !on) return;
        on = want;
        float master = Minecraft.getInstance().options.getSoundSourceVolume(SoundSource.MASTER);
        channels(all -> {
            if (org.lwjgl.openal.ALC10.alcGetCurrentContext() == 0) return; // no sound at all
            AL10.alListenerf(AL10.AL_GAIN, master * (want ? loud : 1));
            if (cave == null && want && !cannot) {
                cave = Cave.open();
                cannot = cave == null;
                if (cannot) LogUtils.getLogger().warn("This sound device has no echo");
            }
            if (cave == null) return;
            wet = wetness;
            deaf = deafness;
            List<Channel> now = all.toList();
            if (want) {
                cave.set(wet, deaf);
                now.forEach(c -> cave.join(source(c)));
            } else {
                now.forEach(c -> cave.leave(source(c)));
                cave.close();
                cave = null;
            }
        });
    }

    public static void onSource(PlaySoundSourceEvent event) { starts(event.getChannel()); }

    public static void onStream(PlayStreamingSourceEvent event) { starts(event.getChannel()); }

    /** What starts between one tick and the next has it from its first moment. Already in the thread of the sounds. */
    private static void starts(Channel channel) {
        if (on && cave != null) cave.join(source(channel));
    }

    private static int source(Channel channel) { return ((ChannelAccessor) channel).busybusiness$source(); }

    private static void channels(java.util.function.Consumer<Stream<Channel>> what) {
        SoundEngine e = engine;
        if (e == null) return;
        var access = ((SoundEngineAccessor) e).busybusiness$channels();
        if (access != null) access.executeOnChannels(what);
    }

    /** For the scenes of development: how it is, in the log. */
    static void report() {
        channels(all -> LogUtils.getLogger().info("Echo: on {}, cave {}, both {}, wet {}, deaf {}, listener {}, playing {}, error {}", on, cave != null,
                cave != null && cave.hasBoth(), wet, deaf, org.lwjgl.openal.ALC10.alcGetCurrentContext() == 0 ? -1 : AL10.alGetListenerf(AL10.AL_GAIN),
                all.count(), org.lwjgl.openal.ALC10.alcGetCurrentContext() == 0 ? -1 : AL10.alGetError()));
    }
}
