package io.github.marcbalastegui.busybusiness.core.bank;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * A village bank (DESIGN.md 4.5): accounts with a passbook, direct-debit bills charged at dawn,
 * loans with flat interest and a fixed weekly installment, credit history and the shared
 * defaulters' register. No interest on savings. Lends without a cash limit in phase 1.
 *
 * <p>Call {@link #startDay(int)} once per game day, at dawn. Time is counted in game days.
 */
public final class Bank {
    private static final class History {
        CreditRating level = CreditRating.NORMAL;
        int onTimeStreak;
    }

    private final UUID id;
    private final String name;
    private final Location location;
    private final BankTuning tuning;
    private final DefaulterRegistry registry;
    private final Map<UUID, Account> accounts = new LinkedHashMap<>();
    private final List<Bill> bills = new ArrayList<>();
    private final List<Loan> loans = new ArrayList<>();
    private final Map<UUID, History> histories = new HashMap<>();
    /** Clients this bank put on the register, and the day they were last seen owing nothing (or -1). */
    private final Map<UUID, Integer> listedSettledSince = new LinkedHashMap<>();
    private long nextSequence;

    public Bank(UUID id, String name, Location location, BankTuning tuning, DefaulterRegistry registry) {
        this.id = id;
        this.name = name;
        this.location = location;
        this.tuning = tuning;
        this.registry = registry;
    }

    public UUID id() { return id; }
    public String name() { return name; }
    public Location location() { return location; }
    /** How this bank appears as a source on the defaulters' register. */
    public String registrySource() { return "bank:" + id; }

    // ---------------------------------------------------------------- accounts

    public Account openAccount(UUID owner) {
        return accounts.computeIfAbsent(owner, Account::new);
    }

    public Optional<Account> account(UUID owner) {
        return Optional.ofNullable(accounts.get(owner));
    }

    private Account requireAccount(UUID owner) {
        Account a = accounts.get(owner);
        if (a == null) throw new IllegalArgumentException("No account for " + owner);
        return a;
    }

    public void deposit(UUID owner, int day, long amount) {
        requireAccount(owner).credit(day, Concept.of("bank.entry.deposit"), amount);
    }

    /** Takes money out at the counter. Returns false (and does nothing) if the balance is not enough. */
    public boolean withdraw(UUID owner, int day, long amount) {
        Account a = requireAccount(owner);
        if (amount <= 0 || amount > a.balance()) return false;
        a.debit(day, Concept.of("bank.entry.withdrawal"), amount);
        return true;
    }

    /**
     * Pays someone from the account at the counter (buying land, for example). Returns false (and does
     * nothing) if the balance is not enough.
     */
    public boolean pay(UUID owner, int day, Concept concept, long amount) {
        Account a = requireAccount(owner);
        if (amount <= 0 || amount > a.balance()) return false;
        a.debit(day, concept, amount);
        return true;
    }

    /** Money paid into the account by someone else (the town hall buying land back, for example). */
    public void receive(UUID owner, int day, Concept concept, long amount) {
        requireAccount(owner).credit(day, concept, amount);
    }

    /** Clients the bank does not know yet: until the given day their unsecured limit is cut by the factor. */
    private final java.util.Map<UUID, double[]> strangers = new java.util.HashMap<>();

    /**
     * A new company that came without a letter of introduction (DESIGN.md 3): until {@code untilDay} the bank
     * lends it unsecured only {@code factor} of the usual limit.
     */
    public void treatAsStranger(UUID client, int untilDay, double factor) {
        strangers.put(client, new double[]{untilDay, factor});
    }

    private double strangerFactor(UUID client, int today) {
        double[] s = strangers.get(client);
        return s == null || today >= s[0] ? 1.0 : s[1];
    }

    // ---------------------------------------------------------------- bills

    /** A direct-debit bill (rent, land tax, licence, supplier...) to be charged on {@code dueDay}. */
    public Bill addBill(UUID payer, String payee, Concept concept, long amount, int dueDay) {
        requireAccount(payer);
        Bill bill = new Bill(UUID.randomUUID(), nextSequence++, payer, payee, concept, amount, dueDay,
                Bill.Kind.STANDING_ORDER, null);
        bills.add(bill);
        return bill;
    }

    public List<Bill> bills() { return Collections.unmodifiableList(bills); }

    public List<Bill> openBills(UUID client) {
        return bills.stream().filter(b -> b.payer().equals(client) && b.isOpen()).toList();
    }

    /**
     * The client orders the bank to pay a bill that had failed (a debt with a supplier, for example).
     * Returns false (and does nothing) if the balance is not enough.
     */
    public boolean payFailedBill(Bill bill, int today) {
        if (bill.status() != Bill.Status.FAILED) return false;
        Account account = requireAccount(bill.payer());
        if (bill.amountDue() > account.balance()) return false;
        debitBill(account, bill, today);
        bill.markPaid(today);
        return true;
    }

    /** The bill and its late fee go on separate passbook lines, so the cash book can show fees apart. */
    private static void debitBill(Account account, Bill bill, int today) {
        account.debit(today, bill.concept(), bill.amount());
        if (bill.lateFee() > 0) {
            account.debit(today, Concept.of("bank.entry.late_fee", bill.concept().key()), bill.lateFee());
        }
    }

    // ---------------------------------------------------------------- credit

    /** The client's rating as this bank sees it today (DEFAULTER if news of the register has arrived). */
    public CreditRating rating(UUID client, int today) {
        if (registry.knownAsDefaulter(client, location, today)) return CreditRating.DEFAULTER;
        return history(client).level;
    }

    private History history(UUID client) {
        return histories.computeIfAbsent(client, c -> new History());
    }

    /**
     * What the bank would lend today.
     *
     * @param villagers  villagers in the bank's village (a bigger village means bigger unsecured loans)
     * @param collateral null for an unsecured loan
     */
    public Optional<LoanOffer> offer(UUID client, int villagers, Collateral collateral, int today) {
        CreditRating rating = rating(client, today);
        double factor = tuning.limitFactor(rating);
        double rate = tuning.rateDelta(rating);
        long limit;
        int maxWeeks;
        if (collateral == null) {
            if (rating == CreditRating.DEFAULTER) return Optional.empty();
            limit = Math.round(tuning.unsecuredPerVillager() * villagers * factor * strangerFactor(client, today))
                    - outstandingUnsecured(client);
            rate += tuning.unsecuredRate();
            maxWeeks = tuning.unsecuredMaxWeeks();
        } else {
            if (isPledged(collateral)) return Optional.empty();
            limit = Math.round(collateral.value() * tuning.securedLoanToValue() * factor);
            rate += tuning.securedRate();
            maxWeeks = tuning.securedMaxWeeks();
        }
        if (limit <= 0) return Optional.empty();
        return Optional.of(new LoanOffer(limit, Math.max(0, rate), maxWeeks, rating));
    }

    /**
     * Grants a loan within today's offer and pays it into the account.
     *
     * @throws IllegalArgumentException if it is outside what the bank offers
     */
    public Loan takeLoan(UUID client, long amount, int weeks, int villagers, Collateral collateral, int today) {
        Account account = requireAccount(client);
        LoanOffer offer = offer(client, villagers, collateral, today)
                .orElseThrow(() -> new IllegalArgumentException("The bank offers no loan"));
        if (amount <= 0 || amount > offer.maxAmount()) throw new IllegalArgumentException("Amount outside the offer");
        if (weeks < 1 || weeks > offer.maxWeeks()) throw new IllegalArgumentException("Term outside the offer");

        Loan loan = new Loan(UUID.randomUUID(), client, amount, offer.rate(), weeks, collateral, today);
        for (int k = 1; k <= weeks; k++) {
            long installment = loan.principalPart(k) + loan.interestPart(k);
            Bill bill = new Bill(UUID.randomUUID(), nextSequence++, client, registrySource(),
                    Concept.of("bank.entry.installment", Integer.toString(k), Integer.toString(weeks)),
                    installment, loan.dueDayOf(k), Bill.Kind.LOAN_INSTALLMENT, loan.id());
            loan.addInstallment(bill);
            bills.add(bill);
        }
        loans.add(loan);
        account.credit(today, Concept.of("bank.entry.loan_granted"), amount);
        return loan;
    }

    public List<Loan> loans() { return Collections.unmodifiableList(loans); }

    /**
     * What it costs to repay a loan today: the principal still owed, plus the interest and late fees of the
     * installments already due, plus the interest of the current week. No penalty.
     */
    public long earlyRepaymentCost(Loan loan, int today) {
        if (loan.status() != Loan.Status.ACTIVE) return 0;
        long cost = 0;
        boolean currentWeekCharged = false;
        List<Bill> installments = loan.installments();
        for (int k = 1; k <= installments.size(); k++) {
            Bill b = installments.get(k - 1);
            if (!b.isOpen()) continue;
            cost += loan.principalPart(k);
            if (b.dueDay() <= today) {
                cost += loan.interestPart(k) + b.lateFee();
            } else if (!currentWeekCharged) {
                cost += loan.interestPart(k);
                currentWeekCharged = true;
            }
        }
        return cost;
    }

    /** Repays the whole loan now. Returns false (and does nothing) if the balance is not enough. */
    public boolean repayEarly(Loan loan, int today) {
        if (loan.status() != Loan.Status.ACTIVE) return false;
        Account account = requireAccount(loan.borrower());
        long cost = earlyRepaymentCost(loan, today);
        if (cost > account.balance()) return false;
        account.debit(today, Concept.of("bank.entry.loan_repaid_early"), cost);
        loan.close(Loan.Status.REPAID, today);
        return true;
    }

    private long outstandingUnsecured(UUID client) {
        return loans.stream()
                .filter(l -> l.borrower().equals(client) && l.status() == Loan.Status.ACTIVE && !l.isSecured())
                .mapToLong(Loan::outstandingPrincipal).sum();
    }

    private boolean isPledged(Collateral collateral) {
        return isPledged(collateral.id());
    }

    /** Whether something backs an active loan (then it cannot be sold or pledged again). */
    public boolean isPledged(String collateralId) {
        return loans.stream().anyMatch(l -> l.status() == Loan.Status.ACTIVE && l.isSecured()
                && l.collateral().id().equals(collateralId));
    }

    // ---------------------------------------------------------------- saving

    /** Everything this bank keeps, to save. */
    public io.github.marcbalastegui.busybusiness.core.save.BankState snapshot() {
        var accountStates = accounts.values().stream().map(a -> new io.github.marcbalastegui.busybusiness.core.save
                .BankState.AccountState(a.owner(), a.balance(), a.passbook().stream().map(e -> new io.github
                .marcbalastegui.busybusiness.core.save.BankState.EntryState(e.day(), e.concept(), e.amount(),
                e.balance())).toList())).toList();
        var billStates = bills.stream().map(b -> new io.github.marcbalastegui.busybusiness.core.save.BankState
                .BillState(b.id(), b.sequence(), b.payer(), b.payee(), b.concept(), b.amount(), b.dueDay(),
                b.kind().name(), b.loanId(), b.lateFee(), b.status().name(), b.paidDay())).toList();
        var loanStates = loans.stream().map(l -> new io.github.marcbalastegui.busybusiness.core.save.BankState
                .LoanState(l.id(), l.borrower(), l.principal(), l.rate(), l.weeks(),
                l.isSecured() ? l.collateral().id() : null, l.isSecured() ? l.collateral().value() : 0,
                l.startDay(), l.status().name(), l.warned(), l.downgraded(), l.closedDay(),
                l.installments().stream().map(Bill::id).toList())).toList();
        var historyStates = histories.entrySet().stream().map(e -> new io.github.marcbalastegui.busybusiness.core
                .save.BankState.HistoryState(e.getKey(), e.getValue().level.name(), e.getValue().onTimeStreak))
                .toList();
        var listedStates = listedSettledSince.entrySet().stream().map(e -> new io.github.marcbalastegui
                .busybusiness.core.save.BankState.ListedState(e.getKey(), e.getValue())).toList();
        var strangerStates = strangers.entrySet().stream().map(e -> new io.github.marcbalastegui.busybusiness.core
                .save.BankState.StrangerState(e.getKey(), (int) e.getValue()[0], e.getValue()[1])).toList();
        return new io.github.marcbalastegui.busybusiness.core.save.BankState(accountStates, billStates, loanStates,
                historyStates, listedStates, strangerStates, nextSequence);
    }

    /** Puts back what {@link #snapshot()} saved, replacing whatever this bank had. */
    public void restore(io.github.marcbalastegui.busybusiness.core.save.BankState s) {
        accounts.clear();
        bills.clear();
        loans.clear();
        histories.clear();
        listedSettledSince.clear();
        strangers.clear();
        for (var a : s.accounts()) {
            Account account = new Account(a.owner());
            for (var e : a.passbook()) account.restoreEntry(new PassbookEntry(e.day(), e.concept(), e.amount(), e.balance()));
            account.restoreBalance(a.balance());
            accounts.put(a.owner(), account);
        }
        Map<UUID, Bill> byId = new HashMap<>();
        for (var b : s.bills()) {
            Bill bill = new Bill(b.id(), b.sequence(), b.payer(), b.payee(), b.concept(), b.amount(), b.dueDay(),
                    Bill.Kind.valueOf(b.kind()), b.loanId());
            bill.restore(b.lateFee(), Bill.Status.valueOf(b.status()), b.paidDay());
            bills.add(bill);
            byId.put(bill.id(), bill);
        }
        for (var l : s.loans()) {
            Collateral collateral = l.collateralId() == null ? null : new Collateral(l.collateralId(), l.collateralValue());
            Loan loan = new Loan(l.id(), l.borrower(), l.principal(), l.rate(), l.weeks(), collateral, l.startDay());
            l.installments().forEach(id -> loan.addInstallment(byId.get(id)));
            loan.restore(Loan.Status.valueOf(l.status()), l.warned(), l.downgraded(), l.closedDay());
            loans.add(loan);
        }
        for (var h : s.histories()) {
            History history = history(h.client());
            history.level = CreditRating.valueOf(h.level());
            history.onTimeStreak = h.onTimeStreak();
        }
        s.listed().forEach(l -> listedSettledSince.put(l.client(), l.settledSince()));
        s.strangers().forEach(st -> strangers.put(st.client(), new double[]{st.untilDay(), st.factor()}));
        nextSequence = s.nextSequence();
    }

    /** A bill of this bank by id (to tie the town hall's and the agency's bills back after loading). */
    public Optional<Bill> bill(UUID id) {
        return bills.stream().filter(b -> b.id().equals(id)).findFirst();
    }

    // ---------------------------------------------------------------- the day

    /**
     * Dawn: charges every bill that is due, oldest first; deals with unpaid installments step by step;
     * takes clients off the register when they have paid everything. Returns what happened.
     */
    public List<Notice> startDay(int today) {
        List<Notice> notices = new ArrayList<>();
        chargeBills(today, notices);
        escalateLoans(today, notices);
        clearRegister(today, notices);
        return notices;
    }

    private void chargeBills(int today, List<Notice> notices) {
        List<Bill> due = bills.stream()
                .filter(b -> b.isOpen() && b.dueDay() <= today)
                .sorted(Comparator.comparingInt(Bill::dueDay).thenComparingLong(Bill::sequence))
                .toList();
        for (Bill bill : due) {
            Account account = requireAccount(bill.payer());
            if (account.balance() >= bill.amountDue()) {
                debitBill(account, bill, today);
                bill.markPaid(today);
                if (bill.kind() == Bill.Kind.LOAN_INSTALLMENT) onInstallmentPaid(bill, today, notices);
                continue;
            }
            if (bill.status() == Bill.Status.PENDING) {
                long fee = Math.max(tuning.minLateFee(), Math.round(bill.amount() * tuning.lateFeeRate()));
                bill.markOverdue(fee);
                boolean installment = bill.kind() == Bill.Kind.LOAN_INSTALLMENT;
                account.note(today, Concept.of("bank.notice.unpaid", bill.concept().key()));
                if (installment) history(bill.payer()).onTimeStreak = 0;
                notices.add(new Notice(today, installment ? Notice.Kind.INSTALLMENT_LATE : Notice.Kind.BILL_LATE,
                        bill.payer(), installment ? bill.loanId() : bill.id(), bill.amountDue()));
            } else if (bill.kind() == Bill.Kind.STANDING_ORDER && today - bill.dueDay() >= tuning.billRetryDays()) {
                bill.markFailed();
                account.note(today, Concept.of("bank.notice.bill_failed", bill.concept().key()));
                notices.add(new Notice(today, Notice.Kind.BILL_FAILED, bill.payer(), bill.id(), bill.amountDue()));
            }
        }
    }

    private void onInstallmentPaid(Bill bill, int today, List<Notice> notices) {
        History h = history(bill.payer());
        if (today == bill.dueDay()) {
            h.onTimeStreak++;
            if (h.onTimeStreak >= tuning.goodStreak()) {
                h.level = h.level.better();
                h.onTimeStreak = 0;
            }
        }
        Loan loan = loan(bill.loanId());
        if (loan.installments().stream().allMatch(b -> b.status() == Bill.Status.PAID)) {
            loan.close(Loan.Status.REPAID, today);
            notices.add(new Notice(today, Notice.Kind.LOAN_REPAID, loan.borrower(), loan.id(), loan.totalToRepay()));
        }
    }

    private void escalateLoans(int today, List<Notice> notices) {
        for (Loan loan : loans) {
            if (loan.status() != Loan.Status.ACTIVE) continue;
            int pending = loan.overdueInstallments();
            Account account = requireAccount(loan.borrower());
            if (pending >= tuning.seizeAt()) {
                loan.close(Loan.Status.SEIZED, today);
                account.note(today, Concept.of(loan.isSecured() ? "bank.notice.seized_collateral"
                        : "bank.notice.seized_premises"));
                notices.add(new Notice(today, Notice.Kind.SEIZURE, loan.borrower(), loan.id(),
                        loan.isSecured() ? loan.collateral().value() : 0));
            } else if (pending >= tuning.downgradeAt() && !loan.downgraded()) {
                loan.setDowngraded(true);
                History h = history(loan.borrower());
                if (h.level != CreditRating.BAD) h.level = CreditRating.BAD;
                if (!registry.isListedBy(loan.borrower(), registrySource())) {
                    registry.list(loan.borrower(), registrySource(), location, today);
                }
                listedSettledSince.put(loan.borrower(), -1);
                account.note(today, Concept.of("bank.notice.registered"));
                notices.add(new Notice(today, Notice.Kind.DOWNGRADED_AND_REGISTERED, loan.borrower(), loan.id(), 0));
            } else if (pending == 0) {
                loan.setDowngraded(false);
            }
        }
    }

    /** A client this bank listed comes off the register some days after owing this bank nothing overdue. */
    private void clearRegister(int today, List<Notice> notices) {
        for (var it = listedSettledSince.entrySet().iterator(); it.hasNext(); ) {
            var entry = it.next();
            UUID client = entry.getKey();
            boolean owesOverdue = bills.stream()
                    .anyMatch(b -> b.payer().equals(client) && b.status() == Bill.Status.OVERDUE);
            if (owesOverdue) {
                entry.setValue(-1);
                continue;
            }
            if (entry.getValue() < 0) entry.setValue(today);
            if (today - entry.getValue() >= tuning.registerClearDays()) {
                registry.clear(client, registrySource(), location, today);
                requireAccount(client).note(today, Concept.of("bank.notice.register_cleared"));
                notices.add(new Notice(today, Notice.Kind.REGISTER_CLEARED, client, null, 0));
                it.remove();
            }
        }
    }

    private Loan loan(UUID loanId) {
        return loans.stream().filter(l -> l.id().equals(loanId)).findFirst()
                .orElseThrow(() -> new IllegalStateException("Unknown loan " + loanId));
    }
}
