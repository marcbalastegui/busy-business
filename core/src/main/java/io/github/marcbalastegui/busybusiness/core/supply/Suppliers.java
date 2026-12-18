package io.github.marcbalastegui.busybusiness.core.supply;

import io.github.marcbalastegui.busybusiness.core.bank.Bank;
import io.github.marcbalastegui.busybusiness.core.bank.Bill;
import io.github.marcbalastegui.busybusiness.core.bank.Concept;
import io.github.marcbalastegui.busybusiness.core.bank.DefaulterRegistry;
import io.github.marcbalastegui.busybusiness.core.bank.Location;
import io.github.marcbalastegui.busybusiness.core.econ.Catalog;
import io.github.marcbalastegui.busybusiness.core.econ.ProducerType;
import io.github.marcbalastegui.busybusiness.core.producer.ProducerCompany;
import io.github.marcbalastegui.busybusiness.core.producer.Producers;
import io.github.marcbalastegui.busybusiness.core.shop.Shop;
import io.github.marcbalastegui.busybusiness.core.village.Diary;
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
    private Producers producers;
    private Dock dock = (contract, units) -> units;
    /** Who keeps part of the goods, and how much (DESIGN.md 6, "Delitos"). */
    private io.github.marcbalastegui.busybusiness.core.crime.CrimeTuning crime =
            io.github.marcbalastegui.busybusiness.core.crime.CrimeTuning.defaults();
    /** By contract, what was charged for goods the producer kept. */
    private final Map<UUID, Long> overbilled = new HashMap<>();
    private final java.util.Set<UUID> caughtCheats = new java.util.HashSet<>();

    /**
     * Where deliveries go. In the game, the shop's storerooms: what does not fit is not delivered, nor charged,
     * nor indemnified (decided by Marc on 13 Dec). By default everything fits (simulator).
     */
    @FunctionalInterface
    public interface Dock {
        /** Puts up to {@code units} of the contract's good away and returns how many fitted. */
        int take(SupplyContract contract, int units);
    }

    private java.util.function.IntPredicate holiday = d -> false;
    public void setDock(Dock dock) { this.dock = dock; }

    public void setCrime(io.github.marcbalastegui.busybusiness.core.crime.CrimeTuning crime) { this.crime = crime; }

    /**
     * Whether this producer keeps part of what they should deliver (fixed for each one; never a company, nor one
     * already caught). Proposal of Claude: 15 % of the villagers who supply.
     */
    public boolean cheats(UUID producer) {
        if (company(producer).isPresent() || caughtCheats.contains(producer)) return false;
        long h = producer.getLeastSignificantBits() * 0xC2B2AE3D27D4EB4FL ^ producer.getMostSignificantBits();
        return Math.floorMod(h, 10_000) < crime.cheatShare() * 10_000;
    }

    /** Whether the exclusive magnifier marks this producer: they cheat and have a contract running. */
    public boolean isCheating(UUID producer) {
        return cheats(producer) && contracts.stream().anyMatch(c -> c.isRunning() && c.producer().equals(producer));
    }

    /** What this contract has charged so far for goods the producer kept. */
    public long overbilled(UUID contract) { return overbilled.getOrDefault(contract, 0L); }

    /**
     * The player caught a cheating producer with the exclusive magnifier: their contracts end at once without
     * indemnity, and what was charged for goods never delivered goes back into the buyers' accounts. Returns the
     * notices (one per contract), or none if this producer was not cheating.
     */
    public List<SupplyNotice> catchCheat(UUID producer, int today) {
        if (!isCheating(producer)) return List.of();
        caughtCheats.add(producer);
        List<SupplyNotice> notices = new ArrayList<>();
        for (SupplyContract c : contracts) {
            if (!c.producer().equals(producer) || !c.isRunning()) continue;
            long back = overbilled.getOrDefault(c.id(), 0L);
            overbilled.remove(c.id());
            if (back > 0 && bank.account(c.buyer()).isPresent()) {
                bank.receive(c.buyer(), today, Concept.of("supply.entry.refund", c.goodId()), back);
            }
            long due = c.takeAccrued();
            if (due > 0) {
                Bill bill = bank.addBill(c.buyer(), source(c.producer()), Concept.of("supply.entry.bill", c.goodId()),
                        due, today + 1);
                c.addBill(bill);
            }
            c.setStatus(SupplyContract.Status.ENDED);
            notices.add(new SupplyNotice(today, SupplyNotice.Kind.CHEAT_CAUGHT, c.id(), back));
        }
        return notices;
    }

    public Suppliers(Village village, Catalog catalog, Bank bank, DefaulterRegistry registry, Location location,
                     SupplyTuning tuning) {
        this.village = village;
        this.catalog = catalog;
        this.bank = bank;
        this.registry = registry;
        this.location = location;
        this.tuning = tuning;
    }

    /** The village's producer companies sell through these contracts too (DESIGN.md 5). */
    public void setProducers(Producers producers) {
        this.producers = producers;
        producers.connect(this::promised, this::wholesalePrice);
    }

    /** The village's producer companies, or null if it was not given any. */
    public Producers producers() { return producers; }

    /** Which days are holidays: nobody delivers, and nobody owes anything for it (DESIGN.md 6, Marc 17 Dec). */
    public void setHoliday(java.util.function.IntPredicate holiday) { this.holiday = holiday; }

    private Optional<ProducerCompany> company(UUID id) {
        return producers == null ? Optional.empty() : producers.company(id);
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
        if (company(producer).isPresent()) {
            return reliability.getOrDefault(producer, producers.tuning().reliability());
        }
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

    private java.util.function.ToDoubleBiFunction<UUID, String> pledged = (id, good) -> 0;

    /** Units a day a villager gives away elsewhere (an order under a fake seal). */
    public void setPledged(java.util.function.ToDoubleBiFunction<UUID, String> pledged) { this.pledged = pledged; }

    /**
     * Units per day this producer can still promise: what they make, minus what they use themselves
     * (DESIGN.md 4.1, producers feed their own needs first), minus running contracts.
     */
    public double freeCapacity(UUID producer, String goodId) {
        Optional<ProducerCompany> company = company(producer);
        if (company.isPresent()) return producers.freeCapacity(company.get(), goodId);
        Villager v = village.villager(producer).orElseThrow(() -> new IllegalArgumentException("Unknown villager"));
        double capacity = catalog.production(v.profession().id(), goodId);
        double ownUse = v.profession().needs().stream()
                .filter(n -> n.goodId().equals(goodId)).mapToDouble(n -> n.unitsPerDay()).sum();
        return Math.max(0, capacity - ownUse - promised(producer, goodId)
                - pledged.applyAsDouble(producer, goodId));
    }

    /** Units a day this producer has for businesses in all: what is free plus what it has promised already. */
    public double offeredCapacity(UUID producer, String goodId) {
        return freeCapacity(producer, goodId) + promised(producer, goodId);
    }

    /** Units a day of this good the producer has committed in running contracts. */
    public double promised(UUID producer, String goodId) {
        return contracts.stream()
                .filter(c -> c.isRunning() && c.producer().equals(producer) && c.goodId().equals(goodId))
                .mapToDouble(SupplyContract::dailyUnits).sum();
    }

    /** The smallest daily quantity this producer signs for: a producer company has a weekly minimum. */
    public double minDailyUnits(UUID producer, String goodId) {
        return company(producer).flatMap(c -> c.type().output(goodId))
                .map(o -> o.lot() * producers.tuning().minWeeklyLots() / 7.0).orElse(MIN_DAILY_UNITS);
    }

    /** Volume discount for buying this much a day from this producer (0 for a single villager). */
    public double discount(UUID producer, String goodId, double dailyUnits) {
        return company(producer).flatMap(c -> c.type().output(goodId))
                .map(o -> producers.tuning().discount(dailyUnits * 7 / o.lot())).orElse(0.0);
    }

    /** The agency charges this many times its usual commission for a contract with this producer. */
    public double commissionFactor(UUID producer) {
        return company(producer).isPresent() ? producers.tuning().commissionFactor() : 1;
    }

    /** Villagers (not producer companies) who could supply this good today, with their free capacity, most capacity first. */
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
        // A quantity typed in hundredths may fall just short of the minimum.
        if (dailyUnits < minDailyUnits(producer, goodId) - 0.01) {
            throw new IllegalArgumentException("This producer does not sell so little");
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
        List<Producers.Happening> happenings = producers == null ? List.of() : producers.morning(today, random);
        for (SupplyContract c : contracts) {
            if (c.isRunning()) tellHappenings(c, today, happenings, notices);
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
            Optional<ProducerCompany> company = company(c.producer());
            if (company.isPresent()) producers.receive(company.get(), b.amountDue());
            else if (village.villager(c.producer()).isPresent()) {
                village.payVillager(c.producer(), b.amountDue(), Diary.Kind.DELIVERY);
            } else village.addToTreasury(b.amountDue());
            notices.add(new SupplyNotice(today, SupplyNotice.Kind.PAID, c.id(), b.amountDue()));
        }
    }

    private void tellHappenings(SupplyContract c, int today, List<Producers.Happening> happenings,
                                List<SupplyNotice> notices) {
        for (Producers.Happening h : happenings) {
            if (!h.company().equals(c.producer())) continue;
            switch (h.event()) {
                case BREAKDOWN_AHEAD -> notices.add(new SupplyNotice(today, SupplyNotice.Kind.BREAKDOWN_AHEAD, c.id(),
                        producers.tuning().breakdownNotice()));
                case BREAKDOWN -> notices.add(new SupplyNotice(today, SupplyNotice.Kind.BREAKDOWN, c.id(),
                        producers.tuning().breakdownDays()));
                case BREAKDOWN_OVER -> notices.add(new SupplyNotice(today, SupplyNotice.Kind.BREAKDOWN_OVER, c.id(), 0));
                case CLOSED -> { } // told as PRODUCER_GONE
            }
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
        if (!c.isRunning() || company(c.producer()).isPresent()) return false;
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
        if (!c.isRunning() || today <= c.startDay() || today > c.endDay() || holiday.test(today)) return;
        if (c.status() == SupplyContract.Status.SUSPENDED) {
            c.recordRefused(c.dailyUnits());
            return;
        }
        long price = wholesalePrice(c.goodId());
        Optional<ProducerCompany> company = company(c.producer());
        // A producer company short of workers or raw material shares what it makes among its contracts.
        double making = company.map(p -> producers.outputToday(p, c.goodId()) / promised(c.producer(), c.goodId()))
                .orElse(1.0);
        double share = making > 1 - 1e-9 ? 1 : making;
        if (share > 0 && random.nextDouble() < reliability(c.producer())) {
            int units = c.produceDay(share);
            if (units > 0) {
                int fitted = Math.max(0, Math.min(units, dock.take(c, units)));
                if (fitted > 0) {
                    // A cheat keeps part, and the delivery note still says all of it: only the storeroom shows it.
                    int kept = cheats(c.producer()) ? (int) Math.floor(fitted * crime.cheatKeep()
                            + random.nextDouble()) : 0;
                    kept = Math.min(kept, fitted);
                    c.shop().stock(c.goodId(), fitted - kept);
                    if (kept > 0) overbilled.merge(c.id(), kept * price, Long::sum);
                    c.recordDelivery(fitted, fitted * price);
                    company.ifPresent(p -> producers.recordMade(p, fitted));
                    notices.add(new SupplyNotice(today, SupplyNotice.Kind.DELIVERED, c.id(), fitted));
                }
                if (fitted < units) {
                    c.recordRefused(units - fitted);
                    notices.add(new SupplyNotice(today, SupplyNotice.Kind.NO_ROOM, c.id(), units - fitted));
                }
            }
            if (share < 1) {
                double lost = c.dailyUnits() * (1 - share);
                c.recordMissed(lost, Math.round(lost * price * tuning.indemnityRate()));
                notices.add(new SupplyNotice(today, SupplyNotice.Kind.DELIVERY_SHORT, c.id(), Math.round(lost)));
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
        long due = company(c.producer()).map(p -> companyDue(c, p, today, notices)).orElseGet(c::takeAccrued);
        if (due <= 0) return;
        Bill bill = bank.addBill(c.buyer(), source(c.producer()), Concept.of("supply.entry.bill", c.goodId()), due,
                today + 1);
        c.addBill(bill);
        notices.add(new SupplyNotice(today, SupplyNotice.Kind.BILLED, c.id(), due));
    }

    /**
     * A producer company's bill: the volume discount goes by what was really bought since the last bill (not by what
     * the contract says), and what the buyer failed to take of the minimum is charged at full price. Days the
     * company itself failed count as bought.
     */
    private long companyDue(SupplyContract c, ProducerCompany company, int today, List<SupplyNotice> notices) {
        ProducerType.Output output = company.type().output(c.goodId()).orElseThrow();
        int days = (today - c.startDay() - 1) % tuning.billingDays() + 1;
        double served = c.periodServed();
        double minimum = (double) output.lot() * producers.tuning().minWeeklyLots() * days / 7;
        long unbought = (long) Math.floor(Math.min(minimum - served, c.periodRefused()) + 1e-6);
        double rate = producers.tuning().discount(served * 7 / days / output.lot());
        long due = Math.round(c.takeAccrued() * (1 - rate));
        if (unbought > 0) {
            long extra = unbought * wholesalePrice(c.goodId());
            notices.add(new SupplyNotice(today, SupplyNotice.Kind.MINIMUM_CHARGED, c.id(), extra));
            due += extra;
        }
        return due;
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
                new LinkedHashMap<>(listedSettledSince), handledFailures.stream().map(Bill::id).toList(),
                overbilledState(), List.copyOf(caughtCheats));
    }

    private Map<String, Long> overbilledState() {
        Map<String, Long> out = new LinkedHashMap<>();
        overbilled.forEach((k, v) -> out.put(k.toString(), v));
        return out;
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
        overbilled.clear();
        caughtCheats.clear();
        if (s.overbilled() != null) s.overbilled().forEach((k, v) -> overbilled.put(UUID.fromString(k), v));
        if (s.caughtCheats() != null) caughtCheats.addAll(s.caughtCheats());
    }

    private static String key(UUID buyer, UUID producer) {
        return buyer + "|" + producer;
    }
}
