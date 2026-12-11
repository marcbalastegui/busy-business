package io.github.marcbalastegui.busybusiness.core.econ;

/**
 * Something a villager of a given profession uses up over time.
 *
 * @param goodId          what they need
 * @param unitsPerDay     how much they use per game day (a hoe lasting 20 days is 0.05)
 * @param stockDays       how many days of it they like to keep at home
 * @param priority        higher is bought first when money is short
 */
public record Need(String goodId, double unitsPerDay, int stockDays, int priority) {
    public Need {
        if (unitsPerDay <= 0) throw new IllegalArgumentException("unitsPerDay must be positive");
        if (stockDays < 1) throw new IllegalArgumentException("stockDays must be at least 1");
    }

    /** How much they want to keep at home. */
    public double targetStock() {
        return unitsPerDay * stockDays;
    }
}
