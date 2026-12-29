package io.github.marcbalastegui.busybusiness.core.rich;

import io.github.marcbalastegui.busybusiness.core.econ.Money;

import java.util.List;

/**
 * Something that is in no shop, only at the auction. ALL OF THEM, AND THEIR FIGURES, ARE PROPOSALS.
 *
 * @param good  item id
 * @param value in cents, what it is worth to somebody who neither longs for it nor despises it
 */
public record Piece(String good, long value) {
    public Piece {
        if (value <= 0) throw new IllegalArgumentException(good);
    }

    public static List<Piece> defaults() {
        return List.of(
                new Piece("minecraft:goat_horn", Money.emeralds(8)),
                new Piece("minecraft:name_tag", Money.emeralds(10)),
                new Piece("minecraft:nautilus_shell", Money.emeralds(12)),
                new Piece("minecraft:saddle", Money.emeralds(12)),
                new Piece("minecraft:music_disc_cat", Money.emeralds(16)),
                new Piece("minecraft:music_disc_waltz", Money.emeralds(20)),
                new Piece("minecraft:sniffer_egg", Money.emeralds(26)),
                new Piece("minecraft:heart_of_the_sea", Money.emeralds(32)));
    }
}
