package io.github.marcbalastegui.busybusiness.core.supply;

import io.github.marcbalastegui.busybusiness.core.bank.Bank;
import io.github.marcbalastegui.busybusiness.core.bank.Bill;
import io.github.marcbalastegui.busybusiness.core.bank.Concept;
import io.github.marcbalastegui.busybusiness.core.bank.DefaulterRegistry;
import io.github.marcbalastegui.busybusiness.core.bank.Location;
import io.github.marcbalastegui.busybusiness.core.econ.Catalog;
import io.github.marcbalastegui.busybusiness.core.shop.Shop;
import io.github.marcbalastegui.busybusiness.core.village.Village;
import io.github.marcbalastegui.busybusiness.core.village.Villager;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.function.Function;

import io.github.marcbalastegui.busybusiness.core.save.SupplyState;
import java.util.UUID;
import java.util.random.RandomGenerator;

/**
 * The village's producers acting as suppliers for businesses (DESIGN.md 4.8).
 *
 * <p>Call {@link #morning(int, RandomGenerator)} once per game day, after the bank's dawn
 * ({@link Bank#startDay(int)}) and before the village's day, so goods are in the storeroom when
 * customers come.
 */
public final class Suppliers {
    private final Village village;
    private final Catalog catalog;
    private final Bank bank;
    private final DefaulterRegistry registry;
    private final Location location;
    private final SupplyTuning tuning;
    private final List<SupplyContract> contracts = new ArrayList<>();
    private final Map<UUID, Double> reliability = new HashMap<>();
    /** (buyer, producer source) pairs on the register, and the day they last owed nothing (or -1). */
    private final Map<String, Integer> listedSettledSince = new LinkedHashMap<>();
    private final List<Bill> handledFailures = new ArrayList<>();
    private Dock dock = (contract, units) -> units;

    /**
     * Where deliveries go. In the game, the shop's storerooms: what does not fit is not delivered, nor charged,
     * nor indemnified (decided by Marc on 13 Dec). By default everything fits (simulator).
     */
    @FunctionalInterface
    public interface Dock {
        /** Puts up to {@code units} of the contract's good away and returns how many fitted. */
        int take(SupplyContract contract, int units);
    }

    public void setDock(Dock dock) { this.dock = dock; }

    public Suppliers(Village village, Catalog catalog, Bank bank, DefaulterRegistry registry, Location location,
                     SupplyTuning tuning) {
        this.village = village;
        this.catalog = catalog;
        this.bank = bank;
        this.registry = registry;
        this.location = location;
        this.tuning = tuning;
    }

    public List<SupplyContract> contracts() { return Collections.unmodifiableList(contracts); }

    public java.util.Optional<SupplyContract> contract(UUID id) {
        return contracts.stream().filter(c -> c.id().equals(id)).findFirst();
    }

    /** How a producer appears on bills and on the defaulters' register. */
    public static String source(UUID producer) {
        return "supplier:" + producer;
    }

    // ---------------------------------------------------------------- producers

    /** Chance this producer delivers on a given day. Fixed per villager (derived from their id). */
    public double reliability(UUID producer) {
        return reliability.computeIfAbsent(producer, id -> {
            Random r = new Random(id.getMostSignificantBits() ^ id.getLeastSignificantBits());
            return tuning.minReliability() + r.nextDouble() * (tuning.maxReliability() - tuning.minReliability());
        });
    }

    /** For tests and the simulator: force a producer's reliability. */
    public void setReliability(UUID producer, double value) {
        reliability.put(producer, value);
    }

    /** Smallest daily quantity a contract can have. */
    public static final double MIN_DAILY_UNITS = 0.1;

    /**
     * Units per day this producer can still promise: what they make, minus what they use themselves
     * (DESIGN.md 4.1, producers feed their own needs first), minus running contracts.
     */
    public double freeCapacity(UUID producer, String goodId) {
        Villager v = village.villager(producer).orElseThrow(() -> new IllegalArgumentException("Unknown villager"));
        double capacity = catalog.production(v.profession().id(), goodId);
        double ownUse = v.profession().needs().stream()
                .filter(n -> n.goodId().equals(goodId)).mapToDouble(n -> n.unitsPerDay()).sum();
        double promised = contracts.stream()
                .filter(c -> c.isRunning() && c.producer().equals(producer) && c.goodId().equals(goodId))
                .mapToDouble(SupplyContract::dailyUnits).sum();
        return Math.max(0, capacity - ownUse - promised);
    }

    /** Villagers who could supply this good today, with their free capacity, most capacity first. */
    public List<UUID> producersOf(String goodId) {
        return village.villagers().stream()
                .map(Villager::id)
                .filter(id -> freeCapacity(id, goodId) >= MIN_DAILY_UNITS)
                .sorted((a, b) -> Double.compare(freeCapacity(b, goodId), freeCapacity(a, goodId)))
                .toList();
    }

    /**
     * Market price a business pays a producer today, per unit, in cents. Anchored like the villagers' fair
     * price (the higher of the lonja and the base value): otherwise a shop's own unsold stock would drag the
     * lonja down and make its supplies cheaper, so buying too much would pay off.
     */
    public long wholesalePrice(String goodId) {
        long anchor = Math.max(village.lonja().price(goodId), catalog.good(goodId).baseValue());
        return Math.max(1, Math.round(anchor * tuning.wholesaleFactor()));
    }

    // ---------------------------------------------------------------- contracts

    /** Whether the buyer still owes this producer a bill that failed. */
    public boolean owes(UUID buyer, UUID producer) {
        return contracts.stream()
                .filter(c -> c.buyer().equals(buyer) && c.producer().equals(producer))
                .flatMap(c -> c.bills().stream())
                .anyMatch(b -> b.status() == Bill.Status.FAILED);
    }

    /**
     * Signs a contract. First delivery is tomorrow morning; the last one {@code weeks * 7} days after today.
     *
     * @throws IllegalArgumentException if the producer cannot take it (capacity, sector, unpaid debt...)
     */
    public SupplyContract sign(UUID buyer, Shop shop, UUID producer, String goodId, double dailyUnits, int weeks,
                               int today) {
        if (dailyUnits < MIN_DAILY_UNITS - 1e-9) {
            throw new IllegalArgumentException("dailyUnits must be at least " + MIN_DAILY_UNITS);
        }
        if (weeks < 1) throw new IllegalArgumentException("weeks must be at least 1");
        if (!shop.covers(catalog.good(goodId).sector())) {
            throw new IllegalArgumentException("The shop's licence does not cover " + goodId);
        }
        if (bank.account(buyer).isEmpty()) throw new IllegalArgumentException("The buyer has no bank account");
        if (owes(buyer, producer)) throw new IllegalArgumentException("The buyer owes this producer money");
        if (freeCapacity(producer, goodId) < dailyUnits - 1e-9) {
            throw new IllegalArgumentException("The producer cannot supply that much");
        }
        SupplyContract c = new SupplyContract(UUID.randomUUID(), buyer, shop, producer, goodId, dailyUnits, today,
                today + weeks * 7);
        contracts.add(c);
        return c;
    }

    /** The buyer ends the contract early, with notice: deliveries go on for {@code noticeDays} more days. */
    public void giveNotice(SupplyContract contract, int today) {
        if (!contract.isRunning()) return;
        contract.giveNotice(today + tuning.noticeDays());
    }

    // ---------------------------------------------------------------- the morning

    public List<SupplyNotice> morning(int today, RandomGenerator random) {
        List<SupplyNotice> notices = new ArrayList<>();
        for (SupplyContract c : contracts) {
            payProducer(c, today, notices);
            followBills(c, today, notices);
            if (producerGone(c, today, notices)) continue;
            deliver(c, today, random, notices);
            bill(c, today, notices);
            if (c.isRunning() && today >= c.endDay()) {
                c.setStatus(SupplyContract.Status.ENDED);
                notices.add(new SupplyNotice(today, SupplyNotice.Kind.ENDED, c.id(), 0));
            }
        }
        clearRegister(today, notices);
        return notices;
    }

    /** Bills the bank has charged: the money goes to the producer (DESIGN.md 4.8: work and money for the village). */
    private void payProducer(SupplyContract c, int today, List<SupplyNotice> notices) {
        for (Bill b : c.newlyPaidBills()) {
            // A producer who is gone cannot be paid: the money stays in the village, in the treasury.
            if (village.villager(c.producer()).isPresent()) village.payVillager(c.producer(), b.amountDue());
            else village.addToTreasury(b.amountDue());
            notices.add(new SupplyNotice(today, SupplyNotice.Kind.PAID, c.id(), b.amountDue()));
        }
    }

    private void followBills(SupplyContract c, int today, List<SupplyNotice> notices) {
        for (Bill b : c.bills()) {
            if (b.status() == Bill.Status.FAILED && !handledFailures.contains(b)) {
                handledFailures.add(b);
                String source = source(c.producer());
                if (!registry.isListedBy(c.buyer(), source)) registry.list(c.buyer(), source, location, today);
                listedSettledSince.put(key(c.buyer(), c.producer()), -1);
                if (c.isRunning()) c.setStatus(SupplyContract.Status.RESCINDED_UNPAID);
                notices.add(new SupplyNotice(today, SupplyNotice.Kind.RESCINDED_UNPAID, c.id(), b.amountDue()));
            }
        }
        if (!c.isRunning()) return;
        boolean overdue = c.bills().stream().anyMatch(b -> b.status() == Bill.Status.OVERDUE);
        if (overdue && c.status() == SupplyContract.Status.ACTIVE) {
            c.setStatus(SupplyContract.Status.SUSPENDED);
            notices.add(new SupplyNotice(today, SupplyNotice.Kind.SUSPENDED, c.id(), 0));
        } else if (!overdue && c.status() == SupplyContract.Status.SUSPENDED) {
            c.setStatus(SupplyContract.Status.ACTIVE);
            notices.add(new SupplyNotice(today, SupplyNotice.Kind.RESUMED, c.id(), 0));
        }
    }

    /**
     * A producer who died, left or changed trade ends the contract without cost (decided by Marc on 13 Dec): what
     * was delivered is billed, and that is all.
     */
    private boolean producerGone(SupplyContract c, int today, List<SupplyNotice> notices) {
        if (!c.isRunning()) return false;
        Optional<Villager> v = village.villager(c.producer());
        if (v.isPresent() && catalog.production(v.get().profession().id(), c.goodId()) > 0) return false;
        long due = c.takeAccrued();
        if (due > 0) {
            Bill bill = bank.addBill(c.buyer(), source(c.producer()), Concept.of("supply.entry.bill", c.goodId()),
                    due, today + 1);
            c.addBill(bill);
            notices.add(new SupplyNotice(today, SupplyNotice.Kind.BILLED, c.id(), due));
        }
        c.setStatus(SupplyContract.Status.ENDED);
        notices.add(new SupplyNotice(today, SupplyNotice.Kind.PRODUCER_GONE, c.id(), 0));
        return true;
    }

    private void deliver(SupplyContract c, int today, RandomGenerator random, List<SupplyNotice> notices) {
        if (c.status() != SupplyContract.Status.ACTIVE || today <= c.startDay() || today > c.endDay()) return;
        long price = wholesalePrice(c.goodId());
        if (random.nextDouble() < reliability(c.producer())) {
            int units = c.produceDay();
            if (units > 0) {
                int fitted = Math.max(0, Math.min(units, dock.take(c, units)));
                if (fitted > 0) {
                    c.shop().stock(c.goodId(), fitted);
                    c.recordDelivery(fitted, fitted * price);
                    notices.add(new SupplyNotice(today, SupplyNotice.Kind.DELIVERED, c.id(), fitted));
                }
                if (fitted < units) notices.add(new SupplyNotice(today, SupplyNotice.Kind.NO_ROOM, c.id(), units - fitted));
            }
        } else {
            // The day's work is lost; the indemnity is on what was due that day.
            c.recordMissed(c.dailyUnits(), Math.round(c.dailyUnits() * price * tuning.indemnityRate()));
            notices.add(new SupplyNotice(today, SupplyNotice.Kind.DELIVERY_MISSED, c.id(),
                    Math.round(c.dailyUnits())));
        }
    }

    /** Every billingDays days, and on the last day, a direct-debit bill for what was delivered. */
    private void bill(SupplyContract c, int today, List<SupplyNotice> notices) {
        if (!c.isRunning() || today <= c.startDay()) return;
        boolean billingDay = (today - c.startDay()) % tuning.billingDays() == 0;
        if (!billingDay && today < c.endDay()) return;
        long due = c.takeAccrued();
        if (due <= 0) return;
        Bill bill = bank.addBill(c.buyer(), source(c.producer()), Concept.of("supply.entry.bill", c.goodId()), due,
                today + 1);
        c.addBill(bill);
        notices.add(new SupplyNotice(today, SupplyNotice.Kind.BILLED, c.id(), due));
    }

    /** A buyer comes off a producer's listing some days after paying what they owed. */
    private void clearRegister(int today, List<SupplyNotice> notices) {
        for (var it = listedSettledSince.entrySet().iterator(); it.hasNext(); ) {
            var entry = it.next();
            String[] parts = entry.getKey().split("\\|");
            UUID buyer = UUID.fromString(parts[0]);
            UUID producer = UUID.fromString(parts[1]);
            if (owes(buyer, producer)) {
                entry.setValue(-1);
                continue;
            }
            if (entry.getValue() < 0) entry.setValue(today);
            if (today - entry.getValue() >= tuning.registerClearDays()) {
                registry.clear(buyer, source(producer), location, today);
                notices.add(new SupplyNotice(today, SupplyNotice.Kind.REGISTER_CLEARED, null, 0));
                it.remove();
            }
        }
    }

    // ---------------------------------------------------------------- saving

    public SupplyState snapshot() {
        Map<String, Double> rel = new LinkedHashMap<>();
        reliability.forEach((id, r) -> rel.put(id.toString(), r));
        return new SupplyState(contracts.stream().map(SupplyContract::snapshot).toList(), rel,
                new LinkedHashMap<>(listedSettledSince), handledFailures.stream().map(Bill::id).toList());
    }

    /**
     * Replaces the contracts with saved ones (restore the bank first: bills are found there by id). Contracts
     * whose shop is gone are dropped.
     */
    public void restore(SupplyState s, Function<UUID, Shop> shopById) {
        contracts.clear();
        reliability.clear();
        listedSettledSince.clear();
        handledFailures.clear();
        for (SupplyState.ContractState c : s.contracts()) {
            Shop shop = shopById.apply(c.shop());
            if (shop != null) contracts.add(SupplyContract.restore(c, shop, bank::bill));
        }
        if (s.reliability() != null) s.reliability().forEach((id, r) -> reliability.put(UUID.fromString(id), r));
        if (s.listedSettledSince() != null) listedSettledSince.putAll(s.listedSettledSince());
        if (s.handledFailures() != null) s.handledFailures().forEach(id -> bank.bill(id).ifPresent(handledFailures::add));
    }

    private static String key(UUID buyer, UUID producer) {
        return buyer + "|" + producer;
    }
}
