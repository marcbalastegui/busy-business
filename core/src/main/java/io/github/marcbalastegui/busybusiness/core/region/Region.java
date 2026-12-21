package io.github.marcbalastegui.busybusiness.core.region;

import io.github.marcbalastegui.busybusiness.core.life.Emigrant;
import io.github.marcbalastegui.busybusiness.core.life.LifeEvent;
import io.github.marcbalastegui.busybusiness.core.life.Standing;
import io.github.marcbalastegui.busybusiness.core.life.VillageLife;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * The villages of a region and what goes between them (DESIGN.md 6, "Entre aldeas"): families that move to a
 * neighbour village, the food one has left over and another buys, and what is said of the player.
 * <p>
 * Each village lives its own days (one may be far from the player and catch up later), so everything that travels
 * waits in the other village's mailbox, dated by the calendar, until that village lives that date.
 */
public final class Region {
    public record Member(String id, String name, int x, int z, VillageLife life) {}

    /** A family on the road, due on {@code date} (calendar). */
    public record Arrival(int date, String from, List<Emigrant> family) {}

    /** Something said of the player that reaches a village on {@code date}. */
    public record Heard(int date, UUID player, double change, boolean whole) {}

    /** What is saved: the mailboxes; the members come back from the world each time it loads. */
    public record RegionState(Map<String, List<Arrival>> arrivals, Map<String, List<Heard>> heard,
                              Map<String, Map<String, Double>> offers, Map<String, Long> owed,
                              Map<String, Map<UUID, Double>> fame) {}

    private final RegionTuning tuning;
    private final Map<String, Member> members = new LinkedHashMap<>();
    private final Map<String, List<Arrival>> arrivals = new HashMap<>();
    private final Map<String, List<Heard>> heard = new HashMap<>();
    /** To whom, from whom: meals a neighbour has to spare. */
    private final Map<String, Map<String, Double>> offers = new HashMap<>();
    /** What a village is owed for the food it sold. */
    private final Map<String, Long> owed = new HashMap<>();
    /** The player's fame in each village last night, to tell how much it moved. */
    private final Map<String, Map<UUID, Double>> fame = new HashMap<>();

    /** Counted for the simulator: families and people that moved, and what was paid for the neighbours' food. */
    private int families;
    private int movers;
    private long traded;

    public Region(RegionTuning tuning) { this.tuning = tuning; }

    public int families() { return families; }
    public int movers() { return movers; }
    public long traded() { return traded; }

    public RegionTuning tuning() { return tuning; }

    /** A village joins the region (or comes back, after the world loads). */
    public void join(String id, String name, int x, int z, VillageLife life) {
        members.put(id, new Member(id, name, x, z, life));
        life.setEmigration(family -> place(id, family));
        farFood();
    }

    /** A village the world forgot. What was on the way to it is lost. */
    public void forget(String id) {
        Member m = members.remove(id);
        if (m != null) m.life().setEmigration(family -> Optional.empty());
        arrivals.remove(id);
        heard.remove(id);
        offers.remove(id);
        offers.values().forEach(o -> o.remove(id));
        owed.remove(id);
        fame.remove(id);
        farFood();
    }

    /**
     * The village heard of as {@code from} turned out to be {@code to}, now that the player got there: what was on
     * its way, said of the player or owed goes to the real one.
     */
    public void adopt(String from, String to) {
        List<Arrival> a = arrivals.remove(from);
        if (a != null) arrivals.computeIfAbsent(to, k -> new ArrayList<>()).addAll(a);
        List<Heard> h = heard.remove(from);
        if (h != null) heard.computeIfAbsent(to, k -> new ArrayList<>()).addAll(h);
        Long o = owed.remove(from);
        if (o != null) owed.merge(to, o, Long::sum);
        forget(from);
    }

    private void farFood() {
        for (Member m : members.values()) m.life().setFarFood(neighbours(m.id()).isEmpty() ? 1 : tuning.farShare());
    }

    public Optional<Member> member(String id) { return Optional.ofNullable(members.get(id)); }

    public List<Member> members() { return List.copyOf(members.values()); }

    /** The nearest villages within reach, at most {@link RegionTuning#maxNeighbours}. */
    public List<Member> neighbours(String id) {
        Member me = members.get(id);
        if (me == null) return List.of();
        // A village the pillagers hold is out of the region: nobody goes there, nor trades with it.
        return members.values().stream().filter(m -> m != me && !m.life().occupied() && distance(me, m) <= tuning.neighbourBlocks())
                .sorted(Comparator.comparingDouble(m -> distance(me, m))).limit(tuning.maxNeighbours()).toList();
    }

    private static double distance(Member a, Member b) { return Math.hypot(a.x() - b.x(), a.z() - b.z()); }

    /** Days on the road between two villages. */
    public int travelDays(Member a, Member b) { return Math.max(1, (int) Math.ceil(distance(a, b) / tuning.blocksPerDay())); }

    /** The village somebody who left is on their way to, if they are on the road. */
    public Optional<Member> headingTo(UUID person) {
        for (var en : arrivals.entrySet()) {
            for (Arrival a : en.getValue()) {
                if (a.family().stream().anyMatch(e -> e.person().id().equals(person))) return member(en.getKey());
            }
        }
        return Optional.empty();
    }

    /**
     * Somebody on the road gets there now, seen by the player, with their family (Marc, 18 Dec: they never got there).
     *
     * @return the family's arrival, or nothing if they were not on their way to this village
     */
    public List<LifeEvent> arriveNow(String to, UUID person, int day) {
        Member me = members.get(to);
        if (me == null) return List.of();
        List<LifeEvent> out = new ArrayList<>();
        for (Arrival a : take(arrivals, to, a -> a.family().stream().anyMatch(e -> e.person().id().equals(person)))) {
            out.addAll(me.life().welcome(day, a.family(), a.from()));
        }
        return out;
    }

    /** Grown-ups and children on their way to this village. */
    public int coming(String id) {
        return arrivals.getOrDefault(id, List.of()).stream().mapToInt(a -> a.family().size()).sum();
    }

    // ---------------------------------------------------------------- each day

    /**
     * Before the village's morning: who arrives today, what the neighbours say of the player, the food they have to
     * spare and the money for what the village sold them.
     *
     * @return the arrivals, for the Minecraft layer to bring them walking
     */
    public List<LifeEvent> beforeMorning(String id, int day) {
        Member me = members.get(id);
        if (me == null) return List.of();
        VillageLife life = me.life();
        int date = life.calendarDay(day);
        List<LifeEvent> out = new ArrayList<>();
        for (Arrival a : take(arrivals, id, a -> a.date() <= date)) out.addAll(life.welcome(day, a.family(), a.from()));
        Map<UUID, Double> last = fame.computeIfAbsent(id, k -> new HashMap<>());
        for (Heard h : take(heard, id, h -> h.date() <= date)) {
            double moved = life.standing().hearFromAfar(h.player(), h.change(), h.whole());
            last.computeIfPresent(h.player(), (k, v) -> v + moved); // heard here, not done here: it does not go back
        }
        life.setNeighbourFood(offers.getOrDefault(id, Map.of()).values().stream().mapToDouble(x -> x).sum());
        life.setVendorsFrom(neighbours(id).stream().map(Member::name).toList());
        // Parcels go only to villages the player has been to: a heard-of one has nobody they could find yet.
        List<Member> real = neighbours(id).stream().filter(m -> !m.id().startsWith("far:")).toList();
        Member here = members.get(id);
        life.setAbroad(r -> {
            if (real.isEmpty()) return Optional.empty();
            Member m = real.get(r.nextInt(real.size()));
            var grown = m.life().people().stream().filter(p -> !p.isChild()).toList();
            if (grown.isEmpty()) return Optional.empty();
            var p = grown.get(r.nextInt(grown.size()));
            return Optional.of(new io.github.marcbalastegui.busybusiness.core.life.Standing.Abroad(m.name(), p.id(),
                    p.name(), travelDays(here, m)));
        });
        Long cents = owed.remove(id);
        if (cents != null) life.sellAbroad(cents);
        return out;
    }

    /** After the village's evening: what it has left over, what it owes, and what is said of the player there. */
    public void afterEvening(String id, int day) {
        Member me = members.get(id);
        if (me == null) return;
        VillageLife life = me.life();
        int date = life.calendarDay(day);
        List<Member> near = neighbours(id);
        for (Member n : near) {
            offers.computeIfAbsent(n.id(), k -> new HashMap<>()).put(id, life.foodLeft() * tuning.surplusShare() / near.size());
        }
        long bill = life.takeNeighbourBill();
        Map<String, Double> from = offers.getOrDefault(id, Map.of());
        double total = from.values().stream().mapToDouble(x -> x).sum();
        traded += bill;
        if (bill > 0 && total > 0) {
            from.forEach((who, meals) -> owed.merge(who, Math.round(bill * meals / total), Long::sum));
        }
        Standing standing = life.standing();
        Map<UUID, Double> last = fame.computeIfAbsent(id, k -> new HashMap<>());
        for (UUID player : standing.players()) {
            double now = standing.fame(player);
            Double before = last.get(player);
            if (before == null) {
                last.put(player, now);
                continue;
            }
            double change = (now - before) * tuning.rumourShare();
            if (Math.abs(change) < tuning.rumourMin()) continue; // small changes add up first
            last.put(player, now);
            for (Member n : near) post(heard, n.id(), new Heard(date + travelDays(me, n), player, change, false));
        }
        for (Standing.News w : standing.takeWholeNews()) {
            for (Member n : near) post(heard, n.id(), new Heard(date + travelDays(me, n), w.player(), w.change(), true));
        }
    }

    /**
     * Where a family that leaves goes: the neighbour with room for all of them and the most food, if it is not in
     * hard times itself. None: they are lost, as before.
     */
    private Optional<String> place(String fromId, List<Emigrant> family) {
        Member from = members.get(fromId);
        if (from == null || family.isEmpty()) return Optional.empty();
        return neighbours(fromId).stream()
                .filter(n -> !n.life().hardTimes() && n.life().room() - coming(n.id()) >= family.size())
                .max(Comparator.comparingDouble(n -> n.life().foodPerHead()))
                .map(n -> {
                    int date = from.life().calendarDay(from.life().today()) + travelDays(from, n);
                    post(arrivals, n.id(), new Arrival(date, from.name(), List.copyOf(family)));
                    families++;
                    movers += family.size();
                    return n.name();
                });
    }

    /**
     * Something outside the villages (an estate) offers {@code meals} of food to {@code village} for tomorrow: it
     * joins what the neighbours offer, and is paid its part of the bill like them ({@link #collect}).
     */
    public void offerFood(String from, String village, double meals) {
        if (!members.containsKey(village)) return;
        if (meals <= 0) {
            Map<String, Double> o = offers.get(village);
            if (o != null) o.remove(from);
            return;
        }
        offers.computeIfAbsent(village, k -> new HashMap<>()).put(from, meals);
    }

    /** What the villages paid {@code who} for its food since the last call. */
    public long collect(String who) {
        Long c = owed.remove(who);
        return c == null ? 0 : c;
    }

    /**
     * Someone from outside the region's villages (a hiker the player sent there) comes to live in {@code to}: they
     * arrive on the calendar date {@code date}.
     *
     * @return false if that village is not in the region
     */
    public boolean send(String to, int date, String from, List<Emigrant> family) {
        if (!members.containsKey(to) || family.isEmpty()) return false;
        post(arrivals, to, new Arrival(date, from, List.copyOf(family)));
        families++;
        movers += family.size();
        return true;
    }

    /** Days on the road from a point to a village of the region. */
    public int travelDays(int x, int z, Member to) {
        return Math.max(1, (int) Math.ceil(Math.hypot(to.x() - x, to.z() - z) / tuning.blocksPerDay()));
    }

    private static <T> void post(Map<String, List<T>> box, String id, T item) {
        box.computeIfAbsent(id, k -> new ArrayList<>()).add(item);
    }

    private static <T> List<T> take(Map<String, List<T>> box, String id, Predicate<T> due) {
        List<T> mine = box.get(id);
        if (mine == null) return List.of();
        List<T> out = mine.stream().filter(due).toList();
        mine.removeAll(out);
        return out;
    }

    // ---------------------------------------------------------------- saving

    public RegionState snapshot() {
        Map<String, List<Arrival>> a = new HashMap<>();
        arrivals.forEach((k, v) -> a.put(k, List.copyOf(v)));
        Map<String, List<Heard>> h = new HashMap<>();
        heard.forEach((k, v) -> h.put(k, List.copyOf(v)));
        Map<String, Map<String, Double>> o = new HashMap<>();
        offers.forEach((k, v) -> o.put(k, Map.copyOf(v)));
        Map<String, Map<UUID, Double>> f = new HashMap<>();
        fame.forEach((k, v) -> f.put(k, Map.copyOf(v)));
        return new RegionState(a, h, o, Map.copyOf(owed), f);
    }

    public void restore(RegionState s) {
        if (s == null) return;
        if (s.arrivals() != null) s.arrivals().forEach((k, v) -> arrivals.put(k, new ArrayList<>(v)));
        if (s.heard() != null) s.heard().forEach((k, v) -> heard.put(k, new ArrayList<>(v)));
        if (s.offers() != null) s.offers().forEach((k, v) -> offers.put(k, new HashMap<>(v)));
        if (s.owed() != null) owed.putAll(s.owed());
        if (s.fame() != null) s.fame().forEach((k, v) -> fame.put(k, new HashMap<>(v)));
    }
}
