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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.random.RandomGenerator;

/**
 * A village economy, simulated once per game day (DESIGN.md 4.1 to 4.3).
 * Order of a day: villagers earn and pay the village tax, then shop (in random order; producers cover
 * their own needs first, so a farmer never buys bread), then use up
 * what they have at home, then spend part of their savings above the cushion on non-essentials.
 * At the end opinions settle (forgetting and word of mouth), the treasury pays for public works
 * and the lonja updates its reference prices.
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
    private long treasury;
    private long publicWorksSpent;
    private long luxurySpent;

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
    /** Village treasury (the town hall's money), in cents. */
    public long treasury() { return treasury; }
    /** Everything the treasury has spent on public works so far, in cents. */
    public long publicWorksSpent() { return publicWorksSpent; }
    /** Everything villagers have spent on non-essentials so far, in cents. */
    public long luxurySpent() { return luxurySpent; }

    public void addVillager(Villager villager) { villagers.add(villager); }
    public void addShop(Shop shop) { shops.add(shop); }

    public Optional<Villager> villager(UUID id) {
        return villagers.stream().filter(v -> v.id().equals(id)).findFirst();
    }

    /**
     * A business pays a villager for what they supplied (DESIGN.md 4.8): the money goes to their purse,
     * minus the village tax, like any income.
     */
    public void payVillager(UUID villagerId, long cents) {
        if (cents <= 0) return;
        Villager v = villager(villagerId).orElseThrow(() -> new IllegalArgumentException("Unknown villager " + villagerId));
        long tax = Math.round(cents * tuning.taxRate());
        v.earn(cents - tax);
        treasury += tax;
    }

    /**
     * The shop's reputation, -100..+100: the average opinion of the villagers who have dealt with it.
     * Villagers who never set foot in it (a farmer who eats their own bread) do not count.
     */
    public double reputationOf(UUID shopId) {
        return villagers.stream().filter(v -> v.opinions().containsKey(shopId))
                .mapToDouble(v -> v.opinionOf(shopId)).average().orElse(0);
    }

    /** Runs one game day. The random generator makes it reproducible: same seed, same result. */
    public VillageDayReport simulateDay(RandomGenerator random) {
        day++;
        Map<String, Double> wanted = new HashMap<>();
        Map<String, Integer> bought = new HashMap<>();
        Map<String, Double> unserved = new HashMap<>();
        Map<String, Integer> offered = countOffered();

        for (Villager v : villagers) {
            double spread = 1 + (random.nextDouble() * 2 - 1) * tuning.incomeSpread();
            long income = Math.round(v.profession().dailyIncome() * spread);
            long tax = Math.round(income * tuning.taxRate());
            v.earn(income - tax);
            treasury += tax;
        }

        List<Villager> order = new ArrayList<>(villagers);
        Collections.shuffle(order, new java.util.Random(random.nextLong()));
        for (Villager v : order) goShopping(v, wanted, bought, unserved);

        int hungry = 0;
        for (Villager v : villagers) {
            v.consumeDay(FOOD);
            if (v.daysWithoutFood() > 0) hungry++;
            spendOnLuxuries(v);
        }

        // Night: perishable goods past their shelf life go out of the shops' storerooms.
        for (Shop s : shops) s.discardExpired(catalog::shelfLife);

        settleOpinions();
        payPublicWorks();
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
            if (selfSupplies(v, good)) {
                // Producers cover their own needs first (the farmer eats their own bread): no shop involved.
                if (missing > 0) v.receive(good, (int) Math.ceil(missing));
                continue;
            }
            if (missing < 1) continue;
            int want = (int) Math.floor(missing);
            wanted.merge(good, (double) want, Double::sum);

            boolean urgent = have < need.unitsPerDay();
            long reference = lonja.price(good);
            long fair = fairPrice(good);

            Optional<Shop> chosen = chooseShop(v, good);
            if (chosen.isEmpty()) {
                unserved.merge(good, (double) want, Double::sum);
                noteNobodyServed(v, good);
                continue;
            }
            Shop shop = chosen.get();
            long price = shop.offer(good).get();
            boolean regular = v.opinionOf(shop.id()) >= tuning.regularOpinion();
            long maxPrice = maxPriceFor(v, need, urgent, regular);
            if (price > maxPrice) {
                unserved.merge(good, (double) want, Double::sum);
                shop.today().recordMissed(good, ShopDayLedger.Missed.TOO_EXPENSIVE);
                shop.today().recordReaction(ShopDayLedger.Reaction.TOO_EXPENSIVE, good, v.profession().id());
                v.changeOpinion(shop.id(), tuning.tooExpensiveOpinion());
                continue;
            }
            // Paying above the reference price: only buy a couple of days' worth (regulars fill up anyway).
            if (price > reference && !regular) {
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
            judgeDeal(v, shop, good, price, fair);
        }
    }

    /** Whether this villager makes this good themselves (and so never buys it). */
    private boolean selfSupplies(Villager v, String good) {
        return catalog.production(v.profession().id(), good) > 0;
    }

    /**
     * Where a villager goes for a good. Shops they boycott are out. Among the rest they prefer shops
     * they do not distrust; only if none of those has it do they go to one they distrust. Cheapest wins.
     */
    private Optional<Shop> chooseShop(Villager v, String good) {
        Comparator<Shop> cheapest = Comparator.comparingLong(s -> s.offer(good).get());
        List<Shop> open = shops.stream()
                .filter(s -> s.offer(good).isPresent())
                .filter(s -> v.opinionOf(s.id()) > tuning.boycottOpinion())
                .toList();
        Optional<Shop> trusted = open.stream()
                .filter(s -> v.opinionOf(s.id()) > tuning.distrustOpinion())
                .min(cheapest);
        return trusted.isPresent() ? trusted : open.stream().min(cheapest);
    }

    /** Nobody sold it to them: either nobody had it, or the only shops with it are boycotted. */
    private void noteNobodyServed(Villager v, String good) {
        String sector = catalog.good(good).sector();
        for (Shop s : shops) {
            if (!s.sector().equals(sector) || s.isClosedForHolidays()) continue;
            if (s.offer(good).isPresent()) {
                s.today().recordMissed(good, ShopDayLedger.Missed.DISTRUST);
                s.today().recordReaction(ShopDayLedger.Reaction.WONT_COME_BACK, good, v.profession().id());
            } else {
                // "What customers asked for and you did not have" (DESIGN.md 4.9).
                s.today().recordMissed(good, ShopDayLedger.Missed.OUT_OF_STOCK);
                s.today().recordReaction(ShopDayLedger.Reaction.OUT_OF_STOCK, good, v.profession().id());
                if (s.sells(good)) v.changeOpinion(s.id(), tuning.outOfStockOpinion());
            }
        }
    }

    /** After buying: was it a fair deal, a dear one or an abuse? Hungry customers remember it more. */
    private void judgeDeal(Villager v, Shop shop, String good, long price, long fair) {
        // Compare against rounded limits, so a price board rounded to the cent is judged like its exact factor.
        boolean isFair = price <= Math.round(fair * tuning.fairPriceRatio());
        boolean isDear = !isFair && price <= Math.round(fair * tuning.dearPriceRatio());
        double delta = isFair ? tuning.fairDealOpinion()
                : isDear ? tuning.dearDealOpinion() : tuning.abusiveDealOpinion();
        shop.today().recordReaction(isFair ? ShopDayLedger.Reaction.FAIR_DEAL
                        : isDear ? ShopDayLedger.Reaction.DEAR_DEAL : ShopDayLedger.Reaction.ABUSIVE_DEAL,
                good, v.profession().id());
        if (!isFair && v.daysWithoutFood() > 0) delta += tuning.hungryDealOpinion();
        v.changeOpinion(shop.id(), delta);
    }

    /**
     * A fair price: the higher of the reference price and the base value, so a lonja dragged down
     * by unsold stock does not make a normal price look abusive.
     */
    private long fairPrice(String good) {
        return Math.max(lonja.price(good), catalog.good(good).baseValue());
    }

    /**
     * The most a villager will pay. Anchored to the fair price. Someone who has gone hungry accepts
     * more each day (capped by Tuning.hungerToleranceCap); regular customers accept a bit more.
     */
    private long maxPriceFor(Villager v, Need need, boolean urgent, boolean regular) {
        long anchor = fairPrice(need.goodId());
        double tolerance = urgent ? tuning.urgentTolerance() : tuning.normalTolerance();
        if (need.goodId().equals(FOOD) && v.daysWithoutFood() > 0) {
            tolerance = Math.min(tuning.hungerToleranceCap(),
                    tolerance * (1 + tuning.hungerTolerancePerDay() * v.daysWithoutFood()));
        }
        if (regular) tolerance *= tuning.regularTolerance();
        return Math.round(anchor * tolerance);
    }

    /** Savings above the cushion are spent little by little on non-essentials (a money sink). */
    private void spendOnLuxuries(Villager v) {
        long excess = v.purse() - v.cushion(tuning.cushionDays());
        if (excess <= 0) return;
        long spend = Math.round(excess * tuning.luxuryRate());
        if (spend <= 0) return;
        v.pay(spend);
        luxurySpent += spend;
    }

    /**
     * Word of mouth pulls each opinion towards the average of the shop's customers; then everyone forgets a
     * little.
     * A shop closed for holidays is left alone: its reputation does not drop (DESIGN.md 4.4).
     */
    private void settleOpinions() {
        Map<UUID, Double> average = new LinkedHashMap<>();
        for (Shop s : shops) {
            if (!s.isClosedForHolidays()) average.put(s.id(), reputationOf(s.id()));
        }
        for (Villager v : villagers) {
            for (var entry : average.entrySet()) {
                // Only those who have dealt with the shop have an opinion to move.
                if (!v.opinions().containsKey(entry.getKey())) continue;
                double mine = v.opinionOf(entry.getKey());
                double heard = mine + (entry.getValue() - mine) * tuning.wordOfMouth();
                v.setOpinion(entry.getKey(), heard * (1 - tuning.opinionForgetting()));
            }
        }
    }

    /** The treasury keeps a reserve and spends the rest on the village (walls, lamps, festivals). */
    private void payPublicWorks() {
        if (treasury > tuning.treasuryReserve()) {
            publicWorksSpent += treasury - tuning.treasuryReserve();
            treasury = tuning.treasuryReserve();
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
