package io.github.marcbalastegui.busybusiness.core.sim;

import io.github.marcbalastegui.busybusiness.core.econ.Catalog;
import io.github.marcbalastegui.busybusiness.core.econ.DefaultCatalog;
import io.github.marcbalastegui.busybusiness.core.econ.Tuning;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** What producer companies do to a big village over 120 days (DESIGN.md 5). */
class ProducerScenarioTest {
    private static final String BREAD = "minecraft:bread";
    private final Catalog catalog = DefaultCatalog.create();

    private ProducerScenario.Result run(ProducerScenario s) {
        return s.run(catalog, Tuning.defaults());
    }

    @Test
    void buyingFromTheBakeryMovesTheMoneyFromTheFarmersToItsWorkers() {
        var loose = run(new ProducerScenario("farmers").fromVillagers(BREAD, 18).breakdownChance(0).fixedPrices());
        var oven = run(new ProducerScenario("oven").fromCompany(BREAD, 18).breakdownChance(0).fixedPrices());
        assertTrue(oven.purses().get("minecraft:farmer") < loose.purses().get("minecraft:farmer"));
        assertTrue(oven.purses().get("busybusiness:baker") > loose.purses().get("busybusiness:baker"));
        assertTrue(oven.purses().get("busybusiness:farm_hand") > loose.purses().get("busybusiness:farm_hand"),
                "the farm sells its wheat");
        assertTrue(oven.bills() / (double) oven.sold().get(BREAD) < loose.bills() / (double) loose.sold().get(BREAD),
                "and each loaf comes cheaper");
        assertTrue(oven.hungry() < 0.5);
    }

    @Test
    void withFixedPricesBreakdownsDoNotMakeTheShopRicher() {
        long calm = 0, rough = 0;
        for (long seed = 0; seed < 5; seed++) {
            calm += run(new ProducerScenario("c").fromCompany(BREAD, 18).breakdownChance(0).fixedPrices().seed(seed))
                    .profit();
            rough += run(new ProducerScenario("r").fromCompany(BREAD, 18).breakdownChance(0.05).fixedPrices()
                    .seed(seed)).profit();
        }
        assertTrue(rough < calm, rough + " < " + calm);
    }

    @Test
    void theSameSeedGivesTheSameResult() {
        assertEquals(run(new ProducerScenario("a").fromCompany(BREAD, 9).fromCompany("minecraft:carrot", 9)),
                run(new ProducerScenario("a").fromCompany(BREAD, 9).fromCompany("minecraft:carrot", 9)));
    }
}
