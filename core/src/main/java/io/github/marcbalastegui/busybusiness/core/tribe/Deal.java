package io.github.marcbalastegui.busybusiness.core.tribe;

/**
 * What they would give for what is offered: so many of theirs for so many of the player's.
 *
 * @param good  what the player offers, and {@code takes} how many of them the tribe keeps: no more than it needs for this
 * @param ware  what the tribe gives, and {@code gives} how many
 */
public record Deal(String good, int takes, String ware, int gives) {
    public Deal {
        if (takes < 1 || gives < 1) throw new IllegalArgumentException(takes + " " + good + " for " + gives + " " + ware);
    }
}
