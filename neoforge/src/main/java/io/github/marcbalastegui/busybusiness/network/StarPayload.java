package io.github.marcbalastegui.busybusiness.network;

import io.github.marcbalastegui.busybusiness.BusyBusiness;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Server to player: the star that shows a caravan the way, over this place; or no star. */
public record StarPayload(boolean on, int x, int z) implements CustomPacketPayload {
    public static final StarPayload NONE = new StarPayload(false, 0, 0);
    public static final Type<StarPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(BusyBusiness.MOD_ID, "star"));
    public static final StreamCodec<RegistryFriendlyByteBuf, StarPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.BOOL, StarPayload::on, ByteBufCodecs.INT, StarPayload::x, ByteBufCodecs.INT, StarPayload::z, StarPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
