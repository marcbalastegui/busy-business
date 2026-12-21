package io.github.marcbalastegui.busybusiness.core.cashbook;

import io.github.marcbalastegui.busybusiness.core.bank.Concept;

/** A line with a concept and an amount in cents (an expense, a deposit...). */
public record BookLine(Concept concept, long amount) {}
