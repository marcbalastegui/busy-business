package io.github.marcbalastegui.busybusiness.network;

import io.github.marcbalastegui.busybusiness.BusyBusiness;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Player to server, at an agency or town hall: open the staff, hire ({@code role}, {@code villager}, and for a shop
 * assistant the {@code counter}), let an employee go ({@code employee}) or set the collector's days between trips
 * ({@code days}). Checked again there.
 */
public record StaffActionPayload(Action action, int office, String role, String villager, long counter,
                                 String employee, int days) implements CustomPacketPayload {
    public enum Action { OPEN, HIRE, FIRE, INTERVAL }

    public static StaffActionPayload open(int office) {
        return new StaffActionPayload(Action.OPEN, office, "", "", 0, "", 0);
    }

    public static final Type<StaffActionPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(BusyBusiness.MOD_ID, "staff_action"));
    public static final StreamCodec<RegistryFriendlyByteBuf, StaffActionPayload> CODEC =
            StreamCodec.ofMember(StaffActionPayload::write, StaffActionPayload::read);

    private void write(RegistryFriendlyByteBuf buf) {
        buf.writeVarInt(action.ordinal());
        buf.writeVarInt(office);
        buf.writeUtf(role, 32);
        buf.writeUtf(villager, 64);
        buf.writeLong(counter);
        buf.writeUtf(employee, 64);
        buf.writeVarInt(days);
    }

    private static StaffActionPayload read(RegistryFriendlyByteBuf buf) {
        return new StaffActionPayload(Action.values()[buf.readVarInt()], buf.readVarInt(), buf.readUtf(32),
                buf.readUtf(64), buf.readLong(), buf.readUtf(64), buf.readVarInt());
    }

    @Override
    public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
