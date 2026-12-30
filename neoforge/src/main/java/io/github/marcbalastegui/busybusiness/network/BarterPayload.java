package io.github.marcbalastegui.busybusiness.network;

import io.github.marcbalastegui.busybusiness.BusyBusiness;
import io.github.marcbalastegui.busybusiness.core.tribe.Deal;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.List;

/**
 * Server to player: the barter of the tribe. What they want and what they have and, once something is offered, what they
 * would give for it.
 *
 * @param trader  the entity
 * @param trust   from 0 to 100
 * @param good    what is being offered, or empty, and how many
 * @param message the answer to what was done last, or empty
 */
public record BarterPayload(int trader, int trust, List<Wanted> wants, List<Has> has, String good, int units, List<Deal> deals,
                            Component message) implements CustomPacketPayload {
    /** @param tired from 0 to 100, how sick of it they are; {@code carried}, how many the player has on them */
    public record Wanted(String good, int tired, int carried) {}

    public record Has(String good, int stock) {}

    public static final Type<BarterPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(BusyBusiness.MOD_ID, "barter"));
    public static final StreamCodec<RegistryFriendlyByteBuf, BarterPayload> CODEC = StreamCodec.ofMember(BarterPayload::write, BarterPayload::read);

    private void write(RegistryFriendlyByteBuf buf) {
        buf.writeVarInt(trader);
        buf.writeVarInt(trust);
        buf.writeCollection(wants, (b, w) -> {
            b.writeUtf(w.good());
            b.writeVarInt(w.tired());
            b.writeVarInt(w.carried());
        });
        buf.writeCollection(has, (b, h) -> {
            b.writeUtf(h.good());
            b.writeVarInt(h.stock());
        });
        buf.writeUtf(good);
        buf.writeVarInt(units);
        buf.writeCollection(deals, (b, d) -> {
            b.writeVarInt(d.takes());
            b.writeUtf(d.ware());
            b.writeVarInt(d.gives());
        });
        ComponentSerialization.STREAM_CODEC.encode(buf, message);
    }

    private static BarterPayload read(RegistryFriendlyByteBuf buf) {
        int trader = buf.readVarInt(), trust = buf.readVarInt();
        List<Wanted> wants = buf.readList(b -> new Wanted(b.readUtf(), b.readVarInt(), b.readVarInt()));
        List<Has> has = buf.readList(b -> new Has(b.readUtf(), b.readVarInt()));
        String good = buf.readUtf();
        int units = buf.readVarInt();
        return new BarterPayload(trader, trust, wants, has, good, units, buf.readList(b -> new Deal(good, b.readVarInt(), b.readUtf(), b.readVarInt())),
                ComponentSerialization.STREAM_CODEC.decode(buf));
    }

    @Override
    public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
