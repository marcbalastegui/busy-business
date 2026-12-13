package io.github.marcbalastegui.busybusiness.core.staff;

import java.util.UUID;

/**
 * Something that happened with an employee today.
 *
 * @param amount cents (wages, money carried or lost), 0 if it does not apply
 */
public record StaffNotice(int day, Kind kind, UUID employee, long amount) {
    public enum Kind {
        HIRED,
        /** A wage bill was sent to the bank. */
        BILLED,
        /** The bank paid a wage bill: the money went to the employee. */
        PAID,
        /** The collector took the tills to the bank. */
        COLLECTED,
        /** The collector was robbed on the way: the bag is lost. */
        ROBBED,
        /** A wage bill failed for good: the employee walked out. */
        QUIT_UNPAID,
        FIRED,
        /** The employee's villager is gone (dead, or moved away): the job ends. */
        GONE,
        /** The shop a shop assistant minded closed for good: the job ends. */
        SHOP_CLOSED
    }
}
