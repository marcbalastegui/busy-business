package io.github.marcbalastegui.busybusiness.core.supply;

import java.util.UUID;

/**
 * Something that happened with a supply contract, for the cash book and the simulator.
 *
 * @param day      game day
 * @param kind     what happened
 * @param contract contract id
 * @param amount   units (deliveries) or cents (money), depending on the kind
 */
public record SupplyNotice(int day, Kind kind, UUID contract, long amount) {
    public enum Kind {
        /** Goods arrived in the storeroom this morning (amount: units). */
        DELIVERED,
        /** The producer could not deliver today (amount: units missed). */
        DELIVERY_MISSED,
        /** A weekly bill was issued (amount: cents). */
        BILLED,
        /** The producer was paid (amount: cents). */
        PAID,
        /** A bill is unpaid: the producer stops delivering until it is paid. */
        SUSPENDED,
        /** The bill was paid and deliveries start again. */
        RESUMED,
        /** The bill failed for good: contract rescinded and the buyer on the defaulters' register. */
        RESCINDED_UNPAID,
        /** The buyer paid the debt some days ago and is off the register. */
        REGISTER_CLEARED,
        /** The contract reached its end (or the end of the notice). */
        ENDED,
        /** There was no room in the storeroom: these units were not delivered, nor charged (amount: units). */
        NO_ROOM,
        /** The producer died, left or changed trade: the contract ends without cost. */
        PRODUCER_GONE
    }
}
