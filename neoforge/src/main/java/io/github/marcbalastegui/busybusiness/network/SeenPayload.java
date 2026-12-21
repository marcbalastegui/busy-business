package io.github.marcbalastegui.busybusiness.network;

import io.github.marcbalastegui.busybusiness.BusyBusiness;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * Server to player: somebody saw them do something (DESIGN.md 6, "Delitos"), and from where: the marks round the
 * crosshair point there (Marc, 17 Dec: like the footsteps in Fortnite).
 */
public record SeenPayload(List<Vec3> from) implements CustomPacketPayload {
    public static final Type<SeenPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(BusyBusiness.MOD_ID, "seen"));
    public static final StreamCodec<RegistryFriendlyByteBuf, SeenPayload> CODEC =
            StreamCodec.ofMember(SeenPayload::write, SeenPayload::read);

    private void write(RegistryFriendlyByteBuf buf) {
        buf.writeVarInt(from.size());
        for (Vec3 v : from) {
            buf.writeDouble(v.x);
            buf.writeDouble(v.y);
            buf.writeDouble(v.z);
        }
    }

    private static SeenPayload read(RegistryFriendlyByteBuf buf) {
        int n = buf.readVarInt();
        List<Vec3> from = new ArrayList<>(n);
        for (int i = 0; i < n; i++) from.add(new Vec3(buf.readDouble(), buf.readDouble(), buf.readDouble()));
        return new SeenPayload(from);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
