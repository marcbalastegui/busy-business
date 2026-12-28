package io.github.marcbalastegui.busybusiness.network;

import io.github.marcbalastegui.busybusiness.BusyBusiness;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Player to server: I throw a dart where I look. */
public record DartThrowPayload() implements CustomPacketPayload {
    public static final Type<DartThrowPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(BusyBusiness.MOD_ID, "dart_throw"));
    public static final StreamCodec<RegistryFriendlyByteBuf, DartThrowPayload> CODEC = StreamCodec.unit(new DartThrowPayload());

    @Override
    public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
