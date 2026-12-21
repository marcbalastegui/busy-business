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
 * Server to player: the diary of the villager they follow (docs/gui/Lupa_seguir_GUI.png). Money in cents.
 *
 * @param start     when they were marked, in minutes since midnight
 * @param purse     their purse then
 * @param now       their purse after the last line
 * @param closed    the day is over
 * @param purchases visits to the player's shops in which they bought something
 * @param leftEmpty visits to the player's shops they left without buying
 */
public record DiaryPayload(Component name, int day, int start, long purse, long now, boolean closed, List<Line> lines,
                           int purchases, int leftEmpty) implements CustomPacketPayload {
    /** {@code time}: minutes since midnight, or -1 for what is settled when the day closes. */
    public record Line(int time, String item, Component text, long cents) {}

    public static final Type<DiaryPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(BusyBusiness.MOD_ID, "diary"));
    public static final StreamCodec<RegistryFriendlyByteBuf, DiaryPayload> CODEC =
            StreamCodec.ofMember(DiaryPayload::write, DiaryPayload::read);

    private void write(RegistryFriendlyByteBuf buf) {
        ComponentSerialization.STREAM_CODEC.encode(buf, name);
        buf.writeVarInt(day);
        buf.writeVarInt(start);
        buf.writeLong(purse);
        buf.writeLong(now);
        buf.writeBoolean(closed);
        buf.writeVarInt(lines.size());
        for (Line l : lines) {
            buf.writeInt(l.time());
            buf.writeUtf(l.item());
            ComponentSerialization.STREAM_CODEC.encode(buf, l.text());
            buf.writeLong(l.cents());
        }
        buf.writeVarInt(purchases);
        buf.writeVarInt(leftEmpty);
    }

    private static DiaryPayload read(RegistryFriendlyByteBuf buf) {
        Component name = ComponentSerialization.STREAM_CODEC.decode(buf);
        int day = buf.readVarInt(), start = buf.readVarInt();
        long purse = buf.readLong(), now = buf.readLong();
        boolean closed = buf.readBoolean();
        int n = buf.readVarInt();
        List<Line> lines = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            lines.add(new Line(buf.readInt(), buf.readUtf(), ComponentSerialization.STREAM_CODEC.decode(buf), buf.readLong()));
        }
        return new DiaryPayload(name, day, start, purse, now, closed, lines, buf.readVarInt(), buf.readVarInt());
    }

    @Override
    public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
