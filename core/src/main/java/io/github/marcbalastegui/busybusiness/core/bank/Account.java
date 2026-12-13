package io.github.marcbalastegui.busybusiness.core.bank;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

/**
 * A company's account at one bank. No overdraft: the balance never goes below zero.
 * Every movement is written in the passbook.
 */
public final class Account {
    private final UUID owner;
    private long balance;
    private final List<PassbookEntry> passbook = new ArrayList<>();

    Account(UUID owner) {
        this.owner = owner;
    }

    public UUID owner() { return owner; }
    public long balance() { return balance; }
    public List<PassbookEntry> passbook() { return Collections.unmodifiableList(passbook); }

    void credit(int day, Concept concept, long amount) {
        if (amount <= 0) throw new IllegalArgumentException("amount must be positive");
        balance += amount;
        passbook.add(new PassbookEntry(day, concept, amount, balance));
    }

    void debit(int day, Concept concept, long amount) {
        if (amount <= 0) throw new IllegalArgumentException("amount must be positive");
        if (amount > balance) throw new IllegalStateException("No overdraft: balance " + balance + ", asked " + amount);
        balance -= amount;
        passbook.add(new PassbookEntry(day, concept, -amount, balance));
    }

    void restoreEntry(PassbookEntry entry) { passbook.add(entry); }

    void restoreBalance(long balance) { this.balance = balance; }

    void note(int day, Concept concept) {
        passbook.add(new PassbookEntry(day, concept, 0, balance));
    }

    /** The passbook adds up: the sum of all movements is the balance. */
    public boolean isConsistent() {
        return passbook.stream().mapToLong(PassbookEntry::amount).sum() == balance;
    }
}
