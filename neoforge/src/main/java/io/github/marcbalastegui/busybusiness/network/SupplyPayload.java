package io.github.marcbalastegui.busybusiness.network;

import io.github.marcbalastegui.busybusiness.BusyBusiness;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.List;

/**
 * Server to player: the suppliers at this agency (or town hall): what each producer of the village can still
 * promise, the company's shops to deliver to, and its contracts.
 */
public record SupplyPayload(int office, Component title, boolean townHall, List<Component> lines, List<Offer> offers,
                            List<ShopOption> shops, List<ContractOption> contracts, Component message)
        implements CustomPacketPayload {
    /**
     * A producer and a good: free units a day and today's price in cents; {@code trade} names the producer and
     * {@code label} says it all (tooltip).
     */
    public record Offer(String producer, String good, Component trade, Component label, double free, long price) {}

    /** One of the company's counters. */
    public record ShopOption(long counter, Component label) {}

    /**
     * One of the company's contracts: good, units a day (as text: "0.5"), producer, last day, status key
     * ("active", "suspended"...), whether notice can still be given, and the whole line (tooltip).
     */
    public record ContractOption(String id, String good, String units, Component trade, int endDay, String status,
                                 boolean canNotice, Component full) {}

    public static final Type<SupplyPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(BusyBusiness.MOD_ID, "supply"));
    public static final StreamCodec<RegistryFriendlyByteBuf, SupplyPayload> CODEC =
            StreamCodec.ofMember(SupplyPayload::write, SupplyPayload::read);

    private static void text(RegistryFriendlyByteBuf buf, Component c) {
        ComponentSerialization.STREAM_CODEC.encode(buf, c);
    }

    private static Component text(RegistryFriendlyByteBuf buf) {
        return ComponentSerialization.STREAM_CODEC.decode(buf);
    }

    private void write(RegistryFriendlyByteBuf buf) {
        buf.writeVarInt(office);
        text(buf, title);
        buf.writeBoolean(townHall);
        buf.writeVarInt(lines.size());
        lines.forEach(l -> text(buf, l));
        buf.writeVarInt(offers.size());
        for (Offer o : offers) {
            buf.writeUtf(o.producer());
            buf.writeUtf(o.good());
            text(buf, o.trade());
            text(buf, o.label());
            buf.writeDouble(o.free());
            buf.writeVarLong(o.price());
        }
        buf.writeVarInt(shops.size());
        for (ShopOption s : shops) {
            buf.writeLong(s.counter());
            text(buf, s.label());
        }
        buf.writeVarInt(contracts.size());
        for (ContractOption c : contracts) {
            buf.writeUtf(c.id());
            buf.writeUtf(c.good());
            buf.writeUtf(c.units());
            text(buf, c.trade());
            buf.writeVarInt(c.endDay());
            buf.writeUtf(c.status());
            buf.writeBoolean(c.canNotice());
            text(buf, c.full());
        }
        text(buf, message);
    }

    private static SupplyPayload read(RegistryFriendlyByteBuf buf) {
        int office = buf.readVarInt();
        Component title = text(buf);
        boolean townHall = buf.readBoolean();
        int n = buf.readVarInt();
        List<Component> lines = new ArrayList<>(n);
        for (int i = 0; i < n; i++) lines.add(text(buf));
        n = buf.readVarInt();
        List<Offer> offers = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            offers.add(new Offer(buf.readUtf(), buf.readUtf(), text(buf), text(buf), buf.readDouble(), buf.readVarLong()));
        }
        n = buf.readVarInt();
        List<ShopOption> shops = new ArrayList<>(n);
        for (int i = 0; i < n; i++) shops.add(new ShopOption(buf.readLong(), text(buf)));
        n = buf.readVarInt();
        List<ContractOption> contracts = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            contracts.add(new ContractOption(buf.readUtf(), buf.readUtf(), buf.readUtf(), text(buf), buf.readVarInt(),
                    buf.readUtf(), buf.readBoolean(), text(buf)));
        }
        return new SupplyPayload(office, title, townHall, lines, offers, shops, contracts, text(buf));
    }

    @Override
    public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
