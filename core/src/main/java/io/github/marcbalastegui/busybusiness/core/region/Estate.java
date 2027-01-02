package io.github.marcbalastegui.busybusiness.core.region;

import io.github.marcbalastegui.busybusiness.core.econ.Catalog;
import io.github.marcbalastegui.busybusiness.core.econ.Good;
import io.github.marcbalastegui.busybusiness.core.econ.Money;
import io.github.marcbalastegui.busybusiness.core.life.Names;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.random.RandomGenerator;

/**
 * An estate (DESIGN.md 6, "Entre aldeas", point 6): wheat, cattle or a vegetable garden out in the country, with an
 * owner and hands. Every day it harvests, pays its hands and sends the cart with part of the harvest to the villages
 * near it, which pay for it like for their neighbours' food. The player can buy from it in bulk, sign a weekly
 * delivery to their shop, or buy the estate when it is for sale.
 */
public final class Estate {
    public enum Kind {
        WHEAT("minecraft:wheat", 8, 1 / 3.0), CATTLE("minecraft:beef", 3, 1), GARDEN("minecraft:carrot", 8, 0.5);

        public final String good;
        /** Units a hand brings in a day. */
        public final double perHand;
        /** Meals a unit makes in the villages (wheat: three make a loaf). */
        public final double meals;

        Kind(String good, double perHand, double meals) {
            this.good = good;
            this.perHand = perHand;
            this.meals = meals;
        }
    }

    /**
     * @param wage        what each hand earns a day
     * @param maxStock    units the barn holds: more spoils
     * @param cartShare   part of the stock the cart takes to the villages each day
     * @param villages    the nearest villages the cart goes to
     * @param reach       blocks: villages further are not served
     * @param bulkFactor  what the player pays at the estate, over the good's value (no shop in between)
     * @param importFactor what the villages pay for it, over its value (as for their neighbours' food)
     * @param badDays     days without paying the hands before it is put up for sale
     * @param saleChance  chance a day that the owner, getting old, sells it
     * @param pricePerHand what an estate is sold for, for each hand (plus {@link #basePrice})
     */
    public record Tuning(long wage, int maxStock, double cartShare, int villages, int reach, double bulkFactor,
                         double importFactor, int badDays, double saleChance, long basePrice, long pricePerHand,
                         double startForSale, double exclusiveShare, double exclusiveFactor) {
        public static Tuning defaults() {
            return new Tuning(Money.emeralds(0.4), 640, 0.5, 2, 1500, 0.9, 1.1, 14, 1 / 365.0,
                    Money.emeralds(100), Money.emeralds(40), 0.2, 1 / 3.0, 0.75);
        }
    }

    /** A weekly delivery to a player's shop, paid in advance. */
    public record Contract(UUID player, UUID shop, int units, int weeksLeft, int nextDate) {}

    public record State(String id, String name, String owner, String kind, int x, int z, int hands, double stock,
                        long till, int badDays, boolean forSale, UUID playerOwner, long earned, int date,
                        List<Contract> contracts, java.util.Map<UUID, Long> refunds, Boolean exclusive,
                        List<UUID> introduced, UUID neighbour, UUID heir, Integer forSaleSince) {
        /** As it was before the neighbours could own one. */
        public State(String id, String name, String owner, String kind, int x, int z, int hands, double stock, long till, int badDays,
                     boolean forSale, UUID playerOwner, long earned, int date, List<Contract> contracts, java.util.Map<UUID, Long> refunds,
                     Boolean exclusive, List<UUID> introduced) {
            this(id, name, owner, kind, x, z, hands, stock, till, badDays, forSale, playerOwner, earned, date, contracts, refunds,
                    exclusive, introduced, null, null, null);
        }
    }

    private final Tuning tuning;
    private final String id;
    private final String name;
    private String owner;
    private final Kind kind;
    private final int x;
    private final int z;
    private final int hands;
    private double stock;
    private long till;
    private int badDays;
    private boolean forSale;
    private UUID playerOwner;
    /** The neighbour of a village who owns it ({@link Landowners}), and who it would go to. */
    private UUID neighbour, heir;
    private int forSaleSince;
    private long earned;
    private int date;
    private final List<Contract> contracts = new ArrayList<>();
    /** What is owed back to each player, for deliveries that did not fit in their storerooms. */
    private final java.util.Map<UUID, Long> refunds = new java.util.HashMap<>();
    /**
     * An estate that only deals with people it knows (Marc, 17 Dec): the tavern's beerman introduces the player.
     * It sells cheaper than the others.
     */
    private final boolean exclusive;
    private final java.util.Set<UUID> introduced = new java.util.LinkedHashSet<>();

    private Estate(Tuning tuning, State s) {
        this.tuning = tuning;
        this.id = s.id();
        this.name = s.name();
        this.owner = s.owner();
        this.kind = Kind.valueOf(s.kind());
        this.x = s.x();
        this.z = s.z();
        this.hands = s.hands();
        this.stock = s.stock();
        this.till = s.till();
        this.badDays = s.badDays();
        this.forSale = s.forSale();
        this.playerOwner = s.playerOwner();
        this.earned = s.earned();
        this.date = s.date();
        if (s.contracts() != null) contracts.addAll(s.contracts());
        if (s.refunds() != null) refunds.putAll(s.refunds());
        this.neighbour = s.neighbour();
        this.heir = s.heir();
        this.forSaleSince = s.forSaleSince() == null ? s.date() : s.forSaleSince();
        this.exclusive = Boolean.TRUE.equals(s.exclusive());
        if (s.introduced() != null) introduced.addAll(s.introduced());
    }

    /** A new estate, known from calendar date {@code date}: some are for sale from the start. */
    public static Estate found(Tuning tuning, String id, Kind kind, int x, int z, String culture, long seed, int date) {
        java.util.Random random = new java.util.Random(seed);
        int hands = 2 + random.nextInt(3);
        String owner = Names.given(culture, random) + " " + Names.surname(culture, random);
        return new Estate(tuning, new State(id, Names.place(culture, seed), owner, kind.name(), x, z, hands,
                hands * kind.perHand * 3, Money.emeralds(20), 0, random.nextDouble() < tuning.startForSale(), null, 0,
                date, List.of(), java.util.Map.of(), random.nextDouble() < tuning.exclusiveShare(), List.of()));
    }

    /** Whether it only deals with people it knows. */
    public boolean exclusive() { return exclusive; }

    /** Whether it deals with this player: an open estate with anybody, an exclusive one with whom it was introduced. */
    public boolean knows(UUID player) {
        return !exclusive || introduced.contains(player) || player.equals(playerOwner);
    }

    /** The beerman vouches for the player. */
    public void introduce(UUID player) { introduced.add(player); }

    public String id() { return id; }
    public String name() { return name; }
    /** Who owns it, when a villager does. */
    public String owner() { return owner; }
    public Kind kind() { return kind; }
    public int x() { return x; }
    public int z() { return z; }
    public int hands() { return hands; }
    public int stock() { return (int) stock; }
    public long till() { return till; }
    public boolean forSale() { return forSale; }
    public Optional<UUID> playerOwner() { return Optional.ofNullable(playerOwner); }
    public Optional<UUID> neighbour() { return Optional.ofNullable(neighbour); }
    Optional<UUID> heir() { return Optional.ofNullable(heir); }
    void setHeir(UUID heir) { this.heir = heir; }
    /** The date it was put up for sale. */
    public int forSaleSince() { return forSaleSince; }
    int reach() { return tuning.reach(); }
    /** A neighbour who has put half a life's savings into it holds on this many times longer without it paying. */
    private static final int PATIENCE = 4;

    /** A neighbour has it from now on. */
    void inherit(UUID who, String name) {
        neighbour = who;
        owner = name;
        heir = null;
        forSale = false;
        badDays = 0;
    }

    /** A neighbour buys it: what is needed to start with goes into the till. */
    void boughtBy(UUID who, String name) {
        inherit(who, name);
        till = Math.max(till, 14 * hands * tuning.wage());
    }

    /** Nobody is left to run it, or it does not pay: it is for sale. */
    void putForSale() {
        neighbour = null;
        heir = null;
        forSale = true;
        forSaleSince = date;
    }

    /** What its owner, a player or a neighbour, has to collect. */
    public long earned() { return earned; }
    public int date() { return date; }
    public List<Contract> contracts() { return List.copyOf(contracts); }

    /** What the player pays for {@code units} bought here. */
    public long bulkPrice(Catalog catalog, int units) {
        double factor = exclusive ? tuning.exclusiveFactor() : tuning.bulkFactor();
        return Math.round(catalog.good(kind.good).baseValue() * factor * units);
    }

    /** What the estate costs. */
    public long price() { return tuning.basePrice() + hands * tuning.pricePerHand(); }

    // ---------------------------------------------------------------- the days

    /** A delivery due today: the Minecraft layer puts it in the shop's storerooms. */
    public record Delivery(Contract contract, int units) {}

    /**
     * Lives its days up to calendar date {@code until}: harvests, pays the hands, collects what the villages paid
     * and sends the cart again; weekly deliveries come out of the barn first.
     *
     * @return the deliveries due on those days
     */
    public List<Delivery> liveUntil(Region region, Catalog catalog, int until, RandomGenerator random) {
        List<Delivery> out = new ArrayList<>();
        Good good = catalog.good(kind.good);
        while (date < until) {
            date++;
            stock = Math.min(tuning.maxStock(), stock + hands * kind.perHand);
            long sold = region.collect(id);
            // The villages pay by the meal, at the price of their food from outside: so many meals went.
            long perMeal = Math.max(1, Math.round(catalog.good(io.github.marcbalastegui.busybusiness.core.village.Village.FOOD)
                    .baseValue() * tuning.importFactor()));
            stock = Math.max(0, stock - (double) sold / perMeal / kind.meals);
            till += sold;
            long wages = hands * tuning.wage();
            if (till >= wages) {
                till -= wages;
                badDays = 0;
            } else {
                till = 0;
                badDays++;
            }
            for (int i = 0; i < contracts.size(); i++) {
                Contract c = contracts.get(i);
                if (c.nextDate() > date) continue;
                int units = (int) Math.min(stock, c.units());
                stock -= units;
                out.add(new Delivery(c, units));
                contracts.set(i, new Contract(c.player(), c.shop(), c.units(), c.weeksLeft() - 1, c.nextDate() + 7));
            }
            contracts.removeIf(c -> c.weeksLeft() <= 0);
            // The owner's part: what is left after keeping enough for two weeks of wages.
            long keep = 14 * wages;
            if ((playerOwner != null || neighbour != null) && till > keep) {
                earned += till - keep;
                till = keep;
            }
            if (playerOwner == null && !forSale && (badDays >= (neighbour == null ? 1 : PATIENCE) * tuning.badDays() || random.nextDouble() < tuning.saleChance() && neighbour == null)) {
                putForSale();
            }
            cart(region, good);
        }
        return out;
    }

    /** The cart takes part of the barn to the nearest villages, for tomorrow. */
    private void cart(Region region, Good good) {
        List<Region.Member> near = region.members().stream()
                .filter(m -> Math.hypot(m.x() - x, m.z() - z) <= tuning.reach())
                .sorted(Comparator.comparingDouble(m -> Math.hypot(m.x() - x, m.z() - z)))
                .limit(tuning.villages()).toList();
        double meals = stock * tuning.cartShare() * kind.meals;
        for (Region.Member m : near) region.offerFood(id, m.id(), meals / near.size());
    }

    // ---------------------------------------------------------------- the player

    /** The player buys {@code units} from the barn; false if there are not so many. */
    public boolean sell(int units, long paid) {
        if (units <= 0 || units > stock) return false;
        stock -= units;
        till += paid;
        return true;
    }

    /**
     * A weekly delivery of {@code units} for {@code weeks} weeks to the player's shop, the first in a week, all paid
     * now ({@code paid}).
     */
    public void sign(UUID player, UUID shop, int units, int weeks, long paid) {
        contracts.add(new Contract(player, shop, units, weeks, date + 7));
        till += paid;
    }

    /** The player buys the estate: the owner leaves, the hands stay. */
    public boolean buy(UUID player) {
        if (!forSale) return false;
        playerOwner = player;
        owner = null;
        forSale = false;
        badDays = 0;
        return true;
    }

    /**
     * Part of a delivery did not fit in the shop's storerooms: it was not delivered, so what was paid for it is owed
     * back, and the goods go back to the barn.
     */
    public void undelivered(Contract c, int units, long valueEach) {
        if (units <= 0) return;
        stock = Math.min(tuning.maxStock(), stock + units);
        long back = Math.round(valueEach * tuning.bulkFactor() * units);
        refunds.merge(c.player(), back, Long::sum);
        till = Math.max(0, till - back);
    }

    /** What is owed back to the player, now paid. */
    public long takeRefund(UUID player) {
        Long r = refunds.remove(player);
        return r == null ? 0 : r;
    }

    /** The player who owns it takes what it earned for them. */
    public long collectEarnings() {
        long e = earned;
        earned = 0;
        return e;
    }

    public State snapshot() {
        return new State(id, name, owner, kind.name(), x, z, hands, stock, till, badDays, forSale, playerOwner, earned,
                date, List.copyOf(contracts), java.util.Map.copyOf(refunds), exclusive, List.copyOf(introduced), neighbour, heir, forSaleSince);
    }

    public static Estate restore(Tuning tuning, State s) { return new Estate(tuning, s); }
}
