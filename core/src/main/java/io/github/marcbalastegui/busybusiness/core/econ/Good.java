package io.github.marcbalastegui.busybusiness.core.econ;

/**
 * Something that can be bought and sold, identified by its item id (for example "minecraft:bread").
 *
 * @param id        item id
 * @param sector    the licence sector it belongs to (food, tools, materials...)
 * @param baseValue base price in cents before the village market adjusts it
 */
public record Good(String id, String sector, long baseValue) {
    public Good {
        if (baseValue <= 0) throw new IllegalArgumentException("baseValue must be positive: " + id);
    }
}
