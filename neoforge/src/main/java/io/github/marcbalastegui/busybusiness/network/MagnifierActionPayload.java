package io.github.marcbalastegui.busybusiness.network;

import io.github.marcbalastegui.busybusiness.BusyBusiness;
import net.minecraft.Util;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.codec.NeoForgeStreamCodecs;

import java.util.UUID;

/** Player to server, with the magnifier in hand: show the village, show the diary, or follow this villager. */
public record MagnifierActionPayload(Action action, UUID villager) implements CustomPacketPayload {
    public enum Action { OVERVIEW, DIARY, FOLLOW }

    public static MagnifierActionPayload of(Action action) { return new MagnifierActionPayload(action, Util.NIL_UUID); }

    public static final Type<MagnifierActionPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(BusyBusiness.MOD_ID, "magnifier_action"));
    public static final StreamCodec<RegistryFriendlyByteBuf, MagnifierActionPayload> CODEC = StreamCodec.composite(
            NeoForgeStreamCodecs.enumCodec(Action.class), MagnifierActionPayload::action,
            UUIDUtil.STREAM_CODEC, MagnifierActionPayload::villager, MagnifierActionPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
