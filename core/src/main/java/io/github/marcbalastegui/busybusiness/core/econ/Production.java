package io.github.marcbalastegui.busybusiness.core.econ;

/**
 * What a villager of a profession can sell to businesses as a supplier (DESIGN.md 4.8).
 *
 * @param professionId profession (for example "minecraft:farmer")
 * @param goodId       what they produce
 * @param unitsPerDay  how much one villager can supply per game day
 */
public record Production(String professionId, String goodId, double unitsPerDay) {
    public Production {
        if (unitsPerDay <= 0) throw new IllegalArgumentException("unitsPerDay must be positive");
    }
}
