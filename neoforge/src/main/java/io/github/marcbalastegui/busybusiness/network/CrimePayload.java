package io.github.marcbalastegui.busybusiness.network;

import io.github.marcbalastegui.busybusiness.BusyBusiness;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Server to player: how the village sees them now (DESIGN.md 6, "Delitos"), for the mark on the screen.
 *
 * @param state   what to show (see {@link State})
 * @param seconds in the cells, how long is left; wanted, the seals of wax to show (1 to 3); otherwise 0
 * @param owed    what they owe, ready to show ("12.00"), or ""
 */
public record CrimePayload(int state, int seconds, String owed) implements CustomPacketPayload {
    /** Nothing, somebody just saw them, in the cells, wanted. */
    public enum State { NONE, SEEN, JAILED, WANTED }

    public static final Type<CrimePayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(BusyBusiness.MOD_ID, "crime"));
    public static final StreamCodec<RegistryFriendlyByteBuf, CrimePayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, CrimePayload::state,
            ByteBufCodecs.VAR_INT, CrimePayload::seconds,
            ByteBufCodecs.STRING_UTF8, CrimePayload::owed,
            CrimePayload::new);

    public CrimePayload(State state, int seconds, String owed) { this(state.ordinal(), seconds, owed); }

    public State stateOf() { return State.values()[Math.max(0, Math.min(State.values().length - 1, state))]; }

    @Override
    public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
