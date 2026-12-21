package io.github.marcbalastegui.busybusiness.core.save;

import io.github.marcbalastegui.busybusiness.core.bank.Concept;

import java.util.List;
import java.util.UUID;

/** A bank with its accounts, bills, loans and what it thinks of each client, to save and load. */
public record BankState(List<AccountState> accounts, List<BillState> bills, List<LoanState> loans,
                        List<HistoryState> histories, List<ListedState> listed, List<StrangerState> strangers,
                        long nextSequence) {
    public record AccountState(UUID owner, long balance, List<EntryState> passbook) {}

    public record EntryState(int day, Concept concept, long amount, long balance) {}

    public record BillState(UUID id, long sequence, UUID payer, String payee, Concept concept, long amount,
                            int dueDay, String kind, UUID loanId, long lateFee, String status, int paidDay) {}

    /** {@code collateralId} null for an unsecured loan. */
    public record LoanState(UUID id, UUID borrower, long principal, double rate, int weeks, String collateralId,
                            long collateralValue, int startDay, String status, boolean warned, boolean downgraded,
                            int closedDay, List<UUID> installments) {}

    public record HistoryState(UUID client, String level, int onTimeStreak) {}

    public record ListedState(UUID client, int settledSince) {}

    public record StrangerState(UUID client, int untilDay, double factor) {}
}
