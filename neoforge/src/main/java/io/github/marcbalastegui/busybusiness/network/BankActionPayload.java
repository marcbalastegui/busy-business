package io.github.marcbalastegui.busybusiness.network;

import io.github.marcbalastegui.busybusiness.BusyBusiness;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Player to server: something done at the bank. {@code amount} in cents (DEPOSIT, WITHDRAW and LOAN; deposits and
 * withdrawals are whole emeralds), {@code weeks} for LOAN, {@code plot} the plot backing a mortgage (empty for an
 * unsecured loan). Checked again there.
 */
public record BankActionPayload(Action action, int banker, long amount, int weeks, String plot)
        implements CustomPacketPayload {
    public enum Action { OPEN_ACCOUNT, DEPOSIT, WITHDRAW, LOAN, REPAY, NEW_BANKBOOK }

    public static final Type<BankActionPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(BusyBusiness.MOD_ID, "bank_action"));
    public static final StreamCodec<RegistryFriendlyByteBuf, BankActionPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT.map(i -> Action.values()[i], Action::ordinal), BankActionPayload::action,
            ByteBufCodecs.VAR_INT, BankActionPayload::banker,
            ByteBufCodecs.VAR_LONG, BankActionPayload::amount,
            ByteBufCodecs.VAR_INT, BankActionPayload::weeks,
            ByteBufCodecs.stringUtf8(128), BankActionPayload::plot,
            BankActionPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
