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
 * Server to player: open the agency at this clerk, or at the mayor where the town hall acts as agency
 * (docs/GUI_OFICINAS.md). Without a company, the registration form; with one, the checklist and the licences.
 *
 * @param clerk        the clerk's (or mayor's) entity id
 * @param townHall     the town hall acts as agency (slower, dearer, no letter)
 * @param companyName  the company's name (empty without one)
 * @param hints        the longer explanations (the rules for the name, the town hall's delay), for tooltips
 * @param grantLine    the grant in a short line
 * @param steps        the checklist, in order
 * @param sectors      every sector, with the company's licence state
 * @param newSectorFee what a new sector costs, in cents
 * @param nameMin      shortest company name
 * @param nameMax      longest company name
 * @param message      the answer to what the player just did (empty if nothing)
 */
public record AgencyPayload(int clerk, Component title, boolean townHall, boolean hasCompany, String companyName,
                            List<Component> hints, Component grantLine, List<Step> steps, List<Sector> sectors,
                            long newSectorFee, int nameMin, int nameMax, Component message)
        implements CustomPacketPayload {
    /** A line of the checklist: its key ("registered", "premises"...), whether done and whether optional. */
    public record Step(String key, boolean done, boolean optional) {}

    /** A sector and the company's licence for it. */
    public record Sector(String sector, Licence licence) {}

    public enum Licence { NONE, ACTIVE, SUSPENDED }

    public static final Type<AgencyPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(BusyBusiness.MOD_ID, "agency"));
    public static final StreamCodec<RegistryFriendlyByteBuf, AgencyPayload> CODEC =
            StreamCodec.ofMember(AgencyPayload::write, AgencyPayload::read);

    private static void text(RegistryFriendlyByteBuf buf, Component c) {
        ComponentSerialization.STREAM_CODEC.encode(buf, c);
    }

    private static Component text(RegistryFriendlyByteBuf buf) {
        return ComponentSerialization.STREAM_CODEC.decode(buf);
    }

    private void write(RegistryFriendlyByteBuf buf) {
        buf.writeVarInt(clerk);
        text(buf, title);
        buf.writeBoolean(townHall);
        buf.writeBoolean(hasCompany);
        buf.writeUtf(companyName);
        buf.writeVarInt(hints.size());
        hints.forEach(h -> text(buf, h));
        text(buf, grantLine);
        buf.writeVarInt(steps.size());
        for (Step s : steps) {
            buf.writeUtf(s.key());
            buf.writeBoolean(s.done());
            buf.writeBoolean(s.optional());
        }
        buf.writeVarInt(sectors.size());
        for (Sector s : sectors) {
            buf.writeUtf(s.sector());
            buf.writeVarInt(s.licence().ordinal());
        }
        buf.writeVarLong(newSectorFee);
        buf.writeVarInt(nameMin);
        buf.writeVarInt(nameMax);
        text(buf, message);
    }

    private static AgencyPayload read(RegistryFriendlyByteBuf buf) {
        int clerk = buf.readVarInt();
        Component title = text(buf);
        boolean townHall = buf.readBoolean();
        boolean hasCompany = buf.readBoolean();
        String name = buf.readUtf();
        int n = buf.readVarInt();
        List<Component> hints = new ArrayList<>(n);
        for (int i = 0; i < n; i++) hints.add(text(buf));
        Component grant = text(buf);
        n = buf.readVarInt();
        List<Step> steps = new ArrayList<>(n);
        for (int i = 0; i < n; i++) steps.add(new Step(buf.readUtf(), buf.readBoolean(), buf.readBoolean()));
        n = buf.readVarInt();
        List<Sector> sectors = new ArrayList<>(n);
        for (int i = 0; i < n; i++) sectors.add(new Sector(buf.readUtf(), Licence.values()[buf.readVarInt()]));
        return new AgencyPayload(clerk, title, townHall, hasCompany, name, hints, grant, steps, sectors,
                buf.readVarLong(), buf.readVarInt(), buf.readVarInt(), text(buf));
    }

    @Override
    public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
