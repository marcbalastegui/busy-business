package io.github.marcbalastegui.busybusiness.core.econ;

import java.util.List;

/**
 * A starting catalogue so the simulator has something to run.
 * EVERY NUMBER HERE IS A PLACEHOLDER: the real values are not decided and will be balanced with the simulator.
 * Needs follow DESIGN.md 4.1: everybody eats; farmers need hoes and seeds; smiths need coal and iron;
 * shepherds need shears; librarians need paper and ink.
 */
public final class DefaultCatalog {
    private DefaultCatalog() {}

    public static final String FOOD = "food";
    public static final String TOOLS = "tools";
    public static final String MATERIALS = "materials";

    public static Catalog create() {
        Catalog c = new Catalog()
                .addGood(new Good("minecraft:bread", FOOD, Money.emeralds(0.5), 4)) // goes bad after 4 days
                .addGood(new Good("minecraft:wheat_seeds", MATERIALS, Money.emeralds(0.1)))
                .addGood(new Good("minecraft:iron_hoe", TOOLS, Money.emeralds(3)))
                .addGood(new Good("minecraft:shears", TOOLS, Money.emeralds(2.5)))
                .addGood(new Good("minecraft:coal", MATERIALS, Money.emeralds(0.25)))
                .addGood(new Good("minecraft:iron_ingot", MATERIALS, Money.emeralds(1)))
                .addGood(new Good("minecraft:paper", MATERIALS, Money.emeralds(0.2)))
                .addGood(new Good("minecraft:ink_sac", MATERIALS, Money.emeralds(0.3)))
                // For the remaining vanilla trades (approved by Marc on 12 Dec, provisional figures).
                .addGood(new Good("minecraft:string", MATERIALS, Money.emeralds(0.15)))
                .addGood(new Good("minecraft:flint", MATERIALS, Money.emeralds(0.1)))
                .addGood(new Good("minecraft:leather", MATERIALS, Money.emeralds(0.6)))
                .addGood(new Good("minecraft:clay_ball", MATERIALS, Money.emeralds(0.1)))
                .addGood(new Good("minecraft:glass_bottle", MATERIALS, Money.emeralds(0.2)));

        Need eat = new Need("minecraft:bread", 1.0, 3, 100);

        c.addProfession(new Profession("minecraft:farmer", Money.emeralds(1.2), List.of(
                eat,
                new Need("minecraft:iron_hoe", 0.05, 20, 60),
                new Need("minecraft:wheat_seeds", 2.0, 3, 50))));
        // Smiths: coal 2 and iron 0.5 a day (cut on 12 Dec: with 3 and 1 they spent more than they earned).
        c.addProfession(new Profession("minecraft:toolsmith", Money.emeralds(1.8), List.of(
                eat,
                new Need("minecraft:coal", 2.0, 4, 60),
                new Need("minecraft:iron_ingot", 0.5, 4, 55))));
        c.addProfession(new Profession("minecraft:armorer", Money.emeralds(1.8), List.of(
                eat,
                new Need("minecraft:coal", 2.0, 4, 60),
                new Need("minecraft:iron_ingot", 0.5, 4, 55))));
        c.addProfession(new Profession("minecraft:shepherd", Money.emeralds(1.0), List.of(
                eat,
                new Need("minecraft:shears", 0.04, 25, 60))));
        c.addProfession(new Profession("minecraft:librarian", Money.emeralds(1.5), List.of(
                eat,
                new Need("minecraft:paper", 2.0, 5, 60),
                new Need("minecraft:ink_sac", 0.5, 6, 55))));
        // The other vanilla trades: their needs echo what they buy in vanilla trading.
        c.addProfession(new Profession("minecraft:butcher", Money.emeralds(1.2), List.of(
                eat,
                new Need("minecraft:coal", 2.0, 4, 60))));
        c.addProfession(new Profession("minecraft:cartographer", Money.emeralds(1.5), List.of(
                eat,
                new Need("minecraft:paper", 3.0, 5, 60),
                new Need("minecraft:ink_sac", 0.5, 6, 55))));
        c.addProfession(new Profession("minecraft:cleric", Money.emeralds(1.5), List.of(
                eat,
                new Need("minecraft:paper", 1.0, 5, 55),
                new Need("minecraft:glass_bottle", 1.0, 5, 60))));
        c.addProfession(new Profession("minecraft:fisherman", Money.emeralds(1.2), List.of(
                eat,
                new Need("minecraft:string", 1.0, 5, 60),
                new Need("minecraft:coal", 1.0, 4, 55))));
        c.addProfession(new Profession("minecraft:fletcher", Money.emeralds(1.5), List.of(
                eat,
                new Need("minecraft:string", 1.0, 5, 60),
                new Need("minecraft:flint", 1.0, 5, 55))));
        c.addProfession(new Profession("minecraft:leatherworker", Money.emeralds(1.5), List.of(
                eat,
                new Need("minecraft:leather", 2.0, 4, 60))));
        c.addProfession(new Profession("minecraft:mason", Money.emeralds(1.5), List.of(
                eat,
                new Need("minecraft:clay_ball", 4.0, 4, 60),
                new Need("minecraft:coal", 1.0, 4, 55))));
        c.addProfession(new Profession("minecraft:weaponsmith", Money.emeralds(1.8), List.of(
                eat,
                new Need("minecraft:coal", 2.0, 4, 60),
                new Need("minecraft:iron_ingot", 0.5, 4, 55))));
        // The mod's own trade: the agency clerk (DESIGN.md 3). Earns like a jobless villager; the commissions
        // of the papers come on top (provisional).
        c.addProfession(new Profession("busybusiness:clerk", Money.emeralds(0.6), List.of(eat)));
        c.addProfession(new Profession("minecraft:nitwit", Money.emeralds(0.6), List.of(eat)));
        // Villagers without a trade yet (vanilla "none"): odd jobs, like the nitwit. Both can be hired.
        c.addProfession(new Profession("minecraft:none", Money.emeralds(0.6), List.of(eat)));

        // What villagers can supply to businesses (DESIGN.md 4.8). Coal, iron, paper, ink, string, flint,
        // clay and bottles have no producer in the village yet.
        c.addProduction(new Production("minecraft:farmer", "minecraft:bread", 8));
        c.addProduction(new Production("minecraft:farmer", "minecraft:wheat_seeds", 6));
        c.addProduction(new Production("minecraft:toolsmith", "minecraft:iron_hoe", 0.5));
        c.addProduction(new Production("minecraft:toolsmith", "minecraft:shears", 0.5));
        // Hides from the butcher's work: the leatherworker's raw material, bought through your company.
        c.addProduction(new Production("minecraft:butcher", "minecraft:leather", 2));
        return c;
    }
}
