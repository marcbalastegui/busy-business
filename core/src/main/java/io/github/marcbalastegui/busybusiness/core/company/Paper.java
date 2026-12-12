package io.github.marcbalastegui.busybusiness.core.company;

import java.util.UUID;

/**
 * A paper the agency handles for a company (DESIGN.md 3): rent a stall, buy a plot, sign a supply contract, hire
 * someone. At the agency it is done at once; when the town hall acts as agency it takes a couple of days.
 */
public final class Paper {
    public enum Kind { STALL, PLOT, CONTRACT, HIRE }
    public enum Status { PENDING, DONE, FAILED }

    private final UUID id = UUID.randomUUID();
    private final Kind kind;
    private final UUID company;
    private final int submittedDay;
    private final int dueDay;
    private Status status = Status.PENDING;
    private Object result;
    private String failure = "";
    private long commission;

    Paper(Kind kind, UUID company, int submittedDay, int dueDay) {
        this.kind = kind;
        this.company = company;
        this.submittedDay = submittedDay;
        this.dueDay = dueDay;
    }

    public UUID id() { return id; }
    public Kind kind() { return kind; }
    public UUID company() { return company; }
    public int submittedDay() { return submittedDay; }
    /** Day it gets done. */
    public int dueDay() { return dueDay; }
    public Status status() { return status; }
    /** What it produced (the stall or plot, the contract, the employee), once done. */
    public Object result() { return result; }
    /** Why it failed, for the logs (the player sees a translated notice). */
    public String failure() { return failure; }
    public long commission() { return commission; }

    void done(Object result, long commission) {
        this.status = Status.DONE;
        this.result = result;
        this.commission = commission;
    }

    void failed(String why) {
        this.status = Status.FAILED;
        this.failure = why;
    }
}
