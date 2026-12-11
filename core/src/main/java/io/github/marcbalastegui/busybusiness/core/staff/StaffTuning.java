package io.github.marcbalastegui.busybusiness.core.staff;

import io.github.marcbalastegui.busybusiness.core.econ.Money;

import java.util.Set;

/**
 * Employee figures (DESIGN.md 4.10). ALL PROVISIONAL.
 *
 * @param assistantWage        shop assistant's suggested wage per day, in cents (never below what the villager earned)
 * @param accountantWage       accountant's suggested wage per day, in cents
 * @param collectorWagePerTrip collector's pay per trip to the bank, in cents
 * @param collectorInterval    default days between trips
 * @param maxCollectorInterval most days the player can set between trips
 * @param safeBlocks           up to this distance from shop to bank, nobody robs the collector
 * @param robberyPer100Blocks  chance of a robbery per trip added for every 100 blocks beyond the safe distance
 * @param maxRobbery           highest chance of a robbery per trip
 * @param billingDays          wages are billed every this many days
 * @param hirableProfessions   only villagers without a trade can be hired
 */
public record StaffTuning(long assistantWage, long accountantWage, long collectorWagePerTrip, int collectorInterval,
                          int maxCollectorInterval, int safeBlocks, double robberyPer100Blocks, double maxRobbery,
                          int billingDays, Set<String> hirableProfessions) {

    public static StaffTuning defaults() {
        return new StaffTuning(Money.emeralds(0.6), Money.emeralds(0.3), Money.emeralds(0.2), 3, 7, 100, 0.02, 0.15,
                7, Set.of("minecraft:none", "minecraft:nitwit"));
    }
}
