package io.github.marcbalastegui.busybusiness.core.bank;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

/**
 * A loan with flat interest and a fixed weekly installment (DESIGN.md 4.5).
 * Borrow 100 over 8 weeks at 20%: repay 120 in 8 installments of 15.
 * Each installment is a Bill charged by the bank every 7 days.
 */
public final class Loan {
    public enum Status { ACTIVE, REPAID, SEIZED }

    private final UUID id;
    private final UUID borrower;
    private final long principal;
    private final double rate;
    private final int weeks;
    private final Collateral collateral;
    private final int startDay;
    private final long totalInterest;
    private final List<Bill> installments = new ArrayList<>();
    private Status status = Status.ACTIVE;
    private boolean warned;
    private boolean downgraded;
    private int closedDay = -1;

    Loan(UUID id, UUID borrower, long principal, double rate, int weeks, Collateral collateral, int startDay) {
        if (principal <= 0) throw new IllegalArgumentException("principal must be positive");
        if (weeks < 1) throw new IllegalArgumentException("weeks must be at least 1");
        this.id = id;
        this.borrower = borrower;
        this.principal = principal;
        this.rate = rate;
        this.weeks = weeks;
        this.collateral = collateral;
        this.startDay = startDay;
        this.totalInterest = Math.round(principal * rate);
    }

    public UUID id() { return id; }
    public UUID borrower() { return borrower; }
    public long principal() { return principal; }
    public double rate() { return rate; }
    public int weeks() { return weeks; }
    /** Null for an unsecured loan: if it is seized, the bank takes the premises. */
    public Collateral collateral() { return collateral; }
    public boolean isSecured() { return collateral != null; }
    public int startDay() { return startDay; }
    public long totalInterest() { return totalInterest; }
    public long totalToRepay() { return principal + totalInterest; }
    public List<Bill> installments() { return Collections.unmodifiableList(installments); }
    public Status status() { return status; }
    public int closedDay() { return closedDay; }

    /** Principal part of installment k (1-based); the last one takes the rounding remainder. */
    long principalPart(int k) { return split(principal, k); }

    /** Interest part of installment k (1-based). */
    long interestPart(int k) { return split(totalInterest, k); }

    private long split(long total, int k) {
        long each = total / weeks;
        return k == weeks ? total - each * (weeks - 1) : each;
    }

    int dueDayOf(int k) { return startDay + 7 * k; }

    void addInstallment(Bill bill) { installments.add(bill); }

    public int overdueInstallments() {
        return (int) installments.stream().filter(b -> b.status() == Bill.Status.OVERDUE).count();
    }

    /** Principal still owed (installments not paid yet). */
    public long outstandingPrincipal() {
        long owed = 0;
        for (int k = 1; k <= installments.size(); k++) {
            if (installments.get(k - 1).isOpen()) owed += principalPart(k);
        }
        return owed;
    }

    boolean warned() { return warned; }
    void setWarned(boolean warned) { this.warned = warned; }
    boolean downgraded() { return downgraded; }
    void setDowngraded(boolean downgraded) { this.downgraded = downgraded; }

    void restore(Status status, boolean warned, boolean downgraded, int closedDay) {
        this.status = status;
        this.warned = warned;
        this.downgraded = downgraded;
        this.closedDay = closedDay;
    }

    void close(Status status, int day) {
        this.status = status;
        this.closedDay = day;
        for (Bill b : installments) if (b.isOpen()) b.cancel();
    }
}
