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
public record SupplyPayload(int office, Component title, List<Component> lines, List<Offer> offers,
                            List<ShopOption> shops, List<ContractOption> contracts, Component message)
        implements CustomPacketPayload {
    /** A producer and a good: free units a day and today's price in cents. */
    public record Offer(String producer, String good, Component label, double free, long price) {}

    /** One of the company's counters. */
    public record ShopOption(long counter, Component label) {}

    /** A running contract that can still be ended with notice. */
    public record ContractOption(String id, Component label) {}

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
        buf.writeVarInt(lines.size());
        lines.forEach(l -> text(buf, l));
        buf.writeVarInt(offers.size());
        for (Offer o : offers) {
            buf.writeUtf(o.producer());
            buf.writeUtf(o.good());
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
            text(buf, c.label());
        }
        text(buf, message);
    }

    private static SupplyPayload read(RegistryFriendlyByteBuf buf) {
        int office = buf.readVarInt();
        Component title = text(buf);
        int n = buf.readVarInt();
        List<Component> lines = new ArrayList<>(n);
        for (int i = 0; i < n; i++) lines.add(text(buf));
        n = buf.readVarInt();
        List<Offer> offers = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            offers.add(new Offer(buf.readUtf(), buf.readUtf(), text(buf), buf.readDouble(), buf.readVarLong()));
        }
        n = buf.readVarInt();
        List<ShopOption> shops = new ArrayList<>(n);
        for (int i = 0; i < n; i++) shops.add(new ShopOption(buf.readLong(), text(buf)));
        n = buf.readVarInt();
        List<ContractOption> contracts = new ArrayList<>(n);
        for (int i = 0; i < n; i++) contracts.add(new ContractOption(buf.readUtf(), text(buf)));
        return new SupplyPayload(office, title, lines, offers, shops, contracts, text(buf));
    }

    @Override
    public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
