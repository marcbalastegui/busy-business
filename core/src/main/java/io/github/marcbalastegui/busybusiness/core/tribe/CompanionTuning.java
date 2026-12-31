package io.github.marcbalastegui.busybusiness.core.tribe;

/**
 * Knobs of those of the tribe who go with a player. That they go with who is of the village, fight for them and take
 * orders is Marc's (28 Dec), and so is what a death costs (30 Dec). THE REST,
 * WITH ITS FIGURES, IS A PROPOSAL, balanced with {@code Simulator companions}.
 *
 * @param lancers    how many the tribe has, and {@code pairs} of a small one on top of another
 * @param most       go with one player at a time: each of a pair counts
 * @param trialTrust trust for the chief to let one try the greasy pole; {@code callTrust} for them to come, afterwards
 * @param mealsADay  each of them eats, of what the player carries
 * @param patience   days they put up with being hungry before they go home
 * @param mourning   days nobody leaves the village after a death
 * @param newOne     days until somebody takes the place of who died
 * @param hungry     trust for each night they do not get enough to eat; {@code deserted} when they go home for it;
 *                   {@code death} for each one who does not come back
 */
public record CompanionTuning(int lancers, int pairs, int most, double trialTrust, double callTrust, double mealsADay, int patience,
                              int mourning, int newOne, double hungry, double deserted, double death) {
    public CompanionTuning {
        if (lancers < 0 || pairs < 0 || most < 1) throw new IllegalArgumentException(lancers + " lancers, " + pairs + " pairs, " + most + " at most");
        if (callTrust > trialTrust) throw new IllegalArgumentException("trust: " + trialTrust + ", then " + callTrust);
        if (mealsADay < 0 || patience < 0 || mourning < 0 || newOne < 1) throw new IllegalArgumentException("days or meals below nothing");
    }

    public static CompanionTuning defaults() { return new CompanionTuning(4, 2, 4, 50, 30, 1, 1, 3, 14, -5, -10, -20); }
}
