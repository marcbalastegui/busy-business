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
    private double playerPresence = 1.0;
    private boolean staffed;
    private double reach = 1.0;
    private boolean premises = true;
    /** Sectors the shop may sell today: its company's licences that are not suspended (DESIGN.md 4.4). */
    private java.util.Set<String> sectors;
    private ShopDayLedger today = new ShopDayLedger();

    public Shop(UUID id, String name, String sector) {
        this.id = id;
        this.name = name;
        this.sector = sector;
        this.sectors = java.util.Set.of(sector);
    }

    /** Convenience for tests and the simulator: the id is derived from the name. */
    public Shop(String name, String sector) {
        this(UUID.nameUUIDFromBytes(name.getBytes(java.nio.charset.StandardCharsets.UTF_8)), name, sector);
    }

    /** Whether the shop may sell goods of this sector (it has a licence for it and it is not suspended). */
    public boolean covers(String sector) { return sectors.contains(sector); }
    public java.util.Set<String> sectors() { return sectors; }
    /** The company's licences in force: called by the agency when a licence is added, suspended or restored. */
    public void setSectors(java.util.Set<String> sectors) { this.sectors = java.util.Set.copyOf(sectors); }

    /** What is written on the price board, in cents. */
    public Map<String, Long> prices() { return java.util.Collections.unmodifiableMap(prices); }

    /** Rubs a good off the price board: the counter stops selling it. */
    public void removePrice(String goodId) { prices.remove(goodId); }

    /** Goods with anything in the storeroom. */
    public java.util.Set<String> storedGoods() {
        java.util.Set<String> out = new java.util.LinkedHashSet<>();
        storeroom.forEach((good, batches) -> { if (!batches.isEmpty()) out.add(good); });
        return out;
    }

    /**
     * Takes goods out of the storeroom without selling them (the player took them out of the chest). The newest
     * go first, as a player would grab what they just put in. Returns how many were taken.
     */
    public int remove(String goodId, int units) {
        Deque<Batch> batches = storeroom.get(goodId);
        int left = units;
        while (batches != null && left > 0 && !batches.isEmpty()) {
            Batch newest = batches.peekLast();
            int take = Math.min(left, newest.units);
            newest.units -= take;
            left -= take;
            if (newest.units == 0) batches.pollLast();
        }
        return units - left;
    }

    /**
     * Takes some money out of the till (whole emeralds, in the Minecraft layer). Returns false and takes nothing
     * if there is not that much.
     */
    public boolean takeFromTill(long cents) {
        if (cents < 0 || cents > till) return false;
        till -= cents;
        return true;
    }

    /** Puts money into the till (what the owner starts with). */
    public void addToTill(long cents) {
        if (cents < 0) throw new IllegalArgumentException("cents must not be negative");
        till += cents;
    }

    /** What to save. The day's ledger is not saved: the game saves between days. */
    public io.github.marcbalastegui.busybusiness.core.save.ShopState snapshot() {
        java.util.List<io.github.marcbalastegui.busybusiness.core.save.ShopState.Batch> out = new java.util.ArrayList<>();
        storeroom.forEach((good, batches) -> batches.forEach(b -> out.add(
                new io.github.marcbalastegui.busybusiness.core.save.ShopState.Batch(good, b.arrivalDay, b.units))));
        return new io.github.marcbalastegui.busybusiness.core.save.ShopState(id, name, sector, sectors, shopDay,
                Map.copyOf(prices), till, out, closedForHolidays, staffed, reach, premises);
    }

    /** Rebuilds a saved shop. */
    public static Shop restore(io.github.marcbalastegui.busybusiness.core.save.ShopState s) {
        Shop shop = new Shop(s.id(), s.name(), s.sector());
        shop.sectors = java.util.Set.copyOf(s.sectors());
        shop.shopDay = s.shopDay();
        shop.prices.putAll(s.prices());
        shop.till = s.till();
        for (var b : s.batches()) {
            shop.storeroom.computeIfAbsent(b.goodId(), k -> new ArrayDeque<>()).addLast(new Batch(b.arrivalDay(), b.units()));
        }
        shop.closedForHolidays = s.closedForHolidays();
        shop.staffed = s.staffed();
        shop.reach = s.reach();
        shop.premises = s.premises();
        return shop;
    }

    /** Whether anything is on the price board. */
    public boolean hasPrices() { return !prices.isEmpty(); }

    /** Stable id: villagers remember shops by it (their opinion of the shop). */
    public UUID id() { return id; }
    public String name() { return name; }
    public String sector() { return sector; }
    public long till() { return till; }

    public boolean isClosedForHolidays() { return closedForHolidays; }
    public void setClosedForHolidays(boolean closed) { this.closedForHolidays = closed; }

    /**
     * Share of today the player spent at the counter, 0..1 (the Minecraft layer measures it). Without a
     * shop assistant, each customer finds the shop open with this probability (DESIGN.md 4.10).
     */
    public void setPlayerPresence(double share) {
        if (share < 0 || share > 1) throw new IllegalArgumentException("presence must be between 0 and 1");
        this.playerPresence = share;
    }

    /** Whether a shop assistant is minding the counter (then the shop is open all day). */
    public boolean isStaffed() { return staffed; }
    public void setStaffed(boolean staffed) { this.staffed = staffed; }

    /** Chance that a customer finds someone at the counter today (holidays aside). */
    public double attendance() {
        return staffed ? 1.0 : playerPresence;
    }

    /**
     * Share of the village's customers who come this way, 0..1: depends on how far from the square the shop
     * stands (DESIGN.md 4.7). The rest do not pass by today and do not notice the shop.
     */
    public double reach() { return reach; }
    public void setReach(double reach) {
        if (reach < 0 || reach > 1) throw new IllegalArgumentException("reach must be between 0 and 1");
        this.reach = reach;
    }

    /**
     * Whether the shop stands on land the company owns or rents (DESIGN.md 4.7). Without it, the counter does
     * not open: the stall was lost, the plot reclaimed or seized.
     */
    public boolean hasPremises() { return premises; }
    public void setPremises(boolean premises) { this.premises = premises; }

    /** Open today, as far as the shop itself goes: not on holidays and with premises. */
    public boolean isOpenForBusiness() { return premises && !closedForHolidays; }

    /** Puts goods into the storeroom (a supplier delivery or the player's own production). */
    public void stock(String goodId, int units) {
        if (units < 0) throw new IllegalArgumentException("units must not be negative");
        if (units == 0) return;
        Deque<Batch> batches = storeroom.computeIfAbsent(goodId, k -> new ArrayDeque<>());
        Batch last = batches.peekLast();
        if (last != null && last.arrivalDay == shopDay) last.units += units;
        else batches.addLast(new Batch(shopDay, units));
    }

    /** A batch as the storeroom screen sees it: its units, and the days it can still be sold after today. */
    public record BatchView(int units, int daysLeft) {}

    /**
     * The batches of a good, oldest first (the order the counter sells them). {@code daysLeft} is 0 if it goes bad
     * tonight, -1 if it never does.
     *
     * @param shelfLifeDays the good's shelf life (0 = never goes bad)
     */
    public java.util.List<BatchView> batchesOf(String goodId, int shelfLifeDays) {
        Deque<Batch> batches = storeroom.get(goodId);
        if (batches == null) return java.util.List.of();
        java.util.List<BatchView> out = new java.util.ArrayList<>();
        for (Batch b : batches) {
            int left = shelfLifeDays <= 0 ? -1 : Math.max(0, shelfLifeDays - 1 - (shopDay - b.arrivalDay));
            out.add(new BatchView(b.units, left));
        }
        return out;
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

    /** Goods ruined by water: out of the storeroom, the oldest first, and into today's page. Returns how many. */
    public int spoil(String goodId, int units) {
        Deque<Batch> batches = storeroom.get(goodId);
        int left = units;
        while (batches != null && left > 0 && !batches.isEmpty()) {
            Batch oldest = batches.peekFirst();
            int take = Math.min(left, oldest.units);
            oldest.units -= take;
            left -= take;
            if (oldest.units == 0) batches.pollFirst();
        }
        today.recordSpoiled(goodId, units - left);
        return units - left;
    }

    /** What the player wrote on the price board, in cents. */
    public void setPrice(String goodId, long cents) {
        if (cents <= 0) throw new IllegalArgumentException("price must be positive");
        prices.put(goodId, cents);
    }

    /** The price if the good is on sale and in stock right now. */
    public Optional<Long> offer(String goodId) {
        if (!isOpenForBusiness()) return Optional.empty();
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
        return price.isEmpty() ? 0 : supply(goodId, units, price.get());
    }

    /** Hands over up to {@code units}, the oldest first, at a price agreed apart from the price board. Returns how many. */
    public int supply(String goodId, int units, long price) {
        int sold = Math.min(units, stockOf(goodId));
        if (sold <= 0) return 0;
        int left = sold;
        Deque<Batch> batches = storeroom.get(goodId);
        while (left > 0) {
            Batch oldest = batches.peekFirst();
            int take = Math.min(left, oldest.units);
            oldest.units -= take;
            left -= take;
            if (oldest.units == 0) batches.pollFirst();
        }
        long revenue = sold * price;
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
