package io.github.marcbalastegui.busybusiness.network;

import io.github.marcbalastegui.busybusiness.BusyBusiness;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.List;

/**
 * Server to player: open the agency at this clerk. Without a company, the registration form; with one, its
 * licences, grant and checklist, and the sectors that can still be added. {@code message} is the answer to what
 * the player just did (empty if nothing).
 */
public record AgencyPayload(int clerk, Component title, boolean hasCompany, List<Component> lines,
                            List<String> addableSectors, Component message) implements CustomPacketPayload {
    public static final Type<AgencyPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(BusyBusiness.MOD_ID, "agency"));
    public static final StreamCodec<RegistryFriendlyByteBuf, AgencyPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, AgencyPayload::clerk,
            ComponentSerialization.STREAM_CODEC, AgencyPayload::title,
            ByteBufCodecs.BOOL, AgencyPayload::hasCompany,
            ComponentSerialization.STREAM_CODEC.apply(ByteBufCodecs.collection(ArrayList::new)), AgencyPayload::lines,
            ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.collection(ArrayList::new)), AgencyPayload::addableSectors,
            ComponentSerialization.STREAM_CODEC, AgencyPayload::message,
            AgencyPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
