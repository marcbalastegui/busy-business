package io.github.marcbalastegui.busybusiness.core.bank;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The defaulters' register, shared by every bank in the world (DESIGN.md 4.5).
 * The news travels by messenger: a bank only knows about an entry once it has had time to arrive,
 * one day per {@code blocksPerDay} blocks of distance, and never before the next day.
 * Banks and suppliers ("sources") put clients on it and take them off it.
 */
public final class DefaulterRegistry {
    private record Event(UUID client, String source, Location where, int day, boolean listed) {}

    private final int blocksPerDay;
    private final List<Event> events = new ArrayList<>();

    public DefaulterRegistry(int blocksPerDay) {
        if (blocksPerDay <= 0) throw new IllegalArgumentException("blocksPerDay must be positive");
        this.blocksPerDay = blocksPerDay;
    }

    /** Every listing and clearing, to save. */
    public io.github.marcbalastegui.busybusiness.core.save.RegisterState snapshot() {
        return new io.github.marcbalastegui.busybusiness.core.save.RegisterState(events.stream()
                .map(e -> new io.github.marcbalastegui.busybusiness.core.save.RegisterState.EventState(e.client(),
                        e.source(), e.where().x(), e.where().z(), e.day(), e.listed())).toList());
    }

    /** Puts back what {@link #snapshot()} saved, replacing what was here. */
    public void restore(io.github.marcbalastegui.busybusiness.core.save.RegisterState s) {
        events.clear();
        for (var e : s.events()) {
            events.add(new Event(e.client(), e.source(), new Location(e.x(), e.z()), e.day(), e.listed()));
        }
    }

    public void list(UUID client, String source, Location where, int day) {
        events.add(new Event(client, source, where, day, true));
    }

    public void clear(UUID client, String source, Location where, int day) {
        events.add(new Event(client, source, where, day, false));
    }

    /** The truth at the source itself, with no delay: is this source listing the client right now? */
    public boolean isListedBy(UUID client, String source) {
        boolean listed = false;
        for (Event e : events) {
            if (e.client().equals(client) && e.source().equals(source)) listed = e.listed();
        }
        return listed;
    }

    /** Days the messenger takes between two places (at least 1). */
    public int delayDays(Location from, Location to) {
        return Math.max(1, (int) Math.ceil(from.distanceTo(to) / blocksPerDay));
    }

    /** What someone at {@code at} knows on {@code today}: is the client listed by any source? */
    public boolean knownAsDefaulter(UUID client, Location at, int today) {
        // Latest news from each source that has already arrived here.
        Map<String, Event> latest = new HashMap<>();
        for (Event e : events) {
            if (!e.client().equals(client)) continue;
            if (e.day() + delayDays(e.where(), at) > today) continue;
            Event known = latest.get(e.source());
            if (known == null || e.day() >= known.day()) latest.put(e.source(), e);
        }
        return latest.values().stream().anyMatch(Event::listed);
    }
}
