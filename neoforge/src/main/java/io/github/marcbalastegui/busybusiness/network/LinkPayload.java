package io.github.marcbalastegui.busybusiness.network;

import io.github.marcbalastegui.busybusiness.BusyBusiness;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.List;

/** Server to player: draw the magnifier's green line from a counter to its storerooms for a while. */
public record LinkPayload(BlockPos counter, List<BlockPos> storerooms) implements CustomPacketPayload {
    public static final Type<LinkPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(BusyBusiness.MOD_ID, "link"));
    public static final StreamCodec<RegistryFriendlyByteBuf, LinkPayload> CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, LinkPayload::counter,
            ByteBufCodecs.<RegistryFriendlyByteBuf, BlockPos, List<BlockPos>>collection(ArrayList::new,
                    BlockPos.STREAM_CODEC.cast()), LinkPayload::storerooms,
            LinkPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
