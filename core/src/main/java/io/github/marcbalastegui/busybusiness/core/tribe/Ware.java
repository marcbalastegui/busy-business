package io.github.marcbalastegui.busybusiness.core.tribe;

import io.github.marcbalastegui.busybusiness.core.econ.DefaultCatalog;
import io.github.marcbalastegui.busybusiness.core.econ.Money;

import java.util.List;

/**
 * Something the tribe has and gives in exchange. What they have (cocoa, feathers, melon, dyes and remedies) is in the
 * design; WHICH DYES AND WHICH REMEDY, AND THE FIGURES, ARE PROPOSALS.
 *
 * @param good  item id
 * @param worth what it is worth outside, in cents: only to compare one thing with another, nobody pays it here
 * @param aWeek units they gather or make in a week
 */
public record Ware(String good, long worth, int aWeek) {
    public Ware {
        if (worth <= 0 || aWeek <= 0) throw new IllegalArgumentException(good);
    }

    public static List<Ware> defaults() {
        return List.of(
                new Ware(DefaultCatalog.COCOA, Money.emeralds(0.4), 14),
                new Ware(DefaultCatalog.FEATHER, Money.emeralds(0.2), 14),
                new Ware(DefaultCatalog.MELON, Money.emeralds(0.15), 20),
                new Ware(DefaultCatalog.RED_DYE, Money.emeralds(0.4), 6),
                new Ware(DefaultCatalog.BLUE_DYE, Money.emeralds(0.4), 6),
                new Ware(DefaultCatalog.OINTMENT, Money.emeralds(0.7), 4));
    }
}
