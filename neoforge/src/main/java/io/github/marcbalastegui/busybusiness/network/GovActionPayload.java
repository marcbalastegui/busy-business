package io.github.marcbalastegui.busybusiness.network;

import io.github.marcbalastegui.busybusiness.BusyBusiness;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Player to server: a button of the government screen. {@code ref} as in {@link GovPayload}; {@code arg}: the
 * candidate's place on the board (VOTE), the laws "TAX_LOW,CURFEW" (SIGN_UP, SET_LAWS) or emeralds (WORKS).
 * Checked again there.
 */
public record GovActionPayload(Action action, boolean desk, long ref, String arg) implements CustomPacketPayload {
    public enum Action { VOTE, SIGN_UP, WITHDRAW, SET_LAWS, WORKS }

    public static final Type<GovActionPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(BusyBusiness.MOD_ID, "gov_action"));
    public static final StreamCodec<RegistryFriendlyByteBuf, GovActionPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT.map(i -> Action.values()[i], Action::ordinal), GovActionPayload::action,
            ByteBufCodecs.BOOL, GovActionPayload::desk,
            ByteBufCodecs.VAR_LONG, GovActionPayload::ref,
            ByteBufCodecs.stringUtf8(128), GovActionPayload::arg,
            GovActionPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
