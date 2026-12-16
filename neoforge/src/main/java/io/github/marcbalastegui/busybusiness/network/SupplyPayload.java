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
import java.util.function.Function;

/**
 * Server to player: the suppliers at this agency (or town hall): the village's producers as a contact book, the
 * company's shops to deliver to, and its contracts.
 */
public record SupplyPayload(int office, boolean townHall, List<Component> lines, List<Contact> contacts,
                            List<ShopOption> shops, List<ContractOption> contracts, Component message)
        implements CustomPacketPayload {
    /**
     * Who a supplier is, to draw and name it.
     *
     * @param company      the producer company's type ("farm", "bakery"...), or "" for a villager
     * @param professionId the villager's trade ("" for a company or if gone)
     */
    public record Who(String company, String professionId, Component name) {
        public boolean isCompany() { return !company.isEmpty(); }
    }

    /**
     * Somebody to sign with.
     *
     * @param where      where the villager is now, to tell two of the same trade apart
     * @param commission the office's commission, as a share of the first week
     * @param breakdown  first day of the breakdown that is coming or going on, or -1
     */
    public record Contact(String id, Who who, Component where, double commission, int breakdown, List<Offer> offers) {}

    /**
     * A good they sell.
     *
     * @param free      units a day they can still promise
     * @param offered   units a day they have for businesses in all
     * @param price     today's price of a unit, in cents, without discount
     * @param lot       units in a lot (1 for a villager)
     * @param minWeekly least units a week a contract buys (0 for a villager)
     * @param tiers     volume discounts, lowest first (none for a villager)
     */
    public record Offer(String good, String sector, double free, double offered, long price, int lot, int minWeekly,
                        List<Tier> tiers) {
        /** The discount for buying this many units a week. */
        public double rate(double weekly) {
            double rate = 0;
            for (Tier t : tiers) if (weekly >= t.fromWeekly() - 1e-6) rate = t.rate();
            return rate;
        }
    }

    /** From this many units a week, this discount. */
    public record Tier(int fromWeekly, double rate) {}

    /** One of the company's counters; the label is where it is. */
    public record ShopOption(long counter, Component label) {}

    /**
     * One of the company's contracts: good, units a week (as text: "3.5"), supplier, last day, status key
     * ("active", "suspended"...), what has come so far, what is owed and not billed yet, in cents, and whether
     * notice can still be given.
     */
    public record ContractOption(String id, String good, String weekly, Who who, int startDay, int endDay,
                                 String status, int delivered, long owed, boolean canNotice) {
        public boolean running() { return status.equals("active") || status.equals("suspended"); }
    }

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

    private static <T> List<T> list(RegistryFriendlyByteBuf buf, Function<RegistryFriendlyByteBuf, T> one) {
        int n = buf.readVarInt();
        List<T> out = new ArrayList<>();
        for (int i = 0; i < n; i++) out.add(one.apply(buf));
        return out;
    }

    private static void who(RegistryFriendlyByteBuf buf, Who w) {
        buf.writeUtf(w.company());
        buf.writeUtf(w.professionId());
        text(buf, w.name());
    }

    private static Who who(RegistryFriendlyByteBuf buf) {
        return new Who(buf.readUtf(), buf.readUtf(), text(buf));
    }

    private void write(RegistryFriendlyByteBuf buf) {
        buf.writeVarInt(office);
        buf.writeBoolean(townHall);
        buf.writeVarInt(lines.size());
        lines.forEach(l -> text(buf, l));
        buf.writeVarInt(contacts.size());
        for (Contact c : contacts) {
            buf.writeUtf(c.id());
            who(buf, c.who());
            text(buf, c.where());
            buf.writeDouble(c.commission());
            buf.writeInt(c.breakdown());
            buf.writeVarInt(c.offers().size());
            for (Offer o : c.offers()) {
                buf.writeUtf(o.good());
                buf.writeUtf(o.sector());
                buf.writeDouble(o.free());
                buf.writeDouble(o.offered());
                buf.writeVarLong(o.price());
                buf.writeVarInt(o.lot());
                buf.writeVarInt(o.minWeekly());
                buf.writeVarInt(o.tiers().size());
                for (Tier t : o.tiers()) {
                    buf.writeVarInt(t.fromWeekly());
                    buf.writeDouble(t.rate());
                }
            }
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
            buf.writeUtf(c.weekly());
            who(buf, c.who());
            buf.writeVarInt(c.startDay());
            buf.writeVarInt(c.endDay());
            buf.writeUtf(c.status());
            buf.writeVarInt(c.delivered());
            buf.writeVarLong(c.owed());
            buf.writeBoolean(c.canNotice());
        }
        text(buf, message);
    }

    private static SupplyPayload read(RegistryFriendlyByteBuf buf) {
        return new SupplyPayload(buf.readVarInt(), buf.readBoolean(), list(buf, SupplyPayload::text),
                list(buf, b -> new Contact(b.readUtf(), who(b), text(b), b.readDouble(), b.readInt(),
                        list(b, o -> new Offer(o.readUtf(), o.readUtf(), o.readDouble(), o.readDouble(), o.readVarLong(),
                                o.readVarInt(), o.readVarInt(),
                                list(o, t -> new Tier(t.readVarInt(), t.readDouble())))))),
                list(buf, b -> new ShopOption(b.readLong(), text(b))),
                list(buf, b -> new ContractOption(b.readUtf(), b.readUtf(), b.readUtf(), who(b), b.readVarInt(),
                        b.readVarInt(), b.readUtf(), b.readVarInt(), b.readVarLong(), b.readBoolean())),
                text(buf));
    }

    @Override
    public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
