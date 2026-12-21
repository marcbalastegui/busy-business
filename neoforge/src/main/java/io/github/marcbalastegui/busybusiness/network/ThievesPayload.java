package io.github.marcbalastegui.busybusiness.network;

import io.github.marcbalastegui.busybusiness.BusyBusiness;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.List;

/**
 * Server to player: who of a village goes about hooded tonight, after stealing (DESIGN.md 6, "Delitos").
 *
 * @param bell the village's bell, as a long: each village's list replaces only its own
 * @param ids  the entity ids of its thieves in the player's world
 */
public record ThievesPayload(long bell, List<Integer> ids) implements CustomPacketPayload {
    public static final Type<ThievesPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(BusyBusiness.MOD_ID, "thieves"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ThievesPayload> CODEC =
            StreamCodec.ofMember(ThievesPayload::write, ThievesPayload::read);

    private void write(RegistryFriendlyByteBuf buf) {
        buf.writeLong(bell);
        buf.writeVarInt(ids.size());
        for (int id : ids) buf.writeVarInt(id);
    }

    private static ThievesPayload read(RegistryFriendlyByteBuf buf) {
        long bell = buf.readLong();
        int n = buf.readVarInt();
        List<Integer> ids = new ArrayList<>(n);
        for (int i = 0; i < n; i++) ids.add(buf.readVarInt());
        return new ThievesPayload(bell, ids);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
