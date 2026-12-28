package io.github.marcbalastegui.busybusiness.core.rich;

import io.github.marcbalastegui.busybusiness.core.econ.Money;

import java.util.List;

/**
 * Something fine that the rich village buys and nobody makes there. ALL OF THEM, AND THEIR FIGURES, ARE PROPOSALS.
 *
 * @param shop    the big shop that sells it: there is no market in the rich village (Marc, 28 Dec)
 * @param good    item id
 * @param value   in cents, before the premium
 * @param aWeek   units the village enjoys in a week: past that they grow tired of it
 */
public record Luxury(Shop shop, String good, long value, int aWeek) {
    /** The big shops of the avenue. */
    public enum Shop { PASTRY, BOOKSHOP, GALLERY, DRAPER }

    public Luxury {
        if (value <= 0 || aWeek <= 0) throw new IllegalArgumentException(good);
    }

    public static List<Luxury> defaults() {
        return List.of(
                new Luxury(Shop.PASTRY, "minecraft:cake", Money.emeralds(2.5), 8),
                new Luxury(Shop.BOOKSHOP, "minecraft:book", Money.emeralds(1.2), 12),
                new Luxury(Shop.GALLERY, "minecraft:painting", Money.emeralds(3), 5),
                new Luxury(Shop.BOOKSHOP, "minecraft:candle", Money.emeralds(0.5), 24),
                new Luxury(Shop.DRAPER, "minecraft:red_carpet", Money.emeralds(0.8), 16),
                new Luxury(Shop.GALLERY, "minecraft:clock", Money.emeralds(6), 3));
    }
}
