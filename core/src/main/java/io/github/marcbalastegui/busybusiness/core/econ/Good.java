package io.github.marcbalastegui.busybusiness.core.econ;

/**
 * Something that can be bought and sold, identified by its item id (for example "minecraft:bread").
 *
 * @param id            item id
 * @param sector        the licence sector it belongs to (food, tools, materials...)
 * @param baseValue     base price in cents before the village market adjusts it
 * @param shelfLifeDays days it keeps in a shop's storeroom before going bad; 0 means it never does
 * @param meals         how many meals one unit is worth (bread 1, a carrot 0.5); 0 if it is not food
 */
public record Good(String id, String sector, long baseValue, int shelfLifeDays, double meals) {
    public Good {
        if (baseValue <= 0) throw new IllegalArgumentException("baseValue must be positive: " + id);
        if (shelfLifeDays < 0) throw new IllegalArgumentException("shelfLifeDays must not be negative: " + id);
        if (meals < 0) throw new IllegalArgumentException("meals must not be negative: " + id);
    }

    /** Something that is not eaten. */
    public Good(String id, String sector, long baseValue, int shelfLifeDays) {
        this(id, sector, baseValue, shelfLifeDays, 0);
    }

    /** A good that never goes bad. */
    public Good(String id, String sector, long baseValue) {
        this(id, sector, baseValue, 0, 0);
    }

    public boolean perishable() { return shelfLifeDays > 0; }
}
