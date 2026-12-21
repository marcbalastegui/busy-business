package io.github.marcbalastegui.busybusiness.network;

import io.github.marcbalastegui.busybusiness.BusyBusiness;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Player to server, at an agency or town hall: open the suppliers, sign a contract (producer, good, counter,
 * units a week in hundredths, weeks) or end one with notice ({@code contract}). Checked again there.
 */
public record SupplyActionPayload(Action action, int office, String producer, String good, long counter,
                                  int weeklyHundredths, int weeks, String contract) implements CustomPacketPayload {
    public enum Action { OPEN, SIGN, NOTICE }

    public static SupplyActionPayload open(int office) {
        return new SupplyActionPayload(Action.OPEN, office, "", "", 0, 0, 0, "");
    }

    public static final Type<SupplyActionPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(BusyBusiness.MOD_ID, "supply_action"));
    public static final StreamCodec<RegistryFriendlyByteBuf, SupplyActionPayload> CODEC =
            StreamCodec.ofMember(SupplyActionPayload::write, SupplyActionPayload::read);

    private void write(RegistryFriendlyByteBuf buf) {
        buf.writeVarInt(action.ordinal());
        buf.writeVarInt(office);
        buf.writeUtf(producer, 64);
        buf.writeUtf(good, 128);
        buf.writeLong(counter);
        buf.writeVarInt(weeklyHundredths);
        buf.writeVarInt(weeks);
        buf.writeUtf(contract, 64);
    }

    private static SupplyActionPayload read(RegistryFriendlyByteBuf buf) {
        return new SupplyActionPayload(Action.values()[buf.readVarInt()], buf.readVarInt(), buf.readUtf(64),
                buf.readUtf(128), buf.readLong(), buf.readVarInt(), buf.readVarInt(), buf.readUtf(64));
    }

    @Override
    public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
