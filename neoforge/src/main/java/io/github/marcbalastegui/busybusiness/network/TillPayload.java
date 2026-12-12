package io.github.marcbalastegui.busybusiness.network;

import io.github.marcbalastegui.busybusiness.BusyBusiness;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Server to player: open the till, with what it holds in cents. */
public record TillPayload(BlockPos pos, long cents) implements CustomPacketPayload {
    public static final Type<TillPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(BusyBusiness.MOD_ID, "till"));
    public static final StreamCodec<RegistryFriendlyByteBuf, TillPayload> CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, TillPayload::pos, ByteBufCodecs.VAR_LONG, TillPayload::cents, TillPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
