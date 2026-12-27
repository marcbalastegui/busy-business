package io.github.marcbalastegui.busybusiness.core.region;

import io.github.marcbalastegui.busybusiness.core.econ.Money;
import io.github.marcbalastegui.busybusiness.core.life.Emigrant;
import io.github.marcbalastegui.busybusiness.core.life.LifeTuning;
import io.github.marcbalastegui.busybusiness.core.life.Names;
import io.github.marcbalastegui.busybusiness.core.save.LifeState;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.random.RandomGenerator;

/**
 * A hikers' camp in the wild, far from the villages (DESIGN.md 6, "Entre aldeas", point 5): two or three of them with
 * a tent and a fire for a few days. They tell the news of the villages around, buy food, and one of them may be
 * looking for somewhere to live: the player can recommend a village, and they go there.
 */
public final class Camp {
    /**
     * @param minDays,maxDays days a camp stays
     * @param mealsEach       meals each one eats a day
     * @param payFactor       what they pay for food, over its base value: far from the shops, it is worth more
     * @param settlerChance   chance that one of them is looking for a village to live in
     * @param newsReach       blocks: the villages they know of
     */
    public record Tuning(int minDays, int maxDays, double mealsEach, double payFactor, double settlerChance,
                        int newsReach) {
        public static Tuning defaults() { return new Tuning(3, 6, 1, 1.5, 0.5, 1500); }
    }

    public record Hiker(UUID id, String given, String surname, boolean settler) {
        public String name() { return given + " " + surname; }
    }

    /** What they know of a village: how it is going, and how far. */
    public record News(String id, String village, int days, Kind kind) {
        public enum Kind { HUNGER, EMPTYING, PLENTY, ROOM, QUIET }
    }

    public record State(String id, int x, int z, String culture, List<Hiker> people, int fromDate, int untilDate,
                        double meals, long purse, boolean settled) {}

    private final Tuning tuning;
    private final String id;
    private final int x;
    private final int z;
    private final String culture;
    private final List<Hiker> people;
    private final int fromDate;
    private final int untilDate;
    private double meals;
    private long purse;
    private boolean settled;

    private Camp(Tuning tuning, State s) {
        this.tuning = tuning;
        this.id = s.id();
        this.x = s.x();
        this.z = s.z();
        this.culture = s.culture();
        this.people = List.copyOf(s.people());
        this.fromDate = s.fromDate();
        this.untilDate = s.untilDate();
        this.meals = s.meals();
        this.purse = s.purse();
        this.settled = s.settled();
    }

    /** A camp pitched on calendar date {@code date}: they carry food for a day or two and some emeralds. */
    public static Camp pitch(Tuning tuning, String id, int x, int z, String culture, int date, RandomGenerator random) {
        int n = 2 + random.nextInt(2);
        String surname = Names.surname(culture, random);
        boolean someoneSettles = random.nextDouble() < tuning.settlerChance();
        List<Hiker> people = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            // Friends more than family: each has their own surname, but the first.
            people.add(new Hiker(new UUID(random.nextLong(), random.nextLong()), Names.given(culture, random),
                    i == 0 ? surname : Names.surname(culture, random), someoneSettles && i == n - 1));
        }
        int days = tuning.minDays() + random.nextInt(tuning.maxDays() - tuning.minDays() + 1);
        double meals = n * tuning.mealsEach() * (1 + random.nextInt(2));
        long purse = Money.emeralds(4 + random.nextInt(9));
        return new Camp(tuning, new State(id, x, z, culture, people, date, date + days, meals, purse, false));
    }

    public String id() { return id; }
    public int x() { return x; }
    public int z() { return z; }
    public String culture() { return culture; }
    public List<Hiker> people() { return people; }
    public int untilDate() { return untilDate; }
    public long purse() { return purse; }
    public double meals() { return meals; }

    /** Whether they have gone by calendar date {@code date}. */
    public boolean gone(int date) { return date >= untilDate; }

    /** Who is looking for a village to live in, if anybody still is. */
    public Optional<Hiker> settler() {
        return settled ? Optional.empty() : people.stream().filter(Hiker::settler).findFirst();
    }

    /** The ones still at the camp: the settler leaves when sent somewhere. */
    public List<Hiker> atCamp() {
        return settled ? people.stream().filter(h -> !h.settler()).toList() : people;
    }

    /** Meals they still want, to last until they go on calendar date {@code date}. */
    public double wants(int date) {
        return Math.max(0, atCamp().size() * tuning.mealsEach() * Math.max(1, untilDate - date) - meals);
    }

    /**
     * The player offers food: they take what they want and can pay, at {@link Tuning#payFactor} over its value.
     *
     * @param units     how many the player offers
     * @param value     base value of one, in cents
     * @param mealsEach meals one of them makes
     * @return how many they take (pay {@code taken * price(value)})
     */
    public int buy(int date, int units, long value, double mealsEach) {
        if (units <= 0 || mealsEach <= 0) return 0;
        long price = price(value);
        int want = (int) Math.ceil(wants(date) / mealsEach);
        int canPay = price <= 0 ? units : (int) Math.min(Integer.MAX_VALUE, purse / price);
        int taken = Math.max(0, Math.min(units, Math.min(want, canPay)));
        purse -= taken * price;
        meals += taken * mealsEach;
        return taken;
    }

    /** What they pay for a food of this base value. */
    public long price(long value) { return Math.max(1, Math.round(value * tuning.payFactor())); }

    /** A day goes by at the camp: they eat. */
    public void eat() { meals = Math.max(0, meals - atCamp().size() * tuning.mealsEach()); }

    /** The news of the villages within reach, nearest first: what stands out in each. */
    public List<News> news(Region region) {
        List<News> out = new ArrayList<>();
        region.members().stream()
                .filter(m -> Math.hypot(m.x() - x, m.z() - z) <= tuning.newsReach())
                .sorted(Comparator.comparingDouble(m -> Math.hypot(m.x() - x, m.z() - z)))
                .limit(4)
                .forEach(m -> out.add(new News(m.id(), m.name(), region.travelDays(x, z, m), kindOf(region, m))));
        return out;
    }

    public static News.Kind kindOf(Region region, Region.Member m) {
        var life = m.life();
        if (life.leftLately() > 0 && life.hardTimes()) return News.Kind.EMPTYING;
        if (life.hardTimes()) return News.Kind.HUNGER;
        if (life.foodLeft() > life.people().size()) return News.Kind.PLENTY;
        if (life.room() - region.coming(m.id()) > 0) return News.Kind.ROOM;
        return News.Kind.QUIET;
    }

    /**
     * The player recommends a village to the one looking for a home: if it has room and is not in hard times, they
     * go there, arriving after the days on the road.
     *
     * @return the days on the road, or empty if they would not go (no room, hunger, not in the region)
     */
    public Optional<Integer> recommend(Region region, String villageId, int date, LifeTuning life,
                                       RandomGenerator random) {
        Optional<Hiker> who = settler();
        Optional<Region.Member> to = region.member(villageId);
        if (who.isEmpty() || to.isEmpty()) return Optional.empty();
        var v = to.get().life();
        if (v.hardTimes() || v.room() - region.coming(villageId) < 1) return Optional.empty();
        Hiker h = who.get();
        int lifespan = life.minLifespan() + random.nextInt(Math.max(1, life.maxLifespan() - life.minLifespan()));
        var person = new LifeState.PersonState(h.id(), h.given(), h.surname(), null, null, null, 0,
                random.nextInt(Math.max(1, lifespan / 3)), lifespan, 0, 0, false, null);
        int days = region.travelDays(x, z, to.get());
        // What is left in the camp's purse is shared: the one who goes takes their part.
        long share = purse / people.size();
        purse -= share;
        region.send(villageId, date + days, CAMP, List.of(new Emigrant(person, share)));
        settled = true;
        return Optional.of(days);
    }

    /** The "from" of who comes from a camp, in the chronicle: the Minecraft layer tells it in words. */
    public static final String CAMP = "@camp";

    public State snapshot() {
        return new State(id, x, z, culture, people, fromDate, untilDate, meals, purse, settled);
    }

    public static Camp restore(Tuning tuning, State s) { return new Camp(tuning, s); }
}
