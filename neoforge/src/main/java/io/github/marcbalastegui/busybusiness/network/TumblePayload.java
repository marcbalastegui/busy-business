package io.github.marcbalastegui.busybusiness.network;

import io.github.marcbalastegui.busybusiness.BusyBusiness;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** The player has gone down for these ticks. */
public record TumblePayload(int ticks) implements CustomPacketPayload {
    public static final Type<TumblePayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(BusyBusiness.MOD_ID, "tumble"));
    public static final StreamCodec<ByteBuf, TumblePayload> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, TumblePayload::ticks, TumblePayload::new);

    @Override
    public Type<TumblePayload> type() { return TYPE; }
}
