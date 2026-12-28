package io.github.marcbalastegui.busybusiness.mixin;

import net.minecraft.client.sounds.ChannelAccess;
import net.minecraft.client.sounds.SoundEngine;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** All that is playing, and the thread where it may be touched ({@code client.Echo}). */
@Mixin(SoundEngine.class)
public interface SoundEngineAccessor {
    @Accessor("channelAccess")
    ChannelAccess busybusiness$channels();
}
