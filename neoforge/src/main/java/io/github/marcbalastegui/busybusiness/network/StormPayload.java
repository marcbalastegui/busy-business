package io.github.marcbalastegui.busybusiness.network;

import io.github.marcbalastegui.busybusiness.BusyBusiness;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Server to player: how bad the storm is where they are.
 *
 * @param rain   0 none, 1 heavy, to 3 the worst
 * @param waves  the level of the flood while there is water in the streets, or 0
 * @param street the height of the streets, for {@code waves}
 * @param dust   in the desert, how bad the sandstorm is, 1 to 3, or 0
 */
public record StormPayload(int rain, int waves, int street, int dust) implements CustomPacketPayload {
    public static final StormPayload NONE = new StormPayload(0, 0, 0, 0);
    public static final Type<StormPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(BusyBusiness.MOD_ID, "storm"));
    public static final StreamCodec<RegistryFriendlyByteBuf, StormPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, StormPayload::rain, ByteBufCodecs.VAR_INT, StormPayload::waves, ByteBufCodecs.INT, StormPayload::street, ByteBufCodecs.VAR_INT, StormPayload::dust, StormPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
