package io.github.marcbalastegui.busybusiness.core.bank;

/**
 * One line of the passbook ("libreta", DESIGN.md 4.5).
 *
 * @param day      game day
 * @param concept  what it was
 * @param amount   cents; positive in, negative out, 0 for a note (a warning, for example)
 * @param balance  balance after this line, in cents
 */
public record PassbookEntry(int day, Concept concept, long amount, long balance) {}
