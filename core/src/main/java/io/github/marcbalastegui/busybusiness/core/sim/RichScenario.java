package io.github.marcbalastegui.busybusiness.core.sim;

import io.github.marcbalastegui.busybusiness.core.econ.Money;
import io.github.marcbalastegui.busybusiness.core.rich.Commission;
import io.github.marcbalastegui.busybusiness.core.rich.Luxury;
import io.github.marcbalastegui.busybusiness.core.rich.RichTown;
import io.github.marcbalastegui.busybusiness.core.rich.RichTuning;

import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

/**
 * A player who buys fine things in the country and takes them to the rich village (Marc, 28 Dec): is it worth the
 * trip, without leaving every other business behind? They get the goods at their value less a discount for buying in bulk.
 */
public final class RichScenario {
    /** What the player does there. */
    public enum Way {
        ONE_THING("Siempre lo mismo (tartas)"), VARIED("Un poco de todo"), COMMISSIONS("Solo encargos"), BOTH("De todo y encargos"),
        FLOOD("Carro lleno, a cualquier precio");

        final String label;

        Way(String label) { this.label = label; }
    }

    /**
     * @param profit    a day, in cents, the trips paid
     * @param sales     of it, what the village paid a day for things without a commission
     * @param done      commissions done, and {@code failed} not in time
     * @param paidOver  what they paid for each thing over its value, on average, without the commissions
     */
    public record Result(double profit, double sales, double commissions, int done, int failed, double paidOver, double fame) {}

    /** Bought in the country, over its value; a cart's room, in cents of value; a day of the carter on the road. */
    private static final double COST = 0.9;
    private static final long CART = Money.emeralds(60), CARTER = Money.emeralds(1);
    private static final UUID PLAYER = new UUID(1, 1);

    private RichScenario() {}

    /**
     * @param least the least they sell for, over the value: who sells dearer sells less, but does not tire them
     * @param road  days from the country to the rich village
     */
    public static Result run(RichTuning tuning, Way way, double least, int road, int days, long seed) {
        Random random = new Random(seed);
        List<Luxury> all = Luxury.defaults();
        RichTown town = new RichTown(tuning, all);
        Map<String, Long> value = new HashMap<>();
        all.forEach(l -> value.put(l.good(), l.value()));
        long spent = 0, sold = 0, worth = 0, forCommissions = 0;
        int done = 0, failed = 0;
        double fame = 0;
        Commission doing = null;
        int trip = 2 * road;
        for (int d = 1; d <= days; d++) {
            fame *= 0.99;
            for (RichTown.Outcome o : town.nextDay(random)) {
                fame += o.fame();
                failed++;
                doing = null;
            }
            if (d % trip != 0) continue;
            // There with the cart. What does not sell is taken back, and sold later.
            spent += trip * CARTER;
            if (doing != null) {
                var o = town.deliver(doing.id(), PLAYER, doing.wants());
                if (o.isPresent()) {
                    for (var w : doing.wants().entrySet()) spent += Math.round(w.getValue() * value.get(w.getKey()) * COST);
                    forCommissions += doing.pay();
                    fame += o.get().fame();
                    done++;
                    doing = null;
                }
            }
            if (way != Way.COMMISSIONS) {
                long room = CART;
                boolean sells = true;
                while (sells) { // the best paid first, one by one
                    sells = false;
                    double f = fame;
                    var best = all.stream().filter(l -> way != Way.ONE_THING || l.good().equals("minecraft:cake"))
                            .max(Comparator.comparingDouble(l -> (double) town.quote(l.good(), f) / l.value())).orElseThrow();
                    if (best.value() > room) break;
                    RichTown.Sale s = town.sell(best.good(), 1, fame, way == Way.FLOOD ? 0 : Math.round(best.value() * (town.isWelcome(fame) ? least : COST)));
                    if (s.units() == 0) break;
                    sells = true;
                    room -= best.value();
                    sold += s.paid();
                    worth += best.value();
                    spent += Math.round(best.value() * COST);
                    fame = Math.min(100, fame + 0.05); // a fair deal, and the whole village has to hear of it
                }
            } else if (fame < tuning.gateFame()) fame += 1; // makes themself known first
            if (doing == null && (way == Way.COMMISSIONS || way == Way.BOTH)) {
                for (Commission c : town.commissions()) {
                    if (c.player() != null) continue;
                    doing = town.take(c.id(), PLAYER, fame, trip).orElse(null);
                    if (doing != null) break;
                }
            }
        }
        return new Result((double) (sold + forCommissions - spent) / days, (double) sold / days, (double) forCommissions / days, done, failed,
                worth == 0 ? 0 : (double) sold / worth - 1, fame);
    }

    /** On average over so many seeds, of who has found the price that suits them best. */
    public static Result average(RichTuning tuning, Way way, int road, int days, int seeds) {
        Result best = null;
        for (double least = COST; least < 1.45; least += 0.1) {
            Result r = average(tuning, way, least, road, days, seeds);
            if (best == null || r.profit() > best.profit()) best = r;
            if (way == Way.FLOOD || way == Way.COMMISSIONS) break;
        }
        return best;
    }

    private static Result average(RichTuning tuning, Way way, double least, int road, int days, int seeds) {
        double p = 0, s = 0, c = 0, o = 0, f = 0;
        int done = 0, failed = 0;
        for (int i = 1; i <= seeds; i++) {
            Result r = run(tuning, way, least, road, days, i);
            p += r.profit();
            s += r.sales();
            c += r.commissions();
            done += r.done();
            failed += r.failed();
            o += r.paidOver();
            f += r.fame();
        }
        return new Result(p / seeds, s / seeds, c / seeds, Math.round((float) done / seeds), Math.round((float) failed / seeds), o / seeds, f / seeds);
    }

    static void print() {
        System.out.println("\n== LA ALDEA RICA: 365 días, media de 40 semillas. Beneficio al día, en esmeraldas, pagado el viaje ==");
        System.out.println("Para comparar: una panadería en una aldea de 16 gana entre 1,3 (precio de lonja) y 2,7 (x1,25) al día.");
        RichTuning base = RichTuning.defaults();
        for (double spends : new double[] {6, 12, 20}) {
            System.out.printf("%nLa aldea gasta %.0f al día. Camino de 1 día.%n%-32s", spends, "sobreprecio");
            for (int p = 0; p <= 50; p += 10) System.out.printf(" %6d%%", p);
            System.out.println();
            for (Way way : Way.values()) {
                System.out.printf("%-32s", way.label);
                for (int p = 0; p <= 50; p += 10) {
                    System.out.printf(" %7.2f", average(base.withPremium(p / 100.0).withSpendsADay(Money.emeralds(spends)), way, 1, 365, 40).profit() / 100);
                }
                System.out.println();
            }
        }
        System.out.printf("%nCon las cifras propuestas (sobreprecio %.0f %%, gasta %s al día)%n%-32s %6s %9s %9s %9s %7s %7s %8s %6s%n", base.premium() * 100,
                Money.format(base.spendsADay()), "", "camino", "gana/día", "ventas", "encargos", "hechos", "fallan", "paga más", "fama");
        for (Way way : Way.values()) {
            for (int road = 1; road <= 3; road++) {
                Result r = average(base, way, road, 365, 40);
                System.out.printf("%-32s %6d %9.2f %9.2f %9.2f %7d %7d %7.0f%% %6.0f%n", way.label, road, r.profit() / 100, r.sales() / 100, r.commissions() / 100,
                        r.done(), r.failed(), r.paidOver() * 100, r.fame());
            }
        }
    }
}
