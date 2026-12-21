package io.github.marcbalastegui.busybusiness.network;

import io.github.marcbalastegui.busybusiness.BusyBusiness;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Server to player: the village at a glance, through the magnifier (docs/gui/Lupa_resumen_GUI.png). Money in cents.
 *
 * @param bellX     the bell, centre of the map
 * @param average   what a villager carries, on average
 * @param prices    the lonja: every good's price and which way it went the last day (1, 0, -1)
 * @param spare     what the village has too much of
 * @param lacks     what it is short of
 * @param homes     the beds of the villagers, to follow whoever sleeps there
 * @param diary     the villager the player follows or followed last (empty if nobody)
 * @param following whether that day is still going on
 * @param standing  what the village thinks of the player (DESIGN.md 6)
 */
public record OverviewPayload(int bellX, int bellZ, int centreRadius, int quarterRadius, long treasury, long average,
                              int villagers, List<Price> prices, List<Amount> spare, List<Amount> lacks,
                              List<Land> land, List<Home> homes, Component diary, boolean following,
                              Component standing)
        implements CustomPacketPayload {
    public record Price(String good, long cents, int trend) {}

    /** A good with its units and what they mean, for the tooltip. */
    public record Amount(String good, int units, Component tip) {}

    public record Land(int x1, int z1, int x2, int z2, boolean mine, Component holder) {}

    public record Home(UUID villager, int x, int z, Component name, boolean followed) {}

    public static final Type<OverviewPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(BusyBusiness.MOD_ID, "overview"));
    public static final StreamCodec<RegistryFriendlyByteBuf, OverviewPayload> CODEC =
            StreamCodec.ofMember(OverviewPayload::write, OverviewPayload::read);

    private static void text(RegistryFriendlyByteBuf buf, Component c) {
        ComponentSerialization.STREAM_CODEC.encode(buf, c);
    }

    private static Component text(RegistryFriendlyByteBuf buf) {
        return ComponentSerialization.STREAM_CODEC.decode(buf);
    }

    private interface Writer<T> { void write(T t); }

    private static <T> void list(FriendlyByteBuf buf, List<T> list, Writer<T> w) {
        buf.writeVarInt(list.size());
        list.forEach(w::write);
    }

    private static <T> List<T> list(FriendlyByteBuf buf, java.util.function.Supplier<T> r) {
        int n = buf.readVarInt();
        List<T> out = new ArrayList<>();
        for (int i = 0; i < n; i++) out.add(r.get());
        return out;
    }

    private void write(RegistryFriendlyByteBuf buf) {
        buf.writeInt(bellX);
        buf.writeInt(bellZ);
        buf.writeVarInt(centreRadius);
        buf.writeVarInt(quarterRadius);
        buf.writeLong(treasury);
        buf.writeLong(average);
        buf.writeVarInt(villagers);
        list(buf, prices, p -> {
            buf.writeUtf(p.good());
            buf.writeLong(p.cents());
            buf.writeByte(p.trend());
        });
        for (List<Amount> amounts : List.of(spare, lacks)) {
            list(buf, amounts, a -> {
                buf.writeUtf(a.good());
                buf.writeVarInt(a.units());
                text(buf, a.tip());
            });
        }
        list(buf, land, l -> {
            buf.writeInt(l.x1());
            buf.writeInt(l.z1());
            buf.writeInt(l.x2());
            buf.writeInt(l.z2());
            buf.writeBoolean(l.mine());
            text(buf, l.holder());
        });
        list(buf, homes, h -> {
            buf.writeUUID(h.villager());
            buf.writeInt(h.x());
            buf.writeInt(h.z());
            text(buf, h.name());
            buf.writeBoolean(h.followed());
        });
        text(buf, diary);
        buf.writeBoolean(following);
        text(buf, standing);
    }

    private static OverviewPayload read(RegistryFriendlyByteBuf buf) {
        return new OverviewPayload(buf.readInt(), buf.readInt(), buf.readVarInt(), buf.readVarInt(), buf.readLong(),
                buf.readLong(), buf.readVarInt(),
                list(buf, () -> new Price(buf.readUtf(), buf.readLong(), buf.readByte())),
                list(buf, () -> new Amount(buf.readUtf(), buf.readVarInt(), text(buf))),
                list(buf, () -> new Amount(buf.readUtf(), buf.readVarInt(), text(buf))),
                list(buf, () -> new Land(buf.readInt(), buf.readInt(), buf.readInt(), buf.readInt(),
                        buf.readBoolean(), text(buf))),
                list(buf, () -> new Home(buf.readUUID(), buf.readInt(), buf.readInt(), text(buf), buf.readBoolean())),
                text(buf), buf.readBoolean(), text(buf));
    }

    @Override
    public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
