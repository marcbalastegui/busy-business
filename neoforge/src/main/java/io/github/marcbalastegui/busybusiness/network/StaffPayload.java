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
 * Server to player: the company's staff at this agency or town hall (DESIGN.md 4.10): who works for it, who could
 * be hired, for which counters, and what each job pays. Money in cents.
 *
 * @param townHall   the town hall acts as agency here (its bookmark shows, papers take days)
 * @param hints      longer sentences, for tooltips
 * @param employees  the company's employees now
 * @param candidates villagers without a trade nobody employs
 * @param counters   the company's counters in this village (for a shop assistant)
 * @param jobs       each role: what it pays and whether it is free
 * @param commission what hiring costs at this office
 * @param readyDay   the day a hiring paper is done, or -1 if at once
 */
public record StaffPayload(int office, Component title, boolean townHall, List<Component> hints,
                           List<Hired> employees, List<Candidate> candidates, List<Counter> counters, List<Job> jobs,
                           long commission, int readyDay, int maxInterval, Component message)
        implements CustomPacketPayload {
    /**
     * An employee.
     *
     * @param entity   the villager's entity id if it is loaded near the player, else -1
     * @param detail   where they work (a shop assistant's counter) or how often (the collector)
     * @param interval the collector's days between trips (0 for the others)
     */
    public record Hired(String id, String role, int entity, Component detail, long wage, int interval, long accrued) {}

    /** A villager who could be hired: their trade ("Nitwit"), how far they are now (-1 if away), entity id or -1. */
    public record Candidate(String villager, int entity, Component trade, int distance) {}

    /** One of the company's counters: where, and whether it already has a shop assistant. */
    public record Counter(long pos, Component label, boolean staffed) {}

    /** A role: its wage (per day, or per trip for the collector) and whether the company can still hire one. */
    public record Job(String role, long wage, boolean open) {}

    public static final Type<StaffPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(BusyBusiness.MOD_ID, "staff"));
    public static final StreamCodec<RegistryFriendlyByteBuf, StaffPayload> CODEC =
            StreamCodec.ofMember(StaffPayload::write, StaffPayload::read);

    private static void text(RegistryFriendlyByteBuf buf, Component c) {
        ComponentSerialization.STREAM_CODEC.encode(buf, c);
    }

    private static Component text(RegistryFriendlyByteBuf buf) {
        return ComponentSerialization.STREAM_CODEC.decode(buf);
    }

    private void write(RegistryFriendlyByteBuf buf) {
        buf.writeVarInt(office);
        text(buf, title);
        buf.writeBoolean(townHall);
        buf.writeVarInt(hints.size());
        hints.forEach(h -> text(buf, h));
        buf.writeVarInt(employees.size());
        for (Hired h : employees) {
            buf.writeUtf(h.id());
            buf.writeUtf(h.role());
            buf.writeVarInt(h.entity() + 1);
            text(buf, h.detail());
            buf.writeVarLong(h.wage());
            buf.writeVarInt(h.interval());
            buf.writeVarLong(h.accrued());
        }
        buf.writeVarInt(candidates.size());
        for (Candidate c : candidates) {
            buf.writeUtf(c.villager());
            buf.writeVarInt(c.entity() + 1);
            text(buf, c.trade());
            buf.writeVarInt(c.distance() + 1);
        }
        buf.writeVarInt(counters.size());
        for (Counter c : counters) {
            buf.writeLong(c.pos());
            text(buf, c.label());
            buf.writeBoolean(c.staffed());
        }
        buf.writeVarInt(jobs.size());
        for (Job j : jobs) {
            buf.writeUtf(j.role());
            buf.writeVarLong(j.wage());
            buf.writeBoolean(j.open());
        }
        buf.writeVarLong(commission);
        buf.writeInt(readyDay);
        buf.writeVarInt(maxInterval);
        text(buf, message);
    }

    private static StaffPayload read(RegistryFriendlyByteBuf buf) {
        int office = buf.readVarInt();
        Component title = text(buf);
        boolean townHall = buf.readBoolean();
        int n = buf.readVarInt();
        List<Component> hints = new ArrayList<>(n);
        for (int i = 0; i < n; i++) hints.add(text(buf));
        n = buf.readVarInt();
        List<Hired> employees = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            employees.add(new Hired(buf.readUtf(), buf.readUtf(), buf.readVarInt() - 1, text(buf), buf.readVarLong(),
                    buf.readVarInt(), buf.readVarLong()));
        }
        n = buf.readVarInt();
        List<Candidate> candidates = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            candidates.add(new Candidate(buf.readUtf(), buf.readVarInt() - 1, text(buf), buf.readVarInt() - 1));
        }
        n = buf.readVarInt();
        List<Counter> counters = new ArrayList<>(n);
        for (int i = 0; i < n; i++) counters.add(new Counter(buf.readLong(), text(buf), buf.readBoolean()));
        n = buf.readVarInt();
        List<Job> jobs = new ArrayList<>(n);
        for (int i = 0; i < n; i++) jobs.add(new Job(buf.readUtf(), buf.readVarLong(), buf.readBoolean()));
        return new StaffPayload(office, title, townHall, hints, employees, candidates, counters, jobs,
                buf.readVarLong(), buf.readInt(), buf.readVarInt(), text(buf));
    }

    @Override
    public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
