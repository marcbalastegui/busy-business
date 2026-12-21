package io.github.marcbalastegui.busybusiness.core.bank;

/**
 * Something pledged for a mortgage. For now just an id and a value; when land exists in the core,
 * land plots will be the collateral.
 *
 * @param id    stable id (for example the land plot id)
 * @param value value in cents
 */
public record Collateral(String id, long value) {
    public Collateral {
        if (value <= 0) throw new IllegalArgumentException("collateral value must be positive");
    }
}
