package io.github.marcbalastegui.busybusiness.mixin;

import com.mojang.blaze3d.audio.Channel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** The number by which the sound library knows what is playing ({@code client.Echo}). */
@Mixin(Channel.class)
public interface ChannelAccessor {
    @Accessor("source")
    int busybusiness$source();
}
