package io.github.marcbalastegui.busybusiness.network;

import io.github.marcbalastegui.busybusiness.BusyBusiness;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Player to server: I push, arm wrestling. */
public record ArmPushPayload() implements CustomPacketPayload {
    public static final Type<ArmPushPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(BusyBusiness.MOD_ID, "arm_push"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ArmPushPayload> CODEC = StreamCodec.unit(new ArmPushPayload());

    @Override
    public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
