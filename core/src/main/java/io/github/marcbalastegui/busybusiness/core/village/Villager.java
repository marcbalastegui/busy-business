package io.github.marcbalastegui.busybusiness.core.village;

import io.github.marcbalastegui.busybusiness.core.econ.Need;
import io.github.marcbalastegui.busybusiness.core.econ.Profession;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * A villager with their own purse (DESIGN.md 4.1): they earn from their trade and spend in the shops.
 * What they keep at home ("pantry") is what makes the market saturate: someone with a full pantry does not buy.
 */
public final class Villager {
    private final UUID id;
    private final Profession profession;
    private long purse;
    private final Map<String, Double> pantry = new HashMap<>();
    private int daysWithoutFood;

    public Villager(UUID id, Profession profession, long startingPurse) {
        this(id, profession, startingPurse, null);
    }

    /**
     * @param random if given, each need starts with a random amount at home (so villagers do not all
     *               go shopping on the same days); if null, everyone starts with half of their target.
     */
    public Villager(UUID id, Profession profession, long startingPurse, java.util.random.RandomGenerator random) {
        this.id = id;
        this.profession = profession;
        this.purse = startingPurse;
        for (Need need : profession.needs()) {
            double fraction = random == null ? 0.5 : random.nextDouble();
            pantry.put(need.goodId(), need.targetStock() * fraction);
        }
    }

    public UUID id() { return id; }
    public Profession profession() { return profession; }
    public long purse() { return purse; }
    public int daysWithoutFood() { return daysWithoutFood; }

    public double atHome(String goodId) {
        return pantry.getOrDefault(goodId, 0.0);
    }

    public Map<String, Double> pantry() {
        return Collections.unmodifiableMap(pantry);
    }

    void earn(long cents) {
        purse += cents;
    }

    void pay(long cents) {
        if (cents > purse) throw new IllegalStateException("Villager cannot pay more than they have");
        purse -= cents;
    }

    void receive(String goodId, int units) {
        pantry.merge(goodId, (double) units, Double::sum);
    }

    /** Uses up one day of every need. */
    void consumeDay(String foodGoodId) {
        for (Need need : profession.needs()) {
            double left = atHome(need.goodId()) - need.unitsPerDay();
            if (need.goodId().equals(foodGoodId)) {
                daysWithoutFood = left < 0 ? daysWithoutFood + 1 : 0;
            }
            pantry.put(need.goodId(), Math.max(0, left));
        }
    }
}
