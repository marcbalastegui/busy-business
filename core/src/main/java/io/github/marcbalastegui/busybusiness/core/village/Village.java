package io.github.marcbalastegui.busybusiness.core.village;

import io.github.marcbalastegui.busybusiness.core.econ.Catalog;
import io.github.marcbalastegui.busybusiness.core.econ.Need;
import io.github.marcbalastegui.busybusiness.core.econ.Tuning;
import io.github.marcbalastegui.busybusiness.core.market.Lonja;
import io.github.marcbalastegui.busybusiness.core.shop.Shop;
import io.github.marcbalastegui.busybusiness.core.shop.ShopDayLedger;

import io.github.marcbalastegui.busybusiness.core.town.Storms;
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
    /** The food need: met with bread or with any other food of the catalogue, counted in meals. */
    public static final String FOOD = "minecraft:bread";
    /** The profession of a villager without a trade (and of any trade the catalog does not know yet). */
    public static final String JOBLESS = "minecraft:none";

    private static final String UMBRELLA = io.github.marcbalastegui.busybusiness.core.econ.DefaultCatalog.UMBRELLA,
            SCARF = io.github.marcbalastegui.busybusiness.core.econ.DefaultCatalog.SCARF, ROOF = "minecraft:cobblestone";
    /** What a home has against coughs and cuts. */
    private static final List<String> REMEDIES = List.of(io.github.marcbalastegui.busybusiness.core.econ.DefaultCatalog.BANDAGE,
            io.github.marcbalastegui.busybusiness.core.econ.DefaultCatalog.SYRUP, io.github.marcbalastegui.busybusiness.core.econ.DefaultCatalog.OINTMENT);
    /** What stays at home even if their trade has no need of it. */
    static final List<String> KEPT = List.of(UMBRELLA, SCARF, REMEDIES.get(0), REMEDIES.get(1), REMEDIES.get(2),
            io.github.marcbalastegui.busybusiness.core.econ.DefaultCatalog.COCOA, io.github.marcbalastegui.busybusiness.core.econ.DefaultCatalog.MELON,
            io.github.marcbalastegui.busybusiness.core.econ.DefaultCatalog.FEATHER, io.github.marcbalastegui.busybusiness.core.econ.DefaultCatalog.RED_DYE,
            io.github.marcbalastegui.busybusiness.core.econ.DefaultCatalog.BLUE_DYE);
    /** Before a storm the larder is filled this much; chance of staying in; and of losing the umbrella (a proposal). */
    private static final double STORM_LARDER = 1.5, STAY_IN = 0.6, UMBRELLA_BREAKS = 0.35;

    /** Prices up to this much above the cheapest are as good as the same (provisional). */
    private static final double SIMILAR_PRICE = 1.10;

    private final String name;
    private final Catalog catalog;
    private final Tuning tuning;
    private final Lonja lonja;
    private final List<Villager> villagers = new ArrayList<>();
    private final List<Shop> shops = new ArrayList<>();
    private int day;
    private long treasury;
    private long publicWorksSpent;
    /** The village tax as the laws have it: 1 as the tuning says (DESIGN.md 6, "Elecciones y leyes"). */
    private double taxFactor = 1;
    /** What is spent on extras, over the usual: less while the village is afraid (after a raid). */
    private double thrift = 1;
    private long luxurySpent;
    private WorksSupplier worksSupplier = budget -> { };
    /** How well each villager works today, 0..1 of their trade's income: hunger and bad nights lower it. */
    private java.util.function.ToDoubleFunction<Villager> workFactor = v -> 1;
    private boolean fieldsFeed = true;
    /** Set each day by who knows the date: it is not saved. */
    /** What they go out with in a storm: an umbrella or, in the desert, a scarf. */
    private String cover = UMBRELLA;
    private Storms.Weather weather = Storms.Weather.FAIR;
    /** Today, larders are filled this many times as much (market day, DESIGN.md 6). Back to 1 after the day. */
    private double stockUp = 1;
    /** People from nearby villages who come to shop today, and what each brings (market day). */
    private int visitors;
    private long visitorPurse;
    private long visitorsSpent;
    /**
     * Shops each villager already went to today at their counter, with the player there (DESIGN.md 4.3): the day's
     * shopping does not take them there again. Not saved: after a restart, at worst a villager goes twice in a day.
     */
    private final Map<UUID, java.util.Set<UUID>> visitedToday = new HashMap<>();
    /** What villagers bought at a counter today: it counts as wanted for the lonja at the end of the day. */
    private final Map<String, Double> boughtAtCounter = new HashMap<>();

    /** The villagers players follow with the magnifier: one diary per player (DESIGN.md 5). Saved on their own. */
    private final Map<UUID, Diary> diaries = new LinkedHashMap<>();
    /** The time diaries write down: that of a visit to a counter; the rest is settled when the day closes. */
    private int clock = Diary.NIGHT;
    /** The first thing they did not get in the visit to a counter that is going on, and why. */
    private Diary.Kind why;
    private String what;

    /**
     * What a visit to a counter came to: the units bought of each good, and whether the customer left without
     * something they wanted from this shop (too dear, out of stock, or a shop they no longer trust).
     *
     * @param why  what kept them from the first thing they did not get, or null
     * @param what that thing, or null
     */
    public record CounterVisit(Map<String, Integer> bought, boolean disappointed, Diary.Kind why, String what) {
        public CounterVisit(Map<String, Integer> bought, boolean disappointed) { this(bought, disappointed, null, null); }

        public boolean boughtSomething() { return !bought.isEmpty(); }
    }

    /** Someone in the village who sells material for the public works (the quarry, DESIGN.md 5). */
    @FunctionalInterface
    public interface WorksSupplier {
        /** Sells up to {@code budget} cents of material, if it has any. */
        void sell(long budget);
    }

    /** What villagers can get for a need at a shop: the good, its price and how much of the need a unit covers. */
    private record Offer(Shop shop, String good, long price, double covers) {}

    public Village(String name, Catalog catalog, Tuning tuning) {
        this.name = name;
        this.catalog = catalog;
        this.tuning = tuning;
        this.lonja = new Lonja(catalog, tuning);
        // A village starts with its treasury at the reserve: grants come out of it (DESIGN.md 3).
        this.treasury = tuning.treasuryReserve();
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

    public void setWorksSupplier(WorksSupplier supplier) { this.worksSupplier = supplier; }

    public void setWorkFactor(java.util.function.ToDoubleFunction<Villager> factor) { this.workFactor = factor; }

    /** One villager gives another some of the food they have at home (DESIGN.md 6, mutual aid). */
    public boolean shareFood(UUID from, UUID to, double meals) {
        Villager giver = villager(from).orElseThrow(), taker = villager(to).orElseThrow();
        if (meals <= 0 || giver.atHome(FOOD) < meals) return false;
        giver.receive(FOOD, -meals);
        taker.receive(FOOD, meals);
        return true;
    }

    /** Money from one purse to another (an inheritance, a collection). Returns what was really given. */
    public long give(UUID from, UUID to, long cents) {
        Villager giver = villager(from).orElseThrow(), taker = villager(to).orElseThrow();
        long given = Math.max(0, Math.min(cents, giver.purse()));
        giver.pay(given);
        taker.earn(given);
        return given;
    }

    /** A villager puts their own money into something. Returns false (and takes nothing) if they are short. */
    public boolean spend(UUID villagerId, long cents) {
        Villager v = villager(villagerId).orElseThrow();
        if (cents < 0 || v.purse() < cents) return false;
        v.pay(cents);
        return true;
    }

    /**
     * What today is like (Marc, 25 Dec). The day before a storm they fill the larder, and half of them want an umbrella
     * if they have none; that day fewer go out to buy; the day after, some have a roof to mend.
     */
    public void setWeather(Storms.Weather weather) {
        // Whoever had done their shopping goes out again when they hear of it.
        if (weather == Storms.Weather.WARNED && this.weather != weather) visitedToday.clear();
        this.weather = weather;
        for (Villager v : villagers) {
            int kind = Math.floorMod(v.id().hashCode(), 6);
            boolean umbrella = kind < 3 && (weather == Storms.Weather.WARNED || weather == Storms.Weather.STORM);
            boolean roof = kind % 3 == 0 && weather == Storms.Weather.AFTER;
            String good = umbrella ? cover : roof && cover.equals(UMBRELLA) ? ROOF : null;
            if (weather == Storms.Weather.FAIR && !v.needsGood(ROOF)) v.useUp(ROOF); // it is on the roof
            v.setExtras(good == null || !sold(good) || v.needsGood(good) ? List.of()
                    : List.of(new Need(good, umbrella ? 1 : 8, 1, 40)));
        }
    }

    public Storms.Weather weather() { return weather; }

    private int remedyDays = 20;

    /**
     * Whoever has something to spare wants one of each remedy at home: where there is a doctor to tell them, or a shop that
     * sells them. The last thing they buy, after what they eat and work with.
     */
    public void setRemedies(boolean doctor, int days, long purse) {
        remedyDays = Math.max(1, days);
        List<Need> kit = REMEDIES.stream().filter(this::sold)
                .filter(g -> doctor || shops.stream().anyMatch(s -> s.sells(g) && s.covers(catalog.good(g).sector())))
                .map(g -> new Need(g, 1, 1, 20)).toList();
        for (Villager v : villagers) v.setRemedies(v.purse() < purse ? List.of() : kit);
    }

    /** Uses one of these from their home, if there is one. */
    boolean takeRemedy(Villager v, String good) {
        if (v.atHome(good) < 1) return false;
        v.receive(good, -1);
        return true;
    }

    public boolean useRemedy(UUID id, String good) { return villager(id).filter(v -> takeRemedy(v, good)).isPresent(); }

    /** The coughs and cuts of every day: each remedy lasts so many days, not the same ones in every home. */
    private void useRemedies() {
        for (Villager v : villagers) {
            for (int i = 0; i < REMEDIES.size(); i++) {
                if (Math.floorMod(v.id().hashCode() + i * 7 + day, remedyDays) == 0) takeRemedy(v, REMEDIES.get(i));
            }
        }
    }

    /** The treasury buys up to so many units, the cheapest first and none too dear, and keeps at least {@code keep}. Returns how many. */
    public int buyForTheVillage(String good, int units, double dearest, long keep) {
        int got = 0;
        long most = Math.round(fairPrice(good) * dearest);
        while (got < units) {
            Optional<Shop> s = shops.stream().filter(x -> offerOf(x, good).filter(p -> p <= most).isPresent())
                    .min(Comparator.comparingLong(x -> offerOf(x, good).orElseThrow()));
            if (s.isEmpty()) return got;
            long price = offerOf(s.get(), good).orElseThrow();
            if (treasury - price < keep) return got;
            s.get().sell(good, 1);
            treasury -= price;
            got++;
        }
        return got;
    }

    /** The same with food, whatever there is, in whole meals. */
    public int buyMeals(int meals, double dearest, long keep) {
        double got = 0;
        for (var f : catalog.foods()) {
            // Two halves make a meal: an odd one is not bought.
            int units = (int) Math.round((meals - Math.floor(got)) / f.meals());
            if (units <= 0) break;
            got += buyForTheVillage(f.id(), units, dearest, keep) * f.meals();
        }
        return (int) Math.floor(got);
    }

    /** A meal somebody gives them. */
    public boolean serve(UUID id) {
        villager(id).ifPresent(v -> v.receive(FOOD, 1));
        return villager(id).isPresent();
    }

    /** A village of the desert: its storms are of sand. */
    public void setDry(boolean dry) { cover = dry ? SCARF : UMBRELLA; }

    /** How much more than usual they want at home of this: the day before a storm, food (at the counters too: Marc, 27 Dec). */
    private double larder(String good) { return good.equals(FOOD) && weather == Storms.Weather.WARNED ? STORM_LARDER : 1; }

    /** Whether this neighbour has an umbrella. */
    public boolean hasUmbrella(UUID id) { return villager(id).filter(v -> v.atHome(UMBRELLA) >= 1).isPresent(); }

    /** Whether they have what is worn here in a storm. */
    public boolean hasCover(UUID id) { return villager(id).filter(v -> v.atHome(cover) >= 1).isPresent(); }

    private boolean sold(String good) { return catalog.goods().stream().anyMatch(g -> g.id().equals(good)); }

    /** Whether those who make food still get their own from the fields: not in a drought. */
    public void setFieldsFeed(boolean fieldsFeed) { this.fieldsFeed = fieldsFeed; }

    /**
     * Market day (DESIGN.md 6): for the next day only, the neighbours fill their larders {@code stockUp} times as much,
     * and {@code count} people from nearby villages come with {@code purse} each to spend. Their money comes from
     * outside: it is the village's gain.
     */
    public void setMarketDay(double stockUp, int count, long purse) {
        this.stockUp = Math.max(1, stockUp);
        this.visitors = Math.max(0, count);
        this.visitorPurse = Math.max(0, purse);
    }

    /** Everything visitors from other villages have spent here, in cents. */
    public long visitorsSpent() { return visitorsSpent; }

    /** Meals a day this villager gives to children. */
    public void setChildrenMeals(UUID villagerId, double mealsPerDay) {
        villager(villagerId).ifPresent(v -> v.setChildrenMeals(mealsPerDay));
    }

    /** A villager takes another trade, keeping their purse, opinions and what they still need at home. */
    public void changeTrade(UUID villagerId, String professionId) {
        var profession = catalog.profession(professionId)
                .orElseThrow(() -> new IllegalArgumentException("Unknown profession " + professionId));
        villagers.replaceAll(v -> v.id().equals(villagerId) ? Villager.restore(v.snapshot(), profession) : v);
    }

    /** The trade of those without a trade. */
    public io.github.marcbalastegui.busybusiness.core.econ.Profession jobless() {
        return catalog.profession(JOBLESS).orElseThrow();
    }

    public void addVillager(Villager villager) { villagers.add(villager); }
    public void addShop(Shop shop) { shops.add(shop); }
    /** A villager died or moved away. */
    public void removeVillager(UUID id) { villagers.removeIf(v -> v.id().equals(id)); }
    /** A shop closed for good (its counter was broken). */
    public void removeShop(UUID id) { shops.removeIf(s -> s.id().equals(id)); }

    /** What to save: everything but the shops, which are saved on their own. */
    public io.github.marcbalastegui.busybusiness.core.save.VillageState snapshot() {
        return new io.github.marcbalastegui.busybusiness.core.save.VillageState(name, day, treasury, publicWorksSpent,
                luxurySpent, lonja.prices(), villagers.stream().map(Villager::snapshot).toList());
    }

    /**
     * Rebuilds a saved village (without shops: add them back with {@link #addShop}). A villager whose profession
     * is not in the catalog comes back jobless ({@code minecraft:none}).
     */
    public static Village restore(io.github.marcbalastegui.busybusiness.core.save.VillageState s, Catalog catalog,
                                  Tuning tuning) {
        Village v = new Village(s.name(), catalog, tuning);
        v.day = s.day();
        v.treasury = s.treasury();
        v.publicWorksSpent = s.publicWorksSpent();
        v.luxurySpent = s.luxurySpent();
        v.lonja.restore(s.lonja());
        for (var vs : s.villagers()) {
            var profession = catalog.profession(vs.professionId())
                    .or(() -> catalog.profession(JOBLESS)).orElseThrow();
            v.villagers.add(Villager.restore(vs, profession));
        }
        return v;
    }

    /**
     * This player follows this villager from now until the day closes, instead of whoever they followed before.
     *
     * @param time minutes since midnight
     */
    public Diary follow(UUID player, UUID villagerId, int time) {
        Villager v = villager(villagerId).orElseThrow(() -> new IllegalArgumentException("Unknown villager " + villagerId));
        Diary d = new Diary(player, villagerId, day + 1, time, v.purse());
        diaries.put(player, d);
        return d;
    }

    /** The diary of whoever this player follows, or followed last. */
    public Optional<Diary> diary(UUID player) { return Optional.ofNullable(diaries.get(player)); }

    /** The player stops following whoever they followed in this village. */
    public void forgetDiary(UUID player) { diaries.remove(player); }

    public List<Diary> diaries() { return List.copyOf(diaries.values()); }

    /** Puts back saved diaries. */
    public void restoreDiaries(List<io.github.marcbalastegui.busybusiness.core.save.DiaryState> saved) {
        diaries.clear();
        for (var s : saved) diaries.put(s.follower(), Diary.restore(s));
    }

    private void note(Villager v, Diary.Kind kind, String good, int units, Shop shop, long cents) {
        if (kind.leftEmpty() && why == null) {
            why = kind;
            what = good;
        }
        for (Diary d : diaries.values()) {
            if (d.villager().equals(v.id())) {
                d.add(new Diary.Entry(clock, kind, good, units, shop == null ? null : shop.id(), cents));
            }
        }
    }

    public Optional<Villager> villager(UUID id) {
        return villagers.stream().filter(v -> v.id().equals(id)).findFirst();
    }

    /**
     * A business pays a villager for what they supplied (DESIGN.md 4.8): the money goes to their purse,
     * minus the village tax, like any income.
     */
    /** What a thief takes goes straight into their purse, without tax (DESIGN.md 6, "Delitos"). */
    public void pocket(UUID villagerId, long cents) {
        if (cents > 0) villager(villagerId).ifPresent(v -> v.earn(cents));
    }

    /** Takes up to this much from a villager's purse (a fine, what they stole). Returns what was taken. */
    public long takeFromPurse(UUID villagerId, long cents) {
        Optional<Villager> v = villager(villagerId);
        if (v.isEmpty() || cents <= 0) return 0;
        long taken = Math.min(cents, v.get().purse());
        v.get().pay(taken);
        return taken;
    }

    /** Goods a villager carries home (what they stole). */
    public void carryHome(UUID villagerId, String good, double units) {
        if (units > 0) villager(villagerId).ifPresent(v -> v.receive(good, units));
    }

    /** Money the town hall collects (land, rent, taxes): it goes into the treasury (DESIGN.md 4.6). */
    public void addToTreasury(long cents) {
        if (cents < 0) throw new IllegalArgumentException("cents must not be negative");
        treasury += cents;
    }

    /** The town hall pays something out of the treasury. Returns false (and does nothing) if it is short. */
    public boolean takeFromTreasury(long cents) {
        if (cents < 0 || cents > treasury) return false;
        treasury -= cents;
        return true;
    }

    public void payVillager(UUID villagerId, long cents, Diary.Kind why) {
        if (cents <= 0) return;
        Villager v = villager(villagerId).orElseThrow(() -> new IllegalArgumentException("Unknown villager " + villagerId));
        long tax = Math.round(cents * tuning.taxRate() * taxFactor);
        v.earn(cents - tax);
        note(v, why, null, 0, null, cents - tax);
        treasury += tax;
    }

    /**
     * A company takes this villager on (DESIGN.md 4.10). Full time, their wage replaces what their trade earned;
     * part time, it comes on top.
     */
    public void employ(UUID villagerId, UUID employer, boolean fullTime) {
        Villager v = villager(villagerId).orElseThrow(() -> new IllegalArgumentException("Unknown villager " + villagerId));
        if (v.employer() != null) throw new IllegalArgumentException("This villager already works for someone");
        v.setEmployer(employer, fullTime);
    }

    /** The villager stops working for their company and goes back to their trade. */
    public void release(UUID villagerId) {
        villager(villagerId).ifPresent(v -> v.setEmployer(null, false));
    }

    /**
     * The shop's reputation, -100..+100: the average opinion of the villagers who have dealt with it.
     * Villagers who never set foot in it (a farmer who eats their own bread) do not count.
     */
    public double reputationOf(UUID shopId) {
        return villagers.stream().filter(v -> v.opinions().containsKey(shopId))
                .mapToDouble(v -> v.opinionOf(shopId)).average().orElse(0);
    }

    /**
     * Whether this villager would go to this shop now: they have not been there today and they lack something
     * the shop's licence covers (and that they do not make themselves). For choosing who walks up to a counter.
     */
    public boolean wantsFrom(UUID villagerId, Shop shop) {
        Optional<Villager> found = villager(villagerId);
        if (found.isEmpty() || !shops.contains(shop) || !shop.isOpenForBusiness()) return false;
        Villager v = found.get();
        if (visitedToday.getOrDefault(v.id(), java.util.Set.of()).contains(shop.id())) return false;
        if (v.opinionOf(shop.id()) <= tuning.boycottOpinion()) return false;
        return lacks(villagerId).stream().anyMatch(good -> shop.covers(catalog.good(good).sector()));
    }

    /** The goods this villager is short of at home and has to buy, the most pressing first. */
    public List<String> lacks(UUID villagerId) {
        return villager(villagerId).map(v -> wants(v).stream()
                .filter(n -> !selfSupplies(v, n.goodId()) && n.targetStock() * larder(n.goodId()) - v.atHome(n.goodId()) >= 1)
                .sorted(Comparator.comparingInt(Need::priority).reversed()).map(Need::goodId).toList()).orElse(List.of());
    }

    /**
     * What the homes of the village are short of and no shop has on sale, in units of each need (food in meals,
     * under the bread's id, whatever food is on sale).
     */
    public Map<String, Integer> shortages() {
        Map<String, Integer> out = new LinkedHashMap<>();
        missingAtHome().forEach((good, missing) -> {
            int n = (int) Math.floor(missing - onSaleFor(good));
            if (n >= 1) out.put(good, n);
        });
        return out;
    }

    /** What the shops have on sale beyond what the homes of the village are short of, in units of each good. */
    public Map<String, Integer> leftovers() {
        Map<String, Double> missing = missingAtHome();
        Map<String, Integer> out = new LinkedHashMap<>();
        countOffered().forEach((good, units) -> {
            boolean food = catalog.foods().stream().anyMatch(f -> f.id().equals(good));
            String need = food ? FOOD : good;
            double spare = (onSaleFor(need) - missing.getOrDefault(need, 0.0)) / (food ? catalog.good(good).meals() : 1);
            int n = (int) Math.min(units, Math.floor(spare));
            if (n >= 1) out.put(good, n);
        });
        return out;
    }

    /** Whole units each need is short of, over all the homes that have to buy it. */
    private Map<String, Double> missingAtHome() {
        Map<String, Double> out = new LinkedHashMap<>();
        for (Villager v : villagers) {
            for (Need n : wants(v)) {
                double missing = Math.floor(n.targetStock() - v.atHome(n.goodId()));
                if (!selfSupplies(v, n.goodId()) && missing >= 1) out.merge(n.goodId(), missing, Double::sum);
            }
        }
        return out;
    }

    /** All they would buy today. */
    private List<Need> wants(Villager v) {
        List<Need> treats = treats(v);
        if (treats.isEmpty()) return v.wants();
        List<Need> out = new ArrayList<>(v.wants());
        out.addAll(treats);
        return out;
    }

    /** What they would treat themselves to: only what is on sale, and with what they have over their savings. */
    private List<Need> treats(Villager v) {
        if (v.purse() <= v.cushion(tuning.cushionDays())) return List.of();
        return catalog.treats(v.profession().id()).stream()
                .filter(n -> shops.stream().anyMatch(s -> offerOf(s, n.goodId()).isPresent())).toList();
    }

    /** What is on sale for a need: for food, the meals of every food. */
    private double onSaleFor(String need) {
        Map<String, Integer> offered = countOffered();
        if (!need.equals(FOOD)) return offered.getOrDefault(need, 0);
        return catalog.foods().stream().mapToDouble(f -> offered.getOrDefault(f.id(), 0) * f.meals()).sum();
    }

    /** A visit at a time of day (minutes since midnight), for the diaries. */
    public CounterVisit visitCounter(UUID villagerId, Shop shop, RandomGenerator random, int time) {
        clock = time;
        try {
            return visitCounter(villagerId, shop, random);
        } finally {
            clock = Diary.NIGHT;
        }
    }

    /**
     * A villager buys at a counter while the player is there (DESIGN.md 4.3, the hybrid purchases): the same
     * choices as the day's shopping, but only at this shop, now. It counts as their visit to the shop for today,
     * and what they take home is not bought again in the evening.
     */
    public CounterVisit visitCounter(UUID villagerId, Shop shop, RandomGenerator random) {
        Optional<Villager> found = villager(villagerId);
        if (found.isEmpty() || !shops.contains(shop) || !shop.isOpenForBusiness()) {
            return new CounterVisit(Map.of(), false);
        }
        Villager v = found.get();
        if (!visitedToday.computeIfAbsent(v.id(), k -> new java.util.HashSet<>()).add(shop.id())) {
            return new CounterVisit(Map.of(), false);
        }
        Map<String, Integer> bought = new HashMap<>();
        Map<String, Double> unserved = new HashMap<>();
        why = null;
        what = null;
        goShopping(v, new HashMap<>(), bought, unserved, random, shop);
        bought.forEach((good, n) -> boughtAtCounter.merge(good, (double) n, Double::sum));
        boolean disappointed = unserved.keySet().stream().anyMatch(g -> shop.covers(catalog.good(g).sector()));
        return new CounterVisit(Map.copyOf(bought), disappointed, why, what);
    }

    /**
     * A meal at an eating house (Marc, 26 Dec): paid from their purse into its till, and what they eat there they do not
     * eat at home. Returns the cents, or 0 (and nothing changes) if they are short or there is not enough of it.
     */
    public long eatOut(UUID villagerId, Shop shop, String good, int units, double meals, int time) {
        Optional<Villager> v = villager(villagerId);
        long cents = shop.offer(good).orElse(0L) * units;
        if (v.isEmpty() || cents <= 0 || units <= 0 || shop.stockOf(good) < units || v.get().purse() < cents) return 0;
        shop.sell(good, units);
        v.get().pay(cents);
        v.get().receive(FOOD, meals * units);
        shop.today().recordCustomer(villagerId);
        clock = time;
        note(v.get(), Diary.Kind.BOUGHT, good, units, shop, -cents);
        clock = Diary.NIGHT;
        return cents;
    }

    /** Runs one game day. The random generator makes it reproducible: same seed, same result. */
    public VillageDayReport simulateDay(RandomGenerator random) {
        day++;
        Map<String, Double> wanted = new HashMap<>(boughtAtCounter);
        Map<String, Integer> bought = new HashMap<>();
        Map<String, Double> unserved = new HashMap<>();
        Map<String, Integer> offered = countOffered();

        for (Villager v : villagers) {
            if (v.worksFullTime()) continue; // paid a wage by their employer instead (DESIGN.md 4.10)
            double spread = 1 + (random.nextDouble() * 2 - 1) * tuning.incomeSpread();
            long income = Math.round(v.profession().dailyIncome() * spread * workFactor.applyAsDouble(v));
            long tax = Math.round(income * tuning.taxRate() * taxFactor);
            v.earn(income - tax);
            if (income - tax > 0) note(v, Diary.Kind.TRADE, null, 0, null, income - tax);
            treasury += tax;
        }

        List<Villager> order = new ArrayList<>(villagers);
        Collections.shuffle(order, new java.util.Random(random.nextLong()));
        boolean storm = weather == Storms.Weather.STORM;
        for (Villager v : order) {
            // In the storm, whoever has no umbrella and still has something to eat may well stay in.
            if (storm && v.atHome(cover) < 1 && v.atHome(FOOD) >= 1 && random.nextDouble() < STAY_IN) continue;
            goShopping(v, wanted, bought, unserved, random, null);
        }
        for (int i = 0; i < (storm ? visitors / 2 : visitors); i++) visit(bought, random);
        stockUp = 1;
        visitors = 0;

        int hungry = 0;
        for (Villager v : villagers) {
            v.consumeDay(FOOD);
            for (Need n : catalog.treats(v.profession().id())) v.useSome(n);
            if (v.daysWithoutFood() > 0) hungry++;
            spendOnLuxuries(v);
        }
        useRemedies();

        if (storm) {
            // The wind takes some umbrellas: there will be somebody to sell the next one to.
            for (Villager v : villagers) if (v.atHome(cover) >= 1 && random.nextDouble() < UMBRELLA_BREAKS) v.useUp(cover);
        }

        // Night: perishable goods past their shelf life go out of the shops' storerooms.
        for (Shop s : shops) s.discardExpired(catalog::shelfLife);

        settleOpinions();
        payPublicWorks();
        lonja.update(wanted, offered);
        diaries.values().forEach(Diary::close);
        visitedToday.clear();
        boughtAtCounter.clear();
        long avgPurse = villagers.isEmpty() ? 0
                : Math.round(villagers.stream().mapToLong(Villager::purse).average().orElse(0));
        return new VillageDayReport(day, wanted, bought, unserved, avgPurse, hungry);
    }

    /**
     * One villager's shopping. With {@code only}, they are standing at that shop's counter: no other shop is
     * looked at, and someone is there to serve them.
     */
    private void goShopping(Villager v, Map<String, Double> wanted, Map<String, Integer> bought,
                            Map<String, Double> unserved, RandomGenerator random, Shop only) {
        // Each customer passes by each shop once a day: whether there is anyone at the counter is drawn
        // once per shop (and only for shops not attended all day, so attended shops use no randomness).
        // Likewise whether they pass by at all: shops far from the square see fewer customers (DESIGN.md 4.7).
        Map<UUID, Boolean> openForMe = new HashMap<>();
        Map<UUID, Boolean> passesBy = new HashMap<>();
        // A shop they already went to today at its counter is not gone to again.
        java.util.Set<UUID> been = visitedToday.getOrDefault(v.id(), java.util.Set.of());
        java.util.function.Predicate<Shop> reaches = only != null ? s -> s == only
                : s -> !been.contains(s.id()) && (s.reach() >= 1
                || passesBy.computeIfAbsent(s.id(), k -> random.nextDouble() < s.reach()));
        java.util.function.Predicate<Shop> attended = only != null ? s -> true
                : s -> s.attendance() >= 1
                || openForMe.computeIfAbsent(s.id(), k -> random.nextDouble() < s.attendance());
        java.util.function.Predicate<Shop> isOpen = s -> reaches.test(s) && attended.test(s);
        List<Need> treats = treats(v), needs = new ArrayList<>(v.wants());
        needs.addAll(treats);
        needs.sort(Comparator.comparingInt(Need::priority).reversed());
        for (Need need : needs) {
            String good = need.goodId();
            double have = v.atHome(good);
            // On market day they fill the larder for the week; tools and materials are bought when they are needed.
            double missing = need.targetStock() * (only == null && good.equals(FOOD) ? Math.max(stockUp, larder(good)) : larder(good)) - have;
            if (only != null && (selfSupplies(v, good) || !only.covers(catalog.good(good).sector()))) continue;
            if (selfSupplies(v, good)) {
                // Producers cover their own needs first (the farmer eats their own bread): no shop involved.
                if (missing > 0) v.receive(good, (int) Math.ceil(missing));
                continue;
            }
            if (missing < 1) continue;
            boolean treat = treats.contains(need), urgent = !treat && have < need.unitsPerDay();

            for (Shop s : shops) {
                String listed = listedFor(s, need);
                if (listed != null && s.covers(catalog.good(good).sector()) && s.isOpenForBusiness() && reaches.test(s) && !attended.test(s)) {
                    // Nobody at the counter: no change of opinion, as on holidays (DESIGN.md 4.10).
                    s.today().recordMissed(listed, ShopDayLedger.Missed.CLOSED);
                    s.today().recordReaction(ShopDayLedger.Reaction.FOUND_CLOSED, listed, v.profession().id());
                    note(v, Diary.Kind.CLOSED, listed, 0, s, 0);
                    s.today().recordCustomer(v.id());
                }
            }
            Optional<Offer> chosen = chooseOffer(v, need, urgent, isOpen);
            if (chosen.isEmpty()) {
                if (treat) continue; // they do without, and hold it against nobody
                int want = (int) Math.floor(missing);
                wanted.merge(good, (double) want, Double::sum);
                unserved.merge(good, (double) want, Double::sum);
                noteNobodyServed(v, need, isOpen);
                continue;
            }
            // From here on, the good they chose (for food, maybe carrots instead of bread) and its own units.
            Shop shop = chosen.get().shop();
            good = chosen.get().good();
            long price = chosen.get().price();
            double covers = chosen.get().covers();
            int want = (int) Math.floor(missing / covers);
            wanted.merge(good, (double) want, Double::sum);
            long reference = lonja.price(good);
            long fair = fairPrice(good);
            boolean regular = v.opinionOf(shop.id()) >= tuning.regularOpinion();
            if (price > maxPriceFor(v, need, chosen.get(), urgent)) {
                unserved.merge(good, (double) want, Double::sum);
                shop.today().recordMissed(good, ShopDayLedger.Missed.TOO_EXPENSIVE);
                shop.today().recordReaction(ShopDayLedger.Reaction.TOO_EXPENSIVE, good, v.profession().id());
                note(v, Diary.Kind.TOO_DEAR, good, 0, shop, 0);
                shop.today().recordCustomer(v.id());
                v.changeOpinion(shop.id(), tuning.tooExpensiveOpinion());
                continue;
            }
            // Paying above the reference price: only buy a couple of days' worth (regulars fill up anyway).
            if (price > reference && !regular) {
                want = Math.min(want, Math.max(1, (int) Math.ceil(need.unitsPerDay() * tuning.overpricedDays() / covers)));
            }
            int affordable = (int) Math.min(want, v.purse() / price);
            if (affordable <= 0) {
                shop.today().recordCustomer(v.id()); // came, but could not pay for even one
                note(v, Diary.Kind.NO_MONEY, good, 0, shop, 0);
                unserved.merge(good, (double) want, Double::sum);
                continue;
            }
            int sold = shop.sell(good, affordable);
            v.pay(sold * price);
            note(v, Diary.Kind.BOUGHT, good, sold, shop, -sold * price);
            v.receive(need.goodId(), sold * covers);
            bought.merge(good, sold, Integer::sum);
            if (sold < want) unserved.merge(good, (double) (want - sold), Double::sum);
            judgeDeal(v, shop, good, price, fair);
        }
    }

    /**
     * Somebody from a nearby village on market day: a few things that catch their eye, at a fair enough price, from
     * whichever shop has them cheapest. They hold no opinion of the shops: they do not live here.
     */
    private void visit(Map<String, Integer> bought, RandomGenerator random) {
        long purse = visitorPurse;
        // Not food: they eat at home, and the bread is for the people who live here.
        List<String> goods = new ArrayList<>(catalog.goods().stream().filter(g -> catalog.foods().stream()
                        .noneMatch(f -> f.id().equals(g.id()))).map(g -> g.id())
                .filter(g -> shops.stream().anyMatch(s -> offerOf(s, g).isPresent())).toList());
        Collections.shuffle(goods, new java.util.Random(random.nextLong()));
        for (String good : goods.subList(0, Math.min(3, goods.size()))) {
            long most = Math.round(fairPrice(good) * tuning.normalTolerance());
            Optional<Shop> shop = shops.stream().filter(s -> offerOf(s, good).filter(p -> p <= most).isPresent())
                    .min(Comparator.comparingLong(s -> offerOf(s, good).orElseThrow()));
            if (shop.isEmpty()) continue;
            long price = shop.get().offer(good).orElseThrow();
            int units = (int) Math.min(1 + random.nextInt(3), purse / price);
            int sold = units <= 0 ? 0 : shop.get().sell(good, units);
            if (sold == 0) continue;
            purse -= sold * price;
            visitorsSpent += sold * price;
            bought.merge(good, sold, Integer::sum);
        }
    }

    /** A shop's price for a good, if it is on sale today and its licence covers the good's sector. */
    private Optional<Long> offerOf(Shop shop, String good) {
        if (!shop.covers(catalog.good(good).sector())) return Optional.empty();
        return shop.offer(good);
    }

    /** Whether this villager makes this good themselves (and so never buys it). */
    public boolean selfSupplies(Villager v, String good) {
        String trade = v.profession().id();
        // Whoever makes any food eats their own (the farm hand, carrots and potatoes).
        if (good.equals(FOOD)) return fieldsFeed && catalog.foods().stream().anyMatch(f -> catalog.makes(trade, f.id()));
        return catalog.makes(trade, good);
    }

    /** The goods that meet a need: any food for food, and otherwise only the good itself. */
    private List<String> goodsFor(Need need) {
        if (!need.goodId().equals(FOOD)) return List.of(need.goodId());
        return catalog.foods().stream().map(g -> g.id()).toList();
    }

    /** The first good for this need on a shop's price board (in stock if possible), or null. */
    private String listedFor(Shop shop, Need need) {
        List<String> listed = goodsFor(need).stream().filter(shop::sells).toList();
        return listed.stream().filter(g -> offerOf(shop, g).isPresent()).findFirst()
                .orElse(listed.isEmpty() ? null : listed.get(0));
    }

    /**
     * What a villager goes for. With several foods on sale they compete: first those at a price they accept, then
     * those in a shop they trust, then the cheapest per meal. Between equals, each villager's fancy of the day.
     */
    private Optional<Offer> chooseOffer(Villager v, Need need, boolean urgent,
                                        java.util.function.Predicate<Shop> isOpen) {
        List<Offer> offers = new ArrayList<>();
        for (String good : goodsFor(need)) {
            double covers = need.goodId().equals(FOOD) ? catalog.good(good).meals() : 1;
            chooseShop(v, good, isOpen)
                    .ifPresent(s -> offers.add(new Offer(s, good, offerOf(s, good).orElseThrow(), covers)));
        }
        return offers.stream().min(Comparator
                .comparing((Offer o) -> o.price() > maxPriceFor(v, need, o, urgent))
                .thenComparing(o -> v.opinionOf(o.shop().id()) <= tuning.distrustOpinion())
                .thenComparing(o -> !(fishDay(v) && io.github.marcbalastegui.busybusiness.core.econ.DefaultCatalog.isFish(o.good())))
                .thenComparingDouble(o -> o.price() / o.covers())
                .thenComparingInt(o -> fancy(v, o.good())));
    }

    /** One day in so many they feel like fish, each on their own day, and take it even if the bread is cheaper. */
    private static final int FISH_EVERY = 4;

    private boolean fishDay(Villager v) { return Math.floorMod(v.id().hashCode() + day, FISH_EVERY) == 0; }

    /** A villager's whim for a good today: fixed for the day, so the same seed gives the same result. */
    private int fancy(Villager v, String good) {
        long mixed = (v.id().hashCode() * 31L + day) * 31L + good.hashCode();
        return new java.util.Random(mixed).nextInt();
    }

    /**
     * Where a villager goes for a good. Shops they boycott are out. Among the rest they prefer shops
     * they do not distrust; only if none of those has it do they go to one they distrust. Cheapest wins, but
     * nobody changes shop for a few cents: at much the same price they go to the one they like best, and between
     * equals each villager has their own usual shop.
     */
    private Optional<Shop> chooseShop(Villager v, String good, java.util.function.Predicate<Shop> isOpen) {
        Comparator<Shop> usual = Comparator.comparingDouble((Shop s) -> v.opinionOf(s.id())).reversed()
                .thenComparingInt(s -> new java.util.Random(v.id().hashCode() * 31L + s.id().hashCode()).nextInt());
        List<Shop> open = shops.stream()
                .filter(s -> offerOf(s, good).isPresent())
                .filter(isOpen)
                .filter(s -> v.opinionOf(s.id()) > tuning.boycottOpinion())
                .toList();
        List<Shop> trusted = open.stream().filter(s -> v.opinionOf(s.id()) > tuning.distrustOpinion()).toList();
        List<Shop> among = trusted.isEmpty() ? open : trusted;
        long cheapest = among.stream().mapToLong(s -> offerOf(s, good).get()).min().orElse(0);
        long similar = Math.max(cheapest, Math.min(Math.round(cheapest * SIMILAR_PRICE),
                Math.round(fairPrice(good) * tuning.normalTolerance())));
        return among.stream().filter(s -> offerOf(s, good).get() <= similar).min(usual);
    }

    /** Nobody sold it to them: either nobody had it, or the only shops with it are boycotted. */
    private void noteNobodyServed(Villager v, Need need, java.util.function.Predicate<Shop> isOpen) {
        String sector = catalog.good(need.goodId()).sector();
        for (Shop s : shops) {
            if (!s.covers(sector) || !s.isOpenForBusiness() || !isOpen.test(s)) continue;
            String listed = listedFor(s, need);
            String good = listed == null ? need.goodId() : listed;
            if (offerOf(s, good).isPresent()) {
                s.today().recordMissed(good, ShopDayLedger.Missed.DISTRUST);
                s.today().recordReaction(ShopDayLedger.Reaction.WONT_COME_BACK, good, v.profession().id());
                note(v, Diary.Kind.DISTRUST, good, 0, s, 0);
                s.today().recordCustomer(v.id());
            } else {
                // "What customers asked for and you did not have" (DESIGN.md 4.9).
                s.today().recordMissed(good, ShopDayLedger.Missed.OUT_OF_STOCK);
                s.today().recordReaction(ShopDayLedger.Reaction.OUT_OF_STOCK, good, v.profession().id());
                note(v, Diary.Kind.SOLD_OUT, good, 0, s, 0);
                s.today().recordCustomer(v.id());
                if (listed != null) v.changeOpinion(s.id(), tuning.outOfStockOpinion());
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
        shop.today().recordCustomer(v.id());
        if (!isFair && v.daysWithoutFood() > 0) delta += tuning.hungryDealOpinion();
        v.changeOpinion(shop.id(), delta);
    }

    /**
     * A fair price: the higher of the reference price and the base value, so a lonja dragged down
     * by unsold stock does not make a normal price look abusive.
     */
    public long fairPrice(String good) {
        return Math.max(lonja.price(good), catalog.good(good).baseValue());
    }

    /**
     * The most a villager will pay. Anchored to the fair price. Someone who has gone hungry accepts
     * more each day (capped by Tuning.hungerToleranceCap); regular customers accept a bit more.
     */
    private long maxPriceFor(Villager v, Need need, Offer offer, boolean urgent) {
        boolean regular = v.opinionOf(offer.shop().id()) >= tuning.regularOpinion();
        long anchor = fairPrice(offer.good());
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
        long spend = Math.round(excess * tuning.luxuryRate() * thrift);
        if (spend <= 0) return;
        v.pay(spend);
        note(v, Diary.Kind.EXTRAS, null, 0, null, -spend);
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
            if (s.isOpenForBusiness()) average.put(s.id(), reputationOf(s.id()));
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

    /**
     * The treasury keeps a reserve and spends the rest on the village (walls, lamps, festivals): first on stone, if
     * a quarry sells it, so that money goes back to its workers; what is left leaves the economy.
     */
    /** The laws raise or lower the village tax (DESIGN.md 6, "Elecciones y leyes"). */
    public void setTaxFactor(double factor) { this.taxFactor = Math.max(0, factor); }

    /** What is spent on extras, over the usual (1). */
    public void setThrift(double factor) { this.thrift = Math.max(0, factor); }
    public double taxFactor() { return taxFactor; }

    /**
     * The price cap (DESIGN.md 6, "Elecciones y leyes"): no shop may sell a food dearer than this times its fair
     * price; dearer prices come down to it.
     */
    public void capFoodPrices(double factor) {
        for (Shop s : shops) {
            if (s.sector().equals(io.github.marcbalastegui.busybusiness.core.life.Stores.MEALS)) continue; // a cooked meal is no loaf
            for (var f : catalog.foods()) {
                Long price = s.prices().get(f.id());
                long cap = Math.round(fairPrice(f.id()) * factor);
                if (price != null && price > cap) s.setPrice(f.id(), cap);
            }
        }
    }

    /**
     * Help for the poor (DESIGN.md 6, "Elecciones y leyes"): the treasury buys a hungry villager a meal at the cheapest
     * shop that has food. Returns whether it could.
     */
    public boolean relieve(UUID villagerId) {
        Optional<Villager> v = villager(villagerId);
        if (v.isEmpty()) return false;
        Shop best = null;
        String good = null;
        long price = Long.MAX_VALUE;
        for (Shop s : shops) {
            for (var f : catalog.foods()) {
                Optional<Long> p = offerOf(s, f.id());
                if (p.isPresent() && p.get() < price) {
                    best = s;
                    good = f.id();
                    price = p.get();
                }
            }
        }
        if (best == null || price > treasury || best.sell(good, 1) == 0) return false;
        treasury -= price;
        v.get().receive(FOOD, catalog.good(good).meals());
        return true;
    }

    /** Public works paid now out of the treasury, as far as it goes (a player mayor orders them). Returns what was spent. */
    public long orderWorks(long cents) {
        long spent = Math.max(0, Math.min(cents, treasury));
        if (spent == 0) return 0;
        treasury -= spent;
        publicWorksSpent += spent;
        worksSupplier.sell(spent);
        return spent;
    }

    private void payPublicWorks() {
        long budget = treasury - tuning.treasuryReserve();
        if (budget <= 0) return;
        publicWorksSpent += budget;
        treasury = tuning.treasuryReserve();
        worksSupplier.sell(budget);
    }

    private Map<String, Integer> countOffered() {
        Map<String, Integer> offered = new HashMap<>();
        for (Shop s : shops) {
            for (var good : catalog.goods()) {
                if (offerOf(s, good.id()).isPresent()) offered.merge(good.id(), s.stockOf(good.id()), Integer::sum);
            }
        }
        return offered;
    }
}
