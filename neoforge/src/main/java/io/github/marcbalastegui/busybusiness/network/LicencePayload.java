package io.github.marcbalastegui.busybusiness.network;

import io.github.marcbalastegui.busybusiness.BusyBusiness;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Server to player: a licence read from its paper (docs/GUI_TIENDA_Y_PAPELES.md), as the agency keeps it.
 *
 * @param weekly what it costs a week, in cents
 * @param status "active", "suspended" (a fee bill is unpaid) or "gone" (the company no longer holds it)
 */
public record LicencePayload(String company, String sector, long weekly, String status) implements CustomPacketPayload {
    public static final Type<LicencePayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(BusyBusiness.MOD_ID, "licence"));
    public static final StreamCodec<RegistryFriendlyByteBuf, LicencePayload> CODEC =
            StreamCodec.ofMember(LicencePayload::write, LicencePayload::read);

    private void write(RegistryFriendlyByteBuf buf) {
        buf.writeUtf(company);
        buf.writeUtf(sector);
        buf.writeVarLong(weekly);
        buf.writeUtf(status);
    }

    private static LicencePayload read(RegistryFriendlyByteBuf buf) {
        return new LicencePayload(buf.readUtf(), buf.readUtf(), buf.readVarLong(), buf.readUtf());
    }

    @Override
    public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
