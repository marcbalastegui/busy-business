package io.github.marcbalastegui.busybusiness.core.rich;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.random.RandomGenerator;

/**
 * What makes a village rich (Marc, 28 Dec: a village of its own, cultured and rich; commissions with a date first):
 * it has no market but a few big shops, makes nothing, pays more than anybody for fine things, and gives commissions with a date.
 * <p>
 * Three things keep it from being the only place worth selling in: they tire of what they have seen too much of, the
 * whole village has only so much to spend, and nobody deals well with a stranger. The player's fame is not kept here:
 * it is that of the village's {@code Standing}, given with each question.
 */
public final class RichTown {
    /** How a commission ended, for the player to be told, and what it does to their fame. */
    public record Outcome(Commission commission, boolean done, double fame) {}

    /** What is saved. */
    public record State(int day, long purse, Map<String, Double> seen, List<Commission> commissions) {}

    private final RichTuning tuning;
    private final Map<String, Luxury> luxuries = new LinkedHashMap<>();
    /** Units of each good they still have in mind: one week's worth goes by each week. */
    private final Map<String, Double> seen = new HashMap<>();
    private final List<Commission> commissions = new ArrayList<>();
    private int day;
    private long purse;

    public RichTown(RichTuning tuning, List<Luxury> luxuries) {
        if (luxuries.isEmpty()) throw new IllegalArgumentException("a rich village that wants nothing");
        this.tuning = tuning;
        luxuries.forEach(l -> this.luxuries.put(l.good(), l));
        this.purse = tuning.spendsADay() * tuning.purseDays();
    }

    public List<Luxury> luxuries() { return List.copyOf(luxuries.values()); }
    public List<Commission> commissions() { return List.copyOf(commissions); }
    public long purse() { return purse; }
    public int day() { return day; }

    /** Whether they let the player in, or it is the butler at the gate. */
    public boolean isWelcome(double fame) { return fame >= tuning.gateFame(); }

    // ---------------------------------------------------------------- selling

    /** What they pay for one more unit, in cents; 0 if they do not want it. It falls as they tire of it. */
    public long quote(String good, double fame) {
        Luxury l = luxuries.get(good);
        if (l == null) return 0;
        double top = isWelcome(fame) ? 1 + tuning.premium() : 1, tired = Math.max(0, seen.getOrDefault(good, 0.0) / l.aWeek() - 1);
        if (tired >= 1) return 0; // twice what they enjoy: not one more
        return Math.round(l.value() * (top - (top - tuning.boredFloor()) * tired));
    }

    /**
     * The player sells up to {@code units}, each at the price of its moment, as long as they want more, there is
     * money, and it pays at least {@code least} cents.
     *
     * @return units sold, and what was paid for them
     */
    public Sale sell(String good, int units, double fame, long least) {
        int n = 0;
        long paid = 0;
        while (n < units) {
            long price = quote(good, fame);
            if (price <= 0 || price < least || price > purse) break;
            purse -= price;
            paid += price;
            n++;
            seen.merge(good, 1.0, Double::sum);
        }
        return new Sale(n, paid);
    }

    public record Sale(int units, long paid) {}

    // ---------------------------------------------------------------- commissions

    /** The player takes a commission on offer: one at a time, and only who is welcome.
     *
     * @param road days there and back to where the goods come from: they are given on top
     */
    public Optional<Commission> take(UUID id, UUID player, double fame, int road) {
        if (!isWelcome(fame) || commissions.stream().anyMatch(c -> player.equals(c.player()))) return Optional.empty();
        for (int i = 0; i < commissions.size(); i++) {
            Commission c = commissions.get(i);
            if (!c.id().equals(id) || c.player() != null) continue;
            Commission taken = c.takenBy(player, day, road);
            commissions.set(i, taken);
            return Optional.of(taken);
        }
        return Optional.empty();
    }

    /** The player brings all of it, by its day: it is paid even with nothing left to spend, they had set it aside. */
    public Optional<Outcome> deliver(UUID id, UUID player, Map<String, Integer> brought) {
        for (Commission c : commissions) {
            if (!c.id().equals(id) || !player.equals(c.player()) || day > c.due()) continue;
            if (c.wants().entrySet().stream().anyMatch(w -> brought.getOrDefault(w.getKey(), 0) < w.getValue())) return Optional.empty();
            commissions.remove(c);
            return Optional.of(new Outcome(c, true, tuning.done()));
        }
        return Optional.empty();
    }

    // ---------------------------------------------------------------- each day

    /**
     * A new day: there is more to spend, they forget a little of what they had, what was not brought in time is
     * lost, and perhaps there is something new to prepare.
     *
     * @return the commissions somebody failed
     */
    public List<Outcome> nextDay(RandomGenerator random) {
        day++;
        purse = Math.min(purse + tuning.spendsADay(), tuning.spendsADay() * tuning.purseDays());
        seen.replaceAll((good, n) -> Math.max(0, n - luxuries.get(good).aWeek() / 7.0));
        List<Outcome> out = new ArrayList<>();
        for (Commission c : List.copyOf(commissions)) {
            if (c.player() == null ? day <= c.offered() + tuning.open() : day <= c.due()) continue;
            commissions.remove(c);
            if (c.player() != null) out.add(new Outcome(c, false, tuning.failed()));
        }
        if (random.nextDouble() < 1 / tuning.commissionEvery()) commissions.add(draw(random));
        return out;
    }

    /** One or two kinds of thing, for what the village can want. */
    private Commission draw(RandomGenerator random) {
        long worth = tuning.worthLeast() + (long) (random.nextDouble() * (tuning.worthMost() - tuning.worthLeast()));
        List<Luxury> from = new ArrayList<>(luxuries.values());
        int kinds = Math.min(from.size(), 1 + random.nextInt(2));
        Map<String, Integer> wants = new LinkedHashMap<>();
        long value = 0;
        for (int i = 0; i < kinds; i++) {
            Luxury l = from.remove(random.nextInt(from.size()));
            int n = (int) Math.max(1, worth / kinds / l.value());
            wants.put(l.good(), n);
            value += n * l.value();
        }
        int days = tuning.leastDays() + random.nextInt(tuning.mostDays() - tuning.leastDays() + 1);
        Commission.Event[] events = Commission.Event.values();
        return new Commission(new UUID(random.nextLong(), random.nextLong()), events[random.nextInt(events.length)], wants,
                Math.round(value * (1 + tuning.commissionBonus())), day, days, null, -1);
    }

    // ---------------------------------------------------------------- saving

    public State snapshot() { return new State(day, purse, Map.copyOf(seen), List.copyOf(commissions)); }

    public static RichTown restore(RichTuning tuning, List<Luxury> luxuries, State s) {
        RichTown t = new RichTown(tuning, luxuries);
        t.day = s.day();
        t.purse = s.purse();
        if (s.seen() != null) s.seen().forEach((good, n) -> {
            if (t.luxuries.containsKey(good)) t.seen.put(good, n); // a datapack may have taken it away
        });
        if (s.commissions() != null) t.commissions.addAll(s.commissions());
        return t;
    }
}
