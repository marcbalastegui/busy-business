package io.github.marcbalastegui.busybusiness.core.village;

import io.github.marcbalastegui.busybusiness.core.econ.Need;
import io.github.marcbalastegui.busybusiness.core.econ.Profession;

import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * A villager with their own purse (DESIGN.md 4.1): they earn from their trade and spend in the shops.
 * What they keep at home ("pantry") is what makes the market saturate: someone with a full pantry does not buy.
 * Food is kept in meals, under the bread's id, whatever they ate (DESIGN.md 5).
 */
public final class Villager {
    private final UUID id;
    private final Profession profession;
    private long purse;
    private final Map<String, Double> pantry = new HashMap<>();
    /** Opinion of each shop, -100..+100, keyed by shop id. Missing means 0 (never been there). */
    private final Map<UUID, Double> opinions = new LinkedHashMap<>();
    private int daysWithoutFood;
    private double childrenMeals;
    private java.util.List<Need> extras = java.util.List.of();
    private java.util.List<Need> remedies = java.util.List.of();
    private UUID employer;
    private boolean fullTime;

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

    /** What to save. */
    public io.github.marcbalastegui.busybusiness.core.save.VillagerState snapshot() {
        return new io.github.marcbalastegui.busybusiness.core.save.VillagerState(id, profession.id(), purse,
                Map.copyOf(pantry), Map.copyOf(opinions), daysWithoutFood, employer, fullTime);
    }

    /**
     * Rebuilds a saved villager. The profession is given apart because it may have changed meanwhile (a jobless
     * villager took a workstation): then the pantry keeps only the goods the new trade needs.
     */
    public static Villager restore(io.github.marcbalastegui.busybusiness.core.save.VillagerState s, Profession profession) {
        Villager v = new Villager(s.id(), profession, s.purse());
        v.pantry.replaceAll((good, amount) -> s.pantry().getOrDefault(good, amount));
        for (String kept : Village.KEPT) if (s.pantry().containsKey(kept)) v.pantry.put(kept, s.pantry().get(kept));
        v.opinions.putAll(s.opinions());
        v.daysWithoutFood = s.daysWithoutFood();
        v.setEmployer(s.employer(), s.fullTime());
        return v;
    }

    public UUID id() { return id; }
    public Profession profession() { return profession; }
    public long purse() { return purse; }

    /** What they use up: their trade's needs, with the food of the children they feed. */
    public java.util.List<Need> needs() {
        if (childrenMeals <= 0) return profession.needs();
        return profession.needs().stream().map(n -> n.goodId().equals(Village.FOOD)
                ? new Need(n.goodId(), n.unitsPerDay() + childrenMeals, n.stockDays(), n.priority()) : n).toList();
    }

    boolean needsGood(String goodId) { return profession.needs().stream().anyMatch(n -> n.goodId().equals(goodId)); }

    /** Those, and what the weather makes them want. */
    java.util.List<Need> wants() {
        if (extras.isEmpty() && remedies.isEmpty()) return needs();
        java.util.List<Need> out = new java.util.ArrayList<>(needs());
        out.addAll(extras);
        out.addAll(remedies);
        return out;
    }

    void setExtras(java.util.List<Need> extras) { this.extras = extras; }

    void setRemedies(java.util.List<Need> remedies) { this.remedies = remedies; }

    /** A day of something they can do without. */
    void useSome(Need treat) { pantry.computeIfPresent(treat.goodId(), (g, n) -> n > treat.unitsPerDay() ? n - treat.unitsPerDay() : null); }

    /** Takes all there is at home of a good. */
    void useUp(String goodId) { pantry.remove(goodId); }

    void setChildrenMeals(double mealsPerDay) { this.childrenMeals = Math.max(0, mealsPerDay); }
    public int daysWithoutFood() { return daysWithoutFood; }

    public double atHome(String goodId) {
        return pantry.getOrDefault(goodId, 0.0);
    }

    public Map<String, Double> pantry() {
        return Collections.unmodifiableMap(pantry);
    }

    /** The company they work for, or null (DESIGN.md 4.10). */
    public UUID employer() { return employer; }

    /** Whether they work full time for a company: then their wage replaces what their trade earned. */
    public boolean worksFullTime() { return employer != null && fullTime; }

    void setEmployer(UUID employer, boolean fullTime) {
        this.employer = employer;
        this.fullTime = employer != null && fullTime;
    }

    /** What this villager thinks of a shop, from -100 (will not set foot in it) to +100. */
    public double opinionOf(UUID shopId) {
        return opinions.getOrDefault(shopId, 0.0);
    }

    public Map<UUID, Double> opinions() {
        return Collections.unmodifiableMap(opinions);
    }

    void changeOpinion(UUID shopId, double delta) {
        setOpinion(shopId, opinionOf(shopId) + delta);
    }

    /** Also for tests and the Minecraft layer: from -100 to 100. */
    public void setOpinion(UUID shopId, double value) {
        opinions.put(shopId, Math.max(-100, Math.min(100, value)));
    }

    /** Savings they like to keep before spending on anything that is not a need. */
    public long cushion(double cushionDays) {
        return Math.round(profession.dailyIncome() * cushionDays);
    }

    void earn(long cents) {
        purse += cents;
    }

    void pay(long cents) {
        if (cents > purse) throw new IllegalStateException("Villager cannot pay more than they have");
        purse -= cents;
    }

    void receive(String goodId, double units) {
        pantry.merge(goodId, units, Double::sum);
    }

    /** Uses up one day of every need. */
    void consumeDay(String foodGoodId) {
        for (Need need : needs()) {
            double left = atHome(need.goodId()) - need.unitsPerDay();
            if (need.goodId().equals(foodGoodId)) {
                daysWithoutFood = left < 0 ? daysWithoutFood + 1 : 0;
            }
            pantry.put(need.goodId(), Math.max(0, left));
        }
    }
}
