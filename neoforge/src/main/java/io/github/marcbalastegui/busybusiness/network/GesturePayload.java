package io.github.marcbalastegui.busybusiness.network;

import io.github.marcbalastegui.busybusiness.BusyBusiness;
import io.github.marcbalastegui.busybusiness.world.Gesture;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;

/**
 * Server to player: a villager makes a gesture (DESIGN.md 6, "VIDA").
 *
 * @param entity  the villager's entity id
 * @param gesture which one
 * @param ticks   for how long from now; the same gesture again goes on without a break
 * @param item    what they hold meanwhile, only to be seen; air for nothing
 */
public record GesturePayload(int entity, Gesture gesture, int ticks, Item item) implements CustomPacketPayload {
    public static final Type<GesturePayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(BusyBusiness.MOD_ID, "gesture"));
    public static final StreamCodec<RegistryFriendlyByteBuf, GesturePayload> CODEC =
            StreamCodec.ofMember(GesturePayload::write, GesturePayload::read);

    private void write(RegistryFriendlyByteBuf buf) {
        buf.writeVarInt(entity);
        buf.writeEnum(gesture);
        buf.writeVarInt(ticks);
        buf.writeVarInt(BuiltInRegistries.ITEM.getId(item));
    }

    private static GesturePayload read(RegistryFriendlyByteBuf buf) {
        return new GesturePayload(buf.readVarInt(), buf.readEnum(Gesture.class), buf.readVarInt(),
                BuiltInRegistries.ITEM.byId(buf.readVarInt()));
    }

    @Override
    public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
