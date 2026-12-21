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
 * Server to player: open the town hall at this mayor (docs/GUI_OFICINAS.md): the village's map (zones around the
 * bell, the land already held, villagers' beds and workstations), the player's boundary stones as deeds to sign,
 * the counters that could have a stall, and the company's land. Money in cents; coordinates are blocks.
 *
 * @param mayor         the mayor's entity id
 * @param treasury      the village's treasury
 * @param bellX         the bell, centre of the map
 * @param centreRadius  the centre's radius (zones are circles around the bell)
 * @param quarterRadius the quarter's radius
 * @param zonePrices    price per block in the centre, quarter and outskirts
 * @param stallRent     a stall's weekly rent
 * @param freeStalls    stalls still free
 * @param stallCount    stalls the village has
 * @param agency        the town hall acts as agency here (the bookmark to the agency shows)
 * @param hasCompany    the player has a company in this village
 * @param hints         longer sentences (no account, debts, papers on their way), for tooltips
 * @param land          every piece of land held in the village
 * @param points        villagers' beds and workstations (and the like), which no plot may cover
 * @param deeds         the rectangles of the player's boundary stones, as deeds to sign
 * @param counters      the stalls to rent: the market's or, without one, round the player's counters
 * @param message       the answer to what the player just did (empty if nothing)
 */
public record TownHallPayload(int mayor, Component title, long treasury, int bellX, int bellZ, int centreRadius,
                              int quarterRadius, List<Long> zonePrices, long stallRent, int freeStalls, int stallCount,
                              boolean agency, boolean hasCompany, List<Component> hints, List<Land> land,
                              List<Point> points, List<Deed> deeds, List<Counter> counters, Component message)
        implements CustomPacketPayload {
    /**
     * Land held: whose ({@code mine}), what it is, who holds it ({@code holder}, for its tooltip) and, if it is the
     * player's, what can be done with it.
     *
     * @param id        the plot's id (to leave or sell it)
     * @param stall     a stall (else a plot)
     * @param zone      its zone's key ("centre", "quarter", "outskirts")
     * @param tax       weekly rent or tax
     * @param sellPrice what the town hall pays for it back (0 for a stall)
     * @param failedTax tax bills that failed for good
     * @param pledged   it backs a mortgage
     * @param leaving   the day the player leaves this stall, or -1
     */
    public record Land(String id, int x1, int z1, int x2, int z2, boolean mine, boolean stall, Component holder,
                       String zone, long tax, long sellPrice, int failedTax, boolean pledged, int leaving) {}

    /** A bed or workstation of a villager. */
    public record Point(int x, int z) {}

    /**
     * The land between four of the player's boundary stones.
     *
     * @param why        why it cannot be bought (empty if it can)
     * @param readyDay   the day the paper is done, or -1 if at once
     */
    public record Deed(int x1, int z1, int x2, int z2, String zone, long price, long tax, long commission,
                       int readyDay, Component why) {}

    /** A free stall of the market or, without a market, one of the player's counters without premises. */
    public record Counter(long pos, int x, int z, String zone, long commission, int readyDay) {}

    public static final Type<TownHallPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(BusyBusiness.MOD_ID, "town_hall"));
    public static final StreamCodec<RegistryFriendlyByteBuf, TownHallPayload> CODEC =
            StreamCodec.ofMember(TownHallPayload::write, TownHallPayload::read);

    private static void text(RegistryFriendlyByteBuf buf, Component c) {
        ComponentSerialization.STREAM_CODEC.encode(buf, c);
    }

    private static Component text(RegistryFriendlyByteBuf buf) {
        return ComponentSerialization.STREAM_CODEC.decode(buf);
    }

    private void write(RegistryFriendlyByteBuf buf) {
        buf.writeVarInt(mayor);
        text(buf, title);
        buf.writeLong(treasury);
        buf.writeInt(bellX);
        buf.writeInt(bellZ);
        buf.writeVarInt(centreRadius);
        buf.writeVarInt(quarterRadius);
        buf.writeVarInt(zonePrices.size());
        zonePrices.forEach(buf::writeVarLong);
        buf.writeVarLong(stallRent);
        buf.writeVarInt(freeStalls);
        buf.writeVarInt(stallCount);
        buf.writeBoolean(agency);
        buf.writeBoolean(hasCompany);
        buf.writeVarInt(hints.size());
        hints.forEach(h -> text(buf, h));
        buf.writeVarInt(land.size());
        for (Land l : land) {
            buf.writeUtf(l.id());
            buf.writeInt(l.x1());
            buf.writeInt(l.z1());
            buf.writeInt(l.x2());
            buf.writeInt(l.z2());
            buf.writeBoolean(l.mine());
            buf.writeBoolean(l.stall());
            text(buf, l.holder());
            buf.writeUtf(l.zone());
            buf.writeVarLong(l.tax());
            buf.writeVarLong(l.sellPrice());
            buf.writeVarInt(l.failedTax());
            buf.writeBoolean(l.pledged());
            buf.writeInt(l.leaving());
        }
        buf.writeVarInt(points.size());
        for (Point p : points) {
            buf.writeInt(p.x());
            buf.writeInt(p.z());
        }
        buf.writeVarInt(deeds.size());
        for (Deed d : deeds) {
            buf.writeInt(d.x1());
            buf.writeInt(d.z1());
            buf.writeInt(d.x2());
            buf.writeInt(d.z2());
            buf.writeUtf(d.zone());
            buf.writeVarLong(d.price());
            buf.writeVarLong(d.tax());
            buf.writeVarLong(d.commission());
            buf.writeInt(d.readyDay());
            text(buf, d.why());
        }
        buf.writeVarInt(counters.size());
        for (Counter c : counters) {
            buf.writeLong(c.pos());
            buf.writeInt(c.x());
            buf.writeInt(c.z());
            buf.writeUtf(c.zone());
            buf.writeVarLong(c.commission());
            buf.writeInt(c.readyDay());
        }
        text(buf, message);
    }

    private static TownHallPayload read(RegistryFriendlyByteBuf buf) {
        int mayor = buf.readVarInt();
        Component title = text(buf);
        long treasury = buf.readLong();
        int bellX = buf.readInt();
        int bellZ = buf.readInt();
        int centre = buf.readVarInt();
        int quarter = buf.readVarInt();
        int n = buf.readVarInt();
        List<Long> prices = new ArrayList<>(n);
        for (int i = 0; i < n; i++) prices.add(buf.readVarLong());
        long stallRent = buf.readVarLong();
        int free = buf.readVarInt();
        int count = buf.readVarInt();
        boolean agency = buf.readBoolean();
        boolean hasCompany = buf.readBoolean();
        n = buf.readVarInt();
        List<Component> hints = new ArrayList<>(n);
        for (int i = 0; i < n; i++) hints.add(text(buf));
        n = buf.readVarInt();
        List<Land> land = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            land.add(new Land(buf.readUtf(), buf.readInt(), buf.readInt(), buf.readInt(), buf.readInt(),
                    buf.readBoolean(), buf.readBoolean(), text(buf), buf.readUtf(), buf.readVarLong(),
                    buf.readVarLong(), buf.readVarInt(), buf.readBoolean(), buf.readInt()));
        }
        n = buf.readVarInt();
        List<Point> points = new ArrayList<>(n);
        for (int i = 0; i < n; i++) points.add(new Point(buf.readInt(), buf.readInt()));
        n = buf.readVarInt();
        List<Deed> deeds = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            deeds.add(new Deed(buf.readInt(), buf.readInt(), buf.readInt(), buf.readInt(), buf.readUtf(),
                    buf.readVarLong(), buf.readVarLong(), buf.readVarLong(), buf.readInt(), text(buf)));
        }
        n = buf.readVarInt();
        List<Counter> counters = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            counters.add(new Counter(buf.readLong(), buf.readInt(), buf.readInt(), buf.readUtf(), buf.readVarLong(),
                    buf.readInt()));
        }
        return new TownHallPayload(mayor, title, treasury, bellX, bellZ, centre, quarter, prices, stallRent, free,
                count, agency, hasCompany, hints, land, points, deeds, counters, text(buf));
    }

    @Override
    public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
