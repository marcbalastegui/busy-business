package io.github.marcbalastegui.busybusiness.core.econ;

import io.github.marcbalastegui.busybusiness.core.sim.TradesScenario;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertTrue;

/** Every vanilla trade is known to the economy (DESIGN.md 4.1, trades added on 12 Dec). */
class TradesTest {
    private final Catalog catalog = DefaultCatalog.create();

    @Test
    void everyVanillaTradeHasItsNeedsAndAllOfThemEat() {
        List<String> vanilla = List.of("armorer", "butcher", "cartographer", "cleric", "farmer", "fisherman",
                "fletcher", "leatherworker", "librarian", "mason", "shepherd", "toolsmith", "weaponsmith", "nitwit",
                "none");
        for (String t : vanilla) {
            Profession p = catalog.profession("minecraft:" + t).orElseThrow(() -> new AssertionError(t));
            assertTrue(p.needs().stream().anyMatch(n -> n.goodId().equals("minecraft:bread")), t + " eats");
            for (Need n : p.needs()) catalog.good(n.goodId()); // every need is a known good
        }
    }

    @Test
    void theButcherSuppliesTheLeatherworker() {
        assertTrue(catalog.production("minecraft:butcher", "minecraft:leather") > 0);
        assertTrue(catalog.profession("minecraft:leatherworker").orElseThrow().needs().stream()
                .anyMatch(n -> n.goodId().equals("minecraft:leather")));
    }

    @Test
    void inAMinecraftVillageAMaterialsShopPaysAndPursesHold() {
        var r = new TradesScenario("t").materials(1.0).run(catalog, Tuning.defaults());
        assertTrue(r.materialsProfit() > 0, "a materials shop should make money");
        assertTrue(r.materialsByGood().getOrDefault("minecraft:coal", 0) > 0);
        assertTrue(r.purseLast() >= r.purseDay1() / 2 && r.purseLast() < 20_00,
                "purses should neither collapse nor run away: " + r.purseLast());
        assertTrue(r.hungryLast() == 0);
    }
}
