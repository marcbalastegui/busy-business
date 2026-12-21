package io.github.marcbalastegui.busybusiness.core.bank;

import java.util.UUID;

/**
 * Something the bank tells the world at dawn, for the passbook, the cash book and other systems
 * (a supplier that was not paid, the town hall that has to seize premises...).
 *
 * @param day     game day
 * @param kind    what happened
 * @param client  the bank's client
 * @param refId   the bill (BILL_*) or the loan (everything else)
 * @param amount  cents involved, if any
 */
public record Notice(int day, Kind kind, UUID client, UUID refId, long amount) {
    public enum Kind {
        /** A standing order could not be charged: late fee added, retried every day. */
        BILL_LATE,
        /** A standing order was still unpaid after the retry days: the payee has to act. */
        BILL_FAILED,
        /** A loan installment could not be charged: warning and late fee. */
        INSTALLMENT_LATE,
        /** Two installments pending: rating down to BAD and on the defaulters' register. */
        DOWNGRADED_AND_REGISTERED,
        /** Three installments pending: the bank seizes the collateral, or the premises if unsecured. */
        SEIZURE,
        /** A loan was fully repaid. */
        LOAN_REPAID,
        /** The client was taken off the register after paying everything. */
        REGISTER_CLEARED
    }
}
