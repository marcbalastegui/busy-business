package io.github.marcbalastegui.busybusiness.core.sim;

import io.github.marcbalastegui.busybusiness.core.econ.Catalog;
import io.github.marcbalastegui.busybusiness.core.econ.DefaultCatalog;
import io.github.marcbalastegui.busybusiness.core.econ.Good;
import io.github.marcbalastegui.busybusiness.core.econ.Need;
import io.github.marcbalastegui.busybusiness.core.econ.Tuning;
import io.github.marcbalastegui.busybusiness.core.shop.Shop;
import io.github.marcbalastegui.busybusiness.core.shop.ShopDayLedger;
import io.github.marcbalastegui.busybusiness.core.village.Village;
import io.github.marcbalastegui.busybusiness.core.village.Villager;

import java.util.HashMap;
import java.util.Map;
import java.util.Random;

/**
 * A village like the ones Minecraft generates (a bit of every trade), with a bakery and, optionally, a
 * materials shop. Each morning both top their storeroom up to what the village needs in a day plus 20 %,
 * bought from outside at 60 % of the base value. Checks that the trades added on 12 Dec keep purses steady and
 * that a materials shop makes money.
 */
public final class TradesScenario {
    public record Result(String name, int breadSold, int materialsSold, long bakeryProfit, long materialsProfit,
                         long purseDay1, long purseDay30, long purseLast, int hungryLast, long treasury,
                         Map<String, Integer> materialsByGood) {}

    /** About what a Minecraft village of 12 adults holds. */
    public static Map<String, Integer> minecraftVillage() {
        Map<String, Integer> m = new HashMap<>();
        m.put("minecraft:farmer", 2);
        for (String t : new String[]{"librarian", "cleric", "fisherman", "butcher", "mason", "fletcher",
                "toolsmith", "weaponsmith", "cartographer", "nitwit"}) {
            m.put("minecraft:" + t, 1);
        }
        return m;
    }

    private final String name;
    private boolean materials;
    private double materialsPrice = 1.0;
    private int days = 60;

    public TradesScenario(String name) { this.name = name; }
    public TradesScenario materials(double priceFactor) { this.materials = true; this.materialsPrice = priceFactor; return this; }
    public TradesScenario days(int days) { this.days = days; return this; }

    public Result run(Catalog catalog, Tuning tuning) {
        Random random = new Random(42);
        Village village = Scenario.buildVillage(catalog, tuning, random, minecraftVillage());
        Shop bakery = new Shop("Panadería", DefaultCatalog.FOOD);
        bakery.setPrice(Village.FOOD, catalog.good(Village.FOOD).baseValue());
        village.addShop(bakery);
        Shop store = new Shop("Materiales", DefaultCatalog.MATERIALS);
        if (materials) {
            for (Good g : catalog.goods()) {
                if (g.sector().equals(DefaultCatalog.MATERIALS)) {
                    store.setPrice(g.id(), Math.max(1, Math.round(g.baseValue() * materialsPrice)));
                }
            }
            village.addShop(store);
        }
        Map<String, Integer> target = dailyTarget(catalog, village);

        int breadSold = 0, materialsSold = 0;
        long bakeryProfit = 0, materialsProfit = 0, purse1 = 0, purse30 = 0;
        Map<String, Integer> byGood = new java.util.TreeMap<>();
        for (int d = 1; d <= days; d++) {
            bakeryProfit -= topUp(catalog, bakery, Village.FOOD, target.getOrDefault(Village.FOOD, 0));
            if (materials) {
                for (String good : store.prices().keySet()) {
                    materialsProfit -= topUp(catalog, store, good, target.getOrDefault(good, 0));
                }
            }
            var report = village.simulateDay(random);
            ShopDayLedger b = bakery.closeDay();
            ShopDayLedger m = store.closeDay();
            breadSold += b.totalUnitsSold();
            bakeryProfit += b.totalRevenue();
            materialsSold += m.totalUnitsSold();
            materialsProfit += m.totalRevenue();
            m.unitsSold().forEach((g, n) -> byGood.merge(g, n, Integer::sum));
            if (d == 1) purse1 = report.averagePurse();
            if (d == 30) purse30 = report.averagePurse();
            if (d == days) {
                return new Result(name, breadSold, materialsSold, bakeryProfit, materialsProfit, purse1, purse30,
                        report.averagePurse(), report.hungry(), village.treasury(), byGood);
            }
        }
        throw new IllegalStateException("days must be at least 1");
    }

    /** What the village's customers use in a day, plus 20 %, rounded up. Producers feed themselves. */
    private static Map<String, Integer> dailyTarget(Catalog catalog, Village village) {
        Map<String, Double> use = new HashMap<>();
        for (Villager v : village.villagers()) {
            for (Need n : v.profession().needs()) {
                if (catalog.production(v.profession().id(), n.goodId()) > 0) continue;
                use.merge(n.goodId(), n.unitsPerDay(), Double::sum);
            }
        }
        Map<String, Integer> out = new HashMap<>();
        use.forEach((g, u) -> out.put(g, (int) Math.ceil(u * 1.2)));
        return out;
    }

    /** Buys what is missing to reach the target; returns what it cost. */
    private static long topUp(Catalog catalog, Shop shop, String good, int target) {
        int missing = Math.max(0, target - shop.stockOf(good));
        shop.stock(good, missing);
        return Math.round(missing * catalog.good(good).baseValue() * 0.6);
    }
}
