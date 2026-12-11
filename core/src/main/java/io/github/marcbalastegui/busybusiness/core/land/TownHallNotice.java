package io.github.marcbalastegui.busybusiness.core.land;

import java.util.UUID;

/**
 * Something the town hall did today about a company's land.
 *
 * @param plot   the plot or stall, or null
 * @param amount cents, 0 if it does not apply
 */
public record TownHallNotice(int day, Kind kind, UUID company, String plot, long amount) {
    public enum Kind {
        BOUGHT, SOLD_BACK, STALL_RENTED, STALL_LEFT,
        /** Rent or tax billed through the bank. */
        BILLED,
        /** The bank paid it: the money went to the treasury. */
        PAID,
        /** First failed tax bill on a plot. */
        TAX_WARNING,
        /** Second: on the defaulters' register. */
        REGISTERED,
        /** Third: the town hall takes the plot back. */
        RECLAIMED,
        /** A stall's rent failed: the stall is lost. */
        STALL_LOST,
        /** The bank seized the plot that backed a loan: it goes back to the town hall. */
        SEIZED_BY_BANK,
        REGISTER_CLEARED
    }
}
