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
    public enum Missed { OUT_OF_STOCK, TOO_EXPENSIVE, DISTRUST, CLOSED }

    /**
     * How a customer reacted today, the raw material for the "customer comments" of the cash book
     * (DESIGN.md 4.9). It comes from the same moments that move their opinion of the shop.
     */
    public enum Reaction {
        /** Bought at a fair price. */
        FAIR_DEAL,
        /** Bought, but found it dear. */
        DEAR_DEAL,
        /** Bought at an abusive price. */
        ABUSIVE_DEAL,
        /** Left without buying because of the price. */
        TOO_EXPENSIVE,
        /** Wanted something the shop did not have. */
        OUT_OF_STOCK,
        /** Would not buy here at all because of how they were treated. */
        WONT_COME_BACK,
        /** Came and found nobody at the counter. */
        FOUND_CLOSED
    }

    /** Who reacted how to what: the reaction, the good and the customer's profession. */
    public record ReactionKey(Reaction reaction, String goodId, String professionId) {}

    private final Map<String, Integer> unitsSold = new LinkedHashMap<>();
    private final Map<String, Long> revenue = new LinkedHashMap<>();
    private final Map<String, Map<Missed, Integer>> missed = new LinkedHashMap<>();
    private final Map<String, Integer> spoiled = new LinkedHashMap<>();
    private final Map<ReactionKey, Integer> reactions = new LinkedHashMap<>();
    private Map<String, Integer> leftover = Map.of();
    /** The villagers who came by today (bought, or asked and did not take): each counts once. */
    private final java.util.Set<java.util.UUID> customers = new java.util.HashSet<>();

    void recordSale(String goodId, int units, long cents) {
        unitsSold.merge(goodId, units, Integer::sum);
        revenue.merge(goodId, cents, Long::sum);
    }

    public void recordMissed(String goodId, Missed reason) {
        missed.computeIfAbsent(goodId, k -> new LinkedHashMap<>()).merge(reason, 1, Integer::sum);
    }

    public void recordReaction(Reaction reaction, String goodId, String professionId) {
        reactions.merge(new ReactionKey(reaction, goodId, professionId), 1, Integer::sum);
    }

    /** A villager came by the shop today (asked for something, whether they took it or not). */
    public void recordCustomer(java.util.UUID villager) {
        customers.add(villager);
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

    /** How many customers reacted each way today. */
    public Map<ReactionKey, Integer> reactions() { return Collections.unmodifiableMap(reactions); }

    /** How many different villagers came by today. */
    public int customers() { return customers.size(); }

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
