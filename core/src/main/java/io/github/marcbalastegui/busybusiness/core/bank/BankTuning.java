package io.github.marcbalastegui.busybusiness.core.bank;

import io.github.marcbalastegui.busybusiness.core.econ.Money;

/**
 * Bank knobs. ALL PLACEHOLDERS, to be balanced with the simulator (DESIGN.md 4.5).
 *
 * @param lateFeeRate            late fee on an unpaid bill or installment, share of its amount
 * @param minLateFee             ...but at least this, in cents
 * @param billRetryDays          an unpaid standing order is retried this many days, then it fails
 * @param unsecuredPerVillager   unsecured loan limit per villager of the bank's village, in cents
 * @param unsecuredRate          flat interest of an unsecured loan (0.25 = repay 125 for 100)
 * @param unsecuredMaxWeeks      longest unsecured loan
 * @param securedLoanToValue     mortgage limit as a share of the collateral value
 * @param securedRate            flat interest of a mortgage
 * @param securedMaxWeeks        longest mortgage
 * @param goodStreak             installments in a row paid on time to go up one rating level
 * @param warnAt                 pending installments that trigger the warning
 * @param downgradeAt            ...that lower the rating to BAD and put the client on the register
 * @param seizeAt                ...that make the bank seize the collateral (or the premises)
 * @param goodLimitFactor        limit multiplier for a GOOD rating
 * @param goodRateDelta          interest change for GOOD (-0.05 = five points less)
 * @param badLimitFactor         limit multiplier for BAD
 * @param badRateDelta           interest change for BAD
 * @param defaulterLimitFactor   mortgage limit multiplier for a DEFAULTER (no unsecured loans at all)
 * @param defaulterRateDelta     interest change for a DEFAULTER
 * @param registerBlocksPerDay   news on the defaulters' register travels this many blocks per day
 * @param registerClearDays      days after paying everything until the bank takes the client off the register
 */
public record BankTuning(
        double lateFeeRate,
        long minLateFee,
        int billRetryDays,
        long unsecuredPerVillager,
        double unsecuredRate,
        int unsecuredMaxWeeks,
        double securedLoanToValue,
        double securedRate,
        int securedMaxWeeks,
        int goodStreak,
        int warnAt,
        int downgradeAt,
        int seizeAt,
        double goodLimitFactor,
        double goodRateDelta,
        double badLimitFactor,
        double badRateDelta,
        double defaulterLimitFactor,
        double defaulterRateDelta,
        int registerBlocksPerDay,
        int registerClearDays) {

    public static BankTuning defaults() {
        return new BankTuning(
                0.10, Money.emeralds(0.5), 7,
                Money.emeralds(2), 0.25, 8,
                0.60, 0.10, 26,
                8, 1, 2, 3,
                1.5, -0.05, 0.5, 0.10, 0.5, 0.15,
                300, 14);
    }

    double limitFactor(CreditRating rating) {
        return switch (rating) {
            case GOOD -> goodLimitFactor;
            case NORMAL -> 1.0;
            case BAD -> badLimitFactor;
            case DEFAULTER -> defaulterLimitFactor;
        };
    }

    double rateDelta(CreditRating rating) {
        return switch (rating) {
            case GOOD -> goodRateDelta;
            case NORMAL -> 0;
            case BAD -> badRateDelta;
            case DEFAULTER -> defaulterRateDelta;
        };
    }
}
