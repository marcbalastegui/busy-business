package io.github.marcbalastegui.busybusiness.core.staff;

import io.github.marcbalastegui.busybusiness.core.bank.Bank;
import io.github.marcbalastegui.busybusiness.core.bank.Bill;
import io.github.marcbalastegui.busybusiness.core.bank.Concept;
import io.github.marcbalastegui.busybusiness.core.bank.Location;
import io.github.marcbalastegui.busybusiness.core.cashbook.CashBook;
import io.github.marcbalastegui.busybusiness.core.shop.Shop;
import io.github.marcbalastegui.busybusiness.core.village.Diary;
import io.github.marcbalastegui.busybusiness.core.village.Village;
import io.github.marcbalastegui.busybusiness.core.village.Villager;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.random.RandomGenerator;

/**
 * The simple employees of phase 1 (DESIGN.md 4.10): shop assistant, collector and accountant.
 * Villagers without a trade are hired; wages are billed weekly through the bank and go to their purse.
 *
 * <p>Each game day: {@link #collectorRounds} first thing in the morning (so the money is in the bank before
 * it charges bills), then {@link Bank#startDay}, then {@link #settle} (wages, and employees who walk out
 * over an unpaid wage).
 */
public final class Staff {
    private final Village village;
    private final Bank bank;
    private final StaffTuning tuning;
    private final List<Employee> employees = new ArrayList<>();
    /** Each company's shops and where they stand (for the collector's walk to the bank). */
    private final Map<UUID, Map<Shop, Location>> shops = new LinkedHashMap<>();
    private final Map<UUID, CashBook> books = new LinkedHashMap<>();
    private final List<Bill> handledFailures = new ArrayList<>();

    public Staff(Village village, Bank bank, StaffTuning tuning) {
        this.village = village;
        this.bank = bank;
        this.tuning = tuning;
    }

    public StaffTuning tuning() { return tuning; }
    public List<Employee> employees() { return Collections.unmodifiableList(employees); }

    public List<Employee> activeEmployees(UUID company) {
        return employees.stream().filter(e -> e.isActive() && e.company().equals(company)).toList();
    }

    public Optional<Employee> employee(UUID id) {
        return employees.stream().filter(e -> e.id().equals(id)).findFirst();
    }

    /**
     * Replaces the shops the staff knows with these, per company, and where each stands. A shop assistant whose
     * shop is no longer among them loses the job (what was earned is billed).
     */
    public List<StaffNotice> setShops(Map<UUID, Map<Shop, Location>> byCompany, int today) {
        shops.clear();
        byCompany.forEach((company, map) -> shops.put(company, new LinkedHashMap<>(map)));
        List<StaffNotice> notices = new ArrayList<>();
        for (Employee e : employees) {
            if (e.isActive() && e.role() == Role.SHOP_ASSISTANT && !shopsOf(e.company()).containsKey(e.shop())) {
                billAccrued(e, today);
                leave(e);
                notices.add(new StaffNotice(today, StaffNotice.Kind.SHOP_CLOSED, e.id(), 0));
            }
        }
        return notices;
    }

    /**
     * Employees whose villager the village no longer has (dead, or moved away) lose the job; what they earned
     * is billed and, once paid, goes to the treasury, as there is nobody to give it to.
     */
    public List<StaffNotice> villagersGone(int today) {
        List<StaffNotice> notices = new ArrayList<>();
        for (Employee e : employees) {
            if (e.isActive() && village.villager(e.villager()).isEmpty()) {
                billAccrued(e, today);
                leave(e);
                notices.add(new StaffNotice(today, StaffNotice.Kind.GONE, e.id(), 0));
            }
        }
        return notices;
    }

    /** The company's cash book, if it has one registered. */
    public java.util.Optional<CashBook> book(UUID company) {
        return java.util.Optional.ofNullable(books.get(company));
    }

    /** Tells the staff about one of a company's shops and where it stands. */
    public void registerShop(UUID company, Shop shop, Location where) {
        shops.computeIfAbsent(company, k -> new LinkedHashMap<>()).put(shop, where);
    }

    /** The company's cash book: hiring an accountant turns its full pages on. */
    public void registerBook(CashBook book) {
        books.put(book.company(), book);
        // A book made after the accountant was hired (the game makes it at the first dusk) starts complete.
        if (activeEmployees(book.company()).stream().anyMatch(e -> e.role() == Role.ACCOUNTANT)) book.setAccountant(true);
    }

    /** Villagers who could be hired today: without a trade and not working for anyone. */
    public List<UUID> hirable() {
        return village.villagers().stream()
                .filter(v -> tuning.hirableProfessions().contains(v.profession().id()) && v.employer() == null)
                .map(Villager::id)
                .toList();
    }

    /**
     * Hires a villager. A shop assistant starts minding the counter at once; the accountant writes tonight's
     * page in full. Wages count from tomorrow (a collector's, from the first trip).
     *
     * @param shop the shop a shop assistant will mind (ignored for other roles)
     * @param wage cents per day, or per trip for a collector
     * @throws IllegalArgumentException if the villager cannot take the job or the role is already filled
     */
    public Employee hire(UUID company, UUID villagerId, Role role, Shop shop, long wage, int today) {
        Villager v = village.villager(villagerId).orElseThrow(() -> new IllegalArgumentException("Unknown villager"));
        if (!tuning.hirableProfessions().contains(v.profession().id())) {
            throw new IllegalArgumentException("Only villagers without a trade can be hired");
        }
        if (v.employer() != null) throw new IllegalArgumentException("This villager already works for someone");
        if (bank.account(company).isEmpty()) throw new IllegalArgumentException("The company has no bank account");
        if (wage <= 0) throw new IllegalArgumentException("wage must be positive");
        if (role.fullTime() && wage < v.profession().dailyIncome()) {
            throw new IllegalArgumentException("Full time, the wage must be at least what the villager earns now");
        }
        if (role == Role.SHOP_ASSISTANT) {
            if (shop == null || !shopsOf(company).containsKey(shop)) {
                throw new IllegalArgumentException("A shop assistant needs one of the company's shops");
            }
            if (employees.stream().anyMatch(e -> e.isActive() && e.shop() == shop)) {
                throw new IllegalArgumentException("This shop already has an assistant");
            }
        } else if (activeEmployees(company).stream().anyMatch(e -> e.role() == role)) {
            throw new IllegalArgumentException("The company already has a " + role.key());
        }
        village.employ(villagerId, company, role.fullTime());
        Employee e = new Employee(UUID.randomUUID(), company, villagerId, role,
                role == Role.SHOP_ASSISTANT ? shop : null, wage, today, tuning.collectorInterval());
        employees.add(e);
        applyRole(e, true);
        return e;
    }

    /** Days between a collector's trips to the bank, from 1 to {@link StaffTuning#maxCollectorInterval()}. */
    public void setCollectorInterval(Employee collector, int days) {
        if (collector.role() != Role.COLLECTOR) throw new IllegalArgumentException("Not a collector");
        if (days < 1 || days > tuning.maxCollectorInterval()) {
            throw new IllegalArgumentException("days must be between 1 and " + tuning.maxCollectorInterval());
        }
        collector.setIntervalDays(days);
    }

    /** Lets an employee go any day: what they have earned is billed for tomorrow. */
    public StaffNotice fire(Employee e, int today) {
        if (!e.isActive()) throw new IllegalArgumentException("Not working here any more");
        billAccrued(e, today);
        leave(e);
        return new StaffNotice(today, StaffNotice.Kind.FIRED, e.id(), 0);
    }

    // ---------------------------------------------------------------- the day

    /**
     * First thing in the morning: each collector whose turn it is carries the tills of the company's shops to
     * the bank. The further the bank, the likelier a robbery on the way; a robbed bag is lost. With nothing
     * to carry, the collector does not go (and is not paid).
     */
    public List<StaffNotice> collectorRounds(int today, RandomGenerator random) {
        List<StaffNotice> notices = new ArrayList<>();
        for (Employee e : employees) {
            if (!e.isActive() || e.role() != Role.COLLECTOR) continue;
            if (today - e.lastTripDay() < e.intervalDays()) continue;
            long carried = 0;
            double distance = 0;
            for (var entry : shopsOf(e.company()).entrySet()) {
                carried += entry.getKey().emptyTill();
                distance = Math.max(distance, entry.getValue().distanceTo(bank.location()));
            }
            if (carried <= 0) continue;
            e.recordTrip(today);
            e.accrue(e.wage());
            double risk = robberyChance(distance);
            if (risk > 0 && random.nextDouble() < risk) {
                notices.add(new StaffNotice(today, StaffNotice.Kind.ROBBED, e.id(), carried));
            } else {
                bank.deposit(e.company(), today, carried);
                notices.add(new StaffNotice(today, StaffNotice.Kind.COLLECTED, e.id(), carried));
            }
        }
        return notices;
    }

    /** Chance of a robbery on one trip, for a bank this many blocks away. */
    public double robberyChance(double distance) {
        double beyond = distance - tuning.safeBlocks();
        if (beyond <= 0) return 0;
        return Math.min(tuning.maxRobbery(), beyond / 100.0 * tuning.robberyPer100Blocks());
    }

    /**
     * After the bank's dawn: paid wages go to the employees' purses; an employee whose wage bill failed for
     * good walks out; daily wages accrue, and every billingDays days they are billed for tomorrow.
     */
    public List<StaffNotice> settle(int today) {
        List<StaffNotice> notices = new ArrayList<>();
        for (Employee e : employees) {
            for (Bill b : e.newlyPaidBills()) {
                if (village.villager(e.villager()).isPresent()) village.payVillager(e.villager(), b.amount(),
                        Diary.Kind.WAGE);
                else village.addToTreasury(b.amount());
                notices.add(new StaffNotice(today, StaffNotice.Kind.PAID, e.id(), b.amount()));
            }
            for (Bill b : e.bills()) {
                if (b.status() == Bill.Status.FAILED && !handledFailures.contains(b)) {
                    handledFailures.add(b);
                    if (e.isActive()) {
                        leave(e);
                        notices.add(new StaffNotice(today, StaffNotice.Kind.QUIT_UNPAID, e.id(), b.amount()));
                    }
                }
            }
            if (!e.isActive()) continue;
            if (!e.role().paidPerTrip() && today > e.hiredDay()) e.accrue(e.wage());
            if (today > e.hiredDay() && (today - e.hiredDay()) % tuning.billingDays() == 0) {
                long billed = billAccrued(e, today);
                if (billed > 0) notices.add(new StaffNotice(today, StaffNotice.Kind.BILLED, e.id(), billed));
            }
        }
        return notices;
    }

    // ---------------------------------------------------------------- saving

    public io.github.marcbalastegui.busybusiness.core.save.StaffState snapshot() {
        return new io.github.marcbalastegui.busybusiness.core.save.StaffState(
                employees.stream().map(Employee::snapshot).toList(), handledFailures.stream().map(Bill::id).toList());
    }

    /** Puts saved employees back; shop assistants find their shop with {@code shopById} (the bank first). */
    public void restore(io.github.marcbalastegui.busybusiness.core.save.StaffState s,
                        java.util.function.Function<UUID, Shop> shopById) {
        employees.clear();
        handledFailures.clear();
        for (var es : s.employees()) {
            Shop shop = es.shop() == null ? null : shopById.apply(es.shop());
            Employee e = Employee.restore(es, shop, bank::bill);
            if (e.role() == Role.SHOP_ASSISTANT && shop == null && e.isActive()) e.leave();
            employees.add(e);
            if (e.isActive() && e.role() == Role.SHOP_ASSISTANT) shop.setStaffed(true);
        }
        s.handledFailures().forEach(id -> bank.bill(id).ifPresent(handledFailures::add));
    }

    // ---------------------------------------------------------------- internals

    private Map<Shop, Location> shopsOf(UUID company) {
        return shops.getOrDefault(company, Map.of());
    }

    private long billAccrued(Employee e, int today) {
        long due = e.takeAccrued();
        if (due <= 0) return 0;
        Bill bill = bank.addBill(e.company(), "employee:" + e.villager(), Concept.of("staff.entry.wage", e.role().key()),
                due, today + 1);
        e.addBill(bill);
        return due;
    }

    private void leave(Employee e) {
        e.leave();
        village.release(e.villager());
        applyRole(e, false);
    }

    private void applyRole(Employee e, boolean working) {
        switch (e.role()) {
            case SHOP_ASSISTANT -> e.shop().setStaffed(working);
            case ACCOUNTANT -> {
                CashBook book = books.get(e.company());
                if (book != null) book.setAccountant(working);
            }
            case COLLECTOR -> { }
        }
    }
}
