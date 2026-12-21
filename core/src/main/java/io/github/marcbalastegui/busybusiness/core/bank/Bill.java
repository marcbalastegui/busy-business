package io.github.marcbalastegui.busybusiness.core.bank;

import java.util.UUID;

/**
 * A direct-debit bill ("recibo domiciliado", DESIGN.md 4.5): rent, land tax, licences, suppliers,
 * and also each loan installment. The bank charges it at dawn on its due day, all or nothing.
 */
public final class Bill {
    public enum Kind { STANDING_ORDER, LOAN_INSTALLMENT }

    /**
     * PENDING: not due yet or due today. OVERDUE: could not be charged, late fee added, retried daily.
     * PAID. FAILED: gave up after the retry days (standing orders only). CANCELLED: loan seized or repaid early.
     */
    public enum Status { PENDING, OVERDUE, PAID, FAILED, CANCELLED }

    private final UUID id;
    private final long sequence;
    private final UUID payer;
    private final String payee;
    private final Concept concept;
    private final long amount;
    private final int dueDay;
    private final Kind kind;
    private final UUID loanId;
    private long lateFee;
    private Status status = Status.PENDING;
    private int paidDay = -1;

    Bill(UUID id, long sequence, UUID payer, String payee, Concept concept, long amount, int dueDay,
         Kind kind, UUID loanId) {
        if (amount <= 0) throw new IllegalArgumentException("bill amount must be positive");
        this.id = id;
        this.sequence = sequence;
        this.payer = payer;
        this.payee = payee;
        this.concept = concept;
        this.amount = amount;
        this.dueDay = dueDay;
        this.kind = kind;
        this.loanId = loanId;
    }

    public UUID id() { return id; }
    long sequence() { return sequence; }
    public UUID payer() { return payer; }
    /** Who gets the money: "townhall", a supplier id, the bank itself for installments... */
    public String payee() { return payee; }
    public Concept concept() { return concept; }
    public long amount() { return amount; }
    public int dueDay() { return dueDay; }
    public Kind kind() { return kind; }
    /** The loan for an installment, null for standing orders. */
    public UUID loanId() { return loanId; }
    public long lateFee() { return lateFee; }
    public Status status() { return status; }
    public int paidDay() { return paidDay; }

    /** What it costs to pay it now: amount plus any late fee. */
    public long amountDue() { return amount + lateFee; }

    public boolean isOpen() { return status == Status.PENDING || status == Status.OVERDUE; }

    void markOverdue(long fee) {
        status = Status.OVERDUE;
        lateFee = fee;
    }

    void markPaid(int day) {
        status = Status.PAID;
        paidDay = day;
    }

    void markFailed() { status = Status.FAILED; }

    void cancel() { status = Status.CANCELLED; }

    void restore(long lateFee, Status status, int paidDay) {
        this.lateFee = lateFee;
        this.status = status;
        this.paidDay = paidDay;
    }
}
