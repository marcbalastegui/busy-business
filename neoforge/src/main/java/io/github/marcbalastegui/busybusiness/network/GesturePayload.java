package io.github.marcbalastegui.busybusiness.network;

import io.github.marcbalastegui.busybusiness.BusyBusiness;
import io.github.marcbalastegui.busybusiness.world.Gesture;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Server to player: a villager makes a gesture (DESIGN.md 6, "VIDA").
 *
 * @param entity  the villager's entity id
 * @param gesture which one
 * @param ticks   for how long from now; the same gesture again goes on without a break
 */
public record GesturePayload(int entity, Gesture gesture, int ticks) implements CustomPacketPayload {
    public static final Type<GesturePayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(BusyBusiness.MOD_ID, "gesture"));
    public static final StreamCodec<RegistryFriendlyByteBuf, GesturePayload> CODEC =
            StreamCodec.ofMember(GesturePayload::write, GesturePayload::read);

    private void write(RegistryFriendlyByteBuf buf) {
        buf.writeVarInt(entity);
        buf.writeEnum(gesture);
        buf.writeVarInt(ticks);
    }

    private static GesturePayload read(RegistryFriendlyByteBuf buf) {
        return new GesturePayload(buf.readVarInt(), buf.readEnum(Gesture.class), buf.readVarInt());
    }

    @Override
    public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
