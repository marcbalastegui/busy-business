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
 * Server to player: the company's cash book (DESIGN.md 4.9), already worded. Each page is a day or a weekly
 * summary, oldest first; the player's side translates the lines and spreads them over the book's pages.
 *
 * @param pages each page: its heading and its lines
 */
public record CashBookPayload(Component title, boolean accountant, List<Page> pages) implements CustomPacketPayload {
    /** A page: a day or a week. {@code summary} marks a weekly summary. */
    public record Page(Component heading, boolean summary, List<Component> lines) {}

    public static final Type<CashBookPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(BusyBusiness.MOD_ID, "cash_book"));
    public static final StreamCodec<RegistryFriendlyByteBuf, CashBookPayload> CODEC =
            StreamCodec.ofMember(CashBookPayload::write, CashBookPayload::read);

    private void write(RegistryFriendlyByteBuf buf) {
        ComponentSerialization.STREAM_CODEC.encode(buf, title);
        buf.writeBoolean(accountant);
        buf.writeVarInt(pages.size());
        for (Page p : pages) {
            ComponentSerialization.STREAM_CODEC.encode(buf, p.heading());
            buf.writeBoolean(p.summary());
            buf.writeVarInt(p.lines().size());
            p.lines().forEach(l -> ComponentSerialization.STREAM_CODEC.encode(buf, l));
        }
    }

    private static CashBookPayload read(RegistryFriendlyByteBuf buf) {
        Component title = ComponentSerialization.STREAM_CODEC.decode(buf);
        boolean accountant = buf.readBoolean();
        int n = buf.readVarInt();
        List<Page> pages = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            Component heading = ComponentSerialization.STREAM_CODEC.decode(buf);
            boolean summary = buf.readBoolean();
            int m = buf.readVarInt();
            List<Component> lines = new ArrayList<>(m);
            for (int j = 0; j < m; j++) lines.add(ComponentSerialization.STREAM_CODEC.decode(buf));
            pages.add(new Page(heading, summary, lines));
        }
        return new CashBookPayload(title, accountant, pages);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
