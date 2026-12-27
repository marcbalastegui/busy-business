package io.github.marcbalastegui.busybusiness.network;

import io.github.marcbalastegui.busybusiness.BusyBusiness;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Server to player: they are inside a temple, where the choir sings. Sent again and again while they are; when it stops
 * coming, they have left.
 *
 * @param altar where the singing comes from
 */
public record ChoirPayload(BlockPos altar) implements CustomPacketPayload {
    public static final Type<ChoirPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(BusyBusiness.MOD_ID, "choir"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ChoirPayload> CODEC =
            StreamCodec.composite(BlockPos.STREAM_CODEC, ChoirPayload::altar, ChoirPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
