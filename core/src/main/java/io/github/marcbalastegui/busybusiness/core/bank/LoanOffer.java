package io.github.marcbalastegui.busybusiness.core.bank;

/**
 * What the bank is willing to lend right now.
 *
 * @param maxAmount  most it will lend, in cents
 * @param rate       flat interest (0.25 = repay 125 for 100)
 * @param maxWeeks   longest term
 * @param rating     the rating the bank used
 */
public record LoanOffer(long maxAmount, double rate, int maxWeeks, CreditRating rating) {}
