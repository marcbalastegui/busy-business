package io.github.marcbalastegui.busybusiness.core.tribe;

import java.util.UUID;
import java.util.random.RandomGenerator;

/**
 * Somebody going up the greasy pole, a twentieth of a second at a time. There is one thing to decide: to pull, which
 * goes up and tires the hands, or to hold on, which rests them and sags a little. From time to time the hands are felt
 * to go: who keeps pulling, slips. And who runs out of grip, comes all the way down.
 */
public final class Climb {
    public enum Now { PULLING, HOLDING, SLIPPING, TOP, FELL }

    /** Of a second. */
    public static final double TICK = 1 / 20.0;

    private final PoleTuning tuning;
    private final UUID who;
    private final double grease;
    private final boolean banana;
    private double height, best, grip = 1, seconds, untilSlip, toSlide;
    private Now now = Now.HOLDING;

    Climb(PoleTuning tuning, UUID who, double grease, boolean banana, RandomGenerator random) {
        this.tuning = tuning;
        this.who = who;
        this.grease = grease;
        this.banana = banana;
        this.untilSlip = nextSlip(random);
    }

    public UUID who() { return who; }
    public Now now() { return now; }
    /** In blocks, and {@code best} the highest they have been. */
    public double height() { return height; }
    public double best() { return best; }
    public double grip() { return grip; }
    /** All they can recover, tired as they are by now. */
    public double mostGrip() { return Math.max(0, 1 - tuning.tires() * seconds); }
    public double seconds() { return seconds; }
    /** With the magic banana: up it goes by itself. */
    public boolean isCheating() { return banana; }
    public boolean isOver() { return now == Now.TOP || now == Now.FELL; }
    /** The hands are about to go: time to hold on. */
    public boolean isWarned() { return !isOver() && !banana && toSlide <= 0 && untilSlip <= tuning.warning(); }

    /** A twentieth of a second more. */
    public Now tick(boolean pull, RandomGenerator random) {
        if (isOver()) return now;
        seconds += TICK;
        if (banana) return up();
        if (toSlide > 0) {
            double down = Math.min(toSlide, tuning.slides() * TICK);
            toSlide -= down;
            height -= down;
            return now = height <= 0 ? fell() : Now.SLIPPING;
        }
        untilSlip -= TICK;
        if (untilSlip <= 0) {
            untilSlip = nextSlip(random);
            if (pull) {
                toSlide = tuning.slide();
                grip = Math.max(0, grip - tuning.shaken());
                return now = Now.SLIPPING;
            }
        }
        if (pull) {
            grip -= tuning.pulling() * TICK;
            return grip <= 0 ? fell() : up();
        }
        grip = Math.min(grip + tuning.clinging() * TICK, mostGrip());
        // On the ground still, nobody slides down.
        height = Math.max(0, height - tuning.sags() * grease * TICK);
        return now = grip <= 0 ? fell() : Now.HOLDING;
    }

    private Now up() {
        height = Math.min(tuning.height(), height + tuning.climbs() * TICK);
        best = Math.max(best, height);
        return now = height >= tuning.height() ? Now.TOP : Now.PULLING;
    }

    /** They have had enough: it counts as a fall. */
    public Now letGo() { return isOver() ? now : fell(); }

    private Now fell() {
        height = 0;
        return now = Now.FELL;
    }

    /** The less grease, the longer from one to the next. */
    private double nextSlip(RandomGenerator random) {
        return (tuning.slipFrom() + random.nextDouble() * (tuning.slipTo() - tuning.slipFrom())) / grease;
    }
}
