package io.github.marcbalastegui.busybusiness.core.company;

import io.github.marcbalastegui.busybusiness.core.econ.Money;

/**
 * Agency figures (DESIGN.md 3 and 4.4). ALL PROVISIONAL.
 *
 * @param licenceWeeklyFee       weekly fee of each sector's licence, in cents
 * @param newSectorFee           one-off fee to add a sector after the first
 * @param grant                  grant for a new company, in cents (less if the treasury has less)
 * @param grantDays              days the condition lasts
 * @param grantOpenDays          days of those the shop must be open (with premises; holidays count)
 * @param stallCommission        commission for renting a stall
 * @param plotCommissionRate     commission for buying a plot, as a share of the price
 * @param contractCommissionRate commission for a supply contract, as a share of its first week
 * @param hireCommission         commission for hiring an employee
 * @param townHallDelayDays      days a paper takes when the town hall acts as agency
 * @param townHallCommission     the town hall's commissions are this many times the agency's
 * @param strangerLimitFactor    without a letter of introduction, the bank lends unsecured this share
 * @param strangerWeeks          ... during this many weeks
 * @param minNameLength          shortest company name
 * @param maxNameLength          longest company name
 * @param billingDays            licence fees are billed every this many days
 */
public record CompanyTuning(long licenceWeeklyFee, long newSectorFee, long grant, int grantDays, int grantOpenDays,
                            long stallCommission, double plotCommissionRate, double contractCommissionRate,
                            long hireCommission, int townHallDelayDays, double townHallCommission,
                            double strangerLimitFactor, int strangerWeeks, int minNameLength, int maxNameLength,
                            int billingDays) {

    public static CompanyTuning defaults() {
        return new CompanyTuning(Money.emeralds(1), Money.emeralds(15), Money.emeralds(20), 30, 24,
                Money.emeralds(1), 0.02, 0.05, Money.emeralds(1), 2, 1.5, 0.5, 4, 3, 32, 7);
    }
}
