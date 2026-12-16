package io.github.marcbalastegui.busybusiness.core.market;

import io.github.marcbalastegui.busybusiness.core.econ.Catalog;
import io.github.marcbalastegui.busybusiness.core.econ.Good;
import io.github.marcbalastegui.busybusiness.core.econ.Tuning;

import java.util.HashMap;
import java.util.Map;

/**
 * The village price board (DESIGN.md 4.2): a reference price per good, updated once per day.
 * If villagers wanted more than the shops had, the price goes up; if shops had plenty left over, it goes down.
 */
public final class Lonja {
    private final Catalog catalog;
    private final Tuning tuning;
    private final Map<String, Long> reference = new HashMap<>();

    /** The prices before the last update, to tell which way each one went. */
    private final Map<String, Long> yesterday = new HashMap<>();

    public Lonja(Catalog catalog, Tuning tuning) {
        this.catalog = catalog;
        this.tuning = tuning;
        for (Good good : catalog.goods()) reference.put(good.id(), good.baseValue());
    }

    /** Every reference price, in cents (to save them). */
    public Map<String, Long> prices() { return Map.copyOf(reference); }

    /** Puts back saved reference prices; goods missing from the save keep their base value. */
    public void restore(Map<String, Long> saved) {
        saved.forEach((good, price) -> { if (reference.containsKey(good)) reference.put(good, price); });
    }

    /** The prices before the last day's update, in cents (to save them); empty before the first. */
    public Map<String, Long> yesterday() { return Map.copyOf(yesterday); }

    public void restoreYesterday(Map<String, Long> saved) {
        yesterday.clear();
        yesterday.putAll(saved);
    }

    /** Which way the price went the last day: 1 up, -1 down, 0 the same (or no day has passed). */
    public int trend(String goodId) {
        long now = price(goodId);
        return Long.compare(now, yesterday.getOrDefault(goodId, now));
    }

    /** Reference price in cents. */
    public long price(String goodId) {
        Long price = reference.get(goodId);
        if (price == null) throw new IllegalArgumentException("Unknown good: " + goodId);
        return price;
    }

    /**
     * End-of-day update.
     *
     * @param wanted  units villagers wanted to buy today, per good
     * @param offered units the shops had available today, per good
     */
    public void update(Map<String, Double> wanted, Map<String, Integer> offered) {
        restoreYesterday(reference);
        for (Good good : catalog.goods()) {
            double w = wanted.getOrDefault(good.id(), 0.0);
            double o = offered.getOrDefault(good.id(), 0);
            if (w == 0 && o == 0) continue; // nothing happened: the price stays put
            double ratio = Math.sqrt((w + 1) / (o + 1));
            double factor = clamp(ratio, tuning.lonjaMinFactor(), tuning.lonjaMaxFactor());
            double target = good.baseValue() * factor;
            double current = reference.get(good.id());
            double next = current + (target - current) * tuning.lonjaSmoothing();
            reference.put(good.id(), Math.max(1, Math.round(next)));
        }
    }

    private static double clamp(double v, double min, double max) {
        return Math.max(min, Math.min(max, v));
    }
}
