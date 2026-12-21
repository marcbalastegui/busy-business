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
 */
public record EldersPayload(long bell, List<Integer> ids) implements CustomPacketPayload {
    public static final Type<EldersPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(BusyBusiness.MOD_ID, "elders"));
    public static final StreamCodec<RegistryFriendlyByteBuf, EldersPayload> CODEC =
            StreamCodec.ofMember(EldersPayload::write, EldersPayload::read);

    private void write(RegistryFriendlyByteBuf buf) {
        buf.writeLong(bell);
        buf.writeVarInt(ids.size());
        for (int id : ids) buf.writeVarInt(id);
    }

    private static EldersPayload read(RegistryFriendlyByteBuf buf) {
        long bell = buf.readLong();
        int n = buf.readVarInt();
        List<Integer> ids = new ArrayList<>(n);
        for (int i = 0; i < n; i++) ids.add(buf.readVarInt());
        return new EldersPayload(bell, ids);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
