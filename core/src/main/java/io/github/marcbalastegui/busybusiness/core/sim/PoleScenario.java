package io.github.marcbalastegui.busybusiness.core.sim;

import io.github.marcbalastegui.busybusiness.core.tribe.Climb;
import io.github.marcbalastegui.busybusiness.core.tribe.Climber;
import io.github.marcbalastegui.busybusiness.core.tribe.GreasyPole;
import io.github.marcbalastegui.busybusiness.core.tribe.PoleTuning;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.UUID;

/** The greasy pole, climbed by who has never done it and by who has: hard, but not for ever; and the feast, for anybody to win. */
public final class PoleScenario {
    /** How the player plays. Reactions and mistakes are a guess until somebody plays it. */
    public enum Player {
        MASHES("Tira siempre, sin parar", new Climber(9, 1, -1, 0)), NOVICE("Novato", new Climber(0.5, 0.35, 0.1, 0.5)),
        USUAL("Con algo de práctica", new Climber(0.4, 0.15, 0.15, 0.7)), EXPERT("Experto", new Climber(0.3, 0.04, 0.2, 0.8));

        final String label;
        final Climber climber;

        Player(String label, Climber climber) {
            this.label = label;
            this.climber = climber;
        }
    }

    /**
     * @param first   how likely it is to get there at the first try of the day; {@code third}, at the third
     * @param tries   until they get there, on average, and {@code days}
     * @param best    how high they get when they do not, over the height
     * @param seconds a climb to the top takes
     * @param feasts  they win, against five neighbours
     * @param nobody  feasts nobody wins
     */
    public record Result(double first, double third, double tries, double days, double best, double seconds, double feasts, double nobody) {}

    private static final UUID PLAYER = new UUID(1, 1);
    private static final int GIVES_UP = 60;

    private PoleScenario() {}

    private static void climb(Climb c, Climber how, Random random) {
        Climber.Hands hands = how.hands();
        while (!c.isOver()) c.tick(hands.pull(c, random), random);
    }

    public static Result run(PoleTuning tuning, Player player, int runs) {
        Random random = new Random(42);
        double tries = 0, days = 0, best = 0, seconds = 0;
        int failed = 0, tops = 0, wins = 0, nobody = 0;
        int[] top = new int[tuning.tries()];
        for (int i = 0; i < runs; i++) {
            // One day whole, whatever happens: how each try goes.
            GreasyPole pole = new GreasyPole(tuning);
            pole.nextDay();
            for (int t = 0; t < tuning.tries(); t++) {
                Climb c = pole.climb(PLAYER, false, random).orElseThrow();
                climb(c, player.climber, random);
                GreasyPole.Outcome o = pole.finish(c, true);
                if (o.top()) {
                    top[t]++;
                    tops++;
                    seconds += c.seconds();
                } else {
                    failed++;
                    best += o.best() / tuning.height();
                }
            }
            // The trial: day after day until they get there.
            GreasyPole trial = new GreasyPole(tuning);
            boolean there = false;
            for (int d = 0; d < GIVES_UP && !there; d++) {
                trial.nextDay();
                if (trial.isFeast()) continue;
                days++;
                while (!there && trial.triesLeft(PLAYER) > 0) {
                    Climb c = trial.climb(PLAYER, false, random).orElseThrow();
                    climb(c, player.climber, random);
                    there = trial.finish(c, true).top();
                    tries++;
                }
            }
            // And the feast.
            GreasyPole party = new GreasyPole(tuning);
            while (!party.isFeast()) party.nextDay();
            party.signUp(PLAYER);
            List<UUID> neighbours = new ArrayList<>();
            for (int n = 0; n < 5; n++) neighbours.add(new UUID(random.nextLong(), random.nextLong()));
            GreasyPole.Feast feast = party.feast(neighbours, random);
            while (feast.next().isPresent()) {
                UUID who = feast.next().get();
                Climb c = feast.climb(false, random);
                climb(c, who.equals(PLAYER) ? player.climber : Climber.of(who), random);
                feast.finish(c, true);
            }
            if (feast.winner().isEmpty()) nobody++;
            else if (feast.winner().get().equals(PLAYER)) wins++;
        }
        double n = runs;
        return new Result(top[0] / n, top[top.length - 1] / n, tries / n, days / n, failed == 0 ? 1 : best / failed, tops == 0 ? 0 : seconds / tops,
                wins / n, nobody / n);
    }

    static void print() {
        PoleTuning tuning = PoleTuning.defaults();
        System.out.println("\n== LA CUCAÑA: media de 2000 veces ==");
        System.out.printf("Un palo de %.0f bloques, %d intentos al día. Quien sube se lleva grasa: el tercer intento es más fácil.%n%n", tuning.height(), tuning.tries());
        System.out.printf("%-26s %9s %9s %10s %7s %10s %8s %8s %8s%n", "", "llega a", "a la", "intentos", "días", "si falla,", "tarda", "gana la", "no gana");
        System.out.printf("%-26s %9s %9s %10s %7s %10s %8s %8s %8s%n", "", "la 1.ª", "3.ª", "hasta ser", "", "llega al", "", "fiesta", "nadie");
        for (Player p : Player.values()) {
            Result r = run(tuning, p, 2000);
            System.out.printf("%-26s %8.0f%% %8.0f%% %10.1f %7.1f %9.0f%% %6.0f s %7.0f%% %7.0f%%%n", p.label, r.first() * 100, r.third() * 100, r.tries(), r.days(),
                    r.best() * 100, r.seconds(), r.feasts() * 100, r.nobody() * 100);
        }
        System.out.printf("(quien no llega en %d días lo deja: su media se queda corta. En la fiesta, el jugador y cinco vecinos, %d vueltas)%n", GIVES_UP, tuning.rounds());
    }
}
