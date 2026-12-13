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
 * Server to player: open the bank at this banker (docs/GUI_OFICINAS.md). The figures come as data so the screen
 * can draw the passbook; {@code hints} are sentences for tooltips. Money in cents.
 *
 * @param banker       the banker's entity id (to answer and to draw him)
 * @param stage        no company yet, no account yet, or an account
 * @param hints        explanations (why there is no account yet, the letter, the grant), for tooltips
 * @param balance      the account's balance
 * @param loanLeft     what the active unsecured loan still asks (0 if none)
 * @param loanWeeks    its installments still to pay
 * @param pledged      plots backing a mortgage, one line each
 * @param rating       the bank's trust in emeralds, 0 to 5 (GOOD 5, NORMAL 3, BAD 1, DEFAULTER 0), -1 if none
 * @param ratingName   the rating's name, for its tooltip
 * @param openBills    bills not paid yet, one line each (tooltip)
 * @param entries      the passbook, oldest first
 * @param carried      emeralds the player carries
 * @param offerMax     most the bank lends now without security (0 if nothing)
 * @param offerWeeks   longest term of that loan
 * @param offerRate    its flat interest (0.25: repay 125 for 100)
 * @param repayCost    what repaying the active loan costs today (0 if none)
 * @param mortgages    plots that can back a mortgage, with the offer for each
 * @param bankbookFee  a new bankbook's price
 * @param message      the answer to what the player just did (empty if nothing)
 */
public record BankPayload(int banker, Component title, Stage stage, List<Component> hints, long balance,
                          long loanLeft, int loanWeeks, List<Component> pledged, int rating, Component ratingName,
                          List<Component> openBills, List<Entry> entries, int carried, long offerMax, int offerWeeks,
                          double offerRate, long repayCost, List<Mortgage> mortgages, long bankbookFee,
                          Component message) implements CustomPacketPayload {
    public enum Stage { NO_COMPANY, NO_ACCOUNT, ACCOUNT }

    /** A passbook line: short concept, the whole one (tooltip), signed amount (0 for a note) and day. */
    public record Entry(Component concept, Component full, long amount, int day) {}

    /** A plot that can back a mortgage and what the bank offers on it. */
    public record Mortgage(String plot, Component label, long max, int weeks, double rate) {}

    public static final Type<BankPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(BusyBusiness.MOD_ID, "bank"));
    public static final StreamCodec<RegistryFriendlyByteBuf, BankPayload> CODEC =
            StreamCodec.ofMember(BankPayload::write, BankPayload::read);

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
        buf.writeVarInt(banker);
        text(buf, title);
        buf.writeVarInt(stage.ordinal());
        texts(buf, hints);
        buf.writeLong(balance); // may be negative
        buf.writeVarLong(loanLeft);
        buf.writeVarInt(loanWeeks);
        texts(buf, pledged);
        buf.writeVarInt(rating + 1);
        text(buf, ratingName);
        texts(buf, openBills);
        buf.writeVarInt(entries.size());
        for (Entry e : entries) {
            text(buf, e.concept());
            text(buf, e.full());
            buf.writeLong(e.amount());
            buf.writeVarInt(e.day());
        }
        buf.writeVarInt(carried);
        buf.writeVarLong(offerMax);
        buf.writeVarInt(offerWeeks);
        buf.writeDouble(offerRate);
        buf.writeVarLong(repayCost);
        buf.writeVarInt(mortgages.size());
        for (Mortgage m : mortgages) {
            buf.writeUtf(m.plot());
            text(buf, m.label());
            buf.writeVarLong(m.max());
            buf.writeVarInt(m.weeks());
            buf.writeDouble(m.rate());
        }
        buf.writeVarLong(bankbookFee);
        text(buf, message);
    }

    private static BankPayload read(RegistryFriendlyByteBuf buf) {
        int banker = buf.readVarInt();
        Component title = text(buf);
        Stage stage = Stage.values()[buf.readVarInt()];
        List<Component> hints = texts(buf);
        long balance = buf.readLong();
        long loanLeft = buf.readVarLong();
        int loanWeeks = buf.readVarInt();
        List<Component> pledged = texts(buf);
        int rating = buf.readVarInt() - 1;
        Component ratingName = text(buf);
        List<Component> openBills = texts(buf);
        int n = buf.readVarInt();
        List<Entry> entries = new ArrayList<>(n);
        for (int i = 0; i < n; i++) entries.add(new Entry(text(buf), text(buf), buf.readLong(), buf.readVarInt()));
        int carried = buf.readVarInt();
        long offerMax = buf.readVarLong();
        int offerWeeks = buf.readVarInt();
        double offerRate = buf.readDouble();
        long repayCost = buf.readVarLong();
        n = buf.readVarInt();
        List<Mortgage> mortgages = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            mortgages.add(new Mortgage(buf.readUtf(), text(buf), buf.readVarLong(), buf.readVarInt(), buf.readDouble()));
        }
        long fee = buf.readVarLong();
        return new BankPayload(banker, title, stage, hints, balance, loanLeft, loanWeeks, pledged, rating, ratingName,
                openBills, entries, carried, offerMax, offerWeeks, offerRate, repayCost, mortgages, fee, text(buf));
    }

    @Override
    public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
