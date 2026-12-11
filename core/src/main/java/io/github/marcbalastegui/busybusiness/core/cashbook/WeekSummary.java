package io.github.marcbalastegui.busybusiness.core.cashbook;

import java.util.Map;

/**
 * The weekly summary of the cash book (DESIGN.md 4.9). Without an accountant only the totals are filled in.
 *
 * @param week             week number, from 1
 * @param firstDay         first day of the week
 * @param lastDay          last day of the week
 * @param detailed         written by an accountant
 * @param income           sales of the week, in cents
 * @param expenses         expenses of the week, in cents
 * @param unitsSold        units sold per good
 * @param bestSeller       good with the most units sold ("" if none)
 * @param worstSeller      good with the fewest units sold among those sold ("" if none)
 * @param spoiledUnits     units that went bad
 * @param unmetCustomers   times a customer did not get what they wanted
 * @param reputationStart  reputation at the start of the week (first detailed page)
 * @param reputationEnd    reputation at the end of the week
 * @param previousResult   last week's result, or null if this is the first summary
 */
public record WeekSummary(int week, int firstDay, int lastDay, boolean detailed, long income, long expenses,
                          Map<String, Integer> unitsSold, String bestSeller, String worstSeller, int spoiledUnits,
                          int unmetCustomers, double reputationStart, double reputationEnd, Long previousResult) {

    public long result() {
        return income - expenses;
    }
}
