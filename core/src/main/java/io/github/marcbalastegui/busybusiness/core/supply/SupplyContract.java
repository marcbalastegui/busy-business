package io.github.marcbalastegui.busybusiness.core.supply;

import io.github.marcbalastegui.busybusiness.core.bank.Bill;
import io.github.marcbalastegui.busybusiness.core.shop.Shop;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;

import io.github.marcbalastegui.busybusiness.core.save.SupplyState;

/**
 * A supply contract on sealed paper (DESIGN.md 4.8): one producer (villager or company), one good, a daily quantity, a term.
 * Market price only, delivered every morning to the shop's storeroom, billed weekly by direct debit.
 * The daily quantity may have decimals (0.5 hoes a day): the producer builds it up and delivers each
 * whole unit as soon as it is complete (one hoe every two days).
 */
public final class SupplyContract {
    /**
     * ACTIVE: delivering. SUSPENDED: a bill is unpaid, no deliveries until it is paid.
     * ENDED: term (or notice) over, or the producer is gone. RESCINDED_UNPAID: a bill failed for good.
     */
    public enum Status { ACTIVE, SUSPENDED, ENDED, RESCINDED_UNPAID }

    private final UUID id;
    private final UUID buyer;
    private final Shop shop;
    private final UUID producer;
    private final String goodId;
    private final double dailyUnits;
    private double buildUp;
    private final int startDay;
    private int endDay;
    private Status status = Status.ACTIVE;
    private boolean noticeGiven;
    private long accruedValue;
    private long accruedIndemnity;
    private int delivered;
    private double missed;
    /** Units since the last bill: delivered or lost through the producer's fault, and lost through the buyer's. */
    private double periodServed;
    private double periodRefused;
    private final List<Bill> bills = new ArrayList<>();
    private final List<Bill> paidToProducer = new ArrayList<>();

    SupplyContract(UUID id, UUID buyer, Shop shop, UUID producer, String goodId, double dailyUnits, int startDay,
                   int endDay) {
        this.id = id;
        this.buyer = buyer;
        this.shop = shop;
        this.producer = producer;
        this.goodId = goodId;
        this.dailyUnits = dailyUnits;
        this.startDay = startDay;
        this.endDay = endDay;
    }

    public UUID id() { return id; }
    public UUID buyer() { return buyer; }
    public Shop shop() { return shop; }
    /** The id of the producer villager, or of the producer company (DESIGN.md 5). */
    public UUID producer() { return producer; }
    public String goodId() { return goodId; }
    public double dailyUnits() { return dailyUnits; }
    public int startDay() { return startDay; }
    /** Last day with a delivery. */
    public int endDay() { return endDay; }
    public Status status() { return status; }
    public boolean noticeGiven() { return noticeGiven; }
    public int delivered() { return delivered; }
    /** Units the producer failed to make on the days they did not deliver. */
    public double missed() { return missed; }
    /** Delivered and not billed yet, minus the indemnities owed back: what the next bill will ask. */
    public long owedSoFar() { return Math.max(0, accruedValue - accruedIndemnity); }
    public List<Bill> bills() { return Collections.unmodifiableList(bills); }

    /** Still binding the producer's capacity (delivering or waiting to be paid). */
    public boolean isRunning() { return status == Status.ACTIVE || status == Status.SUSPENDED; }

    void setStatus(Status status) { this.status = status; }

    void giveNotice(int lastDay) {
        noticeGiven = true;
        endDay = Math.min(endDay, lastDay);
    }

    /** A day of work: adds the daily quantity and returns the whole units ready to deliver. */
    int produceDay() { return produceDay(1); }

    /** A day on which the producer could only make this share (0..1) of the daily quantity. */
    int produceDay(double share) {
        buildUp += dailyUnits * share;
        int whole = (int) Math.floor(buildUp + 1e-9);
        buildUp -= whole;
        return whole;
    }

    void recordDelivery(int units, long value) {
        delivered += units;
        periodServed += units;
        accruedValue += value;
    }

    void recordMissed(double units, long indemnity) {
        missed += units;
        periodServed += units;
        accruedIndemnity += indemnity;
    }

    /** What is owed for the period since the last bill: deliveries minus indemnities (never below 0). */
    long takeAccrued() {
        long due = Math.max(0, accruedValue - accruedIndemnity);
        accruedValue = 0;
        accruedIndemnity = 0;
        periodServed = 0;
        periodRefused = 0;
        return due;
    }

    /** Units the buyer had no room for, or that stopped because they had not paid. */
    void recordRefused(double units) { periodRefused += units; }

    double periodServed() { return periodServed; }
    double periodRefused() { return periodRefused; }

    void addBill(Bill bill) { bills.add(bill); }

    // ---------------------------------------------------------------- saving

    SupplyState.ContractState snapshot() {
        return new SupplyState.ContractState(id, buyer, shop.id(), producer, goodId, dailyUnits, buildUp, startDay,
                endDay, status.name(), noticeGiven, accruedValue, accruedIndemnity, delivered, missed,
                bills.stream().map(Bill::id).toList(), paidToProducer.stream().map(Bill::id).toList(),
                periodServed, periodRefused);
    }

    static SupplyContract restore(SupplyState.ContractState s, Shop shop, Function<UUID, Optional<Bill>> bill) {
        SupplyContract c = new SupplyContract(s.id(), s.buyer(), shop, s.producer(), s.goodId(), s.dailyUnits(),
                s.startDay(), s.endDay());
        c.buildUp = s.buildUp();
        c.status = Status.valueOf(s.status());
        c.noticeGiven = s.noticeGiven();
        c.accruedValue = s.accruedValue();
        c.accruedIndemnity = s.accruedIndemnity();
        c.delivered = s.delivered();
        c.missed = s.missed();
        c.periodServed = s.periodServed();
        c.periodRefused = s.periodRefused();
        s.bills().forEach(id -> bill.apply(id).ifPresent(c.bills::add));
        s.paidToProducer().forEach(id -> bill.apply(id).ifPresent(c.paidToProducer::add));
        return c;
    }

    /** Bills already paid but not yet passed on to the producer's purse. */
    List<Bill> newlyPaidBills() {
        List<Bill> fresh = new ArrayList<>();
        for (Bill b : bills) {
            if (b.status() == Bill.Status.PAID && !paidToProducer.contains(b)) fresh.add(b);
        }
        paidToProducer.addAll(fresh);
        return fresh;
    }
}
