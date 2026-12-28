package io.github.marcbalastegui.busybusiness.network;

import io.github.marcbalastegui.busybusiness.BusyBusiness;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Server to player: you have been knocked out. In ticks from now, when the eyes are shut and when they open again. */
public record KnockedOutPayload(int shut, int out) implements CustomPacketPayload {
    public static final Type<KnockedOutPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(BusyBusiness.MOD_ID, "knocked_out"));
    public static final StreamCodec<RegistryFriendlyByteBuf, KnockedOutPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, KnockedOutPayload::shut, ByteBufCodecs.VAR_INT, KnockedOutPayload::out, KnockedOutPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
