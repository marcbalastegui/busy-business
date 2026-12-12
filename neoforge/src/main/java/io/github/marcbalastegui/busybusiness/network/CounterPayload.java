package io.github.marcbalastegui.busybusiness.network;

import io.github.marcbalastegui.busybusiness.BusyBusiness;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.List;

/** Server to player: open the counter (choose a sector, or read yesterday's page). */
public record CounterPayload(BlockPos pos, Component title, boolean needsSector, List<Component> lines)
        implements CustomPacketPayload {
    public static final Type<CounterPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(BusyBusiness.MOD_ID, "counter"));
    public static final StreamCodec<RegistryFriendlyByteBuf, CounterPayload> CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, CounterPayload::pos,
            ComponentSerialization.STREAM_CODEC, CounterPayload::title,
            ByteBufCodecs.BOOL, CounterPayload::needsSector,
            ComponentSerialization.STREAM_CODEC.apply(ByteBufCodecs.collection(ArrayList::new)), CounterPayload::lines,
            CounterPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
