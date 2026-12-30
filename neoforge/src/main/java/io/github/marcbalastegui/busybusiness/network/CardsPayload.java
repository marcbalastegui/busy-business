package io.github.marcbalastegui.busybusiness.network;

import io.github.marcbalastegui.busybusiness.BusyBusiness;
import io.github.marcbalastegui.busybusiness.core.saloon.CardTable;
import io.github.marcbalastegui.busybusiness.world.CardGame;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Server to who is near: how the card game of the saloon goes.
 *
 * @param table    the post of the table
 * @param looks    which way the player who plays looks
 * @param yours    whether it is who gets this that plays
 * @param question to be sent back with the answer
 * @param options  what they can answer, a bit for each; 0 if they are asked nothing
 * @param until    when it is too late to answer, in game time
 * @param owed     what it costs whose turn it is to stay in
 * @param mine     the card of who gets this, if they play and have one
 * @param live     who is still in the hand, a bit for each seat
 * @param cards    those turned up, 0 for the rest
 * @param turn     whose it is, or -1
 * @param line     what has just happened
 * @param over     whether the game has ended
 */
public record CardsPayload(BlockPos table, Direction looks, boolean yours, CardGame.Phase phase, int question, int options, long until, int pot, int owed,
                           int mine, int hand, int live, int[] cards, int turn, Component line, boolean over) implements CustomPacketPayload {
    public static final Type<CardsPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(BusyBusiness.MOD_ID, "cards"));
    public static final StreamCodec<RegistryFriendlyByteBuf, CardsPayload> CODEC = StreamCodec.ofMember(CardsPayload::write, CardsPayload::read);

    private void write(RegistryFriendlyByteBuf buf) {
        buf.writeBlockPos(table);
        buf.writeEnum(looks);
        buf.writeBoolean(yours);
        buf.writeEnum(phase);
        buf.writeVarInt(question);
        buf.writeVarInt(options);
        buf.writeVarLong(until);
        buf.writeVarInt(pot);
        buf.writeVarInt(owed);
        buf.writeVarInt(mine);
        buf.writeVarInt(hand);
        buf.writeVarInt(live);
        buf.writeVarIntArray(cards);
        buf.writeVarInt(turn + 1);
        ComponentSerialization.STREAM_CODEC.encode(buf, line);
        buf.writeBoolean(over);
    }

    private static CardsPayload read(RegistryFriendlyByteBuf buf) {
        return new CardsPayload(buf.readBlockPos(), buf.readEnum(Direction.class), buf.readBoolean(), buf.readEnum(CardGame.Phase.class), buf.readVarInt(),
                buf.readVarInt(), buf.readVarLong(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt(),
                buf.readVarIntArray(CardTable.SEATS), buf.readVarInt() - 1, ComponentSerialization.STREAM_CODEC.decode(buf), buf.readBoolean());
    }

    @Override
    public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
