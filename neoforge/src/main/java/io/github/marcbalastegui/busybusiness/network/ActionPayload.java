package io.github.marcbalastegui.busybusiness.network;

import io.github.marcbalastegui.busybusiness.BusyBusiness;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.HashMap;
import java.util.Map;

/**
 * Player to server: something done on a shop screen. The server checks everything again (owner, distance, block).
 * CHOOSE_SECTOR uses {@code sector}; SET_PRICES uses {@code prices} (cents, 0 rubs a good off); TAKE_FROM_TILL
 * uses neither.
 */
public record ActionPayload(Action action, BlockPos pos, String sector, Map<String, Long> prices)
        implements CustomPacketPayload {
    public enum Action { CHOOSE_SECTOR, SET_PRICES, TAKE_FROM_TILL }

    public static final Type<ActionPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(BusyBusiness.MOD_ID, "action"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ActionPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT.map(i -> Action.values()[i], Action::ordinal), ActionPayload::action,
            BlockPos.STREAM_CODEC, ActionPayload::pos,
            ByteBufCodecs.STRING_UTF8, ActionPayload::sector,
            ByteBufCodecs.map(HashMap::new, ByteBufCodecs.STRING_UTF8, ByteBufCodecs.VAR_LONG, 64), ActionPayload::prices,
            ActionPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
