package io.github.marcbalastegui.busybusiness.network;

import io.github.marcbalastegui.busybusiness.BusyBusiness;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Player to server: what they answer at the card table of the saloon, from 0 to 2. */
public record CardsAnswerPayload(int question, int answer) implements CustomPacketPayload {
    public static final Type<CardsAnswerPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(BusyBusiness.MOD_ID, "cards_answer"));
    public static final StreamCodec<RegistryFriendlyByteBuf, CardsAnswerPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, CardsAnswerPayload::question, ByteBufCodecs.VAR_INT, CardsAnswerPayload::answer, CardsAnswerPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
