package io.github.marcbalastegui.busybusiness.core.tribe;

import java.util.Random;
import java.util.UUID;
import java.util.random.RandomGenerator;

/**
 * How somebody of the village climbs: what decides for them to pull or to hold on. In the simulator, the player too.
 *
 * @param reacts seconds they take to hold on when their hands go, more or less: now a quarter quicker, now half as slow again; {@code misses}, how likely they are not to feel it
 * @param rests  they hold on when they have less grip than this, until they have {@code again}
 */
public record Climber(double reacts, double misses, double rests, double again) {
    public Climber {
        if (rests >= again) throw new IllegalArgumentException("rests at " + rests + ", again at " + again);
    }

    /** Each neighbour climbs always the same way: some are good at it. */
    public static Climber of(UUID who) {
        Random r = new Random(who.getMostSignificantBits() ^ who.getLeastSignificantBits());
        return new Climber(0.3 + 0.25 * r.nextDouble(), 0.12 + 0.25 * r.nextDouble(), 0.1 + 0.15 * r.nextDouble(), 0.6 + 0.2 * r.nextDouble());
    }

    /** Their hands on the pole, for one climb. */
    public Hands hands() { return new Hands(this); }

    /** What they have in mind while they climb. */
    public static final class Hands {
        private final Climber climber;
        private boolean resting, warned, felt;
        private double since, takes;

        private Hands(Climber climber) { this.climber = climber; }

        /** Whether they pull now. */
        public boolean pull(Climb c, RandomGenerator random) {
            if (c.isWarned()) {
                if (!warned) {
                    felt = random.nextDouble() >= climber.misses();
                    since = 0;
                    takes = climber.reacts() * (0.75 + 0.75 * random.nextDouble());
                }
                since += Climb.TICK;
            }
            warned = c.isWarned();
            if (resting ? c.grip() >= Math.min(climber.again(), c.mostGrip() - 1e-9) : c.grip() <= climber.rests()) resting = !resting;
            return !resting && !(warned && felt && since > takes);
        }
    }
}
