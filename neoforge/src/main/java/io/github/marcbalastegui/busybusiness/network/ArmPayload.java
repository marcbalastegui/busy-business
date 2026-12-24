package io.github.marcbalastegui.busybusiness.network;

import io.github.marcbalastegui.busybusiness.BusyBusiness;
import io.github.marcbalastegui.busybusiness.world.ArmWrestle;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Server to who is near: how the arm wrestling goes.
 *
 * @param him    the beerman's entity id
 * @param player the player's
 * @param table  the post of the table between them
 * @param looks  which way the player looks
 * @param lean   from -1, his, to 1, the player's
 * @param at     when the next beat is, in game time
 * @param beat   what it is, as far as it can be seen
 * @param over   whether it has ended
 */
public record ArmPayload(int him, int player, BlockPos table, Direction looks, float lean, long at, ArmWrestle.Beat beat,
                         boolean over) implements CustomPacketPayload {
    public static final Type<ArmPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(BusyBusiness.MOD_ID, "arm"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ArmPayload> CODEC = StreamCodec.ofMember(ArmPayload::write, ArmPayload::read);

    private void write(RegistryFriendlyByteBuf buf) {
        buf.writeVarInt(him);
        buf.writeVarInt(player);
        buf.writeBlockPos(table);
        buf.writeEnum(looks);
        buf.writeFloat(lean);
        buf.writeVarLong(at);
        buf.writeEnum(beat);
        buf.writeBoolean(over);
    }

    private static ArmPayload read(RegistryFriendlyByteBuf buf) {
        return new ArmPayload(buf.readVarInt(), buf.readVarInt(), buf.readBlockPos(), buf.readEnum(Direction.class),
                buf.readFloat(), buf.readVarLong(), buf.readEnum(ArmWrestle.Beat.class), buf.readBoolean());
    }

    @Override
    public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
