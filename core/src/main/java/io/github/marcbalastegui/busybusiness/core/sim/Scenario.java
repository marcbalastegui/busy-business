package io.github.marcbalastegui.busybusiness.core.sim;

import io.github.marcbalastegui.busybusiness.core.econ.Catalog;
import io.github.marcbalastegui.busybusiness.core.econ.Money;
import io.github.marcbalastegui.busybusiness.core.econ.Tuning;
import io.github.marcbalastegui.busybusiness.core.shop.Shop;
import io.github.marcbalastegui.busybusiness.core.shop.ShopDayLedger;
import io.github.marcbalastegui.busybusiness.core.village.Village;
import io.github.marcbalastegui.busybusiness.core.village.VillageDayReport;
import io.github.marcbalastegui.busybusiness.core.village.Villager;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import java.util.function.IntPredicate;

/**
 * One simulated situation: a village with one bread shop run by a bot player.
 * The shop gets a daily delivery and keeps a fixed price.
 */
public final class Scenario {
    public record DayResult(int day, int sold, long revenue, long cost, int stockLeft, long lonjaPrice,
                            long averagePurse, int hungry, int missedOutOfStock, int missedTooExpensive) {}

    public record Result(String name, List<DayResult> days) {
        public int totalSold() { return days.stream().mapToInt(DayResult::sold).sum(); }
        public long totalRevenue() { return days.stream().mapToLong(DayResult::revenue).sum(); }
        public long totalCost() { return days.stream().mapToLong(DayResult::cost).sum(); }
        public long profit() { return totalRevenue() - totalCost(); }
        public DayResult last() { return days.get(days.size() - 1); }
    }

    public static final String BREAD = Village.FOOD;

    private final String name;
    private int days = 30;
    private long seed = 42;
    private Map<String, Integer> population = Map.of(
            "minecraft:farmer", 5, "minecraft:toolsmith", 2, "minecraft:armorer", 1,
            "minecraft:shepherd", 2, "minecraft:librarian", 2, "minecraft:nitwit", 4);
    private boolean hasShop = true;
    private int dailyDelivery = 20;
    private double priceFactor = 1.0;      // shop price = bread base value * this
    private double costFactor = 0.6;       // supplier cost = bread base value * this
    private IntPredicate closedOnDay = d -> false;

    public Scenario(String name) { this.name = name; }

    public Scenario days(int days) { this.days = days; return this; }
    public Scenario seed(long seed) { this.seed = seed; return this; }
    public Scenario population(Map<String, Integer> population) { this.population = population; return this; }
    public Scenario noShop() { this.hasShop = false; return this; }
    public Scenario dailyDelivery(int units) { this.dailyDelivery = units; return this; }
    public Scenario priceFactor(double factor) { this.priceFactor = factor; return this; }
    public Scenario costFactor(double factor) { this.costFactor = factor; return this; }
    public Scenario closedOnDay(IntPredicate closed) { this.closedOnDay = closed; return this; }

    public Result run(Catalog catalog, Tuning tuning) {
        Random random = new Random(seed);
        Village village = new Village("Aldea de prueba", catalog, tuning);
        population.forEach((professionId, count) -> {
            var profession = catalog.profession(professionId)
                    .orElseThrow(() -> new IllegalArgumentException("Unknown profession " + professionId));
            for (int i = 0; i < count; i++) {
                village.addVillager(new Villager(new UUID(random.nextLong(), random.nextLong()),
                        profession, Money.emeralds(5), random));
            }
        });

        long base = catalog.good(BREAD).baseValue();
        Shop shop = new Shop("Panadería de prueba", "food");
        if (hasShop) {
            shop.setPrice(BREAD, Math.max(1, Math.round(base * priceFactor)));
            village.addShop(shop);
        }

        List<DayResult> results = new ArrayList<>();
        for (int d = 1; d <= days; d++) {
            long cost = 0;
            if (hasShop) {
                shop.setClosedForHolidays(closedOnDay.test(d));
                if (!shop.isClosedForHolidays()) {
                    shop.stock(BREAD, dailyDelivery);
                    cost = Math.round(dailyDelivery * base * costFactor);
                }
            }
            VillageDayReport report = village.simulateDay(random);
            ShopDayLedger page = shop.closeDay();
            results.add(new DayResult(d, page.totalUnitsSold(), page.totalRevenue(), cost, shop.stockOf(BREAD),
                    village.lonja().price(BREAD), report.averagePurse(), report.hungry(),
                    page.missedCount(BREAD, ShopDayLedger.Missed.OUT_OF_STOCK),
                    page.missedCount(BREAD, ShopDayLedger.Missed.TOO_EXPENSIVE)));
        }
        return new Result(name, results);
    }
}
