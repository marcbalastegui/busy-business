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
 * Server to player: open the town hall at this mayor: the village's land and the player's, and a button for each
 * thing that can be done (rent a stall at a counter, buy the land between some boundary stones...).
 */
public record TownHallPayload(int mayor, Component title, List<Component> lines, List<Option> options,
                              Component message) implements CustomPacketPayload {
    /** A button: what it does, on what ({@code arg}), and what it says. */
    public record Option(TownHallActionPayload.Action action, String arg, Component label) {}

    public static final Type<TownHallPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(BusyBusiness.MOD_ID, "town_hall"));
    public static final StreamCodec<RegistryFriendlyByteBuf, TownHallPayload> CODEC =
            StreamCodec.ofMember(TownHallPayload::write, TownHallPayload::read);

    private void write(RegistryFriendlyByteBuf buf) {
        buf.writeVarInt(mayor);
        ComponentSerialization.STREAM_CODEC.encode(buf, title);
        buf.writeVarInt(lines.size());
        for (Component line : lines) ComponentSerialization.STREAM_CODEC.encode(buf, line);
        buf.writeVarInt(options.size());
        for (Option o : options) {
            buf.writeVarInt(o.action().ordinal());
            buf.writeUtf(o.arg());
            ComponentSerialization.STREAM_CODEC.encode(buf, o.label());
        }
        ComponentSerialization.STREAM_CODEC.encode(buf, message);
    }

    private static TownHallPayload read(RegistryFriendlyByteBuf buf) {
        int mayor = buf.readVarInt();
        Component title = ComponentSerialization.STREAM_CODEC.decode(buf);
        int n = buf.readVarInt();
        List<Component> lines = new ArrayList<>(n);
        for (int i = 0; i < n; i++) lines.add(ComponentSerialization.STREAM_CODEC.decode(buf));
        int m = buf.readVarInt();
        List<Option> options = new ArrayList<>(m);
        for (int i = 0; i < m; i++) {
            options.add(new Option(TownHallActionPayload.Action.values()[buf.readVarInt()], buf.readUtf(),
                    ComponentSerialization.STREAM_CODEC.decode(buf)));
        }
        return new TownHallPayload(mayor, title, lines, options, ComponentSerialization.STREAM_CODEC.decode(buf));
    }

    @Override
    public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
