package io.github.marcbalastegui.busybusiness.network;

import io.github.marcbalastegui.busybusiness.BusyBusiness;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Server to player: a supply contract read from its paper copy (docs/GUI_TIENDA_Y_PAPELES.md), with what only the
 * server knows: the price a week and whether it still runs.
 *
 * @param units        units a day, or a week for a producer company
 * @param professionId the supplier's profession ("" if gone, or a company)
 * @param producer     the producer company's type ("farm", "bakery"...), or "" for a villager
 * @param weekly       what a week costs at today's market price, in cents
 * @param status       "active", "suspended", "ended", "rescinded" or "gone" (the supplier is no longer there)
 */
public record ContractPayload(String company, String goodId, String units, String professionId, String producer, Component trade,
                              int from, int to, long weekly, String status) implements CustomPacketPayload {
    public static final Type<ContractPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(BusyBusiness.MOD_ID, "contract"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ContractPayload> CODEC =
            StreamCodec.ofMember(ContractPayload::write, ContractPayload::read);

    public boolean running() { return status.equals("active") || status.equals("suspended"); }

    private void write(RegistryFriendlyByteBuf buf) {
        buf.writeUtf(company);
        buf.writeUtf(goodId);
        buf.writeUtf(units);
        buf.writeUtf(professionId);
        buf.writeUtf(producer);
        ComponentSerialization.STREAM_CODEC.encode(buf, trade);
        buf.writeVarInt(from);
        buf.writeVarInt(to);
        buf.writeVarLong(weekly);
        buf.writeUtf(status);
    }

    private static ContractPayload read(RegistryFriendlyByteBuf buf) {
        return new ContractPayload(buf.readUtf(), buf.readUtf(), buf.readUtf(), buf.readUtf(), buf.readUtf(),
                ComponentSerialization.STREAM_CODEC.decode(buf), buf.readVarInt(), buf.readVarInt(), buf.readVarLong(),
                buf.readUtf());
    }

    @Override
    public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
