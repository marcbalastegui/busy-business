package io.github.marcbalastegui.busybusiness.core.sim;

import io.github.marcbalastegui.busybusiness.core.bank.Bank;
import io.github.marcbalastegui.busybusiness.core.bank.BankTuning;
import io.github.marcbalastegui.busybusiness.core.bank.DefaulterRegistry;
import io.github.marcbalastegui.busybusiness.core.bank.Location;
import io.github.marcbalastegui.busybusiness.core.econ.Catalog;
import io.github.marcbalastegui.busybusiness.core.econ.DefaultCatalog;
import io.github.marcbalastegui.busybusiness.core.econ.Money;
import io.github.marcbalastegui.busybusiness.core.econ.Tuning;
import io.github.marcbalastegui.busybusiness.core.producer.ProducerCompany;
import io.github.marcbalastegui.busybusiness.core.producer.ProducerTuning;
import io.github.marcbalastegui.busybusiness.core.producer.Producers;
import io.github.marcbalastegui.busybusiness.core.shop.Shop;
import io.github.marcbalastegui.busybusiness.core.shop.ShopDayLedger;
import io.github.marcbalastegui.busybusiness.core.supply.SupplyContract;
import io.github.marcbalastegui.busybusiness.core.supply.SupplyNotice;
import io.github.marcbalastegui.busybusiness.core.supply.SupplyTuning;
import io.github.marcbalastegui.busybusiness.core.supply.Suppliers;
import io.github.marcbalastegui.busybusiness.core.village.Village;
import io.github.marcbalastegui.busybusiness.core.village.Villager;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Random;
import java.util.TreeMap;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * A big village (28 villagers) with the four producer companies (DESIGN.md 5) and one shop that buys from them or
 * from single villagers. No rent, loans or wages: it compares where the goods come from, not the whole business.
 */
public final class ProducerScenario {
    /**
     * @param sold      units sold, by good
     * @param takings   the shop's sales
     * @param bills     what the suppliers billed (paid or not yet)
     * @param spoiled   units that went bad
     * @param missed    units the suppliers failed to deliver
     * @param breakdownDays contract-days stopped by a breakdown
     * @param hungry    average hungry villagers a day
     * @param purses    average purse by trade at the end, in cents
     * @param works     what the town hall spent on works, and how much of it on stone
     */
    public record Result(String name, int days, Map<String, Integer> sold, long takings, long bills, int spoiled,
                         int missed, int breakdownDays, double hungry, Map<String, Long> purses, long works,
                         long stone, long averagePurse) {
        public long profit() { return takings - bills; }
    }

    private final String name;
    private final Map<String, Double> fromCompanies = new LinkedHashMap<>();
    private final Map<String, Double> fromVillagers = new LinkedHashMap<>();
    private boolean companies = true;
    private double breakdownChance = ProducerTuning.defaults().breakdownChance();
    private double priceFactor = 1;
    private boolean followsLonja = true;
    private int days = 120;
    private long seed = 42;

    public ProducerScenario(String name) { this.name = name; }
    /** The village has no producer companies. */
    public ProducerScenario withoutCompanies() { companies = false; return this; }
    public ProducerScenario fromCompany(String good, double daily) { fromCompanies.put(good, daily); return this; }
    public ProducerScenario fromVillagers(String good, double daily) { fromVillagers.put(good, daily); return this; }
    public ProducerScenario breakdownChance(double chance) { breakdownChance = chance; return this; }
    public ProducerScenario priceFactor(double factor) { priceFactor = factor; return this; }
    /** The price board is never touched: without it, the shop raises its prices when the lonja goes up. */
    public ProducerScenario fixedPrices() { followsLonja = false; return this; }
    public ProducerScenario days(int days) { this.days = days; return this; }
    public ProducerScenario seed(long seed) { this.seed = seed; return this; }

    /** 12 villagers with a trade and 16 without: enough to fill the four companies. */
    public static Map<String, Integer> bigVillage() {
        Map<String, Integer> m = new LinkedHashMap<>();
        m.put("minecraft:farmer", 3);
        for (String t : new String[]{"librarian", "cleric", "fisherman", "butcher", "mason", "toolsmith",
                "weaponsmith", "armorer", "shepherd"}) {
            m.put("minecraft:" + t, 1);
        }
        m.put(Village.JOBLESS, 16);
        return m;
    }

    public Result run(Catalog catalog, Tuning tuning) {
        Random random = new Random(seed);
        Village village = Scenario.buildVillage(catalog, tuning, random, bigVillage());
        UUID owner = new UUID(1, 1);
        DefaulterRegistry registry = new DefaulterRegistry(BankTuning.defaults().registerBlocksPerDay());
        Bank bank = new Bank(new UUID(9, 9), "Banco", new Location(0, 0), BankTuning.defaults(), registry);
        bank.openAccount(owner);
        bank.deposit(owner, 0, Money.emeralds(100));
        Suppliers suppliers = new Suppliers(village, catalog, bank, registry, new Location(0, 0),
                SupplyTuning.defaults());
        ProducerTuning d = ProducerTuning.defaults();
        Producers producers = new Producers(village, catalog, new ProducerTuning(d.minWorkers(), d.maxWorkers(),
                d.bigVillage(), d.reliability(), breakdownChance, d.breakdownNotice(), d.breakdownDays(),
                d.outsideInput(), d.discounts(), d.minWeeklyLots(), d.commissionFactor(), d.closeAfterEmptyDays(), d.foundingWait()));
        suppliers.setProducers(producers);
        if (companies) {
            for (var type : catalog.producerTypes()) producers.found(type.id(), 0, random);
        }

        Shop shop = new Shop("Tienda", DefaultCatalog.FOOD);
        shop.setSectors(java.util.Set.of(DefaultCatalog.FOOD, DefaultCatalog.MATERIALS, DefaultCatalog.TOOLS));
        village.addShop(shop);
        int weeks = days / 7 + 1;
        fromCompanies.forEach((good, daily) -> {
            ProducerCompany c = producers.companies().stream().filter(p -> p.type().output(good).isPresent())
                    .findFirst().orElseThrow();
            suppliers.sign(owner, shop, c.id(), good, daily, weeks, 0);
            shop.setPrice(good, Math.round(catalog.good(good).baseValue() * priceFactor));
        });
        fromVillagers.forEach((good, daily) -> {
            double left = daily;
            for (UUID v : suppliers.producersOf(good)) {
                double units = Math.min(left, suppliers.freeCapacity(v, good));
                if (units < Suppliers.MIN_DAILY_UNITS) break;
                suppliers.sign(owner, shop, v, good, units, weeks, 0);
                left -= units;
            }
            shop.setPrice(good, Math.round(catalog.good(good).baseValue() * priceFactor));
        });

        Map<String, Integer> sold = new TreeMap<>();
        long takings = 0, bills = 0;
        int spoiled = 0, breakdownDays = 0;
        long hungry = 0, averagePurse = 0;
        for (int day = 1; day <= days; day++) {
            bank.startDay(day);
            // The player follows the lonja, as the price board invites to, and never goes below the base value.
            for (String good : java.util.List.copyOf(shop.prices().keySet())) {
                if (!followsLonja) break;
                long fair = Math.max(village.lonja().price(good), catalog.good(good).baseValue());
                shop.setPrice(good, Math.round(fair * priceFactor));
            }
            for (SupplyNotice n : suppliers.morning(day, random)) {
                if (n.kind() == SupplyNotice.Kind.BILLED) bills += n.amount();
                if (n.kind() == SupplyNotice.Kind.BREAKDOWN) breakdownDays += (int) n.amount();
            }
            var report = village.simulateDay(random);
            hungry += report.hungry();
            averagePurse = report.averagePurse();
            ShopDayLedger page = shop.closeDay();
            page.unitsSold().forEach((good, n) -> sold.merge(good, n, Integer::sum));
            spoiled += page.spoiled().values().stream().mapToInt(Integer::intValue).sum();
            takings += page.totalRevenue();
            long till = shop.emptyTill();
            if (till > 0) bank.deposit(owner, day, till);
        }
        // What was delivered since the last bill is owed too.
        bills += suppliers.contracts().stream().mapToLong(SupplyContract::owedSoFar).sum();
        int missed = (int) Math.round(suppliers.contracts().stream().mapToDouble(SupplyContract::missed).sum());
        Map<String, Long> purses = village.villagers().stream().collect(Collectors.groupingBy(
                v -> v.profession().id(), TreeMap::new,
                Collectors.collectingAndThen(Collectors.averagingLong(Villager::purse), Math::round)));
        return new Result(name, days, sold, takings, bills, spoiled, missed, breakdownDays, hungry / (double) days,
                purses, village.publicWorksSpent(), producers.worksSales(), averagePurse);
    }
}
