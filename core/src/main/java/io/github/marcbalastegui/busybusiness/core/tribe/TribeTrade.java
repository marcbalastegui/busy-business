package io.github.marcbalastegui.busybusiness.core.tribe;

import io.github.marcbalastegui.busybusiness.core.econ.Money;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The barter of the tribe: one offers something and they show what they would give for it. There is not one emerald
 * in it (Marc, T2): each thing has a worth only to compare it with the others.
 * <p>
 * What keeps it from being a mine: they never take back what they give, so there is no going round inside; they make
 * only so much a week, so going round outside is no faster than that; and they tire of being brought always the same.
 * With trust they give more for the same. Trust is each player's own; what they have, and are tired of, is for everybody.
 */
public final class TribeTrade {
    /** What is saved. {@code earned} is the trust of today, which counts from tomorrow. */
    public record State(int day, Map<String, Double> store, Map<String, Double> seen, Map<UUID, Double> trust, Map<UUID, Double> earned) {}

    private static final double TINY = 1e-9;

    private final TribeTuning tuning;
    private final Map<String, Wish> wishes = new LinkedHashMap<>();
    private final Map<String, Ware> wares = new LinkedHashMap<>();
    /** What they have of each ware: one being made is a part of one. */
    private final Map<String, Double> store = new HashMap<>();
    /** Units of each wish they still have in mind: one week's worth goes by each week. */
    private final Map<String, Double> seen = new HashMap<>();
    private final Map<UUID, Double> trust = new HashMap<>();
    private final Map<UUID, Double> earned = new HashMap<>();
    private int day;

    public TribeTrade(TribeTuning tuning, List<Wish> wishes, List<Ware> wares) {
        if (wishes.isEmpty() || wares.isEmpty()) throw new IllegalArgumentException("a barter of nothing");
        this.tuning = tuning;
        wishes.forEach(w -> this.wishes.put(w.good(), w));
        for (Ware w : wares) {
            if (this.wishes.containsKey(w.good())) throw new IllegalArgumentException("both wanted and given: " + w.good());
            this.wares.put(w.good(), w);
            store.put(w.good(), (double) w.aWeek());
        }
    }

    public List<Wish> wishes() { return List.copyOf(wishes.values()); }
    public List<Ware> wares() { return List.copyOf(wares.values()); }
    public int day() { return day; }
    /** Whole ones they can give now. */
    public int stock(String ware) { return (int) (store.getOrDefault(ware, 0.0) + TINY); }
    public double trust(UUID player) { return trust.getOrDefault(player, 0.0); }

    /** How tired they are of something, from 0 to 1: at 1 they want no more of it. For them to say it. */
    public double tired(String good) {
        Wish w = wishes.get(good);
        return w == null ? 1 : tired(w, seen.getOrDefault(good, 0.0));
    }

    private static double tired(Wish w, double units) { return Math.clamp(units / w.aWeek() - 1, 0, 1); }

    /** What they give for each thing they get, in worth. */
    public double rate(UUID player) {
        return tuning.stranger() + (tuning.friend() - tuning.stranger()) * trust(player) / TribeTuning.FULL_TRUST;
    }

    // ---------------------------------------------------------------- bartering

    /**
     * The player offers up to {@code units} of something: what they would give for it, one deal for each ware. None if
     * they do not want it, are sick of it, have nothing left, or it is too little for a single one of theirs.
     */
    public List<Deal> offer(UUID player, String good, int units) {
        Wish w = wishes.get(good);
        if (w == null || units < 1) return List.of();
        // What the first one, the first two... count for: each one a little less once they have had enough.
        List<Double> counts = new ArrayList<>();
        double before = seen.getOrDefault(good, 0.0), total = 0, rate = rate(player);
        for (int i = 0; i < units; i++) {
            double tired = tired(w, before + i);
            if (tired >= 1) break;
            total += w.worth() * (1 - (1 - tuning.boredFloor()) * tired) * rate;
            counts.add(total);
        }
        List<Deal> out = new ArrayList<>();
        for (Ware ware : wares.values()) {
            int gives = (int) Math.min(stock(ware.good()), (total + TINY) / ware.worth());
            if (gives < 1) continue;
            int takes = 1;
            while (counts.get(takes - 1) + TINY < gives * ware.worth()) takes++;
            out.add(new Deal(good, takes, ware.good(), gives));
        }
        return out;
    }

    /**
     * The player takes one of the deals. Moving the things from hand to hand is for whoever calls this.
     *
     * @return false if it no longer stands: somebody else was quicker, or the day has changed
     */
    public boolean accept(UUID player, Deal deal) {
        if (!offer(player, deal.good(), deal.takes()).contains(deal)) return false;
        double got = 0, before = seen.getOrDefault(deal.good(), 0.0);
        Wish w = wishes.get(deal.good());
        for (int i = 0; i < deal.takes(); i++) got += w.worth() * (1 - (1 - tuning.boredFloor()) * tired(w, before + i));
        seen.put(deal.good(), before + deal.takes());
        store.merge(deal.ware(), -(double) deal.gives(), Double::sum);
        befriend(player, got / Money.SCALE * tuning.trustEach());
        return true;
    }

    /** Trust won some other way than bartering, or lost if it is less than 0. It counts from tomorrow. */
    public void befriend(UUID player, double much) { earned.merge(player, much, Double::sum); }

    /** They trust them this much from now on, if it was less: to try things. */
    public void trusted(UUID player, double much) { trust.merge(player, much, Math::max); }

    // ---------------------------------------------------------------- each day

    /** A new day: they make a little more of theirs, use a little of what they got, and trust goes up or down. */
    public void nextDay() {
        day++;
        store.replaceAll((good, n) -> Math.max(n, Math.min(n + wares.get(good).aWeek() / 7.0, wares.get(good).aWeek() * tuning.storeWeeks())));
        seen.replaceAll((good, n) -> Math.max(0, n - wishes.get(good).aWeek() / 7.0));
        earned.forEach((p, much) -> trust.merge(p, Math.min(much, tuning.trustADay()), Double::sum));
        earned.clear();
        trust.replaceAll((p, t) -> Math.clamp(t - tuning.forgets(), 0, TribeTuning.FULL_TRUST));
        trust.values().removeIf(t -> t <= 0);
    }

    // ---------------------------------------------------------------- saving

    public State snapshot() { return new State(day, Map.copyOf(store), Map.copyOf(seen), Map.copyOf(trust), Map.copyOf(earned)); }

    public static TribeTrade restore(TribeTuning tuning, List<Wish> wishes, List<Ware> wares, State s) {
        TribeTrade t = new TribeTrade(tuning, wishes, wares);
        t.day = s.day();
        // A datapack may have taken something away, or added it: what is new starts with a week of it.
        s.store().forEach((good, n) -> t.store.computeIfPresent(good, (g, week) -> n));
        s.seen().forEach((good, n) -> {
            if (t.wishes.containsKey(good)) t.seen.put(good, n);
        });
        t.trust.putAll(s.trust());
        t.earned.putAll(s.earned());
        return t;
    }
}
