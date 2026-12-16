package io.github.marcbalastegui.busybusiness.core.producer;

import io.github.marcbalastegui.busybusiness.core.econ.ProducerType;
import io.github.marcbalastegui.busybusiness.core.save.ProducersState;

import java.util.UUID;

/** One producer company of a village (DESIGN.md 5). What it can make depends on its workers: see {@link Producers}. */
public final class ProducerCompany {
    private final UUID id;
    private final ProducerType type;
    private final int nameIndex;
    private final int foundedDay;
    /** First day of the announced (or running) breakdown, or -1. */
    int breakdownStart = -1;
    int emptyDays;
    /** Raw material used and not paid yet, in cents: to the village's company that makes it, and outside. */
    long owedInside;
    long owedOutside;

    ProducerCompany(UUID id, ProducerType type, int nameIndex, int foundedDay) {
        this.id = id;
        this.type = type;
        this.nameIndex = nameIndex;
        this.foundedDay = foundedDay;
    }

    public UUID id() { return id; }
    public ProducerType type() { return type; }
    /** Which of the names for its type it has; the Minecraft layer holds the texts. */
    public int nameIndex() { return nameIndex; }
    public int foundedDay() { return foundedDay; }
    /** First day of the breakdown that was announced or is going on, or -1 if none. */
    public int breakdownStart() { return breakdownStart; }
    /** What it still has to pay for raw material, in cents. */
    public long owed() { return owedInside + owedOutside; }

    ProducersState.CompanyState snapshot() {
        return new ProducersState.CompanyState(id, type.id(), nameIndex, foundedDay, breakdownStart, emptyDays,
                owedInside, owedOutside);
    }

    static ProducerCompany restore(ProducersState.CompanyState s, ProducerType type) {
        ProducerCompany c = new ProducerCompany(s.id(), type, s.nameIndex(), s.foundedDay());
        c.breakdownStart = s.breakdownStart();
        c.emptyDays = s.emptyDays();
        c.owedInside = s.owedInside();
        c.owedOutside = s.owedOutside();
        return c;
    }
}
