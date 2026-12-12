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

/** Server to player: open the price board, one row per good the shop may sell. */
public record BoardPayload(BlockPos pos, List<Row> rows) implements CustomPacketPayload {
    /** A good, its price on the board (0 if not on it), the lonja's price and what is in the storerooms. */
    public record Row(String goodId, long price, long lonja, int stock) {
        static final StreamCodec<RegistryFriendlyByteBuf, Row> CODEC = StreamCodec.composite(
                ByteBufCodecs.STRING_UTF8, Row::goodId, ByteBufCodecs.VAR_LONG, Row::price,
                ByteBufCodecs.VAR_LONG, Row::lonja, ByteBufCodecs.VAR_INT, Row::stock, Row::new);
    }

    public static final Type<BoardPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(BusyBusiness.MOD_ID, "board"));
    public static final StreamCodec<RegistryFriendlyByteBuf, BoardPayload> CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, BoardPayload::pos,
            Row.CODEC.apply(ByteBufCodecs.collection(ArrayList::new)), BoardPayload::rows,
            BoardPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
