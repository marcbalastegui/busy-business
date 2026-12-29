package io.github.marcbalastegui.busybusiness.network;

import io.github.marcbalastegui.busybusiness.BusyBusiness;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** The player's eyelids fall for these ticks, so much of a hundred; with a hundred, they are asleep. */
public record LidsPayload(int ticks, int closed) implements CustomPacketPayload {
    public static final Type<LidsPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(BusyBusiness.MOD_ID, "lids"));
    public static final StreamCodec<ByteBuf, LidsPayload> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, LidsPayload::ticks,
            ByteBufCodecs.VAR_INT, LidsPayload::closed, LidsPayload::new);

    @Override
    public Type<LidsPayload> type() { return TYPE; }
}
