package io.github.marcbalastegui.busybusiness.network;

import io.github.marcbalastegui.busybusiness.BusyBusiness;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.List;

/**
 * Server to player: open the counter (docs/GUI_TIENDA_Y_PAPELES.md). Yesterday's page and the shop's state as
 * data, for the receipt and the cards; {@code lines} keeps the same as text, for the tooltips.
 *
 * @param state     what the counter shows: OPEN (the shop), or why it cannot (no village, no company, not on own
 *                  land); TEXT only shows {@code lines} (the bankbook, until it has its own screen)
 * @param day       yesterday's page's day, or -1 if no day has passed with the shop open
 * @param customers how many different villagers came by that day
 * @param premises  "stall" or "plot", or "" without premises
 * @param reach     share of customers who pass by, in %
 * @param presence  how much of today the owner has been at the counter, in %
 * @param hasBook   whether the company has a cash book (the button opens it)
 */
public record CounterPayload(BlockPos pos, Component title, List<Component> lines, State state, int day,
                             int customers,
                             List<Sale> sales, List<Comment> comments, String premises, Component zone, int reach,
                             int presence, List<String> sectors, List<Note> notes, boolean hasBook,
                             Component premisesLine, Component presenceLine, Component sectorsLine,
                             List<Component> pageLines)
        implements CustomPacketPayload {

    public enum State { OPEN, NO_VILLAGE, REGISTER_FIRST, NO_PREMISES, TEXT }

    /** A good sold yesterday: units and what it brought, in cents. */
    public record Sale(String goodId, int units, long cents) {}

    /**
     * What customers said: the reaction (a key under "busybusiness.comment."), the good, the customers' profession
     * ("" if they had different ones) and how many said it.
     */
    public record Comment(String reaction, String goodId, String professionId, int count) {
        public boolean good() { return reaction.equalsIgnoreCase("fair_deal"); }
    }

    /**
     * A supplier's note: the good, who (their trade), what happened (a key under "busybusiness.counter.note."),
     * its figure (units or money) and the full line for the tooltip.
     */
    public record Note(String goodId, Component trade, String kind, String amount, Component full) {}

    /** Only lines of text, in a plain list. */
    public static CounterPayload text(BlockPos pos, Component title, List<Component> lines) {
        return new CounterPayload(pos, title, lines, State.TEXT, -1, 0, List.of(), List.of(), "", Component.empty(), 0,
                0, List.of(), List.of(), false, Component.empty(), Component.empty(), Component.empty(), List.of());
    }

    public static final Type<CounterPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(BusyBusiness.MOD_ID, "counter"));
    public static final StreamCodec<RegistryFriendlyByteBuf, CounterPayload> CODEC =
            StreamCodec.ofMember(CounterPayload::write, CounterPayload::read);

    private static void text(RegistryFriendlyByteBuf buf, Component c) {
        ComponentSerialization.STREAM_CODEC.encode(buf, c);
    }

    private static Component text(RegistryFriendlyByteBuf buf) {
        return ComponentSerialization.STREAM_CODEC.decode(buf);
    }

    private static void texts(RegistryFriendlyByteBuf buf, List<Component> list) {
        buf.writeVarInt(list.size());
        list.forEach(c -> text(buf, c));
    }

    private static List<Component> texts(RegistryFriendlyByteBuf buf) {
        int n = buf.readVarInt();
        List<Component> out = new ArrayList<>(n);
        for (int i = 0; i < n; i++) out.add(text(buf));
        return out;
    }

    private void write(RegistryFriendlyByteBuf buf) {
        buf.writeBlockPos(pos);
        text(buf, title);
        texts(buf, lines);
        buf.writeVarInt(state.ordinal());
        buf.writeVarInt(day + 1);
        buf.writeVarInt(customers);
        buf.writeVarInt(sales.size());
        for (Sale s : sales) {
            buf.writeUtf(s.goodId());
            buf.writeVarInt(s.units());
            buf.writeVarLong(s.cents());
        }
        buf.writeVarInt(comments.size());
        for (Comment c : comments) {
            buf.writeUtf(c.reaction());
            buf.writeUtf(c.goodId());
            buf.writeUtf(c.professionId());
            buf.writeVarInt(c.count());
        }
        buf.writeUtf(premises);
        text(buf, zone);
        buf.writeVarInt(reach);
        buf.writeVarInt(presence);
        buf.writeVarInt(sectors.size());
        sectors.forEach(buf::writeUtf);
        buf.writeVarInt(notes.size());
        for (Note n : notes) {
            buf.writeUtf(n.goodId());
            text(buf, n.trade());
            buf.writeUtf(n.kind());
            buf.writeUtf(n.amount());
            text(buf, n.full());
        }
        buf.writeBoolean(hasBook);
        text(buf, premisesLine);
        text(buf, presenceLine);
        text(buf, sectorsLine);
        texts(buf, pageLines);
    }

    private static CounterPayload read(RegistryFriendlyByteBuf buf) {
        BlockPos pos = buf.readBlockPos();
        Component title = text(buf);
        List<Component> lines = texts(buf);
        State state = State.values()[buf.readVarInt()];
        int day = buf.readVarInt() - 1;
        int customers = buf.readVarInt();
        int n = buf.readVarInt();
        List<Sale> sales = new ArrayList<>(n);
        for (int i = 0; i < n; i++) sales.add(new Sale(buf.readUtf(), buf.readVarInt(), buf.readVarLong()));
        n = buf.readVarInt();
        List<Comment> comments = new ArrayList<>(n);
        for (int i = 0; i < n; i++) comments.add(new Comment(buf.readUtf(), buf.readUtf(), buf.readUtf(), buf.readVarInt()));
        String premises = buf.readUtf();
        Component zone = text(buf);
        int reach = buf.readVarInt();
        int presence = buf.readVarInt();
        n = buf.readVarInt();
        List<String> sectors = new ArrayList<>(n);
        for (int i = 0; i < n; i++) sectors.add(buf.readUtf());
        n = buf.readVarInt();
        List<Note> notes = new ArrayList<>(n);
        for (int i = 0; i < n; i++) notes.add(new Note(buf.readUtf(), text(buf), buf.readUtf(), buf.readUtf(), text(buf)));
        boolean hasBook = buf.readBoolean();
        Component premisesLine = text(buf);
        Component presenceLine = text(buf);
        Component sectorsLine = text(buf);
        return new CounterPayload(pos, title, lines, state, day, customers, sales, comments, premises, zone, reach, presence,
                sectors, notes, hasBook, premisesLine, presenceLine, sectorsLine, texts(buf));
    }

    @Override
    public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
