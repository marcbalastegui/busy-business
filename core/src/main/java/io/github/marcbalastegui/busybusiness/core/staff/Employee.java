package io.github.marcbalastegui.busybusiness.core.staff;

import io.github.marcbalastegui.busybusiness.core.bank.Bill;
import io.github.marcbalastegui.busybusiness.core.shop.Shop;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

/** A villager working for a company (DESIGN.md 4.10). Created by {@link Staff#hire}. */
public final class Employee {
    private final UUID id;
    private final UUID company;
    private final UUID villager;
    private final Role role;
    private final Shop shop;
    private final long wage;
    private final int hiredDay;
    private int intervalDays;
    private int lastTripDay;
    private long accrued;
    private boolean active = true;
    private int trips;
    private final List<Bill> bills = new ArrayList<>();
    private final java.util.Set<Bill> billsPaidSeen = new java.util.HashSet<>();

    Employee(UUID id, UUID company, UUID villager, Role role, Shop shop, long wage, int hiredDay, int intervalDays) {
        this.id = id;
        this.company = company;
        this.villager = villager;
        this.role = role;
        this.shop = shop;
        this.wage = wage;
        this.hiredDay = hiredDay;
        this.intervalDays = intervalDays;
        this.lastTripDay = hiredDay;
    }

    public UUID id() { return id; }
    public UUID company() { return company; }
    public UUID villager() { return villager; }
    public Role role() { return role; }
    /** The shop a shop assistant minds (null for other roles). */
    public Shop shop() { return shop; }
    /** Cents per day, or per trip for a collector. */
    public long wage() { return wage; }
    public int hiredDay() { return hiredDay; }
    public boolean isActive() { return active; }
    /** Days between a collector's trips. */
    public int intervalDays() { return intervalDays; }
    public int trips() { return trips; }
    /** Wages earned and not billed yet. */
    public long accrued() { return accrued; }
    public List<Bill> bills() { return Collections.unmodifiableList(bills); }

    void setIntervalDays(int days) { this.intervalDays = days; }
    int lastTripDay() { return lastTripDay; }
    void recordTrip(int day) { lastTripDay = day; trips++; }
    void accrue(long cents) { accrued += cents; }
    long takeAccrued() { long a = accrued; accrued = 0; return a; }
    void addBill(Bill bill) { bills.add(bill); }
    void leave() { active = false; }

    io.github.marcbalastegui.busybusiness.core.save.StaffState.EmployeeState snapshot() {
        return new io.github.marcbalastegui.busybusiness.core.save.StaffState.EmployeeState(id, company, villager,
                role.name(), shop == null ? null : shop.id(), wage, hiredDay, intervalDays, lastTripDay, accrued, active,
                trips, bills.stream().map(Bill::id).toList(), billsPaidSeen.stream().map(Bill::id).toList());
    }

    static Employee restore(io.github.marcbalastegui.busybusiness.core.save.StaffState.EmployeeState s, Shop shop,
                            java.util.function.Function<UUID, java.util.Optional<Bill>> bill) {
        Employee e = new Employee(s.id(), s.company(), s.villager(), Role.valueOf(s.role()), shop, s.wage(),
                s.hiredDay(), s.intervalDays());
        e.lastTripDay = s.lastTripDay();
        e.accrued = s.accrued();
        e.active = s.active();
        e.trips = s.trips();
        s.bills().forEach(id -> bill.apply(id).ifPresent(e.bills::add));
        s.paidSeen().forEach(id -> bill.apply(id).ifPresent(e.billsPaidSeen::add));
        return e;
    }

    /** Bills paid since the last call. */
    List<Bill> newlyPaidBills() {
        List<Bill> fresh = bills.stream()
                .filter(b -> b.status() == Bill.Status.PAID && !billsPaidSeen.contains(b)).toList();
        billsPaidSeen.addAll(fresh);
        return fresh;
    }
}
