package io.github.marcbalastegui.busybusiness.network;

import io.github.marcbalastegui.busybusiness.BusyBusiness;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Player to server: a button of the town hall. {@code arg}: the counter's position (RENT_STALL), the plot's id
 * (LEAVE_STALL, SELL) or the rectangle "x1,z1,x2,z2" (BUY). Checked again there.
 */
public record TownHallActionPayload(Action action, int mayor, String arg) implements CustomPacketPayload {
    public enum Action { RENT_STALL, LEAVE_STALL, BUY, SELL, AGENCY, OPEN, GOVERNMENT }

    public static final Type<TownHallActionPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(BusyBusiness.MOD_ID, "town_hall_action"));
    public static final StreamCodec<RegistryFriendlyByteBuf, TownHallActionPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT.map(i -> Action.values()[i], Action::ordinal), TownHallActionPayload::action,
            ByteBufCodecs.VAR_INT, TownHallActionPayload::mayor,
            ByteBufCodecs.stringUtf8(128), TownHallActionPayload::arg,
            TownHallActionPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
