package io.github.marcbalastegui.busybusiness.core.sim;

import io.github.marcbalastegui.busybusiness.core.saloon.CardTable;
import io.github.marcbalastegui.busybusiness.core.saloon.CardTable.Move;
import io.github.marcbalastegui.busybusiness.core.saloon.CardTuning;

import java.util.Arrays;
import java.util.Random;

/**
 * Evenings at the card table of the saloon: is it worth looking at the neighbours' faces? It should be, clearly, but
 * the table must not pay more than a good shop. Whoever plays with their head knows how often each card is behind what
 * the others do, from having seen many hands; who reads them knows it too of each gesture.
 */
public final class CardsScenario {
    public enum Way {
        CALLS("Iguala siempre"), THINKS("Con cabeza, sin mirar gestos"), READS("Mirando los gestos");

        final String label;

        Way(String label) { this.label = label; }
    }

    /**
     * @param mean  emeralds an evening
     * @param ahead how many evenings end with more than there was
     * @param p10   one evening in ten is worse than this, and {@code p90} better
     * @param worst of all of them, and {@code best}
     */
    public record Result(double mean, double ahead, int p10, int p90, int worst, int best) {}

    /** What can be seen of a neighbour: yet to speak, called or raised; and with their gesture, or without it. */
    private static final int KINDS = 6, YET = 0, CALLED = 1, RAISED = 2, TOLD = 3;

    private final CardTuning tuning;
    /** For each thing seen, how often there was each card behind it. */
    private final double[][] behind;

    public CardsScenario(CardTuning tuning) {
        this.tuning = tuning;
        behind = new double[KINDS][tuning.cards() + 1];
        for (double[] b : behind) Arrays.fill(b, 1); // nothing is impossible
        Random random = new Random(77);
        // What is seen depends on how the player plays too: they learn at the table.
        for (int i = 0; i < 6000; i++) evening(Way.READS, random, true);
    }

    public Result run(Way way, int evenings, long seed) {
        Random random = new Random(seed);
        int[] won = new int[evenings];
        for (int i = 0; i < evenings; i++) won[i] = evening(way, random, false);
        Arrays.sort(won);
        return new Result(Arrays.stream(won).average().orElse(0), Arrays.stream(won).filter(x -> x > 0).count() / (double) evenings,
                won[evenings / 10], won[evenings * 9 / 10], won[0], won[evenings - 1]);
    }

    private int evening(Way way, Random random, boolean learns) {
        CardTable t = new CardTable(tuning);
        int purse = 64;
        t.setStack(CardTable.PLAYER, purse);
        while (t.canDeal()) {
            t.deal(random);
            int[] seen = new int[CardTable.SEATS];
            while (!t.isOver()) {
                int s = t.turn();
                if (s == CardTable.PLAYER) {
                    if (learns) for (int i = 1; i < seen.length; i++) if (t.isLive(i)) behind[seen[i]][t.card(i)]++;
                    t.act(choose(way, t, seen));
                    continue;
                }
                boolean told = t.tells(random) || seen[s] >= TOLD;
                Move m = t.decide();
                seen[s] = (m == Move.RAISE || seen[s] % TOLD == RAISED ? RAISED : CALLED) + (told ? TOLD : 0);
                t.act(m);
            }
        }
        return t.stack(CardTable.PLAYER) - purse;
    }

    private Move choose(Way way, CardTable t, int[] seen) {
        if (way == Way.CALLS) return Move.CALL;
        double best = 1;
        int others = 0;
        for (int i = 1; i < seen.length; i++) {
            if (!t.isLive(i)) continue;
            others++;
            best *= lower(t.card(CardTable.PLAYER), seen[i], way == Way.READS);
        }
        int owed = t.owed();
        if (t.canRaise() && best > 1.25 / (others + 1)) return Move.RAISE;
        return owed == 0 || best > (double) owed / (t.pot() + owed) ? Move.CALL : Move.FOLD;
    }

    /** How likely it is that this neighbour's card is lower than mine. */
    private double lower(int mine, int seen, boolean reads) {
        double less = 0, all = 0;
        for (int c = 1; c <= tuning.cards(); c++) {
            if (c == mine) continue;
            double n = reads ? behind[seen][c] : behind[seen % TOLD][c] + behind[seen % TOLD + TOLD][c];
            all += n;
            if (c < mine) less += n;
        }
        return less / all;
    }

    static void print() {
        CardTuning tuning = CardTuning.defaults();
        CardsScenario s = new CardsScenario(tuning);
        System.out.println("\n== LA PARTIDA DEL SALOON: 20000 noches de " + tuning.hands() + " manos ==");
        System.out.println("Para comparar: una buena tienda deja 2,7 esmeraldas al día.");
        System.out.printf("%n%-32s %10s %14s %10s %10s %7s %7s%n", "", "por noche", "acaba ganando", "1 de 10 <", "1 de 10 >", "peor", "mejor");
        for (Way way : Way.values()) {
            Result r = s.run(way, 20000, 5);
            System.out.printf("%-32s %10.2f %13.0f%% %10d %10d %7d %7d%n", way.label, r.mean(), r.ahead() * 100, r.p10(), r.p90(), r.worst(), r.best());
        }
    }
}
