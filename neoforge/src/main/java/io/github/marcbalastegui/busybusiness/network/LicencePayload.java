package io.github.marcbalastegui.busybusiness.network;

import io.github.marcbalastegui.busybusiness.BusyBusiness;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Server to player: a licence read from its paper (docs/GUI_TIENDA_Y_PAPELES.md), with what only the server knows:
 * the weekly fee and whether the licence is in good standing.
 *
 * @param day       the day it was issued (-1 if unknown)
 * @param weeklyFee the weekly fee, in cents (0 if the licence no longer exists)
 * @param status    "active", "suspended" or "void" (the company or the licence is no longer there)
 */
public record LicencePayload(String company, String sector, int day, long weeklyFee, String status)
        implements CustomPacketPayload {
    public static final Type<LicencePayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(BusyBusiness.MOD_ID, "licence"));
    public static final StreamCodec<RegistryFriendlyByteBuf, LicencePayload> CODEC =
            StreamCodec.ofMember(LicencePayload::write, LicencePayload::read);

    private void write(RegistryFriendlyByteBuf buf) {
        buf.writeUtf(company);
        buf.writeUtf(sector);
        buf.writeVarInt(day);
        buf.writeVarLong(weeklyFee);
        buf.writeUtf(status);
    }

    private static LicencePayload read(RegistryFriendlyByteBuf buf) {
        return new LicencePayload(buf.readUtf(), buf.readUtf(), buf.readVarInt(), buf.readVarLong(),
                buf.readUtf());
    }

    @Override
    public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
