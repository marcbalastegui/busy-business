package io.github.marcbalastegui.busybusiness.network;

import io.github.marcbalastegui.busybusiness.BusyBusiness;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.List;

/**
 * Server to player: who are the elders of a village (DESIGN.md 6), so that their hair is drawn grey.
 *
 * @param bell the village's bell, as a long: each village's list replaces only its own
 * @param ids  the entity ids of its elders in the player's world
 * @param teens and those of its teenagers
 */
public record EldersPayload(long bell, List<Integer> ids, List<Integer> teens) implements CustomPacketPayload {
    public static final Type<EldersPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(BusyBusiness.MOD_ID, "elders"));
    public static final StreamCodec<RegistryFriendlyByteBuf, EldersPayload> CODEC =
            StreamCodec.ofMember(EldersPayload::write, EldersPayload::read);

    private void write(RegistryFriendlyByteBuf buf) {
        buf.writeLong(bell);
        for (List<Integer> some : List.of(ids, teens)) {
            buf.writeVarInt(some.size());
            for (int id : some) buf.writeVarInt(id);
        }
    }

    private static EldersPayload read(RegistryFriendlyByteBuf buf) {
        long bell = buf.readLong();
        return new EldersPayload(bell, some(buf), some(buf));
    }

    private static List<Integer> some(RegistryFriendlyByteBuf buf) {
        int n = buf.readVarInt();
        List<Integer> ids = new ArrayList<>();
        for (int i = 0; i < n; i++) ids.add(buf.readVarInt());
        return ids;
    }

    @Override
    public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
