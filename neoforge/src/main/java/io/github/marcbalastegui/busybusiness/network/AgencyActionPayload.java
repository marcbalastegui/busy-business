package io.github.marcbalastegui.busybusiness.network;

import io.github.marcbalastegui.busybusiness.BusyBusiness;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Player to server: register a company (name and sector), add a sector, or open the agency (from another of its
 * screens), at this clerk. Checked again there.
 */
public record AgencyActionPayload(Action action, int clerk, String name, String sector) implements CustomPacketPayload {
    public enum Action { REGISTER, ADD_SECTOR, OPEN }

    public static final Type<AgencyActionPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(BusyBusiness.MOD_ID, "agency_action"));
    public static final StreamCodec<RegistryFriendlyByteBuf, AgencyActionPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT.map(i -> Action.values()[i], Action::ordinal), AgencyActionPayload::action,
            ByteBufCodecs.VAR_INT, AgencyActionPayload::clerk,
            ByteBufCodecs.stringUtf8(64), AgencyActionPayload::name,
            ByteBufCodecs.STRING_UTF8, AgencyActionPayload::sector,
            AgencyActionPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
