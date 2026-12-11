package io.github.marcbalastegui.busybusiness.core.village;

import io.github.marcbalastegui.busybusiness.core.econ.Catalog;
import io.github.marcbalastegui.busybusiness.core.econ.Need;
import io.github.marcbalastegui.busybusiness.core.econ.Tuning;
import io.github.marcbalastegui.busybusiness.core.market.Lonja;
import io.github.marcbalastegui.busybusiness.core.shop.Shop;
import io.github.marcbalastegui.busybusiness.core.shop.ShopDayLedger;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.random.RandomGenerator;

/**
 * A village economy, simulated once per game day (DESIGN.md 4.1 to 4.3).
 * Order of a day: villagers earn, then shop (in random order), then use up what they have at home,
 * and at the end the lonja updates its reference prices.
 */
public final class Village {
    public static final String FOOD = "minecraft:bread";

    private final String name;
    private final Catalog catalog;
    private final Tuning tuning;
    private final Lonja lonja;
    private final List<Villager> villagers = new ArrayList<>();
    private final List<Shop> shops = new ArrayList<>();
    private int day;

    public Village(String name, Catalog catalog, Tuning tuning) {
        this.name = name;
        this.catalog = catalog;
        this.tuning = tuning;
        this.lonja = new Lonja(catalog, tuning);
    }

    public String name() { return name; }
    public Lonja lonja() { return lonja; }
    public int day() { return day; }
    public List<Villager> villagers() { return Collections.unmodifiableList(villagers); }
    public List<Shop> shops() { return Collections.unmodifiableList(shops); }

    public void addVillager(Villager villager) { villagers.add(villager); }
    public void addShop(Shop shop) { shops.add(shop); }

    /** Runs one game day. The random generator makes it reproducible: same seed, same result. */
    public VillageDayReport simulateDay(RandomGenerator random) {
        day++;
        Map<String, Double> wanted = new HashMap<>();
        Map<String, Integer> bought = new HashMap<>();
        Map<String, Double> unserved = new HashMap<>();
        Map<String, Integer> offered = countOffered();

        for (Villager v : villagers) {
            double spread = 1 + (random.nextDouble() * 2 - 1) * tuning.incomeSpread();
            v.earn(Math.round(v.profession().dailyIncome() * spread));
        }

        List<Villager> order = new ArrayList<>(villagers);
        Collections.shuffle(order, new java.util.Random(random.nextLong()));
        for (Villager v : order) goShopping(v, wanted, bought, unserved);

        int hungry = 0;
        for (Villager v : villagers) {
            v.consumeDay(FOOD);
            if (v.daysWithoutFood() > 0) hungry++;
        }

        lonja.update(wanted, offered);
        long avgPurse = villagers.isEmpty() ? 0
                : Math.round(villagers.stream().mapToLong(Villager::purse).average().orElse(0));
        return new VillageDayReport(day, wanted, bought, unserved, avgPurse, hungry);
    }

    private void goShopping(Villager v, Map<String, Double> wanted, Map<String, Integer> bought,
                            Map<String, Double> unserved) {
        List<Need> needs = new ArrayList<>(v.profession().needs());
        needs.sort(Comparator.comparingInt(Need::priority).reversed());
        for (Need need : needs) {
            String good = need.goodId();
            double have = v.atHome(good);
            double missing = need.targetStock() - have;
            if (missing < 1) continue;
            int want = (int) Math.floor(missing);
            wanted.merge(good, (double) want, Double::sum);

            boolean urgent = have < need.unitsPerDay();
            long reference = lonja.price(good);
            long maxPrice = maxPriceFor(v, need, urgent, reference);

            Optional<Shop> cheapest = shops.stream()
                    .filter(s -> s.offer(good).isPresent())
                    .min(Comparator.comparingLong(s -> s.offer(good).get()));

            if (cheapest.isEmpty()) {
                unserved.merge(good, (double) want, Double::sum);
                recordMissed(good, ShopDayLedger.Missed.OUT_OF_STOCK);
                continue;
            }
            Shop shop = cheapest.get();
            long price = shop.offer(good).get();
            if (price > maxPrice) {
                unserved.merge(good, (double) want, Double::sum);
                shop.today().recordMissed(good, ShopDayLedger.Missed.TOO_EXPENSIVE);
                continue;
            }
            // Paying above the reference price: only buy a couple of days' worth.
            if (price > reference) {
                want = Math.min(want, Math.max(1, (int) Math.ceil(need.unitsPerDay() * tuning.overpricedDays())));
            }
            int affordable = (int) Math.min(want, v.purse() / price);
            if (affordable <= 0) {
                unserved.merge(good, (double) want, Double::sum);
                continue;
            }
            int sold = shop.sell(good, affordable);
            v.pay(sold * price);
            v.receive(good, sold);
            bought.merge(good, sold, Integer::sum);
            if (sold < want) unserved.merge(good, (double) (want - sold), Double::sum);
        }
    }

    /**
     * The most a villager will pay. Anchored to the higher of the reference price and the base value,
     * so a lonja dragged down by unsold stock does not make a fair price look "too expensive".
     * Someone who has gone hungry accepts more each day (capped by Tuning.hungerToleranceCap).
     */
    private long maxPriceFor(Villager v, Need need, boolean urgent, long reference) {
        long anchor = Math.max(reference, catalog.good(need.goodId()).baseValue());
        double tolerance = urgent ? tuning.urgentTolerance() : tuning.normalTolerance();
        if (need.goodId().equals(FOOD) && v.daysWithoutFood() > 0) {
            tolerance = Math.min(tuning.hungerToleranceCap(),
                    tolerance * (1 + tuning.hungerTolerancePerDay() * v.daysWithoutFood()));
        }
        return Math.round(anchor * tolerance);
    }

    /** "What customers asked for and you did not have": noted by shops of that sector that could not serve. */
    private void recordMissed(String good, ShopDayLedger.Missed reason) {
        String sector = catalog.good(good).sector();
        for (Shop s : shops) {
            if (s.sector().equals(sector) && !s.isClosedForHolidays()) s.today().recordMissed(good, reason);
        }
    }

    private Map<String, Integer> countOffered() {
        Map<String, Integer> offered = new HashMap<>();
        for (Shop s : shops) {
            for (var good : catalog.goods()) {
                if (s.offer(good.id()).isPresent()) offered.merge(good.id(), s.stockOf(good.id()), Integer::sum);
            }
        }
        return offered;
    }
}
