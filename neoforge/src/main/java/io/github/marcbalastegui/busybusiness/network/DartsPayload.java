package io.github.marcbalastegui.busybusiness.network;

import io.github.marcbalastegui.busybusiness.BusyBusiness;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Server to player: it is your turn at the darts, or no longer. */
public record DartsPayload(boolean yours) implements CustomPacketPayload {
    public static final Type<DartsPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(BusyBusiness.MOD_ID, "darts"));
    public static final StreamCodec<RegistryFriendlyByteBuf, DartsPayload> CODEC =
            StreamCodec.composite(ByteBufCodecs.BOOL, DartsPayload::yours, DartsPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
