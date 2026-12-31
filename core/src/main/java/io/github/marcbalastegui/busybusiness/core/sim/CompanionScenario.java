package io.github.marcbalastegui.busybusiness.core.sim;

import io.github.marcbalastegui.busybusiness.core.econ.DefaultCatalog;
import io.github.marcbalastegui.busybusiness.core.tribe.CompanionTuning;
import io.github.marcbalastegui.busybusiness.core.tribe.Companions;
import io.github.marcbalastegui.busybusiness.core.tribe.Deal;
import io.github.marcbalastegui.busybusiness.core.tribe.TribeTrade;
import io.github.marcbalastegui.busybusiness.core.tribe.TribeTuning;
import io.github.marcbalastegui.busybusiness.core.tribe.Ware;
import io.github.marcbalastegui.busybusiness.core.tribe.Wish;
import io.github.marcbalastegui.busybusiness.core.village.Village;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Random;
import java.util.UUID;

/**
 * A year of a player who barters with the tribe each week and, once of the village, takes them on adventures: how many
 * days they go with them, what it costs, and what is left of the trust of who does not look after them.
 */
public final class CompanionScenario {
    /** How the player takes them out: so many days, and so many at home before the next, if they are rested. */
    public enum Way {
        NOW_AND_THEN("Un día a la semana", 1, 6), WEEKEND("Tres días, y cuatro en casa", 3, 4), ALWAYS("Todo lo que pueden", 5, 0),
        STARVES("Tres días, sin darles de comer", 3, 4);

        final String label;
        final int out, home;

        Way(String label, int out, int home) {
            this.label = label;
            this.out = out;
            this.home = home;
        }
    }

    /**
     * @param kinOn   the day they were let into the village; -1 if never
     * @param days    a week, with somebody at their side, once of the village
     * @param food    a week, in cents, of what those ate
     * @param dead    in the year
     * @param refused days a year they asked and nobody came, by reason of trust or mourning
     * @param trust   on average, once of the village
     */
    public record Result(double kinOn, double days, double food, double dead, double refused, double trust) {}

    private static final UUID PLAYER = new UUID(1, 1);

    private CompanionScenario() {}

    /**
     * @param falls how likely it is for each of them to die in a day out
     * @param most  whether all who can come are asked: two lancers and a pair; else, one lancer
     */
    public static Result run(CompanionTuning tuning, Way way, double falls, boolean most, int days, long seed) {
        Random random = new Random(seed);
        TribeTrade tribe = new TribeTrade(TribeTuning.defaults(), Wish.defaults(), Ware.defaults());
        Companions band = new Companions(tuning, random);
        long meal = DefaultCatalog.create().good(Village.FOOD).baseValue();
        double[] eaten = {0};
        int kinOn = -1, with = 0, dead = 0, refused = 0, back = 0, next = 0;
        double trust = 0;
        for (int d = 1; d <= days; d++) {
            tribe.nextDay();
            for (Companions.Event e : band.nextDay((p, meals) -> {
                if (way == Way.STARVES) return 0;
                eaten[0] += meals;
                return meals;
            }, random)) if (e.player() != null) tribe.befriend(e.player(), e.trust());
            if (d % 7 == 0) barter(tribe);
            double now = tribe.trust(PLAYER);
            if (kinOn < 0) {
                if (!band.reachedTheTop(PLAYER, now)) continue;
                kinOn = next = d;
            }
            trust += now;
            if (band.party(PLAYER).isPresent() && d >= back) {
                band.home(PLAYER);
                next = d + way.home;
            }
            if (band.party(PLAYER).isEmpty() && d >= next) {
                switch (band.wouldCome(PLAYER, now, most ? 2 : 1, most ? 1 : 0)) {
                    case NONE -> {
                        band.call(PLAYER, now, most ? 2 : 1, most ? 1 : 0);
                        back = d + way.out;
                    }
                    case LITTLE_TRUST, MOURNING -> refused++;
                    default -> { }
                }
            }
            if (band.party(PLAYER).isEmpty()) continue;
            with++;
            for (UUID w : band.party(PLAYER).orElseThrow().warriors()) {
                if (random.nextDouble() >= falls) continue;
                tribe.befriend(PLAYER, band.died(w).orElseThrow().trust());
                dead++;
            }
        }
        double after = kinOn < 0 ? 1 : days - kinOn + 1;
        return new Result(kinOn, with / after * 7, eaten[0] * meal / after * 7, dead, refused, trust / after);
    }

    /** A cart with some of everything they want, for whatever they have. */
    private static void barter(TribeTrade tribe) {
        for (Wish w : tribe.wishes()) {
            for (int left = w.aWeek(); left > 0; ) {
                int most = left;
                List<Deal> deals = new ArrayList<>(tribe.offer(PLAYER, w.good(), most));
                Optional<Deal> d = deals.stream().max(java.util.Comparator.comparingInt(Deal::takes));
                if (d.isEmpty() || !tribe.accept(PLAYER, d.get())) break;
                left -= d.get().takes();
            }
        }
    }

    public static Result average(CompanionTuning tuning, Way way, double falls, boolean most, int days, int seeds) {
        double k = 0, w = 0, f = 0, x = 0, r = 0, t = 0;
        for (int i = 1; i <= seeds; i++) {
            Result one = run(tuning, way, falls, most, days, i);
            k += one.kinOn();
            w += one.days();
            f += one.food();
            x += one.dead();
            r += one.refused();
            t += one.trust();
        }
        return new Result(k / seeds, w / seeds, f / seeds, x / seeds, r / seeds, t / seeds);
    }

    static void print() {
        CompanionTuning tuning = CompanionTuning.defaults();
        System.out.println("\n== LOS COMPAÑEROS DE LA TRIBU: 52 semanas, media de 100 semillas ==");
        System.out.println("Cambia con la tribu una vez a la semana, y sube a la cucaña en cuanto le dejan. La comida, a precio de pan.");
        System.out.printf("%n%-46s %8s %9s %9s %9s %8s %8s %10s%n", "", "llevan", "riesgo", "días/sem", "comida", "muertos", "le dicen", "confianza");
        System.out.printf("%-46s %8s %9s %9s %9s %8s %8s %10s%n", "", "", "al día", "con él", "/semana", "al año", "que no", "media");
        for (Way way : Way.values()) {
            for (boolean most : new boolean[] {false, true}) {
                for (double falls : way == Way.STARVES ? new double[] {0} : new double[] {0, 0.01, 0.03, 0.1}) {
                    Result r = average(tuning, way, falls, most, 364, 100);
                    System.out.printf("%-46s %8d %8.0f%% %9.1f %9.2f %8.1f %8.1f %10.0f%n", way.label, most ? 4 : 1, falls * 100, r.days(), r.food() / 100,
                            r.dead(), r.refused(), r.trust());
                }
            }
        }
        System.out.printf("%nEs de la aldea el día %.0f, de media.%n", average(tuning, Way.NOW_AND_THEN, 0, false, 364, 1).kinOn());
    }
}
