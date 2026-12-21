package io.github.marcbalastegui.busybusiness.network;

import io.github.marcbalastegui.busybusiness.BusyBusiness;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.List;

/** Server to player: the cards seen through the magnifier now, all of them (none: there is nothing to see). */
public record MagnifierPayload(List<Card> cards) implements CustomPacketPayload {
    /**
     * A card floating over something.
     *
     * @param entity the creature it is over, or -1 for a block
     * @param block  the block it is over (any, with a creature)
     * @param title  its first line; empty on the small ones, which are just an icon
     */
    public record Card(int entity, BlockPos block, Component title, List<Row> rows) {
        static final StreamCodec<RegistryFriendlyByteBuf, Card> CODEC = StreamCodec.composite(
                ByteBufCodecs.INT, Card::entity, BlockPos.STREAM_CODEC, Card::block,
                ComponentSerialization.STREAM_CODEC, Card::title,
                Row.CODEC.apply(ByteBufCodecs.collection(ArrayList::new)), Card::rows, Card::new);

        public boolean small() { return title.getString().isEmpty(); }
    }

    /** A line: an icon (textures/gui/sprites/magnifier/icon_*, or none), the items it speaks of, and text after them. */
    public record Row(String icon, List<String> items, Component text) {
        static final StreamCodec<RegistryFriendlyByteBuf, Row> CODEC = StreamCodec.composite(
                ByteBufCodecs.STRING_UTF8, Row::icon,
                ByteBufCodecs.<RegistryFriendlyByteBuf, String, List<String>>collection(ArrayList::new,
                        ByteBufCodecs.STRING_UTF8.cast()), Row::items,
                ComponentSerialization.STREAM_CODEC, Row::text, Row::new);
    }

    public static final Type<MagnifierPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(BusyBusiness.MOD_ID, "magnifier"));
    public static final StreamCodec<RegistryFriendlyByteBuf, MagnifierPayload> CODEC = StreamCodec.composite(
            Card.CODEC.apply(ByteBufCodecs.collection(ArrayList::new)), MagnifierPayload::cards, MagnifierPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
