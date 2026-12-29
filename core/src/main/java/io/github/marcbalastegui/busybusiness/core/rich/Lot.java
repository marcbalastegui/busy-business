package io.github.marcbalastegui.busybusiness.core.rich;

import java.util.UUID;

/**
 * A piece waiting for the auction.
 *
 * @param seller the player who sells it, or null if it is the house's
 * @param least  what they take for it at least, in cents; 0 for where the house starts
 * @param copy   it is one of the scammer's
 */
public record Lot(UUID id, Piece piece, UUID seller, long least, boolean copy) {}
