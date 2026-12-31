package io.github.marcbalastegui.busybusiness.core.sim;

import io.github.marcbalastegui.busybusiness.core.econ.Catalog;
import io.github.marcbalastegui.busybusiness.core.econ.DefaultCatalog;
import io.github.marcbalastegui.busybusiness.core.econ.Money;
import io.github.marcbalastegui.busybusiness.core.econ.Tuning;
import io.github.marcbalastegui.busybusiness.core.life.HospitalTuning;
import io.github.marcbalastegui.busybusiness.core.shop.Shop;
import io.github.marcbalastegui.busybusiness.core.shop.ShopDayLedger;
import io.github.marcbalastegui.busybusiness.core.tribe.Deal;
import io.github.marcbalastegui.busybusiness.core.tribe.TribeTrade;
import io.github.marcbalastegui.busybusiness.core.tribe.TribeTuning;
import io.github.marcbalastegui.busybusiness.core.tribe.Ware;
import io.github.marcbalastegui.busybusiness.core.tribe.Wish;
import io.github.marcbalastegui.busybusiness.core.village.Village;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * A player who barters with the tribe and sells outside what they get: is it worth the trip, without leaving a bakery
 * behind, and without going round and round for ever more? There is no chance in it: each run is always the same.
 */
public final class TribeScenario {
    /** What the player does there. */
    public enum Way {
        ONE_THING("Siempre lo mismo (hierro)"), VARIED("Un poco de todo"), FLOOD("Carro lleno, a cualquier trato"),
        LIVES("Vive allí: cambia cada día, sin viaje");

        final String label;

        Way(String label) { this.label = label; }
    }

    /**
     * What things cost the player and bring them, over their worth.
     *
     * @param cost  what they pay outside for what the tribe wants; 0 for who makes it all with their own hands
     * @param sells what they get outside for what the tribe gives
     */
    public record Outside(double cost, double sells) {
        /** Bought in bulk, and sold in a shop at its worth. */
        public static final Outside NORMAL = new Outside(0.9, 1);
    }

    /**
     * @param every   days from one visit to the next
     * @param profit  a week, in cents, the trips paid; {@code quarters}, the same in each quarter of the time
     * @param sold    a week, in cents, of what the tribe gave
     * @param spent   a week, in cents, on what the tribe got
     * @param trips   a week, in cents
     * @param given   what the tribe gave over what it got, in worth
     * @param trust   at the end, and {@code friendly} the first day it was half of all there is; -1 if never
     * @param back    of their own things, how many the tribe has taken back: none, or there would be a way round
     */
    public record Result(int every, double profit, double[] quarters, double sold, double spent, double trips, double given,
                         double trust, int friendly, int back) {}

    /** A day of the carter on the road. */
    private static final long CARTER = Money.emeralds(1);
    private static final UUID PLAYER = new UUID(1, 1);

    private TribeScenario() {}

    /** @param road days from where they buy and sell to the tribe */
    public static Result run(TribeTuning tuning, Way way, Outside outside, int road, int every, int days) {
        List<Wish> wishes = Wish.defaults();
        List<Ware> wares = Ware.defaults();
        TribeTrade tribe = new TribeTrade(tuning, wishes, wares);
        Map<String, Long> worth = new HashMap<>();
        wishes.forEach(w -> worth.put(w.good(), w.worth()));
        wares.forEach(w -> worth.put(w.good(), w.worth()));
        double sold = 0, spent = 0, trips = 0, got = 0, gave = 0;
        double[] quarters = new double[4];
        int friendly = -1, back = 0;
        for (int d = 1; d <= days; d++) {
            tribe.nextDay();
            if (friendly < 0 && tribe.trust(PLAYER) >= TribeTuning.FULL_TRUST / 2) friendly = d;
            if (d % every != 0) continue;
            double before = sold - spent - trips;
            if (way != Way.LIVES) trips += 2 * road * CARTER;
            for (Deal deal; (deal = best(tribe, way, outside, wishes, worth, g -> true)) != null; ) {
                if (!tribe.accept(PLAYER, deal)) throw new IllegalStateException("they went back on " + deal);
                long in = deal.takes() * worth.get(deal.good()), out = deal.gives() * worth.get(deal.ware());
                got += in;
                gave += out;
                spent += in * outside.cost();
                sold += out * outside.sells();
                // And would they take it back?
                for (Deal round : tribe.offer(PLAYER, deal.ware(), deal.gives())) back += round.takes();
            }
            quarters[(d - 1) * 4 / days] += sold - spent - trips - before;
        }
        double weeks = days / 7.0;
        for (int q = 0; q < 4; q++) quarters[q] /= weeks / 4;
        return new Result(every, (sold - spent - trips) / weeks, quarters, sold / weeks, spent / weeks, trips / weeks, got == 0 ? 0 : gave / got,
                tribe.trust(PLAYER), friendly, back);
    }

    /**
     * The deal that leaves the most for what is given, or null when none leaves anything.
     *
     * @param wants of what the tribe has, what the player would take
     */
    private static Deal best(TribeTrade tribe, Way way, Outside outside, List<Wish> wishes, Map<String, Long> worth, Predicate<String> wants) {
        Deal best = null;
        double most = way == Way.FLOOD ? 0 : outside.cost() * (1 + 1e-9);
        for (Wish w : wishes) {
            if (way == Way.ONE_THING && w != wishes.get(0)) continue;
            for (int n = 1; n <= 2 * w.aWeek(); n++) {
                for (Deal deal : tribe.offer(PLAYER, w.good(), n)) {
                    if (!wants.test(deal.ware())) continue;
                    double leaves = outside.sells() * deal.gives() * worth.get(deal.ware()) / (deal.takes() * w.worth());
                    if (leaves <= most) continue;
                    most = leaves;
                    best = deal;
                }
            }
        }
        return best;
    }

    /** Of who has found out how often to go. */
    public static Result best(TribeTuning tuning, Way way, Outside outside, int road, int days) {
        if (way == Way.LIVES) return run(tuning, way, outside, road, 1, days);
        Result best = null;
        for (int every = 2 * road; every <= 21; every++) {
            Result r = run(tuning, way, outside, road, every, days);
            if (best == null || r.profit() > best.profit()) best = r;
        }
        return best;
    }

    // ---------------------------------------------------------------- sold in a village, one by one

    /**
     * @param factor  what they ask in their shop, over the base value
     * @param profit  a week, in cents, the trips and what they brought to the tribe paid
     * @param revenue a week, in cents
     * @param sold    units a week, of each thing
     * @param lost    units a week that went bad in the storeroom
     */
    public record ShopYear(int every, double factor, double profit, double revenue, Map<String, Double> sold, double lost) {}

    /**
     * The same, but what the tribe gives is sold in a shop of a village, to whoever wants it and can pay for it. The
     * villagers get what they need from other shops, at its price: these are things they can do without.
     */
    public static ShopYear shop(TribeTuning tuning, int adults, double factor, int road, int every, int days, long seed) {
        Catalog catalog = DefaultCatalog.create();
        Random random = new Random(seed);
        Village village = Scenario.buildVillage(catalog, Tuning.defaults(), random, LifeScenario.villageOf(adults));
        Shop others = new Shop("Lo de siempre", DefaultCatalog.FOOD), mine = new Shop("Cosas de la tribu", DefaultCatalog.FOOD);
        others.setSectors(Set.of(DefaultCatalog.FOOD, DefaultCatalog.MATERIALS, DefaultCatalog.TOOLS));
        mine.setSectors(Set.of(DefaultCatalog.FOOD, DefaultCatalog.MATERIALS, DefaultCatalog.REMEDIES));
        village.addShop(others);
        village.addShop(mine);
        Set<String> usual = new TreeSet<>();
        village.villagers().forEach(v -> v.needs().forEach(n -> usual.add(n.goodId())));
        for (String good : usual) others.setPrice(good, catalog.good(good).baseValue());

        List<Wish> wishes = Wish.defaults();
        List<Ware> wares = Ware.defaults();
        TribeTrade tribe = new TribeTrade(tuning, wishes, wares);
        Map<String, Long> worth = new HashMap<>();
        Map<String, Integer> enough = new HashMap<>();
        wishes.forEach(w -> worth.put(w.good(), w.worth()));
        for (Ware w : wares) {
            worth.put(w.good(), w.worth());
            enough.put(w.good(), w.aWeek());
            mine.setPrice(w.good(), Math.max(1, Math.round(catalog.good(w.good()).baseValue() * factor)));
        }
        HospitalTuning remedies = HospitalTuning.defaults();
        Map<String, Double> sold = new TreeMap<>();
        double revenue = 0, spent = 0, lost = 0;
        for (int d = 1; d <= days; d++) {
            tribe.nextDay();
            if (d % every == 0) {
                spent += 2 * road * CARTER;
                // Not what they still have plenty of.
                for (Deal deal; (deal = best(tribe, Way.VARIED, new Outside(Outside.NORMAL.cost(), factor), wishes, worth,
                        g -> mine.stockOf(g) < enough.get(g))) != null; ) {
                    if (!tribe.accept(PLAYER, deal)) throw new IllegalStateException("they went back on " + deal);
                    spent += deal.takes() * worth.get(deal.good()) * Outside.NORMAL.cost();
                    mine.stock(deal.ware(), deal.gives());
                }
            }
            for (String good : usual) others.stock(good, Math.max(0, 200 - others.stockOf(good)));
            village.setRemedies(false, remedies.remedyDays(), remedies.remedyPurse());
            int before = 0, after = 0;
            for (Ware w : wares) before += mine.stockOf(w.good());
            village.simulateDay(random);
            for (Ware w : wares) after += mine.stockOf(w.good());
            others.closeDay();
            ShopDayLedger page = mine.closeDay();
            revenue += page.totalRevenue();
            lost += before - after - page.totalUnitsSold();
            page.unitsSold().forEach((g, n) -> sold.merge(g, (double) n, Double::sum));
        }
        double weeks = days / 7.0;
        sold.replaceAll((g, n) -> n / weeks);
        return new ShopYear(every, factor, (revenue - spent) / weeks, revenue / weeks, sold, lost / weeks);
    }

    /** Of who has found out what to ask and how often to go. */
    public static ShopYear bestShop(TribeTuning tuning, int adults, int road, int days, int seeds) {
        List<double[]> tries = new ArrayList<>();
        for (int every : new int[] {7, 10, 14, 21}) for (double factor : new double[] {1, 1.1, 1.25, 1.5}) tries.add(new double[] {every, factor});
        // Each run has a random of its own: at the same time or one by one, the result is the same.
        return tries.parallelStream().map(t -> averageShop(tuning, adults, t[1], road, (int) t[0], days, seeds))
                .max(Comparator.comparingDouble(ShopYear::profit)).orElseThrow();
    }

    private static ShopYear averageShop(TribeTuning tuning, int adults, double factor, int road, int every, int days, int seeds) {
        double p = 0, r = 0, l = 0;
        Map<String, Double> sold = new TreeMap<>();
        for (int seed = 1; seed <= seeds; seed++) {
            ShopYear y = shop(tuning, adults, factor, road, every, days, seed);
            p += y.profit() / seeds;
            r += y.revenue() / seeds;
            l += y.lost() / seeds;
            y.sold().forEach((g, n) -> sold.merge(g, n / seeds, Double::sum));
        }
        return new ShopYear(every, factor, p, r, sold, l);
    }

    private static void printShops(TribeTuning tuning, int days) {
        System.out.printf("%nVendido de verdad en la tienda de una aldea, a quien lo quiera y le sobre dinero: camino de 1 día, media de 5 semillas%n");
        System.out.printf("%-14s %8s %7s %7s %7s %8s   %s%n", "", "visita", "precio", "gana", "vende", "se echa", "unidades a la semana (y lo que hace la tribu)");
        for (int adults : new int[] {8, 16, 32, 48}) {
            ShopYear y = bestShop(tuning, adults, 1, days, 5);
            StringBuilder units = new StringBuilder();
            for (Ware w : Ware.defaults()) {
                units.append(String.format("%s %.1f (%d)  ", w.good().substring(w.good().indexOf(':') + 1), y.sold().getOrDefault(w.good(), 0.0), w.aWeek()));
            }
            System.out.printf("%-14s %8s %7s %7.2f %7.2f %8.1f   %s%n", adults + " adultos", "cada " + y.every(), "x" + y.factor(), y.profit() / 100,
                    y.revenue() / 100, y.lost(), units);
        }
    }

    static void print() {
        TribeTuning tuning = TribeTuning.defaults();
        int days = 364;
        System.out.println("\n== EL TRUEQUE DE LA TRIBU: 52 semanas. Ganancia a la semana, en esmeraldas, pagado el viaje ==");
        System.out.println("Con la tribu no hay esmeraldas: se gastan fuera en lo que quieren, y se ganan fuera con lo que dan.");
        System.out.println("Para comparar: una panadería gana entre 9 y 19 esmeraldas a la semana.");
        System.out.printf("Compra fuera al %.0f %% y vende al %.0f %%. El carretero, 1 esmeralda al día.%n", Outside.NORMAL.cost() * 100, Outside.NORMAL.sells() * 100);
        System.out.printf("%n%-38s %6s %7s %7s %7s %7s %7s %8s %9s %10s %8s%n", "", "camino", "visita", "gana", "vende", "gasta", "viajes", "le dan",
                "confianza", "la mitad", "vueltas");
        for (Way way : Way.values()) {
            for (int road = 1; road <= (way == Way.LIVES ? 1 : 3); road++) {
                Result r = best(tuning, way, Outside.NORMAL, road, days);
                System.out.printf("%-38s %6s %7s %7.2f %7.2f %7.2f %7.2f %7.0f%% %9.0f %10s %8d%n", way.label, way == Way.LIVES ? "no" : road + " d",
                        "cada " + r.every(), r.profit() / 100, r.sold() / 100, r.spent() / 100, r.trips() / 100, r.given() * 100, r.trust(),
                        r.friendly() < 0 ? "nunca" : "día " + r.friendly(), r.back());
            }
        }

        System.out.printf("%nTrimestre a trimestre, camino de 1 día (si diera vueltas sin fin, no pararía de crecer)%n%-38s %7s %7s %7s %7s%n", "", "1.º", "2.º", "3.º", "4.º");
        for (Way way : Way.values()) {
            double[] q = best(tuning, way, Outside.NORMAL, 1, days).quarters();
            System.out.printf("%-38s %7.2f %7.2f %7.2f %7.2f%n", way.label, q[0] / 100, q[1] / 100, q[2] / 100, q[3] / 100);
        }

        double[] friends = {1.1, 1.3, 1.5, 1.7, 2};
        System.out.printf("%nLo que dan a un amigo, por cada 100 que reciben%n%-38s", "");
        for (double f : friends) System.out.printf(" %7.0f", f * 100);
        System.out.println();
        for (Way way : Way.values()) {
            System.out.printf("%-38s", way.label);
            for (double f : friends) System.out.printf(" %7.2f", best(tuning.withFriend(f), way, Outside.NORMAL, 1, days).profit() / 100);
            System.out.println();
        }

        double[] sells = {1, 0.8, 0.6};
        System.out.printf("%nSegún lo que cuesten y dejen las cosas fuera: de todo, camino de 1 día%n%-38s", "vende fuera al");
        for (double s : sells) System.out.printf(" %6.0f%%", s * 100);
        System.out.println();
        for (double cost : new double[] {1, 0.9, 0.6, 0}) {
            System.out.printf("%-38s", cost == 0 ? "lo hace todo con sus manos, gratis" : String.format("lo que lleva le cuesta el %.0f %%", cost * 100));
            for (double s : sells) {
                // At first it may be worth losing a little, for them to trust; and if it never is, one does not go.
                Outside o = new Outside(cost, s);
                double wins = Math.max(best(tuning, Way.VARIED, o, 1, days).profit(), best(tuning, Way.FLOOD, o, 1, days).profit()) / 100;
                System.out.printf(" %7s", wins <= 0 ? "no va" : String.format("%.2f", wins));
            }
            System.out.println();
        }
        printShops(tuning, days);
    }
}
