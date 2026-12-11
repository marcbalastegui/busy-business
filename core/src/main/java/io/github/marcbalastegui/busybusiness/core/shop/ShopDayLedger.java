package io.github.marcbalastegui.busybusiness.core.shop;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * One day of a shop, the raw material for a page of the cash book (DESIGN.md 4.9):
 * what was sold, for how much, what was left, what went bad, and what customers asked for but did not get.
 */
public final class ShopDayLedger {
    /**
     * Why a customer left without buying. DISTRUST: they would not buy here at all because of
     * how they were treated before (reputation, DESIGN.md 4.2b).
     */
    public enum Missed { OUT_OF_STOCK, TOO_EXPENSIVE, DISTRUST }

    private final Map<String, Integer> unitsSold = new LinkedHashMap<>();
    private final Map<String, Long> revenue = new LinkedHashMap<>();
    private final Map<String, Map<Missed, Integer>> missed = new LinkedHashMap<>();
    private final Map<String, Integer> spoiled = new LinkedHashMap<>();
    private Map<String, Integer> leftover = Map.of();

    void recordSale(String goodId, int units, long cents) {
        unitsSold.merge(goodId, units, Integer::sum);
        revenue.merge(goodId, cents, Long::sum);
    }

    public void recordMissed(String goodId, Missed reason) {
        missed.computeIfAbsent(goodId, k -> new LinkedHashMap<>()).merge(reason, 1, Integer::sum);
    }

    void recordSpoiled(String goodId, int units) {
        if (units > 0) spoiled.merge(goodId, units, Integer::sum);
    }

    void setLeftover(Map<String, Integer> leftover) {
        this.leftover = Collections.unmodifiableMap(leftover);
    }

    public Map<String, Integer> unitsSold() { return Collections.unmodifiableMap(unitsSold); }
    public Map<String, Long> revenueByGood() { return Collections.unmodifiableMap(revenue); }
    public Map<String, Map<Missed, Integer>> missed() { return Collections.unmodifiableMap(missed); }
    public Map<String, Integer> leftover() { return leftover; }
    /** Units thrown away tonight because they went bad ("se echó a perder"). */
    public Map<String, Integer> spoiled() { return Collections.unmodifiableMap(spoiled); }

    public int spoiledCount(String goodId) {
        return spoiled.getOrDefault(goodId, 0);
    }

    public long totalRevenue() {
        return revenue.values().stream().mapToLong(Long::longValue).sum();
    }

    public int totalUnitsSold() {
        return unitsSold.values().stream().mapToInt(Integer::intValue).sum();
    }

    public int missedCount(String goodId, Missed reason) {
        return missed.getOrDefault(goodId, Map.of()).getOrDefault(reason, 0);
    }
}
