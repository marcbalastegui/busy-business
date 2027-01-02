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

    public static final String PROPRIETOR = "busybusiness:proprietor";
    public static final List<String> SERVANTS = List.of("busybusiness:butler", "busybusiness:cook", "busybusiness:gardener");
    public static final String FOOD = "food";
    public static final String TOOLS = "tools";
    public static final String MATERIALS = "materials";
    /** What heals (Marc, 27 Dec: the player sells it too). */
    public static final String REMEDIES = "remedies";
    public static final String BANDAGE = "busybusiness:bandage", SYRUP = "busybusiness:syrup", OINTMENT = "busybusiness:ointment";
    /** A bundle of herbs, what remedies are made of. */
    public static final String HERBS = "busybusiness:herbs";
    public static final String UMBRELLA = "busybusiness:umbrella";
    /** The umbrella of the desert: for the sand (Marc, 27 Dec). */
    public static final String SCARF = "busybusiness:scarf";

    /** What the fisheries of the coast bring in (Marc, 31 Dec): fresh, for whoever is near, and salted, which travels. */
    public static final String FRESH_FISH = "minecraft:cod", SALT_FISH = "busybusiness:salt_cod";
    /** The licence to buy at the fisheries themselves. It goes like that of any sector, and no good is of it. */
    public static final String FISHERY = "fishery";

    /** What the tribe gives in its barter: nobody else has it. */
    public static final String COCOA = "minecraft:cocoa_beans", FEATHER = "minecraft:feather", MELON = "minecraft:melon_slice",
            RED_DYE = "minecraft:red_dye", BLUE_DYE = "minecraft:blue_dye";

    public static boolean isFish(String good) { return good.equals(FRESH_FISH) || good.equals(SALT_FISH); }

    public static Catalog create() {
        Catalog c = new Catalog()
                .addGood(new Good("minecraft:bread", FOOD, Money.emeralds(0.5), 4, 1)) // goes bad after 4 days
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
                .addGood(new Good("minecraft:glass_bottle", MATERIALS, Money.emeralds(0.2)))
                // From the producer companies (DESIGN.md 5, provisional figures). Half a meal each.
                .addGood(new Good("minecraft:carrot", FOOD, Money.emeralds(0.25), 8, 0.5))
                .addGood(new Good("minecraft:potato", FOOD, Money.emeralds(0.25), 8, 0.5))
                .addGood(new Good("minecraft:wheat", MATERIALS, Money.emeralds(0.1)))
                .addGood(new Good("minecraft:cobblestone", MATERIALS, Money.emeralds(0.05)))
                // From the cattle estates (DESIGN.md 6, "Entre aldeas"; provisional figures): a meal, and it keeps 3 days.
                .addGood(new Good("minecraft:beef", FOOD, Money.emeralds(0.6), 3, 1))
                // For the storms (Marc, 25 Dec; a provisional figure). The neighbours' stores do not carry it.
                .addGood(new Good(UMBRELLA, TOOLS, Money.emeralds(2)))
                .addGood(new Good(SCARF, TOOLS, Money.emeralds(1.5)))
                // For the hospital and for the homes (Marc, 27 Dec; provisional figures). The neighbours' stores do not carry them.
                .addGood(new Good(BANDAGE, REMEDIES, Money.emeralds(0.4)))
                .addGood(new Good(SYRUP, REMEDIES, Money.emeralds(0.9)))
                .addGood(new Good(OINTMENT, REMEDIES, Money.emeralds(0.7)))
                .addGood(new Good(HERBS, MATERIALS, Money.emeralds(0.2)))
                .addGood(new Good("minecraft:honey_bottle", MATERIALS, Money.emeralds(0.5)))
                .addGood(new Good("minecraft:white_wool", MATERIALS, Money.emeralds(0.4)))
                // From the tribe (provisional figures). The melon is a treat, not a meal.
                .addGood(new Good(COCOA, FOOD, Money.emeralds(0.4)))
                .addGood(new Good(MELON, FOOD, Money.emeralds(0.15), 8))
                .addGood(new Good(FEATHER, MATERIALS, Money.emeralds(0.2)))
                .addGood(new Good(RED_DYE, MATERIALS, Money.emeralds(0.4)))
                .addGood(new Good(BLUE_DYE, MATERIALS, Money.emeralds(0.4)))
                // From the fisheries (provisional figures): a meal each.
                .addGood(new Good(FRESH_FISH, FOOD, Money.emeralds(0.4), 2, 1))
                .addGood(new Good(SALT_FISH, FOOD, Money.emeralds(0.6), 20, 1));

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
        c.addProfession(new Profession("minecraft:librarian", Money.emeralds(2.0), List.of(
                eat,
                new Need("minecraft:paper", 2.0, 5, 60),
                new Need("minecraft:ink_sac", 0.5, 6, 55))));
        // The other vanilla trades: their needs echo what they buy in vanilla trading.
        c.addProfession(new Profession("minecraft:butcher", Money.emeralds(1.2), List.of(
                eat,
                new Need("minecraft:coal", 2.0, 4, 60))));
        c.addProfession(new Profession("minecraft:cartographer", Money.emeralds(2.0), List.of(
                eat,
                new Need("minecraft:paper", 3.0, 5, 60),
                new Need("minecraft:ink_sac", 0.5, 6, 55))));
        c.addProfession(new Profession("minecraft:cleric", Money.emeralds(2.0), List.of(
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
        // The old man of the kiosk (DESIGN.md 5), the same. What players pay him stays outside the economy.
        c.addProfession(new Profession("busybusiness:peddler", Money.emeralds(0.6), List.of(eat)));
        c.addProfession(new Profession("minecraft:nitwit", Money.emeralds(0.6), List.of(eat)));
        // Villagers without a trade yet (vanilla "none"): odd jobs, like the nitwit. Both can be hired.
        c.addProfession(new Profession("minecraft:none", Money.emeralds(0.6), List.of(eat)));

        // Workers of the producer companies: they earn like a jobless villager, and share what the company sells.
        for (String worker : new String[]{"farm_hand", "baker", "quarryman", "foundry_hand"}) {
            c.addProfession(new Profession("busybusiness:" + worker, Money.emeralds(0.6), List.of(eat)));
        }

        // The people of the hospital: the treasury pays them a wage on top.
        for (String healer : new String[]{"doctor", "nurse", "apothecary"}) {
            c.addProfession(new Profession("busybusiness:" + healer, Money.emeralds(0.6), List.of(eat)));
        }

        // Who lives in a rich village off what they own (Marc, 2 Jan): rents, and no trade.
        c.addProfession(new Profession(PROPRIETOR, Money.emeralds(3), List.of(eat)));
        // And those who serve them: few, and with their keep.
        for (String servant : SERVANTS) c.addProfession(new Profession(servant, Money.emeralds(1), List.of(eat)));
        // The teacher, the same.
        c.addProfession(new Profession("busybusiness:teacher", Money.emeralds(0.6), List.of(eat)));

        // What they treat themselves to when a shop has it (a proposal). Feathers and dyes echo vanilla trading:
        // arrows, quills and wool. Cocoa and melon, everybody.
        c.addTreat(new Treat(List.of(), new Need(COCOA, 0.15, 10, 10)));
        c.addTreat(new Treat(List.of(), new Need(MELON, 0.25, 8, 9)));
        c.addTreat(new Treat(List.of("minecraft:fletcher"), new Need(FEATHER, 1, 5, 12)));
        c.addTreat(new Treat(List.of("minecraft:librarian", "minecraft:cartographer"), new Need(FEATHER, 0.5, 6, 12)));
        c.addTreat(new Treat(List.of("minecraft:shepherd"), new Need(RED_DYE, 0.5, 6, 12)));
        c.addTreat(new Treat(List.of("minecraft:shepherd"), new Need(BLUE_DYE, 0.5, 6, 11)));

        // What villagers can supply to businesses (DESIGN.md 4.8). Paper, ink, string, flint, clay and bottles
        // have no producer in the village yet; coal and iron only come from a quarry.
        c.addProduction(new Production("minecraft:farmer", "minecraft:bread", 8));
        c.addProduction(new Production("minecraft:farmer", "minecraft:wheat_seeds", 6));
        c.addProduction(new Production("minecraft:toolsmith", "minecraft:iron_hoe", 0.5));
        c.addProduction(new Production("minecraft:toolsmith", "minecraft:shears", 0.5));
        // Hides from the butcher's work: the leatherworker's raw material, bought through your company.
        c.addProduction(new Production("minecraft:butcher", "minecraft:leather", 2));
        // Waxed cloth on a frame, to order: who sells them in the village is the player.
        c.addProduction(new Production("minecraft:leatherworker", UMBRELLA, 1));
        c.addProduction(new Production("minecraft:shepherd", SCARF, 1));
        // Remedies, and what they are made of, to order too: so that the player can leave it all to others.
        c.addProduction(new Production("minecraft:shepherd", BANDAGE, 2));
        c.addProduction(new Production("minecraft:shepherd", "minecraft:white_wool", 2));
        c.addProduction(new Production("minecraft:cleric", SYRUP, 1));
        c.addProduction(new Production("minecraft:cleric", OINTMENT, 1));
        c.addProduction(new Production("minecraft:farmer", HERBS, 3));
        c.addProduction(new Production("minecraft:farmer", "minecraft:honey_bottle", 1));

        // The producer companies (DESIGN.md 5). Lots are sized so that every discount can be reached.
        c.addProducerType(new ProducerType("farm", "busybusiness:farm_hand", List.of(
                new ProducerType.Output("minecraft:wheat", 16, 16),
                new ProducerType.Output("minecraft:carrot", 6, 8),
                new ProducerType.Output("minecraft:potato", 6, 8)), null));
        c.addProducerType(new ProducerType("bakery", "busybusiness:baker", List.of(
                new ProducerType.Output("minecraft:bread", 10, 8)),
                new ProducerType.Input("minecraft:wheat", 3)));
        c.addProducerType(new ProducerType("quarry", "busybusiness:quarryman", List.of(
                new ProducerType.Output("minecraft:cobblestone", 32, 64),
                new ProducerType.Output("minecraft:coal", 4, 4),
                new ProducerType.Output("minecraft:iron_ingot", 1, 1)), null));
        c.addProducerType(new ProducerType("forge", "busybusiness:foundry_hand", List.of(
                new ProducerType.Output("minecraft:iron_hoe", 0.5, 1),
                new ProducerType.Output("minecraft:shears", 0.5, 1)), null));
        return c;
    }
}
