package io.github.marcbalastegui.busybusiness.core.sim;

import io.github.marcbalastegui.busybusiness.core.econ.Money;
import io.github.marcbalastegui.busybusiness.core.tribe.Deal;
import io.github.marcbalastegui.busybusiness.core.tribe.TribeTrade;
import io.github.marcbalastegui.busybusiness.core.tribe.TribeTuning;
import io.github.marcbalastegui.busybusiness.core.tribe.Ware;
import io.github.marcbalastegui.busybusiness.core.tribe.Wish;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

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
            for (Deal deal; (deal = best(tribe, way, outside, wishes, worth)) != null; ) {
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

    /** The deal that leaves the most for what is given, or null when none leaves anything. */
    private static Deal best(TribeTrade tribe, Way way, Outside outside, List<Wish> wishes, Map<String, Long> worth) {
        Deal best = null;
        double most = way == Way.FLOOD ? 0 : outside.cost() * (1 + 1e-9);
        for (Wish w : wishes) {
            if (way == Way.ONE_THING && w != wishes.get(0)) continue;
            for (int n = 1; n <= 2 * w.aWeek(); n++) {
                for (Deal deal : tribe.offer(PLAYER, w.good(), n)) {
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
    }
}
