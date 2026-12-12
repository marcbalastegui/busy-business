package io.github.marcbalastegui.busybusiness.core.company;

import io.github.marcbalastegui.busybusiness.core.bank.Bill;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** A company's licence for one sector (DESIGN.md 4.4). Suspended while a fee bill stays unpaid. */
public final class Licence {
    private final String sector;
    private final int sinceDay;
    private boolean suspended;
    private final List<Bill> bills = new ArrayList<>();

    Licence(String sector, int sinceDay) {
        this.sector = sector;
        this.sinceDay = sinceDay;
    }

    public String sector() { return sector; }
    public int sinceDay() { return sinceDay; }
    public boolean isSuspended() { return suspended; }
    public List<Bill> bills() { return Collections.unmodifiableList(bills); }

    void setSuspended(boolean suspended) { this.suspended = suspended; }
    void addBill(Bill bill) { bills.add(bill); }
}
