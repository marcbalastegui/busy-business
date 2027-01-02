package io.github.marcbalastegui.busybusiness.core.region;

import io.github.marcbalastegui.busybusiness.core.econ.Catalog;
import io.github.marcbalastegui.busybusiness.core.econ.DefaultCatalog;
import io.github.marcbalastegui.busybusiness.core.econ.Money;
import io.github.marcbalastegui.busybusiness.core.life.Names;

import java.util.Comparator;
import java.util.List;

/**
 * A fishery on the coast, away from the villages (Marc, 31 Dec). The boats go out every day; what is not sold fresh is salted
 * the day after. Its muleteer takes it to the shops of the villages around, and a player with the licence buys it here,
 * cheaper than the shops do. Every figure is a proposal.
 */
public final class Fishery {
    public enum Size {
        SMALL(3, 200, 2, 1000), LARGE(14, 1000, 6, 2000);

        /** Fishermen at the most, salted fish it has room for, and the villages its muleteer goes to, no further than this. */
        public final int hands, room, villages, reach;

        Size(int hands, int room, int villages, int reach) {
            this.hands = hands;
            this.room = room;
            this.villages = villages;
            this.reach = reach;
        }
    }

    /**
     * @param perHand  fish each brings in a day
     * @param wage     what each earns a day
     * @param atSource what is paid here for the fish, over its value: by the muleteer and by a player with the licence
     * @param every    days between two journeys of the muleteer, at least
     * @param perHead  fish a day he counts on selling for each neighbour of a village
     * @param scared   days he stays at home after being robbed
     * @param badDays  days without wages before one of the fishermen leaves
     */
    public record Tuning(double perHand, long wage, double atSource, int every, double perHead, int scared, int badDays) {
        public static Tuning defaults() { return new Tuning(4, Money.emeralds(0.4), 0.75 * FishCart.TO_SHOPS, 3, 0.25, 7, 7); }
    }

    public record State(String id, String name, String owner, String size, int x, int z, int hands, double fresh, double salted,
                        long till, int badDays, int goodDays, int nextTrip, int date) {}

    private final Tuning tuning;
    private final String id, name, owner;
    private final Size size;
    private final int x, z;
    private int hands;
    private double fresh, salted;
    private long till;
    private int badDays, goodDays, nextTrip, date;

    private Fishery(Tuning tuning, State s) {
        this.tuning = tuning;
        id = s.id();
        name = s.name();
        owner = s.owner();
        size = Size.valueOf(s.size());
        x = s.x();
        z = s.z();
        hands = s.hands();
        fresh = s.fresh();
        salted = s.salted();
        till = s.till();
        badDays = s.badDays();
        goodDays = s.goodDays();
        nextTrip = s.nextTrip();
        date = s.date();
    }

    public static Fishery found(Tuning tuning, String id, Size size, int x, int z, String culture, long seed, int date) {
        java.util.Random random = new java.util.Random(seed);
        String owner = Names.given(culture, random) + " " + Names.surname(culture, random);
        return new Fishery(tuning, new State(id, Names.place(culture, seed), owner, size.name(), x, z, size.hands, 0,
                size.hands * tuning.perHand() * 3, Money.emeralds(5) * size.hands, 0, 0, date + 1, date));
    }

    public String id() { return id; }
    public String name() { return name; }
    public String owner() { return owner; }
    public Size size() { return size; }
    public int x() { return x; }
    public int z() { return z; }
    public int hands() { return hands; }
    public long till() { return till; }
    public int date() { return date; }
    /** The day the muleteer sets out again. */
    public int nextTrip() { return nextTrip; }
    public int stock(String good) { return (int) (good.equals(DefaultCatalog.FRESH_FISH) ? fresh : good.equals(DefaultCatalog.SALT_FISH) ? salted : 0); }

    // ---------------------------------------------------------------- the days

    /** Lives its days up to this calendar date. */
    public void liveUntil(Region region, Catalog catalog, int until) {
        while (date < until) {
            date++;
            salted = Math.min(size.room, salted + fresh);
            fresh = salted >= size.room ? 0 : hands * tuning.perHand(); // nowhere to put it: the boats stay in
            for (Region.FishSale s : region.takeFishSales(id)) {
                salted = Math.min(size.room, salted + s.saltedLeft());
                till += Math.round(s.cents() * tuning.atSource() / FishCart.TO_SHOPS); // the rest is the muleteer's
            }
            payHands();
            if (date >= nextTrip) sendMuleteer(region);
        }
    }

    /** With nothing to pay them with, they leave one by one; when it goes well again, they come back. */
    private void payHands() {
        long wages = hands * tuning.wage();
        if (till >= wages) {
            till -= wages;
            badDays = 0;
            goodDays = till >= 7 * wages ? goodDays + 1 : 0;
            if (goodDays >= tuning.badDays() && hands < size.hands) {
                hands++;
                goodDays = 0;
            }
        } else {
            till = 0;
            goodDays = 0;
            if (++badDays >= tuning.badDays() && hands > 1) {
                hands--;
                badDays = 0;
            }
        }
    }

    /** Fresh fish only where he gets in a day; the salted, to all. Each village, what he counts on selling there. */
    private void sendMuleteer(Region region) {
        List<Region.Member> route = region.members().stream()
                .filter(m -> !m.life().occupied() && !region.expectsFish(m.id()) && Math.hypot(m.x() - x, m.z() - z) <= size.reach)
                .sorted(Comparator.comparingDouble(m -> Math.hypot(m.x() - x, m.z() - z))).limit(size.villages).toList();
        int furthest = 0;
        for (Region.Member m : route) {
            int days = region.travelDays(x, z, m);
            double aDay = m.life().people().size() * tuning.perHead();
            int f = days > 1 ? 0 : (int) Math.min(fresh, Math.ceil(aDay));
            int s = (int) Math.min(salted, Math.ceil(aDay * Math.max(tuning.every(), 2 * days)));
            if (f + s == 0) continue;
            fresh -= f;
            salted -= s;
            region.sendFish(m.id(), new Region.FishLoad(date + days, id, f, s));
            furthest = Math.max(furthest, days);
        }
        if (furthest > 0) nextTrip = date + Math.max(tuning.every(), 2 * furthest);
    }

    /** The muleteer was robbed: he is not seen again for some days. */
    public void robbed() { nextTrip = Math.max(nextTrip, date + tuning.scared()); }

    // ---------------------------------------------------------------- the player

    /** What a player with the licence pays here. */
    public long price(Catalog catalog, String good, int units) { return Math.round(catalog.good(good).baseValue() * tuning.atSource() * units); }

    /** Sold here to a player; whether they have the licence is for the caller to see. False if there are not so many. */
    public boolean sell(String good, int units, long paid) {
        if (units <= 0 || units > stock(good)) return false;
        if (good.equals(DefaultCatalog.FRESH_FISH)) fresh -= units;
        else salted -= units;
        till += paid;
        return true;
    }

    /** Salted fish out of the casks without paying (Marc, 1 Jan): as many as there are, up to these. Returns how many. */
    public int steal(int units) {
        int taken = Math.max(0, Math.min(units, stock(DefaultCatalog.SALT_FISH)));
        salted -= taken;
        return taken;
    }

    public State snapshot() {
        return new State(id, name, owner, size.name(), x, z, hands, fresh, salted, till, badDays, goodDays, nextTrip, date);
    }

    public static Fishery restore(Tuning tuning, State s) { return new Fishery(tuning, s); }
}
