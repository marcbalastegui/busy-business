package io.github.marcbalastegui.busybusiness.network;

import io.github.marcbalastegui.busybusiness.BusyBusiness;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.List;

/**
 * Server to player: the village's government (DESIGN.md 6, "Elecciones y leyes"), from the election board or from the
 * mayor's desk. Laws go by their names ("TAX_LOW").
 *
 * @param desk        opened at the mayor's desk (laws to choose, standing, works); otherwise at the board (voting)
 * @param ref         the board's position, or the mayor's entity id
 * @param voteIn      days to the vote, or -1 without a campaign
 * @param nextIn      days to the next ordinary vote
 * @param myVote      the candidate the player voted for, or -1
 * @param whyNot      why the player cannot vote now (empty if they can)
 * @param standing    the laws the player signed up with, or null if they do not stand
 * @param last        how the last vote went, as lines
 */
public record GovPayload(boolean desk, long ref, String mayor, boolean playerMayor, String clerk, List<String> laws,
                         long treasury, int voteIn, boolean early, int nextIn, List<Candidate> candidates, int myVote,
                         Component whyNot, boolean honoured, List<String> standing, boolean amMayor, List<Component> last,
                         Component message) implements CustomPacketPayload {

    public record Candidate(String name, boolean player, boolean me, List<String> laws) {}

    public static final Type<GovPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(BusyBusiness.MOD_ID, "gov"));
    public static final StreamCodec<RegistryFriendlyByteBuf, GovPayload> CODEC =
            StreamCodec.ofMember(GovPayload::write, GovPayload::read);

    private static void strings(RegistryFriendlyByteBuf buf, List<String> list) {
        buf.writeVarInt(list.size());
        list.forEach(buf::writeUtf);
    }

    private static List<String> strings(RegistryFriendlyByteBuf buf) {
        int n = buf.readVarInt();
        List<String> out = new ArrayList<>(n);
        for (int i = 0; i < n; i++) out.add(buf.readUtf());
        return out;
    }

    private static void text(RegistryFriendlyByteBuf buf, Component c) {
        ComponentSerialization.TRUSTED_STREAM_CODEC.encode(buf, c);
    }

    private static Component text(RegistryFriendlyByteBuf buf) {
        return ComponentSerialization.TRUSTED_STREAM_CODEC.decode(buf);
    }

    private void write(RegistryFriendlyByteBuf buf) {
        buf.writeBoolean(desk);
        buf.writeLong(ref);
        buf.writeUtf(mayor);
        buf.writeBoolean(playerMayor);
        buf.writeUtf(clerk);
        strings(buf, laws);
        buf.writeLong(treasury);
        buf.writeVarInt(voteIn + 1);
        buf.writeBoolean(early);
        buf.writeVarInt(nextIn);
        buf.writeVarInt(candidates.size());
        for (Candidate c : candidates) {
            buf.writeUtf(c.name());
            buf.writeBoolean(c.player());
            buf.writeBoolean(c.me());
            strings(buf, c.laws());
        }
        buf.writeVarInt(myVote + 1);
        text(buf, whyNot);
        buf.writeBoolean(honoured);
        buf.writeBoolean(standing != null);
        if (standing != null) strings(buf, standing);
        buf.writeBoolean(amMayor);
        buf.writeVarInt(last.size());
        last.forEach(c -> text(buf, c));
        text(buf, message);
    }

    private static GovPayload read(RegistryFriendlyByteBuf buf) {
        boolean desk = buf.readBoolean();
        long ref = buf.readLong();
        String mayor = buf.readUtf();
        boolean playerMayor = buf.readBoolean();
        String clerk = buf.readUtf();
        List<String> laws = strings(buf);
        long treasury = buf.readLong();
        int voteIn = buf.readVarInt() - 1;
        boolean early = buf.readBoolean();
        int nextIn = buf.readVarInt();
        int n = buf.readVarInt();
        List<Candidate> candidates = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            candidates.add(new Candidate(buf.readUtf(), buf.readBoolean(), buf.readBoolean(), strings(buf)));
        }
        int myVote = buf.readVarInt() - 1;
        Component whyNot = text(buf);
        boolean honoured = buf.readBoolean();
        List<String> standing = buf.readBoolean() ? strings(buf) : null;
        boolean amMayor = buf.readBoolean();
        int m = buf.readVarInt();
        List<Component> last = new ArrayList<>(m);
        for (int i = 0; i < m; i++) last.add(text(buf));
        Component message = text(buf);
        return new GovPayload(desk, ref, mayor, playerMayor, clerk, laws, treasury, voteIn, early, nextIn, candidates,
                myVote, whyNot, honoured, standing, amMayor, last, message);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
