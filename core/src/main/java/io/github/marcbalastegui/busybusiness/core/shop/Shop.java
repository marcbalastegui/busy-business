package io.github.marcbalastegui.busybusiness.core.shop;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * A player's shop (DESIGN.md 4.4). The counter sells straight from the storeroom.
 * Customers pay into the till ("caja"), not into the bank account.
 */
public final class Shop {
    private final UUID id;
    private final String name;
    private final String sector;
    private final Map<String, Integer> storeroom = new LinkedHashMap<>();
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
        storeroom.merge(goodId, units, Integer::sum);
    }

    public int stockOf(String goodId) {
        return storeroom.getOrDefault(goodId, 0);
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
        storeroom.put(goodId, stockOf(goodId) - sold);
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
        page.setLeftover(new LinkedHashMap<>(storeroom));
        today = new ShopDayLedger();
        return page;
    }
}
