package io.github.marcbalastegui.busybusiness.core.cashbook;

import io.github.marcbalastegui.busybusiness.core.bank.Concept;

import java.util.List;

/**
 * One page of the cash book, written at dusk (DESIGN.md 4.9). A cash book: money in and money out
 * on the day it moves (a supplier's weekly bill shows on the day the bank charges it).
 *
 * @param day             game day
 * @param detailed        written by an accountant: everything below "expenses" is only filled in then
 * @param income          today's sales, in cents
 * @param expenses        what the bank charged today (rent, suppliers, installments; late fees on their own line)
 * @param otherMovements  money moved but not earned or spent: deposits, withdrawals, loans received
 * @param tillCash        money in the shops' tills tonight
 * @param bankBalance     bank balance tonight
 * @param shops           one section per shop
 * @param notices         warnings from the bank and the suppliers
 */
public record DayPage(int day, boolean detailed, long income, List<BookLine> expenses, List<BookLine> otherMovements,
                      long tillCash, long bankBalance, List<ShopSection> shops, List<Concept> notices) {

    public long totalExpenses() {
        return expenses.stream().mapToLong(BookLine::amount).sum();
    }

    /** Income minus expenses. On the day a weekly bill is charged it can be negative in a good week. */
    public long result() {
        return income - totalExpenses();
    }
}
