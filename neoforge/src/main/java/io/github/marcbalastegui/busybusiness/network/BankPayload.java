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
 * Server to player: open the bank at this banker.
 *
 * @param stage        NO_COMPANY (register at the agency first), NO_ACCOUNT (open one) or ACCOUNT
 * @param offerMax     most the bank lends today, in cents (0: no loan on offer)
 * @param offerWeeks   longest term on offer
 * @param repayCost    what repaying the active loan costs today, in cents (0: no active loan)
 * @param message      the answer to what the player just did (empty if nothing)
 */
public record BankPayload(int banker, Component title, Stage stage, List<Component> lines, long offerMax,
                          int offerWeeks, long repayCost, Component message) implements CustomPacketPayload {
    public enum Stage { NO_COMPANY, NO_ACCOUNT, ACCOUNT }

    public static final Type<BankPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(BusyBusiness.MOD_ID, "bank"));
    public static final StreamCodec<RegistryFriendlyByteBuf, BankPayload> CODEC =
            StreamCodec.ofMember(BankPayload::write, BankPayload::read);

    private void write(RegistryFriendlyByteBuf buf) {
        buf.writeVarInt(banker);
        ComponentSerialization.STREAM_CODEC.encode(buf, title);
        buf.writeVarInt(stage.ordinal());
        buf.writeVarInt(lines.size());
        for (Component line : lines) ComponentSerialization.STREAM_CODEC.encode(buf, line);
        buf.writeVarLong(offerMax);
        buf.writeVarInt(offerWeeks);
        buf.writeVarLong(repayCost);
        ComponentSerialization.STREAM_CODEC.encode(buf, message);
    }

    private static BankPayload read(RegistryFriendlyByteBuf buf) {
        int banker = buf.readVarInt();
        Component title = ComponentSerialization.STREAM_CODEC.decode(buf);
        Stage stage = Stage.values()[buf.readVarInt()];
        int n = buf.readVarInt();
        List<Component> lines = new ArrayList<>(n);
        for (int i = 0; i < n; i++) lines.add(ComponentSerialization.STREAM_CODEC.decode(buf));
        return new BankPayload(banker, title, stage, lines, buf.readVarLong(), buf.readVarInt(), buf.readVarLong(),
                ComponentSerialization.STREAM_CODEC.decode(buf));
    }

    @Override
    public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
