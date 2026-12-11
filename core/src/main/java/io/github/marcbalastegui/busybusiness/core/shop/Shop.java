package io.github.marcbalastegui.busybusiness.core.shop;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.ToIntFunction;

/**
 * A player's shop (DESIGN.md 4.4). The counter sells straight from the storeroom.
 * Customers pay into the till ("caja"), not into the bank account.
 * The storeroom keeps each good in batches by arrival day: the counter sells the oldest first and
 * perishable goods past their shelf life are thrown away at night.
 */
public final class Shop {
    private final UUID id;
    private final String name;
    private final String sector;
    /** A batch of a good that arrived on the same day (days counted by the shop, one per closeDay). */
    private static final class Batch {
        final int arrivalDay;
        int units;
        Batch(int arrivalDay, int units) { this.arrivalDay = arrivalDay; this.units = units; }
    }

    private final Map<String, Deque<Batch>> storeroom = new LinkedHashMap<>();
    private int shopDay;
    private final Map<String, Long> prices = new HashMap<>();
    private long till;
    private boolean closedForHolidays;
    private ShopDayLedger today = new ShopDayLedger();

    public Shop(UUID id, String name, String sector) {
        this.id = id;
        this.name = name;
        this.sector = sector;
    }

    /** Convenience for tests and the simulator: the id is derived from the name. */
    public Shop(String name, String sector) {
        this(UUID.nameUUIDFromBytes(name.getBytes(java.nio.charset.StandardCharsets.UTF_8)), name, sector);
    }

    /** Stable id: villagers remember shops by it (their opinion of the shop). */
    public UUID id() { return id; }
    public String name() { return name; }
    public String sector() { return sector; }
    public long till() { return till; }

    public boolean isClosedForHolidays() { return closedForHolidays; }
    public void setClosedForHolidays(boolean closed) { this.closedForHolidays = closed; }

    /** Puts goods into the storeroom (a supplier delivery or the player's own production). */
    public void stock(String goodId, int units) {
        if (units < 0) throw new IllegalArgumentException("units must not be negative");
        if (units == 0) return;
        Deque<Batch> batches = storeroom.computeIfAbsent(goodId, k -> new ArrayDeque<>());
        Batch last = batches.peekLast();
        if (last != null && last.arrivalDay == shopDay) last.units += units;
        else batches.addLast(new Batch(shopDay, units));
    }

    public int stockOf(String goodId) {
        Deque<Batch> batches = storeroom.get(goodId);
        return batches == null ? 0 : batches.stream().mapToInt(b -> b.units).sum();
    }

    /**
     * Night: throws away perishable goods that have been in the storeroom for their whole shelf life,
     * and notes them in today's page. Bread with a 4-day life that arrived this morning can be sold
     * today and the next 3 days.
     *
     * @param shelfLifeDays shelf life per good id (0 = never goes bad)
     */
    public void discardExpired(ToIntFunction<String> shelfLifeDays) {
        for (var entry : storeroom.entrySet()) {
            int life = shelfLifeDays.applyAsInt(entry.getKey());
            if (life <= 0) continue;
            Deque<Batch> batches = entry.getValue();
            while (!batches.isEmpty() && shopDay - batches.peekFirst().arrivalDay >= life - 1) {
                today.recordSpoiled(entry.getKey(), batches.pollFirst().units);
            }
        }
    }

    /** What the player wrote on the price board, in cents. */
    public void setPrice(String goodId, long cents) {
        if (cents <= 0) throw new IllegalArgumentException("price must be positive");
        prices.put(goodId, cents);
    }

    /** The price if the good is on sale and in stock right now. */
    public Optional<Long> offer(String goodId) {
        if (closedForHolidays) return Optional.empty();
        Long price = prices.get(goodId);
        if (price == null || stockOf(goodId) <= 0) return Optional.empty();
        return Optional.of(price);
    }

    /** Whether the good is on the price board at all (even if sold out). */
    public boolean sells(String goodId) {
        return prices.containsKey(goodId);
    }

    /** Sells up to {@code units}; returns how many were actually sold. */
    public int sell(String goodId, int units) {
        Optional<Long> price = offer(goodId);
        if (price.isEmpty() || units <= 0) return 0;
        int sold = Math.min(units, stockOf(goodId));
        int left = sold;
        Deque<Batch> batches = storeroom.get(goodId);
        while (left > 0) {
            Batch oldest = batches.peekFirst();
            int take = Math.min(left, oldest.units);
            oldest.units -= take;
            left -= take;
            if (oldest.units == 0) batches.pollFirst();
        }
        long revenue = sold * price.get();
        till += revenue;
        today.recordSale(goodId, sold, revenue);
        return sold;
    }

    /** Takes the money out of the till (to carry it to the bank). */
    public long emptyTill() {
        long amount = till;
        till = 0;
        return amount;
    }

    public ShopDayLedger today() { return today; }

    /** Closes the day: returns today's ledger page and starts a new one. */
    public ShopDayLedger closeDay() {
        ShopDayLedger page = today;
        Map<String, Integer> leftover = new LinkedHashMap<>();
        for (String goodId : storeroom.keySet()) leftover.put(goodId, stockOf(goodId));
        page.setLeftover(leftover);
        today = new ShopDayLedger();
        shopDay++;
        return page;
    }
}
