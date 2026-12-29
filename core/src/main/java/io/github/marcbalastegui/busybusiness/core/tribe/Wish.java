package io.github.marcbalastegui.busybusiness.core.tribe;

import io.github.marcbalastegui.busybusiness.core.econ.Money;

import java.util.List;

/**
 * Something the tribe wants from outside. What they want (iron, cloth, bread and salt) is in the design; THE FIGURES ARE PROPOSALS.
 *
 * @param good  item id
 * @param worth what it is worth outside, in cents: only to compare one thing with another, nobody pays it here
 * @param aWeek units they use in a week: past that they grow tired of it
 */
public record Wish(String good, long worth, int aWeek) {
    /** There is no salt in the game yet: a name kept for it. */
    public static final String SALT = "busybusiness:salt";

    public Wish {
        if (worth <= 0 || aWeek <= 0) throw new IllegalArgumentException(good);
    }

    public static List<Wish> defaults() {
        return List.of(
                new Wish("minecraft:iron_ingot", Money.emeralds(1), 5),
                new Wish("minecraft:white_wool", Money.emeralds(0.4), 12),
                new Wish("minecraft:bread", Money.emeralds(0.5), 10),
                new Wish(SALT, Money.emeralds(0.3), 14));
    }
}
