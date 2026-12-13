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
 * Server to player: the bankbook in the hand (docs/GUI_TIENDA_Y_PAPELES.md), the account as the bank keeps it.
 *
 * @param bell      the bank's village ("x, y, z")
 * @param loanLeft  what is left of the unsecured loan, in cents (0: none)
 * @param loanWeeks its installments left
 * @param loanWeekly its next installment
 * @param pledged   the mortgages, one line each
 * @param debits    what is paid by direct debit, and to whom
 * @param openBills the bills not yet paid
 * @param entries   the movements, oldest first
 * @param voided    an old bankbook: the account has a newer one
 */
public record BankbookPayload(Component company, String bell, long balance, long loanLeft, int loanWeeks,
                              long loanWeekly, List<Component> pledged, List<Debit> debits, List<Component> openBills,
                              List<Entry> entries, boolean voided) implements CustomPacketPayload {
    /** A direct debit: an item that stands for it and who it is paid to. */
    public record Debit(String itemId, Component who) {}

    /** A movement: day, short concept, the full line (tooltip) and the amount in cents. */
    public record Entry(int day, Component concept, Component full, long amount) {}

    public static final Type<BankbookPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(BusyBusiness.MOD_ID, "bankbook"));
    public static final StreamCodec<RegistryFriendlyByteBuf, BankbookPayload> CODEC =
            StreamCodec.ofMember(BankbookPayload::write, BankbookPayload::read);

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
        text(buf, company);
        buf.writeUtf(bell);
        buf.writeLong(balance);
        buf.writeVarLong(loanLeft);
        buf.writeVarInt(loanWeeks);
        buf.writeVarLong(loanWeekly);
        texts(buf, pledged);
        buf.writeVarInt(debits.size());
        for (Debit d : debits) {
            buf.writeUtf(d.itemId());
            text(buf, d.who());
        }
        texts(buf, openBills);
        buf.writeVarInt(entries.size());
        for (Entry e : entries) {
            buf.writeVarInt(e.day());
            text(buf, e.concept());
            text(buf, e.full());
            buf.writeLong(e.amount());
        }
        buf.writeBoolean(voided);
    }

    private static BankbookPayload read(RegistryFriendlyByteBuf buf) {
        Component company = text(buf);
        String bell = buf.readUtf();
        long balance = buf.readLong();
        long loanLeft = buf.readVarLong();
        int loanWeeks = buf.readVarInt();
        long loanWeekly = buf.readVarLong();
        List<Component> pledged = texts(buf);
        int n = buf.readVarInt();
        List<Debit> debits = new ArrayList<>(n);
        for (int i = 0; i < n; i++) debits.add(new Debit(buf.readUtf(), text(buf)));
        List<Component> openBills = texts(buf);
        n = buf.readVarInt();
        List<Entry> entries = new ArrayList<>(n);
        for (int i = 0; i < n; i++) entries.add(new Entry(buf.readVarInt(), text(buf), text(buf), buf.readLong()));
        return new BankbookPayload(company, bell, balance, loanLeft, loanWeeks, loanWeekly, pledged, debits, openBills,
                entries, buf.readBoolean());
    }

    @Override
    public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
