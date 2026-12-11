package io.github.marcbalastegui.busybusiness.core.econ;

/**
 * Something that can be bought and sold, identified by its item id (for example "minecraft:bread").
 *
 * @param id            item id
 * @param sector        the licence sector it belongs to (food, tools, materials...)
 * @param baseValue     base price in cents before the village market adjusts it
 * @param shelfLifeDays days it keeps in a shop's storeroom before going bad; 0 means it never does
 */
public record Good(String id, String sector, long baseValue, int shelfLifeDays) {
    public Good {
        if (baseValue <= 0) throw new IllegalArgumentException("baseValue must be positive: " + id);
        if (shelfLifeDays < 0) throw new IllegalArgumentException("shelfLifeDays must not be negative: " + id);
    }

    /** A good that never goes bad. */
    public Good(String id, String sector, long baseValue) {
        this(id, sector, baseValue, 0);
    }

    public boolean perishable() { return shelfLifeDays > 0; }
}
