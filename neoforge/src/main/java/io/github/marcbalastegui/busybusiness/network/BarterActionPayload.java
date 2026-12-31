package io.github.marcbalastegui.busybusiness.network;

import io.github.marcbalastegui.busybusiness.BusyBusiness;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Player to server, at the barter of the tribe: so many of this are offered or, with a {@code ware}, that deal is taken
 * ({@code units} of the good for {@code gives} of the ware). Looked at again there.
 */
public record BarterActionPayload(int trader, String good, int units, String ware, int gives) implements CustomPacketPayload {
    public static final Type<BarterActionPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(BusyBusiness.MOD_ID, "barter_action"));
    public static final StreamCodec<RegistryFriendlyByteBuf, BarterActionPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, BarterActionPayload::trader, ByteBufCodecs.stringUtf8(128), BarterActionPayload::good,
            ByteBufCodecs.VAR_INT, BarterActionPayload::units, ByteBufCodecs.stringUtf8(128), BarterActionPayload::ware,
            ByteBufCodecs.VAR_INT, BarterActionPayload::gives, BarterActionPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
