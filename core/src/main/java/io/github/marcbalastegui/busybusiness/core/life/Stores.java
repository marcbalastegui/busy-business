package io.github.marcbalastegui.busybusiness.core.life;

import io.github.marcbalastegui.busybusiness.core.econ.Catalog;
import io.github.marcbalastegui.busybusiness.core.econ.DefaultCatalog;
import io.github.marcbalastegui.busybusiness.core.econ.Good;
import io.github.marcbalastegui.busybusiness.core.econ.Need;
import io.github.marcbalastegui.busybusiness.core.producer.ProducerCompany;
import io.github.marcbalastegui.busybusiness.core.producer.Producers;
import io.github.marcbalastegui.busybusiness.core.shop.Shop;
import io.github.marcbalastegui.busybusiness.core.shop.ShopDayLedger;
import io.github.marcbalastegui.busybusiness.core.village.Diary;
import io.github.marcbalastegui.busybusiness.core.village.Village;
import io.github.marcbalastegui.busybusiness.core.village.VillageDayReport;
import io.github.marcbalastegui.busybusiness.core.village.Villager;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.function.ToDoubleBiFunction;
import java.util.function.ToDoubleFunction;
import java.util.random.RandomGenerator;
import java.util.stream.Stream;

/**
 * The stores villagers run (DESIGN.md 6): the village has an economy before the player arrives. A keeper buys from
 * the village's producers first and then from outside, with the money in the till; if it runs dry, the store
 * closes and leaves a gap that the player or another villager can fill.
 */
public final class Stores {
    /**
     * What the stores of a village sell, in the order they open: food, then a general store (materials and tools:
     * tools alone do not pay the rent), and in big villages a second food store, which competes with the first.
     */
    private static final List<Set<String>> LINES = List.of(Set.of(DefaultCatalog.FOOD),
            Set.of(DefaultCatalog.MATERIALS, DefaultCatalog.TOOLS), Set.of(DefaultCatalog.FOOD));

    /** Something the stores can buy this morning: who makes it and how much of it is left. */
    private static final class Source {
        final String good;
        final Villager villager;
        final ProducerCompany company;
        final int made;
        int left;
        /** Already bought, but still to be brought. */
        int aside;

        Source(String good, Villager villager, ProducerCompany company, int left) {
            this.good = good;
            this.villager = villager;
            this.company = company;
            this.made = left;
            this.left = left;
        }
    }

    private final Village village;
    private final Catalog catalog;
    private final LifeTuning tuning;
    private final Producers producers;
    private final ToDoubleBiFunction<UUID, String> promised;
    private final List<LocalStore> stores = new ArrayList<>();
    /**
     * What each producer has under way ("villager|good"): half a hoe today, a whole one tomorrow. After the morning's
     * purchases, also what each company has left to sell that day ("company|good").
     */
    final Map<String, Double> underWay = new HashMap<>();
    /** Days in a row each line of goods has gone mostly unserved. */
    final Map<Integer, Integer> gaps = new HashMap<>();
    /**
     * Whether the carriers of the companies are about this morning (Marc, 26 Dec: hardly any were seen, as the stores had
     * bought it all at dawn). Then they bring part of it during the day, and it is paid as it comes ({@link #restock}).
     */
    private boolean byCarrier;
    /** Whether something may still have to be brought today; after loading it is not known, and it may. */
    private boolean waiting = true;
    /** Of what a store buys from a company, how much waits for the carrier; and what each store will have to pay for it. */
    private static final double BY_CARRIER = 0.5;
    private final Map<LocalStore, Long> owed = new HashMap<>();
    double roads = 1;
    private double foodFromOutside;
    // Trade with the neighbour villages (DESIGN.md 6, "Entre aldeas").
    /** Meals the neighbours have to spare; what of it is still to buy today. */
    double nearFood;
    private double nearToday;
    /** Share of the usual food from far away that still comes. */
    double farShare = 1;
    /** Meals made here today that nobody bought, and what the neighbours' food cost today. */
    double foodLeft;
    long nearCents;
    /** Market day (DESIGN.md 6): keepers stock more and sell for less. 1 and 0 on other days. */
    private double stockFactor = 1;
    private double discount;
    /** Sellers from outside on market day: they come in the morning and go with their money at night. */
    private final List<Shop> vendors = new ArrayList<>();
    /** The neighbour villages the sellers come from (DESIGN.md 6, "Entre aldeas"); none: from somewhere far. */
    List<String> vendorsFrom = List.of();

    /**
     * @param producers the village's companies, or null if it has none
     * @param promised  units a day a villager has promised in contracts, which the stores cannot have
     */
    Stores(Village village, Catalog catalog, LifeTuning tuning, Producers producers,
           ToDoubleBiFunction<UUID, String> promised) {
        this.village = village;
        this.catalog = catalog;
        this.tuning = tuning;
        this.producers = producers;
        this.promised = promised;
    }

    public void setByCarrier(boolean byCarrier) { this.byCarrier = byCarrier; }

    /** Whether some of what was bought in the morning may still be at the companies. */
    public boolean isWaiting() { return waiting; }

    /** Nobody is going to bring what is left of the morning's purchases, or it is getting late: it comes by itself. */
    public void bringTheRest() {
        waiting = false;
        if (producers == null) return;
        for (LocalStore s : stores) for (ProducerCompany c : producers.companies()) restock(s, c.id(), Integer.MAX_VALUE);
    }

    public List<LocalStore> all() { return Collections.unmodifiableList(stores); }

    /** The sellers from outside here today, for the Minecraft layer to put on free stalls. */
    public List<Shop> vendors() { return Collections.unmodifiableList(vendors); }

    public Optional<LocalStore> of(UUID keeper) {
        return stores.stream().filter(s -> keeper.equals(s.keeper)).findFirst();
    }

    /** How many stores a village of this size has room for. */
    public int room() {
        int adults = village.villagers().size();
        return adults >= tuning.thirdStoreAt() ? 3 : adults >= tuning.secondStoreAt() ? 2 : 1;
    }

    /** The stores the village has when the player first arrives. */
    void openFirst(int day, Predicate<UUID> canKeep, RandomGenerator random) {
        for (Set<String> line : LINES.subList(0, room())) {
            candidates(canKeep).findFirst().ifPresent(v -> open(line, v, day, tuning.startingTill(), random));
        }
    }

    /** Who could run a store: not a farmer, nor somebody with an employer. Producers last, and who earns least first. */
    private Stream<Villager> candidates(Predicate<UUID> canKeep) {
        return village.villagers().stream()
                .filter(v -> v.employer() == null && canKeep.test(v.id()))
                .filter(v -> !v.profession().id().equals(VillageLife.FARMER))
                .sorted(Comparator.comparing((Villager v) -> catalog.goods().stream()
                        .anyMatch(g -> catalog.makes(v.profession().id(), g.id())))
                        .thenComparingLong(v -> v.profession().dailyIncome()));
    }

    private LocalStore open(Set<String> line, Villager keeper, int day, long till, RandomGenerator random) {
        Shop shop = new Shop(new UUID(random.nextLong(), random.nextLong()), "", line.contains(DefaultCatalog.FOOD) ? DefaultCatalog.FOOD
                : DefaultCatalog.MATERIALS);
        shop.setSectors(line);
        shop.setStaffed(true);
        shop.addToTill(till);
        LocalStore s = new LocalStore(shop, day, keeper.id(), markup(random));
        stores.add(s);
        village.addShop(shop);
        village.employ(keeper.id(), shop.id(), true);
        return s;
    }

    private double markup(RandomGenerator random) {
        return tuning.minMarkup() + random.nextDouble() * (tuning.maxMarkup() - tuning.minMarkup());
    }

    // ---------------------------------------------------------------- morning

    /**
     * Keepers buy and set their prices for the day.
     *
     * @param harvest how the fields do, 0..1 (a drought lowers what the farmers have to sell)
     * @param works   how much of their work each villager does today, 0..1
     */
    void morning(int day, double harvest, ToDoubleFunction<Villager> works) {
        morning(day, harvest, works, 1, 0);
    }

    /**
     * @param stockFactor keepers want this many times their usual stock (market day)
     * @param discount    and lower their prices this much, never below their least margin
     */
    void morning(int day, double harvest, ToDoubleFunction<Villager> works, double stockFactor, double discount) {
        this.stockFactor = stockFactor;
        this.discount = discount;
        waiting = byCarrier && producers != null && !producers.companies().isEmpty();
        owed.clear();
        List<Source> sources = sources(harvest, works);
        foodFromOutside = (tuning.foodImport() + village.villagers().size() * tuning.foodImportPerHead()) * roads
                * stockFactor * farShare;
        nearToday = nearFood * roads;
        // On market day the cart comes too: more on offer.
        boolean cart = day % tuning.importEvery() == 0 || stockFactor > 1;
        // They take turns to be the first to choose.
        List<LocalStore> turn = new ArrayList<>(stores);
        if (!turn.isEmpty()) Collections.rotate(turn, day % turn.size());
        for (LocalStore s : turn) {
            if (s.isForSale()) continue;
            if (s.sector().equals(DefaultCatalog.FOOD)) buyFood(s, sources);
            else buyGoods(s, sources, cart);
            setPrices(s);
        }
        // What the companies have left for the rest of the day; the villagers' own is there already.
        for (Source x : sources) if (x.company != null) underWay.put(key(x.company.id(), x.good), (double) x.left + x.aside);
        java.util.Map<String, Double> meals = new HashMap<>();
        for (Good f : catalog.foods()) meals.put(f.id(), f.meals());
        foodLeft = sources.stream().filter(x -> meals.containsKey(x.good)).mapToDouble(x -> x.left * meals.get(x.good)).sum();
    }

    private List<Source> sources(double harvest, ToDoubleFunction<Villager> works) {
        List<Source> out = new ArrayList<>();
        Map<String, Double> next = new HashMap<>();
        for (Villager v : village.villagers()) {
            if (v.worksFullTime()) continue;
            for (Good g : catalog.goods()) {
                String trade = v.profession().id();
                double daily = catalog.production(trade, g.id());
                if (daily <= 0) continue;
                double free = Math.max(0, daily - promised.applyAsDouble(v.id(), g.id())) * works.applyAsDouble(v)
                        * (trade.equals(VillageLife.FARMER) ? harvest : 1);
                String key = key(v.id(), g.id());
                // What nobody took yesterday does not pile up beyond a day's work.
                double have = Math.min(Math.max(1, daily), underWay.getOrDefault(key, 0.0) + free);
                next.put(key, have);
                if (have >= 1) out.add(new Source(g.id(), v, null, (int) Math.floor(have + 1e-9)));
            }
        }
        underWay.clear();
        underWay.putAll(next);
        if (producers != null) {
            for (ProducerCompany c : producers.companies()) {
                for (var o : c.type().outputs()) {
                    double free = Math.min(producers.freeCapacity(c, o.goodId()), producers.outputToday(c, o.goodId()));
                    if (free >= 1) out.add(new Source(o.goodId(), null, c, (int) Math.floor(free + 1e-9)));
                }
            }
        }
        return out;
    }

    /** Units a day the homes of the village buy of each need; food in meals. */
    Map<String, Double> dailyUse() {
        Map<String, Double> use = new LinkedHashMap<>();
        for (Villager v : village.villagers()) {
            for (Need n : v.needs()) {
                if (!village.selfSupplies(v, n.goodId())) use.merge(n.goodId(), n.unitsPerDay(), Double::sum);
            }
        }
        return use;
    }

    /** This store's share of a line of goods: they split it with the other shops open for it, the player's too. */
    private double share(LocalStore s) {
        long open = village.shops().stream().filter(x -> x.covers(s.sector()) && x.isOpenForBusiness()
                && (x == s.shop || !x.storedGoods().isEmpty())).count();
        return 1.0 / Math.max(1, open);
    }

    private void buyFood(LocalStore s, List<Source> sources) {
        double missing = missingMeals(s);
        // Bread first, then other food for what is still missing, and at last what comes from outside.
        // Producers sell to every store alike: none can take it all and leave the others with the dear food.
        for (Good f : catalog.foods()) {
            if (missing < 0.5) return;
            int available = sources.stream().filter(x -> x.good.equals(f.id())).mapToInt(x -> x.made).sum();
            int units = Math.min((int) Math.ceil(missing / f.meals()), (int) Math.ceil(available * share(s)));
            missing -= buyHere(s, sources, f.id(), units) * f.meals();
        }
        // The neighbours' carts first: nearer, and that money stays in the region.
        int near = (int) Math.floor(Math.min(missing, nearToday));
        if (near > 0) {
            int got = buyOutside(s, Village.FOOD, near, tuning.foodImportFactor());
            nearToday -= got;
            missing -= got;
            nearCents += got * Math.max(1, Math.round(catalog.good(Village.FOOD).baseValue() * tuning.foodImportFactor()));
        }
        int outside = (int) Math.floor(Math.min(missing, foodFromOutside));
        foodFromOutside -= buyOutside(s, Village.FOOD, outside, tuning.foodImportFactor());
    }

    private double missingMeals(LocalStore s) {
        return dailyUse().getOrDefault(Village.FOOD, 0.0) * share(s) * tuning.foodDays() * stockFactor
                - catalog.foods().stream().mapToDouble(f -> s.shop.stockOf(f.id()) * f.meals()).sum();
    }

    private int missingGoods(LocalStore s, String good, double aDay, double share) {
        return (int) Math.ceil(aDay * share * (tuning.importEvery() + 1) * stockFactor) - s.shop.stockOf(good);
    }

    private void buyGoods(LocalStore s, List<Source> sources, boolean cart) {
        double share = share(s);
        for (var use : dailyUse().entrySet()) {
            String good = use.getKey();
            if (!s.shop.covers(catalog.good(good).sector())) continue;
            int missing = missingGoods(s, good, use.getValue(), share);
            missing -= buyHere(s, sources, good, missing);
            // A store opens with its shelves filled, without waiting for the next cart.
            if (cart || !s.costs.containsKey(good)) buyOutside(s, good, missing, tuning.importFactor());
        }
    }

    /** Buys from the village's own producers, a little from each so that everybody sells. */
    private int buyHere(LocalStore s, List<Source> sources, String good, int units) {
        long price = wholesale(good);
        List<Source> from = new ArrayList<>(sources.stream().filter(x -> x.good.equals(good) && x.left > 0).toList());
        Map<Source, Integer> taken = new LinkedHashMap<>();
        int bought = 0;
        while (bought < units && !from.isEmpty() && toSpend(s) >= price * (bought + 1)) {
            Source x = from.get(bought % from.size());
            taken.merge(x, 1, Integer::sum);
            bought++;
            if (--x.left == 0) from.remove(x);
        }
        if (bought == 0) return 0;
        int later = 0;
        if (waiting) {
            for (var e : taken.entrySet()) {
                int n = e.getKey().company == null ? 0 : (int) (e.getValue() * BY_CARRIER);
                e.getKey().aside += n;
                e.setValue(e.getValue() - n);
                later += n;
            }
            owed.merge(s, price * later, Long::sum);
        }
        int now = bought - later;
        s.shop.takeFromTill(price * now);
        addCost(s, good, price, now);
        s.shop.stock(good, now);
        taken.forEach((x, n) -> {
            if (x.company != null) {
                producers.recordMade(x.company, n);
                producers.receive(x.company, n * price);
            } else {
                underWay.merge(key(x.villager.id(), good), (double) -n, Double::sum);
                village.payVillager(x.villager.id(), n * price, Diary.Kind.DELIVERY);
            }
        });
        return bought;
    }

    /** What is in the till and not promised for what is still to be brought. */
    private long toSpend(LocalStore s) { return Math.max(0, s.shop.till() - owed.getOrDefault(s, 0L)); }

    // ---------------------------------------------------------------- during the day

    private static String key(UUID maker, String good) { return maker + "|" + good; }

    private long wholesale(String good) { return Math.max(1, Math.round(village.fairPrice(good) * tuning.wholesaleFactor())); }

    private boolean makes(UUID maker, String good) {
        Optional<ProducerCompany> company = producers == null ? Optional.empty() : producers.company(maker);
        if (company.isPresent()) return company.get().type().output(good).isPresent();
        return village.villager(maker).filter(v -> catalog.production(v.profession().id(), good) > 0).isPresent();
    }

    /** Units of this good the store would take now to be as full as its keeper wants it in the morning. */
    private int missing(LocalStore s, Good g) {
        if (s.isForSale()) return 0;
        if (s.sector().equals(DefaultCatalog.FOOD)) {
            double meals = g.meals() > 0 ? missingMeals(s) : 0;
            return meals < 0.5 ? 0 : (int) Math.ceil(meals / g.meals());
        }
        Double use = s.shop.covers(g.sector()) ? dailyUse().get(g.id()) : null;
        return use == null ? 0 : Math.max(0, missingGoods(s, g.id(), use, share(s)));
    }

    /** Whether the store lacks something this maker (a villager or a company) makes, be there any left today or not. */
    public boolean isShort(LocalStore s, UUID maker) {
        return catalog.goods().stream().anyMatch(g -> makes(maker, g.id()) && missing(s, g) > 0);
    }

    /** Units of this good the maker still has to sell today. */
    public int leftToday(UUID maker, String good) {
        return makes(maker, good) ? (int) Math.floor(underWay.getOrDefault(key(maker, good), 0.0) + 1e-9) : 0;
    }

    private int canTake(LocalStore s, UUID maker, Good g) {
        int left = leftToday(maker, g.id());
        return left <= 0 ? 0 : (int) Math.min(Math.min(missing(s, g), left), s.shop.till() / wholesale(g.id()));
    }

    /** Whether a sack from this maker would leave something at the store now. */
    public boolean canRestock(LocalStore s, UUID maker) {
        return catalog.goods().stream().anyMatch(g -> canTake(s, maker, g) > 0);
    }

    /**
     * A sack brought to the store in the middle of the day, when it has sold more than its keeper counted on: up to
     * so many units of what it lacks and this maker still has, paid from the till as in the morning.
     *
     * @return the units left there
     */
    public int restock(LocalStore s, UUID maker, int most) {
        int brought = 0;
        for (Good g : catalog.goods()) {
            int n = Math.min(most - brought, canTake(s, maker, g));
            if (n <= 0) continue;
            long price = wholesale(g.id());
            s.shop.takeFromTill(price * n);
            addCost(s, g.id(), price, n);
            s.shop.stock(g.id(), n);
            underWay.merge(key(maker, g.id()), (double) -n, Double::sum);
            Optional<ProducerCompany> company = producers == null ? Optional.empty() : producers.company(maker);
            if (company.isPresent()) {
                producers.recordMade(company.get(), n);
                producers.receive(company.get(), n * price);
            } else {
                village.payVillager(maker, n * price, Diary.Kind.DELIVERY);
            }
            brought += n;
        }
        if (brought > 0) setPrices(s);
        return brought;
    }

    /** Buys from the carts that come from outside: dearer, and that money leaves the village. */
    private int buyOutside(LocalStore s, String good, int units, double factor) {
        long price = Math.max(1, Math.round(catalog.good(good).baseValue() * factor));
        int n = (int) Math.min(units, toSpend(s) / price);
        if (n <= 0) return 0;
        s.shop.takeFromTill(price * n);
        addCost(s, good, price, n);
        s.shop.stock(good, n);
        return n;
    }

    /**
     * What a unit of the good has cost the keeper, on average over what they have in store: dear bread from outside
     * on top of cheap bread from the village does not make it all dear (a market-day discount would never show).
     */
    private static void addCost(LocalStore s, String good, long price, int units) {
        int have = s.shop.stockOf(good);
        long before = s.costs.getOrDefault(good, price);
        s.costs.put(good, Math.round((before * (double) have + price * (double) units) / (have + units)));
    }

    /** Fair price times what this keeper asks for, matching cheaper shops, and never at a loss. */
    private void setPrices(LocalStore s) {
        for (Good g : catalog.goods()) {
            if (!s.shop.covers(g.sector())) continue;
            if (s.shop.stockOf(g.id()) == 0) {
                s.shop.removePrice(g.id());
                continue;
            }
            long price = Math.round(village.fairPrice(g.id()) * s.markup * (1 - discount));
            long rival = village.shops().stream().filter(x -> x != s.shop && x.covers(g.sector()))
                    .flatMap(x -> x.offer(g.id()).stream()).mapToLong(Long::longValue).min().orElse(Long.MAX_VALUE);
            // A discount eats into what the keeper asks, never below their least margin.
            long floor = (long) Math.ceil(s.costs.getOrDefault(g.id(), 0L) * tuning.minMargin());
            s.shop.setPrice(g.id(), Math.max(1, Math.max(floor, Math.min(price, rival))));
        }
    }

    /**
     * Sellers from outside come to the market with what the village uses and nobody here makes (DESIGN.md 6): at
     * most {@code count}, each with a part of those goods, at the fair price. Not what a shop of the village already
     * sells: they would take the bread out of its mouth (the simulator saw a general store go broke).
     */
    void vendorsCome(int count, RandomGenerator random) {
        List<String> missing = dailyUse().entrySet().stream()
                .filter(e -> !e.getKey().equals(Village.FOOD) && !madeHere(e.getKey()) && !onSale(e.getKey()))
                .map(Map.Entry::getKey)
                .sorted().toList();
        int n = Math.min(count, missing.size());
        for (int i = 0; i < n; i++) {
            String from = vendorsFrom.isEmpty() ? "" : vendorsFrom.get(i % vendorsFrom.size());
            Shop shop = new Shop(new UUID(random.nextLong(), random.nextLong()), from, DefaultCatalog.MATERIALS);
            shop.setSectors(Set.of(DefaultCatalog.MATERIALS, DefaultCatalog.TOOLS, DefaultCatalog.FOOD));
            shop.setStaffed(true);
            for (int j = i; j < missing.size(); j += n) {
                String good = missing.get(j);
                shop.stock(good, (int) Math.max(2, Math.ceil(dailyUse().get(good) * tuning.importEvery() * stockFactor)));
                shop.setPrice(good, Math.max(1, village.fairPrice(good)));
            }
            vendors.add(shop);
            village.addShop(shop);
        }
    }

    /** Whether a shop of the village has it on sale this morning. */
    private boolean onSale(String good) {
        return village.shops().stream().anyMatch(x -> x.offer(good).isPresent());
    }

    /** Whether somebody in the village, or one of its companies, makes this good. */
    private boolean madeHere(String good) {
        return village.villagers().stream().anyMatch(v -> catalog.production(v.profession().id(), good) > 0)
                || producers != null && producers.companies().stream().anyMatch(c -> c.type().output(good).isPresent());
    }

    /** The sellers from outside go home, with what they sold: that money leaves the village. */
    void vendorsGo() {
        for (Shop v : vendors) village.removeShop(v.id());
        vendors.clear();
    }

    // ---------------------------------------------------------------- evening

    /**
     * Keepers close the till: their wage, the rent and what is over.
     *
     * @return the stores that cannot go on
     */
    List<LocalStore> evening(int day, VillageDayReport report) {
        List<LocalStore> broke = new ArrayList<>();
        countGaps(report);
        for (LocalStore s : stores) {
            ShopDayLedger page = s.shop.closeDay();
            if (s.isForSale()) continue;
            boolean nothing = page.totalUnitsSold() == 0 && s.shop.storedGoods().isEmpty();
            s.badDays = nothing ? s.badDays + 1 : 0;
            pay(s, Math.min(s.shop.till(), tuning.keeperWage()));
            if ((day - s.openedDay) % 7 == 6) {
                if (s.shop.takeFromTill(rent())) {
                    village.addToTreasury(rent());
                    s.unpaidWeeks = 0;
                } else {
                    s.unpaidWeeks++;
                }
            }
            // Enough for the next purchases and the rent stays in the till; the rest is the keeper's. On market day
            // they leave it all: they sold out and have to fill the shelves again (the simulator saw a store go broke).
            if (stockFactor <= 1) pay(s, s.shop.till() - workingCapital(s) - rent());
            if (s.badDays >= tuning.badDaysToClose() || s.unpaidWeeks >= tuning.unpaidToClose()) broke.add(s);
        }
        return broke;
    }

    /** The week's rent: less in a small village, as with the price of land. */
    private long rent() {
        return Math.round(tuning.rentPerWeek() * Math.min(1, village.villagers().size() / (double) tuning.fullRentAt()));
    }

    private void pay(LocalStore s, long cents) {
        if (cents > 0 && s.shop.takeFromTill(cents)) village.payVillager(s.keeper, cents, Diary.Kind.TRADE);
    }

    private long workingCapital(LocalStore s) {
        double cost = 0;
        for (var use : dailyUse().entrySet()) {
            Good g = catalog.good(use.getKey());
            if (!s.shop.covers(g.sector())) continue;
            cost += use.getValue() * share(s) * g.baseValue() * (tuning.importEvery() + 1);
        }
        return Math.round(Math.max(cost, rent()));
    }

    /** A line of goods with fewer shops open for it than the village has room for leaves a gap. */
    private void countGaps(VillageDayReport report) {
        for (int i = 0; i < LINES.size(); i++) {
            Set<String> line = LINES.get(i);
            long before = LINES.subList(0, i).stream().filter(line::equals).count();
            long selling = village.shops().stream().filter(s -> line.stream().anyMatch(s::covers)
                    && s.isOpenForBusiness() && !s.storedGoods().isEmpty()).count();
            boolean wanted = report.wanted().entrySet().stream()
                    .anyMatch(e -> e.getValue() > 0 && line.contains(catalog.good(e.getKey()).sector()));
            if (i >= room() || selling > before) gaps.remove(i);
            else if (wanted) gaps.merge(i, 1, Integer::sum);
        }
    }

    /**
     * Somebody with savings opens a store where there is a gap, if the village has room for one more. When nobody
     * sells food at all, it is urgent: the town hall puts in what they are short of (mutual aid).
     */
    Optional<LocalStore> fillGap(int day, Predicate<UUID> canKeep, RandomGenerator random) {
        if (stores.size() >= room()) return Optional.empty();
        for (int i = 0; i < room(); i++) {
            boolean urgent = i == 0;
            if (gaps.getOrDefault(i, 0) < (urgent ? tuning.urgentGapDays() : tuning.gapDays())) continue;
            Optional<Villager> keeper = candidates(canKeep).filter(v -> v.purse() >= tuning.openingCost()).findFirst();
            if (keeper.isEmpty() && urgent) keeper = candidates(canKeep).max(Comparator.comparingLong(Villager::purse));
            if (keeper.isEmpty()) continue;
            long own = Math.min(keeper.get().purse(), tuning.openingCost());
            if (!village.takeFromTreasury(tuning.openingCost() - own)) continue;
            village.spend(keeper.get().id(), own);
            gaps.remove(i);
            return Optional.of(open(LINES.get(i), keeper.get(), day, tuning.openingCost(), random));
        }
        return Optional.empty();
    }

    /** Closes for good. The keeper, if still here, takes what is left in the till and goes back to their trade. */
    void close(LocalStore s) {
        long left = s.shop.emptyTill();
        if (s.keeper != null && village.villager(s.keeper).isPresent()) {
            village.release(s.keeper);
            village.payVillager(s.keeper, left, Diary.Kind.TRADE);
        } else {
            village.addToTreasury(left);
        }
        stores.remove(s);
        gaps.clear();
        village.removeShop(s.id());
    }

    /** The store passes to this person, who leaves their trade for it. */
    void passTo(LocalStore s, UUID keeper) {
        s.keeper = keeper;
        s.auctionEnds = -1;
        s.shop.setPremises(true);
        village.employ(keeper, s.id(), true);
    }

    /** Nobody inherits it: the town hall puts it up for sale, closed meanwhile. */
    void putUpForSale(LocalStore s, int day) {
        s.keeper = null;
        s.auctionEnds = day + tuning.auctionDays();
        s.shop.setPremises(false);
    }

    /** The auction: whoever has most to spare buys it, till and stock included; the town hall keeps the money. */
    Optional<UUID> auction(LocalStore s, Predicate<UUID> canKeep, RandomGenerator random) {
        Optional<Villager> buyer = candidates(canKeep).filter(v -> v.purse() >= tuning.auctionPrice())
                .max(Comparator.comparingLong(Villager::purse));
        buyer.ifPresent(v -> {
            village.spend(v.id(), tuning.auctionPrice());
            village.addToTreasury(tuning.auctionPrice());
            s.markup = markup(random);
            passTo(s, v.id());
        });
        return buyer.map(Villager::id);
    }

    /** Puts back a saved store. */
    void restore(LocalStore s) {
        stores.add(s);
        village.addShop(s.shop);
    }
}
