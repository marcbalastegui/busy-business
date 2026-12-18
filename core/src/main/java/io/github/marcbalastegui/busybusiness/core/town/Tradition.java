package io.github.marcbalastegui.busybusiness.core.town;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Random;

/**
 * A trait of a village's character (DESIGN.md 6, paso 8, point 8): each village has {@link #EACH} of them, drawn once
 * from a number of its own. In the game they come from the datapack ({@code data/<pack>/tradition/*.json}); the ones
 * here are the same, for the simulator and the tests. ALL FIGURES ARE CLAUDE'S PROPOSALS.
 *
 * @param id       its name, as in the translation keys
 * @param opposite the tradition that cannot go with this one, or null
 * @param work     how much of their usual work the villagers do
 * @param treats   what they spend on extras, over the usual
 * @param feast    ...and on the day of the great feast, on top of what any village does
 * @param welcome  how fast they take to a stranger who does them good
 * @param thieves  how often villagers steal, over the usual
 * @param early    hours earlier the stores open and close
 * @param temple   whether they go to the temple every evening
 */
public record Tradition(String id, String opposite, double work, double treats, double feast, double welcome,
                        double thieves, int early, boolean temple) {
    /** How many each village has. */
    public static final int EACH = 2;

    public static List<Tradition> defaults() {
        return List.of(
                new Tradition("early_rising", null, 1.1, 1, 1, 1, 1, 1, false),
                new Tradition("thrifty", "festive", 1, 0.6, 1, 1, 1, 0, false),
                new Tradition("festive", "thrifty", 1, 1.2, 1.5, 1, 1, 0, false),
                new Tradition("wary", "hospitable", 1, 1, 1, 0.6, 0.8, 0, false),
                new Tradition("devout", null, 1, 1, 1, 1, 0.5, 0, true),
                new Tradition("hospitable", "wary", 1, 1, 1, 1.4, 1, 0, false));
    }

    /** The traditions of a village, from a number of its own: always the same for the same list, never two opposites. */
    public static List<Tradition> draw(List<Tradition> from, long seed) {
        List<Tradition> all = new ArrayList<>(from);
        all.sort(Comparator.comparing(Tradition::id));
        java.util.Collections.shuffle(all, new Random(seed * 0x9E3779B97F4A7C15L ^ 0x7261646974696F6EL));
        List<Tradition> out = new ArrayList<>();
        for (Tradition t : all) {
            if (out.size() >= EACH) break;
            if (out.stream().noneMatch(o -> o.id().equals(t.opposite()) || t.id().equals(o.opposite()))) out.add(t);
        }
        return List.copyOf(out);
    }
}
